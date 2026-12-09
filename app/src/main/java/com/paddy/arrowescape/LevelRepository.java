package com.paddy.arrowescape;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

final class LevelRepository {
    static final String ASSET = "campaign-v6.bin";
    static final int MAGIC = 0x41455036;

    private LevelRepository() {}

    static LevelDefinition read(InputStream asset, int level) throws IOException {
        LevelConfig config = LevelConfig.of(level);
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(asset))) {
            if (input.readInt() != MAGIC || input.readUnsignedShort() != LevelConfig.COUNT) {
                throw new IOException("Unrecognized campaign asset");
            }
            skip(input, (level - 1) * 4);
            int offset = input.readInt();
            skip(input, (LevelConfig.COUNT - level) * 4 + offset);
            return LevelDefinition.read(input, config);
        }
    }

    private static void skip(DataInputStream input, int count) throws IOException {
        if (count < 0) throw new IOException("Invalid campaign offset");
        while (count > 0) {
            int skipped = input.skipBytes(count);
            if (skipped == 0) {
                input.readUnsignedByte();
                skipped = 1;
            }
            count -= skipped;
        }
    }
}
