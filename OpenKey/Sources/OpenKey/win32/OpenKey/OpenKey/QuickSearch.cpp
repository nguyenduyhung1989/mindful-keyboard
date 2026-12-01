//
// QuickSearch.cpp — [MINDFUL] Spotlight Quick Search nối Everything 1.5 IPC.
// Milestone 2: Cold-latency fix, Filter Chips, Macro Expander, Action Menu + CF_HDROP, Command Mode (>).
// Milestone 3: Everything ItemDetails, Toggleable Preview Pane (GDI+ image + Consolas text + metadata), Duplicate Highlight.
//
#include "stdafx.h"
#include <objidl.h>
#include <gdiplus.h>
#include <shlobj.h>
#include <shobjidl.h>
#include <cstring>

#include "QuickSearch.h"
#include "EverythingClient.h"
#include "LocalFileIndex.h"
#include "Bell.h"
#include "MoodWatch.h"
#include "AppDelegate.h"
#include "SystemTrayHelper.h"

#include <algorithm>
#include <commctrl.h>
#include <cwctype>
#include <shellapi.h>
#include <string>
#include <unordered_map>
#include <vector>

#ifndef EM_SETCUEBANNER
#define EM_SETCUEBANNER 0x1501
#endif

#ifndef WM_DPICHANGED
#define WM_DPICHANGED 0x02E0
#endif

int vQuickSearch = 1;
int vQuickSearchPreview = 1;

namespace {

constexpr wchar_t QS_WINDOW_CLASS[] = L"MindfulKeyQuickSearchWnd";
constexpr UINT WM_QS_TOGGLE  = WM_APP + 210;
constexpr UINT WM_QS_SHOW    = WM_APP + 211;
constexpr UINT WM_QS_RESULTS = WM_APP + 212;
constexpr UINT WM_QS_PREVIEW = WM_APP + 213;

constexpr UINT_PTR TIMER_DEBOUNCE = 1;
constexpr UINT_PTR TIMER_FLASH    = 2;
constexpr UINT_PTR TIMER_REQUERY  = 3;
constexpr UINT_PTR TIMER_PREVIEW  = 4;

constexpr int MAX_FETCH_RESULTS = 80;
constexpr int MAX_VISIBLE_ROWS  = 9;
constexpr DWORD DEBOUNCE_MS     = 35;
constexpr DWORD PREVIEW_DEBOUNCE_MS = 80;
constexpr DWORD PREVIEW_TEXT_MAX_BYTES = 16 * 1024;
constexpr int PREVIEW_IMAGE_MAX_EDGE = 960;

constexpr UINT IDM_ACT_OPEN          = 1001;
constexpr UINT IDM_ACT_OPEN_FOLDER   = 1002;
constexpr UINT IDM_ACT_COPY_FILE     = 1003;
constexpr UINT IDM_ACT_COPY_PATH     = 1004;
constexpr UINT IDM_ACT_OPEN_TERMINAL = 1005;

struct ThemeColors {
    bool isDark;
    COLORREF bg;
    COLORREF panelBg;
    COLORREF inputBg;
    COLORREF border;
    COLORREF divider;
    COLORREF rowSelected;
    COLORREF rowHover;
    COLORREF dupBgA;
    COLORREF dupBgB;
    COLORREF dupBadgeBg;
    COLORREF dupBadgeText;
    COLORREF accent;
    COLORREF accentText;
    COLORREF textPrimary;
    COLORREF textSecondary;
    COLORREF textMuted;
    COLORREF badgeBg;
};

enum class CommandId {
    BellToggle,
    BellSettings,
    MoodToggle,
    VnToggle,
    QuickConvert,
    MacroTable,
    Settings,
    LaunchEverything
};

struct CommandItem {
    CommandId id;
    std::wstring cmd;
    std::wstring title;
    std::wstring subtitle;
};

struct WorkerRequest {
    bool quit = false;
    bool hasQuery = false;
    uint32_t querySeq = 0;
    std::wstring queryText;
    QuickSearchFilter filter = QuickSearchFilter::All;
    std::wstring pinnedVaultDir;

    bool hasPreview = false;
    uint32_t previewSeq = 0;
    std::wstring previewPath;
    bool previewIsFolder = false;

    std::vector<std::wstring> incRunCountPaths;
};

struct ResultPayload {
    uint32_t seq = 0;
    EverythingSearchResponse response;
};

struct PreviewPayload {
    uint32_t seq = 0;
    std::wstring fullPath;
    bool isFolder = false;
    EverythingItemDetails details;
    Gdiplus::Bitmap* bitmap = nullptr;
    std::wstring textSnippet;
};

struct PreviewState {
    bool loading = false;
    bool loaded = false;
    std::wstring fullPath;
    bool isFolder = false;
    EverythingItemDetails details;
    Gdiplus::Bitmap* bitmap = nullptr;
    std::wstring textSnippet;
};

struct FilterChipDef {
    QuickSearchFilter filter;
    const wchar_t* label;
};

constexpr FilterChipDef kFilterChips[] = {
    { QuickSearchFilter::All,        L"Tất cả" },
    { QuickSearchFilter::Folders,    L"Thư mục" },
    { QuickSearchFilter::Documents,  L"Tài liệu" },
    { QuickSearchFilter::Images,     L"Ảnh" },
    { QuickSearchFilter::Content,    L"Nội dung" },
    { QuickSearchFilter::Duplicates, L"Trùng lặp" },
};
constexpr int kFilterChipCount = static_cast<int>(sizeof(kFilterChips) / sizeof(kFilterChips[0]));

HINSTANCE g_hInst = nullptr;
HWND g_hwnd = nullptr;
HWND g_hEdit = nullptr;
WNDPROC g_origEditProc = nullptr;
bool g_initialized = false;
volatile LONG g_isActive = 0;
bool g_inContextMenu = false;

// GDI+ lifetime
ULONG_PTR g_gdiplusToken = 0;
bool g_gdiplusStarted = false;

// Worker thread state
HANDLE g_workerThread = nullptr;
HANDLE g_workerEvent = nullptr;
CRITICAL_SECTION g_workerCs;
WorkerRequest g_pendingReq;

// UI state (truy cập trên UI thread; g_latestSeq và g_previewSeq đọc/ghi atomic)
volatile LONG g_latestSeq = 0;
volatile LONG g_previewSeq = 0;
EverythingSearchResponse g_resp;
QuickSearchFilter g_activeFilter = QuickSearchFilter::All;
std::wstring g_pinnedVaultDir;
bool g_commandMode = false;
std::vector<CommandItem> g_commands;
PreviewState g_preview;

int g_selectedIdx = 0;
int g_scrollOffset = 0;
int g_hoverIdx = -1;
int g_hoverChip = -1;
bool g_hoverPreviewBtn = false;
RECT g_chipRects[kFilterChipCount] = {};
RECT g_previewBtnRect = {};
bool g_suppressEditChange = false;
std::wstring g_statusFlash;
DWORD g_dpi = 96;
int g_windowWidth = 0;
int g_windowHeight = 0;
bool g_resizing = false;
RECT g_maximizeRect = {};
ThemeColors g_theme;

HFONT g_fontInput = nullptr;
HFONT g_fontTitle = nullptr;
HFONT g_fontSub = nullptr;
HFONT g_fontMeta = nullptr;
HFONT g_fontMono = nullptr;
HBRUSH g_inputBrush = nullptr;

std::unordered_map<std::wstring, HICON> g_iconCache;

int Scale(int px) {
    return MulDiv(px, static_cast<int>(g_dpi), 96);
}

int GetHeaderHeight()    { return Scale(54); }
int GetFilterBarHeight() { return Scale(34); }
int GetRowHeight()       { return Scale(48); }
int GetFooterHeight()    { return Scale(28); }
int GetListWidth(int width) {
    return vQuickSearchPreview ? width - std::min(width / 2, std::max(Scale(230), width / 3)) : width;
}

int GetVisibleRows(HWND hwnd) {
    RECT rect = {};
    GetClientRect(hwnd, &rect);
    const int listHeight = rect.bottom - GetHeaderHeight() - GetFilterBarHeight() - GetFooterHeight();
    return std::max(1, listHeight / GetRowHeight());
}

int GetDefaultWidth() { return Scale(vQuickSearchPreview ? 1020 : 680); }

std::wstring ToLower(const std::wstring& s) {
    std::wstring out = s;
    for (wchar_t& ch : out) {
        ch = static_cast<wchar_t>(std::towlower(ch));
    }
    return out;
}

std::wstring TrimLeftCopy(const std::wstring& s) {
    size_t i = 0;
    while (i < s.size() && (s[i] == L' ' || s[i] == L'\t' || s[i] == L'\r' || s[i] == L'\n')) {
        ++i;
    }
    return s.substr(i);
}

std::wstring TrimCopy(const std::wstring& s) {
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

std::wstring GetFileExtensionLower(const std::wstring& nameOrPath) {
    size_t slash = nameOrPath.find_last_of(L"\\/");
    size_t dot = nameOrPath.find_last_of(L'.');
    if (dot == std::wstring::npos) return L"";
    if (slash != std::wstring::npos && dot < slash) return L"";
    return ToLower(nameOrPath.substr(dot));
}

bool IsImageExtension(const std::wstring& ext) {
    return ext == L".png" || ext == L".jpg" || ext == L".jpeg" ||
           ext == L".bmp" || ext == L".gif" || ext == L".tif" || ext == L".tiff" || ext == L".ico";
}

bool IsArchiveOrOfficeExtension(const std::wstring& ext) {
    return ext == L".zip" || ext == L".jar" || ext == L".apk" || ext == L".epub" || ext == L".cbz" ||
           ext == L".docx" || ext == L".xlsx" || ext == L".pptx" ||
           ext == L".odt" || ext == L".ods" || ext == L".odp";
}

RECT ComputeMaximizeBtnRect(int width, int headerH) {
    return { width - Scale(46), Scale(9), width - Scale(7), headerH - Scale(9) };
}

std::wstring LoadPinnedVaultDir() {
    HKEY hKey = nullptr;
    if (RegOpenKeyExW(HKEY_CURRENT_USER, L"SOFTWARE\\TuyenMai\\OpenKey", 0, KEY_READ, &hKey) == ERROR_SUCCESS) {
        wchar_t buf[MAX_PATH * 2] = {};
        DWORD type = 0;
        DWORD bytes = sizeof(buf);
        LONG rc = RegQueryValueExW(hKey, L"vQuickSearchPinnedDir", nullptr, &type, reinterpret_cast<LPBYTE>(buf), &bytes);
        RegCloseKey(hKey);
        if (rc == ERROR_SUCCESS && (type == REG_SZ || type == REG_EXPAND_SZ)) {
            std::wstring val = TrimCopy(buf);
            if (!val.empty()) {
                return val;
            }
        }
    }

    const wchar_t* kDefaultVault = L"E:\\Antigravity\\HungBeo-Vault";
    DWORD attr = GetFileAttributesW(kDefaultVault);
    if (attr != INVALID_FILE_ATTRIBUTES && (attr & FILE_ATTRIBUTE_DIRECTORY)) {
        return kDefaultVault;
    }
    return L"";
}

bool ReadSystemDarkTheme() {
    HKEY hKey = nullptr;
    DWORD value = 1; // 1 = light, 0 = dark
    DWORD size = sizeof(value);
    if (RegOpenKeyExW(HKEY_CURRENT_USER,
            L"Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
            0, KEY_READ, &hKey) == ERROR_SUCCESS) {
        RegQueryValueExW(hKey, L"AppsUseLightTheme", nullptr, nullptr, reinterpret_cast<LPBYTE>(&value), &size);
        RegCloseKey(hKey);
    }
    return value == 0;
}

void UpdateTheme() {
    bool dark = ReadSystemDarkTheme();
    if (dark) {
        g_theme = {
            true,
            RGB(30, 31, 36),    // bg
            RGB(25, 26, 31),    // panelBg
            RGB(38, 40, 47),    // inputBg
            RGB(54, 58, 68),    // border
            RGB(48, 51, 60),    // divider
            RGB(40, 62, 58),    // rowSelected
            RGB(42, 45, 54),    // rowHover
            RGB(46, 42, 32),    // dupBgA
            RGB(39, 36, 30),    // dupBgB
            RGB(92, 68, 28),    // dupBadgeBg
            RGB(253, 224, 138), // dupBadgeText
            RGB(58, 168, 150),  // accent
            RGB(255, 255, 255), // accentText
            RGB(243, 244, 246), // textPrimary
            RGB(165, 173, 186), // textSecondary
            RGB(122, 130, 144), // textMuted
            RGB(47, 50, 59)     // badgeBg
        };
    } else {
        g_theme = {
            false,
            RGB(255, 255, 255), // bg
            RGB(248, 250, 249), // panelBg
            RGB(244, 246, 245), // inputBg
            RGB(209, 213, 219), // border
            RGB(229, 231, 235), // divider
            RGB(229, 244, 240), // rowSelected
            RGB(243, 244, 246), // rowHover
            RGB(254, 249, 235), // dupBgA
            RGB(253, 244, 224), // dupBgB
            RGB(253, 230, 138), // dupBadgeBg
            RGB(146, 64, 14),   // dupBadgeText
            RGB(45, 125, 111),  // accent
            RGB(255, 255, 255), // accentText
            RGB(17, 24, 39),    // textPrimary
            RGB(107, 114, 128), // textSecondary
            RGB(130, 138, 150), // textMuted
            RGB(232, 236, 235)  // badgeBg
        };
    }

    if (g_inputBrush) {
        DeleteObject(g_inputBrush);
        g_inputBrush = nullptr;
    }
    g_inputBrush = CreateSolidBrush(g_theme.inputBg);
}

void ApplyDwmAttributes(HWND hwnd) {
    HMODULE hDwm = LoadLibraryW(L"dwmapi.dll");
    if (!hDwm) return;

    typedef HRESULT(WINAPI* PFN_DwmSetWindowAttribute)(HWND, DWORD, LPCVOID, DWORD);
    auto pfnSetAttr = reinterpret_cast<PFN_DwmSetWindowAttribute>(
        GetProcAddress(hDwm, "DwmSetWindowAttribute"));
    if (pfnSetAttr) {
        DWORD cornerPref = 2; // DWMWCP_ROUND
        pfnSetAttr(hwnd, 33, &cornerPref, sizeof(cornerPref));
        BOOL darkMode = g_theme.isDark ? TRUE : FALSE;
        pfnSetAttr(hwnd, 20, &darkMode, sizeof(darkMode));
        COLORREF borderCol = g_theme.border;
        pfnSetAttr(hwnd, 34, &borderCol, sizeof(borderCol));
    }
    FreeLibrary(hDwm);
}

void RebuildFonts() {
    if (g_fontInput) DeleteObject(g_fontInput);
    if (g_fontTitle) DeleteObject(g_fontTitle);
    if (g_fontSub) DeleteObject(g_fontSub);
    if (g_fontMeta) DeleteObject(g_fontMeta);
    if (g_fontMono) DeleteObject(g_fontMono);

    g_fontInput = CreateFontW(-Scale(18), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
        DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
        DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
    g_fontTitle = CreateFontW(-Scale(14), 0, 0, 0, FW_SEMIBOLD, FALSE, FALSE, FALSE,
        DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
        DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
    g_fontSub = CreateFontW(-Scale(12), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
        DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
        DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
    g_fontMeta = CreateFontW(-Scale(11), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
        DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
        DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
    g_fontMono = CreateFontW(-Scale(11), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
        DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
        FIXED_PITCH | FF_MODERN, L"Consolas");

    if (g_hEdit && g_fontInput) {
        SendMessageW(g_hEdit, WM_SETFONT, reinterpret_cast<WPARAM>(g_fontInput), TRUE);
    }
}

void ClearIconCache() {
    for (auto& kv : g_iconCache) {
        if (kv.second) DestroyIcon(kv.second);
    }
    g_iconCache.clear();
}

void ClearPreviewState() {
    g_preview.loading = false;
    g_preview.loaded = false;
    g_preview.fullPath.clear();
    g_preview.isFolder = false;
    g_preview.details = EverythingItemDetails{};
    if (g_preview.bitmap) {
        delete g_preview.bitmap;
        g_preview.bitmap = nullptr;
    }
    g_preview.textSnippet.clear();
}

HICON GetIconForItem(const EverythingResultItem& item) {
    if (item.isFolder) {
        auto it = g_iconCache.find(L"<DIR>");
        if (it != g_iconCache.end()) return it->second;
        SHFILEINFOW sfi = {};
        SHGetFileInfoW(L"folder", FILE_ATTRIBUTE_DIRECTORY, &sfi, sizeof(sfi),
            SHGFI_ICON | SHGFI_SMALLICON | SHGFI_USEFILEATTRIBUTES);
        g_iconCache[L"<DIR>"] = sfi.hIcon;
        return sfi.hIcon;
    }

    std::wstring ext = GetFileExtensionLower(item.name);
    bool uniquePerFile = (ext == L".exe" || ext == L".lnk" || ext == L".ico" || ext == L".url");
    std::wstring key = uniquePerFile ? ToLower(item.fullPath) : (ext.empty() ? L"<NONE>" : ext);

    auto it = g_iconCache.find(key);
    if (it != g_iconCache.end()) return it->second;

    if (g_iconCache.size() > 512) {
        ClearIconCache();
    }

    SHFILEINFOW sfi = {};
    if (uniquePerFile) {
        SHGetFileInfoW(item.fullPath.c_str(), 0, &sfi, sizeof(sfi),
            SHGFI_ICON | SHGFI_SMALLICON);
    }
    if (!sfi.hIcon) {
        const wchar_t* sample = ext.empty() ? L"file" : item.name.c_str();
        SHGetFileInfoW(sample, FILE_ATTRIBUTE_NORMAL, &sfi, sizeof(sfi),
            SHGFI_ICON | SHGFI_SMALLICON | SHGFI_USEFILEATTRIBUTES);
    }
    g_iconCache[key] = sfi.hIcon;
    return sfi.hIcon;
}

std::wstring FormatSizeValue(uint64_t size, bool isFolder) {
    if (isFolder && size == UINT64_MAX) return L"Thư mục";
    if (size == UINT64_MAX) return L"";

    wchar_t buf[64];
    double val = static_cast<double>(size);
    if (size < 1024ULL) {
        wsprintfW(buf, L"%lu B", static_cast<unsigned long>(size));
    } else if (size < 1024ULL * 1024ULL) {
        swprintf_s(buf, L"%.0f KB", val / 1024.0);
    } else if (size < 1024ULL * 1024ULL * 1024ULL) {
        swprintf_s(buf, L"%.1f MB", val / (1024.0 * 1024.0));
    } else {
        swprintf_s(buf, L"%.2f GB", val / (1024.0 * 1024.0 * 1024.0));
    }
    return buf;
}

std::wstring FormatSize(const EverythingResultItem& item) {
    return FormatSizeValue(item.size, item.isFolder);
}

std::wstring FormatFileTime(uint64_t ft64) {
    if (ft64 == 0) return L"";
    FILETIME ft, localFt;
    ft.dwLowDateTime = static_cast<DWORD>(ft64 & 0xFFFFFFFFULL);
    ft.dwHighDateTime = static_cast<DWORD>(ft64 >> 32);
    if (!FileTimeToLocalFileTime(&ft, &localFt)) return L"";
    SYSTEMTIME st;
    if (!FileTimeToSystemTime(&localFt, &st)) return L"";
    wchar_t buf[32];
    wsprintfW(buf, L"%02u/%02u/%04u %02u:%02u",
        st.wDay, st.wMonth, st.wYear, st.wHour, st.wMinute);
    return buf;
}

std::wstring FormatDurationTicks(uint64_t ticks100ns) {
    if (ticks100ns == 0) return L"";
    uint64_t totalSec = ticks100ns / 10000000ULL;
    uint64_t mins = totalSec / 60ULL;
    uint64_t secs = totalSec % 60ULL;
    wchar_t buf[32];
    wsprintfW(buf, L"%02llu:%02llu", static_cast<unsigned long long>(mins), static_cast<unsigned long long>(secs));
    return buf;
}

int GetCurrentItemCount() {
    if (g_commandMode) {
        return static_cast<int>(g_commands.size());
    }
    if (g_resp.status == EverythingSearchStatus::Ok) {
        return static_cast<int>(g_resp.items.size());
    }
    return 0;
}

int GetDisplayRowsCount() {
    int n = GetCurrentItemCount();
    int rows = (n <= 0) ? 1 : ((n < MAX_VISIBLE_ROWS) ? n : MAX_VISIBLE_ROWS);
    if (vQuickSearchPreview && rows < 7) {
        rows = 7; // Đủ chiều cao cho Preview Pane + metadata card không bị ép bẹt
    }
    return rows;
}

void LayoutSearchField(HWND hwnd) {
    if (!g_hEdit) return;
    RECT rect = {};
    GetClientRect(hwnd, &rect);
    const int editH = Scale(26);
    MoveWindow(g_hEdit, Scale(46), (GetHeaderHeight() - editH) / 2,
        std::max(1, static_cast<int>(rect.right) - Scale(100)), editH, TRUE);
}

void UpdateWindowLayout() {
    if (!g_hwnd || IsZoomed(g_hwnd)) return;

    POINT cursor = {};
    GetCursorPos(&cursor);
    const bool visible = IsWindowVisible(g_hwnd) != FALSE;
    const HMONITOR monitor = visible ? MonitorFromWindow(g_hwnd, MONITOR_DEFAULTTONEAREST) :
        MonitorFromPoint(cursor, MONITOR_DEFAULTTONEAREST);
    MONITORINFO info = {};
    info.cbSize = sizeof(info);
    if (!GetMonitorInfoW(monitor, &info)) return;
    const RECT& work = info.rcWork;
    const int workWidth = work.right - work.left;
    const int workHeight = work.bottom - work.top;
    const int rows = GetDisplayRowsCount();
    RECT frame = {0, 0, GetDefaultWidth(),
        GetHeaderHeight() + GetFilterBarHeight() + rows * GetRowHeight() + GetFooterHeight()};
    AdjustWindowRectEx(&frame, GetWindowLongW(g_hwnd, GWL_STYLE), FALSE,
        GetWindowLongW(g_hwnd, GWL_EXSTYLE));
    const int width = std::min<int>(workWidth, g_windowWidth > 0 ? Scale(g_windowWidth) : static_cast<int>(frame.right - frame.left));
    const int height = std::min<int>(workHeight, g_windowHeight > 0 ? Scale(g_windowHeight) : static_cast<int>(frame.bottom - frame.top));

    RECT current = {};
    GetWindowRect(g_hwnd, &current);
    const int preferredX = visible ? current.left : work.left + (workWidth - width) / 2;
    const int preferredY = visible ? current.top : work.top + (workHeight * 15) / 100;
    const int x = std::max(static_cast<int>(work.left), std::min(preferredX, static_cast<int>(work.right) - width));
    const int y = std::max(static_cast<int>(work.top), std::min(preferredY, static_cast<int>(work.bottom) - height));
    SetWindowPos(g_hwnd, nullptr, x, y, width, height, SWP_NOACTIVATE | SWP_NOZORDER);
    LayoutSearchField(g_hwnd);
}

void ToggleMaximize(HWND hwnd) {
    ShowWindow(hwnd, IsZoomed(hwnd) ? SW_RESTORE : SW_MAXIMIZE);
    if (g_hEdit) SetFocus(g_hEdit);
}

void QueuePreviewLoadNow() {
    if (!vQuickSearchPreview || g_commandMode ||
        g_resp.status != EverythingSearchStatus::Ok ||
        g_selectedIdx < 0 || g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        return;
    }

    const EverythingResultItem& item = g_resp.items[g_selectedIdx];
    if (g_preview.loaded && g_preview.fullPath == item.fullPath) {
        return;
    }

    uint32_t seq = static_cast<uint32_t>(InterlockedIncrement(&g_previewSeq));
    g_preview.loading = true;
    g_preview.loaded = false;
    g_preview.fullPath = item.fullPath;
    g_preview.isFolder = item.isFolder;
    g_preview.details = EverythingItemDetails{};
    if (g_preview.bitmap) {
        delete g_preview.bitmap;
        g_preview.bitmap = nullptr;
    }
    g_preview.textSnippet.clear();

    EnterCriticalSection(&g_workerCs);
    g_pendingReq.hasPreview = true;
    g_pendingReq.previewSeq = seq;
    g_pendingReq.previewPath = item.fullPath;
    g_pendingReq.previewIsFolder = item.isFolder;
    LeaveCriticalSection(&g_workerCs);
    SetEvent(g_workerEvent);
    InvalidateRect(g_hwnd, nullptr, FALSE);
}

void SchedulePreviewLoad(bool immediate) {
    if (!g_hwnd) return;
    KillTimer(g_hwnd, TIMER_PREVIEW);

    if (!vQuickSearchPreview || g_commandMode ||
        g_resp.status != EverythingSearchStatus::Ok ||
        g_selectedIdx < 0 || g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        InterlockedIncrement(&g_previewSeq);
        ClearPreviewState();
        return;
    }

    const EverythingResultItem& item = g_resp.items[g_selectedIdx];
    if (g_preview.loaded && g_preview.fullPath == item.fullPath) {
        return;
    }

    if (immediate) {
        QueuePreviewLoadNow();
    } else {
        InterlockedIncrement(&g_previewSeq);
        ClearPreviewState();
        g_preview.loading = true;
        g_preview.fullPath = item.fullPath;
        g_preview.isFolder = item.isFolder;
        SetTimer(g_hwnd, TIMER_PREVIEW, PREVIEW_DEBOUNCE_MS, nullptr);
    }
}

std::vector<CommandItem> BuildAllCommands() {
    std::vector<CommandItem> cmds;

    wchar_t bellSub[128];
    if (vBell) {
        wsprintfW(bellSub, L"Trạng thái: Đang BẬT (nhắc mỗi %d phút, %02d:00-%02d:00)", vBellInterval, vBellFrom, vBellTo);
    } else {
        wsprintfW(bellSub, L"Trạng thái: Đang TẮT · Nhấn Enter để bật");
    }
    cmds.push_back({ CommandId::BellToggle, L">bell", L"Bật / tắt Chuông tỉnh thức", bellSub });
    cmds.push_back({ CommandId::BellSettings, L">bell settings", L"Cài đặt Chuông tỉnh thức", L"Chỉnh khoảng phút nhắc và khung giờ hoạt động" });

    cmds.push_back({
        CommandId::MoodToggle,
        L">mood",
        L"Bật / tắt Nhắc tâm cảm xúc",
        vMoodWatch ? L"Trạng thái: Đang BẬT · Nhấn Enter để tắt" : L"Trạng thái: Đang TẮT · Nhấn Enter để bật"
    });

    cmds.push_back({
        CommandId::VnToggle,
        L">vn",
        L"Bật / tắt gõ Tiếng Việt",
        vLanguage ? L"Trạng thái: Đang BẬT (Tiếng Việt)" : L"Trạng thái: Đang TẮT (English)"
    });

    cmds.push_back({ CommandId::QuickConvert, L">conv", L"Chuyển mã nhanh clipboard", L"Đổi bảng mã / kiểu chữ cho đoạn text đang copy" });
    cmds.push_back({ CommandId::MacroTable, L">macro", L"Mở bảng gõ tắt", L"Xem và sửa danh sách phím tắt gõ nhanh (Macro)" });
    cmds.push_back({ CommandId::Settings, L">settings", L"Mở bảng điều khiển MindfulKey", L"Mở cửa sổ cấu hình chính của MindfulKey" });
    cmds.push_back({ CommandId::LaunchEverything, L">everything", L"Khởi động Everything 1.5", L"Mở Everything nền (-startup) để bật IPC tìm kiếm" });

    return cmds;
}

bool RefreshCommandMode(const std::wstring& rawText) {
    std::wstring leftTrimmed = TrimLeftCopy(rawText);
    if (leftTrimmed.empty() || leftTrimmed[0] != L'>') {
        if (g_commandMode) {
            g_commandMode = false;
            g_commands.clear();
        }
        return false;
    }

    g_commandMode = true;
    InterlockedIncrement(&g_latestSeq); // Hủy kết quả Everything cũ đang chạy dở
    InterlockedIncrement(&g_previewSeq);
    KillTimer(g_hwnd, TIMER_DEBOUNCE);
    KillTimer(g_hwnd, TIMER_PREVIEW);
    ClearPreviewState();

    std::wstring needle = ToLower(TrimCopy(leftTrimmed.substr(1)));
    std::vector<CommandItem> all = BuildAllCommands();
    g_commands.clear();
    for (auto& c : all) {
        if (needle.empty()) {
            g_commands.push_back(std::move(c));
            continue;
        }
        std::wstring cmdNoPrefix = (c.cmd.size() > 1) ? ToLower(c.cmd.substr(1)) : L"";
        if (ToLower(c.cmd).find(needle) != std::wstring::npos ||
            cmdNoPrefix.find(needle) != std::wstring::npos ||
            ToLower(c.title).find(needle) != std::wstring::npos ||
            ToLower(c.subtitle).find(needle) != std::wstring::npos) {
            g_commands.push_back(std::move(c));
        }
    }

    g_selectedIdx = 0;
    g_scrollOffset = 0;
    g_hoverIdx = -1;
    UpdateWindowLayout();
    InvalidateRect(g_hwnd, nullptr, FALSE);
    return true;
}

void QueueSearch(const std::wstring& text) {
    if (RefreshCommandMode(text)) {
        return;
    }

    uint32_t seq = static_cast<uint32_t>(InterlockedIncrement(&g_latestSeq));
    EnterCriticalSection(&g_workerCs);
    g_pendingReq.hasQuery = true;
    g_pendingReq.querySeq = seq;
    g_pendingReq.queryText = text;
    g_pendingReq.filter = g_activeFilter;
    g_pendingReq.pinnedVaultDir = g_pinnedVaultDir;
    LeaveCriticalSection(&g_workerCs);
    SetEvent(g_workerEvent);
}

void QueueIncRunCount(const std::wstring& fullPath) {
    if (fullPath.empty()) return;
    EnterCriticalSection(&g_workerCs);
    g_pendingReq.incRunCountPaths.push_back(fullPath);
    LeaveCriticalSection(&g_workerCs);
    SetEvent(g_workerEvent);
}

void HideQuickSearch() {
    if (!g_hwnd) return;
    KillTimer(g_hwnd, TIMER_DEBOUNCE);
    KillTimer(g_hwnd, TIMER_REQUERY);
    KillTimer(g_hwnd, TIMER_PREVIEW);
    InterlockedIncrement(&g_previewSeq);
    g_inContextMenu = false;
    InterlockedExchange(&g_isActive, 0);
    ShowWindow(g_hwnd, SW_HIDE);
}

void ShowFlashStatus(const std::wstring& msg) {
    g_statusFlash = msg;
    KillTimer(g_hwnd, TIMER_FLASH);
    SetTimer(g_hwnd, TIMER_FLASH, 1800, nullptr);
    InvalidateRect(g_hwnd, nullptr, FALSE);
}

bool CopyTextToClipboard(const std::wstring& text) {
    if (!OpenClipboard(g_hwnd)) return false;
    EmptyClipboard();
    size_t bytes = (text.size() + 1) * sizeof(wchar_t);
    HGLOBAL hMem = GlobalAlloc(GMEM_MOVEABLE, bytes);
    if (!hMem) {
        CloseClipboard();
        return false;
    }
    void* ptr = GlobalLock(hMem);
    if (ptr) {
        memcpy(ptr, text.c_str(), bytes);
        GlobalUnlock(hMem);
        SetClipboardData(CF_UNICODETEXT, hMem);
    } else {
        GlobalFree(hMem);
    }
    CloseClipboard();
    return true;
}

bool CopyFileDropToClipboard(const std::wstring& fullPath) {
    if (fullPath.empty()) return false;
    if (!OpenClipboard(g_hwnd)) return false;
    EmptyClipboard();

    // DROPFILES header + wide string + double NUL terminator
    size_t pathChars = fullPath.size() + 2;
    size_t totalBytes = sizeof(DROPFILES) + pathChars * sizeof(wchar_t);
    HGLOBAL hMem = GlobalAlloc(GMEM_MOVEABLE | GMEM_ZEROINIT, totalBytes);
    if (!hMem) {
        CloseClipboard();
        return false;
    }
    void* ptr = GlobalLock(hMem);
    if (!ptr) {
        GlobalFree(hMem);
        CloseClipboard();
        return false;
    }

    DROPFILES* df = reinterpret_cast<DROPFILES*>(ptr);
    df->pFiles = sizeof(DROPFILES);
    df->pt.x = 0;
    df->pt.y = 0;
    df->fNC = FALSE;
    df->fWide = TRUE;

    wchar_t* dst = reinterpret_cast<wchar_t*>(reinterpret_cast<BYTE*>(ptr) + sizeof(DROPFILES));
    memcpy(dst, fullPath.c_str(), fullPath.size() * sizeof(wchar_t));
    GlobalUnlock(hMem);

    if (!SetClipboardData(CF_HDROP, hMem)) {
        GlobalFree(hMem);
        CloseClipboard();
        return false;
    }
    CloseClipboard();
    return true;
}

void OpenTerminalAtDir(const EverythingResultItem& item) {
    std::wstring dir = item.isFolder ? item.fullPath : item.path;
    if (dir.empty() && !item.fullPath.empty()) {
        size_t slash = item.fullPath.find_last_of(L"\\/");
        if (slash != std::wstring::npos) {
            dir = item.fullPath.substr(0, slash);
        }
    }
    if (dir.empty()) return;

    while (dir.size() > 3 && (dir.back() == L'\\' || dir.back() == L'/')) {
        dir.pop_back();
    }

    HideQuickSearch();

    // Lưu ý tránh dấu \" ở ổ gốc kiểu "C:\" trong Windows CommandLine parser
    std::wstring wtArg;
    if (dir.size() == 3 && dir[1] == L':' && (dir[2] == L'\\' || dir[2] == L'/')) {
        wtArg = L"-d " + dir;
    } else {
        wtArg = L"-d \"" + dir + L"\"";
    }

    HINSTANCE hWt = ShellExecuteW(nullptr, L"open", L"wt.exe", wtArg.c_str(), dir.c_str(), SW_SHOWNORMAL);
    if (reinterpret_cast<INT_PTR>(hWt) <= 32) {
        std::wstring escaped;
        escaped.reserve(dir.size());
        for (wchar_t ch : dir) {
            if (ch == L'\'') escaped += L"''";
            else escaped.push_back(ch);
        }
        std::wstring psArg = L"-NoExit -Command \"Set-Location -LiteralPath '" + escaped + L"'\"";
        ShellExecuteW(nullptr, L"open", L"powershell.exe", psArg.c_str(), dir.c_str(), SW_SHOWNORMAL);
    }
}

void ExecuteSelectedCommand() {
    if (!g_commandMode || g_selectedIdx < 0 || g_selectedIdx >= static_cast<int>(g_commands.size())) {
        return;
    }

    CommandId id = g_commands[g_selectedIdx].id;
    switch (id) {
    case CommandId::BellToggle:
        APP_SET_DATA(vBell, vBell ? 0 : 1);
        Bell_ApplySettings();
        SystemTrayHelper::updateData();
        HideQuickSearch();
        break;

    case CommandId::BellSettings:
        HideQuickSearch();
        Bell_ShowSettings(nullptr);
        break;

    case CommandId::MoodToggle:
        MoodWatch_Toggle();
        SystemTrayHelper::updateData();
        HideQuickSearch();
        break;

    case CommandId::VnToggle:
        if (auto* app = AppDelegate::getInstance()) {
            app->onToggleVietnamese();
        }
        SystemTrayHelper::updateData();
        HideQuickSearch();
        break;

    case CommandId::QuickConvert:
        HideQuickSearch();
        if (auto* app = AppDelegate::getInstance()) {
            app->onQuickConvert();
        }
        break;

    case CommandId::MacroTable:
        HideQuickSearch();
        if (auto* app = AppDelegate::getInstance()) {
            app->onMacroTable();
        }
        break;

    case CommandId::Settings:
        HideQuickSearch();
        if (auto* app = AppDelegate::getInstance()) {
            app->onControlPanel();
        }
        break;

    case CommandId::LaunchEverything:
        if (EverythingClient::TryLaunchEverything()) {
            HideQuickSearch();
        } else {
            ShowFlashStatus(L"Không tìm thấy Everything.exe ở thư mục mặc định.");
        }
        break;
    }
}

void OpenSelected(bool openParentFolder) {
    if (g_commandMode) {
        ExecuteSelectedCommand();
        return;
    }

    if (g_resp.status == EverythingSearchStatus::NotRunning) {
        if (!openParentFolder) {
            if (EverythingClient::TryLaunchEverything()) {
                ShowFlashStatus(L"Đang khởi động Everything 1.5...");
                SetTimer(g_hwnd, TIMER_REQUERY, 1200, nullptr);
            } else {
                ShowFlashStatus(L"Không tìm thấy Everything.exe ở thư mục mặc định.");
            }
        }
        return;
    }

    if (g_resp.status != EverythingSearchStatus::Ok || g_selectedIdx < 0 ||
        g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        return;
    }

    const EverythingResultItem item = g_resp.items[g_selectedIdx];
    HideQuickSearch();

    if (openParentFolder) {
        std::wstring param = L"/select,\"" + item.fullPath + L"\"";
        ShellExecuteW(nullptr, L"open", L"explorer.exe", param.c_str(), nullptr, SW_SHOWNORMAL);
    } else {
        const wchar_t* workDir = item.path.empty() ? nullptr : item.path.c_str();
        ShellExecuteW(nullptr, L"open", item.fullPath.c_str(), nullptr, workDir, SW_SHOWNORMAL);
        QueueIncRunCount(item.fullPath);
    }
}

void ShowActionMenuAt(int screenX, int screenY) {
    if (g_commandMode || g_resp.status != EverythingSearchStatus::Ok ||
        g_selectedIdx < 0 || g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        return;
    }

    HMENU hMenu = CreatePopupMenu();
    if (!hMenu) return;

    AppendMenuW(hMenu, MF_STRING, IDM_ACT_OPEN, L"Mở (Enter)");
    AppendMenuW(hMenu, MF_STRING, IDM_ACT_OPEN_FOLDER, L"Mở thư mục chứa file (Ctrl + Enter)");
    AppendMenuW(hMenu, MF_SEPARATOR, 0, nullptr);
    AppendMenuW(hMenu, MF_STRING, IDM_ACT_COPY_FILE, L"Copy file (dán Zalo / Mail / Explorer) (Ctrl + Shift + C)");
    AppendMenuW(hMenu, MF_STRING, IDM_ACT_COPY_PATH, L"Copy đường dẫn (Ctrl + C)");
    AppendMenuW(hMenu, MF_SEPARATOR, 0, nullptr);
    AppendMenuW(hMenu, MF_STRING, IDM_ACT_OPEN_TERMINAL, L"Mở Terminal tại thư mục");

    g_inContextMenu = true;
    UINT cmd = TrackPopupMenu(
        hMenu,
        TPM_RETURNCMD | TPM_RIGHTBUTTON | TPM_NONOTIFY,
        screenX, screenY, 0, g_hwnd, nullptr);
    g_inContextMenu = false;
    DestroyMenu(hMenu);

    if (cmd == 0) {
        if (GetForegroundWindow() == g_hwnd || GetActiveWindow() == g_hwnd) {
            if (g_hEdit) SetFocus(g_hEdit);
        } else {
            HideQuickSearch();
        }
        return;
    }

    if (g_selectedIdx < 0 || g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        return;
    }
    const EverythingResultItem item = g_resp.items[g_selectedIdx];

    switch (cmd) {
    case IDM_ACT_OPEN:
        OpenSelected(false);
        break;
    case IDM_ACT_OPEN_FOLDER:
        OpenSelected(true);
        break;
    case IDM_ACT_COPY_FILE:
        if (CopyFileDropToClipboard(item.fullPath)) {
            ShowFlashStatus(L"Đã copy file (dán Zalo / Mail / Explorer)!");
        }
        if (g_hEdit) SetFocus(g_hEdit);
        break;
    case IDM_ACT_COPY_PATH:
        if (CopyTextToClipboard(item.fullPath)) {
            ShowFlashStatus(L"Đã copy đường dẫn!");
        }
        if (g_hEdit) SetFocus(g_hEdit);
        break;
    case IDM_ACT_OPEN_TERMINAL:
        OpenTerminalAtDir(item);
        break;
    }
}

void EnsureSelectionVisible() {
    int n = GetCurrentItemCount();
    if (n <= 0) {
        g_selectedIdx = 0;
        g_scrollOffset = 0;
        return;
    }
    if (g_selectedIdx < 0) g_selectedIdx = 0;
    if (g_selectedIdx >= n) g_selectedIdx = n - 1;

    const int visibleRows = GetVisibleRows(g_hwnd);
    if (g_selectedIdx < g_scrollOffset) {
        g_scrollOffset = g_selectedIdx;
    } else if (g_selectedIdx >= g_scrollOffset + visibleRows) {
        g_scrollOffset = g_selectedIdx - visibleRows + 1;
    }
    int maxScroll = std::max(0, n - GetVisibleRows(g_hwnd));
    if (g_scrollOffset > maxScroll) g_scrollOffset = maxScroll;
    if (g_scrollOffset < 0) g_scrollOffset = 0;
}

void MoveSelection(int delta) {
    int n = GetCurrentItemCount();
    if (n <= 0) return;
    int next = g_selectedIdx + delta;
    if (next < 0) next = 0;
    if (next >= n) next = n - 1;
    if (next != g_selectedIdx) {
        g_selectedIdx = next;
        EnsureSelectionVisible();
        SchedulePreviewLoad(false);
        InvalidateRect(g_hwnd, nullptr, FALSE);
    }
}

std::wstring GetEditText() {
    if (!g_hEdit) return L"";
    int len = GetWindowTextLengthW(g_hEdit);
    if (len <= 0) return L"";
    std::wstring buf(static_cast<size_t>(len) + 1, L'\0');
    GetWindowTextW(g_hEdit, &buf[0], len + 1);
    buf.resize(static_cast<size_t>(len));
    return buf;
}

void ForceForeground(HWND hwnd) {
    HWND fg = GetForegroundWindow();
    if (fg == hwnd) return;
    DWORD fgTid = fg ? GetWindowThreadProcessId(fg, nullptr) : 0;
    DWORD myTid = GetCurrentThreadId();
    bool attached = false;
    if (fgTid && fgTid != myTid) {
        attached = AttachThreadInput(fgTid, myTid, TRUE) != FALSE;
    }
    BringWindowToTop(hwnd);
    SetForegroundWindow(hwnd);
    if (attached) {
        AttachThreadInput(fgTid, myTid, FALSE);
    }
}

void TogglePreviewPane() {
    APP_SET_DATA(vQuickSearchPreview, vQuickSearchPreview ? 0 : 1);
    UpdateWindowLayout();
    if (vQuickSearchPreview) {
        SchedulePreviewLoad(true);
    } else {
        InterlockedIncrement(&g_previewSeq);
        KillTimer(g_hwnd, TIMER_PREVIEW);
        ClearPreviewState();
    }
    InvalidateRect(g_hwnd, nullptr, TRUE);
}

void CycleFilter(int delta) {
    int cur = static_cast<int>(g_activeFilter);
    int next = (cur + delta + kFilterChipCount) % kFilterChipCount;
    g_activeFilter = kFilterChips[next].filter;
    if (!g_commandMode) {
        QueueSearch(GetEditText());
    }
    InvalidateRect(g_hwnd, nullptr, FALSE);
}

void ShowQuickSearchInternal() {
    if (!g_hwnd) return;
    g_pinnedVaultDir = LoadPinnedVaultDir();
    UpdateTheme();
    ApplyDwmAttributes(g_hwnd);
    UpdateWindowLayout();

    InterlockedExchange(&g_isActive, 1);
    ShowWindow(g_hwnd, SW_SHOW);
    ForceForeground(g_hwnd);
    if (g_hEdit) {
        SetFocus(g_hEdit);
        SendMessageW(g_hEdit, EM_SETSEL, 0, -1);
        InvalidateRect(g_hEdit, nullptr, TRUE);
    }
    g_hoverIdx = -1;
    g_hoverChip = -1;
    g_hoverPreviewBtn = false;
    g_statusFlash.clear();
    QueueSearch(GetEditText());
    InvalidateRect(g_hwnd, nullptr, TRUE);
}

void DrawSearchIcon(HDC hdc, int cx, int cy, int r, COLORREF col) {
    HPEN pen = CreatePen(PS_SOLID, std::max(2, Scale(2)), col);
    HGDIOBJ oldPen = SelectObject(hdc, pen);
    HGDIOBJ oldBrush = SelectObject(hdc, GetStockObject(NULL_BRUSH));
    Ellipse(hdc, cx - r, cy - r, cx + r, cy + r);
    int hx1 = cx + (r * 7) / 10;
    int hy1 = cy + (r * 7) / 10;
    int hx2 = cx + r + Scale(5);
    int hy2 = cy + r + Scale(5);
    MoveToEx(hdc, hx1, hy1, nullptr);
    LineTo(hdc, hx2, hy2);
    SelectObject(hdc, oldBrush);
    SelectObject(hdc, oldPen);
    DeleteObject(pen);
}

void DrawRoundedPill(HDC hdc, const RECT& r, int radius, COLORREF fillCol, COLORREF borderCol, bool drawBorder) {
    HBRUSH br = CreateSolidBrush(fillCol);
    HPEN pen = drawBorder ? CreatePen(PS_SOLID, 1, borderCol) : reinterpret_cast<HPEN>(GetStockObject(NULL_PEN));
    HGDIOBJ oldBr = SelectObject(hdc, br);
    HGDIOBJ oldPen = SelectObject(hdc, pen);
    RoundRect(hdc, r.left, r.top, r.right, r.bottom, radius, radius);
    SelectObject(hdc, oldPen);
    SelectObject(hdc, oldBr);
    if (drawBorder) DeleteObject(pen);
    DeleteObject(br);
}

struct DupInfo {
    bool isDup = false;
    int parity = 0;
};

std::vector<DupInfo> ComputeDuplicateHighlightFlags(const EverythingSearchResponse& resp) {
    size_t n = resp.items.size();
    std::vector<DupInfo> flags(n);
    if (!resp.isDuplicateMode || n < 2) return flags;

    auto sameGroup = [](const EverythingResultItem& a, const EverythingResultItem& b) {
        if (!a.name.empty() && ToLower(a.name) == ToLower(b.name)) {
            return true;
        }
        if (!a.isFolder && !b.isFolder &&
            a.size != UINT64_MAX && b.size != UINT64_MAX && a.size == b.size) {
            return true;
        }
        return false;
    };

    int groupIdx = 0;
    size_t i = 0;
    while (i < n) {
        size_t j = i + 1;
        while (j < n && sameGroup(resp.items[j - 1], resp.items[j])) {
            ++j;
        }
        if (j - i >= 2) {
            int p = groupIdx % 2;
            for (size_t k = i; k < j; ++k) {
                flags[k].isDup = true;
                flags[k].parity = p;
            }
            ++groupIdx;
        }
        i = j;
    }
    return flags;
}

void PaintFilterBar(HDC hdc, int headerH, int filterH, int listW, int fullW) {
    RECT rcBar = { 0, headerH, fullW, headerH + filterH };
    HBRUSH barBg = CreateSolidBrush(g_theme.bg);
    FillRect(hdc, &rcBar, barBg);
    DeleteObject(barBg);

    RECT rcDiv = { 0, headerH + filterH - 1, fullW, headerH + filterH };
    HBRUSH divBr = CreateSolidBrush(g_theme.divider);
    FillRect(hdc, &rcDiv, divBr);
    DeleteObject(divBr);

    SelectObject(hdc, g_fontMeta);
    int x = Scale(14);
    int chipH = Scale(22);
    int chipY = headerH + (filterH - chipH) / 2;

    for (int i = 0; i < kFilterChipCount; ++i) {
        SIZE sz = {};
        const wchar_t* label = kFilterChips[i].label;
        GetTextExtentPoint32W(hdc, label, lstrlenW(label), &sz);
        int cw = sz.cx + Scale(18);
        RECT rcChip = { x, chipY, x + cw, chipY + chipH };
        g_chipRects[i] = rcChip;

        bool active = (!g_commandMode && kFilterChips[i].filter == g_activeFilter);
        bool hover = (i == g_hoverChip);
        COLORREF fill = active ? g_theme.accent : (hover ? g_theme.rowHover : g_theme.badgeBg);
        COLORREF textCol = active ? g_theme.accentText : g_theme.textSecondary;
        DrawRoundedPill(hdc, rcChip, Scale(11), fill, g_theme.border, !active);

        SetTextColor(hdc, textCol);
        RECT rcTxt = rcChip;
        DrawTextW(hdc, label, -1, &rcTxt, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
        x += cw + Scale(6);
    }

    // Hint ngắn bên phải thanh filter
    SetTextColor(hdc, g_theme.textMuted);
    RECT rcHint = { x + Scale(6), headerH, listW - Scale(14), headerH + filterH - 1 };
    const wchar_t* hint = g_commandMode
        ? L"Chế độ lệnh (>) · Enter thực thi"
        : L"Tab đổi bộ lọc · f: d: i: v: c: dup: vault: · > lệnh";
    DrawTextW(hdc, hint, -1, &rcHint, DT_RIGHT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
}

void PaintPreviewPane(HDC hdc, int leftX, int topY, int rightX, int bottomY) {
    RECT rcPane = { leftX, topY, rightX, bottomY };
    HBRUSH paneBg = CreateSolidBrush(g_theme.panelBg);
    FillRect(hdc, &rcPane, paneBg);
    DeleteObject(paneBg);

    RECT rcSep = { leftX, topY, leftX + 1, bottomY };
    HBRUSH sepBr = CreateSolidBrush(g_theme.divider);
    FillRect(hdc, &rcSep, sepBr);
    DeleteObject(sepBr);

    int pad = Scale(14);
    int innerL = leftX + pad;
    int innerR = rightX - pad;

    if (g_commandMode) {
        SelectObject(hdc, g_fontTitle);
        SetTextColor(hdc, g_theme.textPrimary);
        RECT rcT = { innerL, topY + pad, innerR, topY + pad + Scale(24) };
        DrawTextW(hdc, L"Chế độ lệnh nhanh MindfulKey", -1, &rcT, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

        SelectObject(hdc, g_fontSub);
        SetTextColor(hdc, g_theme.textSecondary);
        RECT rcD = { innerL, topY + pad + Scale(30), innerR, bottomY - pad };
        const wchar_t* desc =
            L"Gõ > và chọn lệnh:\n"
            L"• >bell — Bật/tắt Chuông tỉnh thức\n"
            L"• >bell settings — Cài đặt Chuông\n"
            L"• >mood — Bật/tắt Nhắc tâm cảm xúc\n"
            L"• >vn — Bật/tắt gõ Tiếng Việt\n"
            L"• >conv — Chuyển mã nhanh clipboard\n"
            L"• >macro — Mở bảng gõ tắt\n"
            L"• >settings — Bảng điều khiển\n"
            L"• >everything — Mở Everything 1.5";
        DrawTextW(hdc, desc, -1, &rcD, DT_LEFT | DT_TOP | DT_WORDBREAK | DT_NOPREFIX);
        return;
    }

    if (g_resp.status != EverythingSearchStatus::Ok || g_selectedIdx < 0 ||
        g_selectedIdx >= static_cast<int>(g_resp.items.size())) {
        SelectObject(hdc, g_fontSub);
        SetTextColor(hdc, g_theme.textMuted);
        DrawTextW(hdc, L"Chọn một tệp hoặc thư mục để xem trước.", -1, &rcPane, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
        return;
    }

    const EverythingResultItem& item = g_resp.items[g_selectedIdx];
    const EverythingItemDetails& det = g_preview.details;

    // 1. Tiêu đề tên file
    SelectObject(hdc, g_fontTitle);
    SetTextColor(hdc, g_theme.textPrimary);
    RECT rcTitle = { innerL, topY + Scale(10), innerR, topY + Scale(32) };
    DrawTextW(hdc, item.name.c_str(), -1, &rcTitle, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);

    // 2. Metadata card ở đáy pane
    struct MetaRow { std::wstring key; std::wstring val; };
    std::vector<MetaRow> metaRows;

    std::wstring typeStr = !det.typeName.empty() ? det.typeName : (item.isFolder ? L"Thư mục" : GetFileExtensionLower(item.name));
    if (!typeStr.empty()) metaRows.push_back({ L"Loại", typeStr });

    uint64_t szVal = (det.size != UINT64_MAX) ? det.size : item.size;
    std::wstring szStr = FormatSizeValue(szVal, item.isFolder);
    if (!szStr.empty()) metaRows.push_back({ L"Kích thước", szStr });

    uint64_t dmVal = (det.dateModified != 0) ? det.dateModified : item.dateModified;
    std::wstring dmStr = FormatFileTime(dmVal);
    if (!dmStr.empty()) metaRows.push_back({ L"Sửa đổi", dmStr });

    uint32_t rcVal = (det.runCount > 0) ? det.runCount : item.runCount;
    {
        wchar_t rcBuf[32];
        wsprintfW(rcBuf, L"%u", rcVal);
        metaRows.push_back({ L"Lượt mở", rcBuf });
    }
    if (det.width > 0 && det.height > 0) {
        wchar_t dimBuf[48];
        wsprintfW(dimBuf, L"%u × %u px", det.width, det.height);
        metaRows.push_back({ L"Khung hình", dimBuf });
    }
    if (det.durationTicks > 0) {
        std::wstring durStr = FormatDurationTicks(det.durationTicks);
        if (!durStr.empty()) metaRows.push_back({ L"Thời lượng", durStr });
    }
    if (!det.title.empty()) {
        metaRows.push_back({ L"Tiêu đề", det.title });
    }
    if (!det.authors.empty()) {
        metaRows.push_back({ L"Tác giả", det.authors });
    }

    int metaLineH = Scale(18);
    int maxMetaRows = std::min(static_cast<int>(metaRows.size()),
        std::max(0, (bottomY - topY - Scale(130)) / metaLineH));
    int metaCardH = Scale(12) + maxMetaRows * metaLineH;
    int metaTop = bottomY - Scale(10) - metaCardH;
    int contentTop = topY + Scale(38);
    int contentBottom = metaTop - Scale(10);
    if (contentBottom < contentTop + Scale(60)) {
        contentBottom = contentTop + Scale(60);
        metaTop = contentBottom + Scale(8);
    }

    // 3. Khung nội dung xem trước (ảnh / text / placeholder)
    RECT rcBox = { innerL, contentTop, innerR, contentBottom };
    DrawRoundedPill(hdc, rcBox, Scale(8), g_theme.bg, g_theme.border, true);

    if (g_preview.loading) {
        SelectObject(hdc, g_fontSub);
        SetTextColor(hdc, g_theme.textMuted);
        DrawTextW(hdc, L"Đang tải xem trước...", -1, &rcBox, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    } else if (g_preview.bitmap) {
        int bw = static_cast<int>(g_preview.bitmap->GetWidth());
        int bh = static_cast<int>(g_preview.bitmap->GetHeight());
        int boxW = (rcBox.right - rcBox.left) - Scale(12);
        int boxH = (rcBox.bottom - rcBox.top) - Scale(12);
        if (bw > 0 && bh > 0 && boxW > 0 && boxH > 0) {
            double sx = static_cast<double>(boxW) / bw;
            double sy = static_cast<double>(boxH) / bh;
            double sc = std::min(1.0, std::min(sx, sy));
            int drawW = std::max(1, static_cast<int>(bw * sc));
            int drawH = std::max(1, static_cast<int>(bh * sc));
            int drawX = rcBox.left + ((rcBox.right - rcBox.left) - drawW) / 2;
            int drawY = rcBox.top + ((rcBox.bottom - rcBox.top) - drawH) / 2;
            Gdiplus::Graphics g(hdc);
            g.SetInterpolationMode(Gdiplus::InterpolationModeHighQualityBicubic);
            g.DrawImage(g_preview.bitmap, drawX, drawY, drawW, drawH);
        }
    } else if (!g_preview.textSnippet.empty()) {
        RECT rcCode = { rcBox.left + Scale(8), rcBox.top + Scale(6), rcBox.right - Scale(8), rcBox.bottom - Scale(6) };
        SelectObject(hdc, g_fontMono ? g_fontMono : g_fontMeta);
        SetTextColor(hdc, g_theme.textPrimary);
        DrawTextW(hdc, g_preview.textSnippet.c_str(), -1, &rcCode,
            DT_LEFT | DT_TOP | DT_WORDBREAK | DT_NOPREFIX | DT_EXPANDTABS);
    } else {
        HICON hIcon = GetIconForItem(item);
        int cx = (rcBox.left + rcBox.right) / 2;
        int cy = (rcBox.top + rcBox.bottom) / 2 - Scale(12);
        if (hIcon) {
            int iconSz = Scale(32);
            DrawIconEx(hdc, cx - iconSz / 2, cy - iconSz / 2, hIcon, iconSz, iconSz, 0, nullptr, DI_NORMAL);
        }
        RECT rcNote = { rcBox.left + Scale(10), cy + Scale(22), rcBox.right - Scale(10), rcBox.bottom - Scale(8) };
        SelectObject(hdc, g_fontMeta);
        SetTextColor(hdc, g_theme.textMuted);
        const wchar_t* note = item.isFolder
            ? L"Thư mục · Enter để mở hoặc Alt+Enter chọn thao tác"
            : L"Chưa có nội dung xem trước · Enter để mở tệp";
        DrawTextW(hdc, note, -1, &rcNote, DT_CENTER | DT_TOP | DT_WORDBREAK | DT_NOPREFIX);
    }

    // 4. Vẽ Metadata card
    if (metaTop + Scale(24) < bottomY) {
        RECT rcMeta = { innerL, metaTop, innerR, bottomY - Scale(8) };
        DrawRoundedPill(hdc, rcMeta, Scale(8), g_theme.inputBg, g_theme.border, true);

        SelectObject(hdc, g_fontMeta);
        int ky = rcMeta.top + Scale(6);
        int keyW = Scale(82);
        for (int i = 0; i < maxMetaRows; ++i) {
            if (ky + metaLineH > rcMeta.bottom - Scale(3)) break;
            RECT rk = { rcMeta.left + Scale(10), ky, rcMeta.left + Scale(10) + keyW, ky + metaLineH };
            RECT rv = { rk.right + Scale(4), ky, rcMeta.right - Scale(10), ky + metaLineH };
            SetTextColor(hdc, g_theme.textMuted);
            DrawTextW(hdc, metaRows[i].key.c_str(), -1, &rk, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
            SetTextColor(hdc, g_theme.textPrimary);
            DrawTextW(hdc, metaRows[i].val.c_str(), -1, &rv, DT_RIGHT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
            ky += metaLineH;
        }
    }
}

void PaintWindow(HWND hwnd) {
    PAINTSTRUCT ps;
    HDC hdcScreen = BeginPaint(hwnd, &ps);

    RECT rc;
    GetClientRect(hwnd, &rc);
    int w = rc.right - rc.left;
    int h = rc.bottom - rc.top;

    HDC hdc = CreateCompatibleDC(hdcScreen);
    HBITMAP hBmp = CreateCompatibleBitmap(hdcScreen, w, h);
    HGDIOBJ oldBmp = SelectObject(hdc, hBmp);

    // 1. Background toàn cửa sổ
    HBRUSH bgBrush = CreateSolidBrush(g_theme.bg);
    FillRect(hdc, &rc, bgBrush);
    DeleteObject(bgBrush);

    // 2. Header / Input region
    int headerH = GetHeaderHeight();
    int filterH = GetFilterBarHeight();
    int listW = GetListWidth(w);
    RECT rcHeader = { 0, 0, w, headerH };
    HBRUSH inputBgBrush = CreateSolidBrush(g_theme.inputBg);
    FillRect(hdc, &rcHeader, inputBgBrush);
    DeleteObject(inputBgBrush);

    DrawSearchIcon(hdc, Scale(23), headerH / 2 - Scale(1), Scale(7), g_theme.accent);

    HBRUSH divBrush = CreateSolidBrush(g_theme.divider);
    RECT rcDiv = { 0, headerH - 1, w, headerH };
    FillRect(hdc, &rcDiv, divBrush);

    SetBkMode(hdc, TRANSPARENT);
    g_maximizeRect = ComputeMaximizeBtnRect(w, headerH);
    DrawRoundedPill(hdc, g_maximizeRect, Scale(6), g_theme.rowHover, g_theme.border, true);
    SelectObject(hdc, g_fontTitle);
    SetTextColor(hdc, g_theme.textSecondary);
    DrawTextW(hdc, IsZoomed(hwnd) ? L"❐" : L"□", -1, &g_maximizeRect,
        DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

    // 3. Filter Chip Strip
    PaintFilterBar(hdc, headerH, filterH, listW, w);

    // 4. Result list hoặc Command list
    int rowH = GetRowHeight();
    int footerH = GetFooterHeight();
    int listTop = headerH + filterH;
    int listBottom = h - footerH;

    if (g_commandMode) {
        if (g_commands.empty()) {
            RECT rcMsg = { Scale(18), listTop, listW - Scale(18), listTop + rowH };
            SelectObject(hdc, g_fontSub);
            SetTextColor(hdc, g_theme.textSecondary);
            DrawTextW(hdc, L"Không có lệnh MindfulKey khớp. Thử: >bell, >mood, >vn, >conv, >macro, >settings",
                -1, &rcMsg, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
        } else {
            int visible = std::min(static_cast<int>(g_commands.size()), GetVisibleRows(hwnd));
            for (int i = 0; i < visible; ++i) {
                int idx = g_scrollOffset + i;
                if (idx >= static_cast<int>(g_commands.size())) break;
                const CommandItem& cmd = g_commands[idx];
                int ry = listTop + i * rowH;
                RECT rcRow = { 0, ry, listW, ry + rowH };

                if (idx == g_selectedIdx) {
                    HBRUSH selBrush = CreateSolidBrush(g_theme.rowSelected);
                    FillRect(hdc, &rcRow, selBrush);
                    DeleteObject(selBrush);
                    RECT rcAccent = { 0, ry + Scale(4), Scale(3), ry + rowH - Scale(4) };
                    HBRUSH accBrush = CreateSolidBrush(g_theme.accent);
                    FillRect(hdc, &rcAccent, accBrush);
                    DeleteObject(accBrush);
                } else if (idx == g_hoverIdx) {
                    HBRUSH hovBrush = CreateSolidBrush(g_theme.rowHover);
                    FillRect(hdc, &rcRow, hovBrush);
                    DeleteObject(hovBrush);
                }

                // Pill lệnh bên trái
                SelectObject(hdc, g_fontMeta);
                SIZE pillSz = {};
                GetTextExtentPoint32W(hdc, cmd.cmd.c_str(), static_cast<int>(cmd.cmd.size()), &pillSz);
                int pillW = std::max(Scale(56), static_cast<int>(pillSz.cx) + Scale(16));
                int pillH = Scale(22);
                RECT rcPill = { Scale(14), ry + (rowH - pillH) / 2, Scale(14) + pillW, ry + (rowH + pillH) / 2 };
                DrawRoundedPill(hdc, rcPill, Scale(6), g_theme.badgeBg, g_theme.border, true);
                SetTextColor(hdc, g_theme.accent);
                DrawTextW(hdc, cmd.cmd.c_str(), -1, &rcPill, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

                int textLeft = rcPill.right + Scale(12);
                int textRight = listW - Scale(14);
                SelectObject(hdc, g_fontTitle);
                SetTextColor(hdc, g_theme.textPrimary);
                RECT rcName = { textLeft, ry + Scale(5), textRight, ry + Scale(25) };
                DrawTextW(hdc, cmd.title.c_str(), -1, &rcName, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);

                SelectObject(hdc, g_fontSub);
                SetTextColor(hdc, g_theme.textSecondary);
                RECT rcSub = { textLeft, ry + Scale(25), textRight, ry + rowH - Scale(4) };
                DrawTextW(hdc, cmd.subtitle.c_str(), -1, &rcSub, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
            }
        }
    } else if (g_resp.status == EverythingSearchStatus::NotRunning) {
        RECT rcMsg = { Scale(18), listTop, listW - Scale(18), listTop + rowH };
        SelectObject(hdc, g_fontTitle);
        SetTextColor(hdc, g_theme.textPrimary);
        RECT r1 = rcMsg;
        r1.top += Scale(7);
        r1.bottom = r1.top + Scale(20);
        DrawTextW(hdc, L"Everything 1.5 chưa chạy hoặc chưa bật IPC", -1, &r1, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

        SelectObject(hdc, g_fontSub);
        SetTextColor(hdc, g_theme.textSecondary);
        RECT r2 = rcMsg;
        r2.top += Scale(25);
        r2.bottom = listTop + rowH - Scale(4);
        DrawTextW(hdc, L"Nhấn Enter để khởi động Everything, hoặc gõ >everything.", -1, &r2, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    } else if (g_resp.status == EverythingSearchStatus::IpcError) {
        RECT rcMsg = { Scale(18), listTop, listW - Scale(18), listTop + rowH };
        SelectObject(hdc, g_fontTitle);
        SetTextColor(hdc, g_theme.textPrimary);
        DrawTextW(hdc, g_resp.errorText.c_str(), -1, &rcMsg, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    } else if (g_resp.items.empty()) {
        RECT rcMsg = { Scale(18), listTop, listW - Scale(18), listTop + rowH };
        SelectObject(hdc, g_fontSub);
        SetTextColor(hdc, g_theme.textSecondary);
        std::wstring q = TrimCopy(GetEditText());
        const wchar_t* msg = L"Không tìm thấy kết quả khớp.";
        if (q.empty() && g_activeFilter == QuickSearchFilter::Content) {
            msg = L"Gõ từ khóa để tìm bên trong nội dung file (hoặc c:từ_khóa).";
        } else if (q.empty()) {
            msg = L"Gõ tên file, hoặc dùng f: d: i: v: c: dup: vault: · > để mở lệnh.";
        }
        DrawTextW(hdc, msg, -1, &rcMsg, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
    } else {
        std::vector<DupInfo> dupFlags = ComputeDuplicateHighlightFlags(g_resp);
        int visible = std::min(static_cast<int>(g_resp.items.size()), GetVisibleRows(hwnd));

        for (int i = 0; i < visible; ++i) {
            int idx = g_scrollOffset + i;
            if (idx >= static_cast<int>(g_resp.items.size())) break;

            const EverythingResultItem& item = g_resp.items[idx];
            int ry = listTop + i * rowH;
            RECT rcRow = { 0, ry, listW, ry + rowH };

            if (idx == g_selectedIdx) {
                HBRUSH selBrush = CreateSolidBrush(g_theme.rowSelected);
                FillRect(hdc, &rcRow, selBrush);
                DeleteObject(selBrush);

                RECT rcAccent = { 0, ry + Scale(4), Scale(3), ry + rowH - Scale(4) };
                HBRUSH accBrush = CreateSolidBrush(g_theme.accent);
                FillRect(hdc, &rcAccent, accBrush);
                DeleteObject(accBrush);
            } else if (idx == g_hoverIdx) {
                HBRUSH hovBrush = CreateSolidBrush(g_theme.rowHover);
                FillRect(hdc, &rcRow, hovBrush);
                DeleteObject(hovBrush);
            } else if (dupFlags[idx].isDup) {
                COLORREF dupBg = (dupFlags[idx].parity == 0) ? g_theme.dupBgA : g_theme.dupBgB;
                HBRUSH dupBrush = CreateSolidBrush(dupBg);
                FillRect(hdc, &rcRow, dupBrush);
                DeleteObject(dupBrush);
            }

            HICON hIcon = GetIconForItem(item);
            if (hIcon) {
                int iconSz = Scale(16);
                int ix = Scale(16);
                int iy = ry + (rowH - iconSz) / 2;
                DrawIconEx(hdc, ix, iy, hIcon, iconSz, iconSz, 0, nullptr, DI_NORMAL);
            }

            int metaW = Scale(170);
            int textLeft = Scale(42);
            int textRight = listW - metaW - Scale(14);

            int badgeReserve = 0;
            if (dupFlags[idx].isDup) {
                badgeReserve = Scale(48);
                RECT rcDup = { textRight - badgeReserve + Scale(4), ry + Scale(6), textRight, ry + Scale(23) };
                DrawRoundedPill(hdc, rcDup, Scale(8), g_theme.dupBadgeBg, g_theme.dupBadgeBg, false);
                SelectObject(hdc, g_fontMeta);
                SetTextColor(hdc, g_theme.dupBadgeText);
                DrawTextW(hdc, L"Trùng", -1, &rcDup, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
            }

            SelectObject(hdc, g_fontTitle);
            SetTextColor(hdc, g_theme.textPrimary);
            RECT rcName = { textLeft, ry + Scale(5), textRight - badgeReserve, ry + Scale(25) };
            DrawTextW(hdc, item.name.c_str(), -1, &rcName, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);

            SelectObject(hdc, g_fontSub);
            SetTextColor(hdc, g_theme.textSecondary);
            RECT rcPath = { textLeft, ry + Scale(25), textRight, ry + rowH - Scale(4) };
            DrawTextW(hdc, item.path.c_str(), -1, &rcPath, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_PATH_ELLIPSIS | DT_NOPREFIX);

            std::wstring szText = FormatSize(item);
            std::wstring dmText = FormatFileTime(item.dateModified);
            SelectObject(hdc, g_fontMeta);
            SetTextColor(hdc, g_theme.textMuted);
            RECT rcSz = { listW - metaW - Scale(10), ry + Scale(6), listW - Scale(14), ry + Scale(24) };
            DrawTextW(hdc, szText.c_str(), -1, &rcSz, DT_RIGHT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

            RECT rcDm = { listW - metaW - Scale(10), ry + Scale(25), listW - Scale(14), ry + rowH - Scale(4) };
            DrawTextW(hdc, dmText.c_str(), -1, &rcDm, DT_RIGHT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
        }
    }

    // 5. Preview Pane bên phải (nếu bật)
    if (vQuickSearchPreview && w > listW) {
        PaintPreviewPane(hdc, listW, listTop, w, listBottom);
    }

    // 6. Footer bar
    int footerTop = h - footerH;
    RECT rcFootDiv = { 0, footerTop, w, footerTop + 1 };
    FillRect(hdc, &rcFootDiv, divBrush);
    DeleteObject(divBrush);

    RECT rcFoot = { 0, footerTop + 1, w, h };
    HBRUSH footBg = CreateSolidBrush(g_theme.inputBg);
    FillRect(hdc, &rcFoot, footBg);
    DeleteObject(footBg);

    SelectObject(hdc, g_fontMeta);
    // Nút [Xem trước] ở góc phải footer
    const wchar_t* pvLabel = vQuickSearchPreview ? L"[✓ Xem trước · Ctrl+P]" : L"[Xem trước · Ctrl+P]";
    SIZE pvSz = {};
    GetTextExtentPoint32W(hdc, pvLabel, lstrlenW(pvLabel), &pvSz);
    int pvW = pvSz.cx + Scale(12);
    g_previewBtnRect = { w - Scale(10) - pvW, footerTop + Scale(4), w - Scale(10), h - Scale(3) };
    if (g_hoverPreviewBtn || vQuickSearchPreview) {
        DrawRoundedPill(hdc, g_previewBtnRect, Scale(6),
            vQuickSearchPreview ? g_theme.rowSelected : g_theme.rowHover,
            g_theme.border, false);
    }
    SetTextColor(hdc, vQuickSearchPreview ? g_theme.accent : g_theme.textSecondary);
    DrawTextW(hdc, pvLabel, -1, &g_previewBtnRect, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

    int leftSplit = std::min(w / 2, Scale(300));
    RECT rcFootLeft = { Scale(14), footerTop + 1, leftSplit, h };
    if (!g_statusFlash.empty()) {
        SetTextColor(hdc, g_theme.accent);
        DrawTextW(hdc, g_statusFlash.c_str(), -1, &rcFootLeft, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
    } else if (g_commandMode) {
        wchar_t stat[64];
        wsprintfW(stat, L"%zu lệnh MindfulKey", g_commands.size());
        SetTextColor(hdc, g_theme.accent);
        DrawTextW(hdc, stat, -1, &rcFootLeft, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    } else if (g_resp.status == EverythingSearchStatus::Ok) {
        wchar_t stat[128];
        if (g_resp.instanceName.empty()) {
            wsprintfW(stat, L"%llu kết quả (%u ms)", static_cast<unsigned long long>(g_resp.totalCount), g_resp.elapsedMs);
        } else {
            wsprintfW(stat, L"%llu kết quả (%u ms) · [%s]", static_cast<unsigned long long>(g_resp.totalCount), g_resp.elapsedMs, g_resp.instanceName.c_str());
        }
        SetTextColor(hdc, g_theme.textMuted);
        DrawTextW(hdc, stat, -1, &rcFootLeft, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    } else {
        SetTextColor(hdc, g_theme.textMuted);
        DrawTextW(hdc, L"MindfulKey Quick Search · Everything 1.5", -1, &rcFootLeft, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
    }

    SetTextColor(hdc, g_theme.textMuted);
    RECT rcFootMid = { leftSplit + Scale(6), footerTop + 1, g_previewBtnRect.left - Scale(8), h };
    const wchar_t* hints = g_commandMode
        ? L"Enter chạy lệnh · Esc đóng"
        : L"Enter mở · Alt+Enter menu · Ctrl+Shift+C chép file · Esc đóng";
    DrawTextW(hdc, hints, -1, &rcFootMid, DT_RIGHT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);

    // Outer 1px border
    HBRUSH borderBrush = CreateSolidBrush(g_theme.border);
    FrameRect(hdc, &rc, borderBrush);
    DeleteObject(borderBrush);

    BitBlt(hdcScreen, 0, 0, w, h, hdc, 0, 0, SRCCOPY);
    SelectObject(hdc, oldBmp);
    DeleteObject(hBmp);
    DeleteDC(hdc);

    EndPaint(hwnd, &ps);
}

int ChipIndexFromPoint(int x, int y) {
    POINT pt = { x, y };
    for (int i = 0; i < kFilterChipCount; ++i) {
        if (PtInRect(&g_chipRects[i], pt)) {
            return i;
        }
    }
    return -1;
}

int RowIndexFromPoint(int x, int y) {
    int n = GetCurrentItemCount();
    if (n <= 0) return -1;
    RECT client = {};
    GetClientRect(g_hwnd, &client);
    if (x < 0 || x >= GetListWidth(client.right)) return -1;
    int listTop = GetHeaderHeight() + GetFilterBarHeight();
    int visible = std::min(n, GetVisibleRows(g_hwnd));
    int rowH = GetRowHeight();
    if (y < listTop || y >= listTop + visible * rowH) return -1;
    int idx = g_scrollOffset + (y - listTop) / rowH;
    if (idx < 0 || idx >= n) return -1;
    return idx;
}

void HandleMouseWheel(short delta) {
    int n = GetCurrentItemCount();
    if (n <= 0) return;
    int step = (delta > 0) ? -2 : 2;
    int maxScroll = std::max(0, n - GetVisibleRows(g_hwnd));
    int next = g_scrollOffset + step;
    if (next < 0) next = 0;
    if (next > maxScroll) next = maxScroll;
    if (next != g_scrollOffset) {
        g_scrollOffset = next;
        InvalidateRect(g_hwnd, nullptr, FALSE);
    }
}

LRESULT CALLBACK EditSubclassProc(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    switch (msg) {
    case WM_SYSKEYDOWN:
        if (wParam == VK_RETURN && (GetKeyState(VK_MENU) & 0x8000)) {
            if (!g_commandMode && g_resp.status == EverythingSearchStatus::Ok &&
                g_selectedIdx >= 0 && g_selectedIdx < static_cast<int>(g_resp.items.size())) {
                int relRow = std::max(0, g_selectedIdx - g_scrollOffset);
                int listTop = GetHeaderHeight() + GetFilterBarHeight();
                POINT pt = { Scale(220), listTop + relRow * GetRowHeight() + GetRowHeight() / 2 };
                ClientToScreen(g_hwnd, &pt);
                ShowActionMenuAt(pt.x, pt.y);
            }
            return 0;
        }
        break;

    case WM_SYSCHAR:
        if (wParam == VK_RETURN) {
            return 0;
        }
        break;

    case WM_KEYDOWN:
        if (wParam == VK_DOWN) {
            MoveSelection(1);
            return 0;
        } else if (wParam == VK_UP) {
            MoveSelection(-1);
            return 0;
        } else if (wParam == VK_NEXT) {
            MoveSelection(std::max(1, GetVisibleRows(g_hwnd) - 1));
            return 0;
        } else if (wParam == VK_PRIOR) {
            MoveSelection(-std::max(1, GetVisibleRows(g_hwnd) - 1));
            return 0;
        } else if (wParam == VK_ESCAPE) {
            HideQuickSearch();
            return 0;
        } else if (wParam == VK_TAB) {
            bool shift = (GetKeyState(VK_SHIFT) & 0x8000) != 0;
            CycleFilter(shift ? -1 : 1);
            return 0;
        } else if (wParam == VK_RETURN) {
            bool alt = (GetKeyState(VK_MENU) & 0x8000) != 0;
            if (alt) {
                int relRow = std::max(0, g_selectedIdx - g_scrollOffset);
                int listTop = GetHeaderHeight() + GetFilterBarHeight();
                POINT pt = { Scale(220), listTop + relRow * GetRowHeight() + GetRowHeight() / 2 };
                ClientToScreen(g_hwnd, &pt);
                ShowActionMenuAt(pt.x, pt.y);
                return 0;
            }
            bool ctrl = (GetKeyState(VK_CONTROL) & 0x8000) != 0;
            OpenSelected(ctrl);
            return 0;
        } else if (wParam == 'P' && (GetKeyState(VK_CONTROL) & 0x8000)) {
            TogglePreviewPane();
            return 0;
        } else if (wParam == 'C' && (GetKeyState(VK_CONTROL) & 0x8000)) {
            bool shift = (GetKeyState(VK_SHIFT) & 0x8000) != 0;
            if (shift) {
                if (!g_commandMode && g_resp.status == EverythingSearchStatus::Ok &&
                    g_selectedIdx >= 0 && g_selectedIdx < static_cast<int>(g_resp.items.size())) {
                    if (CopyFileDropToClipboard(g_resp.items[g_selectedIdx].fullPath)) {
                        ShowFlashStatus(L"Đã copy file (dán Zalo / Mail / Explorer)!");
                    }
                }
                return 0;
            }
            DWORD s = 0, e = 0;
            SendMessageW(hwnd, EM_GETSEL, reinterpret_cast<WPARAM>(&s), reinterpret_cast<LPARAM>(&e));
            if (s == e && !g_commandMode && g_resp.status == EverythingSearchStatus::Ok &&
                g_selectedIdx >= 0 && g_selectedIdx < static_cast<int>(g_resp.items.size())) {
                if (CopyTextToClipboard(g_resp.items[g_selectedIdx].fullPath)) {
                    ShowFlashStatus(L"Đã copy đường dẫn!");
                }
                return 0;
            }
        }
        break;

    case WM_CHAR:
        if (wParam == VK_RETURN || wParam == VK_ESCAPE || wParam == VK_TAB || wParam == L'\n') {
            return 0; // Nuốt tiếng bíp / ký tự tab mặc định của Edit control
        }
        break;

    case WM_MOUSEWHEEL:
        HandleMouseWheel(GET_WHEEL_DELTA_WPARAM(wParam));
        return 0;
    }
    return CallWindowProcW(g_origEditProc, hwnd, msg, wParam, lParam);
}

LRESULT CALLBACK QuickSearchWndProc(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    switch (msg) {
    case WM_CREATE: {
        g_hEdit = CreateWindowExW(
            0, L"EDIT", L"",
            WS_CHILD | WS_VISIBLE | ES_AUTOHSCROLL,
            0, 0, 100, 24,
            hwnd, reinterpret_cast<HMENU>(101), g_hInst, nullptr);
        if (g_hEdit) {
            SendMessageW(g_hEdit, WM_SETFONT, reinterpret_cast<WPARAM>(g_fontInput), TRUE);
            SendMessageW(g_hEdit, EM_SETCUEBANNER, TRUE,
                reinterpret_cast<LPARAM>(L"Tìm nhanh Everything... (f: d: i: v: c: dup: vault: hoặc > lệnh)"));
            g_origEditProc = reinterpret_cast<WNDPROC>(
                SetWindowLongPtrW(g_hEdit, GWLP_WNDPROC, reinterpret_cast<LONG_PTR>(EditSubclassProc)));
        }
        return 0;
    }

    case WM_SIZE:
        LayoutSearchField(hwnd);
        if (g_hwnd) EnsureSelectionVisible();
        InvalidateRect(hwnd, nullptr, FALSE);
        return 0;

    case WM_GETMINMAXINFO: {
        auto* sizes = reinterpret_cast<MINMAXINFO*>(lParam);
        MONITORINFO info = {};
        info.cbSize = sizeof(info);
        if (GetMonitorInfoW(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST), &info)) {
            const LONG workWidth = info.rcWork.right - info.rcWork.left;
            const LONG workHeight = info.rcWork.bottom - info.rcWork.top;
            sizes->ptMaxPosition.x = info.rcWork.left - info.rcMonitor.left;
            sizes->ptMaxPosition.y = info.rcWork.top - info.rcMonitor.top;
            sizes->ptMaxSize.x = workWidth;
            sizes->ptMaxSize.y = workHeight;
            sizes->ptMinTrackSize.x = std::min(workWidth, static_cast<LONG>(Scale(480)));
            sizes->ptMinTrackSize.y = std::min(workHeight, static_cast<LONG>(Scale(300)));
        }
        return 0;
    }

    case WM_SIZING:
        g_resizing = true;
        return TRUE;

    case WM_EXITSIZEMOVE:
        if (g_resizing && !IsZoomed(hwnd)) {
            RECT rect = {};
            GetWindowRect(hwnd, &rect);
            g_windowWidth = MulDiv(rect.right - rect.left, 96, g_dpi);
            g_windowHeight = MulDiv(rect.bottom - rect.top, 96, g_dpi);
        }
        g_resizing = false;
        return 0;

    case WM_NCHITTEST: {
        const LRESULT hit = DefWindowProcW(hwnd, msg, wParam, lParam);
        if (hit != HTCLIENT || IsZoomed(hwnd)) return hit;
        POINT pt = {static_cast<short>(LOWORD(lParam)), static_cast<short>(HIWORD(lParam))};
        ScreenToClient(hwnd, &pt);
        RECT client = {};
        GetClientRect(hwnd, &client);
        RECT maxRect = ComputeMaximizeBtnRect(client.right - client.left, GetHeaderHeight());
        if (pt.y < GetHeaderHeight() && pt.x < maxRect.left) {
            return HTCAPTION;
        }
        return HTCLIENT;
    }

    case WM_QS_TOGGLE:
        if (!vQuickSearch) return 0;
        if (IsWindowVisible(hwnd)) {
            HideQuickSearch();
        } else {
            ShowQuickSearchInternal();
        }
        return 0;

    case WM_QS_SHOW:
        ShowQuickSearchInternal();
        return 0;

    case WM_QS_RESULTS: {
        auto* payload = reinterpret_cast<ResultPayload*>(lParam);
        if (payload) {
            uint32_t latest = static_cast<uint32_t>(InterlockedCompareExchange(&g_latestSeq, 0, 0));
            if (payload->seq == latest && !g_commandMode) {
                g_resp = std::move(payload->response);
                g_selectedIdx = 0;
                g_scrollOffset = 0;
                g_hoverIdx = -1;
                if (g_resp.needsRefresh && IsWindowVisible(hwnd)) {
                    SetTimer(hwnd, TIMER_REQUERY, 1500, nullptr);
                } else {
                    KillTimer(hwnd, TIMER_REQUERY);
                }
                UpdateWindowLayout();
                SchedulePreviewLoad(true);
                InvalidateRect(hwnd, nullptr, FALSE);
            }
            delete payload;
        }
        return 0;
    }

    case WM_QS_PREVIEW: {
        auto* payload = reinterpret_cast<PreviewPayload*>(lParam);
        if (payload) {
            uint32_t latestPv = static_cast<uint32_t>(InterlockedCompareExchange(&g_previewSeq, 0, 0));
            if (payload->seq == latestPv && vQuickSearchPreview && !g_commandMode) {
                ClearPreviewState();
                g_preview.loading = false;
                g_preview.loaded = true;
                g_preview.fullPath = std::move(payload->fullPath);
                g_preview.isFolder = payload->isFolder;
                g_preview.details = std::move(payload->details);
                g_preview.bitmap = payload->bitmap;
                payload->bitmap = nullptr;
                g_preview.textSnippet = std::move(payload->textSnippet);
                InvalidateRect(hwnd, nullptr, FALSE);
            }
            delete payload->bitmap;
            delete payload;
        }
        return 0;
    }

    case WM_COMMAND:
        if (HIWORD(wParam) == EN_CHANGE && reinterpret_cast<HWND>(lParam) == g_hEdit) {
            if (!g_suppressEditChange) {
                std::wstring txt = GetEditText();
                if (!RefreshCommandMode(txt)) {
                    KillTimer(hwnd, TIMER_DEBOUNCE);
                    SetTimer(hwnd, TIMER_DEBOUNCE, DEBOUNCE_MS, nullptr);
                }
            }
        }
        return 0;

    case WM_TIMER:
        if (wParam == TIMER_DEBOUNCE) {
            KillTimer(hwnd, TIMER_DEBOUNCE);
            QueueSearch(GetEditText());
        } else if (wParam == TIMER_FLASH) {
            KillTimer(hwnd, TIMER_FLASH);
            g_statusFlash.clear();
            InvalidateRect(hwnd, nullptr, FALSE);
        } else if (wParam == TIMER_REQUERY) {
            KillTimer(hwnd, TIMER_REQUERY);
            if (IsWindowVisible(hwnd)) {
                QueueSearch(GetEditText());
            }
        } else if (wParam == TIMER_PREVIEW) {
            KillTimer(hwnd, TIMER_PREVIEW);
            QueuePreviewLoadNow();
        }
        return 0;

    case WM_CTLCOLOREDIT: {
        HDC hdcEdit = reinterpret_cast<HDC>(wParam);
        SetTextColor(hdcEdit, g_theme.textPrimary);
        SetBkColor(hdcEdit, g_theme.inputBg);
        return reinterpret_cast<LRESULT>(g_inputBrush);
    }

    case WM_ACTIVATE:
        if (LOWORD(wParam) == WA_INACTIVE && !g_inContextMenu) {
            HideQuickSearch();
        }
        return 0;

    case WM_MOUSEMOVE: {
        int x = static_cast<short>(LOWORD(lParam));
        int y = static_cast<short>(HIWORD(lParam));
        int chip = ChipIndexFromPoint(x, y);
        int idx = RowIndexFromPoint(x, y);
        POINT pt = { x, y };
        bool pvHover = PtInRect(&g_previewBtnRect, pt) != FALSE;
        if (chip != g_hoverChip || idx != g_hoverIdx || pvHover != g_hoverPreviewBtn) {
            g_hoverChip = chip;
            g_hoverIdx = idx;
            g_hoverPreviewBtn = pvHover;
            InvalidateRect(hwnd, nullptr, FALSE);
        }
        return 0;
    }

    case WM_LBUTTONDOWN: {
        int x = static_cast<short>(LOWORD(lParam));
        int y = static_cast<short>(HIWORD(lParam));
        POINT pt = { x, y };

        int chip = ChipIndexFromPoint(x, y);
        if (chip >= 0) {
            g_activeFilter = kFilterChips[chip].filter;
            if (!g_commandMode) {
                QueueSearch(GetEditText());
            }
            InvalidateRect(hwnd, nullptr, FALSE);
            if (g_hEdit) SetFocus(g_hEdit);
            return 0;
        }

        if (PtInRect(&g_maximizeRect, pt)) {
            ToggleMaximize(hwnd);
            return 0;
        }
        if (PtInRect(&g_previewBtnRect, pt)) {
            TogglePreviewPane();
            if (g_hEdit) SetFocus(g_hEdit);
            return 0;
        }

        int idx = RowIndexFromPoint(x, y);
        if (idx >= 0 && idx != g_selectedIdx) {
            g_selectedIdx = idx;
            SchedulePreviewLoad(false);
            InvalidateRect(hwnd, nullptr, FALSE);
        }
        if (g_hEdit) SetFocus(g_hEdit);
        return 0;
    }

    case WM_RBUTTONDOWN: {
        int x = static_cast<short>(LOWORD(lParam));
        int y = static_cast<short>(HIWORD(lParam));
        int idx = RowIndexFromPoint(x, y);
        if (idx >= 0) {
            g_selectedIdx = idx;
            SchedulePreviewLoad(false);
            InvalidateRect(hwnd, nullptr, FALSE);
        }
        return 0;
    }

    case WM_RBUTTONUP: {
        int x = static_cast<short>(LOWORD(lParam));
        int y = static_cast<short>(HIWORD(lParam));
        int idx = RowIndexFromPoint(x, y);
        if (idx >= 0 && !g_commandMode) {
            g_selectedIdx = idx;
            POINT pt = { x, y };
            ClientToScreen(hwnd, &pt);
            ShowActionMenuAt(pt.x, pt.y);
        }
        return 0;
    }

    case WM_LBUTTONDBLCLK: {
        int x = static_cast<short>(LOWORD(lParam));
        int y = static_cast<short>(HIWORD(lParam));
        int idx = RowIndexFromPoint(x, y);
        if (idx >= 0) {
            g_selectedIdx = idx;
            OpenSelected(false);
        } else if (!g_commandMode && g_resp.status == EverythingSearchStatus::NotRunning) {
            OpenSelected(false);
        }
        return 0;
    }

    case WM_MOUSEWHEEL:
        HandleMouseWheel(GET_WHEEL_DELTA_WPARAM(wParam));
        return 0;

    case WM_DPICHANGED: {
        g_dpi = HIWORD(wParam);
        RebuildFonts();
        const auto* suggested = reinterpret_cast<const RECT*>(lParam);
        SetWindowPos(hwnd, nullptr, suggested->left, suggested->top,
            suggested->right - suggested->left, suggested->bottom - suggested->top,
            SWP_NOACTIVATE | SWP_NOZORDER);
        LayoutSearchField(hwnd);
        InvalidateRect(hwnd, nullptr, TRUE);
        return 0;
    }

    case WM_ERASEBKGND:
        return 1;

    case WM_PAINT:
        PaintWindow(hwnd);
        return 0;

    case WM_DESTROY:
        if (g_hEdit && g_origEditProc) {
            SetWindowLongPtrW(g_hEdit, GWLP_WNDPROC, reinterpret_cast<LONG_PTR>(g_origEditProc));
            g_origEditProc = nullptr;
        }
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

std::wstring ToLongWinPath(const std::wstring& path) {
    return path.size() >= 248 && path.size() > 2 && path[1] == L':' ? L"\\\\?\\" + path : path;
}

uint16_t ReadLe16(const unsigned char* p) {
    return static_cast<uint16_t>(p[0]) | (static_cast<uint16_t>(p[1]) << 8);
}

uint32_t ReadLe32(const unsigned char* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

std::wstring DecodeZipEntryName(const char* raw, size_t len, bool isUtf8) {
    if (!raw || len == 0) return {};
    UINT cp = isUtf8 ? CP_UTF8 : CP_OEMCP;
    int chars = MultiByteToWideChar(cp, isUtf8 ? MB_ERR_INVALID_CHARS : 0, raw, static_cast<int>(len), nullptr, 0);
    if (!chars && isUtf8) {
        cp = CP_ACP;
        chars = MultiByteToWideChar(cp, 0, raw, static_cast<int>(len), nullptr, 0);
    }
    if (!chars) return {};
    std::wstring out(static_cast<size_t>(chars), L'\0');
    MultiByteToWideChar(cp, 0, raw, static_cast<int>(len), &out[0], chars);
    return out;
}

std::wstring ReadZipEntriesPreview(const std::wstring& path, int maxEntries) {
    HANDLE file = CreateFileW(ToLongWinPath(path).c_str(), GENERIC_READ,
        FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr,
        OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (file == INVALID_HANDLE_VALUE) return {};

    LARGE_INTEGER fileSize = {};
    if (!GetFileSizeEx(file, &fileSize) || fileSize.QuadPart < 22 || fileSize.QuadPart > 512LL * 1024LL * 1024LL) {
        CloseHandle(file);
        return {};
    }

    const DWORD tailRead = static_cast<DWORD>(std::min<LONGLONG>(fileSize.QuadPart, 66000LL));
    LARGE_INTEGER tailPos = {};
    tailPos.QuadPart = fileSize.QuadPart - tailRead;
    if (!SetFilePointerEx(file, tailPos, nullptr, FILE_BEGIN)) {
        CloseHandle(file);
        return {};
    }
    std::vector<unsigned char> tail(tailRead);
    DWORD got = 0;
    if (!ReadFile(file, tail.data(), tailRead, &got, nullptr) || got < 22) {
        CloseHandle(file);
        return {};
    }

    int eocdIdx = -1;
    for (int i = static_cast<int>(got) - 22; i >= 0; --i) {
        if (tail[i] == 0x50 && tail[i + 1] == 0x4B && tail[i + 2] == 0x05 && tail[i + 3] == 0x06) {
            uint16_t commentLen = ReadLe16(&tail[i + 20]);
            if (static_cast<DWORD>(i + 22 + commentLen) <= got) {
                eocdIdx = i;
                break;
            }
        }
    }
    if (eocdIdx < 0) {
        CloseHandle(file);
        return {};
    }

    const uint16_t totalEntries = ReadLe16(&tail[eocdIdx + 10]);
    const uint32_t cdSize = ReadLe32(&tail[eocdIdx + 12]);
    const uint32_t cdOffset = ReadLe32(&tail[eocdIdx + 16]);
    if (totalEntries == 0 || cdSize == 0 || cdSize > 4U * 1024U * 1024U ||
        static_cast<LONGLONG>(cdOffset) + static_cast<LONGLONG>(cdSize) > fileSize.QuadPart) {
        CloseHandle(file);
        return {};
    }

    LARGE_INTEGER cdPos = {};
    cdPos.QuadPart = cdOffset;
    if (!SetFilePointerEx(file, cdPos, nullptr, FILE_BEGIN)) {
        CloseHandle(file);
        return {};
    }
    std::vector<unsigned char> cd(cdSize);
    DWORD cdGot = 0;
    const BOOL ok = ReadFile(file, cd.data(), cdSize, &cdGot, nullptr);
    CloseHandle(file);
    if (!ok || cdGot < 46) return {};

    std::wstring out;
    size_t pos = 0;
    int shown = 0;
    while (pos + 46 <= cdGot && shown < maxEntries) {
        if (cd[pos] != 0x50 || cd[pos + 1] != 0x4B || cd[pos + 2] != 0x01 || cd[pos + 3] != 0x02) break;
        const uint16_t flags = ReadLe16(&cd[pos + 8]);
        const uint16_t nameLen = ReadLe16(&cd[pos + 28]);
        const uint16_t extraLen = ReadLe16(&cd[pos + 30]);
        const uint16_t commentLen = ReadLe16(&cd[pos + 32]);
        if (pos + 46 + nameLen + extraLen + commentLen > cdGot) break;
        std::wstring entryName = DecodeZipEntryName(
            reinterpret_cast<const char*>(&cd[pos + 46]),
            nameLen,
            (flags & 0x0800U) != 0);
        if (!entryName.empty()) {
            out += entryName;
            out += L"\r\n";
            ++shown;
        }
        pos += 46 + nameLen + extraLen + commentLen;
    }
    if (shown > 0 && (pos < cdGot || totalEntries > static_cast<uint16_t>(shown))) {
        out += L"…";
    }
    return out;
}

std::wstring ReadFolderEntriesPreview(const std::wstring& path, int maxEntries) {
    if (path.empty()) return {};
    std::wstring pattern = path;
    if (pattern.back() != L'\\' && pattern.back() != L'/') pattern += L"\\";
    pattern += L"*";

    WIN32_FIND_DATAW fd = {};
    HANDLE h = FindFirstFileW(ToLongWinPath(pattern).c_str(), &fd);
    if (h == INVALID_HANDLE_VALUE) return {};

    std::vector<std::wstring> folders;
    std::vector<std::wstring> files;
    int totalSeen = 0;
    do {
        if (wcscmp(fd.cFileName, L".") == 0 || wcscmp(fd.cFileName, L"..") == 0) continue;
        ++totalSeen;
        if (static_cast<int>(folders.size() + files.size()) >= maxEntries + 1) continue;
        if (fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) {
            folders.emplace_back(std::wstring(L"[Thư mục] ") + fd.cFileName);
        } else {
            files.emplace_back(fd.cFileName);
        }
    } while (FindNextFileW(h, &fd));
    FindClose(h);

    if (folders.empty() && files.empty()) return {};
    std::wstring out;
    int count = 0;
    for (const auto& f : folders) {
        if (count++ >= maxEntries) break;
        out += f + L"\r\n";
    }
    for (const auto& f : files) {
        if (count++ >= maxEntries) break;
        out += f + L"\r\n";
    }
    if (totalSeen > maxEntries) {
        out += L"…";
    }
    return out;
}

void FillLocalItemDetails(const std::wstring& path, bool isFolder, EverythingItemDetails& details) {
    if (path.empty()) return;
    WIN32_FILE_ATTRIBUTE_DATA fad = {};
    if (GetFileAttributesExW(ToLongWinPath(path).c_str(), GetFileExInfoStandard, &fad)) {
        details.found = true;
        if (!isFolder && !(fad.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY)) {
            details.size = (static_cast<uint64_t>(fad.nFileSizeHigh) << 32) | fad.nFileSizeLow;
        }
        details.dateModified = (static_cast<uint64_t>(fad.ftLastWriteTime.dwHighDateTime) << 32) |
                               fad.ftLastWriteTime.dwLowDateTime;
    }
    SHFILEINFOW sfi = {};
    if (SHGetFileInfoW(path.c_str(), isFolder ? FILE_ATTRIBUTE_DIRECTORY : FILE_ATTRIBUTE_NORMAL,
            &sfi, sizeof(sfi), SHGFI_TYPENAME | SHGFI_USEFILEATTRIBUTES) && sfi.szTypeName[0] != L'\0') {
        details.typeName = sfi.szTypeName;
        details.found = true;
    }
}

EverythingSearchResponse ConvertLocalSearchResponse(const FileSearchResponse& localResp) {
    EverythingSearchResponse resp;
    resp.status = EverythingSearchStatus::Ok;
    resp.instanceName = localResp.indexing ? L"Cục bộ · đang lập chỉ mục..." : L"Cục bộ";
    resp.totalCount = localResp.totalCount;
    resp.elapsedMs = localResp.elapsedMs;
    resp.isDuplicateMode = localResp.isDuplicateMode;
    resp.needsRefresh = localResp.indexing;
    resp.items.reserve(localResp.items.size());
    for (const auto& it : localResp.items) {
        EverythingResultItem out;
        out.name = it.name;
        out.path = it.path;
        out.fullPath = it.fullPath;
        out.size = it.size;
        out.dateModified = it.dateModified;
        out.isFolder = it.isFolder;
        out.runCount = it.runCount;
        resp.items.push_back(std::move(out));
    }
    return resp;
}


Gdiplus::Bitmap* LoadShellThumbnail(const std::wstring& path, int width, int height) {
    IShellItemImageFactory* factory = nullptr;
    if (FAILED(SHCreateItemFromParsingName(path.c_str(), nullptr, IID_PPV_ARGS(&factory)))) return nullptr;
    HBITMAP thumbnail = nullptr;
    const SIZE bounds = {width, height};
    const HRESULT result = factory->GetImage(bounds, SIIGBF_THUMBNAILONLY, &thumbnail);
    factory->Release();
    if (FAILED(result) || !thumbnail) return nullptr;

    Gdiplus::Bitmap* copy = nullptr;
    {
        Gdiplus::Bitmap source(thumbnail, nullptr);
        if (source.GetLastStatus() == Gdiplus::Ok) {
            copy = source.Clone(0, 0, source.GetWidth(), source.GetHeight(), PixelFormat32bppPARGB);
        }
    }
    DeleteObject(thumbnail);
    return copy;
}


Gdiplus::Bitmap* LoadImageThumbnail(const std::wstring& fullPath, int maxW, int maxH, uint32_t& outW, uint32_t& outH) {
    outW = 0;
    outH = 0;
    if (!g_gdiplusStarted) return nullptr;

    Gdiplus::Bitmap* src = Gdiplus::Bitmap::FromFile(fullPath.c_str(), FALSE);
    if (!src) return nullptr;
    if (src->GetLastStatus() != Gdiplus::Ok) {
        delete src;
        return nullptr;
    }

    UINT sw = src->GetWidth();
    UINT sh = src->GetHeight();
    if (sw == 0 || sh == 0) {
        delete src;
        return nullptr;
    }

    outW = sw;
    outH = sh;

    double sx = static_cast<double>(std::max(1, maxW)) / static_cast<double>(sw);
    double sy = static_cast<double>(std::max(1, maxH)) / static_cast<double>(sh);
    double sc = std::min(1.0, std::min(sx, sy));
    int tw = std::max(1, static_cast<int>(sw * sc));
    int th = std::max(1, static_cast<int>(sh * sc));

    Gdiplus::Bitmap* thumb = new Gdiplus::Bitmap(tw, th, PixelFormat32bppPARGB);
    if (thumb->GetLastStatus() != Gdiplus::Ok) {
        delete thumb;
        delete src;
        return nullptr;
    }

    {
        Gdiplus::Graphics g(thumb);
        g.SetInterpolationMode(Gdiplus::InterpolationModeHighQualityBicubic);
        g.DrawImage(src, 0, 0, tw, th);
    }

    // Xóa src ngay để nhả khóa file trên đĩa tức thì
    delete src;
    return thumb;
}

DWORD WINAPI WorkerThreadProc(LPVOID) {
    EverythingClient client;
    LocalFileIndex localIndex;
    const bool comReady = SUCCEEDED(CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED));

    for (;;) {
        WaitForSingleObject(g_workerEvent, INFINITE);

        for (;;) {
            bool quit = false;
            bool hasQuery = false;
            uint32_t seq = 0;
            std::wstring text;
            QuickSearchFilter filter = QuickSearchFilter::All;
            std::wstring pinnedDir;

            bool hasPreview = false;
            uint32_t previewSeq = 0;
            std::wstring previewPath;
            bool previewIsFolder = false;

            std::vector<std::wstring> incPaths;

            EnterCriticalSection(&g_workerCs);
            quit = g_pendingReq.quit;
            hasQuery = g_pendingReq.hasQuery;
            seq = g_pendingReq.querySeq;
            if (hasQuery) {
                text = std::move(g_pendingReq.queryText);
                filter = g_pendingReq.filter;
                pinnedDir = g_pendingReq.pinnedVaultDir;
                g_pendingReq.hasQuery = false;
            }
            hasPreview = g_pendingReq.hasPreview;
            previewSeq = g_pendingReq.previewSeq;
            if (hasPreview) {
                previewPath = std::move(g_pendingReq.previewPath);
                previewIsFolder = g_pendingReq.previewIsFolder;
                g_pendingReq.hasPreview = false;
            }
            if (!g_pendingReq.incRunCountPaths.empty()) {
                incPaths.swap(g_pendingReq.incRunCountPaths);
            }
            LeaveCriticalSection(&g_workerCs);

            if (quit) {
                client.Disconnect();
                if (comReady) CoUninitialize();
                return 0;
            }

            for (const auto& p : incPaths) {
                client.IncrementRunCount(p);
                localIndex.RememberOpen(p);
            }

            if (hasQuery) {
                uint32_t latest = static_cast<uint32_t>(InterlockedCompareExchange(&g_latestSeq, 0, 0));
                if (seq == latest) {
                    EverythingSearchResponse resp = client.Query(text, MAX_FETCH_RESULTS, filter, pinnedDir);
                    bool launchedBundled = false;
                    if (resp.status != EverythingSearchStatus::Ok) {
                        if (EverythingClient::TryLaunchBundledEverything()) {
                            launchedBundled = true;
                            Sleep(400);
                            uint32_t latestNow = static_cast<uint32_t>(InterlockedCompareExchange(&g_latestSeq, 0, 0));
                            if (seq == latestNow) {
                                resp = client.Query(text, MAX_FETCH_RESULTS, filter, pinnedDir);
                            }
                        }
                    }
                    if (resp.status != EverythingSearchStatus::Ok) {
                        FileSearchResponse localResp = localIndex.Query(
                            text, MAX_FETCH_RESULTS, filter, pinnedDir,
                            [seq]() {
                                return static_cast<uint32_t>(InterlockedCompareExchange(&g_latestSeq, 0, 0)) != seq;
                            });
                        resp = ConvertLocalSearchResponse(localResp);
                        if (launchedBundled) {
                            resp.needsRefresh = true;
                        }
                    }
                    if (g_hwnd && IsWindow(g_hwnd)) {
                        auto* payload = new ResultPayload();
                        payload->seq = seq;
                        payload->response = std::move(resp);
                        if (!PostMessageW(g_hwnd, WM_QS_RESULTS, 0, reinterpret_cast<LPARAM>(payload))) {
                            delete payload;
                        }
                    }
                }
            }

            if (hasPreview) {
                uint32_t latestPv = static_cast<uint32_t>(InterlockedCompareExchange(&g_previewSeq, 0, 0));
                if (previewSeq == latestPv) {
                    auto* pv = new PreviewPayload();
                    pv->seq = previewSeq;
                    pv->fullPath = previewPath;
                    pv->isFolder = previewIsFolder;
                    pv->details = client.FetchItemDetails(previewPath);
                    if (!pv->details.found) {
                        FillLocalItemDetails(previewPath, previewIsFolder, pv->details);
                    }

                    latestPv = static_cast<uint32_t>(InterlockedCompareExchange(&g_previewSeq, 0, 0));
                    if (previewSeq == latestPv) {
                        if (previewIsFolder) {
                            pv->textSnippet = ReadFolderEntriesPreview(previewPath, 35);
                        } else {
                            std::wstring ext = GetFileExtensionLower(previewPath);
                            if (IsImageExtension(ext)) {
                                uint32_t iw = 0, ih = 0;
                                pv->bitmap = LoadImageThumbnail(previewPath, PREVIEW_IMAGE_MAX_EDGE, PREVIEW_IMAGE_MAX_EDGE, iw, ih);
                                if (pv->details.width == 0 && iw > 0) pv->details.width = iw;
                                if (pv->details.height == 0 && ih > 0) pv->details.height = ih;
                            }
                            if (!pv->bitmap && !IsArchiveOrOfficeExtension(ext) && ext != L".svg" && ext != L".pdf") {
                                pv->textSnippet = ReadFileSearchText(previewPath, PREVIEW_TEXT_MAX_BYTES);
                            }
                            if (!pv->bitmap && pv->textSnippet.empty() && comReady) {
                                pv->bitmap = LoadShellThumbnail(previewPath, PREVIEW_IMAGE_MAX_EDGE, PREVIEW_IMAGE_MAX_EDGE);
                            }
                            if (!pv->bitmap && pv->textSnippet.empty()) {
                                if (IsArchiveOrOfficeExtension(ext)) {
                                    pv->textSnippet = ReadZipEntriesPreview(previewPath, 60);
                                } else if (ext == L".svg") {
                                    pv->textSnippet = ReadFileSearchText(previewPath, PREVIEW_TEXT_MAX_BYTES);
                                }
                            }
                        }
                    }

                    if (g_hwnd && IsWindow(g_hwnd)) {
                        if (!PostMessageW(g_hwnd, WM_QS_PREVIEW, 0, reinterpret_cast<LPARAM>(pv))) {
                            delete pv->bitmap;
                            delete pv;
                        }
                    } else {
                        delete pv->bitmap;
                        delete pv;
                    }
                }
                continue;
            }

            if (incPaths.empty()) {
                break;
            }
        }
    }
}

} // namespace

void QuickSearch_Init(HINSTANCE hInst) {
    if (g_initialized) return;
    g_hInst = hInst ? hInst : GetModuleHandleW(nullptr);

    APP_GET_DATA(vQuickSearch, 1);
    APP_GET_DATA(vQuickSearchPreview, 1);
    g_pinnedVaultDir = LoadPinnedVaultDir();

    Gdiplus::GdiplusStartupInput gdipInput;
    if (Gdiplus::GdiplusStartup(&g_gdiplusToken, &gdipInput, nullptr) == Gdiplus::Ok) {
        g_gdiplusStarted = true;
    }

    HDC screenDc = GetDC(nullptr);
    if (screenDc) {
        g_dpi = static_cast<DWORD>(GetDeviceCaps(screenDc, LOGPIXELSX));
        if (g_dpi < 96) g_dpi = 96;
        ReleaseDC(nullptr, screenDc);
    }

    UpdateTheme();
    RebuildFonts();

    InitializeCriticalSection(&g_workerCs);
    g_workerEvent = CreateEventW(nullptr, FALSE, FALSE, nullptr);

    WNDCLASSEXW wc = {};
    wc.cbSize = sizeof(wc);
    wc.style = CS_DBLCLKS;
    wc.lpfnWndProc = QuickSearchWndProc;
    wc.hInstance = g_hInst;
    wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
    wc.lpszClassName = QS_WINDOW_CLASS;
    RegisterClassExW(&wc);

    g_hwnd = CreateWindowExW(
        WS_EX_TOPMOST | WS_EX_TOOLWINDOW,
        QS_WINDOW_CLASS,
        L"MindfulKey Quick Search",
        WS_POPUP | WS_THICKFRAME | WS_MAXIMIZEBOX | WS_CLIPCHILDREN,
        0, 0, GetDefaultWidth(), GetHeaderHeight() + GetFilterBarHeight() + GetRowHeight() + GetFooterHeight(),
        nullptr, nullptr, g_hInst, nullptr);

    g_workerThread = CreateThread(nullptr, 0, WorkerThreadProc, nullptr, 0, nullptr);
    g_initialized = true;
}

void QuickSearch_Shutdown() {
    if (!g_initialized) return;
    g_initialized = false;
    InterlockedExchange(&g_isActive, 0);

    if (g_workerThread) {
        EnterCriticalSection(&g_workerCs);
        g_pendingReq.quit = true;
        LeaveCriticalSection(&g_workerCs);
        SetEvent(g_workerEvent);
        WaitForSingleObject(g_workerThread, 2000);
        CloseHandle(g_workerThread);
        g_workerThread = nullptr;
    }

    if (g_workerEvent) {
        CloseHandle(g_workerEvent);
        g_workerEvent = nullptr;
    }
    DeleteCriticalSection(&g_workerCs);

    if (g_hwnd && IsWindow(g_hwnd)) {
        DestroyWindow(g_hwnd);
        g_hwnd = nullptr;
    }
    UnregisterClassW(QS_WINDOW_CLASS, g_hInst);

    ClearPreviewState();
    ClearIconCache();
    if (g_inputBrush) { DeleteObject(g_inputBrush); g_inputBrush = nullptr; }
    if (g_fontInput) { DeleteObject(g_fontInput); g_fontInput = nullptr; }
    if (g_fontTitle) { DeleteObject(g_fontTitle); g_fontTitle = nullptr; }
    if (g_fontSub) { DeleteObject(g_fontSub); g_fontSub = nullptr; }
    if (g_fontMeta) { DeleteObject(g_fontMeta); g_fontMeta = nullptr; }
    if (g_fontMono) { DeleteObject(g_fontMono); g_fontMono = nullptr; }

    if (g_gdiplusStarted) {
        Gdiplus::GdiplusShutdown(g_gdiplusToken);
        g_gdiplusStarted = false;
    }
}

void QuickSearch_Toggle() {
    if (!g_hwnd || !vQuickSearch) return;
    PostMessageW(g_hwnd, WM_QS_TOGGLE, 0, 0);
}

void QuickSearch_Show() {
    if (!g_hwnd) return;
    PostMessageW(g_hwnd, WM_QS_SHOW, 0, 0);
}

void QuickSearch_ToggleEnabled() {
    APP_SET_DATA(vQuickSearch, vQuickSearch ? 0 : 1);
    if (!vQuickSearch && g_hwnd && IsWindowVisible(g_hwnd)) {
        HideQuickSearch();
    }
}

bool QuickSearch_IsActive() {
    return InterlockedCompareExchange(&g_isActive, 0, 0) != 0;
}
