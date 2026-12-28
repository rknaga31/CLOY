package app.cloy.attendance.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Completely isolated SQLite database (cloy_attendance.db) for Faculty Attendance.
 * Never touches CLOY's existing cloy.db or timetable/calendar tables.
 *
 * Key guarantees:
 * - reg_no is strictly TEXT NOT NULL (never integer/numeric).
 * - Past daily attendance lists auto-clean after 30 days.
 * - Semester class rosters stay safe until replaced or full logout.
 * - Frozen reg_no + name snapshots are stored inside att_absents so replacing
 *   a class PDF later NEVER shifts or alters any past saved attendance.
 */
public class AttendanceDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "cloy_attendance.db";
    private static final int DB_VERSION = 1;
    public static final long RETENTION_MS = 30L * 24L * 60L * 60L * 1000L;

    private static final String T_ROSTERS = "att_rosters";
    private static final String T_STUDENTS = "att_students";
    private static final String T_SESSIONS = "att_sessions";
    private static final String T_ABSENTS = "att_absents";
    private static final String T_DRAFTS = "att_drafts";

    private static AttendanceDbHelper instance;

    public static synchronized AttendanceDbHelper get(Context ctx) {
        if (instance == null) {
            instance = new AttendanceDbHelper(ctx.getApplicationContext());
        }
        return instance;
    }

    private AttendanceDbHelper(Context ctx) {
        super(ctx, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_ROSTERS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "course_code TEXT NOT NULL, " +
                "course_name TEXT DEFAULT '', " +
                "staff_name TEXT DEFAULT '', " +
                "batch TEXT NOT NULL DEFAULT 'All batches', " +
                "student_count INTEGER DEFAULT 0, " +
                "source_mode TEXT DEFAULT 'text', " +
                "updated_at_ms INTEGER NOT NULL, " +
                "UNIQUE(course_code, batch))");

        db.execSQL("CREATE TABLE " + T_STUDENTS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "roster_id INTEGER NOT NULL, " +
                "s_no INTEGER NOT NULL, " +
                "reg_no TEXT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "active INTEGER NOT NULL DEFAULT 1, " +
                "UNIQUE(roster_id, reg_no))");

        db.execSQL("CREATE TABLE " + T_SESSIONS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "roster_id INTEGER NOT NULL, " +
                "course_code TEXT NOT NULL, " +
                "course_name TEXT DEFAULT '', " +
                "batch TEXT DEFAULT 'All batches', " +
                "faculty_name TEXT DEFAULT '', " +
                "date_iso TEXT NOT NULL, " +
                "date_label TEXT DEFAULT '', " +
                "day_order INTEGER DEFAULT 0, " +
                "period_label TEXT DEFAULT '', " +
                "room TEXT DEFAULT '', " +
                "topic TEXT DEFAULT '', " +
                "total_count INTEGER NOT NULL, " +
                "present_count INTEGER NOT NULL, " +
                "absent_count INTEGER NOT NULL, " +
                "portal_entered INTEGER DEFAULT 0, " +
                "updated INTEGER DEFAULT 0, " +
                "checksum TEXT DEFAULT '', " +
                "created_at_ms INTEGER NOT NULL, " +
                "updated_at_ms INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE " + T_ABSENTS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "session_id INTEGER NOT NULL, " +
                "student_id INTEGER NOT NULL, " +
                "s_no INTEGER NOT NULL, " +
                "reg_no TEXT NOT NULL, " +
                "name TEXT NOT NULL)");

        db.execSQL("CREATE TABLE " + T_DRAFTS + " (" +
                "roster_id INTEGER PRIMARY KEY, " +
                "topic TEXT DEFAULT '', " +
                "absent_regs TEXT DEFAULT '', " +
                "updated_at_ms INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Future migrations only — never wipe saved rosters or attendance
    }

    // ---- Rosters & Students ----

    public synchronized long saveOrReplaceRoster(AttendanceModels.Roster roster,
                                                 List<AttendanceModels.Student> students) {
        SQLiteDatabase db = getWritableDatabase();
        String code = roster.courseCode == null ? "" : roster.courseCode.trim().toUpperCase();
        String batch = (roster.batch == null || roster.batch.trim().isEmpty())
                ? "All batches" : roster.batch.trim();
        long now = System.currentTimeMillis();

        db.beginTransaction();
        try {
            long rosterId = findRosterId(db, code, batch);
            ContentValues rcv = new ContentValues();
            rcv.put("course_code", code);
            rcv.put("course_name", roster.courseName == null ? "" : roster.courseName.trim());
            rcv.put("staff_name", roster.staffName == null ? "" : roster.staffName.trim());
            rcv.put("batch", batch);
            rcv.put("student_count", students.size());
            rcv.put("source_mode", roster.sourceMode == null ? "text" : roster.sourceMode);
            rcv.put("updated_at_ms", now);

            if (rosterId <= 0) {
                rosterId = db.insertOrThrow(T_ROSTERS, null, rcv);
            } else {
                db.update(T_ROSTERS, rcv, "id=?", new String[]{String.valueOf(rosterId)});
            }

            // Preserve existing student IDs so past reports never shift:
            // mark all inactive first, then reactivate/update matched reg_no rows.
            Map<String, Long> existingByReg = new LinkedHashMap<>();
            try (Cursor c = db.query(T_STUDENTS, new String[]{"id", "reg_no"},
                    "roster_id=?", new String[]{String.valueOf(rosterId)}, null, null, null)) {
                while (c.moveToNext()) {
                    existingByReg.put(c.getString(1), c.getLong(0));
                }
            }

            ContentValues inactiveCv = new ContentValues();
            inactiveCv.put("active", 0);
            db.update(T_STUDENTS, inactiveCv, "roster_id=?", new String[]{String.valueOf(rosterId)});

            for (AttendanceModels.Student s : students) {
                String reg = s.regNo == null ? "" : s.regNo.trim();
                String name = cleanStudentName(s.name);
                if (reg.isEmpty() || name.isEmpty()) continue;

                ContentValues scv = new ContentValues();
                scv.put("roster_id", rosterId);
                scv.put("s_no", s.sNo);
                scv.put("reg_no", reg);
                scv.put("name", name);
                scv.put("active", 1);

                Long existingId = existingByReg.get(reg);
                if (existingId != null) {
                    db.update(T_STUDENTS, scv, "id=?", new String[]{String.valueOf(existingId)});
                    s.id = existingId;
                } else {
                    s.id = db.insertWithOnConflict(T_STUDENTS, null, scv, SQLiteDatabase.CONFLICT_REPLACE);
                }
                s.rosterId = rosterId;
            }

            db.delete(T_DRAFTS, "roster_id=?", new String[]{String.valueOf(rosterId)});
            db.setTransactionSuccessful();
            roster.id = rosterId;
            return rosterId;
        } finally {
            db.endTransaction();
        }
    }

    /** Removes stray table-header "Name " prefixes so student names always display cleanly. */
    public static String cleanStudentName(String raw) {
        if (raw == null) return "";
        String clean = raw.trim().replaceAll("\\s+", " ");
        clean = clean.replaceFirst("(?i)^(name\\s+of\\s+the\\s+student|name\\s+of\\s+student|student\\s+name|name)\\s*:?\\s+", "");
        return clean.trim();
    }

    private long findRosterId(SQLiteDatabase db, String code, String batch) {
        try (Cursor c = db.query(T_ROSTERS, new String[]{"id"},
                "course_code=? AND LOWER(batch)=LOWER(?)", new String[]{code, batch}, null, null, null)) {
            if (c.moveToFirst()) return c.getLong(0);
        }
        return -1L;
    }

    public List<AttendanceModels.Roster> getAllRosters() {
        List<AttendanceModels.Roster> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_ROSTERS, null, null, null, null, null,
                "course_code ASC, batch ASC")) {
            while (c.moveToNext()) list.add(rosterFromCursor(c));
        }
        return list;
    }

    public AttendanceModels.Roster getRosterById(long rosterId) {
        try (Cursor c = getReadableDatabase().query(T_ROSTERS, null, "id=?",
                new String[]{String.valueOf(rosterId)}, null, null, null)) {
            if (c.moveToFirst()) return rosterFromCursor(c);
        }
        return null;
    }

    public AttendanceModels.Roster findFirstRosterForCourse(String courseCode) {
        if (courseCode == null) return null;
        try (Cursor c = getReadableDatabase().query(T_ROSTERS, null, "UPPER(course_code)=UPPER(?)",
                new String[]{courseCode.trim()}, null, null, "id ASC", "1")) {
            if (c.moveToFirst()) return rosterFromCursor(c);
        }
        return null;
    }

    public List<AttendanceModels.Student> getActiveStudents(long rosterId) {
        List<AttendanceModels.Student> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_STUDENTS, null,
                "roster_id=? AND active=1", new String[]{String.valueOf(rosterId)},
                null, null, "s_no ASC, reg_no ASC")) {
            while (c.moveToNext()) {
                AttendanceModels.Student s = new AttendanceModels.Student();
                s.id = c.getLong(c.getColumnIndexOrThrow("id"));
                s.rosterId = c.getLong(c.getColumnIndexOrThrow("roster_id"));
                s.sNo = c.getInt(c.getColumnIndexOrThrow("s_no"));
                s.regNo = c.getString(c.getColumnIndexOrThrow("reg_no"));
                s.name = cleanStudentName(c.getString(c.getColumnIndexOrThrow("name")));
                s.active = true;
                out.add(s);
            }
        }
        return out;
    }

    // ---- Draft Auto-Save (Survives phone calls mid-class) ----

    public void saveDraft(long rosterId, String topic, Set<String> absentRegNos) {
        if (rosterId <= 0) return;
        StringBuilder sb = new StringBuilder();
        for (String r : absentRegNos) {
            if (sb.length() > 0) sb.append(',');
            sb.append(r);
        }
        ContentValues cv = new ContentValues();
        cv.put("roster_id", rosterId);
        cv.put("topic", topic == null ? "" : topic.trim());
        cv.put("absent_regs", sb.toString());
        cv.put("updated_at_ms", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(T_DRAFTS, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public Set<String> loadDraftAbsentRegs(long rosterId) {
        Set<String> out = new HashSet<>();
        try (Cursor c = getReadableDatabase().query(T_DRAFTS, new String[]{"absent_regs"},
                "roster_id=?", new String[]{String.valueOf(rosterId)}, null, null, null)) {
            if (c.moveToFirst()) {
                String raw = c.getString(0);
                if (raw != null && !raw.trim().isEmpty()) {
                    for (String part : raw.split(",")) {
                        String clean = part.trim();
                        if (!clean.isEmpty()) out.add(clean);
                    }
                }
            }
        }
        return out;
    }

    public void clearDraft(long rosterId) {
        getWritableDatabase().delete(T_DRAFTS, "roster_id=?", new String[]{String.valueOf(rosterId)});
    }

    /** Deletes a saved semester class list & its active draft while keeping past 30-day summaries intact. */
    public void deleteRoster(long rosterId) {
        if (rosterId <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_DRAFTS, "roster_id=?", new String[]{String.valueOf(rosterId)});
            db.delete(T_STUDENTS, "roster_id=?", new String[]{String.valueOf(rosterId)});
            db.delete(T_ROSTERS, "id=?", new String[]{String.valueOf(rosterId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---- Sessions & Frozen Snapshots (Auto-cleaned after 30 days) ----

    public synchronized long saveOrUpdateSession(AttendanceModels.Session s) {
        pruneOldSessions();
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        s.updatedAtMs = now;
        if (s.createdAtMs <= 0) s.createdAtMs = now;
        s.checksum = AttendanceIntegrity.computeSessionFingerprint(s);

        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("roster_id", s.rosterId);
            cv.put("course_code", s.courseCode == null ? "" : s.courseCode.trim().toUpperCase());
            cv.put("course_name", s.courseName == null ? "" : s.courseName.trim());
            cv.put("batch", s.batch == null ? "All batches" : s.batch.trim());
            cv.put("faculty_name", s.facultyName == null ? "" : s.facultyName.trim());
            cv.put("date_iso", s.dateIso == null ? "" : s.dateIso);
            cv.put("date_label", s.dateLabel == null ? "" : s.dateLabel);
            cv.put("day_order", s.dayOrder);
            cv.put("period_label", s.periodLabel == null ? "" : s.periodLabel);
            cv.put("room", s.room == null ? "" : s.room);
            cv.put("topic", s.topic == null ? "" : s.topic.trim());
            cv.put("total_count", s.totalCount);
            cv.put("present_count", s.presentCount);
            cv.put("absent_count", s.absentCount);
            cv.put("portal_entered", s.portalEntered ? 1 : 0);
            cv.put("updated", s.updated ? 1 : 0);
            cv.put("checksum", s.checksum);
            cv.put("created_at_ms", s.createdAtMs);
            cv.put("updated_at_ms", s.updatedAtMs);

            if (s.id > 0) {
                db.update(T_SESSIONS, cv, "id=?", new String[]{String.valueOf(s.id)});
                db.delete(T_ABSENTS, "session_id=?", new String[]{String.valueOf(s.id)});
            } else {
                s.id = db.insertOrThrow(T_SESSIONS, null, cv);
            }

            for (AttendanceModels.AbsentItem a : s.absents) {
                ContentValues acv = new ContentValues();
                acv.put("session_id", s.id);
                acv.put("student_id", a.studentId);
                acv.put("s_no", a.sNo);
                acv.put("reg_no", a.regNo == null ? "" : a.regNo.trim());
                acv.put("name", cleanStudentName(a.name));
                db.insertOrThrow(T_ABSENTS, null, acv);
            }

            db.delete(T_DRAFTS, "roster_id=?", new String[]{String.valueOf(s.rosterId)});
            db.setTransactionSuccessful();
            return s.id;
        } finally {
            db.endTransaction();
        }
    }

    public List<AttendanceModels.Session> getRecentSessions() {
        pruneOldSessions();
        List<AttendanceModels.Session> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_SESSIONS, null, null, null, null, null,
                "created_at_ms DESC")) {
            while (c.moveToNext()) {
                AttendanceModels.Session s = sessionFromCursor(c);
                s.absents = getAbsentItems(s.id);
                list.add(s);
            }
        }
        return list;
    }

    public AttendanceModels.Session getSessionById(long sessionId) {
        pruneOldSessions();
        try (Cursor c = getReadableDatabase().query(T_SESSIONS, null, "id=?",
                new String[]{String.valueOf(sessionId)}, null, null, null)) {
            if (c.moveToFirst()) {
                AttendanceModels.Session s = sessionFromCursor(c);
                s.absents = getAbsentItems(s.id);
                return s;
            }
        }
        return null;
    }

    public void setPortalEntered(long sessionId, boolean entered) {
        ContentValues cv = new ContentValues();
        cv.put("portal_entered", entered ? 1 : 0);
        getWritableDatabase().update(T_SESSIONS, cv, "id=?", new String[]{String.valueOf(sessionId)});
    }

    /** Deletes a single saved attendance session (never affects semester class rosters). */
    public void deleteSession(long sessionId) {
        if (sessionId <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_ABSENTS, "session_id=?", new String[]{String.valueOf(sessionId)});
            db.delete(T_SESSIONS, "id=?", new String[]{String.valueOf(sessionId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Read-only check used by Today's smart whisper nudge: true if already saved today. */
    public boolean hasSessionForCourseOnDate(String baseCourseCode, String dateIso) {
        if (baseCourseCode == null || dateIso == null) return false;
        String target = AttendanceModels.normalizeBaseCourseCode(baseCourseCode);
        if (target.isEmpty()) return false;
        try (Cursor c = getReadableDatabase().query(T_SESSIONS, new String[]{"course_code"},
                "date_iso=?", new String[]{dateIso}, null, null, null)) {
            while (c.moveToNext()) {
                if (target.equalsIgnoreCase(AttendanceModels.normalizeBaseCourseCode(c.getString(0)))) {
                    return true;
                }
            }
        }
        return false;
    }

    public void pruneOldSessions() {
        long cutoff = System.currentTimeMillis() - RETENTION_MS;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("DELETE FROM " + T_ABSENTS + " WHERE session_id IN (" +
                    "SELECT id FROM " + T_SESSIONS + " WHERE created_at_ms < ?)",
                    new Object[]{cutoff});
            db.delete(T_SESSIONS, "created_at_ms < ?", new String[]{String.valueOf(cutoff)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Full wipe called only on Settings → Log out. */
    public void resetAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_ABSENTS, null, null);
            db.delete(T_SESSIONS, null, null);
            db.delete(T_DRAFTS, null, null);
            db.delete(T_STUDENTS, null, null);
            db.delete(T_ROSTERS, null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private List<AttendanceModels.AbsentItem> getAbsentItems(long sessionId) {
        List<AttendanceModels.AbsentItem> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_ABSENTS, null, "session_id=?",
                new String[]{String.valueOf(sessionId)}, null, null, "s_no ASC, reg_no ASC")) {
            while (c.moveToNext()) {
                out.add(new AttendanceModels.AbsentItem(
                        c.getLong(c.getColumnIndexOrThrow("student_id")),
                        c.getInt(c.getColumnIndexOrThrow("s_no")),
                        c.getString(c.getColumnIndexOrThrow("reg_no")),
                        cleanStudentName(c.getString(c.getColumnIndexOrThrow("name")))));
            }
        }
        return out;
    }

    private AttendanceModels.Roster rosterFromCursor(Cursor c) {
        AttendanceModels.Roster r = new AttendanceModels.Roster();
        r.id = c.getLong(c.getColumnIndexOrThrow("id"));
        r.courseCode = c.getString(c.getColumnIndexOrThrow("course_code"));
        r.courseName = c.getString(c.getColumnIndexOrThrow("course_name"));
        r.staffName = c.getString(c.getColumnIndexOrThrow("staff_name"));
        r.batch = c.getString(c.getColumnIndexOrThrow("batch"));
        r.studentCount = c.getInt(c.getColumnIndexOrThrow("student_count"));
        r.sourceMode = c.getString(c.getColumnIndexOrThrow("source_mode"));
        r.updatedAtMs = c.getLong(c.getColumnIndexOrThrow("updated_at_ms"));
        return r;
    }

    private AttendanceModels.Session sessionFromCursor(Cursor c) {
        AttendanceModels.Session s = new AttendanceModels.Session();
        s.id = c.getLong(c.getColumnIndexOrThrow("id"));
        s.rosterId = c.getLong(c.getColumnIndexOrThrow("roster_id"));
        s.courseCode = c.getString(c.getColumnIndexOrThrow("course_code"));
        s.courseName = c.getString(c.getColumnIndexOrThrow("course_name"));
        s.batch = c.getString(c.getColumnIndexOrThrow("batch"));
        s.facultyName = c.getString(c.getColumnIndexOrThrow("faculty_name"));
        s.dateIso = c.getString(c.getColumnIndexOrThrow("date_iso"));
        s.dateLabel = c.getString(c.getColumnIndexOrThrow("date_label"));
        s.dayOrder = c.getInt(c.getColumnIndexOrThrow("day_order"));
        s.periodLabel = c.getString(c.getColumnIndexOrThrow("period_label"));
        s.room = c.getString(c.getColumnIndexOrThrow("room"));
        s.topic = c.getString(c.getColumnIndexOrThrow("topic"));
        s.totalCount = c.getInt(c.getColumnIndexOrThrow("total_count"));
        s.presentCount = c.getInt(c.getColumnIndexOrThrow("present_count"));
        s.absentCount = c.getInt(c.getColumnIndexOrThrow("absent_count"));
        s.portalEntered = c.getInt(c.getColumnIndexOrThrow("portal_entered")) == 1;
        s.updated = c.getInt(c.getColumnIndexOrThrow("updated")) == 1;
        s.checksum = c.getString(c.getColumnIndexOrThrow("checksum"));
        s.createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms"));
        s.updatedAtMs = c.getLong(c.getColumnIndexOrThrow("updated_at_ms"));
        return s;
    }
}
