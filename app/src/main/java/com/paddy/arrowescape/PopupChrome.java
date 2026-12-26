package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

final class PopupChrome {
    static final int WHITE = 0xfff6f2ff;
    static final int MUTED = 0xffd0c9e9;
    static final int GOLD = 0xffffd46c;
    static final int CYAN = 0xff45edfc;
    static final int VIOLET = 0xffa859ea;

    private PopupChrome() {}

    static Drawable surface(MainActivity app, int radius, int edge, int fill) {
        return NeonGameChrome.panel(app, radius, edge, fill, !app.reducedEffects && !app.highContrast);
    }

    static Drawable action(MainActivity app, int radius, int edge, int fill) {
        return new RippleDrawable(ColorStateList.valueOf(0x48ffffff),
                surface(app, radius, edge, fill), null);
    }

    static Drawable primary(MainActivity app, int radius, int start, int middle, int end) {
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{start, middle, end});
        gradient.setCornerRadius(app.dp(radius));
        gradient.setStroke(app.dp(1), ArrowColorProvider.blend(end, Color.WHITE, .27f));
        return new RippleDrawable(ColorStateList.valueOf(0x4dffffff), gradient, null);
    }

    static void show(MainActivity app, Dialog dialog, View shell, int maxWidth, int maxHeight, float dim) {
        dialog.setContentView(shell);
        if (!dialog.isShowing()) dialog.show();
        Window window = dialog.getWindow();
        if (window == null) return;
        android.content.res.Configuration config = app.getResources().getConfiguration();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(dim);
        window.setLayout(app.dp(Math.min(maxWidth, Math.max(1, config.screenWidthDp - 14))),
                app.dp(Math.min(maxHeight, Math.max(1, config.screenHeightDp - 18))));
    }

    static final class Accent extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wave = new Path();
        private final int color;
        private final boolean effects;
        private Shader glow;

        Accent(MainActivity app, int color) {
            super(app);
            this.color = color;
            effects = !app.reducedEffects && !app.highContrast;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
            if (!effects || w <= 0 || h <= 0) return;
            glow = new RadialGradient(w * .54f, h, w * .44f,
                    (color & 0x00ffffff) | 0x99000000, color & 0x00ffffff, Shader.TileMode.CLAMP);
            wave.reset();
            wave.moveTo(0, h * .85f);
            wave.cubicTo(w * .28f, h * 1.20f, w * .52f, h * .38f, w * .73f, h * .53f);
            wave.quadTo(w * .88f, h * .52f, w, h * .89f);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (glow == null) return;
            paint.setColor(Color.WHITE);
            paint.setShader(glow);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(getResources().getDisplayMetrics().density * 1.5f);
            paint.setColor((color & 0x00ffffff) | 0xa4000000);
            canvas.drawPath(wave, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
}
