package com.example.photoboothstudio;

import com.example.photoboothstudio.utils.RoleManager;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.photoboothstudio.base.BaseActivity;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.member.GalleryFragment;
import com.example.photoboothstudio.features.member.ProfileFragment;
import com.example.photoboothstudio.features.shop.ShopFragment;
import com.example.photoboothstudio.theme.ThemeColors;
import com.example.photoboothstudio.theme.ThemeManager;

/**
 * MainActivity - Single Activity Architecture cho ứng dụng Photobooth Studio.
 * Quản lý 3 Fragment chính (ProfileFragment, GalleryFragment, ShopFragment)
 * và điều hướng chuyển tab siêu mượt 60fps không giật lag.
 */
public class MainActivity extends BaseActivity {

    public static final String EXTRA_INITIAL_TAB = "EXTRA_INITIAL_TAB";
    public static final int TAB_PROFILE = 0;
    public static final int TAB_GALLERY = 1;
    public static final int TAB_SHOP = 2;

    private static final String KEY_CURRENT_TAB = "key_current_tab";

    private static final int COLOR_ACTIVE = Color.parseColor("#6750A4");
    private static final int COLOR_INACTIVE = Color.parseColor("#757575");

    private LinearLayout btnNavProfile, btnNavCamera, btnNavGallery, btnNavShop;
    private ImageView ivNavProfile, ivNavCamera, ivNavGallery, ivNavShop;
    private TextView tvNavProfile, tvNavCamera, tvNavGallery, tvNavShop;

    private ProfileFragment profileFragment;
    private GalleryFragment galleryFragment;
    private ShopFragment shopFragment;
    private Fragment activeFragment;

    private int currentTab = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);

            LinearLayout bottomNav = findViewById(R.id.bottomNavigation);
            if (bottomNav != null) {
                bottomNav.setPadding(0, 0, 0, systemBars.bottom);
            }
            return insets;
        });

        initViews();
        initFragments(savedInstanceState);
        setupListeners();

        int initialTab = TAB_PROFILE;
        if (savedInstanceState != null) {
            initialTab = savedInstanceState.getInt(KEY_CURRENT_TAB, TAB_PROFILE);
        } else if (getIntent() != null) {
            initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_PROFILE);
        }
        switchTab(initialTab);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasExtra(EXTRA_INITIAL_TAB)) {
            int tab = intent.getIntExtra(EXTRA_INITIAL_TAB, TAB_PROFILE);
            switchTab(tab);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_CURRENT_TAB, currentTab);
    }

    private void initViews() {
        btnNavProfile = findViewById(R.id.btnNavProfile);
        btnNavCamera = findViewById(R.id.btnNavCamera);
        btnNavGallery = findViewById(R.id.btnNavGallery);
        btnNavShop = findViewById(R.id.btnNavShop);

        ivNavProfile = findViewById(R.id.ivNavProfile);
        ivNavCamera = findViewById(R.id.ivNavCamera);
        ivNavGallery = findViewById(R.id.ivNavGallery);
        ivNavShop = findViewById(R.id.ivNavShop);

        tvNavProfile = findViewById(R.id.tvNavProfile);
        tvNavCamera = findViewById(R.id.tvNavCamera);
        tvNavGallery = findViewById(R.id.tvNavGallery);
        tvNavShop = findViewById(R.id.tvNavShop);
    }

    private void initFragments(@Nullable Bundle savedInstanceState) {
        FragmentManager fm = getSupportFragmentManager();
        profileFragment = (ProfileFragment) fm.findFragmentByTag("PROFILE");
        galleryFragment = (GalleryFragment) fm.findFragmentByTag("GALLERY");
        shopFragment = (ShopFragment) fm.findFragmentByTag("SHOP");

        if (profileFragment == null) profileFragment = new ProfileFragment();
        if (galleryFragment == null) galleryFragment = new GalleryFragment();
        if (shopFragment == null) shopFragment = new ShopFragment();

        if (savedInstanceState == null) {
            fm.beginTransaction()
                    .add(R.id.fragmentContainer, profileFragment, "PROFILE")
                    .add(R.id.fragmentContainer, galleryFragment, "GALLERY").hide(galleryFragment)
                    .add(R.id.fragmentContainer, shopFragment, "SHOP").hide(shopFragment)
                    .commitNow();
            activeFragment = profileFragment;
        } else {
            if (galleryFragment != null && galleryFragment.isVisible()) {
                activeFragment = galleryFragment;
            } else if (shopFragment != null && shopFragment.isVisible()) {
                activeFragment = shopFragment;
            } else {
                activeFragment = profileFragment;
            }
        }
    }

    private void setupListeners() {
        btnNavProfile.setOnClickListener(v -> switchTab(TAB_PROFILE));

        btnNavCamera.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, CameraActivity.class);
            startActivity(intent);
        });

        btnNavGallery.setOnClickListener(v -> switchTab(TAB_GALLERY));

        btnNavShop.setOnClickListener(v -> switchTab(TAB_SHOP));
    }

    public void switchTab(int tabIndex) {
        if (tabIndex < TAB_PROFILE || tabIndex > TAB_SHOP) {
            tabIndex = TAB_PROFILE;
        }
        if (currentTab == tabIndex) {
            updateTabColors(tabIndex);
            return;
        }

        Fragment targetFragment = null;
        switch (tabIndex) {
            case TAB_PROFILE:
                targetFragment = profileFragment;
                break;
            case TAB_GALLERY:
                targetFragment = galleryFragment;
                break;
            case TAB_SHOP:
                targetFragment = shopFragment;
                break;
        }

        FragmentManager fm = getSupportFragmentManager();
        if (targetFragment != null && activeFragment != targetFragment) {
            if (activeFragment != null) {
                fm.beginTransaction().hide(activeFragment).commit();
            }
            if (!targetFragment.isAdded()) {
                String tag = "PROFILE";
                if (targetFragment == galleryFragment) tag = "GALLERY";
                else if (targetFragment == shopFragment) tag = "SHOP";
                fm.beginTransaction().add(R.id.fragmentContainer, targetFragment, tag).commit();
            } else {
                fm.beginTransaction().show(targetFragment).commit();
            }
            activeFragment = targetFragment;
        }

        currentTab = tabIndex;
        updateTabColors(tabIndex);
    }

    private void updateTabColors(int activeTab) {
        setTabStyle(ivNavProfile, tvNavProfile, activeTab == TAB_PROFILE);
        setTabStyle(ivNavCamera, tvNavCamera, false);
        setTabStyle(ivNavGallery, tvNavGallery, activeTab == TAB_GALLERY);
        setTabStyle(ivNavShop, tvNavShop, activeTab == TAB_SHOP);
    }

    private void setTabStyle(@NonNull ImageView iv, @NonNull TextView tv, boolean isActive) {
        ThemeColors colors = ThemeManager.getThemeColors(this);
        int color = isActive ? colors.primary : colors.onSurfaceVariant;
        iv.setColorFilter(color);
        tv.setTextColor(color);
        tv.setTypeface(null, isActive ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }
}
