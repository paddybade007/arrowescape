package com.paddy.arrowescape;

import java.util.Calendar;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

final class Progress {
    static final int DAILY_REWARD = 150;

    enum Mode {
        CLASSIC("Classic"), DAILY("Daily Challenge"), ZEN("Zen"),
        TIME("Time Attack"), ENDLESS("Endless");
        final String title;
        Mode(String title) { this.title = title; }
    }

    enum Mission {
        LEVELS("Complete 5 puzzles", 5, 50),
        ARROWS("Escape 30 arrows", 30, 30),
        CLEAN("Complete 3 puzzles without wrong moves", 3, 100),
        DAILY("Complete today's daily challenge", 1, 150),
        NO_HINT("Complete 2 puzzles without hints", 2, 50);

        final String title;
        final int goal, reward;
        Mission(String title, int goal, int reward) {
            this.title = title;
            this.goal = goal;
            this.reward = reward;
        }
    }

    enum Achievement {
        FIRST("First Escape", "Complete level 1", 1, 20),
        MASTER("Puzzle Master", "Complete 50 Classic levels", 50, 100),
        LEGEND("Arrow Legend", "Complete 200 Classic levels", 200, 400),
        CAMPAIGN("Campaign Champion", "Complete all 200 Classic levels", Puzzle.CLASSIC_LEVEL_COUNT, 650),
        PERFECT("Perfect Player", "Complete 10 Classic levels perfectly", 10, 100),
        SPEED("Speed Master", "Complete a puzzle in 10 seconds", 1, 75),
        DAILY("Daily Champion", "Complete 7 daily challenges", 7, 150),
        HUNTER("Arrow Hunter", "Escape 1,000 arrows", 1000, 150),
        STARS("Star Collector", "Earn 100 stars", 100, 100),
        THEMES("Theme Collector", "Unlock 5 themes", 5, 100),
        ALL_STARS("Master of Arrows", "Earn 600 stars", 600, 500),
        PERFECT_CAMPAIGN("Perfect Campaign", "Earn all 600 Classic stars", 3 * Puzzle.CLASSIC_LEVEL_COUNT, 900);

        final String title, description;
        final int goal, reward;
        Achievement(String title, String description, int goal, int reward) {
            this.title = title;
            this.description = description;
            this.goal = goal;
            this.reward = reward;
        }
    }

    enum Power {
        HEART("Extra heart", 50),
        AUTO("Auto escape", 40);
        final String title;
        final int cost;
        Power(String title, int cost) { this.title = title; this.cost = cost; }
    }

    static final class Result {
        final int stars, earned, bestSeconds;
        final boolean best;
        final String achievements;
        Result(int stars, int earned, int bestSeconds, boolean best, String achievements) {
            this.stars = stars;
            this.earned = earned;
            this.bestSeconds = bestSeconds;
            this.best = best;
            this.achievements = achievements;
        }
    }

    private final Map<String, Integer> values = new TreeMap<>();
    private final Consumer<String> save;

    Progress(String snapshot, int previousUnlocked, Consumer<String> save) {
        this.save = save;
        for (String entry : snapshot.split("\\n")) {
            int separator = entry.indexOf('=');
            if (separator < 1) continue;
            try {
                int value = Integer.parseInt(entry.substring(separator + 1));
                String key = entry.substring(0, separator);
                if (key.startsWith("daily.")) Integer.parseInt(key.substring(6));
                if (value > 0) values.put(key, value);
            } catch (NumberFormatException ignored) {
                // Keep other valid entries if one value is damaged.
            }
        }
        values.put("unlocked", Math.max(1, Math.max(previousUnlocked, get("unlocked"))));
    }

    int unlocked() { return Math.max(1, Math.min(Puzzle.CLASSIC_LEVEL_COUNT, get("unlocked"))); }
    int coins() { return get("coins"); }
    int stars(int level) { return Math.min(3, get("stars." + level)); }
    boolean classicCompleted(int level) { return level < unlocked() || stars(level) > 0; }
    int endlessStage() { return Math.max(1, get("endless")); }
    boolean dailyDone(int day) { return get("daily." + day) > 0; }
    private static final int[] LEGACY_THEME_MAP = {2, 0, 1, 8, 7, 11, 4, 10, 9, 11, 12, 9, 6};
    private static final ArrowColorMode[] SKIN_REWARDS = {ArrowColorMode.THEME, ArrowColorMode.MONOCHROME,
            ArrowColorMode.PASTEL, ArrowColorMode.NEON, ArrowColorMode.SINGLE, ArrowColorMode.GRADIENT};

    int rewardTier() { return completedClassicCount() / 2; }

    int completedClassicCount() {
        int clears = 0;
        for (int level = 1; level <= Puzzle.CLASSIC_LEVEL_COUNT; level++) if (stars(level) > 0) clears++;
        return clears;
    }

    boolean themeOwned(int theme, int tier) {
        if (theme <= tier || get("owned.theme." + theme) > 0 || get("customization.grandfathered") > 0) return true;
        for (int i = 0; i < LEGACY_THEME_MAP.length; i++) {
            if (LEGACY_THEME_MAP[i] == theme && get("theme." + i) > 0) return true;
        }
        return false;
    }

    int clearsForSkin(ArrowColorMode mode) {
        for (int i = 0; i < SKIN_REWARDS.length; i++) if (SKIN_REWARDS[i] == mode) return 2 * (i + 1);
        return 0;
    }

    boolean skinOwned(ArrowColorMode mode, int tier) {
        return clearsForSkin(mode) <= tier * 2 || get("owned.skin." + mode.name()) > 0
                || get("customization.grandfathered") > 0
                || mode == ArrowColorMode.NEON && get("skin.1") > 0
                || mode == ArrowColorMode.MONOCHROME && get("skin.2") > 0;
    }

    void migrateCustomization(boolean hadFreeCatalog, int theme, ArrowColorMode mode) {
        if (get("customization.version") > 0) return;
        values.put("customization.version", 1);
        if (hadFreeCatalog) values.put("customization.grandfathered", 1);
        preserveSelection(theme, mode);
        persist();
    }

    void preserveSelection(int theme, ArrowColorMode mode) {
        int tier = rewardTier();
        boolean changed = false;
        if (!themeOwned(theme, tier)) {
            values.put("owned.theme." + theme, 1);
            changed = true;
        }
        if (!skinOwned(mode, tier)) {
            values.put("owned.skin." + mode.name(), 1);
            changed = true;
        }
        if (changed) persist();
    }
    boolean itemOwned(String item, int index) { return index == 0 || get(item + "." + index) > 0; }
    boolean streakEnabled() { return get("streak.off") == 0; }
    int stock(Power power) { return get("stock." + power.name()); }

    void setStreakEnabled(boolean enabled) {
        values.put("streak.off", enabled ? 0 : 1);
        persist();
    }

    int totalStars() {
        int total = 0;
        for (int level = 1; level <= Puzzle.CLASSIC_LEVEL_COUNT; level++) total += stars(level);
        return total;
    }

    int completedDays() {
        int count = 0;
        for (String key : values.keySet()) if (key.startsWith("daily.") && get(key) > 0) count++;
        return count;
    }

    int[] completedHistory() {
        return values.keySet().stream().filter(k -> k.startsWith("daily.") && get(k) > 0)
                .map(k -> Integer.parseInt(k.substring(6)))
                .sorted(java.util.Comparator.reverseOrder()).mapToInt(Integer::intValue).toArray();
    }

    int streak(int today) {
        int day = dailyDone(today) ? today : today - 1;
        int count = 0;
        while (dailyDone(day--)) count++;
        return count;
    }

    static int day(long millis) {
        long local = millis + java.util.TimeZone.getDefault().getOffset(millis);
        return (int) Math.floorDiv(local, 86_400_000L);
    }

    static long nextDay(long millis) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(millis);
        calendar.add(Calendar.DAY_OF_YEAR, 1);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    static Mission[] missions(int day) {
        Mission[] options = Mission.values();
        int start = Math.floorMod(day, options.length);
        return new Mission[] {options[start], options[(start + 2) % options.length],
                options[(start + 4) % options.length]};
    }

    int missionCount(int day, Mission mission) { return get(missionKey(day, mission)); }
    boolean claimed(int day, Mission mission) { return get("claim." + missionKey(day, mission)) > 0; }

    boolean claim(int day, Mission mission) {
        boolean offered = false;
        for (Mission option : missions(day)) if (option == mission) offered = true;
        if (!offered || claimed(day, mission) || missionCount(day, mission) < mission.goal) return false;
        values.put("claim." + missionKey(day, mission), 1);
        add("coins", mission.reward);
        persist();
        return true;
    }

    void recordEscape(int day) {
        add("escapes", 1);
        advance(day, Mission.ARROWS);
        awardAchievement(Achievement.HUNTER);
        persist();
    }

    Result complete(Mode mode, int level, int challengeDay, int today, int mistakes, int hints, int seconds) {
        int balance = coins();
        int previousTier = mode == Mode.CLASSIC ? rewardTier() : -1;
        int stars = mistakes + hints == 0 ? 3 : mistakes + hints == 1 ? 2 : 1;
        String bestKey = "best." + mode.name() + "." + (mode == Mode.DAILY ? challengeDay : level);
        int previousBest = get(bestKey);
        int time = Math.max(1, seconds);
        boolean best = previousBest == 0 || time < previousBest;
        if (best) values.put(bestKey, time);
        if (time <= 10) values.put("speed", 1);
        advance(today, Mission.LEVELS);
        if (mistakes == 0) advance(today, Mission.CLEAN);
        if (hints == 0) advance(today, Mission.NO_HINT);
        if (mode == Mode.DAILY) {
            if (!dailyDone(challengeDay)) {
                values.put("daily." + challengeDay, 1);
                add("coins", DAILY_REWARD);
                if (challengeDay == today) advance(today, Mission.DAILY);
                int streak = streak(challengeDay);
                if (streakEnabled() && streak > 0 && streak % 7 == 0
                        && get("streak.reward." + challengeDay) == 0) {
                    values.put("streak.reward." + challengeDay, 1);
                    add("coins", 70);
                }
            }
        } else {
            String ratingKey = (mode == Mode.CLASSIC ? "stars." : "rating." + mode.name() + ".") + level;
            int oldRating = get(ratingKey);
            int oldReward = oldRating == 0 ? 0 : oldRating == 3 ? 30 : 20;
            int reward = stars == 3 ? 30 : 20;
            if (reward > oldReward) add("coins", reward - oldReward);
            values.put(ratingKey, Math.max(oldRating, stars));
            if (mode == Mode.CLASSIC && level == unlocked()) {
                int next = level;
                while (next < Puzzle.CLASSIC_LEVEL_COUNT && stars(next) > 0) next++;
                values.put("unlocked", Math.max(next, get("unlocked")));
            }
            if (mode == Mode.ENDLESS) values.put("endless", Math.max(endlessStage(),
                    level == Integer.MAX_VALUE ? level : level + 1));
        }
        String achievements = awardAchievements();
        int tier = mode == Mode.CLASSIC ? rewardTier() : -1;
        if (tier > previousTier) {
            StringBuilder rewards = new StringBuilder(achievements);
            if (tier < GameStyle.ALL.length && !themeOwned(tier, previousTier)) {
                if (rewards.length() > 0) rewards.append(", ");
                rewards.append(GameStyle.ALL[tier].name);
            }
            if (tier <= SKIN_REWARDS.length && !skinOwned(SKIN_REWARDS[tier - 1], previousTier)) {
                if (rewards.length() > 0) rewards.append(", ");
                rewards.append(SKIN_REWARDS[tier - 1].label);
            }
            achievements = rewards.toString();
        }
        persist();
        return new Result(stars, coins() - balance, best ? time : previousBest, best, achievements);
    }

    boolean buyPower(Power power) {
        if (coins() < power.cost) return false;
        values.put("coins", coins() - power.cost);
        add("stock." + power.name(), 1);
        persist();
        return true;
    }

    boolean usePower(Power power) {
        int stock = stock(power);
        if (stock == 0) return false;
        values.put("stock." + power.name(), stock - 1);
        persist();
        return true;
    }

    static int recoveryCost(int health) {
        return switch (health) {
            case 1 -> 50;
            case 3 -> 150;
            default -> 0;
        };
    }

    boolean buyRecovery(int currentLives, int health) {
        int cost = recoveryCost(health);
        if (currentLives != 0 || cost == 0 || coins() < cost) return false;
        values.put("coins", coins() - cost);
        persist();
        return true;
    }

    boolean useOrBuyPower(Power power) {
        if (usePower(power)) return true;
        if (coins() < power.cost) return false;
        values.put("coins", coins() - power.cost);
        persist();
        return true;
    }

    boolean unlock(String item, int index, int cost) {
        if (cost <= 0 || coins() < cost || itemOwned(item, index)) return false;
        values.put("coins", coins() - cost);
        values.put(item + "." + index, 1);
        awardAchievements();
        persist();
        return true;
    }

    boolean achieved(Achievement achievement) { return get("achievement." + achievement.name()) > 0; }

    int achievementCount(Achievement achievement) {
        switch (achievement) {
            case FIRST: return classicCompleted(1) ? 1 : 0;
            case MASTER:
            case LEGEND:
            case CAMPAIGN: return ratedLevels(false);
            case PERFECT: return ratedLevels(true);
            case SPEED: return get("speed");
            case DAILY: return completedDays();
            case HUNTER: return get("escapes");
            case STARS:
            case ALL_STARS:
            case PERFECT_CAMPAIGN: return totalStars();
            case THEMES:
                int count = 0;
                int tier = rewardTier();
                for (int i = 0; i < GameStyle.ALL.length; i++) if (themeOwned(i, tier)) count++;
                return count;
            default: throw new AssertionError(achievement);
        }
    }

    private int ratedLevels(boolean perfect) {
        int count = 0;
        for (int level = 1; level <= Puzzle.CLASSIC_LEVEL_COUNT; level++) {
            if (perfect ? stars(level) == 3 : classicCompleted(level)) count++;
        }
        return count;
    }

    private String awardAchievements() {
        StringBuilder unlocked = new StringBuilder();
        for (Achievement achievement : Achievement.values()) {
            if (!awardAchievement(achievement)) continue;
            if (unlocked.length() != 0) unlocked.append(", ");
            unlocked.append(achievement.title);
        }
        return unlocked.toString();
    }

    private boolean awardAchievement(Achievement achievement) {
        if (achieved(achievement) || achievementCount(achievement) < achievement.goal) return false;
        values.put("achievement." + achievement.name(), 1);
        add("coins", achievement.reward);
        return true;
    }

    private static String missionKey(int day, Mission mission) { return "mission." + day + "." + mission.name(); }

    private void advance(int day, Mission mission) {
        String key = missionKey(day, mission);
        if (get(key) < mission.goal) add(key, 1);
    }

    private int get(String key) { return values.getOrDefault(key, 0); }

    private void add(String key, int amount) {
        values.put(key, (int) Math.min(Integer.MAX_VALUE, (long) get(key) + amount));
    }

    private void persist() {
        StringBuilder snapshot = new StringBuilder();
        for (Map.Entry<String, Integer> entry : values.entrySet()) {
            if (entry.getValue() > 0) snapshot.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        save.accept(snapshot.toString());
    }
}
