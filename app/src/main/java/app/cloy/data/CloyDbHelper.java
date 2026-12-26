package app.cloy.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class CloyDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "cloy.db";
    private static final int DB_VERSION = 1;

    private static final String T_CLASSES = "classes";
    private static final String T_CALENDAR = "calendar_days";

    private static CloyDbHelper instance;

    public static synchronized CloyDbHelper get(Context ctx) {
        if (instance == null) {
            instance = new CloyDbHelper(ctx.getApplicationContext());
        }
        return instance;
    }

    private CloyDbHelper(Context ctx) {
        super(ctx, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_CLASSES + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "day_order INTEGER NOT NULL, " +
                "start_min INTEGER NOT NULL, " +
                "end_min INTEGER NOT NULL, " +
                "course_code TEXT DEFAULT '', " +
                "title TEXT NOT NULL, " +
                "faculty TEXT DEFAULT '', " +
                "room TEXT DEFAULT '', " +
                "is_lab INTEGER DEFAULT 0, " +
                "color_hex TEXT DEFAULT '#3B6B9A')");

        db.execSQL("CREATE TABLE " + T_CALENDAR + " (" +
                "date_iso TEXT PRIMARY KEY, " +
                "day_no INTEGER NOT NULL, " +
                "day_order INTEGER NOT NULL, " +
                "note TEXT DEFAULT '')");

        seedDefaultCalendar(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Future migrations go here without wiping user timetables
    }

    /**
     * Pre-seeds the fixed semester Day Order calendar (76 working days).
     * The classes table starts completely EMPTY — users upload their own images.
     */
    private void seedDefaultCalendar(SQLiteDatabase db) {
        Object[][] rows = new Object[][]{
                {"2026-12-21", 1, 1}, {"2026-12-22", 2, 2}, {"2026-12-23", 3, 3}, {"2026-12-24", 4, 4},
                {"2026-12-28", 5, 5}, {"2026-12-29", 6, 1}, {"2026-12-30", 7, 2}, {"2026-12-31", 8, 3},
                {"2027-01-04", 9, 4}, {"2027-01-05", 10, 5}, {"2027-01-06", 11, 1}, {"2027-01-07", 12, 2},
                {"2027-01-08", 13, 3}, {"2027-01-18", 14, 4}, {"2027-01-19", 15, 5}, {"2027-01-20", 16, 1},
                {"2027-01-21", 17, 2}, {"2027-01-22", 18, 3}, {"2027-01-25", 19, 4}, {"2027-01-27", 20, 5},
                {"2027-01-28", 21, 1}, {"2027-01-29", 22, 2},
                {"2027-02-01", 23, 3}, {"2027-02-02", 24, 4}, {"2027-02-03", 25, 5}, {"2027-02-04", 26, 1},
                {"2027-02-05", 27, 2}, {"2027-02-08", 28, 3}, {"2027-02-09", 29, 4}, {"2027-02-10", 30, 5},
                {"2027-02-11", 31, 1}, {"2027-02-12", 32, 2}, {"2027-02-15", 33, 3}, {"2027-02-16", 34, 4},
                {"2027-02-17", 35, 5}, {"2027-02-18", 36, 1}, {"2027-02-22", 37, 2}, {"2027-02-23", 38, 3},
                {"2027-02-24", 39, 4}, {"2027-02-25", 40, 5}, {"2027-02-26", 41, 1},
                {"2027-03-01", 42, 2}, {"2027-03-02", 43, 3}, {"2027-03-03", 44, 4}, {"2027-03-04", 45, 5},
                {"2027-03-05", 46, 1}, {"2027-03-08", 47, 2}, {"2027-03-09", 48, 3}, {"2027-03-11", 49, 4},
                {"2027-03-12", 50, 5}, {"2027-03-15", 51, 1}, {"2027-03-16", 52, 2}, {"2027-03-17", 53, 3},
                {"2027-03-18", 54, 4}, {"2027-03-19", 55, 5}, {"2027-03-22", 56, 1}, {"2027-03-23", 57, 2},
                {"2027-03-24", 58, 3}, {"2027-03-25", 59, 4}, {"2027-03-29", 60, 5}, {"2027-03-30", 61, 1},
                {"2027-03-31", 62, 2},
                {"2027-04-01", 63, 3}, {"2027-04-02", 64, 4}, {"2027-04-05", 65, 5}, {"2027-04-06", 66, 1},
                {"2027-04-07", 67, 2}, {"2027-04-09", 68, 3}, {"2027-04-12", 69, 4}, {"2027-04-13", 70, 5},
                {"2027-04-15", 71, 1}, {"2027-04-16", 72, 2}, {"2027-04-20", 73, 3}, {"2027-04-21", 74, 4},
                {"2027-04-22", 75, 5}, {"2027-04-23", 76, 1}
        };

        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            for (Object[] r : rows) {
                cv.clear();
                cv.put("date_iso", (String) r[0]);
                cv.put("day_no", (Integer) r[1]);
                cv.put("day_order", (Integer) r[2]);
                cv.put("note", "");
                db.insertWithOnConflict(T_CALENDAR, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---- Classes CRUD ----

    public long insertClass(ClassEntry e) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = toContentValues(e);
        long id = db.insert(T_CLASSES, null, cv);
        e.id = id;
        return id;
    }

    public void updateClass(ClassEntry e) {
        SQLiteDatabase db = getWritableDatabase();
        db.update(T_CLASSES, toContentValues(e), "id=?", new String[]{String.valueOf(e.id)});
    }

    public void deleteClass(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(T_CLASSES, "id=?", new String[]{String.valueOf(id)});
    }

    public void replaceAllClasses(List<ClassEntry> entries) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_CLASSES, null, null);
            for (ClassEntry e : entries) {
                db.insert(T_CLASSES, null, toContentValues(e));
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void clearAllClasses() {
        getWritableDatabase().delete(T_CLASSES, null, null);
    }

    /** Full factory reset for Logout: wipes classes and restores default 76-day calendar. */
    public void resetAllData() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_CLASSES, null, null);
            db.delete(T_CALENDAR, null, null);
            seedDefaultCalendar(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** One-time safe v2.4 migration: converts exact 60-min :00-:00 rows to real 50-min periods. */
    public int migrateExactHourPeriodsTo50Min() {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE " + T_CLASSES +
                " SET end_min = start_min + 50" +
                " WHERE (end_min - start_min) = 60" +
                " AND (start_min % 60) = 0" +
                " AND (end_min % 60) = 0");
        try (Cursor c = db.rawQuery("SELECT changes()", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public int getTotalClassCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + T_CLASSES, null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public List<ClassEntry> getAllClasses() {
        List<ClassEntry> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(
                T_CLASSES, null, null, null, null, null, "day_order ASC, start_min ASC")) {
            while (c.moveToNext()) list.add(fromCursor(c));
        }
        return list;
    }

    public List<ClassEntry> getClassesForDayOrder(int dayOrder) {
        List<ClassEntry> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(
                T_CLASSES, null, "day_order=?", new String[]{String.valueOf(dayOrder)},
                null, null, "start_min ASC")) {
            while (c.moveToNext()) list.add(fromCursor(c));
        }
        return list;
    }

    /** Returns distinct courseKey -> sample ClassEntry for entries missing a room number. */
    public Map<String, ClassEntry> getMissingRoomCourses() {
        Map<String, ClassEntry> map = new LinkedHashMap<>();
        for (ClassEntry e : getAllClasses()) {
            if (e.isMissingRoom()) {
                String k = e.getCourseKey();
                if (!map.containsKey(k)) map.put(k, e);
            }
        }
        return map;
    }

    public void applyRoomToCourse(String courseKey, String newRoom) {
        String clean = ClassEntry.normalizeRoom(newRoom);
        if (clean.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (ClassEntry e : getAllClasses()) {
                if (e.getCourseKey().equals(courseKey)) {
                    ContentValues cv = new ContentValues();
                    cv.put("room", clean);
                    db.update(T_CLASSES, cv, "id=?", new String[]{String.valueOf(e.id)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Groups back-to-back identical classes (e.g. 15:00-15:50 & 16:00-16:50 lab) into 1 card. */
    public static List<ClassEntry> groupConsecutive(List<ClassEntry> raw) {
        List<ClassEntry> out = new ArrayList<>();
        for (ClassEntry e : raw) {
            if (!out.isEmpty()) {
                ClassEntry prev = out.get(out.size() - 1);
                boolean sameCourse = prev.dayOrder == e.dayOrder
                        && prev.getCourseKey().equals(e.getCourseKey())
                        && prev.faculty.equalsIgnoreCase(e.faculty)
                        && prev.room.equals(e.room)
                        && prev.isLab == e.isLab
                        && (e.startMin - prev.endMin) <= 15
                        && e.startMin >= prev.endMin;
                if (sameCourse) {
                    prev.endMin = Math.max(prev.endMin, e.endMin);
                    continue;
                }
            }
            out.add(e.copy());
        }
        return out;
    }

    /** Matches every raw row that was merged into a grouped consecutive card. */
    public static boolean isSameBlockMember(ClassEntry raw, int origDay, int origStart, int origEnd,
                                            String origCourseKey, String origFaculty) {
        String rFac = raw.faculty == null ? "" : raw.faculty;
        String oFac = origFaculty == null ? "" : origFaculty;
        return raw.dayOrder == origDay
                && raw.getCourseKey().equals(origCourseKey)
                && rFac.equalsIgnoreCase(oFac)
                && raw.startMin >= origStart
                && raw.startMin < origEnd;
    }

    /** Deletes all raw rows belonging to the original merged block except keepId (-1 to delete all). */
    public void deleteBlockMembersExcept(int origDay, int origStart, int origEnd,
                                         String origCourseKey, String origFaculty, long keepId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (ClassEntry r : getClassesForDayOrder(origDay)) {
                if (r.id != keepId && isSameBlockMember(r, origDay, origStart, origEnd, origCourseKey, origFaculty)) {
                    db.delete(T_CLASSES, "id=?", new String[]{String.valueOf(r.id)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** True when a date is explicitly overridden to a working Day Order by the user. */
    public static boolean isWorkingDayOverride(CalendarDay cal) {
        return cal != null && "override".equals(cal.note);
    }

    private ContentValues toContentValues(ClassEntry e) {
        ContentValues cv = new ContentValues();
        cv.put("day_order", e.dayOrder);
        cv.put("start_min", e.startMin);
        cv.put("end_min", e.endMin);
        cv.put("course_code", e.courseCode == null ? "" : e.courseCode.trim());
        cv.put("title", e.title == null ? "" : e.title.trim());
        cv.put("faculty", e.faculty == null ? "" : e.faculty.trim());
        cv.put("room", ClassEntry.normalizeRoom(e.room));
        cv.put("is_lab", e.isLab ? 1 : 0);
        cv.put("color_hex", e.colorHex == null ? "#3B6B9A" : e.colorHex);
        return cv;
    }

    private ClassEntry fromCursor(Cursor c) {
        ClassEntry e = new ClassEntry();
        e.id = c.getLong(c.getColumnIndexOrThrow("id"));
        e.dayOrder = c.getInt(c.getColumnIndexOrThrow("day_order"));
        e.startMin = c.getInt(c.getColumnIndexOrThrow("start_min"));
        e.endMin = c.getInt(c.getColumnIndexOrThrow("end_min"));
        e.courseCode = c.getString(c.getColumnIndexOrThrow("course_code"));
        e.title = c.getString(c.getColumnIndexOrThrow("title"));
        e.faculty = c.getString(c.getColumnIndexOrThrow("faculty"));
        e.room = ClassEntry.normalizeRoom(c.getString(c.getColumnIndexOrThrow("room")));
        e.isLab = c.getInt(c.getColumnIndexOrThrow("is_lab")) == 1;
        e.colorHex = c.getString(c.getColumnIndexOrThrow("color_hex"));
        return e;
    }

    // ---- Calendar CRUD ----

    public CalendarDay getCalendarDay(String dateIso) {
        try (Cursor c = getReadableDatabase().query(
                T_CALENDAR, null, "date_iso=?", new String[]{dateIso}, null, null, null)) {
            if (c.moveToFirst()) {
                return new CalendarDay(
                        c.getString(c.getColumnIndexOrThrow("date_iso")),
                        c.getInt(c.getColumnIndexOrThrow("day_no")),
                        c.getInt(c.getColumnIndexOrThrow("day_order")),
                        c.getString(c.getColumnIndexOrThrow("note")));
            }
        }
        return null;
    }

    public Map<String, CalendarDay> getCalendarForMonth(int year, int month1Based) {
        String prefix = String.format(java.util.Locale.US, "%04d-%02d-%%", year, month1Based);
        Map<String, CalendarDay> map = new LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().query(
                T_CALENDAR, null, "date_iso LIKE ?", new String[]{prefix}, null, null, "date_iso ASC")) {
            while (c.moveToNext()) {
                CalendarDay d = new CalendarDay(
                        c.getString(c.getColumnIndexOrThrow("date_iso")),
                        c.getInt(c.getColumnIndexOrThrow("day_no")),
                        c.getInt(c.getColumnIndexOrThrow("day_order")),
                        c.getString(c.getColumnIndexOrThrow("note")));
                map.put(d.dateIso, d);
            }
        }
        return map;
    }

    public CalendarDay getNextWorkingDayAfter(String dateIso) {
        try (Cursor c = getReadableDatabase().query(
                T_CALENDAR, null, "date_iso > ?", new String[]{dateIso}, null, null, "date_iso ASC", "1")) {
            if (c.moveToFirst()) {
                return new CalendarDay(
                        c.getString(c.getColumnIndexOrThrow("date_iso")),
                        c.getInt(c.getColumnIndexOrThrow("day_no")),
                        c.getInt(c.getColumnIndexOrThrow("day_order")),
                        c.getString(c.getColumnIndexOrThrow("note")));
            }
        }
        return null;
    }

    public List<CalendarDay> getUpcomingWorkingDays(String fromDateIso, int limit) {
        List<CalendarDay> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(
                T_CALENDAR, null, "date_iso >= ?", new String[]{fromDateIso},
                null, null, "date_iso ASC", String.valueOf(limit))) {
            while (c.moveToNext()) {
                out.add(new CalendarDay(
                        c.getString(c.getColumnIndexOrThrow("date_iso")),
                        c.getInt(c.getColumnIndexOrThrow("day_no")),
                        c.getInt(c.getColumnIndexOrThrow("day_order")),
                        c.getString(c.getColumnIndexOrThrow("note"))));
            }
        }
        return out;
    }

    public void setCalendarDayOrder(String dateIso, int dayOrder, String note) {
        SQLiteDatabase db = getWritableDatabase();
        CalendarDay existing = getCalendarDay(dateIso);
        ContentValues cv = new ContentValues();
        cv.put("date_iso", dateIso);
        cv.put("day_no", existing != null ? existing.dayNo : 0);
        cv.put("day_order", dayOrder);
        cv.put("note", note == null ? "" : note);
        db.insertWithOnConflict(T_CALENDAR, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void markHoliday(String dateIso) {
        getWritableDatabase().delete(T_CALENDAR, "date_iso=?", new String[]{dateIso});
    }

    public void resetDefaultCalendar() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(T_CALENDAR, null, null);
        seedDefaultCalendar(db);
    }
}
