#include "LocalFileIndex.h"

#include <algorithm>
#include <atomic>
#include <cwchar>
#include <cwctype>
#include <queue>
#include <set>
#include <shlobj.h>
#include <unordered_map>

namespace {

constexpr size_t BatchSize = 2048;
constexpr ULONGLONG RefreshIntervalMs = 5 * 60 * 1000;

std::wstring JoinPath(const std::wstring& parent, const std::wstring& name) {
    return parent + (parent.back() == L'\\' ? L"" : L"\\") + name;
}

std::wstring Lower(std::wstring text) {
    if (!text.empty()) CharLowerBuffW(&text[0], static_cast<DWORD>(text.size()));
    return text;
}

bool IsWithin(const std::wstring& path, const std::wstring& root) {
    return !root.empty() && path.size() >= root.size() &&
        CompareStringOrdinal(path.c_str(), static_cast<int>(root.size()), root.c_str(),
            static_cast<int>(root.size()), TRUE) == CSTR_EQUAL &&
        (path.size() == root.size() || root.back() == L'\\' || path[root.size()] == L'\\');
}

bool Contains(const std::wstring& haystack, const std::wstring& needle) {
    return needle.empty() || (!haystack.empty() &&
        FindNLSStringEx(LOCALE_NAME_INVARIANT, FIND_FROMSTART | NORM_IGNORECASE,
            haystack.c_str(), static_cast<int>(haystack.size()), needle.c_str(),
            static_cast<int>(needle.size()), nullptr, nullptr, nullptr, 0) >= 0);
}

std::wstring LongPath(const std::wstring& path) {
    return path.size() >= 248 && path.size() > 2 && path[1] == L':' ? L"\\\\?\\" + path : path;
}

uint64_t AsTicks(FILETIME time) {
    return (static_cast<uint64_t>(time.dwHighDateTime) << 32) | time.dwLowDateTime;
}

struct Entry {
    std::wstring name;
    uint64_t size;
    uint64_t modified;
    uint32_t parent;
    bool folder;
};

struct Batch {
    std::vector<std::wstring> folders;
    std::vector<Entry> entries;
};

struct QuerySpec {
    std::vector<std::wstring> names;
    std::vector<std::wstring> extensions;
    std::wstring content;
    std::wstring vault;
    bool folders = false;
    bool files = false;
    bool duplicates = false;
    bool sizeDuplicates = false;
};

std::wstring Trim(std::wstring value) {
    const auto start = value.find_first_not_of(L" \t\r\n");
    return start == std::wstring::npos ? L"" : value.substr(start, value.find_last_not_of(L" \t\r\n") - start + 1);
}

std::vector<std::wstring> SplitWords(const std::wstring& text) {
    std::vector<std::wstring> words;
    bool quoted = false;
    std::wstring word;
    for (wchar_t ch : text) {
        if (ch == L'"') {
            quoted = !quoted;
        } else if (!quoted && std::iswspace(ch)) {
            if (!word.empty()) words.push_back(std::move(word));
            word.clear();
        } else {
            word += ch;
        }
    }
    if (!word.empty()) words.push_back(std::move(word));
    return words;
}

void SetExtensions(QuerySpec& spec, const std::wstring& extensions) {
    spec.extensions.clear();
    size_t begin = 0;
    while (begin < extensions.size()) {
        size_t end = extensions.find(L';', begin);
        std::wstring ext = extensions.substr(begin, end == std::wstring::npos ? end : end - begin);
        if (!ext.empty() && ext[0] == L'.') ext.erase(0, 1);
        if (!ext.empty()) spec.extensions.push_back(Lower(std::move(ext)));
        if (end == std::wstring::npos) break;
        begin = end + 1;
    }
}

QuerySpec ParseQuery(std::wstring input, QuickSearchFilter filter, const std::wstring& vault) {
    const wchar_t* docs = L"md;txt;pdf;doc;docx;xls;xlsx;ppt;pptx;csv;tsv;rtf;odt;ods;odp;epub";
    const wchar_t* images = L"png;jpg;jpeg;webp;gif;bmp;svg;heic;heif;avif;tif;tiff;ico;raw;dng";
    const wchar_t* videos = L"mp4;mkv;mov;avi;webm;wmv;mpeg;mpg;m4v;3gp;ts";
    QuerySpec spec;
    input = Trim(std::move(input));
    std::wstring lower = Lower(input);
    if (filter == QuickSearchFilter::Documents) SetExtensions(spec, docs);
    if (filter == QuickSearchFilter::Images) SetExtensions(spec, images);
    spec.folders = filter == QuickSearchFilter::Folders;
    spec.duplicates = filter == QuickSearchFilter::Duplicates;
    if (lower.compare(0, 6, L"vault:") == 0) {
        spec.vault = vault;
        input = Trim(input.substr(6));
        if (vault.empty()) {
            spec.vault = L"?";
            return spec;
        }
        lower = Lower(input);
    }
    if (lower.compare(0, 2, L"c:") == 0) {
        spec.content = Trim(input.substr(2));
        input.clear();
    } else if (lower.compare(0, 2, L"f:") == 0) {
        spec.folders = true;
        spec.extensions.clear();
        input = Trim(input.substr(2));
    } else if (lower.compare(0, 2, L"d:") == 0 || lower.compare(0, 2, L"i:") == 0 ||
               lower.compare(0, 2, L"v:") == 0) {
        spec.folders = false;
        SetExtensions(spec, lower[0] == L'd' ? docs : (lower[0] == L'i' ? images : videos));
        input = Trim(input.substr(2));
    } else if (filter == QuickSearchFilter::Content && lower.find(L"content:") == std::wstring::npos) {
        spec.content = input;
        input.clear();
    }
    if (spec.content.size() >= 2 && spec.content.front() == L'"' && spec.content.back() == L'"') {
        spec.content = spec.content.substr(1, spec.content.size() - 2);
    }
    for (const auto& word : SplitWords(input)) {
        const std::wstring token = Lower(word);
        if (token == L"f:" || token == L"folder:") {
            spec.folders = true;
            spec.files = false;
        } else if (token == L"file:") {
            spec.files = true;
            spec.folders = false;
        } else if (token == L"dup:" || token == L"dupe:" || token == L"sizedupe:") {
            spec.duplicates = true;
            spec.sizeDuplicates = token == L"sizedupe:";
        } else if (token.compare(0, 4, L"dup:") == 0 || token.compare(0, 5, L"dupe:") == 0) {
            spec.duplicates = true;
            spec.names.push_back(word.substr(token[3] == L':' ? 4 : 5));
        } else if (token.compare(0, 4, L"ext:") == 0) {
            SetExtensions(spec, token.substr(4));
        } else if (token.compare(0, 8, L"content:") == 0) {
            spec.content = word.substr(8);
        } else {
            spec.names.push_back(word);
        }
    }
    return spec;
}

bool MatchName(const Entry& entry, const std::wstring& parent, const QuerySpec& spec) {
    if ((spec.folders && !entry.folder) || ((spec.files || spec.duplicates) && entry.folder)) return false;
    if ((!spec.vault.empty() && !IsWithin(parent, spec.vault))) return false;
    if (!spec.extensions.empty()) {
        if (entry.folder) return false;
        auto dot = entry.name.find_last_of(L'.');
        if (dot == std::wstring::npos) return false;
        auto extension = Lower(entry.name.substr(dot + 1));
        if (std::find(spec.extensions.begin(), spec.extensions.end(), extension) == spec.extensions.end()) return false;
    }
    for (const auto& term : spec.names) {
        if (!Contains(entry.name, term) && !Contains(parent, term)) return false;
    }
    return true;
}

std::vector<std::wstring> DefaultRoots(const std::wstring& vault) {
    std::vector<std::wstring> result;
    if (vault.size() >= 3 && GetDriveTypeW(vault.substr(0, 3).c_str()) == DRIVE_FIXED) result.push_back(vault);
    wchar_t profile[MAX_PATH] = {};
    if (SUCCEEDED(SHGetFolderPathW(nullptr, CSIDL_PROFILE, nullptr, SHGFP_TYPE_CURRENT, profile))) {
        result.push_back(profile);
    }
    const DWORD drives = GetLogicalDrives();
    for (int drive = 0; drive < 26; ++drive) {
        if (!(drives & (1UL << drive))) continue;
        wchar_t root[] = { static_cast<wchar_t>(L'A' + drive), L':', L'\\', 0 };
        if (GetDriveTypeW(root) == DRIVE_FIXED) result.emplace_back(root);
    }
    return result;
}

} // namespace

struct LocalFileIndex::State {
    explicit State(std::vector<std::wstring> roots) : explicitRoots(std::move(roots)) {}

    SRWLOCK lock = SRWLOCK_INIT;
    std::vector<std::shared_ptr<const Batch>> catalog;
    std::vector<std::wstring> explicitRoots;
    std::vector<std::wstring> scanRoots;
    std::unordered_map<std::wstring, uint32_t> runCounts;
    HANDLE scanThread = nullptr;
    std::atomic<bool> stop{false};
    std::atomic<bool> scanning{false};
    std::atomic<ULONGLONG> lastScan{0};
    bool initialScan = true;

    ~State() {
        stop = true;
        if (scanThread) {
            WaitForSingleObject(scanThread, INFINITE);
            CloseHandle(scanThread);
        }
    }

    void Start(const std::wstring& vault) {
        if (scanThread) {
            if (WaitForSingleObject(scanThread, 0) != WAIT_OBJECT_0) return;
            CloseHandle(scanThread);
        }
        scanRoots = explicitRoots.empty() ? DefaultRoots(vault) : explicitRoots;
        scanning = true;
        scanThread = CreateThread(nullptr, 0, [](LPVOID context) -> DWORD {
            auto& state = *static_cast<State*>(context);
            SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_BELOW_NORMAL);
            state.Scan();
            state.lastScan = GetTickCount64();
            state.scanning = false;
            return 0;
        }, this, 0, nullptr);
        if (!scanThread) scanning = false;
    }

    void Scan() {
        std::vector<std::shared_ptr<const Batch>> nextCatalog;
        auto batch = std::make_shared<Batch>();
        auto publish = [&]() {
            if (batch->entries.empty()) return;
            if (initialScan) {
                AcquireSRWLockExclusive(&lock);
                catalog.push_back(batch);
                ReleaseSRWLockExclusive(&lock);
            } else {
                nextCatalog.push_back(batch);
            }
            batch = std::make_shared<Batch>();
        };

        std::set<std::wstring> scannedRoots;
        for (const auto& root : scanRoots) {
            bool covered = false;
            for (const auto& earlier : scannedRoots) {
                if (IsWithin(root, earlier)) {
                    covered = true;
                    break;
                }
            }
            if (covered) continue;
            std::vector<std::wstring> pending{root};
            while (!pending.empty() && !stop) {
                std::wstring folder = std::move(pending.back());
                pending.pop_back();
                WIN32_FIND_DATAW data{};
                HANDLE find = FindFirstFileExW(LongPath(JoinPath(folder, L"*")).c_str(),
                    FindExInfoBasic, &data, FindExSearchNameMatch, nullptr, FIND_FIRST_EX_LARGE_FETCH);
                if (find == INVALID_HANDLE_VALUE) continue;
                uint32_t parent = static_cast<uint32_t>(batch->folders.size());
                batch->folders.push_back(folder);
                do {
                    if (wcscmp(data.cFileName, L".") == 0 || wcscmp(data.cFileName, L"..") == 0) continue;
                    const bool directory = (data.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) != 0;
                    if (directory && (data.dwFileAttributes & FILE_ATTRIBUTE_SYSTEM)) continue;
                    if (directory && !(data.dwFileAttributes & FILE_ATTRIBUTE_REPARSE_POINT)) {
                        auto child = JoinPath(folder, data.cFileName);
                        if (scannedRoots.count(Lower(child)) == 0) pending.push_back(std::move(child));
                    }
                    const uint64_t size = directory ? UINT64_MAX :
                        (static_cast<uint64_t>(data.nFileSizeHigh) << 32) | data.nFileSizeLow;
                    batch->entries.push_back({data.cFileName, size, AsTicks(data.ftLastWriteTime), parent, directory});
                    if (batch->entries.size() == BatchSize) {
                        publish();
                        parent = 0;
                        batch->folders.push_back(folder);
                    }
                } while (!stop && FindNextFileW(find, &data));
                FindClose(find);
            }
            scannedRoots.insert(Lower(root));
            publish();
        }

        if (!initialScan && !stop) {
            AcquireSRWLockExclusive(&lock);
            catalog.swap(nextCatalog);
            ReleaseSRWLockExclusive(&lock);
        }
        initialScan = false;
    }

    std::vector<std::shared_ptr<const Batch>> Snapshot() {
        AcquireSRWLockShared(&lock);
        auto copy = catalog;
        ReleaseSRWLockShared(&lock);
        return copy;
    }
};

LocalFileIndex::LocalFileIndex(std::vector<std::wstring> roots) : state_(new State(std::move(roots))) {}
LocalFileIndex::~LocalFileIndex() = default;

void LocalFileIndex::RememberOpen(const std::wstring& path) {
    ++state_->runCounts[path];
}

void LocalFileIndex::Refresh(const std::wstring& vault) {
    state_->Start(vault);
}

FileSearchResponse LocalFileIndex::Query(const std::wstring& input, size_t limit, QuickSearchFilter filter,
    const std::wstring& vault, const std::function<bool()>& cancelled) {
    const ULONGLONG start = GetTickCount64();
    if (!state_->scanning && (!state_->lastScan || start - state_->lastScan > RefreshIntervalMs)) {
        Refresh(vault);
    }

    FileSearchResponse result;
    result.indexing = state_->scanning;
    const auto batches = state_->Snapshot();
    const auto spec = ParseQuery(input, filter, vault);
    result.isDuplicateMode = spec.duplicates;
    std::unordered_map<std::wstring, unsigned> duplicateCounts;
    auto duplicateKey = [&](const Entry& entry) {
        const auto size = std::to_wstring(entry.size);
        return spec.sizeDuplicates ? size : Lower(entry.name) + L"|" + size;
    };
    if (spec.duplicates) {
        for (const auto& batch : batches) {
            if (cancelled && cancelled()) return result;
            for (const auto& entry : batch->entries) {
                if (MatchName(entry, batch->folders[entry.parent], spec)) ++duplicateCounts[duplicateKey(entry)];
            }
        }
    }

    struct Hit {
        const Entry* entry;
        const std::wstring* folder;
        int rank;
        uint32_t opens;
    };
    auto better = [](const Hit& a, const Hit& b) {
        if (a.rank != b.rank) return a.rank > b.rank;
        if (a.opens != b.opens) return a.opens > b.opens;
        if (a.entry->modified != b.entry->modified) return a.entry->modified > b.entry->modified;
        return a.entry->name < b.entry->name;
    };
    std::priority_queue<Hit, std::vector<Hit>, decltype(better)> hits(better);
    for (const auto& batch : batches) {
        if (cancelled && cancelled()) return result;
        for (const auto& entry : batch->entries) {
            const auto& folder = batch->folders[entry.parent];
            if (!MatchName(entry, folder, spec)) continue;
            if (spec.duplicates && duplicateCounts.at(duplicateKey(entry)) < 2) continue;
            if (!spec.content.empty()) {
                if (cancelled && cancelled()) return result;
                if (GetTickCount64() - start >= 1500) {
                    result.partialContent = true;
                    break;
                }
                if (entry.folder || !Contains(ReadFileSearchText(JoinPath(folder, entry.name), 64 * 1024), spec.content)) continue;
            }
            ++result.totalCount;
            if (!limit) continue;
            int rank = 0;
            if (!spec.names.empty()) {
                const auto& term = spec.names.front();
                if (entry.name.size() >= term.size() &&
                    CompareStringOrdinal(entry.name.c_str(), static_cast<int>(term.size()),
                        term.c_str(), static_cast<int>(term.size()), TRUE) == CSTR_EQUAL) {
                    rank = entry.name.size() == term.size() ? 2 : 1;
                }
            }
            uint32_t opens = 0;
            if (!state_->runCounts.empty()) {
                auto used = state_->runCounts.find(JoinPath(folder, entry.name));
                if (used != state_->runCounts.end()) opens = used->second;
            }
            Hit hit{&entry, &folder, rank, opens};
            if (hits.size() == limit) {
                if (!better(hit, hits.top())) continue;
                hits.pop();
            }
            hits.push(hit);
        }
        if (result.partialContent) break;
    }
    result.items.resize(hits.size());
    for (size_t i = result.items.size(); i > 0; --i) {
        const auto hit = hits.top();
        result.items[i - 1] = {hit.entry->name, *hit.folder, JoinPath(*hit.folder, hit.entry->name),
            hit.entry->size, hit.entry->modified, hit.entry->folder, hit.opens};
        hits.pop();
    }
    if (spec.duplicates) {
        std::sort(result.items.begin(), result.items.end(), [](const FileSearchItem& a, const FileSearchItem& b) {
            if (a.size != b.size) return a.size < b.size;
            const int compared = CompareStringOrdinal(a.name.c_str(), -1, b.name.c_str(), -1, TRUE);
            return compared == CSTR_EQUAL ? a.fullPath < b.fullPath : compared == CSTR_LESS_THAN;
        });
    }
    result.elapsedMs = static_cast<uint32_t>(GetTickCount64() - start);
    return result;
}

std::wstring ReadFileSearchText(const std::wstring& path, DWORD byteLimit) {
    const auto ioPath = LongPath(path);
    const DWORD attributes = GetFileAttributesW(ioPath.c_str());
    if (attributes == INVALID_FILE_ATTRIBUTES ||
        (attributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_OFFLINE | FILE_ATTRIBUTE_REPARSE_POINT))) return {};
    HANDLE file = CreateFileW(ioPath.c_str(), GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE,
        nullptr, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL | FILE_FLAG_SEQUENTIAL_SCAN, nullptr);
    if (file == INVALID_HANDLE_VALUE) return {};
    std::vector<char> bytes(byteLimit + 1);
    DWORD count = 0;
    const BOOL read = ReadFile(file, bytes.data(), byteLimit + 1, &count, nullptr);
    CloseHandle(file);
    if (!read || count == 0) return {};

    bool truncated = count > byteLimit;
    count = std::min(count, byteLimit);
    const auto* data = reinterpret_cast<const unsigned char*>(bytes.data());
    std::wstring text;
    if (count >= 2 && ((data[0] == 0xff && data[1] == 0xfe) || (data[0] == 0xfe && data[1] == 0xff))) {
        const bool little = data[0] == 0xff;
        for (DWORD i = 2; i + 1 < count; i += 2) {
            text += static_cast<wchar_t>(little ? data[i] | (data[i + 1] << 8) : (data[i] << 8) | data[i + 1]);
        }
    } else {
        if (count >= 5 && (memcmp(bytes.data(), "%PDF-", 5) == 0 || memcmp(bytes.data(), "%!PS-", 5) == 0)) return {};
        const int offset = count >= 3 && data[0] == 0xef && data[1] == 0xbb && data[2] == 0xbf ? 3 : 0;
        int len = static_cast<int>(count) - offset;
        if (len <= 0) return {};
        UINT codePage = CP_UTF8;
        DWORD flags = MB_ERR_INVALID_CHARS;
        int chars = MultiByteToWideChar(codePage, flags, bytes.data() + offset, len, nullptr, 0);
        if (!chars && truncated) {
            for (int trim = 1; trim <= 3 && len > trim; ++trim) {
                chars = MultiByteToWideChar(codePage, flags, bytes.data() + offset, len - trim, nullptr, 0);
                if (chars) {
                    len -= trim;
                    break;
                }
            }
        }
        if (!chars && offset == 0) {
            const size_t slash = path.find_last_of(L"\\/");
            const size_t dot = path.find_last_of(L'.');
            if (dot == std::wstring::npos || (slash != std::wstring::npos && dot < slash)) return {};
            const auto ext = Lower(path.substr(dot + 1));
            if (ext != L"txt" && ext != L"csv" && ext != L"tsv" && ext != L"log" && ext != L"ini" &&
                ext != L"cfg" && ext != L"srt" && ext != L"vtt") return {};
            codePage = CP_ACP;
            flags = 0;
            chars = MultiByteToWideChar(codePage, flags, bytes.data(), len, nullptr, 0);
        }
        if (!chars) return {};
        text.resize(chars);
        MultiByteToWideChar(codePage, flags, bytes.data() + offset, len, &text[0], chars);
    }
    if (std::any_of(text.begin(), text.end(), [](wchar_t ch) {
            return (ch < 32 && ch != L'\t' && ch != L'\n' && ch != L'\r' && ch != L'\f') || (ch >= 127 && ch <= 159);
        })) return {};
    if (truncated) text += L"\r\n…";
    return text;
}
