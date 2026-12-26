package com.paddy.arrowescape;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class RecoveryDialog {
    private static final int WHITE = 0xfff7f7ff;
    private static final int MUTED = 0xffc1cae3;
    private static final int GOLD = 0xffffdd65;
    private static final int PINK = 0xffff6688;
    private static final int BLUE = 0xff64afff;
    private static final int VIOLET = 0xffa575ff;

    private final MainActivity app;
    private final Dialog dialog;
    private final boolean animate;
    private final boolean timeout;
    private final int balance;
    private final LinearLayout panel;
    private final ImageView[] hearts = new ImageView[3];
    private final LinearLayout[] offers = new LinearLayout[2];
    private TextView coins;
    private Button restore, retry, home;
    private ValueAnimator coinAnimation;
    private int selectedHealth;
    private boolean committed;

    RecoveryDialog(MainActivity app, boolean timeout, int balance) {
        this.app = app;
        this.timeout = timeout;
        this.balance = balance;
        animate = !app.reducedEffects;
        dialog = new Dialog(app);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        panel = column();
        panel.setPadding(dp(14), dp(10), dp(14), dp(14));
    }

    void dismiss() { dialog.dismiss(); }

    void show(Runnable onDismiss, Runnable onRetry, Runnable onHome) {
        GameStyle style = app.style();
        int ink = timeout ? style.ink() : WHITE;
        TextView level = label("Level " + app.level, 14, timeout ? style.muted() : WHITE, true);
        level.setGravity(Gravity.CENTER);
        level.setPadding(dp(14), dp(4), dp(14), dp(4));
        if (!timeout) level.setBackground(surface(0xff543088, 0xff26184c, VIOLET, 16));
        center(panel, level, 0);
        TextView title = label(timeout ? "Time’s Up" : "Out of Lives", 27, ink, true);
        title.setGravity(Gravity.CENTER);
        if (!timeout && !app.reducedEffects) title.setShadowLayer(dp(7), 0, dp(1), 0x99f43b91);
        add(panel, title, 4);
        if (!timeout) addHearts();
        addWallet(timeout ? style.gold() : GOLD);

        if (!timeout) {
            addOffer(0, 1, "Extra Life +1", "Get 1 life and continue playing");
            addOffer(1, 3, "Full Health +3", "Restore all 3 lives");
            restore = button("Restore Health", R.drawable.ic_heart_full, WHITE,
                    surface(0xff53df63, 0xff00833c, 0xff83f4a2, 16), () -> buy(selectedHealth));
            selectOffer(balance >= Progress.recoveryCost(1) ? 1 : 0);
            add(panel, restore, 10);
        }

        retry = button("Retry Level · Free", timeout ? 0 : R.drawable.ic_restart,
                timeout ? ArrowColorProvider.monochrome(style.accent) : WHITE,
                timeout ? surface(style.accent, style.accent, style.border(), 12)
                        : surface(0xff39c7fa, 0xff0873d6, 0xff6ce8ff, 16), () -> leave(onRetry));
        home = button(timeout ? "Game menu" : "Game Menu", timeout ? 0 : R.drawable.ic_home_home, ink,
                timeout ? surface(style.surface, style.surface, style.border(), 12)
                        : surface(0xff222b48, 0xff171b31, 0xff7988b7, 14), () -> leave(onHome));
        add(panel, retry, 7);
        add(panel, home, 7);

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToOutline(true);
        scroll.setBackground(timeout ? surface(style.surface, style.surface, style.border(), 24)
                : surface(0xff182747, 0xff170f2e, 0xff899eff, 24));
        scroll.addView(panel);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(closed -> {
            if (coinAnimation != null) coinAnimation.cancel();
            onDismiss.run();
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            if (!timeout) window.setDimAmount(.55f);
        }
        dialog.show();
        if (window != null) {
            int screenWidth = app.getResources().getConfiguration().screenWidthDp;
            int width = timeout ? screenWidth - 24
                    : Math.min(screenWidth - 20, Math.max(300, Math.round(screenWidth * .82f)));
            window.setLayout(dp(Math.min(450, width)), -2);
        }
        if (animate) {
            panel.setAlpha(.45f);
            panel.setTranslationY(dp(10));
            panel.animate().alpha(1).translationY(0).setDuration(200).start();
        }
    }

    private void addHearts() {
        BrokenHeart art = new BrokenHeart();
        panel.addView(art, new LinearLayout.LayoutParams(-1, dp(48)));
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER);
        row.setContentDescription("0 of 3 lives");
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        for (int i = 0; i < hearts.length; i++) {
            ImageView heart = icon(R.drawable.ic_heart_empty, PINK);
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(dp(29), dp(24));
            slot.setMargins(dp(5), 0, dp(5), 0);
            row.addView(heart, slot);
            hearts[i] = heart;
        }
        add(panel, row, 0);
    }

    private void addWallet(int color) {
        LinearLayout wallet = new LinearLayout(app);
        wallet.setGravity(Gravity.CENTER);
        wallet.setPadding(dp(13), dp(3), dp(13), dp(3));
        if (!timeout) wallet.setBackground(surface(0xff302743, 0xff211f34, 0xff65557a, 14));
        wallet.addView(icon(R.drawable.coin_icon, 0), new LinearLayout.LayoutParams(dp(20), dp(20)));
        coins = label("", 15, color, true);
        coins.setPadding(dp(6), 0, 0, 0);
        showBalance(balance);
        wallet.addView(coins);
        center(panel, wallet, 6);
    }

    private void addOffer(int index, int health, String name, String description) {
        int cost = Progress.recoveryCost(health);
        LinearLayout row = new LinearLayout(app) {
            @Override public CharSequence getAccessibilityClassName() {
                return android.widget.Button.class.getName();
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(46));
        row.setPadding(dp(8), dp(4), dp(8), dp(4));
        row.addView(icon(health == 1 ? R.drawable.ic_extra_life : R.drawable.ic_heart_full, PINK),
                new LinearLayout.LayoutParams(dp(27), dp(27)));
        LinearLayout words = column();
        words.setPaddingRelative(dp(7), 0, dp(4), 0);
        words.addView(label(name, 14, WHITE, true));
        words.addView(label(description, 10, MUTED, false));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        View divider = new View(app);
        divider.setBackgroundColor(0xff7182ad);
        row.addView(divider, new LinearLayout.LayoutParams(dp(1), dp(23)));

        ImageView coin = icon(R.drawable.coin_icon, 0);
        LinearLayout.LayoutParams coinParams = new LinearLayout.LayoutParams(dp(17), dp(17));
        coinParams.setMarginStart(dp(8));
        coinParams.setMarginEnd(dp(4));
        row.addView(coin, coinParams);
        row.addView(label(cost + " coins", 13, GOLD, true));
        row.setContentDescription(name + ", " + description + ", " + cost + " coins"
                + (balance < cost ? ", not enough coins" : ""));
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        row.setOnClickListener(view -> selectOffer(health));
        row.setEnabled(balance >= cost);
        row.setFocusable(true);
        offers[index] = row;
        add(panel, row, index == 0 ? 9 : 5);
    }

    private void selectOffer(int health) {
        selectedHealth = health;
        for (int i = 0; i < offers.length; i++) {
            LinearLayout row = offers[i];
            boolean selected = health == (i == 0 ? 1 : 3);
            int edge = i == 0 ? BLUE : VIOLET;
            row.setSelected(selected);
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40ffffff),
                    surface(i == 0 ? 0xff203d66 : 0xff3c275d,
                            i == 0 ? 0xff131e37 : 0xff231935, selected ? edge : (i == 0 ? 0xff4a76b7 : 0xff7852af), 12),
                    null));
        }
        restore.setEnabled(health != 0);
        restore.setAlpha(health != 0 ? 1f : .45f);
        restore.setContentDescription(health == 0 ? "Restore Health, not enough coins"
                : "Restore Health, " + health + (health == 1 ? " life, " : " lives, ")
                        + Progress.recoveryCost(health) + " coins");
    }

    private void buy(int health) {
        if (committed || !app.purchaseRecovery(health)) return;
        committed = true;
        for (LinearLayout offer : offers) offer.setEnabled(false);
        restore.setEnabled(false);
        retry.setEnabled(false);
        home.setEnabled(false);
        if (app.haptics) panel.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        for (int i = 0; i < health; i++) {
            ImageView heart = hearts[i];
            heart.setImageResource(R.drawable.ic_heart_full);
            heart.setAlpha(1f);
            if (animate) {
                heart.setScaleX(.72f);
                heart.setScaleY(.72f);
                heart.animate().scaleX(1f).scaleY(1f).setStartDelay(i * 45L).setDuration(180).start();
            }
        }
        ((LinearLayout) hearts[0].getParent()).setContentDescription(health + " of 3 lives");
        int finalBalance = balance - Progress.recoveryCost(health);
        if (!animate) {
            showBalance(finalBalance);
            dialog.dismiss();
            return;
        }
        coinAnimation = ValueAnimator.ofInt(balance, finalBalance);
        coinAnimation.setDuration(340);
        coinAnimation.addUpdateListener(value -> showBalance((int) value.getAnimatedValue()));
        coinAnimation.start();
        panel.postDelayed(() -> { if (dialog.isShowing()) dialog.dismiss(); }, 370);
    }

    private void leave(Runnable action) {
        if (committed) return;
        committed = true;
        dialog.dismiss();
        action.run();
    }

    private void showBalance(int amount) { coins.setText(amount + " coins"); }

    private Button button(String text, int image, int color, Drawable background, Runnable action) {
        Button button = new Button(app);
        button.setAllCaps(false);
        button.setText(text);
        button.setMinHeight(dp(40));
        button.setMinimumHeight(dp(40));
        button.setTextSize(15);
        button.setTypeface(null, Typeface.BOLD);
        button.setTextColor(color);
        button.setPadding(dp(8), dp(4), dp(8), dp(4));
        if (image != 0) {
            Drawable glyph = app.getDrawable(image);
            if (glyph != null) {
                glyph.mutate().setTint(color);
                glyph.setBounds(0, 0, dp(17), dp(17));
                android.text.SpannableString caption = new android.text.SpannableString("\uFFFC   " + text);
                caption.setSpan(new android.text.style.ImageSpan(glyph, android.text.style.ImageSpan.ALIGN_BASELINE),
                        0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                button.setText(caption);
                button.setContentDescription(text);
            }
        }
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff), background, null));
        app.applyPressFeedback(button);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private ImageView icon(int resource, int color) {
        ImageView view = new ImageView(app);
        view.setImageResource(resource);
        if (color != 0) view.setColorFilter(color);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(app);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(app);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void add(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    private void center(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    private GradientDrawable surface(int top, int bottom, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        drawable.setStroke(Math.max(1, dp(1)), border);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) { return app.dp(value); }

    private final class BrokenHeart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pulse = new Path();
        private final Path heart = new Path();
        private final Path crack = new Path();
        private final Shader fill = new LinearGradient(0, -22, 0, 22,
                0xffff9eb3, 0xffff214e, Shader.TileMode.CLAMP);

        BrokenHeart() {
            super(app);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            pulse.moveTo(-104, 3);
            pulse.lineTo(-59, 3);
            pulse.lineTo(-54, 0);
            pulse.lineTo(-49, 6);
            pulse.lineTo(-43, -13);
            pulse.lineTo(-39, 17);
            pulse.lineTo(-34, 2);
            pulse.lineTo(-24, 3);
            pulse.moveTo(24, 3);
            pulse.lineTo(42, 3);
            pulse.lineTo(47, -11);
            pulse.lineTo(51, 15);
            pulse.lineTo(57, 1);
            pulse.lineTo(62, 3);
            pulse.lineTo(104, 3);
            heart.moveTo(0, -12);
            heart.cubicTo(-15, -33, -45, -9, -19, 11);
            heart.lineTo(0, 24);
            heart.lineTo(19, 11);
            heart.cubicTo(45, -9, 15, -33, 0, -12);
            heart.close();
            crack.moveTo(1, -13);
            crack.lineTo(-5, -5);
            crack.lineTo(4, 2);
            crack.lineTo(-2, 10);
            crack.lineTo(1, 17);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            float scale = Math.min(getWidth() / 220f, getHeight() / 55f);
            canvas.scale(scale, scale);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(0xffed588a);
            canvas.drawPath(pulse, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(fill);
            if (!app.reducedEffects) paint.setShadowLayer(8, 0, 0, 0xffef2670);
            canvas.drawPath(heart, paint);
            paint.clearShadowLayer();
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xffb31a48);
            paint.setStrokeWidth(3.5f);
            canvas.drawPath(crack, paint);
            canvas.restore();
        }
    }
}
