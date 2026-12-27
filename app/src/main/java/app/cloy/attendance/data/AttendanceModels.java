package app.cloy.attendance.data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure data models for the isolated Faculty Attendance module.
 * Register numbers are STRICTLY stored and passed as String — never numeric types —
 * so leading zeros, 10-digit, and 11-digit values can never truncate or round.
 */
public final class AttendanceModels {
    private AttendanceModels() {}

    /**
     * Collapses theory/lab/skill variants to a single base course code so
     * "CSE204", "CSE204- LAB", and "CSE204 - LAB" all share ONE class PDF.
     */
    public static String normalizeBaseCourseCode(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toUpperCase();
        if (s.isEmpty()) return "";
        // Strip trailing parenthetical tags like "(SKILL)", "(LAB)", "(THEORY)"
        s = s.replaceAll("\\s*\\((?:LAB|SKILL|THEORY|TUTORIAL|PRACTICAL|PROJECT)[^)]*\\)\\s*$", "");
        // Strip trailing "- LAB", "-LAB", " LAB", "- THEORY", "- SKILL", etc.
        s = s.replaceAll("\\s*[-–—]?\\s*(?:LAB|LABORATORY|SKILL|THEORY|TUTORIAL|PRACTICAL)\\s*$", "");
        // Collapse accidental spaces around hyphen/digits (e.g. "CSE 204" -> "CSE204")
        s = s.replaceAll("\\s*-\\s*$", "").replaceAll("\\s+", " ").trim();
        if (s.matches("^[A-Z]{2,6}\\s+\\d{2,5}[A-Z0-9]*$")) {
            s = s.replace(" ", "");
        }
        return s;
    }

    public static final class Roster implements Serializable {
        public long id;
        public String courseCode = "";
        public String courseName = "";
        public String staffName = "";
        public String batch = "All batches";
        public int studentCount;
        public long updatedAtMs;
        public String sourceMode = "text"; // "text" (exact PDF text) or "scan" (image fallback)

        public String getKey() {
            String code = courseCode == null ? "" : courseCode.trim().toUpperCase();
            String b = batch == null ? "All batches" : batch.trim();
            return code + "|" + b.toLowerCase();
        }

        public String getDisplayLabel() {
            String b = (batch == null || batch.trim().isEmpty() || "All batches".equalsIgnoreCase(batch.trim()))
                    ? "" : " · " + batch.trim();
            return courseCode.trim().toUpperCase() + b;
        }
    }

    public static final class Student implements Serializable {
        public long id;
        public long rosterId;
        public int sNo;
        public String regNo = "";   // STRICT String — exact digits only
        public String name = "";
        public boolean active = true;
        public transient boolean absent = false; // live UI state only

        public Student() {}

        public Student(int sNo, String regNo, String name) {
            this.sNo = sNo;
            this.regNo = regNo == null ? "" : regNo.trim();
            this.name = name == null ? "" : name.trim().replaceAll("\\s+", " ");
            this.active = true;
        }

        public Student copy() {
            Student s = new Student(this.sNo, this.regNo, this.name);
            s.id = this.id;
            s.rosterId = this.rosterId;
            s.active = this.active;
            s.absent = this.absent;
            return s;
        }
    }

    public static final class AbsentItem implements Serializable {
        public long studentId;
        public int sNo;
        public String regNo = "";   // frozen exact snapshot String
        public String name = "";    // frozen exact snapshot String

        public AbsentItem() {}

        public AbsentItem(long studentId, int sNo, String regNo, String name) {
            this.studentId = studentId;
            this.sNo = sNo;
            this.regNo = regNo == null ? "" : regNo.trim();
            this.name = name == null ? "" : name.trim();
        }
    }

    public static final class Session implements Serializable {
        public long id;
        public long rosterId;
        public String courseCode = "";
        public String courseName = "";
        public String batch = "All batches";
        public String facultyName = "";
        public String dateIso = "";      // yyyy-MM-dd
        public String dateLabel = "";    // e.g. Tue, 29 Dec 2026
        public int dayOrder;             // 1..5 (0 if off-calendar)
        public String periodLabel = "";  // e.g. 09:00 AM – 09:50 AM
        public String room = "";
        public String topic = "";
        public int totalCount;
        public int presentCount;
        public int absentCount;
        public boolean portalEntered;
        public boolean updated;
        public long createdAtMs;
        public long updatedAtMs;
        public String checksum = "";     // silent internal integrity fingerprint
        public List<AbsentItem> absents = new ArrayList<>();

        public String getRateLabel() {
            if (totalCount <= 0) return "0.0%";
            double pct = (presentCount * 100.0) / totalCount;
            return String.format(java.util.Locale.US, "%.1f%%", pct);
        }
    }

    public static final class ParsedRoster implements Serializable {
        public String courseCode = "";
        public String courseName = "";
        public String staffName = "";
        public String batch = "";
        public String sourceMode = "text"; // "text" or "scan"
        public int pageCount;
        public boolean continuousSNo;
        public int missingSNoCount;
        public int duplicateCount;
        public int invalidRegCount;
        public List<Student> students = new ArrayList<>();
        public List<String> warnings = new ArrayList<>();

        public boolean isClean() {
            return !students.isEmpty()
                    && "text".equals(sourceMode)
                    && missingSNoCount == 0
                    && duplicateCount == 0
                    && invalidRegCount == 0;
        }
    }

    /** Practice Class roster featuring beloved Indian icons — never touches real classes. */
    public static List<Student> buildPracticeStudents() {
        List<Student> out = new ArrayList<>();
        Student s1 = new Student(1, "99000010001", "A P J ABDUL KALAM");
        Student s2 = new Student(2, "99000010002", "VIRAT KOHLI");
        s2.absent = true;
        Student s3 = new Student(3, "99000010003", "M S DHONI");
        Student s4 = new Student(4, "99000010004", "C V RAMAN");
        Student s5 = new Student(5, "99000010005", "KALPANA CHAWLA");
        s5.absent = true;
        Student s6 = new Student(6, "99000010006", "SACHIN TENDULKAR");
        s1.id = -101; s2.id = -102; s3.id = -103; s4.id = -104; s5.id = -105; s6.id = -106;
        out.add(s1); out.add(s2); out.add(s3); out.add(s4); out.add(s5); out.add(s6);
        return out;
    }
}
