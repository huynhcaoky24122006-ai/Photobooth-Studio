PhotoBooth Studio - backend modules (chưa deploy)

Các file:
- coin.js: purchaseFrame, purchaseSticker, claimDailyReward (Callable Gen 2)
- admin.js: adminAddCoins, adminSetUserVip, adminSetUserLocked (Callable Gen 2)
- index_additions.txt: các dòng cần thêm vào cuối index.js hiện tại

Cách đặt file:
1. Copy coin.js và admin.js vào D:\Photobooth-Studio\functions\
2. Copy guest.js bạn đã có vào cùng thư mục functions\
3. Mở index.js hiện tại, giữ nguyên phần OTP. Thêm nội dung index_additions.txt vào CUỐI file.
4. Chưa deploy. Trước tiên chạy:
   node --check .\coin.js
   node --check .\admin.js
   node --check .\guest.js
   node --check .\index.js

Lưu ý:
- Client không được gửi uid trong callable mua hàng/điểm danh; backend lấy UID từ Firebase Auth.
- claimDailyReward tự tính thưởng theo chu kỳ 10/10/20/20/30/30/50 dựa trên chuỗi ngày liên tiếp, theo Asia/Ho_Chi_Minh.
- Admin callable kiểm tra role == ADMIN trong users/{callerUid}.
- Các thao tác này dùng Admin SDK nên không bị Firestore Rules chặn.
- Đây là bước tạo module và kiểm tra cú pháp; chưa thay Android client, chưa đổi Rules và chưa deploy.
