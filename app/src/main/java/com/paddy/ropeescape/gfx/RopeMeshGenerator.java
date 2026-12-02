package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;
import com.paddy.ropeescape.physics.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

public class RopeMeshGenerator {
    private static final int RADIAL_SEGMENTS = 24;
    private static final int STRAND_COUNT = 3;
    private static final float TAU = 2f * (float) Math.PI;
    private static final float STRAND_DEPTH = 0.17f;
    private static final float PITCH_IN_RADII = 8f;

    private final float[] radialCos = new float[RADIAL_SEGMENTS + 1];
    private final float[] radialSin = new float[RADIAL_SEGMENTS + 1];
    private final float[] strandCos = new float[RADIAL_SEGMENTS + 1];
    private final float[] strandSin = new float[RADIAL_SEGMENTS + 1];

    private FloatBuffer vertexBuffer;
    private ShortBuffer indexBuffer;

    private int maxVertices = 0;
    private int indexedSplinePointCount = 0;

    public RopeMeshGenerator() {
        for (int r = 0; r <= RADIAL_SEGMENTS; r++) {
            float angle = TAU * (r % RADIAL_SEGMENTS) / RADIAL_SEGMENTS;
            radialCos[r] = (float) Math.cos(angle);
            radialSin[r] = (float) Math.sin(angle);
            strandCos[r] = (float) Math.cos(STRAND_COUNT * angle);
            strandSin[r] = (float) Math.sin(STRAND_COUNT * angle);
        }
    }

    public void generateAndRender(RopeShader shader, Vector3[] splinePoints, float radius, float[] mvpMatrix, float[] modelMatrix, float[] lightDir, float[] viewPos, float[] color,
                                  float aspect, RopeCrossingLighting.ProjectedRope crossingLight) {
        if (splinePoints == null || splinePoints.length < 2) return;

        int numSplinePoints = splinePoints.length;
        int vertexCount = numSplinePoints * (RADIAL_SEGMENTS + 1);
        int triCount = (numSplinePoints - 1) * RADIAL_SEGMENTS * 2;
        int indexCount = triCount * 3;

        // Allocate or reallocate buffers if needed
        int floatCount = vertexCount * 8; // pos(3) + normal(3) + uv(2)
        if (vertexBuffer == null || maxVertices < floatCount) {
            maxVertices = floatCount * 2;
            ByteBuffer vbb = ByteBuffer.allocateDirect(maxVertices * 4);
            vbb.order(ByteOrder.nativeOrder());
            vertexBuffer = vbb.asFloatBuffer();
        } else {
            vertexBuffer.clear();
        }

        if (indexedSplinePointCount != numSplinePoints) {
            buildIndices(numSplinePoints, indexCount);
        }

        // The frame follows the spline while the strands twist around it.
        Vector3 curN = new Vector3();
        Vector3 curB = new Vector3();
        Vector3 tangent = new Vector3();
        float distance = 0f;
        float inversePitch = 1f / (radius * PITCH_IN_RADII);
        float strandSlope = STRAND_COUNT * STRAND_DEPTH;
        float axialSlope = strandSlope * TAU / PITCH_IN_RADII;

        for (int i = 0; i < numSplinePoints; i++) {
            Vector3 pCurr = splinePoints[i];
            Vector3 pNext = (i < numSplinePoints - 1) ? splinePoints[i + 1] : splinePoints[i];
            Vector3 pPrev = (i > 0) ? splinePoints[i - 1] : splinePoints[i];

            tangent.set(pNext).sub(pPrev).normalize();
            if (tangent.lengthSquared() < 1e-6f) {
                tangent.set(0, 1, 0);
            }

            curB.set(tangent).cross(curN);
            if (curB.lengthSquared() < 1e-4f) {
                if (Math.abs(tangent.z) < 0.9f) {
                    curN.set(0f, 0f, 1f);
                } else {
                    curN.set(1f, 0f, 0f);
                }
                curB.set(tangent).cross(curN);
            }
            curB.normalize();
            curN.set(curB).cross(tangent).normalize();

            distance += pCurr.distance(pPrev);
            float turns = distance * inversePitch;
            float twist = STRAND_COUNT * TAU * turns;
            float twistCos = (float) Math.cos(twist);
            float twistSin = (float) Math.sin(twist);

            for (int r = 0; r <= RADIAL_SEGMENTS; r++) {
                float cosA = radialCos[r];
                float sinA = radialSin[r];
                float crest = strandCos[r] * twistCos + strandSin[r] * twistSin;
                float slope = strandSin[r] * twistCos - strandCos[r] * twistSin;
                // Three rounded strands with a shared outer radius.
                float radiusScale = 1f - STRAND_DEPTH * (1f - crest);
                float strandRadius = radius * radiusScale;
                float radialX = cosA * curN.x + sinA * curB.x;
                float radialY = cosA * curN.y + sinA * curB.y;
                float radialZ = cosA * curN.z + sinA * curB.z;

                // Tilt the normals with the slopes of the raised strands.
                float angularTilt = strandSlope * slope / radiusScale;
                float axialTilt = -axialSlope * slope;
                float normalWeight = cosA - angularTilt * sinA;
                float binormalWeight = sinA + angularTilt * cosA;
                float nx = normalWeight * curN.x + binormalWeight * curB.x + axialTilt * tangent.x;
                float ny = normalWeight * curN.y + binormalWeight * curB.y + axialTilt * tangent.y;
                float nz = normalWeight * curN.z + binormalWeight * curB.z + axialTilt * tangent.z;

                vertexBuffer.put(pCurr.x + radialX * strandRadius)
                        .put(pCurr.y + radialY * strandRadius)
                        .put(pCurr.z + radialZ * strandRadius);
                vertexBuffer.put(nx).put(ny).put(nz);
                vertexBuffer.put((float) r / RADIAL_SEGMENTS).put(turns);
            }
        }
        vertexBuffer.position(0);

        // Render Call
        shader.use();
        GLES30.glUniformMatrix4fv(shader.uMVPMatrixLoc, 1, false, mvpMatrix, 0);
        GLES30.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, modelMatrix, 0);
        GLES30.glUniform4fv(shader.uBaseColorLoc, 1, color, 0);
        GLES30.glUniform3fv(shader.uLightDirLoc, 1, lightDir, 0);
        GLES30.glUniform3fv(shader.uViewPosLoc, 1, viewPos, 0);
        GLES30.glUniform1f(shader.uAspectLoc, aspect);
        GLES30.glUniform1i(shader.uCrossingCountLoc, crossingLight.spotCount);
        if (crossingLight.spotCount > 0) {
            GLES30.glUniform4fv(shader.uCrossingsLoc, crossingLight.spotCount, crossingLight.spots, 0);
        }

        int strideBytes = 8 * 4;
        vertexBuffer.position(0);
        GLES30.glVertexAttribPointer(shader.aPositionLoc, 3, GLES30.GL_FLOAT, false, strideBytes, vertexBuffer);
        GLES30.glEnableVertexAttribArray(shader.aPositionLoc);

        vertexBuffer.position(3);
        GLES30.glVertexAttribPointer(shader.aNormalLoc, 3, GLES30.GL_FLOAT, false, strideBytes, vertexBuffer);
        GLES30.glEnableVertexAttribArray(shader.aNormalLoc);

        vertexBuffer.position(6);
        GLES30.glVertexAttribPointer(shader.aTexCoordLoc, 2, GLES30.GL_FLOAT, false, strideBytes, vertexBuffer);
        GLES30.glEnableVertexAttribArray(shader.aTexCoordLoc);

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, indexBuffer);

        GLES30.glDisableVertexAttribArray(shader.aPositionLoc);
        GLES30.glDisableVertexAttribArray(shader.aNormalLoc);
        GLES30.glDisableVertexAttribArray(shader.aTexCoordLoc);
    }

    private void buildIndices(int splinePointCount, int indexCount) {
        if (indexBuffer == null || indexBuffer.capacity() < indexCount) {
            indexBuffer = ByteBuffer.allocateDirect(indexCount * 2)
                    .order(ByteOrder.nativeOrder())
                    .asShortBuffer();
        } else {
            indexBuffer.clear();
        }

        int stride = RADIAL_SEGMENTS + 1;
        for (int i = 0; i < splinePointCount - 1; i++) {
            for (int r = 0; r < RADIAL_SEGMENTS; r++) {
                short current = (short) (i * stride + r);
                short next = (short) (current + stride);
                indexBuffer.put(current).put(next).put((short) (current + 1));
                indexBuffer.put((short) (current + 1)).put(next).put((short) (next + 1));
            }
        }
        indexBuffer.flip();
        indexedSplinePointCount = splinePointCount;
    }
}