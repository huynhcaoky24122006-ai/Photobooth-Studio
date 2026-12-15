package com.example.photoboothstudio;

import android.app.Activity;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.lifecycle.Lifecycle;
import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.photoboothstudio.data.local.AppDatabase;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.local.entities.FrameEntity;
import com.example.photoboothstudio.features.admin.DashboardActivity;
import com.example.photoboothstudio.features.admin.ResourceMgmtActivity;
import com.example.photoboothstudio.features.admin.UserMgmtActivity;
import com.google.firebase.auth.FirebaseAuth;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class Group3InstrumentedTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void guestCannotOpenProtectedScreensWithLocalRole() {
        FirebaseAuth.getInstance().signOut();
        SharedPrefManager prefs = SharedPrefManager.getInstance(context);
        prefs.saveUserSession("test-guest", "", "Guest", "ADMIN");
        try {
            assertClosed(DashboardActivity.class);
            assertClosed(ResourceMgmtActivity.class);
            assertClosed(UserMgmtActivity.class);
            assertClosed(MainActivity.class);
        } finally {
            prefs.clearSession();
        }
    }

    private <T extends Activity> void assertClosed(Class<T> screen) {
        try (ActivityScenario<T> scenario = ActivityScenario.launch(screen)) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(Lifecycle.State.DESTROYED, scenario.getState());
        }
    }

    @Test public void migrationFromVersionThreePreservesExistingFrame() {
        String databaseName = "group3-migration-test";
        context.deleteDatabase(databaseName);
        try {
            try (SQLiteDatabase v3 = context.openOrCreateDatabase(databaseName, 0, null)) {
                v3.execSQL("CREATE TABLE users (id TEXT NOT NULL PRIMARY KEY, email TEXT, name TEXT, role TEXT, coins INTEGER NOT NULL, isVIP INTEGER NOT NULL, isLocked INTEGER NOT NULL DEFAULT 0, unlockedFrameIds TEXT NOT NULL, unlockedStickerIds TEXT NOT NULL)");
                v3.execSQL("CREATE TABLE photos (id TEXT NOT NULL PRIMARY KEY, photoUrl TEXT, createdAt INTEGER NOT NULL, ownerId TEXT, isPrivate INTEGER NOT NULL, storagePath TEXT)");
                v3.execSQL("CREATE TABLE frames (id TEXT NOT NULL PRIMARY KEY, name TEXT, imageUrl TEXT, isVIP INTEGER NOT NULL, priceInCoins INTEGER NOT NULL, category TEXT)");
                v3.execSQL("CREATE TABLE stickers (id TEXT NOT NULL PRIMARY KEY, name TEXT, imageUrl TEXT, isVIP INTEGER NOT NULL, priceInCoins INTEGER NOT NULL)");
                v3.execSQL("INSERT INTO frames(id,name,isVIP,priceInCoins) VALUES ('old','Vintage',0,25)");
                v3.setVersion(3);
            }
            AppDatabase v5 = Room.databaseBuilder(context, AppDatabase.class, databaseName)
                    .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5).build();
            try {
                FrameEntity frame = v5.frameDao().getAllFrames().get(0);
                assertEquals("Vintage", frame.getName());
                assertEquals(25, frame.getPriceInCoins());
                assertEquals("ALL", frame.getTargetLayout());
            } finally { v5.close(); }
        } finally { context.deleteDatabase(databaseName); }
    }
}
