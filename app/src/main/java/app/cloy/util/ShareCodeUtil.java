package app.cloy.util;

import android.content.Context;
import android.util.Base64;
import app.cloy.data.ClassEntry;
import app.cloy.data.SubjectNamesPrefs;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 100% offline timetable share code encoder/decoder.
 * - CLOY1:<Base64(GZIP(JSONArray))> — legacy timetable-only format (still decoded seamlessly).
 * - CLOY2:<Base64(GZIP({"c":[...],"n":{"CSE204":"DBMS"}}))> — includes optional short subject names!
 */
public final class ShareCodeUtil {
    private static final String PREFIX_V1 = "CLOY1:";
    private static final String PREFIX_V2 = "CLOY2:";

    private ShareCodeUtil() {}

    public static final class DecodedShare {
        public final List<ClassEntry> entries;
        public final Map<String, String> subjectNames;

        public DecodedShare(List<ClassEntry> entries, Map<String, String> subjectNames) {
            this.entries = entries;
            this.subjectNames = subjectNames;
        }
    }

    /** Encodes classes plus any saved short subject names (CLOY2:). */
    public static String encode(Context ctx, List<ClassEntry> entries) throws Exception {
        JSONArray arr = buildClassesArray(entries);
        JSONObject namesObj = new JSONObject();
        if (ctx != null && entries != null) {
            for (String code : SubjectNamesPrefs.getUniqueCodes(entries)) {
                String shortName = SubjectNamesPrefs.get(ctx, code);
                if (!shortName.isEmpty()) {
                    namesObj.put(code, shortName);
                }
            }
        }
        if (namesObj.length() == 0) {
            return gzipWrap(PREFIX_V1, arr.toString());
        }
        JSONObject root = new JSONObject();
        root.put("c", arr);
        root.put("n", namesObj);
        return gzipWrap(PREFIX_V2, root.toString());
    }

    /** Legacy classes-only encoder kept for compatibility. */
    public static String encode(List<ClassEntry> entries) throws Exception {
        return gzipWrap(PREFIX_V1, buildClassesArray(entries).toString());
    }

    public static List<ClassEntry> decode(String code) throws Exception {
        return decodeWithNames(code).entries;
    }

    public static DecodedShare decodeWithNames(String code) throws Exception {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.trim();
        boolean isV2 = trimmed.startsWith(PREFIX_V2);
        boolean isV1 = trimmed.startsWith(PREFIX_V1);
        if (!isV1 && !isV2) {
            throw new IllegalArgumentException("Share code must start with CLOY1: or CLOY2:");
        }
        String payload = isV2 ? trimmed.substring(PREFIX_V2.length()) : trimmed.substring(PREFIX_V1.length());
        String jsonStr = gzipUnwrap(payload);

        Map<String, String> names = new LinkedHashMap<>();
        JSONArray arr;
        if (isV2) {
            JSONObject root = new JSONObject(jsonStr);
            arr = root.optJSONArray("c");
            if (arr == null) arr = new JSONArray();
            JSONObject namesObj = root.optJSONObject("n");
            if (namesObj != null) {
                Iterator<String> keys = namesObj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    String val = SubjectNamesPrefs.sanitize(namesObj.optString(k, ""));
                    String norm = SubjectNamesPrefs.normalizeKey(k);
                    if (!norm.isEmpty() && !val.isEmpty()) {
                        names.put(norm, val);
                    }
                }
            }
        } else {
            arr = new JSONArray(jsonStr);
        }

        List<ClassEntry> result = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            int d = o.optInt("d", 1);
            if (d < 1 || d > 5) continue;
            result.add(new ClassEntry(
                    d,
                    o.optInt("s", 540),
                    o.optInt("e", 590),
                    o.optString("c", ""),
                    o.optString("t", ""),
                    o.optString("f", ""),
                    o.optString("r", ""),
                    o.optInt("l", 0) == 1,
                    o.optString("k", "#3B6B9A")
            ));
        }
        return new DecodedShare(result, names);
    }

    /** Saves decoded short subject names cleanly onto this phone (respecting 25-char limit). */
    public static void applyNames(Context ctx, Map<String, String> names) {
        if (ctx == null || names == null || names.isEmpty()) return;
        for (Map.Entry<String, String> e : names.entrySet()) {
            SubjectNamesPrefs.set(ctx, e.getKey(), e.getValue());
        }
    }

    private static JSONArray buildClassesArray(List<ClassEntry> entries) throws Exception {
        JSONArray arr = new JSONArray();
        if (entries == null) return arr;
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
        return arr;
    }

    private static String gzipWrap(String prefix, String json) throws Exception {
        byte[] raw = json.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(raw);
        }
        String b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP | Base64.URL_SAFE);
        return prefix + b64;
    }

    private static String gzipUnwrap(String b64) throws Exception {
        byte[] compressed = Base64.decode(b64, Base64.URL_SAFE | Base64.NO_WRAP);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = gz.read(buf)) > 0) out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
