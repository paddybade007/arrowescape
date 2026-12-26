package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class SettingsPanel {
    private static final int INK = 0xff101426;
    private static final int NAVY = 0xff124575;
    private static final int WHITE = 0xfff8fdff;
    private static final int DESIGN_WIDTH = 332;
    private static final int DESIGN_HEIGHT = 440;

    private final MainActivity app;
    private final Progress progress;
    private final int width;
    private final int height;
    private final boolean compact;

    SettingsPanel(MainActivity app, Progress progress) {
        this.app = app;
        this.progress = progress;
        android.content.res.Configuration configuration = app.getResources().getConfiguration();
        width = app.dp(Math.min(480, Math.round(configuration.screenWidthDp * .83f)));
        height = Math.min(px(DESIGN_HEIGHT), app.dp(configuration.screenHeightDp - 24));
        compact = height < px(DESIGN_HEIGHT);
    }

    void showIn(Dialog dialog, Runnable gameMenu) {
        LinearLayout panel = new LinearLayout(app);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(new Artwork());
        panel.setClipToOutline(true);

        FrameLayout header = new FrameLayout(app);
        panel.addView(header, new LinearLayout.LayoutParams(-1, px(47)));
        TextView title = new TextView(app);
        styleText(title, 21, WHITE);
        title.setText("Settings");
        title.setGravity(Gravity.CENTER_VERTICAL);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        Drawable gear = app.getDrawable(R.drawable.ic_home_settings);
        if (gear != null) {
            gear.mutate().setTint(WHITE);
            gear.setBounds(0, 0, px(34), px(34));
            title.setCompoundDrawablesRelative(gear, null, null, null);
        }
        title.setCompoundDrawablePadding(px(10));
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(-1, -1);
        titleParams.setMarginStart(px(25));
        titleParams.setMarginEnd(px(52));
        header.addView(title, titleParams);

        Button close = button("", dialog::dismiss);
        close.setContentDescription("Close Settings");
        close.setBackground(circleButton());
        close.setForeground(icon(Glyph.CLOSE, 0, 0, NAVY, 14, 14).centered());
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(px(44), px(44),
                Gravity.END | Gravity.CENTER_VERTICAL);
        closeParams.setMarginEnd(px(5));
        header.addView(close, closeParams);

        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setClipToPadding(false);
        scroll.setPadding(px(13), px(10), px(13), px(4));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout rows = new LinearLayout(app);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        Button orientation = button(app.isLandscape() ? "Portrait mode" : "Landscape mode",
                app::toggleOrientation);
        styleRow(orientation, Glyph.ROTATE, true);
        rows.addView(orientation, rowParams(0));
        addToggle(rows, "Sound effects", Glyph.SOUND, app.sound, app::setSoundEffects, 7);
        addToggle(rows, "Music", Glyph.MUSIC, app.musicEnabled(), app::setMusic, 3);
        Button audioOptions = button("Audio options", this::showAudioOptions);
        styleRow(audioOptions, Glyph.MUSIC, true);
        rows.addView(audioOptions, rowParams(3));
        addToggle(rows, "Vibration", Glyph.VIBRATION, app.haptics, checked -> {
            app.haptics = checked;
            app.prefs.edit().putBoolean("haptics", checked).apply();
        }, 3);
        addToggle(rows, "Daily streak", Glyph.STREAK, progress.streakEnabled(), progress::setStreakEnabled, 3);
        addToggle(rows, "Double-tap empty board to zoom", Glyph.TAP, app.doubleTapZoom, checked -> {
            app.doubleTapZoom = checked;
            app.prefs.edit().putBoolean("doubleTapZoom", checked).apply();
        }, 3);
        addToggle(rows, "High-contrast arrows", Glyph.ARROW, app.highContrast, checked -> {
            app.highContrast = checked;
            app.prefs.edit().putBoolean("highContrast", checked).apply();
        }, 3);

        Window window = dialog.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams previous = window.getAttributes();
        float previousDim = previous.dimAmount;
        boolean wasDimmed = (previous.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0;
        Button menu = button("Game menu", () -> {
            if (!wasDimmed) window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            window.setDimAmount(previousDim);
            gameMenu.run();
        });
        styleText(menu, 14, WHITE);
        menu.setPaddingRelative(px(29), 0, px(19), 0);
        menu.setCompoundDrawablePadding(px(13));
        menu.setCompoundDrawablesRelative(icon(Glyph.GAMEPAD, 0, 0, WHITE, 29, 25), null,
                icon(Glyph.CHEVRON, 0, 0, WHITE, 13, 13), null);
        menu.setBackground(ripple(surface(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffad57f1, 0xff7433d0, 0xff076cd5, 0xff005dbd}, 16, WHITE), 0x48ffffff));
        menu.setElevation(px(3));
        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(-1, -2);
        menu.setMinHeight(px(41));
        menuParams.setMargins(px(13), px(compact ? 6 : 15), px(13), px(compact ? 18 : 33));
        panel.addView(menu, menuParams);

        dialog.setContentView(panel);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.64f);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.setBlurBehindRadius(px(4));
            window.setAttributes(attributes);
        }
        window.setLayout(width, height);
        if (!dialog.isShowing()) dialog.show();
        window.setLayout(width, height);
    }

    private void showAudioOptions() {
        LinearLayout options = new LinearLayout(app);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setPadding(app.dp(20), app.dp(8), app.dp(20), app.dp(8));
        GameStyle style = app.style();

        TextView tracksHeading = new TextView(app);
        tracksHeading.setText("Music track");
        tracksHeading.setTextSize(15);
        tracksHeading.setTextColor(style.ink());
        tracksHeading.setTypeface(null, Typeface.BOLD);
        options.addView(tracksHeading);

        RadioGroup tracks = new RadioGroup(app);
        tracks.setOrientation(RadioGroup.VERTICAL);
        for (AmbientMusic.Track track : AmbientMusic.Track.values()) {
            RadioButton entry = new RadioButton(app);
            entry.setId(View.generateViewId());
            entry.setTag(track);
            entry.setText(track.label);
            entry.setTextColor(style.ink());
            entry.setButtonTintList(ColorStateList.valueOf(style.accent));
            entry.setMinHeight(app.dp(44));
            tracks.addView(entry);
            if (track == app.musicTrack()) tracks.check(entry.getId());
        }
        tracks.setOnCheckedChangeListener((group, checkedId) -> {
            View chosen = group.findViewById(checkedId);
            if (chosen != null && chosen.getTag() instanceof AmbientMusic.Track track) {
                app.setMusicTrack(track);
            }
        });
        options.addView(tracks);

        addVolumeSlider(options, "Sound effects volume", app.effectsVolume(), app::setEffectsVolume, app::previewEffects);
        addVolumeSlider(options, "Music volume", app.musicVolume(), app::setMusicVolume, null);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(options);
        app.showThemedDialog(app.themeDialogBuilder().setTitle("Audio options")
                .setView(scroll).setPositiveButton("Done", null));
    }

    private void addVolumeSlider(LinearLayout options, String name, int volume, IntConsumer change,
                                 Runnable preview) {
        TextView heading = new TextView(app);
        heading.setText(name + " · " + volume + "%");
        heading.setTextSize(14);
        heading.setTextColor(app.style().ink());
        heading.setPadding(0, app.dp(6), 0, 0);
        options.addView(heading);
        SeekBar slider = new SeekBar(app);
        slider.setContentDescription(name);
        slider.setMax(100);
        slider.setProgress(volume);
        ColorStateList tint = ColorStateList.valueOf(app.style().accent);
        slider.setProgressTintList(tint);
        slider.setThumbTintList(tint);
        slider.setMinimumHeight(app.dp(44));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!fromUser) return;
                heading.setText(name + " · " + value + "%");
                change.accept(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (preview != null) preview.run();
            }
        });
        options.addView(slider, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addToggle(LinearLayout rows, String label, Glyph glyph, boolean checked,
                           Consumer<Boolean> change, int topMargin) {
        CompoundButton toggle = new CompoundButton(app) {
            @Override public CharSequence getAccessibilityClassName() {
                return android.widget.Switch.class.getName();
            }
        };
        toggle.setButtonDrawable(null);
        toggle.setClickable(true);
        toggle.setFocusable(true);
        toggle.setText(label);
        styleRow(toggle, glyph, false);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener((button, value) -> change.accept(value));
        rows.addView(toggle, rowParams(topMargin));
    }

    private void styleRow(TextView row, Glyph glyph, boolean action) {
        styleText(row, glyph == Glyph.TAP ? 11.7f : 12.8f, INK);
        row.setMinHeight(px(33));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setPaddingRelative(px(8), px(2), px(9), px(2));
        row.setCompoundDrawablePadding(px(10));
        Drawable end = action ? icon(Glyph.CHEVRON, 0, 0, NAVY, 18, 12) : new ToggleTrack();
        row.setCompoundDrawablesRelative(icon(glyph, glyph.light, glyph.dark, glyph.ink, 34, 26),
                null, end, null);
        row.setBackground(ripple(surface(GradientDrawable.Orientation.TOP_BOTTOM,
                action ? new int[]{0xfff7faff, 0xffd9e6ff} : new int[]{0xfff8fbff, 0xffedf1fc},
                12, action ? 0xffb5c6e4 : 0xffd4deee), 0x200f60b6));
        row.setElevation(px(action ? 1 : 2));
    }

    private LinearLayout.LayoutParams rowParams(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = px(topMargin);
        return params;
    }

    private Button button(String label, Runnable action) {
        Button button = app.button(label, action);
        button.setStateListAnimator(null);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinimumHeight(0);
        button.setMinHeight(0);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    private void styleText(TextView text, float size, int color) {
        text.setTextColor(color);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                size * width / DESIGN_WIDTH * app.getResources().getConfiguration().fontScale);
        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        text.setIncludeFontPadding(false);
    }

    private GradientDrawable surface(GradientDrawable.Orientation orientation, int[] colors,
                                     int radius, int border) {
        GradientDrawable shape = new GradientDrawable(orientation, colors);
        shape.setCornerRadius(px(radius));
        shape.setStroke(Math.max(1, px(1)), border);
        return shape;
    }

    private Drawable circleButton() {
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{WHITE, 0xffe1f3ff});
        face.setShape(GradientDrawable.OVAL);
        return ripple(new android.graphics.drawable.InsetDrawable(face, px(9)), 0x280a4380);
    }

    private static Drawable ripple(Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    private int px(int units) { return Math.round(units * width / (float) DESIGN_WIDTH); }

    private Icon icon(Glyph glyph, int light, int dark, int ink, int w, int h) {
        Icon icon = new Icon(glyph, light, dark, ink);
        icon.setBounds(0, 0, px(w), px(h));
        return icon;
    }

    private abstract static class ArtDrawable extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();

        void tint(int color) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
        }

        void gradient(float x, float y, int first, int last) {
            tint(Color.WHITE);
            paint.setShader(new LinearGradient(0, 0, x, y, first, last, Shader.TileMode.CLAMP));
        }

        void polygon(Canvas canvas, float... xy) {
            path.reset();
            path.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
            path.close();
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(android.graphics.ColorFilter filter) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private final class Artwork extends ArtDrawable {
        @Override public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), px(23));
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int saved = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            float unit = bounds.width() / (float) DESIGN_WIDTH;
            canvas.scale(unit, unit);
            float bottom = bounds.height() / unit;

            gradient(240, 80, 0xff1678bf, 0xff179ae6);
            canvas.drawRect(0, 0, DESIGN_WIDTH, 83, paint);
            tint(0x4277d7fe);
            polygon(canvas, 0, 48, 35, 31, 57, 38, 82, 27, 107, 38, 140, 31, 164, 38,
                    191, 33, 209, 25, 221, 15, 235, 25, 247, 22, 273, 34, 296, 36, 332, 47, 332, 67, 0, 67);
            tint(0xff1777bb);
            polygon(canvas, 0, 57, 34, 48, 66, 52, 99, 43, 126, 45, 152, 42, 181, 37,
                    202, 28, 214, 32, 228, 27, 240, 34, 263, 34, 279, 28, 291, 34, 332, 46, 332, 68, 0, 68);
            tint(0xff09528e);
            path.reset();
            path.moveTo(177, 56);
            path.cubicTo(231, 31, 269, 28, 332, 56);
            path.lineTo(332, 64);
            path.lineTo(177, 64);
            path.close();
            canvas.drawPath(path, paint);
            pine(canvas, 230, 39, 13, 0xff0d578d);
            pine(canvas, 240, 38, 22, 0xff064879);
            pine(canvas, 250, 37, 10, 0xff105d96);
            pine(canvas, 259, 37, 15, 0xff0d5c97);

            gradient(0, bottom, 0xfff2f9ff, 0xffd5edfd);
            canvas.drawRoundRect(0, 47, DESIGN_WIDTH, bottom + 17, 23, 23, paint);
            float wave = bottom - (compact ? 12 : 25);
            tint(0x4068c7f4);
            path.reset();
            path.moveTo(0, wave - 8);
            path.cubicTo(31, wave + 25, 50, wave - 16, 98, wave + 14);
            path.cubicTo(144, wave + 43, 220, wave + 30, 264, wave + 10);
            path.cubicTo(293, wave - 5, 307, wave + 21, 332, wave - 5);
            path.lineTo(332, bottom);
            path.lineTo(0, bottom);
            path.close();
            canvas.drawPath(path, paint);
            tint(0x5870d1f9);
            path.reset();
            path.moveTo(0, wave + 4);
            path.cubicTo(19, wave + 27, 39, wave - 1, 81, wave + 23);
            path.cubicTo(136, wave + 44, 220, wave + 33, 267, wave + 16);
            path.cubicTo(301, wave + 4, 318, wave + 29, 332, wave + 4);
            path.lineTo(332, bottom);
            path.lineTo(0, bottom);
            path.close();
            canvas.drawPath(path, paint);
            gradient(0, bottom, 0xffd3f4ff, 0xffa9edff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2);
            canvas.drawRoundRect(1, 1, DESIGN_WIDTH - 1, bottom - 1, 22, 22, paint);
            canvas.restoreToCount(saved);
        }

        private void pine(Canvas canvas, float x, float ground, float height, int color) {
            tint(color);
            canvas.drawRect(x - .65f, ground - height * .3f, x + .65f, ground, paint);
            polygon(canvas, x, ground - height, x - height * .16f, ground - height * .64f,
                    x - height * .08f, ground - height * .65f, x - height * .23f, ground - height * .38f,
                    x - height * .13f, ground - height * .39f, x - height * .29f, ground - height * .13f,
                    x + height * .29f, ground - height * .13f, x + height * .13f, ground - height * .39f,
                    x + height * .23f, ground - height * .38f, x + height * .08f, ground - height * .65f,
                    x + height * .16f, ground - height * .64f);
        }
    }

    private final class ToggleTrack extends ArtDrawable {
        private boolean checked;

        ToggleTrack() { setBounds(0, 0, px(37), px(18)); }

        @Override public boolean isStateful() { return true; }

        @Override protected boolean onStateChange(int[] state) {
            boolean enabled = false;
            for (int item : state) enabled |= item == android.R.attr.state_checked;
            if (checked == enabled) return false;
            checked = enabled;
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int saved = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 37f, bounds.height() / 18f);
            gradient(0, 18, checked ? 0xff12d1e9 : 0xffb0b7cd,
                    checked ? 0xff008dcb : 0xff7f8ba9);
            canvas.drawRoundRect(0, 0, 37, 18, 9, 9, paint);
            float x = checked != (getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) ? 27.5f : 9.5f;
            tint(0x42304b67);
            canvas.drawCircle(x + .25f, 9.7f, 7.7f, paint);
            gradient(0, 18, Color.WHITE, 0xffedfaff);
            canvas.drawCircle(x, 8.8f, 7.1f, paint);
            canvas.restoreToCount(saved);
        }
    }

    private enum Glyph {
        ROTATE(0xffedddff, 0xffe4c5ff, 0xff7414ac),
        SOUND(0xffffeed7, 0xffffddb0, 0xfff56e0a),
        MUSIC(0xffffdfec, 0xffffc4df, 0xffed096b),
        VIBRATION(0xffe1ffd9, 0xffc1f1bb, 0xff15940c),
        STREAK(0xffffeadb, 0xffffdab9, 0xfff3450e),
        TAP(0xffe7eeff, 0xffcbdcfe, 0xff1643b7),
        ARROW(0xffedddff, 0xffdcccfa, 0xff5b17c4),
        CLOSE(0, 0, 0), CHEVRON(0, 0, 0), GAMEPAD(0, 0, 0);

        final int light, dark, ink;
        Glyph(int light, int dark, int ink) {
            this.light = light;
            this.dark = dark;
            this.ink = ink;
        }
    }

    private static final class Icon extends ArtDrawable {
        private final Glyph glyph;
        private final int light, dark, ink;

        Icon(Glyph glyph, int light, int dark, int ink) {
            this.glyph = glyph;
            this.light = light;
            this.dark = dark;
            this.ink = ink;
        }

        Drawable centered() {
            int w = getBounds().width(), h = getBounds().height();
            return new ArtDrawable() {
                @Override public void draw(Canvas canvas) {
                    Rect bounds = getBounds();
                    int left = bounds.centerX() - w / 2;
                    int top = bounds.centerY() - h / 2;
                    Icon.this.setBounds(left, top, left + w, top + h);
                    Icon.this.draw(canvas);
                }
            };
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int saved = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            if (light != 0) {
                float radius = bounds.height() * .36f;
                gradient(0, bounds.height(), light, dark);
                canvas.drawRoundRect(0, 0, bounds.width(), bounds.height(), radius, radius, paint);
            }
            float size = Math.min(bounds.width(), bounds.height()) * (light == 0 ? 1f : .79f);
            canvas.translate((bounds.width() - size) / 2, (bounds.height() - size) / 2);
            canvas.scale(size / 24, size / 24);
            tint(ink);
            paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            switch (glyph) {
                case CLOSE -> {
                    line(canvas, 5, 5, 19, 19);
                    line(canvas, 19, 5, 5, 19);
                }
                case CHEVRON -> line(canvas, 8, 3, 16, 12, 8, 21);
                case ROTATE -> {
                    phone(canvas, 2, 14);
                    line(canvas, 18, 7, 20, 7, 23, 10, 23, 17, 20, 20, 18, 20);
                    line(canvas, 20, 17, 17, 20, 20, 22);
                    line(canvas, 20, 4, 17, 7, 20, 10);
                }
                case VIBRATION -> {
                    phone(canvas, 6, 18);
                    line(canvas, 3, 6, 2, 8, 3, 12, 2, 16, 3, 18);
                    line(canvas, 21, 6, 22, 8, 21, 12, 22, 16, 21, 18);
                }
                case SOUND -> {
                    polygon(canvas, 1, 8, 6, 8, 12, 3, 13, 4, 13, 20, 12, 21, 6, 16, 1, 16);
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawArc(10, 6, 18, 18, -63, 126, false, paint);
                    canvas.drawArc(8, 2, 23, 22, -55, 110, false, paint);
                }
                case MUSIC -> {
                    polygon(canvas, 7, 4, 21, 1, 21, 16, 18, 17, 18, 6, 10, 8, 10, 20, 7, 21);
                    canvas.drawOval(2, 16, 10, 23, paint);
                    canvas.drawOval(13, 13, 21, 20, paint);
                }
                case STREAK -> {
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawRoundRect(2, 4, 21, 21, 2, 2, paint);
                    line(canvas, 3, 9, 20, 9);
                    line(canvas, 7, 2, 7, 6);
                    line(canvas, 16, 2, 16, 6);
                    tint(dark);
                    canvas.drawCircle(18, 18, 6.2f, paint);
                    tint(ink);
                    path.reset();
                    path.moveTo(18, 11);
                    path.cubicTo(18, 15, 24, 16, 23, 20);
                    path.cubicTo(22, 25, 14, 24, 13, 20);
                    path.cubicTo(12, 17, 16, 17, 16, 15);
                    path.quadTo(18, 19, 18, 11);
                    canvas.drawPath(path, paint);
                    tint(dark);
                    canvas.drawOval(17, 19, 20, 23, paint);
                }
                case TAP -> {
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawArc(2, 1, 13, 12, 130, 231, false, paint);
                    path.reset();
                    path.moveTo(9, 15);
                    path.lineTo(7, 7);
                    path.quadTo(8, 4, 10, 7);
                    path.lineTo(12, 12);
                    path.quadTo(13, 8, 15, 11);
                    path.quadTo(16, 9, 18, 12);
                    path.quadTo(20, 10, 21, 13);
                    path.cubicTo(25, 24, 15, 26, 11, 20);
                    path.lineTo(5, 16);
                    path.quadTo(4, 13, 9, 15);
                    canvas.drawPath(path, paint);
                }
                case ARROW -> polygon(canvas, 12, 1, 21, 11, 16, 11, 16, 22, 8, 22, 8, 11, 3, 11);
                case GAMEPAD -> gamepad(canvas);
            }
            canvas.restoreToCount(saved);
        }

        private void phone(Canvas canvas, int left, int right) {
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRoundRect(left, 2, right, 22, 2, 2, paint);
            line(canvas, left + 1, 5, right - 1, 5);
            line(canvas, left + 1, 18, right - 1, 18);
        }

        private void gamepad(Canvas canvas) {
            path.reset();
            path.moveTo(7, 4);
            path.quadTo(12, 5, 17, 4);
            path.cubicTo(21, 3, 23, 9, 24, 16);
            path.cubicTo(25, 21, 22, 22, 19, 19);
            path.lineTo(16, 16);
            path.lineTo(8, 16);
            path.lineTo(5, 19);
            path.cubicTo(2, 22, -1, 21, 0, 16);
            path.cubicTo(1, 9, 3, 3, 7, 4);
            path.close();
            canvas.drawPath(path, paint);
            tint(0xff7040c8);
            line(canvas, 4.5f, 10.5f, 9.5f, 10.5f);
            line(canvas, 7, 8, 7, 13);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(18, 8, 1, paint);
            canvas.drawCircle(20.5f, 10.5f, 1, paint);
            canvas.drawCircle(18, 13, 1, paint);
            canvas.drawCircle(15.5f, 10.5f, 1, paint);
        }

        private void line(Canvas canvas, float... xy) {
            paint.setStyle(Paint.Style.STROKE);
            path.reset();
            path.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
}
