const admin = require("firebase-admin");
const { onCall, HttpsError } = require("firebase-functions/v2/https");

const REGION = "us-central1";
const USERS = "users";
const PHOTOS = "photos";
const MISSION_CLAIMS = "mission_claims";
const TIME_ZONE = "Asia/Ho_Chi_Minh";

const db = admin.firestore();

const BASE_MISSIONS = [
  {
    id: "take_1_photo",
    title: "Chụp & lưu 1 ảnh",
    description: "Hoàn thành 1 lượt chụp và lưu ảnh vào thư viện hôm nay.",
    rewardCoins: 10,
    target: 1,
  },
  {
    id: "take_3_photos",
    title: "Chụp & lưu 3 ảnh",
    description: "Lưu đủ 3 ảnh vào tài khoản trong ngày hôm nay.",
    rewardCoins: 20,
    target: 3,
  },
  {
    id: "public_1_photo",
    title: "Công khai 1 ảnh",
    description: "Chuyển ít nhất 1 ảnh chụp hôm nay sang chế độ công khai.",
    rewardCoins: 15,
    target: 1,
  },
];

const ALL_COMPLETE_MISSION = {
  id: "complete_all",
  title: "Hoàn thành tất cả nhiệm vụ",
  description: "Đạt mục tiêu cả 3 nhiệm vụ trên trong hôm nay.",
  rewardCoins: 25,
  target: BASE_MISSIONS.length,
};

const MISSION_LIST = [...BASE_MISSIONS, ALL_COMPLETE_MISSION];
const MISSION_MAP = new Map(MISSION_LIST.map((m) => [m.id, m]));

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

function dayBoundsMs(dateString) {
  // Việt Nam cố định UTC+7 (không có DST)
  const startMs = Date.parse(`${dateString}T00:00:00+07:00`);
  const endMs = startMs + 24 * 60 * 60 * 1000;
  return { startMs, endMs };
}

function buildMissionClaimId(uid, missionId, dateString) {
  return `mclaim_${uid}_${missionId}_${dateString.replace(/-/g, "")}`;
}

function assertEligibleMember(userSnap) {
  if (!userSnap.exists) {
    throw new HttpsError("not-found", "Không tìm thấy tài khoản.");
  }
  const user = userSnap.data();
  if (user.role !== "MEMBER") {
    throw new HttpsError("permission-denied", "Chỉ thành viên mới được tham gia nhiệm vụ.");
  }
  if (user.locked === true) {
    throw new HttpsError("permission-denied", "Tài khoản đã bị khóa.");
  }
  return user;
}

function computeProgress(photosDocs, claimedIds, startMs, endMs) {
  let todayPhotoCount = 0;
  let todayPublicCount = 0;

  for (const doc of photosDocs) {
    const createdAt = doc.get("createdAt");
    if (typeof createdAt === "number" && createdAt >= startMs && createdAt < endMs) {
      todayPhotoCount += 1;
      if (doc.get("private") === false) {
        todayPublicCount += 1;
      }
    }
  }

  const baseProgress = {
    take_1_photo: Math.min(todayPhotoCount, 1),
    take_3_photos: Math.min(todayPhotoCount, 3),
    public_1_photo: Math.min(todayPublicCount, 1),
  };

  let completedBaseCount = 0;
  for (const m of BASE_MISSIONS) {
    if ((baseProgress[m.id] || 0) >= m.target) {
      completedBaseCount += 1;
    }
  }

  return MISSION_LIST.map((m) => {
    const progress = m.id === ALL_COMPLETE_MISSION.id
      ? completedBaseCount
      : (baseProgress[m.id] || 0);
    const completed = progress >= m.target;
    const claimed = claimedIds.has(m.id);

    return {
      id: m.id,
      title: m.title,
      description: m.description,
      rewardCoins: m.rewardCoins,
      progress,
      target: m.target,
      completed,
      claimed,
    };
  });
}

exports.getDailyMissions = onCall({ region: REGION }, async (request) => {
  const uid = requireSignedIn(request);
  const today = localDateString();
  const { startMs, endMs } = dayBoundsMs(today);

  const [userSnap, photosSnap, claimsSnap] = await Promise.all([
    db.collection(USERS).doc(uid).get(),
    db.collection(PHOTOS).where("ownerId", "==", uid).get(),
    db.collection(MISSION_CLAIMS).where("userId", "==", uid).get(),
  ]);

  const user = assertEligibleMember(userSnap);
  const coins = Number.isSafeInteger(user.coins) && user.coins >= 0 ? user.coins : 0;

  const claimedIds = new Set();
  for (const doc of claimsSnap.docs) {
    if (doc.get("claimDate") === today) {
      const missionId = doc.get("missionId");
      if (typeof missionId === "string") claimedIds.add(missionId);
    }
  }

  const missions = computeProgress(photosSnap.docs, claimedIds, startMs, endMs);

  return {
    date: today,
    coins,
    missions,
  };
});

exports.claimMissionReward = onCall({ region: REGION }, async (request) => {
  const uid = requireSignedIn(request);
  const missionId = String(request.data?.missionId || "").trim();
  const missionDef = MISSION_MAP.get(missionId);

  if (!missionDef) {
    throw new HttpsError("invalid-argument", "Nhiệm vụ không hợp lệ.");
  }

  const today = localDateString();
  const { startMs, endMs } = dayBoundsMs(today);
  const claimId = buildMissionClaimId(uid, missionId, today);

  const userRef = db.collection(USERS).doc(uid);
  const claimRef = db.collection(MISSION_CLAIMS).doc(claimId);
  const photosQuery = db.collection(PHOTOS).where("ownerId", "==", uid);

  return db.runTransaction(async (tx) => {
    const [userSnap, claimSnap, photosSnap] = await Promise.all([
      tx.get(userRef),
      tx.get(claimRef),
      tx.get(photosQuery),
    ]);

    const user = assertEligibleMember(userSnap);

    if (claimSnap.exists) {
      throw new HttpsError("already-exists", "Bạn đã nhận thưởng nhiệm vụ này hôm nay rồi.");
    }

    const missions = computeProgress(photosSnap.docs, new Set(), startMs, endMs);
    const targetMission = missions.find((m) => m.id === missionId);

    if (!targetMission || !targetMission.completed) {
      throw new HttpsError("failed-precondition", "Bạn chưa hoàn thành nhiệm vụ này.");
    }

    const oldBalance = Number.isSafeInteger(user.coins) && user.coins >= 0 ? user.coins : 0;
    const rewardCoins = missionDef.rewardCoins;
    const newBalance = oldBalance + rewardCoins;
    const now = Date.now();

    tx.update(userRef, { coins: newBalance });
    tx.create(claimRef, {
      id: claimId,
      userId: uid,
      missionId,
      claimDate: today,
      rewardCoins,
      claimedAt: now,
    });

    return {
      success: true,
      missionId,
      rewardCoins,
      newBalance,
      claimDate: today,
    };
  });
});