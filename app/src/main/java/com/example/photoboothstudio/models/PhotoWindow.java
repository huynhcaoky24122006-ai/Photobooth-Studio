package com.example.photoboothstudio.models;

import java.io.Serializable;

/**
 * PhotoWindow định nghĩa vị trí và kích thước của một khung cửa sổ ảnh (Photo Slot)
 * trong mẫu Frame template metadata.
 */
public class PhotoWindow implements Serializable {
    private float x;
    private float y;
    private float width;
    private float height;
    private int index;

    // Constructor rỗng bắt buộc cho Firebase Deserialization
    public PhotoWindow() {
    }

    public PhotoWindow(float x, float y, float width, float height, int index) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.index = index;
    }

    public float getX() {
        return x;
    }

    public void setX(float x) {
        this.x = x;
    }

    public float getY() {
        return y;
    }

    public void setY(float y) {
        this.y = y;
    }

    public float getWidth() {
        return width;
    }

    public void setWidth(float width) {
        this.width = width;
    }

    public float getHeight() {
        return height;
    }

    public void setHeight(float height) {
        this.height = height;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }
}
