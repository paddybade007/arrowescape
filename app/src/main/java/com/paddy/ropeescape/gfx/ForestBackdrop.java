package com.paddy.ropeescape.gfx;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLUtils;

/** Full-screen scenery drawn behind the board on the GL thread. */
final class ForestBackdrop {
    private static final String VERTEX = """
            #version 300 es
            out mediump vec2 v_Uv;
            void main() {
                v_Uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                gl_Position = vec4(v_Uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    private static final String FRAGMENT = """
            #version 300 es
            precision mediump float;
            in mediump vec2 v_Uv;
            uniform sampler2D u_Art;
            uniform vec2 u_Crop;
            out vec4 fragColor;
            void main() {
                vec2 uv = (vec2(v_Uv.x, 1.0 - v_Uv.y) - 0.5) * u_Crop + 0.5;
                fragColor = vec4(texture(u_Art, uv).rgb, 1.0);
            }
            """;

    private final int program;
    private final int cropUniform;
    private final Resources resources;
    private final int[] texture = new int[1];
    private int loadedArtwork;
    private float imageAspect = 1f;

    ForestBackdrop(Resources resources) {
        program = ShaderUtils.createProgram(VERTEX, FRAGMENT);
        cropUniform = program == 0 ? -1 : GLES30.glGetUniformLocation(program, "u_Crop");
        this.resources = resources;
    }

    private void loadArtwork(int artwork) {
        loadedArtwork = artwork;
        Bitmap bitmap = BitmapFactory.decodeResource(resources, artwork);
        if (bitmap == null) return;

        imageAspect = (float) bitmap.getWidth() / bitmap.getHeight();
        if (texture[0] == 0) GLES30.glGenTextures(1, texture, 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        bitmap.recycle();
        GLES30.glUseProgram(program);
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "u_Art"), 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
    }

    void draw(int artwork, float viewportAspect) {
        if (program == 0) return;
        if (loadedArtwork != artwork) loadArtwork(artwork);
        if (texture[0] == 0) return;
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(program);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture[0]);
        GLES30.glUniform2f(cropUniform, Math.min(1f, viewportAspect / imageAspect),
                Math.min(1f, imageAspect / viewportAspect));
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }
}
