const {test, before, after} = require("node:test");
const assert = require("node:assert/strict");
const {createRequire} = require("node:module");
const path = require("node:path");
const loadFunction = createRequire(path.resolve(__dirname, "../../functions/package.json"));
const projectId = "demo-photobooth-security";
let admin, operations, guest, db, bucket;

before(() => {
  for (const key of ["FIRESTORE_EMULATOR_HOST", "FIREBASE_STORAGE_EMULATOR_HOST"]) {
    assert.match(process.env[key] || "", /^(127\.0\.0\.1|localhost):\d+$/);
  }
  admin = loadFunction("firebase-admin");
  admin.initializeApp({projectId, storageBucket: projectId + ".appspot.com"});
  db = admin.firestore();
  bucket = admin.storage().bucket();
  operations = loadFunction("./admin");
  guest = loadFunction("./guest");
});
after(async () => { if (admin?.apps.length) await admin.app().delete(); });

test("Admin actions persist and a locked caller is rejected", async () => {
  const caller = db.doc("users/operator");
  const member = db.doc("users/customer");
  await caller.set({role: "ADMIN", locked: false});
  await member.set({role: "MEMBER", coins: 10, vip: false, locked: false});
  const call = (fn, data) => fn.run({auth: {uid: caller.id}, data: {targetUid: member.id, ...data}});
  await call(operations.adminAddCoins, {amount: 7});
  await call(operations.adminSetUserVip, {vip: true});
  await call(operations.adminSetUserLocked, {locked: true});
  assert.deepEqual((await member.get()).data(), {role: "MEMBER", coins: 17, vip: true, locked: true});
  await assert.rejects(call(operations.adminSetUserLocked, {targetUid: caller.id, locked: true}),
      {code: "failed-precondition"});
  await caller.update({locked: true});
  await assert.rejects(call(operations.adminAddCoins, {amount: 5}), {code: "permission-denied"});
  assert.equal((await member.get()).get("coins"), 17);
});

test("Frame purchase deducts the configured price and persists ownership once", async () => {
  const member = db.doc("users/shopper");
  const frame = db.doc("frames/grid");
  await member.set({role: "MEMBER", coins: 20, unlockedFrameIds: []});
  await frame.set({priceInCoins: 10, vip: false, targetLayout: "layout_2x2"});
  const request = {auth: {uid: member.id}, data: {itemId: frame.id}};
  const {purchaseFrame} = loadFunction("./coin");
  await purchaseFrame.run(request);
  await assert.rejects(purchaseFrame.run(request), {code: "already-exists"});
  const saved = await member.get();
  assert.equal(saved.get("coins"), 10);
  assert.deepEqual(saved.get("unlockedFrameIds"), [frame.id]);
});

test("Guest expiry rejects download and cleanup removes file and metadata on repeat runs", async () => {
  const crypto = require("node:crypto");
  const id = crypto.randomUUID();
  const token = crypto.randomBytes(32).toString("hex");
  const file = bucket.file("guest-temp/" + id + ".jpg");
  const doc = db.doc("guest_temp_photos/" + id);
  await file.save(Buffer.from([255,216,255]), {resumable: false});
  await doc.set({storagePath: file.name, status: "ACTIVE", expiresAt: Date.now() + 60000,
    tokenHash: crypto.createHash("sha256").update(token).digest("hex")});
  async function rejected(candidate) {
    const res = {status(code) { this.code = code; return this; }, type() {return this;}, send() {}};
    await guest.getGuestPhoto({method: "GET", query: {photoId: id, token: candidate}}, res);
    assert.equal(res.code, 404);
  }
  await rejected("0".repeat(64));
  await doc.update({expiresAt: Date.now() - 1});
  await rejected(token);
  await guest.cleanupGuestPhotos.run({});
  assert.equal((await file.exists())[0], false);
  assert.equal((await doc.get()).exists, false);
  await guest.cleanupGuestPhotos.run({});
});

async function publishFeatured(uid) {
  const member = {auth: {uid}};
  const operator = {auth: {uid: "featured-admin"}};
  const featured = loadFunction("./featured");
  await db.doc("users/featured-admin").set({role: "ADMIN", locked: false});
  await db.doc("users/" + uid).set({role: "MEMBER", name: "Featured member", locked: false});
  const photoId = uid + "-source";
  const path = `photos/${uid}/${photoId}.jpg`;
  const source = bucket.file(path);
  const photo = db.doc("photos/" + photoId);
  await source.save(Buffer.from([255, 216, 255, 217]),
      {resumable: false, metadata: {contentType: "image/jpeg"}});
  await photo.set({ownerId: uid, storagePath: path});
  const invitation = db.doc("featured_invitations/" + uid);
  const post = db.doc("featured_photos/" + uid);
  const invite = () => featured.adminInviteFeatured.run({...operator, data: {targetUid: uid}});
  await invite();
  await featured.respondFeaturedInvite.run({...member, data: {accepted: true}});
  await featured.publishFeaturedPhoto.run({...member, data: {photoId}});
  assert.equal((await invitation.get()).get("status"), "PUBLISHED");
  const copy = bucket.file((await post.get()).get("storagePath"));
  return {featured, member, operator, source, photo, invitation, post, copy, invite};
}

test("Only an unlocked admin can remove featured status, and a fresh invitation is required", async () => {
  const setup = await publishFeatured("admin-removal");
  const {featured, member, operator, source, photo, invitation, post, copy, invite} = setup;
  const input = {data: {targetUid: member.auth.uid}};
  const remove = (caller) => featured.adminRemoveFeatured.run({...caller, ...input});
  await assert.rejects(remove({}), {code: "unauthenticated"});
  await assert.rejects(remove(member), {code: "permission-denied"});
  await db.doc("users/featured-admin").update({locked: true});
  await assert.rejects(remove(operator), {code: "permission-denied"});
  assert.equal((await post.get()).exists, true);
  await db.doc("users/featured-admin").update({locked: false});
  await remove(operator);
  await remove(operator);
  assert.equal((await post.get()).exists, false);
  assert.equal((await invitation.get()).exists, false);
  assert.equal((await copy.exists())[0], false);
  assert.equal((await photo.get()).exists, true);
  assert.equal((await source.exists())[0], true);
  await assert.rejects(featured.publishFeaturedPhoto.run({...member, data: {photoId: photo.id}}),
      {code: "failed-precondition"});
  await invite();
  assert.equal((await invitation.get()).get("status"), "PENDING");
  await remove(operator);
  assert.equal((await invitation.get()).exists, false);
});

test("Featured cleanup preserves active posts and removes only the expired copies after 24 hours", async () => {
  const active = await publishFeatured("featured-active");
  const expired = await publishFeatured("featured-expired");
  const day = 24 * 60 * 60 * 1000;
  await active.post.update({publishedAt: new Date(Date.now() - day + 60_000)});
  await expired.post.update({publishedAt: new Date(Date.now() - day)});

  await expired.featured.cleanupExpiredFeaturedPhotos.run({});
  await expired.featured.cleanupExpiredFeaturedPhotos.run({});
  assert.equal((await active.post.get()).exists, true);
  assert.equal((await active.copy.exists())[0], true);
  assert.equal((await expired.post.get()).exists, false);
  assert.equal((await expired.invitation.get()).exists, false);
  assert.equal((await expired.copy.exists())[0], false);
  assert.equal((await expired.photo.get()).exists, true);
  assert.equal((await expired.source.exists())[0], true);
  await expired.invite();
  assert.equal((await expired.invitation.get()).get("status"), "PENDING");

  await active.post.update({publishedAt: new Date(Date.now() - day)});
  await active.invite();
  assert.equal((await active.copy.exists())[0], false);
  await active.featured.cleanupExpiredFeaturedPhotos.run({});
  assert.equal((await active.invitation.get()).get("status"), "PENDING");
});

test("Featured engagement is idempotent, expires with the publication and is cleaned on removal", async () => {
  const {featured, member, post, photo, invite} = await publishFeatured("engagement-owner");
  const viewerUid = "engagement-viewer";
  await db.doc("users/" + viewerUid).set({role: "MEMBER", name: "Viewer", locked: false});
  const viewer = {auth: {uid: viewerUid}};
  const published = await post.get();
  const publication = published.get("imageName");
  const input = {targetUid: member.auth.uid, publication};
  const setLike = (liked) => featured.setFeaturedLike.run({...viewer, data: {...input, liked}});
  const commentId = require("node:crypto").randomUUID();
  const comment = () => featured.addFeaturedComment.run({...viewer,
    data: {...input, commentId, text: "  Đẹp quá!  "}});
  await setLike(true);
  await setLike(true);
  assert.equal((await post.get()).get("likeCount"), 1);
  await setLike(false);
  await setLike(false);
  assert.equal((await post.get()).get("likeCount"), 0);
  await setLike(true);
  await featured.setFeaturedLike.run({...viewer, data: {...input, reaction: "WOW"}});
  await featured.setFeaturedLike.run({...viewer, data: {...input, reaction: "WOW"}});
  assert.equal((await post.get()).get("likeCount"), 1);
  assert.equal((await post.get()).get("reactionCounts.WOW"), 1);
  assert.equal((await post.get()).get("reactionCounts.LOVE"), 0);
  await featured.setFeaturedLike.run({...member, data: {...input, reaction: "LOVE"}});
  const reactions = await featured.getFeaturedReactions.run({...member, data: {...input, page: 0}});
  assert.equal(reactions.reactions.length, 2);
  assert.ok(reactions.reactions.some(r => r.displayName === "Viewer" && r.reaction === "WOW"));
  assert.ok(reactions.reactions.some(r => r.displayName === "Featured member" && r.reaction === "LOVE"));
  await featured.setFeaturedLike.run({...member, data: {...input, reaction: null}});
  assert.equal((await post.get()).get("likeCount"), 1);
  await comment();
  await comment();
  assert.equal((await post.get()).get("commentCount"), 1);
  const interaction = post.collection("publications").doc(publication);
  const comments = await interaction.collection("comments").get();
  assert.equal(comments.size, 1);
  assert.equal(comments.docs[0].get("displayName"), "Viewer");
  assert.equal(comments.docs[0].get("text"), "Đẹp quá!");

  await db.doc("users/" + viewerUid).update({locked: true});
  await assert.rejects(setLike(false), {code: "permission-denied"});
  await db.doc("users/" + viewerUid).update({locked: false});
  await post.update({publishedAt: new Date(Date.now() - 24 * 60 * 60 * 1000)});
  await assert.rejects(comment(), {code: "failed-precondition"});
  await assert.rejects(setLike(false), {code: "failed-precondition"});
  const expired = await post.get();
  await featured.cleanupExpiredFeaturedPhotos.run({});
  await invite();
  await featured.respondFeaturedInvite.run({...member, data: {accepted: true}});
  await featured.publishFeaturedPhoto.run({...member, data: {photoId: photo.id}});
  const repost = await post.get();
  assert.equal(repost.get("likeCount"), 0);
  assert.equal(repost.get("commentCount"), 0);
  await featured.cleanupFeaturedInteractions.run({params: {uid: member.auth.uid}, data: expired});
  assert.equal((await interaction.collection("likes").get()).size, 0);
  assert.equal((await interaction.collection("comments").get()).size, 0);
  assert.equal((await post.get()).get("imageName"), repost.get("imageName"));
});
