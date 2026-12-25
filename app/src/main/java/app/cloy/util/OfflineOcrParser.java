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
 *
 * v2.1 Upgrades:
 *  - Uses word-level Text.Element boxes inside timetable grids & time headers so adjacent
 *    periods ("3-4" & "4-5", or back-to-back CSE207 & CSE207) NEVER merge and vanish!
 *  - Uniform Column & Row Solver: computes median column/row spacing, interpolates any missed
 *    middle column/row, and extrapolates missing last column (e.g. 4-5) or row (Friday).
 *  - Exact midpoint cell boundaries (every word belongs to EXACTLY one cell).
 *  - Keeps strict v2.0 allowlist: ONLY Course Code (+ clean Student Course Name), AM/PM timing, Venue.
 */
public final class OfflineOcrParser {
    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile("\\b(?:(\\d{2,3})[-.\\s]?)?([A-Z]{2,4})[-.\\s]?([0-9OIlSB]{3,4})([A-Z]?)\\b");
    private static final Pattern PAREN_ROOM_PATTERN =
            Pattern.compile("\\(\\s*([A-Za-z0-9]{1,8})\\s*\\)");
    private static final Pattern ROOM_NUMBER_PATTERN =
            Pattern.compile("\\b(\\d{4,5}[A-Z]?)\\b");
    private static final Pattern SECTION_CODE_PATTERN =
            Pattern.compile("^(\\d{2}[A-Z]{1,3}\\d{2,3}[A-Z]?|S\\d{1,2}|RACS\\s*\\d{0,2}|CBCS\\b.*|SEC(TION)?\\s*[-:]?\\s*[A-Z0-9]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RANGE_HOUR_PATTERN =
            Pattern.compile("(\\d{1,2})\\s*[-–—]\\s*(\\d{1,2})");
    private static final Pattern TIME_HHMM_PATTERN =
            Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?", Pattern.CASE_INSENSITIVE);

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

    private static class OcrToken {
        final String text;
        final Rect box;
        OcrToken(String text, Rect box) {
            this.text = text.trim();
            this.box = box;
        }
        int cx() { return box.centerX(); }
        int cy() { return box.centerY(); }
    }

    private static class Anchor {
        final int value;    // dayOrder (1..5) for row, startMin for col
        final int endMin;   // only for col
        final int pos;      // cy for row, cx for col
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
        String title = "";
        String sectionKey = "";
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
                Bitmap bmp = loadBitmap(ctx, uri, 2600);
                if (bmp == null) continue;
                try {
                    InputImage image = InputImage.fromBitmap(bmp, 0);
                    Text ocr = Tasks.await(recognizer.process(image), 30, TimeUnit.SECONDS);
                    List<OcrToken> lines = flattenLines(ocr);
                    List<OcrToken> words = flattenWords(ocr);
                    if (!lines.isEmpty()) {
                        results.add(analyzeImage(lines, words, bmp.getWidth(), bmp.getHeight()));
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

    private static List<OcrToken> flattenLines(Text ocr) {
        List<OcrToken> out = new ArrayList<>();
        for (Text.TextBlock block : ocr.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect r = line.getBoundingBox();
                String t = line.getText();
                if (r != null && t != null && !t.trim().isEmpty()) {
                    out.add(new OcrToken(t, r));
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
        return out;
    }

    private static List<OcrToken> flattenWords(Text ocr) {
        List<OcrToken> out = new ArrayList<>();
        for (Text.TextBlock block : ocr.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                List<Text.Element> elems = line.getElements();
                if (elems.isEmpty()) {
                    Rect r = line.getBoundingBox();
                    String t = line.getText();
                    if (r != null && t != null && !t.trim().isEmpty()) out.add(new OcrToken(t, r));
                } else {
                    for (Text.Element el : elems) {
                        Rect r = el.getBoundingBox();
                        String t = el.getText();
                        if (r != null && t != null && !t.trim().isEmpty()) {
                            out.add(new OcrToken(t, r));
                        }
                    }
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
        return out;
    }

    // ---- Course code extraction ----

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

    // ---- Strict Course Name sanitizer ----

    private static boolean isNoiseLine(String raw) {
        if (raw == null) return true;
        String t = raw.trim();
        if (t.isEmpty()) return true;
        String low = t.toLowerCase(Locale.US).replaceAll("\\s+", " ");
        if (t.length() < 2) return true;
        if (t.matches("^[0-9\\s.,:/()\\-–—_]+$")) return true;
        if (t.matches(".*\\d{4,5}.*")) return true;
        if (!extractCourseCode(t).isEmpty()) return true;
        if (SECTION_CODE_PATTERN.matcher(t).matches()) return true;
        for (String exact : NOISE_EXACT_WORDS) if (low.equals(exact)) return true;
        for (String frag : NOISE_FRAGMENTS) if (low.contains(frag)) return true;
        return false;
    }

    private static String sanitizeCourseTitle(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^[^A-Za-z]+|[^A-Za-z)]+$", "").trim();
        if (s.length() < 3) return "";
        String low = s.toLowerCase(Locale.US);
        for (String frag : NOISE_FRAGMENTS) if (low.contains(frag)) return "";
        for (String exact : NOISE_EXACT_WORDS) if (low.equals(exact)) return "";
        int letters = 0, digits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) letters++;
            else if (Character.isDigit(c)) digits++;
        }
        if (letters < 3 || digits > 2) return "";
        return s;
    }

    // ---- Per-image classification & partitioning ----

    private static ImageResult analyzeImage(List<OcrToken> lines, List<OcrToken> words, int imgW, int imgH) {
        ImageResult res = new ImageResult();

        List<Anchor> initialRows = findRowAnchors(words, lines, imgW);
        int lastGridRowY = initialRows.isEmpty() ? -1 : initialRows.get(initialRows.size() - 1).pos;

        int parenRoomHits = 0;
        Map<Integer, List<OcrToken>> headerRowCandidates = new LinkedHashMap<>();
        int rowBucket = Math.max(24, imgH / 40);

        for (OcrToken l : lines) {
            String low = l.text.toLowerCase(Locale.US);
            if (PAREN_ROOM_PATTERN.matcher(l.text).find() && !extractCourseCode(l.text).isEmpty()) {
                parenRoomHits++;
            }
            if (low.contains("registration details")) res.isPersonalPortal = true;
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
        if (parenRoomHits >= 3) res.isPersonalPortal = true;

        int tableHeaderY = Integer.MAX_VALUE;
        for (List<OcrToken> group : headerRowCandidates.values()) {
            if (group.size() >= 2) {
                int minTop = Integer.MAX_VALUE;
                for (OcrToken gl : group) minTop = Math.min(minTop, gl.box.top);
                if (minTop < tableHeaderY) tableHeaderY = minTop;
                res.isPersonalPortal = true;
            }
        }

        if (tableHeaderY == Integer.MAX_VALUE && lastGridRowY > 0 && !res.isFacultySheet) {
            int belowCodeHits = 0;
            int firstBelowY = Integer.MAX_VALUE;
            for (OcrToken l : lines) {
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

        List<OcrToken> gridWords = new ArrayList<>();
        List<OcrToken> gridLines = new ArrayList<>();
        List<OcrToken> metaLines = new ArrayList<>();
        for (OcrToken l : lines) {
            if (l.box.top >= tableHeaderY - 12) metaLines.add(l);
            else gridLines.add(l);
        }
        for (OcrToken w : words) {
            if (w.box.top < tableHeaderY - 12) gridWords.add(w);
        }

        if (!metaLines.isEmpty() && !res.isFacultySheet) {
            res.metadata = extractMetadataTable(metaLines, imgW);
        }
        res.slots = extractGrid(gridWords, gridLines, tableHeaderY, imgW, imgH);
        return res;
    }

    // ---- Uniform Word-Level Grid Solver (zero missing last/middle periods, zero duplicates) ----

    private static List<ParsedSlot> extractGrid(List<OcrToken> words, List<OcrToken> lines,
                                                int tableHeaderY, int imgW, int imgH) {
        List<Anchor> rawRows = findRowAnchors(words, lines, imgW);
        if (rawRows.isEmpty()) return new ArrayList<>();

        int rowStep = computeMedianStep(rawRows, Math.max(48, imgH / 9));
        List<Anchor> rows = completeRows(rawRows, rowStep, words, tableHeaderY, imgH);

        int firstRowY = rows.get(0).pos;
        int gridTop = firstRowY - (int) (rowStep * 0.55f);
        int lastRowBottom = rows.get(rows.size() - 1).pos + (int) (rowStep * 0.85f);
        int gridBottom = tableHeaderY < Integer.MAX_VALUE ? Math.min(lastRowBottom, tableHeaderY - 6) : lastRowBottom;

        // Detect time column headers using WORD-LEVEL boxes first so "3-4" and "4-5" never fuse!
        List<Anchor> rawCols = findColAnchors(words, gridTop + (int) (rowStep * 0.15f), imgW);
        if (rawCols.size() < 3) {
            rawCols = findColAnchors(lines, gridTop + (int) (rowStep * 0.15f), imgW);
        }
        if (rawCols.isEmpty()) {
            rawCols = findColAnchors(words, firstRowY + 10, imgW);
        }
        if (rawCols.isEmpty()) return new ArrayList<>();

        // Infer uniform period duration (50 min on Portal, 60 min on Section/Faculty)
        int defaultDur = inferDefaultDuration(rawCols);
        int colStep = computeMedianColStep(rawCols, Math.max(60, imgW / 12));

        // Interpolate missing middle columns AND extrapolate missing right-most columns (like 4-5!)
        List<Anchor> cols = completeCols(rawCols, colStep, defaultDur, words, gridTop, gridBottom, imgW);

        // Build exact midpoint boundaries so EVERY word belongs to EXACTLY ONE cell
        int[] rowBounds = buildMidpointBounds(rows, gridTop - (int) (rowStep * 0.15f), gridBottom);
        int[] colBounds = buildMidpointBounds(cols,
                cols.get(0).pos - (int) (colStep * 0.55f),
                Math.min(imgW, cols.get(cols.size() - 1).pos + (int) (colStep * 0.65f)));

        // Assign every WORD token inside the grid to its single exact (row, col) cell
        Map<String, List<OcrToken>> cellWords = new LinkedHashMap<>();
        for (OcrToken w : words) {
            int wy = w.cy(), wx = w.cx();
            if (wy < rowBounds[0] || wy > rowBounds[rows.size()]) continue;
            if (wx < colBounds[0] || wx > colBounds[cols.size()]) continue;

            if (parseDayOrder(w.text) > 0) continue;
            String low = w.text.toLowerCase(Locale.US).trim();
            if (low.equals("day") || low.equals("time")) continue;
            // Skip time header row itself (above row 0 top boundary)
            if (wy < rows.get(0).pos - (int) (rowStep * 0.45f)
                    && (TIME_HHMM_PATTERN.matcher(w.text).find() || RANGE_HOUR_PATTERN.matcher(w.text).find()
                    || low.equals("am") || low.equals("pm") || low.equals("-"))) {
                continue;
            }

            int rIdx = findBucket(rowBounds, wy);
            int cIdx = findBucket(colBounds, wx);
            if (rIdx < 0 || cIdx < 0) continue;

            Anchor row = rows.get(rIdx);
            Anchor col = cols.get(cIdx);
            String cellKey = row.value + "_" + col.value + "_" + col.endMin;
            cellWords.computeIfAbsent(cellKey, k -> new ArrayList<>()).add(w);
        }

        List<ParsedSlot> slots = new ArrayList<>();
        for (Map.Entry<String, List<OcrToken>> entry : cellWords.entrySet()) {
            String[] parts = entry.getKey().split("_");
            int dayOrder = Integer.parseInt(parts[0]);
            int startMin = Integer.parseInt(parts[1]);
            int endMin = Integer.parseInt(parts[2]);

            // Rebuild ordered visual lines within this single cell from its words
            List<String> cellLineTexts = groupWordsIntoLines(entry.getValue());
            StringBuilder combined = new StringBuilder();
            for (String lt : cellLineTexts) {
                if (combined.length() > 0) combined.append('\n');
                combined.append(lt);
            }
            String fullText = combined.toString().trim();
            String low = fullText.toLowerCase(Locale.US);
            if (fullText.isEmpty() || low.contains("lunch") || low.equals("l") || low.equals("break")) continue;

            String code = extractCourseCode(fullText);
            if (code.isEmpty()) continue;

            ParsedSlot s = new ParsedSlot();
            s.dayOrder = dayOrder;
            s.startMin = startMin;
            s.endMin = endMin;
            s.courseCode = code;
            s.title = ""; // STRICT: never fill from grid cells!

            Matcher mParen = PAREN_ROOM_PATTERN.matcher(fullText);
            if (mParen.find()) {
                String raw = mParen.group(1).replace('O', '0').replace('o', '0');
                s.room = ClassEntry.normalizeRoom(raw);
            } else {
                // Walk BOTTOM-UP so real venue always beats a misread section code above it!
                for (int i = cellLineTexts.size() - 1; i >= 0; i--) {
                    String t = cellLineTexts.get(i).trim();
                    if (isLocationLine(t.toLowerCase(Locale.US))) {
                        s.room = t;
                        break;
                    }
                    Matcher mNum = ROOM_NUMBER_PATTERN.matcher(t);
                    while (mNum.find()) {
                        String candidate = mNum.group(1);
                        if (!code.contains(candidate)) {
                            s.room = ClassEntry.normalizeRoom(candidate);
                            break;
                        }
                    }
                    if (!s.room.isEmpty()) break;
                }
            }

            for (String lt : cellLineTexts) {
                if (SECTION_CODE_PATTERN.matcher(lt.trim()).matches()) {
                    s.sectionKey = lt.trim().toUpperCase(Locale.US);
                    break;
                }
            }

            slots.add(s);
        }
        return slots;
    }

    private static List<String> groupWordsIntoLines(List<OcrToken> words) {
        if (words.isEmpty()) return new ArrayList<>();
        Collections.sort(words, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
        List<List<OcrToken>> groups = new ArrayList<>();
        for (OcrToken w : words) {
            int h = Math.max(10, w.box.height());
            boolean added = false;
            for (List<OcrToken> g : groups) {
                if (Math.abs(g.get(0).cy() - w.cy()) <= h * 0.65f) {
                    g.add(w);
                    added = true;
                    break;
                }
            }
            if (!added) {
                List<OcrToken> g = new ArrayList<>();
                g.add(w);
                groups.add(g);
            }
        }
        List<String> out = new ArrayList<>();
        for (List<OcrToken> g : groups) {
            Collections.sort(g, Comparator.comparingInt(OcrToken::cx));
            StringBuilder sb = new StringBuilder();
            for (OcrToken w : g) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(w.text);
            }
            out.add(sb.toString().trim());
        }
        return out;
    }

    private static int[] buildMidpointBounds(List<Anchor> anchors, int startEdge, int endEdge) {
        int n = anchors.size();
        int[] b = new int[n + 1];
        b[0] = startEdge;
        for (int i = 1; i < n; i++) {
            b[i] = (anchors.get(i - 1).pos + anchors.get(i).pos) / 2;
        }
        b[n] = endEdge;
        return b;
    }

    private static int findBucket(int[] bounds, int coord) {
        for (int i = 0; i < bounds.length - 1; i++) {
            if (coord >= bounds[i] && coord < bounds[i + 1]) return i;
        }
        return -1;
    }

    private static int computeMedianStep(List<Anchor> sorted, int fallback) {
        if (sorted.size() < 2) return fallback;
        List<Integer> steps = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            int dOrder = sorted.get(i).value - sorted.get(i - 1).value;
            int dy = sorted.get(i).pos - sorted.get(i - 1).pos;
            if (dOrder > 0 && dy > 20) steps.add(dy / dOrder);
        }
        if (steps.isEmpty()) return fallback;
        Collections.sort(steps);
        return steps.get(steps.size() / 2);
    }

    private static int computeMedianColStep(List<Anchor> sorted, int fallback) {
        if (sorted.size() < 2) return fallback;
        List<Integer> steps = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            int dHours = Math.max(1, Math.round((sorted.get(i).value - sorted.get(i - 1).value) / 60f));
            int dx = sorted.get(i).pos - sorted.get(i - 1).pos;
            if (dx > 20 && dHours >= 1 && dHours <= 4) steps.add(dx / dHours);
        }
        if (steps.isEmpty()) return fallback;
        Collections.sort(steps);
        return steps.get(steps.size() / 2);
    }

    private static int inferDefaultDuration(List<Anchor> cols) {
        for (Anchor c : cols) {
            int d = c.endMin - c.value;
            if (d == 50 || d == 45 || d == 55 || d == 60) return d;
        }
        return 60;
    }

    /** Fills any missing Day Order rows (1..5) using median row spacing! */
    private static List<Anchor> completeRows(List<Anchor> found, int rowStep,
                                             List<OcrToken> words, int tableHeaderY, int imgH) {
        Map<Integer, Anchor> byDay = new HashMap<>();
        for (Anchor a : found) byDay.put(a.value, a);

        Anchor first = found.get(0);
        int baseDay = first.value;
        int baseY = first.pos;

        List<Anchor> out = new ArrayList<>();
        int maxAllowedY = tableHeaderY < Integer.MAX_VALUE ? tableHeaderY - 12 : imgH;

        for (int d = 1; d <= 5; d++) {
            if (byDay.containsKey(d)) {
                out.add(byDay.get(d));
            } else {
                int estY = baseY + (d - baseDay) * rowStep;
                if (estY < 0 || estY > maxAllowedY) continue;
                // Only synthesize if there is actually text inside that vertical band (or it's sandwiched between found days)
                boolean hasText = false;
                for (OcrToken w : words) {
                    if (Math.abs(w.cy() - estY) <= rowStep * 0.45f) {
                        hasText = true;
                        break;
                    }
                }
                if (hasText || (d > found.get(0).value && d < found.get(found.size() - 1).value)) {
                    out.add(new Anchor(d, 0, estY));
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(a -> a.pos));
        return out;
    }

    /** Interpolates missed middle columns AND extrapolates missing rightmost/leftmost columns (like 4-5)! */
    private static List<Anchor> completeCols(List<Anchor> found, int colStep, int defaultDur,
                                             List<OcrToken> words, int gridTop, int gridBottom, int imgW) {
        Map<Integer, Anchor> byHour = new LinkedHashMap<>();
        for (Anchor c : found) byHour.put(c.value / 60, c);

        int minHour = found.get(0).value / 60;
        int maxHour = found.get(found.size() - 1).value / 60;
        int minPos = found.get(0).pos;
        int maxPos = found.get(found.size() - 1).pos;

        // Interpolate any missing middle hours
        for (int i = 1; i < found.size(); i++) {
            Anchor prev = found.get(i - 1);
            Anchor next = found.get(i);
            int ph = prev.value / 60;
            int nh = next.value / 60;
            int gapHours = nh - ph;
            if (gapHours >= 2 && gapHours <= 5) {
                for (int h = ph + 1; h < nh; h++) {
                    if (!byHour.containsKey(h)) {
                        float frac = (float) (h - ph) / (float) gapHours;
                        int estX = Math.round(prev.pos + frac * (next.pos - prev.pos));
                        byHour.put(h, new Anchor(h * 60, h * 60 + defaultDur, estX));
                    }
                }
            }
        }

        // Extrapolate rightmost missing columns (e.g. 4-5, 5-6) if ANY word box exists there!
        int curMaxH = maxHour;
        int curMaxX = maxPos;
        while (curMaxH < 19 && curMaxX + colStep * 0.5f < imgW) {
            int nextH = curMaxH + 1;
            int nextX = curMaxX + colStep;
            boolean hasGridWord = false;
            for (OcrToken w : words) {
                if (w.cy() < gridTop || w.cy() > gridBottom) continue;
                if (Math.abs(w.cx() - nextX) <= colStep * 0.55f && !extractCourseCode(w.text).isEmpty()) {
                    hasGridWord = true;
                    break;
                }
            }
            if (hasGridWord) {
                byHour.put(nextH, new Anchor(nextH * 60, nextH * 60 + defaultDur, nextX));
                curMaxH = nextH;
                curMaxX = nextX;
            } else {
                break;
            }
        }

        // Extrapolate 1 column to the left if needed (e.g. missed 9-10 header)
        if (minHour > 7 && minPos - colStep > imgW * 0.08f) {
            int prevH = minHour - 1;
            int prevX = minPos - colStep;
            boolean hasGridWord = false;
            for (OcrToken w : words) {
                if (w.cy() < gridTop || w.cy() > gridBottom) continue;
                if (Math.abs(w.cx() - prevX) <= colStep * 0.55f && !extractCourseCode(w.text).isEmpty()) {
                    hasGridWord = true;
                    break;
                }
            }
            if (hasGridWord) {
                byHour.put(prevH, new Anchor(prevH * 60, prevH * 60 + defaultDur, prevX));
            }
        }

        List<Anchor> out = new ArrayList<>(byHour.values());
        Collections.sort(out, Comparator.comparingInt(a -> a.pos));
        return out;
    }

    private static boolean isLocationLine(String low) {
        return low.contains("compblk") || low.contains("floor") || low.contains("block")
                || low.contains("hall") || low.contains("audi");
    }

    private static List<Anchor> findRowAnchors(List<OcrToken> words, List<OcrToken> lines, int imgW) {
        Map<Integer, Anchor> found = new LinkedHashMap<>();
        int maxLeftX = (int) (imgW * 0.30f);

        for (OcrToken l : lines) {
            if (l.box.left > maxLeftX) continue;
            int d = parseDayOrder(l.text);
            if (d >= 1 && d <= 5 && !found.containsKey(d)) found.put(d, new Anchor(d, 0, l.cy()));
        }
        if (found.size() < 5) {
            for (OcrToken w : words) {
                if (w.box.left > maxLeftX) continue;
                int d = parseDayOrder(w.text);
                if (d >= 1 && d <= 5 && !found.containsKey(d)) found.put(d, new Anchor(d, 0, w.cy()));
            }
        }
        List<Anchor> list = new ArrayList<>(found.values());
        Collections.sort(list, Comparator.comparingInt(a -> a.pos));
        return list;
    }

    /** Fuzzy Day/Day Order matcher so slight OCR typos never drop a whole row like Friday! */
    private static int parseDayOrder(String raw) {
        String s = raw.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (s.matches("^(do|day order|day)\\s*1$")) return 1;
        if (s.matches("^(do|day order|day)\\s*2$")) return 2;
        if (s.matches("^(do|day order|day)\\s*3$")) return 3;
        if (s.matches("^(do|day order|day)\\s*4$")) return 4;
        if (s.matches("^(do|day order|day)\\s*5$")) return 5;
        if (s.equals("mon") || s.equals("monday") || s.startsWith("mond") || s.equals("m0nday")) return 1;
        if (s.equals("tue") || s.equals("tues") || s.equals("tuesday") || s.startsWith("tuesd") || s.equals("thuesday")) return 2;
        if (s.equals("wed") || s.equals("wednesday") || s.startsWith("wedn") || s.startsWith("wcdn")) return 3;
        if (s.equals("thu") || s.equals("thur") || s.equals("thurs") || s.equals("thursday") || s.startsWith("thurs")) return 4;
        if (s.equals("fri") || s.equals("friday") || s.startsWith("frid") || s.equals("frlday") || s.equals("fnday") || s.equals("frday")) return 5;
        return 0;
    }

    /** Finds ALL time column anchors — extracts EVERY match per token (never just the first!). */
    private static List<Anchor> findColAnchors(List<OcrToken> tokens, int maxHeaderY, int imgW) {
        List<OcrToken> headerCandidates = new ArrayList<>();
        for (OcrToken t : tokens) {
            if (t.cy() <= maxHeaderY && (RANGE_HOUR_PATTERN.matcher(t.text).find() || TIME_HHMM_PATTERN.matcher(t.text).find())) {
                headerCandidates.add(t);
            }
        }
        if (headerCandidates.isEmpty()) return new ArrayList<>();

        Collections.sort(headerCandidates, Comparator.comparingInt(OcrToken::cx));
        List<List<OcrToken>> colGroups = new ArrayList<>();
        int clusterThresh = Math.max(22, imgW / 26);

        for (OcrToken t : headerCandidates) {
            boolean placed = false;
            for (List<OcrToken> g : colGroups) {
                if (Math.abs(g.get(0).cx() - t.cx()) <= clusterThresh) {
                    g.add(t);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                List<OcrToken> g = new ArrayList<>();
                g.add(t);
                colGroups.add(g);
            }
        }

        List<Anchor> anchors = new ArrayList<>();
        for (List<OcrToken> g : colGroups) {
            Collections.sort(g, Comparator.comparingInt(OcrToken::cy));
            StringBuilder sb = new StringBuilder();
            int avgX = 0;
            for (OcrToken l : g) {
                sb.append(l.text).append(' ');
                avgX += l.cx();
            }
            avgX /= g.size();
            String merged = sb.toString().trim();

            // First try parsing all HH:mm pairs (Portal style)
            List<int[]> multiRanges = parseAllTimeRanges(merged);
            if (!multiRanges.isEmpty()) {
                for (int rIdx = 0; rIdx < multiRanges.size(); rIdx++) {
                    int[] range = multiRanges.get(rIdx);
                    // Spread slightly if a single line ever held 2 adjacent headers
                    int estX = multiRanges.size() == 1 ? avgX
                            : g.get(0).box.left + (int) ((rIdx + 0.5f) * g.get(0).box.width() / multiRanges.size());
                    anchors.add(new Anchor(range[0], range[1], estX));
                }
            }
        }

        // Deduplicate by start hour keeping exact column order
        Collections.sort(anchors, Comparator.comparingInt(a -> a.pos));
        Map<Integer, Anchor> dedup = new LinkedHashMap<>();
        for (Anchor a : anchors) {
            int hourKey = a.value / 60;
            if (!dedup.containsKey(hourKey)) dedup.put(hourKey, a);
        }
        return new ArrayList<>(dedup.values());
    }

    private static List<int[]> parseAllTimeRanges(String raw) {
        List<int[]> out = new ArrayList<>();

        Matcher mTime = TIME_HHMM_PATTERN.matcher(raw);
        List<Integer> times = new ArrayList<>();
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
            times.add(h * 60 + min);
        }
        if (times.size() >= 2) {
            for (int i = 0; i + 1 < times.size(); i += 2) {
                int s = times.get(i), e = times.get(i + 1);
                if (e <= s) e = s + 50;
                out.add(new int[]{s, e});
            }
            if (!out.isEmpty()) return out;
        }
        if (times.size() == 1) {
            int s = times.get(0);
            out.add(new int[]{s, s + 50});
            return out;
        }

        Matcher mRange = RANGE_HOUR_PATTERN.matcher(raw);
        while (mRange.find()) {
            int h1 = Integer.parseInt(mRange.group(1));
            int h2 = Integer.parseInt(mRange.group(2));
            if (h1 < 1 || h1 > 23 || h2 < 1 || h2 > 23) continue;
            if (h1 >= 1 && h1 <= 6) h1 += 12;
            if (h2 >= 1 && h2 <= 7) h2 += 12;
            if (h2 <= h1) h2 = h1 + 1;
            out.add(new int[]{h1 * 60, h2 * 60});
        }
        return out;
    }

    // ---- Student Portal Registration table extraction ----

    private static Map<String, CourseMeta> extractMetadataTable(List<OcrToken> metaLines, int imgW) {
        Map<String, CourseMeta> map = new HashMap<>();

        int colCodeX = -1, colNameX = -1, colCreditsX = -1, colCatX = -1;
        int colTypeX = -1, colFacultyX = -1, colRoomX = -1, colWaX = -1;
        int headerBandY = -1;

        for (OcrToken l : metaLines) {
            String low = l.text.toLowerCase(Locale.US);
            if (low.contains("course code") || (low.equals("code") && colCodeX < 0)) {
                colCodeX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("course name") || (low.equals("name") && colNameX < 0 && colCodeX >= 0)) {
                colNameX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.equals("course") && colNameX < 0 && colCodeX >= 0 && Math.abs(l.cx() - colCodeX) > imgW / 18) {
                colNameX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("credit")) {
                colCreditsX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("category")) {
                colCatX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("theory or") || low.contains("practical")) {
                colTypeX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("faculty")) {
                colFacultyX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("room")) {
                colRoomX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
            } else if (low.contains("whatsapp")) {
                colWaX = l.cx();
            }
        }

        int codeSearchMinX = colCodeX >= 0 ? Math.max(0, colCodeX - imgW / 10) : 0;
        int codeSearchMaxX = colCodeX >= 0 ? colCodeX + imgW / 10 : (int) (imgW * 0.35f);

        List<OcrToken> codeAnchors = new ArrayList<>();
        List<String> anchorCodes = new ArrayList<>();
        for (OcrToken l : metaLines) {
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
        for (OcrToken a : codeAnchors) avgCodeX += a.cx();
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
            OcrToken anchor = codeAnchors.get(curIdx);
            String code = anchorCodes.get(curIdx);

            int topBound = (k == 0)
                    ? (headerBandY > 0 ? headerBandY : anchor.cy() - 45)
                    : (codeAnchors.get(order.get(k - 1)).cy() + anchor.cy()) / 2;
            int botBound = (k == order.size() - 1)
                    ? anchor.cy() + 160
                    : (anchor.cy() + codeAnchors.get(order.get(k + 1)).cy()) / 2;

            int rowNameRight = nameRight;
            for (OcrToken l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                if (t.matches("^[1-6]$") && l.cx() > colCodeX + imgW / 14 && l.cx() < colFacultyX - imgW / 10) {
                    rowNameRight = Math.min(rowNameRight, l.box.left - 4);
                }
            }

            List<OcrToken> nameParts = new ArrayList<>();
            String room = "";
            for (OcrToken l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                int cx = l.cx();
                if (cx >= nameLeft && cx < rowNameRight) {
                    if (!isNoiseLine(t)) nameParts.add(l);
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

    private static String joinLines(List<OcrToken> lines) {
        Collections.sort(lines, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
        StringBuilder sb = new StringBuilder();
        for (OcrToken l : lines) {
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
                if (existing == null) allMeta.put(e.getKey(), e.getValue());
                else {
                    if (existing.title.isEmpty()) existing.title = e.getValue().title;
                    if (existing.room.isEmpty()) existing.room = e.getValue().room;
                }
            }
            if (r.isPersonalPortal) personalSlots.addAll(r.slots);
            else sectionSlots.addAll(r.slots);
        }

        List<ParsedSlot> baseSlots;
        if (!detectedFaculty && !personalSlots.isEmpty()) {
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

        if (!detectedFaculty) {
            for (ParsedSlot s : baseSlots) {
                CourseMeta meta = allMeta.get(s.courseCode.toUpperCase(Locale.US));
                if (meta != null) {
                    if (!meta.title.isEmpty()) s.title = sanitizeCourseTitle(meta.title);
                    if (s.room.isEmpty() && !meta.room.isEmpty()) s.room = meta.room;
                }
            }
        }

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

        Map<String, ClassEntry> dedup = new LinkedHashMap<>();
        Map<String, String> colorMap = new HashMap<>();
        int colorIdx = 0;

        Collections.sort(baseSlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                .thenComparingInt(a -> a.startMin));

        for (ParsedSlot s : baseSlots) {
            String code = s.courseCode.trim().toUpperCase(Locale.US);
            if (code.isEmpty()) continue;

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
        float c = 1.20f;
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
