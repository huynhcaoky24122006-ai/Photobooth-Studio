package com.example.photoboothstudio.data.remote;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.Collections;
import java.util.Map;

public final class FeaturedService {
    private FeaturedService() {}

    public static DocumentReference invitation(String uid) {
        return FirebaseFirestore.getInstance().collection("featured_invitations").document(uid);
    }

    public static Query recentPhotos() {
        CollectionReference photos = FirebaseFirestore.getInstance().collection("featured_photos");
        return photos.orderBy("publishedAt", Query.Direction.DESCENDING);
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
