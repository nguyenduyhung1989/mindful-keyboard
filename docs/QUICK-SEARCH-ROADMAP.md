# MindfulKey Quick Search — Lộ trình Đa nền tảng (Windows, Android & iOS-ready)

> Tích hợp tìm kiếm siêu tốc (kiểu Spotlight / Raycast) trực tiếp vào MindfulKey, nối với **Everything 1.5** trên Windows và thiết kế lõi tìm kiếm dùng chung cho **Android** lẫn **iOS** sau này.

---

## 1. Kiến trúc Trừu tượng Chung (Unified Search Abstraction)

Dù chạy trên Windows (C++ Win32), Android (Kotlin) hay iOS (Swift / KMP), tầng tìm kiếm giữ chung một mô hình dữ liệu và luồng xử lý:

| Thành phần | Vai trò | Windows | Android (chuẩn bị cho iOS) |
|---|---|---|---|
| `SearchQuery` | Chuỗi tìm kiếm thô, filter đang bật, giới hạn kết quả, cursor phân trang | `EverythingClient` + parser | `search/core` (Pure Kotlin, 0 Android import) |
| `SearchFilter` | Bộ lọc nhanh (`All`, `Folder`, `Doc`, `Image`, `Content`, `Pinned`) | Ánh xạ sang macro/query Everything | Ánh xạ sang filter của provider |
| `SearchResultItem` | `id`, `title`, `subtitle`, `kind`, `uriOrPath`, `sizeBytes`, `modifiedAt`, `score`, `source` | Điền từ Everything 1.5 properties | Điền từ local provider / HTTP bridge |
| `SearchAction` | Hành động trên kết quả (`Open`, `RevealInFolder`, `CopyPath`, `CopyFile`, `InsertText`) | `ShellExecuteW`, `explorer /select`, Clipboard | `Intent` / Clipboard / `InputConnection.commitText` |
| `SearchProvider` | Giao diện chung để cắm nhiều nguồn tìm kiếm song song | `EverythingSearchProvider`, `MindfulCommandProvider` | `MindfulLocalProvider`, `MediaStoreProvider`, `EverythingHttpProvider` |

### Nguyên tắc Android → iOS (Viết 1 lần, Port 1:1)
- Toàn bộ logic phân tích cú pháp truy vấn (`ext:`, `dm:`, `f:`, `d:`, `>`...), chuẩn hóa bỏ dấu tiếng Việt, khớp mờ (*fuzzy/prefix match*), và chấm điểm xếp hạng (*recency + frequency*) phải nằm trong module/package **Kotlin thuần (`search/core`)** — **tuyệt đối không** import `android.*` hay `androidx.*`.
- Nhờ tách rạch ròi:
  - Trên **Android**, `KeyboardService` và App chính chỉ là vỏ UI + Provider (`Room/Notes/Macros/Clipboard`, `MediaStore/SAF`, `OkHttp/HttpURLConnection` gọi Everything HTTP Server qua LAN/Tailscale).
  - Khi lên **iOS** (Extension bàn phím bị Apple khóa chặt bộ nhớ ~48–60MB và sandbox), phần `search/core` mang thẳng qua bằng Kotlin Multiplatform (KMP) hoặc dịch 1:1 sang Swift; `MindfulLocalProvider` đọc dữ liệu chia sẻ qua **App Group** (`UserDefaults` / SQLite chung giữa App mẹ và Keyboard Extension), còn `EverythingHttpProvider` dùng `URLSession` gọi chung 1 protocol HTTP với Android.

---

## 2. Lộ trình Triển khai Tuần tự (Milestones)

### Milestone 1 — Windows Phase 1 MVP *(Đã hoàn thành & kiểm định)*
- **Mục tiêu:** Thanh Quick Search nổi không viền gọi bằng phím tắt toàn cục **`Alt + Space`**, nối **Everything 1.5 IPC (`voidtools/everything_sdk3` over Named Pipes)** build tĩnh vào `OpenKey.exe` (0 DLL ngoài).
- **Tính năng:**
  - Tự dò instance Everything (`default`, `1.5a`, `1.5b`) và tự động reconnect nếu Everything khởi động lại.
  - Hỗ trợ trọn bộ cú pháp gốc của Everything (`AND/OR/NOT`, `ext:`, `dm:`, `size:`, `content:`, `regex:`, `path:`, `dupe:`, không dấu/có dấu).
  - Gõ tiếng Việt Telex/VNI bình thường ngay trong ô tìm kiếm; tạm ngắt `MoodWatch` khi đang gõ tìm file để tránh báo nhầm.
  - Hiển thị icon shell thật, tên file, thư mục cha, dung lượng, ngày sửa đổi; Dark/Light tự theo Windows.
  - Điều hướng bàn phím mượt: `↑/↓`, `PgUp/PgDn`, `Enter` (mở file + cộng `RunCount` vào Everything), `Ctrl+Enter` (mở Explorer trỏ đúng file), `Ctrl+C` (copy đường dẫn khi chưa bôi đen chữ), `Esc` (ẩn).
  - Nếu Everything chưa chạy: báo trạng thái rõ ràng và cho bấm `Enter` để mở Everything.
- **Cổng kiểm định:** Build `OpenKey.exe` thành công bằng MinGW-w64, kiểm tra `objdump` không dính DLL lạ, chạy test binary IPC `test_everything_ipc.exe` và regression `test_engine` 5/5 PASS.

### Milestone 2 — Windows Phase 2 (Power Search & Chất MindfulKey) *(Đã hoàn thành & kiểm định)*
- Filter chips & prefix macros (`f:` folder, `d:` tài liệu, `i:` ảnh, `c:` `content:`, `v:` thư mục ghim như Vault).
- Action Menu (`Alt + Enter` / chuột phải): **Copy file thật vào Clipboard (`CF_HDROP`)** để dán thẳng vào Zalo/Messenger/Email, mở Terminal tại thư mục.
- MindfulKey Command Mode (`>`): `>bell`, `>mood`, `>vn`, `>en`, `>conv`.

### Milestone 3 — Windows Phase 3 (Nâng cao) *(Đã hoàn thành & kiểm định)*
- Preview Panel bên cạnh (xem nhanh ảnh, file `.md`/`.txt`, metadata Everything 1.5 Property Indexing).
- Giao diện nhóm file trùng (`dupe:`).

### Milestone 4 — Android (iOS-ready) Phase 1 *(Đã hoàn thành & kiểm định)*
- Xây `search/core` (pure Kotlin, unit test JVM 100%).
- Quick Search ngay trên thanh công cụ bàn phím & trong app cho dữ liệu nội bộ: **Notes, Gõ tắt (Macros), Clipboard History, Mood Journal**.
- Tùy chọn **Everything HTTP Bridge** nối về PC qua LAN/Tailscale để tìm file PC ngay trên điện thoại.

### Milestone 5 — Android Phase 2 & Chuẩn bị iOS *(Đã hoàn thành & kiểm định)*
- Tìm file/ảnh/tài liệu local trên máy qua `MediaStore` / SAF (Android) và checklist port sang Swift / KMP + App Group cho iOS Keyboard Extension.
