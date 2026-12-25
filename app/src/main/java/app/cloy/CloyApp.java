package app.cloy;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;
import app.cloy.alarm.NotificationHelper;
import app.cloy.data.Prefs;

public class CloyApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        applyTheme(new Prefs(this).getThemeMode());
        NotificationHelper.ensureChannel(this);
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
