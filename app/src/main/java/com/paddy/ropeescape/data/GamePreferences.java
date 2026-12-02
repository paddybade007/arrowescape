package com.paddy.ropeescape.data;

import android.content.Context;
import android.content.SharedPreferences;

public class GamePreferences {
    private static final String PREF_NAME = "rope_escape_prefs";
    private static final String KEY_COINS = "key_coins";
    private static final String KEY_LEVEL = "key_current_level";
    private static final String KEY_UNLOCKED_LEVEL = "key_unlocked_level";
    private static final String KEY_SOUND = "key_sound_enabled";
    private static final String KEY_HAPTICS = "key_haptics_enabled";
    private static final String KEY_WOODEN_BOARD = "key_wooden_board";

    private final SharedPreferences prefs;

    public GamePreferences(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public int getCoins() {
        return prefs.getInt(KEY_COINS, 90);
    }

    public void setCoins(int coins) {
        prefs.edit().putInt(KEY_COINS, coins).apply();
    }

    public void addCoins(int amount) {
        setCoins(getCoins() + amount);
    }

    public boolean deductCoins(int amount) {
        int current = getCoins();
        if (current >= amount) {
            setCoins(current - amount);
            return true;
        }
        return false;
    }

    public int getCurrentLevel() {
        return prefs.getInt(KEY_LEVEL, 1);
    }

    public int getHighestUnlockedLevel() {
        return Math.max(getCurrentLevel(), prefs.getInt(KEY_UNLOCKED_LEVEL, 1));
    }

    public void setCurrentLevel(int level) {
        prefs.edit()
                .putInt(KEY_UNLOCKED_LEVEL, Math.max(level, getHighestUnlockedLevel()))
                .putInt(KEY_LEVEL, level)
                .apply();
    }

    public boolean isSoundEnabled() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply();
    }

    public boolean isWoodenBoard() {
        return prefs.getBoolean(KEY_WOODEN_BOARD, false);
    }

    public void setWoodenBoard(boolean wooden) {
        prefs.edit().putBoolean(KEY_WOODEN_BOARD, wooden).apply();
    }

    public boolean isHapticsEnabled() {
        return prefs.getBoolean(KEY_HAPTICS, true);
    }

    public void setHapticsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply();
    }
}