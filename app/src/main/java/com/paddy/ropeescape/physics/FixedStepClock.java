package com.paddy.ropeescape.physics;

/** Accumulates display time independently of the simulation step. */
public final class FixedStepClock {
    public static final float STEP_SECONDS = 1f / 60f;
    private static final long STEP_QUANTA = 1_000_000_000L;
    private static final int MAX_STEPS = 4;
    private long lastNanos = Long.MIN_VALUE;
    private long pendingQuanta;

    public int beginFrame(long nowNanos) {
        if (lastNanos == Long.MIN_VALUE || nowNanos < lastNanos) {
            lastNanos = nowNanos;
            pendingQuanta = 0;
            return 0;
        }
        long elapsed = Math.min(nowNanos - lastNanos, STEP_QUANTA);
        lastNanos = nowNanos;
        pendingQuanta = Math.min(pendingQuanta + elapsed * 60L, MAX_STEPS * STEP_QUANTA);
        int steps = (int) (pendingQuanta / STEP_QUANTA);
        pendingQuanta -= steps * STEP_QUANTA;
        return steps;
    }

    public void reset() {
        lastNanos = Long.MIN_VALUE;
        pendingQuanta = 0;
    }
}
