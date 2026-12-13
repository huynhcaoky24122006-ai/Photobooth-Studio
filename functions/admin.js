const admin = require("firebase-admin");
const { onCall, HttpsError } = require("firebase-functions/v2/https");

const REGION = "us-central1";
const db = admin.firestore();

function requireSignedIn(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập.");
  }
  return request.auth.uid;
}

async function readAdminAndTarget(tx, adminUid, targetUid) {
  const adminRef = db.collection("users").doc(adminUid);
  const targetRef = db.collection("users").doc(targetUid);

  const adminSnap = await tx.get(adminRef);
  const targetSnap = await tx.get(targetRef);

  if (!adminSnap.exists || adminSnap.get("role") !== "ADMIN" || adminSnap.get("locked") === true) {
    throw new HttpsError("permission-denied", "Bạn không có quyền Admin.");
  }
  if (!targetSnap.exists) {
    throw new HttpsError("not-found", "Không tìm thấy tài khoản cần thao tác.");
  }

  return { targetRef, target: targetSnap.data() };
}

exports.adminAddCoins = onCall({ region: REGION }, async (request) => {
  const adminUid = requireSignedIn(request);
  const targetUid = String(request.data?.targetUid || "").trim();
  const amount = request.data?.amount;

  if (!targetUid || targetUid.length > 150) {
    throw new HttpsError("invalid-argument", "Thiếu hoặc sai UID người nhận.");
  }
  if (!Number.isSafeInteger(amount) || amount <= 0 || amount > 1000000) {
    throw new HttpsError("invalid-argument", "Số Xu phải là số nguyên từ 1 đến 1.000.000.");
  }

  return db.runTransaction(async (tx) => {
    const { targetRef, target } = await readAdminAndTarget(tx, adminUid, targetUid);
    const oldBalance =
      Number.isSafeInteger(target.coins) && target.coins >= 0 ? target.coins : 0;
    const newBalance = oldBalance + amount;

    tx.update(targetRef, { coins: newBalance });
    return { success: true, newBalance, targetUid };
  });
});

exports.adminSetUserVip = onCall({ region: REGION }, async (request) => {
  const adminUid = requireSignedIn(request);
  const targetUid = String(request.data?.targetUid || "").trim();
  const vip = request.data?.vip;

  if (!targetUid || typeof vip !== "boolean") {
    throw new HttpsError("invalid-argument", "Thiếu UID hoặc trạng thái VIP không hợp lệ.");
  }

  return db.runTransaction(async (tx) => {
    const { targetRef } = await readAdminAndTarget(tx, adminUid, targetUid);
    tx.update(targetRef, { vip });
    return { success: true, targetUid, vip };
  });
});

exports.adminSetUserLocked = onCall({ region: REGION }, async (request) => {
  const adminUid = requireSignedIn(request);
  const targetUid = String(request.data?.targetUid || "").trim();
  const locked = request.data?.locked;

  if (!targetUid || typeof locked !== "boolean") {
    throw new HttpsError("invalid-argument", "Thiếu UID hoặc trạng thái khóa không hợp lệ.");
  }
  if (locked && targetUid === adminUid) {
    throw new HttpsError("failed-precondition", "Không thể tự khóa tài khoản đang đăng nhập.");
  }

  return db.runTransaction(async (tx) => {
    const { targetRef, target } = await readAdminAndTarget(tx, adminUid, targetUid);
    if (locked && target.role === "ADMIN") {
      throw new HttpsError("failed-precondition", "Không thể khóa tài khoản Admin.");
    }

    tx.update(targetRef, { locked });
    return { success: true, targetUid, locked };
  });
});
