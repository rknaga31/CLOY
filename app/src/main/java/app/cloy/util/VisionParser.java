package app.cloy.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import app.cloy.data.ClassEntry;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses 1-3 uploaded timetable screenshots using the user's own optional Gemini Vision API key.
 * Zero hardcoded keys, zero central server.
 */
public final class VisionParser {
    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    private VisionParser() {}

    public static List<ClassEntry> parseImages(Context ctx, List<Uri> imageUris, boolean isFaculty, String apiKey) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalStateException("No API key set. Add your Gemini API key in Settings or upload screen.");
        }
        if (imageUris == null || imageUris.isEmpty()) {
            throw new IllegalArgumentException("Please add at least 1 timetable image.");
        }

        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", buildPrompt(isFaculty)));

        for (Uri uri : imageUris) {
            if (uri == null) continue;
            byte[] jpeg = readAndResizeJpeg(ctx, uri, 1600, 82);
            JSONObject inlineData = new JSONObject();
            inlineData.put("mime_type", "image/jpeg");
            inlineData.put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP));
            parts.put(new JSONObject().put("inline_data", inlineData));
        }

        JSONObject body = new JSONObject();
        body.put("contents", new JSONArray().put(new JSONObject().put("parts", parts)));
        JSONObject genConfig = new JSONObject();
        genConfig.put("temperature", 0.1);
        genConfig.put("response_mime_type", "application/json");
        body.put("generationConfig", genConfig);

        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + apiKey.trim();
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(25000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setDoOutput(true);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String respText = readAll(stream);
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new RuntimeException("Vision API error (" + code + "): " + trimError(respText));
        }

        JSONObject root = new JSONObject(respText);
        String text = root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim();

        // Strip accidental markdown fences
        if (text.startsWith("```")) {
            text = text.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("\\s*```$", "").trim();
        }

        JSONArray arr;
        if (text.startsWith("[")) {
            arr = new JSONArray(text);
        } else {
            JSONObject obj = new JSONObject(text);
            arr = obj.has("classes") ? obj.getJSONArray("classes") : new JSONArray();
        }

        Map<String, String> colorMap = new HashMap<>();
        int colorIdx = 0;
        List<ClassEntry> out = new ArrayList<>();

        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            int dayOrder = o.optInt("dayOrder", 1);
            if (dayOrder < 1 || dayOrder > 5) continue;
            int startMin = TimeUtil.parseTimeToMinutes(o.optString("startTime", "09:00"));
            int endMin = TimeUtil.parseTimeToMinutes(o.optString("endTime", "09:50"));
            if (endMin <= startMin) endMin = startMin + 50;

            String cc = o.optString("courseCode", "").trim();
            String title = o.optString("title", "").trim();
            if (title.isEmpty() && cc.isEmpty()) continue;
            if (title.isEmpty()) title = cc;

            String key = cc.isEmpty() ? title.toLowerCase() : cc.toUpperCase();
            String color = colorMap.get(key);
            if (color == null) {
                color = PALETTE[colorIdx % PALETTE.length];
                colorIdx++;
                colorMap.put(key, color);
            }

            ClassEntry e = new ClassEntry(
                    dayOrder,
                    startMin,
                    endMin,
                    cc,
                    title,
                    o.optString("faculty", ""),
                    o.optString("room", ""),
                    o.optBoolean("isLab", false),
                    color
            );
            out.add(e);
        }

        return out;
    }

    private static String buildPrompt(boolean isFaculty) {
        String roleRules = isFaculty
                ? "The user is a FACULTY member with a single timetable image. Extract every teaching class slot."
                : "The user is a STUDENT uploading 1 to 3 timetable images (typically a personal Portal Registration Details sheet AND a Section Timetable sheet). " +
                  "MERGE THEM INTELLIGENTLY: " +
                  "1) If a personal Registration Details grid is present, it is the AUTHORITATIVE list of which slots belong to the student (do NOT include slots that are empty in the personal grid, such as other elective/skill options). " +
                  "2) Use the Section Timetable image to fill in missing room numbers (where the portal shows 0) and to detect whether a session is a LAB (isLab: true). " +
                  "3) Use the course table/legend to resolve exact courseCode, full course title, and full faculty name. " +
                  "4) If a room is still 0 or unknown, set room to empty string \"\".";

        return "You are extracting a weekly timetable into strict JSON. " +
                roleRules + " " +
                "Map Monday->1, Tuesday->2, Wednesday->3, Thursday->4, Friday->5 as dayOrder (1..5). " +
                "Skip Lunch Break and blank/free periods. Use exact 24-hour HH:mm times (e.g. \"09:00\", \"09:50\", \"14:00\", \"14:50\"). " +
                "Return ONLY a JSON object with key \"classes\" containing an array of objects with fields: " +
                "dayOrder (int 1-5), startTime (\"HH:mm\"), endTime (\"HH:mm\"), courseCode (string), title (string), faculty (string), room (string), isLab (boolean).";
    }

    private static byte[] readAndResizeJpeg(Context ctx, Uri uri, int maxSide, int quality) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > maxSide) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            bmp = BitmapFactory.decodeStream(is, null, opts);
        }
        if (bmp == null) throw new IllegalArgumentException("Could not decode selected image.");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        bmp.recycle();
        return bos.toByteArray();
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static String trimError(String raw) {
        if (raw == null) return "Unknown error";
        try {
            JSONObject obj = new JSONObject(raw);
            if (obj.has("error")) {
                return obj.getJSONObject("error").optString("message", raw);
            }
        } catch (Exception ignored) {}
        return raw.length() > 160 ? raw.substring(0, 160) + "..." : raw;
    }
}
