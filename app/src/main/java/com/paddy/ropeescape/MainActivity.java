package com.paddy.ropeescape;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.paddy.ropeescape.audio.SoundManager;
import com.paddy.ropeescape.data.GamePreferences;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.gfx.GameRenderer;
import com.paddy.ropeescape.input.TouchController;

import java.util.Locale;

public class MainActivity extends Activity implements LevelManager.LevelListener {
    private GLSurfaceView glSurfaceView;
    private GameRenderer gameRenderer;
    private TouchController touchController;
    private LevelManager levelManager;
    private GamePreferences preferences;
    private SoundManager soundManager;

    private TextView txtCoins;
    private TextView txtLevelTitle;
    private LinearLayout timerPanel;
    private TextView txtTimer;
    private Button btnUndo;
    private AlertDialog actionDialog;
    private AnimatorSet startupProgress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        preferences = new GamePreferences(this);
        soundManager = new SoundManager();
        soundManager.setSoundEnabled(preferences.isSoundEnabled());

        initViews();
        initOpenGL();

        levelManager = new LevelManager(this);
        levelManager.setListener(this);
        touchController.setLevelManager(levelManager);

        int savedLevel = preferences.getCurrentLevel();
        boolean woodenBoard = preferences.isWoodenBoard();
        glSurfaceView.queueEvent(() -> {
            gameRenderer.setLevelManager(levelManager);
            gameRenderer.setWoodenBoard(woodenBoard);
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
        txtCoins = findViewById(R.id.txt_coins);
        txtLevelTitle = findViewById(R.id.txt_level_title);
        timerPanel = findViewById(R.id.timer_panel);
        txtTimer = findViewById(R.id.txt_timer);
        btnUndo = findViewById(R.id.btn_undo);
        Button btnRestart = findViewById(R.id.btn_restart);
        ImageButton btnSettings = findViewById(R.id.btn_settings);

        txtCoins.setText(String.valueOf(preferences.getCoins()));

        btnSettings.setOnClickListener(v -> showSettingsDialog());

        findViewById(R.id.btn_levels).setOnClickListener(v -> openLevelMenu());
        btnUndo.setOnClickListener(v -> glSurfaceView.queueEvent(levelManager::undoMove));
        btnRestart.setOnClickListener(v -> glSurfaceView.queueEvent(() -> {
            if (levelManager.isLevelActive()) {
                runOnUiThread(soundManager::playPenaltySound);
                levelManager.restartCurrentLevel();
            }
        }));
        Button theme = findViewById(R.id.btn_theme);
        updateThemeDescription(theme);
        theme.setOnClickListener(v -> showBoardThemePicker(theme));
    }

    private void initOpenGL() {
        glSurfaceView = findViewById(R.id.gl_surface_view);
        glSurfaceView.setEGLContextClientVersion(3); // OpenGL ES 3.0

        gameRenderer = new GameRenderer(this);
        glSurfaceView.setRenderer(gameRenderer);
        glSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        touchController = new TouchController(this, gameRenderer);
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
        if (glSurfaceView != null) glSurfaceView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (startupProgress != null) startupProgress.cancel();
        findViewById(R.id.startup_loader).animate().cancel();
        if (soundManager != null) soundManager.release();
        super.onDestroy();
    }

    // --- LEVEL LISTENER CALLBACKS ---

    @Override
    public void onLevelLoaded(int levelNumber, int timerSeconds, int coins) {
        touchController.resetDrag();
        runOnUiThread(() -> {
            txtLevelTitle.setText("Level " + levelNumber);
            txtCoins.setText(String.valueOf(preferences.getCoins()));
            updateUndoButton(0);

            if (timerSeconds > 0) {
                timerPanel.setVisibility(View.VISIBLE);
                updateTimerText(timerSeconds);
            } else {
                timerPanel.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onMoveMade(int totalMoves) {
        runOnUiThread(() -> {
            updateUndoButton(totalMoves);
            soundManager.playSnapSound();
        });
    }

    @Override
    public void onAnchorPickedUp() {
        soundManager.playPickupSound();
    }

    @Override
    public void onRopeWrapped() {
        soundManager.playWrapSound();
    }

    @Override
    public void onRopesReleased() {
        soundManager.playReleaseSound();
    }

    @Override
    public void onMoveUndone(int totalMoves) {
        runOnUiThread(() -> updateUndoButton(totalMoves));
    }

    private void updateUndoButton(int moveCount) {
        btnUndo.setEnabled(moveCount > 0);
        btnUndo.setAlpha(moveCount > 0 ? 1f : 0.58f);
    }

    @Override
    public void onTimerTick(int remainingSeconds) {
        runOnUiThread(() -> updateTimerText(remainingSeconds));
    }

    private void updateTimerText(int remainingSeconds) {
        int mins = remainingSeconds / 60;
        int secs = remainingSeconds % 60;
        txtTimer.setText(String.format(Locale.US, "%02d:%02d", mins, secs));
    }

    @Override
    public void onLevelCompleted(int levelNumber, int nextLevelNumber, int earnedCoins) {
        runOnUiThread(() -> {
            preferences.addCoins(earnedCoins);
            preferences.setCurrentLevel(nextLevelNumber);
            if (isFinishing() || isDestroyed()) return;

            dismissActionDialog();
            updateUndoButton(0);
            soundManager.playWinSound();
            txtCoins.setText(String.valueOf(preferences.getCoins()));
            showLevelCompleteDialog(levelNumber, earnedCoins);
        });
    }

    @Override
    public void onLevelFailed() {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;

            dismissActionDialog();
            updateUndoButton(0);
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
        GridView grid = new GridView(this);
        grid.setNumColumns(5);
        grid.setHorizontalSpacing(dp(6));
        grid.setVerticalSpacing(dp(6));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setPadding(dp(12), dp(10), dp(12), dp(10));
        grid.setClipToPadding(false);
        grid.setBackground(roundedPanel("#E8EAFE", "#F5F4FF", 14));

        int currentIndex = 0;
        for (int i = 0; i < levels.length; i++) {
            if (levels[i] == currentLevel) currentIndex = i;
        }

        grid.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return levels.length;
            }

            @Override
            public Integer getItem(int position) {
                return levels[position];
            }

            @Override
            public long getItemId(int position) {
                return levels[position];
            }

            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                Button tile = recycled instanceof Button ? (Button) recycled : createLevelTile();
                int level = levels[position];
                boolean available = level <= unlocked;
                boolean current = level == currentLevel;
                tile.setText(Integer.toString(level));
                tile.setEnabled(available);
                tile.setContentDescription("Level " + level + (current ? ", current" : available ? "" : ", locked"));
                tile.setTextColor(Color.parseColor(available ? "#FFFFFF" : "#596384"));
                GradientDrawable background = available
                        ? roundedPanel(current ? "#8747E6" : "#3388FF", current ? "#593CC5" : "#245BC8", 13)
                        : roundedPanel("#E2E5F5", "#D5DBF1", 13);
                tile.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x35FFFFFF),
                        background, null));
                tile.setOnClickListener(available ? v -> {
                    dismissActionDialog();
                    glSurfaceView.queueEvent(() -> {
                        if (levelManager.isLevelActive() && levelManager.getCurrentLevelNumber() == level) return;
                        preferences.setCurrentLevel(level);
                        levelManager.loadLevel(level);
                    });
                } : null);
                return tile;
            }
        });
        grid.setSelection((currentIndex / 5) * 5);

        LinearLayout content = new LinearLayout(this);
        content.setPadding(dp(10), 0, dp(10), 0);
        int height = Math.min(dp(410), getResources().getDisplayMetrics().heightPixels / 2);
        content.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));

        dismissActionDialog();
        actionDialog = new AlertDialog.Builder(this)
                .setTitle("Levels")
                .setView(content)
                .setNegativeButton("Close", null)
                .show();
    }

    private Button createLevelTile() {
        Button tile = new Button(this);
        tile.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        tile.setPadding(0, 0, 0, 0);
        tile.setMinWidth(0);
        tile.setMinHeight(0);
        tile.setTextSize(14);
        tile.setTypeface(null, android.graphics.Typeface.BOLD);
        return tile;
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
        dialog.setContentView(createSettingsDialogView(dialog));
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.show();
    }

    private View createSettingsDialogView(Dialog dialog) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(64, 48, 64, 48);
        layout.setBackgroundResource(R.drawable.bg_dialog);
        layout.setGravity(android.view.Gravity.CENTER);

        TextView title = new TextView(this);
        title.setText("SETTINGS");
        title.setTextSize(22.0f);
        title.setTextColor(Color.parseColor("#1E293B"));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        // Sound Toggle
        Button btnSound = new Button(this);
        btnSound.setText(preferences.isSoundEnabled() ? "Sound: ON" : "Sound: OFF");
        btnSound.setBackgroundResource(R.drawable.bg_coin_pill);
        btnSound.setTextColor(Color.parseColor("#334155"));
        btnSound.setPadding(32, 16, 32, 16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 32, 0, 16);
        btnSound.setLayoutParams(lp);

        btnSound.setOnClickListener(v -> {
            boolean current = preferences.isSoundEnabled();
            preferences.setSoundEnabled(!current);
            soundManager.setSoundEnabled(!current);
            btnSound.setText(!current ? "Sound: ON" : "Sound: OFF");
        });
        layout.addView(btnSound);

        // Haptics Toggle
        Button btnHaptics = new Button(this);
        btnHaptics.setText(preferences.isHapticsEnabled() ? "Haptics: ON" : "Haptics: OFF");
        btnHaptics.setBackgroundResource(R.drawable.bg_coin_pill);
        btnHaptics.setTextColor(Color.parseColor("#334155"));
        btnHaptics.setPadding(32, 16, 32, 16);
        LinearLayout.LayoutParams lpH = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpH.setMargins(0, 0, 0, dp(12));
        btnHaptics.setLayoutParams(lpH);

        btnHaptics.setOnClickListener(v -> {
            boolean current = preferences.isHapticsEnabled();
            preferences.setHapticsEnabled(!current);
            btnHaptics.setText(!current ? "Haptics: ON" : "Haptics: OFF");
        });
        layout.addView(btnHaptics);

        // Close Button
        Button btnClose = new Button(this);
        btnClose.setText("Close");
        btnClose.setBackgroundResource(R.drawable.bg_action_btn);
        btnClose.setTextColor(Color.WHITE);
        btnClose.setTextSize(16.0f);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        layout.addView(btnClose);

        return layout;
    }

    private void updateThemeDescription(Button button) {
        button.setContentDescription(preferences.isWoodenBoard()
                ? "Theme, Wooden selected" : "Theme, Classic selected");
    }

    private void showBoardThemePicker(Button button) {
        new AlertDialog.Builder(this)
                .setTitle("Board Theme")
                .setSingleChoiceItems(new String[]{"Classic", "Wooden"}, preferences.isWoodenBoard() ? 1 : 0,
                        (choice, position) -> {
                            boolean wooden = position == 1;
                            preferences.setWoodenBoard(wooden);
                            glSurfaceView.queueEvent(() -> gameRenderer.setWoodenBoard(wooden));
                            updateThemeDescription(button);
                            choice.dismiss();
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showLevelCompleteDialog(int levelNumber, int earnedCoins) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(android.view.Gravity.CENTER);
        layout.setPadding(dp(24), dp(28), dp(24), dp(22));
        GradientDrawable card = roundedPanel("#FFFFFF", "#EBE9FF", 24);
        card.setStroke(dp(2), Color.parseColor("#C6BCF6"));
        layout.setBackground(card);

        TextView title = new TextView(this);
        title.setText("Congratulations!");
        title.setTextSize(25f);
        title.setTextColor(Color.parseColor("#4C3299"));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(android.view.Gravity.CENTER);
        layout.addView(title);

        TextView completed = new TextView(this);
        completed.setText("Level " + levelNumber + " complete");
        completed.setTextSize(17f);
        completed.setTextColor(Color.parseColor("#343955"));
        completed.setPadding(0, dp(4), 0, 0);
        layout.addView(completed);

        TextView reward = new TextView(this);
        reward.setText("+" + earnedCoins + " Coins");
        reward.setTextSize(17f);
        reward.setTextColor(Color.parseColor("#7B4300"));
        reward.setTypeface(null, android.graphics.Typeface.BOLD);
        reward.setGravity(android.view.Gravity.CENTER);
        reward.setPadding(dp(15), dp(6), dp(15), dp(6));
        reward.setBackground(roundedPanel("#FFF0AC", "#FFD986", 18));
        LinearLayout.LayoutParams rewardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rewardParams.setMargins(0, dp(16), 0, dp(18));
        layout.addView(reward, rewardParams);

        boolean lastLevel = levelNumber == LevelManager.FINAL_LEVEL;
        Button next = new Button(this);
        next.setText(lastLevel ? "Levels" : "Next Level");
        next.setAllCaps(false);
        next.setTextSize(17f);
        next.setTextColor(Color.WHITE);
        next.setBackgroundResource(R.drawable.bg_action_btn);
        next.setOnClickListener(v -> {
            dialog.dismiss();
            if (lastLevel) openLevelMenu();
            else glSurfaceView.queueEvent(levelManager::loadNextLevel);
        });
        layout.addView(next, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        dialog.setContentView(layout);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.show();
        if (dialog.getWindow() != null) {
            int width = Math.min(dp(340), getResources().getDisplayMetrics().widthPixels - dp(32));
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showLevelFailedDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(64, 48, 64, 48);
        layout.setBackgroundResource(R.drawable.bg_dialog);
        layout.setGravity(android.view.Gravity.CENTER);

        TextView title = new TextView(this);
        title.setText("TIME'S UP!");
        title.setTextSize(22.0f);
        title.setTextColor(Color.parseColor("#EF4444"));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        Button btnRetry = new Button(this);
        btnRetry.setText("RETRY LEVEL");
        btnRetry.setBackgroundResource(R.drawable.bg_action_btn);
        btnRetry.setTextColor(Color.WHITE);
        btnRetry.setTextSize(18.0f);
        btnRetry.setTypeface(null, android.graphics.Typeface.BOLD);
        btnRetry.setOnClickListener(v -> {
            dialog.dismiss();
            glSurfaceView.queueEvent(levelManager::restartCurrentLevel);
        });
        layout.addView(btnRetry);
        dialog.setContentView(layout);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.show();
    }
}