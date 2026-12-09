package com.paddy.arrowescape;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.util.Random;

final class GameEffects extends View {
    private final boolean celebration;
    private final boolean animate;
    private final Paint particle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] positions = new float[72];
    private final int[] colors = new int[4];
    private ValueAnimator animator;
    private float phase;

    GameEffects(Context context, GameStyle style, boolean celebration, boolean animate) {
        super(context);
        this.celebration = celebration;
        this.animate = animate;
        for (int i = 0; i < colors.length; i++) colors[i] = style.particle(i);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Random random = new Random(2026);
        for (int i = 0; i < positions.length; i++) positions[i] = random.nextFloat();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!animate && celebration) return;
        for (int i = 0; i < positions.length; i += 3) {
            float x = positions[i] * getWidth();
            float y = positions[i + 1];
            float size = 1.5f + 3f * positions[i + 2];
            particle.setColor(colors[(i / 3) % colors.length]);
            if (celebration) {
                float fall = (y + phase) % 1f;
                float edgeFade = Math.min(1f, Math.min(fall, 1f - fall) * 8f);
                particle.setAlpha((int) (205f * edgeFade));
                y = fall * getHeight();
                canvas.drawRect(x, y, x + size * 2, y + size, particle);
            } else {
                double wave = Math.sin((phase + y) * Math.PI * 2);
                particle.setAlpha((int) (22 + 18 * (wave + 1)));
                canvas.drawCircle(x, (y + (float) wave * .022f) * getHeight(), size, particle);
            }
        }
    }

    void setActive(boolean active) {
        if (active && animate && animator == null && isAttachedToWindow()) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(celebration ? 2400 : 9000);
            animator.setInterpolator(new LinearInterpolator());
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.addUpdateListener(value -> {
                phase = (float) value.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else if (!active && animator != null) {
            animator.cancel();
            animator.removeAllUpdateListeners();
            animator = null;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setActive(true);
    }

    @Override protected void onDetachedFromWindow() {
        setActive(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        setActive(visibility == VISIBLE);
    }
}
