package app.cloy.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import app.cloy.data.CalendarDay;
import app.cloy.data.CampusEvents;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.TimeUtil;
import app.cloy.widget.CloyWidgetProvider;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class AlarmScheduler {
    private static final int MAX_ALARMS = 40;
    private static final int[] FEE_ALERT_IDS = {2001, 2002};
    private static final String ACTION_FIRE = "app.cloy.action.CLASS_REMINDER";

    private AlarmScheduler() {}

    public static void rescheduleAll(Context ctx) {
        cancelAll(ctx);

        // Keep home screen widget synced whenever schedule/settings change
        CloyWidgetProvider.updateAll(ctx);

        Prefs prefs = new Prefs(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        long now = System.currentTimeMillis();
        SimpleDateFormat isoFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        // Schedule gentle offline tuition fee deadline alerts for Students ONLY (never Faculty!)
        if (!prefs.isFaculty() && prefs.isFeeAlertEnabled()) {
            scheduleOneShotAlert(ctx, am, isoFmt, now, FEE_ALERT_IDS[0],
                    "2027-01-20", 9, 0,
                    "Tuition fee due in 2 days",
                    "Last date: 22 Jan 2027");
            scheduleOneShotAlert(ctx, am, isoFmt, now, FEE_ALERT_IDS[1],
                    "2027-01-22", 8, 30,
                    "Tuition fee due today",
                    "Last date for paying tuition fees");
        }

        if (!prefs.isRemindersEnabled()) return;

        int leadMin = prefs.getReminderMinutes();
        boolean examPause = prefs.isExamPauseEnabled();
        String mutedDate = prefs.getMutedDateIso();
        CloyDbHelper db = CloyDbHelper.get(ctx);
        String todayIso = TimeUtil.todayIso();
        List<CalendarDay> days = db.getUpcomingWorkingDays(todayIso, 14);

        int reqCode = 1000;

        for (CalendarDay day : days) {
            if (CampusEvents.isHoliday(day.dateIso) && !CloyDbHelper.isWorkingDayOverride(day)) continue;
            if (day.dateIso.equals(mutedDate)) continue;
            if (examPause && CampusEvents.isExamDate(day.dateIso)) continue;

            Date dateObj;
            try {
                dateObj = isoFmt.parse(day.dateIso);
            } catch (Exception e) {
                continue;
            }
            if (dateObj == null) continue;

            List<ClassEntry> grouped = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(day.dayOrder));
            for (ClassEntry entry : grouped) {
                if (prefs.isClassSkipped(day.dateIso, entry.startMin, entry.getCourseKey())) continue;
                Calendar trigger = Calendar.getInstance();
                trigger.setTime(dateObj);
                int triggerMin = Math.max(0, entry.startMin - leadMin);
                trigger.set(Calendar.HOUR_OF_DAY, triggerMin / 60);
                trigger.set(Calendar.MINUTE, triggerMin % 60);
                trigger.set(Calendar.SECOND, 0);
                trigger.set(Calendar.MILLISECOND, 0);

                if (trigger.getTimeInMillis() <= now + 15000L) continue;

                String roomPart = entry.isMissingRoom() ? "Venue not set" : entry.room;
                String title = entry.getDisplayTitle();
                String sectionPart = (prefs.isFaculty() && entry.faculty != null) ? entry.faculty.trim() : "";
                String timePart = TimeUtil.format12(entry.startMin) + " – " + TimeUtil.format12(entry.endMin);
                String subtitle = !sectionPart.isEmpty()
                        ? timePart + " · " + sectionPart + " · " + roomPart
                        : timePart + " · " + roomPart;

                Intent intent = new Intent(ctx, ClassReminderReceiver.class);
                intent.setAction(ACTION_FIRE);
                intent.putExtra("notif_id", reqCode);
                intent.putExtra("is_class", true);
                intent.putExtra("course_code", title);
                intent.putExtra("section", sectionPart);
                intent.putExtra("venue", roomPart);
                intent.putExtra("time_range", timePart);
                intent.putExtra("title", title);
                intent.putExtra("subtitle", subtitle);
                intent.putExtra("lead_min", leadMin);

                PendingIntent pi = PendingIntent.getBroadcast(
                        ctx, reqCode, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                scheduleExactSafe(am, trigger.getTimeInMillis(), pi);
                reqCode++;
                if (reqCode >= 1000 + MAX_ALARMS) return;
            }
        }
    }

    public static void cancelAll(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 1000; i < 1000 + MAX_ALARMS; i++) {
            cancelOne(ctx, am, i);
        }
        for (int id : FEE_ALERT_IDS) {
            cancelOne(ctx, am, id);
        }
    }

    private static void cancelOne(Context ctx, AlarmManager am, int reqCode) {
        Intent intent = new Intent(ctx, ClassReminderReceiver.class);
        intent.setAction(ACTION_FIRE);
        PendingIntent pi = PendingIntent.getBroadcast(
                ctx, reqCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    private static void scheduleOneShotAlert(Context ctx, AlarmManager am, SimpleDateFormat isoFmt,
                                             long now, int reqCode, String dateIso, int hour, int minute,
                                             String title, String subtitle) {
        try {
            Date dateObj = isoFmt.parse(dateIso);
            if (dateObj == null) return;
            Calendar cal = Calendar.getInstance();
            cal.setTime(dateObj);
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= now + 15000L) return;

            Intent intent = new Intent(ctx, ClassReminderReceiver.class);
            intent.setAction(ACTION_FIRE);
            intent.putExtra("notif_id", reqCode);
            intent.putExtra("title", title);
            intent.putExtra("subtitle", subtitle);
            intent.putExtra("lead_min", -1);

            PendingIntent pi = PendingIntent.getBroadcast(
                    ctx, reqCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            scheduleExactSafe(am, cal.getTimeInMillis(), pi);
        } catch (Exception ignored) {}
    }

    private static void scheduleExactSafe(AlarmManager am, long whenMillis, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi);
            }
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi);
        }
    }
}
