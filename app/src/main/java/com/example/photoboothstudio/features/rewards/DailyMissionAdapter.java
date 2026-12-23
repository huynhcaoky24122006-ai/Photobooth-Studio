package com.example.photoboothstudio.features.rewards;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.DailyMission;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

public class DailyMissionAdapter extends RecyclerView.Adapter<DailyMissionAdapter.MissionViewHolder> {

    public interface OnMissionActionListener {
        void onClaimClick(@NonNull DailyMission mission);

        void onGoClick(@NonNull DailyMission mission);
    }

    private final List<DailyMission> items = new ArrayList<>();
    private final OnMissionActionListener listener;
    @Nullable
    private String claimingMissionId;

    public DailyMissionAdapter(@NonNull OnMissionActionListener listener) {
        this.listener = listener;
    }

    public void setItems(@NonNull List<DailyMission> missions) {
        items.clear();
        items.addAll(missions);
        notifyDataSetChanged();
    }

    public void setClaimingMissionId(@Nullable String missionId) {
        this.claimingMissionId = missionId;
        notifyDataSetChanged();
    }

    public void markClaimed(@NonNull String missionId) {
        for (int i = 0; i < items.size(); i++) {
            DailyMission mission = items.get(i);
            if (missionId.equals(mission.getId())) {
                mission.setClaimed(true);
                notifyItemChanged(i);
                break;
            }
        }
    }

    @NonNull
    @Override
    public MissionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_daily_mission, parent, false);
        return new MissionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MissionViewHolder holder, int position) {
        final DailyMission mission = items.get(position);
        holder.tvTitle.setText(mission.getTitle());
        holder.tvDesc.setText(mission.getDescription());
        holder.tvReward.setText("+" + mission.getRewardCoins() + " Xu");

        int target = Math.max(1, mission.getTarget());
        int progress = Math.min(target, Math.max(0, mission.getProgress()));
        holder.progressBar.setMax(target);
        holder.progressBar.setProgress(progress);
        holder.tvProgress.setText(progress + "/" + target);

        int deepTeal = ContextCompat.getColor(holder.itemView.getContext(), R.color.deep_teal);
        int white = ContextCompat.getColor(holder.itemView.getContext(), R.color.white);
        int successGreen = ContextCompat.getColor(holder.itemView.getContext(), R.color.success_green);
        int successBg = ContextCompat.getColor(holder.itemView.getContext(), R.color.success_bg);
        int grayLight = ContextCompat.getColor(holder.itemView.getContext(), R.color.gray_light);
        int grayDark = ContextCompat.getColor(holder.itemView.getContext(), R.color.gray_dark);

        boolean isClaiming = mission.getId() != null && mission.getId().equals(claimingMissionId);

        if (mission.isClaimed()) {
            holder.btnAction.setText("Đã nhận");
            holder.btnAction.setEnabled(false);
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(successBg));
            holder.btnAction.setTextColor(successGreen);
            holder.btnAction.setStrokeWidth(0);
            holder.btnAction.setOnClickListener(null);
            holder.progressBar.setIndicatorColor(successGreen);
        } else if (mission.canClaim()) {
            holder.btnAction.setText(isClaiming ? "Đang nhận..." : "Nhận");
            holder.btnAction.setEnabled(!isClaiming);
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(deepTeal));
            holder.btnAction.setTextColor(white);
            holder.btnAction.setStrokeWidth(0);
            holder.btnAction.setOnClickListener(v -> listener.onClaimClick(mission));
            holder.progressBar.setIndicatorColor(deepTeal);
        } else if ("complete_all".equals(mission.getId())) {
            holder.btnAction.setText("Chưa xong");
            holder.btnAction.setEnabled(false);
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(grayLight));
            holder.btnAction.setTextColor(grayDark);
            holder.btnAction.setStrokeWidth(0);
            holder.btnAction.setOnClickListener(null);
            holder.progressBar.setIndicatorColor(deepTeal);
        } else {
            holder.btnAction.setText("Đi làm");
            holder.btnAction.setEnabled(claimingMissionId == null);
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(white));
            holder.btnAction.setTextColor(deepTeal);
            holder.btnAction.setStrokeColor(ColorStateList.valueOf(deepTeal));
            holder.btnAction.setStrokeWidth(Math.round(
                    holder.itemView.getResources().getDisplayMetrics().density));
            holder.btnAction.setOnClickListener(v -> listener.onGoClick(mission));
            holder.progressBar.setIndicatorColor(deepTeal);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class MissionViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvDesc;
        final TextView tvReward;
        final TextView tvProgress;
        final LinearProgressIndicator progressBar;
        final MaterialButton btnAction;

        MissionViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvMissionTitle);
            tvDesc = itemView.findViewById(R.id.tvMissionDesc);
            tvReward = itemView.findViewById(R.id.tvMissionReward);
            tvProgress = itemView.findViewById(R.id.tvMissionProgress);
            progressBar = itemView.findViewById(R.id.progressMission);
            btnAction = itemView.findViewById(R.id.btnMissionAction);
        }
    }
}