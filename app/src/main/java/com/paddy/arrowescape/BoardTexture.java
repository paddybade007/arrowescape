package com.paddy.arrowescape;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.Random;

/** Subtle procedural details cached in board coordinates. */
final class BoardTexture {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path grain = new Path();
    private final Path accents = new Path();
    private final float[] stars = new float[88];

    void configure(RectF bounds) {
        grain.rewind();
        accents.rewind();
        float width = bounds.width(), height = bounds.height();
        Random random = new Random(708);
        for (int i = 1; i < 58; i++) {
            float y = bounds.top + height * i / 58f;
            float wave = height * (.008f + random.nextFloat() * .013f);
            Path path = i % 9 == 0 ? accents : grain;
            path.moveTo(bounds.left, y);
            path.cubicTo(bounds.left + width * .26f, y - wave, bounds.left + width * .72f,
                    y + wave, bounds.right, y + wave * .15f);
        }
        for (int i = 0; i < stars.length; i += 2) {
            stars[i] = bounds.left + random.nextFloat() * width;
            stars[i + 1] = bounds.top + random.nextFloat() * height;
        }
    }

    void draw(Canvas canvas, GameStyle.Texture type, float unit) {
        paint.setStrokeCap(Paint.Cap.ROUND);
        switch (type) {
            case WOOD:
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(unit * .045f);
                paint.setColor(0x1665321b);
                canvas.drawPath(grain, paint);
                paint.setStrokeWidth(unit * .075f);
                paint.setColor(0x205e311c);
                canvas.drawPath(accents, paint);
                break;
            case STARS:
                paint.setStrokeWidth(unit * .07f);
                paint.setColor(0x48c8b8ff);
                canvas.drawPoints(stars, paint);
                break;
            case FROST:
                paint.setStrokeWidth(unit * .14f);
                paint.setColor(0x478ac6e9);
                canvas.drawPoints(stars, paint);
                break;
            default:
                break;
        }
    }
}
