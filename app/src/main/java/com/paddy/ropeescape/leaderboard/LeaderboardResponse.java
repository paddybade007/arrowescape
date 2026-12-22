package com.paddy.ropeescape.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

final class LeaderboardResponse {
    final int totalPlayers;
    final List<LeaderboardPlayer> topThree;
    final List<LeaderboardPlayer> remaining;
    final LeaderboardPlayer myRank;
    final LeaderboardResponse weekly;
    final LeaderboardResponse friends;
    final long weekStart;
    final String friendsKey;

    private LeaderboardResponse(int total, List<LeaderboardPlayer> podium,
                                List<LeaderboardPlayer> rows, LeaderboardPlayer mine,
                                LeaderboardResponse weekly, LeaderboardResponse friends,
                                long weekStart, String friendsKey) {
        this.weekly = weekly;
        this.friends = friends;
        this.weekStart = weekStart;
        this.friendsKey = friendsKey;
        totalPlayers = total;
        topThree = Collections.unmodifiableList(podium);
        remaining = Collections.unmodifiableList(rows);
        myRank = mine;
    }

    static LeaderboardResponse parse(JsonObject json) throws ApiFailure {
        return parseBoard(json, true);
    }

    private static LeaderboardResponse parseBoard(JsonObject json, boolean root) throws ApiFailure {
        int total = number(json.get("totalPlayers"));
        boolean legacyGlobal = root && !json.has("weekly") && !json.has("friends");
        List<LeaderboardPlayer> ranked = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<String> legacyEntries = new HashSet<>();
        for (String key : new String[]{"topThree", "leaderboard"}) {
            if (!json.has(key) || !json.get(key).isJsonArray()) throw ApiFailure.invalid();
            for (JsonElement item : json.getAsJsonArray(key)) {
                LeaderboardPlayer player = player(item, total, legacyGlobal);
                if (player.rank > 100) continue;
                boolean firstAppearance = player.playerId.isEmpty()
                        ? legacyEntries.add(player.rank + ":" + player.username.toLowerCase(Locale.ROOT))
                        : ids.add(player.playerId);
                if (firstAppearance) ranked.add(player);
            }
        }
        if (total > 0 && ranked.isEmpty()) throw ApiFailure.invalid();
        ranked.sort(Comparator.comparingInt(player -> player.rank));
        List<LeaderboardPlayer> podium = new ArrayList<>(3);
        List<LeaderboardPlayer> rows = new ArrayList<>();
        Set<Integer> podiumRanks = new HashSet<>();
        for (LeaderboardPlayer player : ranked) {
            (player.rank <= 3 && podiumRanks.add(player.rank) ? podium : rows).add(player);
        }
        LeaderboardPlayer mine = null;
        if (!json.has("myRank")) throw ApiFailure.invalid();
        if (!json.get("myRank").isJsonNull()) {
            mine = player(json.get("myRank"), total, legacyGlobal);
        }
        LeaderboardResponse weekly = null;
        LeaderboardResponse friends = null;
        long week = 0;
        String friendsKey = "";
        if (root) {
            weekly = scopedBoard(json.get("weekly"));
            friends = scopedBoard(json.get("friends"));
            if (weekly != null) week = nonnegativeLong(json.get("weekStart"));
            if (friends != null) friendsKey = string(json.get("friendsKey"));
        }
        return new LeaderboardResponse(total, podium, rows, mine, weekly, friends, week, friendsKey);
    }

    private static LeaderboardResponse scopedBoard(JsonElement value) throws ApiFailure {
        if (value == null) return null;
        if (!value.isJsonObject()) throw ApiFailure.invalid();
        return parseBoard(value.getAsJsonObject(), false);
    }

    private static LeaderboardPlayer player(JsonElement value, int total, boolean legacyGlobal)
            throws ApiFailure {
        if (!value.isJsonObject()) throw ApiFailure.invalid();
        JsonObject item = value.getAsJsonObject();
        int rank = number(item.get("rank"));
        int levels = number(item.get("levelsCompleted"));
        String id = legacyGlobal && !item.has("playerId") ? "" : string(item.get("playerId"));
        String name = string(item.get("username"));
        if (rank < 1 || rank > total || (!legacyGlobal && id.isEmpty()) || id.length() > 128
                || Username.isEmpty(name)) throw ApiFailure.invalid();
        int bestLevel = item.has("bestLevel") ? number(item.get("bestLevel")) : levels;
        long bestTimeMs = item.has("bestTimeMs") ? nonnegativeLong(item.get("bestTimeMs")) : 0;
        if (bestTimeMs > 604800000L) throw ApiFailure.invalid();
        return new LeaderboardPlayer(rank, id, name, levels, bestLevel, bestTimeMs);
    }

    private static long nonnegativeLong(JsonElement value) throws ApiFailure {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw ApiFailure.invalid();
        }
        try {
            long number = value.getAsBigDecimal().longValueExact();
            if (number < 0) throw ApiFailure.invalid();
            return number;
        } catch (ArithmeticException | NumberFormatException invalid) {
            throw ApiFailure.invalid();
        }
    }

    private static int number(JsonElement value) throws ApiFailure {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw ApiFailure.invalid();
        }
        try {
            int number = Integer.parseInt(value.getAsString());
            if (number < 0) throw ApiFailure.invalid();
            return number;
        } catch (NumberFormatException invalid) {
            throw ApiFailure.invalid();
        }
    }

    static String string(JsonElement value) throws ApiFailure {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw ApiFailure.invalid();
        }
        return value.getAsString();
    }

    // Do not blindly persist the wire response. Only public display fields enter the cache.
    String toCache() {
        JsonObject json = publicBoard();
        json.addProperty("success", true);
        if (weekly != null) {
            json.add("weekly", weekly.publicBoard());
            json.addProperty("weekStart", weekStart);
        }
        if (friends != null) {
            json.add("friends", friends.publicBoard());
            json.addProperty("friendsKey", friendsKey);
        }
        return json.toString();
    }

    private JsonObject publicBoard() {
        JsonObject json = new JsonObject();
        json.addProperty("totalPlayers", totalPlayers);
        JsonArray podium = new JsonArray();
        JsonArray rows = new JsonArray();
        for (LeaderboardPlayer player : topThree) podium.add(player.publicFields());
        for (LeaderboardPlayer player : remaining) rows.add(player.publicFields());
        json.add("topThree", podium);
        json.add("leaderboard", rows);
        json.add("myRank", myRank == null ? null : myRank.publicFields());
        return json;
    }
}
