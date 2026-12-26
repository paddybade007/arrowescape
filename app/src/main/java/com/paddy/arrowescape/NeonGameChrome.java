package com.paddy.arrowescape;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;

final class NeonGameChrome {
    static final int VIOLET = 0xffb66cff;
    static final int CYAN = 0xff39ecfa;
    static final int GOLD = 0xffffc945;
    static final int WHITE = 0xfff8f4ff;
    static final int PINK = 0xffff4eaa;

    private NeonGameChrome() {}

    static Drawable backdrop() {
        return gradient(0, 0xff241545, 0xff110d29, 0xff0d1029, 0xff26113e);
    }

    static Drawable panel(MainActivity app, int radius, int edge, int fill, boolean effects) {
        int shapeRadius = app.dp(radius);
        int borderWidth = Math.max(1, app.dp(effects ? 2 : 1));
        GradientDrawable glow = gradient(shapeRadius,
                ArrowColorProvider.blend(fill, edge, .83f), ArrowColorProvider.blend(fill, edge, .35f),
                ArrowColorProvider.blend(fill, edge, .76f));
        GradientDrawable face = gradient(shapeRadius - borderWidth,
                ArrowColorProvider.blend(fill, edge, effects ? .20f : .08f), fill, fill,
                ArrowColorProvider.blend(fill, edge, effects ? .14f : .05f));
        face.setStroke(Math.max(1, app.dp(1)), ArrowColorProvider.blend(edge, WHITE, effects ? .34f : 0f));
        LayerDrawable layers = new LayerDrawable(new Drawable[]{glow, face});
        layers.setLayerInset(1, borderWidth, borderWidth, borderWidth, borderWidth);
        return layers;
    }

    static Drawable meter(MainActivity app) {
        int radius = app.dp(6);
        GradientDrawable track = gradient(radius, 0xff25164d, 0xff4f2b77);
        track.setStroke(Math.max(1, app.dp(1)), 0xff8862be);
        Drawable progress = new ClipDrawable(gradient(radius, 0xffa4ffff, CYAN, 0xff009ef0),
                Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{track, progress});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        return layers;
    }

    static Drawable horizon() {
        return new Horizon();
    }

    private static GradientDrawable gradient(int radius, int... stops) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, stops);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static final class Horizon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Shader sky = new LinearGradient(0, 0, 0, 64,
                new int[]{0xff201742, 0xff4c2482, 0xffb346af, 0xfff88bcf, 0xff2b1c59},
                new float[]{0f, .28f, .63f, .80f, 1f}, Shader.TileMode.CLAMP);
        private final Shader leaves = new LinearGradient(0, 2, 0, 55,
                0xff9be354, 0xff0b525a, Shader.TileMode.CLAMP);

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 360f, bounds.height() / 64f);
            paint.setColor(0xffffffff);
            paint.setShader(sky);
            canvas.drawRect(0, 0, 360, 64, paint);
            paint.setShader(null);

            path.reset();
            path.moveTo(0, 31);
            path.cubicTo(42, 24, 69, 58, 116, 39);
            path.quadTo(128, 30, 140, 37);
            path.cubicTo(187, 58, 192, 57, 229, 37);
            path.cubicTo(249, 23, 266, 51, 298, 35);
            path.lineTo(360, 25);
            path.lineTo(360, 64);
            path.lineTo(0, 64);
            path.close();
            paint.setColor(0xff252650);
            canvas.drawPath(path, paint);

            path.reset();
            path.moveTo(0, 38);
            path.cubicTo(42, 47, 53, 57, 110, 55);
            path.cubicTo(179, 55, 257, 63, 306, 39);
            path.quadTo(339, 27, 360, 32);
            path.lineTo(360, 64);
            path.lineTo(0, 64);
            path.close();
            paint.setColor(0xff121a3b);
            canvas.drawPath(path, paint);
            for (int side = 0; side < 2; side++) {
                canvas.save();
                if (side == 1) {
                    canvas.translate(360, 0);
                    canvas.scale(-1, 1);
                }
                paint.setColor(0xffffffff);
                paint.setShader(leaves);
                for (int i = 0; i < 4; i++) {
                    path.reset();
                    path.moveTo(-4, 34 + i * 8);
                    path.quadTo(2, 10 + i * 10, 19 + i * 4, 4 + i * 12);
                    path.quadTo(14 + i * 3, 27 + i * 9, -4, 42 + i * 7);
                    canvas.drawPath(path, paint);
                }
                paint.setShader(null);
                canvas.restore();
            }
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
