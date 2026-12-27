package app.cloy.alarm;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import app.cloy.R;
import app.cloy.ui.CloyTheme;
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
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    /**
     * Approved D1 Swiss Split notification:
     *  - Status bar small icon: monochrome T3 stacked-card silhouette (ic_notif_cloy)
     *  - Left column: bare ROOM eyebrow + bold tabular room number (zero map pin, zero pill)
     *  - 1dp vertical hairline
     *  - Right column: bold Course Code + micro T3 mark / AM-PM time (+ section for Faculty)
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

        String safeCode = (courseCode == null || courseCode.trim().isEmpty()) ? "" : courseCode.trim();
        String shortName = safeCode.isEmpty() ? "" : app.cloy.data.SubjectNamesPrefs.get(ctx, safeCode);
        String safeSection = section == null ? "" : section.trim();
        String safeVenue = (venue == null || venue.trim().isEmpty()) ? "—" : venue.trim();
        String safeTime = timeRange == null ? "" : timeRange.trim();

        // Approved D1 Swiss Split (Design A):
        // - If short name saved: headline = Short Name, detail = CODE · Section · Time
        // - If skipped (code only): headline = CODE, detail = Time · Section
        // - If code missing: headline = "Class", detail = Time
        String headline;
        StringBuilder detail = new StringBuilder();
        if (!shortName.isEmpty()) {
            headline = shortName;
            if (!safeCode.isEmpty()) detail.append(safeCode);
            if (!safeSection.isEmpty()) {
                if (detail.length() > 0) detail.append(" · ");
                detail.append(safeSection);
            }
            if (!safeTime.isEmpty()) {
                if (detail.length() > 0) detail.append(" · ");
                detail.append(safeTime);
            }
        } else {
            headline = safeCode.isEmpty() ? "Class" : safeCode;
            if (!safeTime.isEmpty()) detail.append(safeTime);
            if (!safeSection.isEmpty()) {
                if (detail.length() > 0) detail.append(" · ");
                detail.append(safeSection);
            }
        }
        String detailLine = detail.toString();

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.notif_class_a1);
        rv.setTextViewText(R.id.tvNotifVenue, safeVenue);
        rv.setTextViewText(R.id.tvNotifCode, headline);
        rv.setTextViewText(R.id.tvNotifTime, detailLine);
        rv.setTextColor(R.id.tvNotifStamp, CloyTheme.accentColor(ctx));

        String fallbackTitle = (!shortName.isEmpty() || safeSection.isEmpty())
                ? headline
                : headline + " · " + safeSection;
        String fallbackText = (safeVenue.equals("—") ? "Venue not set" : "Room " + safeVenue)
                + (detailLine.isEmpty() ? "" : " · " + detailLine);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_cloy)
                .setColor(CloyTheme.accentColor(ctx))
                .setContentTitle(fallbackTitle)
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

        try {
            NotificationManagerCompat.from(ctx).notify(notifId, b.build());
        } catch (Exception e) {
            showClassNotification(ctx, notifId, fallbackTitle, fallbackText, 0);
        }
    }

    /** Clean standard notification for non-class reminders (e.g., student tuition fee deadline). */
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
