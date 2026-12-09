package com.paddy.arrowescape;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Edits a draft; closing the picker leaves the active puzzle and preferences alone. */
final class ThemeSelectionDialog {
    private final MainActivity app;
    private final GameStyle chrome;
    private final int rewardTier;
    private final ThemePreviewView[] previews = new ThemePreviewView[GameStyle.ALL.length];
    private final LinearLayout[] cards = new LinearLayout[previews.length];
    private final TextView[] names = new TextView[previews.length];
    private ThemeManager.Selection draft;
    private Button modeButton, colorButton, boardButton, applyButton;
    private TextView unlockNotice;
    private Switch effectsSwitch;
    private AlertDialog dialog;

    ThemeSelectionDialog(MainActivity app) {
        this.app = app;
        draft = app.themeSelection();
        chrome = draft.style();
        rewardTier = app.customizationTier();
    }

    AlertDialog show() {
        LinearLayout shell = column();
        shell.setPadding(app.dp(12), app.dp(8), app.dp(12), app.dp(8));
        ScrollView scroll = new ScrollView(app);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        content.setPadding(app.dp(2), 0, app.dp(2), app.dp(6));
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        modeButton = button("", () -> {
            ArrowColorMode[] modes = ArrowColorMode.values();
            String[] labels = new String[modes.length];
            for (int i = 0; i < modes.length; i++) {
                ArrowColorMode mode = modes[i];
                labels[i] = mode.label + (app.skinOwned(mode, rewardTier)
                        ? "" : " · Clear " + app.clearsForSkin(mode) + " levels");
            }
            choose("Arrow style", labels, draft.mode().ordinal(), selected -> {
                draft = new ThemeManager.Selection(draft.theme(), modes[selected], draft.customColor(),
                        draft.boardStyle(), draft.effects());
                refresh();
            });
        }, false);
        content.addView(modeButton, spacing());
        colorButton = button("", this::showColorPicker, false);
        content.addView(colorButton, spacing());

        boardButton = button("", () -> choose("Board style", GameStyle.BOARDS, draft.boardStyle(), selected -> {
            draft = new ThemeManager.Selection(draft.theme(), draft.mode(), draft.customColor(),
                    selected, draft.effects());
            refresh();
        }), false);
        content.addView(boardButton, spacing());
        effectsSwitch = new Switch(app);
        effectsSwitch.setText("Advanced visual effects");
        effectsSwitch.setTextColor(chrome.ink());
        effectsSwitch.setMinHeight(app.dp(48));
        effectsSwitch.setOnCheckedChangeListener((view, enabled) -> {
            if (draft.effects() == enabled) return;
            draft = new ThemeManager.Selection(draft.theme(), draft.mode(), draft.customColor(),
                    draft.boardStyle(), enabled);
            refresh();
        });
        content.addView(effectsSwitch, spacing());

        for (int i = 0; i < cards.length; i += 2) {
            LinearLayout row = new LinearLayout(app);
            row.addView(card(i), weight(false));
            if (i + 1 < cards.length) row.addView(card(i + 1), weight(true));
            else row.addView(new View(app), weight(true));
            content.addView(row, spacing());
        }
        unlockNotice = new TextView(app);
        unlockNotice.setTextColor(chrome.accent);
        unlockNotice.setTextSize(13);
        shell.addView(unlockNotice, spacing());
        LinearLayout footer = new LinearLayout(app);
        footer.addView(button("Reset to Default", () -> {
            draft = ThemeManager.DEFAULT;
            refresh();
        }, false), weight(false));
        applyButton = button("Apply", () -> {
            dialog.dismiss();
            app.applyThemeSelection(draft);
        }, true);
        footer.addView(applyButton, weight(true));
        shell.addView(footer, spacing());

        refresh();
        dialog = app.showThemedDialog(app.themeDialogBuilder().setTitle("Themes")
                .setView(shell).setNegativeButton("Cancel", null));
        Window window = dialog.getWindow();
        if (window != null) {
            int width = Math.min(app.getResources().getConfiguration().screenWidthDp, 700);
            int height = Math.min(app.getResources().getConfiguration().screenHeightDp - 16, 850);
            window.setLayout(app.dp(width), app.dp(height));
        }
        return dialog;
    }

    void openArrowStyles() { modeButton.performClick(); }

    private LinearLayout card(int index) {
        GameStyle theme = GameStyle.ALL[index];
        LinearLayout card = column();
        cards[index] = card;
        card.setPadding(app.dp(5), app.dp(5), app.dp(5), app.dp(5));
        card.setFocusable(true);
        previews[index] = new ThemePreviewView(app, theme, app.highContrast);
        previews[index].setBackground(surface(theme.board, 0, 9));
        previews[index].setClipToOutline(true);
        card.addView(previews[index], new LinearLayout.LayoutParams(-1, app.dp(82)));
        TextView title = new TextView(app);
        title.setTextColor(chrome.ink());
        title.setTextSize(13);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setMinHeight(app.dp(38));
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        names[index] = title;
        card.addView(title);
        card.setOnClickListener(view -> {
            draft = new ThemeManager.Selection(index, draft.mode(), draft.customColor(),
                    draft.boardStyle(), draft.effects());
            refresh();
            if (!app.reducedMotion && draft.effects()) {
                view.animate().cancel();
                view.setScaleX(.97f);
                view.setScaleY(.97f);
                view.animate().scaleX(1f).scaleY(1f).setDuration(145).start();
            }
        });
        return card;
    }

    private void refresh() {
        modeButton.setText("Arrow style · " + draft.mode().label);
        colorButton.setVisibility(draft.mode() == ArrowColorMode.SINGLE ? View.VISIBLE : View.GONE);
        colorButton.setText("Arrow color · " + hex(draft.customColor()));
        boardButton.setText(GameStyle.BOARDS[draft.boardStyle()]);
        effectsSwitch.setChecked(draft.effects());
        boolean themeUnlocked = app.themeOwned(draft.theme(), rewardTier);
        boolean skinUnlocked = app.skinOwned(draft.mode(), rewardTier);
        boolean canApply = themeUnlocked && skinUnlocked;
        applyButton.setEnabled(canApply);
        applyButton.setAlpha(canApply ? 1f : .58f);
        applyButton.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, canApply ? 0 : R.drawable.ic_lock, 0);
        applyButton.setCompoundDrawableTintList(ColorStateList.valueOf(applyButton.getCurrentTextColor()));
        applyButton.setCompoundDrawablePadding(app.dp(4));
        applyButton.setContentDescription(canApply ? "Apply" : "Apply, locked");
        unlockNotice.setVisibility(canApply ? View.GONE : View.VISIBLE);
        int needed = Math.max(themeUnlocked ? 0 : 2 * draft.theme(),
                skinUnlocked ? 0 : app.clearsForSkin(draft.mode()));
        unlockNotice.setText("Complete " + needed + " unique Classic levels to unlock.");
        for (int i = 0; i < previews.length; i++) {
            boolean selected = draft.theme() == i;
            String name = GameStyle.ALL[i].name;
            boolean owned = app.themeOwned(i, rewardTier);
            names[i].setText(name + (selected ? "  ✓" : "") + (owned ? "" : "\nClear " + 2 * i + " levels"));
            cards[i].setSelected(selected);
            cards[i].setContentDescription(name + (selected ? ", selected" : "")
                    + (owned ? "" : ", locked, clear " + 2 * i + " levels"));
            cards[i].setBackground(new RippleDrawable(ColorStateList.valueOf(chrome.border()),
                    surface(selected ? chrome.control : chrome.surface,
                            selected ? chrome.accent : chrome.border(), 13), null));
            previews[i].preview(draft);
        }
    }

    private void choose(String title, String[] labels, int current, IntConsumer select) {
        app.showThemedDialog(app.themeDialogBuilder().setTitle(title)
                .setSingleChoiceItems(labels, current, (picker, index) -> {
                    picker.dismiss();
                    select.accept(index);
                }).setNegativeButton("Cancel", null));
    }

    private void showColorPicker() {
        LinearLayout content = column();
        content.setPadding(app.dp(20), 0, app.dp(20), app.dp(8));
        TextView swatch = new TextView(app);
        swatch.setGravity(Gravity.CENTER);
        swatch.setMinHeight(app.dp(48));
        content.addView(swatch);
        int color = draft.customColor();
        int[] channels = {Color.red(color), Color.green(color), Color.blue(color)};
        Runnable update = () -> {
            int chosen = Color.rgb(channels[0], channels[1], channels[2]);
            swatch.setText(hex(chosen));
            swatch.setTextColor(ArrowColorProvider.monochrome(chosen));
            swatch.setBackground(surface(chosen, chrome.border(), 10));
        };
        String[] channelNames = {"Red", "Green", "Blue"};
        for (int i = 0; i < channels.length; i++) {
            int channel = i;
            TextView label = new TextView(app);
            label.setText(channelNames[i]);
            label.setTextColor(chrome.ink());
            content.addView(label, spacing());
            SeekBar slider = new SeekBar(app);
            slider.setMax(255);
            slider.setProgress(channels[i]);
            slider.setContentDescription(channelNames[i]);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                    channels[channel] = value;
                    update.run();
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            content.addView(slider);
        }
        update.run();
        TextView note = new TextView(app);
        note.setText("Arrow color adapts to the board for visibility.");
        note.setTextColor(chrome.muted());
        content.addView(note, spacing());
        ScrollView scroll = new ScrollView(app);
        scroll.addView(content);
        app.showThemedDialog(app.themeDialogBuilder().setTitle("Custom arrow color").setView(scroll)
                .setNegativeButton("Cancel", null).setPositiveButton("Use color", (picker, which) -> {
                    draft = new ThemeManager.Selection(draft.theme(), draft.mode(),
                            Color.rgb(channels[0], channels[1], channels[2]), draft.boardStyle(),
                            draft.effects());
                    refresh();
                }));
    }

    private Button button(String label, Runnable action, boolean primary) {
        Button button = new Button(app);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(13);
        button.setMinHeight(app.dp(48));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setPadding(app.dp(6), app.dp(4), app.dp(6), app.dp(4));
        button.setTextColor(primary ? ArrowColorProvider.monochrome(chrome.accent) : chrome.ink());
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(chrome.border()),
                surface(primary ? chrome.accent : chrome.control, chrome.border(), 10), null));
        app.applyPressFeedback(button);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(app);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private GradientDrawable surface(int fill, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(app.dp(radius));
        shape.setStroke(app.dp(1), border);
        return shape;
    }

    private LinearLayout.LayoutParams spacing() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = app.dp(7);
        return params;
    }

    private LinearLayout.LayoutParams weight(boolean margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (margin) params.setMarginStart(app.dp(8));
        return params;
    }

    private static String hex(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xffffff); }
}
