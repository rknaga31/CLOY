package app.cloy.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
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
 * v2.4 Upgrades:
 *  - 2-Pass Smart Auto-Crop: detects timetable bounds in raw uncropped screenshots,
 *    crops tightly around the grid (+ room table for Portal), rescales cleanly for sharp OCR.
 *  - Colorful Grid Multi-Contrast OCR: extra boosted-contrast pass for dark maroon/red Excel cells.
 *  - 50-minute real periods for BOTH Student & Faculty (9-10 -> 9:00-9:50, 10-11 -> 10:00-10:50, etc.).
 *  - Strict 3-line Faculty parser: Line 1 full course code (keeps (EXSEL)/(SKILL)/LAB),
 *    Line 2 full section/class (PG1, CBCS EXS4, 24S17, RACS 18), Line 3+ full room (8501-A, 8501-B, etc.).
 *    Skips PAREN_ROOM_PATTERN completely on Faculty!
 *  - Student (DSB)/(EXSEL)/(SKILL) guard: parenthesized venue requires digit or venue keyword.
 *  - Balanced nested parens: EXS200 (11405 (Mon); 11311 (Tue)) keeps BOTH rooms intact.
 *  - Named labs without digits: TPO Lab, DSP Lab, AI Lab, ML Lab, CSE Lab, Seminar Hall, etc.
 *  - ALPHA_ROOM_PATTERN supports hyphens (8501-A, 8501-B, 8301-A, 9312-B, 8509-A, 8601-A).
 *  - Dayl / DayI -> Day 1 OCR typo guard.
 *  - Mismatched-Friend-Grid Guard: refuses to mix Image 2 if <50% slot overlap with Portal.
 */
public final class OfflineOcrParser {
    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    // Universal course code matcher: CSE203, ECE301, ADS202, 21AXS2201, 211ENT1401, etc.
    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile("\\b(?:(\\d{2,3})[-.\\s]?)?([A-Z]{2,5})[-.\\s]?([0-9OIlSB]{3,4})([A-Z]?)\\b");

    // Named lab/room patterns WITH digits: LAB 305, Lab-305, DSP Lab 325, AB-204, CR-12
    private static final Pattern NAMED_VENUE_PATTERN =
            Pattern.compile("\\b((?:[A-Z]{1,4}\\s+)?(?:LAB|CR|RM|ROOM|AB|LH|SH|CC|TR|HALL)[-\\s]?\\d{1,5}[A-Z]?)\\b", Pattern.CASE_INSENSITIVE);

    // Named labs WITHOUT digits: TPO Lab, DSP Lab, AI Lab, ML Lab, CSE Lab, Seminar Hall (never bare "LAB")
    private static final Pattern NAMED_LAB_NO_DIGIT_PATTERN =
            Pattern.compile("\\b((?:TPO|DSP|AI|ML|DL|DS|CSE|ECE|EEE|IT|CS|IOT|NETWORK|OS|DBMS|PYTHON|JAVA|PHYSICS|CHEMISTRY|LANG(?:UAGE)?|ENGLISH|CAD|CAM|MECH|CIVIL|BIO|ROBOTICS|CYBER|CLOUD|COMPILER|MICRO|VLSI|EMBEDDED|COMPUTING|SIMULATION|SOFTWARE|HARDWARE|SEMINAR|PROJECT)\\s+(?:LAB|HALL))\\b", Pattern.CASE_INSENSITIVE);

    // Numeric rooms with optional space/hyphen + letter suffix: 8501-A, 8501-B, 8501A, 11310A, "11310 A", 305A, 11410
    private static final Pattern ALPHA_ROOM_PATTERN =
            Pattern.compile("\\b(\\d{3,5}(?:[\\s\\-–—]?[A-Za-z])?)\\b");

    // Prefixed single-letter room: A-204, B-102
    private static final Pattern LETTER_DASH_ROOM_PATTERN =
            Pattern.compile("\\b([A-Z]-\\d{2,4}[A-Z]?)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern SECTION_CODE_PATTERN =
            Pattern.compile("^(\\d{2}[A-Z]{1,3}\\d{2,3}[A-Z]?|S\\d{1,2}|PG\\d{1,2}|UG\\d{1,2}|RACS\\s*\\d{0,2}|CBCS\\b.*|SEC(TION)?\\s*[-:]?\\s*[A-Z0-9]+)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern RANGE_HOUR_PATTERN =
            Pattern.compile("(\\d{1,2})\\s*[-–—]\\s*(\\d{1,2})");
    private static final Pattern TIME_HHMM_PATTERN =
            Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?", Pattern.CASE_INSENSITIVE);

    private OfflineOcrParser() {}

    /** Result bundle returned to ImportActivity -> ReviewActivity. */
    public static final class ParseResult {
        public final List<ClassEntry> entries;
        public final boolean mismatchDetected;
        public final int overlapPct;
        public final boolean exactFromSisPortal;

        public ParseResult(List<ClassEntry> entries, boolean mismatchDetected, int overlapPct, boolean exactFromSisPortal) {
            this.entries = entries;
            this.mismatchDetected = mismatchDetected;
            this.overlapPct = overlapPct;
            this.exactFromSisPortal = exactFromSisPortal;
        }
    }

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
        final int value;
        final int endMin;
        final int pos;
        Anchor(int value, int endMin, int pos) {
            this.value = value;
            this.endMin = endMin;
            this.pos = pos;
        }
    }

    private static class ParsedSlot {
        int dayOrder;
        int startMin;
        int endMin;
        String courseCode = "";
        String sectionKey = "";
        String room = "";
        int startHour() { return startMin / 60; }
    }

    private static class ImageResult {
        int imageIndex = 0;
        boolean isPersonalPortal = false;
        boolean isFacultySheet = false;
        List<ParsedSlot> slots = new ArrayList<>();
        Map<String, String> tableRooms = new LinkedHashMap<>();
    }

    // ---- Public entry points (background thread) ----

    public static ParseResult parseImagesWithReport(Context ctx, List<Uri> imageUris, boolean isFaculty) throws Exception {
        if (imageUris == null || imageUris.isEmpty()) {
            throw new IllegalArgumentException("Please add at least 1 timetable image.");
        }

        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        List<ImageResult> results = new ArrayList<>();

        try {
            for (int idx = 0; idx < imageUris.size(); idx++) {
                Uri uri = imageUris.get(idx);
                if (uri == null) continue;
                Bitmap oriented = loadOrientedBitmap(ctx, uri, 2600);
                if (oriented == null) continue;
                try {
                    ImageResult imgRes = runTwoPassOcr(recognizer, oriented, isFaculty);
                    if (imgRes != null && (!imgRes.slots.isEmpty() || !imgRes.tableRooms.isEmpty())) {
                        imgRes.imageIndex = idx;
                        results.add(imgRes);
                    }
                } finally {
                    oriented.recycle();
                }
            }
        } finally {
            recognizer.close();
        }

        return mergeResults(results, isFaculty);
    }

    public static List<ClassEntry> parseImages(Context ctx, List<Uri> imageUris, boolean isFaculty) throws Exception {
        return parseImagesWithReport(ctx, imageUris, isFaculty).entries;
    }

    /**
     * Dual-Pass Black & White + SIS Portal Split-Crop Pipeline:
     *  - Pass A (Smooth Grayscale): preserves white-on-navy headers (9-10, 10-11, 07:00 AM).
     *  - Pass B (Crisp Adaptive B&W): strips yellow/blue/purple/green/maroon fills into black-on-white.
     *  - For Student SIS Portal screenshots: splits Crop A (Top Grid ONLY, zoomed 2400px wide)
     *    separately from Crop B (Bottom Room Table ONLY) so tiny grid cells are razor-sharp.
     */
    private static ImageResult runTwoPassOcr(TextRecognizer recognizer, Bitmap oriented, boolean isFaculty) throws Exception {
        Bitmap passA = applyContrastCopy(oriented, 1.20f, true, 12f);
        Text ocr1;
        try {
            ocr1 = Tasks.await(recognizer.process(InputImage.fromBitmap(passA, 0)), 30, TimeUnit.SECONDS);
        } finally {
            passA.recycle();
        }

        List<OcrToken> lines1 = flattenLines(ocr1);
        List<OcrToken> words1 = flattenWords(ocr1);
        if (lines1.isEmpty()) return new ImageResult();

        ImageResult res1 = analyzeImage(lines1, words1, oriented.getWidth(), oriented.getHeight(), isFaculty);
        ImageResult best = res1;

        // Detect bottom table top Y for SIS Portal split-crop
        int tableSplitY = findPortalTableHeaderY(lines1, words1, oriented.getWidth(), oriented.getHeight(), isFaculty || res1.isFacultySheet);

        if (!isFaculty && !res1.isFacultySheet && res1.isPersonalPortal && tableSplitY < Integer.MAX_VALUE && tableSplitY > 120) {
            // --- SIS PORTAL SPLIT-CROP ---
            // Crop A: Top Grid ONLY (from column header down to tableSplitY - 2), zoomed independently to 2600px!
            int sidebarX = detectDarkLeftSidebarRightX(oriented);
            List<Anchor> rows = findStudentRowAnchors(words1, lines1, oriented.getWidth(), sidebarX);
            int topY = 0;
            if (!rows.isEmpty()) {
                int rStep = computeMedianStep(rows, Math.max(48, oriented.getHeight() / 9));
                topY = Math.max(0, rows.get(0).pos - (int) (rStep * 2.4f));
            }
            int botY = Math.min(oriented.getHeight(), tableSplitY - 2);
            if (botY - topY > 100) {
                Bitmap gridCrop = cropAndUpscale(oriented, sidebarX, topY, oriented.getWidth(), botY, 2600);
                try {
                    // FIRST: Student SIS Header-Regression Grid Solver (works on faint #EFEFEF borders + Day1..Day5 w/ dates + EXS200 variable heights!)
                    Bitmap gridGray = applyContrastCopy(gridCrop, 1.25f, true, 14f);
                    List<OcrToken> gLinesA = Collections.emptyList();
                    List<OcrToken> gWordsA = Collections.emptyList();
                    try {
                        Text gOcrA = Tasks.await(recognizer.process(InputImage.fromBitmap(gridGray, 0)), 30, TimeUnit.SECONDS);
                        gLinesA = flattenLines(gOcrA);
                        gWordsA = flattenWords(gOcrA);
                    } finally {
                        gridGray.recycle();
                    }

                    List<ParsedSlot> sisHeaderSlots = parseStudentSisHeaderGrid(recognizer, gridCrop, gLinesA, gWordsA);
                    if (sisHeaderSlots != null && sisHeaderSlots.size() >= 3) {
                        ImageResult sisRes = new ImageResult();
                        sisRes.isPersonalPortal = true;
                        sisRes.slots = sisHeaderSlots;
                        sisRes.tableRooms.putAll(best.tableRooms);
                        best = sisRes;
                    } else {
                        // Fallback 1: Exact dark-border pixel grid
                        List<ParsedSlot> exactGridSlots = parseStudentExactPixelGrid(recognizer, gridCrop);
                        if (exactGridSlots != null && exactGridSlots.size() >= 3) {
                            ImageResult exactRes = new ImageResult();
                            exactRes.isPersonalPortal = true;
                            exactRes.slots = exactGridSlots;
                            exactRes.tableRooms.putAll(best.tableRooms);
                            best = exactRes;
                        } else {
                            // Fallback 2: Standard grayscale + B&W analysis
                            if (!gLinesA.isEmpty()) {
                                ImageResult gResA = analyzeImage(gLinesA, gWordsA, gridCrop.getWidth(), gridCrop.getHeight(), false);
                                gResA.isPersonalPortal = true;
                                if (gResA.slots.size() >= best.slots.size()) {
                                    gResA.tableRooms.putAll(best.tableRooms);
                                    best = gResA;
                                } else {
                                    mergeMissingIntoResult(best, gResA);
                                }
                            }
                            Bitmap gridBw = applyContrastCopy(gridCrop, 2.0f, true, 26f);
                            try {
                                Text gOcrB = Tasks.await(recognizer.process(InputImage.fromBitmap(gridBw, 0)), 30, TimeUnit.SECONDS);
                                List<OcrToken> gLinesB = flattenLines(gOcrB);
                                List<OcrToken> gWordsB = flattenWords(gOcrB);
                                if (!gLinesB.isEmpty()) {
                                    ImageResult gResB = analyzeImage(gLinesB, gWordsB, gridCrop.getWidth(), gridCrop.getHeight(), false);
                                    mergeMissingIntoResult(best, gResB);
                                }
                            } finally {
                                gridBw.recycle();
                            }
                        }
                    }
                } finally {
                    gridCrop.recycle();
                }
            }

            // Crop B: Bottom Room Table ONLY
            int tblTop = Math.max(0, tableSplitY - 20);
            if (oriented.getHeight() - tblTop > 100) {
                int tblLeft = detectDarkLeftSidebarRightX(oriented);
                Bitmap tblCrop = cropAndUpscale(oriented, tblLeft, tblTop, oriented.getWidth(), oriented.getHeight(), 2200);
                try {
                    Bitmap tblGray = applyContrastCopy(tblCrop, 1.25f, true, 16f);
                    try {
                        Text tOcr = Tasks.await(recognizer.process(InputImage.fromBitmap(tblGray, 0)), 30, TimeUnit.SECONDS);
                        List<OcrToken> tLines = flattenLines(tOcr);
                        Map<String, String> tRooms = extractTableRoomsOnly(tLines, tblCrop.getWidth());
                        for (Map.Entry<String, String> e : tRooms.entrySet()) {
                            String cleaned = normalizeStudentRoom(e.getValue());
                            if (!cleaned.isEmpty() && !best.tableRooms.containsKey(e.getKey())) {
                                best.tableRooms.put(e.getKey(), cleaned);
                            }
                        }
                    } finally {
                        tblGray.recycle();
                    }
                } finally {
                    tblCrop.recycle();
                }
            }
            best.isPersonalPortal = true;
            return best;
        }

        // --- EXCEL / FACULTY / SINGLE-GRID SHEET: Auto-Crop + Dual-Pass Grayscale & Crisp B&W ---
        // If Student uploaded a pre-cropped SIS Portal grid without the bottom table, run header-regression solver first!
        if (!isFaculty && !res1.isFacultySheet && res1.isPersonalPortal) {
            int sidebarX = detectDarkLeftSidebarRightX(oriented);
            Bitmap croppedGrid = sidebarX > 0
                    ? cropAndUpscale(oriented, sidebarX, 0, oriented.getWidth(), oriented.getHeight(), 2600)
                    : cropAndUpscale(oriented, 0, 0, oriented.getWidth(), oriented.getHeight(), 2600);
            try {
                Bitmap gGray = applyContrastCopy(croppedGrid, 1.25f, true, 14f);
                List<OcrToken> gLines = Collections.emptyList();
                List<OcrToken> gWords = Collections.emptyList();
                try {
                    Text gOcr = Tasks.await(recognizer.process(InputImage.fromBitmap(gGray, 0)), 30, TimeUnit.SECONDS);
                    gLines = flattenLines(gOcr);
                    gWords = flattenWords(gOcr);
                } finally {
                    gGray.recycle();
                }
                List<ParsedSlot> sisHeaderCropped = parseStudentSisHeaderGrid(recognizer, croppedGrid, gLines, gWords);
                if (sisHeaderCropped != null && sisHeaderCropped.size() >= 3) {
                    ImageResult sisRes = new ImageResult();
                    sisRes.isPersonalPortal = true;
                    sisRes.slots = sisHeaderCropped;
                    sisRes.tableRooms.putAll(best.tableRooms);
                    return sisRes;
                }
                List<ParsedSlot> exactCropped = parseStudentExactPixelGrid(recognizer, croppedGrid);
                if (exactCropped != null && exactCropped.size() >= 3) {
                    ImageResult exactRes = new ImageResult();
                    exactRes.isPersonalPortal = true;
                    exactRes.slots = exactCropped;
                    exactRes.tableRooms.putAll(best.tableRooms);
                    return exactRes;
                }
            } finally {
                if (croppedGrid != oriented) croppedGrid.recycle();
            }
        }

        Rect cropRect = computeAutoCropRect(lines1, words1, oriented.getWidth(), oriented.getHeight());
        Bitmap activeBmp = oriented;
        boolean ownsActive = false;

        if (cropRect != null) {
            float areaRatio = (cropRect.width() * (float) cropRect.height())
                    / (oriented.getWidth() * (float) oriented.getHeight());
            if (areaRatio < 0.88f && cropRect.width() > 200 && cropRect.height() > 140) {
                activeBmp = cropAndUpscale(oriented, cropRect.left, cropRect.top, cropRect.right, cropRect.bottom, 2400);
                ownsActive = true;

                Bitmap gray2 = applyContrastCopy(activeBmp, 1.22f, true, 14f);
                try {
                    Text ocr2 = Tasks.await(recognizer.process(InputImage.fromBitmap(gray2, 0)), 30, TimeUnit.SECONDS);
                    List<OcrToken> lines2 = flattenLines(ocr2);
                    List<OcrToken> words2 = flattenWords(ocr2);
                    if (!lines2.isEmpty()) {
                        ImageResult res2 = analyzeImage(lines2, words2, activeBmp.getWidth(), activeBmp.getHeight(), isFaculty);
                        if (res2.slots.size() >= best.slots.size()) best = res2;
                        else mergeMissingIntoResult(best, res2);
                    }
                } finally {
                    gray2.recycle();
                }
            }
        }

        try {
            // Pass B: Crisp high-contrast B&W strips colored yellow/blue/purple/green/maroon cell backgrounds!
            Bitmap crispBw = applyContrastCopy(activeBmp, 2.0f, true, 26f);
            try {
                Text ocrBw = Tasks.await(recognizer.process(InputImage.fromBitmap(crispBw, 0)), 30, TimeUnit.SECONDS);
                List<OcrToken> linesBw = flattenLines(ocrBw);
                List<OcrToken> wordsBw = flattenWords(ocrBw);
                if (!linesBw.isEmpty()) {
                    ImageResult resBw = analyzeImage(linesBw, wordsBw, activeBmp.getWidth(), activeBmp.getHeight(), isFaculty);
                    mergeMissingIntoResult(best, resBw);
                }
            } finally {
                crispBw.recycle();
            }
        } finally {
            if (ownsActive && activeBmp != oriented) activeBmp.recycle();
        }

        return best;
    }

    private static Bitmap cropAndUpscale(Bitmap src, int left, int top, int right, int bottom, int targetMaxSide) {
        int l = Math.max(0, Math.min(src.getWidth() - 1, left));
        int t = Math.max(0, Math.min(src.getHeight() - 1, top));
        int w = Math.max(1, Math.min(src.getWidth() - l, right - l));
        int h = Math.max(1, Math.min(src.getHeight() - t, bottom - t));
        Bitmap cropped = Bitmap.createBitmap(src, l, t, w, h);
        int maxDim = Math.max(cropped.getWidth(), cropped.getHeight());
        if (maxDim < targetMaxSide) {
            float scale = Math.min(2.5f, targetMaxSide / (float) maxDim);
            Bitmap scaled = Bitmap.createScaledBitmap(cropped,
                    Math.max(1, Math.round(cropped.getWidth() * scale)),
                    Math.max(1, Math.round(cropped.getHeight() * scale)), true);
            if (scaled != cropped) cropped.recycle();
            return scaled;
        }
        return cropped;
    }

    private static int findPortalTableHeaderY(List<OcrToken> lines, List<OcrToken> words,
                                              int imgW, int imgH, boolean skipForFaculty) {
        if (skipForFaculty) return Integer.MAX_VALUE;
        List<Anchor> initialRows = findStudentRowAnchors(words, lines, imgW, 0);
        int lastGridRowY = initialRows.isEmpty() ? -1 : initialRows.get(initialRows.size() - 1).pos;
        Map<Integer, List<OcrToken>> headerRowCandidates = new LinkedHashMap<>();
        int rowBucket = Math.max(24, imgH / 40);

        for (OcrToken l : lines) {
            String low = l.text.toLowerCase(Locale.US);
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
        int tableHeaderY = Integer.MAX_VALUE;
        for (List<OcrToken> group : headerRowCandidates.values()) {
            if (group.size() >= 2) {
                for (OcrToken gl : group) tableHeaderY = Math.min(tableHeaderY, gl.box.top);
            }
        }
        return tableHeaderY;
    }

    private static void mergeMissingIntoResult(ImageResult target, ImageResult extra) {
        Map<String, ParsedSlot> byKey = new LinkedHashMap<>();
        for (ParsedSlot s : target.slots) {
            byKey.put(s.dayOrder + "_" + s.startHour(), s);
        }
        for (ParsedSlot ex : extra.slots) {
            String key = ex.dayOrder + "_" + ex.startHour();
            if (!byKey.containsKey(key)) {
                target.slots.add(ex);
                byKey.put(key, ex);
            } else {
                ParsedSlot cur = byKey.get(key);
                if (cur.room.isEmpty() && !ex.room.isEmpty()) cur.room = ex.room;
                if (cur.sectionKey.isEmpty() && !ex.sectionKey.isEmpty()) cur.sectionKey = ex.sectionKey;
            }
        }
        for (Map.Entry<String, String> e : extra.tableRooms.entrySet()) {
            if (!target.tableRooms.containsKey(e.getKey()) && !e.getValue().isEmpty()) {
                target.tableRooms.put(e.getKey(), e.getValue());
            }
        }
    }

    private static Rect computeAutoCropRect(List<OcrToken> lines, List<OcrToken> words, int imgW, int imgH) {
        List<Anchor> rows = findRowAnchors(words, lines, imgW);
        if (rows.size() < 2) return null;

        int minX = imgW, minY = imgH, maxX = 0, maxY = 0;
        int rowStep = computeMedianStep(rows, Math.max(48, imgH / 9));
        int firstRowTop = Math.max(0, rows.get(0).pos - (int) (rowStep * 1.35f));

        for (OcrToken l : lines) {
            String low = l.text.toLowerCase(Locale.US);
            boolean isChrome = low.contains("sis.kalasalingam") || low.contains("https://")
                    || low.contains("designed and maintained") || low.contains("version 1.0");
            if (isChrome) continue;
            if (l.box.bottom < firstRowTop) continue;
            boolean relevant = parseDayOrder(l.text) > 0
                    || !extractCourseCode(l.text).isEmpty()
                    || TIME_HHMM_PATTERN.matcher(l.text).find()
                    || RANGE_HOUR_PATTERN.matcher(l.text).find()
                    || low.contains("academic semester") || low.contains("course code")
                    || low.contains("room no") || low.contains("registration details")
                    || low.contains("section ") || low.contains("day") || low.contains("periods/week");
            if (!relevant) continue;
            minX = Math.min(minX, l.box.left);
            minY = Math.min(minY, l.box.top);
            maxX = Math.max(maxX, l.box.right);
            maxY = Math.max(maxY, l.box.bottom);
        }

        if (minX >= maxX || minY >= maxY) return null;
        int padX = Math.max(20, Math.round(imgW * 0.03f));
        int padY = Math.max(20, Math.round(imgH * 0.03f));
        int l = Math.max(0, minX - padX);
        int t = Math.max(0, minY - padY);
        int r = Math.min(imgW, maxX + padX);
        int b = Math.min(imgH, maxY + padY);
        return new Rect(l, t, r, b);
    }

    private static List<OcrToken> flattenLines(Text ocr) {
        List<OcrToken> out = new ArrayList<>();
        for (Text.TextBlock block : ocr.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect r = line.getBoundingBox();
                String t = line.getText();
                if (r != null && t != null && !t.trim().isEmpty()) out.add(new OcrToken(t, r));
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
                        if (r != null && t != null && !t.trim().isEmpty()) out.add(new OcrToken(t, r));
                    }
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
        return out;
    }

    // ---- Universal Course Code extractor ----

    private static String extractCourseCode(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String upper = raw.toUpperCase(Locale.US);
        Matcher m = COURSE_CODE_PATTERN.matcher(upper);
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1);
            String dept = m.group(2);
            String rawDigits = m.group(3);
            String suffix = m.group(4) == null ? "" : m.group(4);

            if (dept.equals("ROOM") || dept.equals("RM") || dept.equals("LAB") || dept.equals("HALL")
                    || dept.equals("BLOCK") || dept.equals("FLOOR") || dept.equals("SEM") || dept.equals("DAY")
                    || dept.equals("YEAR") || dept.equals("SEC") || dept.equals("SLOT") || dept.equals("PAGE")
                    || dept.equals("EVEN") || dept.equals("ODD") || dept.equals("CBCS") || dept.equals("TIME")
                    || dept.equals("CODE") || dept.equals("COMP") || dept.equals("CR") || dept.equals("LH")
                    || dept.equals("SH") || dept.equals("CC") || dept.equals("AB")) {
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

    /** Student-only room normalizer: rejects SIS unassigned placeholders (0) and (1) while keeping real rooms. */
    static String normalizeStudentRoom(String raw) {
        String r = ClassEntry.normalizeRoom(raw);
        if (r.isEmpty()) return "";
        String bare = r.replaceAll("^[\\(\\[]+|[\\)\\]]+$", "").trim();
        if (bare.matches("^[01]$")) return "";
        return r;
    }

    /** Student-only course code extraction with safe OCR lookalike fixes (e.g. 1ED100 -> IED100). */
    static String extractStudentCourseCode(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String fixed = raw.toUpperCase(Locale.US)
                .replaceAll("(?<![A-Z0-9])[1L](?=(?:ED|NT|OT|EE|CE|SC)\\d{3})", "I");
        String code = extractCourseCode(fixed);
        if (!code.isEmpty()) return code;
        return extractCourseCode(raw);
    }

    /** Balanced parenthesis extractor so nested strings like "(11405 (Mon); 11311 (Tue))" stay intact. */
    private static String extractFirstBalancedParen(String text) {
        if (text == null) return "";
        int start = text.indexOf('(');
        if (start < 0) return "";
        int depth = 0;
        for (int i = start; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '(') depth++;
            else if (ch == ')') {
                depth--;
                if (depth == 0) {
                    return text.substring(start + 1, i).replaceAll("\\s+", " ").trim();
                }
            }
        }
        // Fallback if OCR clipped final ')' on a tight cell (e.g. "(11405 (Mon); 11311 (Tue)")
        String tail = text.substring(start + 1).replaceAll("\\s+", " ").trim();
        if (tail.matches(".*\\d{3,5}.*;.*\\d{3,5}.*")) {
            return tail.replaceAll("\\)+$", "").trim();
        }
        return "";
    }

    /** Strict course-code guard: blocks "CSE218", "CSE218 or CSE111", "ADS206", etc. from EVER becoming a room! */
    private static boolean looksLikeCourseCodeRoom(String candidate) {
        if (candidate == null || candidate.trim().isEmpty()) return false;
        String clean = candidate.trim();
        String low = clean.toLowerCase(Locale.US);

        // If it contains explicit venue keyword WITH a real location (e.g. "CompBlk Ground Floor", "TPO Lab", "DSP Lab 325"), allow
        boolean hasVenueWord = isDescriptiveLocation(low)
                || NAMED_LAB_NO_DIGIT_PATTERN.matcher(clean).find()
                || NAMED_VENUE_PATTERN.matcher(clean).find();
        if (hasVenueWord && !low.contains(" or ")) return false;

        // If it matches a course code like CSE218 / CSE111 / 21CSE209J
        String upper = clean.toUpperCase(Locale.US);
        if (COURSE_CODE_PATTERN.matcher(upper).find()) {
            // Strip every course code token & connectors ("or", "and", "/", ",", "-", "slot", "theory")
            String stripped = COURSE_CODE_PATTERN.matcher(upper).replaceAll(" ");
            stripped = stripped.replaceAll("\\b(OR|AND|SLOT|THEORY|PRACTICAL|LAB)\\b", " ");
            stripped = stripped.replaceAll("[^A-Z0-9]", "").trim();
            if (stripped.isEmpty()) return true;
        }
        return false;
    }

    /** Student Portal guard: rejects (DSB), (EXSEL), (SKILL), and any course code like (CSE218 or CSE111)! */
    private static boolean isValidStudentParenRoom(String inside) {
        if (inside == null || inside.isEmpty()) return false;
        if (looksLikeCourseCodeRoom(inside)) return false;
        if (inside.matches(".*\\d.*")) return true;
        String low = inside.toLowerCase(Locale.US);
        if (low.equals("dsb") || low.equals("exsel") || low.equals("skill") || low.equals("mde")
                || low.equals("lab") || low.equals("theory") || low.equals("practical") || low.equals("lunch")) {
            return false;
        }
        return isDescriptiveLocation(low) || NAMED_LAB_NO_DIGIT_PATTERN.matcher(inside).find();
    }

    // ---- Full Venue extractor (preserves 8501-A, 8501-B, 8501A, 11310A, TPO Lab, DSP Lab 325, CompBlk Ground Floor) ----

    private static String extractVenueFromLine(String rawLine, String courseCode, boolean allowSectionMatch) {
        if (rawLine == null) return "";
        String line = rawLine.trim();
        if (line.isEmpty()) return "";
        String low = line.toLowerCase(Locale.US);

        if (low.equals("lab") || low.equals("practical") || low.equals("theory")) return "";
        if (!allowSectionMatch && SECTION_CODE_PATTERN.matcher(line).matches()) return "";
        if (looksLikeCourseCodeRoom(line)) return "";

        // 1) Descriptive campus locations (CompBlk Ground Floor, Seminar Hall, Block A, etc.)
        if (isDescriptiveLocation(low)) {
            return ClassEntry.normalizeRoom(line);
        }

        // 2) Named lab / room WITH digits: LAB 305, DSP Lab 325, AB-204, CR-12
        Matcher mNamed = NAMED_VENUE_PATTERN.matcher(line);
        if (mNamed.find()) {
            return ClassEntry.normalizeRoom(mNamed.group(1));
        }

        // 3) Named lab WITHOUT digits: TPO Lab, DSP Lab, AI Lab, ML Lab, CSE Lab, Seminar Hall
        Matcher mLabNoNum = NAMED_LAB_NO_DIGIT_PATTERN.matcher(line);
        if (mLabNoNum.find()) {
            return ClassEntry.normalizeRoom(mLabNoNum.group(1));
        }

        // 4) Single-letter prefixed rooms: B-102, A-204
        Matcher mDash = LETTER_DASH_ROOM_PATTERN.matcher(line);
        if (mDash.find()) {
            String candidate = mDash.group(1).toUpperCase(Locale.US);
            if (!isPartOfCourseCode(candidate, courseCode)) {
                return ClassEntry.normalizeRoom(candidate);
            }
        }

        // 5) Numeric rooms with optional space/hyphen + letter suffix: 8501-A, 8501-B, 8501A, 11310A, 11407, 305A
        Matcher mNum = ALPHA_ROOM_PATTERN.matcher(line);
        while (mNum.find()) {
            String candidate = mNum.group(1).trim();
            String compact = candidate.replaceAll("[\\s\\-–—]+", "").toUpperCase(Locale.US);
            if (isPartOfCourseCode(compact, courseCode)) continue;
            if (compact.matches("^\\d{4,5}[A-Z]?$") || compact.matches("^\\d{3}[A-Z]$")) {
                return ClassEntry.normalizeRoom(candidate);
            }
        }
        return "";
    }

    private static boolean isPartOfCourseCode(String candidate, String courseCode) {
        if (courseCode == null || courseCode.isEmpty()) return false;
        String cleanCand = candidate.replaceAll("[^A-Z0-9]", "").toUpperCase(Locale.US);
        String cleanCode = courseCode.replaceAll("[^A-Z0-9]", "").toUpperCase(Locale.US);
        return !cleanCand.isEmpty() && cleanCode.contains(cleanCand);
    }

    private static boolean isDescriptiveLocation(String low) {
        return low.contains("compblk") || low.contains("floor") || low.contains("block")
                || low.contains("hall") || low.contains("audi") || low.contains("wing")
                || low.contains("annex") || low.contains("workshop") || low.contains("studio")
                || low.contains("center") || low.contains("centre") || low.contains("seminar");
    }

    // ---- Per-image classification & partitioning ----

    private static ImageResult analyzeImage(List<OcrToken> lines, List<OcrToken> words,
                                            int imgW, int imgH, boolean isFacultyMode) {
        ImageResult res = new ImageResult();

        List<Anchor> initialRows = findRowAnchors(words, lines, imgW);
        int lastGridRowY = initialRows.isEmpty() ? -1 : initialRows.get(initialRows.size() - 1).pos;

        int parenRoomHits = 0;
        int sisCellPatternHits = 0;
        int sisHeaderTimeHits = 0;
        Map<Integer, List<OcrToken>> headerRowCandidates = new LinkedHashMap<>();
        int rowBucket = Math.max(24, imgH / 40);

        for (OcrToken l : lines) {
            String low = l.text.toLowerCase(Locale.US);
            String paren = extractFirstBalancedParen(l.text);
            if (!paren.isEmpty() && isValidStudentParenRoom(paren) && !extractStudentCourseCode(l.text).isEmpty()) {
                parenRoomHits++;
            }
            if (!paren.isEmpty() && !extractStudentCourseCode(l.text).isEmpty()
                    && paren.trim().matches("^\\d{1,5}.*$")) {
                sisCellPatternHits++;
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
        if (!isFacultyMode && !res.isFacultySheet) {
            for (OcrToken w : words) {
                if (w.cy() < imgH * 0.45f) {
                    String norm = normalizeStudentTimeText(w.text);
                    if (norm.matches(".*\\b(0?[7-9]|1[0-2]|0?[1-6])[:.]00\\b.*")) {
                        sisHeaderTimeHits++;
                    }
                }
            }
        }
        if (!isFacultyMode && !res.isFacultySheet
                && (parenRoomHits >= 2 || sisCellPatternHits >= 3 || sisHeaderTimeHits >= 4)) {
            res.isPersonalPortal = true;
        }

        int tableHeaderY = Integer.MAX_VALUE;
        if (!isFacultyMode && !res.isFacultySheet) {
            for (List<OcrToken> group : headerRowCandidates.values()) {
                if (group.size() >= 2) {
                    int minTop = Integer.MAX_VALUE;
                    for (OcrToken gl : group) minTop = Math.min(minTop, gl.box.top);
                    if (minTop < tableHeaderY) tableHeaderY = minTop;
                    res.isPersonalPortal = true;
                }
            }
            if (tableHeaderY == Integer.MAX_VALUE && lastGridRowY > 0) {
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

        if (!metaLines.isEmpty() && !res.isFacultySheet && !isFacultyMode) {
            res.tableRooms = extractTableRoomsOnly(metaLines, imgW);
        }
        boolean strictFaculty = isFacultyMode || res.isFacultySheet;
        res.slots = extractGrid(gridWords, gridLines, tableHeaderY, imgW, imgH, strictFaculty);
        return res;
    }

    // ---- Uniform Word-Level Grid Solver ----

    private static List<ParsedSlot> extractGrid(List<OcrToken> words, List<OcrToken> lines,
                                                int tableHeaderY, int imgW, int imgH,
                                                boolean strictFaculty) {
        List<Anchor> rawRows = strictFaculty
                ? findRowAnchors(words, lines, imgW)
                : findStudentRowAnchors(words, lines, imgW, 0);
        if (rawRows.isEmpty()) return new ArrayList<>();

        int rowStep = computeMedianStep(rawRows, Math.max(48, imgH / 9));
        List<Anchor> rows = completeRows(rawRows, rowStep, words, tableHeaderY, imgH);

        int firstRowY = rows.get(0).pos;
        int gridTop = firstRowY - (int) (rowStep * 0.55f);
        int lastRowBottom = rows.get(rows.size() - 1).pos + (int) (rowStep * 0.85f);
        int gridBottom = tableHeaderY < Integer.MAX_VALUE ? Math.min(lastRowBottom, tableHeaderY - 6) : lastRowBottom;

        List<Anchor> rawCols;
        if (strictFaculty) {
            rawCols = findColAnchors(words, gridTop + (int) (rowStep * 0.15f), imgW);
            if (rawCols.size() < 3) rawCols = findColAnchors(lines, gridTop + (int) (rowStep * 0.15f), imgW);
            if (rawCols.isEmpty()) rawCols = findColAnchors(words, firstRowY + 10, imgW);
        } else {
            int studentHeaderMaxY = Math.max(gridTop + (int) (rowStep * 0.15f), firstRowY - (int) (rowStep * 0.25f));
            List<Anchor> lineCols = findStudentColAnchors(lines, studentHeaderMaxY, imgW);
            List<Anchor> wordCols = findStudentColAnchors(words, studentHeaderMaxY, imgW);
            rawCols = (wordCols.size() > lineCols.size()) ? wordCols : lineCols;
            if (rawCols.isEmpty()) {
                rawCols = findStudentColAnchors(lines, firstRowY + 10, imgW);
            }
            if (rawCols.isEmpty()) {
                rawCols = findStudentColAnchors(words, firstRowY + 10, imgW);
            }
            rawCols = enforceMonotonicCols(rawCols);
        }
        if (rawCols.isEmpty()) return new ArrayList<>();

        int defaultDur = inferDefaultDuration(rawCols);
        int colStep = computeMedianColStep(rawCols, Math.max(60, imgW / 12));
        List<Anchor> cols = strictFaculty
                ? completeCols(rawCols, colStep, defaultDur, words, gridTop, gridBottom, imgW)
                : completeStudentCols(rawCols, colStep, defaultDur, words, gridTop, gridBottom, imgW);

        int[] rowBounds = buildMidpointBounds(rows, gridTop - (int) (rowStep * 0.15f), gridBottom);
        int[] colBounds = buildMidpointBounds(cols,
                cols.get(0).pos - (int) (colStep * 0.55f),
                Math.min(imgW, cols.get(cols.size() - 1).pos + (int) (colStep * 0.65f)));

        Map<String, List<OcrToken>> cellWords = new LinkedHashMap<>();
        for (OcrToken w : words) {
            int wy = w.cy(), wx = w.cx();
            if (wy < rowBounds[0] || wy > rowBounds[rows.size()]) continue;
            if (wx < colBounds[0] || wx > colBounds[cols.size()]) continue;

            if (strictFaculty) {
                if (parseDayOrder(w.text) > 0) continue;
            } else {
                if (parseStudentDayOrder(w.text) > 0) continue;
            }
            String low = w.text.toLowerCase(Locale.US).trim();
            if (low.equals("day") || low.equals("time")) continue;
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

            if (strictFaculty) {
                // STRICT 3-LINE FACULTY PARSER (never runs PAREN_ROOM_PATTERN!)
                // Line 1 = full course code (keeps (EXSEL), (SKILL), - LAB)
                // Line 2 = full section/class name (PG1, CBCS EXS4, 24S17, 24S10, 25S07, RACS 18)
                // Line 3+ = full venue detail (8501-A, 8501-B, DSP Lab 325, CompBlk Ground Floor, 11407)
                int codeLineIdx = -1;
                for (int i = 0; i < cellLineTexts.size(); i++) {
                    if (!extractCourseCode(cellLineTexts.get(i)).isEmpty()) {
                        codeLineIdx = i;
                        break;
                    }
                }
                if (codeLineIdx >= 0) {
                    String line1 = cellLineTexts.get(codeLineIdx).trim().replaceAll("\\s+", " ");
                    s.courseCode = line1.toUpperCase(Locale.US);
                } else {
                    s.courseCode = code;
                }

                List<String> remaining = new ArrayList<>();
                for (int i = Math.max(0, codeLineIdx + 1); i < cellLineTexts.size(); i++) {
                    String t = cellLineTexts.get(i).trim().replaceAll("\\s+", " ");
                    if (!t.isEmpty()) remaining.add(t);
                }

                if (remaining.size() >= 2) {
                    s.sectionKey = remaining.get(0);
                    StringBuilder roomSb = new StringBuilder();
                    for (int i = 1; i < remaining.size(); i++) {
                        if (roomSb.length() > 0) roomSb.append(' ');
                        roomSb.append(remaining.get(i));
                    }
                    String rawRoom = roomSb.toString().trim();
                    String checked = extractVenueFromLine(rawRoom, code, true);
                    s.room = ClassEntry.normalizeRoom(checked.isEmpty() ? rawRoom : checked);
                } else if (remaining.size() == 1) {
                    String only = remaining.get(0);
                    String maybeRoom = extractVenueFromLine(only, code, false);
                    if (!maybeRoom.isEmpty()) {
                        s.room = maybeRoom;
                    } else {
                        s.sectionKey = only;
                    }
                }
            } else {
                // STUDENT MODE: pure course code only!
                s.courseCode = extractStudentCourseCode(fullText);

                // 1) Balanced nested parentheses check with strict (DSB)/(EXSEL)/(SKILL) guard + (0)/(1) rejection
                String parenInside = extractFirstBalancedParen(fullText);
                if (!parenInside.isEmpty() && isValidStudentParenRoom(parenInside)) {
                    String normalized = normalizeStudentRoom(parenInside);
                    if (!normalized.isEmpty()) {
                        s.room = normalized;
                    }
                }

                // 2) Walk BOTTOM-UP across lines in cell to capture full venue (TPO Lab, 11311, 8205, 8501-A)
                if (s.room.isEmpty()) {
                    for (int i = cellLineTexts.size() - 1; i >= 0; i--) {
                        String found = normalizeStudentRoom(extractVenueFromLine(cellLineTexts.get(i), s.courseCode, false));
                        if (!found.isEmpty()) {
                            s.room = found;
                            break;
                        }
                    }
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
        for (int i = 1; i < n; i++) b[i] = (anchors.get(i - 1).pos + anchors.get(i).pos) / 2;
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

    /** Real campus periods are 50 minutes (10-min transit gap between hours). */
    private static int inferDefaultDuration(List<Anchor> cols) {
        for (Anchor c : cols) {
            int d = c.endMin - c.value;
            if (d == 50 || d == 45 || d == 55) return d;
        }
        return 50;
    }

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
                boolean hasText = false;
                for (OcrToken w : words) {
                    if (Math.abs(w.cy() - estY) <= rowStep * 0.45f) { hasText = true; break; }
                }
                if (hasText || (d > found.get(0).value && d < found.get(found.size() - 1).value)) {
                    out.add(new Anchor(d, 0, estY));
                }
            }
        }
        Collections.sort(out, Comparator.comparingInt(a -> a.pos));
        return out;
    }

    private static List<Anchor> completeCols(List<Anchor> found, int colStep, int defaultDur,
                                             List<OcrToken> words, int gridTop, int gridBottom, int imgW) {
        Map<Integer, Anchor> byHour = new LinkedHashMap<>();
        for (Anchor c : found) byHour.put(c.value / 60, c);

        int minHour = found.get(0).value / 60;
        int maxHour = found.get(found.size() - 1).value / 60;
        int minPos = found.get(0).pos;
        int maxPos = found.get(found.size() - 1).pos;

        for (int i = 1; i < found.size(); i++) {
            Anchor prev = found.get(i - 1);
            Anchor next = found.get(i);
            int ph = prev.value / 60, nh = next.value / 60;
            int gapHours = nh - ph;
            if (gapHours >= 2 && gapHours <= 5) {
                for (int h = ph + 1; h < nh; h++) {
                    if (!byHour.containsKey(h)) {
                        float frac = (float) (h - ph) / (float) gapHours;
                        byHour.put(h, new Anchor(h * 60, h * 60 + defaultDur, Math.round(prev.pos + frac * (next.pos - prev.pos))));
                    }
                }
            }
        }

        int curMaxH = maxHour, curMaxX = maxPos;
        while (curMaxH < 19 && curMaxX + colStep * 0.5f < imgW) {
            int nextH = curMaxH + 1, nextX = curMaxX + colStep;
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
                curMaxH = nextH; curMaxX = nextX;
            } else break;
        }

        if (minHour > 7 && minPos - colStep > imgW * 0.08f) {
            int prevH = minHour - 1, prevX = minPos - colStep;
            boolean hasGridWord = false;
            for (OcrToken w : words) {
                if (w.cy() < gridTop || w.cy() > gridBottom) continue;
                if (Math.abs(w.cx() - prevX) <= colStep * 0.55f && !extractCourseCode(w.text).isEmpty()) {
                    hasGridWord = true;
                    break;
                }
            }
            if (hasGridWord) byHour.put(prevH, new Anchor(prevH * 60, prevH * 60 + defaultDur, prevX));
        }

        List<Anchor> out = new ArrayList<>(byHour.values());
        Collections.sort(out, Comparator.comparingInt(a -> a.pos));
        return out;
    }

    /** Student-only column completion: recovers multiple missing left/right columns accurately. */
    private static List<Anchor> completeStudentCols(List<Anchor> found, int colStep, int defaultDur,
                                                    List<OcrToken> words, int gridTop, int gridBottom, int imgW) {
        Map<Integer, Anchor> byHour = new LinkedHashMap<>();
        for (Anchor c : found) byHour.put(c.value / 60, c);

        int minHour = found.get(0).value / 60;
        int maxHour = found.get(found.size() - 1).value / 60;
        int minPos = found.get(0).pos;
        int maxPos = found.get(found.size() - 1).pos;

        // Fill any interior gaps cleanly
        for (int i = 1; i < found.size(); i++) {
            Anchor prev = found.get(i - 1);
            Anchor next = found.get(i);
            int ph = prev.value / 60, nh = next.value / 60;
            int gapHours = nh - ph;
            if (gapHours >= 2 && gapHours <= 6) {
                for (int h = ph + 1; h < nh; h++) {
                    if (!byHour.containsKey(h)) {
                        float frac = (float) (h - ph) / (float) gapHours;
                        byHour.put(h, new Anchor(h * 60, h * 60 + defaultDur, Math.round(prev.pos + frac * (next.pos - prev.pos))));
                    }
                }
            }
        }

        // Expand right for trailing periods (up to 7 PM)
        int curMaxH = maxHour, curMaxX = maxPos;
        while (curMaxH < 19 && curMaxX + colStep * 0.45f < imgW) {
            int nextH = curMaxH + 1, nextX = curMaxX + colStep;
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
            } else break;
        }

        // Expand left for ALL missing morning periods (down to 7 AM)
        int curMinH = minHour, curMinX = minPos;
        while (curMinH > 7 && curMinX - colStep > imgW * 0.06f) {
            int prevH = curMinH - 1, prevX = curMinX - colStep;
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
                curMinH = prevH;
                curMinX = prevX;
            } else break;
        }

        List<Anchor> out = new ArrayList<>(byHour.values());
        Collections.sort(out, Comparator.comparingInt(a -> a.pos));
        return out;
    }

    /** Student-only header OCR cleanup for lookalike digits/colons (e.g. O9;00 -> 09:00). */
    private static String normalizeStudentTimeText(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("([0-9OolI|])\\s*[;]\\s*([0-9OolI|]{2})", "$1:$2");
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean nearDigit = (i > 0 && (Character.isDigit(s.charAt(i - 1)) || s.charAt(i - 1) == ':'))
                    || (i + 1 < s.length() && (Character.isDigit(s.charAt(i + 1)) || s.charAt(i + 1) == ':'));
            if (nearDigit && (ch == 'O' || ch == 'o')) sb.append('0');
            else if (nearDigit && (ch == 'I' || ch == 'l' || ch == '|')) sb.append('1');
            else sb.append(ch);
        }
        return sb.toString();
    }

    private static List<Anchor> findStudentColAnchors(List<OcrToken> tokens, int maxHeaderY, int imgW) {
        List<OcrToken> headerCandidates = new ArrayList<>();
        for (OcrToken t : tokens) {
            if (t.cy() > maxHeaderY) continue;
            String norm = normalizeStudentTimeText(t.text);
            if (RANGE_HOUR_PATTERN.matcher(norm).find() || TIME_HHMM_PATTERN.matcher(norm).find()) {
                headerCandidates.add(new OcrToken(norm, t.box));
            }
        }
        if (headerCandidates.isEmpty()) return new ArrayList<>();

        Collections.sort(headerCandidates, Comparator.comparingInt(OcrToken::cx));
        List<List<OcrToken>> colGroups = new ArrayList<>();
        // Tighter cluster threshold keeps narrow 12-column mobile SIS headers (09:00 vs 10:00) separate!
        int clusterThresh = Math.max(18, imgW / 26);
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
        int lastStartMin = -1;
        for (List<OcrToken> g : colGroups) {
            Collections.sort(g, Comparator.comparingInt(OcrToken::cy).thenComparingInt(OcrToken::cx));
            StringBuilder sb = new StringBuilder();
            int avgX = 0;
            for (OcrToken l : g) {
                sb.append(l.text).append(' ');
                avgX += l.cx();
            }
            avgX /= g.size();
            List<int[]> multiRanges = parseStudentTimeRanges(sb.toString().trim(), lastStartMin);
            for (int rIdx = 0; rIdx < multiRanges.size(); rIdx++) {
                int[] range = multiRanges.get(rIdx);
                int estX;
                if (multiRanges.size() == 1) {
                    estX = avgX;
                } else {
                    int minLeft = Integer.MAX_VALUE, maxRight = 0;
                    for (OcrToken l : g) {
                        minLeft = Math.min(minLeft, l.box.left);
                        maxRight = Math.max(maxRight, l.box.right);
                    }
                    estX = minLeft + (int) ((rIdx + 0.5f) * (maxRight - minLeft) / multiRanges.size());
                }
                anchors.add(new Anchor(range[0], range[1], estX));
                lastStartMin = range[0];
            }
        }

        Collections.sort(anchors, Comparator.comparingInt(a -> a.pos));
        Map<Integer, Anchor> dedup = new LinkedHashMap<>();
        for (Anchor a : anchors) {
            int hourKey = a.value / 60;
            if (!dedup.containsKey(hourKey)) dedup.put(hourKey, a);
        }
        return new ArrayList<>(dedup.values());
    }

    private static List<int[]> parseStudentTimeRanges(String raw, int prevStartMin) {
        List<int[]> out = new ArrayList<>();
        // 1) Explicit hyphenated HH:MM - HH:MM pairs first (exact SIS Portal format!)
        Pattern pairPat = Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?\\s*(?:[-–—]+|\\bto\\b)\\s*(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?", Pattern.CASE_INSENSITIVE);
        Matcher mp = pairPat.matcher(raw);
        int runningPrev = prevStartMin;
        while (mp.find()) {
            int h1 = Integer.parseInt(mp.group(1)), m1 = Integer.parseInt(mp.group(2));
            String mer1 = mp.group(3);
            int h2 = Integer.parseInt(mp.group(4)), m2 = Integer.parseInt(mp.group(5));
            String mer2 = mp.group(6);
            if (h1 > 23 || m1 > 59 || h2 > 23 || m2 > 59) continue;

            if (mer1 != null) {
                String up = mer1.toUpperCase(Locale.US);
                if (up.equals("PM") && h1 < 12) h1 += 12;
                if (up.equals("AM") && h1 == 12) h1 = 0;
            } else if (mer2 != null && mer2.equalsIgnoreCase("PM") && h1 >= 1 && h1 <= 11 && h1 < 12) {
                if (h1 <= h2 || h1 <= 7) h1 += 12;
            } else if (h1 >= 1 && h1 <= 6) {
                h1 += 12;
            } else if (runningPrev >= 12 * 60 && h1 >= 1 && h1 <= 7) {
                h1 += 12;
            }

            if (mer2 != null) {
                String up = mer2.toUpperCase(Locale.US);
                if (up.equals("PM") && h2 < 12) h2 += 12;
                if (up.equals("AM") && h2 == 12) h2 = 0;
            } else if (h2 >= 1 && h2 <= 7) {
                h2 += 12;
            }

            int s = h1 * 60 + m1;
            int e = h2 * 60 + m2;
            if (s % 60 == 50 && m1 == 50) {
                // Keep real non-:00 slot if it's a valid 45-55 min period (e.g. 12:50-01:40)
                if (!(e - s >= 40 && e - s <= 55)) s = (s / 60 + 1) * 60;
            }
            if (e <= s) e = s + 50;
            if (e - s == 60 && s % 60 == 0 && e % 60 == 0) e = s + 50;
            out.add(new int[]{s, e});
            runningPrev = s;
        }
        if (!out.isEmpty()) return out;

        // 2) Loose single/stacked HH:MM tokens — preserve consecutive :00 start times (never drop 10:00!)
        Matcher mTime = TIME_HHMM_PATTERN.matcher(raw);
        List<Integer> times = new ArrayList<>();
        while (mTime.find()) {
            int h = Integer.parseInt(mTime.group(1));
            int min = Integer.parseInt(mTime.group(2));
            String mer = mTime.group(3);
            if (h > 23 || min > 59) continue;
            if (mer != null) {
                String up = mer.toUpperCase(Locale.US);
                if (up.equals("PM") && h < 12) h += 12;
                if (up.equals("AM") && h == 12) h = 0;
            } else if (h >= 1 && h <= 6) {
                h += 12;
            } else if (runningPrev >= 12 * 60 && h >= 1 && h <= 7) {
                h += 12;
            }
            times.add(h * 60 + min);
        }
        if (!times.isEmpty()) {
            int i = 0;
            while (i < times.size()) {
                int s = times.get(i);
                // Skip stray trailing ":50" at the very start of a column
                if (out.isEmpty() && s % 60 == 50 && times.size() > 1) {
                    i++;
                    continue;
                }
                if (i + 1 < times.size()) {
                    int nxt = times.get(i + 1);
                    // Real start->end pair (e.g. 09:00 -> 09:50 or 09:00 -> 09:45)
                    if (nxt > s && nxt - s >= 35 && nxt - s <= 58) {
                        out.add(new int[]{s, nxt});
                        i += 2;
                        continue;
                    }
                    // Two consecutive :00 start times (09:00, 10:00) -> keep BOTH as separate periods!
                    if (s % 60 == 0 && nxt % 60 == 0 && nxt - s == 60) {
                        out.add(new int[]{s, s + 50});
                        i++;
                        continue;
                    }
                }
                if (s % 60 == 50) s = (s / 60 + 1) * 60;
                out.add(new int[]{s, s + 50});
                i++;
            }
            if (!out.isEmpty()) return out;
        }

        // 3) Fallback to simple hour ranges (e.g. "9-10", "12-1", "2-3")
        return parseAllTimeRanges(raw);
    }

    /** Keeps the longest strictly increasing time sequence left-to-right to drop stray OCR outliers. */
    private static List<Anchor> enforceMonotonicCols(List<Anchor> anchors) {
        if (anchors.size() <= 2) return anchors;
        int n = anchors.size();
        int[] dp = new int[n];
        int[] prev = new int[n];
        int bestLen = 0, bestEnd = 0;
        for (int i = 0; i < n; i++) {
            dp[i] = 1;
            prev[i] = -1;
            for (int j = 0; j < i; j++) {
                if (anchors.get(i).value > anchors.get(j).value && dp[j] + 1 > dp[i]) {
                    dp[i] = dp[j] + 1;
                    prev[i] = j;
                }
            }
            if (dp[i] > bestLen) {
                bestLen = dp[i];
                bestEnd = i;
            }
        }
        List<Anchor> lis = new ArrayList<>();
        for (int cur = bestEnd; cur != -1; cur = prev[cur]) lis.add(anchors.get(cur));
        Collections.reverse(lis);
        return lis;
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

    private static int parseDayOrder(String raw) {
        String s = raw.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        // OCR typo guard: "Dayl", "DayI", "Day|" -> Day 1
        if (s.matches("^(do|day order|day)\\s*[1li]$") || s.equals("dayl") || s.equals("dayi")) return 1;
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
                    g.add(t); placed = true; break;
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
            for (OcrToken l : g) { sb.append(l.text).append(' '); avgX += l.cx(); }
            avgX /= g.size();
            List<int[]> multiRanges = parseAllTimeRanges(sb.toString().trim());
            for (int rIdx = 0; rIdx < multiRanges.size(); rIdx++) {
                int[] range = multiRanges.get(rIdx);
                int estX = multiRanges.size() == 1 ? avgX
                        : g.get(0).box.left + (int) ((rIdx + 0.5f) * g.get(0).box.width() / multiRanges.size());
                anchors.add(new Anchor(range[0], range[1], estX));
            }
        }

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
            } else if (h >= 1 && h <= 6) h += 12;
            times.add(h * 60 + min);
        }
        if (times.size() >= 2) {
            // Pair strictly valid start times (ignore stray :50 end tokens shifted from previous column headers)
            List<Integer> filtered = new ArrayList<>();
            for (int t : times) {
                int min = t % 60;
                if (filtered.isEmpty() && min == 50) continue; // skip stray ending ":50" from neighbor column
                filtered.add(t);
            }
            if (filtered.size() >= 2) {
                for (int i = 0; i + 1 < filtered.size(); i += 2) {
                    int s = filtered.get(i), e = filtered.get(i + 1);
                    if (s % 60 == 50) s = (s / 60 + 1) * 60; // lock shifted :50 start to real :00
                    if (e <= s) e = s + 50;
                    if (e - s == 60 && s % 60 == 0 && e % 60 == 0) e = s + 50;
                    out.add(new int[]{s, e});
                }
                if (!out.isEmpty()) return out;
            }
        }
        if (times.size() == 1) {
            int s = times.get(0);
            if (s % 60 == 50) s = (s / 60 + 1) * 60;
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
            // Every 1-hour header slot (9-10, 10-11, 12-1, 2-3, etc.) is a real 50-min period
            int endMin = (h2 - h1 == 1) ? (h1 * 60 + 50) : (h2 * 60);
            out.add(new int[]{h1 * 60, endMin});
        }
        return out;
    }

    // ---- Bottom Portal table: STRICTLY extracts non-zero Room numbers ----

    private static Map<String, String> extractTableRoomsOnly(List<OcrToken> metaLines, int imgW) {
        Map<String, String> roomByCode = new HashMap<>();

        int colCodeX = -1, colFacultyX = -1, colRoomX = -1, colWaX = -1;
        int headerBandY = -1;
        for (OcrToken l : metaLines) {
            String low = l.text.toLowerCase(Locale.US);
            if (low.contains("course code") || (low.equals("code") && colCodeX < 0)) {
                colCodeX = l.cx(); headerBandY = Math.max(headerBandY, l.box.bottom);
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
            if (!code.isEmpty()) { codeAnchors.add(l); anchorCodes.add(code); }
        }
        if (codeAnchors.isEmpty()) return roomByCode;

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < codeAnchors.size(); i++) order.add(i);
        Collections.sort(order, Comparator.comparingInt(idx -> codeAnchors.get(idx).cy()));

        if (colFacultyX < 0) colFacultyX = (int) (imgW * 0.67f);
        if (colRoomX < 0) colRoomX = (int) (imgW * 0.80f);
        int roomLeft = (colFacultyX + colRoomX) / 2;
        int roomRight = colWaX > colRoomX ? (colRoomX + colWaX) / 2 : colRoomX + (colRoomX - colFacultyX) / 2;

        int botBoundBase = 180;
        if (order.size() >= 2) {
            List<Integer> gaps = new ArrayList<>();
            for (int k = 1; k < order.size(); k++) {
                int g = codeAnchors.get(order.get(k)).cy() - codeAnchors.get(order.get(k - 1)).cy();
                if (g > 20) gaps.add(g);
            }
            if (!gaps.isEmpty()) {
                Collections.sort(gaps);
                botBoundBase = Math.max(180, (int) (gaps.get(gaps.size() / 2) * 1.4f));
            }
        }

        for (int k = 0; k < order.size(); k++) {
            int curIdx = order.get(k);
            OcrToken anchor = codeAnchors.get(curIdx);
            String code = anchorCodes.get(curIdx);

            int topBound = (k == 0)
                    ? (headerBandY > 0 ? headerBandY : anchor.cy() - 45)
                    : (codeAnchors.get(order.get(k - 1)).cy() + anchor.cy()) / 2;
            int botBound = (k == order.size() - 1)
                    ? anchor.cy() + botBoundBase
                    : (anchor.cy() + codeAnchors.get(order.get(k + 1)).cy()) / 2;

            StringBuilder multiLineRoom = new StringBuilder();
            for (OcrToken l : metaLines) {
                if (l.cy() < topBound || l.cy() >= botBound) continue;
                int cx = l.cx();
                if (cx >= roomLeft && cx <= roomRight) {
                    String cleaned = ClassEntry.normalizeRoom(l.text);
                    if (cleaned.isEmpty()) continue;
                    String low = cleaned.toLowerCase(Locale.US);
                    if (low.contains("room") && !low.matches(".*\\d.*")) continue;
                    if (low.contains("whatsapp") || low.equals("no")) continue;
                    if (multiLineRoom.length() > 0) multiLineRoom.append(' ');
                    multiLineRoom.append(cleaned);
                }
            }
            if (multiLineRoom.length() > 0) {
                String full = ClassEntry.normalizeRoom(multiLineRoom.toString());
                if (!full.isEmpty() && !looksLikeCourseCodeRoom(full)) {
                    roomByCode.put(code, full);
                }
            }
        }
        return roomByCode;
    }

    // ---- Strict SIS-First Venue Mapper (Student) + Unchanged Faculty Parser ----

    private static String normalizeCodeKey(String code) {
        if (code == null) return "";
        return code.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "");
    }

    private static ParseResult mergeResults(List<ImageResult> results, boolean isFaculty) {
        Map<String, String> allTableRooms = new LinkedHashMap<>();
        boolean detectedFaculty = isFaculty;

        for (ImageResult r : results) {
            if (r.isFacultySheet) detectedFaculty = true;
            for (Map.Entry<String, String> e : r.tableRooms.entrySet()) {
                String rm = detectedFaculty ? ClassEntry.normalizeRoom(e.getValue()) : normalizeStudentRoom(e.getValue());
                String key = normalizeCodeKey(e.getKey());
                if (!rm.isEmpty() && !key.isEmpty() && !allTableRooms.containsKey(key)) {
                    allTableRooms.put(key, rm);
                }
            }
            for (ParsedSlot s : r.slots) {
                s.room = detectedFaculty ? ClassEntry.normalizeRoom(s.room) : normalizeStudentRoom(s.room);
            }
        }

        // FACULTY PATH — 100% untouched original logic
        if (detectedFaculty) {
            List<ParsedSlot> facultySlots = new ArrayList<>();
            for (ImageResult r : results) {
                facultySlots.addAll(r.slots);
            }
            for (ParsedSlot s : facultySlots) {
                if (s.room.isEmpty()) {
                    String fromTbl = allTableRooms.get(normalizeCodeKey(s.courseCode));
                    if (fromTbl != null && !fromTbl.isEmpty()) s.room = fromTbl;
                }
            }
            Map<String, String> knownRoomByKey = new LinkedHashMap<>();
            for (ParsedSlot s : facultySlots) {
                if (!s.courseCode.isEmpty() && !s.room.isEmpty()) {
                    String rKey = s.courseCode.toUpperCase(Locale.US) + "|" + s.sectionKey;
                    if (!knownRoomByKey.containsKey(rKey)) knownRoomByKey.put(rKey, s.room);
                }
            }
            for (ParsedSlot s : facultySlots) {
                if (!s.courseCode.isEmpty() && s.room.isEmpty()) {
                    String rKey = s.courseCode.toUpperCase(Locale.US) + "|" + s.sectionKey;
                    String known = knownRoomByKey.get(rKey);
                    if (known != null && !known.isEmpty()) s.room = known;
                }
            }
            Map<String, ClassEntry> dedup = new LinkedHashMap<>();
            Map<String, String> colorMap = new LinkedHashMap<>();
            int colorIdx = 0;
            Collections.sort(facultySlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                    .thenComparingInt(a -> a.startMin)
                    .thenComparing(a -> a.courseCode));
            for (ParsedSlot s : facultySlots) {
                String code = s.courseCode.trim().toUpperCase(Locale.US);
                if (code.isEmpty()) continue;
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
                            code, "", s.sectionKey,
                            ClassEntry.normalizeRoom(s.room), false, color
                    ));
                }
            }
            return new ParseResult(new ArrayList<>(dedup.values()), false, 100, false);
        }

        // STUDENT PATH — STRICT SIS-FIRST MAPPING (deterministic, exact period count)
        // Step 1: Pick the SIS Portal image as the ONLY source of truth for periods.
        // Prefer an explicitly detected SIS image if slot 0 isn't SIS; otherwise Image 1 (imageIndex == 0).
        ImageResult sisImage = null;
        for (ImageResult r : results) {
            if (r.isPersonalPortal && !r.slots.isEmpty()) {
                sisImage = r;
                break;
            }
        }
        if (sisImage == null) {
            for (ImageResult r : results) {
                if (r.imageIndex == 0 && !r.slots.isEmpty()) {
                    sisImage = r;
                    break;
                }
            }
        }
        if (sisImage == null) {
            for (ImageResult r : results) {
                if (!r.slots.isEmpty()) {
                    sisImage = r;
                    break;
                }
            }
        }

        if (sisImage == null) {
            return new ParseResult(new ArrayList<>(), false, 100, false);
        }

        // Copy SIS periods as the exact base list — Excel images NEVER add or remove periods!
        List<ParsedSlot> baseSlots = new ArrayList<>(sisImage.slots);

        // Collect ALL other uploaded images (Excel sheets) strictly as a venue lookup map.
        List<ParsedSlot> excelLookupSlots = new ArrayList<>();
        for (ImageResult r : results) {
            if (r != sisImage) {
                excelLookupSlots.addAll(r.slots);
            }
        }
        Collections.sort(excelLookupSlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                .thenComparingInt(a -> a.startMin)
                .thenComparing(a -> a.courseCode));

        // Build deterministic lookup maps from Excel sheets (exact slot -> day+code -> code)
        Map<String, String> excelByExactSlot = new LinkedHashMap<>();
        Map<String, String> excelByDayAndCode = new LinkedHashMap<>();
        Map<String, String> excelByCode = new LinkedHashMap<>();
        for (ParsedSlot ex : excelLookupSlots) {
            String rm = ClassEntry.normalizeRoom(ex.room);
            String cKey = normalizeCodeKey(ex.courseCode);
            if (cKey.isEmpty() || rm.isEmpty() || looksLikeCourseCodeRoom(rm)) continue;

            String slotKey = ex.dayOrder + "_" + ex.startHour() + "_" + cKey;
            String dayCodeKey = ex.dayOrder + "_" + cKey;
            if (!excelByExactSlot.containsKey(slotKey)) excelByExactSlot.put(slotKey, rm);
            if (!excelByDayAndCode.containsKey(dayCodeKey)) excelByDayAndCode.put(dayCodeKey, rm);
            if (!excelByCode.containsKey(cKey)) excelByCode.put(cKey, rm);
        }

        // Step 2: For every SIS period, map course code -> Excel venue (never drop valid venues).
        for (ParsedSlot s : baseSlots) {
            String cKey = normalizeCodeKey(s.courseCode);
            s.room = normalizeStudentRoom(s.room);
            if (!s.room.isEmpty() && looksLikeCourseCodeRoom(s.room)) {
                s.room = "";
            }
            if (s.room.isEmpty()) {
                String rm = excelByExactSlot.get(s.dayOrder + "_" + s.startHour() + "_" + cKey);
                if (rm != null) s.room = normalizeStudentRoom(rm);
            }
            if (s.room.isEmpty()) {
                String rm = excelByDayAndCode.get(s.dayOrder + "_" + cKey);
                if (rm != null) s.room = normalizeStudentRoom(rm);
            }
            if (s.room.isEmpty()) {
                String rm = excelByCode.get(cKey);
                if (rm != null) s.room = normalizeStudentRoom(rm);
            }
            // Fallback to SIS bottom Room column if present (rejecting 0 / 1 placeholders)
            if (s.room.isEmpty()) {
                String fromTbl = allTableRooms.get(cKey);
                if (fromTbl != null) {
                    String cleaned = normalizeStudentRoom(fromTbl);
                    if (!cleaned.isEmpty() && !looksLikeCourseCodeRoom(cleaned)) {
                        s.room = cleaned;
                    }
                }
            }
        }

        // Step 2b: Auto-fingerprint 2nd-Year Section (25S01..25S15 + 25-SHIP) when SIS shows (0)/(1)
        // Only fills STILL-EMPTY rooms — never overrides real SIS rooms or uploaded Excel sheet rooms!
        List<SecondYearVenueDb.QuerySlot> querySlots = new ArrayList<>(baseSlots.size());
        Map<String, Integer> dayCodeHourCount = new HashMap<>();
        for (ParsedSlot s : baseSlots) {
            querySlots.add(new SecondYearVenueDb.QuerySlot(s.dayOrder, s.startHour(), s.courseCode));
            String dck = s.dayOrder + "_" + SecondYearVenueDb.baseCode(s.courseCode);
            dayCodeHourCount.put(dck, dayCodeHourCount.getOrDefault(dck, 0) + 1);
        }
        SecondYearVenueDb.SectionMatch matchedSection = SecondYearVenueDb.matchSection(querySlots);
        if (matchedSection != null) {
            // Detect whether a slot belongs to a consecutive 2-hour block of the same course (lab)
            Map<String, List<Integer>> hoursByDayCode = new HashMap<>();
            for (ParsedSlot s : baseSlots) {
                String dck = s.dayOrder + "_" + SecondYearVenueDb.baseCode(s.courseCode);
                hoursByDayCode.computeIfAbsent(dck, k -> new ArrayList<>()).add(s.startHour());
            }
            for (ParsedSlot s : baseSlots) {
                if (!s.room.isEmpty()) continue;
                String dck = s.dayOrder + "_" + SecondYearVenueDb.baseCode(s.courseCode);
                List<Integer> hrs = hoursByDayCode.get(dck);
                boolean isMulti = hrs != null && (hrs.contains(s.startHour() - 1) || hrs.contains(s.startHour() + 1));
                String dbRoom = SecondYearVenueDb.lookupRoom(matchedSection, s.dayOrder, s.startHour(), s.courseCode, isMulti);
                if (!dbRoom.isEmpty()) {
                    s.room = normalizeStudentRoom(dbRoom);
                }
            }
        }

        // Step 3: Propagate any resolved venue across other SIS periods of the same course code.
        Map<String, String> knownRoomByCode = new LinkedHashMap<>();
        for (ParsedSlot s : baseSlots) {
            String cKey = normalizeCodeKey(s.courseCode);
            if (!cKey.isEmpty() && !s.room.isEmpty() && !knownRoomByCode.containsKey(cKey)) {
                knownRoomByCode.put(cKey, s.room);
            }
        }
        for (ParsedSlot s : baseSlots) {
            String cKey = normalizeCodeKey(s.courseCode);
            if (!cKey.isEmpty() && s.room.isEmpty()) {
                String known = knownRoomByCode.get(cKey);
                if (known != null && !known.isEmpty()) s.room = known;
            }
        }

        // Build final deterministic, deduplicated Student period list
        Map<String, ClassEntry> dedup = new LinkedHashMap<>();
        Map<String, String> colorMap = new LinkedHashMap<>();
        int colorIdx = 0;

        Collections.sort(baseSlots, Comparator.comparingInt((ParsedSlot a) -> a.dayOrder)
                .thenComparingInt(a -> a.startMin)
                .thenComparing(a -> a.courseCode));

        for (ParsedSlot s : baseSlots) {
            String code = s.courseCode.trim().toUpperCase(Locale.US);
            if (code.isEmpty()) continue;

            String color = colorMap.get(code);
            if (color == null) {
                color = PALETTE[colorIdx % PALETTE.length];
                colorIdx++;
                colorMap.put(code, color);
            }
            String dedupKey = s.dayOrder + "_" + s.startHour() + "_" + normalizeCodeKey(code);
            if (!dedup.containsKey(dedupKey)) {
                String finalRoom = normalizeStudentRoom(s.room);
                if (looksLikeCourseCodeRoom(finalRoom)) {
                    finalRoom = "";
                }
                boolean isLab = matchedSection != null
                        && SecondYearVenueDb.isLabSlot(matchedSection, s.dayOrder, s.startHour(), code);
                dedup.put(dedupKey, new ClassEntry(
                        s.dayOrder, s.startMin, s.endMin,
                        code, "", "",
                        finalRoom, isLab, color
                ));
            }
        }

        return new ParseResult(new ArrayList<>(dedup.values()), false, 100, true);
    }

    // ---- Crisp oriented bitmap loader & contrast helper ----

    private static Bitmap loadOrientedBitmap(Context ctx, Uri uri, int targetMaxSide) throws Exception {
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
        if (maxDim > targetMaxSide) {
            float scale = (float) targetMaxSide / (float) maxDim;
            Bitmap scaled = Bitmap.createScaledBitmap(oriented, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
            if (scaled != oriented) oriented.recycle();
            return scaled;
        }
        return oriented;
    }

    private static Bitmap applyContrastCopy(Bitmap src, float contrast, boolean grayscale, float brightnessLift) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float t = (-0.5f * contrast + 0.5f) * 255f;
        ColorMatrix cm = new ColorMatrix(new float[]{
                contrast, 0, 0, 0, t,
                0, contrast, 0, 0, t,
                0, 0, contrast, 0, t,
                0, 0, 0, 1, 0
        });
        if (grayscale) {
            ColorMatrix gray = new ColorMatrix();
            gray.setSaturation(0f);
            ColorMatrix lift = new ColorMatrix(new float[]{
                    1.08f, 0, 0, 0, brightnessLift,
                    0, 1.08f, 0, 0, brightnessLift,
                    0, 0, 1.08f, 0, brightnessLift,
                    0, 0, 0, 1, 0
            });
            gray.postConcat(lift);
            gray.postConcat(cm);
            cm = gray;
        }
        paint.setColorFilter(new ColorMatrixColorFilter(cm));
        canvas.drawBitmap(src, 0, 0, paint);
        return out;
    }

    // ---- Student SIS Portal ONLY: Exact Pixel-Grid Column Counter & Per-Header-Cell OCR ----
    // Never invoked for Faculty sheets. Guarantees exact period count (e.g. Period 1 = 09:00 AM, NEVER shifted to 10:00 AM).

    private static List<ParsedSlot> parseStudentExactPixelGrid(TextRecognizer recognizer, Bitmap src) {
        if (src == null || src.getWidth() < 300 || src.getHeight() < 160) return null;
        try {
            // Fast downsampled grayscale buffer for crisp border detection
            float scale = Math.min(1f, 960f / Math.max(src.getWidth(), src.getHeight()));
            int sw = Math.max(120, Math.round(src.getWidth() * scale));
            int sh = Math.max(80, Math.round(src.getHeight() * scale));
            Bitmap small = Bitmap.createScaledBitmap(src, sw, sh, true);
            int[] px = new int[sw * sh];
            small.getPixels(px, 0, sw, 0, 0, sw, sh);
            if (small != src) small.recycle();

            int[] luma = new int[sw * sh];
            for (int i = 0; i < px.length; i++) {
                int c = px[i];
                luma[i] = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
            }

            // 1) Detect vertical grid border positions across the image
            int[] rawColsSmall = detectBorderPeaks(luma, sw, sh, true, Math.max(24, sw / 18));
            rawColsSmall = keepBestUniformSpan(rawColsSmall, sw / 18, sw);
            if (rawColsSmall.length < 5) return null; // Need at least Day col + 4 periods

            int minX = rawColsSmall[0];
            int maxX = rawColsSmall[rawColsSmall.length - 1];

            // 2) Detect horizontal grid border positions strictly inside [minX..maxX]
            int[] rawRowsSmall = detectBorderPeaksInRange(luma, sw, sh, false, minX, maxX, Math.max(16, sh / 14));
            if (rawRowsSmall.length < 4) return null; // Need header + at least 3 day rows

            // Keep tightest contiguous cluster of table rows (header + up to 5–6 days)
            int[] rowEdges = new int[rawRowsSmall.length];
            for (int i = 0; i < rawRowsSmall.length; i++) rowEdges[i] = Math.round(rawRowsSmall[i] / scale);
            int[] colEdges = new int[rawColsSmall.length];
            for (int i = 0; i < rawColsSmall.length; i++) colEdges[i] = Math.round(rawColsSmall[i] / scale);

            // Clamp safely to source bitmap bounds
            for (int i = 0; i < colEdges.length; i++) colEdges[i] = Math.max(0, Math.min(src.getWidth() - 1, colEdges[i]));
            for (int i = 0; i < rowEdges.length; i++) rowEdges[i] = Math.max(0, Math.min(src.getHeight() - 1, rowEdges[i]));

            int numCols = colEdges.length - 1;
            int numRows = rowEdges.length - 1;
            if (numCols < 4 || numRows < 3) return null;

            // 3) Identify the Time Header row (usually row 0, or row 1 if a title row sits above it)
            int headerRowIdx = -1;
            int firstPeriodCol = 1; // col 0 is normally the Day column
            int[][] parsedTimes = null;

            int maxHeaderTry = Math.min(2, numRows - 2);
            for (int hr = 0; hr <= maxHeaderTry; hr++) {
                int y1 = rowEdges[hr], y2 = rowEdges[hr + 1];
                if (y2 - y1 < 14) continue;
                // Check col 0 to confirm it's Day/Time label (not Period 1!)
                String c0Text = ocrSingleCell(recognizer, src, colEdges[0], y1, colEdges[1], y2, 320);
                String c0Low = c0Text.toLowerCase(Locale.US);
                boolean c0LooksLikeTime = !parseStudentTimeRanges(normalizeStudentTimeText(c0Text), -1).isEmpty();
                int startCol = (!c0LooksLikeTime || c0Low.contains("day") || c0Low.contains("order") || c0Low.contains("period")) ? 1 : 0;

                int periodCount = numCols - startCol;
                if (periodCount < 3) continue;

                int[][] candTimes = new int[periodCount][];
                int hits = 0;
                int runningPrev = -1;
                for (int p = 0; p < periodCount; p++) {
                    int col = startCol + p;
                    String hTxt = ocrSingleCell(recognizer, src, colEdges[col], y1, colEdges[col + 1], y2, 360);
                    String norm = normalizeStudentTimeText(hTxt);
                    List<int[]> ranges = parseStudentTimeRanges(norm, runningPrev);
                    if (!ranges.isEmpty()) {
                        candTimes[p] = ranges.get(0);
                        runningPrev = ranges.get(0)[0];
                        hits++;
                    }
                }
                if (hits >= 2) {
                    headerRowIdx = hr;
                    firstPeriodCol = startCol;
                    parsedTimes = candTimes;
                    break;
                }
            }
            if (headerRowIdx < 0 || parsedTimes == null) return null;

            // 4) Solve exact timing for EVERY period 1..P using majority-vote baseStartHour!
            // Example: even if Period 1 (9:00 AM) was blurry/missed, Period 2 (10:00), 3 (11:00), 4 (12:00)
            // all vote baseStartHour = 9 -> Period 1 is guaranteed locked to 09:00 - 09:50!
            int periodCount = parsedTimes.length;
            Map<Integer, Integer> baseVotes = new HashMap<>();
            for (int p = 0; p < periodCount; p++) {
                if (parsedTimes[p] == null) continue;
                int h = parsedTimes[p][0] / 60;
                int vote = h - p;
                if (vote >= 6 && vote <= 12) {
                    baseVotes.put(vote, baseVotes.getOrDefault(vote, 0) + 1);
                }
            }
            int consensusBaseHour = -1;
            int bestVotes = 0;
            for (Map.Entry<Integer, Integer> e : baseVotes.entrySet()) {
                if (e.getValue() > bestVotes || (e.getValue() == bestVotes && e.getKey() < consensusBaseHour)) {
                    bestVotes = e.getValue();
                    consensusBaseHour = e.getKey();
                }
            }

            // Detect real non-uniform jump (e.g. a lunch break column between 12:00 and 14:00)
            int[] pStart = new int[periodCount];
            int[] pEnd = new int[periodCount];
            for (int p = 0; p < periodCount; p++) {
                if (parsedTimes[p] != null) {
                    int h = parsedTimes[p][0] / 60;
                    boolean agrees = (consensusBaseHour < 0) || (h - p == consensusBaseHour);
                    if (agrees) {
                        pStart[p] = parsedTimes[p][0];
                        pEnd[p] = parsedTimes[p][1];
                        continue;
                    }
                    // Keep genuine strictly-increasing afternoon header (e.g. after lunch skip)
                    if (p > 0 && pStart[p - 1] > 0 && parsedTimes[p][0] > pStart[p - 1]
                            && parsedTimes[p][0] - pStart[p - 1] >= 50
                            && parsedTimes[p][0] - pStart[p - 1] <= 120) {
                        pStart[p] = parsedTimes[p][0];
                        pEnd[p] = parsedTimes[p][1];
                        continue;
                    }
                }
                // Fill missing/misread header strictly from consensus sequence (or neighbor + 60m)
                if (p > 0 && pStart[p - 1] > 0 && consensusBaseHour < 0) {
                    pStart[p] = pStart[p - 1] + 60;
                } else if (consensusBaseHour > 0) {
                    pStart[p] = (consensusBaseHour + p) * 60;
                } else {
                    pStart[p] = (9 + p) * 60;
                }
                pEnd[p] = pStart[p] + 50;
            }
            // Final monotonic guard: never allow Period 1 to shift right onto Period 2's time!
            for (int p = periodCount - 2; p >= 0; p--) {
                if (pStart[p] >= pStart[p + 1]) {
                    pStart[p] = pStart[p + 1] - 60;
                    pEnd[p] = pStart[p] + 50;
                }
            }

            // 5) Read each Day row & every period cell inside its exact pixel box
            List<ParsedSlot> slots = new ArrayList<>();
            int nextExpectedDay = 1;
            for (int r = headerRowIdx + 1; r < numRows && nextExpectedDay <= 6; r++) {
                int y1 = rowEdges[r], y2 = rowEdges[r + 1];
                if (y2 - y1 < 18) continue;

                int dayOrder = 0;
                if (firstPeriodCol > 0) {
                    String dayTxt = ocrSingleCell(recognizer, src, colEdges[0], y1, colEdges[1], y2, 320);
                    dayOrder = parseStudentDayOrder(dayTxt);
                }
                if (dayOrder == 0) {
                    // Stop if we've already captured all 5 day orders and hit a non-day footer row
                    if (nextExpectedDay > 5) break;
                    dayOrder = nextExpectedDay;
                }
                nextExpectedDay = Math.max(nextExpectedDay, dayOrder + 1);

                for (int p = 0; p < periodCount; p++) {
                    int col = firstPeriodCol + p;
                    int x1 = colEdges[col], x2 = colEdges[col + 1];
                    if (x2 - x1 < 20) continue;

                    // Skip completely blank solid-white cells instantly
                    if (isCellBlank(src, x1, y1, x2, y2)) continue;

                    String cellTxt = ocrSingleCell(recognizer, src, x1, y1, x2, y2, 420);
                    if (cellTxt.isEmpty()) continue;
                    String low = cellTxt.toLowerCase(Locale.US);
                    if (low.contains("lunch") || low.equals("l") || low.equals("break")) continue;

                    String code = extractStudentCourseCode(cellTxt);
                    if (code.isEmpty()) continue;

                    int startMin = pStart[p];
                    int endMin = pEnd[p];

                    // Check if the right border of this cell is missing inside a merged 2-hour lab block
                    if (p + 1 < periodCount) {
                        int midColX = colEdges[col + 1];
                        int sx = Math.max(2, Math.min(sw - 3, Math.round(midColX * scale)));
                        int sy1 = Math.max(0, Math.round(y1 * scale) + 4);
                        int sy2 = Math.min(sh - 1, Math.round(y2 * scale) - 4);
                        if (isCellBlank(src, colEdges[col + 1], y1, colEdges[col + 2], y2)
                                && !hasLocalVerticalBorder(luma, sw, sx, sy1, sy2)) {
                            endMin = pEnd[p + 1];
                        }
                    }

                    ParsedSlot slot = new ParsedSlot();
                    slot.dayOrder = dayOrder;
                    slot.startMin = startMin;
                    slot.endMin = endMin;
                    slot.courseCode = code;

                    String paren = extractFirstBalancedParen(cellTxt);
                    if (!paren.isEmpty() && isValidStudentParenRoom(paren)) {
                        slot.room = normalizeStudentRoom(paren);
                    }
                    if (slot.room.isEmpty()) {
                        String[] lines = cellTxt.split("\\n");
                        for (int li = lines.length - 1; li >= 0; li--) {
                            String found = normalizeStudentRoom(extractVenueFromLine(lines[li], code, false));
                            if (!found.isEmpty()) {
                                slot.room = found;
                                break;
                            }
                        }
                    }
                    slots.add(slot);
                }
            }

            return slots.isEmpty() ? null : slots;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int[] detectBorderPeaks(int[] luma, int w, int h, boolean vertical, int minGap) {
        return detectBorderPeaksInRange(luma, w, h, vertical, 0, vertical ? h : w, minGap);
    }

    private static int[] detectBorderPeaksInRange(int[] luma, int w, int h, boolean vertical,
                                                  int startOrth, int endOrth, int minGap) {
        int len = vertical ? w : h;
        int oStart = Math.max(2, Math.min((vertical ? h : w) - 3, startOrth));
        int oEnd = Math.max(oStart + 10, Math.min((vertical ? h : w) - 2, endOrth));
        int samples = Math.max(1, (oEnd - oStart) / 3);

        float[] score = new float[len];
        for (int i = 2; i < len - 2; i++) {
            int hits = 0;
            float sum = 0f;
            for (int k = 0; k < samples; k++) {
                int o = oStart + (k * (oEnd - oStart)) / samples;
                int c0, cm, cp;
                if (vertical) {
                    c0 = luma[o * w + i];
                    cm = luma[o * w + (i - 2)];
                    cp = luma[o * w + (i + 2)];
                } else {
                    c0 = luma[i * w + o];
                    cm = luma[(i - 2) * w + o];
                    cp = luma[(i + 2) * w + o];
                }
                int diff = Math.abs(c0 - cm) + Math.abs(c0 - cp);
                sum += diff;
                if (diff > 24) hits++;
            }
            float avgDiff = sum / samples;
            float hitFrac = hits / (float) samples;
            // True table border line is present across most of the table length
            score[i] = hitFrac >= 0.42f ? avgDiff * hitFrac : 0f;
        }

        // Peak picking with non-maximum suppression
        float maxScore = 0f;
        for (float v : score) if (v > maxScore) maxScore = v;
        if (maxScore < 8f) return new int[0];

        float thresh = maxScore * 0.28f;
        List<Integer> peaks = new ArrayList<>();
        for (int i = 2; i < len - 2; i++) {
            if (score[i] < thresh) continue;
            if (score[i] >= score[i - 1] && score[i] >= score[i + 1]) {
                if (!peaks.isEmpty() && i - peaks.get(peaks.size() - 1) < minGap) {
                    int prevIdx = peaks.get(peaks.size() - 1);
                    if (score[i] > score[prevIdx]) peaks.set(peaks.size() - 1, i);
                } else {
                    peaks.add(i);
                }
            }
        }
        int[] out = new int[peaks.size()];
        for (int i = 0; i < peaks.size(); i++) out[i] = peaks.get(i);
        return out;
    }

    /** Filters out stray UI borders outside the main table by keeping the best contiguous uniform column span. */
    private static int[] keepBestUniformSpan(int[] peaks, int minW, int maxX) {
        if (peaks.length < 5) return peaks;
        List<Integer> gaps = new ArrayList<>();
        for (int i = 1; i < peaks.length; i++) {
            int g = peaks[i] - peaks[i - 1];
            if (g >= minW && g <= maxX / 3) gaps.add(g);
        }
        if (gaps.isEmpty()) return peaks;
        Collections.sort(gaps);
        int med = gaps.get(gaps.size() / 2);

        int bestStart = 0, bestEnd = 0;
        int curStart = 0;
        for (int i = 1; i < peaks.length; i++) {
            int g = peaks[i] - peaks[i - 1];
            boolean ok = g >= med * 0.50f && g <= med * 1.55f;
            if (!ok) {
                if (i - 1 - curStart > bestEnd - bestStart) {
                    bestStart = curStart;
                    bestEnd = i - 1;
                }
                curStart = i;
            }
        }
        if (peaks.length - 1 - curStart > bestEnd - bestStart) {
            bestStart = curStart;
            bestEnd = peaks.length - 1;
        }
        int len = bestEnd - bestStart + 1;
        int[] out = new int[len];
        System.arraycopy(peaks, bestStart, out, 0, len);
        return out;
    }

    private static boolean hasLocalVerticalBorder(int[] luma, int sw, int x, int y1, int y2) {
        if (y2 <= y1 + 4) return true;
        int hits = 0, total = 0;
        for (int y = y1; y <= y2; y += 2) {
            int diff = Math.abs(luma[y * sw + x] - luma[y * sw + (x - 2)])
                    + Math.abs(luma[y * sw + x] - luma[y * sw + (x + 2)]);
            if (diff > 24) hits++;
            total++;
        }
        return total > 0 && (hits / (float) total) >= 0.45f;
    }

    private static boolean isCellBlank(Bitmap src, int x1, int y1, int x2, int y2) {
        int padX = Math.max(2, (x2 - x1) / 10);
        int padY = Math.max(2, (y2 - y1) / 10);
        int lx1 = Math.max(0, x1 + padX), ly1 = Math.max(0, y1 + padY);
        int lx2 = Math.min(src.getWidth() - 1, x2 - padX);
        int ly2 = Math.min(src.getHeight() - 1, y2 - padY);
        if (lx2 <= lx1 || ly2 <= ly1) return true;

        int minL = 255, maxL = 0;
        int stepX = Math.max(1, (lx2 - lx1) / 12);
        int stepY = Math.max(1, (ly2 - ly1) / 10);
        for (int y = ly1; y <= ly2; y += stepY) {
            for (int x = lx1; x <= lx2; x += stepX) {
                int c = src.getPixel(x, y);
                int lv = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
                if (lv < minL) minL = lv;
                if (lv > maxL) maxL = lv;
                if (maxL - minL > 36) return false;
            }
        }
        return true;
    }

    private static String ocrSingleCell(TextRecognizer recognizer, Bitmap src,
                                        int x1, int y1, int x2, int y2, int targetW) throws Exception {
        int padX = Math.max(1, Math.min(4, (x2 - x1) / 20));
        int padY = Math.max(1, Math.min(4, (y2 - y1) / 20));
        int l = Math.max(0, x1 + padX);
        int t = Math.max(0, y1 + padY);
        int r = Math.min(src.getWidth(), x2 - padX);
        int b = Math.min(src.getHeight(), y2 - padY);
        if (r - l < 10 || b - t < 10) return "";

        Bitmap cell = Bitmap.createBitmap(src, l, t, r - l, b - t);
        Bitmap work = cell;
        if (cell.getWidth() < targetW) {
            float sc = Math.min(3.5f, targetW / (float) cell.getWidth());
            work = Bitmap.createScaledBitmap(cell,
                    Math.max(1, Math.round(cell.getWidth() * sc)),
                    Math.max(1, Math.round(cell.getHeight() * sc)), true);
            if (work != cell) cell.recycle();
        }

        // Auto-detect dark header / colored background (white text on navy) and invert to crisp black-on-white!
        long sumLuma = 0;
        int samples = 0;
        int sx = Math.max(1, work.getWidth() / 16), sy = Math.max(1, work.getHeight() / 12);
        for (int y = 0; y < work.getHeight(); y += sy) {
            for (int x = 0; x < work.getWidth(); x += sx) {
                int c = work.getPixel(x, y);
                sumLuma += (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
                samples++;
            }
        }
        boolean darkBg = samples > 0 && (sumLuma / samples) < 145;

        Bitmap prep = Bitmap.createBitmap(work.getWidth(), work.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(prep);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0f);
        if (darkBg) {
            cm.postConcat(new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0
            }));
        }
        float contrast = 1.45f, off = (-0.5f * contrast + 0.5f) * 255f;
        cm.postConcat(new ColorMatrix(new float[]{
                contrast, 0, 0, 0, off,
                0, contrast, 0, 0, off,
                0, 0, contrast, 0, off,
                0, 0, 0, 1, 0
        }));
        pt.setColorFilter(new ColorMatrixColorFilter(cm));
        cv.drawBitmap(work, 0, 0, pt);
        if (work != cell) work.recycle();

        try {
            Text res = Tasks.await(recognizer.process(InputImage.fromBitmap(prep, 0)), 15, TimeUnit.SECONDS);
            return res.getText() == null ? "" : res.getText().trim();
        } finally {
            prep.recycle();
        }
    }

    // ============================================================================================
    // Student SIS Portal ONLY: Faint-Border-Proof Header-Regression + Variable-Row-Height Solver
    // Never called for Faculty sheets.
    // ============================================================================================

    private static final Pattern SIS_HEADER_TIME_START_PATTERN =
            Pattern.compile("(?<!\\d)(0?[7-9]|1[0-2]|0?[1-6])[:.]00(?!\\d)");
    private static final Pattern SIS_DATE_TOKEN_PATTERN =
            Pattern.compile("^\\d{2}[-/]?$|^20\\d{2}$");

    /**
     * Student-only day-order parser supporting:
     *  - Monday..Friday (with OCR typo tolerance)
     *  - Day1..Day5 WITH or WITHOUT date suffixes ("Day1 29-12-2026", "Day1\n29-\n12-\n2026", "Day129-", "Dayl")
     *  - DO 1..5 / Day Order 1..5
     */
    static int parseStudentDayOrder(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        String base = parseDayOrder(raw) > 0 ? raw : null;
        if (base != null) return parseDayOrder(base);

        // Take first line or normalized prefix
        String firstLine = raw.trim().split("[\\r\\n]+")[0].trim();
        String norm = firstLine.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9/\\- ]", " ")
                .replaceAll("\\s+", " ").trim();

        // Day1..Day5 / DO 1..5 / Dayl / DayI followed by end, space, or date ("29-12-2026", "04-")
        Matcher m = Pattern.compile("^(?:do|day\\s*order|day)\\s*([1-5li])(?:$|\\s+(?:\\d{1,2}[-/]?.*)?$|(?=[0-3]\\d[-/]))").matcher(norm);
        if (m.find()) {
            String d = m.group(1);
            if (d.equals("l") || d.equals("i")) return 1;
            return Integer.parseInt(d);
        }
        // OCR typo: "dayl 29-12-2026" or "dayi 29-12-2026"
        if (norm.matches("^day[li](?:$|\\s+\\d.*)$")) return 1;

        // Prefix check for weekday names inside slightly noisy line ("Monday", "Tuesdav", etc.)
        Matcher mw = Pattern.compile("^(mon(?:day)?|m0nday|tue(?:s|sday)?|thuesday|wed(?:nesday)?|wcdn[a-z]*|thu(?:r|rs|rsday)?|fri(?:day)?|frlday|fnday|frday)\\b").matcher(norm);
        if (mw.find()) {
            String w = mw.group(1);
            if (w.startsWith("m")) return 1;
            if (w.startsWith("tu") || w.startsWith("thue")) return 2;
            if (w.startsWith("w")) return 3;
            if (w.startsWith("th")) return 4;
            if (w.startsWith("f")) return 5;
        }
        return 0;
    }

    /** Detects the dark left navigation sidebar in mobile Chrome SIS screenshots (returns 0 if absent). */
    private static int detectDarkLeftSidebarRightX(Bitmap src) {
        if (src == null || src.getWidth() < 300 || src.getHeight() < 300) return 0;
        int w = src.getWidth(), h = src.getHeight();
        int maxCheck = Math.max(12, Math.round(w * 0.14f));
        int stepY = Math.max(4, h / 80);
        int yStart = Math.round(h * 0.18f);
        int yEnd = Math.round(h * 0.85f);
        int sidebarEnd = 0;
        for (int x = 0; x < maxCheck; x++) {
            long sumL = 0;
            int cnt = 0;
            for (int y = yStart; y < yEnd; y += stepY) {
                int c = src.getPixel(x, y);
                sumL += (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
                cnt++;
            }
            int avgL = cnt > 0 ? (int) (sumL / cnt) : 255;
            if (avgL < 95) {
                sidebarEnd = x + 1;
            } else {
                // Stop once we exit the continuous dark sidebar strip
                break;
            }
        }
        // Real sidebar is at least 2.5% of screen width; ignore thin phone border shadows
        return sidebarEnd >= w * 0.025f ? Math.min(maxCheck, sidebarEnd + 4) : 0;
    }

    /** Student-only row anchor finder accepting both Monday..Friday and Day1..Day5 w/ dates. */
    private static List<Anchor> findStudentRowAnchors(List<OcrToken> words, List<OcrToken> lines, int imgW, int sidebarX) {
        Map<Integer, Anchor> found = new LinkedHashMap<>();
        int maxLeftX = sidebarX + (int) ((imgW - sidebarX) * 0.28f);

        for (OcrToken l : lines) {
            if (l.cx() < sidebarX || l.box.left > maxLeftX) continue;
            int d = parseStudentDayOrder(l.text);
            if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                found.put(d, new Anchor(d, l.box.top, l.cy()));
            }
        }
        if (found.size() < 5) {
            for (OcrToken w : words) {
                if (w.cx() < sidebarX || w.box.left > maxLeftX) continue;
                int d = parseStudentDayOrder(w.text);
                if (d >= 1 && d <= 5 && !found.containsKey(d)) {
                    found.put(d, new Anchor(d, w.box.top, w.cy()));
                }
            }
        }
        // Handle OCR splitting "Day" and "1" into two adjacent horizontal tokens
        if (found.size() < 5) {
            for (int i = 0; i < words.size(); i++) {
                OcrToken w = words.get(i);
                if (w.cx() < sidebarX || w.box.left > maxLeftX) continue;
                String low = w.text.toLowerCase(Locale.US).trim();
                if (!low.equals("day") && !low.equals("do")) continue;
                for (int j = 0; j < words.size(); j++) {
                    if (j == i) continue;
                    OcrToken n = words.get(j);
                    if (Math.abs(n.cy() - w.cy()) > Math.max(12, w.box.height())) continue;
                    if (n.box.left < w.box.left || n.box.left > w.box.right + w.box.height() * 2) continue;
                    String nt = n.text.trim();
                    if (nt.matches("^[1-5]$")) {
                        int d = Integer.parseInt(nt);
                        if (!found.containsKey(d)) {
                            found.put(d, new Anchor(d, Math.min(w.box.top, n.box.top), (w.cy() + n.cy()) / 2));
                        }
                    }
                }
            }
        }
        List<Anchor> list = new ArrayList<>(found.values());
        Collections.sort(list, Comparator.comparingInt(a -> a.pos));
        return list;
    }

    /** Maps SIS Portal displayed hour (07..12, 01..06) unambiguously to 24-hour clock (7..18). */
    private static int sisHourTo24(int h) {
        if (h >= 7 && h <= 12) return h;
        if (h >= 1 && h <= 6) return h + 12;
        return -1;
    }

    /**
     * Student SIS Header-Regression Grid Solver:
     *  - Immune to near-invisible #EFEFEF SIS borders
     *  - Recovers missing/empty 07:00, 08:00, 05:00, 06:00 columns accurately via linear regression
     *  - Handles Day1..Day5 w/ dates AND variable-height rows (e.g. EXS200 multi-line cells)
     *  - Assigns words (not merged lines) strictly into exact (row, col) boxes
     *  - Runs fast per-cell zoomed OCR fallback ONLY on non-blank cells missed by the full-grid pass
     */
    private static List<ParsedSlot> parseStudentSisHeaderGrid(TextRecognizer recognizer, Bitmap src,
                                                              List<OcrToken> preLines, List<OcrToken> preWords) {
        if (src == null || preWords == null || preWords.isEmpty()) return null;
        int imgW = src.getWidth();
        int imgH = src.getHeight();
        int sidebarX = detectDarkLeftSidebarRightX(src);

        // 1) Collect all HH:00 start-time header tokens inside top 42% of grid image
        List<int[]> startTimePts = new ArrayList<>(); // [hour24, cx, cy, top, bottom]
        for (OcrToken w : preWords) {
            if (w.cx() < sidebarX) continue;
            if (w.cy() > imgH * 0.42f) continue;
            String norm = normalizeStudentTimeText(w.text);
            Matcher m = SIS_HEADER_TIME_START_PATTERN.matcher(norm);
            if (m.find()) {
                int h24 = sisHourTo24(Integer.parseInt(m.group(1)));
                if (h24 >= 7 && h24 <= 18) {
                    startTimePts.add(new int[]{h24, w.cx(), w.cy(), w.box.top, w.box.bottom});
                }
            }
        }
        if (startTimePts.size() < 3) return null;

        // 2) Pick the dominant horizontal y-band (drops Chrome status bar clock / stray times)
        int bandTol = Math.max(22, imgH / 28);
        List<int[]> bestBand = new ArrayList<>();
        for (int[] p : startTimePts) {
            List<int[]> band = new ArrayList<>();
            for (int[] q : startTimePts) {
                if (Math.abs(q[2] - p[2]) <= bandTol) band.add(q);
            }
            if (band.size() > bestBand.size()) bestBand = band;
        }
        if (bestBand.size() < 3) return null;

        // Deduplicate same-hour tokens within the band by keeping median cx
        Map<Integer, int[]> byHour = new LinkedHashMap<>();
        int headerBotY = 0;
        for (int[] p : bestBand) {
            headerBotY = Math.max(headerBotY, p[4]);
            if (!byHour.containsKey(p[0])) byHour.put(p[0], p);
        }
        List<int[]> uniq = new ArrayList<>(byHour.values());
        if (uniq.size() < 3) return null;

        // 3) Robust linear regression: cx = x0 + colStep * (hour - 7)
        List<Float> slopes = new ArrayList<>();
        float minPlausibleStep = imgW / 18f;
        float maxPlausibleStep = imgW / 5.5f;
        for (int i = 0; i < uniq.size(); i++) {
            for (int j = i + 1; j < uniq.size(); j++) {
                int dh = uniq.get(j)[0] - uniq.get(i)[0];
                int dx = uniq.get(j)[1] - uniq.get(i)[1];
                if (dh == 0) continue;
                float sl = dx / (float) dh;
                if (sl >= minPlausibleStep && sl <= maxPlausibleStep) slopes.add(sl);
            }
        }
        if (slopes.isEmpty()) return null;
        Collections.sort(slopes);
        float colStep = slopes.get(slopes.size() / 2);

        List<Float> intercepts = new ArrayList<>();
        for (int[] p : uniq) {
            intercepts.add(p[1] - colStep * (p[0] - 7));
        }
        Collections.sort(intercepts);
        float x0 = intercepts.get(intercepts.size() / 2);

        int inliers = 0;
        int minDetHour = 18, maxDetHour = 7;
        for (int[] p : uniq) {
            float pred = x0 + colStep * (p[0] - 7);
            if (Math.abs(p[1] - pred) <= colStep * 0.30f) {
                inliers++;
                minDetHour = Math.min(minDetHour, p[0]);
                maxDetHour = Math.max(maxDetHour, p[0]);
            }
        }
        if (inliers < 3) return null;

        // Determine full visible SIS period column span [colStartHour..colEndHour]
        // Include 07:00..08:00 if the regressed center fits comfortably to the right of sidebar + Day col
        int colStartHour = minDetHour;
        while (colStartHour > 7 && (x0 + colStep * (colStartHour - 1 - 7)) - colStep * 0.48f >= sidebarX + colStep * 0.55f) {
            colStartHour--;
        }
        int colEndHour = maxDetHour;
        while (colEndHour < 18 && (x0 + colStep * (colEndHour + 1 - 7)) + colStep * 0.42f <= imgW) {
            colEndHour++;
        }
        int numCols = colEndHour - colStartHour + 1;
        if (numCols < 4) return null;

        int[] colLeft = new int[numCols];
        int[] colRight = new int[numCols];
        for (int c = 0; c < numCols; c++) {
            float cx = x0 + colStep * (colStartHour + c - 7);
            colLeft[c] = Math.max(sidebarX, Math.round(cx - colStep * 0.50f));
            colRight[c] = Math.min(imgW, Math.round(cx + colStep * 0.50f));
        }
        int dayColRight = colLeft[0];

        // Estimate bottom of stacked header block ("09:00 / AM - / 09:50 / AM")
        int headerBandEndY = headerBotY;
        for (OcrToken w : preWords) {
            if (w.cx() < sidebarX || w.box.top < headerBotY - 12 || w.cy() > headerBotY + colStep * 1.45f) continue;
            String up = w.text.toUpperCase(Locale.US).trim();
            if (up.equals("AM") || up.equals("PM") || up.equals("-") || up.contains(":50")) {
                headerBandEndY = Math.max(headerBandEndY, w.box.bottom);
            }
        }

        // 4) Find Day1..Day5 (or Monday..Friday) anchors strictly inside the Day column below the header
        Map<Integer, int[]> dayAnchorsMap = new LinkedHashMap<>(); // dayOrder -> [topY, cy, botY]
        for (OcrToken w : preWords) {
            if (w.cx() < sidebarX || w.cx() >= dayColRight + 6) continue;
            if (w.cy() <= headerBandEndY - 4) continue;
            int d = parseStudentDayOrder(w.text);
            if (d >= 1 && d <= 5 && !dayAnchorsMap.containsKey(d)) {
                dayAnchorsMap.put(d, new int[]{w.box.top, w.cy(), w.box.bottom});
            }
        }
        if (dayAnchorsMap.size() < 4) {
            for (OcrToken l : preLines) {
                if (l.cx() < sidebarX || l.cx() >= dayColRight + 6) continue;
                if (l.cy() <= headerBandEndY - 4) continue;
                int d = parseStudentDayOrder(l.text);
                if (d >= 1 && d <= 5 && !dayAnchorsMap.containsKey(d)) {
                    dayAnchorsMap.put(d, new int[]{l.box.top, l.cy(), l.box.bottom});
                }
            }
        }
        // Handle split "Day" + "1" tokens inside Day column
        if (dayAnchorsMap.size() < 5) {
            for (int i = 0; i < preWords.size(); i++) {
                OcrToken w = preWords.get(i);
                if (w.cx() < sidebarX || w.cx() >= dayColRight + 6 || w.cy() <= headerBandEndY - 4) continue;
                String low = w.text.toLowerCase(Locale.US).trim();
                if (!low.equals("day") && !low.equals("do")) continue;
                for (int j = 0; j < preWords.size(); j++) {
                    if (j == i) continue;
                    OcrToken n = preWords.get(j);
                    if (Math.abs(n.cy() - w.cy()) <= Math.max(12, w.box.height())
                            && n.box.left >= w.box.left && n.box.left <= w.box.right + w.box.height() * 2
                            && n.text.trim().matches("^[1-5]$")) {
                        int d = Integer.parseInt(n.text.trim());
                        if (!dayAnchorsMap.containsKey(d)) {
                            dayAnchorsMap.put(d, new int[]{Math.min(w.box.top, n.box.top), (w.cy() + n.cy()) / 2, Math.max(w.box.bottom, n.box.bottom)});
                        }
                    }
                }
            }
        }
        if (dayAnchorsMap.size() < 2) return null;

        // Sort anchors visually top-to-bottom (note: Day1..Day5 are always top-to-bottom in SIS)
        List<int[]> dayRows = new ArrayList<>(); // [dayOrder, topY, cy, botY]
        for (Map.Entry<Integer, int[]> e : dayAnchorsMap.entrySet()) {
            dayRows.add(new int[]{e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]});
        }
        Collections.sort(dayRows, Comparator.comparingInt(a -> a[1]));

        // Compute median row gap for recovery / padding
        List<Integer> rGaps = new ArrayList<>();
        for (int i = 1; i < dayRows.size(); i++) {
            int g = dayRows.get(i)[1] - dayRows.get(i - 1)[1];
            if (g > 24) rGaps.add(g);
        }
        int medRowGap = rGaps.isEmpty() ? Math.max(60, Math.round(colStep * 1.15f))
                : rGaps.get(rGaps.size() / 2);

        // Recover any single missing Day row (e.g. Day5) via median spacing
        if (dayRows.size() < 5) {
            Map<Integer, int[]> byDay = new HashMap<>();
            for (int[] dr : dayRows) byDay.put(dr[0], dr);
            int[] first = dayRows.get(0);
            for (int d = 1; d <= 5; d++) {
                if (!byDay.containsKey(d)) {
                    int estTop = first[1] + (d - first[0]) * medRowGap;
                    if (estTop > headerBandEndY && estTop < imgH - medRowGap * 0.35f) {
                        dayRows.add(new int[]{d, estTop, estTop + medRowGap / 2, estTop + 20});
                    }
                }
            }
            Collections.sort(dayRows, Comparator.comparingInt(a -> a[1]));
        }

        // Detect whether Day labels are TOP-aligned with date sub-lines ("Day1\n29-\n12-\n2026")
        int dateTokenHits = 0;
        for (OcrToken w : preWords) {
            if (w.cx() < sidebarX || w.cx() >= dayColRight + 6 || w.cy() <= headerBandEndY) continue;
            if (SIS_DATE_TOKEN_PATTERN.matcher(w.text.trim()).matches()) dateTokenHits++;
        }
        boolean topAlignedWithDates = dateTokenHits >= 3;

        int numRows = dayRows.size();
        int[] rowTop = new int[numRows];
        int[] rowBot = new int[numRows];
        if (topAlignedWithDates) {
            int topPad = Math.min(18, Math.max(6, Math.round(medRowGap * 0.11f)));
            for (int r = 0; r < numRows; r++) {
                rowTop[r] = Math.max(headerBandEndY - 2, dayRows.get(r)[1] - topPad);
                if (r + 1 < numRows) {
                    rowBot[r] = Math.max(rowTop[r] + 24, dayRows.get(r + 1)[1] - topPad);
                } else {
                    rowBot[r] = Math.min(imgH, rowTop[r] + Math.round(medRowGap * 1.15f));
                }
            }
        } else {
            // Single-line Monday..Friday labels are vertically centered in uniform HTML rows
            for (int r = 0; r < numRows; r++) {
                if (r == 0) {
                    rowTop[r] = Math.max(headerBandEndY - 2, dayRows.get(r)[2] - Math.round(medRowGap * 0.52f));
                } else {
                    rowTop[r] = (dayRows.get(r - 1)[2] + dayRows.get(r)[2]) / 2;
                }
                if (r + 1 < numRows) {
                    rowBot[r] = (dayRows.get(r)[2] + dayRows.get(r + 1)[2]) / 2;
                } else {
                    rowBot[r] = Math.min(imgH, dayRows.get(r)[2] + Math.round(medRowGap * 0.55f));
                }
            }
        }

        // 5) Bucket all words strictly into exact (rowIdx, colIdx) cell boxes!
        @SuppressWarnings("unchecked")
        List<OcrToken>[][] cellTokens = new ArrayList[numRows][numCols];
        for (OcrToken w : preWords) {
            int wx = w.cx(), wy = w.cy();
            if (wx < colLeft[0] || wx >= colRight[numCols - 1]) continue;
            if (wy < rowTop[0] || wy >= rowBot[numRows - 1]) continue;

            int rIdx = -1;
            for (int r = 0; r < numRows; r++) {
                if (wy >= rowTop[r] && wy < rowBot[r]) { rIdx = r; break; }
            }
            int cIdx = -1;
            for (int c = 0; c < numCols; c++) {
                if (wx >= colLeft[c] && wx < colRight[c]) { cIdx = c; break; }
            }
            if (rIdx < 0 || cIdx < 0) continue;
            if (cellTokens[rIdx][cIdx] == null) cellTokens[rIdx][cIdx] = new ArrayList<>();
            cellTokens[rIdx][cIdx].add(w);
        }

        // 6) Extract course code + balanced-paren room from each cell (with fast per-cell rescue for missed non-blank cells!)
        List<ParsedSlot> slots = new ArrayList<>();
        int rescuedCalls = 0;
        final int MAX_RESCUE_CELLS = 24;

        for (int r = 0; r < numRows; r++) {
            int dayOrder = dayRows.get(r)[0];
            for (int c = 0; c < numCols; c++) {
                int hour24 = colStartHour + c;
                String cellText = "";
                List<OcrToken> tokens = cellTokens[r][c];
                if (tokens != null && !tokens.isEmpty()) {
                    List<String> lineTexts = groupWordsIntoLines(tokens);
                    StringBuilder sb = new StringBuilder();
                    for (String lt : lineTexts) {
                        if (sb.length() > 0) sb.append(' ');
                        sb.append(lt);
                    }
                    cellText = sb.toString().trim();
                }

                String code = extractStudentCourseCode(cellText);

                // Per-cell zoomed OCR rescue if full-grid pass missed a non-blank cell!
                if (code.isEmpty() && rescuedCalls < MAX_RESCUE_CELLS
                        && !isCellBlank(src, colLeft[c], rowTop[r], colRight[c], rowBot[r])) {
                    try {
                        rescuedCalls++;
                        String rescued = ocrSingleCell(recognizer, src, colLeft[c], rowTop[r], colRight[c], rowBot[r], 420);
                        String rc = extractStudentCourseCode(rescued.replace('\n', ' '));
                        if (!rc.isEmpty()) {
                            cellText = rescued.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                            code = rc;
                        }
                    } catch (Throwable ignored) {}
                }

                if (code.isEmpty()) continue;
                String low = cellText.toLowerCase(Locale.US);
                if (low.contains("lunch") || low.equals("break")) continue;

                ParsedSlot slot = new ParsedSlot();
                slot.dayOrder = dayOrder;
                slot.startMin = hour24 * 60;
                slot.endMin = hour24 * 60 + 50;
                slot.courseCode = code;

                String paren = extractFirstBalancedParen(cellText);
                if (!paren.isEmpty() && isValidStudentParenRoom(paren)) {
                    slot.room = normalizeStudentRoom(paren);
                }
                if (slot.room.isEmpty()) {
                    String found = normalizeStudentRoom(extractVenueFromLine(cellText, code, false));
                    if (!found.isEmpty()) slot.room = found;
                }
                slots.add(slot);
            }
        }

        return slots.size() >= 3 ? slots : null;
    }
}
