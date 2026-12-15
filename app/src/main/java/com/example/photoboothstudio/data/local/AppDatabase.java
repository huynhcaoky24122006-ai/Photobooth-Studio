package com.example.photoboothstudio.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.photoboothstudio.data.local.converters.PhotoWindowListConverter;
import com.example.photoboothstudio.data.local.converters.StringListConverter;
import com.example.photoboothstudio.data.local.dao.FrameDao;
import com.example.photoboothstudio.data.local.dao.PhotoDao;
import com.example.photoboothstudio.data.local.dao.StickerDao;
import com.example.photoboothstudio.data.local.dao.UserDao;
import com.example.photoboothstudio.data.local.entities.FrameEntity;
import com.example.photoboothstudio.data.local.entities.PhotoEntity;
import com.example.photoboothstudio.data.local.entities.StickerEntity;
import com.example.photoboothstudio.data.local.entities.UserEntity;

/**
 * AppDatabase khởi tạo Room Database cục bộ (Level 0/P0).
 * Quản lý các Entity: UserEntity, PhotoEntity, FrameEntity, StickerEntity.
 * Cung cấp các phương thức truy cập DAO.
 */
@Database(
        entities = {
                UserEntity.class,
                PhotoEntity.class,
                FrameEntity.class,
                StickerEntity.class
        },
        version = 5,
        exportSchema = false
)
@TypeConverters({StringListConverter.class, PhotoWindowListConverter.class})
public abstract class AppDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "photobooth_studio_db";
    private static volatile AppDatabase instance;

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE users ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE photos ADD COLUMN storagePath TEXT");
        }
    };

    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE frames ADD COLUMN targetLayout TEXT NOT NULL DEFAULT 'ALL'");
        }
    };

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE frames ADD COLUMN canvasWidth INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE frames ADD COLUMN canvasHeight INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE frames ADD COLUMN photoWindows TEXT");
        }
    };

    // Các phương thức trừu tượng để lấy DAO
    public abstract UserDao userDao();
    public abstract PhotoDao photoDao();
    public abstract FrameDao frameDao();
    public abstract StickerDao stickerDao();

    // Singleton Pattern khởi tạo Database
    public static AppDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME
                            )
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return instance;
    }
}
