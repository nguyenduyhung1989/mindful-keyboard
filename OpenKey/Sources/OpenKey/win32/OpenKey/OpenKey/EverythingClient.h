//
// EverythingClient.h — [MINDFUL] IPC client cho Everything 1.5 (Named Pipes qua everything_sdk3).
// Dùng riêng trên worker thread của QuickSearch để không bao giờ block UI hay WH_KEYBOARD_LL hook.
//
#pragma once

#include <windows.h>
#include <cstdint>
#include <string>
#include <vector>

enum class QuickSearchFilter {
    All = 0,
    Folders,
    Documents,
    Images,
    Content,
    Duplicates
};

struct ExpandedQuickSearchQuery {
    std::wstring expandedQuery;
    bool isDuplicateMode = false;
};

// Mở rộng macro tiền tố (f:, d:, i:, v:, c:, dup:, vault:) và áp dụng bộ lọc chip.
ExpandedQuickSearchQuery ExpandQuickSearchQuery(
    const std::wstring& rawText,
    QuickSearchFilter filter = QuickSearchFilter::All,
    const std::wstring& pinnedVaultDir = L"");

struct EverythingResultItem {
    std::wstring name;
    std::wstring path;
    std::wstring fullPath;
    uint64_t size;           // EVERYTHING3_UINT64_MAX nếu không có (ví dụ folder chưa index size)
    uint64_t dateModified;   // Windows FILETIME (100ns ticks từ 1601) hoặc 0/MAX nếu không có
    bool isFolder;
    uint32_t runCount;
};

struct EverythingItemDetails {
    bool found = false;
    std::wstring typeName;
    uint32_t width = 0;
    uint32_t height = 0;
    uint64_t durationTicks = 0; // 100ns ticks (10,000,000 = 1 giây)
    std::wstring title;
    std::wstring authors;
    uint64_t size = UINT64_MAX;
    uint64_t dateModified = 0;
    uint32_t runCount = 0;
};

enum class EverythingSearchStatus {
    Ok = 0,
    NotRunning,
    IpcError
};

struct EverythingSearchResponse {
    EverythingSearchStatus status = EverythingSearchStatus::NotRunning;
    std::wstring instanceName; // "" = default instance, "1.5a", "MindfulKey", ...
    uint64_t totalCount = 0;
    uint32_t elapsedMs = 0;
    bool isDuplicateMode = false;
    bool needsRefresh = false;
    std::vector<EverythingResultItem> items;
    std::wstring errorText;
};

class EverythingClient {
public:
    EverythingClient();
    ~EverythingClient();

    EverythingClient(const EverythingClient&) = delete;
    EverythingClient& operator=(const EverythingClient&) = delete;

    // Kết nối (tự dò default, "1.5a", "1.5b") và truy vấn Everything.
    EverythingSearchResponse Query(
        const std::wstring& searchText,
        size_t maxResults = 40,
        QuickSearchFilter filter = QuickSearchFilter::All,
        const std::wstring& pinnedVaultDir = L"");

    // Lấy metadata chi tiết (type, dimensions, duration, title, authors...) cho preview pane.
    EverythingItemDetails FetchItemDetails(const std::wstring& fullPath);

    // Tăng RunCount trong Everything khi user mở file từ MindfulKey.
    bool IncrementRunCount(const std::wstring& fullPath);

    // Đóng kết nối IPC hiện tại.
    void Disconnect();

    // Thử mở Everything.exe đóng kèm (instance MindfulKey) không hiện cửa sổ.
    static bool TryLaunchBundledEverything();

    // Thử mở Everything.exe đóng kèm hoặc từ các đường dẫn cài đặt phổ biến trên Windows.
    static bool TryLaunchEverything();

private:
    bool EnsureConnected();

    struct Impl;
    Impl* impl_;
};
