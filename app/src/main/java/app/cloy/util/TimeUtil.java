package app.cloy.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class TimeUtil {
    private TimeUtil() {}

    public static String todayIso() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String isoFromCalendar(Calendar cal) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    public static String displayHeaderDate() {
        return new SimpleDateFormat("EEE, d MMM", Locale.US).format(new Date());
    }

    public static String formatFriendlyDate(String dateIso) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso);
            if (d != null) return new SimpleDateFormat("EEE, d MMM", Locale.US).format(d);
        } catch (Exception ignored) {}
        return dateIso;
    }

    public static String format24(int minutesFromMidnight) {
        int h = (minutesFromMidnight / 60) % 24;
        int m = minutesFromMidnight % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }

    public static String format12(int minutesFromMidnight) {
        int h24 = (minutesFromMidnight / 60) % 24;
        int m = minutesFromMidnight % 60;
        String suffix = h24 >= 12 ? "PM" : "AM";
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix);
    }

    public static String formatDurationBadge(int startMin, int endMin) {
        int diff = endMin - startMin;
        if (diff >= 90) {
            int hrs = Math.round(diff / 60f);
            return hrs + " hr";
        }
        return "";
    }

    public static String formatCountdown(int diffMin) {
        if (diffMin <= 0) return "Starting now";
        if (diffMin < 60) return "in " + diffMin + " min";
        int h = diffMin / 60;
        int m = diffMin % 60;
        return m == 0 ? "in " + h + " hr" : "in " + h + " hr " + m + " min";
    }

    public static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    public static int parseTimeToMinutes(String raw) {
        if (raw == null) return 540;
        String s = raw.trim().toUpperCase(Locale.US);
        try {
            boolean isPm = s.contains("PM");
            boolean isAm = s.contains("AM");
            s = s.replace("AM", "").replace("PM", "").trim();
            String[] parts = s.split("[:.]");
            int h = Integer.parseInt(parts[0].trim());
            int m = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
            if (isPm && h < 12) h += 12;
            if (isAm && h == 12) h = 0;
            return h * 60 + m;
        } catch (Exception e) {
            return 540;
        }
    }
}
