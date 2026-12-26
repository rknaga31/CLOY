package app.cloy;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;
import app.cloy.alarm.NotificationHelper;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;

public class CloyApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Prefs prefs = new Prefs(this);
        applyTheme(prefs.getThemeMode());
        NotificationHelper.ensureChannel(this);
        if (!prefs.isMigrated50Min()) {
            try {
                CloyDbHelper.get(this).migrateExactHourPeriodsTo50Min();
            } catch (Exception ignored) {}
            prefs.setMigrated50Min(true);
        }
    }

    public static void applyTheme(String mode) {
        if ("light".equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else if ("dark".equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }
}
