package com.paddy.ropeescape.leaderboard;

import com.paddy.ropeescape.data.GamePreferences.RankingProgress;

/** Immutable local snapshot. Credentials are never part of screen state. */
final class PlayerProfile {
    static boolean isLegacyId(String id) {
        return id.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    }

    static boolean isDeviceId(String value) {
        return value != null && value.matches("[0-9a-f]{1,16}") && !value.matches("0+");
    }

    final String deviceId;
    final String username;
    final int levelsCompleted;
    final boolean registered;
    final boolean namePending;
    final boolean progressPending;
    final RankingProgress ranking;

    PlayerProfile(String deviceId, String username, int levelsCompleted, boolean registered,
                  boolean namePending, boolean progressPending) {
        this(deviceId, username, levelsCompleted, registered, namePending, progressPending, null);
    }

    PlayerProfile(String deviceId, String username, int levelsCompleted, boolean registered,
                  boolean namePending, boolean progressPending,
                  RankingProgress ranking) {
        this.ranking = ranking;
        this.deviceId = deviceId;
        this.username = username;
        this.levelsCompleted = levelsCompleted;
        this.registered = registered;
        this.namePending = namePending;
        this.progressPending = progressPending;
    }

    String detectedUsername(LeaderboardResponse rankings) {
        if (registered || !Username.isGenerated(username) || rankings == null
                || rankings.myRank == null) return null;
        return rankings.myRank.username;
    }

    boolean needsSync() {
        return !registered || namePending || progressPending;
    }
}
