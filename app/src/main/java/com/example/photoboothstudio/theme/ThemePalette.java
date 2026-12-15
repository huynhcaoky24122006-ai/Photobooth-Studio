package com.example.photoboothstudio.theme;

/**
 * ThemePalette định nghĩa 6 bảng màu có sẵn cho Photobooth Studio:
 * 1. ORIGINAL:  Primary #2B525E, Accent #E26D5C, Light Bg #F3EAD5, Light Surface #FFFFFF
 * 2. OCEAN:     Primary #286A8A, Accent #55A6B8, Light Bg #EAF4F8, Light Surface #FFFFFF
 * 3. LAVENDER:  Primary #65558F, Accent #B18BCB, Light Bg #F4EFFA, Light Surface #FFFFFF
 * 4. MATCHA:    Primary #496B4C, Accent #91A77B, Light Bg #EFF4E9, Light Surface #FFFFFF
 * 5. SAKURA:    Primary #A84D67, Accent #E88E9E, Light Bg #FFF0F2, Light Surface #FFFFFF
 * 6. MIDNIGHT:  Primary #455A8E, Accent #8B91F0, Light Bg #F0F1FA, Light Surface #FFFFFF
 */
public enum ThemePalette {
    ORIGINAL(
            "Original",
            "#2B525E", "#E26D5C", "#F3EAD5", "#FFFFFF",
            "#121B1E", "#1E2B30"
    ),
    OCEAN(
            "Ocean",
            "#286A8A", "#55A6B8", "#EAF4F8", "#FFFFFF",
            "#0F1E26", "#182C37"
    ),
    LAVENDER(
            "Lavender",
            "#65558F", "#B18BCB", "#F4EFFA", "#FFFFFF",
            "#181524", "#242034"
    ),
    MATCHA(
            "Matcha",
            "#496B4C", "#91A77B", "#EFF4E9", "#FFFFFF",
            "#131C14", "#1D2A1F"
    ),
    SAKURA(
            "Sakura",
            "#A84D67", "#E88E9E", "#FFF0F2", "#FFFFFF",
            "#241419", "#351D24"
    ),
    MIDNIGHT(
            "Midnight",
            "#455A8E", "#8B91F0", "#F0F1FA", "#FFFFFF",
            "#121624", "#1B2136"
    );

    private final String displayName;
    private final String primaryHex;
    private final String accentHex;
    private final String lightBgHex;
    private final String lightSurfaceHex;
    private final String darkBgHex;
    private final String darkSurfaceHex;

    ThemePalette(String displayName, String primaryHex, String accentHex,
                 String lightBgHex, String lightSurfaceHex,
                 String darkBgHex, String darkSurfaceHex) {
        this.displayName = displayName;
        this.primaryHex = primaryHex;
        this.accentHex = accentHex;
        this.lightBgHex = lightBgHex;
        this.lightSurfaceHex = lightSurfaceHex;
        this.darkBgHex = darkBgHex;
        this.darkSurfaceHex = darkSurfaceHex;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getPrimaryColor() {
        return parseHexColor(primaryHex);
    }

    public int getAccentColor() {
        return parseHexColor(accentHex);
    }

    public int getLightBgColor() {
        return parseHexColor(lightBgHex);
    }

    public int getLightSurfaceColor() {
        return parseHexColor(lightSurfaceHex);
    }

    public int getDarkBgColor() {
        return parseHexColor(darkBgHex);
    }

    public int getDarkSurfaceColor() {
        return parseHexColor(darkSurfaceHex);
    }

    public String getPrimaryHex() {
        return primaryHex;
    }

    public String getAccentHex() {
        return accentHex;
    }

    public static ThemePalette fromName(String name) {
        if (name == null) return ORIGINAL;
        try {
            return ThemePalette.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ORIGINAL;
        }
    }

    public static int parseHexColor(String hexString) {
        if (hexString == null || hexString.isEmpty()) return 0;
        if (hexString.startsWith("#")) {
            hexString = hexString.substring(1);
        }
        try {
            if (hexString.length() == 6) {
                return (int) (Long.parseLong(hexString, 16) | 0xFF000000L);
            } else if (hexString.length() == 8) {
                return (int) Long.parseLong(hexString, 16);
            }
        } catch (NumberFormatException ignored) {}
        return 0;
    }
}
