package app.cloy.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;

public class MainActivity extends AppCompatActivity {
    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) AlarmScheduler.rescheduleAll(this);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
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

    public void applyAtmosphere() {
        CloyTheme.applyWindowBackground(this, findViewById(R.id.mainRoot));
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
