package app.cloy.attendance.data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Silent internal integrity helper. Runs quietly behind the scenes when saving or opening
 * a past attendance list so no register number can silently drift — never displays technical
 * hash strings to faculty.
 */
public final class AttendanceIntegrity {
    private AttendanceIntegrity() {}

    public static String computeSessionFingerprint(AttendanceModels.Session s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(safe(s.courseCode)).append('|')
          .append(safe(s.dateIso)).append('|')
          .append(s.dayOrder).append('|')
          .append(safe(s.periodLabel)).append('|')
          .append(s.totalCount).append('|')
          .append(s.presentCount).append('|')
          .append(s.absentCount);

        List<String> keys = new ArrayList<>();
        if (s.absents != null) {
            for (AttendanceModels.AbsentItem a : s.absents) {
                keys.add(safe(a.regNo) + "~" + safe(a.name));
            }
        }
        Collections.sort(keys);
        for (String k : keys) {
            sb.append('|').append(k);
        }
        return sha256Hex(sb.toString());
    }

    public static boolean isIntact(AttendanceModels.Session s) {
        if (s == null || s.checksum == null || s.checksum.isEmpty()) return true;
        return s.checksum.equals(computeSessionFingerprint(s));
    }

    private static String safe(String v) {
        return v == null ? "" : v.trim();
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b & 0xff));
            }
            return hex.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
