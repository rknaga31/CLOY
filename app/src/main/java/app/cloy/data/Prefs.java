package app.cloy.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public class Prefs {
    private static final String NAME = "cloy_prefs";
    private static final String KEY_ONBOARDED = "onboarded";
    private static final String KEY_INTRO_SEEN = "intro_seen";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_GREETING_STYLE = "greeting_style"; // time, hey, hi, plain
    private static final String KEY_ROLE = "role"; // student, faculty
    private static final String KEY_REMINDERS = "reminders_enabled";
    private static final String KEY_REMINDER_MIN = "reminder_minutes";
    private static final String KEY_EXAM_PAUSE = "exam_pause_enabled";
    private static final String KEY_FEE_ALERT = "fee_alert_enabled";
    private static final String KEY_MUTED_DATE = "muted_date_iso";
    private static final String KEY_THEME = "theme_mode"; // system, light, dark
    private static final String KEY_PALETTE = "ui_palette"; // aurora, sunset
    private static final String KEY_MIGRATED_50MIN = "migrated_50min_v24";
    private static final String KEY_SKIP_DATE = "skip_classes_date_iso";
    private static final String KEY_SKIP_KEYS = "skip_classes_keys";
    private static final String KEY_TOUR_SEEN = "spotlight_tour_seen_v32";
    private static final String KEY_WIDGET_TIP_DISMISSED = "widget_tip_dismissed_v24";
    private static final String KEY_OEM_BANNER_DISMISSED = "oem_banner_dismissed_v24";
    private static final String KEY_BENTO_NUDGE_SEEN = "today_bento_nudge_seen_v43";
    private static final String KEY_ATT_NUDGE_DISMISSED = "today_att_nudge_dismissed_v43";

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public boolean isOnboarded() { return sp.getBoolean(KEY_ONBOARDED, false); }
    public void setOnboarded(boolean v) { sp.edit().putBoolean(KEY_ONBOARDED, v).apply(); }

    public boolean isIntroSeen() { return sp.getBoolean(KEY_INTRO_SEEN, false); }
    public void setIntroSeen(boolean v) { sp.edit().putBoolean(KEY_INTRO_SEEN, v).apply(); }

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

    public static String formatLeadTime(int minutes) {
        if (minutes < 60) return minutes + " min";
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " hr" : h + " hr " + m + "m";
    }

    // Default exam-week pause ON for Students, OFF for Faculty (invigilation/duties)
    public boolean isExamPauseEnabled() {
        return sp.contains(KEY_EXAM_PAUSE) ? sp.getBoolean(KEY_EXAM_PAUSE, true) : !isFaculty();
    }
    public void setExamPauseEnabled(boolean v) { sp.edit().putBoolean(KEY_EXAM_PAUSE, v).apply(); }

    public boolean isFeeAlertEnabled() { return sp.getBoolean(KEY_FEE_ALERT, true); }
    public void setFeeAlertEnabled(boolean v) { sp.edit().putBoolean(KEY_FEE_ALERT, v).apply(); }

    public String getMutedDateIso() { return sp.getString(KEY_MUTED_DATE, ""); }
    public void setMutedDateIso(String iso) { sp.edit().putString(KEY_MUTED_DATE, iso == null ? "" : iso).apply(); }
    public boolean isDateMuted(String iso) { return iso != null && iso.equals(getMutedDateIso()); }

    public String getThemeMode() { return sp.getString(KEY_THEME, "light"); }
    public void setThemeMode(String mode) { sp.edit().putString(KEY_THEME, mode).apply(); }

    public String getPalette() { return sp.getString(KEY_PALETTE, "aurora"); }
    public void setPalette(String palette) { sp.edit().putString(KEY_PALETTE, palette).apply(); }
    public boolean isSunset() { return "sunset".equals(getPalette()); }

    public boolean isMigrated50Min() { return sp.getBoolean(KEY_MIGRATED_50MIN, false); }
    public void setMigrated50Min(boolean v) { sp.edit().putBoolean(KEY_MIGRATED_50MIN, v).apply(); }

    public Set<String> getSkippedClassKeys(String dateIso) {
        if (dateIso == null || !dateIso.equals(sp.getString(KEY_SKIP_DATE, ""))) {
            return new HashSet<>();
        }
        Set<String> saved = sp.getStringSet(KEY_SKIP_KEYS, null);
        return saved == null ? new HashSet<>() : new HashSet<>(saved);
    }

    public boolean isClassSkipped(String dateIso, int startMin, String courseKey) {
        return getSkippedClassKeys(dateIso).contains(startMin + "_" + courseKey);
    }

    public void toggleSkipClass(String dateIso, int startMin, String courseKey) {
        Set<String> set = getSkippedClassKeys(dateIso);
        String key = startMin + "_" + courseKey;
        if (set.contains(key)) set.remove(key);
        else set.add(key);
        sp.edit().putString(KEY_SKIP_DATE, dateIso).putStringSet(KEY_SKIP_KEYS, set).apply();
    }

    public boolean isTourSeen() { return sp.getBoolean(KEY_TOUR_SEEN, false); }
    public void setTourSeen(boolean v) { sp.edit().putBoolean(KEY_TOUR_SEEN, v).apply(); }

    public boolean isWidgetTipDismissed() { return sp.getBoolean(KEY_WIDGET_TIP_DISMISSED, false); }
    public void setWidgetTipDismissed(boolean v) { sp.edit().putBoolean(KEY_WIDGET_TIP_DISMISSED, v).apply(); }

    public boolean isOemBannerDismissed() { return sp.getBoolean(KEY_OEM_BANNER_DISMISSED, false); }
    public void setOemBannerDismissed(boolean v) { sp.edit().putBoolean(KEY_OEM_BANNER_DISMISSED, v).apply(); }

    public boolean isBentoNudgeSeen() { return sp.getBoolean(KEY_BENTO_NUDGE_SEEN, false); }
    public void setBentoNudgeSeen(boolean v) { sp.edit().putBoolean(KEY_BENTO_NUDGE_SEEN, v).apply(); }

    public String getAttNudgeDismissedKey() { return sp.getString(KEY_ATT_NUDGE_DISMISSED, ""); }
    public void setAttNudgeDismissedKey(String k) { sp.edit().putString(KEY_ATT_NUDGE_DISMISSED, k == null ? "" : k).apply(); }

    public void clearAll() {
        sp.edit().clear().commit();
    }
}
