package app.cloy.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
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

    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile("\\b([A-Z]{2,4})\\s?(\\d{3,4}[A-Z]?)\\b");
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
                Bitmap bmp = loadBitmap(ctx, uri, 2200);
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

    // ---- Per-image classification & extraction ----

    private static ImageResult analyzeImage(List<OcrLine> lines, int imgW, int imgH) {
        ImageResult res = new ImageResult();

        // Check if image looks like a Portal Registration Details sheet
        int parenRoomHits = 0;
        int tableHeaderY = Integer.MAX_VALUE;
        for (OcrLine l : lines) {
            String low = l.text.toLowerCase(Locale.US);
            if (PAREN_ROOM_PATTERN.matcher(l.text).find() && COURSE_CODE_PATTERN.matcher(l.text.toUpperCase(Locale.US)).find()) {
                parenRoomHits++;
            }
            if (low.contains("academic semester") || low.contains("course name") || low.contains("course code")
                    || low.contains("registration details")) {
                if (!low.contains("registration details") && l.box.top < tableHeaderY) {
                    tableHeaderY = l.box.top;
                }
                if (low.contains("registration details") || low.contains("course code")) {
                    res.isPersonalPortal = true;
                }
            }
        }
        if (parenRoomHits >= 3) {
            res.isPersonalPortal = true;
        }

        // Partition lines into grid lines (above table header) and metadata lines (at/below table header)
        List<OcrLine> gridLines = new ArrayList<>();
        List<OcrLine> metaLines = new ArrayList<>();
        for (OcrLine l : lines) {
            if (l.box.top >= tableHeaderY - 10) {
                metaLines.add(l);
            } else {
                gridLines.add(l);
            }
        }

        // Extract course metadata table if present
        if (!metaLines.isEmpty()) {
            res.metadata = extractMetadataTable(metaLines, imgW);
        }

        // Extract timetable grid
        res.slots = extractGrid(gridLines, res.isPersonalPortal, imgW, imgH);
        return res;
    }

    private static List<ParsedSlot> extractGrid(List<OcrLine> lines, boolean isPersonalPortal, int imgW, int imgH) {
        List<Anchor> rowAnchors = findRowAnchors(lines, imgW);
        if (rowAnchors.isEmpty()) return new ArrayList<>();

        // Compute grid vertical top boundary (above row 1) and bottom boundary (below last row)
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
            // Fallback: try slightly lower (in case day 1 header shares y band)
            colAnchors = findColAnchors(lines, minRowY + 10, imgW);
        }
        if (colAnchors.isEmpty()) return new ArrayList<>();

        // Compute average col spacing to bound each cell cleanly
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

            // Skip day header itself or "Day" word
            if (parseDayOrder(l.text) > 0) continue;
            String low = l.text.toLowerCase(Locale.US).trim();
            if (low.equals("day") || low.equals("time") || low.contains("am -") || low.contains("pm -")) continue;

            Anchor bestRow = closestAnchor(rowAnchors, l.cy(), (int) (avgRowGap * 0.65f));
            Anchor bestCol = closestAnchor(colAnchors, l.cx(), (int) (avgColGap * 0.65f));
            if (bestRow == null || bestCol == null) continue;

            String cellKey = bestRow.value + "_" + bestCol.value + "_" + bestCol.endMin;
            cells.computeIfAbsent(cellKey, k -> new ArrayList<>()).add(l);
        }

        // Convert each cell's lines into a ParsedSlot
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
            // Skip lunch / break cells
            if (low.contains("lunch") || low.equals("l") || low.equals("break") || low.contains("l (lunch)")) {
                continue;
            }
            // Skip stray numeric-only OCR noise like "AM" / "PM"
            if (low.equals("am") || low.equals("pm") || low.equals("-")) continue;

            ParsedSlot s = parseCellText(fullText, cellLines, dayOrder, startMin, endMin, isPersonalPortal);
            if (s != null) {
                slots.add(s);
            }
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
        // If fewer than 3 found in left 30%, widen search slightly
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
        String s = raw.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9 ]", " ").trim();
        if (s.equals("monday") || s.equals("mon") || s.matches("^(do|day order|day)\\s*1$")) return 1;
        if (s.equals("tuesday") || s.equals("tue") || s.equals("tues") || s.matches("^(do|day order|day)\\s*2$")) return 2;
        if (s.equals("wednesday") || s.equals("wed") || s.equals("wcdnesday") || s.matches("^(do|day order|day)\\s*3$")) return 3;
        if (s.equals("thursday") || s.equals("thu") || s.equals("thur") || s.equals("thurs") || s.matches("^(do|day order|day)\\s*4$")) return 4;
        if (s.equals("friday") || s.equals("fri") || s.matches("^(do|day order|day)\\s*5$")) return 5;
        return 0;
    }

    private static List<Anchor> findColAnchors(List<OcrLine> lines, int maxHeaderY, int imgW) {
        // Cluster top-area lines into column headers containing either "9-10" or "09:00"
        List<OcrLine> headerCandidates = new ArrayList<>();
        for (OcrLine l : lines) {
            if (l.cy() <= maxHeaderY && (RANGE_HOUR_PATTERN.matcher(l.text).find() || TIME_HHMM_PATTERN.matcher(l.text).find())) {
                headerCandidates.add(l);
            }
        }
        if (headerCandidates.isEmpty()) return new ArrayList<>();

        // Group lines belonging to the same column centerX (portal stacks "09:00 AM -" above "09:50 AM")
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

        // Deduplicate same startMin keeping closest order
        Collections.sort(anchors, Comparator.comparingInt(a -> a.pos));
        Map<Integer, Anchor> dedup = new LinkedHashMap<>();
        for (Anchor a : anchors) {
            if (!dedup.containsKey(a.value)) {
                dedup.put(a.value, a);
            }
        }
        return new ArrayList<>(dedup.values());
    }

    /** Returns [startMin, endMin] in 24h minutes, handling both "09:00 AM - 09:50 AM" and "9-10" / "2-3". */
    private static int[] parseTimeHeaderRange(String raw) {
        // 1) Try HH:mm format first (Portal style)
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
                h += 12; // afternoon heuristic for campus schedules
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

        // 2) Try compact hour range format (Section style: "9-10", "12-1", "3-4")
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
                                            boolean isPersonalPortal) {
        ParsedSlot s = new ParsedSlot();
        s.dayOrder = dayOrder;
        s.startMin = startMin;
        s.endMin = endMin;
        s.fromPersonal = isPersonalPortal;

        String upper = fullText.toUpperCase(Locale.US);
        s.isLab = upper.contains("LAB") || upper.contains("PRACTICAL");

        // Extract course code (e.g. CSE209, INT218, FRS107)
        Matcher mCode = COURSE_CODE_PATTERN.matcher(upper);
        if (mCode.find()) {
            s.courseCode = mCode.group(1) + mCode.group(2);
        }

        // Extract room from parentheses first (Portal style: "(10203)" or "(0)")
        Matcher mParen = PAREN_ROOM_PATTERN.matcher(fullText);
        if (mParen.find()) {
            String raw = mParen.group(1).replace('O', '0').replace('o', '0');
            s.room = ClassEntry.normalizeRoom(raw);
        } else {
            // Try 4-5 digit room number (Section style: "11410", "11507", "7311")
            Matcher mNum = ROOM_NUMBER_PATTERN.matcher(fullText);
            if (mNum.find()) {
                s.room = ClassEntry.normalizeRoom(mNum.group(1));
            }
        }

        // Extract faculty & descriptive location/title lines
        for (OcrLine line : lines) {
            String t = line.text.trim();
            String low = t.toLowerCase(Locale.US);

            if (low.startsWith("dr.") || low.startsWith("dr ") || low.startsWith("mr.") || low.startsWith("mr ")
                    || low.startsWith("ms.") || low.startsWith("ms ") || low.startsWith("mrs.")
                    || low.startsWith("prof.") || low.startsWith("prof ")) {
                s.faculty = t;
            } else if (low.contains("compblk") || low.contains("floor") || low.contains("block")
                    || low.contains("hall") || low.contains("audi")) {
                if (s.room.isEmpty()) s.room = t;
            } else if (s.title.isEmpty()) {
                // Handle "CSE205 - Discrete Math." style title
                if (t.contains("-") || t.contains("–")) {
                    String[] p = t.split("[-–]", 2);
                    if (p.length == 2 && !p[1].trim().isEmpty()) {
                        String rhs = p[1].trim();
                        if (!rhs.equalsIgnoreCase("lab")) {
                            s.title = rhs;
                        }
                    }
                }
            }
        }

        if (s.title.isEmpty()) {
            if (!s.courseCode.isEmpty()) {
                s.title = s.courseCode + (s.isLab ? " Lab" : "");
            } else {
                // Keep readable generic slot label (e.g. SKILL, EXSEL/MDE, Slot-1)
                s.title = lines.get(0).text.replaceAll("\\s+", " ").trim();
                if (s.title.length() < 2) return null;
            }
        }

        return s;
    }

    // ---- Course metadata table extraction (bottom of Portal Registration Details) ----

    private static Map<String, CourseMeta> extractMetadataTable(List<OcrLine> metaLines, int imgW) {
        Map<String, CourseMeta> map = new HashMap<>();

        // Find header X anchors if available
        int colNameX = -1, colFacultyX = -1, colRoomX = -1;
        for (OcrLine l : metaLines) {
            String low = l.text.toLowerCase(Locale.US);
            if (low.contains("course name")) colNameX = l.cx();
            else if (low.contains("faculty")) colFacultyX = l.cx();
            else if (low.contains("room")) colRoomX = l.cx();
        }
        // Fallback ratios for KARE Portal Registration Details table
        if (colNameX < 0) colNameX = (int) (imgW * 0.25f);
        if (colFacultyX < 0) colFacultyX = (int) (imgW * 0.67f);
        if (colRoomX < 0) colRoomX = (int) (imgW * 0.80f);

        // Locate row anchors by finding course codes in the left ~22%
        List<OcrLine> codeAnchors = new ArrayList<>();
        for (OcrLine l : metaLines) {
            if (l.box.left > imgW * 0.25f) continue;
            Matcher m = COURSE_CODE_PATTERN.matcher(l.text.toUpperCase(Locale.US));
            if (m.find()) {
                codeAnchors.add(l);
            }
        }
        if (codeAnchors.isEmpty()) return map;
        Collections.sort(codeAnchors, Comparator.comparingInt(OcrLine::cy));

        for (int i = 0; i < codeAnchors.size(); i++) {
            OcrLine anchor = codeAnchors.get(i);
            Matcher m = COURSE_CODE_PATTERN.matcher(anchor.text.toUpperCase(Locale.US));
            if (!m.find()) continue;
            String code = m.group(1) + m.group(2);

            int topBound = (i == 0) ? anchor.cy() - 45 : (codeAnchors.get(i - 1).cy() + anchor.cy()) / 2;
            int botBound = (i == codeAnchors.size() - 1) ? anchor.cy() + 120 : (anchor.cy() + codeAnchors.get(i + 1).cy()) / 2;

            List<OcrLine> nameParts = new ArrayList<>();
            List<OcrLine> facParts = new ArrayList<>();
            String room = "";

            for (OcrLine l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                if (l.box.left < imgW * 0.20f) continue; // skip semester & code columns
                String t = l.text.trim();
                String low = t.toLowerCase(Locale.US);
                if (low.contains("whatsapp") || low.contains("course name") || low.contains("faculty")
                        || low.contains("room no") || low.contains("credits") || low.contains("mandatory")
                        || low.contains("elective") || low.contains("theory") || low.contains("integrated")
                        || low.contains("skill course_") || t.matches("^\\d$")) {
                    // Check if single digit "0" in room column
                    if (t.equals("0") && Math.abs(l.cx() - colRoomX) < imgW * 0.08f) {
                        room = "";
                    }
                    continue;
                }

                // Assign by closest column X
                int dName = Math.abs(l.cx() - colNameX);
                int dFac = Math.abs(l.cx() - colFacultyX);
                int dRoom = Math.abs(l.cx() - colRoomX);

                if (dRoom <= dFac && dRoom <= dName && t.matches("^[A-Za-z0-9]{1,8}$")) {
                    room = ClassEntry.normalizeRoom(t);
                } else if (dFac <= dName && l.cx() >= colFacultyX - imgW * 0.12f) {
                    facParts.add(l);
                } else if (l.cx() < imgW * 0.36f) {
                    nameParts.add(l);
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

        for (ImageResult r : results) {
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
            if (r.isPersonalPortal) {
                personalSlots.addAll(r.slots);
            } else {
                sectionSlots.addAll(r.slots);
            }
        }

        List<ParsedSlot> baseSlots;
        if (!isFaculty && !personalSlots.isEmpty()) {
            // Personal Portal sheet is authoritative! Section sheet enriches rooms, lab flags & faculty.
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

        // Enrich every slot from extracted Course Metadata table
        for (ParsedSlot s : baseSlots) {
            if (!s.courseCode.isEmpty()) {
                CourseMeta meta = allMeta.get(s.courseCode.toUpperCase(Locale.US));
                if (meta != null) {
                    if (!meta.title.isEmpty()) {
                        s.title = s.isLab && !meta.title.toLowerCase(Locale.US).contains("lab")
                                ? meta.title + " Lab"
                                : meta.title;
                    }
                    if (s.faculty.isEmpty() && !meta.faculty.isEmpty()) s.faculty = meta.faculty;
                    if (s.room.isEmpty() && !meta.room.isEmpty()) s.room = meta.room;
                }
            }
        }

        // Deduplicate & assign distinct muted colors per course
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
            // Don't merge a generic Slot-1/Slot-2/SKILL room unless course code matches
            String secLow = sec.title.toLowerCase(Locale.US);
            if (!secLow.contains("slot-") && !secLow.contains("skill") && !secLow.contains("exsel")) {
                fallback = sec;
            }
        }
        return fallback;
    }

    // ---- Bitmap helper ----

    private static Bitmap loadBitmap(Context ctx, Uri uri, int maxSide) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > maxSide) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is, null, opts);
        }
    }
}
