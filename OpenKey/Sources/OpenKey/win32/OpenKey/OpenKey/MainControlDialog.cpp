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
#include "MainControlDialog.h"
#include "AppDelegate.h"
#include "MoodWatch.h"
#include "Bell.h"
#include "QuickSearch.h"
#include <Shlobj.h>
#include <shellapi.h>
#include <algorithm>
#include <string>
#include <vector>

namespace {

constexpr wchar_t kControlWndClass[] = L"MindfulKeyCalmControlWnd";

enum ControlId {
	CTL_NONE = 0,
	CTL_LANG_TOGGLE,
	CTL_INPUT_TELEX,
	CTL_INPUT_VNI,
	CTL_INPUT_SIMPLE_TELEX,
	CTL_CODE_UNICODE,
	CTL_CODE_TCVN3,
	CTL_CODE_VNIWIN,
	CTL_CODE_COMPOUND,
	CTL_CODE_1258,
	CTL_SW_CTRL,
	CTL_SW_ALT,
	CTL_SW_WIN,
	CTL_SW_SHIFT,
	CTL_SW_KEY_CAPTURE,
	CTL_SW_BEEP,

	CTL_TAB_ENGINE,
	CTL_TAB_MINDFUL,
	CTL_TAB_MACRO,
	CTL_TAB_SYSTEM,

	// Tab 0: Bộ gõ
	CTL_OPT_SPELLING,
	CTL_OPT_RESTORE_WRONG,
	CTL_OPT_MODERN_ORTHO,
	CTL_OPT_FIX_BROWSER,
	CTL_OPT_SMART_SWITCH,
	CTL_OPT_REMEMBER_CODE,
	CTL_OPT_CAPS_FIRST,
	CTL_OPT_ALLOW_ZWFJ,
	CTL_OPT_TEMP_OFF_SPELL,
	CTL_OPT_TEMP_OFF_APP,
	CTL_OPT_OTHER_LANG,

	// Tab 1: Tỉnh thức & Tìm nhanh
	CTL_OPT_QUICK_SEARCH,
	CTL_ACT_OPEN_QUICK_SEARCH,
	CTL_OPT_MOOD_WATCH,
	CTL_OPT_BELL,
	CTL_ACT_BELL_SETTINGS,

	// Tab 2: Gõ tắt & Chuyển mã
	CTL_OPT_USE_MACRO,
	CTL_OPT_MACRO_ENGLISH,
	CTL_OPT_MACRO_AUTOCAPS,
	CTL_OPT_QUICK_TELEX,
	CTL_OPT_QUICK_START,
	CTL_OPT_QUICK_END,
	CTL_ACT_MACRO_TABLE,
	CTL_ACT_CONVERT_TOOL,

	// Tab 3: Hệ thống & Thông tin
	CTL_OPT_RUN_STARTUP,
	CTL_OPT_SHOW_ON_START,
	CTL_OPT_RUN_AS_ADMIN,
	CTL_OPT_DESKTOP_SHORTCUT,
	CTL_OPT_GRAY_ICON,
	CTL_OPT_METRO_APP,
	CTL_OPT_USE_CLIPBOARD,
	CTL_OPT_FIX_CHROMIUM,
	CTL_ACT_GITHUB,

	// Footer
	CTL_BTN_EXIT,
	CTL_BTN_DEFAULT,
	CTL_BTN_CLOSE
};

struct HitZone {
	int id = CTL_NONE;
	RECT rect = {};
	bool enabled = true;
};

struct CalmPalette {
	bool isDark = false;
	COLORREF bg;
	COLORREF card;
	COLORREF cardAlt;
	COLORREF border;
	COLORREF divider;
	COLORREF accent;
	COLORREF accentHover;
	COLORREF accentText;
	COLORREF headerBg;
	COLORREF headerSub;
	COLORREF textPrimary;
	COLORREF textSecondary;
	COLORREF textMuted;
	COLORREF pillBg;
	COLORREF pillHover;
	COLORREF toggleOff;
	COLORREF danger;
	COLORREF dangerBg;
};

bool IsSystemDarkMode() {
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

CalmPalette GetCalmPalette() {
	if (IsSystemDarkMode()) {
		return {
			true,
			RGB(17, 20, 19),
			RGB(26, 31, 29),
			RGB(34, 42, 39),
			RGB(52, 62, 58),
			RGB(44, 52, 49),
			RGB(46, 155, 118),
			RGB(60, 174, 135),
			RGB(255, 255, 255),
			RGB(22, 66, 51),
			RGB(196, 224, 213),
			RGB(238, 242, 240),
			RGB(158, 170, 164),
			RGB(115, 126, 121),
			RGB(36, 43, 40),
			RGB(48, 57, 53),
			RGB(72, 82, 78),
			RGB(235, 108, 108),
			RGB(62, 30, 32)
		};
	}
	return {
		false,
		RGB(245, 246, 244),
		RGB(255, 255, 255),
		RGB(231, 240, 236),
		RGB(214, 222, 218),
		RGB(228, 233, 230),
		RGB(31, 107, 82),
		RGB(46, 125, 91),
		RGB(255, 255, 255),
		RGB(31, 107, 82),
		RGB(214, 234, 226),
		RGB(22, 30, 27),
		RGB(92, 104, 98),
		RGB(130, 140, 135),
		RGB(236, 240, 238),
		RGB(223, 232, 228),
		RGB(194, 204, 199),
		RGB(185, 56, 56),
		RGB(252, 236, 236)
	};
}

void ApplyControlDwm(HWND hwnd, bool dark) {
	HMODULE hDwm = LoadLibraryW(L"dwmapi.dll");
	if (!hDwm) return;
	typedef HRESULT(WINAPI* PFN_DwmSetWindowAttribute)(HWND, DWORD, LPCVOID, DWORD);
	auto pfn = reinterpret_cast<PFN_DwmSetWindowAttribute>(GetProcAddress(hDwm, "DwmSetWindowAttribute"));
	if (pfn) {
		BOOL darkVal = dark ? TRUE : FALSE;
		pfn(hwnd, 20, &darkVal, sizeof(darkVal));
		DWORD corner = 2;
		pfn(hwnd, 33, &corner, sizeof(corner));
	}
	FreeLibrary(hDwm);
}

void DrawRoundRectFill(HDC hdc, const RECT& r, int radius, COLORREF fill, COLORREF border, bool drawBorder = true) {
	HBRUSH br = CreateSolidBrush(fill);
	HPEN pen = drawBorder ? CreatePen(PS_SOLID, 1, border) : reinterpret_cast<HPEN>(GetStockObject(NULL_PEN));
	HGDIOBJ oldBr = SelectObject(hdc, br);
	HGDIOBJ oldPen = SelectObject(hdc, pen);
	RoundRect(hdc, r.left, r.top, r.right, r.bottom, radius, radius);
	SelectObject(hdc, oldPen);
	SelectObject(hdc, oldBr);
	if (drawBorder) DeleteObject(pen);
	DeleteObject(br);
}

std::wstring FormatSwitchKeyLabel(UINT16 code) {
	if (code == 0xFE || code == 0) return L"Trống";
	if (code == KEY_SPACE || code == VK_SPACE) return L"Space";
	if ((code >= 'A' && code <= 'Z') || (code >= '0' && code <= '9')) {
		wchar_t s[2] = { static_cast<wchar_t>(code), 0 };
		return s;
	}
	wchar_t buf[32] = {};
	UINT scan = MapVirtualKeyW(code, MAPVK_VK_TO_VSC);
	if (scan && GetKeyNameTextW(static_cast<LONG>(scan << 16), buf, 32) > 0) {
		return buf;
	}
	wchar_t hex[16];
	wsprintfW(hex, L"#%02X", code);
	return hex;
}

} // namespace

struct MainControlDialog::Impl {
	MainControlDialog* owner = nullptr;
	HINSTANCE hInst = nullptr;
	HWND hwnd = nullptr;
	DWORD dpi = 96;
	int activeTab = 0;
	int hoverId = CTL_NONE;
	bool capturingSwitchKey = false;
	CalmPalette pal;
	std::vector<HitZone> hits;

	HFONT fHeader = nullptr;
	HFONT fTitle = nullptr;
	HFONT fBody = nullptr;
	HFONT fBodyBold = nullptr;
	HFONT fSmall = nullptr;

	int S(int px) const {
		return MulDiv(px, static_cast<int>(dpi), 96);
	}

	void RebuildFonts() {
		if (fHeader) DeleteObject(fHeader);
		if (fTitle) DeleteObject(fTitle);
		if (fBody) DeleteObject(fBody);
		if (fBodyBold) DeleteObject(fBodyBold);
		if (fSmall) DeleteObject(fSmall);

		fHeader = CreateFontW(-S(19), 0, 0, 0, FW_BOLD, FALSE, FALSE, FALSE,
			DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
			DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
		fTitle = CreateFontW(-S(14), 0, 0, 0, FW_SEMIBOLD, FALSE, FALSE, FALSE,
			DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
			DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
		fBody = CreateFontW(-S(13), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
			DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
			DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
		fBodyBold = CreateFontW(-S(13), 0, 0, 0, FW_SEMIBOLD, FALSE, FALSE, FALSE,
			DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
			DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
		fSmall = CreateFontW(-S(11), 0, 0, 0, FW_NORMAL, FALSE, FALSE, FALSE,
			DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, CLEARTYPE_QUALITY,
			DEFAULT_PITCH | FF_SWISS, L"Segoe UI");
	}

	void DestroyFonts() {
		if (fHeader) { DeleteObject(fHeader); fHeader = nullptr; }
		if (fTitle) { DeleteObject(fTitle); fTitle = nullptr; }
		if (fBody) { DeleteObject(fBody); fBody = nullptr; }
		if (fBodyBold) { DeleteObject(fBodyBold); fBodyBold = nullptr; }
		if (fSmall) { DeleteObject(fSmall); fSmall = nullptr; }
	}

	void AddHit(int id, const RECT& r, bool enabled = true) {
		hits.push_back({ id, r, enabled });
	}

	int HitTestPoint(int x, int y) const {
		POINT pt = { x, y };
		for (auto it = hits.rbegin(); it != hits.rend(); ++it) {
			if (it->enabled && PtInRect(&it->rect, pt)) {
				return it->id;
			}
		}
		return CTL_NONE;
	}

	void DrawPill(HDC hdc, int id, const RECT& r, const wchar_t* text, bool active, bool accentStyle = false, bool dangerStyle = false) {
		AddHit(id, r, true);
		bool hover = (hoverId == id);
		COLORREF fill = pal.pillBg;
		COLORREF border = pal.border;
		COLORREF txt = pal.textPrimary;

		if (dangerStyle) {
			fill = hover ? pal.dangerBg : pal.card;
			border = pal.danger;
			txt = pal.danger;
		} else if (active || accentStyle) {
			fill = hover ? pal.accentHover : pal.accent;
			border = fill;
			txt = pal.accentText;
		} else if (hover) {
			fill = pal.pillHover;
		}

		DrawRoundRectFill(hdc, r, S(12), fill, border, !(active || accentStyle));
		SelectObject(hdc, (active || accentStyle) ? fBodyBold : fBody);
		SetTextColor(hdc, txt);
		RECT rt = r;
		DrawTextW(hdc, text, -1, &rt, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);
	}

	void DrawToggleRow(HDC hdc, int id, const RECT& r, const wchar_t* label, bool checked, bool enabled = true, const wchar_t* sublabel = nullptr) {
		AddHit(id, r, enabled);
		bool hover = enabled && (hoverId == id);
		if (hover) {
			DrawRoundRectFill(hdc, r, S(10), pal.pillBg, pal.pillBg, false);
		}

		int swW = S(36);
		int swH = S(20);
		int swX = r.right - S(8) - swW;
		int swY = r.top + ((r.bottom - r.top) - swH) / 2;
		RECT rcSw = { swX, swY, swX + swW, swY + swH };

		COLORREF trackCol = checked ? (enabled ? pal.accent : pal.toggleOff) : pal.toggleOff;
		DrawRoundRectFill(hdc, rcSw, swH, trackCol, trackCol, false);

		int knobSz = S(14);
		int pad = S(3);
		int kx = checked ? (rcSw.right - pad - knobSz) : (rcSw.left + pad);
		int ky = rcSw.top + pad;
		HBRUSH kb = CreateSolidBrush(RGB(255, 255, 255));
		HPEN kp = reinterpret_cast<HPEN>(GetStockObject(NULL_PEN));
		HGDIOBJ ob = SelectObject(hdc, kb);
		HGDIOBJ op = SelectObject(hdc, kp);
		Ellipse(hdc, kx, ky, kx + knobSz, ky + knobSz);
		SelectObject(hdc, op);
		SelectObject(hdc, ob);
		DeleteObject(kb);

		RECT rcTxt = { r.left + S(10), r.top + S(3), swX - S(10), r.bottom - S(3) };
		if (sublabel && sublabel[0] != L'\0') {
			RECT rcTop = { rcTxt.left, r.top + S(5), rcTxt.right, r.top + S(23) };
			RECT rcSub = { rcTxt.left, r.top + S(23), rcTxt.right, r.bottom - S(4) };
			SelectObject(hdc, fBodyBold);
			SetTextColor(hdc, enabled ? pal.textPrimary : pal.textMuted);
			DrawTextW(hdc, label, -1, &rcTop, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
			SelectObject(hdc, fSmall);
			SetTextColor(hdc, enabled ? pal.textSecondary : pal.textMuted);
			DrawTextW(hdc, sublabel, -1, &rcSub, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
		} else {
			SelectObject(hdc, fBody);
			SetTextColor(hdc, enabled ? pal.textPrimary : pal.textMuted);
			DrawTextW(hdc, label, -1, &rcTxt, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);
		}
	}

	void Paint(HWND wnd) {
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
		hits.clear();

		HBRUSH bgBr = CreateSolidBrush(pal.bg);
		FillRect(hdc, &rc, bgBr);
		DeleteObject(bgBr);

		const int margin = S(16);
		const int contentW = w - margin * 2;

		// 1. Header Deep Jade card
		RECT rcHeader = { margin, S(14), w - margin, S(78) };
		DrawRoundRectFill(hdc, rcHeader, S(16), pal.headerBg, pal.headerBg, false);

		std::wstring ver = OpenKeyHelper::getVersionString();
		std::wstring titleStr = L"MindfulKey " + ver;
		SelectObject(hdc, fHeader);
		SetTextColor(hdc, RGB(255, 255, 255));
		RECT rcTitle = { rcHeader.left + S(18), rcHeader.top + S(10), rcHeader.right - S(190), rcHeader.top + S(36) };
		DrawTextW(hdc, titleStr.c_str(), -1, &rcTitle, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

		SelectObject(hdc, fSmall);
		SetTextColor(hdc, pal.headerSub);
		RECT rcSub = { rcHeader.left + S(18), rcHeader.top + S(37), rcHeader.right - S(190), rcHeader.bottom - S(10) };
		DrawTextW(hdc, L"Bộ gõ Tỉnh thức & Tìm nhanh toàn máy (Alt + Space)", -1, &rcSub, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS | DT_NOPREFIX);

		RECT rcLang = { rcHeader.right - S(178), rcHeader.top + S(14), rcHeader.right - S(14), rcHeader.bottom - S(14) };
		AddHit(CTL_LANG_TOGGLE, rcLang, true);
		bool langHover = (hoverId == CTL_LANG_TOGGLE);
		COLORREF langFill = vLanguage
			? (langHover ? RGB(242, 252, 247) : RGB(255, 255, 255))
			: (langHover ? RGB(54, 114, 92) : RGB(41, 92, 74));
		DrawRoundRectFill(hdc, rcLang, S(14), langFill, RGB(140, 200, 176), !vLanguage);
		SelectObject(hdc, fBodyBold);
		SetTextColor(hdc, vLanguage ? RGB(22, 82, 62) : RGB(230, 244, 238));
		DrawTextW(hdc, vLanguage ? L"Tiếng Việt (V)" : L"English (E)", -1, &rcLang, DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

		// 2. Quick Bar card (Kiểu gõ / Bảng mã / Phím chuyển)
		RECT rcQuick = { margin, S(88), w - margin, S(202) };
		DrawRoundRectFill(hdc, rcQuick, S(16), pal.card, pal.border, true);

		int labelX = rcQuick.left + S(16);
		int labelW = S(96);
		int ctrlX = labelX + labelW;
		int rowH = S(28);

		// Row 1: Kiểu gõ
		int y1 = rcQuick.top + S(10);
		SelectObject(hdc, fBodyBold);
		SetTextColor(hdc, pal.textSecondary);
		RECT rcL1 = { labelX, y1, ctrlX - S(6), y1 + rowH };
		DrawTextW(hdc, L"Kiểu gõ", -1, &rcL1, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

		const wchar_t* inputNames[] = { L"Telex", L"VNI", L"Simple Telex" };
		const int inputIds[] = { CTL_INPUT_TELEX, CTL_INPUT_VNI, CTL_INPUT_SIMPLE_TELEX };
		const int inputWidths[] = { S(76), S(68), S(114) };
		int px = ctrlX;
		for (int i = 0; i < 3; ++i) {
			RECT rp = { px, y1, px + inputWidths[i], y1 + rowH };
			DrawPill(hdc, inputIds[i], rp, inputNames[i], vInputType == i);
			px += inputWidths[i] + S(8);
		}

		// Row 2: Bảng mã
		int y2 = y1 + S(34);
		SelectObject(hdc, fBodyBold);
		SetTextColor(hdc, pal.textSecondary);
		RECT rcL2 = { labelX, y2, ctrlX - S(6), y2 + rowH };
		DrawTextW(hdc, L"Bảng mã", -1, &rcL2, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

		const wchar_t* codeNames[] = { L"Unicode", L"TCVN3", L"VNI Win", L"Tổ hợp", L"CP 1258" };
		const int codeIds[] = { CTL_CODE_UNICODE, CTL_CODE_TCVN3, CTL_CODE_VNIWIN, CTL_CODE_COMPOUND, CTL_CODE_1258 };
		const int codeWidths[] = { S(84), S(74), S(80), S(74), S(78) };
		px = ctrlX;
		for (int i = 0; i < 5; ++i) {
			RECT rp = { px, y2, px + codeWidths[i], y2 + rowH };
			DrawPill(hdc, codeIds[i], rp, codeNames[i], vCodeTable == i);
			px += codeWidths[i] + S(8);
		}

		// Row 3: Phím chuyển + Beep
		int y3 = y2 + S(34);
		SelectObject(hdc, fBodyBold);
		SetTextColor(hdc, pal.textSecondary);
		RECT rcL3 = { labelX, y3, ctrlX - S(6), y3 + rowH };
		DrawTextW(hdc, L"Phím chuyển", -1, &rcL3, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX);

		const wchar_t* modNames[] = { L"Ctrl", L"Alt", L"Win", L"Shift" };
		const int modIds[] = { CTL_SW_CTRL, CTL_SW_ALT, CTL_SW_WIN, CTL_SW_SHIFT };
		const bool modOn[] = {
			HAS_CONTROL(vSwitchKeyStatus) != 0,
			HAS_OPTION(vSwitchKeyStatus) != 0,
			HAS_COMMAND(vSwitchKeyStatus) != 0,
			HAS_SHIFT(vSwitchKeyStatus) != 0
		};
		px = ctrlX;
		for (int i = 0; i < 4; ++i) {
			int mw = S(54);
			RECT rp = { px, y3, px + mw, y3 + rowH };
			DrawPill(hdc, modIds[i], rp, modNames[i], modOn[i]);
			px += mw + S(6);
		}

		RECT rcKey = { px + S(4), y3, px + S(104), y3 + rowH };
		std::wstring keyStr = capturingSwitchKey
			? L"Nhấn phím..."
			: FormatSwitchKeyLabel(static_cast<UINT16>((vSwitchKeyStatus >> 24) & 0xFF));
		DrawPill(hdc, CTL_SW_KEY_CAPTURE, rcKey, keyStr.c_str(), capturingSwitchKey);

		RECT rcBeep = { rcQuick.right - S(16) - S(96), y3, rcQuick.right - S(16), y3 + rowH };
		DrawPill(hdc, CTL_SW_BEEP, rcBeep, L"Kêu Beep", HAS_BEEP(vSwitchKeyStatus) != 0);

		// 3. Tab Strip
		int tabY = S(214);
		int tabH = S(34);
		const wchar_t* tabLabels[] = {
			L"Bộ gõ",
			L"Tỉnh thức & Tìm nhanh",
			L"Gõ tắt & Chuyển mã",
			L"Hệ thống & Thông tin"
		};
		const int tabIds[] = { CTL_TAB_ENGINE, CTL_TAB_MINDFUL, CTL_TAB_MACRO, CTL_TAB_SYSTEM };
		int tabGap = S(8);
		int tabW = (contentW - tabGap * 3) / 4;
		for (int i = 0; i < 4; ++i) {
			RECT rt = { margin + i * (tabW + tabGap), tabY, margin + i * (tabW + tabGap) + tabW, tabY + tabH };
			DrawPill(hdc, tabIds[i], rt, tabLabels[i], activeTab == i);
		}

		// 4. Tab Content Card
		RECT rcBody = { margin, S(258), w - margin, h - S(68) };
		DrawRoundRectFill(hdc, rcBody, S(16), pal.card, pal.border, true);

		int colPad = S(14);
		int colGap = S(14);
		int innerW = (rcBody.right - rcBody.left) - colPad * 2;
		int colW = (innerW - colGap) / 2;
		int col1X = rcBody.left + colPad;
		int col2X = col1X + colW + colGap;

		if (activeTab == 0) {
			int tRowH = S(36);
			int ty = rcBody.top + S(12);
			const bool spOn = (vCheckSpelling != 0);
			DrawToggleRow(hdc, CTL_OPT_SPELLING, { col1X, ty, col1X + colW, ty + tRowH }, L"Kiểm tra chính tả", spOn);
			DrawToggleRow(hdc, CTL_OPT_RESTORE_WRONG, { col1X, ty + tRowH, col1X + colW, ty + tRowH * 2 }, L"Tự khôi phục phím với từ sai", vRestoreIfWrongSpelling != 0, spOn);
			DrawToggleRow(hdc, CTL_OPT_MODERN_ORTHO, { col1X, ty + tRowH * 2, col1X + colW, ty + tRowH * 3 }, L"Đặt dấu oà, uý (thay vì òa, úy)", vUseModernOrthography != 0);
			DrawToggleRow(hdc, CTL_OPT_FIX_BROWSER, { col1X, ty + tRowH * 3, col1X + colW, ty + tRowH * 4 }, L"Sửa lỗi gợi ý (trình duyệt, Excel)", vFixRecommendBrowser != 0);
			DrawToggleRow(hdc, CTL_OPT_SMART_SWITCH, { col1X, ty + tRowH * 4, col1X + colW, ty + tRowH * 5 }, L"Loại trừ ứng dụng thông minh", vUseSmartSwitchKey != 0);
			DrawToggleRow(hdc, CTL_OPT_REMEMBER_CODE, { col1X, ty + tRowH * 5, col1X + colW, ty + tRowH * 6 }, L"Tự ghi nhớ bảng mã theo app", vRememberCode != 0);

			DrawToggleRow(hdc, CTL_OPT_CAPS_FIRST, { col2X, ty, col2X + colW, ty + tRowH }, L"Viết hoa chữ cái đầu câu", vUpperCaseFirstChar != 0);
			DrawToggleRow(hdc, CTL_OPT_ALLOW_ZWFJ, { col2X, ty + tRowH, col2X + colW, ty + tRowH * 2 }, L"Cho phép z, w, j, f làm phụ âm đầu", vAllowConsonantZFWJ != 0, spOn);
			DrawToggleRow(hdc, CTL_OPT_TEMP_OFF_SPELL, { col2X, ty + tRowH * 2, col2X + colW, ty + tRowH * 3 }, L"Tạm tắt chính tả bằng phím Ctrl", vTempOffSpelling != 0, spOn);
			DrawToggleRow(hdc, CTL_OPT_TEMP_OFF_APP, { col2X, ty + tRowH * 3, col2X + colW, ty + tRowH * 4 }, L"Tạm tắt MindfulKey bằng phím Alt", vTempOffOpenKey != 0);
			DrawToggleRow(hdc, CTL_OPT_OTHER_LANG, { col2X, ty + tRowH * 4, col2X + colW, ty + tRowH * 5 }, L"Cho phép gõ các ngôn ngữ khác", vOtherLanguage != 0);
		} else if (activeTab == 1) {
			int my = rcBody.top + S(18);
			int rowCardH = S(58);
			int btnW = S(150);
			RECT r1 = { col1X, my, rcBody.right - colPad - btnW - S(12), my + rowCardH };
			DrawToggleRow(hdc, CTL_OPT_QUICK_SEARCH, r1, L"Tìm nhanh tệp & lệnh (Alt + Space)", vQuickSearch != 0, true,
				L"Dùng Everything 1.5 đóng kèm hoặc tìm cục bộ, kéo giãn & xem trước");
			RECT b1 = { r1.right + S(12), my + S(12), rcBody.right - colPad, my + rowCardH - S(12) };
			DrawPill(hdc, CTL_ACT_OPEN_QUICK_SEARCH, b1, L"Mở Tìm nhanh", false, true);

			int my2 = my + rowCardH + S(12);
			RECT r2 = { col1X, my2, rcBody.right - colPad, my2 + rowCardH };
			DrawToggleRow(hdc, CTL_OPT_MOOD_WATCH, r2, L"Nhắc tâm cảm xúc khi gõ", vMoodWatch != 0, true,
				L"Chạy ngầm 100% trên máy, nhắc nhẹ khi phát hiện ngôn từ căng thẳng");

			int my3 = my2 + rowCardH + S(12);
			wchar_t bellDesc[128];
			wsprintfW(bellDesc, L"Nhắc mỗi %d phút trong khung %02d:00 – %02d:00", vBellInterval, vBellFrom, vBellTo);
			RECT r3 = { col1X, my3, rcBody.right - colPad - btnW - S(12), my3 + rowCardH };
			DrawToggleRow(hdc, CTL_OPT_BELL, r3, L"Chuông tỉnh thức", vBell != 0, true, bellDesc);
			RECT b3 = { r3.right + S(12), my3 + S(12), rcBody.right - colPad, my3 + rowCardH - S(12) };
			DrawPill(hdc, CTL_ACT_BELL_SETTINGS, b3, L"Cài đặt Chuông...", false);
		} else if (activeTab == 2) {
			int tRowH = S(42);
			int ty = rcBody.top + S(16);
			DrawToggleRow(hdc, CTL_OPT_USE_MACRO, { col1X, ty, col1X + colW, ty + tRowH }, L"Cho phép gõ tắt", vUseMacro != 0);
			DrawToggleRow(hdc, CTL_OPT_MACRO_ENGLISH, { col1X, ty + tRowH, col1X + colW, ty + tRowH * 2 }, L"Gõ tắt cả khi tắt tiếng Việt", vUseMacroInEnglishMode != 0);
			DrawToggleRow(hdc, CTL_OPT_MACRO_AUTOCAPS, { col1X, ty + tRowH * 2, col1X + colW, ty + tRowH * 3 }, L"Tự động viết hoa theo phím tắt", vAutoCapsMacro != 0);

			DrawToggleRow(hdc, CTL_OPT_QUICK_TELEX, { col2X, ty, col2X + colW, ty + tRowH }, L"Gõ nhanh (cc=ch, gg=gi, nn=ng...)", vQuickTelex != 0);
			DrawToggleRow(hdc, CTL_OPT_QUICK_START, { col2X, ty + tRowH, col2X + colW, ty + tRowH * 2 }, L"Phụ âm đầu: f→ph, j→gi, w→qu", vQuickStartConsonant != 0);
			DrawToggleRow(hdc, CTL_OPT_QUICK_END, { col2X, ty + tRowH * 2, col2X + colW, ty + tRowH * 3 }, L"Phụ âm cuối: g→ng, h→nh, k→ch", vQuickEndConsonant != 0);

			int actY = rcBody.bottom - S(52);
			RECT bm = { col1X, actY, col1X + S(186), actY + S(34) };
			DrawPill(hdc, CTL_ACT_MACRO_TABLE, bm, L"Mở Bảng gõ tắt...", false, true);
			RECT bc = { bm.right + S(12), actY, bm.right + S(198), actY + S(34) };
			DrawPill(hdc, CTL_ACT_CONVERT_TOOL, bc, L"Công cụ chuyển mã...", false);
		} else {
			int tRowH = S(36);
			int ty = rcBody.top + S(12);
			DrawToggleRow(hdc, CTL_OPT_RUN_STARTUP, { col1X, ty, col1X + colW, ty + tRowH }, L"Khởi động cùng Windows", vRunWithWindows != 0);
			DrawToggleRow(hdc, CTL_OPT_SHOW_ON_START, { col1X, ty + tRowH, col1X + colW, ty + tRowH * 2 }, L"Hiện bảng này khi khởi động", vShowOnStartUp != 0);
			DrawToggleRow(hdc, CTL_OPT_RUN_AS_ADMIN, { col1X, ty + tRowH * 2, col1X + colW, ty + tRowH * 3 }, L"Chạy với quyền Admin", vRunAsAdmin != 0);
			DrawToggleRow(hdc, CTL_OPT_DESKTOP_SHORTCUT, { col1X, ty + tRowH * 3, col1X + colW, ty + tRowH * 4 }, L"Tạo biểu tượng trên Desktop", vCreateDesktopShortcut != 0);

			DrawToggleRow(hdc, CTL_OPT_GRAY_ICON, { col2X, ty, col2X + colW, ty + tRowH }, L"Biểu tượng khay tối giản", vUseGrayIcon != 0);
			DrawToggleRow(hdc, CTL_OPT_METRO_APP, { col2X, ty + tRowH, col2X + colW, ty + tRowH * 2 }, L"Hỗ trợ ứng dụng Metro", vSupportMetroApp != 0);
			DrawToggleRow(hdc, CTL_OPT_USE_CLIPBOARD, { col2X, ty + tRowH * 2, col2X + colW, ty + tRowH * 3 }, L"Dùng Clipboard để gửi phím", vSendKeyStepByStep == 0);
			DrawToggleRow(hdc, CTL_OPT_FIX_CHROMIUM, { col2X, ty + tRowH * 3, col2X + colW, ty + tRowH * 4 }, L"Sửa lỗi trình duyệt Chromium", vFixChromiumBrowser != 0, vFixRecommendBrowser != 0);

			RECT rcInfo = { col1X, rcBody.bottom - S(58), rcBody.right - colPad, rcBody.bottom - S(12) };
			DrawRoundRectFill(hdc, rcInfo, S(10), pal.cardAlt, pal.border, true);
			SelectObject(hdc, fSmall);
			SetTextColor(hdc, pal.textSecondary);
			RECT rcInfoTxt = { rcInfo.left + S(12), rcInfo.top + S(6), rcInfo.right - S(146), rcInfo.bottom - S(6) };
			DrawTextW(hdc, L"MindfulKey (nền OpenKey GPLv3 · Mai Vũ Tuyên © 2019)\r\nBản Windows sửa lỗi PowerPoint + Tìm nhanh Everything",
				-1, &rcInfoTxt, DT_LEFT | DT_VCENTER | DT_WORDBREAK | DT_NOPREFIX);
			RECT rcGit = { rcInfo.right - S(116), rcInfo.top + S(8), rcInfo.right - S(10), rcInfo.bottom - S(8) };
			DrawPill(hdc, CTL_ACT_GITHUB, rcGit, L"Mã nguồn", false);
		}

		// 5. Footer
		int footY = h - S(52);
		int footH = S(36);
		DrawPill(hdc, CTL_BTN_EXIT, { margin, footY, margin + S(132), footY + footH }, L"Tắt MindfulKey", false, false, true);
		DrawPill(hdc, CTL_BTN_DEFAULT, { margin + S(144), footY, margin + S(260), footY + footH }, L"Cài đặt gốc", false);
		DrawPill(hdc, CTL_BTN_CLOSE, { w - margin - S(116), footY, w - margin, footY + footH }, L"Đóng", true, true);

		BitBlt(hdcScreen, 0, 0, w, h, hdc, 0, 0, SRCCOPY);
		SelectObject(hdc, oldBmp);
		DeleteObject(bmp);
		DeleteDC(hdc);
		EndPaint(wnd, &ps);
	}

	void HandleClick(int id) {
		if (id != CTL_SW_KEY_CAPTURE && capturingSwitchKey) {
			capturingSwitchKey = false;
		}
		switch (id) {
		case CTL_LANG_TOGGLE:
			AppDelegate::getInstance()->onToggleVietnamese();
			break;
		case CTL_INPUT_TELEX:
			APP_SET_DATA(vInputType, 0);
			break;
		case CTL_INPUT_VNI:
			APP_SET_DATA(vInputType, 1);
			break;
		case CTL_INPUT_SIMPLE_TELEX:
			APP_SET_DATA(vInputType, 2);
			break;
		case CTL_CODE_UNICODE:
		case CTL_CODE_TCVN3:
		case CTL_CODE_VNIWIN:
		case CTL_CODE_COMPOUND:
		case CTL_CODE_1258: {
			int code = id - CTL_CODE_UNICODE;
			APP_SET_DATA(vCodeTable, code);
			if (vRememberCode) {
				setAppInputMethodStatus(OpenKeyHelper::getFrontMostAppExecuteName(), vLanguage | (vCodeTable << 1));
				saveSmartSwitchKeyData();
			}
			break;
		}
		case CTL_SW_CTRL:
			vSwitchKeyStatus ^= 0x100;
			APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
			break;
		case CTL_SW_ALT:
			vSwitchKeyStatus ^= 0x200;
			APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
			break;
		case CTL_SW_WIN:
			vSwitchKeyStatus ^= 0x400;
			APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
			break;
		case CTL_SW_SHIFT:
			vSwitchKeyStatus ^= 0x800;
			APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
			break;
		case CTL_SW_KEY_CAPTURE:
			capturingSwitchKey = !capturingSwitchKey;
			break;
		case CTL_SW_BEEP:
			vSwitchKeyStatus ^= 0x8000;
			APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
			break;

		case CTL_TAB_ENGINE: activeTab = 0; break;
		case CTL_TAB_MINDFUL: activeTab = 1; break;
		case CTL_TAB_MACRO: activeTab = 2; break;
		case CTL_TAB_SYSTEM: activeTab = 3; break;

		case CTL_OPT_SPELLING:
			APP_SET_DATA(vCheckSpelling, vCheckSpelling ? 0 : 1);
			vSetCheckSpelling();
			break;
		case CTL_OPT_RESTORE_WRONG:
			APP_SET_DATA(vRestoreIfWrongSpelling, vRestoreIfWrongSpelling ? 0 : 1);
			break;
		case CTL_OPT_MODERN_ORTHO:
			APP_SET_DATA(vUseModernOrthography, vUseModernOrthography ? 0 : 1);
			break;
		case CTL_OPT_FIX_BROWSER:
			APP_SET_DATA(vFixRecommendBrowser, vFixRecommendBrowser ? 0 : 1);
			break;
		case CTL_OPT_SMART_SWITCH:
			APP_SET_DATA(vUseSmartSwitchKey, vUseSmartSwitchKey ? 0 : 1);
			break;
		case CTL_OPT_REMEMBER_CODE:
			APP_SET_DATA(vRememberCode, vRememberCode ? 0 : 1);
			break;
		case CTL_OPT_CAPS_FIRST:
			APP_SET_DATA(vUpperCaseFirstChar, vUpperCaseFirstChar ? 0 : 1);
			break;
		case CTL_OPT_ALLOW_ZWFJ:
			APP_SET_DATA(vAllowConsonantZFWJ, vAllowConsonantZFWJ ? 0 : 1);
			break;
		case CTL_OPT_TEMP_OFF_SPELL:
			APP_SET_DATA(vTempOffSpelling, vTempOffSpelling ? 0 : 1);
			break;
		case CTL_OPT_TEMP_OFF_APP:
			APP_SET_DATA(vTempOffOpenKey, vTempOffOpenKey ? 0 : 1);
			break;
		case CTL_OPT_OTHER_LANG:
			APP_SET_DATA(vOtherLanguage, vOtherLanguage ? 0 : 1);
			break;

		case CTL_OPT_QUICK_SEARCH:
			QuickSearch_ToggleEnabled();
			break;
		case CTL_ACT_OPEN_QUICK_SEARCH:
			QuickSearch_Show();
			break;
		case CTL_OPT_MOOD_WATCH:
			MoodWatch_Toggle();
			break;
		case CTL_OPT_BELL:
			APP_SET_DATA(vBell, vBell ? 0 : 1);
			Bell_ApplySettings();
			break;
		case CTL_ACT_BELL_SETTINGS:
			Bell_ShowSettings(hwnd);
			break;

		case CTL_OPT_USE_MACRO:
			APP_SET_DATA(vUseMacro, vUseMacro ? 0 : 1);
			break;
		case CTL_OPT_MACRO_ENGLISH:
			APP_SET_DATA(vUseMacroInEnglishMode, vUseMacroInEnglishMode ? 0 : 1);
			break;
		case CTL_OPT_MACRO_AUTOCAPS:
			APP_SET_DATA(vAutoCapsMacro, vAutoCapsMacro ? 0 : 1);
			break;
		case CTL_OPT_QUICK_TELEX:
			APP_SET_DATA(vQuickTelex, vQuickTelex ? 0 : 1);
			break;
		case CTL_OPT_QUICK_START:
			APP_SET_DATA(vQuickStartConsonant, vQuickStartConsonant ? 0 : 1);
			break;
		case CTL_OPT_QUICK_END:
			APP_SET_DATA(vQuickEndConsonant, vQuickEndConsonant ? 0 : 1);
			break;
		case CTL_ACT_MACRO_TABLE:
			AppDelegate::getInstance()->onMacroTable();
			break;
		case CTL_ACT_CONVERT_TOOL:
			AppDelegate::getInstance()->onConvertTool();
			break;

		case CTL_OPT_RUN_STARTUP:
			APP_SET_DATA(vRunWithWindows, vRunWithWindows ? 0 : 1);
			OpenKeyHelper::registerRunOnStartup(vRunWithWindows);
			break;
		case CTL_OPT_SHOW_ON_START:
			APP_SET_DATA(vShowOnStartUp, vShowOnStartUp ? 0 : 1);
			break;
		case CTL_OPT_RUN_AS_ADMIN:
			APP_SET_DATA(vRunAsAdmin, vRunAsAdmin ? 0 : 1);
			owner->requestRestartAsAdmin();
			break;
		case CTL_OPT_DESKTOP_SHORTCUT:
			APP_SET_DATA(vCreateDesktopShortcut, vCreateDesktopShortcut ? 0 : 1);
			if (vCreateDesktopShortcut) OpenKeyManager::createDesktopShortcut();
			break;
		case CTL_OPT_GRAY_ICON:
			APP_SET_DATA(vUseGrayIcon, vUseGrayIcon ? 0 : 1);
			break;
		case CTL_OPT_METRO_APP:
			APP_SET_DATA(vSupportMetroApp, vSupportMetroApp ? 0 : 1);
			break;
		case CTL_OPT_USE_CLIPBOARD:
			APP_SET_DATA(vSendKeyStepByStep, vSendKeyStepByStep ? 0 : 1);
			break;
		case CTL_OPT_FIX_CHROMIUM:
			APP_SET_DATA(vFixChromiumBrowser, vFixChromiumBrowser ? 0 : 1);
			break;
		case CTL_ACT_GITHUB:
			ShellExecuteW(nullptr, L"open", L"https://github.com/tuyenvm/OpenKey", nullptr, nullptr, SW_SHOWNORMAL);
			break;

		case CTL_BTN_EXIT:
			AppDelegate::getInstance()->onOpenKeyExit();
			return;
		case CTL_BTN_DEFAULT:
			if (MessageBoxW(hwnd,
					L"Bạn có chắc chắn muốn thiết lập lại cài đặt gốc?",
					L"MindfulKey",
					MB_ICONEXCLAMATION | MB_YESNO) == IDYES) {
				AppDelegate::getInstance()->onDefaultConfig();
			}
			break;
		case CTL_BTN_CLOSE:
			AppDelegate::getInstance()->closeDialog(owner);
			return;
		}
		SystemTrayHelper::updateData();
		if (hwnd && IsWindow(hwnd)) {
			InvalidateRect(hwnd, nullptr, FALSE);
		}
	}

	static LRESULT CALLBACK WndProc(HWND wnd, UINT msg, WPARAM wParam, LPARAM lParam) {
		if (msg == WM_NCCREATE) {
			auto* cs = reinterpret_cast<CREATESTRUCTW*>(lParam);
			auto* self = static_cast<Impl*>(cs->lpCreateParams);
			SetWindowLongPtrW(wnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(self));
			self->hwnd = wnd;
			return TRUE;
		}
		auto* self = reinterpret_cast<Impl*>(GetWindowLongPtrW(wnd, GWLP_USERDATA));
		if (!self) return DefWindowProcW(wnd, msg, wParam, lParam);

		switch (msg) {
		case WM_ERASEBKGND:
			return 1;
		case WM_PAINT:
			self->Paint(wnd);
			return 0;
		case WM_MOUSEMOVE: {
			int x = static_cast<short>(LOWORD(lParam));
			int y = static_cast<short>(HIWORD(lParam));
			int hit = self->HitTestPoint(x, y);
			if (hit != self->hoverId) {
				self->hoverId = hit;
				TRACKMOUSEEVENT tme = { sizeof(tme), TME_LEAVE, wnd, 0 };
				TrackMouseEvent(&tme);
				InvalidateRect(wnd, nullptr, FALSE);
			}
			SetCursor(LoadCursorW(nullptr, hit != CTL_NONE ? IDC_HAND : IDC_ARROW));
			return 0;
		}
		case WM_MOUSELEAVE:
			if (self->hoverId != CTL_NONE) {
				self->hoverId = CTL_NONE;
				InvalidateRect(wnd, nullptr, FALSE);
			}
			return 0;
		case WM_LBUTTONDOWN: {
			int x = static_cast<short>(LOWORD(lParam));
			int y = static_cast<short>(HIWORD(lParam));
			int hit = self->HitTestPoint(x, y);
			if (hit != CTL_NONE) {
				self->HandleClick(hit);
			} else if (self->capturingSwitchKey) {
				self->capturingSwitchKey = false;
				InvalidateRect(wnd, nullptr, FALSE);
			}
			return 0;
		}
		case WM_KEYDOWN: {
			UINT16 vk = static_cast<UINT16>(wParam);
			if (self->capturingSwitchKey) {
				if (vk == VK_ESCAPE) {
					self->capturingSwitchKey = false;
				} else if (vk == VK_DELETE || vk == VK_BACK) {
					self->owner->setSwitchKey(0xFE);
					self->capturingSwitchKey = false;
					SystemTrayHelper::updateData();
				} else if (vk != VK_SHIFT && vk != VK_CONTROL && vk != VK_MENU && vk != VK_LWIN && vk != VK_RWIN) {
					self->owner->setSwitchKey(vk);
					self->capturingSwitchKey = false;
					SystemTrayHelper::updateData();
				}
				InvalidateRect(wnd, nullptr, FALSE);
				return 0;
			}
			if (vk == VK_ESCAPE) {
				AppDelegate::getInstance()->closeDialog(self->owner);
				return 0;
			}
			break;
		}
		case WM_SETTINGCHANGE:
			self->pal = GetCalmPalette();
			ApplyControlDwm(wnd, self->pal.isDark);
			InvalidateRect(wnd, nullptr, TRUE);
			return 0;
		case WM_DPICHANGED: {
			self->dpi = HIWORD(wParam);
			self->RebuildFonts();
			const auto* r = reinterpret_cast<const RECT*>(lParam);
			SetWindowPos(wnd, nullptr, r->left, r->top, r->right - r->left, r->bottom - r->top,
				SWP_NOZORDER | SWP_NOACTIVATE);
			InvalidateRect(wnd, nullptr, TRUE);
			return 0;
		}
		case WM_CLOSE:
			AppDelegate::getInstance()->closeDialog(self->owner);
			return 0;
		}
		return DefWindowProcW(wnd, msg, wParam, lParam);
	}
};

MainControlDialog::MainControlDialog(const HINSTANCE& hInstance, const int& resourceId)
	: BaseDialog(hInstance, resourceId), impl_(new Impl()) {
	impl_->owner = this;
	impl_->hInst = hInstance ? hInstance : GetModuleHandleW(nullptr);
}

MainControlDialog::~MainControlDialog() {
	if (impl_) {
		impl_->DestroyFonts();
		delete impl_;
		impl_ = nullptr;
	}
}

void MainControlDialog::show() {
	if (hDlg && IsWindow(hDlg)) {
		bringOnTop();
		return;
	}

	WNDCLASSEXW wc = {};
	wc.cbSize = sizeof(wc);
	wc.style = CS_HREDRAW | CS_VREDRAW;
	wc.lpfnWndProc = Impl::WndProc;
	wc.hInstance = impl_->hInst;
	wc.hIcon = LoadIconW(impl_->hInst, MAKEINTRESOURCEW(IDI_APP_ICON));
	wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
	wc.lpszClassName = kControlWndClass;
	RegisterClassExW(&wc);

	HDC dc = GetDC(nullptr);
	if (dc) {
		impl_->dpi = static_cast<DWORD>(GetDeviceCaps(dc, LOGPIXELSX));
		if (impl_->dpi < 96) impl_->dpi = 96;
		ReleaseDC(nullptr, dc);
	}
	impl_->pal = GetCalmPalette();
	impl_->RebuildFonts();

	const int clientW = impl_->S(680);
	const int clientH = impl_->S(556);
	RECT wr = { 0, 0, clientW, clientH };
	const DWORD style = WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_MINIMIZEBOX | WS_CLIPCHILDREN;
	AdjustWindowRectEx(&wr, style, FALSE, 0);
	const int winW = wr.right - wr.left;
	const int winH = wr.bottom - wr.top;

	POINT cur = {};
	GetCursorPos(&cur);
	MONITORINFO mi = {};
	mi.cbSize = sizeof(mi);
	int x = 100, y = 100;
	if (GetMonitorInfoW(MonitorFromPoint(cur, MONITOR_DEFAULTTONEAREST), &mi)) {
		const RECT& work = mi.rcWork;
		x = work.left + ((work.right - work.left) - winW) / 2;
		y = work.top + ((work.bottom - work.top) - winH) / 2;
	}

	std::wstring title = L"MindfulKey " + OpenKeyHelper::getVersionString() + L" - Bộ gõ Tỉnh thức & Tìm nhanh";
	hDlg = CreateWindowExW(
		0,
		kControlWndClass,
		title.c_str(),
		style,
		x, y, winW, winH,
		nullptr, nullptr, impl_->hInst, impl_);
	if (hDlg) {
		ApplyControlDwm(hDlg, impl_->pal.isDark);
		ShowWindow(hDlg, SW_SHOWNORMAL);
		UpdateWindow(hDlg);
		SetForegroundWindow(hDlg);
	}
}

void MainControlDialog::bringOnTop() {
	if (!hDlg || !IsWindow(hDlg)) return;
	if (IsIconic(hDlg)) ShowWindow(hDlg, SW_RESTORE);
	SetForegroundWindow(hDlg);
	SetActiveWindow(hDlg);
}

void MainControlDialog::closeDialog() {
	if (hDlg && IsWindow(hDlg)) {
		DestroyWindow(hDlg);
	}
	hDlg = nullptr;
	impl_->hwnd = nullptr;
}

void MainControlDialog::fillData() {
	if (hDlg && IsWindow(hDlg)) {
		InvalidateRect(hDlg, nullptr, FALSE);
	}
}

INT_PTR MainControlDialog::eventProc(HWND, UINT, WPARAM, LPARAM) {
	return FALSE;
}

void MainControlDialog::setSwitchKey(const unsigned short& code) {
	vSwitchKeyStatus &= 0xFFFFFF00;
	vSwitchKeyStatus |= code;
	vSwitchKeyStatus &= 0x00FFFFFF;
	vSwitchKeyStatus |= ((unsigned int)code << 24);
	APP_SET_DATA(vSwitchKeyStatus, vSwitchKeyStatus);
}

void MainControlDialog::requestRestartAsAdmin() {
	OpenKeyHelper::registerRunOnStartup(false);
	if (vRunAsAdmin && !IsUserAnAdmin()) {
		int msgboxID = MessageBoxW(
			hDlg,
			L"Bạn cần phải khởi động lại MindfulKey để kích hoạt chế độ Admin!\nBạn có muốn khởi động lại ngay không?",
			L"MindfulKey",
			MB_ICONEXCLAMATION | MB_YESNO
		);
		if (msgboxID == IDYES) {
			PostQuitMessage(0);
			ShellExecuteW(0, L"runas", OpenKeyHelper::getFullPath().c_str(), 0, 0, SW_SHOWNORMAL);
		}
	} else {
		OpenKeyHelper::registerRunOnStartup(vRunWithWindows);
	}
}
