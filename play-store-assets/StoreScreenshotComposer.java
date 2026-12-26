import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import javax.imageio.ImageIO;

/** Composes the store PNGs from unretouched captures of the running game. */
final class StoreScreenshotComposer {
    private static final int W = 1080, H = 1920;
    private static final Font DISPLAY = new Font("Arial", Font.BOLD, 112);
    private static final Font TEXT = new Font("Segoe UI", Font.PLAIN, 40);
    private static final Font LABEL = new Font("Segoe UI", Font.BOLD, 30);
    private static final Color WHITE = color(0xfffaff);
    private final Path source;
    private final Path output;
    private final Properties frames = new Properties();
    private final Map<String, BufferedImage> images = new HashMap<>();
    private Graphics2D g;
    private BufferedImage poster;
    private Palette palette;

    private record Palette(int dark, int mid, int light, int accent) {}
    private static final Palette HERO = new Palette(0x100923, 0x350f64, 0x942ecf, 0x78f3ff);
    private static final Palette HOW = new Palette(0x051928, 0x08394e, 0x0e7490, 0x77ffe0);
    private static final Palette BRAIN = new Palette(0x100e30, 0x26285d, 0x505cd4, 0xbcc8ff);
    private static final Palette SHAPES = new Palette(0x200b2b, 0x541747, 0xa63c82, 0xffa8e3);
    private static final Palette STYLE = new Palette(0x190d2d, 0x3c195f, 0x8f4abd, 0xe5adff);
    private static final Palette THEMES = new Palette(0x101634, 0x293d69, 0x5763be, 0xc2c9ff);
    private static final Palette REWARD = new Palette(0x25132d, 0x612548, 0xb74b57, 0xffdb93);
    private static final Palette ZEN = new Palette(0x051c28, 0x104253, 0x24778d, 0xb4fdf3);

    private StoreScreenshotComposer(Path source, Path output) throws IOException {
        this.source = source;
        this.output = output;
        try (Reader reader = Files.newBufferedReader(source.resolve("frames.properties"))) {
            frames.load(reader);
        }
        Files.createDirectories(output);
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("Pass frame and output directories, then an optional contact sheet path");
        }
        StoreScreenshotComposer composer = new StoreScreenshotComposer(Path.of(args[0]), Path.of(args[1]));
        composer.run();
        composer.verify(args.length == 3 ? Path.of(args[2]) : null);
    }

    private void verify(Path contactSheet) throws IOException {
        String[] names = {
                "01_hero_gameplay.png", "02_how_to_play.png", "03_brain_challenge.png",
                "04_unique_shapes.png", "05_arrow_collection.png", "06_beautiful_themes.png",
                "07_rewards.png", "08_relaxing_gameplay.png"
        };
        BufferedImage preview = contactSheet == null ? null
                : new BufferedImage(1120, 988, BufferedImage.TYPE_INT_RGB);
        Graphics2D thumbs = preview == null ? null : preview.createGraphics();
        if (thumbs != null) {
            thumbs.setColor(color(0x0a0c14));
            thumbs.fillRect(0, 0, preview.getWidth(), preview.getHeight());
            thumbs.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        }
        for (int i = 0; i < names.length; i++) {
            Path path = output.resolve(names[i]);
            BufferedImage png = ImageIO.read(path.toFile());
            long bytes = Files.size(path);
            if (png == null || png.getWidth() != W || png.getHeight() != H
                    || png.getColorModel().hasAlpha() || bytes > 8_000_000) {
                throw new IOException("Invalid store PNG: " + path);
            }
            if (thumbs != null) {
                thumbs.drawImage(png, 14 + 276 * (i % 4), 12 + 488 * (i / 4), 264, 469, null);
            }
            System.out.printf("%s  %dx%d RGB  %,d bytes%n", names[i], W, H, bytes);
        }
        if (thumbs != null) {
            thumbs.dispose();
            ImageIO.write(preview, "png", contactSheet.toFile());
        }
    }

    private void run() throws IOException {
        start(HERO, "CAN YOU ESCAPE", "THEM ALL?", "A satisfying brain-teasing puzzle!");
        screenshot("hero", whole("hero"), new Rectangle(55, 426, 970, 1438), 40, true, false);
        finish("01_hero_gameplay.png");

        start(HOW, "TAP. THINK.", "ESCAPE.", "Simple to play, challenging to master.");
        Rectangle mechanics = paddedPuzzle("mechanics", .12);
        Rectangle panel = new Rectangle(68, 434, 944, 880);
        Rectangle fit = screenshot("mechanics", mechanics, panel, 38, false, false);
        markTap("mechanics", mechanics, fit);
        Rectangle lower = new Rectangle(68, 1364, 944, 476);
        panel(lower, 34, true);
        screenshot("mechanics_after", crop("mechanics_after", "puzzle"),
                new Rectangle(88, 1384, 454, 436), 26, false, false);
        text("CLEAR", 773, 1538, DISPLAY.deriveFont(53f), WHITE);
        text("THE BOARD", 773, 1603, DISPLAY.deriveFont(46f), color(palette.accent));
        text("One arrow at a time", 773, 1677, TEXT.deriveFont(34f), color(0xcce9ee));
        finish("02_how_to_play.png");

        start(BRAIN, "CHALLENGE", "YOUR BRAIN", "Every level brings a new challenge.");
        screenshot("advanced", whole("advanced"), new Rectangle(55, 426, 970, 1438), 40, true, false);
        finish("03_brain_challenge.png");

        start(SHAPES, "ENDLESS", "PUZZLE FUN", "Discover exciting shapes and challenges.");
        tile("heart", "Heart", new Rectangle(72, 440, 936, 758), .13);
        tile("butterfly", "Butterfly", new Rectangle(72, 1230, 452, 605), .06);
        tile("star", "Star", new Rectangle(556, 1230, 452, 605), .06);
        finish("04_unique_shapes.png");

        start(STYLE, "PLAY WITH", "STYLE", "Unlock exciting arrow designs.");
        screenshot("arrow_styles", crop("arrow_styles", "focus"),
                new Rectangle(83, 425, 914, 1074), 40, false, false);
        Rectangle collection = new Rectangle(83, 1517, 914, 325);
        panel(collection, 34, true);
        text("GLOSSY NEON", 540, 1579, LABEL, color(palette.accent));
        Rectangle strip = crop("hero", "puzzle");
        strip.y += (int) (strip.height * .43);
        strip.height = (int) (strip.height * .28);
        screenshot("hero", strip, new Rectangle(108, 1608, 864, 205), 25, true, true);
        finish("05_arrow_collection.png");

        start(THEMES, "MAKE IT", "YOURS", "Discover beautiful game themes.");
        tile("light", "Classic Light", new Rectangle(62, 442, 460, 667), 0);
        tile("dark", "Midnight Dark", new Rectangle(558, 442, 460, 667), 0);
        tile("hero", "Neon Glow", new Rectangle(62, 1150, 460, 667), 0);
        tile("pastel", "Pastel Candy", new Rectangle(558, 1150, 460, 667), 0);
        finish("06_beautiful_themes.png");

        start(REWARD, "PLAY. WIN.", "UNLOCK.", "Every victory brings new rewards.");
        screenshot("rewards", whole("rewards"), new Rectangle(57, 430, 966, 1432), 40, true, false);
        confetti();
        finish("07_rewards.png");

        start(ZEN, "RELAX YOUR", "MIND", "Enjoy satisfying puzzles anytime.");
        screenshot("zen", whole("zen"), new Rectangle(55, 426, 970, 1438), 40, true, false);
        finish("08_relaxing_gameplay.png");
    }

    private void start(Palette colors, String first, String second, String subtitle) {
        palette = colors;
        poster = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        g = poster.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setPaint(new LinearGradientPaint(0, 0, W, H, new float[]{0, .52f, 1},
                new Color[]{color(colors.mid), color(colors.dark), color(colors.mid)}));
        g.fillRect(0, 0, W, H);
        glow(125, 260, 820, colors.light, 184);
        glow(1050, 1490, 730, colors.light, 107);
        g.setColor(alpha(colors.accent, 16));
        for (int y = 38; y < H; y += 40) {
            for (int x = 29; x < W; x += 40) {
                if (y < 410 || x < 60 || x > 1020) g.fillOval(x, y, 3, 3);
            }
        }
        int logoX = 397;
        g.setColor(alpha(colors.accent, 32));
        g.fill(new RoundRectangle2D.Float(logoX - 10, 48, 282, 54, 24, 24));
        g.setColor(alpha(colors.accent, 102));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new RoundRectangle2D.Float(logoX - 10, 48, 282, 54, 24, 24));
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int ax = logoX + 24, ay = 76;
        g.draw(new Line2D.Float(ax - 9, ay + 9, ax + 9, ay - 9));
        g.draw(new Line2D.Float(ax + 9, ay - 9, ax + 9, ay + 3));
        g.draw(new Line2D.Float(ax + 9, ay - 9, ax - 3, ay - 9));
        text("ARROW ESCAPE", 552, 84, LABEL.deriveFont(25f), WHITE);
        Font title = DISPLAY;
        while (g.getFontMetrics(title).stringWidth(first) > 970
                || g.getFontMetrics(title).stringWidth(second) > 970) {
            title = title.deriveFont(title.getSize2D() - 1);
        }
        text(first, 540, 210, title, alpha(colors.dark, 160));
        text(second, 540, 323, title, alpha(colors.dark, 160));
        text(first, 540, 204, title, WHITE);
        text(second, 540, 315, title, color(colors.accent));
        text(subtitle, 540, 380, TEXT, WHITE);
    }

    private Rectangle screenshot(String name, Rectangle sourceRect, Rectangle bounds, int rounding,
                                 boolean frame, boolean cover) throws IOException {
        BufferedImage sourceImage = image(name);
        if (!whole(name).contains(sourceRect)) throw new IOException("Crop outside " + name + ": " + sourceRect);
        double scale = cover
                ? Math.max(bounds.width / (double) sourceRect.width, bounds.height / (double) sourceRect.height)
                : Math.min(bounds.width / (double) sourceRect.width, bounds.height / (double) sourceRect.height);
        int width = (int) Math.round(sourceRect.width * scale);
        int height = (int) Math.round(sourceRect.height * scale);
        int x = bounds.x + (bounds.width - width) / 2;
        int y = bounds.y + (bounds.height - height) / 2;
        Rectangle fit = new Rectangle(x, y, width, height);
        Rectangle clip = cover ? bounds : fit;
        if (frame) panel(clip, rounding, true);
        Graphics2D surface = (Graphics2D) g.create();
        surface.clip(new RoundRectangle2D.Float(clip.x + 2, clip.y + 2, clip.width - 4, clip.height - 4,
                rounding, rounding));
        surface.drawImage(sourceImage, x, y, x + width, y + height, sourceRect.x, sourceRect.y,
                sourceRect.x + sourceRect.width, sourceRect.y + sourceRect.height, null);
        surface.dispose();
        if (frame) border(clip, rounding, 125);
        return fit;
    }

    private void tile(String name, String label, Rectangle panel, double padding) throws IOException {
        panel(panel, 34, true);
        Rectangle content = new Rectangle(panel.x + 12, panel.y + 12, panel.width - 24, panel.height - 94);
        screenshot(name, paddedPuzzle(name, padding), content, 27, false, false);
        text(label, panel.x + panel.width / 2, panel.y + panel.height - 32, LABEL.deriveFont(34f), WHITE);
    }

    private void markTap(String name, Rectangle crop, Rectangle fit) throws IOException {
        String[] values = frames.getProperty(name + ".motion").split(",");
        float scale = fit.width / (float) crop.width;
        float x = fit.x + (Float.parseFloat(values[0]) - crop.x) * scale;
        float y = fit.y + (Float.parseFloat(values[1]) - crop.y) * scale;
        float radius = Math.max(21, Float.parseFloat(values[4]) * scale * .29f);
        g.setStroke(new BasicStroke(4f));
        g.setColor(alpha(palette.accent, 130));
        g.draw(new Ellipse2D.Float(x - radius * 1.42f, y - radius * 1.42f, radius * 2.84f, radius * 2.84f));
        g.setColor(color(palette.accent));
        g.draw(new Ellipse2D.Float(x - radius, y - radius, radius * 2, radius * 2));
    }

    private void panel(Rectangle rect, int arc, boolean shadow) {
        if (shadow) {
            for (int i = 34; i >= 4; i -= 3) {
                g.setColor(alpha(0x020213, 15));
                g.fill(new RoundRectangle2D.Float(rect.x - i / 2f, rect.y + 13 - i / 2f,
                        rect.width + i, rect.height + i, arc + i, arc + i));
            }
        }
        g.setPaint(new LinearGradientPaint(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height,
                new float[]{0, 1}, new Color[]{color(palette.mid), color(palette.dark)}));
        g.fill(new RoundRectangle2D.Float(rect.x, rect.y, rect.width, rect.height, arc, arc));
        border(rect, arc, 128);
    }

    private void border(Rectangle rect, int arc, int opacity) {
        g.setStroke(new BasicStroke(2.5f));
        g.setPaint(new LinearGradientPaint(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height,
                new float[]{0, .48f, 1}, new Color[]{alpha(palette.accent, opacity + 38),
                    alpha(palette.accent, opacity / 3), alpha(palette.accent, opacity)}));
        g.draw(new RoundRectangle2D.Float(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2, arc, arc));
    }

    private void confetti() {
        Random random = new Random(31);
        int[] colors = {0xffda67, 0xff88c4, 0xb79cff, 0x59eafa};
        for (int i = 0; i < 54; i++) {
            boolean top = i % 3 != 0;
            int x = top ? 94 + random.nextInt(892) : 80 + random.nextInt(920);
            int y = top ? 535 + random.nextInt(180) : 1550 + random.nextInt(160);
            Graphics2D piece = (Graphics2D) g.create();
            piece.translate(x, y);
            piece.rotate(random.nextDouble() * Math.PI);
            piece.setColor(alpha(colors[i % colors.length], 105 + random.nextInt(115)));
            piece.fill(new RoundRectangle2D.Float(0, 0, 4 + random.nextInt(6), 10 + random.nextInt(10), 4, 4));
            piece.dispose();
        }
    }

    private void glow(int x, int y, int radius, int rgb, int opacity) {
        g.setPaint(new RadialGradientPaint(x, y, radius, new float[]{0f, .54f, 1f},
                new Color[]{alpha(rgb, opacity), alpha(rgb, opacity / 2), alpha(rgb, 0)}));
        g.fillRect(0, 0, W, H);
    }

    private void text(String word, int center, int baseline, Font font, Color ink) {
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(ink);
        g.drawString(word, center - metrics.stringWidth(word) / 2f, baseline);
    }

    private Rectangle paddedPuzzle(String name, double fraction) throws IOException {
        Rectangle wanted = crop(name, "puzzle");
        int padding = (int) (Math.min(wanted.width, wanted.height) * fraction);
        wanted.grow(padding, padding);
        return wanted.intersection(crop(name, "board"));
    }

    private Rectangle crop(String name, String element) throws IOException {
        String value = frames.getProperty(name + "." + element);
        if (value == null) return whole(name);
        String[] points = value.split(",");
        int x = Integer.parseInt(points[0]), y = Integer.parseInt(points[1]);
        return new Rectangle(x, y, Integer.parseInt(points[2]) - x, Integer.parseInt(points[3]) - y);
    }

    private Rectangle whole(String name) throws IOException {
        BufferedImage frame = image(name);
        return new Rectangle(0, 0, frame.getWidth(), frame.getHeight());
    }

    private BufferedImage image(String name) throws IOException {
        BufferedImage found = images.get(name);
        if (found != null) return found;
        found = ImageIO.read(source.resolve(name + ".png").toFile());
        if (found == null) throw new IOException("Invalid device image: " + name);
        images.put(name, found);
        return found;
    }

    private void finish(String name) throws IOException {
        g.dispose();
        if (!ImageIO.write(poster, "png", output.resolve(name).toFile())) throw new IOException(name);
    }

    private static Color color(int rgb) { return new Color(rgb); }
    private static Color alpha(int rgb, int opacity) { return new Color((rgb & 0xffffff) | opacity << 24, true); }
}
