package com.paddy.arrowescape;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

public final class LeaderboardContractTest {
    @Test public void emptyAndPartialPodiums() throws JSONException {
        LeaderboardResponse empty = LeaderboardResponse.parse(
                response(0, new JSONArray(), new JSONArray(), JSONObject.NULL));
        assertEquals(0, empty.totalPlayers());
        assertNull(empty.myRank());

        JSONObject player = row(1);
        LeaderboardResponse partial = LeaderboardResponse.parse(response(1,
                new JSONArray().put(player), new JSONArray().put(player), player));
        assertEquals(1, partial.podium().size());
        assertTrue(partial.remaining().isEmpty());
        assertEquals(1, partial.myRank().rank());
    }

    @Test public void keepsCurrentRankOutsideDisplayLimitAndCachesOnlyPublicFields()
            throws JSONException {
        JSONArray top = new JSONArray();
        JSONArray list = new JSONArray();
        for (int rank = 1; rank <= 100; rank++) {
            JSONObject row = row(rank);
            if (rank <= 3) top.put(row);
            list.put(row);
        }
        LeaderboardResponse result = LeaderboardResponse.parse(response(150, top, list, row(145)));
        assertEquals(150, result.totalPlayers());
        assertEquals(3, result.podium().size());
        assertEquals(97, result.remaining().size());
        assertEquals(4, result.remaining().get(0).rank());
        assertEquals(145, result.myRank().rank());
        assertEquals(result, LeaderboardResponse.parse(result.cacheJson()));
        assertFalse(result.cacheJson().toString().contains("playerId"));
    }

    @Test(expected = JSONException.class)
    public void rejectedResponseIsNotAnEmptyLeaderboard() throws JSONException {
        LeaderboardResponse.parse(new JSONObject().put("success", false));
    }

    @Test public void restoresLevel101AndCountsOnlyNewClearsAfterRecovery() {
        String snapshot = "stars.1=2\nstars.100=3\ndaily.20261221=1\n";
        Progress game = new Progress(snapshot, 80, value -> {});
        game.restoreUnlocked(101);
        game.restoreUnlocked(50);
        assertEquals(101, game.unlocked());
        assertEquals(2, game.stars(1));
        int priorExtras = PlayerRules.nonCampaignClears(snapshot);
        assertEquals(100, PlayerRules.uniqueClears(snapshot, 100, priorExtras));
        assertEquals(102, PlayerRules.uniqueClears(
                snapshot + "stars.101=3\nbest.ZEN.101=30\ndaily.20261222=1\n", 100, priorExtras));
    }

    private static JSONObject response(int total, JSONArray top, JSONArray list, Object mine)
            throws JSONException {
        return new JSONObject().put("success", true).put("totalPlayers", total)
                .put("topThree", top).put("leaderboard", list).put("myRank", mine);
    }

    private static JSONObject row(int rank) throws JSONException {
        return new JSONObject().put("rank", rank).put("username", "Player_" + rank)
                .put("levelsCompleted", 150 - rank);
    }
}
