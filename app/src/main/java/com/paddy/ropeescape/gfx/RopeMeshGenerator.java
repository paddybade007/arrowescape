package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;

import com.paddy.ropeescape.game.CordFinish;
import com.paddy.ropeescape.game.Rope;
import com.paddy.ropeescape.physics.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Streams changed tube meshes and their contact shadows while keeping settled cords on the GPU. */
final class RopeMeshGenerator {
    private static final int SIDES = 14;
    private static final int RING = SIDES + 1;
    private static final int VERTEX_FLOATS = 12;
    private static final int SHADOW_COLUMNS = 6;
    private static final float[] SHADOW_OFFSETS = {-1.65f, -1.02f, -0.48f, 0.48f, 1.02f, 1.65f};
    private static final float[] SHADOW_ALPHAS = {0f, 0.30f, 0.95f, 0.95f, 0.30f, 0f};

    private static final String SHADOW_VERTEX = """
            #version 300 es
            layout(location=0) in vec3 a_Position;
            layout(location=1) in float a_Opacity;
            uniform mat4 u_VP;
            out mediump vec2 v_BoardPosition;
            out mediump float v_Opacity;
            void main() {
                v_BoardPosition = a_Position.xy;
                v_Opacity = a_Opacity;
                gl_Position = u_VP * vec4(a_Position, 1.0);
            }
            """;
    private static final String SHADOW_FRAGMENT = """
            #version 300 es
            precision mediump float;
            uniform vec3 u_Tray;
            in mediump vec2 v_BoardPosition;
            in mediump float v_Opacity;
            out vec4 fragColor;
            void main() {
                float radius = u_Tray.z;
                vec2 q = abs(v_BoardPosition) - u_Tray.xy + 1.3 * radius;
                float edge = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.91 * radius;
                float floorMask = 1.0 - smoothstep(-0.08 * radius, 0.0, edge);
                fragColor = vec4(0.16, 0.12, 0.10, v_Opacity * floorMask);
            }
            """;

    private final float[] cosine = new float[RING];
    private final float[] sine = new float[RING];
    private final Vector3 normal = new Vector3();
    private final Vector3 binormal = new Vector3();
    private final Vector3 tangent = new Vector3();
    private final Map<Rope, Mesh> meshes = new HashMap<>();
    private final List<Mesh> pool = new ArrayList<>();
    private final int[] names = new int[3];
    private final int tubeIndices;
    private final int shadowIndices;
    private final int shadowProgram;
    private final int shadowVp;
    private final int shadowTray;
    private FloatBuffer vertices;
    private FloatBuffer shadowVertices;
    private int indexedPointCount;

    private static final class Mesh {
        final Vector3 startNormal = new Vector3(0f, 0f, 1f);
        Rope rope;
        long revision;
        int tubeVertexArray;
        int shadowVertexArray;
        int tubeBuffer;
        int shadowBuffer;
        int tubeBytes;
        int shadowBytes;
        int pointCount;
        int usedFrame;
    }

    private int frame;

    RopeMeshGenerator() {
        for (int side = 0; side <= SIDES; side++) {
            double angle = 2.0 * Math.PI * (side % SIDES) / SIDES;
            cosine[side] = (float) Math.cos(angle);
            sine[side] = (float) Math.sin(angle);
        }
        GLES30.glGenBuffers(2, names, 0);
        tubeIndices = names[0];
        shadowIndices = names[1];
        shadowProgram = ShaderUtils.createProgram(SHADOW_VERTEX, SHADOW_FRAGMENT);
        shadowVp = GLES30.glGetUniformLocation(shadowProgram, "u_VP");
        shadowTray = GLES30.glGetUniformLocation(shadowProgram, "u_Tray");
    }

    void prepare(List<Rope> ropes, float[] lightDir) {
        frame++;
        // Spans use different sample counts. Grow shared index buffers at most once per frame.
        int longest = indexedPointCount;
        for (int i = 0; i < ropes.size(); i++) {
            Vector3[] points = ropes.get(i).getRenderPoints();
            if (points != null) longest = Math.max(longest, points.length);
        }
        if (longest > indexedPointCount) growBuffers(longest);
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            Vector3[] points = rope.getRenderPoints();
            if (points == null || points.length < 2) continue;
            Mesh mesh = meshes.get(rope);
            if (mesh == null) {
                mesh = acquireMesh(rope);
                meshes.put(rope, mesh);
            }
            mesh.usedFrame = frame;
            long revision = rope.getRenderRevision();
            if (mesh.revision == revision) continue;
            rebuild(mesh, points, rope.physics.ropeRadius * rope.getReleaseScale(), lightDir);
            mesh.revision = revision;
        }

        for (int i = 0; i < pool.size(); i++) {
            Mesh mesh = pool.get(i);
            if (mesh.rope != null && mesh.usedFrame != frame) {
                meshes.remove(mesh.rope);
                mesh.rope = null;
            }
        }
    }

    private Mesh acquireMesh(Rope rope) {
        for (int i = 0; i < pool.size(); i++) {
            Mesh mesh = pool.get(i);
            if (mesh.rope == null) {
                mesh.rope = rope;
                mesh.revision = Long.MAX_VALUE;
                mesh.startNormal.set(0f, 0f, 1f);
                return mesh;
            }
        }
        Mesh mesh = new Mesh();
        mesh.rope = rope;
        mesh.revision = Long.MAX_VALUE;
        GLES30.glGenBuffers(2, names, 0);
        mesh.tubeBuffer = names[0];
        mesh.shadowBuffer = names[1];
        GLES30.glGenVertexArrays(2, names, 0);
        mesh.tubeVertexArray = names[0];
        mesh.shadowVertexArray = names[1];

        configureVertexArray(mesh.tubeVertexArray, mesh.tubeBuffer, tubeIndices, VERTEX_FLOATS, 3);
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, VERTEX_FLOATS * Float.BYTES, 6 * Float.BYTES);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, VERTEX_FLOATS * Float.BYTES, 8 * Float.BYTES);
        GLES30.glEnableVertexAttribArray(3);
        configureVertexArray(mesh.shadowVertexArray, mesh.shadowBuffer, shadowIndices, 4, 1);
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
        pool.add(mesh);
        return mesh;
    }

    private static void configureVertexArray(int array, int vertexBuffer, int indexBuffer,
                                             int stride, int secondAttributeSize) {
        GLES30.glBindVertexArray(array);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vertexBuffer);
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride * Float.BYTES, 0);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(1, secondAttributeSize, GLES30.GL_FLOAT, false,
                stride * Float.BYTES, 3 * Float.BYTES);
        GLES30.glEnableVertexAttribArray(1);
    }

    private void growBuffers(int pointCount) {
        indexedPointCount = pointCount;
        vertices = allocateFloats(pointCount * RING * VERTEX_FLOATS);
        shadowVertices = allocateFloats(pointCount * SHADOW_COLUMNS * 4);
        uploadIndices(tubeIndices, pointCount, RING);
        uploadIndices(shadowIndices, pointCount, SHADOW_COLUMNS);
    }

    private static FloatBuffer allocateFloats(int count) {
        return ByteBuffer.allocateDirect(count * Float.BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static void uploadIndices(int buffer, int pointCount, int columns) {
        int count = (pointCount - 1) * (columns - 1) * 6;
        ShortBuffer indices = ByteBuffer.allocateDirect(count * Short.BYTES)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        for (int i = 0; i < pointCount - 1; i++) {
            for (int column = 0; column < columns - 1; column++) {
                int a = i * columns + column;
                int b = a + columns;
                indices.put((short) a).put((short) (a + 1)).put((short) b);
                indices.put((short) (a + 1)).put((short) (b + 1)).put((short) b);
            }
        }
        indices.flip();
        // Buffer storage is independent of which target will use it for drawing.
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, count * Short.BYTES, indices, GLES30.GL_STATIC_DRAW);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }

    private void rebuild(Mesh mesh, Vector3[] points, float radius, float[] light) {
        vertices.clear();
        shadowVertices.clear();
        normal.set(mesh.startNormal);
        float shadowZ = BoardRenderer.SURFACE_Z + 0.004f;
        float shadowX = -light[0] / light[2] * 0.64f;
        float shadowY = -light[1] / light[2] * 0.64f;
        float oldShadowNormalX = 0f;
        float oldShadowNormalY = 1f;
        float distance = 0f;
        float inversePeriod = 0.33f / Math.max(radius, 0.025f);
        for (int i = 0; i < points.length; i++) {
            Vector3 center = points[i];
            Vector3 before = points[Math.max(0, i - 1)];
            Vector3 after = points[Math.min(i + 1, points.length - 1)];
            distance += center.distance(before);
            float lengthCoordinate = distance * inversePeriod;
            tangent.set(after).sub(before);
            if (tangent.lengthSquared() < 1e-8f) tangent.set(0f, 1f, 0f);
            tangent.normalize();
            // Parallel transport keeps the cross section round through drags and tight folds.
            binormal.set(tangent).cross(normal);
            if (binormal.lengthSquared() < 1e-6f) {
                if (Math.abs(tangent.z) < 0.9f) normal.set(0f, 0f, 1f);
                else normal.set(1f, 0f, 0f);
                binormal.set(tangent).cross(normal);
            }
            binormal.normalize();
            normal.set(binormal).cross(tangent).normalize();
            // Reuse the starting frame across updates so a steep first segment cannot spin the surface.
            if (i == 0) mesh.startNormal.set(normal);

            // Seat the tube ends cleanly into the center dome caps without plunging below the base.
            boolean atEnd = i == 0 || i == points.length - 1;
            float ringZ = atEnd ? center.z + 0.30f * radius : center.z;
            for (int side = 0; side <= SIDES; side++) {
                float c = cosine[side];
                float s = sine[side];
                float nx = c * normal.x + s * binormal.x;
                float ny = c * normal.y + s * binormal.y;
                float nz = c * normal.z + s * binormal.z;
                vertices.put(center.x + nx * radius).put(center.y + ny * radius)
                        .put(ringZ + nz * radius).put(nx).put(ny).put(nz)
                        .put((float) side / SIDES).put(lengthCoordinate)
                        .put(tangent.x).put(tangent.y).put(tangent.z).put(radius);
            }

            float height = Math.max(0f, center.z - shadowZ);
            float dx = after.x - before.x + shadowX * (after.z - before.z);
            float dy = after.y - before.y + shadowY * (after.z - before.z);
            float lengthSquared = dx * dx + dy * dy;
            if (lengthSquared > 1e-8f) {
                float inverseLength = 1f / (float) Math.sqrt(lengthSquared);
                oldShadowNormalX = -dy * inverseLength;
                oldShadowNormalY = dx * inverseLength;
            }
            float width = radius * (0.94f + Math.min(0.65f, height * 1.25f));
            float opacity = Math.min(1f, radius * 24f) * 0.24f / (1f + height * 3.8f);
            float x = center.x + shadowX * height;
            float y = center.y + shadowY * height;
            for (int column = 0; column < SHADOW_COLUMNS; column++) {
                float offset = width * SHADOW_OFFSETS[column];
                shadowVertices.put(x + oldShadowNormalX * offset).put(y + oldShadowNormalY * offset)
                        .put(shadowZ).put(opacity * SHADOW_ALPHAS[column]);
            }
        }
        vertices.flip();
        shadowVertices.flip();
        mesh.tubeBytes = upload(mesh.tubeBuffer, mesh.tubeBytes, vertices);
        mesh.shadowBytes = upload(mesh.shadowBuffer, mesh.shadowBytes, shadowVertices);
        mesh.pointCount = points.length;
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }

    private static int upload(int buffer, int capacity, FloatBuffer data) {
        int bytes = data.remaining() * Float.BYTES;
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer);
        // Orphan changed storage so the GL thread can submit while the GPU finishes the previous frame.
        capacity = Math.max(capacity, bytes);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capacity, null, GLES30.GL_STREAM_DRAW);
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, bytes, data);
        return capacity;
    }

    void drawShadows(List<Rope> ropes, float[] viewProjection, float halfWidth, float halfDepth, float radius) {
        if (shadowProgram == 0) return;
        GLES30.glUseProgram(shadowProgram);
        GLES30.glUniformMatrix4fv(shadowVp, 1, false, viewProjection, 0);
        GLES30.glUniform3f(shadowTray, halfWidth, halfDepth, radius);
        for (int i = 0; i < ropes.size(); i++) {
            Mesh mesh = meshes.get(ropes.get(i));
            if (mesh == null) continue;
            GLES30.glBindVertexArray(mesh.shadowVertexArray);
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, (mesh.pointCount - 1) * (SHADOW_COLUMNS - 1) * 6,
                    GLES30.GL_UNSIGNED_SHORT, 0);
        }
        GLES30.glBindVertexArray(0);
    }

    void drawCords(List<Rope> ropes, RopeShader shader, RopeCrossingLighting lighting,
                   float[] vp, float[] lightDir, float[] viewPos, float width, float height, CordFinish finish) {
        shader.begin(vp, lightDir, viewPos, width, height, finish);
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            Mesh mesh = meshes.get(rope);
            if (mesh == null) continue;
            shader.setMaterial(rope.getColorRGBA(), lighting.get(i));
            GLES30.glBindVertexArray(mesh.tubeVertexArray);
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, (mesh.pointCount - 1) * SIDES * 6,
                    GLES30.GL_UNSIGNED_SHORT, 0);
        }
        GLES30.glBindVertexArray(0);
    }
}
