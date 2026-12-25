package app.cloy.util;

import java.util.Calendar;

public final class GreetingUtil {
    private GreetingUtil() {}

    public static String getTimeLabel() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) return "Good morning";
        if (hour >= 12 && hour < 17) return "Good afternoon";
        if (hour >= 17 && hour < 21) return "Good evening";
        return "Hello";
    }

    public static String formatGreeting(String name, String style) {
        String cleanName = name == null ? "" : name.trim();
        String base = getTimeLabel();
        if ("hey".equals(style)) {
            return cleanName.isEmpty() ? "Hey, " + base.toLowerCase() : "Hey " + cleanName;
        }
        if ("hi".equals(style)) {
            return cleanName.isEmpty() ? "Hi, " + base.toLowerCase() : "Hi " + cleanName;
        }
        if ("plain".equals(style)) {
            return cleanName.isEmpty() ? "CLOY" : cleanName;
        }
        // default: time-based
        return cleanName.isEmpty() ? base : base + ", " + cleanName;
    }
}
