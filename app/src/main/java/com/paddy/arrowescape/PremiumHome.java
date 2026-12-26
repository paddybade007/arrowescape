package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

final class PremiumHome {
    private final MainActivity app;
    private final Progress progress;
    private LinearLayout content;
    private Dialog dialog;
    private TextView countdown;
    private int countdownDay;
    private final Runnable updateCountdown = new Runnable() {
        @Override public void run() {
            if (countdown == null || !countdown.isAttachedToWindow()) return;
            long now = System.currentTimeMillis();
            if (Progress.day(now) != countdownDay) { daily(); return; }
            long seconds = Math.max(0, (Progress.nextDay(now) - now + 999) / 1000);
            countdown.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d",
                    seconds / 3600, seconds / 60 % 60, seconds % 60));
            countdown.postDelayed(this, 1000);
        }
    };

    PremiumHome(MainActivity app, Progress progress) {
        this.app = app;
        this.progress = progress;
    }

    void active(boolean active) {
        if (countdown != null) {
            countdown.removeCallbacks(updateCountdown);
            if (active) countdown.post(updateCountdown);
        }
    }

    boolean isShowing() { return dialog != null; }

    void dismiss() {
        if (dialog == null) return;
        Dialog closing = dialog;
        dialog = null;
        active(false);
        countdown = null;
        closing.dismiss();
    }

    void show() {
        Dialog menu = prepareDialog();
        content = null;
        GameMenuPanel panel = new GameMenuPanel(app, menu::dismiss);
        panel.addRow("Levels", "Choose and play levels",
                R.drawable.ic_menu_layers, 0xffe1c5ff, true, this::levels);
        panel.addRow("Daily Challenge", "A fresh puzzle every day",
                R.drawable.ic_menu_calendar, 0xffffbc48, false, this::daily);
        panel.addRow("Achievements", "Unlock badges & earn coins",
                R.drawable.ic_home_trophy, 0xffffc53d, false, this::achievements);
        panel.addRow("Themes", "Change look & feel",
                R.drawable.ic_palette, 0xffff89c4, false, app::showThemePicker);
        panel.addRow("Arrow Skins", "Customize arrow styles",
                R.drawable.ic_menu_sparkles, 0xffffcd54, false, () -> app.showThemePicker(true));
        panel.addUnlocks(progress);
        panel.showIn(menu);
    }

    void leaderboard() {
        Dialog page = prepareDialog();
        content = null;
        new LeaderboardScreen(app, page::dismiss).showIn(page);
    }

    void levels() {
        Dialog picker = prepareDialog();
        content = null;
        int selected = app.currentClassicLevel();
        if (selected < 1 || selected > progress.unlocked()) selected = progress.unlocked();
        new LevelPicker(app, progress, selected, picker::dismiss).showIn(picker);
    }

    void daily() {
        Dialog challengeDialog = prepareDialog();
        content = null;
        countdownDay = app.today();
        DailyChallengePanel challenge = new DailyChallengePanel(app, progress, countdownDay, challengeDialog::dismiss,
                () -> app.launch(Progress.Mode.DAILY, 1), this::history, this::show);
        countdown = challenge.countdown();
        challenge.showIn(challengeDialog);
        countdown.post(updateCountdown);
    }

    private void history() {
        page("Challenge history");
        int[] days = progress.completedHistory();
        if (days.length == 0) content.addView(label("Completed challenges will appear here.", 15, app.style().muted()), gap());
        for (int day : days) {
            content.addView(action(dateLabel(day) + "  ·  Replay", () -> app.launchArchive(day), false), gap());
        }
    }

    void achievements() {
        Dialog achievementDialog = prepareDialog();
        content = null;
        new AchievementsPanel(app, progress, achievementDialog::dismiss, this::show).showIn(achievementDialog);
    }

    void settings() {
        Dialog settingsDialog = prepareDialog();
        content = null;
        new SettingsPanel(app, progress).showIn(settingsDialog, this::show);
    }

    private Dialog prepareDialog() {
        active(false);
        countdown = null;
        if (dialog == null) {
            dialog = new Dialog(app);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Dialog opened = dialog;
            dialog.setOnDismissListener(ignored -> {
                if (dialog != opened) return;
                active(false);
                countdown = null;
                dialog = null;
                app.gameMenuClosed();
            });
        }
        return dialog;
    }

    private void page(String title) {
        prepareDialog();

        LinearLayout popup = new LinearLayout(app);
        popup.setOrientation(LinearLayout.VERTICAL);
        popup.setPadding(dp(14), dp(8), dp(14), dp(14));
        popup.setBackground(surface(app.style().surface, app.style().border(), 20));
        LinearLayout header = new LinearLayout(app);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label(title, 22, app.style().ink());
        heading.setTypeface(null, Typeface.BOLD);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = action("×", () -> dialog.dismiss(), false);
        close.setContentDescription("Close " + title);
        header.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        popup.addView(header);

        content = new LinearLayout(app);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(content);
        popup.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (!title.equals("Game menu")) {
            popup.addView(action("Game menu", this::show, false), gap());
        }
        dialog.setContentView(popup);
        if (!dialog.isShowing()) dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            android.content.res.Configuration configuration = app.getResources().getConfiguration();
            window.setLayout(dp(Math.min(480, configuration.screenWidthDp - 24)),
                    dp(Math.min(660, configuration.screenHeightDp * 4 / 5)));
        }
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(app);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(12), dp(12), dp(12));
        panel.setBackground(surface(app.style().surface, app.style().border(), 16));
        return panel;
    }

    private Button action(String label, Runnable task, boolean primary) {
        Button button = app.button(label, task);
        button.setMinHeight(dp(primary ? 58 : 48));
        button.setTextSize(primary ? 17 : 14);
        button.setTextColor(primary ? ArrowColorProvider.monochrome(app.style().accent) : app.style().ink());
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x38cddfff),
                surface(primary ? app.style().accent : app.style().surface, primary ? app.style().accent : app.style().border(), 12), null));
        button.setPadding(dp(8), dp(5), dp(8), dp(5));
        app.applyPressFeedback(button);
        return button;
    }

    private ProgressBar meter(int max, int value) {
        ProgressBar meter = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(max);
        meter.setProgress(value, true);
        meter.setProgressTintList(ColorStateList.valueOf(app.style().accent));
        return meter;
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(app);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private GradientDrawable surface(int fill, int border, int radius) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(fill);
        surface.setCornerRadius(dp(radius));
        surface.setStroke(dp(1), border);
        return surface;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(7);
        return params;
    }

    private int dp(int value) { return app.dp(value); }

    static String dateLabel(int day) { return formatDay(day, "EEE, MMM d, yyyy"); }
    static String dateShort(int day) { return formatDay(day, "MMM d"); }
    private static String formatDay(int day, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(day * 86_400_000L));
    }
}
