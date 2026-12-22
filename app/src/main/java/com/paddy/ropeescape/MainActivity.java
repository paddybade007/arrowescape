package com.paddy.ropeescape;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.view.WindowInsetsCompat;

import com.paddy.ropeescape.audio.SoundManager;
import com.paddy.ropeescape.data.GamePreferences;
import com.paddy.ropeescape.game.BoardTheme;
import com.paddy.ropeescape.game.CordFinish;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.gfx.GameRenderer;
import com.paddy.ropeescape.input.TouchController;
import com.paddy.ropeescape.leaderboard.LeaderboardActivity;
import com.paddy.ropeescape.leaderboard.LeaderboardRepository;

import java.util.Locale;

public class MainActivity extends Activity implements LevelManager.LevelListener {
    private GLSurfaceView glSurfaceView;
    private GameRenderer gameRenderer;
    private TouchController touchController;
    private LevelManager levelManager;
    private GamePreferences preferences;
    private SoundManager soundManager;

    private TextView txtLevelTitle;
    private LinearLayout timerPanel;
    private TextView txtTimer;
    private Dialog actionDialog;
    private Dialog resultDialog;
    private boolean completionHandled;
    private long levelStartedAtMs;
    private AnimatorSet startupProgress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        setContentView(R.layout.activity_main);

        preferences = new GamePreferences(this);
        updateThemeContrast();
        LeaderboardRepository.get(this).start();
        soundManager = new SoundManager();
        soundManager.setSoundEnabled(preferences.isSoundEnabled());

        initViews();
        initOpenGL();

        levelManager = new LevelManager(this);
        levelManager.setListener(this);
        levelManager.setTimerEnabled(preferences.isTimerEnabled());
        touchController.setLevelManager(levelManager);

        int savedLevel = preferences.getCurrentLevel();
        CordFinish cordFinish = preferences.getCordFinish();
        glSurfaceView.queueEvent(() -> {
            gameRenderer.setLevelManager(levelManager);
            gameRenderer.setView2D(true);
            gameRenderer.setCordFinish(cordFinish);
            levelManager.loadLevel(savedLevel);
        });

        animateStartupLoader();
    }

    private void animateStartupLoader() {
        View loader = findViewById(R.id.startup_loader);
        View logo = findViewById(R.id.startup_logo);
        ProgressBar progressBar = findViewById(R.id.startup_progress);

        ObjectAnimator fill = ObjectAnimator.ofInt(progressBar, "progress", 0, 100);
        fill.setDuration(850);
        fill.setInterpolator(new LinearInterpolator());
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(logo, View.SCALE_X, 0.88f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(logo, View.SCALE_Y, 0.88f, 1f);
        scaleX.setDuration(400);
        scaleY.setDuration(400);

        startupProgress = new AnimatorSet();
        startupProgress.playTogether(fill, scaleX, scaleY);
        // Post after layout so the loader has a chance to draw before it animates.
        loader.post(() -> {
            if (isFinishing() || isDestroyed()) return;

            startupProgress.start();
            loader.animate()
                    .alpha(0f)
                    .setStartDelay(850)
                    .setDuration(150)
                    .withEndAction(() -> loader.setVisibility(View.GONE))
                    .start();
        });
    }

    private void initViews() {
        txtLevelTitle = findViewById(R.id.txt_level_title);
        if (android.os.Build.VERSION.SDK_INT < 26) {
            txtLevelTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
        }
        timerPanel = findViewById(R.id.timer_panel);
        txtTimer = findViewById(R.id.txt_timer);
        protectGameControls();
        ImageView btnSettings = findViewById(R.id.btn_settings);


        btnSettings.setOnClickListener(v -> showSettingsDialog());
        findViewById(R.id.hud_level_badge).setOnClickListener(v -> openLevelMenu());
    }

    private void updateThemeContrast() {
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(),
                getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);
    }

    // Called on the GL thread so the artwork follows the board that is actually loaded.
    private void refreshBoardTheme(int levelNumber) {
        BoardTheme theme = preferences.getBoardTheme(levelNumber);
        gameRenderer.setBoardTheme(theme);
        runOnUiThread(() -> applyHudTheme(theme));
    }

    private void applyHudTheme(BoardTheme theme) {
        txtLevelTitle.setTextColor(theme.hudInk);
        txtTimer.setTextColor(theme.hudInk);
        ImageView clock = findViewById(R.id.hud_clock_icon);
        clock.setColorFilter(theme.hudInk);
    }

    private void protectGameControls() {
        View top = findViewById(R.id.top_hud);
        int topPadding = top.getPaddingTop();
        View badge = findViewById(R.id.hud_level_badge);
        int preferredBadgeWidth = badge.getLayoutParams().width;
        int timerWidth = timerPanel.getLayoutParams().width;
        top.addOnLayoutChangeListener((v, left, y, right, bottom, oldLeft, oldY, oldRight, oldBottom) -> {
            if (bottom != oldBottom) glSurfaceView.queueEvent(() -> gameRenderer.setHudBottom(bottom));
            int contentWidth = right - left - v.getPaddingLeft() - v.getPaddingRight();
            int room = (contentWidth - timerWidth) / 2 - dp(8);
            ViewGroup.LayoutParams badgeSize = badge.getLayoutParams();
            int width = Math.max(0, Math.min(preferredBadgeWidth, room));
            if (badgeSize.width != width) {
                badgeSize.width = width;
                badge.setLayoutParams(badgeSize);
            }
        });
        ViewCompat.setOnApplyWindowInsetsListener(top, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int sidePadding = Math.max(dp(16), Math.max(safe.left, safe.right));
            view.setPadding(sidePadding, Math.max(topPadding, safe.top + dp(8)),
                    sidePadding, view.getPaddingBottom());
            return insets;
        });
    }

    private void initOpenGL() {
        glSurfaceView = findViewById(R.id.gl_surface_view);
        glSurfaceView.setEGLContextClientVersion(3); // OpenGL ES 3.0

        gameRenderer = new GameRenderer(getResources());
        glSurfaceView.setRenderer(gameRenderer);
        glSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        touchController = new TouchController(glSurfaceView, gameRenderer, preferences::isHapticsEnabled);
        glSurfaceView.setOnTouchListener(touchController);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (soundManager != null) soundManager.resume();
        if (glSurfaceView != null) glSurfaceView.onResume();
    }

    @Override
    protected void onPause() {
        if (soundManager != null) soundManager.pause();
        if (glSurfaceView != null) {
            glSurfaceView.queueEvent(() -> {
                touchController.cancelDrag();
                gameRenderer.resetSimulationClock();
            });
            glSurfaceView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dismissActionDialog();
        dismissResultDialog();
        if (startupProgress != null) startupProgress.cancel();
        findViewById(R.id.startup_loader).animate().cancel();
        if (soundManager != null) soundManager.release();
        super.onDestroy();
    }

    // --- LEVEL LISTENER CALLBACKS ---

    @Override
    public void onLevelLoaded(int levelNumber, int timerSeconds) {
        touchController.resetDrag();
        gameRenderer.resetCamera();
        refreshBoardTheme(levelNumber);
        runOnUiThread(() -> {
            completionHandled = false;
            dismissResultDialog();
            SpannableString levelTitle = new SpannableString("Level " + levelNumber
                    + (levelNumber % 50 == 0 ? " · Master" : levelNumber % 10 == 0 ? " · Challenge" : ""));
            levelTitle.setSpan(new ForegroundColorSpan(0xFF493297), 0, 5,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            levelTitle.setSpan(new ForegroundColorSpan(0xFFAE2261), 6, levelTitle.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            txtLevelTitle.setText(levelTitle);


            if (timerSeconds > 0 && preferences.isTimerEnabled()) {
                timerPanel.setVisibility(View.VISIBLE);
                updateTimerText(0);
            } else {
                timerPanel.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onFirstMoveStarted() {
        levelStartedAtMs = android.os.SystemClock.elapsedRealtime();
        onTimerTick(levelManager.getDisplayedTimerSeconds());
    }

    @Override
    public void onMoveMade(int totalMoves) {
        runOnUiThread(soundManager::playSnapSound);
    }

    @Override
    public void onAnchorPickedUp() {
        soundManager.playPickupSound();
    }

    public void onRopeWrapped() {
        soundManager.playWrapSound();
    }

    @Override
    public void onRopesReleased() {
        soundManager.playReleaseSound();
    }

    @Override
    public void onTimerTick(int remainingSeconds) {
        runOnUiThread(() -> {
            if (preferences.isTimerEnabled()) {
                updateTimerText(remainingSeconds);
            }
        });
    }

    private void updateTimerText(int remainingSeconds) {
        int mins = remainingSeconds / 60;
        int secs = remainingSeconds % 60;
        txtTimer.setText(String.format(Locale.US, "%02d:%02d", mins, secs));
    }

    @Override
    public void onLevelCompleted(int levelNumber, int nextLevelNumber) {
        int completedMoves = levelManager.getMoveCount();
        long clearTimeMs = levelStartedAtMs > 0
                ? Math.max(1L, android.os.SystemClock.elapsedRealtime() - levelStartedAtMs)
                : 1000L;
        long completedAt = System.currentTimeMillis();
        int elapsedSeconds = (int) (clearTimeMs / 1000);
        runOnUiThread(() -> {
            if (completionHandled) return;
            completionHandled = true;
            boolean practice = levelNumber > preferences.getHighestUnlockedLevel();
            int completedBefore = preferences.getCompletedLevelCount();
            GamePreferences.RankingProgress before = preferences.rankingProgress();
            boolean updated = !practice && preferences.recordLevelCompletion(
                    levelNumber, nextLevelNumber, clearTimeMs, completedAt);
            if (updated) {
                LeaderboardRepository.get(this).scheduleSync();
            }
            if (isFinishing() || isDestroyed()) return;

            boolean newlyCompleted = !practice && preferences.getCompletedLevelCount() > completedBefore;
            boolean newBestTime = !practice && updated && !newlyCompleted
                    && (levelNumber > before.bestLevel || clearTimeMs < before.bestTimeMs);

            dismissActionDialog();

            soundManager.playWinSound();
            showLevelCompleteDialog(levelNumber, nextLevelNumber, completedMoves,
                    elapsedSeconds, practice, newlyCompleted, newBestTime);
        });
    }

    @Override
    public void onLevelFailed() {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;

            dismissActionDialog();

            soundManager.playPenaltySound();
            showLevelFailedDialog();
        });
    }

    // --- MODAL DIALOGS ---

    private void openLevelMenu() {
        glSurfaceView.queueEvent(() -> {
            int[] levels = levelManager.getLevelNumbers();
            int currentLevel = levelManager.getCurrentLevelNumber();
            runOnUiThread(() -> showLevelMenu(levels, currentLevel));
        });
    }

    private void showLevelMenu(int[] levels, int currentLevel) {
        if (isFinishing() || isDestroyed() || levels.length == 0) return;
        int unlocked = preferences.getHighestUnlockedLevel();
        dismissActionDialog();
        actionDialog = new LevelMapDialog(this, levels, currentLevel, unlocked, level -> {
            dismissActionDialog();
            glSurfaceView.queueEvent(() -> {
                if (levelManager.isLevelActive() && levelManager.getCurrentLevelNumber() == level) return;
                if (level <= unlocked) preferences.setCurrentLevel(level);
                levelManager.loadLevel(level);
            });
        }, this::showSettingsDialog);
        actionDialog.show();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundedPanel(String top, String bottom, int radius) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(top), Color.parseColor(bottom)});
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private void dismissActionDialog() {
        if (actionDialog != null) {
            actionDialog.dismiss();
            actionDialog = null;
        }
    }

    private void showSettingsDialog() {
        soundManager.playPopSound();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(Color.WHITE);
        surface.setCornerRadius(dp(20));
        card.setBackground(surface);
        card.setClipToOutline(true);

        int ink = Color.parseColor("#263341");
        int secondary = Color.parseColor("#526170");
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(20), dp(4), dp(8), dp(4));
        TextView title = settingsText("Settings", 21, ink);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton dismiss = new ImageButton(this);
        dismiss.setImageResource(R.drawable.ic_rank_close);
        dismiss.setColorFilter(secondary);
        dismiss.setBackgroundResource(android.R.drawable.list_selector_background);
        dismiss.setContentDescription("Close settings");
        dismiss.setOnClickListener(v -> dialog.dismiss());
        heading.addView(dismiss, new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        settingsDivider(card);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), 0, dp(4), dp(10));
        scroll.addView(content);
        card.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        settingsRow(content, R.drawable.ic_levels, "Levels", settingsText("›", 25, secondary), () -> {
            dialog.dismiss();
            openLevelMenu();
        });
        settingsRow(content, R.drawable.ic_trophy, "Leaderboard", settingsText("›", 25, secondary), () -> {
            dialog.dismiss();
            startActivity(new Intent(this, LeaderboardActivity.class));
        });
        settingsDivider(content);

        Switch haptics = settingsSwitch("Haptics", preferences.isHapticsEnabled());
        haptics.setOnCheckedChangeListener((v, enabled) -> preferences.setHapticsEnabled(enabled));
        settingsRow(content, R.drawable.ic_settings, "Haptics", haptics, () -> haptics.toggle());

        Switch sound = settingsSwitch("Sound Effects", preferences.isSoundEnabled());
        sound.setOnCheckedChangeListener((v, enabled) -> {
            preferences.setSoundEnabled(enabled);
            soundManager.setSoundEnabled(enabled);
        });
        settingsRow(content, R.drawable.ic_settings_audio, "Sound Effects", sound, () -> sound.toggle());

        Switch timer = settingsSwitch("Timer", preferences.isTimerEnabled());
        timer.setOnCheckedChangeListener((v, enabled) -> {
            preferences.setTimerEnabled(enabled);
            glSurfaceView.queueEvent(() -> {
                levelManager.setTimerEnabled(enabled);
                boolean showTimer = enabled && levelManager.getTimerSeconds() > 0;
                int remaining = levelManager.getDisplayedTimerSeconds();
                runOnUiThread(() -> {
                    if (showTimer) {
                        timerPanel.setVisibility(View.VISIBLE);
                        updateTimerText(remaining);
                    } else {
                        timerPanel.setVisibility(View.GONE);
                    }
                });
            });
        });
        settingsRow(content, R.drawable.ic_clock, "Timer", timer, () -> timer.toggle());
        settingsDivider(content);

        boolean themeCycle = preferences.isBoardThemeCycleEnabled();
        BoardTheme savedTheme = preferences.getBoardTheme(preferences.getCurrentLevel());
        TextView selectedTheme = settingsText((themeCycle ? "Random" : savedTheme.label) + " ▾", 13, secondary);
        selectedTheme.setMaxWidth(dp(130));
        selectedTheme.setSingleLine(true);
        selectedTheme.setEllipsize(android.text.TextUtils.TruncateAt.END);
        settingsRow(content, R.drawable.ic_theme, "Background", selectedTheme, () -> {
            BoardTheme[] themes = BoardTheme.values();
            String[] labels = new String[themes.length + 1];
            for (int i = 0; i < themes.length; i++) labels[i] = themes[i].label;
            int randomIndex = themes.length;
            labels[randomIndex] = "Random";
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
                    .setTitle("Game background")
                    .setSingleChoiceItems(labels, themeCycle ? randomIndex : savedTheme.ordinal(), (picker, index) -> {
                        if (index == randomIndex) {
                            preferences.enableBoardThemeCycle();
                        } else {
                            preferences.setBoardTheme(themes[index]);
                        }
                        glSurfaceView.queueEvent(() -> refreshBoardTheme(levelManager.getCurrentLevelNumber()));
                        picker.dismiss();
                        dialog.dismiss();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.40f);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(Math.min(dp(410), getResources().getDisplayMetrics().widthPixels - dp(30)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private TextView settingsText(String label, int size, int color) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(null, android.graphics.Typeface.BOLD);
        text.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return text;
    }

    private ImageView settingsIcon(int resource, int color) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(resource);
        icon.setColorFilter(color);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private Switch settingsSwitch(String label, boolean checked) {
        Switch toggle = new Switch(this);
        toggle.setContentDescription(label);
        toggle.setChecked(checked);
        toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        toggle.setTrackTintList(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{Color.parseColor("#465F78"), Color.parseColor("#ABB5BF")}));
        toggle.setMinHeight(dp(48));
        return toggle;
    }

    private void settingsRow(LinearLayout parent, int icon, String label, View trailing, Runnable click) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setFocusable(true);
        row.setOnClickListener(v -> click.run());

        LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconSize.setMarginEnd(dp(13));
        row.addView(settingsIcon(icon, Color.parseColor("#526170")), iconSize);
        row.addView(settingsText(label, 15, Color.parseColor("#263341")),
                new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(trailing, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        row.setMinimumHeight(dp(48));
        parent.addView(row, size);
    }

    private void settingsDivider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(Color.parseColor("#E4E8EC"));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, dp(1));
        size.topMargin = dp(4);
        size.bottomMargin = dp(5);
        parent.addView(line, size);
    }

    private void showLevelCompleteDialog(int levelNumber, int nextLevelNumber,
                                         int completedMoves, int elapsedSeconds,
                                         boolean practice, boolean newlyCompleted,
                                         boolean newBestTime) {
        dismissResultDialog();
        boolean lastLevel = !practice && levelNumber == LevelManager.FINAL_LEVEL;
        int timeBudget = levelManager.timeBudgetSeconds(levelNumber);
        int starsEarned = elapsedSeconds <= Math.round(timeBudget * 0.65f) ? 3
                : (elapsedSeconds <= Math.round(timeBudget * 0.90f) ? 2 : 1);

        String rewardText;
        if (practice) {
            rewardText = "Practice Complete";
        } else if (lastLevel) {
            rewardText = "All 1,000 Levels Mastered!";
        } else if (newlyCompleted) {
            rewardText = "Level " + nextLevelNumber + " Unlocked!";
        } else if (newBestTime) {
            rewardText = "New Best Time!";
        } else if (starsEarned == 3) {
            rewardText = "Perfect 3-Star Clear!";
        } else {
            rewardText = null;
        }

        String primaryLabel = practice ? "Continue" : (lastLevel ? "All Levels" : "Next Level");
        LevelCompleteDialog dialog = new LevelCompleteDialog(
                this,
                levelNumber,
                completedMoves,
                elapsedSeconds,
                starsEarned,
                rewardText,
                primaryLabel,
                () -> {
                    dismissResultDialog();
                    if (practice) {
                        glSurfaceView.queueEvent(() -> {
                            int resumeLevel = preferences.getHighestUnlockedLevel();
                            preferences.setCurrentLevel(resumeLevel);
                            levelManager.loadLevel(resumeLevel);
                        });
                    } else if (lastLevel) {
                        openLevelMenu();
                    } else {
                        glSurfaceView.queueEvent(levelManager::loadNextLevel);
                    }
                },
                () -> {
                    dismissResultDialog();
                    openLevelMenu();
                });
        dialog.setOnDismissListener(d -> {
            if (resultDialog == d) resultDialog = null;
        });
        resultDialog = dialog;
        dialog.show();
    }

    private Dialog createResultDialog() {
        dismissResultDialog();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        resultDialog = dialog;
        return dialog;
    }

    private void dismissResultDialog() {
        if (resultDialog != null) {
            resultDialog.dismiss();
            resultDialog = null;
        }
    }

    private Button createTimeoutAction(String label, int icon, float textSize) {
        Button action = new Button(this);
        int accent = 0xFF541D9B;
        action.setBackground(new RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x16541D9B), null,
                new ColorDrawable(Color.WHITE)));
        action.setStateListAnimator(null);
        action.setText(label);
        action.setTextAppearance(android.R.style.TextAppearance_Material_Button);
        action.setAllCaps(false);
        action.setTextSize(textSize);
        action.setSingleLine(true);
        action.setTextColor(accent);
        action.setMinWidth(0);
        action.setPadding(dp(4), 0, dp(4), 0);
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        action.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(accent));
        action.setCompoundDrawablePadding(dp(5));
        return action;
    }

    private void showLevelFailedDialog() {
        Dialog dialog = createResultDialog();
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int width = Math.min(dp(344), Math.min(screenWidth - dp(24),
                Math.max(dp(252), Math.round(screenWidth * 0.79f))));
        boolean compact = width < dp(280);

        FrameLayout card = new FrameLayout(this);
        FrameLayout surface = new FrameLayout(this);
        GradientDrawable fill = roundedPanel("#FCF9FF", "#F5EFFB", 32);
        surface.setBackground(fill);
        surface.setClipToOutline(true);
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(dp(32));
        outline.setColor(Color.TRANSPARENT);
        outline.setStroke(dp(3), 0xFFE8D4FA);
        surface.setForeground(outline);
        FrameLayout.LayoutParams surfaceParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        surfaceParams.topMargin = dp(28);
        card.addView(surface, surfaceParams);

        ImageView waves = new ImageView(this);
        waves.setImageResource(R.drawable.bg_timeout_waves);
        waves.setScaleType(ImageView.ScaleType.FIT_XY);
        waves.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.addView(waves, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46), android.view.Gravity.BOTTOM));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(16), dp(42), dp(16), dp(40));
        surface.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = settingsText("TIME’S UP!", compact ? 28 : 34, 0xFF491A60);
        title.setGravity(android.view.Gravity.CENTER);
        title.setShadowLayer(dp(1), 0, dp(2), 0x335B2578);
        content.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView message = settingsText("You can untangle it!", compact ? 14 : 16, 0xFF61616F);
        message.setTypeface(null, android.graphics.Typeface.NORMAL);
        message.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        messageParams.topMargin = dp(5);
        content.addView(message, messageParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int actionTextSize = compact ? 13 : 15;
        Button retry = createTimeoutAction("Try Again", R.drawable.ic_restart, actionTextSize);
        Button home = createTimeoutAction("Home", R.drawable.ic_hud_home, actionTextSize);
        actions.addView(retry, new LinearLayout.LayoutParams(0, dp(48), 1f));
        View divider = new View(this);
        divider.setBackgroundColor(0xFFE0D2F3);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        actions.addView(divider, new LinearLayout.LayoutParams(dp(1), dp(24)));
        actions.addView(home, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(14);
        content.addView(actions, actionsParams);

        ImageView hourglass = new ImageView(this);
        GradientDrawable medallion = roundedPanel("#9965EF", "#602AB7", 32);
        medallion.setStroke(dp(2), 0xFFDABAF8);
        hourglass.setBackground(medallion);
        hourglass.setImageResource(R.drawable.ic_timeout_hourglass);
        hourglass.setPadding(dp(11), dp(11), dp(11), dp(11));
        hourglass.setElevation(dp(3));
        hourglass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(hourglass, new FrameLayout.LayoutParams(
                dp(56), dp(56), android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL));

        retry.setOnClickListener(v -> {
            if (!dialog.isShowing() || !retry.isEnabled()) return;
            retry.setEnabled(false);
            dismissResultDialog();
            glSurfaceView.queueEvent(levelManager::restartCurrentLevel);
        });
        home.setOnClickListener(v -> {
            if (!dialog.isShowing() || !home.isEnabled()) return;
            home.setEnabled(false);
            dismissResultDialog();
            openLevelMenu();
        });

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.64f;
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.setAlpha(0f);
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
}