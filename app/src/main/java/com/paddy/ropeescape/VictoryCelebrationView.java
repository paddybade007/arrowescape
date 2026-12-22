package com.paddy.ropeescape;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;

import java.util.Random;

/**
 * Lightweight full-screen celebration overlay rendering confetti bursts,
 * trophy shockwave ring, rotating golden rays, and twinkling sparkles
 * using pre-allocated primitive arrays (zero per-frame allocations).
 */
final class VictoryCelebrationView extends View {
    private static final int CONFETTI_COUNT = 78;
    private static final int SPARKLE_COUNT = 16;
    private static final int RAY_COUNT = 12;
    private static final float MAX_CONFETTI_LIFE = 4.2f;
    private static final float SHOCKWAVE_DURATION = 0.72f;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    // Matches Rope Escape's vibrant rope & victory palette.
    private static final int[] CONFETTI_COLORS = {
            0xFFF472B6, // Hot Pink
            0xFF00B96C, // Emerald Green
            0xFF3B82F6, // Sky Blue
            0xFFFBBF24, // Golden Amber
            0xFFA855F7, // Royal Purple
            0xFF06B6D4, // Cyan
            0xFFF97316, // Tangerine
            0xFF94C92E  // Lime
    };

    private static final int[] SPARKLE_COLORS = {
            0xFFFFE57F,
            0xFFFFFFFF,
            0xFFF4C6FF
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path sparklePath = new Path();
    private final Path rayPath = new Path();

    // Pre-allocated confetti particle arrays.
    private final float[] px = new float[CONFETTI_COUNT];
    private final float[] py = new float[CONFETTI_COUNT];
    private final float[] vx = new float[CONFETTI_COUNT];
    private final float[] vy = new float[CONFETTI_COUNT];
    private final float[] sizeW = new float[CONFETTI_COUNT];
    private final float[] sizeH = new float[CONFETTI_COUNT];
    private final float[] angle = new float[CONFETTI_COUNT];
    private final float[] spin = new float[CONFETTI_COUNT];
    private final float[] flutter = new float[CONFETTI_COUNT];
    private final float[] flutterPhase = new float[CONFETTI_COUNT];
    private final float[] delay = new float[CONFETTI_COUNT];
    private final float[] life = new float[CONFETTI_COUNT];
    private final int[] color = new int[CONFETTI_COUNT];
    private final int[] shape = new int[CONFETTI_COUNT]; // 0=ribbon, 1=square, 2=circle

    // Pre-allocated ambient sparkle positions (relative to card center/width).
    private final float[] spAngle = new float[SPARKLE_COUNT];
    private final float[] spRadiusX = new float[SPARKLE_COUNT];
    private final float[] spRadiusY = new float[SPARKLE_COUNT];
    private final float[] spSize = new float[SPARKLE_COUNT];
    private final float[] spPhase = new float[SPARKLE_COUNT];
    private final float[] spSpeed = new float[SPARKLE_COUNT];
    private final int[] spColor = new int[SPARKLE_COUNT];

    private final float density;
    private float anchorX;
    private float anchorY;
    private float cardCenterY;
    private float spreadX;
    private float spreadY;
    private float maxGlowRadius;

    private ValueAnimator animator;
    private long lastFrameNanos;
    private float elapsed;
    private boolean initialized;
    private boolean confettiDone;
    private boolean started;
    private boolean disposed;

    VictoryCelebrationView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ringPaint.setStyle(Paint.Style.STROKE);
        rayPaint.setStyle(Paint.Style.FILL);
        seedSparkles();
    }

    void setAnchorBounds(float centerX, float trophyCenterY, float cardMidY,
                         float cardWidth, float cardHeight) {
        anchorX = centerX;
        anchorY = trophyCenterY;
        cardCenterY = cardMidY;
        spreadX = Math.max(cardWidth * 0.62f, 120f * density);
        spreadY = Math.max(cardHeight * 0.54f, 160f * density);
        updateGlowShader();
        if (getWidth() > 0 && getHeight() > 0 && !initialized) {
            seedConfetti(getWidth(), getHeight());
            initialized = true;
        }
    }

    void start() {
        if (disposed || started) return;
        started = true;
        elapsed = 0f;
        confettiDone = false;
        lastFrameNanos = System.nanoTime();
        if (getWidth() > 0 && getHeight() > 0 && !initialized) {
            seedConfetti(getWidth(), getHeight());
            initialized = true;
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(4000L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(value -> {
            if (disposed) return;
            long now = System.nanoTime();
            float rawDt = (now - lastFrameNanos) * 1e-9f;
            lastFrameNanos = now;
            float dt = Math.max(0f, Math.min(0.05f, rawDt));
            elapsed += dt;
            if (!confettiDone && getWidth() > 0 && getHeight() > 0) {
                stepConfetti(dt, getHeight());
            }
            invalidate();
        });
        animator.start();
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        started = false;
        if (animator != null) {
            animator.removeAllUpdateListeners();
            animator.cancel();
            animator = null;
        }
        glowPaint.setShader(null);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        if (anchorX == 0f) anchorX = w * 0.5f;
        if (anchorY == 0f) anchorY = h * 0.28f;
        if (cardCenterY == 0f) cardCenterY = h * 0.5f;
        if (spreadX == 0f) spreadX = Math.min(w * 0.45f, 180f * density);
        if (spreadY == 0f) spreadY = Math.min(h * 0.30f, 220f * density);
        updateGlowShader();
        if (!initialized || w != oldw || h != oldh) {
            seedConfetti(w, h);
            initialized = true;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        dispose();
        super.onDetachedFromWindow();
    }

    private void updateGlowShader() {
        maxGlowRadius = Math.max(135f * density, spreadX * 0.92f);
        glowPaint.setShader(new RadialGradient(
                anchorX, anchorY, maxGlowRadius,
                new int[]{0x80FFE27A, 0x38D99BFF, 0x00D99BFF},
                new float[]{0f, 0.46f, 1f},
                Shader.TileMode.CLAMP));
    }

    private void seedSparkles() {
        Random random = new Random(0x524F5045L);
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            // Distribute sparkles cleanly around the card & crown perimeter.
            float baseAngle = TWO_PI * i / SPARKLE_COUNT + (random.nextFloat() - 0.5f) * 0.22f;
            spAngle[i] = baseAngle;
            float ring = i < 6 ? (0.48f + random.nextFloat() * 0.25f) : (0.98f + random.nextFloat() * 0.26f);
            spRadiusX[i] = ring;
            spRadiusY[i] = i < 6 ? (0.34f + random.nextFloat() * 0.16f) : (0.92f + random.nextFloat() * 0.22f);
            spSize[i] = (i % 3 == 0 ? 9.5f : (5.5f + random.nextFloat() * 3.5f)) * density;
            spPhase[i] = random.nextFloat() * TWO_PI;
            spSpeed[i] = 2.0f + random.nextFloat() * 2.1f;
            spColor[i] = SPARKLE_COLORS[i % SPARKLE_COLORS.length];
        }
    }

    private void seedConfetti(int w, int h) {
        Random random = new Random(System.nanoTime());
        float centerX = anchorX > 0f ? anchorX : w * 0.5f;
        float burstY = Math.max(h * 0.22f, anchorY + 24f * density);
        for (int i = 0; i < CONFETTI_COUNT; i++) {
            int group = i % 3;
            if (group == 0) {
                // Left cannon burst arcing across the card.
                px[i] = w * (0.04f + random.nextFloat() * 0.12f);
                py[i] = burstY + (random.nextFloat() - 0.4f) * h * 0.14f;
                vx[i] = (150f + random.nextFloat() * 260f) * density;
                vy[i] = -(220f + random.nextFloat() * 320f) * density;
                delay[i] = random.nextFloat() * 0.26f;
            } else if (group == 1) {
                // Right cannon burst arcing across the card.
                px[i] = w * (0.84f + random.nextFloat() * 0.12f);
                py[i] = burstY + (random.nextFloat() - 0.4f) * h * 0.14f;
                vx[i] = -(150f + random.nextFloat() * 260f) * density;
                vy[i] = -(220f + random.nextFloat() * 320f) * density;
                delay[i] = random.nextFloat() * 0.26f;
            } else {
                // Celebratory crown shower bursting upward from behind the trophy.
                px[i] = centerX + (random.nextFloat() - 0.5f) * 32f * density;
                py[i] = anchorY;
                float a = -((float) Math.PI * (0.14f + random.nextFloat() * 0.72f));
                float spd = (170f + random.nextFloat() * 290f) * density;
                vx[i] = (float) Math.cos(a) * spd;
                vy[i] = (float) Math.sin(a) * spd;
                delay[i] = 0.05f + random.nextFloat() * 0.35f;
            }
            int s = i % 4 == 0 ? 2 : (i % 3 == 0 ? 1 : 0);
            shape[i] = s;
            if (s == 0) {
                sizeW[i] = (8.5f + random.nextFloat() * 4.5f) * density;
                sizeH[i] = (3.8f + random.nextFloat() * 2.2f) * density;
            } else if (s == 1) {
                float sq = (5.5f + random.nextFloat() * 3.5f) * density;
                sizeW[i] = sq;
                sizeH[i] = sq;
            } else {
                float r = (3.0f + random.nextFloat() * 2.4f) * density;
                sizeW[i] = r;
                sizeH[i] = r;
            }
            angle[i] = random.nextFloat() * 360f;
            spin[i] = (random.nextBoolean() ? 1f : -1f) * (120f + random.nextFloat() * 260f);
            flutter[i] = 3.2f + random.nextFloat() * 3.8f;
            flutterPhase[i] = random.nextFloat() * TWO_PI;
            life[i] = 2.6f + random.nextFloat() * 1.4f;
            color[i] = CONFETTI_COLORS[random.nextInt(CONFETTI_COLORS.length)];
        }
    }

    private void stepConfetti(float dt, int height) {
        boolean anyAlive = false;
        float gravity = 520f * density;
        float drag = (float) Math.pow(0.42, dt);
        for (int i = 0; i < CONFETTI_COUNT; i++) {
            float age = elapsed - delay[i];
            if (age < 0f) {
                anyAlive = true;
                continue;
            }
            if (age > life[i] || py[i] > height + 36f * density) continue;
            anyAlive = true;
            vy[i] += gravity * dt;
            vx[i] *= drag;
            float sway = (float) Math.sin(age * flutter[i] + flutterPhase[i]) * 48f * density;
            px[i] += (vx[i] + sway) * dt;
            py[i] += vy[i] * dt;
            angle[i] += spin[i] * dt;
        }
        if (!anyAlive && elapsed > MAX_CONFETTI_LIFE) {
            confettiDone = true;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (disposed || !started) return;
        drawSunburstAndGlow(canvas);
        drawShockwave(canvas);
        drawSparkles(canvas);
        if (!confettiDone) {
            drawConfetti(canvas);
        }
    }

    private void drawSunburstAndGlow(Canvas canvas) {
        float pulse = 0.94f + 0.08f * (float) Math.sin(elapsed * 2.4f);
        float entrance = Math.min(1f, elapsed / 0.45f);
        // Rotating soft golden sunburst behind the trophy crown.
        float rayRadius = maxGlowRadius * 0.98f * pulse * (0.4f + 0.6f * entrance);
        canvas.save();
        canvas.translate(anchorX, anchorY);
        canvas.rotate(elapsed * 14f);
        int rayAlpha = Math.round(52f * entrance);
        rayPaint.setColor((rayAlpha << 24) | 0xFFE380);
        float halfAngle = (float) (Math.PI / (RAY_COUNT * 2.2));
        float dx = (float) Math.sin(halfAngle) * rayRadius;
        float dy = -(float) Math.cos(halfAngle) * rayRadius;
        rayPath.reset();
        rayPath.moveTo(0f, 0f);
        rayPath.lineTo(-dx, dy);
        rayPath.lineTo(dx, dy);
        rayPath.close();
        float stepDeg = 360f / RAY_COUNT;
        for (int i = 0; i < RAY_COUNT; i++) {
            canvas.drawPath(rayPath, rayPaint);
            canvas.rotate(stepDeg);
        }
        canvas.restore();

        // Warm radial halo around the trophy medallion.
        glowPaint.setAlpha(Math.round(255f * entrance * (0.86f + 0.14f * (float) Math.sin(elapsed * 2.8f))));
        canvas.save();
        canvas.translate(anchorX, anchorY);
        canvas.scale(pulse, pulse);
        canvas.translate(-anchorX, -anchorY);
        canvas.drawCircle(anchorX, anchorY, maxGlowRadius, glowPaint);
        canvas.restore();
    }

    private void drawShockwave(Canvas canvas) {
        float t = (elapsed - 0.08f) / SHOCKWAVE_DURATION;
        if (t <= 0f || t >= 1f) return;
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        float r = (34f + 132f * ease) * density;
        int alpha = Math.round(185f * (1f - t));
        ringPaint.setColor((alpha << 24) | 0xFFE27A);
        ringPaint.setStrokeWidth((5.5f * (1f - t) + 1f) * density);
        canvas.drawCircle(anchorX, anchorY, r, ringPaint);
    }

    private void drawSparkles(Canvas canvas) {
        float appear = Math.min(1f, Math.max(0f, (elapsed - 0.16f) / 0.35f));
        if (appear <= 0f) return;
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            float wave = 0.5f + 0.5f * (float) Math.sin(elapsed * spSpeed[i] + spPhase[i]);
            float scale = (0.35f + 0.75f * wave) * appear;
            int alpha = Math.round((85f + 170f * wave) * appear);
            float centerX;
            float centerY;
            if (i < 6) {
                centerX = anchorX + (float) Math.cos(spAngle[i]) * spreadX * 0.52f * spRadiusX[i];
                centerY = anchorY + (float) Math.sin(spAngle[i]) * spreadY * 0.36f * spRadiusY[i];
            } else {
                centerX = anchorX + (float) Math.cos(spAngle[i]) * spreadX * spRadiusX[i];
                centerY = cardCenterY + (float) Math.sin(spAngle[i]) * spreadY * spRadiusY[i];
            }
            float s = spSize[i] * scale;
            float inner = s * 0.24f;
            sparklePath.reset();
            sparklePath.moveTo(centerX, centerY - s);
            sparklePath.lineTo(centerX + inner, centerY - inner);
            sparklePath.lineTo(centerX + s, centerY);
            sparklePath.lineTo(centerX + inner, centerY + inner);
            sparklePath.lineTo(centerX, centerY + s);
            sparklePath.lineTo(centerX - inner, centerY + inner);
            sparklePath.lineTo(centerX - s, centerY);
            sparklePath.lineTo(centerX - inner, centerY - inner);
            sparklePath.close();
            paint.setColor((alpha << 24) | (spColor[i] & 0x00FFFFFF));
            canvas.drawPath(sparklePath, paint);
        }
    }

    private void drawConfetti(Canvas canvas) {
        int height = getHeight();
        for (int i = 0; i < CONFETTI_COUNT; i++) {
            float age = elapsed - delay[i];
            if (age < 0f || age > life[i] || py[i] > height + 36f * density) continue;
            float fade = age > life[i] * 0.68f
                    ? Math.max(0f, 1f - (age - life[i] * 0.68f) / (life[i] * 0.32f))
                    : 1f;
            int alpha = Math.round(255f * fade);
            paint.setColor((alpha << 24) | (color[i] & 0x00FFFFFF));

            canvas.save();
            canvas.translate(px[i], py[i]);
            canvas.rotate(angle[i]);
            float flip = Math.max(0.22f, Math.abs((float) Math.cos(age * flutter[i] * 1.1f + flutterPhase[i])));
            int s = shape[i];
            if (s == 0) {
                float hw = sizeW[i] * 0.5f;
                float hh = sizeH[i] * 0.5f * flip;
                rect.set(-hw, -hh, hw, hh);
                canvas.drawRoundRect(rect, hh, hh, paint);
            } else if (s == 1) {
                float hw = sizeW[i] * 0.5f;
                float hh = sizeH[i] * 0.5f * flip;
                rect.set(-hw, -hh, hw, hh);
                canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, paint);
            } else {
                canvas.drawCircle(0f, 0f, sizeW[i], paint);
            }
            canvas.restore();
        }
    }
}
