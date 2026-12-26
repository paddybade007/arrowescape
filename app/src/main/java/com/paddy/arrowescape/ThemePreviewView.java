package com.paddy.arrowescape;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

final class ThemePreviewView extends View {
    private static final int[][] ROUTES = {
            {0, 0, 0, 2, 2, 2, 2, 1, 3, 1},
            {4, 0, 6, 0, 6, 1, 5, 1, 5, 2},
            {1, 4, 1, 3, 3, 3, 3, 4, 6, 4},
            {4, 2, 4, 3, 5, 3, 6, 3}
    };
    private final GameStyle style;
    private final boolean highContrast;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final BoardTexture texture = new BoardTexture();
    private final Path[] paths = new Path[ROUTES.length];
    private final Shader[] shaders = new Shader[ROUTES.length];
    private final int[] colors = new int[ROUTES.length];
    private ThemeManager.Selection settings;
    private float unit, left, top;
    private boolean gloss;

    ThemePreviewView(Context context, GameStyle style, boolean highContrast) {
        super(context);
        this.style = style;
        this.highContrast = highContrast;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        for (int i = 0; i < paths.length; i++) {
            paths[i] = new Path();
        }
    }

    void preview(ThemeManager.Selection settings) {
        this.settings = settings;
        updateColors();
        invalidate();
    }

    private void updateColors() {
        if (settings == null) return;
        int board = style.boardSurface(settings.boardStyle());
        gloss = settings.effects() && !highContrast && !ArrowColorProvider.isLight(board);
        for (int i = 0; i < colors.length; i++) {
            int color = ArrowColorProvider.resolve(style, settings.mode(), settings.customColor(), board, i, highContrast);
            colors[i] = color;
            shaders[i] = unit > 0f && settings.gradient() && settings.effects() && !highContrast
                    ? new LinearGradient(0, 0, getWidth(), getHeight(), color,
                        ArrowColorProvider.gradientEnd(color, board), Shader.TileMode.CLAMP) : null;
        }
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        bounds.set(0, 0, width, height);
        unit = Math.min(width / 8f, height / 5.7f);
        left = width * .5f - 3f * unit;
        top = height * .5f - 2f * unit;
        texture.configure(bounds);
        for (int i = 0; i < paths.length; i++) {
            int[] route = ROUTES[i];
            Path path = paths[i];
            path.rewind();
            path.moveTo(x(route[0]), y(route[1]));
            for (int j = 2; j < route.length; j += 2) path.lineTo(x(route[j]), y(route[j + 1]));
            int end = route.length - 2;
            float dx = Integer.signum(route[end] - route[end - 2]);
            float dy = Integer.signum(route[end + 1] - route[end - 1]);
            float x = x(route[end]), y = y(route[end + 1]);
            path.moveTo(x - (dx + dy) * unit * .31f, y - (dy - dx) * unit * .31f);
            path.lineTo(x, y);
            path.lineTo(x - (dx - dy) * unit * .31f, y - (dy + dx) * unit * .31f);
        }
        updateColors();
    }

    private float x(int column) { return left + column * unit; }
    private float y(int row) { return top + row * unit; }

    @Override protected void onDraw(Canvas canvas) {
        if (settings == null || unit <= 0) return;
        canvas.drawColor(style.boardSurface(settings.boardStyle()));
        if (settings.effects() && !highContrast && settings.boardStyle() == 0) {
            texture.draw(canvas, style.texture, unit);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(style.gridDot(settings.boardStyle()));
        for (int row = 0; row <= 4; row++) {
            for (int column = 0; column <= 6; column++) {
                canvas.drawCircle(x(column), y(row), unit * GameStyle.DOT_DIAMETER / 2f, paint);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < paths.length; i++) {
            float width = unit * .23f;
            paint.setStrokeWidth(width);
            if (gloss) {
                paint.setColor(ArrowColorProvider.blend(colors[i], 0xff14102b, .28f));
                canvas.drawPath(paths[i], paint);
                paint.setStrokeWidth(width * .76f);
            }
            paint.setColor(colors[i]);
            paint.setShader(shaders[i]);
            canvas.drawPath(paths[i], paint);
            paint.setShader(null);
            if (gloss) {
                paint.setColor(ArrowColorProvider.blend(colors[i], 0xffffffff, .40f));
                paint.setStrokeWidth(width * .13f);
                canvas.drawPath(paths[i], paint);
            }
        }
    }
}
