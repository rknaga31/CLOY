package app.cloy.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;

public class MainActivity extends AppCompatActivity {
    private CosmicBurstView cosmicOverlay;

    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) AlarmScheduler.rescheduleAll(this);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        cosmicOverlay = findViewById(R.id.cosmicBurstOverlay);
        applyAtmosphere();

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_today) {
                switchFragment(new TodayFragment());
            } else if (id == R.id.nav_timetable) {
                switchFragment(new TimetableFragment());
            } else if (id == R.id.nav_calendar) {
                switchFragment(new CalendarFragment());
            } else if (id == R.id.nav_settings) {
                switchFragment(new SettingsFragment());
            }
            return true;
        });

        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_today);
        }

        requestNotifPermissionIfNeeded();
        AlarmScheduler.rescheduleAll(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (CosmicBurstView.consumePendingCelebration() && cosmicOverlay != null) {
            cosmicOverlay.post(() -> burstReward());
        }
    }

    public void applyAtmosphere() {
        CloyTheme.applyWindowBackground(this, findViewById(R.id.mainRoot));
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
