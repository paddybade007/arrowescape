package com.paddy.arrowescape;
import android.app.*;import android.os.*;import android.content.*;import android.graphics.*;import android.view.*;import android.widget.*;import android.media.*;import java.util.*;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

public class MainActivity extends Activity {
 android.content.SharedPreferences prefs; int level,unlocked,lives=3; boolean sound; Puzzle puzzle; Board board; LinearLayout root; boolean busy;
 private boolean playing;
 private final ArrayList<Integer> undoHistory = new ArrayList<>();
 private final Map<ImageButton, Integer> gameIcons = new LinkedHashMap<>();
 private TextView levelTitle, shapeTitle, remainingText;
 private PortraitGameHud portraitHud;
 private HeartsView heartsView;
 private GameSounds effects;
 private AmbientMusic music;
 boolean haptics;
 boolean doubleTapZoom;
 private Progress progress;
 private Progress.Mode mode = Progress.Mode.CLASSIC;
 private int challengeDay, mistakes, hints, moves;
 private static final int[] LEVEL_TITLE_COLORS = {
        0xfff25aa8, 0xffa572f8, 0xff4fa5ff, 0xff27b9a9, 0xff72c75a
 };
 private static final long ESCAPE_COMBO_WINDOW_MS = 1200L;
 private static final String[] ESCAPE_PRAISE = {"GOOD!", "EXCELLENT!", "AWESOME!", "PERFECT!", "NICE ESCAPE!"};
 private int escapeStreak;
 private long lastEscapeAt;
 private boolean shield, paused, timedOut, themePickerShowing;
 private long clockBase, elapsed;
 private Progress.Result result;
 private RecoveryDialog recoveryDialog;
 private LevelClearedDialog levelClearedDialog;
 private ProgressBar completionBar;
 private android.graphics.drawable.Drawable standardMeter;
 private View neonHorizon;
 private TextView clockText, walletText;
 boolean reducedMotion, reducedEffects, highContrast;
 private ThemeManager themes;
 private LinearLayout gameHeader;
 private SystemBarColors systemBars;
 private PremiumHome home;
 private boolean inForeground;
 private final Handler gameHandler = new Handler(Looper.getMainLooper());
 private static final String LOG_TAG = "ArrowPuzzle";

 private void logStep(String step, String details) {
    android.util.Log.d(LOG_TAG, "step=" + step + " mode=" + mode.title + " level=" + level
            + " " + details);
 }

 private String arrowLog(Puzzle.Arrow arrow) {
    Puzzle.Cell head = arrow.cells.get(0);
    return "arrow=" + (puzzle.arrows.indexOf(arrow) + 1) + " cells=" + arrow.cells.size()
            + " head=(" + head.row + "," + head.column + ") dir=(" + arrow.dx + "," + arrow.dy + ")";
 }

 private final Runnable clockTick = new Runnable() {
    @Override public void run() {
        if (!playing || clockBase == 0 || paused || result != null) return;
        if (mode == Progress.Mode.TIME && elapsedMillis() >= timeLimitMillis()) {
            if (!busy) {
                timedOut = true;
                showRetry();
                return;
            }
        }
        updateClock();
        gameHandler.postDelayed(this, 250);
    }
 };

 private final android.content.SharedPreferences.OnSharedPreferenceChangeListener restoredProgress =
        (preferences, key) -> {
            if (PlayerPreferences.RESTORED_THROUGH.equals(key)) applyRestoredProgress();
        };

 private void applyRestoredProgress() {
    int previous = progress.unlocked();
    progress.restoreUnlocked(PlayerPreferences.campaignUnlock(prefs));
    unlocked = progress.unlocked();
    if (unlocked > previous && playing && !busy && moves == 0 && hints == 0
            && mode == Progress.Mode.CLASSIC && level == previous && !home.isShowing()) {
        start(unlocked);
    }
 }

 @Override
 public void onCreate(Bundle state) {
    super.onCreate(state);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::finish);
    }
    android.util.Log.i(LOG_TAG, "step=activity_create restored=" + (state != null));
    prefs = getSharedPreferences("progress", 0);
    progress = new Progress(prefs.getString("campaign", ""), PlayerPreferences.campaignUnlock(prefs),
            snapshot -> prefs.edit().putString("campaign", snapshot).apply());
    unlocked = progress.unlocked();
    home = new PremiumHome(this, progress);
    themes = new ThemeManager(prefs);
    boolean hadFreeCatalog = prefs.contains("themeSelection") || prefs.contains("arrowColorMode")
            || prefs.contains("campaign") || prefs.contains("screenTheme");
    progress.migrateCustomization(hadFreeCatalog, themeSelection().theme(), themeSelection().mode());
    reducedMotion = prefs.getBoolean("reducedMotion", false);
    reducedEffects = !themeSelection().effects();
    highContrast = prefs.getBoolean("highContrast", false);
    sound = prefs.getBoolean("sound", true);
    haptics = prefs.getBoolean("haptics", true);
    doubleTapZoom = prefs.getBoolean("doubleTapZoom", false);
    android.util.Log.i(LOG_TAG, "step=settings_loaded sound=" + sound + " haptics=" + haptics
            + " theme=" + style().name + " reducedMotion=" + reducedMotion
            + " reducedEffects=" + reducedEffects);
    setVolumeControlStream(AudioManager.STREAM_MUSIC);
    effects = new GameSounds(this);
    effects.configure(sound, effectsVolume());
    music = new AmbientMusic(this);
    refreshMusic();
    getWindow().getDecorView().setSystemUiVisibility(5894);
    applySystemBarTheme();
    int orientation = prefs.getInt("orientation",
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    if (getRequestedOrientation() != orientation) setRequestedOrientation(orientation);
    if (state != null && state.containsKey("gameLevel")) {
        restoreGame(state);
    } else if (state != null && state.getBundle("homePausedGame") != null) {
        restoreGame(state.getBundle("homePausedGame"));
    } else {
        start(progress.unlocked());
    }
    prefs.registerOnSharedPreferenceChangeListener(restoredProgress);
    applyRestoredProgress();
    LeaderboardRepository.get(this).start();
 }

 @SuppressWarnings("deprecation")
 private void collisionFeedback() {
    android.util.Log.i(LOG_TAG, "step=collision_feedback soundOn=" + sound + " hapticsOn=" + haptics
            + " windowFocused=" + hasWindowFocus());
    if (!hasWindowFocus()) return;
    effects.play(R.raw.arrow_wrong_move, .50f);
    if (!haptics) return;
    Vibrator vibrator;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        VibratorManager manager = getSystemService(VibratorManager.class);
        vibrator = manager == null ? null : manager.getDefaultVibrator();
    } else {
        vibrator = getSystemService(Vibrator.class);
    }
    if (vibrator == null || !vibrator.hasVibrator()) return;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        int amplitude = vibrator.hasAmplitudeControl() ? 65 : VibrationEffect.DEFAULT_AMPLITUDE;
        vibrator.vibrate(VibrationEffect.createOneShot(40, amplitude));
    } else {
        vibrator.vibrate(40);
    }
 }

 boolean isLandscape() {
    return getResources().getConfiguration().orientation
            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
 }

 void toggleOrientation() {
    int orientation = isLandscape()
            ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    prefs.edit().putInt("orientation", orientation).apply();
    setRequestedOrientation(orientation);
 }

 @Override
 protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    if (playing) saveGameState(state);
 }

 private void saveGameState(Bundle state) {
    state.putInt("gameLevel", level);
    state.putInt("puzzleLayoutVersion", puzzle.layoutVersion);
    state.putString("mode", mode.name());
    state.putInt("challengeDay", challengeDay);
    boolean pendingImpact = board.blocker != null && !board.impactReached;
    state.putInt("lives", lives - (pendingImpact && !shield && mode != Progress.Mode.ZEN ? 1 : 0));
    state.putInt("mistakes", mistakes + (pendingImpact ? 1 : 0));
    state.putInt("hints", hints);
    state.putInt("moves", moves);
    state.putBoolean("shield", shield && !pendingImpact);
    state.putBoolean("timedOut", timedOut);
    state.putBoolean("paused", paused);
    state.putLong("elapsed", elapsedMillis());
    if (result != null) {
        state.putIntArray("result", new int[]{result.stars, result.earned, result.bestSeconds, result.best ? 1 : 0});
        state.putString("resultAchievements", result.achievements);
    }
    Puzzle.Arrow escaping = board.blocker == null ? board.moving : null;
    state.putInt("hint", puzzle.arrows.indexOf(board.hint));
    boolean[] gone = new boolean[puzzle.arrows.size()];
    for (int i = 0; i < gone.length; i++) {
        Puzzle.Arrow arrow = puzzle.arrows.get(i);
        gone[i] = arrow.gone || arrow == escaping;
    }
    state.putBooleanArray("gone", gone);
    ArrayList<Integer> history = new ArrayList<>(undoHistory);
    if (escaping != null) history.add(puzzle.arrows.indexOf(escaping));
    state.putIntegerArrayList("undoHistory", history);
    board.saveViewport(state);
 }

 private void restoreGame(Bundle state) {
    mode = Progress.Mode.valueOf(state.getString("mode", Progress.Mode.CLASSIC.name()));
    android.util.Log.i(LOG_TAG, "step=game_restore_start mode=" + mode + " level=" + state.getInt("gameLevel"));
    challengeDay = state.getInt("challengeDay");
    int layout = state.getInt("puzzleLayoutVersion", state.getBoolean("wovenPaths") ? 1 : 0);
    begin(state.getInt("gameLevel"), layout);
    elapsed = state.getLong("elapsed");
    clockBase = SystemClock.elapsedRealtime();
    mistakes = state.getInt("mistakes");
    hints = state.getInt("hints");
    moves = state.getInt("moves");
    shield = state.getBoolean("shield");
    timedOut = state.getBoolean("timedOut");
    int[] savedResult = state.getIntArray("result");
    if (savedResult != null && savedResult.length == 4) {
        result = new Progress.Result(savedResult[0], savedResult[1], savedResult[2], savedResult[3] != 0,
                state.getString("resultAchievements", ""));
    }
    lives = state.getInt("lives", 3);
    boolean[] gone = state.getBooleanArray("gone");
    if (gone != null && gone.length == puzzle.arrows.size()) {
        for (int i = 0; i < gone.length; i++) puzzle.arrows.get(i).gone = gone[i];
    }
    ArrayList<Integer> history = state.getIntegerArrayList("undoHistory");
    if (history != null) undoHistory.addAll(history);
    int hintIndex = state.getInt("hint", -1);
    if (hintIndex >= 0 && hintIndex < puzzle.arrows.size()) {
        Puzzle.Arrow hint = puzzle.arrows.get(hintIndex);
        if (!hint.gone) board.hint = hint;
    }
    board.restoreViewport(state);
    logStep("game_restored", "layoutVersion=" + puzzle.layoutVersion + " moves=" + moves
            + " mistakes=" + mistakes + " hints=" + hints + " lives=" + lives
            + " remaining=" + puzzle.remaining() + " zoom=" + board.zoom);
    update();
    if (lives == 0 || timedOut) showRetry();
    else if (puzzle.remaining() == 0) showWin();
    else if (state.getBoolean("paused")) pauseGame();
 }
 ThemeManager.Selection themeSelection() { return themes.current(); }
 GameStyle style() { return themeSelection().style(); }
 private boolean neonGameplay() { return themeSelection().theme() == GameStyle.NEON_THEME; }
 int customizationTier() { return progress.rewardTier(); }
 boolean themeOwned(int theme, int tier) { return progress.themeOwned(theme, tier); }
 boolean skinOwned(ArrowColorMode mode, int tier) { return progress.skinOwned(mode, tier); }
 int clearsForSkin(ArrowColorMode mode) { return progress.clearsForSkin(mode); }

 void insetPadding(View view, int horizontal, int vertical) {
    int x = dp(horizontal);
    int y = dp(vertical);
    view.setPadding(x, y, x, y);
    SystemBarColors barColors = new SystemBarColors();
    systemBars = barColors;
    view.setForeground(barColors);
    view.setOnApplyWindowInsetsListener((target, insets) -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            barColors.statusTop = insets.getInsets(WindowInsets.Type.statusBars()).top;
            Insets navigation = insets.getInsets(WindowInsets.Type.navigationBars());
            barColors.navigationBottom = navigation.bottom;
            barColors.navigationLeft = navigation.left;
            barColors.navigationRight = navigation.right;
            barColors.invalidateSelf();
            Insets edge = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            target.setPadding(x + edge.left, y + edge.top, x + edge.right, y + edge.bottom);
        } else {
            target.setPadding(x + insets.getSystemWindowInsetLeft(), y + insets.getSystemWindowInsetTop(),
                    x + insets.getSystemWindowInsetRight(), y + insets.getSystemWindowInsetBottom());
        }
        return insets;
    });
    view.requestApplyInsets();
 }

 private final class SystemBarColors extends android.graphics.drawable.Drawable {
    private final Paint paint = new Paint();
    private int statusTop, navigationBottom, navigationLeft, navigationRight;

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        paint.setColor(style().background);
        if (statusTop > 0) {
            canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.top + statusTop, paint);
        }
        paint.setColor(style().backgroundEnd);
        if (navigationBottom > 0) {
            canvas.drawRect(bounds.left, bounds.bottom - navigationBottom, bounds.right, bounds.bottom, paint);
        }
        if (navigationLeft > 0) {
            canvas.drawRect(bounds.left, bounds.top, bounds.left + navigationLeft, bounds.bottom, paint);
        }
        if (navigationRight > 0) {
            canvas.drawRect(bounds.right - navigationRight, bounds.top, bounds.right, bounds.bottom, paint);
        }
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
 }

 void base() {
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    insetPadding(root, 8, 4);
    root.setBackground(ThemeManager.backdrop(style()));
    setContentView(root);
 }
 int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setSoundEffectsEnabled(false);b.setOnClickListener(v->{ logStep("ui_button_tap", "button=" + s); effects.play(R.raw.ui_click, .40f); r.run(); });return b;}
 private void menu() { openGamePopup(home::show); }

 int currentClassicLevel() { return mode == Progress.Mode.CLASSIC ? level : 0; }

 private void openGamePopup(Runnable popup) {
    if (!playing || home.isShowing() || themePickerShowing
            || busy && result == null && lives > 0 && !timedOut) return;
    saveDailyRun();
    stopClock();
    popup.run();
 }

 void gameMenuClosed() {
    if (isFinishing() || isDestroyed()) return;
    applyGameTheme();
    if (result != null) showCelebration();
    else if (lives <= 0 || timedOut) showRetry();
    else if (inForeground) startClock();
 }

 void applyThemeSelection(ThemeManager.Selection selection) {
    ThemeManager.Selection previous = themeSelection();
    if (selection.equals(previous)) return;
    themes.apply(selection);
    reducedEffects = !selection.effects();
    applySystemBarTheme();
    applyGameTheme();
    if (!reducedMotion && selection.effects() && previous.theme() != selection.theme()) {
        android.graphics.drawable.TransitionDrawable transition =
                new android.graphics.drawable.TransitionDrawable(new android.graphics.drawable.Drawable[]{
                        ThemeManager.backdrop(previous.style()), ThemeManager.backdrop(selection.style())});
        transition.setCrossFadeEnabled(true);
        root.setBackground(transition);
        transition.startTransition(240);
    }
 }

 void showThemePicker() { showThemePicker(false); }

 void showThemePicker(boolean openArrowStyles) {
    if (themePickerShowing || paused || busy && !home.isShowing()) return;
    themePickerShowing = true;
    stopClock();
    ThemeSelectionDialog picker = new ThemeSelectionDialog(this);
    picker.show().setOnDismissListener(dialog -> {
        themePickerShowing = false;
        if (inForeground) startClock();
    });
    if (openArrowStyles) picker.openArrowStyles();
 }

 AlertDialog.Builder themeDialogBuilder() {
    int dialogTheme = style().light ? android.R.style.Theme_Material_Light_Dialog_Alert
            : android.R.style.Theme_Material_Dialog_Alert;
    return new AlertDialog.Builder(this, dialogTheme);
 }

 AlertDialog showThemedDialog(AlertDialog.Builder builder) {
    AlertDialog dialog = builder.create();
    showThemedDialog(dialog);
    return dialog;
 }

 private void showThemedDialog(AlertDialog dialog) {
    GameStyle style = style();
    dialog.show();
    Window window = dialog.getWindow();
    if (window != null) {
        window.setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(
                roundedSurface(style.surface, style.border(), 20), dp(12)));
    }
    for (int action : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL,
            AlertDialog.BUTTON_POSITIVE}) {
        Button button = dialog.getButton(action);
        if (button != null) button.setTextColor(style.accent);
    }
    ListView list = dialog.getListView();
    if (list != null) list.setCacheColorHint(style.surface);
 }

 @SuppressWarnings("deprecation")
 private void applySystemBarTheme() {
    GameStyle style = style();
    if (systemBars != null) systemBars.invalidateSelf();
    if (Build.VERSION.SDK_INT < 35) {
        getWindow().setStatusBarColor(style.background);
        getWindow().setNavigationBarColor(style.backgroundEnd);
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int themed = (ArrowColorProvider.isLight(style.background) ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (ArrowColorProvider.isLight(style.backgroundEnd) ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
            controller.setSystemBarsAppearance(themed, appearance);
        }
        return;
    }
    View decor = getWindow().getDecorView();
    int appearance = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        appearance |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    }
    int flags = decor.getSystemUiVisibility() & ~appearance;
    decor.setSystemUiVisibility(style().light ? flags | appearance : flags);
 }

 void coinFeedback() { effects.play(R.raw.ui_coin, .35f); }

 void setSoundEffects(boolean enabled) {
    sound = enabled;
    prefs.edit().putBoolean("sound", enabled).apply();
    effects.configure(enabled, effectsVolume());
 }

 int effectsVolume() { return audioVolume("effectsVolume", 75); }

 void setEffectsVolume(int volume) {
    prefs.edit().putInt("effectsVolume", volume).apply();
    effects.configure(sound, volume);
 }

 void previewEffects() { effects.play(R.raw.ui_click, .40f); }

 boolean musicEnabled() { return prefs.getBoolean("music", false); }

 void setMusic(boolean enabled) {
    prefs.edit().putBoolean("music", enabled).apply();
    refreshMusic();
    if (portraitHud != null) portraitHud.setMusicEnabled(enabled);
 }

 int musicVolume() { return audioVolume("musicVolume", 40); }

 void setMusicVolume(int volume) {
    prefs.edit().putInt("musicVolume", volume).apply();
    refreshMusic();
 }

 AmbientMusic.Track musicTrack() {
    return AmbientMusic.Track.fromPreference(prefs.getString("musicTrack", null));
 }

 void setMusicTrack(AmbientMusic.Track track) {
    prefs.edit().putString("musicTrack", track.name()).apply();
    refreshMusic();
 }

 private int audioVolume(String key, int fallback) {
    return Math.max(0, Math.min(100, prefs.getInt(key, fallback)));
 }

 private void refreshMusic() { music.configure(musicTrack(), musicEnabled(), musicVolume()); }

 void launchArchive(int day) {
    if (!progress.dailyDone(day)) return;
    mode = Progress.Mode.DAILY;
    challengeDay = day;
    begin(1);
 }
 void start(int selectedLevel) {
    launch(Progress.Mode.CLASSIC, selectedLevel);
 }

 void launch(Progress.Mode selected, int stage) {
    mode = selected;
    challengeDay = today();
    begin(stage);
    if (mode == Progress.Mode.DAILY) restoreDailyRun();
 }

 private void begin(int selectedLevel) {
    begin(selectedLevel, -1);
 }

 private Puzzle loadCampaign(int selectedLevel) {
    try {
        return new Puzzle(LevelRepository.read(getAssets().open(LevelRepository.ASSET), selectedLevel));
    } catch (java.io.IOException error) {
        throw new IllegalStateException("Missing or invalid bundled campaign", error);
    }
 }

 private void begin(int selectedLevel, int layoutVersion) {
    home.dismiss();
    stopClock();
    level = selectedLevel;
    lives = 3;
    busy = false;
    playing = true;
    long generationStarted = SystemClock.elapsedRealtime();
    logStep("puzzle_generation_start", "challengeDay=" + challengeDay + " requestedLayout=" + layoutVersion);
    puzzle = mode == Progress.Mode.DAILY ? Puzzle.daily(challengeDay)
            : mode == Progress.Mode.ENDLESS ? Puzzle.endless(level)
            : layoutVersion < 0 || layoutVersion >= Puzzle.CAMPAIGN_LAYOUT
                ? loadCampaign(level) : new Puzzle(level, layoutVersion);
    int clearAtStart = 0, shortestArrow = Integer.MAX_VALUE, longestArrow = 0;
    for (Puzzle.Arrow arrow : puzzle.arrows) {
        if (puzzle.clear(arrow)) clearAtStart++;
        shortestArrow = Math.min(shortestArrow, arrow.cells.size());
        longestArrow = Math.max(longestArrow, arrow.cells.size());
    }
    logStep("puzzle_generation_complete", "shape=" + puzzle.name + " grid=" + puzzle.rows + "x" + puzzle.columns
            + " arrows=" + puzzle.arrows.size() + " clearExits=" + clearAtStart
            + " arrowLengthRange=" + shortestArrow + ".." + longestArrow
            + " layoutVersion=" + puzzle.layoutVersion + " generationMs="
            + (SystemClock.elapsedRealtime() - generationStarted));
    mistakes = hints = moves = 0;
    escapeStreak = 0;
    lastEscapeAt = 0L;
    elapsed = 0;
    shield = paused = timedOut = false;
    result = null;
    undoHistory.clear();
    base();
    boolean landscape = isLandscape();
    gameIcons.clear();

    LinearLayout header = gameHeader = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);

    LinearLayout title = new LinearLayout(this);
    title.setOrientation(LinearLayout.VERTICAL);
    title.setGravity(landscape ? Gravity.CENTER : Gravity.START);
    levelTitle = gameLabel(mode == Progress.Mode.CLASSIC ? "Level " + level
            : mode == Progress.Mode.DAILY ? "Daily Challenge" : mode.title + " · " + level, 16);
    levelTitle.setMaxLines(2);
    levelTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    levelTitle.setTypeface(null, Typeface.BOLD);
    levelTitle.setOnClickListener(view -> openGamePopup(home::levels));
    levelTitle.setOnLongClickListener(view -> {
        openGamePopup(this::showSecretLevelJump);
        return true;
    });
    shapeTitle = gameLabel("", 12);
    shapeTitle.setMaxLines(landscape ? 2 : 1);
    shapeTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    shapeTitle.setVisibility(View.GONE);

    LinearLayout counters = new LinearLayout(this);
    counters.setOrientation(LinearLayout.VERTICAL);
    counters.setGravity(Gravity.CENTER);
    heartsView = new HeartsView();
    remainingText = gameLabel("", 12);
    LinearLayout walletRow = new LinearLayout(this);
    walletRow.setOrientation(LinearLayout.HORIZONTAL);
    walletRow.setGravity(Gravity.CENTER_VERTICAL);
    ImageView coinIcon = new ImageView(this);
    coinIcon.setImageResource(R.drawable.coin_icon);
    coinIcon.setContentDescription("Coins");
    LinearLayout.LayoutParams coinParams = new LinearLayout.LayoutParams(dp(15), dp(15));
    coinParams.setMarginEnd(dp(4));
    walletRow.addView(coinIcon, coinParams);
    walletText = gameLabel("", 12);
    walletText.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    walletRow.addView(walletText, new LinearLayout.LayoutParams(-2, -2));
    clockText = gameLabel("", 12);
    clockText.setVisibility(mode == Progress.Mode.TIME ? View.VISIBLE : View.GONE);

    portraitHud = null;
    if (landscape) {
        counters.addView(heartsView, new LinearLayout.LayoutParams(dp(62), dp(22)));
        counters.addView(remainingText);
        counters.addView(clockText);
        counters.setPadding(dp(7), 0, dp(7), 0);

        header.addView(LandscapeGameLayout.brand(this), new LinearLayout.LayoutParams(0, dp(48), 1));
        title.setPadding(dp(7), 0, dp(7), 0);
        title.addView(levelTitle);
        header.addView(title, new LinearLayout.LayoutParams(-2, dp(48)));
        header.addView(counters, new LinearLayout.LayoutParams(-2, -2));
        walletRow.setPadding(dp(8), 0, dp(8), 0);
        header.addView(walletRow, new LinearLayout.LayoutParams(-2, dp(48)));
        ImageButton landscapeSettings = gameIcon(R.drawable.ic_home_settings, 0xff8495af,
                "Settings", () -> openGamePopup(home::settings));
        header.addView(landscapeSettings, new LinearLayout.LayoutParams(dp(48), dp(48)));
    } else {
        portraitHud = new PortraitGameHud(this, levelTitle, remainingText, heartsView, walletRow, clockText);
        portraitHud.addShortcut("🎯", "Daily Challenge", () -> openGamePopup(home::daily));
        portraitHud.addShortcut("🏆", "Leaderboard", () -> openGamePopup(home::leaderboard));
        portraitHud.addShortcut("🎮", "Menu", () -> openGamePopup(home::show));
        portraitHud.addShortcut("🎨", "Theme", this::showThemePicker);
        portraitHud.addShortcut("⚙️", "Settings", () -> openGamePopup(home::settings));
        portraitHud.addPowers(this::hint, () -> useDirectPower(Progress.Power.AUTO));
    }
    completionBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    standardMeter = completionBar.getProgressDrawable();
    completionBar.setMax(puzzle.arrows.size());
    completionBar.setContentDescription("Puzzle completion");
    ImageButton resetZoom = gameIcon(R.drawable.ic_fit, 0xff4f9cff, "Fit to Screen", () -> board.fitViewport());

    board = new Board(this);
    board.setClipToOutline(true);
    FrameLayout boardArea = new FrameLayout(this);
    boardArea.addView(board, new FrameLayout.LayoutParams(-1, -1));
    FrameLayout.LayoutParams fitParams = new FrameLayout.LayoutParams(dp(48), dp(48),
            Gravity.TOP | Gravity.END);
    fitParams.topMargin = dp(4);
    fitParams.setMarginEnd(dp(4));
    boardArea.addView(resetZoom, fitParams);

    neonHorizon = null;
    if (landscape) {
        addLandscapeGame(header, boardArea);
    } else {
        root.addView(portraitHud, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams meterParams = new LinearLayout.LayoutParams(-1, dp(3));
        meterParams.topMargin = dp(6);
        meterParams.setMarginStart(dp(10));
        meterParams.setMarginEnd(dp(10));
        root.addView(completionBar, meterParams);
        LinearLayout.LayoutParams boardParams = new LinearLayout.LayoutParams(-1, 0, 1);
        boardParams.topMargin = dp(5);
        boardParams.bottomMargin = dp(2);
        root.addView(boardArea, boardParams);
        neonHorizon = new View(this);
        neonHorizon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(neonHorizon, new LinearLayout.LayoutParams(-1, dp(24)));
    }
    applyGameTheme();
    update();
    startClock();
 }

 private void showSecretLevelJump() {
    EditText input = new EditText(this);
    input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    input.setHint("Level number");
    input.setSingleLine(true);
    new AlertDialog.Builder(this)
            .setTitle("Jump to level")
            .setMessage("Enter a level number")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Go", (dialog, which) -> {
                String value = input.getText().toString().trim();
                try {
                    int requestedLevel = Integer.parseInt(value);
                    if (requestedLevel < 1) throw new NumberFormatException();
                    mode = Progress.Mode.CLASSIC;
                    start(requestedLevel);
                } catch (NumberFormatException error) {
                    Toast.makeText(this, "Enter a valid level number", Toast.LENGTH_SHORT).show();
                }
            }).setOnDismissListener(dialog -> gameMenuClosed()).show();
 }

 private TextView gameLabel(String label, int size) {
    TextView view = new TextView(this);
    view.setText(label);
    view.setTextSize(size);
    return view;
 }


 private ImageButton gameIcon(int icon, int color, String label, Runnable action) {
    ImageButton button = new ImageButton(this);
    button.setImageResource(icon);
    button.setTag(icon);
    button.setScaleType(ImageView.ScaleType.CENTER);
    button.setContentDescription(label);
    button.setSoundEffectsEnabled(false);
    if (Build.VERSION.SDK_INT >= 26) button.setTooltipText(label);
    button.setOnClickListener(view -> runGameShortcut(action));
    gameIcons.put(button, color);
    return button;
 }

 void runGameShortcut(Runnable action) {
    effects.play(R.raw.ui_click, .40f);
    action.run();
 }

 private void addLandscapeGame(LinearLayout header, View boardArea) {
    LandscapeGameLayout layout = new LandscapeGameLayout(this);
    layout.addNavigation("Pause / Resume", R.drawable.ic_home_play, PopupChrome.WHITE, true, this::pauseGame);
    layout.addNavigation("Restart", R.drawable.ic_restart, NeonGameChrome.CYAN, false, this::restartRun);
    layout.addNavigation("Levels", R.drawable.ic_home_levels, 0xff4eccff, false, () -> openGamePopup(home::levels));
    layout.addNavigation("Leaderboard", R.drawable.ic_home_trophy, PopupChrome.GOLD, false,
            () -> openGamePopup(home::leaderboard));
    layout.addNavigation("Daily Challenge", R.drawable.ic_menu_calendar, PopupChrome.GOLD, false,
            () -> openGamePopup(home::daily));
    layout.addNavigation("Themes", R.drawable.ic_palette, 0xffff89c4, false, this::showThemePicker);
    layout.addNavigation("Menu", R.drawable.ic_menu_gamepad, 0xffffa84e, false,
            () -> openGamePopup(home::show));
    layout.addTool("Extra Health", R.drawable.ic_extra_life, 0xffff739f, Progress.Power.HEART.cost + " coins",
            () -> useDirectPower(Progress.Power.HEART));
    layout.addTool("Hint", R.drawable.ic_hint, PopupChrome.GOLD, null, this::hint);
    layout.addTool("Undo", R.drawable.ic_undo, 0xff46c9ff, null, this::undo);
    layout.addToolShortcut("Auto Escape · " + Progress.Power.AUTO.cost + " coins", R.drawable.ic_bolt, 0xffffa84e,
            () -> useDirectPower(Progress.Power.AUTO));
    layout.attach(root, header, boardArea, completionBar);
 }

 void applyPressFeedback(View view) {
    view.setStateListAnimator(null);
    view.setScaleX(1f);
    view.setScaleY(1f);
    if (reducedMotion || reducedEffects) return;
    android.animation.StateListAnimator states = new android.animation.StateListAnimator();
    states.addState(new int[]{android.R.attr.state_pressed}, pressScale(view, .97f, 85));
    states.addState(new int[0], pressScale(view, 1f, 120));
    view.setStateListAnimator(states);
 }

 private android.animation.ObjectAnimator pressScale(View view, float scale, long duration) {
    return android.animation.ObjectAnimator.ofPropertyValuesHolder(view,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, scale)).setDuration(duration);
 }

 private void applyGameTheme() {
    GameStyle style = style();
    boolean neon = neonGameplay();
    boolean effects = !reducedEffects && !highContrast;
    int border = style.border();
    int muted = style.muted();
    int accent = style.accent;
    int boardFill = style.boardSurface(themeSelection().boardStyle());
    root.setBackground(neon ? NeonGameChrome.backdrop() : ThemeManager.backdrop(style));
    board.setBackground(neon
            ? NeonGameChrome.panel(this, 22, 0xffe77dff, boardFill, effects)
            : roundedSurface(boardFill, border, 16));
    boolean wideHeader = portraitHud == null;
    int headerSurface = wideHeader ? 0xff151340 : PortraitGameHud.TITLE_SURFACE;
    if (wideHeader) {
        gameHeader.setBackground(NeonGameChrome.panel(this, 12, NeonGameChrome.VIOLET, headerSurface, effects));
    } else {
        portraitHud.refreshPressFeedback();
        portraitHud.setMusicEnabled(musicEnabled());
    }
    if (neonHorizon != null) {
        neonHorizon.setVisibility(neon && effects ? View.VISIBLE : View.GONE);
        if (neon && effects && neonHorizon.getBackground() == null) neonHorizon.setBackground(NeonGameChrome.horizon());
    }
    board.refreshShaders();
    board.invalidate();
    levelTitle.setTextColor(wideHeader ? PopupChrome.WHITE : PortraitGameHud.TEXT);
    if (mode == Progress.Mode.CLASSIC) applyClassicLevelTitle(headerSurface);
    shapeTitle.setTextColor(muted);
    remainingText.setTextColor(wideHeader ? NeonGameChrome.WHITE : PortraitGameHud.TEXT);
    walletText.setTextColor(wideHeader ? NeonGameChrome.WHITE : 0xffbac9e9);
    clockText.setTextColor(NeonGameChrome.CYAN);
    completionBar.setProgressTintList(neon ? null : android.content.res.ColorStateList.valueOf(accent));
    completionBar.setProgressDrawable(neon ? NeonGameChrome.meter(this) : standardMeter);
    heartsView.applyPalette(style);

    for (Map.Entry<ImageButton, Integer> action : gameIcons.entrySet()) {
        ImageButton icon = action.getKey();
        int resource = (int) icon.getTag();
        boolean headerTile = resource == R.drawable.ic_home_settings;
        int tint = headerTile ? PopupChrome.WHITE : neon ? NeonGameChrome.WHITE
                : ArrowColorProvider.ensureContrast(action.getValue(), boardFill);
        styleGameIcon(icon, tint, style, headerTile, effects);
    }
 }

 private void applyClassicLevelTitle(int surface) {
    String word = "Level";
    String label = word + " " + level;
    String crown = portraitHud == null ? "" : "👑 ";
    String title = crown + label;
    levelTitle.setContentDescription(label);
    if (highContrast) {
        levelTitle.setTextColor(ArrowColorProvider.monochrome(surface));
        levelTitle.setText(title);
        return;
    }
    SpannableString colored = new SpannableString(title);
    if (portraitHud == null) {
        for (int i = 0; i < word.length(); i++) {
            int color = ArrowColorProvider.ensureContrast(LEVEL_TITLE_COLORS[i], surface);
            colored.setSpan(new ForegroundColorSpan(color), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    int numberColor = ArrowColorProvider.ensureContrast(portraitHud == null ? 0xffffbc48 : 0xffffd846, surface);
    colored.setSpan(new ForegroundColorSpan(numberColor), crown.length() + word.length() + 1, title.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    levelTitle.setText(colored);
 }

 private void styleGameIcon(ImageButton icon, int tint, GameStyle style, boolean neonTile, boolean effects) {
    android.graphics.drawable.Drawable tile = neonTile
            ? NeonGameChrome.panel(this, 13, NeonGameChrome.VIOLET, 0xff171338, effects) : null;
    android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
    mask.setShape(neonTile ? android.graphics.drawable.GradientDrawable.RECTANGLE
            : android.graphics.drawable.GradientDrawable.OVAL);
    if (neonTile) mask.setCornerRadius(dp(13));
    mask.setColor(Color.WHITE);
    int ripple = style.light ? 0x240e2d50 : 0x30d3ecff;
    icon.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(ripple), tile, mask));
    icon.setPadding(0, 0, 0, 0);
    icon.setColorFilter(tint);
    applyPressFeedback(icon);
 }

 private android.graphics.drawable.GradientDrawable roundedSurface(int fill, int border, int radius) {
    android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
    shape.setColor(fill);
    shape.setCornerRadius(dp(radius));
    shape.setStroke(dp(1), border);
    return shape;
 }



 void update() {
    heartsView.updateLives(lives, mode == Progress.Mode.ZEN);
    int remaining = puzzle.remaining();
    if (portraitHud == null) remainingText.setText(remaining + " left");
    else portraitHud.setRemaining(remaining);
    remainingText.setContentDescription(remaining + (remaining == 1 ? " arrow left" : " arrows left"));
    walletText.setText(progress.coins() + (shield ? " · Shield" : ""));
    if (portraitHud != null) {
        portraitHud.setAutoStock(progress.stock(Progress.Power.AUTO), Progress.Power.AUTO.cost);
    }
    completionBar.setProgress(puzzle.arrows.size() - remaining, !reducedMotion);
    updateClock();
 }


 private void undo() {
    if (busy || undoHistory.isEmpty()) {
        logStep("undo_rejected", "busy=" + busy + " historySize=" + undoHistory.size());
        return;
    }
    int index = undoHistory.remove(undoHistory.size() - 1);
    puzzle.arrows.get(index).gone = false;
    logStep("undo_applied", "arrow=" + (index + 1) + " remaining=" + puzzle.remaining()
            + " historySize=" + undoHistory.size());
    board.hint = null;
    board.invalidate();
    update();
    saveDailyRun();
 }
 void select(Puzzle.Arrow arrow) {
    if (busy || paused || arrow.gone) {
        logStep("move_ignored", arrowLog(arrow) + " busy=" + busy + " paused=" + paused + " gone=" + arrow.gone);
        return;
    }
    moves++;
    logStep("move_attempt", "move=" + moves + " " + arrowLog(arrow)
            + " remainingBefore=" + puzzle.remaining());
    board.hint = null;
    Puzzle.Block block = puzzle.firstBlock(arrow);
    busy = true;
    Board active = board;
    if (block != null) {
        logStep("move_blocked", arrowLog(arrow) + " blocker=" + (puzzle.arrows.indexOf(block.arrow) + 1)
                + " contactCell=" + block.cell + " livesBefore=" + lives + " shield=" + shield);
        active.animateCollision(arrow, block, () -> {
            mistakes++;
            if (shield) shield = false;
            else if (mode != Progress.Mode.ZEN) lives--;
            collisionFeedback();
            logStep("collision_impact", arrowLog(arrow) + " blocker=" + (puzzle.arrows.indexOf(block.arrow) + 1)
                    + " mistakes=" + mistakes + " livesAfter=" + lives + " shieldRemaining=" + shield);
            update();
        }, () -> {
            busy = false;
            logStep("collision_return_complete", arrowLog(arrow) + " move=" + moves
                    + " mistakes=" + mistakes + " lives=" + lives);
            update();
            saveDailyRun();
            if (lives == 0) showRetry();
            else active.runQueuedTap();
        });
        return;
    }
    logStep("escape_accepted", arrowLog(arrow) + " move=" + moves
            + " remaining=" + puzzle.remaining());
    progress.recordEscape(today());
    active.animateArrow(arrow, () -> {
        if (board != active || !busy) return;
        showEscapePraise(active);
        arrow.gone = true;
        undoHistory.add(puzzle.arrows.indexOf(arrow));
        busy = false;
        update();
        active.invalidate();
        logStep("escape_complete", arrowLog(arrow) + " remaining=" + puzzle.remaining()
                + " elapsedMs=" + elapsedMillis());
        if (puzzle.remaining() == 0) showWin();
        else {
            saveDailyRun();
            active.runQueuedTap();
        }
    });
 }

 private void showEscapePraise(Board active) {
    if (!inForeground || paused) return;
    long now = SystemClock.elapsedRealtime();
    long gap = lastEscapeAt == 0L ? Long.MAX_VALUE : now - lastEscapeAt;
    escapeStreak = gap <= ESCAPE_COMBO_WINDOW_MS ? escapeStreak + 1 : 1;
    lastEscapeAt = now;
    if (escapeStreak >= 2) {
        int index = java.util.concurrent.ThreadLocalRandom.current().nextInt(ESCAPE_PRAISE.length);
        active.showComboPopup(ESCAPE_PRAISE[index]);
    }
 }

 private void resetEscapeCombo() {
    escapeStreak = 0;
    lastEscapeAt = 0L;
    if (board != null) board.clearComboPopup();
 }

 private void restartRun() {
    logStep("level_restart", "moves=" + moves + " mistakes=" + mistakes + " remaining="
            + (puzzle == null ? -1 : puzzle.remaining()));
    if (mode == Progress.Mode.DAILY) prefs.edit().remove("dailyRun").apply();
    begin(level, puzzle.layoutVersion);
 }

 private void showRetry() {
    if (recoveryDialog != null) return;
    logStep("run_failed", "reason=" + (timedOut ? "timeout" : "out_of_lives")
            + " moves=" + moves + " mistakes=" + mistakes + " remaining=" + puzzle.remaining());
    busy = true;
    stopClock();
    if (mode == Progress.Mode.DAILY && challengeDay == today()) prefs.edit().remove("dailyRun").apply();
    effects.play(R.raw.ui_over, .53f);
    RecoveryDialog recovery = new RecoveryDialog(this, timedOut, progress.coins());
    recoveryDialog = recovery;
    recovery.show(() -> {
        if (recoveryDialog != recovery) return;
        recoveryDialog = null;
        if (playing && lives > 0 && !timedOut) {
            busy = false;
            if (inForeground) startClock();
        }
    }, this::restartRun, this::menu);
 }

 boolean purchaseRecovery(int health) {
    if (recoveryDialog == null || !playing || !busy || timedOut || result != null
            || !progress.buyRecovery(lives, health)) return false;
    lives = health;
    update();
    saveDailyRun();
    coinFeedback();
    logStep("health_restored", "lives=" + lives + " coins=" + progress.coins());
    return true;
 }

 private void showWin() {
    busy = true;
    stopClock();
    if (result == null) {
        result = progress.complete(mode, level, challengeDay, today(), mistakes, hints, elapsedSeconds());
        unlocked = progress.unlocked();
        logStep("level_completed", "stars=" + result.stars + " coinsEarned=" + result.earned
                + " bestSeconds=" + result.bestSeconds + " newBest=" + result.best
                + " mistakes=" + mistakes + " hints=" + hints + " moves=" + moves
                + " unlockedThrough=" + unlocked + " achievements=" + result.achievements);
        android.content.SharedPreferences.Editor save = prefs.edit().putInt("unlocked", unlocked);
        if (mode == Progress.Mode.DAILY && challengeDay == today()) save.remove("dailyRun");
        save.apply();
        LeaderboardRepository.get(this).progressChanged();
        effects.play(R.raw.ui_win, .62f);
    }
    update();
    showCelebration();
 }

 private void showCelebration() {
    if (levelClearedDialog != null) return;
    boolean hasNext = mode != Progress.Mode.DAILY
            && (mode == Progress.Mode.ENDLESS || level < Puzzle.CLASSIC_LEVEL_COUNT);
    levelClearedDialog = new LevelClearedDialog(this, result, elapsedSeconds(), moves, mistakes, hints);
    levelClearedDialog.show(() -> levelClearedDialog = null, this::restartRun, this::menu,
            hasNext ? () -> begin(level == Integer.MAX_VALUE ? level : level + 1) : null);
 }

 int today() { return Progress.day(System.currentTimeMillis()); }
 private int elapsedSeconds() { return Math.max(1, (int) (elapsedMillis() / 1000)); }
 private long elapsedMillis() { return elapsed + (clockBase == 0 ? 0 : SystemClock.elapsedRealtime() - clockBase); }
 private long timeLimitMillis() { return Math.max(45L, puzzle.arrows.size() * 3L) * 1000L; }

 private void startClock() {
    if (!playing || paused || home.isShowing() || themePickerShowing || result != null
            || lives == 0 || timedOut || clockBase != 0) return;
    clockBase = SystemClock.elapsedRealtime();
    logStep("clock_started", "elapsedMs=" + elapsed + " timeAttack=" + (mode == Progress.Mode.TIME));
    if (mode == Progress.Mode.TIME) gameHandler.post(clockTick);
 }

 private void stopClock() {
    elapsed = elapsedMillis();
    if (clockBase != 0) logStep("clock_stopped", "elapsedMs=" + elapsed);
    clockBase = 0;
    gameHandler.removeCallbacks(clockTick);
 }

 private void updateClock() {
    if (mode != Progress.Mode.TIME || clockText == null) return;
    long seconds = Math.max(0, (timeLimitMillis() - elapsedMillis() + 999) / 1000);
    clockText.setText(String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60));
 }

 private void pauseGame() {
    if (!playing || busy || paused) return;
    logStep("game_paused", "moves=" + moves + " remaining=" + puzzle.remaining());
    paused = true;
    resetEscapeCombo();
    stopClock();
    saveDailyRun();
    String[] options = {"Resume", "Fit to Screen", isLandscape() ? "Portrait mode" : "Landscape mode",
            "Restart puzzle", "Game menu"};
    AlertDialog dialog = themeDialogBuilder().setTitle("Paused").setItems(options, (d, item) -> {
        if (item == 1) board.fitViewport();
        if (item == 2) toggleOrientation();
        if (item == 3) restartRun();
        if (item == 4) menu();
    }).create();
    dialog.setOnDismissListener(d -> {
        paused = false;
        logStep("game_resumed", "moves=" + moves + " remaining=" + puzzle.remaining());
        startClock();
    });
    showThemedDialog(dialog);
 }

 private Puzzle.Arrow legalArrow() {
    for (Puzzle.Arrow arrow : puzzle.arrows) if (!arrow.gone && puzzle.clear(arrow)) return arrow;
    return null;
 }

 private void hint() {
    if (busy) return;
    Puzzle.Arrow arrow = legalArrow();
    if (arrow == null) {
        logStep("hint_unavailable", "remaining=" + puzzle.remaining());
        return;
    }
    hints++;
    logStep("hint_used", "hintCount=" + hints + " " + arrowLog(arrow));
    board.showHint(arrow);
    saveDailyRun();
 }

 private void useDirectPower(Progress.Power power) {
    if (!playing || busy || paused || result != null || lives <= 0 || timedOut) return;
    Puzzle.Arrow arrow = power == Progress.Power.AUTO ? legalArrow() : null;
    boolean useful = power == Progress.Power.AUTO ? arrow != null : lives < 3 && mode != Progress.Mode.ZEN;
    if (!useful) {
        Toast.makeText(this, power == Progress.Power.AUTO ? "No arrow has a clear exit"
                : mode == Progress.Mode.ZEN ? "Zen mode has unlimited lives" : "Lives are already full",
                Toast.LENGTH_SHORT).show();
        return;
    }
    if (!progress.useOrBuyPower(power)) {
        Toast.makeText(this, "Need " + power.cost + " coins", Toast.LENGTH_SHORT).show();
        return;
    }
    if (arrow != null) {
        hints++;
        select(arrow);
    } else {
        lives++;
    }
    update();
    saveDailyRun();
 }

 private void saveDailyRun() {
    if (!playing || mode != Progress.Mode.DAILY || progress.dailyDone(challengeDay) || result != null) return;
    boolean pendingImpact = board.blocker != null && !board.impactReached;
    int savedLives = lives - (pendingImpact && !shield ? 1 : 0);
    if (savedLives <= 0) {
        prefs.edit().remove("dailyRun").apply();
        return;
    }
    StringBuilder data = new StringBuilder().append(challengeDay).append(',').append(savedLives)
            .append(',').append(mistakes + (pendingImpact ? 1 : 0))
            .append(',').append(hints).append(',').append(moves)
            .append(',').append(elapsedMillis()).append(',').append(shield && !pendingImpact ? 1 : 0);
    for (int index : undoHistory) data.append(',').append(index);
    if (board.blocker == null && board.moving != null) data.append(',').append(puzzle.arrows.indexOf(board.moving));
    prefs.edit().putString("dailyRun", data.toString()).apply();
    logStep("daily_run_saved", "day=" + challengeDay + " lives=" + savedLives
            + " mistakes=" + (mistakes + (pendingImpact ? 1 : 0)) + " hints=" + hints
            + " moves=" + moves + " removed=" + undoHistory.size()
            + " pendingEscape=" + (board.blocker == null && board.moving != null));
 }

 private void restoreDailyRun() {
    logStep("daily_run_restore_start", "day=" + challengeDay);
    if (progress.dailyDone(challengeDay)) {
        logStep("daily_run_restore_skipped", "reason=already_completed");
        return;
    }
    String[] data = prefs.getString("dailyRun", "").split(",");
    if (data.length < 7) return;
    try {
        if (Integer.parseInt(data[0]) != challengeDay) return;
        int savedLives = Integer.parseInt(data[1]);
        int savedMistakes = Integer.parseInt(data[2]);
        int savedHints = Integer.parseInt(data[3]);
        int savedMoves = Integer.parseInt(data[4]);
        long savedTime = Long.parseLong(data[5]);
        boolean savedShield = Integer.parseInt(data[6]) == 1;
        Set<Integer> removed = new LinkedHashSet<>();
        for (int i = 7; i < data.length; i++) {
            int index = Integer.parseInt(data[i]);
            if (index < 0 || index >= puzzle.arrows.size() || !removed.add(index)) return;
        }
        if (savedLives < 1 || savedLives > 3 || savedTime < 0 || savedMistakes < 0 || savedHints < 0 || savedMoves < 0) return;
        lives = savedLives;
        mistakes = savedMistakes;
        hints = savedHints;
        moves = savedMoves;
        elapsed = savedTime;
        clockBase = SystemClock.elapsedRealtime();
        shield = savedShield;
        for (int index : removed) {
            puzzle.arrows.get(index).gone = true;
            undoHistory.add(index);
        }
        board.invalidate();
        update();
        logStep("daily_run_restored", "day=" + challengeDay + " lives=" + lives
                + " mistakes=" + mistakes + " hints=" + hints + " moves=" + moves
                + " removed=" + removed.size() + " remaining=" + puzzle.remaining());
        if (puzzle.remaining() == 0) showWin();
    } catch (NumberFormatException error) {
        android.util.Log.e(LOG_TAG, "step=daily_run_restore_failed day=" + challengeDay
                + " reason=invalid_number", error);
        prefs.edit().remove("dailyRun").apply();
    }
 }
 // Legacy back dispatch for Android 12L and earlier.
 @android.annotation.SuppressLint("GestureBackNavigation")
 @Override public void onBackPressed() {
    finish();
 }

 @Override protected void onResume() {
    super.onResume();
    android.util.Log.i(LOG_TAG, "step=activity_resume playing=" + playing + " level=" + level);
    inForeground = true;
    effects.setForeground(true);
    music.setForeground(true);
    if (playing && board != null) board.setAnimationActive(true);
    home.active(home.isShowing());
    startClock();
 }

 @Override
 protected void onPause() {
    android.util.Log.i(LOG_TAG, "step=activity_pause playing=" + playing + " level=" + level
            + " moves=" + moves + " remaining=" + (puzzle == null ? -1 : puzzle.remaining()));
    inForeground = false;
    if (playing) resetEscapeCombo();
    home.active(false);
    music.setForeground(false);
    effects.setForeground(false);
    if (playing && board != null) board.setAnimationActive(false);
    stopClock();
    saveDailyRun();
    super.onPause();
 }

 @Override
 protected void onDestroy() {
    prefs.unregisterOnSharedPreferenceChangeListener(restoredProgress);
    android.util.Log.i(LOG_TAG, "step=activity_destroy playing=" + playing + " level=" + level);
    gameHandler.removeCallbacksAndMessages(null);
    home.dismiss();
    if (levelClearedDialog != null) levelClearedDialog.dismiss();
    if (recoveryDialog != null) {
        RecoveryDialog dialog = recoveryDialog;
        recoveryDialog = null;
        dialog.dismiss();
    }
    music.release();
    effects.release();
    super.onDestroy();
 }
 private final class HeartsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart = new Path();
    private final float scale = dp(18) / 20f;
    private int filledColor;
    private int outlineColor;
    private Shader gloss;
    private int displayedLives = -1;
    private boolean unlimited;

    HeartsView() {
        super(MainActivity.this);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(18f);
        heart.moveTo(10f, 18f);
        heart.cubicTo(7f, 15.5f, 1.2f, 11.1f, 1.2f, 6.9f);
        heart.cubicTo(1.2f, 2.1f, 7.1f, .4f, 10f, 4.7f);
        heart.cubicTo(12.9f, .4f, 18.8f, 2.1f, 18.8f, 6.9f);
        heart.cubicTo(18.8f, 11.1f, 13f, 15.5f, 10f, 18f);
        heart.close();
    }

    void applyPalette(GameStyle style) {
        boolean neon = neonGameplay();
        boolean portrait = portraitHud != null;
        filledColor = portrait ? 0xffff625d
                : neon ? NeonGameChrome.PINK : ArrowColorProvider.ensureContrast(style.error, style.surface);
        outlineColor = portrait ? 0xff8193bd : style.muted();
        gloss = (portrait || neon) && !reducedEffects && !highContrast
                ? new LinearGradient(0, 4, 0, 18, portrait ? 0xffff8f78 : 0xffff8ed5,
                        portrait ? 0xffff484f : 0xffec128c, Shader.TileMode.CLAMP)
                : null;
        invalidate();
    }

    void updateLives(int count, boolean unlimited) {
        if (displayedLives == count && this.unlimited == unlimited) return;
        if (!reducedMotion && displayedLives >= 0) {
            animate().cancel();
            setScaleX(.85f);
            setScaleY(.85f);
            animate().scaleX(1f).scaleY(1f).setDuration(180).start();
        }
        displayedLives = count;
        this.unlimited = unlimited;
        setContentDescription(unlimited ? "Unlimited lives" : count + (count == 1 ? " life left" : " lives left"));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(scale, scale);
        if (unlimited) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(filledColor);
            canvas.drawText("∞", 0f, -(paint.ascent() + paint.descent()) / 2f, paint);
        } else {
            canvas.translate(-33f, -10f);
            paint.setStrokeWidth(1.6f);
            for (int index = 0; index < 3; index++) {
                boolean filled = index < displayedLives;
                paint.setColor(filled ? filledColor : outlineColor);
                paint.setStyle(filled ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
                paint.setShader(filled ? gloss : null);
                canvas.drawPath(heart, paint);
                paint.setShader(null);
                canvas.translate(23f, 0f);
            }
        }
        canvas.restore();
    }
 }

 class Board extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Rect cellBounds = findPuzzleBounds();
    private final Path[] arrowPaths = new Path[puzzle.arrows.size()];
    private final Path[] arrowBodies = new Path[arrowPaths.length];
    private final Path escapePath = new Path();
    private final Path movingOutline = new Path();
    private final LinearGradient[] gradients = new LinearGradient[GameStyle.PALETTE_SIZE];
    private final int[] arrowPalette = new int[GameStyle.PALETTE_SIZE];
    private final GlossyArrow glossyArrow = new GlossyArrow();
    private final GlossyArrow.Colors[] glossyPalette = new GlossyArrow.Colors[GameStyle.PALETTE_SIZE];
    private boolean glossyNeon;
    private final int[] particlePalette = new int[4];
    private final BoardTexture boardTexture = new BoardTexture();
    private final RectF boardArea = new RectF();
    private int impactColor, dotColor, arrowHighlight;
    private boolean neonGloss;
    private GameStyle.Texture texture = GameStyle.Texture.NONE;
    private float[][] boardDots;
    private float[] borderDots;
    private final IdentityHashMap<Puzzle.Arrow, Integer> mixedColors = assignMixedColors();
    private final OverScroller panScroller = new OverScroller(MainActivity.this);
    private VelocityTracker velocity;
    private Puzzle.Arrow queuedArrow;
    private boolean touching;
    private final Paint dotsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint comboPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface comboTypeface = Typeface.create("sans-serif-black", Typeface.BOLD);
    private final Path visibleBody = new Path();
    private final float[] particlePhase = new float[24];
    private final float[] particleSpread = new float[24];
    private final float[] particleRadius = new float[24];
    private final float[] particleTangent = new float[2];
    private String comboText;
    private long comboUntil;
    private android.animation.ValueAnimator comboAnimator;
    private final PathMeasure route = new PathMeasure();
    float step, ox, oy;
    Puzzle.Arrow hint;
    private float hintPulse;
    private android.animation.ValueAnimator hintAnimator;
    private Puzzle.Arrow moving;
    private float progress;
    private float escapeHeadX, escapeHeadY, escapeLength;
    private Puzzle.Block blocker;
    private boolean impactReached;
    private float impactPulse;
    private android.animation.ValueAnimator escapeAnimator;

    private static final float MIN_ZOOM = .35f;
    private final float maxZoom = Math.max(6f, puzzle.n / 8f);
    private static final float MIN_VISIBLE_FRACTION = .22f;
    private final Matrix viewport = new Matrix();
    private final Matrix inverseViewport = new Matrix();
    private final float[] touchPoint = new float[2];
    private final float[][] hitSegments = new float[arrowPaths.length][];
    private final RectF[] hitBounds = new RectF[arrowPaths.length];
    private final RectF visibleBoard = new RectF();
    private final PathMeasure hitMeasure = new PathMeasure();
    private final float[] samplePoint = new float[2];
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector doubleTapDetector;
    private final float touchSlop, touchTolerance, minTouchTolerance, maxTouchTolerance, minPinchSpan;
    private float zoom = 1f, panX, panY;
    private float restoredPanX, restoredPanY;
    private float lastX, lastY, lastSpan, scaleFactor;
    private boolean dragging, tapCandidate, zoomTapGesture;
    private Puzzle.Arrow pressedArrow;
    private android.animation.ValueAnimator zoomAnimator;

    Board(Context context) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        touchTolerance = dp(15);
        minTouchTolerance = dp(12);
        maxTouchTolerance = dp(18);
        minPinchSpan = dp(24);
        dotsPaint.setStrokeCap(Paint.Cap.ROUND);
        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float factor = detector.getScaleFactor();
                        if (Float.isFinite(factor) && factor > 0f) scaleFactor = factor;
                        return true;
                    }
                });
        scaleDetector.setQuickScaleEnabled(false);
        scaleDetector.setStylusScaleEnabled(false);

        doubleTapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) { return true; }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                logStep("gesture_double_tap", "zoom=" + zoom + " point=(" + event.getX() + "," + event.getY() + ")");
                cancelTap();
                return true;
            }

            @Override
            public boolean onDoubleTapEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    animateZoom(event.getX(), event.getY(), zoom < 1.5f ? 2f : 1f);
                }
                return true;
            }
        });
        doubleTapDetector.setIsLongpressEnabled(false);
    }

    private Rect findPuzzleBounds() {
        Rect bounds = new Rect(puzzle.n, puzzle.n, -1, -1);
        for (Puzzle.Arrow arrow : puzzle.arrows) {
            for (Puzzle.Cell cell : arrow.cells) {
                bounds.left = Math.min(bounds.left, cell.column);
                bounds.top = Math.min(bounds.top, cell.row);
                bounds.right = Math.max(bounds.right, cell.column);
                bounds.bottom = Math.max(bounds.bottom, cell.row);
            }
        }
        if (bounds.right < 0) return new Rect(0, 0, puzzle.columns, puzzle.rows);
        bounds.right++;
        bounds.bottom++;
        return bounds;
    }

    private static final float BOARD_MARGIN_CELLS = 2.5f;

    void setAnimationActive(boolean active) {
        if (!active) {
            panScroller.forceFinished(true);
            stopZoom();
            cancelTap();
            recycleVelocity();
        }
        if (escapeAnimator == null) return;
        if (active && escapeAnimator.isPaused()) escapeAnimator.resume();
        else if (!active && escapeAnimator.isStarted()) escapeAnimator.pause();
    }

    void fitViewport() {
        logStep("board_fit_to_screen", "zoomBefore=" + zoom + " pan=(" + panX + "," + panY + ")");
        cancelTap();
        stopZoom();
        panScroller.forceFinished(true);
        if (reducedMotion) {
            resetViewport();
            return;
        }
        float startZoom = zoom, startX = panX, startY = panY;
        zoomAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        zoomAnimator.setDuration(260);
        zoomAnimator.addUpdateListener(frame -> {
            float fraction = (float) frame.getAnimatedValue();
            zoom = startZoom + (1f - startZoom) * fraction;
            panX = startX * (1f - fraction);
            panY = startY * (1f - fraction);
            syncViewport();
            postInvalidateOnAnimation();
        });
        zoomAnimator.start();
    }

    private void fling(int pointerId) {
        if (velocity == null || reducedMotion) return;
        velocity.computeCurrentVelocity(1000, dp(2200));
        int vx = Math.round(velocity.getXVelocity(pointerId) * .45f);
        int vy = Math.round(velocity.getYVelocity(pointerId) * .45f);
        if (Math.abs(vx) + Math.abs(vy) < dp(105)) return;
        float scaledStep = step * zoom;
        float limitX = panLimit(getWidth(), (cellBounds.width() + BOARD_MARGIN_CELLS) * scaledStep);
        float limitY = panLimit(getHeight(), (cellBounds.height() + BOARD_MARGIN_CELLS) * scaledStep);
        float centerX = centeredPan(getWidth()), centerY = centeredPan(getHeight());
        panScroller.fling(Math.round(panX), Math.round(panY), vx, vy,
                (int) Math.ceil(centerX - limitX), (int) Math.floor(centerX + limitX),
                (int) Math.ceil(centerY - limitY), (int) Math.floor(centerY + limitY));
        logStep("board_fling_started", "velocity=(" + vx + "," + vy + ") zoom=" + zoom);
        postInvalidateOnAnimation();
    }

    @Override public void computeScroll() {
        if (!panScroller.computeScrollOffset()) return;
        panX = panScroller.getCurrX();
        panY = panScroller.getCurrY();
        syncViewport();
        postInvalidateOnAnimation();
    }

    private void recycleVelocity() {
        if (velocity != null) velocity.recycle();
        velocity = null;
    }

    void resetViewport() {
        cancelTap();
        stopZoom();
        panScroller.forceFinished(true);
        zoom = 1f;
        panX = panY = 0f;
        syncViewport();
        invalidate();
    }

    private void syncViewport() {
        float scaledStep = step * zoom;
        panX = clampAxis(panX, getWidth(), (cellBounds.width() + BOARD_MARGIN_CELLS) * scaledStep);
        panY = clampAxis(panY, getHeight(), (cellBounds.height() + BOARD_MARGIN_CELLS) * scaledStep);
        viewport.setScale(zoom, zoom);
        viewport.postTranslate(panX, panY);
        viewport.invert(inverseViewport);
        visibleBoard.set(0f, 0f, getWidth(), getHeight());
        inverseViewport.mapRect(visibleBoard);
        visibleBoard.inset(-step * .35f, -step * .35f);
    }

    private float clampAxis(float pan, int viewportSize, float boardSize) {
        float centered = centeredPan(viewportSize);
        float limit = panLimit(viewportSize, boardSize);
        return Math.max(centered - limit, Math.min(centered + limit, pan));
    }

    private float panLimit(int viewportSize, float boardSize) {
        return (viewportSize + boardSize) / 2f
                - MIN_VISIBLE_FRACTION * Math.min(viewportSize, boardSize);
    }

    private void transformViewport(float oldX, float oldY, float newX, float newY, float newZoom) {
        float ratio = newZoom / zoom;
        float oldPanX = panX;
        float oldPanY = panY;
        panX = newX - (oldX - panX) * ratio;
        panY = newY - (oldY - panY) * ratio;
        zoom = newZoom;
        syncViewport();
        if (ratio != 1f || panX != oldPanX || panY != oldPanY) postInvalidateOnAnimation();
    }

    private void animateZoom(float x, float y, float target) {
        stopZoom();
        if (reducedMotion) {
            transformViewport(x, y, x, y, target);
            return;
        }
        zoomAnimator = android.animation.ValueAnimator.ofFloat(zoom, target);
        zoomAnimator.setDuration(200);
        zoomAnimator.addUpdateListener(animator ->
                transformViewport(x, y, x, y, (float) animator.getAnimatedValue()));
        zoomAnimator.start();
    }

    private void stopZoom() {
        if (zoomAnimator != null) {
            zoomAnimator.cancel();
            zoomAnimator = null;
        }
    }

    void saveViewport(Bundle state) {
        state.putFloat("zoom", zoom);
        float size = Math.min(getWidth(), getHeight());
        if (size > 0f) {
            state.putFloat("panX", (panX - centeredPan(getWidth())) / size);
            state.putFloat("panY", (panY - centeredPan(getHeight())) / size);
        }
    }

    void restoreViewport(Bundle state) {
        zoom = Math.max(MIN_ZOOM, Math.min(maxZoom, state.getFloat("zoom", 1f)));
        restoredPanX = state.getFloat("panX");
        restoredPanY = state.getFloat("panY");
    }

    private float centeredPan(int viewportSize) {
        return viewportSize * (1f - zoom) / 2f;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        step = Math.min(width / (cellBounds.width() + BOARD_MARGIN_CELLS),
                height / (cellBounds.height() + BOARD_MARGIN_CELLS));
        ox = width / 2f - (cellBounds.exactCenterX() - .5f) * step;
        oy = height / 2f - (cellBounds.exactCenterY() - .5f) * step;
        rebuildArrowPaths();
        refreshShaders();
        cacheDotGrid();
        panScroller.forceFinished(true);
        float newSize = Math.min(width, height);
        int oldSize = Math.min(oldWidth, oldHeight);
        if (oldSize > 0) {
            restoredPanX = (panX - centeredPan(oldWidth)) / oldSize;
            restoredPanY = (panY - centeredPan(oldHeight)) / oldSize;
        }
        panX = centeredPan(width) + restoredPanX * newSize;
        panY = centeredPan(height) + restoredPanY * newSize;
        stopZoom();
        cancelTap();
        syncViewport();
    }

    // Convert logical cells to the board's drawing coordinate space.
    float x(Puzzle.Cell cell) { return ox + cell.column * step; }
    float y(Puzzle.Cell cell) { return oy + cell.row * step; }

    void animateCollision(Puzzle.Arrow arrow, Puzzle.Block block, Runnable impact, Runnable end) {
        moving = arrow;
        blocker = block;
        impactReached = false;
        impactPulse = 0f;
        progress = 0f;
        prepareEscapePath();
        logStep("collision_animation_start", arrowLog(arrow) + " blocker="
                + (puzzle.arrows.indexOf(block.arrow) + 1) + " travelPx=" + contactTravel()
                + " durationMs=" + (reducedMotion ? 190 : 440));
        escapeAnimator = android.animation.ValueAnimator.ofFloat(0f, 440f);
        escapeAnimator.setDuration(reducedMotion ? 190 : 440);
        escapeAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
        escapeAnimator.addUpdateListener(animator -> {
            float elapsed = (float) animator.getAnimatedValue();
            if (elapsed < 160f) {
                progress = ease(elapsed / 160f);
            } else if (!impactReached) {
                progress = 1f;
                impactPulse = 1f;
                reachImpact(impact);
            } else {
                if (elapsed < 260f) {
                    float shake = (elapsed - 160f) / 100f;
                    // Recoil back from contact so the shake never pushes into the blocker.
                    float amplitude = reducedMotion ? 0f : Math.min(.07f, .16f * step / Math.max(1f, contactTravel()));
                    progress = 1f - amplitude * (1f - shake)
                            * (float) Math.abs(Math.sin(shake * Math.PI * 3));
                    impactPulse = 1f - shake;
                } else {
                    progress = 1f - ease((elapsed - 260f) / 180f);
                    impactPulse = 0f;
                }
            }
            invalidate();
        });
        escapeAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animator) {
                reachImpact(impact);
                escapeAnimator = null;
                blocker = null;
                moving = null;
                impactPulse = 0f;
                invalidate();
                end.run();
            }
        });
        escapeAnimator.start();
    }

    private void reachImpact(Runnable impact) {
        if (impactReached) return;
        impactReached = true;
        logStep("collision_animation_impact", moving == null ? "arrow=none" : arrowLog(moving));
        impact.run();
    }

    private float ease(float fraction) {
        return fraction * fraction * (3f - 2f * fraction);
    }

    private float contactTravel() {
        float distance = (x(blocker.cell) - escapeHeadX) * moving.dx
                + (y(blocker.cell) - escapeHeadY) * moving.dy;
        float protrusion = 0f;
        Puzzle.Arrow other = blocker.arrow;
        if (blocker.cell.equals(other.cells.get(0))) {
            int alignment = other.dx * moving.dx + other.dy * moving.dy;
            // The nearest point can be the other tip, a wing, or a singleton tail.
            if (alignment == -1) protrusion = .29f;
            else if (alignment == 0) protrusion = .20f;
            else if (other.cells.size() == 1) protrusion = .35f;
        }
        float contactPadding = .18f;
        return Math.max(0f, distance - step * (.29f + protrusion + contactPadding));
    }

    void animateArrow(Puzzle.Arrow arrow, Runnable end) {
        moving = arrow;
        progress = 0f;
        prepareEscapePath();
        boolean showParticles = !reducedEffects && !reducedMotion && !highContrast;
        if (showParticles) seedEscapeParticles(arrow);
        escapeAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        int extension = puzzle.wovenPaths ? Math.min(220, Math.max(0, arrow.cells.size() - 7) * 18) : 0;
        long duration = reducedMotion ? 180 : 450 + extension;
        logStep("escape_animation_start", arrowLog(arrow) + " routeLengthPx=" + escapeLength
                + " durationMs=" + duration + " particlesEnabled=" + showParticles);
        escapeAnimator.setDuration(duration);
        float durationScale = Build.VERSION.SDK_INT >= 33
                ? android.animation.ValueAnimator.getDurationScale() : 1f;
        float soundRate = GameSounds.escapeRate(duration * durationScale);
        // Start at full speed and ease off while the tail leaves the board.
        escapeAnimator.setInterpolator(reducedMotion ? new android.view.animation.LinearInterpolator()
                : fraction -> fraction * (1f + .45f * (1f - fraction)));
        escapeAnimator.addUpdateListener(animator -> {
            progress = (float) animator.getAnimatedValue();
            invalidate();
        });
        escapeAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(android.animation.Animator animator) {
                effects.escape(soundRate);
                postInvalidateOnAnimation();
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animator) {
                logStep("escape_animation_end", arrowLog(arrow) + " progress=" + progress);
                escapeAnimator = null;
                moving = null;
                end.run();
            }
        });
        escapeAnimator.start();
    }

    void showHint(Puzzle.Arrow arrow) {
        if (hintAnimator != null) hintAnimator.cancel();
        hint = arrow;
        hintPulse = 0f;
        invalidate();
        if (reducedMotion || reducedEffects) return;
        hintAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f, 0f, 1f, 0f);
        hintAnimator.setDuration(850L);
        hintAnimator.addUpdateListener(animation -> {
            hintPulse = (float) animation.getAnimatedValue();
            postInvalidateOnAnimation();
        });
        hintAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (hintAnimator != null) hintAnimator.cancel();
        hintAnimator = null;
        hintPulse = 0f;
        effects.stopEscape();
        stopZoom();
        panScroller.forceFinished(true);
        recycleVelocity();
        cancelTap();
        if (escapeAnimator != null) {
            escapeAnimator.removeAllListeners();
            escapeAnimator.cancel();
            escapeAnimator = null;
            moving = null;
            blocker = null;
        }
        super.onDetachedFromWindow();
    }

    private void cacheDotGrid() {
        dotsPaint.setStrokeWidth(step * GameStyle.DOT_DIAMETER);
        boardArea.set(ox + (cellBounds.left - .6f) * step, oy + (cellBounds.top - .6f) * step,
                ox + (cellBounds.right - .4f) * step, oy + (cellBounds.bottom - .4f) * step);
        boardTexture.configure(boardArea);
        borderDots = new float[(cellBounds.width() + cellBounds.height()) * 4];
        int edgeIndex = 0;
        float top = oy + (cellBounds.top - .66f) * step;
        float bottom = oy + (cellBounds.bottom - .34f) * step;
        for (int column = cellBounds.left; column < cellBounds.right; column++) {
            float x = ox + column * step;
            borderDots[edgeIndex++] = x;
            borderDots[edgeIndex++] = top;
            borderDots[edgeIndex++] = x;
            borderDots[edgeIndex++] = bottom;
        }
        float left = ox + (cellBounds.left - .66f) * step;
        float right = ox + (cellBounds.right - .34f) * step;
        for (int row = cellBounds.top; row < cellBounds.bottom; row++) {
            float y = oy + row * step;
            borderDots[edgeIndex++] = left;
            borderDots[edgeIndex++] = y;
            borderDots[edgeIndex++] = right;
            borderDots[edgeIndex++] = y;
        }
        boardDots = new float[cellBounds.height()][];
        float[] points = new float[cellBounds.width() * 2];
        for (int row = cellBounds.top; row < cellBounds.bottom; row++) {
            int index = 0;
            for (int column = cellBounds.left; column < cellBounds.right; column++) {
                if (!puzzle.activeAt(row, column)) continue;
                points[index++] = ox + column * step;
                points[index++] = oy + row * step;
            }
            boardDots[row - cellBounds.top] = Arrays.copyOf(points, index);
        }
    }

    private void drawDotGrid(Canvas canvas) {
        if (boardDots == null) return;
        canvas.save();
        canvas.clipRect(boardArea);
        if (texture != GameStyle.Texture.NONE) boardTexture.draw(canvas, texture, step);
        dotsPaint.setColor(dotColor);
        int firstRow = Math.max(0, (int) Math.floor((visibleBoard.top - oy) / step) - cellBounds.top);
        int lastRow = Math.min(boardDots.length - 1,
                (int) Math.ceil((visibleBoard.bottom - oy) / step) - cellBounds.top);
        for (int row = firstRow; row <= lastRow; row++) {
            if (boardDots[row].length > 0) canvas.drawPoints(boardDots[row], dotsPaint);
        }
        canvas.restore();
        if (neonGloss) canvas.drawPoints(borderDots, dotsPaint);
    }

    private IdentityHashMap<Puzzle.Arrow, Integer> assignMixedColors() {
        IdentityHashMap<Puzzle.Arrow, Integer> assignments = new IdentityHashMap<>();
        int[] usage = new int[GameStyle.PALETTE_SIZE];
        int[] neighbors = new int[GameStyle.PALETTE_SIZE];
        for (Puzzle.Arrow arrow : puzzle.arrows) {
            Arrays.fill(neighbors, 0);
            for (Puzzle.Cell cell : arrow.cells) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        Integer assigned = assignments.get(puzzle.arrowAt(cell.row + dy, cell.column + dx));
                        if (assigned != null) neighbors[assigned]++;
                    }
                }
            }
            int color = arrow.color % GameStyle.PALETTE_SIZE;
            for (int i = 0; i < usage.length; i++) {
                if (neighbors[i] < neighbors[color]
                        || neighbors[i] == neighbors[color] && usage[i] < usage[color]) color = i;
            }
            assignments.put(arrow, color);
            usage[color]++;
        }
        return assignments;
    }

    private int arrowPaletteIndex(Puzzle.Arrow arrow) {
        Integer index = mixedColors.get(arrow);
        return index == null ? arrow.color % GameStyle.PALETTE_SIZE : index;
    }

    private int arrowColor(Puzzle.Arrow arrow) {
        return arrowPalette[arrowPaletteIndex(arrow)];
    }

    private void rebuildArrowPaths() {
        for (int i = 0; i < arrowPaths.length; i++) {
            Puzzle.Arrow arrow = puzzle.arrows.get(i);
            Puzzle.Cell head = arrow.cells.get(0);
            float hx = x(head);
            float hy = y(head);
            Path path = arrowPaths[i];
            if (path == null) path = arrowPaths[i] = new Path();
            Path body = arrowBodies[i];
            if (body == null) body = arrowBodies[i] = new Path();
            traceBody(body, arrow, hx, hy);
            path.set(body);
            addHead(path, arrow, hx, hy);
            cacheHitSegments(i, path);
        }
        if (moving != null) prepareEscapePath();
    }

    private void cacheHitSegments(int index, Path path) {
        RectF bounds = hitBounds[index];
        if (bounds == null) bounds = hitBounds[index] = new RectF();
        path.computeBounds(bounds, true);

        float interval = Math.max(.25f, step * .18f);
        hitMeasure.setPath(path, false);
        int count = 0;
        do {
            count += (int) Math.ceil(hitMeasure.getLength() / interval);
        } while (hitMeasure.nextContour());

        float[] segments = hitSegments[index];
        if (segments == null || segments.length != count * 4) segments = hitSegments[index] = new float[count * 4];
        hitMeasure.setPath(path, false);
        int cursor = 0;
        do {
            float length = hitMeasure.getLength();
            if (length <= 0f) continue;
            int pieces = (int) Math.ceil(length / interval);
            hitMeasure.getPosTan(0f, samplePoint, null);
            for (int i = 1; i <= pieces; i++) {
                segments[cursor++] = samplePoint[0];
                segments[cursor++] = samplePoint[1];
                hitMeasure.getPosTan(length * i / pieces, samplePoint, null);
                segments[cursor++] = samplePoint[0];
                segments[cursor++] = samplePoint[1];
            }
        } while (hitMeasure.nextContour());
    }

    private void traceBody(Path path, Puzzle.Arrow arrow, float hx, float hy) {
        path.rewind();
        int last = arrow.cells.size() - 1;
        if (last == 0) {
            path.moveTo(hx - arrow.dx * step * .35f, hy - arrow.dy * step * .35f);
            path.lineTo(hx, hy);
            return;
        }
        Puzzle.Cell tail = arrow.cells.get(last);
        path.moveTo(x(tail), y(tail));
        float corner = glossyNeon ? GlossyArrow.CORNER_RADIUS : .15f;
        for (int i = last - 1; i > 0; i--) {
            Puzzle.Cell cell = arrow.cells.get(i);
            Puzzle.Cell previous = arrow.cells.get(i + 1);
            Puzzle.Cell next = arrow.cells.get(i - 1);
            float px = x(cell);
            float py = y(cell);
            path.lineTo(px + corner * (x(previous) - px), py + corner * (y(previous) - py));
            path.quadTo(px, py, px + corner * (x(next) - px), py + corner * (y(next) - py));
        }
        path.lineTo(hx, hy);
    }

    void refreshShaders() {
        ThemeManager.Selection selection = themeSelection();
        GameStyle style = selection.style();
        int boardStyle = selection.boardStyle();
        int board = style.boardSurface(boardStyle);
        impactColor = ArrowColorProvider.ensureContrast(style.error, board);
        neonGloss = neonGameplay() && selection.effects() && !highContrast && !ArrowColorProvider.isLight(board);
        boolean wasGlossyNeon = glossyNeon;
        glossyNeon = selection.mode() == ArrowColorMode.GLOSSY_NEON && selection.effects() && !highContrast;
        if (step > 0f && glossyNeon != wasGlossyNeon) rebuildArrowPaths();
        arrowHighlight = ArrowColorProvider.isLight(board) ? 0x99ffffff : 0xbfd3d3d3;
        dotColor = neonGloss ? 0xff6967a7 : style.gridDot(boardStyle);
        texture = selection.effects() && !highContrast && boardStyle == 0 ? style.texture : GameStyle.Texture.NONE;
        for (int i = 0; i < particlePalette.length; i++) {
            particlePalette[i] = ArrowColorProvider.ensureContrast(style.particle(i), board);
        }
        for (int i = 0; i < gradients.length; i++) {
            int color = ArrowColorProvider.resolve(style, selection.mode(), selection.customColor(), board, i, highContrast);
            arrowPalette[i] = color;
            if (glossyNeon) glossyPalette[i] = GlossyArrow.Colors.from(color, board);
            gradients[i] = selection.effects() && selection.gradient() && !highContrast && step > 0f
                    ? new LinearGradient(0, 0, step * 2.3f, step * 1.7f, color,
                        ArrowColorProvider.gradientEnd(color, board), Shader.TileMode.MIRROR) : null;
        }
    }

    private void addHead(Path path, Puzzle.Arrow arrow, float hx, float hy) {
        float length = step * (glossyNeon ? .39f : .29f);
        float wing = step * (glossyNeon ? .29f : .20f);
        float tipX = hx + arrow.dx * length;
        float tipY = hy + arrow.dy * length;
        path.lineTo(tipX, tipY);
        path.moveTo(hx - arrow.dy * wing, hy + arrow.dx * wing);
        path.lineTo(tipX, tipY);
        path.lineTo(hx + arrow.dy * wing, hy - arrow.dx * wing);
    }

    private void prepareEscapePath() {
        Puzzle.Arrow arrow = moving;
        Puzzle.Cell head = arrow.cells.get(0);
        escapeHeadX = x(head);
        escapeHeadY = y(head);
        traceBody(escapePath, arrow, escapeHeadX, escapeHeadY);
        route.setPath(escapePath, false);
        escapeLength = route.getLength();
        int viewportSize = arrow.dx != 0 ? getWidth() : getHeight();
        float boardSize = step * ((arrow.dx != 0 ? cellBounds.width() : cellBounds.height()) + BOARD_MARGIN_CELLS);
        // Extend the route far enough for every allowed viewport, even if the player pans during escape.
        float reach = (viewportSize / 2f + panLimit(viewportSize, boardSize * MIN_ZOOM)) / MIN_ZOOM;
        float headPosition = arrow.dx != 0 ? escapeHeadX : escapeHeadY;
        int direction = arrow.dx != 0 ? arrow.dx : arrow.dy;
        float travel = reach + (viewportSize / 2f - headPosition) * direction + escapeLength + step * .5f;
        escapePath.lineTo(escapeHeadX + arrow.dx * travel, escapeHeadY + arrow.dy * travel);
        route.setPath(escapePath, false);
    }

    private float escapeTravelForViewport() {
        boolean horizontal = moving.dx != 0;
        int direction = horizontal ? moving.dx : moving.dy;
        int viewportSize = horizontal ? getWidth() : getHeight();
        float pan = horizontal ? panX : panY;
        float head = horizontal ? escapeHeadX : escapeHeadY;
        float edge = ((direction > 0 ? viewportSize : 0) - pan) / zoom;
        return Math.max(0f, (edge - head) * direction) + escapeLength + step * .5f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (step <= 0f) return;
        canvas.save();
        canvas.concat(viewport);
        drawDotGrid(canvas);
        for (int i = 0; i < arrowPaths.length; i++) {
            Puzzle.Arrow arrow = puzzle.arrows.get(i);
            RectF bounds = hitBounds[i];
            if (arrow.gone || arrow == moving || bounds.right < visibleBoard.left
                    || bounds.left > visibleBoard.right || bounds.bottom < visibleBoard.top
                    || bounds.top > visibleBoard.bottom) continue;
            Puzzle.Cell head = arrow.cells.get(0);
            drawArrow(canvas, arrowPaths[i], arrowBodies[i], arrow, x(head), y(head));
        }
        if (moving != null) {
            float travel = blocker == null ? escapeTravelForViewport() : contactTravel();
            float offset = progress * travel;
            if (blocker == null && !reducedEffects && !reducedMotion && !highContrast && offset > 0f) {
                drawEscapeParticles(canvas, offset, travel);
            }
            visibleBody.rewind();
            if (route.getSegment(offset, offset + escapeLength, visibleBody, true)) {
                movingOutline.set(visibleBody);
                float headX = escapeHeadX + moving.dx * offset;
                float headY = escapeHeadY + moving.dy * offset;
                addHead(movingOutline, moving, headX, headY);
                drawArrow(canvas, movingOutline, visibleBody, moving, headX, headY);
            }
        }
        canvas.restore();
        drawComboPopup(canvas);
    }

    private void seedEscapeParticles(Puzzle.Arrow arrow) {
        Random random = new Random(SystemClock.elapsedRealtime() ^ arrow.cells.size() * 0x9e3779b9L);
        for (int i = 0; i < particleRadius.length; i++) {
            particlePhase[i] = (i + random.nextFloat()) / particleRadius.length;
            particleSpread[i] = (random.nextFloat() - .5f) * .42f;
            particleRadius[i] = .09f + random.nextFloat() * .09f;
        }
    }

    private void drawEscapeParticles(Canvas canvas, float offset, float travel) {
        for (int i = 0; i < particleRadius.length; i++) {
            // Leave each dot at the point where the tail passed.
            float distance = particlePhase[i] * travel;
            float age = (offset - distance - step * .12f) / (travel * .62f);
            if (age < 0f || age >= 1f || !route.getPosTan(distance, samplePoint, particleTangent)) continue;
            float spread = particleSpread[i] * step * (.5f + age);
            float x = samplePoint[0] - particleTangent[1] * spread;
            float y = samplePoint[1] + particleTangent[0] * spread;
            float fade = (1f - age) * Math.min(1f, (1f - progress) * 8f);
            float radius = Math.max(dp(2) / zoom, step * particleRadius[i]);
            int tint = particlePalette[i % particlePalette.length] & 0x00ffffff;
            particlePaint.setColor(tint | ((int) (245f * fade) << 24));
            canvas.drawCircle(x, y, radius, particlePaint);
        }
    }

    void clearComboPopup() {
        if (comboAnimator != null) comboAnimator.cancel();
    }

    void showComboPopup(String text) {
        clearComboPopup();
        comboText = text;
        comboUntil = SystemClock.elapsedRealtime() + 850L;
        logStep("escape_combo_popup", "label=" + text + " streak=" + escapeStreak);
        comboAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        comboAnimator.setDuration(850L);
        comboAnimator.addUpdateListener(animator -> postInvalidateOnAnimation());
        comboAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animator) {
                if (comboAnimator == animator) {
                    comboAnimator = null;
                    comboText = null;
                    invalidate();
                }
            }
        });
        comboAnimator.start();
    }

    private void drawComboPopup(Canvas canvas) {
        if (comboText == null) return;
        float elapsed = 1f - Math.max(0L, comboUntil - SystemClock.elapsedRealtime()) / 850f;
        if (elapsed >= 1f) return;
        float alpha = Math.min(1f, (1f - elapsed) / .9f);
        float rise = (reducedMotion ? 0f : dp(32)) * elapsed;
        comboPaint.setTextAlign(Paint.Align.CENTER);
        comboPaint.setTypeface(comboTypeface);
        comboPaint.setTextSize(dp(20));
        comboPaint.setColor((style().accent & 0x00ffffff) | ((int) (235 * alpha) << 24));
        comboPaint.setShadowLayer(dp(7), 0f, dp(2),
                (style().accent & 0x00ffffff) | ((int) (144 * alpha) << 24));
        float baseline = Math.max(getHeight() * .19f, dp(12) - comboPaint.ascent() + dp(32));
        canvas.drawText(comboText, getWidth() * .5f, baseline - rise, comboPaint);
        comboPaint.clearShadowLayer();
    }

    private void drawArrow(Canvas canvas, Path path, Path body, Puzzle.Arrow arrow, float hx, float hy) {
        int color = arrowColor(arrow);
        boolean impacted = blocker != null && impactReached && (arrow == moving || arrow == blocker.arrow);
        if (glossyNeon) {
            float width = step * (arrow == hint ? .40f + .04f * hintPulse
                    : arrow == pressedArrow ? .39f : GlossyArrow.BODY_WIDTH);
            int alpha = arrow == moving ? 225 : (int) (180 * impactPulse);
            int impact = impacted ? (impactColor & 0xffffff) | (alpha << 24) : 0;
            glossyArrow.draw(canvas, body, hx, hy, arrow.dx, arrow.dy, step, width,
                    glossyPalette[arrowPaletteIndex(arrow)], impact);
            return;
        }
        float baseWidth = neonGloss ? .27f : .23f;
        float width = step * (arrow == hint ? .34f + .04f * hintPulse : arrow == pressedArrow ? .30f : baseWidth);
        paint.setStrokeWidth(width);
        if (neonGloss) {
            paint.setColor(ArrowColorProvider.blend(color, 0xff110b29, .27f));
            canvas.drawPath(path, paint);
            paint.setStrokeWidth(width * .79f);
        }
        paint.setColor(color);
        paint.setShader(gradients[arrowPaletteIndex(arrow)]);
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setStrokeWidth(width);
        if (impacted) {
            int alpha = arrow == moving ? 225 : (int) (180 * impactPulse);
            paint.setColor((impactColor & 0xffffff) | (alpha << 24));
            canvas.drawPath(path, paint);
        }
        if (!highContrast) {
            paint.setColor(arrowHighlight);
            paint.setStrokeWidth(width * .08f);
            canvas.drawPath(body, paint);
        }
    }
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleFactor = 1f;
        scaleDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touching = true;
                panScroller.forceFinished(true);
                recycleVelocity();
                velocity = VelocityTracker.obtain();
                velocity.addMovement(event);
                stopZoom();
                lastX = event.getX();
                lastY = event.getY();
                dragging = false;
                queuedArrow = null;
                tapCandidate = !paused;
                setPressedArrow(tapCandidate ? findArrowAt(lastX, lastY) : null);
                zoomTapGesture = doubleTapZoom && tapCandidate && pressedArrow == null;
                if (doubleTapZoom && !zoomTapGesture) {
                    // An arrow touch breaks any double-tap sequence on the empty board.
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    doubleTapDetector.onTouchEvent(cancel);
                    cancel.recycle();
                }
                if (pressedArrow != null) logStep("gesture_tap_candidate", arrowLog(pressedArrow)
                        + " screen=(" + lastX + "," + lastY + ")");
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                logStep("gesture_pinch_start", "pointers=" + event.getPointerCount() + " zoom=" + zoom);
                recycleVelocity();
                stopZoom();
                cancelTap();
                dragging = true;
                updateMidpoint(event, -1, false);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                logStep("gesture_pointer_up", "pointers=" + event.getPointerCount()
                        + " zoom=" + zoom + " pan=(" + panX + "," + panY + ")");
                cancelTap();
                dragging = true;
                updateMidpoint(event, event.getActionIndex(), false);
                if (event.getPointerCount() == 2) velocity = VelocityTracker.obtain();
                break;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() > 1) {
                    updateMidpoint(event, -1, true);
                } else {
                    if (velocity != null) velocity.addMovement(event);
                    dragWithOneFinger(event);
                }
                break;
            case MotionEvent.ACTION_UP:
                touching = false;
                if (dragging) logStep("gesture_pan_end", "zoom=" + zoom + " pan=(" + panX + "," + panY + ")");
                if (velocity != null) velocity.addMovement(event);
                if (dragging) fling(event.getPointerId(0));
                recycleVelocity();
                finishTap(event);
                break;
            case MotionEvent.ACTION_CANCEL:
                logStep("gesture_cancel", "zoom=" + zoom + " pan=(" + panX + "," + panY + ")");
                touching = false;
                recycleVelocity();
                cancelTap();
                dragging = false;
                break;
        }
        if (zoomTapGesture) doubleTapDetector.onTouchEvent(event);
        return true;
    }

    private void dragWithOneFinger(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float dx = x - lastX;
        float dy = y - lastY;
        if (!dragging) {
            if (stayedWithinSlop(event)) return;
            logStep("gesture_pan_start", "from=(" + lastX + "," + lastY + ") zoom=" + zoom);
            stopZoom();
            cancelTap();
            dragging = true;
            // Consume the touch slop on the first drag frame. Subsequent frames track the finger directly.
            float distance = (float) Math.sqrt(dx * dx + dy * dy);
            float excess = distance > touchSlop ? 1f - touchSlop / distance : 0f;
            dx *= excess;
            dy *= excess;
        }
        transformViewport(lastX, lastY, lastX + dx, lastY + dy, zoom);
        lastX = x;
        lastY = y;
    }

    private boolean stayedWithinSlop(MotionEvent event) {
        for (int index = 0; index < event.getHistorySize(); index++) {
            if (outsideSlop(event.getHistoricalX(index), event.getHistoricalY(index))) return false;
        }
        return !outsideSlop(event.getX(), event.getY());
    }

    private boolean outsideSlop(float x, float y) {
        float dx = x - lastX;
        float dy = y - lastY;
        return dx * dx + dy * dy > touchSlop * touchSlop;
    }

    private void updateMidpoint(MotionEvent event, int excluded, boolean move) {
        float x = 0;
        float y = 0;
        int fingers = 0;
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (i == excluded) continue;
            x += event.getX(i);
            y += event.getY(i);
            fingers++;
        }
        if (fingers == 0) return;
        x /= fingers;
        y /= fingers;
        float span = fingers == 2 && excluded == -1
                ? (float) Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1)) : 0f;
        if (move) {
            cancelTap();
            dragging = true;
            // Apply the first two-finger span change immediately. The detector still handles larger pointer sets.
            float factor = fingers == 2 ? (span >= minPinchSpan && lastSpan >= minPinchSpan
                    ? span / lastSpan : 1f) : scaleFactor;
            float nextZoom = Math.max(MIN_ZOOM, Math.min(maxZoom, zoom * factor));
            transformViewport(lastX, lastY, x, y, nextZoom);
        }
        lastX = x;
        lastY = y;
        lastSpan = span;
    }

    private void finishTap(MotionEvent event) {
        Puzzle.Arrow target = null;
        if (tapCandidate && !dragging && !paused && stayedWithinSlop(event)
                && event.getEventTime() - event.getDownTime() <= ViewConfiguration.getLongPressTimeout()
                && pressedArrow != null && pressedArrow == findArrowAt(event.getX(), event.getY())) {
            target = pressedArrow;
        }
        cancelTap();
        dragging = false;
        if (target == null) return;
        logStep("gesture_tap_recognized", arrowLog(target) + " doubleTapZoom=" + doubleTapZoom);
        activate(target);
    }

    private void cancelTap() {
        tapCandidate = false;
        queuedArrow = null;
        setPressedArrow(null);
    }

    private void setPressedArrow(Puzzle.Arrow arrow) {
        if (pressedArrow == arrow) return;
        pressedArrow = arrow;
        invalidate();
    }

    private void activate(Puzzle.Arrow arrow) {
        if (!playing || board != this || paused || arrow.gone || arrow == moving) return;
        if (busy) {
            queuedArrow = arrow;
            logStep("move_queued", arrowLog(arrow) + " currentAnimation="
                    + (moving == null ? "none" : String.valueOf(puzzle.arrows.indexOf(moving) + 1)));
            return;
        }
        performClick();
        select(arrow);
    }

    private void runQueuedTap() {
        Puzzle.Arrow target = queuedArrow;
        queuedArrow = null;
        if (!touching && target != null && !target.gone && puzzle.clear(target)) activate(target);
    }

    private Puzzle.Arrow findArrowAt(float screenX, float screenY) {
        if (step <= 0f) return null;
        touchPoint[0] = screenX;
        touchPoint[1] = screenY;
        inverseViewport.mapPoints(touchPoint);
        float x = touchPoint[0];
        float y = touchPoint[1];
        float screenTolerance = Math.max(minTouchTolerance, Math.min(maxTouchTolerance, touchTolerance * (1.18f - .12f * zoom)));
        float radius = Math.min(step * .57f, Math.max(step * .21f, screenTolerance / zoom));
        float best = radius * radius;
        Puzzle.Arrow nearest = null;
        for (int i = 0; i < hitSegments.length; i++) {
            Puzzle.Arrow arrow = puzzle.arrows.get(i);
            RectF bounds = hitBounds[i];
            if (arrow.gone || arrow == moving || bounds == null
                    || x < bounds.left - radius || x > bounds.right + radius
                    || y < bounds.top - radius || y > bounds.bottom + radius) continue;
            float[] segments = hitSegments[i];
            for (int j = 0; j < segments.length; j += 4) {
                float distance = segmentDistanceSquared(x, y, segments[j], segments[j + 1],
                        segments[j + 2], segments[j + 3]);
                if (distance < best) {
                    best = distance;
                    nearest = arrow;
                }
            }
        }
        return nearest;
    }

    private float segmentDistanceSquared(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float length = dx * dx + dy * dy;
        float fraction = length > 0f ? ((x - ax) * dx + (y - ay) * dy) / length : 0f;
        fraction = Math.max(0f, Math.min(1f, fraction));
        float offsetX = x - (ax + fraction * dx);
        float offsetY = y - (ay + fraction * dy);
        return offsetX * offsetX + offsetY * offsetY;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
 }
}
