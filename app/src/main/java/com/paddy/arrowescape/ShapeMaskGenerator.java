package com.paddy.arrowescape;

final class ShapeMaskGenerator {
    static boolean[] cells(LevelConfig config) {
        boolean[] active = new boolean[config.rows() * config.columns()];
        for (int row = 0; row < config.rows(); row++) {
            for (int col = 0; col < config.columns(); col++) {
                double x = (2d * col + 1 - config.columns()) / config.columns();
                double y = (2d * row + 1 - config.rows()) / config.rows();
                active[row * config.columns() + col] = contains(config.shape(), x, y);
            }
        }
        return active;
    }

    static boolean contains(int shape, double x, double y) {
        double a = Math.abs(x), b = Math.abs(y);
        return switch (shape) {
            case 0 -> {
                double heartY = -.87 * y + .05;
                double heartX = x * .92;
                double q = heartX * heartX + heartY * heartY - .59;
                yield q * q * q < heartX * heartX * heartY * heartY * heartY && a < .96 && b < .96;
            }
            case 2 -> a < .13 && b < .88 || ellipse(a, y, .45, -.32, .47, .54)
                    || ellipse(a, y, .38, .42, .38, .46);
            case 5 -> a < .39 && y > -.91 && y < .65 && (y > -.38 || a < (y + .96) * .72)
                    || y > .12 && y < .67 && a < .87 && a < .53 + y * .67
                    || a < .22 && y >= .61 && y < .93;
            case 31 -> a < .30 && b < .94 || b < .30 && a < .94;
            case 32 -> b < .65 && (a < .88 && y > -.28 || a < .61 && y <= -.28)
                    && !(y > .30 && a < .30) || b < .90 && a > .46 && a < .76 && y < 0;
            case 33 -> y > -.28 && y < .91 && a < .74 || y > -.94 && y <= -.28 && a < (y + .98) * 1.16;
            case 34 -> ellipse(x, y, -.27, .02, .62, .49) || ellipse(x, y, .48, -.13, .34, .40)
                    || x > .61 && x < .85 && y > -.14 && y < .63
                    || y > .26 && y < .77 && (Math.abs(x + .59) < .14 || Math.abs(x - .13) < .15);
            case 35 -> ellipse(x, y, 0, 0, .66, .58) || ellipse(x, y, .73, -.04, .23, .29)
                    || ellipse(a, b, .49, .51, .20, .24) || x < -.60 && b < .14 && x > -.94;
            case 36 -> ellipse(x, y, 0, .39, .65, .50) || ellipse(x, y, .25, -.17, .43, .42)
                    || ellipse(x, y, .11, -.58, .17, .40) || ellipse(x, y, .47, -.63, .15, .34);
            case 37 -> y > -.40 && y < .91 && a < .82 && !(a < .17 && y > .43)
                    || y > -.88 && y <= -.40 && (a < .14 || a > .47 && a < .82);
            case 38 -> a < .15 && b < .94 || y > -.26 && y < .34 && a < .94 && y > -.35 + a * .24
                    || y > .56 && y < .79 && a < .39;
            case 39 -> y > .14 && y < .68 && a < .94 - (y - .14) * .78
                    || y >= -.82 && y <= .17 && (a < .08 || x > 0 && x < (y + .85) * .68);
            case 40 -> y < .90 && (y > -.90 && Math.abs(x + .24) < (y + .94) * .53
                    || y > -.48 && Math.abs(x - .44) < (y + .52) * .50);
            case 41 -> ellipse(x, y, 0, 0, .70, .96) && Math.abs(x + y * .53) < .63;
            case 42 -> a < .88 && b < .92 && (a > .58 || b < .21)
                    || a < .67 && y < -.65 && y > -.92;
            case 43 -> x < .97 && y > -.97 && x > -.98 + .17 * Math.max(0, Math.floor((y + .75) * 3));
            case 44 -> x > -.97 && y < .97 && x < .98 - .16 * Math.max(0, Math.floor((.80 - y) * 3));
            case 45 -> panda(x, y);
            default -> Puzzle.mask(shape, x, y, 0);
        };
    }

    private static boolean panda(double x, double y) {
        boolean head = ellipse(x, y, 0, .10, .78, .72);
        boolean ears = ellipse(x, y, -.59, -.61, .25, .30)
                || ellipse(x, y, .59, -.61, .25, .30);
        boolean body = ellipse(x, y, 0, .73, .51, .30);
        boolean eyes = ellipse(x, y, -.31, -.04, .12, .17)
                || ellipse(x, y, .31, -.04, .12, .17);
        boolean nose = ellipse(x, y, 0, .32, .09, .08);
        return (head || ears || body) && !eyes && !nose;
    }

    private static boolean ellipse(double x, double y, double cx, double cy, double rx, double ry) {
        double dx = (x - cx) / rx, dy = (y - cy) / ry;
        return dx * dx + dy * dy < 1;
    }
}
