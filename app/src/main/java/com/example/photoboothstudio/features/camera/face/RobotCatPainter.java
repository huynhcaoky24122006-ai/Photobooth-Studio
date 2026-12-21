package com.example.photoboothstudio.features.camera.face;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import androidx.annotation.NonNull;

import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.EYE_A_CONTOUR;
import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.EYE_B_CONTOUR;
import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.FACE_OVAL;

/**
 * Robot-cat mask (reference image 2), drawn procedurally from the face's own landmarks:
 * <ol>
 *   <li>a blue hood (an ellipse around the head) with the face and hair cut out,</li>
 *   <li>the face oval whitened, leaving the eyes uncovered,</li>
 *   <li>large black eye rings, whiskers, a nose-to-mouth line and a mouth line,</li>
 *   <li>a red ball nose with a highlight on the nose tip.</li>
 * </ol>
 * Everything is placed in the face's own frame ({@code right}/{@code up} axes of
 * {@link FaceGeometry}), so it follows position, size and head roll for every face independently.
 * The pure geometry lives in {@link Layout} (unit-tested); this class only paints it.
 *
 * <p>Not thread-safe: one instance per {@link AccessoryRenderer} (one thread).</p>
 */
final class RobotCatPainter {

    static final int HOOD_COLOR = 0xFF2F8FD8;
    static final int HOOD_EDGE_COLOR = 0xFF1C6AAE;
    /** Semi-opaque so skin shading still shows through, as in the reference. */
    static final int FACE_WHITE = 0xD8FFFFFF;
    static final int LINE_COLOR = 0xFF1E1E1E;
    static final int NOSE_COLOR = 0xFFE3122B;
    static final int NOSE_DARK = 0xFF8E0717;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    RobotCatPainter() {
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    /** Draws the mask for one face; false when the geometry cannot support it. */
    boolean draw(@NonNull Canvas canvas, @NonNull FaceGeometry g) {
        Layout l = Layout.of(g);
        if (l == null) {
            return false;
        }
        // 1. Hood with a face+hair hole (even-odd: ellipse minus the opening).
        path.reset();
        path.setFillType(Path.FillType.EVEN_ODD);
        addEllipse(path, l.hoodCx, l.hoodCy, l.hoodRx, l.hoodRy, g.rollRadians);
        addPolygon(path, l.hoodOpening);
        fill.setShader(null);
        fill.setColor(HOOD_COLOR);
        canvas.drawPath(path, fill);
        stroke.setColor(HOOD_EDGE_COLOR);
        stroke.setStrokeWidth(l.lineWidth * 1.2f);
        canvas.drawPath(path, stroke);

        // 2. White face, eyes left uncovered.
        path.reset();
        path.setFillType(Path.FillType.EVEN_ODD);
        addPolygon(path, l.faceOval);
        addPolygon(path, l.eyeHoleLeft);
        addPolygon(path, l.eyeHoleRight);
        fill.setColor(FACE_WHITE);
        canvas.drawPath(path, fill);

        // 3. Line work.
        stroke.setColor(LINE_COLOR);
        stroke.setStrokeWidth(l.ringWidth);
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        addEllipse(path, l.ringLeftCx, l.ringLeftCy, l.ringRx, l.ringRy, g.rollRadians);
        addEllipse(path, l.ringRightCx, l.ringRightCy, l.ringRx, l.ringRy, g.rollRadians);
        canvas.drawPath(path, stroke);

        stroke.setStrokeWidth(l.lineWidth);
        path.reset();
        float[] w = l.whiskers;
        for (int i = 0; i + 3 < w.length; i += 4) {
            path.moveTo(w[i], w[i + 1]);
            path.lineTo(w[i + 2], w[i + 3]);
        }
        path.moveTo(l.philtrum[0], l.philtrum[1]);
        path.lineTo(l.philtrum[2], l.philtrum[3]);
        path.moveTo(l.mouth[0], l.mouth[1]);
        path.quadTo(l.mouth[2], l.mouth[3], l.mouth[4], l.mouth[5]);
        canvas.drawPath(path, stroke);

        // 4. Red ball nose with a highlight towards the upper left of the face frame.
        fill.setShader(new RadialGradient(l.noseHighlightX, l.noseHighlightY, l.noseRadius * 1.6f,
                new int[]{0xFFFF6A78, NOSE_COLOR, NOSE_DARK}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(l.noseX, l.noseY, l.noseRadius, fill);
        fill.setShader(null);
        fill.setColor(0xB0FFFFFF);
        canvas.drawCircle(l.noseHighlightX, l.noseHighlightY, l.noseRadius * 0.22f, fill);
        return true;
    }

    private static void addPolygon(Path p, float[] pts) {
        if (pts.length < 6) {
            return;
        }
        p.moveTo(pts[0], pts[1]);
        for (int i = 2; i + 1 < pts.length; i += 2) {
            p.lineTo(pts[i], pts[i + 1]);
        }
        p.close();
    }

    private static void addEllipse(Path p, float cx, float cy, float rx, float ry, float angle) {
        addPolygon(p, Layout.ellipse(cx, cy, rx, ry, angle, 48));
    }

    /**
     * Pure-Java geometry of the mask in target space. All sizes derive from the face's own
     * measurements; nothing is a fixed screen coordinate.
     */
    static final class Layout {
        /** Hood: centred just above the nose bridge, reaching the chin, ~1.8 face widths wide. */
        static final float HOOD_RX_FACE_WIDTHS = 0.92f;
        static final float HOOD_CENTER_LIFT = 0.08f;
        /** The hood opening extends above the forehead landmark so the hair stays visible. */
        static final float HAIR_LIFT = 0.24f;
        static final float EYE_HOLE_SCALE = 1.35f;

        float hoodCx, hoodCy, hoodRx, hoodRy;
        float[] hoodOpening;
        float[] faceOval;
        float[] eyeHoleLeft, eyeHoleRight;
        float ringLeftCx, ringLeftCy, ringRightCx, ringRightCy, ringRx, ringRy, ringWidth;
        float noseX, noseY, noseRadius, noseHighlightX, noseHighlightY;
        /** 6 whiskers × (x0, y0, x1, y1). */
        float[] whiskers;
        /** Nose → upper lip line (x0, y0, x1, y1). */
        float[] philtrum;
        /** Quadratic mouth curve: start, control, end. */
        float[] mouth;
        float lineWidth;

        static Layout of(FaceGeometry g) {
            if (g == null || g.mesh == null || g.mesh.size() < FaceLandmarkIndex.FACE_MESH_POINTS) {
                return null;
            }
            float iod = g.interocularDistance;
            Layout l = new Layout();
            float ux = g.upX, uy = g.upY, rx = g.rightX, ry = g.rightY;

            l.hoodCx = g.noseBridgeX + ux * g.faceHeight * HOOD_CENTER_LIFT;
            l.hoodCy = g.noseBridgeY + uy * g.faceHeight * HOOD_CENTER_LIFT;
            l.hoodRx = g.faceWidth * HOOD_RX_FACE_WIDTHS;
            float toChin = (g.chinX - l.hoodCx) * -ux + (g.chinY - l.hoodCy) * -uy;
            l.hoodRy = Math.max(l.hoodRx, toChin * 1.02f);

            l.faceOval = contour(g.mesh, FACE_OVAL);
            l.hoodOpening = hairLifted(l.faceOval, g);
            l.eyeHoleLeft = scaledAboutCentre(contour(g.mesh, EYE_A_CONTOUR), EYE_HOLE_SCALE);
            l.eyeHoleRight = scaledAboutCentre(contour(g.mesh, EYE_B_CONTOUR), EYE_HOLE_SCALE);

            // Eye rings: tall ovals from the brow to below the eye, almost touching in the middle.
            l.ringRx = iod * 0.47f;
            l.ringRy = iod * 0.62f;
            float lift = iod * 0.2f;
            l.ringLeftCx = g.leftEyeX + ux * lift;
            l.ringLeftCy = g.leftEyeY + uy * lift;
            l.ringRightCx = g.rightEyeX + ux * lift;
            l.ringRightCy = g.rightEyeY + uy * lift;
            l.ringWidth = iod * 0.055f;
            l.lineWidth = iod * 0.03f;

            l.noseRadius = iod * 0.3f;
            l.noseX = g.noseTipX;
            l.noseY = g.noseTipY;
            l.noseHighlightX = l.noseX + (ux - rx) * l.noseRadius * 0.4f;
            l.noseHighlightY = l.noseY + (uy - ry) * l.noseRadius * 0.4f;

            float noseBottomX = l.noseX - ux * l.noseRadius;
            float noseBottomY = l.noseY - uy * l.noseRadius;
            l.philtrum = new float[]{noseBottomX, noseBottomY, g.upperLipX, g.upperLipY};
            float midX = (g.mouthLeftX + g.mouthRightX) * 0.5f;
            float midY = (g.mouthLeftY + g.mouthRightY) * 0.5f;
            float smile = g.mouthWidth * 0.12f;
            l.mouth = new float[]{g.mouthLeftX, g.mouthLeftY,
                    midX - ux * smile, midY - uy * smile,
                    g.mouthRightX, g.mouthRightY};

            // Whiskers: three per side starting beside the nose, fanning outwards past the cheek.
            l.whiskers = new float[24];
            float baseDown = iod * 0.18f;
            float start = iod * 0.42f;
            float length = iod * 0.85f;
            int k = 0;
            for (int side = -1; side <= 1; side += 2) {
                for (int j = -1; j <= 1; j++) {
                    double a = Math.toRadians(14 * j);
                    // Direction in the face frame: outwards (side * right) tilted up/down.
                    float dx = (float) (side * Math.cos(a));
                    float dy = (float) Math.sin(a);
                    float ox = l.noseX - ux * (baseDown - j * iod * 0.07f) + rx * side * start;
                    float oy = l.noseY - uy * (baseDown - j * iod * 0.07f) + ry * side * start;
                    l.whiskers[k++] = ox;
                    l.whiskers[k++] = oy;
                    l.whiskers[k++] = ox + (rx * dx + ux * dy) * length;
                    l.whiskers[k++] = oy + (ry * dx + uy * dy) * length;
                }
            }
            return l;
        }

        static float[] contour(FaceMesh m, int[] idx) {
            float[] out = new float[idx.length * 2];
            for (int i = 0; i < idx.length; i++) {
                out[2 * i] = m.x(idx[i]);
                out[2 * i + 1] = m.y(idx[i]);
            }
            return out;
        }

        static float[] scaledAboutCentre(float[] pts, float s) {
            float cx = 0f, cy = 0f;
            int n = pts.length / 2;
            for (int i = 0; i < n; i++) {
                cx += pts[2 * i];
                cy += pts[2 * i + 1];
            }
            cx /= n;
            cy /= n;
            float[] out = new float[pts.length];
            for (int i = 0; i < n; i++) {
                out[2 * i] = cx + (pts[2 * i] - cx) * s;
                out[2 * i + 1] = cy + (pts[2 * i + 1] - cy) * s;
            }
            return out;
        }

        /**
         * Face oval with the upper half pushed further "up" (quadratically with height above the
         * eyes), so the hood opening also uncovers the hair as in the reference.
         */
        static float[] hairLifted(float[] oval, FaceGeometry g) {
            float cx = (g.leftEyeX + g.rightEyeX) * 0.5f;
            float cy = (g.leftEyeY + g.rightEyeY) * 0.5f;
            float topH = (g.foreheadX - cx) * g.upX + (g.foreheadY - cy) * g.upY;
            float[] out = oval.clone();
            if (!(topH > 0f)) {
                return out;
            }
            for (int i = 0; i + 1 < out.length; i += 2) {
                float h = ((out[i] - cx) * g.upX + (out[i + 1] - cy) * g.upY) / topH;
                if (h > 0f) {
                    float push = Math.min(h, 1.2f);
                    push = push * push * HAIR_LIFT * g.faceHeight;
                    out[i] += g.upX * push;
                    out[i + 1] += g.upY * push;
                }
            }
            return out;
        }

        /** Polygon approximation of a rotated ellipse (x, y pairs). */
        static float[] ellipse(float cx, float cy, float rx, float ry, float angle, int n) {
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float[] out = new float[n * 2];
            for (int i = 0; i < n; i++) {
                double t = 2 * Math.PI * i / n;
                float ex = (float) (rx * Math.cos(t));
                float ey = (float) (ry * Math.sin(t));
                out[2 * i] = cx + ex * cos - ey * sin;
                out[2 * i + 1] = cy + ex * sin + ey * cos;
            }
            return out;
        }
    }
}
