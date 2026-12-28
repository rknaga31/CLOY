package app.cloy.ui;

import android.Manifest;
import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;

public class MainActivity extends AppCompatActivity {
    private CosmicBurstView cosmicOverlay;
    private View dockTabRow, dockGlidePill, topScrimOverlay, mainBrandBar, contentColumn;
    private View bgOrb1, bgOrb2, bgOrb3;
    private Runnable onTopScrimTap;
    private OrbitFabHelper activeOrbit;
    private final View[] tabContainers = new View[4];
    private final ImageView[] tabIcons = new ImageView[4];
    private final TextView[] tabLabels = new TextView[4];
    private final List<Animator> flowAnimators = new ArrayList<>();
    private int currentTabIndex = 0;

    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) AlarmScheduler.rescheduleAll(this);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        cosmicOverlay = findViewById(R.id.cosmicBurstOverlay);
        app.cloy.devnote.CloyWordmarkEasterEgg.attach(this, findViewById(R.id.tvMainBrandLogo), cosmicOverlay);
        bgOrb1 = findViewById(R.id.bgOrb1);
        bgOrb2 = findViewById(R.id.bgOrb2);
        bgOrb3 = findViewById(R.id.bgOrb3);
        dockTabRow = findViewById(R.id.dockTabRow);
        dockGlidePill = findViewById(R.id.dockGlidePill);
        mainBrandBar = findViewById(R.id.mainBrandBar);
        contentColumn = findViewById(R.id.contentColumn);
        topScrimOverlay = findViewById(R.id.topScrimOverlay);
        if (topScrimOverlay != null) {
            topScrimOverlay.setOnClickListener(v -> {
                if (onTopScrimTap != null) onTopScrimTap.run();
            });
        }

        tabContainers[0] = findViewById(R.id.nav_today);
        tabContainers[1] = findViewById(R.id.nav_timetable);
        tabContainers[2] = findViewById(R.id.nav_calendar);
        tabContainers[3] = findViewById(R.id.nav_settings);

        tabIcons[0] = findViewById(R.id.ic_nav_today);
        tabIcons[1] = findViewById(R.id.ic_nav_timetable);
        tabIcons[2] = findViewById(R.id.ic_nav_calendar);
        tabIcons[3] = findViewById(R.id.ic_nav_settings);

        tabLabels[0] = findViewById(R.id.tv_nav_today);
        tabLabels[1] = findViewById(R.id.tv_nav_timetable);
        tabLabels[2] = findViewById(R.id.tv_nav_calendar);
        tabLabels[3] = findViewById(R.id.tv_nav_settings);

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            tabContainers[i].setOnClickListener(v -> selectTabIndex(idx, true));
        }

        if (savedInstanceState != null) {
            currentTabIndex = savedInstanceState.getInt("cloy_tab_idx", 0);
        }

        applyAtmosphere();
        setupEdgeToEdgeInsets();
        startFlowingOrbs();

        dockTabRow.post(() -> {
            updateGlidePill(currentTabIndex, false);
            updateDockStyles(currentTabIndex, false);
        });

        if (savedInstanceState == null) {
            switchFragment(new TodayFragment());
        } else {
            updateDockStyles(currentTabIndex, false);
        }

        requestNotifPermissionIfNeeded();
        AlarmScheduler.rescheduleAll(this);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (activeOrbit != null && activeOrbit.isOpen()) {
                    activeOrbit.setOpen(false, true);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
    }

    /** Tracks any expanded Orbit Radial Arc so Android Back closes it before exiting. */
    public void setActiveOrbit(OrbitFabHelper orbit) {
        this.activeOrbit = orbit;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("cloy_tab_idx", currentTabIndex);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (CosmicBurstView.consumePendingCelebration() && cosmicOverlay != null) {
            cosmicOverlay.post(this::burstReward);
        }
    }

    @Override
    protected void onDestroy() {
        stopFlowingOrbs();
        super.onDestroy();
    }

    public void selectTab(int tabId) {
        int idx = 0;
        if (tabId == R.id.nav_timetable) idx = 1;
        else if (tabId == R.id.nav_calendar) idx = 2;
        else if (tabId == R.id.nav_settings) idx = 3;
        selectTabIndex(idx, true);
    }

    private void selectTabIndex(int idx, boolean animate) {
        if (idx == currentTabIndex && getSupportFragmentManager().findFragmentById(R.id.fragmentContainer) != null) {
            if (animate) {
                tabIcons[idx].animate().cancel();
                tabIcons[idx].setScaleX(0.86f);
                tabIcons[idx].setScaleY(0.86f);
                tabIcons[idx].animate().scaleX(1f).scaleY(1f)
                        .setDuration(300)
                        .setInterpolator(new OvershootInterpolator(2.2f))
                        .start();
            }
            return;
        }
        currentTabIndex = idx;
        updateGlidePill(idx, animate);
        updateDockStyles(idx, animate);

        Fragment f;
        if (idx == 0) f = new TodayFragment();
        else if (idx == 1) f = new TimetableFragment();
        else if (idx == 2) f = new CalendarFragment();
        else f = new SettingsFragment();
        switchFragment(f);
    }

    private void updateGlidePill(int idx, boolean animate) {
        int rowW = dockTabRow.getWidth();
        if (rowW <= 0) return;
        int slotW = rowW / 4;
        ViewGroup.LayoutParams lp = dockGlidePill.getLayoutParams();
        if (lp.width != slotW) {
            lp.width = slotW;
            dockGlidePill.setLayoutParams(lp);
        }
        float targetX = idx * slotW;
        if (animate) {
            dockGlidePill.animate().cancel();
            dockGlidePill.animate()
                    .translationX(targetX)
                    .setDuration(320)
                    .setInterpolator(new OvershootInterpolator(0.9f))
                    .start();
        } else {
            dockGlidePill.setTranslationX(targetX);
        }
    }

    private void updateDockStyles(int activeIdx, boolean animate) {
        int accent = CloyTheme.accentColor(this);
        int muted = ContextCompat.getColor(this, R.color.cloy_text_tertiary);
        dockGlidePill.setBackground(CloyTheme.makeSoftPill(this, 23));

        for (int i = 0; i < 4; i++) {
            boolean on = (i == activeIdx);
            int col = on ? accent : muted;
            tabIcons[i].setImageTintList(ColorStateList.valueOf(col));
            tabLabels[i].setTextColor(col);
            tabLabels[i].setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            if (on && animate) {
                tabIcons[i].animate().cancel();
                tabIcons[i].setScaleX(0.84f);
                tabIcons[i].setScaleY(0.84f);
                tabIcons[i].animate().scaleX(1f).scaleY(1f)
                        .setDuration(320)
                        .setInterpolator(new OvershootInterpolator(2.4f))
                        .start();
            }
        }
    }

    /** Syncs top scrim covering status bar + Cloy brand bar seamlessly with OrbitFabHelper. */
    public void setTopScrimVisible(boolean open, boolean animate, Runnable onDismiss) {
        if (topScrimOverlay == null) return;
        this.onTopScrimTap = open ? onDismiss : null;
        int topH = 0;
        if (contentColumn != null) topH += contentColumn.getPaddingTop();
        if (mainBrandBar != null) topH += mainBrandBar.getHeight();
        if (topH > 0) {
            ViewGroup.LayoutParams lp = topScrimOverlay.getLayoutParams();
            if (lp.height != topH) {
                lp.height = topH;
                topScrimOverlay.setLayoutParams(lp);
            }
        }
        topScrimOverlay.animate().cancel();
        if (open) {
            topScrimOverlay.setVisibility(View.VISIBLE);
            if (animate) {
                topScrimOverlay.animate().alpha(1f).setDuration(190L).start();
            } else {
                topScrimOverlay.setAlpha(1f);
            }
        } else if (animate) {
            topScrimOverlay.animate().alpha(0f).setDuration(160L)
                    .withEndAction(() -> topScrimOverlay.setVisibility(View.GONE))
                    .start();
        } else {
            topScrimOverlay.setAlpha(0f);
            topScrimOverlay.setVisibility(View.GONE);
        }
    }

    public void applyAtmosphere() {
        CloyTheme.applyWindowBackground(this, findViewById(R.id.mainRoot));
        CloyTheme.applyWordmarkGradient(this, findViewById(R.id.tvMainBrandLogo));
        boolean sunset = CloyTheme.isSunset(this);
        int c1 = sunset ? Color.parseColor("#47F97316") : Color.parseColor("#476366F1");
        int c2 = sunset ? Color.parseColor("#40EC4899") : Color.parseColor("#400EA5E9");
        int c3 = sunset ? Color.parseColor("#388B5CF6") : Color.parseColor("#3814B8A6");
        bgOrb1.setBackground(makeSoftOrb(c1, UiDialogs.dp(this, 125)));
        bgOrb2.setBackground(makeSoftOrb(c2, UiDialogs.dp(this, 120)));
        bgOrb3.setBackground(makeSoftOrb(c3, UiDialogs.dp(this, 95)));
        updateDockStyles(currentTabIndex, false);
    }

    private void setupEdgeToEdgeInsets() {
        View mainRoot = findViewById(R.id.mainRoot);
        View contentColumn = findViewById(R.id.contentColumn);
        View bottomNavDock = findViewById(R.id.bottomNavDock);
        final int baseDockMarginBottom = UiDialogs.dp(this, 14);
        final int baseDockMarginH = UiDialogs.dp(this, 14);

        ViewCompat.setOnApplyWindowInsetsListener(mainRoot, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            if (contentColumn != null) {
                contentColumn.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            if (bottomNavDock != null && bottomNavDock.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) bottomNavDock.getLayoutParams();
                mlp.leftMargin = baseDockMarginH + bars.left;
                mlp.rightMargin = baseDockMarginH + bars.right;
                mlp.bottomMargin = baseDockMarginBottom + bars.bottom;
                bottomNavDock.setLayoutParams(mlp);
            }
            return insets;
        });
        ViewCompat.requestApplyInsets(mainRoot);
    }

    private GradientDrawable makeSoftOrb(int centerColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gd.setGradientRadius(radiusPx);
        gd.setColors(new int[]{centerColor, Color.TRANSPARENT});
        return gd;
    }

    private void startFlowingOrbs() {
        stopFlowingOrbs();
        float d1 = UiDialogs.dp(this, 36);
        float d2 = UiDialogs.dp(this, 42);
        flowAnimators.add(makeDrift(bgOrb1, "translationX", 0f, -d1, 12000));
        flowAnimators.add(makeDrift(bgOrb1, "translationY", 0f, d2, 13500));
        flowAnimators.add(makeDrift(bgOrb2, "translationX", 0f, d2, 14000));
        flowAnimators.add(makeDrift(bgOrb2, "translationY", 0f, -d1, 12500));
        flowAnimators.add(makeDrift(bgOrb3, "translationX", 0f, -d1 * 0.7f, 10500));
        flowAnimators.add(makeDrift(bgOrb3, "translationY", d1 * 0.4f, -d2 * 0.7f, 11500));
        for (Animator a : flowAnimators) a.start();
    }

    private Animator makeDrift(View target, String prop, float from, float to, long duration) {
        ObjectAnimator oa = ObjectAnimator.ofFloat(target, prop, from, to);
        oa.setDuration(duration);
        oa.setRepeatMode(ValueAnimator.REVERSE);
        oa.setRepeatCount(ValueAnimator.INFINITE);
        oa.setInterpolator(new AccelerateDecelerateInterpolator());
        return oa;
    }

    private void stopFlowingOrbs() {
        for (Animator a : flowAnimators) a.cancel();
        flowAnimators.clear();
    }

    public void burstCosmicFrom(View anchor) {
        if (cosmicOverlay == null || anchor == null) return;
        float[] pt = centerInOverlay(anchor);
        cosmicOverlay.burstCosmic(pt[0], pt[1], CloyTheme.isSunset(this));
    }

    public void burstMiniFrom(View anchor) {
        if (cosmicOverlay == null || anchor == null) return;
        float[] pt = centerInOverlay(anchor);
        cosmicOverlay.burstMini(pt[0], pt[1], CloyTheme.isSunset(this));
    }

    public void burstReward() {
        if (cosmicOverlay == null) return;
        cosmicOverlay.burstReward(cosmicOverlay.getWidth() * 0.5f,
                cosmicOverlay.getHeight() * 0.36f,
                CloyTheme.isSunset(this));
    }

    private float[] centerInOverlay(View anchor) {
        int[] aLoc = new int[2];
        int[] oLoc = new int[2];
        anchor.getLocationInWindow(aLoc);
        cosmicOverlay.getLocationInWindow(oLoc);
        return new float[]{
                (aLoc[0] - oLoc[0]) + anchor.getWidth() * 0.5f,
                (aLoc[1] - oLoc[1]) + anchor.getHeight() * 0.5f
        };
    }

    private void switchFragment(Fragment f) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, f)
                .commit();
    }

    private void requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }
}
