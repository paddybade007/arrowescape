package com.paddy.ropeescape.gfx;

import android.content.res.Resources;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import com.paddy.ropeescape.game.Anchor;
import com.paddy.ropeescape.game.BoardTheme;
import com.paddy.ropeescape.game.CordFinish;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.game.Rope;
import com.paddy.ropeescape.physics.FixedStepClock;
import com.paddy.ropeescape.physics.Vector3;

import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    private static final float DEFAULT_ZOOM = 0.70f;
    private static final float MIN_ZOOM = 0.55f;
    private static final float MAX_ZOOM = 4.5f;
    private float fittedWidth;
    private float fittedHeight;
    private float hudFraction;

    private LevelManager levelManager;
    private volatile Runnable processInput;

    private final Resources resources;
    private ForestBackdrop backdrop;
    private BoardTheme boardTheme = BoardTheme.NATURAL_WHITE;
    private RopeShader ropeShader;
    private RopeMeshGenerator ropeMeshGenerator;
    private AnchorRenderer anchorRenderer;
    private BoardRenderer boardRenderer;
    private boolean view2D;
    private CordFinish cordFinish = CordFinish.BRAIDED;
    private final RopeCrossingLighting crossingLighting = new RopeCrossingLighting();

    private final float[] projMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    public final float[] vpMatrix = new float[16];

    public final float[] lightDir = new float[]{-0.387f, 0.507f, 0.770f};
    public final float[] viewPos = new float[]{0f, -4.1f, 9.5f};

    public float viewportWidth = 1080f;
    public float viewportHeight = 1920f;

    private final FixedStepClock clock = new FixedStepClock();
    private int projectedLevel = -1;
    private float zoom = DEFAULT_ZOOM;
    private float panX;
    private float panY;
    private boolean zoomChanged;

    // GL thread. Keep the board point between the fingers stationary during a pinch.
    public void pinchZoom(float factor, float fromX, float fromY, float toX, float toY) {
        if (viewportWidth <= 0 || viewportHeight <= 0) return;
        float next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
        float ratio = next / zoom;
        float fromBoardX = 2f * fromX / viewportWidth - 1f;
        float fromBoardY = 1f - 2f * fromY / viewportHeight + hudFraction;
        panX = (2f * toX / viewportWidth - 1f) + ratio * (panX - fromBoardX);
        panY = (1f - 2f * toY / viewportHeight + hudFraction) + ratio * (panY - fromBoardY);
        zoom = next;
        clampPan();
        zoomChanged = true;
    }


    private void clampPan() {
        float x = Math.abs(fittedWidth * zoom - 1f);
        float y = Math.abs(fittedHeight * zoom - (1f - hudFraction));
        panX = Math.max(-x, Math.min(x, panX));
        panY = Math.max(-y, Math.min(y, panY));
    }

    public void resetCamera() {
        zoom = DEFAULT_ZOOM;
        panX = panY = 0f;
        zoomChanged = true;
    }

    public GameRenderer(Resources resources) {
        this.resources = resources;
    }

    public void setBoardTheme(BoardTheme theme) {
        boardTheme = theme;
    }

    public void setCordFinish(CordFinish finish) {
        cordFinish = finish;
    }

    public void setView2D(boolean enabled) {
        view2D = enabled;
        zoomChanged = true;
    }

    public void setLevelManager(LevelManager levelManager) {
        this.levelManager = levelManager;
        projectedLevel = -1;
    }

    public void setInputFrameCallback(Runnable processInput) {
        this.processInput = processInput;
    }

    public void resetSimulationClock() {
        clock.reset();
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES30.glClearColor(0.98f, 0.96f, 0.92f, 1.0f);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);

        backdrop = new ForestBackdrop(resources);
        ropeShader = new RopeShader();
        ropeMeshGenerator = new RopeMeshGenerator();
        anchorRenderer = new AnchorRenderer();
        boardRenderer = new BoardRenderer();

        resetSimulationClock();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES30.glViewport(0, 0, width, height);
        viewportWidth = width;
        viewportHeight = height;

        updateProjection();
    }

    private int hudBottom;

    public void setHudBottom(int bottom) {
        hudBottom = bottom;
        zoomChanged = true;
    }

    private void updateProjection() {
        if (view2D) {
            Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 1f, 0f);
        } else {
            Matrix.setLookAtM(viewMatrix, 0, viewPos[0], viewPos[1], viewPos[2], 0f, 0f, 0f, 0f, 1f, 0f);
        }
        float aspect = Math.max(1f, viewportWidth) / Math.max(1f, viewportHeight);
        if (view2D) {
            Matrix.orthoM(projMatrix, 0, -4f * aspect, 4f * aspect, -4f, 4f, 0.5f, 50f);
        } else {
            Matrix.perspectiveM(projMatrix, 0, 48f, aspect, 0.5f, 50f);
        }
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0);
        int level = levelManager == null ? -1 : levelManager.getCurrentLevelNumber();
        if (level != projectedLevel) resetCamera();
        hudFraction = Math.min(0.95f, hudBottom / Math.max(viewportHeight, 1f));
        if (levelManager != null && levelManager.hasLevel()) {
            float radius = levelManager.getSlotRadius();
            float width = levelManager.getBoardHalfWidth() + panelMargin(radius);
            float depth = levelManager.getBoardHalfDepth() + panelMargin(radius);
            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
            // Perspective is asymmetric. Fit the projected corners at board and peg height.
            for (int corner = 0; corner < 8; corner++) {
                float x = (corner & 1) == 0 ? -width : width;
                float y = (corner & 2) == 0 ? -depth : depth;
                float z = (corner & 4) == 0 ? 0f : 1.5f * radius;
                float w = vpMatrix[3]*x + vpMatrix[7]*y + vpMatrix[11]*z + vpMatrix[15];
                float px = (vpMatrix[0]*x + vpMatrix[4]*y + vpMatrix[8]*z + vpMatrix[12]) / w;
                float py = (vpMatrix[1]*x + vpMatrix[5]*y + vpMatrix[9]*z + vpMatrix[13]) / w;
                minX = Math.min(minX, px);
                maxX = Math.max(maxX, px);
                minY = Math.min(minY, py);
                maxY = Math.max(maxY, py);
            }
            float fit = Math.min(2f / (maxX - minX), 2f * (1f - hudFraction) / (maxY - minY));
            fittedWidth = (maxX - minX) * fit * 0.5f;
            fittedHeight = (maxY - minY) * fit * 0.5f;
            clampPan();
            float scale = fit * zoom;
            float tx = panX - (minX + maxX) * 0.5f * scale;
            float ty = panY - hudFraction - (minY + maxY) * 0.5f * scale;
            for (int i = 0; i < 16; i += 4) {
                vpMatrix[i] = scale * vpMatrix[i] + tx * vpMatrix[i + 3];
                vpMatrix[i + 1] = scale * vpMatrix[i + 1] + ty * vpMatrix[i + 3];
            }
            projMatrix[5] *= fit;
        }
        zoomChanged = false;
        crossingLighting.invalidateProjection();
        projectedLevel = level;
    }

    private float panelMargin(float radius) {
        return radius * 1.45f;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        int steps = clock.beginFrame(System.nanoTime());
        Runnable input = processInput;
        if (levelManager != null) {
            if (zoomChanged || projectedLevel != levelManager.getCurrentLevelNumber()) updateProjection();
            if (input != null) input.run();
            for (int step = 0; step < steps; step++) levelManager.update(FixedStepClock.STEP_SECONDS);
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        backdrop.draw(boardTheme.artwork, Math.max(1f, viewportWidth) / Math.max(1f, viewportHeight));
        if (levelManager == null || !levelManager.hasLevel()) return;

        float slotRadius = levelManager.getSlotRadius();
        float margin = panelMargin(slotRadius);
        float halfWidth = levelManager.getBoardHalfWidth() + margin;
        float halfDepth = levelManager.getBoardHalfDepth() + margin;
        boardRenderer.renderSlots(levelManager.getBoardSlots(), slotRadius, false, true,
                levelManager.getHighlightedSlot(), levelManager.isHighlightedSlotValid(), vpMatrix);

        List<Anchor> anchors = levelManager.getAnchors();
        anchorRenderer.beginFrame();
        for (int i = 0; i < anchors.size(); i++) {
            Anchor anchor = anchors.get(i);
            Rope release = levelManager.getAnchorRelease(anchor);
            Vector3 position = release == null ? anchor.worldPos : release.getReleaseAnchorPosition(anchor);
            float scale = release == null ? 1f : release.getReleaseScale();
            anchorRenderer.addAnchor(position, anchor.pegRadius() * scale,
                    anchor.getColorRGBA(), anchor.isFixed());
        }
        List<Rope> ropes = levelManager.getRopes();
        ropeMeshGenerator.prepare(ropes, lightDir);
        anchorRenderer.renderShadows(vpMatrix, lightDir, halfWidth, halfDepth, slotRadius);
        GLES30.glDepthMask(false);
        ropeMeshGenerator.drawShadows(ropes, vpMatrix, halfWidth, halfDepth, slotRadius);
        GLES30.glDepthMask(true);

        // Opaque hardware and tubes share the depth buffer, including during a drag or retraction.
        GLES30.glDisable(GLES30.GL_BLEND);
        anchorRenderer.renderAnchors(vpMatrix, lightDir, viewPos);
        float aspect = Math.max(1f, viewportWidth) / Math.max(1f, viewportHeight);
        crossingLighting.update(ropes, vpMatrix, aspect, projMatrix[5] * zoom);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        ropeMeshGenerator.drawCords(ropes, ropeShader, crossingLighting, vpMatrix, lightDir,
                viewPos, viewportWidth, viewportHeight, cordFinish);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glEnable(GLES30.GL_BLEND);
    }
}
