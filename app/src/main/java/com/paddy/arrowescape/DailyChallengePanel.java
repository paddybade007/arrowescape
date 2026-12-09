package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class DailyChallengePanel {
    private static final int WIDTH = 344;
    private static final int HEIGHT = 484;
    private static final int WHITE = 0xfffff8ff;
    private static final int GOLD = 0xffffdb51;
    private static final int CREAM = 0xfffff2bd;
    private static final int PURPLE = 0xff241040;
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private final MainActivity app;
    private final FrameLayout panel;
    private final TextView countdown;
    private final int width, height, availableHeight;
    private final float scale;
    private final boolean showStreak;

    DailyChallengePanel(MainActivity app, Progress progress, int day, Runnable close,
                        Runnable play, Runnable missions, Runnable history, Runnable menu) {
        this.app = app;
        showStreak = progress.streakEnabled();
        android.content.res.Configuration config = app.getResources().getConfiguration();
        int maxWidth = app.dp(Math.min(500, Math.max(1, config.screenWidthDp - 24)));
        availableHeight = app.dp(Math.max(1, config.screenHeightDp - 24));
        width = Math.min(maxWidth, Math.max(app.dp(320), availableHeight * WIDTH / HEIGHT));
        scale = width / (float) WIDTH;
        height = px(HEIGHT);

        panel = new FrameLayout(app);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        add(new Artwork(), 0, 0, WIDTH, HEIGHT);

        TextView title = label("Daily Challenge", 23, CREAM, 60, 49, 224, 32);
        title.setShadowLayer(px(2.5f), 0, px(2), 0xff690227);
        Button dismiss = button("×", 27, WHITE, 0xfffc4363, 0xffa60031, 0xffffd564, 15, close);
        dismiss.setContentDescription("Close Daily Challenge");
        add(dismiss, 308, 37, 32, 32);

        boolean completed = progress.dailyDone(day);
        startLabel(PremiumHome.dateLabel(day), 16, WHITE, 66, 107, 172, 22);
        startLabel("Next challenge in", 10.5f, WHITE, 84, 130, 84, 15);
        countdown = startLabel("", 11, GOLD, 169, 130, 58, 15);
        countdown.setText("00:00:00");
        label(completed ? "Daily reward collected" : "Complete today’s puzzle & get", 11,
                WHITE, 27, 152, 199, 16);
        label(Progress.DAILY_REWARD + " coins", 16, GOLD, 100, 171, 82, 21);

        Button playButton = button(completed ? "Replay Today’s Challenge" : "Play Today’s Challenge",
                16, PURPLE, 0xffffef81, 0xffffa316, CREAM, 20, play);
        playButton.setShadowLayer(px(1.1f), 0, px(1), 0x70ffffff);
        icon(playButton, R.drawable.ic_home_play, PURPLE, 17, 13);
        add(playButton, 51, 209, 242, 41);

        if (showStreak) {
            label("🔥", 20, GOLD, 43, 261, 31, 34);
            startLabel("Current Streak", 15, WHITE, 78, 263, 112, 31);
            int streak = progress.streak(day);
            label(streak + (streak == 1 ? " day" : " days"), 16, GOLD, 195, 263, 122, 31);
        } else {
            label("This week", 15, WHITE, 20, 263, 304, 31);
        }

        for (int index = 0; index < 7; index++) {
            int calendarDay = day - 6 + index;
            boolean done = progress.dailyDone(calendarDay);
            TextView cell = label(PremiumHome.dateShort(calendarDay) + "\n" + (done ? "✓" : "•"),
                    10, WHITE, 20 + index * 44, 303, 40, 39);
            cell.setSingleLine(false);
            cell.setBackground(done ? surface(0xff60c42b, 0xff177714, 0xffb8ee90, 8)
                    : surface(0xff483182, 0xff302564, 0xff8465c5, 8));
            cell.setElevation(px(2));
            cell.setContentDescription(PremiumHome.dateLabel(calendarDay)
                    + (done ? ", completed" : ", incomplete"));
        }

        Button mission = button("Daily Missions  ›", 12.5f, WHITE, 0xff5343af, 0xff311268, GOLD, 10, missions);
        mission.setContentDescription("Daily Missions");
        icon(mission, R.drawable.ic_home_missions, 0xffff7f76, 22, 9);
        add(mission, 20, 359, 149, 46);

        String historyTitle = "Challenge History  ›";
        SpannableString historyText = new SpannableString(historyTitle + "\n" + progress.completedDays() + " completed");
        historyText.setSpan(new RelativeSizeSpan(.83f), historyTitle.length() + 1, historyText.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Button archive = button(historyText, 11.5f, WHITE, 0xff5343af, 0xff311268, GOLD, 10, history);
        archive.setSingleLine(false);
        icon(archive, R.drawable.ic_home_levels, GOLD, 19, 8);
        add(archive, 175, 359, 149, 46);

        Button home = button("Game Menu", 15, WHITE, 0xff7049e1, 0xff210976, GOLD, 18, menu);
        icon(home, R.drawable.ic_home_home, WHITE, 21, 31);
        add(home, 74, 426, 196, 37);
    }

    TextView countdown() {
        return countdown;
    }

    void showIn(Dialog dialog) {
        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(panel, new ScrollView.LayoutParams(width, height));
        dialog.setContentView(scroll);
        if (!dialog.isShowing()) dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.66f);
            window.setLayout(width, Math.min(availableHeight, height));
        }
    }

    private TextView startLabel(String text, float size, int color, int x, int y, int w, int h) {
        TextView label = label(text, size, color, x, y, w, h);
        label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return label;
    }

    private TextView label(String text, float size, int color, int x, int y, int w, int h) {
        TextView label = new TextView(app);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        label.setTypeface(BOLD);
        label.setGravity(Gravity.CENTER);
        label.setIncludeFontPadding(false);
        label.setSingleLine(true);
        add(label, x, y, w, h);
        return label;
    }

    private Button button(CharSequence text, float size, int color, int top, int bottom, int border,
                          int radius, Runnable action) {
        Button button = app.button(text.toString(), action);
        button.setText(text);
        button.setTextColor(color);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        button.setTypeface(BOLD);
        button.setLetterSpacing(0);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setMinimumHeight(0);
        button.setMinimumWidth(0);
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),
                surface(top, bottom, border, radius), null));
        button.setPadding(0, 0, 0, 0);
        button.setElevation(px(3));
        return button;
    }

    private void icon(Button button, int resource, int tint, int size, int padding) {
        Drawable drawable = app.getDrawable(resource);
        if (drawable == null) return;
        drawable = drawable.mutate();
        drawable.setTint(tint);
        drawable.setBounds(0, 0, px(size), px(size));
        button.setCompoundDrawablesRelative(drawable, null, null, null);
        button.setCompoundDrawablePadding(px(6));
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPaddingRelative(px(padding), 0, px(4), 0);
    }

    private LayerDrawable surface(int top, int bottom, int edge, int radius) {
        GradientDrawable rim = gradient(edge, blendEdge(edge), radius);
        GradientDrawable face = gradient(top, bottom, radius - 1);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{rim, face});
        layer.setLayerInset(1, px(1.5f), px(1.5f), px(1.5f), px(2.5f));
        return layer;
    }

    private GradientDrawable gradient(int top, int bottom, int radius) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        drawable.setCornerRadius(px(radius));
        return drawable;
    }

    private int blendEdge(int edge) {
        return ArrowColorProvider.blend(edge, 0xffc8521b, .24f);
    }

    private void add(View child, int x, int y, int w, int h) {
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(px(w), px(h), Gravity.TOP | Gravity.START);
        layout.setMarginStart(px(x));
        layout.topMargin = px(y);
        panel.addView(child, layout);
    }

    private int px(float units) {
        return Math.round(units * scale);
    }

    private final class Artwork extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final Path cardClip = new Path();

        Artwork() {
            super(app);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(scale, scale);
            box(c, 2, 53, 342, 483, 27, GOLD, 0xfff1a02a);
            box(c, 4, 55, 340, 481, 25, 0xfffff0a8, 0xffaf4e21);
            box(c, 5, 56, 339, 480, 24, 0xff102e67, 0xff34156e);
            cardClip.reset();
            cardClip.addRoundRect(5, 56, 339, 480, 24, 24, Path.Direction.CW);
            c.save();
            c.clipPath(cardClip);
            glow(c, 172, 481, 172, 0x9a961dee, 0x00961dee);
            for (int side = 0; side < 2; side++) {
                c.save();
                if (side == 1) {
                    c.translate(WIDTH, 0);
                    c.scale(-1, 1);
                }
                for (int i = 0; i < 5; i++) {
                    int x = i * 17, y = 453 + i * 9;
                    glow(c, x, y, 29 - i * 3, 0xffda70ff, 0x008a2fba);
                }
                c.restore();
            }
            c.restore();

            box(c, 17, 100, 327, 199, 13, 0xffa04cf4, 0xffa242dc);
            box(c, 18.5f, 101.5f, 325.5f, 197.5f, 12, 0xff252276, 0xff482291);
            box(c, 19, 149, 325, 197, 11, 0xff45248c, 0xff30216e);
            glow(c, 280, 148, 48, 0xffffd65a, 0x006800ff);
            glow(c, 289, 155, 42, 0x8ce14df9, 0x00e14df9);
            box(c, 73, 170, 183, 193, 12, 0xff9365b7, 0xffb76eb4);
            box(c, 74, 171, 182, 192, 11, 0xff634193, 0xff54317d);
            coins(c, 88, 186);
            calendar(c, 35, 114, 22, false);
            clock(c, 73, 137);
            trophy(c);
            sparkle(c, 233, 119, 4);
            sparkle(c, 307, 115, 4.5f);
            sparkle(c, 309, 171, 5.5f);
            sparkle(c, 239, 145, 4.5f);

            box(c, 19, 261, 325, 295, 17, 0xffa867dd, 0xffb842e8);
            box(c, 20.5f, 262.5f, 323.5f, 293.5f, 15.5f, 0xff4e278e, 0xff3a177f);
            paint.setColor(0xff9164c2);
            paint.setStrokeWidth(.8f);
            if (showStreak) c.drawLine(195, 269, 195, 287, paint);

            ribbon(c);
            c.restore();
        }

        private void ribbon(Canvas c) {
            glow(c, 172, 36, 45, 0xc8ffdb54, 0x00ffdb54);
            for (int side = 0; side < 2; side++) {
                c.save();
                if (side == 1) {
                    c.translate(WIDTH, 0);
                    c.scale(-1, 1);
                }
                polygon(44, 63, 77, 56, 108, 77, 99, 92, 54, 94, 59, 78);
                shade(c, 57, 94, 0xffff80c9, 0xff86146e, 0xfff09bb1, 1.1f);
                for (int i = 0; i < 4; i++) {
                    leaf(c, 122 + i * 5, 25 + i * 6, -22 - 14 * i);
                    leaf(c, 131 + i * 4, 28 + i * 5, 25);
                }
                c.restore();
            }
            shape.reset();
            shape.moveTo(65, 54);
            shape.cubicTo(82, 34, 262, 34, 279, 54);
            shape.lineTo(268, 85);
            shape.cubicTo(239, 72, 105, 72, 76, 85);
            shape.close();
            shade(c, 39, 85, 0xffff72a6, 0xffa70054, 0xffffcf72, 1.7f);
            calendar(c, 147, 9, 49, true);
        }

        private void calendar(Canvas c, float x, float y, float width, boolean large) {
            box(c, x, y, x + width, y + width * .87f, width * .19f, 0xfff89eff, 0xff7721b5);
            box(c, x + width * .10f, y + width * .11f, x + width * .90f, y + width * .76f,
                    width * .10f, large ? 0xfffffbff : 0xfff0baff, large ? 0xffd8caff : 0xff8142d9);
            box(c, x + width * .10f, y + width * .10f, x + width * .90f, y + width * .25f,
                    width * .05f, 0xffff8652, 0xffe63731);
            for (float loop : new float[]{.29f, .65f}) {
                box(c, x + width * loop, y - width * .08f, x + width * (loop + .10f),
                        y + width * .18f, width * .05f, 0xfffffcab, 0xffe47107);
            }
            if (large) {
                shape.reset();
                shape.moveTo(x + width * .33f, y + width * .49f);
                shape.lineTo(x + width * .44f, y + width * .60f);
                shape.lineTo(x + width * .67f, y + width * .38f);
                stroke(c, 0xff0daba9, width * .10f);
            } else {
                paint.setColor(0xfff3e3ff);
                for (int row = 0; row < 2; row++) {
                    for (int col = 0; col < 3; col++) {
                        float left = x + width * (.26f + col * .18f);
                        float top = y + width * (.38f + row * .15f);
                        c.drawRect(left, top, left + width * .12f, top + width * .10f, paint);
                    }
                }
            }
        }

        private void clock(Canvas c, float x, float y) {
            shape.reset();
            shape.addCircle(x, y, 5.8f, Path.Direction.CW);
            stroke(c, 0xffa8ecff, 1.6f);
            shape.reset();
            shape.moveTo(x, y - 3);
            shape.lineTo(x, y);
            shape.lineTo(x + 2.5f, y + 1);
            stroke(c, 0xffa8ecff, 1.4f);
        }

        private void trophy(Canvas c) {
            c.save();
            c.translate(280, 140);
            c.rotate(17);
            for (int side = 0; side < 2; side++) {
                c.save();
                if (side == 1) c.scale(-1, 1);
                shape.reset();
                shape.moveTo(-16, -13);
                shape.cubicTo(-39, -24, -35, 8, -15, 7);
                stroke(c, 0xffbe5a03, 4.5f);
                stroke(c, 0xffffc72b, 2.5f);
                c.restore();
            }
            box(c, -13, 24, 13, 33, 3, 0xffffd761, 0xffb45b12);
            box(c, -6, 12, 6, 27, 4, 0xffffe582, 0xffd17906);
            shape.reset();
            shape.moveTo(-20, -17);
            shape.cubicTo(-20, 22, 20, 22, 20, -17);
            shape.close();
            shade(c, -17, 14, 0xffffec76, 0xffed8a04, 0xffbc6404, 1.4f);
            box(c, -22, -20, 22, -14, 3, 0xfffff4a0, 0xffef850b);
            for (int i = 0; i < 10; i++) {
                double angle = Math.PI * i / 5 - Math.PI / 2;
                float radius = i % 2 == 0 ? 9 : 4.5f;
                float x = (float) Math.cos(angle) * radius;
                float y = (float) Math.sin(angle) * radius - 2;
                if (i == 0) {
                    shape.reset();
                    shape.moveTo(x, y);
                } else shape.lineTo(x, y);
            }
            shape.close();
            shade(c, -11, 7, 0xfffff5a0, 0xffffb825, 0xffe87e04, 1);
            c.restore();
            coins(c, 247, 186);
            coins(c, 270, 189);
        }

        private void coins(Canvas c, float x, float y) {
            for (int i = 0; i < 3; i++) {
                box(c, x - 4, y - 4 - i * 3, x + 9, y + 3 - i * 3, 3, 0xffffe55e, 0xffdc7305);
            }
            box(c, x - 9, y - 3, x + 1, y + 4, 3, 0xffffec7d, 0xffe48b0d);
        }

        private void leaf(Canvas c, float x, float y, float angle) {
            c.save();
            c.rotate(angle, x, y);
            shape.reset();
            shape.moveTo(x, y - 7);
            shape.quadTo(x + 6, y, x, y + 7);
            shape.quadTo(x - 5, y, x, y - 7);
            shade(c, y - 7, y + 7, 0xffffef79, 0xffc87403, 0, 0);
            c.restore();
        }

        private void sparkle(Canvas c, float x, float y, float size) {
            polygon(x, y - size, x + size * .23f, y - size * .23f, x + size, y,
                    x + size * .23f, y + size * .23f, x, y + size,
                    x - size * .23f, y + size * .23f, x - size, y, x - size * .23f, y - size * .23f);
            shade(c, y - size, y + size, WHITE, GOLD, 0, 0);
        }

        private void box(Canvas c, float x, float y, float right, float bottom, float radius, int top, int end) {
            shape.reset();
            shape.addRoundRect(x, y, right, bottom, radius, radius, Path.Direction.CW);
            shade(c, y, bottom, top, end, 0, 0);
        }

        private void polygon(float... points) {
            shape.reset();
            shape.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) shape.lineTo(points[i], points[i + 1]);
            shape.close();
        }

        private void glow(Canvas c, float x, float y, float radius, int inner, int outer) {
            paint.setColor(WHITE);
            paint.setShader(new RadialGradient(x, y, radius, inner, outer, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, radius, paint);
            paint.setShader(null);
        }

        private void shade(Canvas c, float y, float end, int top, int bottom, int edge, float width) {
            paint.setColor(WHITE);
            paint.setShader(new LinearGradient(0, y, 0, end, top, bottom, Shader.TileMode.CLAMP));
            c.drawPath(shape, paint);
            paint.setShader(null);
            if (width > 0) stroke(c, edge, width);
        }

        private void stroke(Canvas c, int color, float width) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(width);
            c.drawPath(shape, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
}
