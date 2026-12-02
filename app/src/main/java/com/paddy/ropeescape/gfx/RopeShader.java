package com.paddy.ropeescape.gfx;

import android.opengl.GLES30;

public class RopeShader {
    private static final String VERTEX_SHADER =
            "#version 300 es\n" +
            "uniform mat4 u_MVPMatrix;\n" +
            "uniform mat4 u_ModelMatrix;\n" +
            "in vec3 a_Position;\n" +
            "in vec3 a_Normal;\n" +
            "in vec2 a_TexCoord;\n" +
            "out vec3 v_WorldPos;\n" +
            "out vec3 v_Normal;\n" +
            "out vec2 v_TexCoord;\n" +
            "out vec4 v_ClipPos;\n" +
            "void main() {\n" +
            "    v_WorldPos = vec3(u_ModelMatrix * vec4(a_Position, 1.0));\n" +
            "    v_Normal = mat3(u_ModelMatrix) * a_Normal;\n" +
            "    v_TexCoord = a_TexCoord;\n" +
            "    v_ClipPos = u_MVPMatrix * vec4(a_Position, 1.0);\n" +
            "    gl_Position = v_ClipPos;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "uniform vec4 u_BaseColor;\n" +
            "uniform vec3 u_LightDir;\n" +
            "uniform vec3 u_ViewPos;\n" +
            "uniform float u_Aspect;\n" +
            "uniform int u_CrossingCount;\n" +
            "uniform vec4 u_Crossings[" + RopeCrossingLighting.MAX_SPOTS + "];\n" +
            "in vec3 v_WorldPos;\n" +
            "in vec3 v_Normal;\n" +
            "in vec2 v_TexCoord;\n" +
            "in vec4 v_ClipPos;\n" +
            "out vec4 fragColor;\n" +
            "const float TAU = 6.2831853;\n" +
            "void main() {\n" +
            "    vec3 normal = normalize(v_Normal);\n" +
            "    vec3 light = normalize(u_LightDir);\n" +
            "    vec3 view = normalize(u_ViewPos - v_WorldPos);\n" +
            "    vec3 halfVector = normalize(light + view);\n" +
            "    float wrap = v_TexCoord.x;\n" +
            "    float turns = v_TexCoord.y;\n" +
            "    float strand = wrap - turns;\n" +
            "    float crest = cos(TAU * 3.0 * strand);\n" +
            "    float seamShade = mix(0.72, 1.0, smoothstep(-0.97, -0.25, crest));\n" +
            "\n" +
            "    // Fine fibers follow the twist, with slight variation across the yarn.\n" +
            "    float fiber = 72.0 * strand + 6.0 * turns;\n" +
            "    fiber += 0.24 * sin(TAU * (17.0 * wrap - 11.0 * turns));\n" +
            "    float fiberVisibility = 1.0 - smoothstep(0.22, 0.65, fwidth(fiber));\n" +
            "    float grain = 1.0 + 0.10 * fiberVisibility * cos(TAU * fiber);\n" +
            "    grain += 0.045 * sin(TAU * (25.0 * strand + 3.0 * turns));\n" +
            "\n" +
            "    float diffuse = max(dot(normal, light), 0.0);\n" +
            "    float softHighlight = pow(max(dot(normal, halfVector), 0.0), 10.0);\n" +
            "    vec3 dyedFiber = mix(u_BaseColor.rgb, vec3(1.0), 0.09);\n" +
            "    vec3 color = dyedFiber * (0.60 + 0.49 * diffuse) * seamShade * grain;\n" +
            "    color += 0.06 * softHighlight * dyedFiber;\n" +
            "    vec2 screen = v_ClipPos.xy / v_ClipPos.w * vec2(u_Aspect, 1.0);\n" +
            "    float shadow = 0.0;\n" +
            "    float edgeLight = 0.0;\n" +
            "    for (int i = 0; i < u_CrossingCount; i++) {\n" +
            "        vec4 spot = u_Crossings[i];\n" +
            "        vec2 offset = (screen - spot.xy) * spot.z;\n" +
            "        float falloff = 1.0 - smoothstep(0.12, 1.0, dot(offset, offset));\n" +
            "        shadow = max(shadow, -spot.w * falloff);\n" +
            "        edgeLight = max(edgeLight, spot.w * falloff);\n" +
            "    }\n" +
            "    color = color * (1.0 - shadow) + edgeLight * dyedFiber * (0.35 + 0.65 * diffuse);\n" +
            "    fragColor = vec4(color, u_BaseColor.a);\n" +
            "}\n";

    public int program;
    public int uMVPMatrixLoc;
    public int uModelMatrixLoc;
    public int uBaseColorLoc;
    public int uLightDirLoc;
    public int uViewPosLoc;
    public int uAspectLoc;
    public int uCrossingCountLoc;
    public int uCrossingsLoc;
    public int aPositionLoc;
    public int aNormalLoc;
    public int aTexCoordLoc;

    public RopeShader() {
        program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        uMVPMatrixLoc = GLES30.glGetUniformLocation(program, "u_MVPMatrix");
        uModelMatrixLoc = GLES30.glGetUniformLocation(program, "u_ModelMatrix");
        uBaseColorLoc = GLES30.glGetUniformLocation(program, "u_BaseColor");
        uLightDirLoc = GLES30.glGetUniformLocation(program, "u_LightDir");
        uViewPosLoc = GLES30.glGetUniformLocation(program, "u_ViewPos");
        uAspectLoc = GLES30.glGetUniformLocation(program, "u_Aspect");
        uCrossingCountLoc = GLES30.glGetUniformLocation(program, "u_CrossingCount");
        uCrossingsLoc = GLES30.glGetUniformLocation(program, "u_Crossings[0]");
        aPositionLoc = GLES30.glGetAttribLocation(program, "a_Position");
        aNormalLoc = GLES30.glGetAttribLocation(program, "a_Normal");
        aTexCoordLoc = GLES30.glGetAttribLocation(program, "a_TexCoord");
    }

    public void use() {
        GLES30.glUseProgram(program);
    }
}