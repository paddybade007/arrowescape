package com.paddy.arrowescape;

import java.util.Arrays;

final class LevelFingerprint {
    /** Canonical form across eight rotations/reflections, with colors and padding removed. */
    static String canonical(LevelDefinition level) {
        String best = null;
        for (int transform = 0; transform < 8; transform++) {
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
            for (LevelDefinition.ArrowData arrow : level.arrows()) {
                for (int cell : arrow.cells()) {
                    int x = cell % level.config().columns(), y = cell / level.config().columns();
                    minX = Math.min(minX, axis(x, y, transform, false));
                    minY = Math.min(minY, axis(x, y, transform, true));
                }
            }
            String[] paths = new String[level.arrows().size()];
            for (int i = 0; i < paths.length; i++) {
                LevelDefinition.ArrowData arrow = level.arrows().get(i);
                StringBuilder path = new StringBuilder();
                path.append(axis(arrow.dx(), arrow.dy(), transform, false)).append(',')
                        .append(axis(arrow.dx(), arrow.dy(), transform, true)).append(':');
                for (int cell : arrow.cells()) {
                    int x = cell % level.config().columns(), y = cell / level.config().columns();
                    path.append(axis(x, y, transform, false) - minX).append(',')
                            .append(axis(x, y, transform, true) - minY).append(';');
                }
                paths[i] = path.toString();
            }
            Arrays.sort(paths);
            String form = String.join("|", paths);
            if (best == null || form.compareTo(best) < 0) best = form;
        }
        return best;
    }

    private static int axis(int x, int y, int transform, boolean ordinate) {
        int value = ((transform & 4) != 0) == ordinate ? x : y;
        return (transform & (ordinate ? 2 : 1)) == 0 ? value : -value;
    }
}
