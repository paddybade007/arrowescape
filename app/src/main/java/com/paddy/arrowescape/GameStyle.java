package com.paddy.arrowescape;

final class GameStyle {
    static final int PALETTE_SIZE = 8;
    static final int NEON_THEME = 2;
    static final float DOT_DIAMETER = .15f;
    static final String[] BOARDS = {"Theme board", "Dot grid", "Midnight board"};

    enum Texture { NONE, WOOD, STARS, FROST }

    static final GameStyle[] ALL = {
            new GameStyle("Classic Light", 0xfdfbf6, 0xeeeae1, 0xf9f6ef, 0xece7db, 0xede7da, 0x435467, 0xa12842, Texture.NONE, 0x111111),
            new GameStyle("Midnight Dark", 0x181a20, 0x0c0d11, 0x14161b, 0x22252d, 0x292d37, 0xc1cdf0, 0xff748b, Texture.NONE, 0xffffff),
            new GameStyle("Neon Glow", 0x21163f, 0x100b29, 0x10132f, 0x211647, 0x30205e, 0x39ecfa, 0xff4eaa, Texture.NONE, 0x1bc8ff, 0xff3bad, 0x31f383, 0xffcc1c, 0xff831e, 0xc653ff, 0x10f5e7, 0xff518e),
            new GameStyle("Pastel Candy", 0xffeef5, 0xf3ecff, 0xfff3f7, 0xf1e9fb, 0xf7e1f0, 0x863c74, 0xaf2c50, Texture.NONE, 0xb05281, 0x6d5aa7, 0x377d76, 0xac592e, 0x386c9a),
            new GameStyle("Royal Gold", 0x211b12, 0x0c0a08, 0x181410, 0x262017, 0x332819, 0xffd37c, 0xff8a65, Texture.NONE, 0xffd06a, 0xf2ab4a, 0xffe3a1, 0xd9af65),
            new GameStyle("Cyber Tech", 0x112744, 0x061222, 0x0b1b31, 0x142741, 0x1b344f, 0x75eeff, 0xff7790, Texture.NONE, 0x60e5ff, 0x37c8ef, 0xa2faff, 0x8abaff),
            new GameStyle("Wooden Classic", 0xefe0c9, 0xca9e73, 0xe9cda6, 0xf3e6d0, 0xe7cbaa, 0x6f3c23, 0x9a3026, Texture.WOOD, 0x492919, 0x673c22, 0x553027),
            new GameStyle("Galaxy Space", 0x281847, 0x101126, 0x211635, 0x2e2049, 0x39285a, 0xe1b5ff, 0xff8fae, Texture.STARS, 0xc894ff, 0x96aaff, 0x71e2ef, 0xff91ca, 0xffd686),
            new GameStyle("Ocean Blue", 0x153c67, 0x071b33, 0x0e304d, 0x173d5d, 0x204a6c, 0xa5f6f4, 0xff839b, Texture.NONE, 0x53e4da, 0x8bfff0, 0x7bd7ff, 0x66acfb),
            new GameStyle("Rainbow Mix", 0xffffff, 0xeef3ff, 0xf9fbff, 0xf3f5fc, 0xe9efff, 0x3d56ac, 0xb22448, Texture.NONE, 0xbc2c54, 0x255abf, 0x157454, 0x915300, 0x723cba, 0x007482, 0xa5337e),
            new GameStyle("Forest Green", 0x243d32, 0x10241e, 0x1c3329, 0x284138, 0x344f41, 0xbfec96, 0xff936e, Texture.NONE, 0xd6ee8a, 0x8ee7a9, 0xffcf80, 0x83dccc, 0xf4a8a2),
            new GameStyle("Sunset", 0x6e344b, 0x2e2050, 0x442644, 0x522f4c, 0x653a55, 0xffcb91, 0xff9093, Texture.NONE, 0xffcc78, 0xff9d76, 0xe2b0ff, 0xffa0cf, 0xffebbc),
            new GameStyle("Ice Crystal", 0xf4fcff, 0xd0e9f8, 0xe9f7fd, 0xe3f1f9, 0xd9eaf6, 0x235b83, 0xaa3157, Texture.FROST, 0x256385, 0x4d509f, 0x1a747d, 0x853e78, 0x48699a),
            new GameStyle("AMOLED Black", 0x000000, 0x000000, 0x000000, 0x0c0e13, 0x151821, 0x9df6ff, 0xff6b88, Texture.NONE, 0xffffff, 0x89f5ff, 0xff95d4, 0xfbdc69, 0x99f29d, 0xa9adff),
            new GameStyle("Minimal Grey", 0xf1f2f3, 0xdadddf, 0xe8eaec, 0xeef0f2, 0xdfe2e6, 0x414d61, 0xa82a45, Texture.NONE, 0x303c49, 0x405c76, 0x695970, 0x3b645a)
    };

    final String name;
    final int background, backgroundEnd, board, surface, control, accent, error;
    final boolean light;
    final Texture texture;
    private final int[] arrows;

    private GameStyle(String name, int background, int backgroundEnd, int board, int surface,
                      int control, int accent, int error, Texture texture, int... arrows) {
        this.name = name;
        this.background = opaque(background);
        this.backgroundEnd = opaque(backgroundEnd);
        this.board = opaque(board);
        this.surface = opaque(surface);
        this.control = opaque(control);
        this.accent = opaque(accent);
        this.error = opaque(error);
        this.light = ArrowColorProvider.isLight(this.surface);
        this.texture = texture;
        this.arrows = arrows;
    }

    private static int opaque(int rgb) { return rgb | 0xff000000; }

    int ink() { return light ? 0xff182332 : 0xfff5f5fa; }
    int muted() { return light ? 0xff485361 : 0xffc4cad7; }
    int border() { return (accent & 0xffffff) | (light ? 0x39000000 : 0x55000000); }
    int gold() { return light ? 0xff765017 : 0xffffd185; }
    int arrow(int index) { return opaque(arrows[index % arrows.length]); }
    int particle(int index) {
        return switch (index % 4) {
            case 0 -> accent;
            case 1 -> arrow(1);
            case 2 -> gold();
            default -> error;
        };
    }

    int gridDot(int boardStyle) {
        return ArrowColorProvider.isLight(boardSurface(boardStyle)) ? 0x40999999 : 0x60999999;
    }

    int boardSurface(int boardStyle) {
        return switch (boardStyle) {
            case 1 -> 0xfff3f3ef;
            case 2 -> 0xff0a101c;
            default -> board;
        };
    }
}
