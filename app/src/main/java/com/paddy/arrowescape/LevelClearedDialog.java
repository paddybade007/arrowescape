package com.paddy.arrowescape;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;
import java.util.Random;

final class LevelClearedDialog {
    private static final int SURFACE = 0xff19132f;
    private static final int STAT_SURFACE = 0xff221a3c;
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private final MainActivity app;
    private final Dialog dialog;
    private final Progress.Result result;
    private final int seconds, moves, mistakes, hints;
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
        boolean animate = !app.reducedEffects;
        LinearLayout panel = column();
        panel.setPadding(app.dp(16), app.dp(18), app.dp(16), app.dp(16));

        Confetti confetti = animate ? new Confetti(app) : null;
        FrameLayout header = confetti == null ? new FrameLayout(app) : confetti;
        LinearLayout heading = column();
        add(heading, label("Congratulations!", 15, PopupChrome.CYAN, true), 0);
        add(heading, label("Level Cleared!", 30, PopupChrome.WHITE, true), 2);
        add(heading, rating(), 6);
        header.addView(heading, new FrameLayout.LayoutParams(-1, -2));
        add(panel, header, 0);

        String reward = result.earned > 0 ? "+" + result.earned + " coins" : "Best reward already earned";
        add(panel, label(reward, 14, PopupChrome.GOLD, true), 6);

        LinearLayout stats = new LinearLayout(app);
        stats.setPadding(app.dp(4), app.dp(10), app.dp(4), app.dp(10));
        stats.setBackground(PopupChrome.surface(app, 16, 0xff62528f, STAT_SURFACE));
        stat(stats, seconds + "s", "Time");
        stat(stats, Integer.toString(moves), "Moves");
        stat(stats, Integer.toString(mistakes), "Mistakes");
        stat(stats, Integer.toString(hints), "Hints");
        add(panel, stats, 16);

        String best = result.best ? "New personal best" : "Personal best";
        add(panel, label(best + " · " + result.bestSeconds + "s", 13, PopupChrome.MUTED, false), 10);
        if (!result.achievements.isEmpty()) {
            add(panel, label("Unlocked · " + result.achievements, 13, PopupChrome.GOLD, false), 6);
        }

        LinearLayout actions = new LinearLayout(app);
        action(actions, "Replay", next == null, replay);
        action(actions, "Menu", false, menu);
        if (next != null) action(actions, "Next", true, next);
        add(panel, actions, 16);

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackground(PopupChrome.surface(app, 26, PopupChrome.VIOLET, SURFACE));
        scroll.addView(panel);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(closed -> onDismiss.run());
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.68f);
            window.setWindowAnimations(0);
        }
        if (animate) {
            scroll.setAlpha(0f);
            scroll.setTranslationY(app.dp(12));
        }
        dialog.show();
        if (window != null) {
            int screenWidth = app.getResources().getConfiguration().screenWidthDp;
            window.setLayout(app.dp(Math.min(400, Math.max(1, screenWidth - 24))), -2);
        }
        if (confetti != null) {
            scroll.animate().alpha(1f).translationY(0f).setDuration(220).start();
            confetti.start();
        }
    }

    private LinearLayout rating() {
        LinearLayout stars = new LinearLayout(app);
        stars.setGravity(Gravity.CENTER);
        stars.setContentDescription(String.format(Locale.getDefault(), "%d out of 3 stars", result.stars));
        stars.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        for (int i = 0; i < 3; i++) {
            boolean earned = i < result.stars;
            TextView star = label(earned ? "★" : "☆", 27,
                    earned ? PopupChrome.GOLD : PopupChrome.MUTED, true);
            star.setPadding(app.dp(3), 0, app.dp(3), 0);
            star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            stars.addView(star);
        }
        return stars;
    }

    private void stat(LinearLayout row, String value, String title) {
        LinearLayout cell = column();
        cell.setPadding(app.dp(2), 0, app.dp(2), 0);
        cell.setGravity(Gravity.CENTER);
        cell.setContentDescription(title + ", " + value);
        cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        TextView number = label(value, 16, PopupChrome.WHITE, true);
        TextView caption = label(title, 12, PopupChrome.MUTED, false);
        number.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        add(cell, number, 0);
        add(cell, caption, 2);
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void action(LinearLayout row, String title, boolean primary, Runnable run) {
        Button button = new Button(app);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(primary ? SURFACE : PopupChrome.WHITE);
        button.setTypeface(BOLD);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(app.dp(48));
        button.setMinimumHeight(app.dp(48));
        button.setPadding(app.dp(4), app.dp(8), app.dp(4), app.dp(8));
        button.setStateListAnimator(null);
        button.setBackground(primary
                ? PopupChrome.primary(app, 14, 0xffa0f8ff, PopupChrome.CYAN, 0xff70bcff)
                : PopupChrome.action(app, 14, 0xff75629d, STAT_SURFACE));
        app.applyPressFeedback(button);
        button.setOnClickListener(view -> {
            if (leaving) return;
            leaving = true;
            dismiss();
            run.run();
        });
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() != 0) layout.setMarginStart(app.dp(8));
        row.addView(button, layout);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(app);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(app);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(BOLD);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private void add(LinearLayout parent, View child, int spacing) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = app.dp(spacing);
        parent.addView(child, layout);
    }

    private static final class Confetti extends FrameLayout {
        private static final int[] COLORS = {
                PopupChrome.CYAN, PopupChrome.GOLD, 0xfffa77b9, 0xffb390ff, 0xff7df2a9
        };

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Particle[] particles = new Particle[36];
        private final float density;
        private ValueAnimator animator;
        private float progress;

        Confetti(MainActivity app) {
            super(app);
            density = getResources().getDisplayMetrics().density;
            setWillNotDraw(false);
            Random random = new Random();
            for (int i = 0; i < particles.length; i++) {
                particles[i] = new Particle(i, random);
            }
        }

        void start() {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1500);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(value -> {
                progress = (float) value.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (progress <= 0f || progress >= 1f) return;
            for (Particle particle : particles) {
                float time = (progress - particle.delay) / (1f - particle.delay);
                if (time <= 0f) continue;
                float x = (.5f + particle.side * (particle.origin + particle.spread * time)) * getWidth();
                float y = (.68f - particle.lift * time + 1.8f * time * time) * getHeight();
                float fade = Math.min(1f, Math.min(time * 12f, (1f - time) * 2.8f));
                float size = particle.size * density;
                paint.setColor(particle.color);
                paint.setAlpha(Math.round(255f * fade));
                if (particle.round) {
                    canvas.drawCircle(x, y, size * .56f, paint);
                } else {
                    canvas.save();
                    canvas.rotate(particle.spin * time, x, y);
                    canvas.drawRoundRect(x - size, y - size * .44f, x + size, y + size * .44f,
                            density, density, paint);
                    canvas.restore();
                }
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (animator != null) {
                animator.removeAllUpdateListeners();
                animator.cancel();
                animator = null;
            }
            super.onDetachedFromWindow();
        }
    }

    private static final class Particle {
        final int side, color;
        final boolean round;
        final float origin, spread, lift, delay, spin, size;

        Particle(int index, Random random) {
            side = index % 2 == 0 ? 1 : -1;
            color = Confetti.COLORS[index % Confetti.COLORS.length];
            round = index % 3 == 0;
            origin = .24f + random.nextFloat() * .10f;
            spread = .08f + random.nextFloat() * .26f;
            lift = 1.05f + random.nextFloat() * .95f;
            delay = random.nextFloat() * .22f;
            spin = side * (150f + random.nextFloat() * 430f);
            size = 2f + random.nextFloat() * 2.4f;
        }
    }
}
