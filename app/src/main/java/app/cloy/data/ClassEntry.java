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
        String r = raw.trim();
        if (r.equals("0") || r.equalsIgnoreCase("null") || r.equalsIgnoreCase("n/a") || r.equals("-")) {
            return "";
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
        String code = courseCode == null ? "" : courseCode.trim();
        String name = title == null ? "" : title.trim();

        // Avoid duplicating "CSE209 — CSE209"
        if (!code.isEmpty() && !name.isEmpty()) {
            if (name.equalsIgnoreCase(code)) return code;
            if (name.toUpperCase().startsWith(code.toUpperCase())) return name;
            return code + " — " + name;
        }
        if (!code.isEmpty()) return code;
        if (!name.isEmpty()) return name;
        return "Untitled Class";
    }

    public ClassEntry copy() {
        ClassEntry c = new ClassEntry(dayOrder, startMin, endMin, courseCode, title, faculty, room, isLab, colorHex);
        c.id = this.id;
        return c;
    }
}
