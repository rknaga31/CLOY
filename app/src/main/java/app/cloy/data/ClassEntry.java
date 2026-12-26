package app.cloy.data;

import java.io.Serializable;

public class ClassEntry implements Serializable {
    public long id;
    public int dayOrder;        // 1..5
    public int startMin;        // minutes from midnight (e.g. 540 = 09:00)
    public int endMin;          // minutes from midnight (e.g. 590 = 09:50)
    public String courseCode;   // e.g. CSE207 (optional)
    public String title;        // e.g. Database Management Systems
    public String faculty;      // optional
    public String room;         // empty or "0" means missing room
    public boolean isLab;
    public String colorHex;     // subtle left accent stripe hex

    public ClassEntry() {
        this.colorHex = "#3B6B9A";
        this.courseCode = "";
        this.title = "";
        this.faculty = "";
        this.room = "";
    }

    public ClassEntry(int dayOrder, int startMin, int endMin, String courseCode,
                      String title, String faculty, String room, boolean isLab, String colorHex) {
        this.dayOrder = dayOrder;
        this.startMin = startMin;
        this.endMin = endMin;
        this.courseCode = courseCode == null ? "" : courseCode.trim();
        this.title = title == null ? "" : title.trim();
        this.faculty = faculty == null ? "" : faculty.trim();
        this.room = normalizeRoom(room);
        this.isLab = isLab;
        this.colorHex = (colorHex == null || colorHex.trim().isEmpty()) ? "#3B6B9A" : colorHex.trim();
    }

    public static String normalizeRoom(String raw) {
        if (raw == null) return "";
        String r = raw.trim().replaceAll("\\s+", " ");
        if (r.isEmpty()) return "";
        String compact = r.replace(".", "").replace("-", "").replace("_", "").trim().toUpperCase();
        // Reject all zero/empty placeholders so they NEVER block merging from the second screenshot
        if (compact.isEmpty() || compact.matches("^0+$") || compact.matches("^O+$")
                || compact.equals("NIL") || compact.equals("NONE")
                || compact.equals("NA") || compact.equals("NULL")) {
            return "";
        }
        // Stitch OCR-split trailing letter suffix ("11310 A" -> "11310A", preserve "8501-A" / "8501-B")
        if (r.matches("^\\d{3,5}\\s+[A-Za-z]$")) {
            return r.replaceAll("\\s+", "").toUpperCase();
        }
        if (r.matches("^\\d{3,5}\\s*[–—-]\\s*[A-Za-z]$")) {
            return r.replaceAll("\\s*[–—-]\\s*", "-").toUpperCase();
        }
        return r;
    }

    public boolean isMissingRoom() {
        return normalizeRoom(room).isEmpty();
    }

    public String getCourseKey() {
        if (courseCode != null && !courseCode.trim().isEmpty()) {
            return courseCode.trim().toUpperCase();
        }
        return title == null ? "" : title.trim().toLowerCase();
    }

    public String getDisplayTitle() {
        String code = courseCode == null ? "" : courseCode.trim().toUpperCase();
        if (!code.isEmpty()) return code;
        String name = title == null ? "" : title.trim();
        if (!name.isEmpty()) return name;
        return "Untitled";
    }

    public ClassEntry copy() {
        ClassEntry c = new ClassEntry(dayOrder, startMin, endMin, courseCode, title, faculty, room, isLab, colorHex);
        c.id = this.id;
        return c;
    }
}
