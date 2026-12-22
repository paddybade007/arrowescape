package com.paddy.ropeescape.input;

import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.paddy.ropeescape.game.Anchor;
import com.paddy.ropeescape.game.BoardSlot;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.gfx.GameRenderer;
import com.paddy.ropeescape.physics.Vector3;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

public class TouchController implements View.OnTouchListener {
    private static final long INPUT_BUDGET_NS = 3_500_000L;
    private static final int MAX_PATH_STEPS_PER_SLICE = 6;

    private final GameRenderer renderer;
    private final GLSurfaceView surface;
    private final BooleanSupplier hapticsEnabled;
    private final Runnable hapticFeedback = this::triggerHaptic;
    private final Runnable cancelInput = this::cancelPendingGesture;
    private final DragInputBuffer pendingInput;
    private final float touchSlopSquared;
    private final DragInputBuffer.Sample sample = new DragInputBuffer.Sample();
    private boolean hasSample;
    private LevelManager levelManager;

    private Anchor activeAnchor;
    private float dragStartX;
    private float dragStartY;
    private float previousSpan;
    private float previousFocusX;
    private float previousFocusY;
    private int pointerId = MotionEvent.INVALID_POINTER_ID;
    private final float[] projection = new float[16];
    private final float[] inverse = new float[16];
    private final float[] clip = new float[4];
    private final float[] near = new float[4];
    private final float[] far = new float[4];
    private boolean projectionValid;
    private final Vector3 grabOffset = new Vector3();
    private final Vector3 boardPosition = new Vector3();
    private final Vector3 hitPosition = new Vector3();

    public TouchController(GLSurfaceView surface, GameRenderer renderer, BooleanSupplier hapticsEnabled) {
        this.surface = surface;
        this.renderer = renderer;
        this.hapticsEnabled = hapticsEnabled;
        int touchSlop = ViewConfiguration.get(surface.getContext()).getScaledTouchSlop();
        touchSlopSquared = (float) touchSlop * touchSlop;
        pendingInput = new DragInputBuffer(2f * surface.getResources().getDisplayMetrics().density);
        renderer.setInputFrameCallback(this::processInput);
    }

    public void setLevelManager(LevelManager levelManager) {
        this.levelManager = levelManager;
    }

    public void resetDrag() {
        pendingInput.clear();
        hasSample = false;
        activeAnchor = null;
    }

    public void cancelDrag() {
        if (levelManager != null) levelManager.cancelDraggedAnchor();
        resetDrag();
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) pointerId = event.getPointerId(0);
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            // Once a second finger lands, suppress dragging until a fresh single touch.
            pointerId = MotionEvent.INVALID_POINTER_ID;
            previousSpan = 0f;
            pendingInput.cancel();
            surface.queueEvent(cancelInput);
            if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 2) {
                trackPinch(event);
            }
            surface.requestRender();
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            previousSpan = 0f;
            return true;
        }
        if (pointerId == MotionEvent.INVALID_POINTER_ID) {
            if (action == MotionEvent.ACTION_MOVE && event.getPointerCount() == 2) trackPinch(event);
            return true;
        }
        int index = event.findPointerIndex(pointerId);
        if (index < 0) return true;
        pendingInput.offer(event, index, action);
        if (action == MotionEvent.ACTION_UP) pointerId = MotionEvent.INVALID_POINTER_ID;
        surface.requestRender();
        return true;
    }

    private void trackPinch(MotionEvent event) {
        float x = (event.getX(0) + event.getX(1)) * 0.5f;
        float y = (event.getY(0) + event.getY(1)) * 0.5f;
        float span = Math.max(1f, (float) Math.hypot(event.getX(1) - event.getX(0),
                event.getY(1) - event.getY(0)));
        if (previousSpan > 0f) {
            float factor = span / previousSpan;
            float fromX = previousFocusX;
            float fromY = previousFocusY;
            surface.queueEvent(() -> renderer.pinchZoom(factor, fromX, fromY, x, y));
            surface.requestRender();
        }
        previousSpan = span;
        previousFocusX = x;
        previousFocusY = y;
    }

    private void cancelPendingGesture() {
        if (!pendingInput.takeCancellation()) return;
        if (levelManager != null) levelManager.cancelDraggedAnchor();
        hasSample = false;
        activeAnchor = null;
    }

    private void processInput() {
        cancelPendingGesture();
        if (!hasSample && !pendingInput.poll(sample)) return;
        if (!Arrays.equals(projection, renderer.vpMatrix)) {
            System.arraycopy(renderer.vpMatrix, 0, projection, 0, projection.length);
            projectionValid = Matrix.invertM(inverse, 0, projection, 0);
        }

        long deadline = System.nanoTime() + INPUT_BUDGET_NS;
        do {
            hasSample = !handleTouch();
        } while (System.nanoTime() < deadline && (hasSample || pendingInput.poll(sample)));
    }

    private boolean handleTouch() {
        if (levelManager == null || !levelManager.isLevelActive()) {
            activeAnchor = null;
            return true;
        }
        if (activeAnchor != null && levelManager.getDraggedAnchor() != activeAnchor) activeAnchor = null;
        int action = sample.action;
        if (action == MotionEvent.ACTION_DOWN && levelManager.getDraggedAnchor() != null) return true;

        float gripHeight = levelManager.getSlotRadius() * 0.35f;
        if (action == MotionEvent.ACTION_DOWN) {
            if (!unprojectTouch(sample.x, sample.y, gripHeight, hitPosition)) return true;
            Anchor candidate = levelManager.findHitAnchor(hitPosition);
            if (candidate == null) return true;
            grabOffset.set(candidate.worldPos.x - hitPosition.x, candidate.worldPos.y - hitPosition.y, 0f);
            levelManager.setDraggedAnchor(candidate);
            if (levelManager.getDraggedAnchor() == candidate) {
                activeAnchor = candidate;
                dragStartX = sample.x;
                dragStartY = sample.y;
                surface.post(hapticFeedback);
            }
        } else if (activeAnchor != null) {
            // Project movement on the lifted grip plane so the peg stays under the finger.
            if (!unprojectTouch(sample.x, sample.y, activeAnchor.worldPos.z + gripHeight, boardPosition)) {
                if (action == MotionEvent.ACTION_UP) {
                    levelManager.returnDraggedAnchor();
                    activeAnchor = null;
                }
                return true;
            }
            float dragX = sample.x - dragStartX;
            float dragY = sample.y - dragStartY;
            if (dragX * dragX + dragY * dragY >= touchSlopSquared) {
                levelManager.startFirstMove();
            }
            boardPosition.add(grabOffset);
            boardPosition.z = 0f;
            if (!levelManager.advanceDraggedAnchor(boardPosition.x, boardPosition.y, MAX_PATH_STEPS_PER_SLICE)) {
                return false;
            }
            BoardSlot nearest = levelManager.findNearestSlot(boardPosition, levelManager.getSlotRadius() * 1.55f);
            if (action == MotionEvent.ACTION_MOVE) {
                levelManager.setHighlightedSlot(nearest, levelManager.canDropDraggedAnchor(nearest));
            } else {
                BoardSlot origin = activeAnchor.currentSlot;
                if (levelManager.animateDraggedAnchorDrop(nearest) && nearest != origin) surface.post(hapticFeedback);
                activeAnchor = null;
            }
        }
        return true;
    }

    private boolean unprojectTouch(float touchX, float touchY, float planeZ, Vector3 out) {
        float width = renderer.viewportWidth;
        float height = renderer.viewportHeight;
        if (width <= 0f || height <= 0f || !projectionValid) return false;

        clip[0] = 2f * touchX / width - 1f;
        clip[1] = 1f - 2f * touchY / height;
        clip[3] = 1f;
        clip[2] = -1f;
        Matrix.multiplyMV(near, 0, inverse, 0, clip, 0);
        clip[2] = 1f;
        Matrix.multiplyMV(far, 0, inverse, 0, clip, 0);
        if (Math.abs(near[3]) < 1e-6f || Math.abs(far[3]) < 1e-6f) return false;

        float nearX = near[0] / near[3], nearY = near[1] / near[3], nearZ = near[2] / near[3];
        float dx = far[0] / far[3] - nearX, dy = far[1] / far[3] - nearY;
        float dz = far[2] / far[3] - nearZ;
        if (Math.abs(dz) < 1e-6f) return false;
        float t = (planeZ - nearZ) / dz;
        out.set(nearX + dx * t, nearY + dy * t, planeZ);
        return true;
    }

    private void triggerHaptic() {
        if (hapticsEnabled.getAsBoolean()) surface.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
    }
}
