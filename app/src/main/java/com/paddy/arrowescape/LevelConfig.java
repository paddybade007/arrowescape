package com.paddy.arrowescape;

record LevelConfig(int level, int rows, int columns, int shape, String expansion, long seed) {
    static final int COUNT = 1000;
    private static final int[] MILESTONES = {
            0, 3, 2, 1, 5, 31, 13, 8, 32, 9, 12, 10, 33, 7, 11, 34, 14, 6, 35, 36,
            37, 30, 38, 39, 40, 4, 20, 41, 19, 23, 26, 42, 24, 22, 18, 17, 16, 15, 21, 27
    };

    static LevelConfig of(int level) {
        if (level < 1 || level > COUNT) throw new IllegalArgumentException("Campaign level " + level);
        int rows, columns;
        String expansion = "";
        if (level <= 15) {
            rows = columns = 10 + ((level - 1) / 5) * 2 + Math.min(1, ((level - 1) % 5) / 2);
        } else if (level <= 30) {
            rows = level < 18 ? 16 : level < 26 ? 17 : 19;
            columns = level < 22 ? 15 : level < 24 ? 16 : level < 28 ? 17 : 19;
            expansion = switch (level) {
                case 16 -> "Top row";
                case 18 -> "Bottom row";
                case 22 -> "Left column";
                case 24 -> "Right column";
                case 26 -> "Top and bottom rows";
                case 28 -> "Left and right columns";
                default -> "";
            };
        } else {
            int[] ends = {30, 50, 75, 100, 150, 200, 300, 400, 500, 650, 800, 1000};
            int[] sizes = {19, 22, 25, 28, 32, 36, 40, 44, 48, 52, 56, 60};
            int band = 1;
            while (level > ends[band]) band++;
            int elapsed = level - ends[band - 1];
            int duration = ends[band] - ends[band - 1];
            int growth = sizes[band] - sizes[band - 1];
            int base = sizes[band - 1];
            rows = base + (elapsed * growth + 1) / duration;
            columns = base + elapsed * growth / duration;
            int priorRows = base + ((elapsed - 1) * growth + 1) / duration;
            int priorColumns = base + (elapsed - 1) * growth / duration;
            if (rows > priorRows) expansion = rows % 2 == 0 ? "Top row" : "Bottom row";
            if (columns > priorColumns) {
                if (!expansion.isEmpty()) expansion += " + ";
                expansion += columns % 2 == 0 ? "Left column" : "Right column";
            }
        }
        int shape = Puzzle.SQUARE;
        if (level == 15) shape = 45;
        else if (level % 5 == 0) shape = MILESTONES[(level / 5 - 1) % MILESTONES.length];
        else if (level == 19 || level == 27 || level > 30 && level % 9 == 1) {
            shape = level == 27 || level % 2 == 0 ? 43 : 44;
        }
        return new LevelConfig(level, rows, columns, shape, expansion, 0x6a09e667f3bcc909L + level * 0x9e3779b97f4a7c15L);
    }
}
