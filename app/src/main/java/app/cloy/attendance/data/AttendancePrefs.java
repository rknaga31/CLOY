package app.cloy.attendance.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Separate preferences file so existing app Prefs.java stays completely untouched. */
public final class AttendancePrefs {
    private static final String NAME = "cloy_attendance_prefs";
    private static final String KEY_GUIDE_SEEN = "att_guide_seen";
    private static final String KEY_HOME_TIP_SEEN = "att_home_tip_seen";
    private static final String KEY_LAST_TOPIC_PREFIX = "att_last_topic_";

    private final SharedPreferences sp;

    public AttendancePrefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public boolean isGuideSeen() { return sp.getBoolean(KEY_GUIDE_SEEN, false); }
    public void setGuideSeen(boolean seen) { sp.edit().putBoolean(KEY_GUIDE_SEEN, seen).apply(); }

    public boolean isHomeTipSeen() { return sp.getBoolean(KEY_HOME_TIP_SEEN, false); }
    public void setHomeTipSeen(boolean seen) { sp.edit().putBoolean(KEY_HOME_TIP_SEEN, seen).apply(); }

    public String getLastTopic(String courseCode) {
        if (courseCode == null) return "";
        return sp.getString(KEY_LAST_TOPIC_PREFIX + courseCode.trim().toUpperCase(), "").trim();
    }

    public void setLastTopic(String courseCode, String topic) {
        if (courseCode == null) return;
        String clean = topic == null ? "" : topic.trim();
        sp.edit().putString(KEY_LAST_TOPIC_PREFIX + courseCode.trim().toUpperCase(), clean).apply();
    }

    public void clearAll() {
        sp.edit().clear().commit();
    }
}
