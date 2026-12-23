package com.example.photoboothstudio.features.camera;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.features.camera.face.FaceEffect;

import java.util.ArrayList;
import java.util.List;

/**
 * Camera effect carousel: round thumbnails grouped by category (all / accessories / warps).
 * Selection state lives here; the activity is told through {@link Listener}. Main thread only.
 */
public class EffectPickerAdapter extends RecyclerView.Adapter<EffectPickerAdapter.Holder> {

    public enum Category { ALL, ACCESSORY, WARP }

    public interface Listener {
        void onEffectPicked(@NonNull FaceEffect effect);
    }

    private final List<FaceEffect> visible = new ArrayList<>();
    private final Listener listener;
    private Category category = Category.ALL;
    private FaceEffect selected = FaceEffect.NONE;
    private boolean landmarksAvailable = true;
    private boolean controlsEnabled = true;

    public EffectPickerAdapter(@NonNull Listener listener) {
        this.listener = listener;
        rebuild();
    }

    /** Thumbnail artwork for an effect. Accessories reuse the real overlay artwork. */
    @DrawableRes
    static int iconFor(FaceEffect effect) {
        switch (effect) {
            case GLASSES:
                return R.drawable.fx_glasses;
            case CAT_EARS:
                return R.drawable.fx_cat_ears;
            case FROG_HAT:
                return R.drawable.fx_frog_hat;
            case PIG:
                return R.drawable.ic_fx_pig;
            case ROBOT_CAT:
                return R.drawable.ic_fx_robot_cat;
            case BIG_EYES:
                return R.drawable.ic_fx_big_eyes;
            case BIG_MOUTH:
                return R.drawable.ic_fx_big_mouth;
            case BIG_EYES_MOUTH:
                return R.drawable.ic_fx_combo;
            case FUNNY_FACE:
                return R.drawable.ic_fx_funny;
            case NONE:
            default:
                return R.drawable.ic_fx_none;
        }
    }

    @DrawableRes
    static int backgroundFor(FaceEffect effect) {
        if (effect.isWarp()) {
            return R.drawable.ds_effect_thumb_bg_warp;
        }
        if (effect.isAccessory()) {
            return R.drawable.ds_effect_thumb_bg_light;
        }
        return R.drawable.ds_effect_thumb_bg_none;
    }

    static boolean inCategory(FaceEffect effect, Category c) {
        switch (c) {
            case ACCESSORY:
                return effect == FaceEffect.NONE || effect.isAccessory();
            case WARP:
                return effect == FaceEffect.NONE || effect.isWarp();
            case ALL:
            default:
                return true;
        }
    }

    private void rebuild() {
        visible.clear();
        for (FaceEffect e : FaceEffect.values()) {
            if (inCategory(e, category)) {
                visible.add(e);
            }
        }
    }

    public void setCategory(@NonNull Category c) {
        if (c == category) {
            return;
        }
        category = c;
        rebuild();
        notifyDataSetChanged();
    }

    @NonNull
    public Category getCategory() {
        return category;
    }

    /** Position of an effect in the current category, or -1. */
    public int positionOf(@NonNull FaceEffect effect) {
        return visible.indexOf(effect);
    }

    /** Updates the highlighted effect without notifying the listener. */
    public void setSelected(@NonNull FaceEffect effect) {
        if (effect == selected) {
            return;
        }
        int old = visible.indexOf(selected);
        selected = effect;
        if (old >= 0) notifyItemChanged(old);
        int now = visible.indexOf(effect);
        if (now >= 0) notifyItemChanged(now);
    }

    @NonNull
    public FaceEffect getSelected() {
        return selected;
    }

    /**
     * @param landmarks false when face tracking failed: only "none" stays available
     * @param controls  false while capturing / composing
     */
    public void setAvailability(boolean landmarks, boolean controls) {
        if (landmarks == landmarksAvailable && controls == controlsEnabled) {
            return;
        }
        landmarksAvailable = landmarks;
        controlsEnabled = controls;
        notifyDataSetChanged();
    }

    private boolean isEnabled(FaceEffect e) {
        return controlsEnabled && (e == FaceEffect.NONE || landmarksAvailable);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_effect, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        FaceEffect e = visible.get(position);
        Context ctx = h.itemView.getContext();
        boolean isSelected = e == selected;
        boolean enabled = isEnabled(e);

        h.image.setImageResource(iconFor(e));
        h.image.setBackgroundResource(backgroundFor(e));
        h.label.setText(e.getLabel());
        h.label.setTextColor(ContextCompat.getColor(ctx,
                isSelected ? R.color.ds_dark_text : R.color.ds_dark_text_secondary));
        h.label.setTypeface(null, isSelected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        h.ring.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
        h.image.setScaleX(isSelected ? 1f : 0.9f);
        h.image.setScaleY(isSelected ? 1f : 0.9f);
        h.itemView.setAlpha(enabled ? 1f : 0.35f);
        h.itemView.setEnabled(enabled);
        h.itemView.setSelected(isSelected);
        h.itemView.setContentDescription("Hiệu ứng " + e.getLabel() + (isSelected ? ", đang chọn" : ""));

        h.itemView.setOnTouchListener((v, ev) -> {
            if (!v.isEnabled()) return false;
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                h.image.animate().scaleX(0.82f).scaleY(0.82f).setDuration(90).start();
            } else if (ev.getActionMasked() == MotionEvent.ACTION_UP
                    || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                float target = h.itemView.isSelected() ? 1f : 0.9f;
                h.image.animate().scaleX(target).scaleY(target).setDuration(140).start();
            }
            return false;
        });
        h.itemView.setOnClickListener(v -> {
            int pos = h.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || !isEnabled(visible.get(pos))) {
                return;
            }
            FaceEffect picked = visible.get(pos);
            if (picked == selected) {
                return;
            }
            setSelected(picked);
            h.image.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
            listener.onEffectPicked(picked);
        });
    }

    @Override
    public int getItemCount() {
        return visible.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView image;
        final View ring;
        final TextView label;

        Holder(@NonNull View v) {
            super(v);
            image = v.findViewById(R.id.imgEffect);
            ring = v.findViewById(R.id.effectRing);
            label = v.findViewById(R.id.tvEffectLabel);
        }
    }
}
