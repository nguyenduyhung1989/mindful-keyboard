//
// test_everything_ipc.cpp — [MINDFUL] Kiểm thử tự động EverythingClient (IPC Named Pipes + Macro Expander + ItemDetails).
// Build: x86_64-w64-mingw32-g++ -DUNICODE -D_UNICODE -DEVERYTHING3_USERAPI= -municode -std=c++14 ...
//
#include <windows.h>
#include <cstdio>
#include <cwchar>
#include <string>
#include "EverythingClient.h"

static bool HasRunningEverythingClientPipe() {
    WIN32_FIND_DATAW fd = {};
    HANDLE h = FindFirstFileW(L"\\\\.\\pipe\\Everything IPC Session*", &fd);
    if (h != INVALID_HANDLE_VALUE) {
        FindClose(h);
        return true;
    }
    return false;
}

static bool AssertExpand(
    const wchar_t* label,
    const std::wstring& raw,
    QuickSearchFilter filter,
    const std::wstring& pinned,
    const std::wstring& expectedQuery,
    bool expectedDup) {
    ExpandedQuickSearchQuery res = ExpandQuickSearchQuery(raw, filter, pinned);
    if (res.expandedQuery != expectedQuery || res.isDuplicateMode != expectedDup) {
        wprintf(L"[FAIL] ExpandQuickSearchQuery(%ls): got='%ls' (dup=%d), expected='%ls' (dup=%d)\n",
            label,
            res.expandedQuery.c_str(), res.isDuplicateMode ? 1 : 0,
            expectedQuery.c_str(), expectedDup ? 1 : 0);
        return false;
    }
    wprintf(L"[PASS] Macro '%ls' -> '%ls' (dup=%d)\n", label, res.expandedQuery.c_str(), res.isDuplicateMode ? 1 : 0);
    return true;
}

static bool TestMacroExpander() {
    const std::wstring vault = L"E:\\Antigravity\\HungBeo-Vault";
    bool ok = true;

    ok &= AssertExpand(L"empty/All", L"", QuickSearchFilter::All, vault, L"", false);
    ok &= AssertExpand(L"f:src", L"f:src", QuickSearchFilter::All, vault, L"folder: src", false);
    ok &= AssertExpand(L"d:report", L"d:report", QuickSearchFilter::All, vault,
        L"ext:md;txt;pdf;doc;docx;xls;xlsx;ppt;pptx;csv;rtf report", false);
    ok &= AssertExpand(L"i:logo", L"i:logo", QuickSearchFilter::All, vault,
        L"ext:png;jpg;jpeg;webp;gif;bmp;svg;heic logo", false);
    ok &= AssertExpand(L"v:demo", L"v:demo", QuickSearchFilter::All, vault,
        L"ext:mp4;mkv;mov;avi;webm;wmv demo", false);
    ok &= AssertExpand(L"c:single", L"c:OpenKey", QuickSearchFilter::All, vault,
        L"content:OpenKey", false);
    ok &= AssertExpand(L"c:multi word", L"c:mindful key", QuickSearchFilter::All, vault,
        L"content:\"mindful key\"", false);
    ok &= AssertExpand(L"c:already quoted", L"c:\"already quoted\"", QuickSearchFilter::All, vault,
        L"content:\"already quoted\"", false);
    ok &= AssertExpand(L"dup:OpenKey", L"dup:OpenKey", QuickSearchFilter::All, vault,
        L"dupe: OpenKey", true);
    ok &= AssertExpand(L"vault:notes", L"vault:notes", QuickSearchFilter::All, vault,
        L"\"E:\\Antigravity\\HungBeo-Vault\" notes", false);
    ok &= AssertExpand(L"vault: only", L"vault:", QuickSearchFilter::All, vault,
        L"\"E:\\Antigravity\\HungBeo-Vault\"", false);

    // Filter chip tests + override tests
    ok &= AssertExpand(L"chip Folders", L"OpenKey", QuickSearchFilter::Folders, vault,
        L"folder: OpenKey", false);
    ok &= AssertExpand(L"chip Documents", L"readme", QuickSearchFilter::Documents, vault,
        L"ext:md;txt;pdf;doc;docx;xls;xlsx;ppt;pptx;csv;rtf readme", false);
    ok &= AssertExpand(L"chip Documents overridden by i:", L"i:hero", QuickSearchFilter::Documents, vault,
        L"ext:png;jpg;jpeg;webp;gif;bmp;svg;heic hero", false);
    ok &= AssertExpand(L"chip Content", L"Quick Search", QuickSearchFilter::Content, vault,
        L"content:\"Quick Search\"", false);
    ok &= AssertExpand(L"chip Duplicates", L"OpenKey", QuickSearchFilter::Duplicates, vault,
        L"dupe: OpenKey", true);
    ok &= AssertExpand(L"sizedupe flag", L"sizedupe: *.png", QuickSearchFilter::All, vault,
        L"sizedupe: *.png", true);

    return ok;
}

int wmain() {
    wprintf(L"=== MindfulKey Everything 1.5 & QuickSearch Test ===\n");

    if (!TestMacroExpander()) {
        return 1;
    }

    EverythingClient client;
    EverythingSearchResponse r0 = client.Query(L"", 10);
    if (r0.status == EverythingSearchStatus::NotRunning) {
        wprintf(L"[INFO] Everything client IPC chua chay (%ls)\n", r0.errorText.c_str());
        if (HasRunningEverythingClientPipe()) {
            wprintf(L"[FAIL] Co pipe Everything IPC Session nhung EverythingClient bao NotRunning!\n");
            return 1;
        }
        wprintf(L"[PASS] Graceful NotRunning handling OK (0 crash).\n");
        DWORD attr = GetFileAttributesW(L"C:\\Program Files\\Everything\\Everything.exe");
        wprintf(L"[INFO] Everything.exe installed check: %ls\n",
            (attr != INVALID_FILE_ATTRIBUTES) ? L"FOUND" : L"NOT FOUND");
        return 0;
    }

    if (r0.status != EverythingSearchStatus::Ok) {
        wprintf(L"[FAIL] Query rong tra ve loi: %ls\n", r0.errorText.c_str());
        return 1;
    }

    wprintf(L"[PASS] Empty/Recent query OK: instance=[%ls], total=%llu, returned=%zu, %u ms\n",
        r0.instanceName.empty() ? L"default" : r0.instanceName.c_str(),
        static_cast<unsigned long long>(r0.totalCount),
        r0.items.size(),
        r0.elapsedMs);
    if (r0.elapsedMs >= 500) {
        wprintf(L"[FAIL] Empty query latency qua cao (%u ms >= 500 ms)!\n", r0.elapsedMs);
        return 1;
    }

    struct LiveQueryCase {
        const wchar_t* q;
        bool expectDup;
    };
    const LiveQueryCase queries[] = {
        { L"OpenKey.cpp", false },
        { L"ext:md mindful", false },
        { L"dupe: OpenKey", true }
    };

    std::wstring openKeyFullPath;
    for (const auto& tc : queries) {
        EverythingSearchResponse r = client.Query(tc.q, 10);
        if (r.status != EverythingSearchStatus::Ok) {
            wprintf(L"[FAIL] Query '%ls' loi: %ls\n", tc.q, r.errorText.c_str());
            return 1;
        }
        if (r.isDuplicateMode != tc.expectDup) {
            wprintf(L"[FAIL] Query '%ls' isDuplicateMode=%d, expected=%d\n",
                tc.q, r.isDuplicateMode ? 1 : 0, tc.expectDup ? 1 : 0);
            return 1;
        }
        wprintf(L"[PASS] Query '%ls' -> total=%llu, got=%zu (%u ms, dup=%d)\n",
            tc.q, static_cast<unsigned long long>(r.totalCount), r.items.size(), r.elapsedMs, r.isDuplicateMode ? 1 : 0);
        if (r.items.empty()) {
            wprintf(L"[FAIL] Query '%ls' khong ra ket qua nao!\n", tc.q);
            return 1;
        }
        if (r.items[0].fullPath.empty() || r.items[0].name.empty()) {
            wprintf(L"[FAIL] Ket qua dau tien bi rong path/name!\n");
            return 1;
        }
        wprintf(L"       Top 1: %ls\n", r.items[0].fullPath.c_str());
        if (openKeyFullPath.empty() && wcscmp(tc.q, L"OpenKey.cpp") == 0) {
            openKeyFullPath = r.items[0].fullPath;
        }
        if (r.elapsedMs >= 500) {
            wprintf(L"[WARN] Query '%ls' hoi cham (%u ms)\n", tc.q, r.elapsedMs);
        }
    }

    if (openKeyFullPath.empty()) {
        wprintf(L"[FAIL] Khong co fullPath cua OpenKey.cpp de test FetchItemDetails!\n");
        return 1;
    }

    EverythingItemDetails det = client.FetchItemDetails(openKeyFullPath);
    if (!det.found) {
        wprintf(L"[FAIL] FetchItemDetails('%ls') tra ve found=false!\n", openKeyFullPath.c_str());
        return 1;
    }
    wprintf(L"[PASS] FetchItemDetails('%ls'): type='%ls', size=%llu, dm=%llu, runCount=%u, %ux%u, len=%llu\n",
        openKeyFullPath.c_str(),
        det.typeName.c_str(),
        static_cast<unsigned long long>(det.size),
        static_cast<unsigned long long>(det.dateModified),
        det.runCount,
        det.width,
        det.height,
        static_cast<unsigned long long>(det.durationTicks));

    wprintf(L"=== ALL IPC & QUICKSEARCH TESTS PASSED ===\n");
    return 0;
}
