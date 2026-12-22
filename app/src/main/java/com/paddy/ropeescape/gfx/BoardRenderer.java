package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;

import com.paddy.ropeescape.game.BoardSlot;
import com.paddy.ropeescape.physics.PhysicsEngine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.List;

public class BoardRenderer {
    public static final float SURFACE_Z = PhysicsEngine.BOARD_SURFACE_Z;
    private static final int CORNER_SAMPLES = 8;
    private static final int PERIMETER_POINTS = 4 * (CORNER_SAMPLES + 1);
    private static final int FLOAT_BYTES = Float.BYTES;

    private static final String TRAY_VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_VP;
            layout(location = 0) in vec3 a_Position;
            layout(location = 1) in vec3 a_Normal;
            layout(location = 2) in float a_Finish;
            out highp vec3 v_Position;
            out mediump vec3 v_Normal;
            out mediump float v_Finish;
            void main() {
                v_Position = a_Position;
                v_Normal = a_Normal;
                v_Finish = a_Finish;
                gl_Position = u_VP * vec4(a_Position, 1.0);
            }
            """;

    private static final String TRAY_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform bool u_Wooden;
            in highp vec3 v_Position;
            in mediump vec3 v_Normal;
            in mediump float v_Finish;
            out vec4 fragColor;
            void main() {
                vec3 normal = normalize(v_Normal);
                vec3 light = normalize(vec3(-0.42, 0.55, 0.83));
                vec3 viewDir = normalize(vec3(0.0, -4.1, 9.5) - v_Position);
                float diffuse = max(dot(normal, light), 0.0);
                float specular = pow(max(dot(normal, normalize(light + viewDir)), 0.0), 24.0);
                vec3 finish = mix(vec3(0.61, 0.55, 0.46), vec3(0.94, 0.91, 0.84), v_Finish);
                if (u_Wooden) {
                    // Wide, low-contrast bands give the finish a directional grain.
                    float p = v_Position.y + 0.042 * sin(v_Position.x * 2.7 + v_Position.y);
                    float grain = sin(p * 26.0 + 0.44 * sin(p * 8.7))
                                  + 0.38 * sin(p * 63.0 + v_Position.x * 0.6);
                    finish = mix(vec3(0.52, 0.33, 0.19), vec3(0.83, 0.64, 0.42), v_Finish);
                    finish *= 1.0 + 0.032 * grain;
                }
                vec3 color = finish * (0.65 + 0.36 * diffuse)
                           + vec3(1.0, 0.97, 0.90) * (0.095 * specular);
                fragColor = vec4(color, 1.0);
            }
            """;

    private static final String SHADOW_VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_VP;
            uniform vec2 u_Extent;
            uniform vec3 u_Offset;
            out highp vec2 v_Local;
            void main() {
                vec2 corner = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
                v_Local = corner * u_Extent;
                gl_Position = u_VP * vec4(v_Local + u_Offset.xy, u_Offset.z, 1.0);
            }
            """;

    private static final String SHADOW_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform vec2 u_HalfSize;
            uniform float u_Radius;
            in highp vec2 v_Local;
            out vec4 fragColor;
            void main() {
                vec2 q = abs(v_Local) - u_HalfSize + u_Radius * 1.3;
                float edge = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - u_Radius * 1.3;
                float spread = 1.0 - smoothstep(-0.25, 0.72, edge / u_Radius);
                fragColor = vec4(0.18, 0.13, 0.09, 0.24 * spread * spread);
            }
            """;

    private static final String SLOT_VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_VP;
            uniform float u_Radius;
            uniform int u_Target;
            uniform int u_TargetState;
            layout(location = 0) in vec2 a_Center;
            out highp vec2 v_Local;
            flat out highp int v_TargetState;
            void main() {
                v_Local = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
                v_TargetState = gl_InstanceID == u_Target ? u_TargetState : 0;
                vec2 xy = a_Center + v_Local * u_Radius * 1.05;
                gl_Position = u_VP * vec4(xy, -0.0225, 1.0);
            }
            """;

    private static final String SLOT_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform bool u_Wooden;
            uniform bool u_Sunset;
            in highp vec2 v_Local;
            flat in highp int v_TargetState;
            out vec4 fragColor;
            void main() {
                highp float d = length(v_Local);
                if (u_Sunset) {
                    // Smooth only the boundary pixels of the hollow ring.
                    highp float halfPixel = max(0.5 * fwidth(d), 0.0001);
                    float rim = 1.0 - smoothstep(0.04 - halfPixel, 0.04 + halfPixel,
                                                 abs(d - 0.87));
                    vec3 color = vec3(128.0 / 255.0);
                    float alpha = 0.25 * rim;
                    if (v_TargetState != 0) {
                        color = v_TargetState == 1 ? vec3(0.65, 1.0, 0.91) : vec3(1.0, 0.40, 0.51);
                        alpha = 0.20 * (1.0 - d) + 0.94 * rim;
                    }
                    fragColor = vec4(color, alpha);
                    return;
                }
                if (d >= 0.99) discard;
                float along = dot(v_Local, vec2(-0.61, 0.79));
                float rim = smoothstep(0.78, 0.89, d);
                float wall = smoothstep(0.48, 0.79, d) * (1.0 - rim);
                vec3 floorColor = u_Wooden ? vec3(0.57, 0.41, 0.26) : vec3(0.73, 0.68, 0.59);
                vec3 rimColor = u_Wooden ? vec3(0.78, 0.59, 0.37) : vec3(0.91, 0.86, 0.75);
                vec3 color = mix(floorColor * (1.03 - wall * (0.26 + 0.21 * along)),
                                 rimColor * (1.0 + 0.05 * along), rim);
                if (v_TargetState != 0) {
                    vec3 targetColor = v_TargetState == 1 ? vec3(0.12, 0.58, 0.40)
                                                          : vec3(0.78, 0.27, 0.22);
                    float ring = smoothstep(0.77, 0.88, d);
                    color = mix(color, targetColor, 0.21 + 0.74 * ring);
                }
                fragColor = vec4(color, 1.0 - smoothstep(0.96, 0.99, d));
            }
            """;

    // Each ring has a width inset, elevation, outward and upward normal components, and finish.
    private static final float[][] TRAY_PROFILE = {
            {0.10f, -0.56f, 0.60f, -0.80f, 0.00f},
            {0.025f, -0.49f, 0.92f, -0.38f, 0.09f},
            {0.00f, -0.39f, 1.00f, 0.00f, 0.14f},
            {0.00f, -0.045f, 1.00f, 0.00f, 0.50f},
            {0.035f, 0.075f, 0.82f, 0.57f, 0.79f},
            {0.11f, 0.131f, 0.36f, 0.93f, 0.98f},
            {0.19f, 0.138f, 0.00f, 1.00f, 1.00f},
            {0.24f, 0.124f, -0.39f, 0.92f, 0.92f},
            {0.32f, 0.020f, -0.57f, 0.82f, 0.68f},
            {0.39f, 0.000f, 0.00f, 1.00f, 0.83f},
            {0.58f, 0.000f, 0.00f, 1.00f, 1.00f}
    };

    private final int trayProgram, trayVp, trayWooden, trayVao, trayBuffer;
    private final int shadowProgram, shadowVp, shadowExtent, shadowOffset, shadowSize, shadowRadius;
    private final int slotProgram, slotVp, slotRadius, slotWooden, slotSunset, slotTarget, slotTargetState;
    private final int slotVao, slotBuffer;
    private final int trayIndexCount;
    private float trayWidth, trayDepth, trayRadius;
    private BoardSlot firstSlot;
    private BoardSlot cachedTarget;
    private int cachedSlotCount;
    private int targetIndex = -1;

    public BoardRenderer() {
        trayProgram = ShaderUtils.createProgram(TRAY_VERTEX_SHADER, TRAY_FRAGMENT_SHADER);
        trayVp = GLES30.glGetUniformLocation(trayProgram, "u_VP");
        trayWooden = GLES30.glGetUniformLocation(trayProgram, "u_Wooden");

        shadowProgram = ShaderUtils.createProgram(SHADOW_VERTEX_SHADER, SHADOW_FRAGMENT_SHADER);
        shadowVp = GLES30.glGetUniformLocation(shadowProgram, "u_VP");
        shadowExtent = GLES30.glGetUniformLocation(shadowProgram, "u_Extent");
        shadowOffset = GLES30.glGetUniformLocation(shadowProgram, "u_Offset");
        shadowSize = GLES30.glGetUniformLocation(shadowProgram, "u_HalfSize");
        shadowRadius = GLES30.glGetUniformLocation(shadowProgram, "u_Radius");

        slotProgram = ShaderUtils.createProgram(SLOT_VERTEX_SHADER, SLOT_FRAGMENT_SHADER);
        slotVp = GLES30.glGetUniformLocation(slotProgram, "u_VP");
        slotRadius = GLES30.glGetUniformLocation(slotProgram, "u_Radius");
        slotWooden = GLES30.glGetUniformLocation(slotProgram, "u_Wooden");
        slotSunset = GLES30.glGetUniformLocation(slotProgram, "u_Sunset");
        slotTarget = GLES30.glGetUniformLocation(slotProgram, "u_Target");
        slotTargetState = GLES30.glGetUniformLocation(slotProgram, "u_TargetState");

        int[] buffers = new int[3];
        int[] arrays = new int[2];
        GLES30.glGenBuffers(3, buffers, 0);
        GLES30.glGenVertexArrays(2, arrays, 0);
        trayVao = arrays[0];
        trayBuffer = buffers[0];
        slotVao = arrays[1];
        slotBuffer = buffers[2];

        GLES30.glBindVertexArray(trayVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, trayBuffer);
        int trayStride = 7 * FLOAT_BYTES;
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, trayStride, 0);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, trayStride, 3 * FLOAT_BYTES);
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, trayStride, 6 * FLOAT_BYTES);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[1]);
        ShortBuffer indices = buildTrayIndices();
        trayIndexCount = indices.remaining();
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, trayIndexCount * Short.BYTES,
                indices, GLES30.GL_STATIC_DRAW);

        GLES30.glBindVertexArray(slotVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, slotBuffer);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 2 * FLOAT_BYTES, 0);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribDivisor(0, 1);
        resetBindings();
    }

    private static ShortBuffer buildTrayIndices() {
        int rings = TRAY_PROFILE.length;
        int indexCount = ((rings - 1) * 6 + 3) * PERIMETER_POINTS;
        ShortBuffer indices = ByteBuffer.allocateDirect(indexCount * Short.BYTES)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        short center = (short) (rings * PERIMETER_POINTS);
        for (int ring = 0; ring < rings - 1; ring++) {
            int lower = ring * PERIMETER_POINTS;
            int upper = lower + PERIMETER_POINTS;
            for (int i = 0; i < PERIMETER_POINTS; i++) {
                int next = (i + 1) % PERIMETER_POINTS;
                indices.put((short) (lower + i)).put((short) (lower + next)).put((short) (upper + i));
                indices.put((short) (lower + next)).put((short) (upper + next)).put((short) (upper + i));
            }
        }
        int floor = (rings - 1) * PERIMETER_POINTS;
        for (int i = 0; i < PERIMETER_POINTS; i++) {
            indices.put(center).put((short) (floor + i))
                    .put((short) (floor + (i + 1) % PERIMETER_POINTS));
        }
        indices.flip();
        return indices;
    }

    private void updateTrayMesh(float halfWidth, float halfDepth, float radius) {
        if (halfWidth == trayWidth && halfDepth == trayDepth && radius == trayRadius) return;
        trayWidth = halfWidth;
        trayDepth = halfDepth;
        trayRadius = radius;
        FloatBuffer vertices = allocateFloats((TRAY_PROFILE.length * PERIMETER_POINTS + 1) * 7);
        float cornerRadius = 1.3f * radius;
        for (float[] ring : TRAY_PROFILE) {
            float corner = cornerRadius - ring[0] * radius;
            float z = SURFACE_Z + ring[1] * radius;
            for (int quadrant = 0; quadrant < 4; quadrant++) {
                float cx = (quadrant == 0 || quadrant == 3 ? 1f : -1f) * (halfWidth - cornerRadius);
                float cy = (quadrant < 2 ? 1f : -1f) * (halfDepth - cornerRadius);
                for (int point = 0; point <= CORNER_SAMPLES; point++) {
                    double angle = (quadrant + (double) point / CORNER_SAMPLES) * Math.PI / 2.0;
                    float cos = (float) Math.cos(angle);
                    float sin = (float) Math.sin(angle);
                    vertices.put(cx + cos * corner).put(cy + sin * corner).put(z);
                    vertices.put(cos * ring[2]).put(sin * ring[2]).put(ring[3]).put(ring[4]);
                }
            }
        }
        vertices.put(0f).put(0f).put(SURFACE_Z).put(0f).put(0f).put(1f).put(1f).flip();
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, trayBuffer);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.remaining() * FLOAT_BYTES,
                vertices, GLES30.GL_STATIC_DRAW);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }

    public void renderPanel(float halfWidth, float halfDepth, float radius, boolean wooden, float[] vpMatrix) {
        if (shadowProgram != 0) {
            GLES30.glUseProgram(shadowProgram);
            GLES30.glUniformMatrix4fv(shadowVp, 1, false, vpMatrix, 0);
            GLES30.glUniform2f(shadowExtent, halfWidth + 0.72f * radius, halfDepth + 0.72f * radius);
            GLES30.glUniform3f(shadowOffset, 0.20f * radius, -0.28f * radius, SURFACE_Z - 0.57f * radius);
            GLES30.glUniform2f(shadowSize, halfWidth, halfDepth);
            GLES30.glUniform1f(shadowRadius, radius);
            GLES30.glDepthMask(false);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
            GLES30.glDepthMask(true);
        }
        if (trayProgram == 0) return;
        updateTrayMesh(halfWidth, halfDepth, radius);
        GLES30.glUseProgram(trayProgram);
        GLES30.glUniformMatrix4fv(trayVp, 1, false, vpMatrix, 0);
        GLES30.glUniform1i(trayWooden, wooden ? 1 : 0);
        GLES30.glBindVertexArray(trayVao);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, trayIndexCount, GLES30.GL_UNSIGNED_SHORT, 0);
        GLES30.glBindVertexArray(0);
    }

    public void renderSlots(List<BoardSlot> slots, float radius, boolean wooden, boolean sunset,
                            BoardSlot target,
                            boolean targetValid, float[] vpMatrix) {
        if (slotProgram == 0 || slots.isEmpty()) return;
        // A new level or restart replaces the BoardSlot objects in the reused list.
        if (firstSlot != slots.get(0) || cachedSlotCount != slots.size()) {
            cacheSlots(slots);
        }
        if (target != cachedTarget) {
            cachedTarget = target;
            targetIndex = target == null ? -1 : slots.indexOf(target);
        }
        GLES30.glUseProgram(slotProgram);
        GLES30.glUniformMatrix4fv(slotVp, 1, false, vpMatrix, 0);
        GLES30.glUniform1f(slotRadius, radius);
        GLES30.glUniform1i(slotWooden, wooden ? 1 : 0);
        GLES30.glUniform1i(slotSunset, sunset ? 1 : 0);
        GLES30.glUniform1i(slotTarget, targetIndex);
        GLES30.glUniform1i(slotTargetState, targetValid ? 1 : 2);
        GLES30.glBindVertexArray(slotVao);
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, cachedSlotCount);
        GLES30.glBindVertexArray(0);
    }

    private void cacheSlots(List<BoardSlot> slots) {
        firstSlot = slots.get(0);
        cachedSlotCount = slots.size();
        cachedTarget = null;
        targetIndex = -1;
        FloatBuffer centers = allocateFloats(cachedSlotCount * 2);
        for (int i = 0; i < cachedSlotCount; i++) {
            BoardSlot slot = slots.get(i);
            centers.put(slot.worldPos.x).put(slot.worldPos.y);
        }
        centers.flip();
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, slotBuffer);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, centers.remaining() * FLOAT_BYTES,
                centers, GLES30.GL_STATIC_DRAW);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }

    private static FloatBuffer allocateFloats(int count) {
        return ByteBuffer.allocateDirect(count * FLOAT_BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static void resetBindings() {
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }
}
