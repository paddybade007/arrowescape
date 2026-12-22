package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;

import com.paddy.ropeescape.game.CordFinish;

/** Cord finishes share the same tube geometry, depth and crossing shadows. */
final class RopeShader {
    private static final String VERTEX_SHADER = """
            #version 300 es
            layout(location=0) in vec3 a_Position;
            layout(location=1) in vec3 a_Normal;
            layout(location=2) in vec2 a_CordUv;
            uniform mat4 u_VP;
            out highp vec3 v_Position;
            out mediump vec3 v_Normal;
            layout(location=3) in vec4 a_TangentRadius;
            uniform mediump int u_Finish;
            out highp vec2 v_CordUv;
            out mediump vec3 v_Tangent;
            void main() {
                v_Position = a_Position;
                v_Normal = a_Normal;
                v_CordUv = a_CordUv;
                v_Tangent = a_TangentRadius.xyz;
                if (u_Finish == 1) {
                    // A ply repeats in roughly 0.84 diameters along the arc.
                    v_CordUv.y *= 1.8;
                    float wave = cos(6.2831853 * (3.0 * v_CordUv.x + v_CordUv.y));
                    v_Position += a_Normal * (a_TangentRadius.w * (0.012 + 0.043 * wave));
                }
                gl_Position = u_VP * vec4(v_Position, 1.0);
            }
            """;

    private static final String FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform vec4 u_BaseColor;
            uniform vec3 u_Light;
            uniform vec3 u_Eye;
            uniform highp mat4 u_VP;
            uniform highp vec3 u_Screen;
            uniform int u_CrossingCount;
            uniform mediump int u_Finish;
            #define MAX_SPOTS %d
            uniform highp vec4 u_Crossings[MAX_SPOTS];
            uniform highp float u_DepthLimits[MAX_SPOTS];
            in highp vec3 v_Position;
            in mediump vec3 v_Normal;
            in highp vec2 v_CordUv;
            in mediump vec3 v_Tangent;
            out vec4 fragColor;
            void main() {
                vec3 normal = normalize(v_Normal);
                vec3 view = normalize(u_Eye - v_Position);
                vec3 halfway = normalize(u_Light + view);
                float lit = clamp(dot(normal, u_Light) * 0.78 + 0.22, 0.0, 1.0);
                float gloss = max(dot(normal, halfway), 0.0);
                float broad = pow(gloss, 7.0);
                float highlight = 0.052 * broad;
                float textureShade = 1.0;
                if (u_Finish == 1) {
                    // Rotate the shading normal across each rounded strand. The two
                    // components follow the circumferential and axial phase gradients.
                    highp float phase = 3.0 * v_CordUv.x + v_CordUv.y;
                    float coverage = 1.0 - smoothstep(0.18, 0.48, fwidth(phase));
                    float arc = fract(phase + 0.5) - 0.5;
                    float seam = smoothstep(0.36, 0.50, abs(arc));
                    vec3 axis = normalize(v_Tangent);
                    vec3 across = 0.63 * cross(axis, normal) + 0.78 * axis;
                    vec3 ply = normalize(normal + across * (0.91 * arc * coverage));
                    float facing = clamp(dot(normal, view), 0.0, 1.0);
                    float edge = smoothstep(0.06, 0.64, facing);
                    float crown = 1.0 - smoothstep(0.10, 0.49, abs(arc));
                    lit = clamp(dot(ply, u_Light) * 0.70 + 0.37, 0.0, 1.0);
                    textureShade = (0.43 + 0.63 * edge)
                            * (1.0 + coverage * (0.065 * crown - 0.28 * seam));
                    float shine = clamp(dot(ply, halfway), 0.0, 1.0);
                    float streak = pow(shine, 52.0) * (0.22 + 0.78 * crown);
                    highlight = (0.10 * pow(shine, 9.0) + 0.54 * streak)
                            * (1.0 - seam * coverage) * edge;
                } else if (u_Finish == 2) {
                    float rib = 12.0 * v_CordUv.x;
                    float coverage = 1.0 - smoothstep(0.12, 0.45, fwidth(rib));
                    textureShade += 0.075 * coverage * cos(6.2831853 * rib);
                    highlight = 0.09 * broad + 0.05 * pow(gloss, 18.0);
                }
                float bounce = (1.0 - lit) * max(normal.y * -0.55 + normal.x * 0.3, 0.0);
                vec3 dye = mix(u_BaseColor.rgb, vec3(0.77, 0.74, 0.69), u_Finish == 1 ? 0.025 : 0.10);
                vec3 color = dye * (0.49 + 0.49 * lit + 0.08 * bounce) * textureShade;
                color += highlight * vec3(1.0, 0.94, 0.86);
                highp vec2 screen = (2.0 * gl_FragCoord.xy - u_Screen.xy) * u_Screen.z;
                highp float depth = u_VP[2][3] != 0.0 ? gl_FragCoord.w : v_Position.z;
                float shadow = 0.0;
                for (int i = 0; i < u_CrossingCount; i++) {
                    highp vec4 spot = u_Crossings[i];
                    highp vec2 offset = (screen - spot.xy) * spot.z;
                    float falloff = 1.0 - smoothstep(0.08, 1.0, dot(offset, offset));
                    float receivesShadow = step(depth, u_DepthLimits[i]);
                    shadow = max(shadow, spot.w * falloff * receivesShadow);
                }
                fragColor = vec4(color * (1.0 - shadow), 1.0);
            }
            """.replace("%d", Integer.toString(RopeCrossingLighting.MAX_SPOTS));

    private final int program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
    private final int vp = GLES30.glGetUniformLocation(program, "u_VP");
    private final int baseColor = GLES30.glGetUniformLocation(program, "u_BaseColor");
    private final int light = GLES30.glGetUniformLocation(program, "u_Light");
    private final int eye = GLES30.glGetUniformLocation(program, "u_Eye");
    private final int screen = GLES30.glGetUniformLocation(program, "u_Screen");
    private final int finishLocation = GLES30.glGetUniformLocation(program, "u_Finish");
    private final int crossingCount = GLES30.glGetUniformLocation(program, "u_CrossingCount");
    private final int crossings = GLES30.glGetUniformLocation(program, "u_Crossings[0]");
    private final int depthLimits = GLES30.glGetUniformLocation(program, "u_DepthLimits[0]");

    void begin(float[] viewProjection, float[] lightDirection, float[] viewPosition,
               float width, float height, CordFinish finish) {
        GLES30.glUseProgram(program);
        GLES30.glUniformMatrix4fv(vp, 1, false, viewProjection, 0);
        GLES30.glUniform3fv(light, 1, lightDirection, 0);
        GLES30.glUniform3fv(eye, 1, viewPosition, 0);
        GLES30.glUniform1i(finishLocation, 1); // The shader uses 1 for Soft braid.
        GLES30.glUniform3f(screen, width, height, 1f / Math.max(1f, height));
    }

    void setMaterial(float[] color, RopeCrossingLighting.ProjectedRope crossingLight) {
        GLES30.glUniform4fv(baseColor, 1, color, 0);
        GLES30.glUniform1i(crossingCount, crossingLight.spotCount);
        if (crossingLight.spotCount > 0) {
            GLES30.glUniform4fv(crossings, crossingLight.spotCount, crossingLight.spots, 0);
            GLES30.glUniform1fv(depthLimits, crossingLight.spotCount, crossingLight.depthLimits, 0);
        }
    }
}
