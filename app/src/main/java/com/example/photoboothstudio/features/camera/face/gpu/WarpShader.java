package com.example.photoboothstudio.features.camera.face.gpu;

/**
 * GLSL ES 1.00 sources for the live face warp. The fragment shader implements exactly the formula
 * of {@link com.example.photoboothstudio.features.camera.face.WarpRegion#sourceFor}, evaluated in
 * output-buffer pixel coordinates, then samples the camera texture through the CameraX transform.
 */
final class WarpShader {

    /**
     * 3 faces × 3 regions (Big Eyes & Big Mouth, Funny Face). Uniform use: 9 vec4 + 9 vec4 + mat4 + 3 ≈ 25
     * vectors, below the 256+ fragment uniform vectors of current mobile GPUs (Adreno 730: 256+).
     */
    static final int MAX_REGIONS = 9;

    static final String VERTEX =
            "attribute vec4 aPosition;\n"
                    + "attribute vec2 aTexCoord;\n"
                    + "varying vec2 vUv;\n"
                    + "void main() {\n"
                    + "  gl_Position = aPosition;\n"
                    + "  vUv = aTexCoord;\n"
                    + "}\n";

    static final String FRAGMENT =
            "#extension GL_OES_EGL_image_external : require\n"
                    + "#ifdef GL_FRAGMENT_PRECISION_HIGH\n"
                    + "precision highp float;\n"
                    + "#else\n"
                    + "precision mediump float;\n"
                    + "#endif\n"
                    + "uniform samplerExternalOES sTexture;\n"
                    + "uniform mat4 uTexMatrix;\n"
                    + "uniform vec2 uOutSize;\n"
                    + "uniform int uCount;\n"
                    // center.xy, radius.xy (output pixels)
                    + "uniform vec4 uGeom[" + MAX_REGIONS + "];\n"
                    // cos(angle), sin(angle), strengthX, strengthY
                    + "uniform vec4 uParam[" + MAX_REGIONS + "];\n"
                    + "varying vec2 vUv;\n"
                    + "void main() {\n"
                    // Output pixel position, y down (row 0 = top of the output image).
                    + "  vec2 p = vec2(vUv.x * uOutSize.x, (1.0 - vUv.y) * uOutSize.y);\n"
                    + "  vec2 src = p;\n"
                    + "  for (int i = 0; i < " + MAX_REGIONS + "; i++) {\n"
                    + "    if (i < uCount) {\n"
                    + "      vec2 c = uGeom[i].xy;\n"
                    + "      vec2 d = p - c;\n"
                    + "      vec4 q = uParam[i];\n"
                    // offset in the ellipse's own axes
                    + "      vec2 lu = vec2(d.x * q.x + d.y * q.y, -d.x * q.y + d.y * q.x);\n"
                    + "      vec2 l = lu / uGeom[i].zw;\n"
                    + "      float t2 = dot(l, l);\n"
                    + "      if (t2 < 1.0) {\n"
                    + "        float k = 1.0 - t2;\n"
                    + "        vec2 w = lu * (1.0 - q.zw * (k * k));\n"
                    + "        src = c + vec2(w.x * q.x - w.y * q.y, w.x * q.y + w.y * q.x);\n"
                    + "      }\n"
                    + "    }\n"
                    + "  }\n"
                    + "  vec2 uv = vec2(src.x / uOutSize.x, 1.0 - src.y / uOutSize.y);\n"
                    + "  gl_FragColor = texture2D(sTexture, (uTexMatrix * vec4(uv, 0.0, 1.0)).xy);\n"
                    + "}\n";

    private WarpShader() {
    }
}
