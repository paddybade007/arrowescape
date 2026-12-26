package com.paddy.arrowescape;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

final class AchievementsPanel {
    private final MainActivity app;
    private final LinearLayout shell;

    AchievementsPanel(MainActivity app, Progress progress, Runnable close, Runnable gameMenu) {
        this.app = app;
        shell = column();
        shell.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        shell.setPadding(dp(12), dp(6), dp(12), dp(9));
        shell.setBackground(PopupChrome.surface(app, 25, 0xffbc63f6, 0xff1a113b));
        shell.setClipToOutline(true);
        shell.addView(header(close), new LinearLayout.LayoutParams(-1, dp(125)));

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = column();
        list.setPadding(dp(1), dp(3), dp(1), dp(4));
        for (Progress.Achievement achievement : Progress.Achievement.values()) {
            int count = Math.min(achievement.goal, progress.achievementCount(achievement));
            boolean done = progress.achieved(achievement);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(7);
            list.addView(card(achievement, count, done), params);
        }
        scroll.addView(list);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout footer = new FrameLayout(app);
        footer.addView(new PopupChrome.Accent(app, 0xffac3fff), new FrameLayout.LayoutParams(-1, -1));
        Button menu = app.button("Game menu", gameMenu);
        menu.setTypeface(null, Typeface.BOLD);
        menu.setTextSize(16);
        menu.setTextColor(PopupChrome.WHITE);
        menu.setBackground(PopupChrome.primary(app, 17, 0xff5422d7, 0xff8330df, 0xffbc2fc5));
        menu.setPadding(dp(12), 0, dp(12), 0);
        Drawable home = app.getDrawable(R.drawable.ic_home_home);
        if (home != null) {
            home = home.mutate();
            home.setTint(PopupChrome.WHITE);
            home.setBounds(0, 0, dp(21), dp(21));
            menu.setCompoundDrawablesRelative(home, null, null, null);
        }
        menu.setCompoundDrawablePadding(dp(7));
        app.applyPressFeedback(menu);
        footer.addView(menu, new FrameLayout.LayoutParams(dp(216), dp(48), Gravity.CENTER));
        shell.addView(footer, new LinearLayout.LayoutParams(-1, dp(70)));
    }

    void showIn(Dialog dialog) {
        PopupChrome.show(app, dialog, shell, 480, 660, .48f);
    }

    private FrameLayout header(Runnable close) {
        FrameLayout header = new FrameLayout(app);
        header.addView(new TrophyArt(), new FrameLayout.LayoutParams(-1, -1));
        TextView title = text("Achievements", 24, PopupChrome.WHITE, true);
        title.setGravity(Gravity.CENTER);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        title.setShadowLayer(dp(1), 0, dp(1), 0xff2c0548);
        FrameLayout.LayoutParams heading = new FrameLayout.LayoutParams(-1, dp(38), Gravity.CENTER_HORIZONTAL);
        heading.topMargin = dp(72);
        header.addView(title, heading);
        Button dismiss = app.button("×", close);
        dismiss.setTextSize(24);
        dismiss.setTextColor(PopupChrome.WHITE);
        dismiss.setPadding(0, 0, 0, 0);
        dismiss.setContentDescription("Close Achievements");
        dismiss.setBackground(PopupChrome.action(app, 24, PopupChrome.VIOLET, 0xff261746));
        header.addView(dismiss, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END));
        return header;
    }

    private View card(Progress.Achievement achievement, int count, boolean done) {
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9), dp(7), dp(10), dp(7));
        int edge = done ? 0xff69d663 : 0xff8952ce;
        row.setBackground(PopupChrome.surface(app, 16, edge, done ? 0xff12363a : 0xff241946));
        row.addView(icon(achievement), new LinearLayout.LayoutParams(dp(58), dp(63)));

        LinearLayout details = column();
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(0, -2, 1f);
        detailsParams.setMarginStart(dp(8));
        row.addView(details, detailsParams);
        LinearLayout heading = new LinearLayout(app);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(achievement.title, 16, done ? PopupChrome.GOLD : PopupChrome.WHITE, true);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        if (done) {
            TextView check = text("✓", 16, 0xffecff9d, true);
            check.setGravity(Gravity.CENTER);
            check.setContentDescription("Completed");
            check.setBackground(PopupChrome.surface(app, 11, 0xff71ec3c, 0xff227113));
            heading.addView(check, new LinearLayout.LayoutParams(dp(24), dp(23)));
        }
        details.addView(heading);
        details.addView(text(achievement.description, 12, PopupChrome.MUTED, false));

        ProgressBar meter = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(achievement.goal);
        meter.setProgressDrawable(progressDrawable(done, achievement == Progress.Achievement.MASTER));
        meter.setProgress(count);
        meter.setContentDescription(achievement.title + " progress");
        LinearLayout.LayoutParams meterParams = new LinearLayout.LayoutParams(-1, dp(7));
        meterParams.topMargin = dp(5);
        details.addView(meter, meterParams);

        LinearLayout reward = new LinearLayout(app);
        reward.setGravity(Gravity.CENTER_VERTICAL);
        reward.addView(text(count + " / " + achievement.goal + "  ·  ", 12, PopupChrome.MUTED, false));
        ImageView coin = new ImageView(app);
        coin.setImageResource(R.drawable.coin_icon);
        coin.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        reward.addView(coin, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView amount = text(achievement.reward + " coins", 12, PopupChrome.GOLD, false);
        LinearLayout.LayoutParams amountParams = new LinearLayout.LayoutParams(-2, -2);
        amountParams.setMarginStart(dp(3));
        reward.addView(amount, amountParams);
        LinearLayout.LayoutParams rewardParams = new LinearLayout.LayoutParams(-1, -2);
        rewardParams.topMargin = dp(4);
        details.addView(reward, rewardParams);
        return row;
    }

    private View icon(Progress.Achievement achievement) {
        if (achievement == Progress.Achievement.MASTER) {
            ImageView trophy = new ImageView(app);
            trophy.setImageResource(R.drawable.ic_home_trophy);
            trophy.setColorFilter(0xffb5e3ff);
            trophy.setScaleType(ImageView.ScaleType.FIT_CENTER);
            trophy.setPadding(dp(8), dp(8), dp(8), dp(8));
            trophy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return trophy;
        }
        String glyph = switch (achievement) {
            case FIRST -> "🏅";
            case LEGEND -> "👑";
            case CAMPAIGN, ALL_STARS -> "🌟";
            case PERFECT, PERFECT_CAMPAIGN -> "💎";
            case SPEED -> "⏱";
            case DAILY -> "📅";
            case HUNTER -> "🎯";
            case STARS -> "⭐";
            case THEMES -> "🎨";
            default -> "🏆";
        };
        TextView icon = text(glyph, 34, PopupChrome.GOLD, true);
        icon.setGravity(Gravity.CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private Drawable progressDrawable(boolean done, boolean blue) {
        GradientDrawable track = new GradientDrawable();
        track.setColor(done ? 0xff2b533e : 0xff514475);
        track.setCornerRadius(dp(6));
        int top = done ? 0xffdfff89 : blue ? 0xffa5ffff : 0xffe9a1ff;
        int bottom = done ? 0xff42d21e : blue ? 0xff21a6e8 : 0xffa946e7;
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        fill.setCornerRadius(dp(6));
        LayerDrawable progress = new LayerDrawable(new Drawable[]{track,
                new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
        progress.setId(0, android.R.id.background);
        progress.setId(1, android.R.id.progress);
        return progress;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(app);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(null, Typeface.BOLD);
        return text;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(app);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int dp(int value) {
        return app.dp(value);
    }

    private final class TrophyArt extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Shader gold = new LinearGradient(-23, 2, 25, 28,
                new int[]{0xffe69415, 0xffffe16b, 0xffed9612, 0xffffc946}, null, Shader.TileMode.CLAMP);
        private final Shader glow = new RadialGradient(0, 35, 71,
                0xb5ffad38, 0x00ff7028, Shader.TileMode.CLAMP);

        TrophyArt() {
            super(app);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.translate(getWidth() / 2f, 0);
            float scale = getHeight() / 125f;
            canvas.scale(scale, scale);
            if (!app.reducedEffects && !app.highContrast) {
                paint.setColor(0xffffffff);
                paint.setShader(glow);
                canvas.drawCircle(0, 35, 71, paint);
                paint.setShader(null);
            }
            for (int side = 0; side < 2; side++) {
                canvas.save();
                if (side == 1) canvas.scale(-1, 1);
                for (int index = 0; index < 5; index++) {
                    float x = -57 + index * 5f, y = 37 + index * 7f;
                    leaf(canvas, x, y, -18 - index * 12f);
                    leaf(canvas, x + 5, y + 2, 28);
                }
                path.reset();
                path.moveTo(-18, 19);
                path.cubicTo(-43, 9, -41, 50, -14, 43);
                stroke(canvas, 0xffc66613, 6);
                stroke(canvas, 0xffffca4e, 3);
                canvas.restore();
            }
            path.reset();
            path.moveTo(-24, 14);
            path.cubicTo(-24, 63, 24, 63, 24, 14);
            path.close();
            paint.setShader(gold);
            paint.setColor(0xffffffff);
            canvas.drawPath(path, paint);
            paint.setShader(null);
            stroke(canvas, 0xffed920f, 1.4f);
            paint.setColor(0xffffe88a);
            canvas.drawOval(-26, 11, 26, 19, paint);
            paint.setColor(0xffffb63c);
            canvas.drawOval(-24, 12.6f, 24, 16.5f, paint);
            paint.setColor(0xffe28b18);
            canvas.drawRoundRect(-6, 50, 6, 66, 3, 3, paint);
            paint.setColor(0xffffc748);
            canvas.drawRoundRect(-18, 64, 18, 72, 3, 3, paint);
            paint.setColor(0xffffe375);
            canvas.drawRoundRect(-16, 64, 16, 66, 1, 1, paint);
            paint.setColor(0xffffec95);
            paint.setTextSize(24);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("★", 0, 44, paint);

            path.reset();
            path.moveTo(-113, 81);
            path.lineTo(-84, 72);
            path.lineTo(84, 72);
            path.lineTo(113, 81);
            path.lineTo(101, 93);
            path.lineTo(113, 108);
            path.lineTo(83, 104);
            path.lineTo(-83, 104);
            path.lineTo(-113, 108);
            path.lineTo(-101, 93);
            path.close();
            paint.setColor(0xff6330ac);
            canvas.drawPath(path, paint);
            paint.setColor(0xffa251df);
            canvas.drawRoundRect(-91, 72, 91, 106, 6, 6, paint);
            paint.setColor(0xff6f32bd);
            canvas.drawRoundRect(-90, 73, 90, 104, 5, 5, paint);
            canvas.restore();
        }

        private void leaf(Canvas canvas, float x, float y, float angle) {
            canvas.save();
            canvas.rotate(angle, x, y);
            path.reset();
            path.moveTo(x, y - 8);
            path.quadTo(x + 7, y - 1, x, y + 8);
            path.quadTo(x - 5, y, x, y - 8);
            paint.setShader(gold);
            paint.setColor(0xffffffff);
            canvas.drawPath(path, paint);
            paint.setShader(null);
            canvas.restore();
        }

        private void stroke(Canvas canvas, int color, float width) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(width);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
}
