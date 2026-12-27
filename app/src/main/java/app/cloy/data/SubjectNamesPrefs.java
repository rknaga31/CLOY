package app.cloy.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Isolated optional short display names mapped per unique course code (e.g. CSE204 -> "DSA").
 * Hard-capped at MAX_LEN (25) characters so cards, notifications, and widgets stay crisp and
 * readable on one line. Zero changes to OCR models or CloyDbHelper SQLite schema.
 */
public final class SubjectNamesPrefs {
    private static final String PREF = "cloy_subject_names";
    public static final int MAX_LEN = 25;

    private SubjectNamesPrefs() {}

    /**
     * Normalizes to a single unique base course code so "CSE204", "CSE204 - LAB",
     * "CSE204- LAB", and "CSE204 (SKILL)" all share ONE short name everywhere.
     */
    public static String normalizeKey(String courseCode) {
        if (courseCode == null) return "";
        String s = courseCode.trim().toUpperCase(Locale.US);
        if (s.isEmpty()) return "";
        s = s.replaceAll("\\s*\\((?:LAB|SKILL|THEORY|TUTORIAL|PRACTICAL|PROJECT)[^)]*\\)\\s*$", "");
        s = s.replaceAll("\\s*[-–—]?\\s*(?:LAB|LABORATORY|SKILL|THEORY|TUTORIAL|PRACTICAL)\\s*$", "");
        s = s.replaceAll("\\s*-\\s*$", "").replaceAll("\\s+", " ").trim();
        if (s.matches("^[A-Z]{2,6}\\s+\\d{2,5}[A-Z0-9]*$")) {
            s = s.replace(" ", "");
        }
        return s;
    }

    public static String get(Context ctx, String courseCode) {
        if (ctx == null || courseCode == null) return "";
        String key = normalizeKey(courseCode);
        if (key.isEmpty()) return "";
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String val = sp.getString(key, "");
        if (val != null && !val.trim().isEmpty()) return val.trim();
        // Smooth fallback for any older raw keys saved before base-code merging (e.g. "CSE204- LAB")
        String rawKey = courseCode.trim().replaceAll("\\s+", " ").toUpperCase(Locale.US);
        String legacy = sp.getString(rawKey, "");
        return legacy == null ? "" : legacy.trim();
    }

    public static void set(Context ctx, String courseCode, String shortName) {
        if (ctx == null) return;
        String key = normalizeKey(courseCode);
        if (key.isEmpty()) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String cleaned = sanitize(shortName);
        if (cleaned.isEmpty()) {
            sp.edit().remove(key).apply();
        } else {
            sp.edit().putString(key, cleaned).apply();
        }
    }

    public static String sanitize(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        if (trimmed.length() > MAX_LEN) {
            return trimmed.substring(0, MAX_LEN).trim();
        }
        return trimmed;
    }

    public static void clearAll(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** Returns sorted list of unique non-empty course codes from saved timetable entries. */
    public static List<String> getUniqueCodes(List<ClassEntry> entries) {
        Set<String> set = new LinkedHashSet<>();
        if (entries != null) {
            for (ClassEntry e : entries) {
                if (e == null) continue;
                String k = normalizeKey(e.getCourseKey());
                if (!k.isEmpty()) set.add(k);
            }
        }
        List<String> out = new ArrayList<>(set);
        Collections.sort(out);
        return out;
    }

    /** Clean 1-line subtitle combining optional short name (+ "Lab" tag if Lab slot) + Faculty section. */
    public static String formatCardSubtitle(Context ctx, ClassEntry e, boolean isFaculty) {
        String shortName = e == null ? "" : get(ctx, e.getCourseKey());
        boolean isLabSlot = e != null && (e.isLab
                || (e.courseCode != null && e.courseCode.toUpperCase(Locale.US).contains("LAB")));
        String displayName = shortName;
        if (!shortName.isEmpty() && isLabSlot && !shortName.toLowerCase(Locale.US).contains("lab")) {
            displayName = shortName + " · Lab";
        }
        String section = (isFaculty && e != null && e.faculty != null) ? e.faculty.trim() : "";
        if (!displayName.isEmpty() && !section.isEmpty()) {
            return displayName + " · " + section;
        }
        if (!displayName.isEmpty()) return displayName;
        return section;
    }
}
