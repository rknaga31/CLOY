package app.cloy.util;

import android.util.Base64;
import app.cloy.data.ClassEntry;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 100% offline timetable share code encoder/decoder.
 * Format: CLOY1:<Base64(GZIP(JSON))>
 */
public final class ShareCodeUtil {
    private static final String PREFIX = "CLOY1:";

    private ShareCodeUtil() {}

    public static String encode(List<ClassEntry> entries) throws Exception {
        JSONArray arr = new JSONArray();
        for (ClassEntry e : entries) {
            JSONObject o = new JSONObject();
            o.put("d", e.dayOrder);
            o.put("s", e.startMin);
            o.put("e", e.endMin);
            o.put("c", e.courseCode == null ? "" : e.courseCode);
            o.put("t", e.title == null ? "" : e.title);
            o.put("f", e.faculty == null ? "" : e.faculty);
            o.put("r", ClassEntry.normalizeRoom(e.room));
            o.put("l", e.isLab ? 1 : 0);
            o.put("k", e.colorHex == null ? "#3B6B9A" : e.colorHex);
            arr.put(o);
        }
        byte[] raw = arr.toString().getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(raw);
        }
        String b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP | Base64.URL_SAFE);
        return PREFIX + b64;
    }

    public static List<ClassEntry> decode(String code) throws Exception {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.trim();
        if (!trimmed.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Share code must start with CLOY1:");
        }
        byte[] compressed = Base64.decode(trimmed.substring(PREFIX.length()), Base64.URL_SAFE | Base64.NO_WRAP);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = gz.read(buf)) > 0) out.write(buf, 0, n);
        }
        JSONArray arr = new JSONArray(new String(out.toByteArray(), StandardCharsets.UTF_8));
        List<ClassEntry> result = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            int d = o.optInt("d", 1);
            if (d < 1 || d > 5) continue;
            ClassEntry e = new ClassEntry(
                    d,
                    o.optInt("s", 540),
                    o.optInt("e", 590),
                    o.optString("c", ""),
                    o.optString("t", ""),
                    o.optString("f", ""),
                    o.optString("r", ""),
                    o.optInt("l", 0) == 1,
                    o.optString("k", "#3B6B9A")
            );
            result.add(e);
        }
        return result;
    }
}
