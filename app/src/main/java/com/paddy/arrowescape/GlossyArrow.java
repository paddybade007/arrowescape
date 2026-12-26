package com.paddy.arrowescape;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

final class GlossyArrow {
    static final float BODY_WIDTH = .36f;
    static final float CORNER_RADIUS = .27f;

    record Colors(int shade, int rim, int main, int litEdge, int highlight, int glow) {
        static Colors from(int color, int board) {
            boolean lightBoard = ArrowColorProvider.isLight(board);
            return new Colors(
                    lightBoard ? 0x26121836 : 0x88030818,
                    ArrowColorProvider.blend(color, 0xff14102e, .30f),
                    color,
                    ArrowColorProvider.blend(color, 0xffffffff, .48f),
                    ArrowColorProvider.blend(color, 0xffffffff, .27f),
                    (color & 0xffffff) | (lightBoard ? 0x12000000 : 0x32000000));
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tip = new Path();

    GlossyArrow() {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void draw(Canvas canvas, Path body, float x, float y, int dx, int dy, float cell,
              float width, Colors colors, int impact) {
        buildTip(x, y, dx, dy, cell);
        layer(canvas, body, x, y, 0f, cell * .031f, width * 1.10f, 1.03f, colors.shade());
        layer(canvas, body, x, y, 0f, 0f, width * 1.22f, 1.11f, colors.glow());
        layer(canvas, body, x, y, 0f, 0f, width, 1f, colors.rim());

        // Offset the color layers in screen space so the light stays above and left of every bend.
        layer(canvas, body, x, y, -width * .024f, -width * .046f,
                width * .91f, .96f, colors.litEdge());
        layer(canvas, body, x, y, width * .012f, width * .034f,
                width * .81f, .84f, colors.main());

        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(colors.highlight());
        paint.setStrokeWidth(width * .40f);
        canvas.save();
        canvas.translate(-width * .065f, -width * .09f);
        canvas.drawPath(body, paint);
        drawTip(canvas, x, y, .59f);
        canvas.restore();

        if (impact != 0) layer(canvas, body, x, y, 0f, 0f, width * .82f, .87f, impact);
    }

    private void layer(Canvas canvas, Path body, float x, float y, float shiftX, float shiftY,
                       float width, float tipScale, int color) {
        canvas.save();
        canvas.translate(shiftX, shiftY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawPath(body, paint);
        drawTip(canvas, x, y, tipScale);
        canvas.restore();
    }

    private void drawTip(Canvas canvas, float x, float y, float scale) {
        canvas.scale(scale, scale, x, y);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(tip, paint);
    }

    private void buildTip(float x, float y, int dx, int dy, float cell) {
        float wing = cell * .30f;
        float back = cell * .12f;
        float length = cell * .39f;
        float sideX = -dy * wing;
        float sideY = dx * wing;
        float backX = x - dx * back;
        float backY = y - dy * back;
        float tipX = x + dx * length;
        float tipY = y + dy * length;

        tip.rewind();
        tip.moveTo(backX + sideX * .75f, backY + sideY * .75f);
        tip.quadTo(backX + sideX * 1.20f, backY + sideY * 1.20f,
                backX + dx * length * .22f + sideX * .89f, backY + dy * length * .22f + sideY * .89f);
        tip.lineTo(tipX - dx * length * .13f + sideX * .16f, tipY - dy * length * .13f + sideY * .16f);
        tip.quadTo(tipX + dx * length * .07f, tipY + dy * length * .07f,
                tipX - dx * length * .13f - sideX * .16f, tipY - dy * length * .13f - sideY * .16f);
        tip.lineTo(backX + dx * length * .22f - sideX * .89f, backY + dy * length * .22f - sideY * .89f);
        tip.quadTo(backX - sideX * 1.20f, backY - sideY * 1.20f,
                backX - sideX * .75f, backY - sideY * .75f);
        tip.close();
    }
}
