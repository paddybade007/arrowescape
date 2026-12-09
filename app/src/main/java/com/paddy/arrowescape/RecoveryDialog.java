package com.paddy.arrowescape;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class RecoveryDialog {
    private final MainActivity app;
    private final GameStyle style;
    private final Dialog dialog;
    private final boolean animate;
    private final boolean timeout;
    private final int balance;
    private final LinearLayout panel;
    private final ImageView[] hearts = new ImageView[3];
    private final Button[] purchases = new Button[2];
    private TextView coins;
    private Button retry, home;
    private ValueAnimator coinAnimation;
    private boolean committed;

    RecoveryDialog(MainActivity app, boolean timeout, int balance) {
        this.app = app;
        this.timeout = timeout;
        this.balance = balance;
        style = app.style();
        animate = !app.reducedMotion && !app.reducedEffects;
        dialog = new Dialog(app);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        panel = column();
        panel.setPadding(dp(16), dp(14), dp(16), dp(12));
        GradientDrawable chrome = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{style.surface, ArrowColorProvider.blend(style.surface, style.control, .42f)});
        chrome.setCornerRadius(dp(24));
        chrome.setStroke(dp(1), style.border());
        panel.setBackground(chrome);
    }

    void dismiss() { dialog.dismiss(); }

    void show(Runnable onDismiss, Runnable onRetry, Runnable onHome) {
        TextView level = label("Level " + app.level, 13, style.muted(), true);
        level.setGravity(Gravity.CENTER);
        panel.addView(level);
        TextView title = label(timeout ? "Time’s Up" : "Out of Lives", 28, style.ink(), true);
        title.setGravity(Gravity.CENTER);
        add(panel, title, 2);

        if (!timeout) {
            LinearLayout row = new LinearLayout(app);
            row.setGravity(Gravity.CENTER);
            row.setContentDescription("0 of 3 lives");
            for (int i = 0; i < hearts.length; i++) {
                ImageView heart = icon(R.drawable.ic_heart_empty, style.error);
                heart.setAlpha(.76f);
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(dp(32), dp(32));
                slot.setMargins(dp(4), 0, dp(4), 0);
                row.addView(heart, slot);
                hearts[i] = heart;
            }
            add(panel, row, 8);
        }

        LinearLayout wallet = new LinearLayout(app);
        wallet.setGravity(Gravity.CENTER);
        wallet.addView(icon(R.drawable.ic_home_coin, style.gold()), new LinearLayout.LayoutParams(dp(22), dp(22)));
        coins = label("", 15, style.gold(), true);
        coins.setPadding(dp(6), 0, 0, 0);
        showBalance(balance);
        wallet.addView(coins);
        add(panel, wallet, 6);

        if (!timeout) {
            addOffer(0, "Extra Life +1", 1, R.drawable.ic_extra_life);
            addOffer(1, "Full Health +3", 3, R.drawable.ic_heart_full);
        }

        retry = button("Retry Level · Free", true, () -> leave(onRetry));
        home = button("Game menu", false, () -> leave(onHome));
        add(panel, retry, 9);
        add(panel, home, 4);
        ScrollView scroll = new ScrollView(app);
        scroll.setFillViewport(false);
        scroll.setClipToOutline(true);
        scroll.setBackground(surface(style.surface, style.border(), 24));
        scroll.addView(panel);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(closed -> {
            if (coinAnimation != null) coinAnimation.cancel();
            onDismiss.run();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(450, app.getResources().getConfiguration().screenWidthDp - 24);
            window.setLayout(dp(width), -2);
        }
        if (animate) {
            panel.setAlpha(.45f);
            panel.setTranslationY(dp(10));
            panel.animate().alpha(1).translationY(0).setDuration(200).start();
        }
    }

    private void addOffer(int index, String name, int lives, int image) {
        int cost = Progress.recoveryCost(lives);
        boolean affordable = balance >= cost;
        LinearLayout card = column();
        card.setPadding(dp(10), dp(7), dp(10), dp(6));
        card.setBackground(surface(style.control, style.border(), 14));
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(icon(image, style.accent), new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView title = label(name, 16, style.ink(), true);
        title.setPadding(dp(8), 0, 0, 0);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(label(cost + " coins", 13, style.ink(), true));
        card.addView(row);
        Button purchase = button(affordable ? "Restore Health" : "Not enough coins", false, () -> buy(lives));
        purchase.setEnabled(affordable);
        purchase.setAlpha(affordable ? 1f : .65f);
        purchase.setContentDescription((affordable ? "Restore " + name : name + ", not enough coins")
                + ", " + cost + " coins");
        purchases[index] = purchase;
        add(card, purchase, 4);
        add(panel, card, 7);
    }

    private void buy(int health) {
        if (committed || !app.purchaseRecovery(health)) return;
        committed = true;
        for (Button purchase : purchases) purchase.setEnabled(false);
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

    private Button button(String text, boolean primary, Runnable action) {
        Button button = new Button(app);
        button.setAllCaps(false);
        button.setText(text);
        button.setMinHeight(dp(48));
        button.setTextSize(14);
        button.setTypeface(null, Typeface.BOLD);
        int fill = primary ? style.accent : style.surface;
        button.setTextColor(primary ? ArrowColorProvider.monochrome(fill) : style.ink());
        button.setPadding(dp(8), dp(4), dp(8), dp(4));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(style.border()),
                surface(fill, style.border(), 12), null));
        app.applyPressFeedback(button);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private ImageView icon(int resource, int color) {
        ImageView view = new ImageView(app);
        view.setImageResource(resource);
        view.setColorFilter(color);
        view.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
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

    private void add(LinearLayout parent, android.view.View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    private GradientDrawable surface(int color, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setStroke(dp(1), border);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) { return app.dp(value); }
}
