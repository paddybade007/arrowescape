package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;

import com.paddy.ropeescape.physics.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.Locale;

public class AnchorRenderer {
    private static final int SLICES = 48;
    private static final int DOME_RINGS = 14;
    private static final int INSTANCE_FLOATS = 8;
    private static final int INSTANCE_STRIDE = INSTANCE_FLOATS * Float.BYTES;

    private static final float MOVABLE_BASE_SCALE = 1.26f;
    private static final float FIXED_BASE_SCALE = 1.13f;
    private static final float MOVABLE_DOME_RADIUS = 0.482f * MOVABLE_BASE_SCALE;
    private static final float FIXED_DOME_RADIUS = 0.515f * FIXED_BASE_SCALE;
    private static final float MOVABLE_DOME_HEIGHT = 0.49f;
    private static final float FIXED_DOME_HEIGHT = 0.45f;
    private static final float BASE_Z_OFFSET = -0.008f;
    private static final float DOME_Z_OFFSET = -0.006f;

    private static final String BASE_VERTEX_SHADER = String.format(Locale.US, """
            #version 300 es
            uniform mat4 u_VP;
            layout(location = 2) in vec4 a_Anchor;
            layout(location = 3) in vec4 a_Color;
            out mediump vec2 v_Local;
            flat out mediump vec4 v_Color;
            flat out highp int v_Fixed;
            void main() {
                vec2 corner = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
                v_Local = corner * 1.04;
                v_Color = a_Color;
                v_Fixed = a_Anchor.w < 0.0 ? 1 : 0;
                float radius = abs(a_Anchor.w);
                float baseScale = v_Fixed != 0 ? %.4f : %.4f;
                vec2 xy = a_Anchor.xy + v_Local * (radius * baseScale);
                gl_Position = u_VP * vec4(xy, a_Anchor.z + %.4f, 1.0);
            }
            """, FIXED_BASE_SCALE, MOVABLE_BASE_SCALE, BASE_Z_OFFSET);

    private static final String BASE_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform vec3 u_Light;
            in mediump vec2 v_Local;
            flat in mediump vec4 v_Color;
            flat in highp int v_Fixed;
            out vec4 fragColor;

            vec4 renderFixedScrew(vec2 p) {
                vec2 ap = abs(p);
                vec2 ep = ap.x > ap.y ? ap : ap.yx;
                const float SIN_EAR = 0.3616;
                const float COS_EAR = 0.9323;
                float earSide = ep.y * COS_EAR - ep.x * SIN_EAR;
                float r = length(p);
                float shape = r - 1.0;

                float aa = max(fwidth(shape), 0.008);
                float halfAA = 0.5 * aa;
                float alpha = 1.0 - smoothstep(-halfAA, halfAA, shape);
                if (alpha < 0.02) discard;

                vec2 lightDir = normalize(vec2(-0.30, 0.95));
                float topLight = clamp(0.5 + 0.5 * dot(p, lightDir), 0.0, 1.0);
                float radialLight = clamp(0.5 + 0.5 * dot(p / max(r, 0.001), lightDir), 0.0, 1.0);

                // Medium cool gunmetal diagonal corner plates.
                vec3 plateColor = mix(vec3(0.30, 0.31, 0.34), vec3(0.45, 0.46, 0.49), topLight);
                plateColor *= 0.92 + 0.10 * (1.0 - smoothstep(-0.12, 0.0, shape));

                // Darker charcoal slate cardinal ear brackets.
                vec3 earColor = mix(vec3(0.20, 0.22, 0.26), vec3(0.34, 0.37, 0.41), 0.45 * topLight + 0.55 * radialLight);
                float earEdge = max(fwidth(earSide), 0.008);
                float inEar = 1.0 - smoothstep(-0.5 * earEdge, 0.5 * earEdge, earSide);
                vec3 color = mix(plateColor, earColor, inEar);

                vec3 ink = vec3(0.05, 0.06, 0.08);
                // Thin dark radial seams between ear tabs and diagonal corner plates.
                float seam = (1.0 - smoothstep(0.015 - 0.5 * earEdge, 0.024 + 0.5 * earEdge, abs(earSide)))
                           * smoothstep(0.48, 0.56, r);
                color = mix(color, ink, seam * 0.92);

                // Crisp circular silver rivets centered inside the four cardinal ear tabs.
                vec2 rivetPos = ep - vec2(0.755, 0.0);
                float rivetDist = length(rivetPos);
                float rivetAA = max(fwidth(rivetDist), 0.008);
                float rivetMask = 1.0 - smoothstep(0.160 - 0.5 * rivetAA, 0.160 + 0.5 * rivetAA, rivetDist);
                float rivetBorder = (1.0 - smoothstep(0.178 - 0.5 * rivetAA, 0.178 + 0.5 * rivetAA, rivetDist));
                float rivetLit = clamp(0.5 + 0.5 * dot(p - p / max(r, 0.001) * 0.02, lightDir), 0.0, 1.0);
                float rivetTop = clamp(0.5 + 0.55 * (p.y - (ap.x > ap.y ? 0.0 : sign(p.y) * 0.755)) / 0.16, 0.0, 1.0);
                vec3 rivetColor = mix(vec3(0.58, 0.60, 0.64), vec3(0.78, 0.81, 0.85),
                                      0.55 * rivetLit + 0.45 * rivetTop);
                rivetColor *= 1.0 - 0.14 * smoothstep(0.11, 0.16, rivetDist);
                color = mix(color, ink, rivetBorder * 0.95);
                color = mix(color, rivetColor, rivetMask);

                // Bold inner circular border around the central metallic dome.
                float rAA = max(fwidth(r), 0.008);
                float innerBorder = 1.0 - smoothstep(0.568 - 0.5 * rAA, 0.568 + 0.5 * rAA, r);
                color = mix(color, vec3(0.03, 0.03, 0.04), innerBorder);

                // Dark outer border around the circular screw plate.
                float outerBorder = smoothstep(-0.044 - halfAA, -0.044 + halfAA, shape);
                color = mix(color, ink, outerBorder);

                return vec4(color, alpha * v_Color.a);
            }

            void main() {
                if (v_Fixed != 0) {
                    fragColor = renderFixedScrew(v_Local);
                    return;
                }

                vec2 p = v_Local;
                float r = length(p);
                float aa = max(fwidth(r), 0.008);
                float edge = 0.5 * aa;
                float alpha = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, r);
                if (alpha < 0.02) discard;

                vec3 dye = v_Color.rgb;
                vec3 ink = vec3(0.035, 0.035, 0.045);
                vec3 grooveInk = mix(vec3(0.025, 0.025, 0.035), dye * 0.22, 0.45);

                vec2 lightDir = normalize(mix(normalize(u_Light.xy), vec2(0.0, 1.0), 0.58));
                float sky = clamp(0.5 + 0.5 * dot(p / max(r, 0.001), lightDir), 0.0, 1.0);

                // Rounded cushion/torus shading across the outer colored ring (r = 0.525..0.905).
                float ringT = clamp((r - 0.525) / (0.905 - 0.525), 0.0, 1.0);
                float cushion = 1.0 - 0.30 * pow(2.0 * ringT - 1.0, 2.0);
                float sheen = pow(sky, 1.8) * smoothstep(0.10, 0.48, ringT) * (1.0 - smoothstep(0.58, 0.96, ringT));
                vec3 ringColor = dye * (0.72 + 0.36 * sky) * cushion + vec3(0.13) * sheen;
                // Slightly deepen the inner and outer walls next to the dark ink circles.
                float ringAO = 1.0 - 0.16 * (1.0 - smoothstep(0.0, 0.18, ringT))
                                   - 0.16 * smoothstep(0.82, 1.0, ringT);
                ringColor *= ringAO;

                // Inner dark groove circle separates the outer ring from the raised center dome.
                vec3 color = mix(dye * 0.35, grooveInk, smoothstep(0.455 - edge, 0.468 + edge, r));
                color = mix(color, ringColor, smoothstep(0.525 - edge, 0.525 + edge, r));
                color = mix(color, ink, smoothstep(0.905 - edge, 0.905 + edge, r));

                fragColor = vec4(color, alpha * v_Color.a);
            }
            """;

    private static final String DOME_VERTEX_SHADER = String.format(Locale.US, """
            #version 300 es
            uniform mat4 u_VP;
            layout(location = 0) in vec3 a_Position;
            layout(location = 1) in vec3 a_Normal;
            layout(location = 2) in vec4 a_Anchor;
            layout(location = 3) in vec4 a_Color;
            out highp vec3 v_Position;
            out mediump vec3 v_Normal;
            out mediump vec2 v_LocalXY;
            flat out mediump vec4 v_Color;
            flat out highp int v_Fixed;
            void main() {
                float radius = abs(a_Anchor.w);
                v_Fixed = a_Anchor.w < 0.0 ? 1 : 0;
                float domeRadius = v_Fixed != 0 ? %.4f : %.4f;
                float domeHeight = v_Fixed != 0 ? %.4f : %.4f;
                vec3 offset = vec3(a_Position.xy * (radius * domeRadius),
                                   a_Position.z * (radius * domeHeight));
                v_Position = a_Anchor.xyz + vec3(0.0, 0.0, %.4f) + offset;
                // Adjust hemisphere normal for dome aspect ratio so shading stays smooth and spherical.
                v_Normal = normalize(vec3(a_Normal.xy * domeHeight, a_Normal.z * domeRadius));
                v_LocalXY = a_Position.xy;
                v_Color = a_Color;
                gl_Position = u_VP * vec4(v_Position, 1.0);
            }
            """, FIXED_DOME_RADIUS, MOVABLE_DOME_RADIUS,
            FIXED_DOME_HEIGHT, MOVABLE_DOME_HEIGHT, DOME_Z_OFFSET);

    private static final String DOME_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform vec3 u_Light;
            uniform vec3 u_ViewPosition;
            in highp vec3 v_Position;
            in mediump vec3 v_Normal;
            in mediump vec2 v_LocalXY;
            flat in mediump vec4 v_Color;
            flat in highp int v_Fixed;
            out vec4 fragColor;

            void main() {
                vec3 N = normalize(v_Normal);
                vec3 L = normalize(mix(normalize(u_Light), normalize(vec3(-0.22, 0.44, 0.87)), 0.55));
                vec3 V = normalize(u_ViewPosition - v_Position);
                vec3 H = normalize(L + V);

                float r = length(v_LocalXY);
                float ndl = max(dot(N, L), 0.0);
                float ndh = max(dot(N, H), 0.0);
                float edgeAO = 1.0 - smoothstep(0.60, 1.0, r);

                if (v_Fixed != 0) {
                    // Satin metallic grey spherical dome with subtle top specular dot.
                    vec3 base = mix(vec3(0.24, 0.25, 0.27), vec3(0.57, 0.58, 0.60),
                                    clamp(ndl * 0.85 + 0.15, 0.0, 1.0));
                    base *= 0.64 + 0.40 * edgeAO;
                    float broad = pow(ndh, 10.0) * 0.12;
                    float glint = pow(ndh, 48.0) * 0.34;
                    vec3 color = base + vec3(0.95, 0.96, 0.98) * (broad + glint);
                    color *= 1.0 - 0.30 * smoothstep(0.88, 1.0, r);
                    fragColor = vec4(color, v_Color.a);
                    return;
                }

                // Vivid glossy colored dome matching the rope color and reference ball cap.
                vec3 dye = v_Color.rgb;
                float lit = clamp(ndl * 0.78 + 0.26, 0.0, 1.0);
                vec3 color = dye * (0.60 + 0.48 * lit) * (0.68 + 0.34 * edgeAO);
                float broad = pow(ndh, 12.0) * 0.16;
                float glint = pow(ndh, 44.0) * 0.24;
                color += vec3(1.0, 0.99, 0.97) * (broad + glint);
                color *= 1.0 - 0.26 * smoothstep(0.89, 1.0, r);
                fragColor = vec4(color, v_Color.a);
            }
            """;

    private static final String SHADOW_VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_VP;
            uniform vec3 u_Light;
            uniform float u_PlaneZ;
            layout(location = 2) in vec4 a_Anchor;
            out mediump vec2 v_Local;
            out mediump float v_Strength;
            out highp vec2 v_World;
            void main() {
                v_Local = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
                float radius = abs(a_Anchor.w);
                bool fixedAnchor = a_Anchor.w < 0.0;
                float height = max(0.0, a_Anchor.z - u_PlaneZ);
                float centerHeight = height + radius * 0.16;
                vec2 center = a_Anchor.xy - u_Light.xy * (centerHeight / u_Light.z);
                float spread = (fixedAnchor ? 1.32 : 1.44) * radius + 0.24 * height;
                v_Strength = (fixedAnchor ? 0.20 : 0.18) / (1.0 + 2.0 * height);
                v_World = center + v_Local * spread;
                gl_Position = u_VP * vec4(v_World, u_PlaneZ, 1.0);
            }
            """;

    private static final String SHADOW_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            in mediump vec2 v_Local;
            in mediump float v_Strength;
            in highp vec2 v_World;
            uniform highp vec3 u_Tray;
            out vec4 fragColor;
            void main() {
                float d = length(v_Local);
                float shadow = 1.0 - smoothstep(0.62, 1.0, d);
                highp vec2 q = abs(v_World) - u_Tray.xy + 1.3 * u_Tray.z;
                highp float edge = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.91 * u_Tray.z;
                float floorMask = 1.0 - smoothstep(-0.08 * u_Tray.z, 0.0, edge);
                fragColor = vec4(0.14, 0.14, 0.18, v_Strength * shadow * shadow * floorMask);
            }
            """;

    private final int baseProgram, baseVp, baseLight, baseVao;
    private final int domeProgram, domeVp, domeLight, domeViewPosition, domeVao;
    private final int shadowProgram, shadowVp, shadowLight, shadowPlane, shadowTray, shadowVao;
    private final int instanceBuffer;
    private final int domeIndexCount;

    private float[] instances = new float[32 * INSTANCE_FLOATS];
    private FloatBuffer uploadData = allocateFloats(instances.length);
    private int capacity = 0;
    private int instanceCount;
    private int uploadedFloats;
    private int firstChanged = Integer.MAX_VALUE;
    private int afterLastChanged;

    public AnchorRenderer() {
        baseProgram = ShaderUtils.createProgram(BASE_VERTEX_SHADER, BASE_FRAGMENT_SHADER);
        baseVp = GLES30.glGetUniformLocation(baseProgram, "u_VP");
        baseLight = GLES30.glGetUniformLocation(baseProgram, "u_Light");

        domeProgram = ShaderUtils.createProgram(DOME_VERTEX_SHADER, DOME_FRAGMENT_SHADER);
        domeVp = GLES30.glGetUniformLocation(domeProgram, "u_VP");
        domeLight = GLES30.glGetUniformLocation(domeProgram, "u_Light");
        domeViewPosition = GLES30.glGetUniformLocation(domeProgram, "u_ViewPosition");

        shadowProgram = ShaderUtils.createProgram(SHADOW_VERTEX_SHADER, SHADOW_FRAGMENT_SHADER);
        shadowVp = GLES30.glGetUniformLocation(shadowProgram, "u_VP");
        shadowLight = GLES30.glGetUniformLocation(shadowProgram, "u_Light");
        shadowPlane = GLES30.glGetUniformLocation(shadowProgram, "u_PlaneZ");
        shadowTray = GLES30.glGetUniformLocation(shadowProgram, "u_Tray");

        int[] buffers = new int[3];
        int[] arrays = new int[3];
        GLES30.glGenBuffers(3, buffers, 0);
        GLES30.glGenVertexArrays(3, arrays, 0);
        instanceBuffer = buffers[2];
        baseVao = arrays[0];
        domeVao = arrays[1];
        shadowVao = arrays[2];

        GLES30.glBindVertexArray(domeVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[0]);
        FloatBuffer vertices = buildDomeVertices();
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.remaining() * Float.BYTES,
                vertices, GLES30.GL_STATIC_DRAW);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 6 * Float.BYTES, 0);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 6 * Float.BYTES, 3 * Float.BYTES);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glEnableVertexAttribArray(1);

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[1]);
        ShortBuffer indices = buildDomeIndices();
        domeIndexCount = indices.remaining();
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, domeIndexCount * Short.BYTES,
                indices, GLES30.GL_STATIC_DRAW);

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instanceBuffer);
        defineInstanceAttribute(2, 0);
        defineInstanceAttribute(3, 4 * Float.BYTES);

        GLES30.glBindVertexArray(baseVao);
        defineInstanceAttribute(2, 0);
        defineInstanceAttribute(3, 4 * Float.BYTES);

        GLES30.glBindVertexArray(shadowVao);
        defineInstanceAttribute(2, 0);
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
    }

    private static void defineInstanceAttribute(int location, int offset) {
        GLES30.glVertexAttribPointer(location, 4, GLES30.GL_FLOAT, false, INSTANCE_STRIDE, offset);
        GLES30.glEnableVertexAttribArray(location);
        GLES30.glVertexAttribDivisor(location, 1);
    }

    private static FloatBuffer buildDomeVertices() {
        FloatBuffer vertices = allocateFloats((DOME_RINGS + 1) * SLICES * 6);
        for (int ring = 0; ring <= DOME_RINGS; ring++) {
            double phi = (ring * Math.PI * 0.5) / DOME_RINGS;
            float r = (float) Math.cos(phi);
            float z = (float) Math.sin(phi);
            for (int i = 0; i < SLICES; i++) {
                double angle = i * Math.PI * 2.0 / SLICES;
                float cos = (float) Math.cos(angle);
                float sin = (float) Math.sin(angle);
                vertices.put(cos * r).put(sin * r).put(z);
                vertices.put(cos * r).put(sin * r).put(z);
            }
        }
        vertices.flip();
        return vertices;
    }

    private static ShortBuffer buildDomeIndices() {
        int count = DOME_RINGS * SLICES * 6;
        ShortBuffer indices = ByteBuffer.allocateDirect(count * Short.BYTES)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        for (int ring = 0; ring < DOME_RINGS; ring++) {
            int lower = ring * SLICES;
            int upper = lower + SLICES;
            for (int i = 0; i < SLICES; i++) {
                int next = (i + 1) % SLICES;
                indices.put((short) (lower + i)).put((short) (lower + next)).put((short) (upper + i));
                indices.put((short) (lower + next)).put((short) (upper + next)).put((short) (upper + i));
            }
        }
        indices.flip();
        return indices;
    }

    public void beginFrame() {
        instanceCount = 0;
    }

    public void addAnchor(Vector3 position, float radius, float[] color, boolean fixed) {
        if (radius <= 0f) return;
        int offset = instanceCount * INSTANCE_FLOATS;
        if (offset == instances.length) {
            instances = Arrays.copyOf(instances, instances.length * 2);
            uploadData = allocateFloats(instances.length);
        }
        setInstanceValue(offset, position.x);
        setInstanceValue(offset + 1, position.y);
        setInstanceValue(offset + 2, position.z);
        setInstanceValue(offset + 3, fixed ? -radius : radius);
        for (int i = 0; i < 4; i++) setInstanceValue(offset + 4 + i, color[i]);
        instanceCount++;
    }

    private void setInstanceValue(int index, float value) {
        if (instances[index] != value) {
            instances[index] = value;
            firstChanged = Math.min(firstChanged, index);
            afterLastChanged = Math.max(afterLastChanged, index + 1);
        }
    }

    public void renderShadows(float[] vpMatrix, float[] lightDir,
                              float halfWidth, float halfDepth, float slotRadius) {
        if (instanceCount == 0 || shadowProgram == 0) return;
        uploadInstances();
        GLES30.glUseProgram(shadowProgram);
        GLES30.glUniformMatrix4fv(shadowVp, 1, false, vpMatrix, 0);
        GLES30.glUniform3fv(shadowLight, 1, lightDir, 0);
        GLES30.glUniform1f(shadowPlane, BoardRenderer.SURFACE_Z + 0.004f);
        GLES30.glUniform3f(shadowTray, halfWidth, halfDepth, slotRadius);
        GLES30.glBindVertexArray(shadowVao);
        GLES30.glDepthMask(false);
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, instanceCount);
        GLES30.glDepthMask(true);
        GLES30.glBindVertexArray(0);
    }

    public void renderAnchors(float[] vpMatrix, float[] lightDir, float[] viewPosition) {
        if (instanceCount == 0) return;
        uploadInstances();
        if (baseProgram != 0) {
            // Enable blending only so the 1px outer SDF silhouette edge anti-aliases cleanly.
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glUseProgram(baseProgram);
            GLES30.glUniformMatrix4fv(baseVp, 1, false, vpMatrix, 0);
            GLES30.glUniform3fv(baseLight, 1, lightDir, 0);
            GLES30.glBindVertexArray(baseVao);
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, instanceCount);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
        if (domeProgram != 0) {
            GLES30.glUseProgram(domeProgram);
            GLES30.glUniformMatrix4fv(domeVp, 1, false, vpMatrix, 0);
            GLES30.glUniform3fv(domeLight, 1, lightDir, 0);
            GLES30.glUniform3fv(domeViewPosition, 1, viewPosition, 0);
            GLES30.glBindVertexArray(domeVao);
            GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, domeIndexCount, GLES30.GL_UNSIGNED_SHORT,
                    0, instanceCount);
        }
        GLES30.glBindVertexArray(0);
    }

    private void uploadInstances() {
        if (firstChanged == Integer.MAX_VALUE && uploadedFloats == instanceCount * INSTANCE_FLOATS) return;
        int count = instanceCount * INSTANCE_FLOATS;
        int from = Math.min(firstChanged, uploadedFloats);
        int to = Math.max(afterLastChanged, count > uploadedFloats ? count : 0);
        if (capacity != instances.length) {
            capacity = instances.length;
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instanceBuffer);
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capacity * Float.BYTES,
                    null, GLES30.GL_DYNAMIC_DRAW);
            from = 0;
            to = count;
        }
        if (to > from) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instanceBuffer);
            uploadData.clear();
            uploadData.put(instances, from, to - from).flip();
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, from * Float.BYTES,
                    (to - from) * Float.BYTES, uploadData);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
        }
        uploadedFloats = count;
        firstChanged = Integer.MAX_VALUE;
        afterLastChanged = 0;
    }

    private static FloatBuffer allocateFloats(int count) {
        return ByteBuffer.allocateDirect(count * Float.BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
    }
}
