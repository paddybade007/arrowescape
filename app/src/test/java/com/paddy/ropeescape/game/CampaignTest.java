package com.paddy.ropeescape.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.paddy.ropeescape.physics.Vector3;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

public class CampaignTest {
    private static int[][] levels;

    @BeforeClass
    public static void readCampaign() throws IOException {
        try (Reader reader = Files.newBufferedReader(Path.of("src/main/assets/levels.json"))) {
            levels = new Gson().fromJson(reader, int[][].class);
        }
    }

    @Test
    public void allLevelsLoadInOrderAndLastLevelDoesNotWrap() {
        assertEquals(1000, levels.length);
        assertEquals(LevelManager.FINAL_LEVEL, levels.length);
        LevelManager game = new LevelManager(levels);
        int[] menu = game.getLevelNumbers();
        assertEquals(levels.length, menu.length);
        game.loadLevel(1);
        for (int i = 0; i < levels.length; i++) {
            assertEquals(i + 1, menu[i]);
            assertEquals(menu[i], game.getCurrentLevelNumber());
            assertEquals(0, game.getMoveCount());
            assertTrue(game.isLevelActive());
            assertEquals((levels[i].length - 3) / 2, game.getRopes().size());
            assertEquals(game.getRopes().size() * 2, game.getAnchors().size());
            for (Anchor anchor : game.getAnchors()) {
                assertSame(anchor, anchor.currentSlot.currentAnchor);
                if (!anchor.isFixed()) assertSame(anchor, game.findHitAnchor(anchor.worldPos));
            }
            game.loadNextLevel();
        }
        assertEquals(LevelManager.FINAL_LEVEL, game.getCurrentLevelNumber());
    }

    @Test
    public void everyRopeStartsCrossedOnItsShapedBoard() {
        LevelManager game = new LevelManager(levels);
        for (int level = 1; level <= levels.length; level++) {
            game.loadLevel(level);
            float spacing = game.getSlotRadius() * 2.5f;
            float epsilon = 1e-4f * spacing * spacing;
            for (Rope rope : game.getRopes()) {
                Vector3 a = rope.startAnchor.currentSlot.worldPos;
                Vector3 b = rope.endAnchor.currentSlot.worldPos;
                boolean crossed = false;
                for (Rope other : game.getRopes()) {
                    if (rope == other) continue;
                    Vector3 c = other.startAnchor.currentSlot.worldPos;
                    Vector3 d = other.endAnchor.currentSlot.worldPos;
                    if (oppositeSides(side(a, b, c), side(a, b, d), epsilon)
                            && oppositeSides(side(c, d, a), side(c, d, b), epsilon)) {
                        crossed = true;
                        break;
                    }
                }
                assertTrue("Level " + level + ": " + rope.id + " starts clear", crossed);
            }
        }
    }

    @Test
    public void levelElevenStartsTangledAfterPhysicsSettles() {
        LevelManager game = new LevelManager(levels);
        game.loadLevel(11);
        advanceOneSecond(game);

        assertEquals(0, game.getMoveCount());
        assertEquals(game.getRopes().size(), new UntangleDetector().findTangledRopes(game.getRopes()).size());
    }

    private static boolean oppositeSides(float first, float second, float epsilon) {
        return (first > epsilon && second < -epsilon) || (second > epsilon && first < -epsilon);
    }

    private static float side(Vector3 a, Vector3 b, Vector3 point) {
        return (b.x - a.x) * (point.y - a.y) - (b.y - a.y) * (point.x - a.x);
    }

    @Test
    public void slotShapesRepeatAndPreserveCampaignSlots() {
        LevelManager game = new LevelManager(levels);
        for (int level = 1; level <= levels.length; level++) {
            game.loadLevel(level);
            int[] layout = levels[level - 1];
            var slots = game.getBoardSlots();
            assertEquals(layout.length - 3 - layout[2], slots.size());
            float minSpacing = game.getSlotRadius() * 2.49f;
            for (int i = 0; i < slots.size(); i++) {
                BoardSlot slot = slots.get(i);
                assertEquals(i / layout[1], slot.row);
                assertEquals(i % layout[1], slot.col);
                for (int j = 0; j < i; j++) {
                    assertTrue(slot.worldPos.distanceSquared(slots.get(j).worldPos)
                            >= minSpacing * minSpacing);
                }
            }
            for (int i = 0; i < game.getRopes().size(); i++) {
                int start = layout[3 + 2 * i];
                assertSame(slots.get(start < 0 ? ~start : start), game.getRopes().get(i).startAnchor.currentSlot);
                assertEquals(start < 0, game.getRopes().get(i).startAnchor.isFixed());
                assertSame(slots.get(layout[4 + 2 * i]), game.getRopes().get(i).endAnchor.currentSlot);
            }
        }

        int[][] rowCounts = {
                {2, 5, 6, 5, 2}, {4, 4, 4, 4, 4}, {4, 4, 4, 4, 4},
                {3, 4, 6, 4, 3}, {1, 4, 6, 5, 4}, {1, 2, 4, 6, 7}
        };
        for (int level = 1; level <= 12; level++) {
            var slots = SlotLayout.create(level, 5, 4, 1f);
            int row = 0;
            int offset = 0;
            while (offset < slots.size()) {
                float y = slots.get(offset).worldPos.y;
                int end = offset + 1;
                while (end < slots.size() && slots.get(end).worldPos.y == y) end++;
                assertEquals("Level " + level + ", row " + row,
                        rowCounts[(level - 1) % 6][row++], end - offset);
                offset = end;
            }
            assertEquals(5, row);
        }
    }

    @Test
    public void campaignFollowsPublishedCountsWithoutSuddenJumps() {
        int[] milestones = {1, 10, 50, 100, 250, 500, 750, 1000};
        int[] ropes = {5, 7, 12, 16, 22, 30, 40, 50};
        int[] holes = {2, 4, 7, 10, 15, 20, 25, 35};
        for (int i = 0; i < milestones.length; i++) {
            int[] board = levels[milestones[i] - 1];
            assertEquals(ropes[i], (board.length - 3) / 2);
            assertEquals(holes[i], -board[2]);
        }
        for (int i = 1; i < levels.length; i++) {
            int growth = levels[i].length - levels[i - 1].length;
            assertTrue(growth == 0 || growth == 2);
            int addedSlots = levels[i - 1][2] - levels[i][2];
            assertTrue(addedSlots == 0 || addedSlots == 1);
        }
    }

    @Test
    public void restartRestoresTheSameBoardAndClearsTheDrag() {
        LevelManager game = new LevelManager(levels);
        game.loadLevel(501);
        Anchor pin = game.getRopes().get(0).endAnchor;
        game.setDraggedAnchor(pin);
        assertSame(pin, game.getDraggedAnchor());
        game.restartCurrentLevel();
        assertEquals(501, game.getCurrentLevelNumber());
        assertEquals(0, game.getMoveCount());
        assertSame(null, game.getDraggedAnchor());
        assertSame(game.getBoardSlots().get(levels[500][4]), game.getRopes().get(0).endAnchor.currentSlot);
    }

    @Test
    public void countdownWaitsForFirstDragAndResetsOnRestart() {
        LevelManager game = new LevelManager(levels);
        game.loadLevel(1);
        int fullTime = game.getTimerSeconds();
        assertEquals(0, game.getDisplayedTimerSeconds());
        game.startFirstMove(); // No anchor has been picked up.
        advanceOneSecond(game);
        assertEquals(fullTime, game.getTimerSeconds());
        assertEquals(0, game.getDisplayedTimerSeconds());

        game.setDraggedAnchor(game.getRopes().get(0).endAnchor);
        advanceOneSecond(game);
        assertEquals(fullTime, game.getTimerSeconds());
        assertEquals(0, game.getDisplayedTimerSeconds());

        game.startFirstMove();
        assertEquals(fullTime, game.getDisplayedTimerSeconds());
        advanceOneSecond(game);
        assertEquals(fullTime - 1, game.getTimerSeconds());
        assertEquals(fullTime - 1, game.getDisplayedTimerSeconds());

        game.cancelDraggedAnchor();
        advanceOneSecond(game);
        assertEquals(fullTime - 2, game.getTimerSeconds());

        game.restartCurrentLevel();
        advanceOneSecond(game);
        assertEquals(fullTime, game.getTimerSeconds());
        assertEquals(0, game.getDisplayedTimerSeconds());
    }

    @Test
    public void enablingTimerDoesNotStartItBeforeTheFirstDrag() {
        LevelManager game = new LevelManager(levels);
        game.setTimerEnabled(false);
        game.loadLevel(1);
        int fullTime = game.getTimerSeconds();

        game.setTimerEnabled(true);
        advanceOneSecond(game);
        assertEquals(fullTime, game.getTimerSeconds());

        game.setTimerEnabled(false);
        game.setDraggedAnchor(game.getRopes().get(0).endAnchor);
        game.startFirstMove();
        advanceOneSecond(game);
        assertEquals(fullTime, game.getTimerSeconds());

        game.setTimerEnabled(true);
        advanceOneSecond(game);
        assertEquals(fullTime - 1, game.getTimerSeconds());
    }

    private static void advanceOneSecond(LevelManager game) {
        for (int frame = 0; frame < 61; frame++) game.update(1f / 60f);
    }

}
