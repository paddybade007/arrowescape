package com.paddy.ropeescape;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen celebratory victory popup matching Rope Escape's royal purple,
 * lavender pearl, radiant gold, and emerald palette.
 */
final class LevelCompleteDialog extends Dialog {
    private static final int SCRIM_COLOR = 0xAA191136;

    private final int levelNumber;
    private final int completedMoves;
    private final int elapsedSeconds;
    private final int starsEarned;
    private final String rewardText;
    private final String primaryLabel;
    private final Runnable onNext;
    private final Runnable onHome;

    private final List<Animator> activeAnimators = new ArrayList<>();
    private VictoryCelebrationView celebrationView;
    private View scrimView;
    private FrameLayout cardContainer;
    private FrameLayout trophyMedallion;
    private TextView titleView;
    private TextView subtitleView;
    private final View[] starWrappers = new View[3];
    private final View[] starGlows = new View[3];
    private View statsPanel;
    private View rewardPill;
    private View nextButton;
    private View homeButton;

    private boolean actionTaken;
    private boolean cleanedUp;
    private boolean introStarted;

    LevelCompleteDialog(Context context,
                        int levelNumber,
                        int completedMoves,
                        int elapsedSeconds,
                        int starsEarned,
                        String rewardText,
                        String primaryLabel,
                        Runnable onNext,
                        Runnable onHome) {
        super(context);
        this.levelNumber = levelNumber;
        this.completedMoves = completedMoves;
        this.elapsedSeconds = Math.max(0, elapsedSeconds);
        this.starsEarned = Math.max(1, Math.min(3, starsEarned));
        this.rewardText = rewardText;
        this.primaryLabel = primaryLabel;
        this.onNext = onNext;
        this.onHome = onHome;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCancelable(false);
        setCanceledOnTouchOutside(false);

        Window window = getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        int screenWidth = getContext().getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getContext().getResources().getDisplayMetrics().heightPixels;
        boolean compact = screenWidth < dp(350) || screenHeight < dp(640);
        int cardWidth = Math.min(dp(348), Math.max(dp(260), screenWidth - dp(36)));

        FrameLayout root = new FrameLayout(getContext());
        root.setClipChildren(false);
        root.setClipToPadding(false);

        // Soft indigo scrim fades in smoothly behind the confetti and card.
        scrimView = new View(getContext());
        scrimView.setBackgroundColor(SCRIM_COLOR);
        scrimView.setAlpha(0f);
        root.addView(scrimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Full-screen confetti, sparkles, sunburst rays, and trophy shockwave layer.
        celebrationView = new VictoryCelebrationView(getContext());
        root.addView(celebrationView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Safe-area scrollable host prevents clipping on very small or scaled-font devices.
        ScrollView scroll = new ScrollView(getContext());
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout centerHost = new FrameLayout(getContext());
        centerHost.setClipChildren(false);
        centerHost.setClipToPadding(false);
        centerHost.setPadding(dp(16), dp(24), dp(16), dp(24));
        scroll.addView(centerHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        cardContainer = buildCard(cardWidth, compact);
        cardContainer.setAlpha(0f);
        cardContainer.setScaleX(0.80f);
        cardContainer.setScaleY(0.80f);
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        centerHost.addView(cardContainer, cardParams);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int side = Math.max(dp(16), Math.max(safe.left, safe.right));
            centerHost.setPadding(side, safe.top + dp(20), side, safe.bottom + dp(20));
            return insets;
        });

        setContentView(root);
        // Re-assert match_parent after setContentView so particles cover the full viewport.
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        root.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (!cleanedUp && (r - l != oldR - oldL || b - t != oldB - oldT)) {
                updateCelebrationAnchor(root);
            }
        });
        root.post(() -> {
            if (cleanedUp || !isShowing() || introStarted) return;
            updateCelebrationAnchor(root);
            startIntroAnimation();
        });
    }

    private FrameLayout buildCard(int cardWidth, boolean compact) {
        int medallionSize = compact ? dp(82) : dp(96);
        int topOverlap = medallionSize / 2;

        FrameLayout wrapper = new FrameLayout(getContext());
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);

        // Pearl-lavender elevated card matching Rope Escape's Time's Up visual language.
        FrameLayout surface = new FrameLayout(getContext());
        GradientDrawable fill = verticalGradient("#FFFFFF", "#F4ECFD", 30);
        surface.setBackground(fill);
        surface.setClipToOutline(true);
        surface.setElevation(dp(16));

        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(dp(30));
        outline.setColor(Color.TRANSPARENT);
        outline.setStroke(dp(3), 0xFFE5CFF9);
        surface.setForeground(outline);

        FrameLayout.LayoutParams surfaceParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        surfaceParams.topMargin = topOverlap;
        wrapper.addView(surface, surfaceParams);

        // Soft lavender wave footer shared with the Time's Up popup.
        ImageView waves = new ImageView(getContext());
        waves.setImageResource(R.drawable.bg_timeout_waves);
        waves.setScaleType(ImageView.ScaleType.FIT_XY);
        waves.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.addView(waves, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58), Gravity.BOTTOM));

        LinearLayout content = new LinearLayout(getContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        int sidePad = compact ? dp(18) : dp(24);
        content.setPadding(sidePad, topOverlap + (compact ? dp(12) : dp(16)), sidePad, compact ? dp(20) : dp(26));
        surface.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 1. "Congratulations!" heading
        titleView = new TextView(getContext());
        titleView.setText("Congratulations!");
        titleView.setTextColor(0xFF491A60);
        titleView.setTextSize(compact ? 23 : 27);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setGravity(Gravity.CENTER);
        titleView.setShadowLayer(dp(2), 0, dp(1.5f), 0x265B2578);
        titleView.setIncludeFontPadding(false);
        titleView.setAlpha(0f);
        titleView.setScaleX(0.84f);
        titleView.setScaleY(0.84f);
        content.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. "Level Completed!" subtitle
        subtitleView = new TextView(getContext());
        subtitleView.setText("Level Completed!");
        subtitleView.setTextColor(0xFFAE2261);
        subtitleView.setTextSize(compact ? 14 : 16);
        subtitleView.setTypeface(Typeface.DEFAULT_BOLD);
        subtitleView.setLetterSpacing(0.02f);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setAlpha(0f);
        subtitleView.setTranslationY(dp(10));
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = dp(4);
        content.addView(subtitleView, subParams);

        // 3. Animated golden stars trio in a raised center arch.
        LinearLayout starsRow = buildStarsRow(compact);
        LinearLayout.LayoutParams starsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        starsParams.topMargin = compact ? dp(10) : dp(14);
        content.addView(starsRow, starsParams);

        // 4. Stats summary panel (Level | Time | Moves)
        statsPanel = buildStatsPanel(compact);
        statsPanel.setAlpha(0f);
        statsPanel.setTranslationY(dp(14));
        LinearLayout.LayoutParams statsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsParams.topMargin = compact ? dp(12) : dp(16);
        content.addView(statsPanel, statsParams);

        // 5. Optional earned reward / unlock badge
        if (rewardText != null && !rewardText.isEmpty()) {
            rewardPill = buildRewardPill(rewardText, compact);
            rewardPill.setAlpha(0f);
            rewardPill.setScaleX(0.86f);
            rewardPill.setScaleY(0.86f);
            LinearLayout.LayoutParams rewardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rewardParams.topMargin = compact ? dp(10) : dp(14);
            content.addView(rewardPill, rewardParams);
        }

        // 6. Prominent "Next Level" button
        nextButton = buildPrimaryButton(primaryLabel, compact);
        nextButton.setAlpha(0f);
        nextButton.setTranslationY(dp(14));
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, compact ? dp(48) : dp(54));
        nextParams.topMargin = compact ? dp(14) : dp(18);
        content.addView(nextButton, nextParams);

        // 7. Secondary "Home" button
        homeButton = buildSecondaryButton(compact);
        homeButton.setAlpha(0f);
        homeButton.setTranslationY(dp(12));
        LinearLayout.LayoutParams homeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, compact ? dp(42) : dp(46));
        homeParams.topMargin = dp(8);
        content.addView(homeButton, homeParams);

        // Floating golden-and-purple trophy medallion straddling the card top edge.
        trophyMedallion = new FrameLayout(getContext());
        GradientDrawable medallionBg = verticalGradient("#FFE26A", "#F59E0B", 56);
        medallionBg.setShape(GradientDrawable.OVAL);
        medallionBg.setStroke(dp(3.5f), 0xFFFFFFFF);
        trophyMedallion.setBackground(medallionBg);
        trophyMedallion.setElevation(dp(20));

        ImageView trophyIcon = new ImageView(getContext());
        trophyIcon.setImageResource(R.drawable.ic_victory_trophy);
        trophyIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int trophyPad = Math.round(medallionSize * 0.16f);
        trophyMedallion.setPadding(trophyPad, trophyPad, trophyPad, trophyPad);
        trophyMedallion.addView(trophyIcon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        trophyMedallion.setAlpha(0f);
        trophyMedallion.setScaleX(0.35f);
        trophyMedallion.setScaleY(0.35f);
        trophyMedallion.setTranslationY(-dp(20));
        wrapper.addView(trophyMedallion, new FrameLayout.LayoutParams(
                medallionSize, medallionSize, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        // Guard actions against double taps and clean up animations immediately.
        nextButton.setOnClickListener(v -> triggerAction(onNext));
        homeButton.setOnClickListener(v -> triggerAction(onHome));

        // Keep card width unused warning away only when needed; rely on MATCH_PARENT inside container.
        wrapper.setMinimumWidth(cardWidth);
        return wrapper;
    }

    private LinearLayout buildStarsRow(boolean compact) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);

        int sideSize = compact ? dp(40) : dp(46);
        int centerSize = compact ? dp(54) : dp(62);
        int[] sizes = {sideSize, centerSize, sideSize};
        float[] tilts = {-11f, 0f, 11f};

        for (int i = 0; i < 3; i++) {
            boolean earned = i < starsEarned;
            int size = sizes[i];
            FrameLayout slot = new FrameLayout(getContext());
            slot.setClipChildren(false);
            slot.setClipToPadding(false);

            // Soft golden radial glow behind earned stars.
            View glow = new View(getContext());
            GradientDrawable halo = new GradientDrawable();
            halo.setShape(GradientDrawable.OVAL);
            halo.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            halo.setColors(new int[]{0x99FFE066, 0x00FFE066});
            halo.setGradientRadius(size * 0.72f);
            glow.setBackground(halo);
            glow.setAlpha(0f);
            int glowSize = Math.round(size * 1.45f);
            slot.addView(glow, new FrameLayout.LayoutParams(glowSize, glowSize, Gravity.CENTER));
            starGlows[i] = glow;

            ImageView star = new ImageView(getContext());
            star.setImageResource(earned ? R.drawable.ic_victory_star : R.drawable.ic_victory_star_empty);
            star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            slot.addView(star, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));

            slot.setAlpha(earned ? 0f : 0.78f);
            slot.setScaleX(earned ? 0.2f : 0.9f);
            slot.setScaleY(earned ? 0.2f : 0.9f);
            slot.setRotation(tilts[i]);
            starWrappers[i] = slot;

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            if (i == 1) {
                lp.leftMargin = dp(8);
                lp.rightMargin = dp(8);
                lp.bottomMargin = dp(10);
            }
            row.addView(slot, lp);
        }
        row.setContentDescription(starsEarned + " out of 3 stars");
        return row;
    }

    private LinearLayout buildStatsPanel(boolean compact) {
        LinearLayout panel = new LinearLayout(getContext());
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = verticalGradient("#F5EEFD", "#ECE1FA", 20);
        bg.setStroke(dp(1.5f), 0xFFDCC7F5);
        panel.setBackground(bg);
        int vertPad = compact ? dp(10) : dp(13);
        panel.setPadding(dp(8), vertPad, dp(8), vertPad);

        panel.addView(buildStatCell(String.valueOf(levelNumber), "LEVEL", compact),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(buildStatDivider(), new LinearLayout.LayoutParams(dp(1), dp(30)));
        panel.addView(buildStatCell(formatTime(elapsedSeconds), "TIME", compact),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(buildStatDivider(), new LinearLayout.LayoutParams(dp(1), dp(30)));
        panel.addView(buildStatCell(String.valueOf(completedMoves), "MOVES", compact),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return panel;
    }

    private View buildStatDivider() {
        View divider = new View(getContext());
        divider.setBackgroundColor(0xFFD5BEF0);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return divider;
    }

    private LinearLayout buildStatCell(String value, String label, boolean compact) {
        LinearLayout cell = new LinearLayout(getContext());
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView val = new TextView(getContext());
        val.setText(value);
        val.setTextColor(0xFF3E1863);
        val.setTextSize(compact ? 17 : 20);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setFontFeatureSettings("tnum");
        val.setIncludeFontPadding(false);
        val.setGravity(Gravity.CENTER);
        cell.addView(val);

        TextView cap = new TextView(getContext());
        cap.setText(label);
        cap.setTextColor(0xFF7B6399);
        cap.setTextSize(compact ? 10 : 11);
        cap.setTypeface(Typeface.DEFAULT_BOLD);
        cap.setLetterSpacing(0.06f);
        cap.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = dp(2);
        cell.addView(cap, capLp);
        return cell;
    }

    private TextView buildRewardPill(String text, boolean compact) {
        TextView pill = new TextView(getContext());
        pill.setText("✦  " + text);
        pill.setTextColor(0xFF78350F);
        pill.setTextSize(compact ? 12 : 13);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(16), dp(6), dp(16), dp(6));
        GradientDrawable bg = verticalGradient("#FFFBEB", "#FDE68A", 99);
        bg.setStroke(dp(1.5f), 0xFFF59E0B);
        pill.setBackground(bg);
        return pill;
    }

    private Button buildPrimaryButton(String label, boolean compact) {
        Button button = new Button(getContext());
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(compact ? 16 : 18);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(Color.WHITE);
        button.setShadowLayer(dp(1.5f), 0, dp(1), 0x44005C33);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setStateListAnimator(null);
        button.setPadding(dp(20), 0, dp(20), dp(3));

        // Layered emerald gradient with subtle 3D bottom lip echoing Rope Escape's green rope.
        GradientDrawable lip = verticalGradient("#028A4E", "#017040", 18);
        GradientDrawable face = verticalGradient("#4BE47C", "#00A85D", 17);
        face.setStroke(dp(1.5f), 0xFF74F29B);
        LayerDrawable layered = new LayerDrawable(new android.graphics.drawable.Drawable[]{lip, face});
        layered.setLayerInset(1, 0, 0, 0, dp(4));

        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(18));
        mask.setColor(Color.WHITE);

        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), layered, mask));
        button.setElevation(dp(6));
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_level_play, 0, 0, 0);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(Color.WHITE));
        button.setCompoundDrawablePadding(dp(6));
        return button;
    }

    private Button buildSecondaryButton(boolean compact) {
        Button button = new Button(getContext());
        button.setText("Home");
        button.setAllCaps(false);
        button.setTextSize(compact ? 14 : 15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(0xFF5A2B9C);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setStateListAnimator(null);
        button.setPadding(dp(16), 0, dp(16), 0);

        GradientDrawable bg = verticalGradient("#FFFFFF", "#F3ECFC", 16);
        bg.setStroke(dp(1.5f), 0xFFD8C2F2);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(16));
        mask.setColor(Color.WHITE);

        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1F602AB7), bg, mask));
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_hud_home, 0, 0, 0);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(0xFF5A2B9C));
        button.setCompoundDrawablePadding(dp(6));
        return button;
    }

    private void updateCelebrationAnchor(View root) {
        if (celebrationView == null || trophyMedallion == null || cardContainer == null) return;
        int[] rootLoc = new int[2];
        int[] trophyLoc = new int[2];
        int[] cardLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        trophyMedallion.getLocationInWindow(trophyLoc);
        cardContainer.getLocationInWindow(cardLoc);

        float centerX = trophyLoc[0] - rootLoc[0] + trophyMedallion.getWidth() * 0.5f;
        float trophyCenterY = trophyLoc[1] - rootLoc[1] + trophyMedallion.getHeight() * 0.5f
                - trophyMedallion.getTranslationY();
        float cardCenterY = cardLoc[1] - rootLoc[1] + cardContainer.getHeight() * 0.5f;
        celebrationView.setAnchorBounds(
                centerX, trophyCenterY, cardCenterY,
                cardContainer.getWidth(), cardContainer.getHeight());
    }

    private void startIntroAnimation() {
        introStarted = true;
        TimeInterpolator spring = new OvershootInterpolator(1.35f);
        TimeInterpolator trophySpring = new OvershootInterpolator(2.0f);
        TimeInterpolator easeOut = new DecelerateInterpolator();

        // Background scrim fade.
        ObjectAnimator scrimIn = ObjectAnimator.ofFloat(scrimView, View.ALPHA, 0f, 1f);
        scrimIn.setDuration(260);
        scrimIn.setInterpolator(easeOut);
        trackAndStart(scrimIn);

        // Card scale-up spring + fade.
        AnimatorSet cardIn = new AnimatorSet();
        cardIn.playTogether(
                ObjectAnimator.ofFloat(cardContainer, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(cardContainer, View.SCALE_X, 0.80f, 1f),
                ObjectAnimator.ofFloat(cardContainer, View.SCALE_Y, 0.80f, 1f));
        cardIn.setDuration(380);
        cardIn.setInterpolator(spring);
        trackAndStart(cardIn);

        // Confetti, rays, shockwave & sparkles.
        celebrationView.start();

        // Trophy bounce-in entrance.
        AnimatorSet trophyIn = new AnimatorSet();
        trophyIn.playTogether(
                ObjectAnimator.ofFloat(trophyMedallion, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(trophyMedallion, View.SCALE_X, 0.35f, 1f),
                ObjectAnimator.ofFloat(trophyMedallion, View.SCALE_Y, 0.35f, 1f),
                ObjectAnimator.ofFloat(trophyMedallion, View.TRANSLATION_Y, -dp(20), 0f));
        trophyIn.setStartDelay(90);
        trophyIn.setDuration(520);
        trophyIn.setInterpolator(trophySpring);
        trackAndStart(trophyIn);

        // Gentle floating bob on the trophy after landing.
        ObjectAnimator trophyBob = ObjectAnimator.ofFloat(
                trophyMedallion, View.TRANSLATION_Y, 0f, -dp(4.5f), 0f);
        trophyBob.setStartDelay(650);
        trophyBob.setDuration(2200);
        trophyBob.setRepeatCount(ObjectAnimator.INFINITE);
        trophyBob.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        trackAndStart(trophyBob);

        // "Congratulations!" pop & fade.
        AnimatorSet titleIn = new AnimatorSet();
        titleIn.playTogether(
                ObjectAnimator.ofFloat(titleView, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(titleView, View.SCALE_X, 0.84f, 1f),
                ObjectAnimator.ofFloat(titleView, View.SCALE_Y, 0.84f, 1f));
        titleIn.setStartDelay(140);
        titleIn.setDuration(360);
        titleIn.setInterpolator(spring);
        trackAndStart(titleIn);

        // "Level Completed!" fade & slide up.
        AnimatorSet subIn = new AnimatorSet();
        subIn.playTogether(
                ObjectAnimator.ofFloat(subtitleView, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(subtitleView, View.TRANSLATION_Y, dp(10), 0f));
        subIn.setStartDelay(210);
        subIn.setDuration(320);
        subIn.setInterpolator(easeOut);
        trackAndStart(subIn);

        // Sequential golden star bursts with spring bounce & glow pulse.
        float[] targetTilts = {-11f, 0f, 11f};
        for (int i = 0; i < 3; i++) {
            if (i >= starsEarned) continue;
            View star = starWrappers[i];
            View glow = starGlows[i];
            long startDelay = 260L + i * 115L;
            AnimatorSet starIn = new AnimatorSet();
            starIn.playTogether(
                    ObjectAnimator.ofFloat(star, View.ALPHA, 0f, 1f),
                    ObjectAnimator.ofFloat(star, View.SCALE_X, 0.2f, 1f),
                    ObjectAnimator.ofFloat(star, View.SCALE_Y, 0.2f, 1f),
                    ObjectAnimator.ofFloat(star, View.ROTATION, targetTilts[i] - 28f, targetTilts[i]));
            starIn.setStartDelay(startDelay);
            starIn.setDuration(440);
            starIn.setInterpolator(new OvershootInterpolator(1.9f));
            trackAndStart(starIn);

            ObjectAnimator glowPulse = ObjectAnimator.ofFloat(glow, View.ALPHA, 0f, 0.95f, 0.50f);
            glowPulse.setStartDelay(startDelay + 100);
            glowPulse.setDuration(750);
            glowPulse.setInterpolator(easeOut);
            trackAndStart(glowPulse);
        }

        // Stats panel reveal.
        AnimatorSet statsIn = new AnimatorSet();
        statsIn.playTogether(
                ObjectAnimator.ofFloat(statsPanel, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(statsPanel, View.TRANSLATION_Y, dp(14), 0f));
        statsIn.setStartDelay(360);
        statsIn.setDuration(320);
        statsIn.setInterpolator(easeOut);
        trackAndStart(statsIn);

        // Reward pill reveal.
        if (rewardPill != null) {
            AnimatorSet rewardIn = new AnimatorSet();
            rewardIn.playTogether(
                    ObjectAnimator.ofFloat(rewardPill, View.ALPHA, 0f, 1f),
                    ObjectAnimator.ofFloat(rewardPill, View.SCALE_X, 0.86f, 1f),
                    ObjectAnimator.ofFloat(rewardPill, View.SCALE_Y, 0.86f, 1f));
            rewardIn.setStartDelay(440);
            rewardIn.setDuration(300);
            rewardIn.setInterpolator(spring);
            trackAndStart(rewardIn);
        }

        // Primary and secondary buttons glide in.
        AnimatorSet nextIn = new AnimatorSet();
        nextIn.playTogether(
                ObjectAnimator.ofFloat(nextButton, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(nextButton, View.TRANSLATION_Y, dp(14), 0f));
        nextIn.setStartDelay(480);
        nextIn.setDuration(320);
        nextIn.setInterpolator(easeOut);
        trackAndStart(nextIn);

        AnimatorSet homeIn = new AnimatorSet();
        homeIn.playTogether(
                ObjectAnimator.ofFloat(homeButton, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(homeButton, View.TRANSLATION_Y, dp(12), 0f));
        homeIn.setStartDelay(540);
        homeIn.setDuration(300);
        homeIn.setInterpolator(easeOut);
        trackAndStart(homeIn);
    }

    private void trackAndStart(Animator anim) {
        activeAnimators.add(anim);
        anim.start();
    }

    private void triggerAction(Runnable callback) {
        if (actionTaken || !isShowing()) return;
        actionTaken = true;
        if (nextButton != null) nextButton.setEnabled(false);
        if (homeButton != null) homeButton.setEnabled(false);
        dismiss();
        if (callback != null) callback.run();
    }

    private void settleViews() {
        if (scrimView != null) scrimView.setAlpha(1f);
        if (cardContainer != null) {
            cardContainer.setAlpha(1f);
            cardContainer.setScaleX(1f);
            cardContainer.setScaleY(1f);
        }
        if (trophyMedallion != null) {
            trophyMedallion.setAlpha(1f);
            trophyMedallion.setScaleX(1f);
            trophyMedallion.setScaleY(1f);
            trophyMedallion.setTranslationY(0f);
        }
        if (titleView != null) {
            titleView.setAlpha(1f);
            titleView.setScaleX(1f);
            titleView.setScaleY(1f);
        }
        if (subtitleView != null) {
            subtitleView.setAlpha(1f);
            subtitleView.setTranslationY(0f);
        }
        for (int i = 0; i < 3; i++) {
            if (i < starsEarned && starWrappers[i] != null) {
                starWrappers[i].setAlpha(1f);
                starWrappers[i].setScaleX(1f);
                starWrappers[i].setScaleY(1f);
                if (starGlows[i] != null) starGlows[i].setAlpha(0.50f);
            }
        }
        if (statsPanel != null) {
            statsPanel.setAlpha(1f);
            statsPanel.setTranslationY(0f);
        }
        if (rewardPill != null) {
            rewardPill.setAlpha(1f);
            rewardPill.setScaleX(1f);
            rewardPill.setScaleY(1f);
        }
        if (nextButton != null) {
            nextButton.setAlpha(1f);
            nextButton.setTranslationY(0f);
        }
        if (homeButton != null) {
            homeButton.setAlpha(1f);
            homeButton.setTranslationY(0f);
        }
    }

    private void disposeResources() {
        if (cleanedUp) return;
        cleanedUp = true;
        for (int i = 0; i < activeAnimators.size(); i++) {
            Animator anim = activeAnimators.get(i);
            anim.removeAllListeners();
            anim.cancel();
        }
        activeAnimators.clear();
        if (celebrationView != null) {
            celebrationView.dispose();
        }
    }

    @Override
    protected void onStop() {
        disposeResources();
        settleViews();
        super.onStop();
    }

    @Override
    public void dismiss() {
        disposeResources();
        super.dismiss();
    }

    private String formatTime(int seconds) {
        int mins = seconds / 60;
        int secs = seconds % 60;
        return String.format(Locale.US, "%d:%02d", mins, secs);
    }

    private GradientDrawable verticalGradient(String top, String bottom, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(top), Color.parseColor(bottom)});
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }
}
