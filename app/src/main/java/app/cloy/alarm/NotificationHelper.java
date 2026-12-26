package app.cloy.alarm;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import app.cloy.R;
import app.cloy.ui.MainActivity;

public final class NotificationHelper {
    public static final String CHANNEL_ID = "cloy_class_reminders";

    private NotificationHelper() {}

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    ctx.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            ch.setDescription(ctx.getString(R.string.notification_channel_desc));
            ch.enableVibration(true);
            ch.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    public static boolean canPostNotifications(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled();
    }

    /**
     * Approved A1 class notification:
     *  - Status bar small icon: monochrome T3 stacked-card silhouette (ic_notif_cloy)
     *  - Card: full-color T3 icon on left, NO "CLOY" text, NO "in 15 min" text
     *  - Bold Course Code + optional Section chip (Faculty) / Bold Venue pill + tiny AM/PM time
     */
    public static void showClassCardNotification(Context ctx, int notifId,
                                                 String courseCode, String section,
                                                 String venue, String timeRange) {
        ensureChannel(ctx);
        if (!canPostNotifications(ctx)) return;

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, notifId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String safeCode = (courseCode == null || courseCode.trim().isEmpty()) ? "Class" : courseCode.trim();
        String safeSection = section == null ? "" : section.trim();
        String safeVenue = (venue == null || venue.trim().isEmpty()) ? "Venue not set" : venue.trim();
        String safeTime = timeRange == null ? "" : timeRange.trim();

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.notif_class_a1);
        rv.setTextViewText(R.id.tvNotifCode, safeCode);
        if (!safeSection.isEmpty()) {
            rv.setTextViewText(R.id.tvNotifSection, safeSection);
            rv.setViewVisibility(R.id.tvNotifSection, View.VISIBLE);
        } else {
            rv.setViewVisibility(R.id.tvNotifSection, View.GONE);
        }
        rv.setTextViewText(R.id.tvNotifVenue, safeVenue);
        rv.setTextViewText(R.id.tvNotifTime, safeTime);

        String fallbackText = safeVenue + (safeTime.isEmpty() ? "" : " · " + safeTime);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_cloy)
                .setColor(ContextCompat.getColor(ctx, R.color.cloy_accent))
                .setContentTitle(safeSection.isEmpty() ? safeCode : safeCode + " · " + safeSection)
                .setContentText(fallbackText)
                .setCustomContentView(rv)
                .setCustomBigContentView(rv)
                .setCustomHeadsUpContentView(rv)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pi);

        NotificationManagerCompat.from(ctx).notify(notifId, b.build());
    }

    /** Clean standard notification for non-class reminders (e.g., tuition fee deadline). */
    public static void showClassNotification(Context ctx, int notifId, String title, String subtitle, int leadMin) {
        ensureChannel(ctx);
        if (!canPostNotifications(ctx)) return;

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, notifId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String subHeader = leadMin < 0 ? "Reminder" : (leadMin == 0 ? "Starting now" : "Class alert");
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_cloy)
                .setColor(ContextCompat.getColor(ctx, R.color.cloy_accent))
                .setSubText(subHeader)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(subtitle))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pi);

        NotificationManagerCompat.from(ctx).notify(notifId, b.build());
    }
}
