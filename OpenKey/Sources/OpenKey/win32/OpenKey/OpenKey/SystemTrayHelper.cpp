/*----------------------------------------------------------
OpenKey - The Cross platform Open source Vietnamese Keyboard application.

Copyright (C) 2019 Mai Vu Tuyen
Contact: maivutuyen.91@gmail.com
Github: https://github.com/tuyenvm/OpenKey
Fanpage: https://www.facebook.com/OpenKeyVN

This file is belong to the OpenKey project, Win32 version
which is released under GPL license.
You can fork, modify, improve this program. If you
redistribute your new version, it MUST be open source.
-----------------------------------------------------------*/
#include "SystemTrayHelper.h"
#include "AppDelegate.h"
#include "MoodWatch.h"
#include "Bell.h"
#include "QuickSearch.h"
#include <algorithm>
#include <vector>

#define WM_TRAYMESSAGE (WM_USER + 1)
#define TRAY_ICONUID 100

namespace {

constexpr wchar_t kFlyoutWndClass[] = L"MindfulKeyTrayFlyoutWnd";

enum FlyoutId {
	FO_NONE = 0,
	FO_LANG,
	FO_OPEN_QS,
	FO_IN_TELEX,
	FO_IN_VNI,
	FO_IN_SIMPLE,
	FO_CD_UNICODE,
	FO_CD_TCVN3,
	FO_CD_VNIWIN,
	FO_CD_COMPOUND,
	FO_OPT_QS,
	FO_OPT_MOOD,
	FO_OPT_SPELLING,
	FO_OPT_MACRO,
	FO_OPT_SMART,
	FO_ACT_BELL,
	FO_ACT_MACRO,
	FO_ACT_CONVERT,
	FO_ACT_CONTROL,
	FO_ACT_EXIT
};

struct FlyoutHit {
	int id = FO_NONE;
	RECT rect = {};
};

struct FlyoutPalette {
	bool isDark = false;
	COLORREF bg;
	COLORREF card;
	COLORREF border;
	COLORREF divider;
	COLORREF accent;
	COLORREF accentHover;
	COLORREF accentText;
	COLORREF pillBg;
	COLORREF pillHover;
	COLORREF toggleOff;
	COLORREF textPrimary;
	COLORREF textSecondary;
	COLORREF danger;
	COLORREF dangerBg;
};

static NOTIFYICONDATA nid = {};
static HINSTANCE g_ins = nullptr;
static int g_recreateCount = 0;

static HWND g_flyoutHwnd = nullptr;
static DWORD g_flyoutDpi = 96;
static int g_flyoutHover = FO_NONE;
static FlyoutPalette g_foPal;
static std::vector<FlyoutHit> g_foHits;
static HFONT g_foFontTitle = nullptr;
static HFONT g_foFontBody = nullptr;
static HFONT g_foFontBold = nullptr;
static HFONT g_foFontSmall = nullptr;

int FS(int px) {
	return MulDiv(px, static_cast<int>(g_flyoutDpi), 96);
}

bool ReadFlyoutDarkMode() {
	HKEY hKey = nullptr;
	DWORD value = 1;
	DWORD size = sizeof(value);
	if (RegOpenKeyExW(HKEY_CURRENT_USER,
			L"Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
			0, KEY_READ, &hKey) == ERROR_SUCCESS) {
		RegQueryValueExW(hKey, L"AppsUseLightTheme", nullptr, nullptr, reinterpret_cast<LPBYTE>(&value), &size);
		RegCloseKey(hKey);
	}
	return value == 0;
}

void UpdateFlyoutPalette() {
	if (ReadFlyoutDarkMode()) {
		g_foPal = {
			true,
			RGB(22, 26, 25),
			RGB(30, 36, 34),
			RGB(52, 62, 58),
			RGB(45, 54, 50),
			RGB(46, 155, 118),
			RGB(60, 174, 135),
			RGB(255, 255, 255),
			RGB(38, 45, 42),
			RGB(50, 60, 56),
			RGB(72, 82, 78),
			RGB(238, 242, 240),
			RGB(154, 166, 160),
			RGB(235, 108, 108),
			RGB(62, 30, 32)
		};
	} else {
		g_foPal = {
			false,
			RGB(247, 248, 246),
			RGB(255, 255, 255),
			RGB(214, 222, 218),
			RGB(229, 234, 231),
			RGB(31, 107, 82),
			RGB(46, 125, 91),
			RGB(255, 255, 255),
			RGB(236, 240, 238),
			RGB(223, 232, 228),
			RGB(194, 204, 199),
			RGB(22, 30, 27),
			RGB(92, 104, 98),
			RGB(185, 56, 56),
			RGB(252, 236, 236)
		};
	}
}

void RebuildFlyoutFonts() {
	if (g_foFontTitle) DeleteObject(g_foFontTitle);
	if (g_foFontBody) DeleteObject(g_foFontBody);
	if (g_foFontBold) DeleteObject(g_foFontBold);
	if (g_foFontSmall) DeleteObject(g_foFontSmall);

	g_foFontTitle = CreateFontW(-FS(15), 0, 0, 0, FW_BOLD, FALSE, FALSE, FALSE,
		DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
		DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
	g_foFontBody = CreateFontW(-FS(13), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
		DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
		DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
	g_foFontBold = CreateFontW(-FS(12), 0, 0, 0, FW_SEMIBOLD, FALSE, FALSE, FALSE,
		DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
		DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
	g_foFontSmall = CreateFontW(-FS(11), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
		DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
		DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
}

void ApplyFlyoutDwm(HWND hwnd) {
	HMODULE hDwm = LoadLibraryW(L"dwmapi.dll");
	if (!hDwm) return;
	typedef HRESULT(WINAPI* PFN_DwmSetWindowAttribute)(HWND, DWORD, LPCVOID, DWORD);
	auto pfn = reinterpret_cast<PFN_DwmSetWindowAttribute>(GetProcAddress(hDwm, "DwmSetWindowAttribute"));
	if (pfn) {
		DWORD corner = 2;
		pfn(hwnd, 33, &corner, sizeof(corner));
		BOOL darkVal = g_foPal.isDark ? TRUE : FALSE;
		pfn(hwnd, 20, &darkVal, sizeof(darkVal));
		COLORREF borderCol = g_foPal.border;
		pfn(hwnd, 34, &borderCol, sizeof(borderCol));
	}
	FreeLibrary(hDwm);
}

void DrawFlyoutRound(HDC hdc, const RECT& r, int radius, COLORREF fill, COLORREF border, bool drawBorder = true) {
	HBRUSH br = CreateSolidBrush(fill);
	HPEN pen = drawBorder ? CreatePen(PS_SOLID, 1, border) : reinterpret_cast<HPEN>(GetStockObject(NULL_PEN));
	HGDIOBJ ob = SelectObject(hdc, br);
	HGDIOBJ op = SelectObject(hdc, pen);
	RoundRect(hdc, r.left, r.top, r.right, r.bottom, radius, radius);
	SelectObject(hdc, op);
	SelectObject(hdc, ob);
	if (drawBorder) DeleteObject(pen);
	DeleteObject(br);
}

void DrawFlyoutPill(HDC hdc, int id, const RECT& r, const wchar_t* text, bool active, bool primary = false, bool danger = false) {
	g_foHits.push_back({ id, r });
	bool hover = (g_flyoutHover == id);
	COLORREF fill = g_foPal.pillBg;
	COLORREF border = g_foPal.border;
	COLORREF txt = g_foPal.textPrimary;

	if (danger) {
		fill = hover ? g_foPal.dangerBg : g_foPal.card;
		border = g_foPal.danger;
		txt = g_foPal.danger;
	} else if (active || primary) {
		fill = hover ? g_foPal.accentHover : g_foPal.accent;
		border = fill;
		txt = g_foPal.accentText;
	} else if (hover) {
		fill = g_foPal.pillHover;
	}

	DrawFlyoutRound(hdc, r, FS(10), fill, border, !(active || primary));
	SelectObject(hdc, (active || primary) ? g_foFontBold : g_foFontSmall);
	SetTextColor(hdc, txt);
	RECT rt = r;
	DrawTextW(hdc, text, -1, &rt, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
}

void DrawFlyoutToggle(HDC hdc, int id, const RECT& r, const wchar_t* label, bool checked) {
	g_foHits.push_back({ id, r });
	if (g_flyoutHover == id) {
		DrawFlyoutRound(hdc, r, FS(8), g_foPal.pillBg, g_foPal.pillBg, false);
	}

	int swW = FS(32);
	int swH = FS(18);
	int swX = r.right - FS(6) - swW;
	int swY = r.top + ((r.bottom - r.top) - swH) / 2;
	RECT rcSw = { swX, swY, swX + swW, swY + swH };
	DrawFlyoutRound(hdc, rcSw, swH, checked ? g_foPal.accent : g_foPal.toggleOff, g_foPal.border, false);

	int knob = FS(12);
	int pad = FS(3);
	int kx = checked ? (rcSw.right - pad - knob) : (rcSw.left + pad);
	int ky = rcSw.top + pad;
	HBRUSH kb = CreateSolidBrush(RGB(255, 255, 255));
	HPEN kp = reinterpret_cast<HPEN>(GetStockObject(NULL_PEN));
	HGDIOBJ ob = SelectObject(hdc, kb);
	HGDIOBJ op = SelectObject(hdc, kp);
	Ellipse(hdc, kx, ky, kx + knob, ky + knob);
	SelectObject(hdc, op);
	SelectObject(hdc, ob);
	DeleteObject(kb);

	SelectObject(hdc, g_foFontBody);
	SetTextColor(hdc, g_foPal.textPrimary);
	RECT rt = { r.left + FS(8), r.top, swX - FS(8), r.bottom };
	DrawTextW(hdc, label, -1, &rt, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
}

int FlyoutHitTest(int x, int y) {
	POINT pt = { x, y };
	for (auto it = g_foHits.rbegin(); it != g_foHits.rend(); ++it) {
		if (PtInRect(&it->rect, pt)) return it->id;
	}
	return FO_NONE;
}

void HideTrayFlyout() {
	if (g_flyoutHwnd && IsWindowVisible(g_flyoutHwnd)) {
		ShowWindow(g_flyoutHwnd, SW_HIDE);
	}
	g_flyoutHover = FO_NONE;
}

void PaintTrayFlyout(HWND wnd) {
	PAINTSTRUCT ps;
	HDC hdcScreen = BeginPaint(wnd, &ps);
	RECT rc;
	GetClientRect(wnd, &rc);
	int w = rc.right - rc.left;
	int h = rc.bottom - rc.top;
	if (w <= 0 || h <= 0) {
		EndPaint(wnd, &ps);
		return;
	}

	HDC hdc = CreateCompatibleDC(hdcScreen);
	HBITMAP bmp = CreateCompatibleBitmap(hdcScreen, w, h);
	HGDIOBJ oldBmp = SelectObject(hdc, bmp);
	SetBkMode(hdc, TRANSPARENT);
	g_foHits.clear();

	HBRUSH bgBr = CreateSolidBrush(g_foPal.bg);
	FillRect(hdc, &rc, bgBr);
	DeleteObject(bgBr);

	const int pad = FS(12);
	const int cw = w - pad * 2;
	int y = FS(12);

	// 1. Header: MindfulKey + Language badge
	SelectObject(hdc, g_foFontTitle);
	SetTextColor(hdc, g_foPal.textPrimary);
	RECT rcHead = { pad, y, pad + FS(136), y + FS(28) };
	DrawTextW(hdc, L"MindfulKey", -1, &rcHead, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

	RECT rcLang = { w - pad - FS(134), y, w - pad, y + FS(28) };
	DrawFlyoutPill(hdc, FO_LANG, rcLang, vLanguage ? L"Tiếng Việt · V" : L"English · E", vLanguage != 0);
	y += FS(36);

	// 2. Quick Search CTA button
	RECT rcQsBtn = { pad, y, w - pad, y + FS(34) };
	DrawFlyoutPill(hdc, FO_OPEN_QS, rcQsBtn, L"Tìm nhanh tệp & lệnh (Alt + Space)", false, true);
	y += FS(44);

	// 3. Input Type + Code Table card
	RECT rcModeCard = { pad, y, w - pad, y + FS(74) };
	DrawFlyoutRound(hdc, rcModeCard, FS(12), g_foPal.card, g_foPal.border, true);

	int inY = y + FS(8);
	int inW = (cw - FS(16) - FS(12)) / 3;
	DrawFlyoutPill(hdc, FO_IN_TELEX, { pad + FS(8), inY, pad + FS(8) + inW, inY + FS(26) }, L"Telex", vInputType == 0);
	DrawFlyoutPill(hdc, FO_IN_VNI, { pad + FS(8) + inW + FS(6), inY, pad + FS(8) + inW * 2 + FS(6), inY + FS(26) }, L"VNI", vInputType == 1);
	DrawFlyoutPill(hdc, FO_IN_SIMPLE, { pad + FS(8) + (inW + FS(6)) * 2, inY, rcModeCard.right - FS(8), inY + FS(26) }, L"Simple", vInputType == 2);

	int cdY = inY + FS(32);
	int cdW = (cw - FS(16) - FS(18)) / 4;
	DrawFlyoutPill(hdc, FO_CD_UNICODE, { pad + FS(8), cdY, pad + FS(8) + cdW, cdY + FS(26) }, L"Unicode", vCodeTable == 0);
	DrawFlyoutPill(hdc, FO_CD_TCVN3, { pad + FS(8) + cdW + FS(6), cdY, pad + FS(8) + cdW * 2 + FS(6), cdY + FS(26) }, L"TCVN3", vCodeTable == 1);
	DrawFlyoutPill(hdc, FO_CD_VNIWIN, { pad + FS(8) + (cdW + FS(6)) * 2, cdY, pad + FS(8) + cdW * 3 + FS(12), cdY + FS(26) }, L"VNI Win", vCodeTable == 2);
	DrawFlyoutPill(hdc, FO_CD_COMPOUND, { pad + FS(8) + (cdW + FS(6)) * 3, cdY, rcModeCard.right - FS(8), cdY + FS(26) }, L"Tổ hợp", vCodeTable == 3);
	y = rcModeCard.bottom + FS(10);

	// 4. Toggles card
	int tRowH = FS(30);
	RECT rcTogCard = { pad, y, w - pad, y + tRowH * 5 + FS(8) };
	DrawFlyoutRound(hdc, rcTogCard, FS(12), g_foPal.card, g_foPal.border, true);
	int ty = y + FS(4);
	DrawFlyoutToggle(hdc, FO_OPT_QS, { pad + FS(4), ty, w - pad - FS(4), ty + tRowH }, L"Bật Tìm nhanh (Alt + Space)", vQuickSearch != 0);
	DrawFlyoutToggle(hdc, FO_OPT_MOOD, { pad + FS(4), ty + tRowH, w - pad - FS(4), ty + tRowH * 2 }, L"Nhắc tâm (cảm xúc)", vMoodWatch != 0);
	DrawFlyoutToggle(hdc, FO_OPT_SPELLING, { pad + FS(4), ty + tRowH * 2, w - pad - FS(4), ty + tRowH * 3 }, L"Kiểm tra chính tả", vCheckSpelling != 0);
	DrawFlyoutToggle(hdc, FO_OPT_MACRO, { pad + FS(4), ty + tRowH * 3, w - pad - FS(4), ty + tRowH * 4 }, L"Cho phép gõ tắt", vUseMacro != 0);
	DrawFlyoutToggle(hdc, FO_OPT_SMART, { pad + FS(4), ty + tRowH * 4, w - pad - FS(4), ty + tRowH * 5 }, L"Loại trừ ứng dụng thông minh", vUseSmartSwitchKey != 0);
	y = rcTogCard.bottom + FS(10);

	// 5. Tools row
	int toolW = (cw - FS(12)) / 3;
	DrawFlyoutPill(hdc, FO_ACT_BELL, { pad, y, pad + toolW, y + FS(28) }, L"Chuông...", false);
	DrawFlyoutPill(hdc, FO_ACT_MACRO, { pad + toolW + FS(6), y, pad + toolW * 2 + FS(6), y + FS(28) }, L"Gõ tắt...", false);
	DrawFlyoutPill(hdc, FO_ACT_CONVERT, { pad + (toolW + FS(6)) * 2, y, w - pad, y + FS(28) }, L"Chuyển mã...", false);
	y += FS(38);

	// 6. Footer: Control Panel + Exit
	DrawFlyoutPill(hdc, FO_ACT_CONTROL, { pad, y, w - pad - FS(88), y + FS(32) }, L"Bảng điều khiển", false, true);
	DrawFlyoutPill(hdc, FO_ACT_EXIT, { w - pad - FS(80), y, w - pad, y + FS(32) }, L"Thoát", false, false, true);

	HBRUSH borderBr = CreateSolidBrush(g_foPal.border);
	FrameRect(hdc, &rc, borderBr);
	DeleteObject(borderBr);

	BitBlt(hdcScreen, 0, 0, w, h, hdc, 0, 0, SRCCOPY);
	SelectObject(hdc, oldBmp);
	DeleteObject(bmp);
	DeleteDC(hdc);
	EndPaint(wnd, &ps);
}

void HandleFlyoutClick(int id) {
	switch (id) {
	case FO_LANG:
		AppDelegate::getInstance()->onToggleVietnamese();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPEN_QS:
		HideTrayFlyout();
		QuickSearch_Show();
		return;
	case FO_IN_TELEX:
		AppDelegate::getInstance()->onInputType(0);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_IN_VNI:
		AppDelegate::getInstance()->onInputType(1);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_IN_SIMPLE:
		AppDelegate::getInstance()->onInputType(2);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_CD_UNICODE:
		AppDelegate::getInstance()->onTableCode(0);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_CD_TCVN3:
		AppDelegate::getInstance()->onTableCode(1);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_CD_VNIWIN:
		AppDelegate::getInstance()->onTableCode(2);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_CD_COMPOUND:
		AppDelegate::getInstance()->onTableCode(3);
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPT_QS:
		QuickSearch_ToggleEnabled();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPT_MOOD:
		MoodWatch_Toggle();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPT_SPELLING:
		AppDelegate::getInstance()->onToggleCheckSpelling();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPT_MACRO:
		AppDelegate::getInstance()->onToggleUseMacro();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_OPT_SMART:
		AppDelegate::getInstance()->onToggleUseSmartSwitchKey();
		SystemTrayHelper::updateData();
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
		return;
	case FO_ACT_BELL:
		HideTrayFlyout();
		Bell_ShowSettings(nullptr);
		return;
	case FO_ACT_MACRO:
		HideTrayFlyout();
		AppDelegate::getInstance()->onMacroTable();
		return;
	case FO_ACT_CONVERT:
		HideTrayFlyout();
		AppDelegate::getInstance()->onConvertTool();
		return;
	case FO_ACT_CONTROL:
		HideTrayFlyout();
		AppDelegate::getInstance()->onControlPanel();
		return;
	case FO_ACT_EXIT:
		HideTrayFlyout();
		AppDelegate::getInstance()->onOpenKeyExit();
		return;
	}
}

LRESULT CALLBACK FlyoutWndProc(HWND wnd, UINT msg, WPARAM wParam, LPARAM lParam) {
	switch (msg) {
	case WM_ERASEBKGND:
		return 1;
	case WM_PAINT:
		PaintTrayFlyout(wnd);
		return 0;
	case WM_MOUSEMOVE: {
		int hit = FlyoutHitTest(static_cast<short>(LOWORD(lParam)), static_cast<short>(HIWORD(lParam)));
		if (hit != g_flyoutHover) {
			g_flyoutHover = hit;
			TRACKMOUSEEVENT tme = { sizeof(tme), TME_LEAVE, wnd, 0 };
			TrackMouseEvent(&tme);
			InvalidateRect(wnd, nullptr, FALSE);
		}
		SetCursor(LoadCursorW(nullptr, hit != FO_NONE ? IDC_HAND : IDC_ARROW));
		return 0;
	}
	case WM_MOUSELEAVE:
		if (g_flyoutHover != FO_NONE) {
			g_flyoutHover = FO_NONE;
			InvalidateRect(wnd, nullptr, FALSE);
		}
		return 0;
	case WM_LBUTTONDOWN: {
		int hit = FlyoutHitTest(static_cast<short>(LOWORD(lParam)), static_cast<short>(HIWORD(lParam)));
		if (hit != FO_NONE) {
			HandleFlyoutClick(hit);
		}
		return 0;
	}
	case WM_KEYDOWN:
		if (wParam == VK_ESCAPE) {
			HideTrayFlyout();
			return 0;
		}
		break;
	case WM_ACTIVATE:
		if (LOWORD(wParam) == WA_INACTIVE) {
			HideTrayFlyout();
		}
		return 0;
	}
	return DefWindowProcW(wnd, msg, wParam, lParam);
}

void ShowTrayFlyout() {
	HINSTANCE inst = g_ins ? g_ins : GetModuleHandleW(nullptr);
	HDC dc = GetDC(nullptr);
	if (dc) {
		g_flyoutDpi = static_cast<DWORD>(GetDeviceCaps(dc, LOGPIXELSX));
		if (g_flyoutDpi < 96) g_flyoutDpi = 96;
		ReleaseDC(nullptr, dc);
	}
	UpdateFlyoutPalette();
	RebuildFlyoutFonts();

	if (!g_flyoutHwnd || !IsWindow(g_flyoutHwnd)) {
		WNDCLASSEXW wc = {};
		wc.cbSize = sizeof(wc);
		wc.style = CS_HREDRAW | CS_VREDRAW;
		wc.lpfnWndProc = FlyoutWndProc;
		wc.hInstance = inst;
		wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
		wc.lpszClassName = kFlyoutWndClass;
		RegisterClassExW(&wc);

		g_flyoutHwnd = CreateWindowExW(
			WS_EX_TOPMOST | WS_EX_TOOLWINDOW,
			kFlyoutWndClass,
			L"MindfulKey Tray",
			WS_POPUP | WS_CLIPCHILDREN,
			0, 0, FS(336), FS(422),
			nullptr, nullptr, inst, nullptr);
	}
	if (!g_flyoutHwnd) return;

	ApplyFlyoutDwm(g_flyoutHwnd);

	POINT pt = {};
	GetCursorPos(&pt);
	MONITORINFO mi = {};
	mi.cbSize = sizeof(mi);
	int w = FS(336);
	int h = FS(422);
	int x = pt.x - w / 2;
	int y = pt.y - h - FS(10);
	if (GetMonitorInfoW(MonitorFromPoint(pt, MONITOR_DEFAULTTONEAREST), &mi)) {
		const RECT& work = mi.rcWork;
		if (y < work.top + FS(8)) {
			y = std::min(static_cast<int>(work.bottom) - h - FS(8), static_cast<int>(pt.y) + FS(10));
		}
		x = std::max(static_cast<int>(work.left) + FS(8), std::min(x, static_cast<int>(work.right) - w - FS(8)));
		y = std::max(static_cast<int>(work.top) + FS(8), std::min(y, static_cast<int>(work.bottom) - h - FS(8)));
	}

	g_flyoutHover = FO_NONE;
	SetWindowPos(g_flyoutHwnd, HWND_TOPMOST, x, y, w, h, SWP_SHOWWINDOW);
	SetForegroundWindow(g_flyoutHwnd);
	SetActiveWindow(g_flyoutHwnd);
	InvalidateRect(g_flyoutHwnd, nullptr, TRUE);
}

} // namespace

LRESULT CALLBACK WndProc(HWND hWnd, UINT message, WPARAM wParam, LPARAM lParam) {
	static UINT taskbarCreated = 0;

	switch (message) {
	case WM_CREATE:
		taskbarCreated = RegisterWindowMessage(_T("TaskbarCreated"));
		break;
	case WM_USER + 2019:
		AppDelegate::getInstance()->onControlPanel();
		break;
	case WM_TRAYMESSAGE:
		if (lParam == WM_LBUTTONDBLCLK) {
			HideTrayFlyout();
			AppDelegate::getInstance()->onControlPanel();
		} else if (lParam == WM_LBUTTONUP) {
			AppDelegate::getInstance()->onToggleVietnamese();
			SystemTrayHelper::updateData();
		} else if (lParam == WM_RBUTTONUP) {
			ShowTrayFlyout();
		}
		break;
	default:
		if (taskbarCreated && message == taskbarCreated) {
			Shell_NotifyIcon(NIM_ADD, &nid);
		}
		return DefWindowProc(hWnd, message, wParam, lParam);
	}
	return 0;
}

HWND SystemTrayHelper::createFakeWindow(const HINSTANCE& hIns) {
	WNDCLASSEXW wcex = {};
	wcex.cbSize = sizeof(WNDCLASSEXW);
	wcex.lpfnWndProc = WndProc;
	wcex.hInstance = hIns;
	wcex.hIcon = LoadIcon(hIns, MAKEINTRESOURCE(IDI_APP_ICON));
	wcex.hbrBackground = (HBRUSH)(COLOR_WINDOW + 1);
	wcex.lpszClassName = APP_CLASS;
	RegisterClassExW(&wcex);
	HWND hWnd = CreateWindowW(APP_CLASS, _T("MindfulKey"), WS_OVERLAPPEDWINDOW,
		CW_USEDEFAULT, 0, CW_USEDEFAULT, 0, nullptr, nullptr, hIns, nullptr);
	if (!hWnd) {
		return NULL;
	}
	ShowWindow(hWnd, SW_HIDE);
	UpdateWindow(hWnd);
	return hWnd;
}

void SystemTrayHelper::createPopupMenu() {
}

static void loadTrayIcon() {
	int icon = 0;
	if (vLanguage) {
		icon = vUseGrayIcon ? IDI_ICON_STATUS_VIET_10 : IDI_ICON_STATUS_VIET;
		LoadString(GetModuleHandle(0), IDS_TRAY_TITLE_2, nid.szTip, 128);
	} else {
		icon = vUseGrayIcon ? IDI_ICON_STATUS_ENG_10 : IDI_ICON_STATUS_ENG;
		LoadString(GetModuleHandle(0), IDS_TRAY_TITLE, nid.szTip, 128);
	}
	nid.hIcon = LoadIcon(GetModuleHandle(0), MAKEINTRESOURCE(icon));
}

void SystemTrayHelper::updateData() {
	loadTrayIcon();
	Shell_NotifyIcon(NIM_MODIFY, &nid);
	if (g_flyoutHwnd && IsWindowVisible(g_flyoutHwnd)) {
		InvalidateRect(g_flyoutHwnd, nullptr, FALSE);
	}
}

void SystemTrayHelper::_createSystemTrayIcon(const HINSTANCE& hIns) {
	if (hIns) {
		g_ins = hIns;
	}
	HINSTANCE inst = g_ins ? g_ins : GetModuleHandleW(nullptr);
	HWND hWnd = createFakeWindow(inst);

	if (hWnd == NULL) {
		if (g_recreateCount >= 5) {
			PostQuitMessage(0);
			return;
		}
		SetTimer(NULL, 0, 1000 * 3, (TIMERPROC)&WaitToCreateFakeWindow);
		++g_recreateCount;
		return;
	}

	nid.cbSize = sizeof(NOTIFYICONDATA);
	nid.hWnd = hWnd;
	nid.uID = TRAY_ICONUID;
	nid.uVersion = NOTIFYICON_VERSION;
	nid.uCallbackMessage = WM_TRAYMESSAGE;
	loadTrayIcon();
	LoadString(inst, IDS_APP_TITLE, nid.szTip, 128);
	nid.uFlags = NIF_MESSAGE | NIF_ICON | NIF_TIP;

	const int maxRetries = 5;
	for (int attempt = 0; attempt < maxRetries; ++attempt) {
		if (Shell_NotifyIcon(NIM_ADD, &nid)) {
			break;
		}
		Sleep(1000);
	}
}

void CALLBACK SystemTrayHelper::WaitToCreateFakeWindow(HWND, UINT, UINT timerId, DWORD) {
	_createSystemTrayIcon(g_ins);
	KillTimer(0, timerId);
}

void SystemTrayHelper::createSystemTrayIcon(const HINSTANCE& hIns) {
	_createSystemTrayIcon(hIns);
}

void SystemTrayHelper::removeSystemTray() {
	if (g_flyoutHwnd && IsWindow(g_flyoutHwnd)) {
		DestroyWindow(g_flyoutHwnd);
		g_flyoutHwnd = nullptr;
	}
	if (g_foFontTitle) { DeleteObject(g_foFontTitle); g_foFontTitle = nullptr; }
	if (g_foFontBody) { DeleteObject(g_foFontBody); g_foFontBody = nullptr; }
	if (g_foFontBold) { DeleteObject(g_foFontBold); g_foFontBold = nullptr; }
	if (g_foFontSmall) { DeleteObject(g_foFontSmall); g_foFontSmall = nullptr; }
	Shell_NotifyIcon(NIM_DELETE, &nid);
}
