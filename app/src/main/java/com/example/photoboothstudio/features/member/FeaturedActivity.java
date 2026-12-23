package com.example.photoboothstudio.features.member;

import com.example.photoboothstudio.utils.SystemBars;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FeaturedService;
import com.example.photoboothstudio.data.remote.FirebaseStorageHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.utils.RoleManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

public class FeaturedActivity extends AppCompatActivity {
    public static final String EXTRA_PICK_PHOTO = "pick_featured_photo";

    private TextView status;
    private ListenerRegistration publicationListener;
    private boolean busy;
    private FeaturedInteractionSheet interactionSheet;
    private final Set<String> pendingLikes = new HashSet<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!RoleManager.requireMember(this)) return;
        SystemBars.enableLight(this);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(true);
        setContentView(R.layout.activity_featured);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.featuredRoot), (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        findViewById(R.id.featuredBack).setOnClickListener(view -> finish());
        interactionSheet = new FeaturedInteractionSheet(this);
        status = findViewById(R.id.featuredStatus);
        TextView title = findViewById(R.id.featuredTitle);
        RecyclerView list = findViewById(R.id.featuredList);
        if (getIntent().getBooleanExtra(EXTRA_PICK_PHOTO, false)) {
            title.setText("Chọn ảnh nổi bật");
            showPicker(list);
        } else {
            title.setText("Người nổi bật");
            showFeatured(list);
        }
    }

    private void showPicker(RecyclerView list) {
        GalleryAdapter gallery = new GalleryAdapter(this::confirmPublish);
        list.setLayoutManager(new GridLayoutManager(this, 2));
        list.setAdapter(gallery);
        status.setText("Đang tải Kho ảnh…");
        PhotoRepository.getInstance(this).syncPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override public void onSuccess(List<Photo> photos) {
                if (isDestroyed() || isFinishing()) return;
                gallery.setPhotos(photos);
                status.setText(photos.isEmpty() ? "Kho ảnh của bạn đang trống. Hãy lưu ảnh trước."
                        : "Chọn một ảnh trong Kho ảnh để chia sẻ với các thành viên.");
            }

            @Override public void onError(@NonNull String message) {
                status.setText(message);
            }
        });
    }

    private void confirmPublish(Photo photo) {
        if (busy) return;
        new AlertDialog.Builder(this).setTitle("Đăng ảnh nổi bật?")
                .setMessage("Ảnh và tên của bạn sẽ hiển thị trong mục Người nổi bật trong 24 giờ kể từ khi đăng.")
                .setNegativeButton("Quay lại", null)
                .setPositiveButton("Đăng ảnh", (dialog, which) -> {
                    busy = true;
                    FeaturedService.publish(photo.getId()).addOnCompleteListener(result -> {
                        busy = false;
                        if (isDestroyed() || isFinishing()) return;
                        if (result.isSuccessful()) {
                            Toast.makeText(this, "Đã đăng ảnh nổi bật.", Toast.LENGTH_SHORT).show();
                            setResult(RESULT_OK);
                            finish();
                        } else showFailure(result.getException());
                    });
                }).show();
    }

    @Override protected void onStart() {
        super.onStart();
        if (status == null || getIntent().getBooleanExtra(EXTRA_PICK_PHOTO, false)) return;
        RecyclerView list = findViewById(R.id.featuredList);
        FeaturedPhotoAdapter adapter = (FeaturedPhotoAdapter) list.getAdapter();
        publicationListener = FeaturedService.listenToActivePhotos(false, photos -> {
            if (photos == null) {
                if (interactionSheet != null) interactionSheet.close();
                adapter.update(Collections.emptyList());
                status.setText("Không thể tải ảnh nổi bật.");
                status.setVisibility(View.VISIBLE);
                return;
            }
            adapter.update(photos);
            String publication = interactionSheet.publication();
            if (publication != null && photos.stream().noneMatch(
                    post -> publication.equals(post.getString("imageName")))) {
                if (interactionSheet != null) interactionSheet.close();
            }
            status.setText(photos.isEmpty() ? "Chưa có ảnh nổi bật." : "");
            status.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override protected void onStop() {
        if (interactionSheet != null) interactionSheet.close();
        if (publicationListener != null) {
            publicationListener.remove();
            publicationListener = null;
        }
        super.onStop();
    }

    private void showFeatured(RecyclerView list) {
        status.setText("Đang tải ảnh nổi bật…");
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new FeaturedPhotoAdapter());
    }

    private void showFailure(Exception error) {
        Toast.makeText(this, FeaturedService.message(error), Toast.LENGTH_LONG).show();
    }

    private long count(DocumentSnapshot post, String field) {
        Long value = post.getLong(field);
        return value == null ? 0 : Math.max(0, value);
    }

    private void confirmWithdraw() {
        if (busy) return;
        new AlertDialog.Builder(this).setTitle("Gỡ ảnh nổi bật?")
                .setMessage("Ảnh sẽ biến mất khỏi mục Người nổi bật. Ảnh trong Kho ảnh vẫn được giữ.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Gỡ ảnh", (dialog, which) -> {
                    busy = true;
                    FeaturedService.withdraw().addOnCompleteListener(result -> {
                        busy = false;
                        if (!isDestroyed() && !isFinishing() && !result.isSuccessful()) {
                            showFailure(result.getException());
                        }
                    });
                }).show();
    }

    private final class FeaturedPhotoAdapter extends RecyclerView.Adapter<FeaturedPhotoHolder> {
        private final List<DocumentSnapshot> posts = new ArrayList<>();

        void update(List<DocumentSnapshot> photos) {
            posts.clear();
            posts.addAll(photos);
            notifyDataSetChanged();
        }

        @NonNull @Override public FeaturedPhotoHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_featured_photo, parent, false);
            return new FeaturedPhotoHolder(view);
        }

        @Override public void onBindViewHolder(@NonNull FeaturedPhotoHolder holder, int position) {
            DocumentSnapshot post = posts.get(position);
            String name = post.getString("displayName");
            holder.name.setText(name);
            holder.image.setContentDescription("Ảnh nổi bật của " + name);
            String path = post.getString("storagePath");
            if (path != null) {
                Glide.with(holder.image).load(FirebaseStorageHelper.getInstance().getMemberPhotoReference(path))
                        .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                        .placeholder(R.drawable.ic_frame_none).error(R.drawable.ic_frame_none).into(holder.image);
            }
            boolean own = post.getId().equals(FirebaseAuth.getInstance().getUid());
            holder.withdraw.setVisibility(own ? View.VISIBLE : View.GONE);
            holder.withdraw.setOnClickListener(view -> confirmWithdraw());
            bindInteractions(holder, post);
        }

        private void bindInteractions(FeaturedPhotoHolder holder, DocumentSnapshot post) {
            holder.boundPost = post;
            String publication = post.getString("imageName");
            String uid = FirebaseAuth.getInstance().getUid();
            holder.reactionSummary.setText(reactionSummary(post));
            holder.reactionSummary.setContentDescription(count(post, "likeCount") + " lượt tương tác, xem danh sách");
            holder.commentSummary.setText(count(post, "commentCount") + " bình luận");
            boolean available = publication != null && uid != null;
            holder.reactionSummary.setEnabled(available);
            holder.reactionSummary.setOnClickListener(view -> interactionSheet.openReactions(post));
            holder.commentSummary.setEnabled(available);
            holder.commentSummary.setOnClickListener(view -> interactionSheet.openComments(post));
            holder.comments.setEnabled(available);
            holder.comments.setOnClickListener(view -> interactionSheet.openComments(post));
            holder.like.setText("♡ Cảm xúc");
            holder.like.setTextColor(getColor(R.color.deep_teal));
            holder.like.setEnabled(false);
            holder.like.setOnClickListener(null);
            if (!available || pendingLikes.contains(publication)) return;
            FeaturedService.ownReaction(post, uid).addOnCompleteListener(result -> {
                if (holder.boundPost != post || isDestroyed() || isFinishing()) return;
                holder.like.setEnabled(true);
                if (!result.isSuccessful()) {
                    holder.like.setOnClickListener(view -> bindInteractions(holder, post));
                    return;
                }
                FeaturedReaction selected = FeaturedReaction.from(result.getResult());
                if (selected != null) {
                    holder.like.setText(selected.icon + " " + selected.label);
                    holder.like.setTextColor(getColor(R.color.coral_pink));
                }
                holder.like.setOnClickListener(view -> interactionSheet.openPicker(post, selected, reaction -> {
                    if (!pendingLikes.add(publication)) return;
                    holder.like.setEnabled(false);
                    FeaturedService.setReaction(post, reaction == null ? null : reaction.name())
                            .addOnCompleteListener(action -> {
                                pendingLikes.remove(publication);
                                if (isFinishing() || isDestroyed()) return;
                                if (!action.isSuccessful()) showFailure(action.getException());
                                notifyDataSetChanged();
                            });
                }));
            });
        }

        private String reactionSummary(DocumentSnapshot post) {
            long total = count(post, "likeCount");
            Object data = post.get("reactionCounts");
            if (total == 0) return "0 lượt tương tác";
            if (!(data instanceof Map)) return "❤️ " + total;
            Map<?, ?> counts = (Map<?, ?>) data;
            List<FeaturedReaction> types = new ArrayList<>();
            for (FeaturedReaction reaction : FeaturedReaction.values()) {
                if (reactionCount(counts, reaction) > 0) types.add(reaction);
            }
            types.sort((a, b) -> Long.compare(reactionCount(counts, b), reactionCount(counts, a)));
            StringBuilder summary = new StringBuilder();
            for (int i = 0; i < Math.min(3, types.size()); i++) summary.append(types.get(i).icon).append(' ');
            return summary.append(total).toString();
        }

        private long reactionCount(Map<?, ?> counts, FeaturedReaction reaction) {
            Object count = counts.get(reaction.name());
            return count instanceof Number ? ((Number) count).longValue() : 0;
        }

        @Override public void onViewRecycled(@NonNull FeaturedPhotoHolder holder) {
            holder.boundPost = null;
            super.onViewRecycled(holder);
        }

        @Override public int getItemCount() { return posts.size(); }
    }

    private static final class FeaturedPhotoHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name, reactionSummary, commentSummary;
        final View withdraw;
        final MaterialButton like, comments;
        DocumentSnapshot boundPost;

        FeaturedPhotoHolder(View view) {
            super(view);
            image = view.findViewById(R.id.featuredImage);
            name = view.findViewById(R.id.featuredName);
            withdraw = view.findViewById(R.id.featuredWithdraw);
            like = view.findViewById(R.id.featuredLike);
            comments = view.findViewById(R.id.featuredComments);
            reactionSummary = view.findViewById(R.id.featuredReactionSummary);
            commentSummary = view.findViewById(R.id.featuredCommentSummary);
        }
    }
}
