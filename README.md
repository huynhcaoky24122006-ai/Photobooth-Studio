# 📸 Photobooth Studio

Ứng dụng photobooth trên Android: chụp ảnh theo bố cục (1 ô, dải 3 ô, lưới 2×2), hiệu ứng khuôn mặt thời gian thực,
chỉnh sửa với khung/sticker/bộ lọc, xuất ảnh kèm mã QR, kho ảnh thành viên, cửa hàng xu và trang quản trị.

## Tính năng

**Chụp ảnh & hiệu ứng khuôn mặt (MediaPipe)**
- Camera trước/sau với CameraX, đếm ngược, nhiều bố cục ảnh ghép.
- MediaPipe Face Landmarker (478 điểm mốc, tối đa 3 khuôn mặt), chạy trên thiết bị, không cần mạng.
- Hiệu ứng: Kính, Tai mèo, Mũ ếch, Heo con, Mèo máy (phụ kiện vẽ theo điểm mốc) và Mắt to, Miệng to,
  Mắt & miệng to, Mặt hài (biến dạng khuôn mặt bằng shader GPU trên preview, CPU trên ảnh chụp).
- Hiệu ứng được áp dụng lại trên ảnh chụp thật (chế độ IMAGE), không chỉ trên preview.

**Chỉnh sửa & xuất ảnh**
- Khung ảnh PNG theo bố cục, sticker kéo/thả/xoay/phóng to, bộ lọc màu.
- Kết quả: lưu ảnh, in ảnh, mã QR (ZXing) để khách tải ảnh tạm thời có thời hạn.

**Thành viên, cửa hàng & quản trị**
- Đăng nhập/đăng ký Firebase Auth, quên mật khẩu bằng OTP gửi qua email.
- Kho ảnh cá nhân, ảnh nổi bật (Featured), điểm danh hằng ngày nhận xu, mua khung/sticker bằng xu.
- Admin: quản lý người dùng (VIP, khóa tài khoản, cộng xu), quản lý tài nguyên, dashboard.
- Mọi thao tác đổi số dư/quyền chạy trên Cloud Functions (callable); client không tự ghi `coins`, `vip`, `role`.

## Công nghệ

| Phần | Chi tiết |
|---|---|
| Ngôn ngữ | **Java 11** (không Kotlin, không OpenCV) |
| Android | minSdk 28, compile/target SDK 37, AGP 9.3.3, Gradle 9.6 (JDK 25 cho daemon) |
| Camera | CameraX 1.4.2: Preview, ImageCapture, ImageAnalysis RGBA_8888, `CameraEffect` cho warp GPU (OpenGL ES 2.0) |
| Khuôn mặt | MediaPipe tasks-vision 1.5.0, model `app/src/main/assets/face_landmarker.task`; ML Kit chỉ là dự phòng khung mặt |
| UI | XML layouts, Material 3, design system `ds_*`, Glide, Room (cache), RecyclerView |
| Backend | Firebase Auth, Firestore, Storage, Cloud Functions Gen 2 (Node.js 24, `us-central1`), Nodemailer |
| Kiểm thử | JUnit 4 + Robolectric 4.17 (JVM), instrumented test với model thật, test rules bằng Firebase emulator |

## Cấu trúc thư mục

```
app/src/main/java/com/example/photoboothstudio/
  features/camera/          CameraActivity, chọn bố cục/hiệu ứng
  features/camera/face/     MediaPipe engine, tracking, mapping toạ độ, phụ kiện, warp, xử lý ảnh chụp
  features/camera/face/gpu/ CameraEffect + shader warp trên preview
  features/editor|export/   chỉnh sửa, kết quả, QR, in
  features/auth|member|rewards|shop|settings|admin/
  data/ (Room, Firebase, repository) · dialogs/ · models/ · utils/
functions/                  Cloud Functions (OTP, guest photo, coin, admin, featured)
firestore.rules, storage.rules, tests/rules/   quy tắc bảo mật và test của chúng
docs/implementation/        kiến trúc, tiến độ, báo cáo kiểm thử thiết bị, vấn đề đã biết
```

Tài liệu kỹ thuật chi tiết: [`docs/implementation/ARCHITECTURE.md`](docs/implementation/ARCHITECTURE.md),
[`PROGRESS.md`](docs/implementation/PROGRESS.md), [`KNOWN_ISSUES.md`](docs/implementation/KNOWN_ISSUES.md).

## Cài đặt & chạy

Yêu cầu: Android Studio bản mới (hỗ trợ AGP 9.3), Android SDK 37, thiết bị Android 9 (API 28) trở lên.
`app/google-services.json` phải khớp với dự án Firebase.

```powershell
.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug
adb -s <serial> install -r app\build\outputs\apk\debug\app-debug.apk
```

Test quy tắc bảo mật (cần Firebase CLI và emulator):

```powershell
cd tests\rules; npm install; firebase emulators:exec --only firestore,storage "npm test"
```

## Cloud Functions & bí mật

Thông tin đăng nhập Gmail cho email OTP được đọc từ **Firebase Secret Manager**, không nằm trong mã nguồn:

```powershell
firebase functions:secrets:set GMAIL_USER
firebase functions:secrets:set GMAIL_APP_PASSWORD
```

Chỉ deploy (`firebase deploy --only functions`) khi đã được chủ dự án cho phép.
Không commit khóa API, tài khoản dịch vụ, mật khẩu hay email người dùng.
