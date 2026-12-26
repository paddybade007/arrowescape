package com.paddy.arrowescape;

import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;

final class ThemeManager {
    private static final int[] LEGACY_THEMES = {0, 4, 6, 1, 8};
    static final Selection DEFAULT = new Selection(GameStyle.NEON_THEME, ArrowColorMode.COLORFUL, 0xff357cf5, 0, true);

    record Selection(int theme, ArrowColorMode mode, int customColor, int boardStyle, boolean effects) {
        GameStyle style() { return GameStyle.ALL[theme]; }
        boolean gradient() { return mode == ArrowColorMode.GRADIENT; }
    }

    private final SharedPreferences prefs;
    private Selection current;

    ThemeManager(SharedPreferences prefs) {
        this.prefs = prefs;
        int legacy = index(prefs.getInt("screenTheme", 0), LEGACY_THEMES.length);
        int fallback = prefs.contains("screenTheme") ? LEGACY_THEMES[legacy] : DEFAULT.theme();
        int theme = index(prefs.getInt("themeSelection", fallback), GameStyle.ALL.length);
        ArrowColorMode mode;
        try {
            mode = ArrowColorMode.valueOf(prefs.getString("arrowColorMode", (prefs.contains("skin") || prefs.contains("screenTheme") || prefs.contains("themeSelection")
                    ? legacyMode(prefs.getInt("skin", 0)) : DEFAULT.mode).name()));
        } catch (IllegalArgumentException | NullPointerException ignored) {
            mode = DEFAULT.mode;
        }
        current = new Selection(theme, mode, prefs.getInt("customArrowColor", DEFAULT.customColor),
                index(prefs.getInt("boardStyle", 0), GameStyle.BOARDS.length), !prefs.getBoolean("reducedEffects", false));
    }

    Selection current() { return current; }

    void apply(Selection selection) {
        current = selection;
        prefs.edit().putInt("themeSelection", selection.theme).putString("arrowColorMode", selection.mode.name())
                .putInt("customArrowColor", selection.customColor)
                .putInt("boardStyle", selection.boardStyle).putBoolean("reducedEffects", !selection.effects).apply();
    }

    static GradientDrawable backdrop(GameStyle style) {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{style.background, style.backgroundEnd});
    }

    private static ArrowColorMode legacyMode(int skin) {
        return switch (skin) {
            case 1 -> ArrowColorMode.NEON;
            case 2 -> ArrowColorMode.MONOCHROME;
            default -> ArrowColorMode.THEME;
        };
    }

    private static int index(int value, int count) { return value >= 0 && value < count ? value : 0; }
}
