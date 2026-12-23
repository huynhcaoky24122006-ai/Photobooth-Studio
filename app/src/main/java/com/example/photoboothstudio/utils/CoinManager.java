package com.example.photoboothstudio.utils;

import androidx.annotation.NonNull;

import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.models.User;
import com.google.firebase.firestore.ListenerRegistration;

public class CoinManager {
    private static volatile CoinManager instance;
    private final FirestoreHelper firestoreHelper;

    private CoinManager() {
        firestoreHelper = FirestoreHelper.getInstance();
    }

    public static CoinManager getInstance() {
        if (instance == null) {
            synchronized (CoinManager.class) {
                if (instance == null) instance = new CoinManager();
            }
        }
        return instance;
    }

    public void getUser(@NonNull String uid,
                        @NonNull FirestoreHelper.FirestoreCallback<User> callback) {
        firestoreHelper.getUser(uid, callback);
    }

    public ListenerRegistration observeUser(@NonNull String uid,
                                            @NonNull FirestoreHelper.FirestoreCallback<User> callback) {
        return firestoreHelper.listenUser(uid, callback);
    }

    public void buyFrame(@NonNull String uid, @NonNull String frameId,
                         @NonNull FirestoreHelper.FirestoreCallback<Integer> callback) {
        firestoreHelper.purchaseFrame(uid, frameId, callback);
    }

    public void buySticker(@NonNull String uid, @NonNull String stickerId,
                           @NonNull FirestoreHelper.FirestoreCallback<Integer> callback) {
        firestoreHelper.purchaseSticker(uid, stickerId, callback);
    }

    public void claimDailyReward(@NonNull String uid,
                                 @NonNull FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult> callback) {
        firestoreHelper.claimDailyReward(uid, callback);
    }

    public void claimToday(@NonNull String uid,
                           @NonNull FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult> callback) {
        claimDailyReward(uid, callback);
    }

    public void hasClaimedToday(@NonNull String uid,
                                @NonNull FirestoreHelper.FirestoreCallback<Boolean> callback) {
        firestoreHelper.hasClaimedToday(uid, callback);
    }

    public void getDailyMissions(@NonNull String uid,
                                 @NonNull FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyMissionsResult> callback) {
        firestoreHelper.getDailyMissions(uid, callback);
    }

    public void claimMissionReward(@NonNull String uid,
                                   @NonNull String missionId,
                                   @NonNull FirestoreHelper.FirestoreCallback<FirestoreHelper.MissionClaimResult> callback) {
        firestoreHelper.claimMissionReward(uid, missionId, callback);
    }
}