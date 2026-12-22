package com.paddy.ropeescape.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class SlotLayout {
    private enum Shape { CIRCLE, SQUARE, RECTANGLE, HEXAGON, PENTAGON, TRIANGLE }

    private static final Shape[] CYCLE = Shape.values();

    static List<BoardSlot> create(int level, int rows, int columns, float spacing) {
        return create(level, rows, columns, spacing, rows * columns);
    }

    static List<BoardSlot> create(int level, int rows, int columns, float spacing, int total) {
        Shape shape = CYCLE[Math.floorMod(level - 1, CYCLE.length)];
        int[] counts = slotsPerRow(shape, rows, total);
        int widest = columns;
        for (int count : counts) widest = Math.max(widest, count);

        float width = (widest - 1) * spacing;
        float height = (rows - 1) * spacing;
        switch (shape) {
            case CIRCLE, SQUARE -> width = height = Math.max(width, height);
            case RECTANGLE -> height = Math.max(height, 1.25f * width);
            case HEXAGON -> height = Math.max(height, 1.10f * width);
            case PENTAGON, TRIANGLE -> height = Math.max(height, 0.90f * width);
        }
        float stepX = width / Math.max(1, widest - 1);
        float stepY = height / Math.max(1, rows - 1);

        List<BoardSlot> slots = new ArrayList<>(rows * columns);
        for (int row = 0; row < rows; row++) {
            float y = ((rows - 1) * 0.5f - row) * stepY;
            for (int col = 0; col < counts[row]; col++) {
                // Campaign endpoint indices still address the same slot IDs.
                int index = slots.size();
                BoardSlot slot = new BoardSlot(index / columns, index % columns);
                float x = (col - (counts[row] - 1) * 0.5f) * stepX;
                slot.setWorldPos(x, y, 0f);
                slots.add(slot);
            }
        }
        return slots;
    }

    private static int[] slotsPerRow(Shape shape, int rows, int total) {
        int[] counts = new int[rows];
        if (shape == Shape.SQUARE || shape == Shape.RECTANGLE) {
            Arrays.fill(counts, total / rows);
            for (int row = 0; row < total % rows; row++) counts[row]++;
            return counts;
        }

        float[] weight = new float[rows];
        for (int row = 0; row < rows; row++) {
            float t = row / (float) Math.max(1, rows - 1);
            float fromCenter = Math.abs(2f * t - 1f);
            weight[row] = switch (shape) {
                case CIRCLE -> (float) Math.sqrt(1f - 0.85f * fromCenter * fromCenter);
                case HEXAGON -> 1f - 0.32f * fromCenter;
                case PENTAGON -> t < 0.45f ? 0.20f + 0.80f * t / 0.45f : 1.31f - 0.68f * t;
                case TRIANGLE -> 0.08f + t;
                default -> throw new AssertionError(shape);
            };
            counts[row] = 1;
        }

        // Allocate whole rows by their relative widths, while retaining every campaign slot.
        boolean symmetric = shape == Shape.CIRCLE || shape == Shape.HEXAGON;
        int candidates = symmetric ? (rows + 1) / 2 : rows;
        int remaining = total - rows;
        while (remaining > 0) {
            int next = symmetric && remaining == 1 ? rows / 2 : 0;
            if (remaining > 1 || !symmetric) {
                for (int row = 1; row < candidates; row++) {
                    if (weight[row] / (counts[row] + 1) > weight[next] / (counts[next] + 1)) {
                        next = row;
                    }
                }
            }
            counts[next]++;
            remaining--;
            int mirror = rows - 1 - next;
            if (symmetric && mirror != next && remaining > 0) {
                counts[mirror]++;
                remaining--;
            }
        }
        return counts;
    }

    private SlotLayout() {}
}
