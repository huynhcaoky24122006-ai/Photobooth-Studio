package com.example.photoboothstudio.data.local.converters;

import androidx.room.TypeConverter;

import com.example.photoboothstudio.models.PhotoWindow;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Converter lưu danh sách List<PhotoWindow> thành JSON TEXT trong Room database.
 */
public class PhotoWindowListConverter {

    @TypeConverter
    public static String fromList(List<PhotoWindow> list) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        JSONArray array = new JSONArray();
        for (PhotoWindow pw : list) {
            if (pw == null) continue;
            try {
                JSONObject obj = new JSONObject();
                obj.put("x", (double) pw.getX());
                obj.put("y", (double) pw.getY());
                obj.put("width", (double) pw.getWidth());
                obj.put("height", (double) pw.getHeight());
                obj.put("index", pw.getIndex());
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        return array.toString();
    }

    @TypeConverter
    public static List<PhotoWindow> fromString(String value) {
        List<PhotoWindow> result = new ArrayList<>();
        if (value == null || value.trim().isEmpty()) {
            return result;
        }
        try {
            JSONArray array = new JSONArray(value);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                float x = (float) obj.optDouble("x", 0);
                float y = (float) obj.optDouble("y", 0);
                float width = (float) obj.optDouble("width", 0);
                float height = (float) obj.optDouble("height", 0);
                int index = obj.optInt("index", i);
                result.add(new PhotoWindow(x, y, width, height, index));
            }
        } catch (JSONException ignored) {
        }
        return result;
    }
}
