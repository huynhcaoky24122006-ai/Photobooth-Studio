const admin = require("firebase-admin");
const { FieldValue } = require("firebase-admin/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");

const REGION = "us-central1";
const USERS = "users";
const FRAMES = "frames";
const STICKERS = "stickers";
const CLAIMS = "reward_claims";
const TIME_ZONE = "Asia/Ho_Chi_Minh";
const DAILY_REWARDS = [10, 10, 20, 20, 30, 30, 50];

const db = admin.firestore();

function requireSignedIn(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập.");
  }
  return request.auth.uid;
}

function localDateString(date = new Date()) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: TIME_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);

  const values = {};
  for (const part of parts) {
    if (part.type !== "literal") values[part.type] = part.value;
  }
  return `${values.year}-${values.month}-${values.day}`;
}

function shiftDate(dateString, days) {
  const [year, month, day] = dateString.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day + days));
  return date.toISOString().slice(0, 10);
}

function currentStreak(claimDates, today) {
  let cursor = shiftDate(today, -1);
  let streak = 0;

  while (claimDates.has(cursor)) {
    streak += 1;
    cursor = shiftDate(cursor, -1);
  }
  return streak;
}

async function purchaseItem(request, collectionName, unlockedField, notFoundMessage) {
  const uid = requireSignedIn(request);
  const itemId = String(request.data?.itemId || "").trim();

  if (!itemId || itemId.length > 150) {
    throw new HttpsError("invalid-argument", "Thiếu hoặc sai ID vật phẩm.");
  }

  const userRef = db.collection(USERS).doc(uid);
  const itemRef = db.collection(collectionName).doc(itemId);

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    const itemSnap = await tx.get(itemRef);

    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Không tìm thấy tài khoản.");
    }
    if (!itemSnap.exists) {
      throw new HttpsError("not-found", notFoundMessage);
    }

    const user = userSnap.data();
    const item = itemSnap.data();

    if (user.role !== "MEMBER") {
      throw new HttpsError("permission-denied", "Chỉ thành viên mới được mua vật phẩm.");
    }
    if (user.locked === true) {
      throw new HttpsError("permission-denied", "Tài khoản đã bị khóa.");
    }

    const owned = Array.isArray(user[unlockedField]) ? user[unlockedField] : [];
    if (owned.includes(itemId)) {
      throw new HttpsError("already-exists", "Bạn đã sở hữu vật phẩm này.");
    }

    const itemIsVip = item.vip === true;
    const userIsVip = user.vip === true;
    let price = item.priceInCoins || 0;

    // Quy tắc Cách A: Item VIP mở trực tiếp theo gói VIP, không cần mua bằng Xu
    if (itemIsVip) {
      if (!userIsVip) {
        throw new HttpsError("permission-denied", "Vật phẩm này dành riêng cho thành viên VIP.");
      } else {
        throw new HttpsError("already-exists", "Bạn đã có gói VIP nên có thể dùng ngay vật phẩm này mà không cần mua.");
      }
    }

    // Đảm bảo giá bán cho vật phẩm trả phí là 10 Xu (nếu trên Firestore vẫn còn lưu giá cũ 100 Xu)
    if (price > 10) {
      price = 10;
    }

    // Chặn mua item miễn phí
    if (price <= 0) {
      throw new HttpsError("failed-precondition", "Vật phẩm này miễn phí, bạn có thể sử dụng ngay mà không cần mua.");
    }

    if (!Number.isSafeInteger(price) || price < 0) {
      throw new HttpsError("failed-precondition", "Giá vật phẩm không hợp lệ.");
    }

    const coins = Number.isSafeInteger(user.coins) && user.coins >= 0 ? user.coins : 0;
    if (coins < price) {
      throw new HttpsError("failed-precondition", "Bạn không đủ Xu để mua.");
    }

    const newBalance = coins - price;
    tx.update(userRef, {
      coins: newBalance,
      [unlockedField]: FieldValue.arrayUnion(itemId),
    });

    return { success: true, newBalance, itemId };
  });
}

exports.purchaseFrame = onCall({ region: REGION }, async (request) => {
  return purchaseItem(
    request,
    FRAMES,
    "unlockedFrameIds",
    "Không tìm thấy Frame này."
  );
});

exports.purchaseSticker = onCall({ region: REGION }, async (request) => {
  return purchaseItem(
    request,
    STICKERS,
    "unlockedStickerIds",
    "Không tìm thấy Sticker này."
  );
});

exports.claimDailyReward = onCall({ region: REGION }, async (request) => {
  const uid = requireSignedIn(request);
  const today = localDateString();
  const claimId = `claim_${uid}_${today.replace(/-/g, "")}`;

  const userRef = db.collection(USERS).doc(uid);
  const claimRef = db.collection(CLAIMS).doc(claimId);
  const userClaimsQuery = db.collection(CLAIMS).where("userId", "==", uid);

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    const todayClaimSnap = await tx.get(claimRef);
    const claimsSnap = await tx.get(userClaimsQuery);

    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Không tìm thấy tài khoản.");
    }

    const user = userSnap.data();
    if (user.role !== "MEMBER") {
      throw new HttpsError("permission-denied", "Chỉ thành viên mới được điểm danh.");
    }
    if (user.locked === true) {
      throw new HttpsError("permission-denied", "Tài khoản đã bị khóa.");
    }
    if (todayClaimSnap.exists) {
      throw new HttpsError("already-exists", "Hôm nay bạn đã điểm danh rồi.");
    }

    const claimDates = new Set();
    for (const doc of claimsSnap.docs) {
      const claimDate = doc.get("claimDate");
      if (typeof claimDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(claimDate)) {
        claimDates.add(claimDate);
      }
    }

    const streak = currentStreak(claimDates, today);
    const rewardIndex = streak % DAILY_REWARDS.length;
    const rewardCoins = DAILY_REWARDS[rewardIndex];

    const oldBalance =
      Number.isSafeInteger(user.coins) && user.coins >= 0 ? user.coins : 0;
    const newBalance = oldBalance + rewardCoins;
    const now = Date.now();

    tx.update(userRef, { coins: newBalance });
    tx.create(claimRef, {
      id: claimId,
      userId: uid,
      rewardCoins,
      claimDate: today,
      claimedAt: now,
    });

    return {
      success: true,
      newBalance,
      rewardCoins,
      claimDate: today,
      dayIndex: rewardIndex,
      streak: streak + 1,
    };
  });
});
