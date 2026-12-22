package com.paddy.ropeescape.leaderboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.IOException;

public class LeaderboardResponseTest {
    @Test
    public void readsAndCachesLegacyRankingsWithTiedPlayersAndNoIds() throws IOException {
        LeaderboardResponse board = LeaderboardResponse.parse(LeaderboardApiService.decode("""
                {
                  "success": true,
                  "totalPlayers": 3,
                  "topThree": [
                    {"rank": 1, "username": "RopeOne", "levelsCompleted": 7},
                    {"rank": 1, "username": "RopeTwo", "levelsCompleted": 7},
                    {"rank": 3, "username": "RopeOne", "levelsCompleted": 5}
                  ],
                  "leaderboard": [
                    {"rank": 1, "username": "RopeOne", "levelsCompleted": 7},
                    {"rank": 1, "username": "RopeTwo", "levelsCompleted": 7},
                    {"rank": 3, "username": "RopeOne", "levelsCompleted": 5}
                  ],
                  "myRank": null
                }
                """));

        assertEquals(3, board.totalPlayers);
        assertEquals("RopeOne", board.topThree.get(0).username);
        assertEquals("RopeTwo", board.remaining.get(0).username);
        assertEquals(1, board.remaining.get(0).rank);
        assertEquals(2, board.topThree.size());
        assertEquals(3, board.topThree.get(1).rank);
        assertEquals(1, board.remaining.size());
        assertEquals("", board.topThree.get(0).playerId);
        assertNull(board.weekly);
        assertNull(board.friends);

        LeaderboardResponse cached = LeaderboardResponse.parse(LeaderboardApiService.decode(board.toCache()));
        assertEquals("RopeTwo", cached.remaining.get(0).username);
        assertEquals("", cached.remaining.get(0).playerId);
    }

    @Test
    public void showsDetectedNameForAnUnregisteredPlaceholderWithoutChangingProfile() throws IOException {
        LeaderboardResponse response = LeaderboardResponse.parse(LeaderboardApiService.decode("""
                {
                  "success": true,
                  "totalPlayers": 1,
                  "topThree": [{"rank": 1, "username": "Old Player", "levelsCompleted": 7}],
                  "leaderboard": [],
                  "myRank": {"rank": 1, "username": "Old Player", "levelsCompleted": 7}
                }
                """));
        LeaderboardResponse cached = LeaderboardResponse.parse(LeaderboardApiService.decode(response.toCache()));
        PlayerProfile fresh = new PlayerProfile("1234", "RopePlayer12345", 0, false, true, false);
        assertEquals("Old Player", fresh.detectedUsername(cached));
        assertEquals("RopePlayer12345", fresh.username);
        assertEquals(0, fresh.levelsCompleted);
        assertNull(fresh.detectedUsername(null));

        PlayerProfile restored = new PlayerProfile("1234", "Real Name", 7, false, true, false);
        assertNull(restored.detectedUsername(cached));
        PlayerProfile registered = new PlayerProfile("1234", "RopePlayer12345", 7, true, false, false);
        assertNull(registered.detectedUsername(cached));
    }

    @Test
    public void requiresIdsForRankingsWithScopes() throws IOException {
        var json = LeaderboardApiService.decode("""
                {
                  "success": true,
                  "totalPlayers": 1,
                  "topThree": [{"rank": 1, "username": "RopeOne", "levelsCompleted": 7}],
                  "leaderboard": [],
                  "myRank": null,
                  "weekly": {"totalPlayers": 0, "topThree": [], "leaderboard": [], "myRank": null},
                  "weekStart": 0
                }
                """);

        assertThrows(ApiFailure.class, () -> LeaderboardResponse.parse(json));
    }
}
