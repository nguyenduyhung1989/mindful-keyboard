//
// QuickSearch.h — [MINDFUL] Thanh tìm kiếm nhanh kiểu Spotlight dùng Everything 1.5 IPC.
// Phím tắt mặc định: Alt + Space.
//
#pragma once

#include <windows.h>

// Cờ bật/tắt phím tắt Alt + Space (lưu registry, đổi qua menu khay). 1=bật, 0=tắt.
extern int vQuickSearch;

// Khởi tạo cửa sổ ẩn + worker thread tìm kiếm. Gọi 1 lần lúc app khởi động.
void QuickSearch_Init(HINSTANCE hInst);

// Dọn dẹp worker thread, icon cache và cửa sổ trước khi thoát app.
void QuickSearch_Shutdown();

// Bật/tắt thanh tìm kiếm (AN TOÀN gọi từ WH_KEYBOARD_LL hook — chỉ PostMessage).
void QuickSearch_Toggle();

// Mở thanh tìm kiếm (dùng từ menu khay).
void QuickSearch_Show();

// Đảo trạng thái bật/tắt tính năng tìm nhanh + lưu registry (menu khay).
void QuickSearch_ToggleEnabled();

// Trả về true khi thanh tìm kiếm đang mở và giữ focus (để MoodWatch bỏ qua lúc tìm file).
bool QuickSearch_IsActive();
