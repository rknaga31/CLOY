package app.cloy.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.cloy.data.ClassEntry;

/**
 * 100% offline, on-device multi-image timetable parser (Google ML Kit).
 * STRICT ALLOWLIST CONTRACT:
 *  - Every output entry contains ONLY:
 *      courseCode  (required)
 *      title       (clean Course Name from bottom Student Portal table ONLY — empty if unavailable!)
 *      startMin / endMin (exact period timing, displayed as 12-hour AM/PM)
 *      room        (venue — bottom-most room/location line so misread section codes never win)
 *  - Section codes (e.g. 25S07, CBCS ENT4) are stored silently in `faculty` ONLY for faculty
 *    per-section room isolation and are NEVER shown on cards or notifications.
 *  - NO program names, category words, Theory, Practical, Lab, faculty names, or cell leftovers
 *    are EVER placed in `title`.
 */
public final class OfflineOcrParser {
    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    // Supports CSE209, INT218, FRS107, 21CSE209J, 211ENT1401, 215EXS3201, separators, and OCR digit lookalikes
    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile("\\b(?:(\\d{2,3})[-.\\s]?)?([A-Z]{2,4})[-.\\s]?([0-9OIlSB]{3,4})([A-Z]?)\\b");
    private static final Pattern PAREN_ROOM_PATTERN =
            Pattern.compile("\\(\\s*([A-Za-z0-9]{1,8})\\s*\\)");
    private static final Pattern ROOM_NUMBER_PATTERN =
            Pattern.compile("\\b(\\d{4,5}[A-Z]?)\\b");
    private static final Pattern SECTION_CODE_PATTERN =
            Pattern.compile("^(\\d{2}[A-Z]{1,3}\\d{2,3}[A-Z]?|CBCS\\b.*|SEC(TION)?\\s*[-:]?\\s*[A-Z0-9]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RANGE_HOUR_PATTERN =
            Pattern.compile("\\b(\\d{1,2})\\s*[-–—]\\s*(\\d{1,2})\\b");
    private static final Pattern TIME_HHMM_PATTERN =
            Pattern.compile("\\b(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?\\b", Pattern.CASE_INSENSITIVE);

    // Strict blacklist: any metadata line containing any of these fragments is rejected from Course Name forever.
    private static final String[] NOISE_FRAGMENTS = new String[]{
            "program course", "program", "mandatory", "elective", "enhancement",
            "multidisciplinary", "theory course", "integrated course", "skill course",
            "course code", "course name", "academic semester", "even sem", "odd sem",
            "semester", "whatsapp", "credit", "category", "faculty", "practical",
            "cbcs", "exsel", "mde", "slot-", "slot 1", "slot 2", "room no",
            "compblk", "ground floor", "first floor", "second floor", "third floor",
            "lunch", "break", "periods/week", "period/week", "dr.", "mr.", "ms.", "mrs.", "prof."
    };

    private static final String[] NOISE_EXACT_WORDS = new String[]{
            "theory", "lab", "integrated", "skill", "course", "credits", "room", "no",
            "block", "floor", "hall", "audi", "code", "name", "type", "status", "group",
            "or", "and/or", "n/a", "nil", "null", "none", "tbd", "tba"
    };

    private OfflineOcrParser() {}

    private static class OcrLine {
        final String text;
        final Rect box;
        OcrLine(String text, Rect box) {
            this.text = text.trim();
            this.box = box;
        }
        int cx() { return box.centerX(); }
        int cy() { return box.centerY(); }
    }

    private static class Anchor {
        final int value;
        final int endMin;
        final int pos;
        Anchor(int value, int endMin, int pos) {
            this.value = value;
            this.endMin = endMin;
            this.pos = pos;
        }
    }

    private static class CourseMeta {
        String code = "";
        String title = "";
        String room = "";
    }

    private static class ParsedSlot {
        int dayOrder;
        int startMin;
        int endMin;
        String courseCode = "";
        String title = "";       // filled ONLY from sanitized bottom Registration table!
        String sectionKey = "";  // internal only (faculty per-section room isolation)
        String room = "";

        int startHour() { return startMin / 60; }
    }

    private static class ImageResult {
        boolean isPersonalPortal = false;
        boolean isFacultySheet = false;
        List<ParsedSlot> slots = new ArrayList<>();
        Map<String, CourseMeta> metadata = new HashMap<>();
    }

    // ---- Public entry point (background thread) ----

    public static List<ClassEntry> parseImages(Context ctx, List<Uri> imageUris, boolean isFaculty) throws Exception {
        if (imageUris == null || imageUris.isEmpty()) {
            throw new IllegalArgumentException("Please add at least 1 timetable image.");
        }

        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        List<ImageResult> results = new ArrayList<>();

        try {
            for (Uri uri : imageUris) {
                if (uri == null) continue;
                Bitmap bmp = loadBitmap(ctx, uri, 2400);
                if (bmp == null) continue;
                try {
                    InputImage image = InputImage.fromBitmap(bmp, 0);
                    Text ocr = Tasks.await(recognizer.process(image), 30, TimeUnit.SECONDS);
                    List<OcrLine> lines = flattenLines(ocr);
                    if (!lines.isEmpty()) {
                        results.add(analyzeImage(lines, bmp.getWidth(), bmp.getHeight()));
                    }
                } finally {
                    bmp.recycle();
                }
            }
        } finally {
            recognizer.close();
        }

        return mergeResults(results, isFaculty);
    }

    private static List<OcrLine> flattenLines(Text ocr) {
        List<OcrLine> out = new ArrayList<>();
        for (Text.TextBlock block : ocr.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect r = line.getBoundingBox();
                String t = line.getText();
                if (r != null && t != null && !t.trim().isEmpty()) {
                    out.add(new OcrLine(t, r));
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(OcrLine::cy).thenComparingInt(OcrLine::cx));
        return out;
    }

    // ---- Course code extraction (handles 2-3 digit prefixes + OCR digit lookalikes) ----

    private static String extractCourseCode(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String upper = raw.toUpperCase(Locale.US);
        Matcher m = COURSE_CODE_PATTERN.matcher(upper);
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1);
            String dept = m.group(2);
            String rawDigits = m.group(3);
            String suffix = m.group(4) == null ? "" : m.group(4);

            if (dept.equals("ROOM") || dept.equals("SEM") || dept.equals("DAY") || dept.equals("YEAR")
                    || dept.equals("SEC") || dept.equals("SLOT") || dept.equals("HALL") || dept.equals("LAB")
                    || dept.equals("BLOCK") || dept.equals("PAGE") || dept.equals("EVEN") || dept.equals("ODD")
                    || dept.equals("CBCS") || dept.equals("TIME") || dept.equals("CODE")) {
                continue;
            }
            String digits = rawDigits
                    .replace('O', '0')
                    .replace('I', '1')
                    .replace('L', '1')
                    .replace('S', '5')
                    .replace('B', '8');
            if (!digits.matches("\\d{3,4}")) continue;

            int num = Integer.parseInt(digits);
            if (num >= 1990 && num <= 2099 && dept.length() <= 3 && prefix.isEmpty()) {
                if (dept.equals("DEC") || dept.equals("JAN") || dept.equals("FEB")
                        || dept.equals("MAR") || dept.equals("APR") || dept.equals("MAY")
                        || dept.equals("JUN") || dept.equals("JUL") || dept.equals("AUG")
                        || dept.equals("SEP") || dept.equals("OCT") || dept.equals("NOV")) {
                    continue;
                }
            }
            return prefix + dept + digits + suffix;
        }
        return "";
    }

    // ---- Strict Course Name sanitizer (Student Portal metadata table ONLY) ----

    private static boolean isNoiseLine(String raw) {
        if (raw == null) return true;
        String t = raw.trim();
        if (t.isEmpty()) return true;
        String low = t.toLowerCase(Locale.US).replaceAll("\\s+", " ");

        // Reject lines that are just digits, symbols, room numbers, course codes, or single characters
        if (t.length() < 2) return true;
        if (t.matches("^[0-9\\s.,:/()\\-–—_]+$")) return true;
        if (t.matches(".*\\d{4,5}.*")) return true;
        if (!extractCourseCode(t).isEmpty()) return true;
        if (SECTION_CODE_PATTERN.matcher(t).matches()) return true;

        for (String exact : NOISE_EXACT_WORDS) {
            if (low.equals(exact)) return true;
        }
        for (String frag : NOISE_FRAGMENTS) {
            if (low.contains(frag)) return true;
        }
        return false;
    }

    private static String sanitizeCourseTitle(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\s+", " ").trim();
        // Strip leading/trailing punctuation, brackets, underscores, stray digits
        s = s.replaceAll("^[^A-Za-z]+|[^A-Za-z)]+$", "").trim();
        if (s.length() < 3) return "";

        String low = s.toLowerCase(Locale.US);
        for (String frag : NOISE_FRAGMENTS) {
            if (low.contains(frag)) return "";
        }
        for (String exact : NOISE_EXACT_WORDS) {
            if (low.equals(exact)) return "";
        }
        // Reject strings with excessive digits (e.g. "60 25 15" or room fragments)
        int letters = 0, digits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) letters++;
            else if (Character.isDigit(c)) digits++;
        }
        if (letters < 3 || digits > 2) return "";
        return s;
    }

    // ---- Per-image classification & extraction ----

    private static ImageResult analyzeImage(List<OcrLine> lines, int imgW, int imgH) {
        ImageResult res = new ImageResult();

        List<Anchor> initialRows = findRowAnchors(lines, imgW);
        int lastGridRowY = initialRows.isEmpty() ? -1 : initialRows.get(initialRows.size() - 1).pos;

        int parenRoomHits = 0;
        Map<Integer, List<OcrLine>> headerRowCandidates = new LinkedHashMap<>();
        int rowBucket = Math.max(24, imgH / 40);

        for (OcrLine l : lines) {
            String low = l.text.toLowerCase(Locale.US);
            if (PAREN_ROOM_PATTERN.matcher(l.text).find() && !extractCourseCode(l.text).isEmpty()) {
                parenRoomHits++;
            }
            if (low.contains("registration details")) {
                res.isPersonalPortal = true;
            }
            if (low.contains("periods/week") || low.contains("period/week") || low.contains("periods per week")) {
                res.isFacultySheet = true;
            }
            boolean isMetaHeader = low.contains("course code") || low.contains("course name")
                    || low.contains("academic semester") || low.contains("credits")
                    || low.contains("category") || low.contains("faculty")
                    || low.contains("room no") || low.contains("whatsapp");
            if (isMetaHeader && (lastGridRowY < 0 || l.cy() > lastGridRowY + 12)) {
                int bucket = l.cy() / rowBucket;
                headerRowCandidates.computeIfAbsent(bucket, k -> new ArrayList<>()).add(l);
                if (headerRowCandidates.containsKey(bucket - 1)
                        && Math.abs(l.cy() - headerRowCandidates.get(bucket - 1).get(0).cy()) < rowBucket) {
                    headerRowCandidates.get(bucket - 1).add(l);
                }
            }
        }
        if (parenRoomHits >= 3) {
            res.isPersonalPortal = true;
        }

        int tableHeaderY = Integer.MAX_VALUE;
        for (List<OcrLine> group : headerRowCandidates.values()) {
            if (group.size() >= 2) {
                int minTop = Integer.MAX_VALUE;
                for (OcrLine gl : group) minTop = Math.min(minTop, gl.box.top);
                if (minTop < tableHeaderY) tableHeaderY = minTop;
                res.isPersonalPortal = true;
            }
        }

        if (tableHeaderY == Integer.MAX_VALUE && lastGridRowY > 0 && !res.isFacultySheet) {
            int belowCodeHits = 0;
            int firstBelowY = Integer.MAX_VALUE;
            for (OcrLine l : lines) {
                if (l.cy() > lastGridRowY + 30 && !extractCourseCode(l.text).isEmpty()) {
                    belowCodeHits++;
                    firstBelowY = Math.min(firstBelowY, l.box.top);
                }
            }
            if (belowCodeHits >= 2) {
                tableHeaderY = firstBelowY - 25;
                res.isPersonalPortal = true;
            }
        }

        List<OcrLine> gridLines = new ArrayList<>();
        List<OcrLine> metaLines = new ArrayList<>();
        for (OcrLine l : lines) {
            if (l.box.top >= tableHeaderY - 12) metaLines.add(l);
            else gridLines.add(l);
        }

        if (!metaLines.isEmpty() && !res.isFacultySheet) {
            res.metadata = extractMetadataTable(metaLines, imgW);
        }
        res.slots = extractGrid(gridLines, res.isPersonalPortal, imgW, imgH);
        return res;
    }

    // ---- Grid extraction (STRICT: only courseCode + venue + silent sectionKey) ----

    private static List<ParsedSlot> extractGrid(List<OcrLine> lines, boolean isPersonalPortal, int imgW, int imgH) {
        List<Anchor> rowAnchors = findRowAnchors(lines, imgW);
        if (rowAnchors.isEmpty()) return new ArrayList<>();

        int minRowY = Integer.MAX_VALUE, maxRowY = Integer.MIN_VALUE;
        for (Anchor a : rowAnchors) {
            minRowY = Math.min(minRowY, a.pos);
            maxRowY = Math.max(maxRowY, a.pos);
        }
        int avgRowGap = rowAnchors.size() > 1
                ? Math.max(36, (maxRowY - minRowY) / (rowAnchors.size() - 1))
                : Math.max(50, imgH / 8);

        int gridTop = minRowY - avgRowGap / 2;
        int gridBottom = maxRowY + avgRowGap / 2 + avgRowGap / 4;

        List<Anchor> colAnchors = findColAnchors(lines, gridTop, imgW);
        if (colAnchors.isEmpty()) colAnchors = findColAnchors(lines, minRowY + 12, imgW);
        if (colAnchors.isEmpty()) return new ArrayList<>();

        int minColX = colAnchors.get(0).pos;
        int maxColX = colAnchors.get(colAnchors.size() - 1).pos;
        int avgColGap = colAnchors.size() > 1
                ? Math.max(40, (maxColX - minColX) / (colAnchors.size() - 1))
                : Math.max(80, imgW / 8);

        Map<String, List<OcrLine>> cells = new LinkedHashMap<>();
        for (OcrLine l : lines) {
            if (l.cy() < gridTop - avgRowGap / 4 || l.cy() > gridBottom) continue;
            if (l.cx() < minColX - avgColGap * 0.65f || l.cx() > maxColX + avgColGap * 0.65f) continue;

            if (parseDayOrder(l.text) > 0) continue;
            String low = l.text.toLowerCase(Locale.US).trim();
            if (low.equals("day") || low.equals("time") || low.contains("am -") || low.contains("pm -")) continue;

            Anchor bestRow = closestAnchor(rowAnchors, l.cy(), (int) (avgRowGap * 0.65f));
            Anchor bestCol = closestAnchor(colAnchors, l.cx(), (int) (avgColGap * 0.65f));
            if (bestRow == null || bestCol == null) continue;

            String cellKey = bestRow.value + "_" + bestCol.value + "_" + bestCol.endMin;
            cells.computeIfAbsent(cellKey, k -> new ArrayList<>()).add(l);
        }

        List<ParsedSlot> slots = new ArrayList<>();
        for (Map.Entry<String, List<OcrLine>> entry : cells.entrySet()) {
            String[] parts = entry.getKey().split("_");
            int dayOrder = Integer.parseInt(parts[0]);
            int startMin = Integer.parseInt(parts[1]);
            int endMin = Integer.parseInt(parts[2]);

            List<OcrLine> cellLines = entry.getValue();
            Collections.sort(cellLines, Comparator.comparingInt(OcrLine::cy).thenComparingInt(OcrLine::cx));

            StringBuilder combined = new StringBuilder();
            for (OcrLine cl : cellLines) {
                if (combined.length() > 0) combined.append('\n');
                combined.append(cl.text);
            }
            String fullText = combined.toString().trim();
            String low = fullText.toLowerCase(Locale.US);
            if (fullText.isEmpty() || low.contains("lunch") || low.equals("l") || low.equals("break")) continue;

            // STRICT: Only emit cells that contain a REAL course code!
            String code = extractCourseCode(fullText);
            if (code.isEmpty()) continue;

            ParsedSlot s = new ParsedSlot();
            s.dayOrder = dayOrder;
            s.startMin = startMin;
            s.endMin = endMin;
            s.courseCode = code;
            s.title = ""; // NEVER invent or pollute title from grid cell leftovers!

            // Extract venue cleanly — prefer parenthesized room (Portal) or BOTTOM-MOST room/location line!
            Matcher mParen = PAREN_ROOM_PATTERN.matcher(fullText);
            if (mParen.find()) {
                String raw = mParen.group(1).replace('O', '0').replace('o', '0');
                s.room = ClassEntry.normalizeRoom(raw);
            } else {
                // Walk from BOTTOM line upward so real venue (e.g. 11410 / CompBlk Ground Floor)
                // ALWAYS beats a misread section code above it (e.g. 25S07 -> 25507)!
                for (int i = cellLines.size() - 1; i >= 0; i--) {
                    String t = cellLines.get(i).text.trim();
                    String tl = t.toLowerCase(Locale.US);
                    if (isLocationLine(tl)) {
                        s.room = t;
                        break;
                    }
                    Matcher mNum = ROOM_NUMBER_PATTERN.matcher(t);
                    if (mNum.find()) {
                        String candidate = mNum.group(1);
                        if (!code.contains(candidate)) {
                            s.room = ClassEntry.normalizeRoom(candidate);
                            break;
                        }
                    }
                }
            }

            // Capture clean section key silently for faculty room isolation (never displayed!)
            for (OcrLine cl : cellLines) {
                if (SECTION_CODE_PATTERN.matcher(cl.text.trim()).matches()) {
                    s.sectionKey = cl.text.trim().toUpperCase(Locale.US);
                    break;
                }
            }

            slots.add(s);
        }
        return slots;
    }

    private static boolean isLocationLine(String low) {
        return low.contains("compblk") || low.contains("floor") || low.contains("block")
                || low.contains("hall") || low.contains("audi");
    }

    private static List<Anchor> findRowAnchors(List<OcrLine> lines, int imgW) {
        Map<Integer, Anchor> found = new LinkedHashMap<>();
        int maxLeftX = (int) (imgW * 0.30f);
        for (OcrLine l : lines) {
            if (l.box.left > maxLeftX) continue;
            int d = parseDayOrder(l.text);
            if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                found.put(d, new Anchor(d, 0, l.cy()));
            }
        }
        if (found.size() < 3) {
            for (OcrLine l : lines) {
                int d = parseDayOrder(l.text);
                if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                    found.put(d, new Anchor(d, 0, l.cy()));
                }
            }
        }
        List<Anchor> list = new ArrayList<>(found.values());
        Collections.sort(list, Comparator.comparingInt(a -> a.pos));
        return list;
    }

    private static int parseDayOrder(String raw) {
        String s = raw.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (s.equals("monday") || s.equals("mon") || s.equals("m0nday") || s.matches("^(do|day order|day)\\s*1$")) return 1;
        if (s.equals("tuesday") || s.equals("tue") || s.equals("tues") || s.equals("thuesday") || s.matches("^(do|day order|day)\\s*2$")) return 2;
        if (s.equals("wednesday") || s.equals("wed") || s.equals("wcdnesday") || s.matches("^(do|day order|day)\\s*3$")) return 3;
        if (s.equals("thursday") || s.equals("thu") || s.equals("thur") || s.equals("thurs") || s.matches("^(do|day order|day)\\s*4$")) return 4;
        if (s.equals("friday") || s.equals("fri") || s.equals("frlday") || s.matches("^(do|day order|day)\\s*5$")) return 5;
        return 0;
    }

    private static List<Anchor> findColAnchors(List<OcrLine> lines, int maxHeaderY, int imgW) {
        List<OcrLine> headerCandidates = new ArrayList<>();
        for (OcrLine l : lines) {
            if (l.cy() <= maxHeaderY && (RANGE_HOUR_PATTERN.matcher(l.text).find() || TIME_HHMM_PATTERN.matcher(l.text).find())) {
                headerCandidates.add(l);
            }
        }
        if (headerCandidates.isEmpty()) return new ArrayList<>();

        Collections.sort(headerCandidates, Comparator.comparingInt(OcrLine::cx));
        List<List<OcrLine>> colGroups = new ArrayList<>();
        int clusterThresh = Math.max(24, imgW / 24);
        for (OcrLine l : headerCandidates) {
            boolean placed = false;
            for (List<OcrLine> g : colGroups) {
                if (Math.abs(g.get(0).cx() - l.cx()) <= clusterThresh) {
                    g.add(l);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                List<OcrLine> g = new ArrayList<>();
                g.add(l);
                colGroups.add(g);
            }
        }

        List<Anchor> anchors = new ArrayList<>();
        for (List<OcrLine> g : colGroups) {
            Collections.sort(g, Comparator.comparingInt(OcrLine::cy));
            StringBuilder sb = new StringBuilder();
            int avgX = 0;
            for (OcrLine l : g) {
                sb.append(l.text).append(' ');
                avgX += l.cx();
            }
            avgX /= g.size();
            int[] range = parseTimeHeaderRange(sb.toString().trim());
            if (range != null) anchors.add(new Anchor(range[0], range[1], avgX));
        }

        Collections.sort(anchors, Comparator.comparingInt(a -> a.pos));
        Map<Integer, Anchor> dedup = new LinkedHashMap<>();
        for (Anchor a : anchors) {
            if (!dedup.containsKey(a.value)) dedup.put(a.value, a);
        }
        return new ArrayList<>(dedup.values());
    }

    private static int[] parseTimeHeaderRange(String raw) {
        Matcher mTime = TIME_HHMM_PATTERN.matcher(raw);
        List<int[]> parsed = new ArrayList<>();
        while (mTime.find()) {
            int h = Integer.parseInt(mTime.group(1));
            int min = Integer.parseInt(mTime.group(2));
            String mer = mTime.group(3);
            if (mer != null) {
                String up = mer.toUpperCase(Locale.US);
                if (up.equals("PM") && h < 12) h += 12;
                if (up.equals("AM") && h == 12) h = 0;
            } else if (h >= 1 && h <= 6) {
                h += 12;
            }
            parsed.add(new int[]{h * 60 + min});
        }
        if (parsed.size() >= 2) {
            int s = parsed.get(0)[0];
            int e = parsed.get(1)[0];
            if (e <= s) e = s + 50;
            return new int[]{s, e};
        }
        if (parsed.size() == 1) {
            int s = parsed.get(0)[0];
            return new int[]{s, s + 50};
        }
        Matcher mRange = RANGE_HOUR_PATTERN.matcher(raw);
        if (mRange.find()) {
            int h1 = Integer.parseInt(mRange.group(1));
            int h2 = Integer.parseInt(mRange.group(2));
            if (h1 < 1 || h1 > 23 || h2 < 1 || h2 > 23) return null;
            if (h1 >= 1 && h1 <= 6) h1 += 12;
            if (h2 >= 1 && h2 <= 7) h2 += 12;
            if (h2 <= h1) h2 = h1 + 1;
            return new int[]{h1 * 60, h2 * 60};
        }
        return null;
    }

    private static Anchor closestAnchor(List<Anchor> anchors, int pos, int maxDist) {
        Anchor best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Anchor a : anchors) {
            int d = Math.abs(a.pos - pos);
            if (d < bestDist && d <= maxDist) {
                bestDist = d;
                best = a;
            }
        }
        return best;
    }

    // ---- Student Portal Registration table extraction (ONLY Course Code -> clean Course Name + Room) ----

    private static Map<String, CourseMeta> extractMetadataTable(List<OcrLine> metaLines, int imgW) {
        Map<String, CourseMeta> map = new HashMap<>();

        int colCodeX = -1, colNameX = -1, colCreditsX = -1, colCatX = -1;
        int colTypeX = -1, colFacultyX = -1, colRoomX = -1, colWaX = -1;
        int headerBandY = -1;

        for (OcrLine l : metaLines) {
            String low = l.text.toLowerCase(Locale.US);
            if (low.contains("course code") || (low.equals("code") && colCodeX < 0)) {
                colCodeX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("course name") || (low.equals("name") && colNameX < 0 && colCodeX >= 0)) {
                colNameX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.equals("course") && colNameX < 0 && colCodeX >= 0 && Math.abs(l.cx() - colCodeX) > imgW / 18) {
                colNameX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("credit")) {
                colCreditsX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("category")) {
                colCatX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("theory or") || low.contains("practical")) {
                colTypeX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("faculty")) {
                colFacultyX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("room")) {
                colRoomX = l.cx();
                headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("whatsapp")) {
                colWaX = l.cx();
            }
        }

        int codeSearchMinX = colCodeX >= 0 ? Math.max(0, colCodeX - imgW / 10) : 0;
        int codeSearchMaxX = colCodeX >= 0 ? colCodeX + imgW / 10 : (int) (imgW * 0.35f);

        List<OcrLine> codeAnchors = new ArrayList<>();
        List<String> anchorCodes = new ArrayList<>();
        for (OcrLine l : metaLines) {
            if (headerBandY > 0 && l.cy() < headerBandY - 4) continue;
            if (l.cx() < codeSearchMinX || l.cx() > codeSearchMaxX) continue;
            String code = extractCourseCode(l.text);
            if (!code.isEmpty()) {
                codeAnchors.add(l);
                anchorCodes.add(code);
            }
        }
        if (codeAnchors.isEmpty()) return map;

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < codeAnchors.size(); i++) order.add(i);
        Collections.sort(order, Comparator.comparingInt(idx -> codeAnchors.get(idx).cy()));

        int avgCodeX = 0;
        for (OcrLine a : codeAnchors) avgCodeX += a.cx();
        avgCodeX /= codeAnchors.size();
        if (colCodeX < 0) colCodeX = avgCodeX;
        if (colNameX < 0) colNameX = colCodeX + (int) (imgW * 0.12f);
        if (colFacultyX < 0) colFacultyX = (int) (imgW * 0.67f);
        if (colRoomX < 0) colRoomX = (int) (imgW * 0.80f);

        int nameLeft = (colCodeX + colNameX) / 2;
        int nameRight;
        if (colCreditsX > colNameX) nameRight = (colNameX + colCreditsX) / 2;
        else if (colCatX > colNameX) nameRight = (colNameX + colCatX) / 2;
        else if (colTypeX > colNameX) nameRight = (colNameX + colTypeX) / 2;
        else nameRight = (colNameX + colFacultyX) / 2;

        int facRight = (colFacultyX + colRoomX) / 2;
        int roomRight = colWaX > colRoomX ? (colRoomX + colWaX) / 2 : colRoomX + (colRoomX - colFacultyX) / 2;

        for (int k = 0; k < order.size(); k++) {
            int curIdx = order.get(k);
            OcrLine anchor = codeAnchors.get(curIdx);
            String code = anchorCodes.get(curIdx);

            int topBound = (k == 0)
                    ? (headerBandY > 0 ? headerBandY : anchor.cy() - 45)
                    : (codeAnchors.get(order.get(k - 1)).cy() + anchor.cy()) / 2;
            int botBound = (k == order.size() - 1)
                    ? anchor.cy() + 160
                    : (anchor.cy() + codeAnchors.get(order.get(k + 1)).cy()) / 2;

            // Per-row Credits digit stop guarantees Course Name NEVER spills into Category!
            int rowNameRight = nameRight;
            for (OcrLine l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                if (t.matches("^[1-6]$") && l.cx() > colCodeX + imgW / 14 && l.cx() < colFacultyX - imgW / 10) {
                    rowNameRight = Math.min(rowNameRight, l.box.left - 4);
                }
            }

            List<OcrLine> nameParts = new ArrayList<>();
            String room = "";

            for (OcrLine l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                int cx = l.cx();

                if (cx >= nameLeft && cx < rowNameRight) {
                    if (!isNoiseLine(t)) {
                        nameParts.add(l);
                    }
                } else if (cx >= facRight && cx <= roomRight) {
                    if (t.matches("^[A-Za-z0-9]{1,8}$")) {
                        room = ClassEntry.normalizeRoom(t.replace('O', '0').replace('o', '0'));
                    }
                }
            }

            CourseMeta meta = new CourseMeta();
            meta.code = code;
            meta.title = sanitizeCourseTitle(joinLines(nameParts));
            meta.room = room;
            map.put(code, meta);
        }
        return map;
    }

    private static String joinLines(List<OcrLine> lines) {
        Collections.sort(lines, Comparator.comparingInt(OcrLine::cy).thenComparingInt(OcrLine::cx));
        StringBuilder sb = new StringBuilder();
        for (OcrLine l : lines) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(l.text.trim());
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    // ---- Smart Multi-Image Merge ----

    private static List<ClassEntry> mergeResults(List<ImageResult> results, boolean isFaculty) {
        Map<String, CourseMeta> allMeta = new HashMap<>();
        List<ParsedSlot> personalSlots = new ArrayList<>();
        List<ParsedSlot> sectionSlots = new ArrayList<>();
        boolean detectedFaculty = isFaculty;

        for (ImageResult r : results) {
            if (r.isFacultySheet) detectedFaculty = true;
            for (Map.Entry<String, CourseMeta> e : r.metadata.entrySet()) {
                CourseMeta existing = allMeta.get(e.getKey());
                if (existing == null) {
                    allMeta.put(e.getKey(), e.getValue());
                } else {
                    if (existing.title.isEmpty()) existing.title = e.getValue().title;
                    if (existing.room.isEmpty()) existing.room = e.getValue().room;
                }
            }
            if (r.isPersonalPortal) personalSlots.addAll(r.slots);
            else sectionSlots.addAll(r.slots);
        }

        List<ParsedSlot> baseSlots;
        if (!detectedFaculty && !personalSlots.isEmpty()) {
            // Student: Portal sheet defines exact occupied slots; Section sheet fills missing rooms only!
            baseSlots = personalSlots;
            for (ParsedSlot p : baseSlots) {
                if (p.room.isEmpty()) {
                    for (ParsedSlot sec : sectionSlots) {
                        if (sec.dayOrder == p.dayOrder && sec.startHour() == p.startHour()
                                && p.courseCode.equalsIgnoreCase(sec.courseCode) && !sec.room.isEmpty()) {
                            p.room = sec.room;
                            break;
                        }
                    }
                }
            }
        } else if (!sectionSlots.isEmpty()) {
            baseSlots = sectionSlots;
        } else {
            baseSlots = personalSlots;
        }

        // Student ONLY: fill sanitized Course Name (+ fallback room) from bottom Registration table
        if (!detectedFaculty) {
            for (ParsedSlot s : baseSlots) {
                CourseMeta meta = allMeta.get(s.courseCode.toUpperCase(Locale.US));
                if (meta != null) {
                    if (!meta.title.isEmpty()) s.title = sanitizeCourseTitle(meta.title);
                    if (s.room.isEmpty() && !meta.room.isEmpty()) s.room = meta.room;
                }
            }
        }

        // Propagate known venue to empty-venue weekly slots (isolated per section for faculty!)
        Map<String, String> knownRoomByKey = new HashMap<>();
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty() && !s.room.isEmpty()) {
                String rKey = detectedFaculty
                        ? s.courseCode.toUpperCase(Locale.US) + "|" + s.sectionKey
                        : s.courseCode.toUpperCase(Locale.US);
                if (!knownRoomByKey.containsKey(rKey)) knownRoomByKey.put(rKey, s.room);
            }
        }
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty() && s.room.isEmpty()) {
                String rKey = detectedFaculty
                        ? s.courseCode.toUpperCase(Locale.US) + "|" + s.sectionKey
                        : s.courseCode.toUpperCase(Locale.US);
                String known = knownRoomByKey.get(rKey);
                if (known != null && !known.isEmpty()) s.room = known;
            }
        }

        // Final strict build & dedup
        Map<String, ClassEntry> dedup = new LinkedHashMap<>();
        Map<String, String> colorMap = new HashMap<>();
        int colorIdx = 0;

        Collections.sort(baseSlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                .thenComparingInt(a -> a.startMin));

        for (ParsedSlot s : baseSlots) {
            String code = s.courseCode.trim().toUpperCase(Locale.US);
            if (code.isEmpty()) continue;

            // Final sanitizer gate — zero junk guaranteed!
            String cleanTitle = detectedFaculty ? "" : sanitizeCourseTitle(s.title);
            String color = colorMap.get(code);
            if (color == null) {
                color = PALETTE[colorIdx % PALETTE.length];
                colorIdx++;
                colorMap.put(code, color);
            }
            String dedupKey = s.dayOrder + "_" + s.startHour() + "_" + code;
            if (!dedup.containsKey(dedupKey)) {
                dedup.put(dedupKey, new ClassEntry(
                        s.dayOrder, s.startMin, s.endMin,
                        code, cleanTitle,
                        detectedFaculty ? s.sectionKey : "",
                        s.room, false, color
                ));
            }
        }

        return new ArrayList<>(dedup.values());
    }

    // ---- Crisp bitmap loader: EXIF rotation + exact-ratio scale + subtle contrast boost ----

    private static Bitmap loadBitmap(Context ctx, Uri uri, int targetMaxSide) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int origMax = Math.max(bounds.outWidth, bounds.outHeight);
        int sample = 1;
        while (origMax / (sample * 2) >= targetMaxSide) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap raw;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            raw = BitmapFactory.decodeStream(is, null, opts);
        }
        if (raw == null) return null;

        int rotDeg = 0;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is != null) {
                ExifInterface exif = new ExifInterface(is);
                int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (orientation == ExifInterface.ORIENTATION_ROTATE_90) rotDeg = 90;
                else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) rotDeg = 180;
                else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) rotDeg = 270;
            }
        } catch (Exception ignored) {}

        Bitmap oriented = raw;
        if (rotDeg != 0) {
            Matrix m = new Matrix();
            m.postRotate(rotDeg);
            oriented = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), m, true);
            if (oriented != raw) raw.recycle();
        }

        int w = oriented.getWidth(), h = oriented.getHeight();
        int maxDim = Math.max(w, h);
        Bitmap scaled = oriented;
        if (maxDim > targetMaxSide) {
            float scale = (float) targetMaxSide / (float) maxDim;
            scaled = Bitmap.createScaledBitmap(oriented, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
            if (scaled != oriented) oriented.recycle();
        }

        Bitmap enhanced = Bitmap.createBitmap(scaled.getWidth(), scaled.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(enhanced);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float c = 1.18f;
        float t = (-0.5f * c + 0.5f) * 255f;
        ColorMatrix cm = new ColorMatrix(new float[]{
                c, 0, 0, 0, t,
                0, c, 0, 0, t,
                0, 0, c, 0, t,
                0, 0, 0, 1, 0
        });
        paint.setColorFilter(new ColorMatrixColorFilter(cm));
        canvas.drawBitmap(scaled, 0, 0, paint);
        scaled.recycle();
        return enhanced;
    }
}
