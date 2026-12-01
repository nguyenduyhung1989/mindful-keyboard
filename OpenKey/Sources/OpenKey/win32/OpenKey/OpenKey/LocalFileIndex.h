#pragma once

#include "EverythingClient.h"

#include <windows.h>
#include <cstdint>
#include <functional>
#include <memory>
#include <string>
#include <vector>

struct FileSearchItem {
    std::wstring name;
    std::wstring path;
    std::wstring fullPath;
    uint64_t size = UINT64_MAX;
    uint64_t dateModified = 0;
    bool isFolder = false;
    uint32_t runCount = 0;
};

struct FileSearchDetails {
    std::wstring typeName;
    uint32_t width = 0;
    uint32_t height = 0;
};

struct FileSearchResponse {
    uint64_t totalCount = 0;
    uint32_t elapsedMs = 0;
    bool indexing = false;
    bool isDuplicateMode = false;
    bool partialContent = false;
    std::vector<FileSearchItem> items;
};

class LocalFileIndex {
public:
    explicit LocalFileIndex(std::vector<std::wstring> roots = {});
    ~LocalFileIndex();

    FileSearchResponse Query(const std::wstring& input, size_t limit, QuickSearchFilter filter,
        const std::wstring& vault, const std::function<bool()>& cancelled = {});
    void RememberOpen(const std::wstring& path);
    void Refresh(const std::wstring& vault);

private:
    struct State;
    std::unique_ptr<State> state_;
};

std::wstring ReadFileSearchText(const std::wstring& path, DWORD byteLimit);
