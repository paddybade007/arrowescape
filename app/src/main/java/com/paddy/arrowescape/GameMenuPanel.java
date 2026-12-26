package com.paddy.arrowescape;

import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

final class GameMenuPanel {
    private static final int INK = PopupChrome.WHITE;
    private static final int MUTED = PopupChrome.MUTED;
    private final MainActivity app;
    private final LinearLayout shell;
    private final LinearLayout rows;

    GameMenuPanel(MainActivity app, Runnable close) {
        this.app = app;
        shell = column();
        shell.setBackground(PopupChrome.surface(app, 22, 0xffb65bff, 0xff190e36));
        shell.setClipToOutline(true);

        FrameLayout header = new FrameLayout(app);
        header.addView(new PopupChrome.Accent(app, 0xffb43cf7), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout bar = new LinearLayout(app);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPaddingRelative(dp(19), 0, dp(10), 0);
        TextView heading = label("Game Menu", 23, INK, true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setCompoundDrawablesRelative(icon(R.drawable.ic_menu_gamepad, 0xffe79aff, 28), null, null, null);
        heading.setCompoundDrawablePadding(dp(10));
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        bar.addView(heading, new LinearLayout.LayoutParams(0, -1, 1));
        Button dismiss = app.button("×", close);
        dismiss.setContentDescription("Close Game Menu");
        dismiss.setTextSize(25);
        dismiss.setTextColor(INK);
        dismiss.setGravity(Gravity.CENTER);
        dismiss.setIncludeFontPadding(false);
        dismiss.setPadding(0, 0, 0, 0);
        dismiss.setBackground(PopupChrome.action(app, 12, 0xff7943b1, 0xff28124a));
        app.applyPressFeedback(dismiss);
        bar.addView(dismiss, new LinearLayout.LayoutParams(dp(44), dp(44)));
        header.addView(bar, new FrameLayout.LayoutParams(-1, dp(54), Gravity.TOP));
        shell.addView(header, new LinearLayout.LayoutParams(-1, dp(69)));

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        rows = column();
        rows.setPadding(dp(12), 0, dp(12), dp(16));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
    }

    void addRow(String name, String description, int image, int tint, boolean primary, Runnable open) {
        Button row = app.button(name, open);
        SpannableString text = new SpannableString(name + "\n" + description);
        text.setSpan(new StyleSpan(Typeface.BOLD), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new RelativeSizeSpan(.76f), name.length() + 1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(MUTED), name.length() + 1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        row.setText(text);
        row.setTextSize(16);
        row.setTextColor(INK);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setIncludeFontPadding(false);
        row.setMinHeight(dp(primary ? 54 : 49));
        row.setPaddingRelative(dp(17), dp(4), dp(11), dp(4));
        row.setCompoundDrawablesRelative(icon(image, tint, 29), null,
                icon(R.drawable.ic_menu_next, INK, 19), null);
        row.setCompoundDrawablePadding(dp(13));
        row.setBackground(PopupChrome.action(app, 16, primary ? 0xffd29cff : 0xff8250be,
                primary ? 0xff6331b0 : 0xff251640));
        app.applyPressFeedback(row);
        add(rows, row, rows.getChildCount() == 0 ? 0 : 5);
    }

    void addUnlocks(Progress progress) {
        int clears = progress.completedClassicCount();
        int tier = clears / 2;
        int nextTheme = 0;
        while (nextTheme < GameStyle.ALL.length && progress.themeOwned(nextTheme, tier)) nextTheme++;

        ArrowColorMode nextSkin = null;
        int skinGoal = Integer.MAX_VALUE;
        for (ArrowColorMode mode : ArrowColorMode.values()) {
            int goal = progress.clearsForSkin(mode);
            if (goal < skinGoal && !progress.skinOwned(mode, tier)) {
                nextSkin = mode;
                skinGoal = goal;
            }
        }
        boolean hasTheme = nextTheme < GameStyle.ALL.length;
        if (!hasTheme && nextSkin == null) return;

        View divider = new View(app);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        divider.setBackgroundColor(0xff6d458d);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.setMargins(dp(10), dp(11), dp(10), dp(11));
        rows.addView(divider, dividerParams);

        LinearLayout card = column();
        card.setPadding(dp(13), dp(10), dp(11), dp(10));
        card.setBackground(PopupChrome.surface(app, 15, 0xffa43bdf, 0xff2b1648));
        TextView heading = label("Upcoming Unlocks", 15, INK, true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setCompoundDrawablesRelative(icon(R.drawable.ic_lock, PopupChrome.GOLD, 17), null, null, null);
        heading.setCompoundDrawablePadding(dp(8));
        card.addView(heading);

        LinearLayout details = new LinearLayout(app);
        details.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout progressRows = column();
        details.addView(progressRows, new LinearLayout.LayoutParams(0, -2, 1));
        if (hasTheme) {
            addReward(progressRows, "Theme · " + GameStyle.ALL[nextTheme].name, clears, nextTheme * 2,
                    R.drawable.ic_palette);
        }
        if (nextSkin != null) {
            addReward(progressRows, "Arrow skin · " + nextSkin.label, clears, skinGoal, R.drawable.ic_menu_sparkles);
        }

        ThemeManager.Selection current = app.themeSelection();
        int theme = hasTheme ? nextTheme : current.theme();
        ArrowColorMode mode = hasTheme ? ArrowColorMode.THEME : nextSkin;
        FrameLayout thumbnail = new FrameLayout(app);
        thumbnail.setPadding(dp(2), dp(2), dp(2), dp(2));
        thumbnail.setBackground(PopupChrome.surface(app, 8, 0xffa43bdf, 0xff291c49));
        ThemePreviewView preview = new ThemePreviewView(app, GameStyle.ALL[theme], app.highContrast);
        preview.preview(new ThemeManager.Selection(theme, mode, current.customColor(), 0, current.effects()));
        thumbnail.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams thumbnailParams = new LinearLayout.LayoutParams(dp(47), dp(49));
        thumbnailParams.setMarginStart(dp(8));
        details.addView(thumbnail, thumbnailParams);
        add(card, details, 4);
        add(rows, card, 0);
    }

    private void addReward(LinearLayout parent, String name, int clears, int goal, int image) {
        LinearLayout line = new LinearLayout(app);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(name, 11, INK, false);
        title.setCompoundDrawablesRelative(icon(image, 0xffd9aaff, 14), null, null, null);
        title.setCompoundDrawablePadding(dp(5));
        line.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView count = label(clears + " / " + goal + " levels", 11, MUTED, false);
        count.setPaddingRelative(dp(4), 0, 0, 0);
        line.addView(count);
        add(parent, line, parent.getChildCount() == 0 ? 0 : 6);
        ProgressBar meter = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        meter.setProgressDrawable(NeonGameChrome.meter(app));
        meter.setMax(goal);
        meter.setProgress(clears, true);
        meter.setContentDescription(name + " progress");
        LinearLayout.LayoutParams meterParams = new LinearLayout.LayoutParams(-1, dp(8));
        meterParams.topMargin = dp(4);
        parent.addView(meter, meterParams);
    }

    void showIn(Dialog dialog) {
        PopupChrome.show(app, dialog, shell, 480, 660, .64f);
        Window window = dialog.getWindow();
        if (window != null) window.setLayout(window.getAttributes().width, -2);
    }

    private Drawable icon(int resource, int tint, int size) {
        Drawable drawable = app.getDrawable(resource);
        if (drawable != null) {
            drawable = drawable.mutate();
            drawable.setTint(tint);
            drawable.setBounds(0, 0, dp(size), dp(size));
        }
        return drawable;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView label = new TextView(app);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        if (bold) label.setTypeface(null, Typeface.BOLD);
        return label;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(app);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private void add(LinearLayout parent, View child, int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(topMargin);
        parent.addView(child, params);
    }

    private int dp(int value) { return app.dp(value); }
}
