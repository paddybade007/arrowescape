package com.paddy.ropeescape.leaderboard;

import com.google.gson.JsonObject;

final class LeaderboardPlayer {
    final int rank;
    final String playerId;
    final String username;
    final int levelsCompleted;
    final int bestLevel;
    final long bestTimeMs;

    LeaderboardPlayer(int rank, String playerId, String username, int levelsCompleted,
                      int bestLevel, long bestTimeMs) {
        this.rank = rank;
        this.playerId = playerId;
        this.username = username;
        this.levelsCompleted = levelsCompleted;
        this.bestLevel = bestLevel;
        this.bestTimeMs = bestTimeMs;
    }

    String avatarSeed() {
        return playerId.isEmpty() ? username : playerId;
    }

    JsonObject publicFields() {
        JsonObject item = new JsonObject();
        item.addProperty("rank", rank);
        if (!playerId.isEmpty()) item.addProperty("playerId", playerId);
        item.addProperty("username", username);
        item.addProperty("levelsCompleted", levelsCompleted);
        item.addProperty("bestLevel", bestLevel);
        item.addProperty("bestTimeMs", bestTimeMs);
        return item;
    }
}
