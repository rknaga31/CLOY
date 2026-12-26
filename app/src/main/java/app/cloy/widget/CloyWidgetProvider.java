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
import app.cloy.ui.MainActivity;
import app.cloy.util.TimeUtil;

/**
 * 100% offline home screen widget matching A1 + T3 aesthetic.
 * Displays ongoing or next class with bold venue pill & Day Order.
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
        boolean isHoliday = (todayCal == null) || CampusEvents.isHoliday(todayIso);
        boolean isExamPaused = CampusEvents.isExamDate(todayIso) && prefs.isExamPauseEnabled();
        boolean isMuted = prefs.isDateMuted(todayIso);

        if (db.getTotalClassCount() == 0) {
            rv.setTextViewText(R.id.tvWidgetStatus, "GET STARTED");
            rv.setTextViewText(R.id.tvWidgetDoPill, isHoliday ? "No class" : "DO " + todayCal.dayOrder);
            rv.setTextViewText(R.id.tvWidgetTitle, "Add timetable");
            rv.setViewVisibility(R.id.tvWidgetSection, View.GONE);
            rv.setViewVisibility(R.id.widgetVenuePill, View.GONE);
            rv.setTextViewText(R.id.tvWidgetTime, "Tap to upload screenshots");
            mgr.updateAppWidget(widgetId, rv);
            return;
        }

        if (isHoliday || isMuted || isExamPaused) {
            rv.setTextViewText(R.id.tvWidgetStatus, isExamPaused ? "EXAM WEEK" : (isMuted ? "MUTED" : "HOLIDAY"));
            rv.setTextViewText(R.id.tvWidgetDoPill, isExamPaused ? "Paused" : (isMuted ? "Muted" : "Off"));
            rv.setTextViewText(R.id.tvWidgetTitle, isExamPaused ? "All the best!" : "No classes today");
            rv.setViewVisibility(R.id.tvWidgetSection, View.GONE);
            rv.setViewVisibility(R.id.widgetVenuePill, View.GONE);
            rv.setTextViewText(R.id.tvWidgetTime,
                    nextDay != null ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (DO " + nextDay.dayOrder + ")"
                            : "Enjoy your break");
            mgr.updateAppWidget(widgetId, rv);
            return;
        }

        rv.setTextViewText(R.id.tvWidgetDoPill, "DO " + todayCal.dayOrder);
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
            String status = ongoing != null
                    ? "ONGOING · " + Math.max(1, ongoing.endMin - nowMin) + "m left"
                    : "UP NEXT · " + TimeUtil.formatCountdown(target.startMin - nowMin).toUpperCase();
            rv.setTextViewText(R.id.tvWidgetStatus, status);
            rv.setTextViewText(R.id.tvWidgetTitle, target.getDisplayTitle());

            String sec = (prefs.isFaculty() && target.faculty != null) ? target.faculty.trim() : "";
            if (!sec.isEmpty()) {
                rv.setTextViewText(R.id.tvWidgetSection, sec);
                rv.setViewVisibility(R.id.tvWidgetSection, View.VISIBLE);
            } else {
                rv.setViewVisibility(R.id.tvWidgetSection, View.GONE);
            }

            rv.setViewVisibility(R.id.widgetVenuePill, View.VISIBLE);
            rv.setTextViewText(R.id.tvWidgetVenue, target.isMissingRoom() ? "Set venue" : target.room);
            rv.setTextViewText(R.id.tvWidgetTime, TimeUtil.format12(target.startMin) + " – " + TimeUtil.format12(target.endMin));
        } else {
            rv.setTextViewText(R.id.tvWidgetStatus, "ALL DONE");
            rv.setTextViewText(R.id.tvWidgetTitle, classes.isEmpty() ? "Free day" : "Done for today");
            rv.setViewVisibility(R.id.tvWidgetSection, View.GONE);
            rv.setViewVisibility(R.id.widgetVenuePill, View.GONE);
            rv.setTextViewText(R.id.tvWidgetTime,
                    nextDay != null ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (DO " + nextDay.dayOrder + ")"
                            : "Enjoy the rest of your day");
        }

        mgr.updateAppWidget(widgetId, rv);
    }
}
