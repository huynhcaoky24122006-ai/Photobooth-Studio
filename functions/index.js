const admin = require("firebase-admin");
const nodemailer = require("nodemailer");
const crypto = require("crypto");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
// ======================================================
// 1. KHỞI TẠO FIREBASE ADMIN
// ======================================================
admin.initializeApp();

const db = admin.firestore();
const REGION = "us-central1";

// ======================================================
// 2. CẤU HÌNH GMAIL
// ======================================================

// Credentials live in Firebase Secret Manager, never in source:
//   firebase functions:secrets:set GMAIL_USER
//   firebase functions:secrets:set GMAIL_APP_PASSWORDs
// Only functions that list them in `secrets` can read them, at runtime.
const GMAIL_USER = defineSecret("GMAIL_USER");
const GMAIL_APP_PASSWORD = defineSecret("GMAIL_APP_PASSWORD");

let transporter = null;

function getTransporter() {
  if (!transporter) {
    transporter = nodemailer.createTransport({
      service: "gmail",
      auth: {
        user: GMAIL_USER.value(),
        pass: GMAIL_APP_PASSWORD.value(),
      },
    });
  }
  return transporter;
}

// Cấu hình chung cho HTTP Functions Gen 2
const HTTP_OPTIONS = {
  region: REGION,
  cors: true,
  maxInstances: 10,
  memory: "256MiB",
};

// ======================================================
// 3. OTP - GỬI MÃ XÁC THỰC QUA GMAIL
// ======================================================

exports.sendOtpEmail = onRequest(
  { ...HTTP_OPTIONS, secrets: [GMAIL_USER, GMAIL_APP_PASSWORD] },
  async (req, res) => {
    // Chỉ chấp nhận POST
    if (req.method !== "POST") {
      return res.status(405).json({
        error: "Method not allowed.",
      });
    }

    try {
      const email = String(req.body?.email || "")
        .trim()
        .toLowerCase();

      if (!email) {
        return res.status(400).json({
          error: "Thiếu email.",
        });
      }

      // Kiểm tra định dạng email cơ bản
      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

      if (!emailRegex.test(email)) {
        return res.status(400).json({
          error: "Email không hợp lệ.",
        });
      }

      // Sinh OTP 6 số bằng crypto
      const otpCode = crypto.randomInt(100000, 1000000).toString();

      // OTP có hiệu lực 5 phút
      const expiresAt = Date.now() + 5 * 60 * 1000;

      const otpRef = db.collection("otp_codes").doc(email);

      // Lưu OTP lên Firestore
      await otpRef.set({
        code: otpCode,
        expiresAt: expiresAt,
      });

      // Nội dung email
      const mailOptions = {
        from: `"Photobooth Studio" <${GMAIL_USER.value()}>`,
        to: email,
        subject: "Mã xác thực khôi phục mật khẩu Photobooth Studio",
        text:
          `Mã OTP xác nhận của bạn là: ${otpCode}. ` +
          "Mã có hiệu lực trong 5 phút.",
      };

      await getTransporter().sendMail(mailOptions);

      return res.status(200).json({
        success: true,
        message: "Đã gửi mã OTP thành công.",
      });

    } catch (error) {
      console.error("sendOtpEmail error:", error);

      return res.status(500).json({
        error: "Không thể gửi mã OTP lúc này.",
      });
    }
  }
);

// ======================================================
// 4. OTP - XÁC THỰC VÀ ĐỔI MẬT KHẨU
// ======================================================

exports.verifyAndResetPassword = onRequest(
  HTTP_OPTIONS,
  async (req, res) => {
    // Chỉ chấp nhận POST
    if (req.method !== "POST") {
      return res.status(405).json({
        error: "Method not allowed.",
      });
    }

    try {
      const email = String(req.body?.email || "")
        .trim()
        .toLowerCase();

      const otpCode = String(req.body?.otpCode || "").trim();

      const newPassword = req.body?.newPassword;

      if (!email || !otpCode || !newPassword) {
        return res.status(400).json({
          error: "Thiếu thông tin yêu cầu.",
        });
      }

      if (!/^\d{6}$/.test(otpCode)) {
        return res.status(400).json({
          error: "Mã OTP không hợp lệ.",
        });
      }

      if (typeof newPassword !== "string" || newPassword.length < 6) {
        return res.status(400).json({
          error: "Mật khẩu phải có ít nhất 6 ký tự.",
        });
      }

      // Lấy OTP từ Firestore
      const docRef = db.collection("otp_codes").doc(email);
      const doc = await docRef.get();

      if (!doc.exists) {
        return res.status(400).json({
          error: "Chưa có mã OTP nào được tạo cho email này.",
        });
      }

      const data = doc.data();

      // Kiểm tra thời hạn OTP
      if (
        typeof data.expiresAt !== "number" ||
        Date.now() >= data.expiresAt
      ) {
        await docRef.delete();

        return res.status(400).json({
          error: "Mã OTP đã hết hạn.",
        });
      }

      // Kiểm tra mã OTP
      if (data.code !== otpCode) {
        return res.status(400).json({
          error: "Mã OTP không chính xác.",
        });
      }

      // Tìm tài khoản Firebase Authentication
      const userRecord = await admin.auth().getUserByEmail(email);

      // Cập nhật mật khẩu bằng Firebase Admin SDK
      await admin.auth().updateUser(userRecord.uid, {
        password: newPassword,
      });

      // Xóa OTP sau khi sử dụng thành công
      await docRef.delete();

      return res.status(200).json({
        success: true,
        message: "Đổi mật khẩu thành công.",
      });

    } catch (error) {
      console.error("verifyAndResetPassword error:", error);

      return res.status(500).json({
        error: "Lỗi hệ thống.",
      });
    }
  }
);

// ======================================================
// 5. IMPORT CÁC MODULE BACKEND
// ======================================================

// Guest Photo
const guest = require("./guest");

// Coin Transactions
const coin = require("./coin");

// Daily Missions
const missions = require("./missions");

// Admin Operations
const adminOperations = require("./admin");

// ======================================================
// 6. EXPORT TOÀN BỘ CLOUD FUNCTIONS
// ======================================================

Object.assign(exports, guest, coin, missions, adminOperations);
Object.assign(exports, require("./featured"));
