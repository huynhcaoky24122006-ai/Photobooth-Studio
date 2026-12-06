package com.example.photoboothstudio.utils;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CloudFunctionHelper gọi các Firebase Cloud Functions API trên server.
 */
public class CloudFunctionHelper {

    public interface ApiCallback {
        void onSuccess();

        void onError(@NonNull String error);
    }

    /** Callback upload ảnh Guest: trả về link đưa vào mã QR và thời gian sống (giây). */
    public interface GuestUploadCallback {
        void onSuccess(@NonNull String qrUrl, int ttlSeconds);

        void onError(@NonNull String error);
    }

    private static final String TAG = "CloudFunctionHelper";
    private static final String BASE_URL = "https://us-central1-photobooth-studio-5bea1.cloudfunctions.net/";
    private static final String SEND_OTP_URL = BASE_URL + "sendOtpEmail";
    // Nếu sau khi deploy, Firebase CLI in ra URL khác dạng này thì thay vào hai dòng dưới.
    private static final String UPLOAD_GUEST_URL = BASE_URL + "uploadGuestPhoto";
    private static final String GET_GUEST_PHOTO_URL = BASE_URL + "getGuestPhoto";

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    private CloudFunctionHelper() {
        // Utility class
    }

    public static void sendOtpEmail(String recipientEmail, @NonNull ApiCallback callback) {
        executor.execute(() -> {
            try {
                URL url = new URL(SEND_OTP_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);

                JSONObject payload = new JSONObject();
                payload.put("email", recipientEmail.trim());

                byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body);
                    os.flush();
                }

                int responseCode = conn.getResponseCode();
                if (responseCode == 200 || responseCode == 201) {
                    Log.d(TAG, "Gửi yêu cầu OTP qua Cloud Function thành công!");
                    mainHandler.post(callback::onSuccess);
                } else {
                    InputStream errStream = conn.getErrorStream();
                    String errText = "";
                    if (errStream != null) {
                        Scanner s = new Scanner(errStream).useDelimiter("\\A");
                        errText = s.hasNext() ? s.next() : "";
                    }
                    Log.e(TAG, "Lỗi HTTP Cloud Function " + responseCode + ": " + errText);
                    final String detailError = errText;
                    mainHandler.post(() -> callback.onError("Lỗi Server (" + responseCode + "): " + (detailError.isEmpty() ? "Gửi thất bại" : detailError)));
                }

                conn.disconnect();
            } catch (Exception e) {
                Log.e(TAG, "Lỗi kết nối Cloud Function", e);
                mainHandler.post(() -> callback.onError("Không thể kết nối máy chủ. Vui lòng kiểm tra lại mạng!"));
            }
        });
    }

    /**
     * Gửi ảnh JPEG của Guest lên server để tạo link tải tạm có token và hạn dùng.
     * Callback chạy trên main thread.
     */
    public static void uploadGuestPhoto(String imagePath, @NonNull GuestUploadCallback callback) {
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                File file = imagePath != null ? new File(imagePath) : null;
                if (file == null || !file.exists()) {
                    mainHandler.post(() -> callback.onError("Không tìm thấy file ảnh."));
                    return;
                }

                conn = (HttpURLConnection) new URL(UPLOAD_GUEST_URL).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "image/jpeg");
                conn.setDoOutput(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setFixedLengthStreamingMode(file.length());

                try (InputStream in = new FileInputStream(file);
                     OutputStream os = conn.getOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        os.write(buffer, 0, read);
                    }
                    os.flush();
                }

                int code = conn.getResponseCode();
                if (code == 200 || code == 201) {
                    JSONObject json = new JSONObject(readAll(conn.getInputStream()));
                    String photoId = json.getString("photoId");
                    String token = json.getString("token");
                    int ttl = json.optInt("ttlSeconds", 1800);
                    String qrUrl = GET_GUEST_PHOTO_URL
                            + "?photoId=" + URLEncoder.encode(photoId, "UTF-8")
                            + "&token=" + URLEncoder.encode(token, "UTF-8");
                    mainHandler.post(() -> callback.onSuccess(qrUrl, ttl));
                } else {
                    String detail = conn.getErrorStream() != null
                            ? readAll(conn.getErrorStream()) : "";
                    Log.e(TAG, "Upload ảnh Guest lỗi " + code + ": " + detail);
                    mainHandler.post(() -> callback.onError("Lỗi Server (" + code + ")"));
                }
            } catch (Exception e) {
                Log.e(TAG, "Lỗi upload ảnh Guest", e);
                mainHandler.post(() -> callback.onError(
                        "Không thể kết nối máy chủ. Vui lòng kiểm tra lại mạng!"));
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static String readAll(InputStream stream) {
        Scanner s = new Scanner(stream, "UTF-8").useDelimiter("\\A");
        return s.hasNext() ? s.next() : "";
    }
}