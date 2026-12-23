const {randomUUID} = require("node:crypto");
const {getFirestore, FieldValue, Timestamp} = require("firebase-admin/firestore");
const {getStorage} = require("firebase-admin/storage");
const {onCall, HttpsError} = require("firebase-functions/v2/https");
const {onDocumentDeleted} = require("firebase-functions/v2/firestore");
const {onSchedule} = require("firebase-functions/v2/scheduler");

const region = "us-central1";
const db = getFirestore();
const invitations = db.collection("featured_invitations");
const posts = db.collection("featured_photos");
const maxPhotoBytes = 15 * 1024 * 1024;
const featuredDurationMs = 24 * 60 * 60 * 1000;
const reactionTypes = ["LIKE", "LOVE", "CARE", "HAHA", "WOW", "SAD", "ANGRY"];

function reactionOf(snapshot) {
  return snapshot.exists ? snapshot.get("reaction") || "LOVE" : null;
}

function isExpired(post, cutoff) {
  const publishedAt = post.get("publishedAt");
  return publishedAt instanceof Timestamp && publishedAt.toMillis() <= cutoff.toMillis();
}

function caller(request) {
  if (!request.auth) throw new HttpsError("unauthenticated", "Vui lòng đăng nhập.");
  return request.auth.uid;
}

function documentId(value) {
  if (typeof value !== "string" || !value || value.length > 150 ||
      value.includes("/") || value === "." || value === "..") {
    throw new HttpsError("invalid-argument", "Mã thành viên hoặc ảnh không hợp lệ.");
  }
  return value;
}

function requireRole(profile, role) {
  if (profile.get("role") !== role || profile.get("locked") === true) {
    throw new HttpsError("permission-denied", "Tài khoản không được phép thực hiện thao tác này.");
  }
}

function requireState(invitation, state) {
  if (invitation.get("status") !== state) {
    throw new HttpsError("failed-precondition", "Lời mời đã thay đổi. Vui lòng tải lại.");
  }
}

function interactionTarget(request) {
  const uid = documentId(request.data?.targetUid);
  const publication = documentId(request.data?.publication);
  const post = posts.doc(uid);
  return {post, publication, interactions: post.collection("publications").doc(publication)};
}

function requireActivePublication(post, publication) {
  if (!post.exists || post.get("imageName") !== publication ||
      !(post.get("publishedAt") instanceof Timestamp) ||
      isExpired(post, Timestamp.fromMillis(Date.now() - featuredDurationMs))) {
    throw new HttpsError("failed-precondition", "Ảnh nổi bật đã hết hạn hoặc đã được gỡ.");
  }
}

exports.setFeaturedLike = onCall({region}, async (request) => {
  const uid = caller(request);
  const {post, publication, interactions} = interactionTarget(request);
  const requested = request.data?.reaction;
  const next = requested === undefined && typeof request.data?.liked === "boolean"
    ? request.data.liked ? "LOVE" : null : requested;
  if (next !== null && !reactionTypes.includes(next)) {
    throw new HttpsError("invalid-argument", "Cảm xúc không hợp lệ.");
  }
  const like = interactions.collection("likes").doc(uid);
  await db.runTransaction(async (tx) => {
    const [profile, published, existing] = await tx.getAll(db.doc("users/" + uid), post, like);
    requireRole(profile, "MEMBER");
    requireActivePublication(published, publication);
    const previous = reactionOf(existing);
    if (previous === next) return;
    const counts = published.get("reactionCounts") || {LOVE: published.get("likeCount") || 0};
    if (previous) counts[previous] = Math.max(0, (counts[previous] || 0) - 1);
    if (next) {
      counts[next] = (counts[next] || 0) + 1;
      tx.set(like, {
        reaction: next,
        displayName: profile.get("name") || "Thành viên",
        createdAt: FieldValue.serverTimestamp(),
      });
    }
    else tx.delete(like);
    tx.update(post, {
      reactionCounts: counts,
      likeCount: Object.values(counts).reduce((total, count) => total + count, 0),
    });
  });
  return {success: true};
});

exports.getFeaturedReactions = onCall({region}, async (request) => {
  const uid = caller(request);
  const {post, publication, interactions} = interactionTarget(request);
  const page = request.data?.page ?? 0;
  if (!Number.isSafeInteger(page) || page < 0 || page > 1000) {
    throw new HttpsError("invalid-argument", "Trang tương tác không hợp lệ.");
  }
  return db.runTransaction(async (tx) => {
    const [profile, published] = await tx.getAll(db.doc("users/" + uid), post);
    requireRole(profile, "MEMBER");
    requireActivePublication(published, publication);
    const likes = await tx.get(interactions.collection("likes")
        .orderBy("createdAt", "desc").offset(page * 50).limit(51));
    const reactions = await Promise.all(likes.docs.slice(0, 50).map(async (like) => {
      let displayName = like.get("displayName");
      if (!displayName) displayName = (await tx.get(db.doc("users/" + like.id))).get("name");
      return {displayName: displayName || "Thành viên", reaction: reactionOf(like)};
    }));
    return {reactions, hasMore: likes.size > 50};
  });
});

exports.addFeaturedComment = onCall({region}, async (request) => {
  const uid = caller(request);
  const {post, publication, interactions} = interactionTarget(request);
  const commentId = documentId(request.data?.commentId);
  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(commentId)) {
    throw new HttpsError("invalid-argument", "Mã bình luận không hợp lệ.");
  }
  const raw = request.data?.text;
  const text = typeof raw === "string" ? raw.trim() : "";
  if (!text || text.length > 300) {
    throw new HttpsError("invalid-argument", "Bình luận cần từ 1 đến 300 ký tự.");
  }
  const comment = interactions.collection("comments").doc(uid + "_" + commentId);
  await db.runTransaction(async (tx) => {
    const [profile, published, existing] = await tx.getAll(db.doc("users/" + uid), post, comment);
    requireRole(profile, "MEMBER");
    requireActivePublication(published, publication);
    if (existing.exists) return;
    tx.set(comment, {
      displayName: profile.get("name") || "Thành viên",
      text,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.update(post, {commentCount: FieldValue.increment(1)});
  });
  return {success: true};
});

exports.adminInviteFeatured = onCall({region}, async (request) => {
  const adminUid = caller(request);
  const uid = documentId(request.data?.targetUid);
  const path = await db.runTransaction(async (tx) => {
    const [admin, member, invitation, post] = await tx.getAll(
        db.doc("users/" + adminUid), db.doc("users/" + uid), invitations.doc(uid), posts.doc(uid));
    requireRole(admin, "ADMIN");
    requireRole(member, "MEMBER");
    const expired = isExpired(post, Timestamp.fromMillis(Date.now() - featuredDurationMs));
    if (invitation.exists && invitation.get("status") !== "DECLINED" && !expired) {
      throw new HttpsError("already-exists", "Thành viên đã có lời mời hoặc đang nổi bật.");
    }
    if (expired) tx.delete(post.ref);
    tx.set(invitation.ref, {status: "PENDING", invitedAt: FieldValue.serverTimestamp()});
    return expired ? post.get("storagePath") : null;
  });
  await deletePublishedCopy(path);
  return {success: true};
});

exports.respondFeaturedInvite = onCall({region}, async (request) => {
  const uid = caller(request);
  const accepted = request.data?.accepted;
  if (typeof accepted !== "boolean") {
    throw new HttpsError("invalid-argument", "Hãy chọn Đồng ý hoặc Từ chối.");
  }
  await db.runTransaction(async (tx) => {
    const [profile, invitation] = await tx.getAll(db.doc("users/" + uid), invitations.doc(uid));
    requireRole(profile, "MEMBER");
    requireState(invitation, "PENDING");
    tx.update(invitation.ref, {
      status: accepted ? "ACCEPTED" : "DECLINED",
      respondedAt: FieldValue.serverTimestamp(),
    });
  });
  return {success: true};
});

exports.publishFeaturedPhoto = onCall({region, memory: "256MiB"}, async (request) => {
  const uid = caller(request);
  const photoId = documentId(request.data?.photoId);
  const profileRef = db.doc("users/" + uid);
  const inviteRef = invitations.doc(uid);
  const photoRef = db.doc("photos/" + photoId);
  const postRef = posts.doc(uid);
  const [profile, invitation, photo] = await db.getAll(profileRef, inviteRef, photoRef);
  requireRole(profile, "MEMBER");
  requireState(invitation, "ACCEPTED");

  const sourcePath = `photos/${uid}/${photoId}.jpg`;
  function requireOwnedPhoto(snapshot) {
    if (snapshot.get("ownerId") !== uid ||
        (snapshot.get("storagePath") && snapshot.get("storagePath") !== sourcePath)) {
      throw new HttpsError("permission-denied", "Hãy chọn ảnh từ Kho ảnh của bạn.");
    }
  }
  requireOwnedPhoto(photo);

  const bucket = getStorage().bucket();
  const source = bucket.file(sourcePath);
  const [exists] = await source.exists();
  if (!exists) throw new HttpsError("not-found", "Ảnh này không còn trong Kho ảnh.");
  const [metadata] = await source.getMetadata();
  if (metadata.contentType !== "image/jpeg" || Number(metadata.size) >= maxPhotoBytes) {
    throw new HttpsError("failed-precondition", "Ảnh đã chọn không phải JPEG hợp lệ.");
  }
  const [bytes] = await bucket.file(sourcePath, {generation: metadata.generation}).download();
  const imageName = randomUUID() + ".jpg";
  const storagePath = `featured/${uid}/${imageName}`;
  const file = bucket.file(storagePath);
  await file.save(bytes, {
    resumable: false,
    metadata: {contentType: "image/jpeg", cacheControl: "private, no-store"},
  });

  try {
    await db.runTransaction(async (tx) => {
      const [latestProfile, latestInvite, latestPhoto] = await tx.getAll(profileRef, inviteRef, photoRef);
      requireRole(latestProfile, "MEMBER");
      requireState(latestInvite, "ACCEPTED");
      if (!invitation.updateTime.isEqual(latestInvite.updateTime)) {
        throw new HttpsError("failed-precondition", "Lời mời đã thay đổi. Vui lòng tải lại.");
      }
      requireOwnedPhoto(latestPhoto);
      tx.set(postRef, {
        displayName: latestProfile.get("name") || "Thành viên",
        photoId, imageName, storagePath, publishedAt: FieldValue.serverTimestamp(),
        likeCount: 0, commentCount: 0, reactionCounts: {},
      });
      tx.update(inviteRef, {status: "PUBLISHED"});
    });
  } catch (error) {
    try {
      if ((await postRef.get()).get("storagePath") !== storagePath) {
        await file.delete({ignoreNotFound: true});
      }
    } catch (cleanupError) {
      console.warn("Unable to clean up unpublished featured image", cleanupError);
    }
    throw error;
  }
  return {success: true};
});

async function deletePublishedCopy(path) {
  if (!path) return;
  await getStorage().bucket().file(path).delete({ignoreNotFound: true}).catch((error) => {
    console.warn("Unable to clean up withdrawn featured image", error);
  });
}

async function removePost(uid, {photoId, cutoff} = {}) {
  const path = await db.runTransaction(async (tx) => {
    const [post, invitation] = await tx.getAll(posts.doc(uid), invitations.doc(uid));
    if (!post.exists || (photoId && post.get("photoId") !== photoId)) return null;
    if (cutoff && !isExpired(post, cutoff)) return null;
    tx.delete(post.ref);
    if (invitation.get("status") === "PUBLISHED") {
      if (isExpired(post, Timestamp.fromMillis(Date.now() - featuredDurationMs))) {
        tx.delete(invitation.ref);
      } else {
        tx.update(invitation.ref, {status: "ACCEPTED"});
      }
    }
    return post.get("storagePath");
  });
  await deletePublishedCopy(path);
}

exports.withdrawFeaturedPhoto = onCall({region}, async (request) => {
  await removePost(caller(request));
  return {success: true};
});

exports.adminRemoveFeatured = onCall({region, invoker: "public"}, async (request) => {
  const adminUid = caller(request);
  const uid = documentId(request.data?.targetUid);
  const path = await db.runTransaction(async (tx) => {
    const [admin, invitation, post] = await tx.getAll(
        db.doc("users/" + adminUid), invitations.doc(uid), posts.doc(uid));
    requireRole(admin, "ADMIN");
    if (invitation.exists) tx.delete(invitation.ref);
    if (post.exists) tx.delete(post.ref);
    return post.get("storagePath");
  });
  await deletePublishedCopy(path);
  return {success: true};
});

exports.removeFeaturedWhenPhotoDeleted = onDocumentDeleted({region, document: "photos/{photoId}"}, async (event) => {
  const uid = event.data?.get("ownerId");
  if (uid) await removePost(uid, {photoId: event.params.photoId});
});

// Publication IDs are unique, so deleting old interactions cannot remove a repost's data.
exports.cleanupFeaturedInteractions = onDocumentDeleted({
  region, document: "featured_photos/{uid}", retry: true,
}, async (event) => {
  const imageName = event.data?.get("imageName");
  if (typeof imageName !== "string" || !imageName) return;
  const interactions = posts.doc(event.params.uid).collection("publications").doc(imageName);
  await db.recursiveDelete(interactions);
});

exports.cleanupExpiredFeaturedPhotos = onSchedule({region, schedule: "* * * * *"}, async () => {
  const cutoff = Timestamp.fromMillis(Date.now() - featuredDurationMs);
  const expired = await posts.where("publishedAt", "<=", cutoff).limit(100).get();
  await Promise.all(expired.docs.map((post) => removePost(post.id, {cutoff})));
});
