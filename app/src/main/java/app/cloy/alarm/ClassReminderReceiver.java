package app.cloy.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ClassReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int notifId = intent.getIntExtra("notif_id", 1000);
        String title = intent.getStringExtra("title");
        String subtitle = intent.getStringExtra("subtitle");
        int leadMin = intent.getIntExtra("lead_min", 10);

        if (title != null && subtitle != null) {
            NotificationHelper.showClassNotification(context, notifId, title, subtitle, leadMin);
        }
        // Keep the rolling window full
        AlarmScheduler.rescheduleAll(context);
    }
}
