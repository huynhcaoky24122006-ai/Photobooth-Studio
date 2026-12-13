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
