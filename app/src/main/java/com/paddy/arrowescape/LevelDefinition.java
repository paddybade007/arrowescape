package com.paddy.arrowescape;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

record LevelDefinition(LevelConfig config, long seed, List<ArrowData> arrows, int[] solution) {
    record ArrowData(int[] cells, int dx, int dy, int color) {}

    static LevelDefinition from(LevelConfig config, long seed, Puzzle puzzle) {
        List<ArrowData> arrows = new ArrayList<>(puzzle.arrows.size());
        for (Puzzle.Arrow arrow : puzzle.arrows) {
            int[] cells = new int[arrow.cells.size()];
            for (int i = 0; i < cells.length; i++) {
                Puzzle.Cell cell = arrow.cells.get(i);
                cells[i] = cell.row * config.columns() + cell.column;
            }
            arrows.add(new ArrowData(cells, arrow.dx, arrow.dy, arrow.color));
        }
        return new LevelDefinition(config, seed, arrows, new int[0]);
    }

    void write(DataOutputStream output) throws IOException {
        output.writeShort(config.level());
        output.writeLong(seed);
        output.writeShort(arrows.size());
        for (ArrowData arrow : arrows) {
            output.writeByte(arrow.cells.length);
            output.writeByte((arrow.dx + 1) << 5 | (arrow.dy + 1) << 3 | arrow.color);
            for (int cell : arrow.cells) output.writeShort(cell);
        }
        for (int index : solution) output.writeShort(index);
    }

    static LevelDefinition read(DataInputStream input, LevelConfig config) throws IOException {
        if (input.readUnsignedShort() != config.level()) throw new IOException("Campaign index mismatch");
        long seed = input.readLong();
        int count = input.readUnsignedShort();
        int capacity = config.rows() * config.columns();
        if (count < 1 || count > capacity) throw new IOException("Invalid campaign arrow count");
        List<ArrowData> arrows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int length = input.readUnsignedByte();
            int flags = input.readUnsignedByte();
            int dx = (flags >> 5) - 1, dy = ((flags >> 3) & 3) - 1;
            if (length < 1 || Math.abs(dx) + Math.abs(dy) != 1) throw new IOException("Invalid campaign arrow");
            int[] cells = new int[length];
            for (int j = 0; j < length; j++) {
                cells[j] = input.readUnsignedShort();
                if (cells[j] >= capacity) throw new IOException("Invalid campaign cell");
            }
            arrows.add(new ArrowData(cells, dx, dy, flags & 7));
        }
        int[] solution = new int[count];
        for (int i = 0; i < count; i++) {
            solution[i] = input.readUnsignedShort();
            if (solution[i] >= count) throw new IOException("Invalid solution entry");
        }
        return new LevelDefinition(config, seed, arrows, solution);
    }
}
