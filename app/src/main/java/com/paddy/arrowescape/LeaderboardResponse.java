package com.paddy.arrowescape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

record LeaderboardResponse(int totalPlayers, List<LeaderboardPlayer> podium,
                           List<LeaderboardPlayer> remaining, LeaderboardPlayer myRank) {
    static LeaderboardResponse parse(JSONObject json) throws JSONException {
        if (!json.getBoolean("success")) throw new JSONException("Leaderboard request rejected");
        int total = json.getInt("totalPlayers");
        if (total < 0) throw new JSONException("Invalid player count");
        List<LeaderboardPlayer> podium = new ArrayList<>();
        List<LeaderboardPlayer> remaining = new ArrayList<>();
        Set<Integer> ranks = new HashSet<>();
        JSONArray topThree = json.getJSONArray("topThree");
        if (topThree.length() > 3) throw new JSONException("Invalid podium");
        read(topThree, total, ranks, podium);
        read(json.getJSONArray("leaderboard"), total, ranks, remaining);
        podium.sort(java.util.Comparator.comparingInt(LeaderboardPlayer::rank));
        remaining.sort(java.util.Comparator.comparingInt(LeaderboardPlayer::rank));
        JSONObject own = json.isNull("myRank") ? null : json.getJSONObject("myRank");
        LeaderboardPlayer player = own == null ? null : LeaderboardPlayer.parse(own);
        if (player != null && player.rank() > total) {
            throw new JSONException("Invalid current player rank");
        }
        return new LeaderboardResponse(total, java.util.Collections.unmodifiableList(podium),
                java.util.Collections.unmodifiableList(remaining), player);
    }

    JSONObject cacheJson() throws JSONException {
        JSONArray top = new JSONArray();
        JSONArray list = new JSONArray();
        for (LeaderboardPlayer player : podium) top.put(player.toJson());
        for (LeaderboardPlayer player : remaining) list.put(player.toJson());
        return new JSONObject().put("success", true).put("totalPlayers", totalPlayers)
                .put("topThree", top).put("leaderboard", list)
                .put("myRank", myRank == null ? JSONObject.NULL : myRank.toJson());
    }

    private static void read(JSONArray items, int total, Set<Integer> ranks,
                             List<LeaderboardPlayer> destination)
            throws JSONException {
        for (int i = 0; i < items.length(); i++) {
            LeaderboardPlayer item = LeaderboardPlayer.parse(items.getJSONObject(i));
            if (item.rank() > total) throw new JSONException("Invalid rank");
            if (ranks.add(item.rank())) destination.add(item);
        }
    }
}
