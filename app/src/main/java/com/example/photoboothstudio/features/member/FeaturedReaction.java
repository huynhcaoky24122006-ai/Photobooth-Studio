package com.example.photoboothstudio.features.member;

enum FeaturedReaction {
    LIKE("👍", "Thích"),
    LOVE("❤️", "Yêu thích"),
    CARE("🥰", "Thương thương"),
    HAHA("😆", "Haha"),
    WOW("😮", "Wow"),
    SAD("😢", "Buồn"),
    ANGRY("😡", "Phẫn nộ");

    final String icon;
    final String label;

    FeaturedReaction(String icon, String label) {
        this.icon = icon;
        this.label = label;
    }

    static FeaturedReaction from(String value) {
        if (value == null) return null;
        for (FeaturedReaction reaction : values()) {
            if (reaction.name().equals(value)) return reaction;
        }
        return null;
    }
}
