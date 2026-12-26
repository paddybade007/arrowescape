package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
    private final FrameLayout[] cards = new FrameLayout[previews.length];
    private final TextView[] checks = new TextView[previews.length];
    private final TextView[] names = new TextView[previews.length];
    private ThemeManager.Selection draft;
    private Button modeButton, colorButton, boardButton, applyButton;
    private TextView unlockNotice;
    private Switch effectsSwitch;
    private Dialog dialog;

    ThemeSelectionDialog(MainActivity app) {
        this.app = app;
        draft = app.themeSelection();
        chrome = draft.style();
        rewardTier = app.customizationTier();
    }

    Dialog show() {
        dialog = new Dialog(app);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = column();
        shell.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        shell.setBackground(PopupChrome.surface(app, 22, PopupChrome.VIOLET, 0xff141331));
        shell.setClipToOutline(true);
        shell.setPadding(app.dp(13), app.dp(4), app.dp(13), app.dp(7));
        shell.addView(header(), new LinearLayout.LayoutParams(-1, app.dp(60)));

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        content.setPadding(app.dp(1), 0, app.dp(1), app.dp(5));
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        modeButton = button("", () -> {
            ArrowColorMode[] modes = ArrowColorMode.values();
            String[] labels = new String[modes.length];
            for (int i = 0; i < modes.length; i++) {
                ArrowColorMode mode = modes[i];
                labels[i] = mode.label;
            }
            choose("Arrow style", labels, draft.mode().ordinal(), selected -> {
                draft = new ThemeManager.Selection(draft.theme(), modes[selected], draft.customColor(),
                        draft.boardStyle(), draft.effects());
                refresh();
            });
        }, false);
        modeButton.setBackground(PopupChrome.action(app, 13, PopupChrome.CYAN, 0xff291955));
        decorate(modeButton, R.drawable.ic_home_play, PopupChrome.CYAN);
        boardButton = button("", () -> choose("Board style", GameStyle.BOARDS, draft.boardStyle(), selected -> {
            draft = new ThemeManager.Selection(draft.theme(), draft.mode(), draft.customColor(),
                    selected, draft.effects());
            refresh();
        }), false);
        decorate(boardButton, R.drawable.ic_home_levels, 0xffc595ff);
        LinearLayout options = new LinearLayout(app);
        options.addView(modeButton, weight(false));
        options.addView(boardButton, weight(true));
        content.addView(options, spacing());

        colorButton = button("", this::showColorPicker, false);
        content.addView(colorButton, spacing());
        content.addView(effectsRow(), spacing());

        for (int i = 0; i < cards.length; i += 2) {
            LinearLayout row = new LinearLayout(app);
            row.addView(card(i), weight(false));
            if (i + 1 < cards.length) row.addView(card(i + 1), weight(true));
            else row.addView(new View(app), weight(true));
            content.addView(row, spacing());
        }

        unlockNotice = new TextView(app);
        unlockNotice.setTextColor(PopupChrome.GOLD);
        unlockNotice.setTextSize(12);
        shell.addView(unlockNotice, spacing());
        LinearLayout footer = new LinearLayout(app);
        Button reset = button("Reset to Default", () -> {
            draft = ThemeManager.DEFAULT;
            refresh();
        }, false);
        decorate(reset, R.drawable.ic_restart, PopupChrome.WHITE);
        footer.addView(reset, weight(false));
        applyButton = button("✓  Apply", this::applyDraft, true);
        footer.addView(applyButton, weight(true));
        shell.addView(footer, spacing());

        FrameLayout cancelRow = new FrameLayout(app);
        cancelRow.addView(new PopupChrome.Accent(app, PopupChrome.CYAN), new FrameLayout.LayoutParams(-1, -1));
        Button cancel = button("Cancel", dialog::dismiss, false);
        cancel.setTextColor(0xffa8d7fb);
        cancel.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), null,
                surface(Color.WHITE, Color.WHITE, 12)));
        cancelRow.addView(cancel, new FrameLayout.LayoutParams(-1, -1));
        shell.addView(cancelRow, new LinearLayout.LayoutParams(-1, app.dp(48)));

        refresh();
        PopupChrome.show(app, dialog, shell, 510, 760, .60f);
        return dialog;
    }

    private FrameLayout header() {
        FrameLayout header = new FrameLayout(app);
        header.addView(new PopupChrome.Accent(app, 0xff584aff), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout titles = new LinearLayout(app);
        titles.setGravity(Gravity.CENTER_VERTICAL);
        ImageView palette = new ImageView(app);
        palette.setImageResource(R.drawable.ic_palette);
        palette.setColorFilter(0xffffbd69);
        palette.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        titles.addView(palette, new LinearLayout.LayoutParams(app.dp(37), app.dp(37)));
        TextView title = new TextView(app);
        title.setText("Themes");
        title.setTextColor(PopupChrome.WHITE);
        title.setTextSize(27);
        title.setTypeface(null, Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
        titleParams.setMarginStart(app.dp(12));
        titles.addView(title, titleParams);
        FrameLayout.LayoutParams textParams = new FrameLayout.LayoutParams(-2, -1, Gravity.START);
        textParams.setMarginStart(app.dp(12));
        header.addView(titles, textParams);
        Button close = button("×", dialog::dismiss, false);
        close.setTextSize(23);
        close.setContentDescription("Close Themes");
        close.setBackground(PopupChrome.action(app, 24, PopupChrome.VIOLET, 0xff281948));
        header.addView(close, new FrameLayout.LayoutParams(app.dp(48), app.dp(48), Gravity.END | Gravity.CENTER_VERTICAL));
        return header;
    }

    private LinearLayout effectsRow() {
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(app.dp(9), app.dp(4), app.dp(9), app.dp(4));
        row.setBackground(PopupChrome.surface(app, 13, 0xff7152b4, 0xff221c4b));
        TextView sparkles = new TextView(app);
        sparkles.setText("✦");
        sparkles.setTextSize(25);
        sparkles.setTextColor(PopupChrome.GOLD);
        sparkles.setGravity(Gravity.CENTER);
        sparkles.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(sparkles, new LinearLayout.LayoutParams(app.dp(34), app.dp(42)));
        LinearLayout words = column();
        TextView title = new TextView(app);
        title.setText("Advanced visual effects");
        title.setTextColor(PopupChrome.WHITE);
        title.setTextSize(13);
        title.setTypeface(null, Typeface.BOLD);
        words.addView(title);
        TextView summary = new TextView(app);
        summary.setText("Animations, gloss & particles");
        summary.setTextColor(PopupChrome.MUTED);
        summary.setTextSize(11);
        words.addView(summary);
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        effectsSwitch = new Switch(app);
        effectsSwitch.setContentDescription("Advanced visual effects");
        effectsSwitch.setMinHeight(app.dp(48));
        effectsSwitch.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0xff00cbdc, 0xff615483}));
        effectsSwitch.setThumbTintList(ColorStateList.valueOf(PopupChrome.WHITE));
        effectsSwitch.setOnCheckedChangeListener((view, enabled) -> {
            if (draft.effects() == enabled) return;
            draft = new ThemeManager.Selection(draft.theme(), draft.mode(), draft.customColor(),
                    draft.boardStyle(), enabled);
            refresh();
        });
        row.addView(effectsSwitch, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    void openArrowStyles() { modeButton.performClick(); }

    private FrameLayout card(int index) {
        GameStyle theme = GameStyle.ALL[index];
        FrameLayout card = new FrameLayout(app);
        cards[index] = card;
        card.setPadding(app.dp(5), app.dp(5), app.dp(5), app.dp(4));
        card.setFocusable(true);
        LinearLayout stack = column();
        previews[index] = new ThemePreviewView(app, theme, app.highContrast);
        previews[index].setBackground(surface(theme.board, 0, 10));
        previews[index].setClipToOutline(true);
        stack.addView(previews[index], new LinearLayout.LayoutParams(-1, app.dp(82)));
        TextView title = new TextView(app);
        title.setTextSize(12);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setMinHeight(app.dp(29));
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        names[index] = title;
        stack.addView(title, new LinearLayout.LayoutParams(-1, -2));
        card.addView(stack, new FrameLayout.LayoutParams(-1, -2));

        TextView check = new TextView(app);
        check.setText("✓");
        check.setTypeface(null, Typeface.BOLD);
        check.setTextColor(0xff09262e);
        check.setTextSize(15);
        check.setGravity(Gravity.CENTER);
        check.setBackground(surface(PopupChrome.CYAN, PopupChrome.CYAN, 12));
        check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        checks[index] = check;
        card.addView(check, new FrameLayout.LayoutParams(app.dp(23), app.dp(23), Gravity.TOP | Gravity.END));
        card.setOnClickListener(view -> {
            draft = new ThemeManager.Selection(index, draft.mode(), draft.customColor(),
                    draft.boardStyle(), draft.effects());
            refresh();
            if (draft.effects()) {
                view.animate().cancel();
                view.setScaleX(.97f);
                view.setScaleY(.97f);
                view.animate().scaleX(1f).scaleY(1f).setDuration(145).start();
            }
        });
        return card;
    }

    private void applyDraft() {
        dialog.dismiss();
        app.applyThemeSelection(draft);
    }

    private void refresh() {
        modeButton.setText("Arrow Style  ›\n" + draft.mode().label);
        colorButton.setVisibility(draft.mode() == ArrowColorMode.SINGLE ? View.VISIBLE : View.GONE);
        colorButton.setText("Arrow color · " + hex(draft.customColor()));
        boardButton.setText(GameStyle.BOARDS[draft.boardStyle()] + "  ›");
        effectsSwitch.setChecked(draft.effects());
        boolean themeUnlocked = app.themeOwned(draft.theme(), rewardTier);
        boolean skinUnlocked = app.skinOwned(draft.mode(), rewardTier);
        boolean canApply = themeUnlocked && skinUnlocked;
        applyButton.setEnabled(skinUnlocked);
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
            GameStyle theme = GameStyle.ALL[i];
            names[i].setText(name + (owned ? "" : "\nClear " + 2 * i + " levels"));
            names[i].setTextColor(selected ? PopupChrome.CYAN : PopupChrome.WHITE);
            checks[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            cards[i].setSelected(selected);
            cards[i].setContentDescription(name + (selected ? ", selected" : "")
                    + (owned ? "" : ", locked, clear " + 2 * i + " levels"));
            int edge = selected ? PopupChrome.CYAN : ArrowColorProvider.blend(PopupChrome.VIOLET, theme.accent, .45f);
            int fill = ArrowColorProvider.blend(0xff201942, theme.accent, .12f);
            cards[i].setBackground(PopupChrome.action(app, 14, edge, fill));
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
        Button button = app.button(label, action);
        button.setTextSize(primary ? 15 : 12);
        button.setTypeface(null, Typeface.BOLD);
        button.setTextColor(PopupChrome.WHITE);
        button.setMinHeight(app.dp(48));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setBackground(primary
                ? PopupChrome.primary(app, 13, 0xff048a9e, 0xff345bd1, 0xffbc37e0)
                : PopupChrome.action(app, 13, 0xff8e59c2, 0xff221749));
        button.setPadding(app.dp(6), app.dp(4), app.dp(6), app.dp(4));
        app.applyPressFeedback(button);
        return button;
    }

    private void decorate(Button button, int icon, int tint) {
        Drawable resource = app.getDrawable(icon);
        if (resource == null) return;
        Drawable drawable = resource.mutate();
        drawable.setTint(tint);
        drawable.setBounds(0, 0, app.dp(18), app.dp(18));
        button.setCompoundDrawablesRelative(drawable, null, null, null);
        button.setCompoundDrawablePadding(app.dp(5));
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPaddingRelative(app.dp(10), app.dp(4), app.dp(5), app.dp(4));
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
