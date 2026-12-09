/**
 * QR tải ảnh tạm cho Guest.
 *  - uploadGuestPhoto : Android gửi JPEG lên, server lưu vào guest-temp/ và trả token.
 *  - getGuestPhoto    : QR trỏ vào đây; kiểm tra token + hạn rồi mới trả ảnh.
 *  - cleanupGuestPhotos: chạy định kỳ, xóa file Storage và document đã hết hạn.
 * Token chỉ lưu dạng băm SHA-256; client không bao giờ đọc/ghi trực tiếp Storage hay Firestore.
 */
const crypto = require("crypto");
const admin = require("firebase-admin");
const { onRequest } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");

const REGION = "us-central1";
const COLLECTION = "guest_temp_photos";
const TTL_MS = 30 * 60 * 1000; // 30 phút
const MAX_BYTES = 8 * 1024 * 1024;
const PHOTO_ID_RE = /^[0-9a-f-]{36}$/;
const TOKEN_RE = /^[0-9a-f]{64}$/;

const sha256Hex = (value) => crypto.createHash("sha256").update(value).digest("hex");

function sendInvalid(res) {
  res.status(404).type("html").send(
    "<!doctype html><meta charset=\"utf-8\">" +
    "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
    "<p style=\"font-family:sans-serif;text-align:center;margin-top:20vh;padding:0 24px\">" +
    "Liên kết không hợp lệ hoặc ảnh đã hết hạn.</p>");
}

// ---------- 1. Upload ảnh Guest ----------
exports.uploadGuestPhoto = onRequest(
  { region: REGION, cors: true, maxInstances: 10, memory: "512MiB" },
  async (req, res) => {
    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method not allowed." });
    }
    const body = req.rawBody;
    if (!body || body.length === 0) {
      return res.status(400).json({ error: "Thiếu dữ liệu ảnh." });
    }
    if (body.length > MAX_BYTES) {
      return res.status(413).json({ error: "Ảnh quá lớn." });
    }
    // Chỉ nhận JPEG thật (3 byte đầu FF D8 FF).
    if (!(body[0] === 0xff && body[1] === 0xd8 && body[2] === 0xff)) {
      return res.status(400).json({ error: "Chỉ nhận ảnh JPEG." });
    }

    const photoId = crypto.randomUUID();
    const token = crypto.randomBytes(32).toString("hex"); // 256 bit
    const storagePath = `guest-temp/${photoId}.jpg`;
    const now = Date.now();
    const file = admin.storage().bucket().file(storagePath);

    try {
      await file.save(body, { contentType: "image/jpeg", resumable: false });
      try {
        await admin.firestore().collection(COLLECTION).doc(photoId).set({
          storagePath,
          tokenHash: sha256Hex(token),
          createdAt: now,
          expiresAt: now + TTL_MS,
          status: "ACTIVE",
        });
      } catch (e) {
        await file.delete({ ignoreNotFound: true }); // không để file rác
        throw e;
      }
      return res.status(200).json({ photoId, token, ttlSeconds: TTL_MS / 1000 });
    } catch (error) {
      console.error("uploadGuestPhoto lỗi:", error);
      return res.status(500).json({ error: "Không thể lưu ảnh." });
    }
  });

// ---------- 2. Tải ảnh bằng token (đích của mã QR) ----------
exports.getGuestPhoto = onRequest(
  { region: REGION, maxInstances: 10 },
  async (req, res) => {
    if (req.method !== "GET" && req.method !== "HEAD") {
      return res.status(405).send("Method not allowed.");
    }
    const photoId = String(req.query.photoId || "");
    const token = String(req.query.token || "");
    if (!PHOTO_ID_RE.test(photoId) || !TOKEN_RE.test(token)) {
      return sendInvalid(res);
    }

    try {
      const snap = await admin.firestore().collection(COLLECTION).doc(photoId).get();
      if (!snap.exists) {
        return sendInvalid(res);
      }
      const data = snap.data();

      const expected = Buffer.from(data.tokenHash || "", "hex");
      const actual = Buffer.from(sha256Hex(token), "hex");
      const tokenOk = expected.length === actual.length &&
        crypto.timingSafeEqual(expected, actual);
      // Mọi trường hợp sai/hết hạn đều trả cùng một thông báo, không lộ lý do.
      if (!tokenOk || data.status !== "ACTIVE" || Date.now() > data.expiresAt) {
        return sendInvalid(res);
      }

      res.set("Content-Type", "image/jpeg");
      res.set("Cache-Control", "private, no-store");
      const disposition = req.query.download === "1" ? "attachment" : "inline";
      res.set("Content-Disposition", `${disposition}; filename="photobooth.jpg"`);

      admin.storage().bucket().file(data.storagePath).createReadStream()
        .on("error", (e) => {
          console.error("getGuestPhoto stream lỗi:", e);
          if (!res.headersSent) {
            sendInvalid(res);
          } else {
            res.end();
          }
        })
        .pipe(res);
    } catch (error) {
      console.error("getGuestPhoto lỗi:", error);
      return res.status(500).send("Lỗi hệ thống.");
    }
  });

// ---------- 3. Dọn ảnh hết hạn ----------
exports.cleanupGuestPhotos = onSchedule(
  { region: REGION, schedule: "every 10 minutes", timeZone: "Asia/Ho_Chi_Minh" },
  async () => {
    const db = admin.firestore();
    const bucket = admin.storage().bucket();
    let removed = 0;

    for (let round = 0; round < 10; round++) {
      const snap = await db.collection(COLLECTION)
        .where("expiresAt", "<", Date.now()).limit(100).get();
      if (snap.empty) {
        break;
      }
      await Promise.all(snap.docs.map(async (doc) => {
        try {
          // Xóa file trước; lỗi thì giữ document để lần sau thử lại.
          await bucket.file(doc.data().storagePath).delete({ ignoreNotFound: true });
          await doc.ref.delete();
          removed++;
        } catch (e) {
          console.error(`Không dọn được ${doc.id}:`, e);
        }
      }));
    }
    console.log(`cleanupGuestPhotos: đã dọn ${removed} ảnh hết hạn.`);
  });
