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
import android.widget.Switch;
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
            countdown.setText(String.format(Locale.getDefault(), "Next challenge in %02d:%02d:%02d",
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
        page("Game menu");
        content.addView(action("Levels", this::levels, true), gap());
        content.addView(action("Game modes", this::modes, false), gap());
        content.addView(action("Daily Challenge", this::daily, false), gap());
        content.addView(action("Daily Missions", this::missions, false), gap());
        content.addView(action("Achievements", this::achievements, false), gap());
        content.addView(action("Themes", app::showThemePicker, false), gap());
        content.addView(action("Arrow Skins", () -> app.showThemePicker(true), false), gap());
        content.addView(action("Settings", this::settings, false), gap());
        addUnlockCard();
    }

    private void addUnlockCard() {
        int clears = progress.completedClassicCount();
        int tier = clears / 2;
        int nextTheme = 0;
        while (nextTheme < GameStyle.ALL.length && progress.themeOwned(nextTheme, tier)) nextTheme++;
        ArrowColorMode nextSkin = null;
        int skinGoal = Integer.MAX_VALUE;
        for (ArrowColorMode mode : ArrowColorMode.values()) {
            int goal = progress.clearsForSkin(mode);
            if (!progress.skinOwned(mode, tier) && goal < skinGoal) {
                nextSkin = mode;
                skinGoal = goal;
            }
        }
        if (nextTheme == GameStyle.ALL.length && nextSkin == null) return;
        LinearLayout card = panel();
        TextView title = label("Upcoming unlocks", 16, app.style().ink());
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title);
        if (nextTheme < GameStyle.ALL.length) {
            addRewardRow(card, "Theme · " + GameStyle.ALL[nextTheme].name, clears, nextTheme * 2);
        }
        if (nextSkin != null) addRewardRow(card, "Arrow skin · " + nextSkin.label, clears, skinGoal);
        content.addView(card, gap());
    }

    private void addRewardRow(LinearLayout parent, String name, int clears, int goal) {
        parent.addView(label(name + "  ·  " + clears + "/" + goal + " levels", 13, app.style().muted()), gap());
        addDashboardMeter(parent, goal, clears);
    }

    private void addDashboardMeter(LinearLayout parent, int goal, int value) {
        ProgressBar progressBar = meter(goal, value);
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(app.style().border()));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(8));
        params.topMargin = dp(3);
        parent.addView(progressBar, params);
    }

    void modes() {
        page("Choose a mode");
        modeRow("Classic", Puzzle.CLASSIC_LEVEL_COUNT + " puzzles with three lives", () -> levels());
        modeRow("Daily Challenge", "A fresh solvable puzzle every day", this::daily);
        modeRow("Zen", "Unlimited lives and no timer", () -> app.launch(Progress.Mode.ZEN, progress.unlocked()));
        modeRow("Time Attack", "Clear the puzzle before the countdown ends",
                () -> app.launch(Progress.Mode.TIME, progress.unlocked()));
        modeRow("Endless", "Continue at stage " + progress.endlessStage(),
                () -> app.launch(Progress.Mode.ENDLESS, progress.endlessStage()));
    }

    private void modeRow(String title, String description, Runnable click) {
        LinearLayout row = panel();
        row.addView(label(description, 14, app.style().muted()));
        row.addView(action(title, click, false), gap());
        content.addView(row, gap());
    }

    void levels() {
        Dialog picker = prepareDialog();
        content = null;
        int selected = app.currentClassicLevel();
        if (selected < 1 || selected > progress.unlocked()) selected = progress.unlocked();
        new LevelPicker(app, progress, selected, picker::dismiss).showIn(picker);
    }

    void daily() {
        page("Daily Challenge");
        int day = app.today();
        LinearLayout hero = panel();
        hero.addView(label(dateLabel(day), 20, app.style().ink()));
        countdownDay = day;
        countdown = label("", 14, app.style().accent);
        hero.addView(countdown);
        hero.addView(label(progress.dailyDone(day) ? "Daily reward collected" : "Complete today’s puzzle · 150 coins",
                14, app.style().muted()), gap());
        hero.addView(action(progress.dailyDone(day) ? "Replay today’s challenge" : "Play today’s challenge",
                () -> app.launch(Progress.Mode.DAILY, 1), true), gap());
        content.addView(hero, gap());
        countdown.post(updateCountdown);
        content.addView(label(progress.streakEnabled() ? "Current streak · " + progress.streak(day)
                + " days" : "This week", 19, app.style().ink()), gap());
        LinearLayout calendar = new LinearLayout(app);
        for (int i = 6; i >= 0; i--) {
            int calendarDay = day - i;
            boolean done = progress.dailyDone(calendarDay);
            TextView cell = label(dateShort(calendarDay) + "\n" + (done ? "✓" : "·"), 12, done ? app.style().accent : app.style().muted());
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(8), 0, dp(8));
            cell.setContentDescription(dateLabel(calendarDay) + (done ? ", completed" : ", incomplete"));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMarginEnd(dp(3));
            cell.setBackground(surface(app.style().surface, app.style().border(), 8));
            calendar.addView(cell, params);
        }
        content.addView(calendar, gap());
        content.addView(action("Daily Missions", this::missions, false), gap());
        content.addView(action("Challenge history · " + progress.completedDays() + " completed",
                this::history, false), gap());
    }

    private void history() {
        page("Challenge history");
        int[] days = progress.completedHistory();
        if (days.length == 0) content.addView(label("Completed challenges will appear here.", 15, app.style().muted()), gap());
        for (int day : days) {
            content.addView(action(dateLabel(day) + "  ·  Replay", () -> app.launchArchive(day), false), gap());
        }
    }

    private void missions() {
        page("Daily Missions");
        int day = app.today();
        for (Progress.Mission mission : Progress.missions(day)) {
            LinearLayout row = panel();
            int count = progress.missionCount(day, mission);
            boolean claimed = progress.claimed(day, mission);
            row.addView(label(mission.title, 18, app.style().ink()));
            ProgressBar meter = meter(mission.goal, count);
            row.addView(meter, gap());
            row.addView(label(count + " / " + mission.goal + "  ·  " + mission.reward + " coins", 13, app.style().gold()));
            Button claim = action(claimed ? "Reward claimed" : "Claim Reward", () -> {
                if (app.today() != day) { missions(); return; }
                if (!progress.claim(day, mission)) return;
                app.coinFeedback();
                missions();
                if (!app.reducedMotion) {
                    content.setAlpha(.70f);
                    content.animate().alpha(1f).setDuration(260).start();
                }
            }, count >= mission.goal && !claimed);
            claim.setEnabled(count >= mission.goal && !claimed);
            claim.setAlpha(claim.isEnabled() ? 1f : .56f);
            row.addView(claim, gap());
            content.addView(row, gap());
        }
    }

    void achievements() {
        page("Achievements");
        for (Progress.Achievement achievement : Progress.Achievement.values()) {
            LinearLayout row = panel();
            int count = Math.min(achievement.goal, progress.achievementCount(achievement));
            boolean achieved = progress.achieved(achievement);
            row.addView(label((achieved ? "✓  " : "") + achievement.title, 18, achieved ? app.style().gold() : app.style().ink()));
            row.addView(label(achievement.description, 13, app.style().muted()));
            row.addView(meter(achievement.goal, count), gap());
            row.addView(label(count + " / " + achievement.goal + "  ·  " + achievement.reward + " coins", 13, app.style().gold()));
            content.addView(row, gap());
        }
    }

    void settings() {
        page("Settings");
        content.addView(action(app.isLandscape() ? "Portrait mode" : "Landscape mode",
                app::toggleOrientation, false), gap());
        toggle("Sound effects", app.sound, checked -> { app.sound = checked; app.prefs.edit().putBoolean("sound", checked).apply(); });
        toggle("Music", app.musicEnabled(), app::setMusic);
        toggle("Vibration", app.haptics, checked -> { app.haptics = checked; app.prefs.edit().putBoolean("haptics", checked).apply(); });
        toggle("Daily streak", progress.streakEnabled(), progress::setStreakEnabled);
        toggle("Double-tap empty board to zoom", app.doubleTapZoom, checked -> {
            app.doubleTapZoom = checked;
            app.prefs.edit().putBoolean("doubleTapZoom", checked).apply();
        });
        toggle("High-contrast arrows", app.highContrast, checked -> {
            app.highContrast = checked;
            app.prefs.edit().putBoolean("highContrast", checked).apply();
        });
        toggle("Reduced motion", app.reducedMotion, checked -> {
            app.reducedMotion = checked;
            app.prefs.edit().putBoolean("reducedMotion", checked).apply();
            settings();
        });
        toggle("Reduced effects", app.reducedEffects, checked -> {
            ThemeManager.Selection selection = app.themeSelection();
            app.applyThemeSelection(new ThemeManager.Selection(selection.theme(), selection.mode(),
                    selection.customColor(), selection.boardStyle(), !checked));
            settings();
        });
    }

    private void toggle(String label, boolean value, java.util.function.Consumer<Boolean> change) {
        Switch toggle = new Switch(app);
        toggle.setText(label);
        toggle.setTextColor(app.style().ink());
        toggle.setTextSize(16);
        toggle.setMinHeight(dp(52));
        toggle.setPadding(dp(12), 0, dp(12), 0);
        toggle.setBackground(surface(app.style().surface, app.style().border(), 12));
        toggle.setChecked(value);
        toggle.setOnCheckedChangeListener((button, checked) -> change.accept(checked));
        content.addView(toggle, gap());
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
        meter.setProgress(value, !app.reducedMotion);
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

    private static String dateLabel(int day) { return formatDay(day, "EEE, MMM d, yyyy"); }
    private static String dateShort(int day) { return formatDay(day, "MMM d"); }
    private static String formatDay(int day, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(day * 86_400_000L));
    }
}
