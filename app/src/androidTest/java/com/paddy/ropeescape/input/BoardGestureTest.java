package com.paddy.ropeescape.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.InputDevice;
import android.view.MotionEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.paddy.ropeescape.game.BoardSlot;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.gfx.GameRenderer;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class BoardGestureTest {
    private static final int WIDTH = 720;
    private static final int HEIGHT = 1280;
    private static final int HUD = 150;

    @Test
    public void fitsBothViewsAndKeepsPinchAndPanOutOfMoveHistory() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        LevelManager game = new LevelManager(context);
        GameRenderer renderer = new GameRenderer(context.getResources());
        renderer.setLevelManager(game);
        renderer.setHudBottom(HUD);
        // Dispatch the same queued camera commands synchronously between frames.
        GLSurfaceView surface = new GLSurfaceView(context) {
            @Override public void queueEvent(Runnable action) { action.run(); }
            @Override public void requestRender() {}
        };
        TouchController input = new TouchController(surface, renderer, () -> false);
        input.setLevelManager(game);
        for (int level : new int[]{1, 1000}) {
            game.loadLevel(level);
            for (boolean flat : new boolean[]{false, true}) {
                renderer.setView2D(flat);
                renderer.resetCamera();
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                for (BoardSlot slot : game.getBoardSlots()) {
                    float[] m = renderer.vpMatrix;
                    float x = slot.worldPos.x, y = slot.worldPos.y;
                    float w = m[3]*x + m[7]*y + m[15];
                    float u = (m[0]*x + m[4]*y + m[12]) / w;
                    float v = (m[1]*x + m[5]*y + m[13]) / w;
                    assertTrue(Math.abs(u) < .9f);
                    assertTrue(v < 1f - 2f * HUD / HEIGHT && v > -.95f);
                }
                float fit = renderer.vpMatrix[0];
                touch(input, surface, MotionEvent.ACTION_DOWN, 310, 410, false);
                touch(input, surface, MotionEvent.ACTION_POINTER_DOWN | (1 << 8), 310, 410, true);
                touch(input, surface, MotionEvent.ACTION_MOVE, 260, 460, true);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                assertEquals(fit * 2f, renderer.vpMatrix[0], .0001f);
                float beforePan = renderer.vpMatrix[12];
                touch(input, surface, MotionEvent.ACTION_MOVE, 280, 480, true);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                assertTrue(renderer.vpMatrix[12] > beforePan);
                touch(input, surface, MotionEvent.ACTION_POINTER_UP | (1 << 8), 280, 480, true);
                touch(input, surface, MotionEvent.ACTION_UP, 280, 480, false);
                assertEquals(0, game.getMoveCount());
                assertEquals(0, game.getDisplayedTimerSeconds());
                assertNull(game.getDraggedAnchor());

                renderer.pinchZoom(1000f, 360, 720, 360, 720);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                float max = renderer.vpMatrix[0];
                renderer.pinchZoom(2f, 360, 720, 360, 720);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                assertEquals(max, renderer.vpMatrix[0], 0f);
                renderer.pinchZoom(.00001f, 360, 720, 360, 720);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                float min = renderer.vpMatrix[0];
                renderer.pinchZoom(.5f, 360, 720, 360, 720);
                renderer.onSurfaceChanged(null, WIDTH, HEIGHT);
                assertEquals(min, renderer.vpMatrix[0], 0f);
                assertTrue(min < fit && fit < max);
            }
        }
    }

    private static void touch(TouchController input, GLSurfaceView surface, int action,
                              float first, float second, boolean two) {
        int count = two ? 2 : 1;
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = i;
            ids[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = i == 0 ? first : second;
            coords[i].y = 720;
            coords[i].pressure = 1;
        }
        MotionEvent event = MotionEvent.obtain(0, 16, action, count, ids, coords, 0, 0,
                1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            input.onTouch(surface, event);
        } finally {
            event.recycle();
        }
    }
}
