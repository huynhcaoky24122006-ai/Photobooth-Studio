package com.example.photoboothstudio;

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

import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.member.GalleryFragment;
import com.example.photoboothstudio.features.member.ProfileFragment;
import com.example.photoboothstudio.features.shop.ShopFragment;

/**
 * MainActivity - Single Activity Architecture cho ứng dụng Photobooth Studio.
 * Quản lý 3 Fragment chính (ProfileFragment, GalleryFragment, ShopFragment)
 * và điều hướng chuyển tab siêu mượt 60fps không giật lag.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TAB = "EXTRA_INITIAL_TAB";
    public static final int TAB_PROFILE = 0;
    public static final int TAB_GALLERY = 1;
    public static final int TAB_SHOP = 2;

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
        if (getIntent() != null) {
            initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_PROFILE);
        }
        switchTab(initialTab);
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
        if (savedInstanceState == null) {
            profileFragment = new ProfileFragment();
            galleryFragment = new GalleryFragment();
            shopFragment = new ShopFragment();

            fm.beginTransaction()
                    .add(R.id.fragmentContainer, profileFragment, "PROFILE")
                    .add(R.id.fragmentContainer, galleryFragment, "GALLERY").hide(galleryFragment)
                    .add(R.id.fragmentContainer, shopFragment, "SHOP").hide(shopFragment)
                    .commit();
            activeFragment = profileFragment;
        } else {
            profileFragment = (ProfileFragment) fm.findFragmentByTag("PROFILE");
            galleryFragment = (GalleryFragment) fm.findFragmentByTag("GALLERY");
            shopFragment = (ShopFragment) fm.findFragmentByTag("SHOP");
            activeFragment = profileFragment;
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

    private void switchTab(int tabIndex) {
        if (currentTab == tabIndex) return;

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

        if (targetFragment != null && activeFragment != targetFragment) {
            getSupportFragmentManager().beginTransaction()
                    .hide(activeFragment)
                    .show(targetFragment)
                    .commit();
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
        int color = isActive ? COLOR_ACTIVE : COLOR_INACTIVE;
        iv.setColorFilter(color);
        tv.setTextColor(color);
        tv.setTypeface(null, isActive ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }
}
