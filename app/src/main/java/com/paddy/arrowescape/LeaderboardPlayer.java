package com.paddy.arrowescape;

import org.json.JSONException;
import org.json.JSONObject;

record LeaderboardPlayer(int rank, String username, int levelsCompleted) {
    JSONObject toJson() throws JSONException {
        return new JSONObject().put("rank", rank).put("username", username)
                .put("levelsCompleted", levelsCompleted);
    }

    static LeaderboardPlayer parse(JSONObject item) throws JSONException {
        LeaderboardPlayer player = new LeaderboardPlayer(item.getInt("rank"),
                item.getString("username"), item.getInt("levelsCompleted"));
        if (player.rank <= 0 || player.levelsCompleted < 0
                || PlayerRules.nameError(player.username) != null) throw new JSONException("Invalid player");
        return player;
    }
}
