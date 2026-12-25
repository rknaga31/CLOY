package app.cloy.data;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static final String NAME = "cloy_prefs";
    private static final String KEY_ONBOARDED = "onboarded";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_GREETING_STYLE = "greeting_style"; // time, hey, hi, plain
    private static final String KEY_ROLE = "role"; // student, faculty
    private static final String KEY_REMINDERS = "reminders_enabled";
    private static final String KEY_REMINDER_MIN = "reminder_minutes";
    private static final String KEY_THEME = "theme_mode"; // system, light, dark
    private static final String KEY_API_KEY = "gemini_api_key";

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public boolean isOnboarded() { return sp.getBoolean(KEY_ONBOARDED, false); }
    public void setOnboarded(boolean v) { sp.edit().putBoolean(KEY_ONBOARDED, v).apply(); }

    public String getUserName() { return sp.getString(KEY_USER_NAME, "").trim(); }
    public void setUserName(String v) { sp.edit().putString(KEY_USER_NAME, v == null ? "" : v.trim()).apply(); }

    public String getGreetingStyle() { return sp.getString(KEY_GREETING_STYLE, "time"); }
    public void setGreetingStyle(String v) { sp.edit().putString(KEY_GREETING_STYLE, v).apply(); }

    public String getRole() { return sp.getString(KEY_ROLE, "student"); }
    public void setRole(String v) { sp.edit().putString(KEY_ROLE, v).apply(); }
    public boolean isFaculty() { return "faculty".equals(getRole()); }

    public boolean isRemindersEnabled() { return sp.getBoolean(KEY_REMINDERS, true); }
    public void setRemindersEnabled(boolean v) { sp.edit().putBoolean(KEY_REMINDERS, v).apply(); }

    public int getReminderMinutes() { return sp.getInt(KEY_REMINDER_MIN, 10); }
    public void setReminderMinutes(int min) { sp.edit().putInt(KEY_REMINDER_MIN, min).apply(); }

    public String getThemeMode() { return sp.getString(KEY_THEME, "light"); }
    public void setThemeMode(String mode) { sp.edit().putString(KEY_THEME, mode).apply(); }

    public String getGeminiApiKey() { return sp.getString(KEY_API_KEY, "").trim(); }
    public void setGeminiApiKey(String key) { sp.edit().putString(KEY_API_KEY, key == null ? "" : key.trim()).apply(); }
}
