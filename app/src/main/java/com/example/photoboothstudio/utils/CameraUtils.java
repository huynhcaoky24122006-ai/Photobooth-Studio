package com.example.photoboothstudio.utils;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * CameraUtils - các hàm hỗ trợ CameraX: tạo file, xoay ảnh theo EXIF,
 * lật gương selfie, ghép ảnh theo LayoutGeometry và lưu ảnh ra bộ nhớ.
 */
public final class CameraUtils {

    private static final String TAG = "CameraUtils";
    private static final String CACHE_FOLDER = "photobooth";
    public static final String ADMIN_PREVIEW_PREFIX = "admin_preview_";

    public static void deleteAdminPreviewPhoto(Context context, String path) {
        if (path == null) return;
        File file = new File(path);
        File directory = new File(context.getCacheDir(), CACHE_FOLDER);
        if (directory.equals(file.getParentFile()) && file.getName().startsWith(ADMIN_PREVIEW_PREFIX)
                && file.getName().endsWith(".png") && file.exists() && !file.delete()) {
            Log.w(TAG, "Could not remove temporary Admin preview");
        }
    }
    private static final int MAX_DECODE_SIZE = 2048;

    private CameraUtils() {
    }

    // ================= File tạm =================

    public static File createTempImageFile(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), CACHE_FOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Không thể tạo thư mục cache: " + dir.getAbsolutePath());
        }
        return File.createTempFile("capture_", ".jpg", dir);
    }

    // ================= Đọc ảnh =================

    public static Bitmap decodeFile(String path) {
        return decodeFile(path, 0);
    }

    public static Bitmap decodeFile(String path, int maxSize) {
        if (path == null) {
            return null;
        }
        File file = new File(path);
        if (!file.exists()) {
            return null;
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSize);
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(path, options);
    }

    /**
     * Đọc kích thước (width, height) thực tế của file ảnh mà không nạp toàn bộ pixel vào RAM.
     */
    public static int[] getImageDimensions(String path) {
        if (path == null) {
            return new int[]{0, 0};
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        return new int[]{Math.max(0, bounds.outWidth), Math.max(0, bounds.outHeight)};
    }

    /**
     * Đọc ảnh CameraX vừa chụp và xoay đúng chiều theo EXIF.
     */
    public static Bitmap decodeAndOrient(File file) {
        return decodeAndOrient(file, false, false);
    }

    /**
     * Đọc ảnh CameraX vừa chụp, xoay EXIF và lật gương (Mirror Selfie) nếu chụp camera trước.
     */
    public static Bitmap decodeAndOrient(File file, boolean isFrontCamera, boolean isMirrorSelfie) {
        Bitmap bitmap = decodeFile(file.getAbsolutePath());
        if (bitmap == null) {
            return null;
        }

        int rotation = 0;
        try {
            ExifInterface exif = new ExifInterface(file.getAbsolutePath());
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    rotation = 90;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    rotation = 180;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    rotation = 270;
                    break;
                default:
                    rotation = 0;
                    break;
            }
        } catch (IOException ignored) {
            // Không đọc được EXIF thì giữ nguyên ảnh gốc.
        }

        Bitmap oriented = rotation == 0 ? bitmap : rotateBitmap(bitmap, rotation);
        if (isFrontCamera && isMirrorSelfie) {
            oriented = flipHorizontally(oriented);
        }
        return oriented;
    }

    private static int calculateInSampleSize(int width, int height, int maxSize) {
        if (maxSize <= 0) {
            return 1;
        }
        int sampleSize = 1;
        int longestSide = Math.max(width, height);
        while (longestSide / sampleSize > maxSize) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    public static Bitmap rotateBitmap(Bitmap source, float degrees) {
        if (source == null || degrees == 0) {
            return source;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(
                source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (rotated != source) {
            source.recycle();
        }
        return rotated;
    }

    public static Bitmap flipHorizontally(Bitmap source) {
        if (source == null) {
            return null;
        }
        Matrix matrix = new Matrix();
        matrix.postScale(-1, 1, source.getWidth() / 2f, source.getHeight() / 2f);
        Bitmap flipped = Bitmap.createBitmap(
                source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (flipped != source) {
            source.recycle();
        }
        return flipped;
    }

    /**
     * Xử lý ảnh JPEG từ ImageCapture (OnImageCapturedCallback):
     * 1. Giải mã full-resolution.
     * 2. Áp dụng cropRect của CameraX ViewPort (nếu có).
     * 3. Xoay theo rotationDegrees của ImageProxy.
     * 4. Chỉ center-crop bổ sung nếu tỷ lệ vẫn lệch so với ô đích (ví dụ HAL bỏ qua cropRect).
     * 5. Lật gương đúng 1 lần nếu là camera trước và Mirror Selfie đang bật.
     */
    public static Bitmap processCapturedJpeg(byte[] jpegBytes,
                                             Rect cropRect,
                                             int rotationDegrees,
                                             int targetWidth,
                                             int targetHeight,
                                             boolean isFrontCamera,
                                             boolean isMirrorSelfie) {
        if (jpegBytes == null || jpegBytes.length == 0) {
            return null;
        }
        Bitmap raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length);
        if (raw == null) {
            return null;
        }
        return cropAndOrientBitmap(raw, cropRect, rotationDegrees, targetWidth, targetHeight,
                isFrontCamera, isMirrorSelfie);
    }

    /**
     * Cắt theo cropRect, xoay, đảm bảo tỷ lệ khớp target và lật gương nếu cần.
     */
    public static Bitmap cropAndOrientBitmap(Bitmap raw,
                                             Rect cropRect,
                                             int rotationDegrees,
                                             int targetWidth,
                                             int targetHeight,
                                             boolean isFrontCamera,
                                             boolean isMirrorSelfie) {
        if (raw == null) {
            return null;
        }
        Bitmap working = raw;

        // 1. Áp dụng cropRect trong hệ tọa độ buffer gốc (trước khi xoay)
        if (cropRect != null && !cropRect.isEmpty()) {
            Rect safe = new Rect(
                    Math.max(0, cropRect.left),
                    Math.max(0, cropRect.top),
                    Math.min(working.getWidth(), cropRect.right),
                    Math.min(working.getHeight(), cropRect.bottom)
            );
            if (safe.width() > 0 && safe.height() > 0
                    && (safe.width() < working.getWidth() || safe.height() < working.getHeight())) {
                Bitmap cropped = Bitmap.createBitmap(
                        working, safe.left, safe.top, safe.width(), safe.height());
                if (cropped != working) {
                    working.recycle();
                }
                working = cropped;
            }
        }

        // 2. Xoay theo rotationDegrees từ CameraX
        if (rotationDegrees != 0) {
            working = rotateBitmap(working, rotationDegrees);
        }

        // 3. Kiểm tra tỷ lệ sau cropRect + xoay; chỉ crop bổ sung nếu tỷ lệ lệch > 1%
        if (targetWidth > 0 && targetHeight > 0) {
            float targetRatio = targetWidth / (float) targetHeight;
            float currentRatio = working.getWidth() / (float) working.getHeight();
            if (Math.abs(currentRatio - targetRatio) > 0.01f) {
                working = centerCrop(working, targetWidth, targetHeight);
            } else if (working.getWidth() != targetWidth || working.getHeight() != targetHeight) {
                Bitmap scaled = Bitmap.createScaledBitmap(working, targetWidth, targetHeight, true);
                if (scaled != working) {
                    working.recycle();
                }
                working = scaled;
            }
        }

        // 4. Mirror đúng 1 lần cho camera trước khi bật Mirror Selfie
        if (isFrontCamera && isMirrorSelfie) {
            working = flipHorizontally(working);
        }

        return working;
    }

    // ================= Ghép ảnh theo LayoutGeometry =================

    /**
     * Ghép các tấm ảnh đã chụp thành một bức ảnh hoàn chỉnh chuẩn hóa theo LayoutGeometry.
     */
    public static Bitmap composeCollage(List<Bitmap> shots, LayoutConfig layout) {
        LayoutGeometry geometry = LayoutGeometry.forLayout(layout);
        int outputWidth = geometry.getCanvasWidth();
        int outputHeight = geometry.getCanvasHeight();
        List<RectF> cellRects = geometry.getCellRects();

        Bitmap output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Color.parseColor("#F3EAD5"));

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Path clipPath = new Path();

        for (int i = 0; i < cellRects.size(); i++) {
            RectF cellRect = cellRects.get(i);
            clipPath.reset();
            clipPath.addRoundRect(cellRect, 28f, 28f, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(clipPath);
            canvas.drawColor(Color.WHITE);
            if (i < shots.size()) {
                int targetW = Math.round(cellRect.width());
                int targetH = Math.round(cellRect.height());
                Bitmap cell = centerCrop(shots.get(i), targetW, targetH);
                if (cell != null) {
                    canvas.drawBitmap(cell, cellRect.left, cellRect.top, paint);
                    if (cell != shots.get(i)) {
                        cell.recycle();
                    }
                }
            }
            canvas.restore();
        }

        return output;
    }

    private static Bitmap centerCrop(Bitmap source, int targetWidth, int targetHeight) {
        if (source == null) {
            return null;
        }
        float scale = Math.max(
                targetWidth / (float) source.getWidth(),
                targetHeight / (float) source.getHeight());
        int scaledWidth = Math.max(1, Math.round(source.getWidth() * scale));
        int scaledHeight = Math.max(1, Math.round(source.getHeight() * scale));

        Bitmap scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true);
        int x = Math.max(0, (scaledWidth - targetWidth) / 2);
        int y = Math.max(0, (scaledHeight - targetHeight) / 2);
        Bitmap cropped = Bitmap.createBitmap(scaled, x, y,
                Math.min(targetWidth, scaledWidth - x), Math.min(targetHeight, scaledHeight - y));
        // createScaledBitmap() returns the caller's bitmap itself when no scaling is needed and
        // the source is immutable: never recycle the caller's bitmap here.
        if (cropped != scaled && scaled != source) {
            scaled.recycle();
        }
        return cropped;
    }

    // ================= Lưu ảnh =================

    /**
     * Lưu bitmap trung gian vào cache dưới dạng PNG không mất dữ liệu (lossless).
     */
    public static String saveBitmapToCachePng(Context context, Bitmap bitmap, String name) {
        if (bitmap == null) return null;
        File dir = new File(context.getCacheDir(), CACHE_FOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File file = new File(dir, name + ".png");
        try (OutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                Log.e(TAG, "PNG compress failed for " + file.getName());
                return null;
            }
            return file.getAbsolutePath();
        } catch (IOException e) {
            Log.e(TAG, "Cannot write " + file.getName(), e);
            return null;
        }
    }

    /**
     * Lưu bitmap vào cache nội bộ dưới dạng JPEG theo chất lượng cài đặt.
     */
    public static String saveBitmapToCache(Context context, Bitmap bitmap, String name) {
        int quality = SharedPrefManager.getInstance(context).getOutputQuality();
        return saveBitmapToCacheJpeg(context, bitmap, name, quality);
    }

    /**
     * Lưu bitmap vào cache nội bộ dưới dạng JPEG với chất lượng chỉ định.
     */
    public static String saveBitmapToCacheJpeg(Context context, Bitmap bitmap, String name, int quality) {
        if (bitmap == null) return null;
        File dir = new File(context.getCacheDir(), CACHE_FOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File file = new File(dir, name + ".jpg");
        try (OutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                Log.e(TAG, "JPEG compress failed for " + file.getName());
                return null;
            }
            return file.getAbsolutePath();
        } catch (IOException e) {
            Log.e(TAG, "Cannot write " + file.getName(), e);
            return null;
        }
    }

    /**
     * Sao chép trực tiếp file JPEG đã xuất (giữ nguyên độ phân giải và chất lượng) vào thư viện máy.
     */
    public static boolean saveFileToGallery(Context context, String sourcePath, String displayName) {
        if (sourcePath == null) return false;
        File srcFile = new File(sourcePath);
        if (!srcFile.exists()) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName + ".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/PhotoboothStudio");

            Uri uri = context.getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return false;

            try (InputStream in = new FileInputStream(srcFile);
                 OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                if (out == null) return false;
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                return true;
            } catch (IOException e) {
                return false;
            }
        } else {
            @SuppressWarnings("deprecation")
            File dir = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "PhotoboothStudio");
            if (!dir.exists() && !dir.mkdirs()) return false;
            File destFile = new File(dir, displayName + ".jpg");
            try (InputStream in = new FileInputStream(srcFile);
                 OutputStream out = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            } catch (IOException e) {
                return false;
            }
            MediaScannerConnection.scanFile(
                    context,
                    new String[]{destFile.getAbsolutePath()},
                    new String[]{"image/jpeg"},
                    null);
            return true;
        }
    }

    /**
     * Lưu ảnh vào thư viện ảnh của máy (Pictures/PhotoboothStudio) với chất lượng mặc định từ cài đặt.
     */
    public static boolean saveBitmapToGallery(Context context, Bitmap bitmap, String displayName) {
        int quality = SharedPrefManager.getInstance(context).getOutputQuality();
        return saveBitmapToGallery(context, bitmap, displayName, quality);
    }

    /**
     * Lưu ảnh vào thư viện ảnh của máy với chất lượng tùy chỉnh (75, 85, 95...).
     */
    public static boolean saveBitmapToGallery(Context context, Bitmap bitmap, String displayName, int quality) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return saveToMediaStore(context, bitmap, displayName, quality);
        }
        return saveToLegacyStorage(context, bitmap, displayName, quality);
    }

    private static boolean saveToMediaStore(Context context, Bitmap bitmap, String displayName, int quality) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName + ".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/PhotoboothStudio");

        Uri uri = context.getContentResolver()
                .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            return false;
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                return false;
            }
            return bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
        } catch (IOException e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean saveToLegacyStorage(Context context, Bitmap bitmap, String displayName, int quality) {
        File dir = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "PhotoboothStudio");
        if (!dir.exists() && !dir.mkdirs()) {
            return false;
        }

        File file = new File(dir, displayName + ".jpg");
        try (OutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }

        MediaScannerConnection.scanFile(
                context,
                new String[]{file.getAbsolutePath()},
                new String[]{"image/jpeg"},
                null);
        return true;
    }
}

