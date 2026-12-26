package app.cloy.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import app.cloy.widget.CloyWidgetProvider;

public class ClassReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int notifId = intent.getIntExtra("notif_id", 1000);
        boolean isClass = intent.getBooleanExtra("is_class", false);

        if (isClass) {
            String code = intent.getStringExtra("course_code");
            String section = intent.getStringExtra("section");
            String venue = intent.getStringExtra("venue");
            String timeRange = intent.getStringExtra("time_range");
            NotificationHelper.showClassCardNotification(context, notifId, code, section, venue, timeRange);
        } else {
            String title = intent.getStringExtra("title");
            String subtitle = intent.getStringExtra("subtitle");
            int leadMin = intent.getIntExtra("lead_min", -1);
            if (title != null && subtitle != null) {
                NotificationHelper.showClassNotification(context, notifId, title, subtitle, leadMin);
            }
        }
        // Keep the rolling window full & refresh home widget
        AlarmScheduler.rescheduleAll(context);
        CloyWidgetProvider.updateAll(context);
    }
}
