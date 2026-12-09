package com.paddy.arrowescape;

import java.util.Arrays;

final class LevelValidator {
    record Geometry(int[] owners, int activeCount, int bends, int[] lengths) {}

    static Geometry geometry(LevelDefinition level) {
        LevelConfig config = level.config();
        boolean[] active = ShapeMaskGenerator.cells(config);
        int[] owners = new int[active.length];
        Arrays.fill(owners, -1);
        int bends = 0;
        int[] lengths = new int[4];
        for (int i = 0; i < level.arrows().size(); i++) {
            LevelDefinition.ArrowData arrow = level.arrows().get(i);
            require(arrow.cells().length > 0 && Math.abs(arrow.dx()) + Math.abs(arrow.dy()) == 1
                    && arrow.color() >= 0 && arrow.color() < 8, "Invalid arrow");
            lengths[Puzzle.lengthGroup(arrow.cells().length)]++;
            int prevDx = -arrow.dx(), prevDy = -arrow.dy();
            for (int j = 0; j < arrow.cells().length; j++) {
                int cell = arrow.cells()[j];
                require(cell >= 0 && cell < active.length && active[cell] && owners[cell] == -1,
                        "Overlap or inactive cell");
                owners[cell] = i;
                if (j == 0) continue;
                int previous = arrow.cells()[j - 1];
                int dx = cell % config.columns() - previous % config.columns();
                int dy = cell / config.columns() - previous / config.columns();
                require(Math.abs(dx) + Math.abs(dy) == 1, "Noncontiguous path");
                if (j == 1) require(dx == prevDx && dy == prevDy, "Head points into its body");
                if (dx != prevDx || dy != prevDy) bends++;
                prevDx = dx;
                prevDy = dy;
            }
        }
        int activeCount = 0;
        for (int i = 0; i < active.length; i++) {
            require(active[i] == (owners[i] >= 0), "Mask coverage mismatch");
            if (active[i]) activeCount++;
        }
        require(activeCount > 0, "Empty board");
        return new Geometry(owners, activeCount, bends, lengths);
    }

    static void verifyGameplay(LevelDefinition definition) {
        Puzzle puzzle = new Puzzle(definition);
        require(definition.solution().length == puzzle.arrows.size(), "Incomplete solution");
        for (int index : definition.solution()) {
            Puzzle.Arrow arrow = puzzle.arrows.get(index);
            require(!arrow.gone && puzzle.clear(arrow), "Stored move disagrees with gameplay");
            arrow.gone = true;
        }
        require(puzzle.remaining() == 0, "Solution left arrows");
    }

    static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalStateException(reason);
    }
}
