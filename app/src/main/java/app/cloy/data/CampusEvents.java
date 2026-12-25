package app.cloy.data;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Offline Even Sem 2026-27 campus events, holidays, exams, deadlines & milestones.
 * All greetings use plain universal English for students from all states.
 */
public final class CampusEvents {
    public enum Type {
        HOLIDAY("Holiday"),
        EXAM("Exam"),
        EVENT("Event"),
        DEADLINE("Deadline"),
        MILESTONE("Milestone");

        public final String label;
        Type(String label) { this.label = label; }
    }

    public static final class CampusEvent {
        public final String startIso;
        public final String endIso;
        public final String title;
        public final Type type;
        public final String greeting; // null if regular time-based greeting should be kept

        public CampusEvent(String startIso, String endIso, String title, Type type, String greeting) {
            this.startIso = startIso;
            this.endIso = endIso;
            this.title = title;
            this.type = type;
            this.greeting = greeting;
        }

        public boolean covers(String iso) {
            return iso.compareTo(startIso) >= 0 && iso.compareTo(endIso) <= 0;
        }

        public boolean isInMonth(String yearMonthPrefix) {
            return startIso.startsWith(yearMonthPrefix) || endIso.startsWith(yearMonthPrefix);
        }

        public boolean isSingleDay() {
            return startIso.equals(endIso);
        }
    }

    public static final class SoonEvent {
        public final CampusEvent event;
        public final int daysAway;
        public SoonEvent(CampusEvent event, int daysAway) {
            this.event = event;
            this.daysAway = daysAway;
        }
    }

    private static final List<CampusEvent> ALL_EVENTS = Arrays.asList(
            new CampusEvent("2027-01-01", "2027-01-01", "New Year", Type.HOLIDAY, "Happy New Year"),
            new CampusEvent("2027-01-09", "2027-01-17", "Pongal Holidays", Type.HOLIDAY, "Happy Pongal"),
            new CampusEvent("2027-01-22", "2027-01-22", "Last date for paying tuition fees", Type.DEADLINE, null),
            new CampusEvent("2027-01-26", "2027-01-26", "Republic Day", Type.HOLIDAY, "Happy Republic Day"),
            new CampusEvent("2027-02-08", "2027-02-14", "Sessional Examination I", Type.EXAM, null),
            new CampusEvent("2027-02-19", "2027-02-20", "Sparkz 2k27", Type.EVENT, "Sparkz 2k27"),
            new CampusEvent("2027-03-10", "2027-03-10", "Ramzan", Type.HOLIDAY, "Happy Ramzan"),
            new CampusEvent("2027-03-15", "2027-03-15", "University Day", Type.EVENT, "Happy University Day"),
            new CampusEvent("2027-03-26", "2027-03-26", "Good Friday", Type.HOLIDAY, "Good Friday"),
            new CampusEvent("2027-04-05", "2027-04-07", "Sessional Examination II / Mid-Sem", Type.EXAM, null),
            new CampusEvent("2027-04-08", "2027-04-08", "Telugu New Year", Type.HOLIDAY, "Happy Telugu New Year"),
            new CampusEvent("2027-04-09", "2027-04-11", "Sessional Examination II / Mid-Sem", Type.EXAM, null),
            new CampusEvent("2027-04-14", "2027-04-14", "Tamil New Year / Ambedkar Jayanti", Type.HOLIDAY, "Happy Tamil New Year"),
            new CampusEvent("2027-04-17", "2027-04-17", "Sports Day", Type.EVENT, "Happy Sports Day"),
            new CampusEvent("2027-04-19", "2027-04-19", "Mahaveer Jayanthi", Type.HOLIDAY, "Mahaveer Jayanthi"),
            new CampusEvent("2027-04-23", "2027-04-23", "Last Working Day", Type.MILESTONE, "Last Working Day")
    );

    private CampusEvents() {}

    public static List<CampusEvent> all() {
        return ALL_EVENTS;
    }

    public static List<CampusEvent> forDate(String iso) {
        List<CampusEvent> out = new ArrayList<>();
        if (iso == null) return out;
        for (CampusEvent e : ALL_EVENTS) {
            if (e.covers(iso)) out.add(e);
        }
        return out;
    }

    public static List<CampusEvent> forMonth(int year, int month1) {
        String prefix = String.format(Locale.US, "%04d-%02d", year, month1);
        List<CampusEvent> out = new ArrayList<>();
        for (CampusEvent e : ALL_EVENTS) {
            if (e.isInMonth(prefix)) out.add(e);
        }
        return out;
    }

    public static boolean isHoliday(String iso) {
        for (CampusEvent e : forDate(iso)) {
            if (e.type == Type.HOLIDAY) return true;
        }
        return false;
    }

    public static boolean isExamDate(String iso) {
        for (CampusEvent e : forDate(iso)) {
            if (e.type == Type.EXAM) return true;
        }
        return false;
    }

    public static String greetingForDate(String iso) {
        for (CampusEvent e : forDate(iso)) {
            if (e.greeting != null && !e.greeting.isEmpty()) {
                return e.greeting;
            }
        }
        return null;
    }

    public static SoonEvent nextWithinDays(String todayIso, int maxDays) {
        List<CampusEvent> today = forDate(todayIso);
        if (!today.isEmpty()) {
            return new SoonEvent(today.get(0), 0);
        }
        SoonEvent best = null;
        for (CampusEvent e : ALL_EVENTS) {
            int diff = daysBetween(todayIso, e.startIso);
            if (diff > 0 && diff <= maxDays) {
                if (best == null || diff < best.daysAway) {
                    best = new SoonEvent(e, diff);
                }
            }
        }
        return best;
    }

    public static int daysBetween(String isoA, String isoB) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date a = fmt.parse(isoA);
            Date b = fmt.parse(isoB);
            if (a == null || b == null) return 9999;
            Calendar ca = Calendar.getInstance();
            ca.setTime(a);
            ca.set(Calendar.HOUR_OF_DAY, 0);
            ca.set(Calendar.MINUTE, 0);
            ca.set(Calendar.SECOND, 0);
            ca.set(Calendar.MILLISECOND, 0);
            Calendar cb = Calendar.getInstance();
            cb.setTime(b);
            cb.set(Calendar.HOUR_OF_DAY, 0);
            cb.set(Calendar.MINUTE, 0);
            cb.set(Calendar.SECOND, 0);
            cb.set(Calendar.MILLISECOND, 0);
            long diffMs = cb.getTimeInMillis() - ca.getTimeInMillis();
            return Math.round(diffMs / 86400000f);
        } catch (Exception e) {
            return 9999;
        }
    }

    public static String formatRange(CampusEvent e) {
        String s = shortDayMonth(e.startIso);
        if (e.isSingleDay()) return s;
        return s + " – " + shortDayMonth(e.endIso);
    }

    public static String shortDayMonth(String iso) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
            if (d != null) return new SimpleDateFormat("d MMM", Locale.US).format(d);
        } catch (Exception ignored) {}
        return iso;
    }
}
