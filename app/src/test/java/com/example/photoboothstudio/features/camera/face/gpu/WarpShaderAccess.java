package com.example.photoboothstudio.features.camera.face.gpu;

/** Test-only access to the package-private shader constants. */
public final class WarpShaderAccess {

    private WarpShaderAccess() {
    }

    public static int maxRegions() {
        return WarpShader.MAX_REGIONS;
    }

    public static String fragmentSource() {
        return WarpShader.FRAGMENT;
    }
}
