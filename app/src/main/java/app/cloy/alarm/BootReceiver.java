package app.cloy.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import app.cloy.widget.CloyWidgetProvider;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        AlarmScheduler.rescheduleAll(context);
        CloyWidgetProvider.updateAll(context);
    }
}
