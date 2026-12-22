package com.paddy.ropeescape.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.paddy.ropeescape.game.BoardTheme;
import com.paddy.ropeescape.game.CordFinish;
import com.paddy.ropeescape.game.LevelManager;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class GamePreferences {
    private static final String PREF_NAME = "rope_escape_prefs";
    private static final String KEY_LEVEL = "key_current_level";
    private static final String KEY_UNLOCKED_LEVEL = "key_unlocked_level";
    private static final String KEY_COMPLETED = "key_completed_levels_v1";
    private static final String KEY_TIMED_LEVEL = "rank_timed_level";
    private static final String KEY_CLEAR_TIME = "rank_clear_time";
    private static final String KEY_WEEK = "rank_week";
    private static final String KEY_WEEK_LEVEL = "rank_week_level";
    private static final String KEY_WEEK_TIME = "rank_week_time";
    private static final long WEEK_MS = 7 * 24 * 60 * 60 * 1000L;
    private static final long MONDAY_OFFSET_MS = 3 * 24 * 60 * 60 * 1000L;
    private static final String KEY_SOUND = "key_sound_enabled";
    private static final String KEY_HAPTICS = "key_haptics_enabled";
    private static final String KEY_TIMER = "key_timer_enabled";
    private static final String KEY_VIEW_2D = "key_view_2d";
    private static final String KEY_WOODEN_BOARD = "key_wooden_board";
    private static final String KEY_BACKGROUND_THEME = "key_background_theme";
    private static final String RANDOM_THEME = "RANDOM";
    private static final String KEY_CORD_FINISH = "key_cord_finish";

    private final SharedPreferences prefs;

    public GamePreferences(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        synchronized (prefs) {
            if (prefs.contains("key_coins")) prefs.edit().remove("key_coins").apply();
            if (!prefs.contains(KEY_COMPLETED)) {
                // Old versions unlocked levels sequentially. The last unlock alone
                // cannot distinguish a win on the final level from a replay.
                int unlocked = Math.min(LevelManager.FINAL_LEVEL, getHighestUnlockedLevel());
                Set<String> legacy = new HashSet<>();
                for (int level = 1; level < unlocked; level++) legacy.add(String.valueOf(level));
                prefs.edit().putStringSet(KEY_COMPLETED, legacy).apply();
            }
            // The former last level wrapped to 1. Only advance confirmed winners.
            if (getHighestUnlockedLevel() == 500
                    && prefs.getStringSet(KEY_COMPLETED, Collections.emptySet()).contains("500")) {
                SharedPreferences.Editor edit = prefs.edit().putInt(KEY_UNLOCKED_LEVEL, 501);
                if (getCurrentLevel() == 1 || getCurrentLevel() == 500) edit.putInt(KEY_LEVEL, 501);
                edit.apply();
            }
        }
    }

    public int getCurrentLevel() {
        return prefs.getInt(KEY_LEVEL, 1);
    }

    public int getHighestUnlockedLevel() {
        return Math.max(getCurrentLevel(), prefs.getInt(KEY_UNLOCKED_LEVEL, 1));
    }

    public void setCurrentLevel(int level) {
        synchronized (prefs) {
            editProgress(level).apply();
        }
    }

    public int getCompletedLevelCount() {
        return prefs.getStringSet(KEY_COMPLETED, Collections.emptySet()).size();
    }

    /** Merge the sequential progress reported by the leaderboard. */
    public void restoreCompletedLevels(int count) {
        synchronized (prefs) {
            Set<String> won = new HashSet<>(prefs.getStringSet(KEY_COMPLETED, Collections.emptySet()));
            if (count <= won.size()) return;
            for (int level = 1; level <= count; level++) won.add(String.valueOf(level));
            int unlocked = Math.min(LevelManager.FINAL_LEVEL, count + 1);
            int previousUnlock = getHighestUnlockedLevel();
            SharedPreferences.Editor edit = prefs.edit().putStringSet(KEY_COMPLETED, won);
            if (unlocked > previousUnlock) {
                edit.putInt(KEY_UNLOCKED_LEVEL, unlocked).putInt(KEY_LEVEL, unlocked);
            }
            edit.apply();
        }
    }

    public static long weekStart(long timeMs) {
        return (timeMs + MONDAY_OFFSET_MS) / WEEK_MS * WEEK_MS - MONDAY_OFFSET_MS;
    }

    public static final class RankingProgress {
        public final int completed;
        public final int bestLevel;
        public final long bestTimeMs;
        public final long week;
        public final int weeklyLevel;
        public final long weeklyTimeMs;

        RankingProgress(int completed, int bestLevel, long bestTimeMs, long week,
                        int weeklyLevel, long weeklyTimeMs) {
            this.completed = completed;
            this.bestLevel = bestLevel;
            this.bestTimeMs = bestTimeMs;
            this.week = week;
            this.weeklyLevel = weeklyLevel;
            this.weeklyTimeMs = weeklyTimeMs;
        }

        public String syncKey() {
            return completed + ":" + bestLevel + ":" + bestTimeMs + ":"
                    + (weeklyLevel == 0 ? 0 : week) + ":" + weeklyLevel + ":" + weeklyTimeMs;
        }
    }

    public RankingProgress rankingProgress() {
        synchronized (prefs) {
            Set<String> won = prefs.getStringSet(KEY_COMPLETED, Collections.emptySet());
            int highest = 0;
            for (String level : won) highest = Math.max(highest, Integer.parseInt(level));
            long week = weekStart(System.currentTimeMillis());
            boolean currentWeek = prefs.getLong(KEY_WEEK, 0) == week;
            return new RankingProgress(won.size(), highest,
                    highest == prefs.getInt(KEY_TIMED_LEVEL, 0) ? prefs.getLong(KEY_CLEAR_TIME, 0) : 0,
                    week, currentWeek ? prefs.getInt(KEY_WEEK_LEVEL, 0) : 0,
                    currentWeek ? prefs.getLong(KEY_WEEK_TIME, 0) : 0);
        }
    }

    /** Record campaign progress and the best timed clear in each ranking window. */
    public boolean recordLevelCompletion(int level, int nextLevel, long clearTimeMs, long completedAt) {
        synchronized (prefs) {
            Set<String> won = new HashSet<>(prefs.getStringSet(KEY_COMPLETED, Collections.emptySet()));
            boolean added = level >= 1 && level <= LevelManager.FINAL_LEVEL
                    && won.add(String.valueOf(level));
            SharedPreferences.Editor editor = editProgress(nextLevel);
            if (added) editor.putStringSet(KEY_COMPLETED, won);
            boolean updated = false;
            if (won.contains(String.valueOf(level)) && clearTimeMs > 0 && clearTimeMs <= WEEK_MS) {
                if (betterClear(level, clearTimeMs, KEY_TIMED_LEVEL, KEY_CLEAR_TIME)) {
                    editor.putInt(KEY_TIMED_LEVEL, level).putLong(KEY_CLEAR_TIME, clearTimeMs);
                    updated = true;
                }
                long week = weekStart(completedAt);
                long savedWeek = prefs.getLong(KEY_WEEK, 0);
                if (week > savedWeek || (week == savedWeek
                        && betterClear(level, clearTimeMs, KEY_WEEK_LEVEL, KEY_WEEK_TIME))) {
                    editor.putLong(KEY_WEEK, week).putInt(KEY_WEEK_LEVEL, level)
                            .putLong(KEY_WEEK_TIME, clearTimeMs);
                    updated = true;
                }
            }
            editor.apply();
            return added || updated;
        }
    }

    private boolean betterClear(int level, long time, String levelKey, String timeKey) {
        int bestLevel = prefs.getInt(levelKey, 0);
        return level > bestLevel || (level == bestLevel && time < prefs.getLong(timeKey, Long.MAX_VALUE));
    }

    private SharedPreferences.Editor editProgress(int level) {
        return prefs.edit()
                .putInt(KEY_UNLOCKED_LEVEL, Math.max(level, getHighestUnlockedLevel()))
                .putInt(KEY_LEVEL, level);
    }

    public boolean isSoundEnabled() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply();
    }

    public BoardTheme getBoardTheme(int levelNumber) {
        String saved = prefs.getString(KEY_BACKGROUND_THEME, null);
        return RANDOM_THEME.equals(saved) ? BoardTheme.forLevel(levelNumber) : BoardTheme.fromSavedName(saved);
    }

    public boolean isBoardThemeCycleEnabled() {
        return RANDOM_THEME.equals(prefs.getString(KEY_BACKGROUND_THEME, null));
    }

    public void enableBoardThemeCycle() {
        prefs.edit().putString(KEY_BACKGROUND_THEME, RANDOM_THEME).apply();
    }

    public void setBoardTheme(BoardTheme theme) {
        prefs.edit().putString(KEY_BACKGROUND_THEME, theme.name()).apply();
    }

    public CordFinish getCordFinish() {
        return CordFinish.BRAIDED;
    }

    public void setCordFinish(CordFinish finish) {
        prefs.edit().putString(KEY_CORD_FINISH, finish.name()).apply();
    }

    public boolean isView2D() {
        return prefs.getBoolean(KEY_VIEW_2D, false);
    }

    public void setView2D(boolean enabled) {
        prefs.edit().putBoolean(KEY_VIEW_2D, enabled).apply();
    }

    public boolean isHapticsEnabled() {
        return prefs.getBoolean(KEY_HAPTICS, true);
    }

    public void setHapticsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply();
    }

    public boolean isTimerEnabled() {
        return prefs.getBoolean(KEY_TIMER, true);
    }

    public void setTimerEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_TIMER, enabled).apply();
    }
}