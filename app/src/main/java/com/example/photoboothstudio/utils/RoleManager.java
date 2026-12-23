package com.example.photoboothstudio.utils;

import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.annotation.NonNull;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

public final class RoleManager {
    private RoleManager() {}

    public static boolean requireMember(AppCompatActivity activity) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null || !uid.equals(SharedPrefManager.getInstance(activity).getUserId())) {
            activity.finish();
            return false;
        }
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            ListenerRegistration profileListener;
            final FirebaseAuth.AuthStateListener sessionListener = auth -> {
                if (!uid.equals(auth.getUid())) activity.finish();
            };
            @Override public void onStart(@NonNull LifecycleOwner owner) {
                View view = activity.findViewById(android.R.id.content);
                view.setVisibility(View.INVISIBLE);
                FirebaseAuth.getInstance().addAuthStateListener(sessionListener);
                profileListener = FirebaseFirestore.getInstance().collection("users").document(uid)
                        .addSnapshotListener((profile, error) -> {
                            if (profile != null && !profile.exists() && profile.getMetadata().isFromCache()) return;
                            if (profile == null || !"MEMBER".equals(profile.getString("role"))
                                    || Boolean.TRUE.equals(profile.getBoolean("locked"))
                                    || !uid.equals(FirebaseAuth.getInstance().getUid())) {
                                activity.finish();
                            } else view.setVisibility(View.VISIBLE);
                        });
            }
            @Override public void onStop(@NonNull LifecycleOwner owner) {
                if (profileListener != null) profileListener.remove();
                FirebaseAuth.getInstance().removeAuthStateListener(sessionListener);
            }
        });
        return true;
    }

    public interface AdminAccess {
        void update(boolean allowed);
    }

    public static void requireAdminPreview(AppCompatActivity activity, AdminAccess access) {
        String uid = FirebaseAuth.getInstance().getUid();
        View content = activity.findViewById(android.R.id.content);
        content.setVisibility(View.INVISIBLE);
        if (uid == null) {
            activity.finish();
            return;
        }
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            ListenerRegistration registration;
            final FirebaseAuth.AuthStateListener sessionListener = auth -> {
                if (!uid.equals(auth.getUid())) activity.finish();
            };

            @Override public void onStart(@NonNull LifecycleOwner owner) {
                FirebaseAuth.getInstance().addAuthStateListener(sessionListener);
                registration = FirebaseFirestore.getInstance().collection("users").document(uid)
                        .addSnapshotListener(MetadataChanges.INCLUDE, (profile, error) -> {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            if (profile != null && (profile.getMetadata().isFromCache()
                                    || profile.getMetadata().hasPendingWrites())) {
                                content.setVisibility(View.INVISIBLE);
                                access.update(false);
                                return;
                            }
                            boolean allowed = error == null && profile != null && profile.exists()
                                    && uid.equals(FirebaseAuth.getInstance().getUid())
                                    && "ADMIN".equals(profile.getString("role"))
                                    && !Boolean.TRUE.equals(profile.getBoolean("locked"));
                            content.setVisibility(allowed ? View.VISIBLE : View.INVISIBLE);
                            access.update(allowed);
                            if (!allowed) activity.finish();
                        });
            }

            @Override public void onStop(@NonNull LifecycleOwner owner) {
                if (registration != null) registration.remove();
                FirebaseAuth.getInstance().removeAuthStateListener(sessionListener);
                access.update(false);
                content.setVisibility(View.INVISIBLE);
            }
        });
    }

    public static ListenerRegistration observeAdmin(String uid, AdminAccess access) {
        return FirebaseFirestore.getInstance().collection("users").document(uid)
                .addSnapshotListener(MetadataChanges.INCLUDE, (profile, error) -> {
                    boolean allowed = error == null && profile != null && profile.exists()
                            && !profile.getMetadata().isFromCache()
                            && !profile.getMetadata().hasPendingWrites()
                            && uid.equals(FirebaseAuth.getInstance().getUid())
                            && "ADMIN".equals(profile.getString("role"))
                            && !Boolean.TRUE.equals(profile.getBoolean("locked"));
                    access.update(allowed);
                });
    }
}
