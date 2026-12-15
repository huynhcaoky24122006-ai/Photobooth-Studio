package com.example.photoboothstudio.data.mapper;

import com.example.photoboothstudio.data.local.entities.FrameEntity;
import com.example.photoboothstudio.models.Frame;

import java.util.ArrayList;
import java.util.List;

/**
 * FrameMapper chuyển đổi giữa FrameEntity (Room) và Frame (model dùng ở UI/Firebase).
 */
public final class FrameMapper {

    private FrameMapper() {
    }

    /** FrameEntity → Frame. Trả về null nếu entity là null. */
    public static Frame toModel(FrameEntity entity) {
        if (entity == null) {
            return null;
        }
        return new Frame(
                entity.getId(),
                entity.getName(),
                entity.getImageUrl(),
                entity.isVIP(),
                entity.getPriceInCoins(),
                entity.getCategory(),
                entity.getTargetLayout(),
                entity.getCanvasWidth(),
                entity.getCanvasHeight(),
                entity.getPhotoWindows()
        );
    }

    /** Frame → FrameEntity. Trả về null nếu model là null. */
    public static FrameEntity toEntity(Frame model) {
        if (model == null) {
            return null;
        }
        return new FrameEntity(
                model.getId(),
                model.getName(),
                model.getImageUrl(),
                model.isVIP(),
                model.getPriceInCoins(),
                model.getCategory(),
                model.getTargetLayout(),
                model.getCanvasWidth(),
                model.getCanvasHeight(),
                model.getPhotoWindows()
        );
    }

    /** Danh sách FrameEntity → danh sách Frame. Bỏ qua phần tử null. */
    public static List<Frame> toModelList(List<FrameEntity> entities) {
        if (entities == null) {
            return new ArrayList<>();
        }
        List<Frame> result = new ArrayList<>(entities.size());
        for (FrameEntity entity : entities) {
            Frame model = toModel(entity);
            if (model != null) {
                result.add(model);
            }
        }
        return result;
    }

    /** Danh sách Frame → danh sách FrameEntity. Bỏ qua phần tử null. */
    public static List<FrameEntity> toEntityList(List<Frame> models) {
        if (models == null) {
            return new ArrayList<>();
        }
        List<FrameEntity> result = new ArrayList<>(models.size());
        for (Frame model : models) {
            FrameEntity entity = toEntity(model);
            if (entity != null) {
                result.add(entity);
            }
        }
        return result;
    }
}
