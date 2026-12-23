package com.example.photoboothstudio.models;

import java.io.Serializable;

/**
 * Mô hình một nhiệm vụ hằng ngày kèm tiến độ và trạng thái nhận thưởng.
 */
public class DailyMission implements Serializable {
    private String id;
    private String title;
    private String description;
    private int rewardCoins;
    private int progress;
    private int target;
    private boolean completed;
    private boolean claimed;

    public DailyMission() {
    }

    public DailyMission(
            String id,
            String title,
            String description,
            int rewardCoins,
            int progress,
            int target,
            boolean completed,
            boolean claimed
    ) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.rewardCoins = rewardCoins;
        this.progress = progress;
        this.target = target;
        this.completed = completed;
        this.claimed = claimed;
    }

    public boolean canClaim() {
        return completed && !claimed;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getRewardCoins() {
        return rewardCoins;
    }

    public void setRewardCoins(int rewardCoins) {
        this.rewardCoins = rewardCoins;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }

    public int getTarget() {
        return target;
    }

    public void setTarget(int target) {
        this.target = target;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public boolean isClaimed() {
        return claimed;
    }

    public void setClaimed(boolean claimed) {
        this.claimed = claimed;
    }
}