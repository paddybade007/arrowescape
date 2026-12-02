package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;
import android.opengl.Matrix;
import com.paddy.ropeescape.physics.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

public class AnchorRenderer {
    private static final float[] FIXED_BASE = {0.085f, 0.10f, 0.12f, 1f};
    private static final float[] FIXED_CAP = {0.32f, 0.34f, 0.37f, 1f};
    private static final float[] FIXED_STUD = {0.48f, 0.51f, 0.55f, 1f};
    private static final String ANCHOR_VERTEX_SHADER =
            "#version 300 es\n" +
            "uniform mat4 u_MVP;\n" +
            "uniform mat4 u_Model;\n" +
            "in vec3 a_Pos;\n" +
            "in vec3 a_Normal;\n" +
            "out vec3 v_Pos;\n" +
            "out vec3 v_Normal;\n" +
            "void main() {\n" +
            "    v_Pos = vec3(u_Model * vec4(a_Pos, 1.0));\n" +
            "    v_Normal = mat3(u_Model) * a_Normal;\n" +
            "    gl_Position = u_MVP * vec4(a_Pos, 1.0);\n" +
            "}\n";

    private static final String ANCHOR_FRAGMENT_SHADER =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "uniform vec4 u_Color;\n" +
            "uniform vec3 u_LightDir;\n" +
            "uniform vec3 u_ViewPos;\n" +
            "uniform int u_IsFixed;\n" +
            "in vec3 v_Pos;\n" +
            "in vec3 v_Normal;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "    vec3 N = normalize(v_Normal);\n" +
            "    vec3 L = normalize(u_LightDir);\n" +
            "    vec3 V = normalize(u_ViewPos - v_Pos);\n" +
            "    vec3 H = normalize(L + V);\n" +
            "    \n" +
            "    float diff = max(dot(N, L), 0.0);\n" +
            "    float spec = pow(max(dot(N, H), 0.0), 32.0);\n" +
            "    float ambient = 0.4;\n" +
            "    \n" +
            "    float gloss = u_IsFixed == 1 ? 0.24 : 0.45;\n" +
            "    vec3 finalCol = u_Color.rgb * (ambient + diff * 0.6) + vec3(1.0) * spec * gloss;\n" +
            "    // Subtle outline dark edge\n" +
            "    float edge = max(dot(V, N), 0.0);\n" +
            "    if (edge < 0.25) {\n" +
            "        finalCol *= (0.4 + 0.6 * edge);\n" +
            "    }\n" +
            "    fragColor = vec4(finalCol, u_Color.a);\n" +
            "}\n";

    private int program;
    private int uMVPLoc, uModelLoc, uColorLoc, uLightDirLoc, uViewPosLoc, uIsFixedLoc;
    private int aPosLoc, aNormalLoc;

    private FloatBuffer domeVertices;
    private ShortBuffer domeIndices;
    private int domeIndexCount;
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

    public AnchorRenderer() {
        program = ShaderUtils.createProgram(ANCHOR_VERTEX_SHADER, ANCHOR_FRAGMENT_SHADER);
        uMVPLoc = GLES30.glGetUniformLocation(program, "u_MVP");
        uModelLoc = GLES30.glGetUniformLocation(program, "u_Model");
        uColorLoc = GLES30.glGetUniformLocation(program, "u_Color");
        uLightDirLoc = GLES30.glGetUniformLocation(program, "u_LightDir");
        uViewPosLoc = GLES30.glGetUniformLocation(program, "u_ViewPos");
        uIsFixedLoc = GLES30.glGetUniformLocation(program, "u_IsFixed");
        aPosLoc = GLES30.glGetAttribLocation(program, "a_Pos");
        aNormalLoc = GLES30.glGetAttribLocation(program, "a_Normal");

        buildDomeMesh();
    }

    private void buildDomeMesh() {
        int stacks = 10;
        int slices = 20;
        int vertexCount = (stacks + 1) * (slices + 1);
        domeIndexCount = stacks * slices * 6;

        float[] vData = new float[vertexCount * 6];
        short[] iData = new short[domeIndexCount];

        int vIdx = 0;
        for (int i = 0; i <= stacks; i++) {
            float phi = (float) i / (float) stacks * 0.5f * (float) Math.PI; // Hemisphere
            float cosPhi = (float) Math.cos(phi);
            float sinPhi = (float) Math.sin(phi);

            for (int j = 0; j <= slices; j++) {
                float theta = (float) j / (float) slices * 2.0f * (float) Math.PI;
                float cosTheta = (float) Math.cos(theta);
                float sinTheta = (float) Math.sin(theta);

                float nx = sinPhi * cosTheta;
                float ny = sinPhi * sinTheta;
                float nz = cosPhi;

                // Position
                vData[vIdx++] = nx;
                vData[vIdx++] = ny;
                vData[vIdx++] = nz * 0.5f;

                // Normal
                vData[vIdx++] = nx;
                vData[vIdx++] = ny;
                vData[vIdx++] = nz;
            }
        }

        int iIdx = 0;
        int stride = slices + 1;
        for (int i = 0; i < stacks; i++) {
            for (int j = 0; j < slices; j++) {
                short curr = (short) (i * stride + j);
                short next = (short) (curr + stride);

                iData[iIdx++] = curr;
                iData[iIdx++] = next;
                iData[iIdx++] = (short) (curr + 1);

                iData[iIdx++] = (short) (curr + 1);
                iData[iIdx++] = next;
                iData[iIdx++] = (short) (next + 1);
            }
        }

        ByteBuffer vbb = ByteBuffer.allocateDirect(vData.length * 4);
        vbb.order(ByteOrder.nativeOrder());
        domeVertices = vbb.asFloatBuffer();
        domeVertices.put(vData).position(0);

        ByteBuffer ibb = ByteBuffer.allocateDirect(iData.length * 2);
        ibb.order(ByteOrder.nativeOrder());
        domeIndices = ibb.asShortBuffer();
        domeIndices.put(iData).position(0);
    }

    public void renderAnchor(Vector3 pos, float radius, float[] color, boolean isFixed, boolean isLifted,
                             float[] vpMatrix, float[] lightDir, float[] viewPos) {
        GLES30.glUseProgram(program);

        GLES30.glUniform3fv(uLightDirLoc, 1, lightDir, 0);
        GLES30.glUniform3fv(uViewPosLoc, 1, viewPos, 0);
        GLES30.glUniform1i(uIsFixedLoc, isFixed ? 1 : 0);

        int strideBytes = 6 * 4;
        domeVertices.position(0);
        GLES30.glVertexAttribPointer(aPosLoc, 3, GLES30.GL_FLOAT, false, strideBytes, domeVertices);
        GLES30.glEnableVertexAttribArray(aPosLoc);

        domeVertices.position(3);
        GLES30.glVertexAttribPointer(aNormalLoc, 3, GLES30.GL_FLOAT, false, strideBytes, domeVertices);
        GLES30.glEnableVertexAttribArray(aNormalLoc);

        if (isFixed) {
            drawFixedAnchor(pos, radius, vpMatrix);
        } else {
            float zLift = isLifted ? 0.35f : 0f;
            float scale = isLifted ? radius * 1.15f : radius;
            drawDome(pos.x, pos.y, pos.z + zLift, scale, scale, color, vpMatrix);
        }

        GLES30.glDisableVertexAttribArray(aPosLoc);
        GLES30.glDisableVertexAttribArray(aNormalLoc);
    }

    private void drawFixedAnchor(Vector3 pos, float radius, float[] vpMatrix) {
        drawDome(pos.x, pos.y, pos.z, radius, radius * 0.56f, FIXED_BASE, vpMatrix);

        float offset = radius * 0.70f;
        float studZ = pos.z + radius * 0.18f;
        float studRadius = radius * 0.21f;
        drawDome(pos.x - offset, pos.y, studZ, studRadius, studRadius, FIXED_STUD, vpMatrix);
        drawDome(pos.x + offset, pos.y, studZ, studRadius, studRadius, FIXED_STUD, vpMatrix);
        drawDome(pos.x, pos.y - offset, studZ, studRadius, studRadius, FIXED_STUD, vpMatrix);
        drawDome(pos.x, pos.y + offset, studZ, studRadius, studRadius, FIXED_STUD, vpMatrix);

        float capRadius = radius * 0.56f;
        drawDome(pos.x, pos.y, pos.z + radius * 0.18f,
                capRadius, radius * 0.62f, FIXED_CAP, vpMatrix);
    }

    private void drawDome(float x, float y, float z, float radius, float height,
                          float[] color, float[] vpMatrix) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, radius, radius, height);
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0);

        GLES30.glUniformMatrix4fv(uMVPLoc, 1, false, mvpMatrix, 0);
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0);
        GLES30.glUniform4fv(uColorLoc, 1, color, 0);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, domeIndexCount, GLES30.GL_UNSIGNED_SHORT, domeIndices);
    }
}