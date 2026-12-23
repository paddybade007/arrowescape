package com.paddy.ropeescape.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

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
            assertEquals(5 + i / 125, game.getRopes().size());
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
    public void slotShapesRepeatAndPreserveCampaignSlots() {
        LevelManager game = new LevelManager(levels);
        for (int level = 1; level <= levels.length; level++) {
            game.loadLevel(level);
            int[] layout = levels[level - 1];
            var slots = game.getBoardSlots();
            assertEquals(layout[0] * layout[1], slots.size());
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
                assertSame(slots.get(layout[3 + 2 * i]), game.getRopes().get(i).startAnchor.currentSlot);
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
    public void emptySlotsFixedPegsAndCrossingsGrowAtTierBoundaries() {
        int holes = 0, pegs = 0, crossings = 0;
        for (int i = 0; i < levels.length; i++) {
            int[] row = levels[i];
            int empty = row[0] * row[1] - (row.length - 3);
            int fixed = Integer.bitCount(row[2]);
            int edges = 0;
            for (int j = 3; j < row.length; j += 2) {
                for (int k = 3; k < j; k += 2) {
                    int a = row[j], b = row[j + 1], c = row[k], d = row[k + 1];
                    if (oppositeSides(row[1], a, b, c, d) && oppositeSides(row[1], c, d, a, b)) edges++;
                }
            }
            int growth = i % 125 == 0 ? 1 : 0;
            assertTrue("Level " + (i + 1), empty >= holes + growth
                    && fixed >= pegs + growth && edges >= crossings + growth);
            holes = empty;
            pegs = fixed;
            crossings = edges;
        }
    }

    private static boolean oppositeSides(int width, int a, int b, int c, int d) {
        int dx = b % width - a % width, dy = b / width - a / width;
        int first = dx * (c / width - a / width) - dy * (c % width - a % width);
        int second = dx * (d / width - a / width) - dy * (d % width - a % width);
        return first * second < 0;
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
