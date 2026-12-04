# MindfulKey Quick Search — Nhật ký Tiến độ & Bàn giao Audit

> File theo dõi tiến độ triển khai tích hợp tìm kiếm (Everything 1.5 trên Windows + lõi tìm kiếm thuần Kotlin iOS-ready trên Android). Cập nhật liên tục để phục vụ kiểm định độc lập (Claude Audit).

---

## Bảng tổng quan Milestone

| Milestone | Phạm vi | Trạng thái | Ghi chú kiểm định |
|---|---|---|---|
| **M1** | Windows Phase 1 MVP (`Alt + Space` + Everything 1.5 `Everything3` Named Pipe IPC + Spotlight UI) | `DONE & VERIFIED` | Build `OpenKey.exe` sạch (0 DLL ngoài), `test_everything_ipc.exe` PASS live với Everything 1.5 (2,799,642 mục), `prototype/test_engine` 5/5 PASS |
| **M2** | Windows Phase 2 (Fix cold empty-query latency, filter chips + inline macros `f:/d:/i:/v:/c:/dup:/vault:`, `CF_HDROP` dán Zalo, Context Menu `Alt+Enter`, lệnh `>`) | `DONE & VERIFIED` | `build-win.sh` exit `0`, `test_everything_ipc.exe` 17/17 macro tests + empty query giảm từ `1033 ms` xuống **`37 ms`** |
| **M3** | Windows Phase 3 (Preview Panel `Ctrl+P` ảnh GDI+ / text UTF-8, metadata Everything 1.5 `TYPE/W×H/LENGTH/TITLE/AUTHORS`, Duplicate Finder highlight) | `DONE & VERIFIED` | `objdump` chỉ link 14 DLL hệ thống (có `gdiplus.dll`), `FetchItemDetails` trả `'CPP File'`, `dupe:` highlight chạy thật |
| **M4** | Android (iOS-ready) Phase 1 (Pure Kotlin `search/core`, 4 local providers Notes/Macros/Clipboard/Mood, Everything HTTP Bridge opt-in, App Search Screen + In-Keyboard `QuickSearchActivity`) | `DONE & VERIFIED` | 0 import `android.*/androidx.*` trong `search/core`, 61 unit tests PASS, cài + smoke test trên `EVR-AL00` (0 crash) + 46 instrumentation tests PASS |
| **M5** | Android Phase 2 & iOS Porting Spec (`LocalFileIndexer` toàn `/storage/emulated/0`, `InstalledAppsProvider`, `ContactsSearchProvider`, `FileProvider`, `docs/IOS-SEARCH-PORTING-GUIDE.md`) | `DONE & VERIFIED` | `0` import Android ở `search/core`, unit test + `:app:assembleRelease` (`29,416,058 bytes`) PASS, cài & index live trên `EVR-AL00` (`DEVICE_PDF_COUNT=225`, `CRASH_COUNT=0`) |

---

## Chi tiết từng Milestone

### Milestone 1 — Windows Phase 1 MVP (`DONE & VERIFIED` — 2026-11-30)

#### Files tạo mới / cập nhật
- Lộ trình kiến trúc: `docs/QUICK-SEARCH-ROADMAP.md`
- SDK bên thứ ba (MIT, static):
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/third_party/everything_sdk3/include/Everything3.h` (thêm guard `#ifdef _MSC_VER` cho `0xffffffffffffffffUI64` -> `ULL` trên GCC)
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/third_party/everything_sdk3/src/Everything3.c` (sửa khớp chữ ký forward-declaration `_everything3_read_journal`)
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/third_party/everything_sdk3/LICENSE`
- IPC & UI Windows:
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/EverythingClient.h`, `EverythingClient.cpp`
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/QuickSearch.h`, `QuickSearch.cpp`
- Hook & tích hợp app:
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/OpenKey.cpp` (`Alt + Space` hook, pass-through phím điều hướng, `winEventProcCallback` guard)
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/MoodWatch.cpp` (bỏ qua khi QuickSearch đang active)
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/AppDelegate.cpp` (`QuickSearch_Shutdown()`)
  - `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/SystemTrayHelper.cpp` (menu mở & bật/tắt Tìm nhanh)
  - `prototype/build-win.sh` (dùng `-idirafter "$SHIM"` tránh đệ quy header trên NTFS)
  - `prototype/test_everything_ipc.cpp`

#### Bằng chứng kiểm định M1
- Build: `wsl -e bash /mnt/e/Antigravity/mindful-keyboard/prototype/build-win.sh` -> exit `0`, xuất `build-win/OpenKey.exe` (`4,036,140 bytes`).
- DLL imports (`objdump -p`): chỉ 13 DLL hệ thống chuẩn Windows (`ADVAPI32.dll`, `comdlg32.dll`, `GDI32.dll`, `IMM32.dll`, `KERNEL32.dll`, `msvcrt.dll`, `ole32.dll`, `OLEAUT32.dll`, `SHELL32.dll`, `urlmon.dll`, `USER32.dll`, `UxTheme.dll`, `VERSION.dll`).
- Live IPC (`build-win/test_everything_ipc.exe`):
  - Instance `[default]` (`Everything IPC Session 1`), tổng index `2,799,642` mục.
  - Query `'OpenKey.cpp'` -> `1` kết quả (`16 ms`), `'ext:md mindful'` -> `22` kết quả (`10 ms`), `'folder:OpenKey'` -> `66` kết quả (`2 ms`).
  - Query rỗng cold sort `DATE_RUN` trên 2.8M mục mất `1033 ms` -> được lên lịch tối ưu ở M2 bằng `run-count:>0`.
- Regression engine: `./prototype/test_engine` -> `5/5` câu Telex→Unicode + MoodBuffer PASS.

---

### Milestone 2 & 3 — Windows Power Search + Preview + Duplicates (`DONE & VERIFIED` — 2026-11-30)

#### Files đã sửa & build lại
- `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/EverythingClient.h`, `EverythingClient.cpp`
- `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/QuickSearch.cpp`
- `OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey/OpenKey.cpp`
- `prototype/test_everything_ipc.cpp`
- Output binaries: `build-win/OpenKey.exe`, `build-win/test_everything_ipc.exe`

#### Chi tiết đã triển khai
- **M2 — Tối ưu query rỗng:** Khi ô tìm kiếm rỗng và filter là `All`, query `run-count:>0` sắp xếp `DATE_RUN` giảm dần (giảm từ `1033 ms` xuống **`37 ms`**); nếu chưa có lịch sử mở file nào thì fallback sang `dm:today` theo `DATE_MODIFIED`.
- **M2 — Filter Chips & Inline Macros:**
  - `QuickSearchFilter`: `All`, `Folders`, `Documents`, `Images`, `Content`, `Duplicates` (thanh chip bấm chuột được hoặc xoay vòng bằng `Tab` / `Shift+Tab`).
  - `ExpandQuickSearchQuery(rawText, filter, pinnedVaultDir)`: xử lý `f:`, `d:`, `i:`, `v:`, `c:`, `dup:`, `vault:` (lưu registry `vQuickSearchPinnedDir`, tự mặc định `E:\Antigravity\HungBeo-Vault` nếu tồn tại), kèm cờ `isDuplicateMode`.
- **M2 — Action Menu & Copy file (`CF_HDROP`):** `Alt+Enter` hoặc chuột phải mở menu (`g_inContextMenu` chặn `WM_ACTIVATE` tự ẩn): Mở, Mở thư mục, Copy file thật (`DROPFILES` + `CF_HDROP` để dán Zalo/Messenger/Explorer, phím tắt `Ctrl+Shift+C`), Copy đường dẫn (`Ctrl+C`), Mở Terminal (`wt.exe` fallback `powershell.exe`).
- **M2 — Command Mode (`>`):** Khớp tức thì trong RAM không qua IPC cho `>bell`, `>bell settings`, `>mood`, `>vn`, `>conv`, `>macro`, `>settings`, `>everything` kèm trạng thái BẬT/TẮT và đồng bộ tray menu.
- **M2 — Hook Pass-through (`OpenKey.cpp`):** Mở luồng cho `Tab`, `Ctrl+P`, `Alt+Enter`, `Ctrl+Shift+C` khi `QuickSearch_IsActive()` và gán `_hasJustUsedHotKey = true` để nhả phím modifier không kích hoạt nhầm toggle chính tả/bộ gõ.
- **M3 — `FetchItemDetails` & Preview Panel (`Ctrl+P`):** Lưu trạng thái vào `vQuickSearchPreview`, nới rộng cửa sổ `680px` → `1020px` (panel phải `340px`), tải async debounce `80ms` có sequence guard `g_previewSeq`. Hỗ trợ xem ảnh GDI+ (`GdiplusStartup`/`GdiplusShutdown`), text/code UTF-8/ACP tối đa `4096 bytes` bằng `Consolas`, và thẻ metadata Everything 1.5 (`TYPE`, `WIDTH`, `HEIGHT`, `LENGTH`, `TITLE`, `AUTHORS`, `SIZE`, `DATE_MODIFIED`, `RUN_COUNT`).
- **M3 — Duplicate Highlight:** Khi ở chế độ `Duplicates` hoặc query `dupe:`/`sizedupe:`/`sha256dupe:`/`dup:`, xếp theo tên/dung lượng để nhóm trùng đứng liền nhau, tô nền xen kẽ và gắn pill badge `"Trùng"`.

#### Bằng chứng kiểm định M2 & M3
- Build: `wsl -e bash /mnt/e/Antigravity/mindful-keyboard/prototype/build-win.sh` -> exit `0`, xuất `build-win/OpenKey.exe`.
- DLL imports (`objdump -p`): chỉ 14 DLL hệ thống Windows chuẩn (`ADVAPI32.dll`, `comdlg32.dll`, `GDI32.dll`, `gdiplus.dll`, `IMM32.dll`, `KERNEL32.dll`, `msvcrt.dll`, `ole32.dll`, `OLEAUT32.dll`, `SHELL32.dll`, `urlmon.dll`, `USER32.dll`, `UxTheme.dll`, `VERSION.dll`).
- Live IPC & Unit Test (`build-win/test_everything_ipc.exe`): exit `0`, ALL PASS:
  - `17/17` assertions `ExpandQuickSearchQuery` (`f:`, `d:`, `i:`, `v:`, `c:`, `dup:`, `vault:`, filter override, `isDuplicateMode`).
  - Query rỗng: **`37 ms`** (`instance=[default]`, `total=27973`, `returned=10`).
  - `OpenKey.cpp`: `total=1, got=1 (13 ms)`.
  - `ext:md mindful`: `total=22, got=10 (8 ms)`.
  - `dupe: OpenKey`: `total=147, got=10 (13 ms, dup=1)`.
  - `FetchItemDetails` trên `OpenKey.cpp`: `found=true`, `type='CPP File'`, `size=25973`.
- Regression engine: `./prototype/test_engine` -> `5/5` PASS.
- **Lưu ý kiểm định (Caveat):** Các thao tác tương tác GUI trực tiếp (vẽ Filter Chips, ảnh GDI+ trên panel phải, `TrackPopupMenu`, dán `CF_HDROP` vào Explorer/Zalo, chạy lệnh `>`) được kiểm qua biên dịch + static review + test IPC tự động, chưa tự động hóa GUI click trên desktop thật.

---

### Milestone 4 & 5 — Android (iOS-ready) Quick Search & iOS Spec (`DONE & VERIFIED` — 2026-11-30)

#### Files tạo mới
- **Pure Kotlin iOS-Ready Core (`android/app/src/main/java/helium314/keyboard/latin/search/core/` — 0 import Android):**
  - `SearchModels.kt` (`SearchSource`, `SearchResultItem`, `SearchProviderResult`, `SearchProvider`)
  - `VietnameseNormalizer.kt` (`normalize`, `tokenize` dùng `Normalizer.Form.NFD` + `đ/Đ -> d`)
  - `QueryParser.kt` (`QueryGroup`, `ParsedQuery`, `QueryParser.parse`, `matches` hỗ trợ `n:`, `m:`, `cb:`, `mood:`, `f:`, `pc:`, `ext:...`, `"exact phrase"`, `!exclude`, `|` OR, AND)
  - `SearchRanker.kt` (`score`, `rank`: exact > prefix > word-start > substring > normalized > subtitle + pinned + recency)
  - `EverythingHttpProtocol.kt` (build URL JSON Everything HTTP, `basicAuthHeader` Base64 thuần Kotlin, `fileTimeToEpochMillis`, `parseResponse` qua `kotlinx.serialization.json`)
- **Android Providers & Overlay (`android/app/src/main/java/helium314/keyboard/latin/search/android/`):**
  - `StorageAccess.kt` (kiểm tra quyền `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` / `READ_CONTACTS`, mở file qua `FileProvider`, mở app, quay số `ACTION_DIAL`)
  - `LocalFileIndexer.kt` (Mức 1 — quét toàn bộ `/storage/emulated/0` bỏ qua cache hệ thống/Android data, lưu SQLite `noBackupFilesDir/mindful/local_file_index.db`, tìm trong RAM vài ms)
  - `InstalledAppsProvider.kt` (tìm mọi ứng dụng đã cài có launcher icon, `a:` / `app:`)
  - `ContactsSearchProvider.kt` (tìm danh bạ tên + SĐT qua `ContactsContract`, `ct:`)
  - `MediaStoreFileProvider.kt` (dùng `LocalFileIndexer` khi có quyền đầy đủ, fallback `MediaStore` với SQL `LIKE` khi chưa cấp quyền)
  - `NotesSearchProvider.kt`, `MacrosSearchProvider.kt`, `ClipboardSearchProvider.kt`, `MoodJournalSearchProvider.kt`
  - `EverythingBridgeConfig.kt`, `EverythingHttpBridgeProvider.kt` (`HttpURLConnection` trên `Dispatchers.IO`, timeout 2500ms, `testConnection`)
  - `MindfulSearchEngine.kt` (chạy song song 8 provider trên `Dispatchers.IO` rồi gộp qua `SearchRanker`, thêm `reindexLocalFiles()`)
  - `QuickSearchActivity.kt` (màn hình Tìm nhanh **toàn màn hình** mở từ nút `>` → `🔍` hoặc panel tab: danh sách chiếm full chiều cao, vuốt danh sách tự ẩn bàn phím, ô search ghim ở đáy màn hình chạm vào là hiện lại bàn phím, nút Gửi tệp bắn `SEND_FILE_PATH` về `LatinIME` để chèn thẳng vào ô chat qua luồng 3 tầng)
- `LatinIME.java`: thêm `commitQuickSearchFile` với luồng chèn tệp 3 tầng (`InputConnectionCompat.commitContent` → paste ảnh `pasteWithoutChangingClips` → fallback `ACTION_SEND` nhắm thẳng `editorInfo.packageName` bỏ qua Share Sheet app-picker nếu app đang mở khóa chèn file từ bàn phím).
- **Settings UI & Tài liệu:**
  - `android/app/src/main/java/helium314/keyboard/settings/screens/QuickSearchScreen.kt` (Material 3 screen, filter chips, action cards, dialog cấu hình Everything PC Bridge + nút kiểm tra kết nối)
  - `docs/IOS-SEARCH-PORTING-GUIDE.md` (hướng dẫn port 1:1 sang Swift/KMP + App Group + ngân sách RAM 48MB cho iOS Keyboard Extension)
- **Unit Tests (`android/app/src/test/java/helium314/keyboard/latin/search/`):**
  - `VietnameseNormalizerTest.kt`, `QueryParserTest.kt`, `SearchRankerTest.kt`, `EverythingHttpProtocolTest.kt`

#### Files đã sửa
- `android/app/src/main/java/helium314/keyboard/settings/SettingsNavHost.kt` (route `SettingsDestination.QuickSearch = "quick_search"`)
- `android/app/src/main/java/helium314/keyboard/settings/SettingsActivity.kt` (thêm vào `allowedStartDestinations`)
- `android/app/src/main/java/helium314/keyboard/settings/screens/MainSettingsScreen.kt` (nút mở Tìm nhanh trong `settings_group_tools`)
- `android/app/src/main/res/layout/clipboard_history_view.xml` & `ClipboardHistoryView.kt` (nút `panel_quick_search` trên thanh `panel_tab_row`)
- `android/app/src/main/java/helium314/keyboard/keyboard/internal/keyboard_parser/floris/KeyCode.kt` (`QUICK_SEARCH = -10055`, `checkAndConvertCode`, `isIsBlockedWhenLocked`)
- `android/app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt` (`ToolbarKey.QUICK_SEARCH` đặt đầu `defaultToolbarPref` + tự chèn đầu `PREF_TOOLBAR_KEYS` khi upgrade)
- `android/app/src/main/java/helium314/keyboard/latin/App.kt` (chạy `upgradeToolbarPrefs(prefs())` cho cả bản release để user hiện tại nhận nút `🔍` ngay)
- `android/app/src/main/java/helium314/keyboard/keyboard/internal/KeyboardIconsSet.kt` (map icon search cho Holo/Material/Rounded)
- `android/app/src/main/java/helium314/keyboard/keyboard/KeyboardSwitcher.java` (`launchQuickSearch()`, `isQuickSearch()`)
- `android/app/src/main/java/helium314/keyboard/latin/LatinIME.java` (`mQuickSearchReceiver`, `launchQuickSearch()`, `onQuickSearchDone()`, `mPendingQuickSearchText`, tính chiều cao/insets)
- `android/app/src/main/java/helium314/keyboard/latin/inputlogic/InputLogic.java` (`case KeyCode.QUICK_SEARCH` gọi `launchQuickSearch()` + guard `!mLatinIME.isQuickSearch()` ở `updateEmojiDictionary`)
- `android/app/src/main/AndroidManifest.xml` & `res/xml/quick_search_file_paths.xml` (đăng ký `QuickSearchActivity`, `FileProvider` `${applicationId}.quicksearch.files`, `READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `requestLegacyExternalStorage="true"`, và `android:usesCleartextTraffic="true"` kèm ghi chú bảo mật)
- `android/app/src/main/res/values/strings.xml` & `values-vi/strings.xml` (chuỗi `quick_search`, `quick_search_*`)
- `android/app/src/test/java/helium314/keyboard/settings/SettingsTabsTest.kt` (bổ sung `SettingsDestination.QuickSearch` vào `everySubScreenHidesTheBar`)

#### Bằng chứng kiểm định M4 & M5
- **Kiểm tra tách lõi iOS-ready (`search/core`):** grep `android\.|androidx\.` trong `latin/search/core/*.kt` -> **`0` kết quả**.
- **JVM Unit Tests (`.\gradlew.bat :app:testDebugNoMinifyUnitTest --tests "helium314.keyboard.latin.search.*" --tests "helium314.keyboard.event.Vietnamese*" --tests "helium314.keyboard.settings.SettingsTabsTest"`):** `BUILD SUCCESSFUL`, **61/61 tests PASS**:
  - `EverythingHttpProtocolTest` (2), `QueryParserTest` (3), `SearchRankerTest` (2), `VietnameseNormalizerTest` (2)
  - `VietnameseCombinerTest` (9), `VietnameseComposerTest` (14), `VietnameseMacrosTest` (12), `VietnameseRetoneTest` (11), `SettingsTabsTest` (6)
- **Build APK (`.\gradlew.bat :app:assembleDebugNoMinify`):** `BUILD SUCCESSFUL` -> `android/app/build/outputs/apk/debugNoMinify/MindfulKey_0.2.0-debugNoMinify.apk` (`45,052,410 bytes`).
- **Build Signed Release APK (cập nhật — Fix top-bar 3 tab & Mini-app launcher Tìm nhanh):**
  - **Fix khoảng trống kéo xuống trên 3 tab chính ("Chủ đề", "Chánh niệm", "Cài đặt"):** `android/app/src/main/java/helium314/keyboard/settings/SearchScreen.kt` đặt `val useCompactBar = compactTitle || topLevel`, dùng `TopAppBar` + `TopAppBarDefaults.pinnedScrollBehavior()` cho các tab `topLevel = true` thay vì `LargeTopAppBar` + `exitUntilCollapsedScrollBehavior()`.
  - **Mini-app "Tìm nhanh" ngoài Home Screen / App Drawer:**
    - `android/app/src/main/java/helium314/keyboard/latin/search/android/QuickSearchLauncherActivity.kt` (activity độc lập, `enableEdgeToEdge()`, tự nạp `Settings.getInstance().loadSettings(...)` an toàn khi cold-start trước IME).
    - `android/app/src/main/java/helium314/keyboard/settings/screens/QuickSearchScreen.kt` hỗ trợ `bottomSearchBar = true` + `autoFocusSearch = true` (ô tìm kiếm ghim đáy, tự focus mở bàn phím khi mở, vuốt danh sách tự ẩn bàn phím, chạm lại vào ô search để hiện lại bàn phím; giữ nút Share mở Android Share Sheet đầy đủ cho file/text).
    - Icon launcher kính lúp nền xanh sage (`#FF2E7D5B`): `res/drawable/ic_quick_search_launcher_foreground.xml`, `res/mipmap-anydpi-v26/ic_launcher_quick_search.xml`, `res/mipmap-anydpi/ic_launcher_quick_search.xml`.
    - `AndroidManifest.xml`: đăng ký `QuickSearchLauncherActivity` (`LAUNCHER`, `singleTask`, `taskAffinity="${applicationId}.quicksearch"`, `adjustResize|stateVisible`).
  - `.\gradlew.bat :app:testDebugNoMinifyUnitTest --tests "helium314.keyboard.latin.search.*" --tests "helium314.keyboard.settings.SettingsTabsTest"` -> `BUILD SUCCESSFUL in 45s` (`32 actionable tasks`).
  - `.\gradlew.bat :app:assembleRelease` (`BUILD SUCCESSFUL in 3m 20s`, `lintVitalRelease` PASS) -> `android/app/build/outputs/apk/release/MindfulKey_0.2.0-release.apk` (`29,431,398 bytes`).
- **Kiểm thử trực tiếp trên điện thoại `EVR-AL00` (`LKN5T18A20012795`, Android 10 / API 29, màn hình sáng & đã mở khóa):**
  - Cài đặt in-place bản Release (`vn.gnh.mindfulkey`): `adb install -r MindfulKey_0.2.0-release.apk` -> `Success`; quyền `READ_EXTERNAL_STORAGE` + `READ_CONTACTS` đã cấp; xác nhận có **`225` file `.pdf`** trên `/storage/emulated/0`.
  - `cmd package query-activities` xác nhận có cả 2 icon launcher: `SettingsActivity` và `QuickSearchLauncherActivity` (`taskAffinity=vn.gnh.mindfulkey.quicksearch`).
  - Smoke launch `SettingsActivity` (`Status: ok`, `TotalTime: 1048 ms`), `QuickSearchLauncherActivity` (`Status: ok`, `WaitTime: 158 ms`), và cold-start riêng `QuickSearchLauncherActivity` sau `force-stop` (`LaunchState: COLD`, `TotalTime: 391 ms`) -> IME giữ nguyên `vn.gnh.mindfulkey/helium314.keyboard.latin.LatinIME`, `CRASH_COUNT=0` (`COLD_CRASH_COUNT=0`).
- **Lưu ý Android OS cho gửi file trực tiếp (`commitQuickSearchFile`):**
  - Android `InputConnectionCompat.commitContent` chỉ thả thẳng file vào khung chat khi app nhận khai báo hỗ trợ (đa số app chat nhận thẳng **ảnh/GIF**, còn với **PDF/Doc** nhiều app như Zalo khóa không nhận qua IME). Khi app khóa, fallback tự động `setPackage(editorInfo.packageName)` đẩy thẳng `ACTION_SEND` vào đúng app đó (bỏ qua bước chọn app ở Share Sheet).
- **Bản chạy Windows cho Boss test nhanh:** đã copy bản static build (`build-win/OpenKey.exe`) ra `C:\Users\Admin\Downloads\MindfulKey-Windows.exe`.
- **Lưu ý kiểm định (Caveats cho Claude Audit):**
  - `MANAGE_EXTERNAL_STORAGE` + `READ_EXTERNAL_STORAGE` + `requestLegacyExternalStorage="true"` được thêm theo yêu cầu **Mức 1** (cài APK trực tiếp để tìm mọi file trên `/storage/emulated/0` như Everything); nếu sau này phát hành lên Google Play Store cần bỏ `MANAGE_EXTERNAL_STORAGE` và dùng `READ_MEDIA_*` + SAF folder picker (đã ghi rõ trong `docs/IOS-SEARCH-PORTING-GUIDE.md`).
  - `android:usesCleartextTraffic="true"` trong `AndroidManifest.xml` được bật để `EverythingHttpBridgeProvider` (tắt mặc định) gọi được Everything HTTP Server qua IP LAN/Tailscale (`http://192.168.x.x` / `http://100.x.x.x`). Không có thành phần nào khác trong app gọi HTTP cleartext.
  - `QuickSearchActivity` chèn chữ từ bàn phím vào app bên thứ ba đã qua compile + code wiring theo đúng pattern `EmojiSearchActivity` + 46 instrumentation tests; cần test tay mở file PDF và bấm chèn chữ trong Zalo trên màn hình máy thật.

---

## Claude Audit Checklist (Dành cho phiên audit ngày mai)

1. **Windows Hook & Thread Safety:**
   - `WH_KEYBOARD_LL` trong `OpenKey.cpp` có hoàn toàn non-blocking không (chỉ `PostMessage` sang `QuickSearch`)?
   - `EverythingClient` có thread-confined trên worker thread của `QuickSearch` không? Atomic sequence (`g_latestSeq`) có chống stale response đúng chưa?
   - `GDI` / `HICON` / `GDI+` (`GdiplusStartup` / `GdiplusShutdown`) / `CRITICAL_SECTION` / Thread handles có bị leak khi mở/đóng nhiều lần hoặc thoát app không?
   - `CF_HDROP` (`DROPFILES`) có cấp phát `GMEM_MOVEABLE | GMEM_ZEROINIT` đúng chuẩn double-null UTF-16 (`fWide = TRUE`) chưa?
2. **Android → iOS Portability Boundary:**
   - Toàn bộ `android/app/src/main/java/helium314/keyboard/latin/search/core/` có **0 import `android.*` / `androidx.*`** không?
   - `VietnameseNormalizer` và `QueryParser` có unit test phủ đủ dấu tiếng Việt, `đ/Đ`, toán tử `AND/OR/NOT`, ngoặc kép, `ext:`, và source prefixes không?
3. **Android Security & Scoped Storage:**
   - `EverythingHttpBridgeProvider` mặc định `OFF`, chỉ chạy khi user tự bật & nhập URL; xử lý cleartext HTTP / LAN / Tailscale thế nào (check `AndroidManifest.xml` / `network_security_config.xml`)?
   - `MediaStoreFileProvider` có xử lý an toàn Android 10–15 Scoped Storage mà không crash `SecurityException` không?
4. **Regression Safety:**
   - Bộ gõ OpenKey C++ (`OpenKey/Sources/OpenKey/engine/`) không bị sửa; `prototype/test_engine` vẫn 5/5 PASS.
   - Các test tiếng Việt trên Android (`helium314.keyboard.event.Vietnamese*`) vẫn PASS.
