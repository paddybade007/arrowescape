package com.paddy.arrowescape;

/** Resolves a deterministic palette against the actual board surface. */
final class ArrowColorProvider {
    static final double MIN_CONTRAST = 4.5;
    private static final int[] COLORFUL = {0xffec426b, 0xff357cf5, 0xff16aa7c, 0xffca8616,
            0xffec6a35, 0xff964be0, 0xff069bae, 0xffd342a2};
    private static final int[] NEON = {0xffff4dbb, 0xff28eaff, 0xff90f833, 0xffffda28,
            0xffff8655, 0xffac77ff, 0xff55bcff, 0xffff7298};
    private static final int[] PASTEL = {0xffeb98b6, 0xff97bdf1, 0xff8dd9b7, 0xffe5c48b,
            0xffeda992, 0xffc3a2e6, 0xff8dcbd0, 0xffe3aed7};
    private static final double[] LINEAR = new double[256];

    static {
        for (int i = 0; i < LINEAR.length; i++) {
            double value = i / 255d;
            LINEAR[i] = value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
        }
    }

    private ArrowColorProvider() {}

    static int resolve(GameStyle theme, ArrowColorMode mode, int custom, int board, int slot, boolean highContrast) {
        if (highContrast || mode == ArrowColorMode.MONOCHROME) return monochrome(board);
        int color = switch (mode) {
            case SINGLE -> custom;
            case COLORFUL, GRADIENT -> theme == GameStyle.ALL[GameStyle.NEON_THEME]
                    ? theme.arrow(slot) : COLORFUL[slot];
            case NEON -> NEON[slot];
            case PASTEL -> PASTEL[slot];
            default -> theme.arrow(slot);
        };
        return ensureContrast(color, board);
    }

    static int gradientEnd(int color, int board) {
        int endpoint = isLight(board) ? 0xff000000 : 0xffffffff;
        return ensureContrast(blend(color, endpoint, .24f), board);
    }

    static int ensureContrast(int color, int board) {
        color |= 0xff000000;
        if (contrast(color, board) >= MIN_CONTRAST) return color;
        int target = monochrome(board);
        float low = 0f, high = 1f;
        for (int i = 0; i < 10; i++) {
            float middle = (low + high) * .5f;
            if (contrast(blend(color, target, middle), board) >= MIN_CONTRAST) high = middle;
            else low = middle;
        }
        int adjusted = blend(color, target, high);
        return contrast(adjusted, board) >= MIN_CONTRAST ? adjusted : target;
    }

    static int monochrome(int board) { return isLight(board) ? 0xff000000 : 0xffffffff; }

    static boolean isLight(int board) { return luminance(board) >= .179; }

    static double contrast(int first, int second) {
        double a = luminance(first) + .05, b = luminance(second) + .05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static double luminance(int color) {
        return LINEAR[(color >>> 16) & 255] * .2126 + LINEAR[(color >>> 8) & 255] * .7152
                + LINEAR[color & 255] * .0722;
    }

    static int blend(int color, int target, float amount) {
        int red = Math.round(((color >>> 16) & 255) * (1f - amount) + ((target >>> 16) & 255) * amount);
        int green = Math.round(((color >>> 8) & 255) * (1f - amount) + ((target >>> 8) & 255) * amount);
        int blue = Math.round((color & 255) * (1f - amount) + (target & 255) * amount);
        return 0xff000000 | (red << 16) | (green << 8) | blue;
    }
}
