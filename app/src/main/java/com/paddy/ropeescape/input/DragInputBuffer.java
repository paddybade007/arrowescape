package com.paddy.ropeescape.input;

import android.view.MotionEvent;

/** Hand-off between the UI and GL threads. Keep turns, while folding straight input into one waypoint. */
final class DragInputBuffer {
    private static final int CAPACITY = 128;
    private static final int MASK = CAPACITY - 1;

    static final class Sample {
        int action;
        float x;
        float y;
    }

    private final int[] actions = new int[CAPACITY];
    private final float[] xs = new float[CAPACITY];
    private final float[] ys = new float[CAPACITY];
    private final float toleranceSquared;
    private int head;
    private int size;
    private boolean cancelled;

    DragInputBuffer(float tolerance) {
        toleranceSquared = tolerance * tolerance;
    }

    synchronized void offer(MotionEvent event, int pointer, int action) {
        if (action == MotionEvent.ACTION_MOVE) {
            for (int history = 0; history < event.getHistorySize(); history++) {
                append(action, event.getHistoricalX(pointer, history), event.getHistoricalY(pointer, history));
            }
        }
        append(action, event.getX(pointer), event.getY(pointer));
    }

    synchronized boolean poll(Sample out) {
        if (size == 0) return false;
        out.action = actions[head];
        out.x = xs[head];
        out.y = ys[head];
        head = (head + 1) & MASK;
        size--;
        return true;
    }

    synchronized void cancel() {
        size = 0;
        cancelled = true;
    }

    synchronized boolean takeCancellation() {
        boolean result = cancelled;
        cancelled = false;
        return result;
    }

    synchronized void clear() {
        size = 0;
        cancelled = false;
    }

    private void append(int action, float x, float y) {
        if (action == MotionEvent.ACTION_MOVE && mergeMove(x, y)) return;
        if (size == CAPACITY) {
            int skipped = 0;
            while (skipped < size && actions[(head + skipped) & MASK] != MotionEvent.ACTION_MOVE) skipped++;
            if (skipped == size) {
                cancel();
            } else {
                // Preserve DOWN and UP even if a stalled frame fills the buffer.
                for (int offset = skipped; offset > 0; offset--) {
                    int target = (head + offset) & MASK;
                    int from = (head + offset - 1) & MASK;
                    actions[target] = actions[from];
                    xs[target] = xs[from];
                    ys[target] = ys[from];
                }
                head = (head + 1) & MASK;
                size--;
            }
        }
        int tail = (head + size) & MASK;
        actions[tail] = action;
        xs[tail] = x;
        ys[tail] = y;
        size++;
    }

    private boolean mergeMove(float x, float y) {
        if (size < 2) return false;
        int before = (head + size - 2) & MASK;
        int last = (head + size - 1) & MASK;
        if (actions[last] != MotionEvent.ACTION_MOVE || actions[before] == MotionEvent.ACTION_UP) return false;

        float dx = x - xs[before];
        float dy = y - ys[before];
        float previousX = xs[last] - xs[before];
        float previousY = ys[last] - ys[before];
        float distanceSquared = dx * dx + dy * dy;
        float dot = dx * previousX + dy * previousY;
        float error = dx * previousY - dy * previousX;
        if (dot < 0f || dot > distanceSquared || error * error > toleranceSquared * distanceSquared) return false;

        xs[last] = x;
        ys[last] = y;
        return true;
    }
}
