# BÁO CÁO TỔNG KẾT VÀ HƯỚNG DẪN DỰ ÁN PHOTOBOOTH STUDIO

---

## 📌 I. TỔNG QUAN HỆ THỐNG (SYSTEM OVERVIEW)

**Photobooth Studio** là ứng dụng di động Android cao cấp hỗ trợ chụp ảnh, chỉnh sửa khung hình, điểm danh nhận xu, cửa hàng vật phẩm và quản lý người dùng với kiến trúc Backend Đám mây hiện đại.

- **Frontend App**: Android Java (Java 11), Material Design 3, Room Database (Cache Cục Bộ), SharedPreferences (Session), MVVM & Repository Pattern.
- **Backend Server**: Firebase Cloud Functions Gen 2 (Node.js 24 + Firebase Admin SDK + Nodemailer), khu vực `us-central1`.
- **Database & Cloud Storage**: Firebase Auth, Firestore Database (Bảo mật 100% bằng `firestore.rules`), Firebase Storage (Bảo mật bằng `storage.rules`).

---

## 🛠️ II. TÓM TẮT CÁC HẠNG MỤC ĐÃ HOÀN THÀNH

### 1. Tầng Xác Thực & Khôi Phục Mật Khẩu (Auth Feature)
- **Đăng nhập Member & Cổng Admin**: Xác thực qua Firebase Auth + kiểm tra role `ADMIN`/`MEMBER` và cờ `isLocked` trên Firestore.
- **Tự động khôi phục phiên (`restoreSession`)**: Tự động nhận diện trạng thái đăng nhập khi mở app ở `WelcomeActivity`.
- **Quên Mật Khẩu qua OTP & Cloud Functions**:
  - Gọi HTTPS API `sendOtpEmail` ➔ Server sinh mã 6 số và gửi mail tự động qua Gmail Nodemailer.
  - Tích hợp đồng hồ đếm ngược 60 giây chống spam nút bấm.
  - Gọi HTTPS API `verifyAndResetPassword` ➔ Server kiểm tra OTP và dùng Admin SDK cập nhật trực tiếp mật khẩu trên Firebase Auth mà không gửi link web rườm rà (100% In-app).

### 2. Tầng Quản Lý Hồ Sơ & Giao Diện (Profile & UI)
- **Màn hình Profile chuẩn nhận diện**: Thiết kế chuẩn UI/UX, hỗ trợ Edge-To-Edge (kéo dài chiều cao Bottom Navigation xuống đáy màn hình).
- **Lắng nghe Realtime (`listenCurrentUser`)**: Tích hợp `addSnapshotListener` giúp số Xu, trạng thái VIP hay các thay đổi từ Admin/Server nhảy số tự động tức thì trên giao diện mà không cần load lại màn hình.
- **Bộ Dialog Tùy Chỉnh (`dialogs/`)**:
  - `LoadingDialog`: Hộp thoại chờ mượt mà.
  - `CustomAlertDialog`: Hộp thoại thông báo tùy chỉnh hỗ trợ 4 trạng thái (Thành công, Thất bại, Cảnh báo, Xác nhận).

### 3. Tầng Nghiệp Vụ Kinh Tế & Backend Callables (Coin & Admin Backend)
Đã chuyển đổi 100% các thao tác thay đổi số dư/quyền sang **6 Firebase Callable Functions (us-central1)**:
1. `purchaseFrame`: Mua khung ảnh ➔ Server tự đọc giá, trừ Xu và thêm vật phẩm vào `unlockedFrameIds`.
2. `purchaseSticker`: Mua hình dán ➔ Server tự trừ Xu và thêm vật phẩm vào `unlockedStickerIds`.
3. `claimDailyReward`: Điểm danh ➔ Server tự tính toán múi giờ Việt Nam (`Asia/Ho_Chi_Minh`), chuỗi streak, số Xu thưởng và chống điểm danh trùng 2 lần/ngày (`ALREADY_EXISTS`).
4. `adminAddCoins`: Admin cộng Xu cho Member (Xác thực quyền Admin từ Firebase Auth Token).
5. `adminSetUserVip`: Admin bật/tắt VIP cho Member.
6. `adminSetUserLocked`: Admin khóa/mở khóa tài khoản Member (Bảo vệ không cho tự khóa Admin).

### 4. Tầng Bảo Mật & Quy Tắc An Toàn (Security Rules)
- **`firestore.rules`**:
  - Member khi đăng ký chỉ được tự tạo hồ sơ chính mình với dữ liệu mặc định (`role = MEMBER`, `coins = 0`, `vip = false`, `locked = false`).
  - Sau khi đăng ký, Member **chỉ được tự sửa tên (`name`)**, cấm tuyệt đối client tự chỉnh sửa `coins`, `vip`, `locked`, hay `role`.
  - Các collection `reward_claims`, `otp_codes`, `guest_temp_photos` khóa toàn bộ quyền ghi từ client (chỉ dành riêng cho backend Server).
- **`storage.rules`**: Giới hạn dung lượng upload < 15MB, chỉ chính chủ mới có quyền ghi/xóa ảnh trong `photos/{uid}/`.

### 5. Lớp Kiểm Thử Tích Hợp (`CallableFunctionsIntegrationTest.java`)
- Lớp kiểm thử độc lập hỗ trợ chạy test thủ công từng Callable Function với đầy đủ log `[SUCCESS]`, `[FAILED]`, `[RAW CALLABLE ERROR]`.

---

## 📂 III. DANH SÁCH FILE NGUỒN CHÍNH (SOURCE FILES LIST)

### Android Java Code (`app/src/main/java/com/example/photoboothstudio/`)
- `data/remote/FirestoreHelper.java` - Lớp tương tác Firestore & Firebase Functions.
- `data/remote/FirebaseAuthHelper.java` - Lớp xác thực Firebase Auth.
- `data/remote/FirebaseStorageHelper.java` - Lớp quản lý upload/xóa ảnh Storage.
- `data/repository/AuthRepository.java` - Repository điều phối đăng nhập, session, cache Room.
- `data/repository/PhotoRepository.java` - Repository quản lý ảnh cá nhân & album.
- `dialogs/LoadingDialog.java` & `CustomAlertDialog.java` - Hệ thống Dialog tùy chỉnh.
- `features/auth/WelcomeActivity.java` - Màn hình chào & khôi phục session.
- `features/auth/MemberLoginActivity.java` - Đăng nhập Member.
- `features/auth/AdminLoginActivity.java` - Đăng nhập cổng Admin.
- `features/auth/RegisterActivity.java` - Đăng ký tài khoản Member.
- `features/auth/ForgotPasswordActivity.java` - Quên mật khẩu qua OTP 6 số.
- `features/auth/ResetPasswordActivity.java` - Đặt lại mật khẩu mới.
- `features/member/ProfileActivity.java` - Màn hình hồ sơ cá nhân Realtime.
- `utils/CloudFunctionHelper.java` - Client gọi HTTPS Cloud Functions OTP.
- `utils/CallableFunctionsIntegrationTest.java` - Lớp kiểm thử 6 Callable Functions.

### Security & Backend Configuration
- `firestore.rules` - Bộ quy tắc bảo mật cơ sở dữ liệu Firestore.
- `storage.rules` - Bộ quy tắc bảo mật lưu trữ ảnh Storage.
- `firebase.json` - Cấu hình liên kết deployment Firebase.
- `functions/index.js` - Mã nguồn Server Node.js gửi OTP mail & reset password.

---

## 🚀 IV. HƯỚNG DẪN CẬP NHẬT ANDROID STUDIO & TÍCH HỢP GITHUB COPILOT STUDENT

### 1. Cập nhật Android Studio an toàn (100% Không mất dữ liệu)
> **Lưu ý quan trọng**: Việc nâng cấp ứng dụng Android Studio (IDE) **tuyệt đối KHÔNG làm mất hay ảnh hưởng đến bất kỳ file code nào trong dự án của bạn**. Mã nguồn dự án nằm ở thư mục `D:/Photobooth-Studio` hoàn toàn độc lập với phần mềm IDE.

**Các bước nâng cấp**:
1. Mở Android Studio ➔ Bấm vào menu **Help** ➔ Chọn **Check for Updates...**
2. Bấm nút **Update and Restart** để phần mềm tự động tải và cài đặt bản mới nhất.
3. *(Hoặc)* Bạn có thể tải bộ cài mới nhất từ trang chủ [developer.android.com/studio](https://developer.android.com/studio) và chạy đè lên. Android Studio sẽ tự động giữ lại toàn bộ thiết lập cũ của bạn.

---

### 2. Kích hoạt GitHub Copilot Student Pack miễn phí trên Android Studio
Khi bạn đã có gói **GitHub Student Developer Pack**:

1. Mở Android Studio vừa cập nhật.
2. Mở cửa sổ **Settings / Preferences** (`Ctrl + Alt + S` trên Windows).
3. Chọn mục **Plugins** ở menu bên trái.
4. Chọn tab **Marketplace** ➔ Gõ tìm kiếm từ khóa **`GitHub Copilot`**.
5. Bấm nút **Install** ➔ Đợi cài xong và bấm **Restart IDE**.
6. Sau khi khởi động lại:
   - Bấm vào menu **Tools** ➔ Chọn **GitHub Copilot** ➔ Bấm **Login to GitHub**.
   - Trình duyệt sẽ bật lên ➔ Bạn đăng nhập đúng tài khoản GitHub đã được cấp gói **Student Pack** ➔ Bấm **Authorize GitHub Copilot Plugin**.
7. **Thành công!** Bây giờ bạn sẽ có gợi ý code tự động AI siêu thông minh và bảng chat Copilot miễn phí ngay bên trong Android Studio!
