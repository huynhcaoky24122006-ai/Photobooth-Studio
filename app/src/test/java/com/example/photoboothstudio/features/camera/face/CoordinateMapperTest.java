package com.example.photoboothstudio.features.camera.face;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Task 2: coordinate transforms for back and front cameras. */
public class CoordinateMapperTest {

    private static final float EPS = 1e-3f;

    @Test
    public void mat3_composeInvertAndRotate() {
        Mat3 m = Mat3.scale(2, 3).then(Mat3.rotate(90)).then(Mat3.translate(10, 20));
        // (1,1) -> (2,3) -> rotate 90 cw on y-down: (x,y)->(-y,x) = (-3,2) -> (7,22)
        assertEquals(7f, m.mapX(1, 1), EPS);
        assertEquals(22f, m.mapY(1, 1), EPS);
        Mat3 inv = m.invert();
        assertEquals(1f, inv.mapX(7, 22), EPS);
        assertEquals(1f, inv.mapY(7, 22), EPS);
        assertNull(Mat3.scale(0, 1).invert());
        assertTrue(Mat3.scale(-1, 1).isMirroring());
        assertFalse(m.isMirroring());
    }

    @Test
    public void fillCenter_backCamera_mapsCropToViewWithoutMirror() {
        // Analysis 480x640 (upright), crop is the full frame, view 300x400 → scale 0.625.
        Mat3 m = CoordinateMapper.fillCenter(0, 0, 480, 640, 300, 400, false);
        assertEquals(0f, m.mapX(0, 0), EPS);
        assertEquals(300f, m.mapX(480, 0), EPS);
        assertEquals(400f, m.mapY(0, 640), EPS);
        assertEquals(150f, m.mapX(240, 320), EPS);
    }

    @Test
    public void fillCenter_frontCamera_isMirroredAroundViewCenter() {
        Mat3 m = CoordinateMapper.fillCenter(0, 0, 480, 640, 300, 400, true);
        // Left edge of the buffer appears on the right edge of the view.
        assertEquals(300f, m.mapX(0, 0), EPS);
        assertEquals(0f, m.mapX(480, 0), EPS);
        assertEquals(150f, m.mapX(240, 320), EPS);
        assertTrue(m.isMirroring());
    }

    @Test
    public void fillCenter_cropRectAndAspectMismatch_centersAndCrops() {
        // Square view over a 480x640 buffer whose ViewPort crop is the centred 480x480 square.
        Mat3 m = CoordinateMapper.fillCenter(0, 80, 480, 480, 960, 960, false);
        assertEquals(0f, m.mapY(0, 80), EPS);
        assertEquals(960f, m.mapY(0, 560), EPS);
        assertEquals(480f, m.mapX(240, 320), EPS);
        assertEquals(480f, m.mapY(240, 320), EPS);
        // Crop wider than view aspect: FILL_CENTER scales by the larger ratio and centres.
        Mat3 wide = CoordinateMapper.fillCenter(0, 0, 400, 200, 100, 100, false);
        assertEquals(50f, wide.mapX(200, 100), EPS);
        assertEquals(-50f, wide.mapX(0, 100), EPS); // cropped off the left
    }

    @Test(expected = IllegalArgumentException.class)
    public void fillCenter_rejectsEmptySizes() {
        CoordinateMapper.fillCenter(0, 0, 0, 10, 10, 10, false);
    }

    /**
     * Sensor route: simulate a sensor 4000x3000 landscape; the analysis buffer is the frame rotated
     * 90° and scaled to 480x640; the view is a mirrored (front camera) 300x400 display.
     */
    @Test
    public void viaSensor_frontCamera_matchesDirectComposition() {
        // sensor -> analysis buffer: scale 0.16 then rotate 90° cw into a 480-wide buffer.
        Mat3 sensorToBuffer = Mat3.scale(0.16f, 0.16f).then(Mat3.rotate(90)).then(Mat3.translate(480, 0));
        // sensor -> view: same rotation, scale 0.1, then mirror horizontally inside 300 px.
        Mat3 sensorToView = Mat3.scale(0.1f, 0.1f).then(Mat3.rotate(90)).then(Mat3.translate(300, 0))
                .then(new Mat3(-1, 0, 300, 0, 1, 0));
        Mat3 bufferToView = CoordinateMapper.bufferToTargetViaSensor(sensorToBuffer.toValues(), sensorToView.toValues());
        // A sensor point seen in both spaces must agree.
        float sx = 1234, sy = 567;
        float bx = sensorToBuffer.mapX(sx, sy), by = sensorToBuffer.mapY(sx, sy);
        assertEquals(sensorToView.mapX(sx, sy), bufferToView.mapX(bx, by), 0.01f);
        assertEquals(sensorToView.mapY(sx, sy), bufferToView.mapY(bx, by), 0.01f);
        assertTrue(bufferToView.isMirroring());
        // Buffer → view is a pure scale (0.625) with mirror: buffer (0,0) → view (300, 0).
        assertEquals(300f, bufferToView.mapX(0, 0), 0.01f);
        assertEquals(0f, bufferToView.mapY(0, 0), 0.01f);
    }

    @Test
    public void viaSensor_backCamera_noMirror() {
        Mat3 sensorToBuffer = Mat3.scale(0.16f, 0.16f).then(Mat3.rotate(90)).then(Mat3.translate(480, 0));
        Mat3 sensorToView = Mat3.scale(0.1f, 0.1f).then(Mat3.rotate(90)).then(Mat3.translate(300, 0));
        Mat3 m = CoordinateMapper.bufferToTargetViaSensor(sensorToBuffer.toValues(), sensorToView.toValues());
        assertFalse(m.isMirroring());
        assertEquals(0f, m.mapX(0, 0), 0.01f);
        assertEquals(150f, m.mapX(240, 320), 0.01f);
        assertEquals(200f, m.mapY(240, 320), 0.01f);
    }

    @Test
    public void viaSensor_singularBufferMatrix_returnsNull() {
        assertNull(CoordinateMapper.bufferToTargetViaSensor(Mat3.scale(0, 0).toValues(), Mat3.IDENTITY.toValues()));
    }

    @Test
    public void faceFrame_fallsBackToCropRectWhenSensorMatrixMissing() {
        FaceFrame frame = new FaceFrame(1, 1, 1, 480, 640, 0, 0, 480, 640, null, true,
                null, null, true, 0);
        Mat3 m = frame.bufferToTarget(Mat3.IDENTITY.toValues(), 300, 400);
        assertEquals(300f, m.mapX(0, 0), EPS); // mirrored fallback for the front camera
        assertNull(new FaceFrame(1, 1, 1, 480, 640, 0, 0, 0, 0, null, false, null, null, true, 0)
                .bufferToTarget(null, 300, 400));
    }

    /**
     * Regression with the matrices logged on the OPPO CPH2521 (front camera, CameraX 1.4.2, RGBA
     * analysis with output rotation). ImageInfo's sensor→buffer translation is inconsistent with
     * the rotated buffer, which put the eyes at y≈1474–1510 in a 986 px view (glasses invisible).
     * Anchoring the crop centre must give the FILL_CENTER result.
     */
    @Test
    public void deviceMatrices_anchoredToCropCentre_matchFillCenter() {
        float[] s2b = {0f, 0.19512194f, 0f, -0.19512194f, 0f, 124.4878f, 0f, 0f, 1f};
        float[] s2v = {-0f, -0.40081304f, 986.80164f, -0.40081304f, 0f, 1150.3334f, 0f, 0f, 1f};
        Mat3 raw = CoordinateMapper.bufferToTargetViaSensor(s2b, s2v);
        assertTrue("raw sensor route is off-screen", raw.mapY(176, 320) > 986);

        FaceFrame frame = new FaceFrame(1, 1, 1, 480, 640, 0, 80, 480, 560, s2b, true,
                null, null, true, 0);
        Mat3 m = frame.bufferToTarget(s2v, 986, 986);
        Mat3 expected = CoordinateMapper.fillCenter(0, 80, 480, 480, 986, 986, true);
        for (float[] p : new float[][]{{176, 320}, {309, 313}, {0, 80}, {480, 560}}) {
            assertEquals(expected.mapX(p[0], p[1]), m.mapX(p[0], p[1]), 1f);
            assertEquals(expected.mapY(p[0], p[1]), m.mapY(p[0], p[1]), 1f);
        }
        assertTrue(m.isMirroring());
        // Logged on device after the fix: eyes at (351,478) and (625,493).
        assertEquals(625f, m.mapX(176, 320), 1f);
        assertEquals(493f, m.mapY(176, 320), 1f);
    }

    @Test
    public void anchor_keepsLinearPartAndMovesPoint() {
        Mat3 m = Mat3.scale(2, 3).then(Mat3.rotate(30)).then(Mat3.translate(7, 9));
        Mat3 a = CoordinateMapper.anchor(m, 10, 20, 100, 200);
        assertEquals(100f, a.mapX(10, 20), EPS);
        assertEquals(200f, a.mapY(10, 20), EPS);
        // Same linear part: differences between two points are unchanged.
        assertEquals(m.mapX(11, 20) - m.mapX(10, 20), a.mapX(11, 20) - a.mapX(10, 20), EPS);
        assertEquals(m.mapY(10, 25) - m.mapY(10, 20), a.mapY(10, 25) - a.mapY(10, 20), EPS);
    }

    @Test
    public void normalizedToTarget_scalesThenMaps() {
        Mat3 m = CoordinateMapper.normalizedToTarget(480, 640, Mat3.translate(5, 5));
        assertEquals(245f, m.mapX(0.5f, 0.5f), EPS);
        assertEquals(325f, m.mapY(0.5f, 0.5f), EPS);
    }
}
