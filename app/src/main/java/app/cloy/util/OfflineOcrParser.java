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
 * 100% offline, on-device multi-image timetable parser powered by Google ML Kit.
 * Zero API keys, zero internet, zero servers.
 *
 * Automatically detects and merges:
 *  - Portal "Registration Details" grid + bottom course metadata table
 *  - Section Timetable colored grid (rooms, LAB labels, theory/faculty)
 *  - Single Faculty timetable image
 */
public final class OfflineOcrParser {
    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    // Tolerates optional 2-3 digit prefix (21CSE209J, 211ENT1401, 215EXS3201), separators, and OCR lookalikes.
    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile("\\b(?:(\\d{2,3})[-.\\s]?)?([A-Z]{2,4})[-.\\s]?([0-9OIlSB]{3,4})([A-Z]?)\\b");
    private static final Pattern SECTION_CODE_PATTERN =
            Pattern.compile("^(\\d{2}[A-Z]{1,3}\\d{2,3}[A-Z]?|CBCS\\b.*|SEC(TION)?\\s*[-:]?\\s*[A-Z0-9]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAREN_ROOM_PATTERN =
            Pattern.compile("\\(\\s*([A-Za-z0-9]{1,8})\\s*\\)");
    private static final Pattern ROOM_NUMBER_PATTERN =
            Pattern.compile("\\b(\\d{4,5}[A-Z]?)\\b");
    private static final Pattern RANGE_HOUR_PATTERN =
            Pattern.compile("\\b(\\d{1,2})\\s*[-–—]\\s*(\\d{1,2})\\b");
    private static final Pattern TIME_HHMM_PATTERN =
            Pattern.compile("\\b(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?\\b", Pattern.CASE_INSENSITIVE);

    private OfflineOcrParser() {}

    // ---- Internal OCR structures ----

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
        final int value;    // dayOrder (1..5) for row, startMin for col
        final int endMin;   // only for col
        final int pos;      // cy for row, cx for col
        final int span;     // width/height hint
        Anchor(int value, int endMin, int pos, int span) {
            this.value = value;
            this.endMin = endMin;
            this.pos = pos;
            this.span = span;
        }
    }

    private static class CourseMeta {
        String code = "";
        String title = "";
        String faculty = "";
        String room = "";
    }

    private static class ParsedSlot {
        int dayOrder;
        int startMin;
        int endMin;
        String courseCode = "";
        String title = "";
        String faculty = "";
        String room = "";
        boolean isLab = false;
        boolean fromPersonal = false;

        int startHour() { return startMin / 60; }
        String key() {
            if (!courseCode.isEmpty()) return courseCode.toUpperCase(Locale.US);
            return title.toLowerCase(Locale.US);
        }
    }

    private static class ImageResult {
        boolean isPersonalPortal = false;
        boolean isFacultySheet = false;
        List<ParsedSlot> slots = new ArrayList<>();
        Map<String, CourseMeta> metadata = new HashMap<>();
    }

    // ---- Public entry point (call on background thread) ----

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

    // ---- Course code helper (handles OCR digit confusions + separators) ----

    private static String extractCourseCode(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String upper = raw.toUpperCase(Locale.US);
        Matcher m = COURSE_CODE_PATTERN.matcher(upper);
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1);
            String dept = m.group(2);
            String rawDigits = m.group(3);
            String suffix = m.group(4) == null ? "" : m.group(4);

            // Skip common false positives like "ROOM 101" / "SEM 2026" / "DAY 100" / "MON 100"
            if (dept.equals("ROOM") || dept.equals("SEM") || dept.equals("DAY") || dept.equals("YEAR")
                    || dept.equals("SEC") || dept.equals("SLOT") || dept.equals("HALL") || dept.equals("LAB")
                    || dept.equals("BLOCK") || dept.equals("PAGE") || dept.equals("EVEN") || dept.equals("ODD")) {
                continue;
            }
            // Fix OCR lookalikes only inside the numeric portion
            String digits = rawDigits
                    .replace('O', '0')
                    .replace('I', '1')
                    .replace('L', '1')
                    .replace('S', '5')
                    .replace('B', '8');
            if (!digits.matches("\\d{3,4}")) continue;

            // Avoid confusing years like "SEM 2026" or room numbers with preceding words
            int num = Integer.parseInt(digits);
            if (num >= 1990 && num <= 2099 && dept.length() <= 3 && prefix.isEmpty()) {
                // Likely a year header unless it's a known department code (wait: keep CSE/ECE/INT/FRS etc. safe)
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

    // ---- Per-image classification & extraction ----

    private static ImageResult analyzeImage(List<OcrLine> lines, int imgW, int imgH) {
        ImageResult res = new ImageResult();

        // Find day row positions first so we know where the timetable grid lives vertically
        List<Anchor> initialRows = findRowAnchors(lines, imgW);
        int lastGridRowY = -1;
        if (!initialRows.isEmpty()) {
            lastGridRowY = initialRows.get(initialRows.size() - 1).pos;
        }

        // Check if image looks like a Portal Registration Details sheet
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

            // Only treat as metadata table header row if BELOW the grid's last day row (or if no grid exists)
            if (isMetaHeader && (lastGridRowY < 0 || l.cy() > lastGridRowY + 12)) {
                int bucket = l.cy() / rowBucket;
                headerRowCandidates.computeIfAbsent(bucket, k -> new ArrayList<>()).add(l);
                // Merge adjacent bucket for slightly tilted rows
                if (headerRowCandidates.containsKey(bucket - 1) && Math.abs(l.cy() - headerRowCandidates.get(bucket - 1).get(0).cy()) < rowBucket) {
                    headerRowCandidates.get(bucket - 1).add(l);
                }
            }
        }
        if (parenRoomHits >= 3) {
            res.isPersonalPortal = true;
        }

        // Require at least 2 distinct metadata header tokens on the same horizontal band
        int tableHeaderY = Integer.MAX_VALUE;
        for (List<OcrLine> group : headerRowCandidates.values()) {
            if (group.size() >= 2) {
                int minTop = Integer.MAX_VALUE;
                for (OcrLine gl : group) minTop = Math.min(minTop, gl.box.top);
                if (minTop < tableHeaderY) tableHeaderY = minTop;
                res.isPersonalPortal = true;
            }
        }

        // Fallback: if no header band matched, detect metadata rows below the grid by finding >=2 semester/code lines
        if (tableHeaderY == Integer.MAX_VALUE && lastGridRowY > 0) {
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

        // Partition lines into grid lines (above table header) and metadata lines (at/below table header)
        List<OcrLine> gridLines = new ArrayList<>();
        List<OcrLine> metaLines = new ArrayList<>();
        for (OcrLine l : lines) {
            if (l.box.top >= tableHeaderY - 12) {
                metaLines.add(l);
            } else {
                gridLines.add(l);
            }
        }

        // Extract course metadata table only when not a pure single-grid faculty sheet
        if (!metaLines.isEmpty() && !res.isFacultySheet) {
            res.metadata = extractMetadataTable(metaLines, imgW);
        }

        // Extract timetable grid
        res.slots = extractGrid(gridLines, res.isPersonalPortal, res.isFacultySheet, imgW, imgH);
        return res;
    }

    private static List<ParsedSlot> extractGrid(List<OcrLine> lines, boolean isPersonalPortal,
                                                boolean isFacultySheet, int imgW, int imgH) {
        List<Anchor> rowAnchors = findRowAnchors(lines, imgW);
        if (rowAnchors.isEmpty()) return new ArrayList<>();

        int minRowY = Integer.MAX_VALUE;
        int maxRowY = Integer.MIN_VALUE;
        for (Anchor a : rowAnchors) {
            minRowY = Math.min(minRowY, a.pos);
            maxRowY = Math.max(maxRowY, a.pos);
        }
        int avgRowGap = rowAnchors.size() > 1
                ? Math.max(36, (maxRowY - minRowY) / (rowAnchors.size() - 1))
                : Math.max(50, imgH / 8);

        int gridTop = minRowY - avgRowGap / 2;
        int gridBottom = maxRowY + avgRowGap / 2 + avgRowGap / 4;

        // Find time column anchors ABOVE the first day row
        List<Anchor> colAnchors = findColAnchors(lines, gridTop, imgW);
        if (colAnchors.isEmpty()) {
            colAnchors = findColAnchors(lines, minRowY + 12, imgW);
        }
        if (colAnchors.isEmpty()) return new ArrayList<>();

        int minColX = colAnchors.get(0).pos;
        int maxColX = colAnchors.get(colAnchors.size() - 1).pos;
        int avgColGap = colAnchors.size() > 1
                ? Math.max(40, (maxColX - minColX) / (colAnchors.size() - 1))
                : Math.max(80, imgW / 8);

        // Assign every non-header line inside the grid to its closest (row, col) cell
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
            if (fullText.isEmpty()) continue;

            String low = fullText.toLowerCase(Locale.US);
            if (low.contains("lunch") || low.equals("l") || low.equals("break") || low.contains("l (lunch)")) {
                continue;
            }
            if (low.equals("am") || low.equals("pm") || low.equals("-")) continue;

            ParsedSlot s = parseCellText(fullText, cellLines, dayOrder, startMin, endMin, isPersonalPortal, isFacultySheet);
            if (s != null) slots.add(s);
        }
        return slots;
    }

    private static List<Anchor> findRowAnchors(List<OcrLine> lines, int imgW) {
        Map<Integer, Anchor> found = new LinkedHashMap<>();
        int maxLeftX = (int) (imgW * 0.30f);
        for (OcrLine l : lines) {
            if (l.box.left > maxLeftX) continue;
            int d = parseDayOrder(l.text);
            if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                found.put(d, new Anchor(d, 0, l.cy(), l.box.height()));
            }
        }
        if (found.size() < 3) {
            for (OcrLine l : lines) {
                int d = parseDayOrder(l.text);
                if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                    found.put(d, new Anchor(d, 0, l.cy(), l.box.height()));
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
            String merged = sb.toString().trim();

            int[] range = parseTimeHeaderRange(merged);
            if (range != null) {
                anchors.add(new Anchor(range[0], range[1], avgX, 0));
            }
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

    private static ParsedSlot parseCellText(String fullText, List<OcrLine> lines,
                                            int dayOrder, int startMin, int endMin,
                                            boolean isPersonalPortal, boolean isFacultySheet) {
        ParsedSlot s = new ParsedSlot();
        s.dayOrder = dayOrder;
        s.startMin = startMin;
        s.endMin = endMin;
        s.fromPersonal = isPersonalPortal;

        String upper = fullText.toUpperCase(Locale.US);
        s.isLab = upper.contains("LAB") || upper.contains("PRACTICAL");

        s.courseCode = extractCourseCode(fullText);

        Matcher mParen = PAREN_ROOM_PATTERN.matcher(fullText);
        if (mParen.find()) {
            String raw = mParen.group(1).replace('O', '0').replace('o', '0');
            s.room = ClassEntry.normalizeRoom(raw);
        } else {
            Matcher mNum = ROOM_NUMBER_PATTERN.matcher(fullText);
            while (mNum.find()) {
                String candidate = mNum.group(1);
                // Avoid grabbing digits from inside a prefixed course code like "211ENT1401"
                if (!s.courseCode.isEmpty() && s.courseCode.contains(candidate)) continue;
                s.room = ClassEntry.normalizeRoom(candidate);
                break;
            }
        }

        // Collect faculty/section, location, and any readable course title lines
        List<String> titleCandidates = new ArrayList<>();
        for (OcrLine line : lines) {
            String t = line.text.trim();
            String low = t.toLowerCase(Locale.US);

            if (isFacultyLine(low) || isSectionLine(t)) {
                // In faculty timetables, line 2 is the Section/Batch (e.g. "25S07", "CBCS ENT4")
                if (s.faculty.isEmpty()) s.faculty = t;
            } else if (isLocationLine(low)) {
                if (s.room.isEmpty()) s.room = t;
            } else if (t.contains("-") || t.contains("–") || t.contains("—")) {
                String[] p = t.split("[-–—]", 2);
                if (p.length == 2 && !p[1].trim().isEmpty()) {
                    String rhs = p[1].trim();
                    if (!rhs.equalsIgnoreCase("lab") && !rhs.equalsIgnoreCase("practical") && !rhs.matches("^\\d+$")) {
                        titleCandidates.add(rhs);
                    }
                } else {
                    String cleaned = stripCodeAndRoom(t, s.courseCode, s.room);
                    if (!cleaned.isEmpty() && !cleaned.equalsIgnoreCase("lab")) titleCandidates.add(cleaned);
                }
            } else {
                String cleaned = stripCodeAndRoom(t, s.courseCode, s.room);
                if (!cleaned.isEmpty()
                        && !cleaned.equalsIgnoreCase("lab")
                        && !cleaned.equalsIgnoreCase("theory")
                        && !cleaned.equalsIgnoreCase("practical")
                        && !cleaned.matches("^\\d{1,5}[A-Za-z]?$")) {
                    // For faculty sheets, a middle unrecognized line is more likely a section code than a title
                    if (isFacultySheet && !s.courseCode.isEmpty() && s.faculty.isEmpty() && cleaned.length() <= 14) {
                        s.faculty = cleaned;
                    } else {
                        titleCandidates.add(cleaned);
                    }
                }
            }
        }

        if (!titleCandidates.isEmpty()) {
            StringBuilder tb = new StringBuilder();
            for (String c : titleCandidates) {
                if (tb.length() > 0) tb.append(' ');
                tb.append(c);
            }
            s.title = tb.toString().replaceAll("\\s+", " ").trim();
        } else {
            // Keep title empty when only courseCode exists so getDisplayTitle() cleanly outputs the code
            if (!s.courseCode.isEmpty()) {
                s.title = "";
            } else {
                s.title = lines.get(0).text.replaceAll("\\s+", " ").trim();
                if (s.title.length() < 2) return null;
            }
        }

        return s;
    }

    private static boolean isFacultyLine(String low) {
        return low.startsWith("dr.") || low.startsWith("dr ") || low.startsWith("mr.") || low.startsWith("mr ")
                || low.startsWith("ms.") || low.startsWith("ms ") || low.startsWith("mrs.") || low.startsWith("mrs ")
                || low.startsWith("prof.") || low.startsWith("prof ");
    }

    private static boolean isSectionLine(String raw) {
        return SECTION_CODE_PATTERN.matcher(raw.trim()).matches();
    }

    private static boolean isLocationLine(String low) {
        return low.contains("compblk") || low.contains("floor") || low.contains("block")
                || low.contains("hall") || low.contains("audi");
    }

    private static String stripCodeAndRoom(String text, String courseCode, String room) {
        String out = text;
        if (!courseCode.isEmpty()) {
            out = out.replaceAll("(?i)\\b" + Pattern.quote(courseCode) + "\\b", "");
            // Also strip spaced form like "CSE 209"
            out = out.replaceAll("(?i)\\b(?:\\d{2,3}[-.\\s]?)?[A-Z]{2,4}[-.\\s]?[0-9OIlSB]{3,4}[A-Z]?\\b", "");
        }
        out = PAREN_ROOM_PATTERN.matcher(out).replaceAll("");
        if (!room.isEmpty()) {
            out = out.replace(room, "");
        }
        out = out.replaceAll("^[-–—:.,\\s]+|[-–—:.,\\s]+$", "").trim();
        return out;
    }

    // ---- Course metadata table extraction with dynamic header boundaries ----

    private static Map<String, CourseMeta> extractMetadataTable(List<OcrLine> metaLines, int imgW) {
        Map<String, CourseMeta> map = new HashMap<>();

        // Discover actual column header X centers dynamically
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

        // Locate row anchors by finding course codes near the discovered Course Code column (or left 35%)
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

        // Sort anchors and keep codes aligned
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < codeAnchors.size(); i++) order.add(i);
        Collections.sort(order, Comparator.comparingInt(idx -> codeAnchors.get(idx).cy()));

        // Establish dynamic column midpoints so wide course names are NEVER clipped at 0.36 * imgW!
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

        int facLeft;
        if (colTypeX > 0 && colTypeX < colFacultyX) facLeft = (colTypeX + colFacultyX) / 2;
        else if (colCatX > 0 && colCatX < colFacultyX) facLeft = (colCatX + colFacultyX) / 2;
        else facLeft = colFacultyX - (colRoomX - colFacultyX) / 2;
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

            List<OcrLine> nameParts = new ArrayList<>();
            List<OcrLine> facParts = new ArrayList<>();
            String room = "";

            // Find per-row Credits column digit (1..6) to guarantee Course Name never spills into Category!
            int rowNameRight = nameRight;
            for (OcrLine l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                if (t.matches("^[1-6]$") && l.cx() > colCodeX + imgW / 12 && l.cx() < colFacultyX - imgW / 10) {
                    rowNameRight = Math.min(rowNameRight, l.box.left - 4);
                }
            }

            for (OcrLine l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                String t = l.text.trim();
                String low = t.toLowerCase(Locale.US);
                int cx = l.cx();

                // Skip repeating column headers anywhere
                if (low.equals("course code") || low.equals("course name") || low.equals("faculty")
                        || low.equals("room no") || low.equals("room") || low.equals("no")
                        || low.equals("credits") || low.equals("whatsapp") || low.contains("whatsapp group")) {
                    continue;
                }

                // Exact column classification based on dynamic header midpoints + per-row Credits stop!
                if (cx >= nameLeft && cx < rowNameRight) {
                    if (!t.matches("^\\d{1,2}$") && !isCategoryNoise(low)) {
                        nameParts.add(l);
                    }
                } else if (cx >= facLeft && cx < facRight) {
                    if (!isCategoryNoise(low)) {
                        facParts.add(l);
                    }
                } else if (cx >= facRight && cx <= roomRight) {
                    if (t.matches("^[A-Za-z0-9]{1,8}$")) {
                        room = ClassEntry.normalizeRoom(t.replace('O', '0').replace('o', '0'));
                    }
                }
            }

            CourseMeta meta = new CourseMeta();
            meta.code = code;
            meta.title = joinLines(nameParts);
            meta.faculty = joinLines(facParts);
            meta.room = room;
            map.put(code, meta);
        }
        return map;
    }

    private static boolean isCategoryNoise(String low) {
        return low.equals("theory") || low.equals("practical") || low.equals("mandatory")
                || low.equals("elective") || low.equals("credits") || low.equals("category")
                || low.equals("theory course") || low.equals("course elective")
                || low.equals("program course") || low.equals("program course mandatory")
                || low.equals("program course elective") || low.equals("integrated course theory")
                || low.equals("integrated") || low.startsWith("skill enhancement")
                || low.startsWith("skill course_") || low.startsWith("multidisciplinary")
                || low.equals("enhancement") || low.equals("course") || low.equals("theory or")
                || low.equals("even sem") || low.contains("2026-27") || low.contains("2027-28");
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
                    if (existing.faculty.isEmpty()) existing.faculty = e.getValue().faculty;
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
                ParsedSlot match = findMatchingSectionSlot(p, sectionSlots);
                if (match != null) {
                    if (p.room.isEmpty() && !match.room.isEmpty()) p.room = match.room;
                    if (match.isLab) p.isLab = true;
                    if (p.faculty.isEmpty() && !match.faculty.isEmpty()) p.faculty = match.faculty;
                    if ((p.title.isEmpty() || p.title.equalsIgnoreCase(p.courseCode)) && !match.title.isEmpty()) {
                        p.title = match.title;
                    }
                }
            }
        } else if (!sectionSlots.isEmpty()) {
            baseSlots = sectionSlots;
        } else {
            baseSlots = personalSlots;
        }

        // Enrich every slot from extracted Course Metadata table (no Lab suffix appended)
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty()) {
                CourseMeta meta = allMeta.get(s.courseCode.toUpperCase(Locale.US));
                if (meta != null) {
                    if (!meta.title.isEmpty()) s.title = meta.title;
                    if (s.faculty.isEmpty() && !meta.faculty.isEmpty()) s.faculty = meta.faculty;
                    if (s.room.isEmpty() && !meta.room.isEmpty()) s.room = meta.room;
                }
            }
        }

        // Propagate any discovered room to other empty-room weekly slots.
        // For faculty sheets, key by (courseCode + section) so different sections (25S07 vs 25S05) never mix rooms!
        Map<String, String> knownRoomByKey = new HashMap<>();
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty() && !s.room.isEmpty()) {
                String rKey = detectedFaculty
                        ? s.courseCode.toUpperCase(Locale.US) + "|" + s.faculty.toUpperCase(Locale.US)
                        : s.courseCode.toUpperCase(Locale.US);
                if (!knownRoomByKey.containsKey(rKey)) {
                    knownRoomByKey.put(rKey, s.room);
                }
            }
        }
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty() && s.room.isEmpty()) {
                String rKey = detectedFaculty
                        ? s.courseCode.toUpperCase(Locale.US) + "|" + s.faculty.toUpperCase(Locale.US)
                        : s.courseCode.toUpperCase(Locale.US);
                String known = knownRoomByKey.get(rKey);
                if (known != null && !known.isEmpty()) {
                    s.room = known;
                }
            }
        }

        Map<String, ClassEntry> dedup = new LinkedHashMap<>();
        Map<String, String> colorMap = new HashMap<>();
        int colorIdx = 0;

        Collections.sort(baseSlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                .thenComparingInt(a -> a.startMin));

        for (ParsedSlot s : baseSlots) {
            String key = s.key();
            String color = colorMap.get(key);
            if (color == null) {
                color = PALETTE[colorIdx % PALETTE.length];
                colorIdx++;
                colorMap.put(key, color);
            }
            String dedupKey = s.dayOrder + "_" + s.startHour() + "_" + key;
            if (!dedup.containsKey(dedupKey)) {
                dedup.put(dedupKey, new ClassEntry(
                        s.dayOrder, s.startMin, s.endMin,
                        s.courseCode, s.title, s.faculty,
                        s.room, s.isLab, color
                ));
            }
        }

        return new ArrayList<>(dedup.values());
    }

    private static ParsedSlot findMatchingSectionSlot(ParsedSlot personal, List<ParsedSlot> sectionSlots) {
        ParsedSlot fallback = null;
        for (ParsedSlot sec : sectionSlots) {
            if (sec.dayOrder != personal.dayOrder) continue;
            if (sec.startHour() != personal.startHour()) continue;
            if (!personal.courseCode.isEmpty() && personal.courseCode.equalsIgnoreCase(sec.courseCode)) {
                return sec;
            }
            String secLow = sec.title.toLowerCase(Locale.US);
            if (!secLow.contains("slot-") && !secLow.contains("skill") && !secLow.contains("exsel")) {
                fallback = sec;
            }
        }
        return fallback;
    }

    // ---- Crisp bitmap loader: EXIF rotation + exact-ratio scale + subtle contrast boost ----

    private static Bitmap loadBitmap(Context ctx, Uri uri, int targetMaxSide) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int origMax = Math.max(bounds.outWidth, bounds.outHeight);
        // Only power-of-2 downsample when huge (> 2x target), then exact-ratio scale for crisp small fonts
        int sample = 1;
        while (origMax / (sample * 2) >= targetMaxSide) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap raw;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            raw = BitmapFactory.decodeStream(is, null, opts);
        }
        if (raw == null) return null;

        // Respect EXIF rotation so portrait phone photos never scan sideways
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

        // Exact-ratio scale down only if still larger than targetMaxSide
        int w = oriented.getWidth();
        int h = oriented.getHeight();
        int maxDim = Math.max(w, h);
        Bitmap scaled = oriented;
        if (maxDim > targetMaxSide) {
            float scale = (float) targetMaxSide / (float) maxDim;
            int nw = Math.max(1, Math.round(w * scale));
            int nh = Math.max(1, Math.round(h * scale));
            scaled = Bitmap.createScaledBitmap(oriented, nw, nh, true);
            if (scaled != oriented) oriented.recycle();
        }

        // Mild contrast boost to sharpen faint table text (especially low-res WhatsApp screenshots)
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
