# Mindful Keyboard *(tên tạm — đổi thoải mái)*

> Bộ gõ tiếng Việt (như Laban Key) chạy đa nền tảng, đắp thêm lớp **chánh niệm**:
> đọc cảm xúc lúc gõ, nhắc tâm, thống kê cảm xúc trong ngày, gợi ý khắc phục trạng thái tiêu cực,
> và cảnh báo "đang tiêu cực — có nên nhắn tin không?".

## Cấu trúc thư mục
```
mindful-keyboard/
├── README.md              ← file này
├── docs/
│   └── OPENKEY-MAP.md      ← bản đồ soi code OpenKey + CHỖ CẮM lớp cảm xúc
└── OpenKey/                ← bộ gõ mã nguồn mở (GPL v3) dùng làm nền fork
                              (repo gốc: github.com/tuyenvm/OpenKey — giữ .git để pull cập nhật)
```

## Lộ trình (xếp theo độ "trói tay" của hệ điều hành, dễ → khó)
1. **Windows** — fork OpenKey + đắp lớp cảm xúc (sân chơi tự do nhất)
2. **macOS** — thêm vỏ, dùng chung bộ não
3. **Android** — tính năng "chặn tin nhắn nóng giận" lên ngôi (đúng ngữ cảnh điện thoại)
4. **iPhone** — gọt cho vừa khuôn chật của Apple, làm cuối cùng

> Đồng bộ: chỉ **DỮ LIỆU** cảm xúc/cài đặt chảy qua cloud. Phần mềm bàn phím viết riêng từng máy
> (mỗi OS một "ổ cắm" input method khác nhau — không có chuyện 1 code chạy cả 4).

## Trạng thái: 🔍 TRINH SÁT (engine đã chạy thật)
- [x] Clone OpenKey, soi code, tìm ra chỗ cắm lớp cảm xúc → xem `docs/OPENKEY-MAP.md`
- [x] **Build-thử ENGINE trên WSL (g++/Linux): gõ Telex→Unicode OK 5/5** → harness ở `prototype/`
      (app Win/Mac vẫn cần Visual Studio/Xcode native, làm sau — đây mới là "bộ não")
- [x] Vá 1 lỗi portability: `ConvertTool.cpp` thiếu `#include <algorithm>` (Mac/Win include ké, g++ bắt)
- [x] Mô phỏng "MoodBuffer nghe lén" ở tầng harness — câu hoàn chỉnh capture được (concept proven)
- [x] **Cắm callback THẬT vào engine (`vOnWordCommitted`)** — engine bắn từ-hoàn-chỉnh tại word-boundary
      (sửa: `engine/Engine.h` + `engine/Engine.cpp` ~20 dòng; test_engine vẫn 5/5 → không regress)
- [x] **NỬA 1 — Demo END-TO-END "bắt cảm xúc lúc gõ"** (`prototype/mood_demo.cpp`):
      gõ câu buồn/giận/mệt → cảnh báo "nhắc tâm" đúng (real-time, trong bàn phím)
- [x] **NỬA 2 — Demo "hỏi tâm trạng → lưu → thống kê → giải pháp"** (`prototype/mood_journal.cpp`):
      gộp 2 nguồn (hỏi + gõ) vào 1 nhật ký → ghi `mood_log.csv` → báo cáo ngày + khuyến nghị (trong app chính)
- [ ] Thay lexicon → model sentiment tiếng Việt thật (PhoBERT ONNX, ~90%+) chạy on-device
- [ ] Dựng app Windows thật (Visual Studio): build OpenKey.exe + nhét 2 nửa vào + popup/biểu đồ
- [ ] `/plan` chi tiết cho bản Windows MVP

> **2 nửa sản phẩm:** NỬA 1 (bắt lúc gõ) sống TRONG bàn phím — khó, bị OS trói. NỬA 2 (hỏi/thống kê/giải pháp)
> sống trong APP CHÍNH (bảng điều khiển ở khay) — đồ app thường, dễ. Cả hai đổ dữ liệu vào CHUNG một nhật ký.

### Cách chạy lại
```bash
bash prototype/build.sh                              # build cả 4 demo
./prototype/test_engine                              # gõ Telex->Unicode (5/5)
./prototype/mood_demo                                # NỬA 1: gõ -> đọc cảm xúc -> nhắc tâm
cd prototype
printf '1\n5\n3\n5\n4\n' | ./mindful_bell            # CHUÔNG: rung -> hỏi tâm trạng -> ghi mood_log.csv
./mood_journal                                       # NỬA 2: đọc mood_log.csv -> thống kê -> giải pháp
```
4 demo (`prototype/`): `test_engine` (gõ chữ) · `mood_demo` (bắt cảm xúc lúc gõ) ·
`mindful_bell` (chuông hỏi tâm trạng) · `mood_journal` (thống kê + giải pháp). Bell → journal nối nhau qua `mood_log.csv`.

### Engine đã sửa gì (so với OpenKey gốc)
1. `engine/ConvertTool.cpp`: thêm `#include <algorithm>` (vá portability g++).
2. `engine/Engine.h` + `engine/Engine.cpp`: thêm callback `vOnWordCommitted` (mặc định tắt, không đổi hành vi gõ).

## Ghi chú bản quyền
OpenKey là **GPL v3**. Đã chốt: sản phẩm phái sinh **mở mã** (chấp nhận ràng buộc GPL).
Nếu sau này muốn đóng mã thương mại → phải thay nền (tự viết engine hoặc tìm engine giấy phép thoáng).

## Android keyboard (MindfulKey)

The Android keyboard lives under `android/`. It is based on [HeliBoard](https://github.com/HeliBorg/HeliBoard) v4.2 (GPL-3), imported with `git subtree` (history squashed). The Java/Kotlin package `helium314.keyboard` is kept unchanged so upstream updates can still be merged; the application id is `vn.gnh.mindfulkey`.

Build a debug APK (needs JDK 21 and the Android SDK; set `sdk.dir` in `android/local.properties`):

```
cd android
.\gradlew.bat assembleDebug
```

Pull upstream updates with:

```
git subtree pull --prefix=android https://github.com/HeliBorg/HeliBoard.git <tag> --squash
```
