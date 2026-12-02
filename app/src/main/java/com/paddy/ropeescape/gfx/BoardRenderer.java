package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;
import android.opengl.Matrix;
import com.paddy.ropeescape.physics.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public class BoardRenderer {
    private static final String SLOT_VERTEX_SHADER =
            "#version 300 es\n" +
            "uniform mat4 u_MVP;\n" +
            "in vec3 a_Pos;\n" +
            "in vec2 a_UV;\n" +
            "out vec2 v_UV;\n" +
            "void main() {\n" +
            "    v_UV = a_UV;\n" +
            "    gl_Position = u_MVP * vec4(a_Pos, 1.0);\n" +
            "}\n";

    private static final String SLOT_FRAGMENT_SHADER =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "uniform vec4 u_SlotColor;\n" +
            "uniform int u_HighlightType;\n" + // 0: None, 1: Valid Green, 2: Invalid Red
            "in vec2 v_UV;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "    float dist = length(v_UV - vec2(0.5));\n" +
            "    if (dist > 0.5) discard;\n" +
            "    \n" +
            "    // Inner bevel shadow for circular slot\n" +
            "    float ring = smoothstep(0.35, 0.5, dist);\n" +
            "    vec3 baseCol = mix(u_SlotColor.rgb, u_SlotColor.rgb * 0.75, ring);\n" +
            "    \n" +
            "    // Outer highlight ring for drag targets\n" +
            "    if (u_HighlightType == 1 && dist > 0.4) {\n" +
            "        baseCol = vec3(0.06, 0.72, 0.50); // Green highlight\n" +
            "    } else if (u_HighlightType == 2 && dist > 0.4) {\n" +
            "        baseCol = vec3(0.93, 0.27, 0.27); // Red highlight\n" +
            "    }\n" +
            "    \n" +
            "    // Subtle antialiased edge\n" +
            "    float alpha = 1.0 - smoothstep(0.48, 0.5, dist);\n" +
            "    fragColor = vec4(baseCol, u_SlotColor.a * alpha);\n" +
            "}\n";

    private static final String PANEL_FRAGMENT_SHADER =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec2 v_UV;\n" +
            "uniform vec2 u_HalfSize;\n" +
            "uniform vec4 u_Color;\n" +
            "uniform float u_Corner;\n" +
            "uniform float u_Feather;\n" +
            "uniform float u_Rim;\n" +
            "uniform int u_Wood;\n" +
            "out vec4 fragColor;\n" +
            "float hash(vec2 p) {\n" +
            "    vec3 q = fract(vec3(p.xyx) * 0.1031);\n" +
            "    q += dot(q, q.yzx + 33.33);\n" +
            "    return fract((q.x + q.y) * q.z);\n" +
            "}\n" +
            "float noise(vec2 p) {\n" +
            "    vec2 cell = floor(p);\n" +
            "    vec2 f = fract(p);\n" +
            "    f = f * f * (3.0 - 2.0 * f);\n" +
            "    return mix(mix(hash(cell), hash(cell + vec2(1, 0)), f.x),\n" +
            "               mix(hash(cell + vec2(0, 1)), hash(cell + vec2(1, 1)), f.x), f.y);\n" +
            "}\n" +
            "vec3 oakColor(vec2 p) {\n" +
            "    float sweep = noise(p * vec2(0.7, 2.4));\n" +
            "    float fiber = p.y * 38.0 + sweep * 6.0 + sin(p.x * 1.5) * 0.6;\n" +
            "    float grain = pow(0.5 + 0.5 * sin(fiber), 5.0);\n" +
            "    float fine = noise(p * vec2(2.2, 105.0));\n" +
            "    float tone = clamp(0.64 + 0.23 * sweep - grain * 0.23 + (fine - 0.5) * 0.10, 0.0, 1.0);\n" +
            "    return mix(vec3(0.59, 0.39, 0.21), vec3(0.97, 0.80, 0.56), tone);\n" +
            "}\n" +
            "void main() {\n" +
            "    vec2 local = (v_UV * 2.0 - 1.0) * u_HalfSize;\n" +
            "    vec2 inner = abs(local) - u_HalfSize + u_Corner;\n" +
            "    float edge = length(max(inner, vec2(0.0))) + min(max(inner.x, inner.y), 0.0) - u_Corner;\n" +
            "    float aa = max(fwidth(edge), 0.004);\n" +
            "    float alpha = 1.0 - smoothstep(-u_Feather - aa, -aa, edge);\n" +
            "    float rim = (1.0 - smoothstep(0.03, 0.10, -edge)) * u_Rim;\n" +
            "    vec3 finish = u_Wood == 1 ? oakColor(local) : u_Color.rgb;\n" +
            "    vec3 shine = u_Wood == 1 ? vec3(1.0, 0.87, 0.66) : vec3(1.0);\n" +
            "    vec3 color = mix(finish * (0.94 + v_UV.y * 0.06), shine, rim);\n" +
            "    fragColor = vec4(color, u_Color.a * alpha);\n" +
            "}\n";

    private static final float[] PANEL_SHADOW = {0.24f, 0.21f, 0.43f, 0.25f};
    private static final float[] PANEL_EDGE = {0.65f, 0.68f, 0.86f, 1f};
    private static final float[] PANEL_FACE = {0.92f, 0.93f, 0.995f, 1f};
    private static final float[] WOOD_EDGE = {0.69f, 0.46f, 0.25f, 1f};

    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];
    private int panelProgram, panelMvpLoc, panelSizeLoc, panelColorLoc;
    private int panelCornerLoc, panelFeatherLoc, panelRimLoc, panelPosLoc, panelUvLoc;
    private final int panelWoodLoc;
    private int program;
    private int uMVPLoc, uSlotColorLoc, uHighlightTypeLoc;
    private int aPosLoc, aUVLoc;

    private FloatBuffer quadBuffer;

    public BoardRenderer() {
        program = ShaderUtils.createProgram(SLOT_VERTEX_SHADER, SLOT_FRAGMENT_SHADER);
        uMVPLoc = GLES30.glGetUniformLocation(program, "u_MVP");
        uSlotColorLoc = GLES30.glGetUniformLocation(program, "u_SlotColor");
        uHighlightTypeLoc = GLES30.glGetUniformLocation(program, "u_HighlightType");
        aPosLoc = GLES30.glGetAttribLocation(program, "a_Pos");
        aUVLoc = GLES30.glGetAttribLocation(program, "a_UV");

        panelProgram = ShaderUtils.createProgram(SLOT_VERTEX_SHADER, PANEL_FRAGMENT_SHADER);
        panelMvpLoc = GLES30.glGetUniformLocation(panelProgram, "u_MVP");
        panelSizeLoc = GLES30.glGetUniformLocation(panelProgram, "u_HalfSize");
        panelColorLoc = GLES30.glGetUniformLocation(panelProgram, "u_Color");
        panelCornerLoc = GLES30.glGetUniformLocation(panelProgram, "u_Corner");
        panelFeatherLoc = GLES30.glGetUniformLocation(panelProgram, "u_Feather");
        panelRimLoc = GLES30.glGetUniformLocation(panelProgram, "u_Rim");
        panelWoodLoc = GLES30.glGetUniformLocation(panelProgram, "u_Wood");
        panelPosLoc = GLES30.glGetAttribLocation(panelProgram, "a_Pos");
        panelUvLoc = GLES30.glGetAttribLocation(panelProgram, "a_UV");

        // 2D Quad mesh [-0.5, 0.5]
        float[] quadData = {
                -0.5f, -0.5f, 0f,  0f, 0f,
                 0.5f, -0.5f, 0f,  1f, 0f,
                -0.5f,  0.5f, 0f,  0f, 1f,
                 0.5f,  0.5f, 0f,  1f, 1f
        };

        ByteBuffer bb = ByteBuffer.allocateDirect(quadData.length * 4);
        bb.order(ByteOrder.nativeOrder());
        quadBuffer = bb.asFloatBuffer();
        quadBuffer.put(quadData).position(0);
    }

    public void renderPanel(float halfWidth, float halfDepth, float radius, boolean wooden, float[] vpMatrix) {
        if (panelProgram == 0) return;
        GLES30.glUseProgram(panelProgram);
        float corner = radius * 1.5f;

        GLES30.glUniform1i(panelWoodLoc, 0);
        drawPanelLayer(halfWidth + 0.18f, halfDepth + 0.18f, -0.06f, -0.22f,
                corner + 0.18f, 0.20f, 0f, PANEL_SHADOW, vpMatrix);
        drawPanelLayer(halfWidth, halfDepth, -0.01f, -0.12f,
                corner, 0f, 0f, wooden ? WOOD_EDGE : PANEL_EDGE, vpMatrix);
        GLES30.glUniform1i(panelWoodLoc, wooden ? 1 : 0);
        drawPanelLayer(halfWidth, halfDepth, 0f, -0.025f,
                corner, 0f, wooden ? 0.44f : 0.55f, PANEL_FACE, vpMatrix);
    }

    private void drawPanelLayer(float halfWidth, float halfDepth, float y, float z, float corner,
                                float feather, float rim, float[] color, float[] vpMatrix) {
        setQuadTransform(0f, y, z, halfWidth, halfDepth, vpMatrix);
        GLES30.glUniformMatrix4fv(panelMvpLoc, 1, false, mvpMatrix, 0);
        GLES30.glUniform2f(panelSizeLoc, halfWidth, halfDepth);
        GLES30.glUniform4fv(panelColorLoc, 1, color, 0);
        GLES30.glUniform1f(panelCornerLoc, corner);
        GLES30.glUniform1f(panelFeatherLoc, feather);
        GLES30.glUniform1f(panelRimLoc, rim);
        drawQuad(panelPosLoc, panelUvLoc);
    }

    public void renderSlot(Vector3 pos, float radius, float[] color, int highlightType, float[] vpMatrix) {
        GLES30.glUseProgram(program);

        setQuadTransform(pos.x, pos.y, 0.001f, radius, radius, vpMatrix);

        GLES30.glUniformMatrix4fv(uMVPLoc, 1, false, mvpMatrix, 0);
        GLES30.glUniform4fv(uSlotColorLoc, 1, color, 0);
        GLES30.glUniform1i(uHighlightTypeLoc, highlightType);
        drawQuad(aPosLoc, aUVLoc);
    }

    private void setQuadTransform(float x, float y, float z, float halfWidth, float halfDepth,
                                  float[] vpMatrix) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, halfWidth * 2f, halfDepth * 2f, 1f);
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0);
    }

    private void drawQuad(int positionLocation, int uvLocation) {
        int strideBytes = 5 * 4;
        quadBuffer.position(0);
        GLES30.glVertexAttribPointer(positionLocation, 3, GLES30.GL_FLOAT, false, strideBytes, quadBuffer);
        GLES30.glEnableVertexAttribArray(positionLocation);

        quadBuffer.position(3);
        GLES30.glVertexAttribPointer(uvLocation, 2, GLES30.GL_FLOAT, false, strideBytes, quadBuffer);
        GLES30.glEnableVertexAttribArray(uvLocation);

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);

        GLES30.glDisableVertexAttribArray(positionLocation);
        GLES30.glDisableVertexAttribArray(uvLocation);
    }
}