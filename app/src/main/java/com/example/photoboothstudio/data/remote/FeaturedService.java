package com.example.photoboothstudio.data.remote;

import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FeaturedService {
    private static final long FEATURED_DURATION_MS = TimeUnit.HOURS.toMillis(24);

    private FeaturedService() {}

    public static DocumentReference invitation(String uid) {
        return FirebaseFirestore.getInstance().collection("featured_invitations").document(uid);
    }

    public interface PhotoListener {
        void onPhotos(List<DocumentSnapshot> photos);
    }

    public static ListenerRegistration listenToActivePhotos(boolean coverOnly, PhotoListener listener) {
        CollectionReference photos = FirebaseFirestore.getInstance().collection("featured_photos");
        Query query = photos.orderBy("publishedAt", Query.Direction.DESCENDING);
        if (coverOnly) query = query.limit(1);
        Handler handler = new Handler(Looper.getMainLooper());
        ListenerRegistration subscription = query.addSnapshotListener((snapshot, error) -> {
            handler.removeCallbacksAndMessages(null);
            if (error != null || snapshot == null) listener.onPhotos(null);
            else renderActivePhotos(snapshot.getDocuments(), listener, handler);
        });
        return () -> {
            subscription.remove();
            handler.removeCallbacksAndMessages(null);
        };
    }

    private static void renderActivePhotos(List<DocumentSnapshot> photos, PhotoListener listener,
                                           Handler handler) {
        long now = System.currentTimeMillis();
        long nextExpiry = Long.MAX_VALUE;
        List<DocumentSnapshot> active = new ArrayList<>();
        for (DocumentSnapshot photo : photos) {
            Timestamp publishedAt = photo.getTimestamp("publishedAt");
            if (publishedAt == null) continue;
            long expiresAt = publishedAt.toDate().getTime() + FEATURED_DURATION_MS;
            if (expiresAt <= now) continue;
            active.add(photo);
            nextExpiry = Math.min(nextExpiry, expiresAt);
        }
        listener.onPhotos(active);
        if (nextExpiry != Long.MAX_VALUE) {
            handler.postDelayed(() -> renderActivePhotos(active, listener, handler), nextExpiry - now);
        }
    }

    public static Task<Boolean> hasInvitation(String uid) {
        return invitation(uid).get(Source.SERVER).onSuccessTask(snapshot -> {
            String status = snapshot.getString("status");
            return Tasks.forResult(
                    "PENDING".equals(status) || "ACCEPTED".equals(status) || "PUBLISHED".equals(status));
        });
    }

    public static void invite(String uid, FirestoreHelper.FirestoreCallback<Void> callback) {
        call("adminInviteFeatured", Collections.singletonMap("targetUid", uid))
                .addOnSuccessListener(result -> callback.onSuccess(null))
                .addOnFailureListener(error -> callback.onError(message(error)));
    }

    public static void removeByAdmin(String uid, FirestoreHelper.FirestoreCallback<Void> callback) {
        call("adminRemoveFeatured", Collections.singletonMap("targetUid", uid))
                .addOnSuccessListener(result -> callback.onSuccess(null))
                .addOnFailureListener(error -> callback.onError(message(error)));
    }

    public static Task<Void> respond(boolean accepted) {
        return call("respondFeaturedInvite", Collections.singletonMap("accepted", accepted));
    }

    public static Task<Void> publish(String photoId) {
        return call("publishFeaturedPhoto", Collections.singletonMap("photoId", photoId));
    }

    public static Task<Void> withdraw() {
        return call("withdrawFeaturedPhoto", Collections.emptyMap());
    }

    private static DocumentReference interactions(DocumentSnapshot post) {
        return post.getReference().collection("publications").document(post.getString("imageName"));
    }

    public static Task<String> ownReaction(DocumentSnapshot post, String uid) {
        return interactions(post).collection("likes").document(uid).get(Source.SERVER)
                .onSuccessTask(snapshot -> {
                    String reaction = snapshot.getString("reaction");
                    return Tasks.forResult(snapshot.exists() ? (reaction == null ? "LOVE" : reaction) : null);
                });
    }

    private static Map<String, Object> interactionInput(DocumentSnapshot post) {
        Map<String, Object> input = new HashMap<>();
        input.put("targetUid", post.getId());
        input.put("publication", post.getString("imageName"));
        return input;
    }

    public static Task<Void> setReaction(DocumentSnapshot post, String reaction) {
        Map<String, Object> input = interactionInput(post);
        input.put("reaction", reaction);
        return call("setFeaturedLike", input);
    }

    public static Task<Map<String, Object>> reactions(DocumentSnapshot post, int page) {
        Map<String, Object> input = interactionInput(post);
        input.put("page", page);
        return FirebaseFunctions.getInstance("us-central1").getHttpsCallable("getFeaturedReactions")
                .call(input).onSuccessTask(result -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> payload = (Map<String, Object>) result.getData();
                    return Tasks.forResult(payload);
                });
    }

    public static Query comments(DocumentSnapshot post) {
        return interactions(post).collection("comments")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(50);
    }

    public static Task<Void> addComment(DocumentSnapshot post, String commentId, String text) {
        Map<String, Object> input = interactionInput(post);
        input.put("commentId", commentId);
        input.put("text", text);
        return call("addFeaturedComment", input);
    }

    public static String message(Exception error) {
        android.util.Log.w("FeaturedService", "Featured operation failed", error);
        if (error instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException failure = (FirebaseFunctionsException) error;
            if (failure.getCode() != FirebaseFunctionsException.Code.INTERNAL
                    && failure.getMessage() != null) {
                return failure.getMessage();
            }
        }
        return "Không thể hoàn tất. Vui lòng thử lại.";
    }

    private static Task<Void> call(String function, Map<String, ?> input) {
        return FirebaseFunctions.getInstance("us-central1").getHttpsCallable(function).call(input)
                .onSuccessTask(result -> Tasks.forResult(null));
    }
}
