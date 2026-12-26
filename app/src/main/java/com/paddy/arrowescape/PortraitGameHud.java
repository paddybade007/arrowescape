package com.paddy.arrowescape;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PortraitGameHud extends LinearLayout {
    static final int TITLE_SURFACE = 0xff181130;
    static final int TEXT = 0xfff6f3ff;
    private static final int DIVIDER = 0xff553478;
    private static final int GOLD = 0xffffb04d;
    private static final int STATUS_HEIGHT = 51;
    private static final int[] TITLE_RIM = {0xffc092ff, 0xff6d37c3, 0xfffa55db};
    private static final int[] TITLE_FILL = {0xff633893, TITLE_SURFACE, TITLE_SURFACE, 0xff622676};
    private static final int[] SHORTCUT_RIM = {0xff8966df, 0xff372a82, 0xff525ed0};
    private static final int[] SHORTCUT_FILL = {0xff2f2458, 0xff10142f, 0xff141334, 0xff272452};
    private static final int[] STATUS_RIM = {0xff5943ac, 0xff242956, 0xff7246c9};
    private static final int[] STATUS_FILL = {0xff1a1635, 0xff101329, 0xff15102c};
    private static final int[] POWER_RIM = {0xffffe395, 0xff966125, 0xfff0c771};
    private static final int[] POWER_FILL = {0xff6b4b2e, 0xff1e1937, 0xff15152f, 0xff60442b};
    private static final int CONTROL_SIZE = 48;

    private final MainActivity app;
    private final TextView remaining;
    private final LinearLayout shortcuts;
    private final LinearLayout status;
    private Control music;
    private Control autoEscape;

    PortraitGameHud(MainActivity app, TextView level, TextView remaining, View hearts,
                    View wallet, TextView clock) {
        super(app);
        this.app = app;
        this.remaining = remaining;
        setOrientation(VERTICAL);
        setPaddingRelative(dp(8), dp(8), dp(8), 0);

        shortcuts = new LinearLayout(app);
        shortcuts.setGravity(Gravity.CENTER_VERTICAL);
        addView(scrollable(shortcuts), new LayoutParams(LayoutParams.MATCH_PARENT, dp(CONTROL_SIZE)));

        level.setGravity(Gravity.CENTER);
        level.setMinWidth(dp(108));
        level.setBackground(ripple(tile(20, TITLE_RIM, TITLE_FILL)));
        level.setPaddingRelative(dp(9), 0, dp(9), 0);
        shortcuts.addView(level, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(36)));
        addDivider(shortcuts, 24, 5);

        status = new LinearLayout(app);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setBackground(tile(26, STATUS_RIM, STATUS_FILL));
        status.setPaddingRelative(dp(7), 0, dp(5), 0);
        LayoutParams statusParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(STATUS_HEIGHT));
        statusParams.topMargin = dp(5);
        addView(status, statusParams);

        LinearLayout stats = new LinearLayout(app);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        remaining.setTextSize(17);
        remaining.setTypeface(null, Typeface.BOLD);
        remaining.setGravity(Gravity.CENTER);
        remaining.setBackground(gradient(17, new int[]{0xff232654, 0xff131730}));
        remaining.setPaddingRelative(dp(7), 0, dp(7), 0);
        stats.addView(remaining, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(34)));

        addDivider(stats, 20, 6);
        stats.addView(hearts, new LayoutParams(dp(62), dp(22)));
        addStat(stats, clock);
        addStat(stats, wallet);
        status.addView(scrollable(stats), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
    }

    void addShortcut(String symbol, String label, Runnable action) {
        shortcuts.addView(new Control(symbol, label, null, action), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
    }

    void addMusicShortcut(Runnable action) {
        music = new Control("🎵", "Music", null, action);
        shortcuts.addView(music, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
    }

    void addPowers(Runnable hint, Runnable auto) {
        status.addView(new Control("💡", "Hint, unlimited", "∞", hint),
                new LayoutParams(dp(CONTROL_SIZE), dp(CONTROL_SIZE)));
        autoEscape = new Control("🚀", "Auto Escape", "0", auto);
        status.addView(autoEscape, new LayoutParams(dp(CONTROL_SIZE), dp(CONTROL_SIZE)));
    }

    void setMusicEnabled(boolean enabled) {
        if (music == null) return;
        music.glyph.setAlpha(enabled ? 1f : .7f);
        music.setLabel(enabled ? "Turn music off" : "Turn music on");
    }

    void setRemaining(int count) {
        SpannableString label = new SpannableString("↗ " + count);
        label.setSpan(new ForegroundColorSpan(GOLD), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        remaining.setText(label);
    }

    void setAutoStock(int stock, int cost) {
        autoEscape.badge.setText(String.valueOf(stock));
        autoEscape.setLabel(stock > 0 ? "Auto Escape, " + stock + " in stock"
                : "Auto Escape, " + cost + " coins");
    }

    void refreshPressFeedback() {
        for (int i = 0; i < shortcuts.getChildCount(); i++) {
            View child = shortcuts.getChildAt(i);
            if (child.isClickable()) app.applyPressFeedback(child);
        }
        for (int i = 1; i < status.getChildCount(); i++) {
            app.applyPressFeedback(status.getChildAt(i));
        }
    }

    private void addStat(LinearLayout stats, View view) {
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.setMarginStart(dp(8));
        stats.addView(view, params);
    }

    private HorizontalScrollView scrollable(LinearLayout content) {
        HorizontalScrollView scroll = new HorizontalScrollView(app);
        scroll.setFillViewport(true);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(content, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        return scroll;
    }

    private void addDivider(LinearLayout row, int height, int margin) {
        View divider = new View(app);
        divider.setBackgroundColor(DIVIDER);
        LayoutParams params = new LayoutParams(dp(1), dp(height));
        params.setMarginStart(dp(margin));
        params.setMarginEnd(dp(margin));
        row.addView(divider, params);
    }

    private Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x44d4c5ff), content, null);
    }

    private Drawable tile(int radius, int[] rim, int[] fill) {
        LayerDrawable layers = new LayerDrawable(new Drawable[]{
                gradient(radius, rim), gradient(radius - 1, fill)
        });
        int inset = dp(1);
        layers.setLayerInset(1, inset, inset, inset, inset);
        return layers;
    }

    private GradientDrawable gradient(int radius, int[] colors) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) { return app.dp(value); }

    private final class Control extends FrameLayout {
        private final TextView glyph;
        private final TextView badge;

        Control(String symbol, String label, String count, Runnable action) {
            super(app);
            boolean power = count != null;
            setMinimumWidth(dp(power ? CONTROL_SIZE : 34));
            setSoundEffectsEnabled(false);
            setFocusable(true);
            setOnClickListener(view -> app.runGameShortcut(action));
            setLabel(label);

            glyph = new TextView(app);
            glyph.setGravity(Gravity.CENTER);
            glyph.setIncludeFontPadding(false);
            glyph.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            glyph.setText(symbol);
            glyph.setTextSize(power ? 22 : 19);
            glyph.setTextColor(TEXT);
            glyph.setBackground(ripple(power ? tile(21, POWER_RIM, POWER_FILL)
                    : tile(7, SHORTCUT_RIM, SHORTCUT_FILL)));
            glyph.setDuplicateParentStateEnabled(true);
            addView(glyph, new FrameLayout.LayoutParams(
                    dp(power ? 39 : 32), dp(power ? 39 : 35), Gravity.CENTER));

            badge = count == null ? null : new TextView(app);
            if (badge != null) {
                badge.setText(count);
                badge.setTextSize(11);
                badge.setTextColor(Color.WHITE);
                badge.setTypeface(null, Typeface.BOLD);
                badge.setIncludeFontPadding(false);
                badge.setGravity(Gravity.CENTER);
                badge.setPaddingRelative(dp(4), 0, dp(4), 0);
                badge.setMinimumWidth(dp(18));
                badge.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                badge.setBackground(gradient(10, new int[]{0xff20b4ff, 0xff0868cd}));
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        LayoutParams.WRAP_CONTENT, dp(18), Gravity.TOP | Gravity.END);
                params.topMargin = dp(3);
                params.setMarginEnd(dp(1));
                addView(badge, params);
            }
        }

        void setLabel(String label) {
            setContentDescription(label);
            if (Build.VERSION.SDK_INT >= 26) setTooltipText(label);
        }

        @Override public CharSequence getAccessibilityClassName() {
            return Button.class.getName();
        }
    }
}
