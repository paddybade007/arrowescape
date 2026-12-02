package com.paddy.ropeescape.gfx;

import android.content.Context;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import com.paddy.ropeescape.game.Anchor;
import com.paddy.ropeescape.game.BoardSlot;
import com.paddy.ropeescape.game.LevelManager;
import com.paddy.ropeescape.game.Rope;
import com.paddy.ropeescape.physics.PhysicsEngine;
import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    private final Context context;
    private LevelManager levelManager;

    private static final String BACKGROUND_VERTEX_SHADER =
            "#version 300 es\n" +
            "out vec2 v_Uv;\n" +
            "void main() {\n" +
            "    v_Uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n" +
            "    gl_Position = vec4(v_Uv * 2.0 - 1.0, 0.0, 1.0);\n" +
            "}\n";
    private static final String BACKGROUND_FRAGMENT_SHADER =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec2 v_Uv;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "    vec3 bottom = vec3(0.94, 0.88, 0.98);\n" +
            "    vec3 top = vec3(0.82, 0.89, 0.99);\n" +
            "    vec3 color = mix(bottom, top, smoothstep(0.0, 1.0, v_Uv.y));\n" +
            "    vec2 center = (v_Uv - vec2(0.50, 0.48)) * vec2(1.15, 1.60);\n" +
            "    float glow = 1.0 - smoothstep(0.04, 0.78, length(center));\n" +
            "    color = mix(color, vec3(0.985, 0.975, 1.0), glow * 0.82);\n" +
            "    fragColor = vec4(color, 1.0);\n" +
            "}\n";

    private int backgroundProgram;
    private RopeShader ropeShader;
    private RopeMeshGenerator ropeMeshGenerator;
    private AnchorRenderer anchorRenderer;
    private BoardRenderer boardRenderer;
    private boolean woodenBoard;
    private static final float[] CLASSIC_SLOT_COLOR = {0.863f, 0.886f, 0.973f, 1f};
    private static final float[] WOODEN_SLOT_COLOR = {0.68f, 0.49f, 0.31f, 1f};
    private final RopeCrossingLighting crossingLighting = new RopeCrossingLighting();

    private final float[] projMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    public final float[] vpMatrix = new float[16];
    private final float[] identityModel = new float[16];

    public final float[] lightDir = new float[]{0.3f, 0.6f, 0.8f};
    public final float[] viewPos = new float[]{0f, -6.5f, 9.5f};

    public float viewportWidth = 1080f;
    public float viewportHeight = 1920f;

    private long lastTimeNanos = 0;

    public GameRenderer(Context context) {
        this.context = context;
        Matrix.setIdentityM(identityModel, 0);
    }

    public void setWoodenBoard(boolean woodenBoard) {
        this.woodenBoard = woodenBoard;
    }

    public void setLevelManager(LevelManager levelManager) {
        this.levelManager = levelManager;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES30.glClearColor(0.933f, 0.941f, 0.988f, 1.0f); // #EEF0FC light lavender
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);

        backgroundProgram = ShaderUtils.createProgram(BACKGROUND_VERTEX_SHADER, BACKGROUND_FRAGMENT_SHADER);
        ropeShader = new RopeShader();
        ropeMeshGenerator = new RopeMeshGenerator();
        anchorRenderer = new AnchorRenderer();
        boardRenderer = new BoardRenderer();

        lastTimeNanos = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES30.glViewport(0, 0, width, height);
        viewportWidth = width;
        viewportHeight = height;

        Matrix.setLookAtM(viewMatrix, 0, viewPos[0], viewPos[1], viewPos[2], 0f, 0f, 0f, 0f, 1f, 0f);
        updateProjection();
    }

    private void updateProjection() {
        float aspect = Math.max(1f, viewportWidth) / Math.max(1f, viewportHeight);
        float halfFov = (float) Math.toRadians(21);
        if (levelManager != null && levelManager.getCurrentLevel() != null) {
            float radius = levelManager.getSlotRadius();
            float halfWidth = levelManager.getBoardHalfWidth() + panelMargin(radius);
            float halfDepth = levelManager.getBoardHalfDepth() + panelMargin(radius);
            float maxHeight = 1.5f * radius;
            float cameraDistance = (float) Math.hypot(viewPos[1], viewPos[2]);
            float nearestDepth = cameraDistance
                    - (Math.abs(viewPos[1]) * halfDepth + viewPos[2] * maxHeight) / cameraDistance;
            float halfHeight = (viewPos[2] * halfDepth + Math.abs(viewPos[1]) * maxHeight) / cameraDistance;
            float fitWidth = halfWidth / (nearestDepth * aspect * 0.88f);
            float fitHeight = halfHeight / (nearestDepth * 0.70f);
            halfFov = Math.max(halfFov, (float) Math.atan(Math.max(fitWidth, fitHeight)));
        }
        Matrix.perspectiveM(projMatrix, 0, (float) Math.toDegrees(2f * halfFov), aspect, 0.5f, 50.0f);
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0);
    }

    private float panelMargin(float radius) {
        return radius * 1.45f;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = (now - lastTimeNanos) / 1e9f;
        lastTimeNanos = now;
        dt = Math.min(dt, 0.12f); // Prevent a long scheduling gap from skipping animations.

        if (levelManager != null) {
            // Update physics simulation
            levelManager.update(dt);
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        if (backgroundProgram != 0) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST);
            GLES30.glUseProgram(backgroundProgram);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
            GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        }

        if (levelManager == null || levelManager.getCurrentLevel() == null) return;

        updateProjection();

        // 1. Render Circular Board Slots
        float slotRadius = levelManager.getSlotRadius();
        float margin = panelMargin(slotRadius);
        boardRenderer.renderPanel(levelManager.getBoardHalfWidth() + margin,
                levelManager.getBoardHalfDepth() + margin, slotRadius, woodenBoard, vpMatrix);
        float[] slotColor = woodenBoard ? WOODEN_SLOT_COLOR : CLASSIC_SLOT_COLOR;
        BoardSlot targetSlot = levelManager.getHighlightedSlot();
        boolean isTargetValid = levelManager.isHighlightedSlotValid();

        for (BoardSlot slot : levelManager.getBoardSlots()) {
            int highlight = 0;
            if (slot == targetSlot) {
                highlight = isTargetValid ? 1 : 2;
            }
            boardRenderer.renderSlot(slot.worldPos, slotRadius, slotColor, highlight, vpMatrix);
        }

        // 2. Render Anchors (Fixed & Movable)
        for (Anchor anchor : levelManager.getAnchors()) {
            Rope release = levelManager.getAnchorRelease(anchor);
            Vector3 position = release == null ? anchor.worldPos : release.getReleaseAnchorPosition(anchor);
            float scale = release == null ? 1f : release.getReleaseScale();
            anchorRenderer.renderAnchor(position, anchor.radius * scale, anchor.getColorRGBA(),
                    anchor.isFixed(), anchor.isLifted(), vpMatrix, lightDir, viewPos);
        }

        // Shade visible crossings in the same projection used to draw the ropes.
        List<Rope> ropes = levelManager.getRopes();
        float aspect = Math.max(1f, viewportWidth) / Math.max(1f, viewportHeight);
        crossingLighting.update(ropes, vpMatrix, aspect, projMatrix[5]);
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            RopePhysics ropePhysics = rope.physics;
            if (ropePhysics != null && ropePhysics.splinePoints != null) {
                float[] col = rope.getColorRGBA();
                float ropeRadius = ropePhysics.ropeRadius * rope.getReleaseScale();

                // Combine MVP matrix
                float[] mvpMatrix = new float[16];
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, identityModel, 0);

                ropeMeshGenerator.generateAndRender(ropeShader, rope.getRenderPoints(), ropeRadius,
                        mvpMatrix, identityModel, lightDir, viewPos, col, aspect, crossingLighting.get(i));
            }
        }
    }
}