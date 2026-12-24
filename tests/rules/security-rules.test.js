const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const root = path.resolve(__dirname, "../..");
const projectId = "demo-photobooth-security";
let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      rules: fs.readFileSync(path.join(root, "firestore.rules"), "utf8"),
    },
    storage: {
      rules: fs.readFileSync(path.join(root, "storage.rules"), "utf8"),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.clearStorage();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("memberA").set({
      id: "memberA",
      email: "a@example.com",
      name: "Member A",
      role: "MEMBER",
      coins: 100,
      vip: false,
      locked: false,
      unlockedFrameIds: [],
      unlockedStickerIds: [],
    });
    await db.collection("users").doc("memberB").set({
      id: "memberB",
      email: "b@example.com",
      name: "Member B",
      role: "MEMBER",
      coins: 50,
      vip: false,
      locked: false,
      unlockedFrameIds: [],
      unlockedStickerIds: [],
    });
    await db.collection("users").doc("admin").set({
      id: "admin",
      email: "admin@example.com",
      name: "Admin",
      role: "ADMIN",
      coins: 0,
      vip: false,
      locked: false,
      unlockedFrameIds: [],
      unlockedStickerIds: [],
    });
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

function jpegBytes(size) {
  const bytes = new Uint8Array(size);
  if (size >= 3) {
    bytes[0] = 0xff;
    bytes[1] = 0xd8;
    bytes[2] = 0xff;
  }
  return bytes;
}

async function uploadPhoto(uid, photoId, isPrivate) {
  const storage = testEnv.authenticatedContext(uid).storage();
  const ref = storage.ref(`photos/${uid}/${photoId}.jpg`);
  await assertSucceeds(ref.put(jpegBytes(1024), {
    contentType: "image/jpeg",
    customMetadata: {
      ownerId: uid,
      private: isPrivate ? "true" : "false",
    },
  }));
  return ref;
}

test("Member can read self and update name only", async () => {
  const db = testEnv.authenticatedContext("memberA").firestore();
  await assertSucceeds(db.collection("users").doc("memberA").get());
  await assertFails(db.collection("users").doc("memberB").get());
  await assertSucceeds(db.collection("users").doc("memberA").update({ name: "Tên mới" }));

  await assertFails(db.collection("users").doc("memberA").update({ coins: 999 }));
  await assertFails(db.collection("users").doc("memberA").update({ vip: true }));
  await assertFails(db.collection("users").doc("memberA").update({ locked: true }));
  await assertFails(db.collection("users").doc("memberA").update({ role: "ADMIN" }));
  await assertFails(db.collection("users").doc("memberA").update({ unlockedFrameIds: ["frame"] }));
  await assertFails(db.collection("users").doc("memberA").update({ unlockedStickerIds: ["sticker"] }));
});

test("Admin can read users but cannot directly update sensitive fields", async () => {
  const db = testEnv.authenticatedContext("admin").firestore();
  await assertSucceeds(db.collection("users").doc("memberA").get());
  await assertSucceeds(db.collection("users").doc("memberB").get());

  await assertFails(db.collection("users").doc("memberA").update({ coins: 999 }));
  await assertFails(db.collection("users").doc("memberA").update({ vip: true }));
  await assertFails(db.collection("users").doc("memberA").update({ locked: true }));
  await assertFails(db.collection("users").doc("memberA").update({ role: "MEMBER" }));
  await assertFails(db.collection("users").doc("memberA").update({ unlockedFrameIds: ["frame"] }));
  await assertFails(db.collection("users").doc("memberA").update({ unlockedStickerIds: ["sticker"] }));

  await assertSucceeds(db.collection("frames").doc("frame-test").set({
    id: "frame-test", name: "Frame", imageUrl: "https://example.invalid/frame.png",
    vip: false, priceInCoins: 10, category: "Test",
  }));
  await assertSucceeds(db.collection("stickers").doc("sticker-test").set({
    id: "sticker-test", name: "Sticker", imageUrl: "https://example.invalid/sticker.png",
    vip: false, priceInCoins: 5,
  }));
});

test("Member photo upload/delete rules", async () => {
  const memberAStorage = testEnv.authenticatedContext("memberA").storage();
  const memberBOtherStorage = testEnv.authenticatedContext("memberB").storage();

  await assertSucceeds(memberAStorage.ref("photos/memberA/valid.jpg").put(jpegBytes(1024), {
    contentType: "image/jpeg",
    customMetadata: { ownerId: "memberA", private: "true" },
  }));

  await assertFails(memberAStorage.ref("photos/memberB/invalid-owner.jpg").put(jpegBytes(1024), {
    contentType: "image/jpeg",
    customMetadata: { ownerId: "memberB", private: "true" },
  }));

  await assertFails(memberAStorage.ref("photos/memberA/not-jpeg.jpg").put(new Uint8Array([1, 2, 3]), {
    contentType: "text/plain",
    customMetadata: { ownerId: "memberA", private: "true" },
  }));

  await assertFails(memberAStorage.ref("photos/memberA/large.jpg").put(jpegBytes(15 * 1024 * 1024), {
    contentType: "image/jpeg",
    customMetadata: { ownerId: "memberA", private: "true" },
  }));

  await assertSucceeds(memberAStorage.ref("photos/memberA/delete-me.jpg").put(jpegBytes(1024), {
    contentType: "image/jpeg",
    customMetadata: { ownerId: "memberA", private: "true" },
  }));
  await assertSucceeds(memberAStorage.ref("photos/memberA/delete-me.jpg").delete());

  await uploadPhoto("memberA", "private-delete-target", true);
  await assertFails(memberBOtherStorage.ref("photos/memberA/private-delete-target.jpg").delete());
});

test("Private/public photo read follows Firestore private metadata", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("photos").doc("private-photo").set({
      id: "private-photo", ownerId: "memberA", private: true,
      createdAt: Date.now(), storagePath: "photos/memberA/private-photo.jpg",
    });
    await db.collection("photos").doc("public-photo").set({
      id: "public-photo", ownerId: "memberA", private: false,
      createdAt: Date.now(), storagePath: "photos/memberA/public-photo.jpg",
    });
  });

  await uploadPhoto("memberA", "private-photo", true);
  await uploadPhoto("memberA", "public-photo", false);

  await assertSucceeds(testEnv.authenticatedContext("memberA").storage().ref("photos/memberA/private-photo.jpg").getDownloadURL());
  await assertFails(testEnv.authenticatedContext("memberB").storage().ref("photos/memberA/private-photo.jpg").getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext("memberB").storage().ref("photos/memberA/public-photo.jpg").getDownloadURL());
});

test("Backend-only collections deny direct client writes", async () => {
  const db = testEnv.authenticatedContext("memberA").firestore();
  await assertFails(db.collection("reward_claims").doc("claim").set({ userId: "memberA", claimDate: "2026-12-09" }));
  await assertFails(db.collection("otp_codes").doc("a@example.com").set({ code: "123456" }));
  await assertFails(db.collection("guest_temp_photos").doc("guest").set({ status: "ACTIVE" }));
});

test("Guest-temp Storage and direct client reads/writes are denied", async () => {
  const guestStorage = testEnv.unauthenticatedContext().storage();
  await assertFails(guestStorage.ref("guest-temp/test.jpg").put(jpegBytes(100), { contentType: "image/jpeg" }));
  await assertFails(guestStorage.ref("guest-temp/test.jpg").getDownloadURL());
});

test("Firestore photo read allow/deny and Admin Storage role", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("photos").doc("private-photo").set({
      id: "private-photo", ownerId: "memberA", private: true, createdAt: Date.now(),
      storagePath: "photos/memberA/private-photo.jpg",
    });
    await context.firestore().collection("photos").doc("public-photo").set({
      id: "public-photo", ownerId: "memberA", private: false, createdAt: Date.now(),
      storagePath: "photos/memberA/public-photo.jpg",
    });
  });

  await assertFails(testEnv.authenticatedContext("memberB").firestore().collection("photos").doc("private-photo").get());
  await assertSucceeds(testEnv.authenticatedContext("memberB").firestore().collection("photos").doc("public-photo").get());

  const adminStorage = testEnv.authenticatedContext("admin").storage();
  await assertSucceeds(adminStorage.ref("frames/admin-frame.png").put(jpegBytes(1024), { contentType: "image/jpeg" }));
});

test("Resource writes require an active Admin profile across both services", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc("lockedAdmin").set({role: "ADMIN", locked: true});
  });
  for (const context of [
    testEnv.unauthenticatedContext(),
    testEnv.authenticatedContext("memberA", { admin: true }),
    testEnv.authenticatedContext("lockedAdmin", { admin: true }),
  ]) {
    await assertFails(context.firestore().doc("stickers/resource").set({ name: "Sticker" }));
    await assertFails(context.storage().ref("stickers/resource.png").put(jpegBytes(10), {contentType: "image/png"}));
  }
});

test("Featured invitations require owner or admin and expired images cannot be loaded", async () => {
  const owner = testEnv.authenticatedContext("memberA");
  const viewer = testEnv.authenticatedContext("memberB");
  const operator = testEnv.authenticatedContext("admin");
  const guest = testEnv.unauthenticatedContext();
  const invitation = "featured_invitations/memberA";
  const publication = "featured_photos/memberA";
  const featuredImage = "featured/memberA/published.jpg";

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(invitation).set({status: "PENDING"});
    await context.storage().ref(featuredImage).put(jpegBytes(20), {contentType: "image/jpeg"});
    await context.storage().ref("featured/memberA/unpublished.jpg").put(
      jpegBytes(20), {contentType: "image/jpeg"});
  });
  await assertSucceeds(owner.firestore().doc(invitation).get());
  await assertSucceeds(operator.firestore().doc(invitation).get());
  await assertFails(viewer.firestore().doc(invitation).get());
  await assertFails(owner.firestore().doc(publication).set({imageName: "published.jpg"}));
  await assertFails(viewer.storage().ref(featuredImage).getDownloadURL());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(publication).set({imageName: "published.jpg", publishedAt: new Date()});
  });
  await assertSucceeds(viewer.firestore().doc(publication).get());
  await assertSucceeds(viewer.storage().ref(featuredImage).getDownloadURL());
  await assertFails(viewer.storage().ref("featured/memberA/unpublished.jpg").getDownloadURL());
  await assertFails(guest.firestore().doc(publication).get());
  await assertFails(guest.storage().ref(featuredImage).getDownloadURL());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(publication).update({
      publishedAt: new Date(Date.now() - 24 * 60 * 60 * 1000),
    });
  });
  await assertFails(viewer.storage().ref(featuredImage).getDownloadURL());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(publication).delete();
  });
  await assertFails(viewer.storage().ref(featuredImage).getDownloadURL());
});

test("Active featured comments and own likes are readable by members", async () => {
  const owner = testEnv.authenticatedContext("memberA");
  const viewer = testEnv.authenticatedContext("memberB");
  const post = "featured_photos/memberA";
  const path = post + "/publications/featured.jpg";
  await testEnv.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    await db.doc(post).set({imageName: "featured.jpg", publishedAt: new Date()});
    await db.doc(path + "/likes/memberB").set({createdAt: new Date()});
    await db.doc(path + "/comments/comment").set({text: "Đẹp quá!", createdAt: new Date()});
  });
  await assertSucceeds(viewer.firestore().doc(path + "/likes/memberB").get());
  await assertSucceeds(owner.firestore().collection(path + "/comments").get());
  await assertSucceeds(viewer.firestore().collection(path + "/comments").get());
  await assertFails(owner.firestore().doc(path + "/likes/memberB").get());
  await assertFails(viewer.firestore().doc(path + "/comments/comment").update({text: "Khác"}));
  await testEnv.withSecurityRulesDisabled(async context => {
    await context.firestore().doc(post).update({publishedAt: new Date(Date.now() - 86460000)});
  });
  await assertFails(testEnv.authenticatedContext("memberB").firestore()
      .collection(path + "/comments").get({source: "server"}));
});
