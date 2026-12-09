package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class LevelClearedDialog {
    private static final int WIDTH = 360;
    private static final int HEIGHT = 386;
    private static final int INK = 0xff182347;
    private static final int BROWN = 0xff651d07;
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private final MainActivity app;
    private final Dialog dialog;
    private final Progress.Result result;
    private final int seconds, moves, mistakes, hints;
    private FrameLayout panel;
    private float scale;
    private boolean leaving;

    LevelClearedDialog(MainActivity app, Progress.Result result, int seconds,
                       int moves, int mistakes, int hints) {
        this.app = app;
        this.result = result;
        this.seconds = seconds;
        this.moves = moves;
        this.mistakes = mistakes;
        this.hints = hints;
        dialog = new Dialog(app);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
    }

    void dismiss() {
        dialog.dismiss();
    }

    void show(Runnable onDismiss, Runnable replay, Runnable menu, Runnable next) {
        android.content.res.Configuration config = app.getResources().getConfiguration();
        int maxWidth = app.dp(Math.min(500, Math.max(1, config.screenWidthDp - 24)));
        int availableHeight = app.dp(Math.max(1, config.screenHeightDp - 24));
        int achievementsHeight = result.achievements.isEmpty() ? 0 : 40;
        int height = HEIGHT + achievementsHeight;
        int fittingWidth = availableHeight * WIDTH / height;
        int width = Math.min(maxWidth, Math.max(app.dp(320), fittingWidth));
        scale = width / (float) WIDTH;

        panel = new FrameLayout(app);
        panel.addView(new Artwork(achievementsHeight), new FrameLayout.LayoutParams(width, px(height)));

        TextView heading = label("Congratulations!", 22, Color.WHITE, 68, 50, 224, 33);
        heading.setShadowLayer(px(2), 0, px(2), 0xff77052f);
        label("Level Cleared!", 20, 0xff210e68, 130, 101, 170, 29).setGravity(Gravity.CENTER_VERTICAL);

        View rating = new View(app);
        rating.setContentDescription(result.stars + " out of 3 stars");
        rating.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        place(rating, 96, 132, 168, 50);
        boolean earnedCoins = result.earned > 0;
        String reward = earnedCoins ? "+" + result.earned + " coins" : "Best reward\nalready earned";
        TextView rewardLabel = label(reward, earnedCoins ? 17 : 10, BROWN, 152, 188, 94, 26);
        rewardLabel.setGravity(Gravity.CENTER_VERTICAL);
        if (!earnedCoins) {
            rewardLabel.setSingleLine(false);
            rewardLabel.setMaxLines(2);
        }

        stat(18, seconds + "s", "");
        stat(99, Integer.toString(moves), "moves");
        stat(181, Integer.toString(mistakes), "mistakes");
        stat(263, Integer.toString(hints), "hints");

        String best = result.best ? "New personal best" : "Personal best";
        label(best + " : " + result.bestSeconds + "s", 13, BROWN, 111, 292, 173, 25)
                .setGravity(Gravity.CENTER_VERTICAL);
        if (achievementsHeight != 0) {
            TextView unlocked = label("Unlocked · " + result.achievements, 11, INK, 24, 320, 312, 38);
            unlocked.setSingleLine(false);
            unlocked.setMaxLines(3);
        }

        int buttonTop = 322 + achievementsHeight;
        int buttonWidth = next == null ? 154 : 104;
        action("REPLAY", R.drawable.ic_restart, 14, buttonTop, buttonWidth,
                0xff420e8a, 0xfffaf1ff, 0xffcaa7ff, 0xff8443da, replay);
        action("MENU", R.drawable.ic_home_home, next == null ? 192 : 128, buttonTop, buttonWidth,
                0xff144a87, 0xfff4fbff, 0xffacceff, 0xff416faf, menu);
        if (next != null) {
            action("NEXT", R.drawable.ic_home_play, 242, buttonTop, buttonWidth,
                    Color.WHITE, 0xff55c900, 0xff088200, 0xff237705, next);
        }

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(panel, new ScrollView.LayoutParams(width, px(height)));
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(closed -> onDismiss.run());
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.68f);
            window.setWindowAnimations(0);
        }
        dialog.show();
        if (window != null) window.setLayout(width, Math.min(px(height), availableHeight));

        if (!app.reducedMotion && !app.reducedEffects) {
            panel.setAlpha(.65f);
            panel.setScaleX(.97f);
            panel.setScaleY(.97f);
            panel.animate().alpha(1).scaleX(1).scaleY(1).setDuration(220).start();
        }
    }

    private void stat(int x, String number, String unit) {
        if (unit.isEmpty()) {
            TextView time = label(number, 15, INK, x, 249, 82, 26);
            time.setContentDescription("Time, " + seconds + " seconds");
            return;
        }
        TextView value = label(number, 15, INK, x, 246, 82, 18);
        value.setContentDescription(number + " " + unit);
        label(unit, 11, INK, x, 262, 82, 14)
                .setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private TextView label(String value, int size, int color, int x, int y, int w, int h) {
        TextView view = new TextView(app);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        view.setTextColor(color);
        view.setTypeface(BOLD);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setSingleLine(true);
        place(view, x, y, w, h);
        return view;
    }

    private void action(String title, int icon, int x, int y, int width,
                        int ink, int top, int bottom, int border, Runnable run) {
        Button button = new Button(app);
        button.setText(title);
        button.setTextColor(ink);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * scale);
        button.setTypeface(BOLD);
        button.setLetterSpacing(0);
        button.setStateListAnimator(null);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setSingleLine(true);
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        face.setCornerRadius(px(14));
        face.setStroke(Math.max(1, px(1.4f)), border);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
                new android.graphics.drawable.InsetDrawable(face, 0, px(8), 0, px(5)), null));
        int contentWidth = (int) Math.ceil(button.getPaint().measureText(title));
        Drawable glyph = app.getDrawable(icon);
        if (glyph != null) {
            glyph = glyph.mutate();
            glyph.setTint(ink);
            glyph.setBounds(0, 0, px(16), px(16));
            button.setCompoundDrawablesRelative(glyph, null, null, null);
            button.setCompoundDrawablePadding(px(5));
            contentWidth += px(16) + px(5);
        }
        int startPadding = Math.max(px(4), (px(width) - contentWidth) / 2);
        button.setPaddingRelative(startPadding, px(3), 0, 0);
        if (!app.reducedMotion) app.applyPressFeedback(button);
        button.setOnClickListener(view -> {
            if (leaving) return;
            leaving = true;
            dismiss();
            run.run();
        });
        place(button, x, y, width, 49);
    }

    private void place(View child, int x, int y, int width, int height) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(px(width), px(height));
        params.leftMargin = px(x);
        params.topMargin = px(y);
        panel.addView(child, params);
    }

    private int px(float value) {
        return Math.round(value * scale);
    }

    /** Static artwork shares the layout's coordinate system and scales with the dialog. */
    private final class Artwork extends View {
        private static final int GOLD_EDGE = 0xffcf6c00;
        private static final int GOLD_LIGHT = 0xfffff38c;
        private static final int GOLD = 0xffffbd10;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final RectF bounds = new RectF();
        private final int extraHeight;

        Artwork(int extraHeight) {
            super(app);
            this.extraHeight = extraHeight;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(getWidth() / (float) WIDTH, getHeight() / (float) (HEIGHT + extraHeight));
            panelBackground(canvas);
            decorations(canvas);
            ribbon(canvas);
            trophy(canvas);
            checkmark(canvas);
            for (int index = 0; index < 3; index++) {
                star(canvas, 123 + index * 57, index == 1 ? 151 : 154, 22, index < result.stars);
            }
            badges(canvas);
            statIcons(canvas);
            canvas.restore();
        }

        private void panelBackground(Canvas c) {
            box(c, 2, 71, 358, 386 + extraHeight, 27, 0x44301870, 0x44301870, 0);
            box(c, 1, 69, 359, 383 + extraHeight, 27, 0xffb887fb, 0xffe6ddff, 0xffffd057);
            glow(c, 180, 233, 222, 0xffffffff, 0x00ffffff);
            outlineBox(c, 3, 71, 357, 381 + extraHeight, 25, 0xfffef2bb, .8f);
            box(c, 14, 222, 346, 281, 15, 0xffeeecfa, 0xffe6e4f5, 0xffc9c3de);
            outlineBox(c, 15, 223, 345, 280, 14, 0xaaffffff, .75f);
            for (int x : new int[]{99, 180, 269}) {
                line(c, x, 229, x, 274, 0xffc4beda, .8f);
            }
        }

        private void decorations(Canvas c) {
            int[] colors = {0xfff82f79, 0xffffb81a, 0xff21b8ee, 0xff75ca19, 0xffde34c7};
            int[][] pieces = {
                    {31, 104, -35, 0}, {21, 134, 30, 1}, {55, 156, -26, 1},
                    {65, 137, 45, 2}, {35, 175, -54, 2}, {63, 191, 66, 1},
                    {327, 93, -52, 1}, {294, 132, 45, 3}, {320, 138, -50, 0},
                    {328, 165, 40, 4}, {306, 182, 32, 1}
            };
            for (int[] piece : pieces) {
                c.save();
                c.rotate(piece[2], piece[0], piece[1]);
                shape.reset();
                shape.moveTo(piece[0] - 5, piece[1] - 2);
                shape.quadTo(piece[0], piece[1] + 1, piece[0] + 5, piece[1] - 2);
                shape.lineTo(piece[0] + 5, piece[1] + 2);
                shape.quadTo(piece[0], piece[1] + 5, piece[0] - 5, piece[1] + 2);
                shape.close();
                fill(c, shape, colors[piece[3]]);
                c.restore();
            }
            for (int[] point : new int[][]{{19, 94}, {35, 88}, {50, 119}, {85, 171},
                    {275, 163}, {331, 116}, {320, 86}, {82, 45}}) {
                sparkle(c, point[0], point[1], 2.6f, 0xffffffff);
            }
        }

        private void ribbon(Canvas c) {
            glow(c, 180, 33, 64, 0x99fff2a3, 0x00fff2a3);
            for (int side : new int[]{1, -1}) {
                c.save();
                if (side < 0) {
                    c.translate(WIDTH, 0);
                    c.scale(-1, 1);
                }
                line(c, 119, 53, 126, 18, 0xffde8c04, 2);
                for (int i = 0; i < 3; i++) {
                    leaf(c, 122 - i * 2, 24 + i * 10, -15 - i * 19);
                    leaf(c, 129 - i * 2, 29 + i * 8, 35);
                }
                polygon(49, 78, 87, 67, 106, 94, 100, 100, 57, 112, 61, 93);
                shade(c, shape, 71, 112, 0xffed2881, 0xff8b084a, 0xffffb335, 1.7f);
                polygon(70, 92, 103, 88, 106, 98, 81, 105);
                fill(c, shape, 0xff8d0645);
                c.restore();
            }
            shape.reset();
            shape.moveTo(72, 62);
            shape.cubicTo(82, 39, 278, 39, 288, 62);
            shape.lineTo(278, 98);
            shape.cubicTo(239, 80, 121, 80, 82, 98);
            shape.close();
            shade(c, shape, 45, 98, 0xffff5a51, 0xffb4004d, 0xffffc445, 1.8f);
            sparkle(c, 88, 63, 3, 0xffffe8a3);
            sparkle(c, 90, 82, 2.5f, 0xffffe8a3);
            sparkle(c, 272, 63, 3, 0xffffe8a3);
            sparkle(c, 270, 82, 2.5f, 0xffffe8a3);
        }

        private void leaf(Canvas c, float x, float y, float tilt) {
            c.save();
            c.rotate(tilt, x, y);
            shape.reset();
            shape.moveTo(x, y - 9);
            shape.quadTo(x + 7, y - 2, x, y + 7);
            shape.quadTo(x - 6, y - 1, x, y - 9);
            shade(c, shape, y - 9, y + 7, GOLD_LIGHT, 0xffe48a00, 0, 0);
            c.restore();
        }

        private void trophy(Canvas c) {
            glow(c, 180, 15, 42, 0xbdfff9ac, 0x00fff9ac);
            for (int side : new int[]{1, -1}) {
                c.save();
                if (side < 0) {
                    c.translate(WIDTH, 0);
                    c.scale(-1, 1);
                }
                shape.reset();
                shape.moveTo(159, 15);
                shape.cubicTo(142, 6, 136, 15, 145, 30);
                shape.quadTo(151, 39, 163, 38);
                stroke(c, shape, 0xff9e4000, 5.2f);
                stroke(c, shape, 0xffffcc2d, 2.9f);
                c.restore();
            }
            shape.reset();
            shape.moveTo(175, 38);
            shape.quadTo(179, 51, 169, 52);
            shape.quadTo(166, 53, 168, 56);
            shape.lineTo(192, 56);
            shape.quadTo(194, 53, 191, 52);
            shape.quadTo(181, 51, 185, 38);
            shape.close();
            shade(c, shape, 39, 56, GOLD_LIGHT, 0xfff49800, GOLD_EDGE, 1.1f);

            shape.reset();
            shape.moveTo(154, 10);
            shape.quadTo(154, 39, 176, 43);
            shape.quadTo(180, 44, 184, 43);
            shape.quadTo(206, 39, 206, 10);
            shape.close();
            paint.setColor(Color.WHITE);
            paint.setShader(new LinearGradient(154, 17, 206, 32,
                    new int[]{0xffdf7a00, 0xffffee65, 0xffffcd1a, 0xffed8300}, null, Shader.TileMode.CLAMP));
            c.drawPath(shape, paint);
            paint.setShader(null);
            stroke(c, shape, GOLD_EDGE, 1.4f);
            oval(c, 153, 3, 207, 14, 0xffffc628);
            bounds.set(153, 3, 207, 14);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            paint.setColor(0xfffff1a0);
            c.drawOval(bounds, paint);
            paint.setStyle(Paint.Style.FILL);
            oval(c, 160, 14, 165, 24, 0xbbfffad2);
            star(c, 180, 25, 10, true);
        }

        private void checkmark(Canvas c) {
            glow(c, 114, 116, 12, 0x444b2267, 0x004b2267);
            shape.reset();
            shape.addCircle(114, 115, 10, Path.Direction.CW);
            shade(c, shape, 105, 125, 0xff65dc00, 0xff068810, 0xff319e16, .9f);
            shape.reset();
            shape.moveTo(109.5f, 115);
            shape.lineTo(113, 118.5f);
            shape.lineTo(119, 111.5f);
            stroke(c, shape, Color.WHITE, 2.7f);
        }

        private void star(Canvas c, float x, float y, float radius, boolean earned) {
            if (earned && radius > 15) glow(c, x, y, radius * 1.8f, 0xdffff184, 0x00ffe37c);
            shape.reset();
            for (int i = 0; i < 10; i++) {
                double angle = -Math.PI / 2 + Math.PI * i / 5;
                float length = i % 2 == 0 ? radius : radius * .53f;
                float pointX = x + (float) Math.cos(angle) * length;
                float pointY = y + (float) Math.sin(angle) * length;
                if (i == 0) shape.moveTo(pointX, pointY);
                else shape.lineTo(pointX, pointY);
            }
            shape.close();
            shade(c, shape, y - radius, y + radius, earned ? GOLD_LIGHT : 0xfff1e8f9,
                    earned ? GOLD : 0xffbeb0d6, earned ? GOLD_EDGE : 0xff8d7eaa, radius * .09f);
            if (earned) {
                polygon(x, y - radius * .84f, x + radius * .14f, y - radius * .20f,
                        x + radius * .76f, y - radius * .20f, x, y + radius * .02f,
                        x - radius * .73f, y - radius * .20f, x - radius * .16f, y - radius * .24f);
                fill(c, shape, 0x77fffbbb);
            }
        }

        private void badges(Canvas c) {
            box(c, 110, 188, 250, 215, 13, 0xfffff4cf, 0xffffe09b, 0xffedc266);
            coin(c, 133, 206);
            coin(c, 133, 202);
            coin(c, 137, 197);
            coin(c, 144, 207);
            coin(c, 144, 203);

            glow(c, 181, 306, 116, 0x38ffda65, 0x00ffda65);
            box(c, 73, 291, 287, 318, 13, 0xfffff5ca, 0xffffd880, 0xffedc266);
            sparkle(c, 61, 306, 3.5f, 0xfff4ae0e);
            sparkle(c, 66, 299, 3, 0xffffc433);
            sparkle(c, 295, 300, 3.5f, 0xffffbd21);
            sparkle(c, 301, 307, 2.8f, 0xfff4ae0e);
            polygon(91, 301, 95, 304, 99, 297, 103, 304, 108, 301, 106, 312, 93, 312);
            shade(c, shape, 297, 312, GOLD_LIGHT, 0xffffa000, GOLD_EDGE, 1);
            line(c, 93, 309, 106, 309, 0xffffe387, .9f);
            for (int[] point : new int[][]{{91, 301}, {99, 297}, {108, 301}}) {
                oval(c, point[0] - 1.3f, point[1] - 1.3f, point[0] + 1.3f, point[1] + 1.3f,
                        0xffe58b00);
            }
        }

        private void coin(Canvas c, int x, int y) {
            oval(c, x - 6, y - 3, x + 6, y + 4, 0xffb65b00);
            oval(c, x - 6, y - 4, x + 6, y + 2.6f, 0xffffac00);
            oval(c, x - 4, y - 3, x + 4, y + 1.2f, 0xffffd648);
            oval(c, x - 1.8f, y - 2.1f, x + 1.8f, y + .5f, 0xffffec8b);
        }

        private void statIcons(Canvas c) {
            int purple = 0xff6227b3;
            oval(c, 51, 232, 67, 248, purple);
            oval(c, 53.5f, 234.5f, 64.5f, 245.5f, 0xfff6efff);
            line(c, 59, 234, 59, 240, purple, 1.5f);
            line(c, 59, 240, 63, 240, purple, 1.5f);
            line(c, 57.5f, 230, 60.5f, 230, purple, 2.2f);
            line(c, 64, 232, 65.5f, 231, purple, 1.8f);

            polygon(137, 233, 142, 233, 142, 230, 148, 235, 142, 240, 142, 237, 137, 237);
            shade(c, shape, 230, 240, 0xfff45fec, 0xffa21ead, 0, 0);
            polygon(142, 239, 137, 239, 137, 236, 131, 241, 137, 246, 137, 243, 142, 243);
            shade(c, shape, 236, 246, 0xffe956dd, 0xff81168e, 0, 0);

            line(c, 217, 233, 227, 243, 0xffc3252f, 4);
            line(c, 227, 233, 217, 243, 0xffc3252f, 4);
            line(c, 217, 232, 227, 242, 0xffff4f56, 2.7f);
            line(c, 227, 232, 217, 242, 0xffff4f56, 2.7f);

            shape.reset();
            shape.moveTo(302, 243);
            shape.cubicTo(302, 240, 299, 239, 299, 235);
            shape.cubicTo(299, 227, 311, 227, 311, 235);
            shape.cubicTo(311, 239, 308, 240, 308, 243);
            shape.close();
            shade(c, shape, 229, 244, GOLD_LIGHT, GOLD, GOLD_EDGE, 1);
            line(c, 303, 244, 307, 244, 0xffb76813, 2);
            line(c, 304, 246, 306, 246, 0xff945221, 1.6f);
        }

        private void box(Canvas c, float l, float t, float r, float b, float radius,
                         int top, int bottom, int border) {
            bounds.set(l, t, r, b);
            shape.reset();
            shape.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            shade(c, shape, t, b, top, bottom, border, 1.6f);
        }

        private void outlineBox(Canvas c, float l, float t, float r, float b, float radius,
                                int color, float width) {
            bounds.set(l, t, r, b);
            shape.reset();
            shape.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            stroke(c, shape, color, width);
        }

        private void polygon(float... points) {
            shape.reset();
            shape.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) shape.lineTo(points[i], points[i + 1]);
            shape.close();
        }

        private void sparkle(Canvas c, float x, float y, float size, int color) {
            polygon(x, y - size, x + size * .32f, y - size * .25f, x + size, y,
                    x + size * .32f, y + size * .25f, x, y + size,
                    x - size * .32f, y + size * .25f, x - size, y, x - size * .32f, y - size * .25f);
            fill(c, shape, color);
        }

        private void shade(Canvas c, Path path, float top, float bottom, int light, int dark,
                           int border, float width) {
            paint.setColor(Color.WHITE);
            paint.setShader(new LinearGradient(0, top, 0, bottom, light, dark, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            paint.setShader(null);
            if (width > 0) stroke(c, path, border, width);
        }

        private void fill(Canvas c, Path path, int color) {
            paint.setColor(color);
            c.drawPath(path, paint);
        }

        private void stroke(Canvas c, Path path, int color, float width) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void glow(Canvas c, float x, float y, float radius, int center, int edge) {
            paint.setColor(Color.WHITE);
            paint.setShader(new RadialGradient(x, y, radius, center, edge, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, radius, paint);
            paint.setShader(null);
        }

        private void oval(Canvas c, float l, float t, float r, float b, int color) {
            paint.setColor(color);
            c.drawOval(l, t, r, b, paint);
        }

        private void line(Canvas c, float x, float y, float endX, float endY, int color, float width) {
            paint.setColor(color);
            paint.setStrokeWidth(width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(x, y, endX, endY, paint);
        }
    }
}
