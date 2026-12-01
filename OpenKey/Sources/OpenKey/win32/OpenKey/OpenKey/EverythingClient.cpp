//
// EverythingClient.cpp — [MINDFUL] C++ wrapper quanh voidtools/everything_sdk3 (MIT).
//
#include "EverythingClient.h"

#ifndef EVERYTHING3_USERAPI
#define EVERYTHING3_USERAPI
#endif
#include "third_party/everything_sdk3/include/Everything3.h"

#include <cwctype>
#include <shlobj.h>
#include <shellapi.h>

struct EverythingClient::Impl {
    EVERYTHING3_CLIENT* client = nullptr;
    std::wstring instanceName;
};

static std::wstring TrimCopy(const std::wstring& s) {
    size_t start = 0;
    while (start < s.size() && (s[start] == L' ' || s[start] == L'\t' || s[start] == L'\r' || s[start] == L'\n')) {
        ++start;
    }
    size_t end = s.size();
    while (end > start && (s[end - 1] == L' ' || s[end - 1] == L'\t' || s[end - 1] == L'\r' || s[end - 1] == L'\n')) {
        --end;
    }
    return s.substr(start, end - start);
}

static std::wstring ToLowerCopy(const std::wstring& s) {
    std::wstring out = s;
    for (wchar_t& ch : out) {
        ch = static_cast<wchar_t>(std::towlower(ch));
    }
    return out;
}

static bool StartsWithICase(const std::wstring& s, const wchar_t* prefix, size_t prefixLen) {
    if (s.size() < prefixLen) return false;
    for (size_t i = 0; i < prefixLen; ++i) {
        if (std::towlower(s[i]) != std::towlower(prefix[i])) return false;
    }
    return true;
}

static bool HasTokenPrefixICase(const std::wstring& text, const wchar_t* token) {
    std::wstring lowText = ToLowerCopy(text);
    std::wstring lowTok = ToLowerCopy(token);
    size_t pos = 0;
    while ((pos = lowText.find(lowTok, pos)) != std::wstring::npos) {
        if (pos == 0 || lowText[pos - 1] == L' ' || lowText[pos - 1] == L'\t') {
            return true;
        }
        pos += lowTok.size();
    }
    return false;
}

static std::wstring WrapContentTerm(const std::wstring& rest) {
    if (rest.empty()) return L"content:";
    if (rest.size() >= 2 && rest.front() == L'"' && rest.back() == L'"') {
        return L"content:" + rest;
    }
    if (rest.find_first_of(L" \t") != std::wstring::npos) {
        return L"content:\"" + rest + L"\"";
    }
    return L"content:" + rest;
}

static std::wstring JoinPrefix(const wchar_t* prefix, const std::wstring& rest) {
    if (rest.empty()) return prefix;
    return std::wstring(prefix) + L" " + rest;
}

ExpandedQuickSearchQuery ExpandQuickSearchQuery(
    const std::wstring& rawText,
    QuickSearchFilter filter,
    const std::wstring& pinnedVaultDir) {
    ExpandedQuickSearchQuery result;
    std::wstring trimmed = TrimCopy(rawText);
    std::wstring expanded = trimmed;
    bool usedVaultMacro = false;
    std::wstring vaultRest;

    struct MacroDef {
        const wchar_t* prefix;
        size_t len;
        const wchar_t* replacement;
    };
    static const MacroDef kSimpleMacros[] = {
        { L"f:", 2, L"folder:" },
        { L"d:", 2, L"ext:md;txt;pdf;doc;docx;xls;xlsx;ppt;pptx;csv;rtf" },
        { L"i:", 2, L"ext:png;jpg;jpeg;webp;gif;bmp;svg;heic" },
        { L"v:", 2, L"ext:mp4;mkv;mov;avi;webm;wmv" },
        { L"dup:", 4, L"dupe:" },
    };

    bool matchedMacro = false;
    for (const auto& m : kSimpleMacros) {
        if (StartsWithICase(trimmed, m.prefix, m.len)) {
            std::wstring rest = TrimCopy(trimmed.substr(m.len));
            expanded = JoinPrefix(m.replacement, rest);
            matchedMacro = true;
            break;
        }
    }

    if (!matchedMacro && StartsWithICase(trimmed, L"c:", 2)) {
        std::wstring rest = TrimCopy(trimmed.substr(2));
        expanded = WrapContentTerm(rest);
        matchedMacro = true;
    } else if (!matchedMacro && StartsWithICase(trimmed, L"vault:", 6)) {
        vaultRest = TrimCopy(trimmed.substr(6));
        usedVaultMacro = true;
        if (!pinnedVaultDir.empty()) {
            std::wstring quotedVault = L"\"" + pinnedVaultDir + L"\"";
            expanded = vaultRest.empty() ? quotedVault : (quotedVault + L" " + vaultRest);
        } else {
            expanded = vaultRest;
        }
        matchedMacro = true;
    }

    switch (filter) {
    case QuickSearchFilter::Folders:
        if (!HasTokenPrefixICase(expanded, L"folder:") && !HasTokenPrefixICase(expanded, L"file:")) {
            expanded = JoinPrefix(L"folder:", expanded);
        }
        break;
    case QuickSearchFilter::Documents:
        if (!HasTokenPrefixICase(expanded, L"ext:")) {
            expanded = JoinPrefix(L"ext:md;txt;pdf;doc;docx;xls;xlsx;ppt;pptx;csv;rtf", expanded);
        }
        break;
    case QuickSearchFilter::Images:
        if (!HasTokenPrefixICase(expanded, L"ext:")) {
            expanded = JoinPrefix(L"ext:png;jpg;jpeg;webp;gif;bmp;svg;heic", expanded);
        }
        break;
    case QuickSearchFilter::Content:
        if (!HasTokenPrefixICase(expanded, L"content:")) {
            if (usedVaultMacro) {
                if (!vaultRest.empty()) {
                    std::wstring contentPart = WrapContentTerm(vaultRest);
                    if (!pinnedVaultDir.empty()) {
                        expanded = L"\"" + pinnedVaultDir + L"\" " + contentPart;
                    } else {
                        expanded = contentPart;
                    }
                }
            } else if (!expanded.empty()) {
                expanded = WrapContentTerm(expanded);
            }
        }
        break;
    case QuickSearchFilter::Duplicates:
        if (!HasTokenPrefixICase(expanded, L"dupe:") &&
            !HasTokenPrefixICase(expanded, L"sizedupe:") &&
            !HasTokenPrefixICase(expanded, L"sha256dupe:") &&
            !HasTokenPrefixICase(expanded, L"namepartdupe:")) {
            expanded = JoinPrefix(L"dupe:", expanded);
        }
        break;
    case QuickSearchFilter::All:
    default:
        break;
    }

    result.expandedQuery = expanded;
    result.isDuplicateMode =
        (filter == QuickSearchFilter::Duplicates) ||
        HasTokenPrefixICase(trimmed, L"dup:") ||
        HasTokenPrefixICase(expanded, L"dupe:") ||
        HasTokenPrefixICase(expanded, L"sizedupe:") ||
        HasTokenPrefixICase(expanded, L"sha256dupe:") ||
        HasTokenPrefixICase(expanded, L"namepartdupe:");
    return result;
}

static std::wstring JoinPath(const std::wstring& dir, const std::wstring& name) {
    if (dir.empty()) return name;
    if (name.empty()) return dir;
    if (dir.back() == L'\\' || dir.back() == L'/') {
        return dir + name;
    }
    return dir + L"\\" + name;
}

EverythingClient::EverythingClient() : impl_(new Impl()) {}

EverythingClient::~EverythingClient() {
    Disconnect();
    delete impl_;
    impl_ = nullptr;
}

void EverythingClient::Disconnect() {
    if (impl_ && impl_->client) {
        Everything3_ShutdownClient(impl_->client);
        Everything3_DestroyClient(impl_->client);
        impl_->client = nullptr;
        impl_->instanceName.clear();
    }
}

static bool ShouldIgnoreSystemEverything() {
    wchar_t buf[16] = {};
    DWORD len = GetEnvironmentVariableW(L"MINDFULKEY_IGNORE_SYSTEM_EVERYTHING", buf, 16);
    return len > 0 && buf[0] == L'1';
}

bool EverythingClient::EnsureConnected() {
    if (impl_->client) {
        return true;
    }

    if (ShouldIgnoreSystemEverything()) {
        EVERYTHING3_CLIENT* c = Everything3_ConnectW(L"MindfulKey");
        if (c) {
            impl_->client = c;
            impl_->instanceName = L"MindfulKey";
            return true;
        }
        return false;
    }

    const wchar_t* candidates[] = { nullptr, L"1.5a", L"1.5b", L"MindfulKey" };
    for (const wchar_t* inst : candidates) {
        EVERYTHING3_CLIENT* c = Everything3_ConnectW(inst);
        if (c) {
            impl_->client = c;
            impl_->instanceName = inst ? inst : L"";
            return true;
        }
    }
    return false;
}

static EverythingSearchResponse ExecuteSingleSearch(
    EVERYTHING3_CLIENT* client,
    const std::wstring& instanceName,
    const std::wstring& queryText,
    size_t maxResults,
    DWORD sortProp1,
    BOOL sortAsc1,
    DWORD sortProp2,
    BOOL sortAsc2,
    bool& outShouldRetryDisconnect,
    DWORD& outErr) {
    EverythingSearchResponse resp;
    outShouldRetryDisconnect = false;
    outErr = EVERYTHING3_OK;

    EVERYTHING3_SEARCH_STATE* state = Everything3_CreateSearchState();
    if (!state) {
        resp.status = EverythingSearchStatus::IpcError;
        resp.errorText = L"Không tạo được Everything search state.";
        return resp;
    }

    Everything3_SetSearchTextW(state, queryText.c_str());

    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_NAME);
    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_PATH);
    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_FULL_PATH);
    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_SIZE);
    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_DATE_MODIFIED);
    Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_RUN_COUNT);

    Everything3_SetSearchFoldersFirst(state, EVERYTHING3_SEARCH_FOLDERS_FIRST_ASCENDING);
    Everything3_SetSearchViewportOffset(state, 0);
    Everything3_SetSearchViewportCount(state, maxResults);

    if (sortProp1 != EVERYTHING3_INVALID_PROPERTY_ID) {
        Everything3_AddSearchSort(state, sortProp1, sortAsc1);
    }
    if (sortProp2 != EVERYTHING3_INVALID_PROPERTY_ID) {
        Everything3_AddSearchSort(state, sortProp2, sortAsc2);
    }

    EVERYTHING3_RESULT_LIST* list = Everything3_Search(client, state);
    if (!list) {
        outErr = Everything3_GetLastError();
        Everything3_DestroySearchState(state);
        if (outErr == EVERYTHING3_ERROR_DISCONNECTED || outErr == EVERYTHING3_ERROR_IPC_PIPE_NOT_FOUND || outErr == EVERYTHING3_ERROR_SHUTDOWN) {
            outShouldRetryDisconnect = true;
            resp.status = EverythingSearchStatus::NotRunning;
            resp.errorText = L"Mất kết nối với Everything 1.5.";
        } else {
            resp.status = EverythingSearchStatus::IpcError;
            wchar_t buf[128];
            wsprintfW(buf, L"Lỗi truy vấn Everything IPC (0x%08lX).", outErr);
            resp.errorText = buf;
        }
        return resp;
    }

    resp.status = EverythingSearchStatus::Ok;
    resp.instanceName = instanceName;
    resp.totalCount = static_cast<uint64_t>(Everything3_GetResultListCount(list));

    SIZE_T count = Everything3_GetResultListViewportCount(list);
    resp.items.reserve(count);

    wchar_t nameBuf[1024];
    wchar_t pathBuf[2048];
    wchar_t fullBuf[3072];

    for (SIZE_T i = 0; i < count; ++i) {
        EverythingResultItem item;
        item.isFolder = Everything3_IsFolderResult(list, i) != FALSE;

        nameBuf[0] = L'\0';
        Everything3_GetResultNameW(list, i, nameBuf, sizeof(nameBuf) / sizeof(nameBuf[0]));
        item.name = nameBuf;

        pathBuf[0] = L'\0';
        Everything3_GetResultPathW(list, i, pathBuf, sizeof(pathBuf) / sizeof(pathBuf[0]));
        item.path = pathBuf;

        fullBuf[0] = L'\0';
        SIZE_T fullLen = Everything3_GetResultFullPathNameW(list, i, fullBuf, sizeof(fullBuf) / sizeof(fullBuf[0]));
        if (fullLen > 0 && fullBuf[0] != L'\0') {
            item.fullPath = fullBuf;
        } else {
            item.fullPath = JoinPath(item.path, item.name);
        }

        if (item.name.empty() && !item.fullPath.empty()) {
            size_t slash = item.fullPath.find_last_of(L"\\/");
            item.name = (slash == std::wstring::npos) ? item.fullPath : item.fullPath.substr(slash + 1);
        }

        uint64_t sz = Everything3_GetResultSize(list, i);
        item.size = (sz == EVERYTHING3_UINT64_MAX) ? UINT64_MAX : sz;

        uint64_t dm = Everything3_GetResultDateModified(list, i);
        item.dateModified = (dm == EVERYTHING3_UINT64_MAX) ? 0ULL : dm;

        DWORD rc = Everything3_GetResultRunCount(list, i);
        item.runCount = (rc == EVERYTHING3_DWORD_MAX) ? 0U : static_cast<uint32_t>(rc);

        resp.items.push_back(std::move(item));
    }

    Everything3_DestroyResultList(list);
    Everything3_DestroySearchState(state);
    return resp;
}

EverythingSearchResponse EverythingClient::Query(
    const std::wstring& searchText,
    size_t maxResults,
    QuickSearchFilter filter,
    const std::wstring& pinnedVaultDir) {
    EverythingSearchResponse resp;
    if (maxResults == 0) maxResults = 30;

    ExpandedQuickSearchQuery expanded = ExpandQuickSearchQuery(searchText, filter, pinnedVaultDir);

    LARGE_INTEGER freq, t0, t1;
    QueryPerformanceFrequency(&freq);
    QueryPerformanceCounter(&t0);

    for (int attempt = 0; attempt < 2; ++attempt) {
        if (!EnsureConnected()) {
            resp.status = EverythingSearchStatus::NotRunning;
            resp.errorText = L"Everything 1.5 chưa chạy hoặc chưa bật IPC.";
            resp.isDuplicateMode = expanded.isDuplicateMode;
            return resp;
        }

        bool retry = false;
        DWORD err = EVERYTHING3_OK;

        if (expanded.expandedQuery.empty() && filter == QuickSearchFilter::All) {
            // Cold-latency fix: chỉ lọc tập con run-count:>0 trước, rỗng mới fallback dm:today.
            resp = ExecuteSingleSearch(
                impl_->client, impl_->instanceName,
                L"run-count:>0", maxResults,
                EVERYTHING3_PROPERTY_ID_DATE_RUN, FALSE,
                EVERYTHING3_PROPERTY_ID_RUN_COUNT, FALSE,
                retry, err);
            if (retry && attempt == 0) {
                Disconnect();
                continue;
            }
            if (resp.status == EverythingSearchStatus::Ok && resp.items.empty()) {
                resp = ExecuteSingleSearch(
                    impl_->client, impl_->instanceName,
                    L"dm:today", maxResults,
                    EVERYTHING3_PROPERTY_ID_DATE_MODIFIED, FALSE,
                    EVERYTHING3_INVALID_PROPERTY_ID, TRUE,
                    retry, err);
                if (retry && attempt == 0) {
                    Disconnect();
                    continue;
                }
            }
        } else if (expanded.expandedQuery.empty()) {
            // Ví dụ đang chọn chip Content nhưng chưa nhập từ khóa -> tránh quét nội dung toàn ổ.
            resp.status = EverythingSearchStatus::Ok;
            resp.instanceName = impl_->instanceName;
            resp.totalCount = 0;
        } else {
            DWORD s1 = EVERYTHING3_PROPERTY_ID_RUN_COUNT;
            BOOL a1 = FALSE;
            DWORD s2 = EVERYTHING3_PROPERTY_ID_NAME;
            BOOL a2 = TRUE;
            if (expanded.isDuplicateMode) {
                if (HasTokenPrefixICase(expanded.expandedQuery, L"sizedupe:")) {
                    s1 = EVERYTHING3_PROPERTY_ID_SIZE;
                    a1 = FALSE;
                    s2 = EVERYTHING3_PROPERTY_ID_NAME;
                    a2 = TRUE;
                } else {
                    s1 = EVERYTHING3_PROPERTY_ID_NAME;
                    a1 = TRUE;
                    s2 = EVERYTHING3_PROPERTY_ID_SIZE;
                    a2 = FALSE;
                }
            }
            resp = ExecuteSingleSearch(
                impl_->client, impl_->instanceName,
                expanded.expandedQuery, maxResults,
                s1, a1, s2, a2,
                retry, err);
            if (retry && attempt == 0) {
                Disconnect();
                continue;
            }
        }

        QueryPerformanceCounter(&t1);
        resp.elapsedMs = (freq.QuadPart > 0)
            ? static_cast<uint32_t>(((t1.QuadPart - t0.QuadPart) * 1000ULL) / static_cast<uint64_t>(freq.QuadPart))
            : 0;
        resp.isDuplicateMode = expanded.isDuplicateMode;
        if (retry) {
            Disconnect();
        }
        return resp;
    }

    resp.status = EverythingSearchStatus::NotRunning;
    resp.errorText = L"Everything 1.5 chưa chạy.";
    resp.isDuplicateMode = expanded.isDuplicateMode;
    return resp;
}

EverythingItemDetails EverythingClient::FetchItemDetails(const std::wstring& fullPath) {
    EverythingItemDetails details;
    if (fullPath.empty()) return details;

    // Tránh ký tự " làm vỡ cú pháp exact:"..."
    std::wstring sanitized = fullPath;
    for (wchar_t& ch : sanitized) {
        if (ch == L'"') ch = L' ';
    }
    std::wstring query = L"exact:\"" + sanitized + L"\"";

    for (int attempt = 0; attempt < 2; ++attempt) {
        if (!EnsureConnected()) {
            return details;
        }

        EVERYTHING3_SEARCH_STATE* state = Everything3_CreateSearchState();
        if (!state) {
            return details;
        }

        Everything3_SetSearchTextW(state, query.c_str());
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_TYPE);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_WIDTH);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_HEIGHT);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_LENGTH);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_TITLE);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_AUTHORS);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_SIZE);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_DATE_MODIFIED);
        Everything3_AddSearchPropertyRequest(state, EVERYTHING3_PROPERTY_ID_RUN_COUNT);

        Everything3_SetSearchViewportOffset(state, 0);
        Everything3_SetSearchViewportCount(state, 1);

        EVERYTHING3_RESULT_LIST* list = Everything3_Search(impl_->client, state);
        if (!list) {
            DWORD err = Everything3_GetLastError();
            Everything3_DestroySearchState(state);
            if (attempt == 0 && (err == EVERYTHING3_ERROR_DISCONNECTED || err == EVERYTHING3_ERROR_IPC_PIPE_NOT_FOUND || err == EVERYTHING3_ERROR_SHUTDOWN)) {
                Disconnect();
                continue;
            }
            return details;
        }

        if (Everything3_GetResultListViewportCount(list) > 0) {
            details.found = true;

            wchar_t textBuf[512];
            textBuf[0] = L'\0';
            if (Everything3_GetResultPropertyTextW(list, 0, EVERYTHING3_PROPERTY_ID_TYPE, textBuf, sizeof(textBuf) / sizeof(textBuf[0])) > 0) {
                details.typeName = textBuf;
            }

            DWORD w = Everything3_GetResultPropertyDWORD(list, 0, EVERYTHING3_PROPERTY_ID_WIDTH);
            details.width = (w == EVERYTHING3_DWORD_MAX) ? 0U : static_cast<uint32_t>(w);

            DWORD h = Everything3_GetResultPropertyDWORD(list, 0, EVERYTHING3_PROPERTY_ID_HEIGHT);
            details.height = (h == EVERYTHING3_DWORD_MAX) ? 0U : static_cast<uint32_t>(h);

            uint64_t len = Everything3_GetResultPropertyUINT64(list, 0, EVERYTHING3_PROPERTY_ID_LENGTH);
            details.durationTicks = (len == EVERYTHING3_UINT64_MAX) ? 0ULL : len;

            textBuf[0] = L'\0';
            if (Everything3_GetResultPropertyTextW(list, 0, EVERYTHING3_PROPERTY_ID_TITLE, textBuf, sizeof(textBuf) / sizeof(textBuf[0])) > 0) {
                details.title = textBuf;
            }

            textBuf[0] = L'\0';
            if (Everything3_GetResultPropertyTextW(list, 0, EVERYTHING3_PROPERTY_ID_AUTHORS, textBuf, sizeof(textBuf) / sizeof(textBuf[0])) > 0) {
                details.authors = textBuf;
            }

            uint64_t sz = Everything3_GetResultPropertyUINT64(list, 0, EVERYTHING3_PROPERTY_ID_SIZE);
            details.size = (sz == EVERYTHING3_UINT64_MAX) ? UINT64_MAX : sz;

            uint64_t dm = Everything3_GetResultPropertyUINT64(list, 0, EVERYTHING3_PROPERTY_ID_DATE_MODIFIED);
            details.dateModified = (dm == EVERYTHING3_UINT64_MAX) ? 0ULL : dm;

            DWORD rc = Everything3_GetResultPropertyDWORD(list, 0, EVERYTHING3_PROPERTY_ID_RUN_COUNT);
            details.runCount = (rc == EVERYTHING3_DWORD_MAX) ? 0U : static_cast<uint32_t>(rc);
        }

        Everything3_DestroyResultList(list);
        Everything3_DestroySearchState(state);
        return details;
    }

    return details;
}

bool EverythingClient::IncrementRunCount(const std::wstring& fullPath) {
    if (fullPath.empty()) return false;
    if (!EnsureConnected()) return false;
    DWORD newCount = Everything3_IncRunCountFromFilenameW(impl_->client, fullPath.c_str());
    return newCount > 0;
}

static bool FileExistsNonDir(const std::wstring& path) {
    DWORD attr = GetFileAttributesW(path.c_str());
    return attr != INVALID_FILE_ATTRIBUTES && !(attr & FILE_ATTRIBUTE_DIRECTORY);
}

static void EnsureDirTree(const std::wstring& dir) {
    if (dir.empty()) return;
    SHCreateDirectoryExW(nullptr, dir.c_str(), nullptr);
}

static std::wstring GetExeDirectory() {
    wchar_t modulePath[MAX_PATH * 2] = {};
    DWORD len = GetModuleFileNameW(nullptr, modulePath, static_cast<DWORD>(sizeof(modulePath) / sizeof(modulePath[0])));
    if (len == 0) return L"";
    std::wstring path(modulePath, len);
    size_t slash = path.find_last_of(L"\\/");
    return (slash == std::wstring::npos) ? L"" : path.substr(0, slash);
}

static bool IsBundledEverythingServiceReady() {
    if (IsUserAnAdmin()) return true;
    SC_HANDLE scm = OpenSCManagerW(nullptr, nullptr, SC_MANAGER_CONNECT);
    if (!scm) return false;
    SC_HANDLE svc = OpenServiceW(scm, L"Everything (MindfulKey)", SERVICE_QUERY_STATUS);
    bool ready = false;
    if (svc) {
        SERVICE_STATUS status = {};
        if (QueryServiceStatus(svc, &status)) {
            ready = (status.dwCurrentState == SERVICE_RUNNING || status.dwCurrentState == SERVICE_START_PENDING);
        } else {
            ready = true;
        }
        CloseServiceHandle(svc);
    }
    CloseServiceHandle(scm);
    return ready;
}

static void EnsureBundledEverythingConfig(const std::wstring& bundledExeDir, const std::wstring& dataDir, const std::wstring& iniPath) {
    if (FileExistsNonDir(iniPath)) return;

    std::wstring templateIni = JoinPath(bundledExeDir, L"Everything.ini");
    if (FileExistsNonDir(templateIni)) {
        if (CopyFileW(templateIni.c_str(), iniPath.c_str(), TRUE)) {
            return;
        }
    }

    HANDLE f = CreateFileW(iniPath.c_str(), GENERIC_WRITE, FILE_SHARE_READ, nullptr, CREATE_NEW, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (f == INVALID_HANDLE_VALUE) return;
    const char kDefaultIni[] =
        "; Everything\r\n"
        "[Everything]\r\n"
        "app_data=0\r\n"
        "run_as_admin=0\r\n"
        "index_as_admin=0\r\n"
        "allow_ipc=1\r\n"
        "allow_ipc_pipe=1\r\n"
        "allow_everything_service=1\r\n"
        "show_tray_icon=0\r\n"
        "check_for_updates_on_startup=0\r\n"
        "start_menu_shortcuts=0\r\n"
        "desktop_shortcut=0\r\n"
        "quick_launch_shortcut=0\r\n"
        "auto_include_fixed_volumes=1\r\n"
        "index_recent_changes=1\r\n";
    DWORD written = 0;
    WriteFile(f, kDefaultIni, static_cast<DWORD>(sizeof(kDefaultIni) - 1), &written, nullptr);
    CloseHandle(f);
    (void)dataDir;
}

bool EverythingClient::TryLaunchBundledEverything() {
    static volatile LONG64 s_lastAttemptMs = 0;
    ULONGLONG now = GetTickCount64();
    LONGLONG prev = InterlockedCompareExchange64(&s_lastAttemptMs, 0, 0);
    if (prev != 0 && now >= static_cast<ULONGLONG>(prev) && (now - static_cast<ULONGLONG>(prev)) < 15000ULL) {
        return false;
    }

    if (!IsBundledEverythingServiceReady()) {
        return false;
    }

    std::wstring exeDir = GetExeDirectory();
    if (exeDir.empty()) return false;

    std::wstring subDir = JoinPath(exeDir, L"everything");
    std::wstring bundledExe = JoinPath(subDir, L"Everything.exe");
    std::wstring bundledDir = subDir;
    if (!FileExistsNonDir(bundledExe)) {
        bundledExe = JoinPath(exeDir, L"Everything.exe");
        bundledDir = exeDir;
        if (!FileExistsNonDir(bundledExe)) {
            return false;
        }
    }

    if (InterlockedCompareExchange64(&s_lastAttemptMs, static_cast<LONGLONG>(now), prev) != prev) {
        return false;
    }

    wchar_t localAppData[MAX_PATH] = {};
    std::wstring dataDir;
    if (SUCCEEDED(SHGetFolderPathW(nullptr, CSIDL_LOCAL_APPDATA, nullptr, SHGFP_TYPE_CURRENT, localAppData))) {
        dataDir = JoinPath(JoinPath(localAppData, L"MindfulKey"), L"everything");
    } else {
        dataDir = JoinPath(bundledDir, L"data");
    }
    EnsureDirTree(dataDir);

    std::wstring iniPath = JoinPath(dataDir, L"Everything-MindfulKey.ini");
    std::wstring dbPath = JoinPath(dataDir, L"Everything-MindfulKey.db");
    EnsureBundledEverythingConfig(bundledDir, dataDir, iniPath);

    std::wstring cmdLine =
        L"\"" + bundledExe + L"\" -instance MindfulKey -no-app-data -startup -no-tray-icon"
        L" -config \"" + iniPath + L"\" -db \"" + dbPath + L"\"";
    std::vector<wchar_t> cmdBuf(cmdLine.begin(), cmdLine.end());
    cmdBuf.push_back(L'\0');

    STARTUPINFOW si = {};
    si.cb = sizeof(si);
    PROCESS_INFORMATION pi = {};
    BOOL ok = CreateProcessW(
        bundledExe.c_str(),
        cmdBuf.data(),
        nullptr,
        nullptr,
        FALSE,
        CREATE_NO_WINDOW,
        nullptr,
        dataDir.c_str(),
        &si,
        &pi);
    if (!ok) {
        return false;
    }
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return true;
}

bool EverythingClient::TryLaunchEverything() {
    if (TryLaunchBundledEverything()) {
        return true;
    }
    if (ShouldIgnoreSystemEverything()) {
        return false;
    }

    const wchar_t* paths[] = {
        L"C:\\Program Files\\Everything\\Everything.exe",
        L"C:\\Program Files\\Everything 1.5a\\Everything64.exe",
        L"C:\\Program Files\\Everything 1.5a\\Everything.exe",
        L"C:\\Program Files (x86)\\Everything\\Everything.exe",
    };

    for (const wchar_t* p : paths) {
        if (FileExistsNonDir(p)) {
            HINSTANCE h = ShellExecuteW(NULL, L"open", p, L"-startup", NULL, SW_SHOWNORMAL);
            if ((INT_PTR)h > 32) {
                return true;
            }
        }
    }
    return false;
}
