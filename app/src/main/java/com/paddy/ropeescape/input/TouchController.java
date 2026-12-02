package com.paddy.ropeescape.input;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.MotionEvent;
import android.view.View;

import com.paddy.ropeescape.game.Anchor;
import com.paddy.ropeescape.game.BoardSlot;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.gfx.GameRenderer;
import com.paddy.ropeescape.physics.Vector3;

public class TouchController implements View.OnTouchListener {
    private final GameRenderer renderer;
    private LevelManager levelManager;

    private Anchor activeAnchor = null;
    private BoardSlot startSlot = null;
    private final Vector3 grabOffset = new Vector3();
    private Vibrator vibrator;

    public TouchController(Context context, GameRenderer renderer) {
        this.renderer = renderer;
        try {
            this.vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Exception ignored) {}
    }

    public void setLevelManager(LevelManager levelManager) {
        this.levelManager = levelManager;
    }

    public void resetDrag() {
        activeAnchor = null;
        startSlot = null;
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        int action = event.getActionMasked();
        float touchX = event.getX();
        float touchY = event.getY();
        GLSurfaceView surface = (GLSurfaceView) v;
        surface.queueEvent(() -> handleTouch(action, touchX, touchY, surface));
        return true;
    }

    private void handleTouch(int action, float touchX, float touchY, View surface) {
        if (levelManager == null || !levelManager.isLevelActive()) return;

        Vector3 boardPos = unprojectTouch(touchX, touchY, 0f);

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                Vector3 anchorPlane = unprojectTouch(touchX, touchY, levelManager.getSlotRadius() * 0.35f);
                activeAnchor = levelManager.findHitAnchor(anchorPlane);
                if (activeAnchor != null && !activeAnchor.isFixed()) {
                    startSlot = activeAnchor.currentSlot;
                    grabOffset.set(activeAnchor.worldPos).sub(boardPos);
                    levelManager.setDraggedAnchor(activeAnchor);
                    surface.post(this::triggerHaptic);
                }
                break;

            case MotionEvent.ACTION_MOVE:
                if (activeAnchor != null) {
                    Vector3 intended = boardPos.add(grabOffset);
                    Vector3 nextPosition = Vector3.lerp(activeAnchor.worldPos, intended, 0.96f);
                    nextPosition.z = activeAnchor.worldPos.z;
                    levelManager.limitDrag(activeAnchor, nextPosition);
                    activeAnchor.worldPos.set(nextPosition);
                    levelManager.recordDragPosition();

                    BoardSlot nearest = findDropSlot(intended);
                    levelManager.setHighlightedSlot(nearest, isDropAllowed(nearest));
                }
                break;

            case MotionEvent.ACTION_UP:
                if (activeAnchor != null) {
                    BoardSlot targetSlot = findDropSlot(boardPos.add(grabOffset));
                    if (isDropAllowed(targetSlot)) {
                        if (targetSlot != startSlot) {
                            activeAnchor.setSlot(targetSlot);
                            levelManager.registerMoveMade(activeAnchor);
                            surface.post(this::triggerHaptic);
                        } else {
                            activeAnchor.setSlot(startSlot);
                            levelManager.commitFoldsAtStartSlot(activeAnchor);
                        }
                    } else {
                        // Snap back to start slot if invalid
                        activeAnchor.setSlot(startSlot);
                    }

                    activeAnchor.lifted = false;
                    levelManager.setDraggedAnchor(null);
                    levelManager.setHighlightedSlot(null, false);
                    resetDrag();
                }
                break;

            case MotionEvent.ACTION_CANCEL:
                if (activeAnchor != null) {
                    if (startSlot != null) {
                        activeAnchor.setSlot(startSlot);
                    }
                    activeAnchor.lifted = false;
                    levelManager.setDraggedAnchor(null);
                    levelManager.setHighlightedSlot(null, false);
                    resetDrag();
                }
                break;
        }
    }

    private BoardSlot findDropSlot(Vector3 intended) {
        return levelManager.findNearestSlot(intended, levelManager.getSlotRadius() * 1.55f);
    }

    private boolean isDropAllowed(BoardSlot slot) {
        return slot != null && (slot == startSlot || !slot.isOccupied)
                && levelManager.canReach(activeAnchor, slot.worldPos);
    }

    private Vector3 unprojectTouch(float touchX, float touchY, float planeZ) {
        int width = (int) renderer.viewportWidth;
        int height = (int) renderer.viewportHeight;
        if (width <= 0 || height <= 0) return new Vector3(0, 0, 0);

        float winY = height - touchY;

        float[] invertedM = new float[16];
        if (!Matrix.invertM(invertedM, 0, renderer.vpMatrix, 0)) {
            return new Vector3(0, 0, 0);
        }

        float[] nearPoint = unprojectPoint(touchX, winY, 0.0f, width, height, invertedM);
        float[] farPoint = unprojectPoint(touchX, winY, 1.0f, width, height, invertedM);

        Vector3 rayOrigin = new Vector3(nearPoint[0], nearPoint[1], nearPoint[2]);
        Vector3 rayDir = new Vector3(farPoint[0] - nearPoint[0], farPoint[1] - nearPoint[1], farPoint[2] - nearPoint[2]).normalize();

        // Intersect with the board or the visible middle of the anchor's dome.
        if (Math.abs(rayDir.z) > 1e-6f) {
            float t = (planeZ - rayOrigin.z) / rayDir.z;
            return new Vector3(rayOrigin.x + rayDir.x * t, rayOrigin.y + rayDir.y * t, planeZ);
        }

        return new Vector3(0, 0, 0);
    }

    private float[] unprojectPoint(float winX, float winY, float winZ, int width, int height, float[] invertedM) {
        float xNdc = (2.0f * winX / width) - 1.0f;
        float yNdc = (2.0f * winY / height) - 1.0f;
        float zNdc = (2.0f * winZ) - 1.0f;

        float[] in = new float[]{xNdc, yNdc, zNdc, 1.0f};
        float[] out = new float[4];

        Matrix.multiplyMV(out, 0, invertedM, 0, in, 0);

        if (out[3] != 0.0f) {
            out[0] /= out[3];
            out[1] /= out[3];
            out[2] /= out[3];
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private void triggerHaptic() {
        try {
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(25);
                }
            }
        } catch (Exception ignored) {}
    }
}