package app.cloy.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

import app.cloy.R;
import app.cloy.data.CalendarDay;
import app.cloy.data.CampusEvents;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.ui.CloyTheme;
import app.cloy.ui.MainActivity;
import app.cloy.util.TimeUtil;

/**
 * 100% offline home screen widget — D1 Swiss Split executive design.
 * Bare ROOM column | 1dp hairline | DO eyebrow + Course Code + time/section.
 */
public class CloyWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateOne(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            ComponentName cn = new ComponentName(ctx, CloyWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids == null || ids.length == 0) return;
            for (int id : ids) {
                updateOne(ctx, mgr, id);
            }
        } catch (Exception ignored) {}
    }

    private static void updateOne(Context ctx, AppWidgetManager mgr, int widgetId) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_cloy);
        int acc = CloyTheme.accentColor(ctx);
        rv.setTextColor(R.id.tvWidgetStatus, acc);
        rv.setTextColor(R.id.tvWidgetStamp, acc);

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, 7700, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        rv.setOnClickPendingIntent(R.id.widgetRoot, pi);

        CloyDbHelper db = CloyDbHelper.get(ctx);
        Prefs prefs = new Prefs(ctx);
        String todayIso = TimeUtil.todayIso();
        CalendarDay todayCal = db.getCalendarDay(todayIso);
        CalendarDay nextDay = db.getNextWorkingDayAfter(todayIso);
        boolean isHoliday = (todayCal == null)
                || (CampusEvents.isHoliday(todayIso) && !CloyDbHelper.isWorkingDayOverride(todayCal));
        boolean isExamPaused = CampusEvents.isExamDate(todayIso) && prefs.isExamPauseEnabled();
        boolean isMuted = prefs.isDateMuted(todayIso);

        if (db.getTotalClassCount() == 0) {
            rv.setViewVisibility(R.id.widgetRoomCol, View.GONE);
            rv.setViewVisibility(R.id.widgetDivider, View.GONE);
            rv.setTextViewText(R.id.tvWidgetStatus, isHoliday ? "CLOY · OFF" : "DO " + todayCal.dayOrder + " · SETUP");
            rv.setTextViewText(R.id.tvWidgetTitle, "Add timetable");
            rv.setTextViewText(R.id.tvWidgetTime, "Tap to upload screenshots or scan QR");
            mgr.updateAppWidget(widgetId, rv);
            return;
        }

        if (isHoliday || isMuted || isExamPaused) {
            rv.setViewVisibility(R.id.widgetRoomCol, View.GONE);
            rv.setViewVisibility(R.id.widgetDivider, View.GONE);
            rv.setTextViewText(R.id.tvWidgetStatus, isExamPaused ? "EXAM WEEK · PAUSED" : (isMuted ? "TODAY · MUTED" : "HOLIDAY"));
            rv.setTextViewText(R.id.tvWidgetTitle, isExamPaused ? "All the best!" : "No classes today");
            rv.setTextViewText(R.id.tvWidgetTime,
                    nextDay != null ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (DO " + nextDay.dayOrder + ")"
                            : "Enjoy your break");
            mgr.updateAppWidget(widgetId, rv);
            return;
        }

        List<ClassEntry> classes = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(todayCal.dayOrder));
        int nowMin = TimeUtil.nowMinutes();
        ClassEntry ongoing = null;
        ClassEntry upcoming = null;
        for (ClassEntry c : classes) {
            if (prefs.isClassSkipped(todayIso, c.startMin, c.getCourseKey())) continue;
            if (nowMin >= c.startMin && nowMin < c.endMin) {
                ongoing = c;
                break;
            }
            if (c.startMin > nowMin && upcoming == null) {
                upcoming = c;
            }
        }

        ClassEntry target = ongoing != null ? ongoing : upcoming;
        if (target != null) {
            String stateLabel = ongoing != null
                    ? "DO " + todayCal.dayOrder + " · " + Math.max(1, ongoing.endMin - nowMin) + "M LEFT"
                    : "DO " + todayCal.dayOrder + " · UP NEXT";
            rv.setViewVisibility(R.id.widgetRoomCol, View.VISIBLE);
            rv.setViewVisibility(R.id.widgetDivider, View.VISIBLE);
            rv.setTextViewText(R.id.tvWidgetVenue, target.isMissingRoom() ? "—" : target.room);
            rv.setTextViewText(R.id.tvWidgetStatus, stateLabel);

            String shortName = app.cloy.data.SubjectNamesPrefs.get(ctx, target.getCourseKey());
            String codeTitle = target.getDisplayTitle();
            String timePart = TimeUtil.format12(target.startMin) + " – " + TimeUtil.format12(target.endMin);
            String sec = (prefs.isFaculty() && target.faculty != null) ? target.faculty.trim() : "";

            if (!shortName.isEmpty()) {
                rv.setTextViewText(R.id.tvWidgetTitle, shortName);
                StringBuilder meta = new StringBuilder(codeTitle);
                if (!sec.isEmpty()) meta.append(" · ").append(sec);
                meta.append(" · ").append(timePart);
                rv.setTextViewText(R.id.tvWidgetTime, meta.toString());
            } else {
                rv.setTextViewText(R.id.tvWidgetTitle, codeTitle);
                rv.setTextViewText(R.id.tvWidgetTime, sec.isEmpty() ? timePart : timePart + " · " + sec);
            }
        } else {
            rv.setViewVisibility(R.id.widgetRoomCol, View.GONE);
            rv.setViewVisibility(R.id.widgetDivider, View.GONE);
            rv.setTextViewText(R.id.tvWidgetStatus, "DO " + todayCal.dayOrder + " · ALL DONE");
            rv.setTextViewText(R.id.tvWidgetTitle, classes.isEmpty() ? "Free day" : "Done for today");
            rv.setTextViewText(R.id.tvWidgetTime,
                    nextDay != null ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (DO " + nextDay.dayOrder + ")"
                            : "Enjoy the rest of your day");
        }

        mgr.updateAppWidget(widgetId, rv);
    }
}
