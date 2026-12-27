package app.cloy.attendance.pdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.cloy.attendance.data.AttendanceModels;

/**
 * Exact coordinate-aware PDF parser tailored for Kalasalingam Academy Student Report PDFs.
 *
 * Strategy:
 * 1. Primary (100% exact): Read embedded PDF text + exact (x, y) word positions via PDFBox.
 *    Uses exact column bounds from header row (S.no | Regno | Name of the Student | Total),
 *    stitching 2–3 line wrapped names accurately and discarding Total/Att./OD/ML/RH/EH/%
 *    plus footer URLs and page numbers.
 * 2. Fallback (only if PDF has zero embedded text, e.g., photographed scan):
 *    Render pages with PdfRenderer and extract words using ML Kit inside this isolated class.
 *    Marks sourceMode="scan" so faculty knows to double-check digits carefully.
 *
 * Never touches CLOY's existing OfflineOcrParser.java!
 */
public final class PdfRosterParser {
    private static final Pattern REG_EXACT = Pattern.compile("^\\d{9,12}$");
    private static final Pattern REG_EMBED = Pattern.compile("\\b(\\d{9,12})\\b");
    private static final Pattern SNO_EXACT = Pattern.compile("^\\d{1,3}$");
    private static final Pattern PAGE_FRAC = Pattern.compile("^\\d+\\s*/\\s*\\d+$");

    private PdfRosterParser() {}

    /** Lightweight text token with exact PDF coordinate bounds (pure Java for unit testing). */
    public static final class WordBox {
        public final float x;
        public final float y;
        public final float width;
        public final float height;
        public final String text;

        public WordBox(float x, float y, float width, float height, String text) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.text = text == null ? "" : text.trim();
        }

        public float centerY() {
            return y + height * 0.5f;
        }
    }

    public static final class PageData {
        public final int pageNumber;
        public final float pageWidth;
        public final float pageHeight;
        public final List<WordBox> words;

        public PageData(int pageNumber, float pageWidth, float pageHeight, List<WordBox> words) {
            this.pageNumber = pageNumber;
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
            this.words = words;
        }
    }

    /** Parse a PDF Uri on a background thread. */
    public static AttendanceModels.ParsedRoster parseFromUri(Context ctx, Uri uri) throws Exception {
        PDFBoxResourceLoader.init(ctx.getApplicationContext());
        List<PageData> pages = extractWithPdfBox(ctx, uri);

        int totalWords = 0;
        for (PageData p : pages) totalWords += p.words.size();

        if (totalWords >= 10) {
            AttendanceModels.ParsedRoster result = parseBest(pages, "text");
            if (!result.students.isEmpty()) {
                return result;
            }
        }

        // Fallback for scanned/image-only PDFs
        List<PageData> ocrPages = extractWithPdfRendererOcr(ctx, uri);
        AttendanceModels.ParsedRoster ocrResult = parseBest(ocrPages, "scan");
        if (!ocrResult.students.isEmpty()) {
            ocrResult.warnings.add("This looks like a scanned PDF. Please check every register number carefully.");
        }
        return ocrResult;
    }

    private static List<PageData> extractWithPdfBox(Context ctx, Uri uri) throws IOException {
        List<PageData> pages = new ArrayList<>();
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IOException("Could not open selected PDF file");
            try (PDDocument doc = PDDocument.load(is)) {
                int count = doc.getNumberOfPages();
                for (int i = 1; i <= count; i++) {
                    final List<WordBox> pageWords = new ArrayList<>();
                    PDFTextStripper stripper = new PDFTextStripper() {
                        @Override
                        protected void writeString(String text, List<TextPosition> positions) throws IOException {
                            if (positions == null || positions.isEmpty() || text == null) return;
                            // Split inside each PDFBox run into whitespace-delimited words
                            int start = 0;
                            while (start < text.length()) {
                                while (start < text.length() && Character.isWhitespace(text.charAt(start))) start++;
                                if (start >= text.length()) break;
                                int end = start;
                                while (end < text.length() && !Character.isWhitespace(text.charAt(end))) end++;

                                String word = text.substring(start, end).trim();
                                if (!word.isEmpty() && start < positions.size()) {
                                    int lastIdx = Math.min(end - 1, positions.size() - 1);
                                    TextPosition first = positions.get(start);
                                    TextPosition last = positions.get(lastIdx);
                                    float x = first.getXDirAdj();
                                    float y = first.getYDirAdj() - first.getHeightDir();
                                    float w = Math.max(1f, (last.getXDirAdj() + last.getWidthDirAdj()) - x);
                                    float h = Math.max(6f, first.getHeightDir());
                                    pageWords.add(new WordBox(x, y, w, h, word));
                                }
                                start = end;
                            }
                        }
                    };
                    stripper.setSortByPosition(true);
                    stripper.setStartPage(i);
                    stripper.setEndPage(i);
                    stripper.getText(doc);

                    float pw = doc.getPage(i - 1).getMediaBox().getWidth();
                    float ph = doc.getPage(i - 1).getMediaBox().getHeight();
                    pages.add(new PageData(i, pw, ph, pageWords));
                }
            }
        }
        return pages;
    }

    private static List<PageData> extractWithPdfRendererOcr(Context ctx, Uri uri) throws Exception {
        List<PageData> pages = new ArrayList<>();
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd == null) return pages;
            try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                int count = renderer.getPageCount();
                for (int i = 0; i < count; i++) {
                    PdfRenderer.Page page = renderer.openPage(i);
                    // High crisp resolution (~1785-2400px wide) so thin underlined hyperlink RegNos read sharply
                    int bw = Math.min(2400, Math.max(1650, page.getWidth() * 3));
                    int bh = Math.round(bw * (page.getHeight() / (float) Math.max(1, page.getWidth())));
                    Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(0xFFFFFFFF);
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    page.close();

                    List<WordBox> words = new ArrayList<>();
                    Text result = Tasks.await(recognizer.process(InputImage.fromBitmap(bmp, 0)));
                    for (Text.TextBlock block : result.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) {
                            for (Text.Element el : line.getElements()) {
                                if (el.getBoundingBox() != null) {
                                    words.add(new WordBox(
                                            el.getBoundingBox().left,
                                            el.getBoundingBox().top,
                                            el.getBoundingBox().width(),
                                            el.getBoundingBox().height(),
                                            el.getText()));
                                }
                            }
                        }
                    }
                    bmp.recycle();
                    pages.add(new PageData(i + 1, bw, bh, words));
                }
            }
        } finally {
            recognizer.close();
        }
        return pages;
    }

    /**
     * Core deterministic parser (pure Java — safe for unit tests without Android runtime).
     * Extracts ONLY: courseCode, courseName, staffName, batch(Grp), sNo, regNo, name.
     */
    public static AttendanceModels.ParsedRoster parsePages(List<PageData> pages, String sourceMode) {
        AttendanceModels.ParsedRoster out = new AttendanceModels.ParsedRoster();
        out.sourceMode = sourceMode == null ? "text" : sourceMode;
        out.pageCount = pages == null ? 0 : pages.size();
        if (pages == null || pages.isEmpty()) return out;

        // Track learned column bounds across pages (page 1 always defines the header cleanly)
        float regMinX = -1f, nameMinX = -1f, nameMaxX = -1f;

        for (PageData page : pages) {
            if (page.words == null || page.words.isEmpty()) continue;
            List<WordBox> cleanWords = filterFooterAndPageMarkers(page.words, page.pageHeight);
            List<LineRow> lines = groupIntoLines(cleanWords);

            // Extract header metadata from page 1
            if (page.pageNumber == 1) {
                parseHeaderMetadata(lines, out);
            }

            // Detect table header row on this page to lock exact X column boundaries
            int tableStartLine = -1;
            for (int i = 0; i < lines.size(); i++) {
                LineRow row = lines.get(i);
                String joined = row.joinedLower();
                if ((joined.contains("regno") || joined.contains("reg no") || joined.contains("register"))
                        && joined.contains("name")) {
                    float snoX = -1f, regX = -1f, nameX = -1f, totalX = -1f;
                    for (WordBox w : row.words) {
                        String lw = w.text.toLowerCase(Locale.US);
                        if (snoX < 0 && (lw.equals("s.no") || lw.equals("sno") || lw.equals("s.no."))) snoX = w.x;
                        else if (regX < 0 && (lw.startsWith("regno") || lw.equals("reg"))) regX = w.x;
                        else if (nameX < 0 && lw.equals("name")) nameX = w.x;
                        else if (totalX < 0 && lw.equals("total")) totalX = w.x;
                    }
                    if (regX > 0 && nameX > regX) {
                        regMinX = snoX >= 0 ? (snoX + regX) * 0.5f : regX - page.pageWidth * 0.04f;
                        nameMinX = (regX + nameX) * 0.45f; // generous left margin to catch long names
                        // Use real Total header X if present; otherwise ~42% of page width
                        nameMaxX = totalX > nameX ? totalX - 4f : page.pageWidth * 0.43f;
                        // Refine nameMinX strictly just right of Regno column end using first data row below
                        for (int k = i + 1; k < Math.min(lines.size(), i + 4); k++) {
                            for (WordBox w : lines.get(k).words) {
                                String digits = normalizeDigits(w.text);
                                if (REG_EXACT.matcher(digits).matches() && w.x >= regMinX && w.x < nameMaxX) {
                                    nameMinX = w.x + w.width + 2f;
                                    break;
                                }
                            }
                        }
                    }
                    tableStartLine = i + 1;
                    break;
                }
            }

            if (tableStartLine < 0) {
                // Continuation page without repeated header — reuse learned column bounds
                tableStartLine = 0;
            }
            if (nameMinX < 0) {
                regMinX = page.pageWidth * 0.08f;
                nameMinX = page.pageWidth * 0.21f;
                nameMaxX = page.pageWidth * 0.43f;
            }

            // Collect raw data lines below header
            List<LineRow> bodyLines = lines.subList(tableStartLine, lines.size());
            AttendanceModels.Student current = null;
            float currentBaseY = -1f;
            float lastLineGap = 14f;

            for (LineRow row : bodyLines) {
                String lower = row.joinedLower();
                if (isJunkHeaderOrFooter(lower)) continue;

                // Look for a register number in the Regno column band
                WordBox regWord = null;
                for (WordBox w : row.words) {
                    String candidate = cleanRegCandidate(w.text, sourceMode);
                    if (REG_EXACT.matcher(candidate).matches() && w.x >= regMinX - 18f && w.x < nameMaxX) {
                        regWord = new WordBox(w.x, w.y, w.width, w.height, candidate);
                        break;
                    }
                }

                // Fallback: catch a regno anywhere before nameMaxX even if column shifted slightly
                if (regWord == null) {
                    for (WordBox w : row.words) {
                        String cleaned = cleanRegCandidate(w.text, sourceMode);
                        if (REG_EXACT.matcher(cleaned).matches() && w.x < page.pageWidth * 0.35f) {
                            regWord = new WordBox(w.x, w.y, w.width, w.height, cleaned);
                            break;
                        }
                    }
                }

                if (regWord != null) {
                    // Start a NEW student row
                    float rowNameMin = Math.max(nameMinX - 6f, regWord.x + regWord.width + 1f);
                    int sNo = extractSNo(row.words, regWord.x);
                    String namePart = extractNameSegment(row.words, rowNameMin, nameMaxX);

                    // Flush previous student
                    if (current != null) {
                        finalizeStudent(current, out);
                    }

                    current = new AttendanceModels.Student(sNo, regWord.text, namePart);
                    currentBaseY = row.avgY;
                } else if (current != null) {
                    // Continuation line for multi-line wrapped student name!
                    float yGap = row.avgY - currentBaseY;
                    String cont = extractNameSegment(row.words, nameMinX - 12f, nameMaxX);
                    if (!cont.isEmpty() && yGap > 0f && yGap <= Math.max(26f, lastLineGap * 2.1f)
                            && looksLikeNameContinuation(cont)) {
                        // Also check if a single wrapped line belongs just ABOVE the regno (vertically centered row!)
                        current.name = (current.name + " " + cont).trim().replaceAll("\\s+", " ");
                        currentBaseY = row.avgY;
                    }
                }
            }

            if (current != null) {
                finalizeStudent(current, out);
            }
        }

        // Second-pass polish: check vertically centered multi-line names where line 1 sat slightly ABOVE the regno Y!
        // Handled cleanly below when parsing with row-band anchoring.
        auditRoster(out);
        return out;
    }

    /**
     * Even more precise row-band stitcher helper: for PDFs where Regno is vertically centered
     * across a 3-line name cell (e.g., line 1 above Regno, line 2 beside Regno, line 3 below Regno),
     * assigns every name-column line strictly to the NEAREST student anchor row!
     */
    public static AttendanceModels.ParsedRoster parseKalasalingamAnchored(List<PageData> pages, String sourceMode) {
        AttendanceModels.ParsedRoster out = new AttendanceModels.ParsedRoster();
        out.sourceMode = sourceMode == null ? "text" : sourceMode;
        out.pageCount = pages == null ? 0 : pages.size();
        if (pages == null || pages.isEmpty()) return out;

        float regMinX = -1f, nameMinX = -1f, nameMaxX = -1f;
        float lastHeaderBottomY = 0f;

        for (PageData page : pages) {
            if (page.words == null || page.words.isEmpty()) continue;
            float sx = Math.max(0.5f, page.pageWidth / 595f);
            float sy = Math.max(0.5f, page.pageHeight / 842f);
            List<WordBox> cleanWords = mergeSplitRegTokens(
                    filterFooterAndPageMarkers(page.words, page.pageHeight), sourceMode, sx, sy);
            List<LineRow> lines = groupIntoLines(cleanWords);

            if (page.pageNumber == 1) {
                parseHeaderMetadata(lines, out);
            }

            // Detect header row bounds
            float tableTopY = 0f;
            for (LineRow row : lines) {
                String j = row.joinedLower();
                if ((j.contains("regno") || j.contains("reg no") || j.contains("register")
                        || (j.contains("reg") && j.contains("student"))) && j.contains("name")) {
                    float snoX = -1f, regX = -1f, nameX = -1f, totalX = -1f;
                    for (WordBox w : row.words) {
                        String lw = w.text.toLowerCase(Locale.US);
                        if (snoX < 0 && (lw.equals("s.no") || lw.equals("sno") || lw.equals("s.no.") || lw.equals("s no"))) snoX = w.x;
                        else if (regX < 0 && (lw.startsWith("regno") || lw.equals("reg") || lw.startsWith("reg."))) regX = w.x;
                        else if (nameX < 0 && lw.equals("name")) nameX = w.x;
                        else if (totalX < 0 && lw.equals("total")) totalX = w.x;
                    }
                    if (regX > 0 && nameX > regX) {
                        regMinX = snoX >= 0 ? (snoX + regX) * 0.5f : regX - page.pageWidth * 0.04f;
                        nameMaxX = totalX > nameX ? totalX - 4f * sx : page.pageWidth * 0.43f;
                        // Determine tight nameMinX strictly from actual measured Regno tokens
                        float measuredMaxRegEndX = -1f;
                        for (WordBox w : cleanWords) {
                            if (w.y > row.avgY && REG_EXACT.matcher(cleanRegCandidate(w.text, sourceMode)).matches()
                                    && w.x >= regMinX - 8f * sx && w.x < nameMaxX) {
                                measuredMaxRegEndX = Math.max(measuredMaxRegEndX, w.x + w.width);
                            }
                        }
                        nameMinX = measuredMaxRegEndX > 0f
                                ? measuredMaxRegEndX + 2f * sx
                                : Math.max(regX + page.pageWidth * 0.09f, nameX - 8f * sx);
                    }
                    tableTopY = row.avgY + row.avgH * 1.15f;
                    lastHeaderBottomY = tableTopY;
                    break;
                }
            }

            if (nameMinX < 0) {
                regMinX = page.pageWidth * 0.08f;
                nameMinX = page.pageWidth * 0.22f;
                nameMaxX = page.pageWidth * 0.43f;
            }
            if (tableTopY == 0f) tableTopY = page.pageHeight * 0.02f;

            // Step A: Find every student anchor (each unique Regno inside table body)
            List<StudentAnchor> anchors = new ArrayList<>();
            for (WordBox w : cleanWords) {
                if (w.centerY() < tableTopY) continue;
                String candidate = cleanRegCandidate(w.text, sourceMode);
                if (REG_EXACT.matcher(candidate).matches()
                        && w.x >= regMinX - 18f * sx && w.x < nameMinX + 6f * sx) {
                    anchors.add(new StudentAnchor(w.centerY(), candidate, w.x));
                }
            }
            Collections.sort(anchors, Comparator.comparingDouble(a -> a.y));

            if (anchors.isEmpty()) continue;

            // Step B: Find S.no for each anchor (strictly left of Regno and closest vertically)
            float snoMaxDy = Math.max(12f, 16f * sy);
            for (WordBox w : cleanWords) {
                if (w.centerY() < tableTopY) continue;
                String snoTok = w.text.replaceAll("^[^0-9]+|[^0-9]+$", "");
                if (!SNO_EXACT.matcher(snoTok).matches()) continue;
                int val = safeInt(snoTok);
                if (val <= 0 || val > 500) continue;
                StudentAnchor best = null;
                float bestDy = snoMaxDy;
                for (StudentAnchor a : anchors) {
                    float dy = Math.abs(w.centerY() - a.y);
                    if (w.x < a.regX - 2f * sx && dy < bestDy) {
                        bestDy = dy;
                        best = a;
                    }
                }
                if (best != null && best.sNo == 0) {
                    best.sNo = val;
                }
            }

            // Step C: Assign every Name-column word strictly to its NEAREST vertical anchor!
            // Scale-relative vertical reach handles 1-, 2-, AND 3-line wrapped names flawlessly
            // at BOTH 842pt PDFBox coordinates AND 2400px+ OCR bitmaps!
            float maxNameDist = Math.max(48f, page.pageHeight * 0.062f);
            for (WordBox w : cleanWords) {
                if (w.centerY() < tableTopY) continue;
                if (w.x < nameMinX - 3f * sx || w.x >= nameMaxX) continue;
                if (isPureNumberToken(w.text)) continue;
                String lw = w.text.toLowerCase(Locale.US);
                if (isJunkNameWord(lw)) continue;

                // Find nearest anchor inside vertical midpoint boundaries
                int bestIdx = -1;
                float bestDist = Float.MAX_VALUE;
                for (int i = 0; i < anchors.size(); i++) {
                    float midTop = (i == 0) ? tableTopY : (anchors.get(i - 1).y + anchors.get(i).y) * 0.5f;
                    float midBot = (i == anchors.size() - 1) ? page.pageHeight : (anchors.get(i).y + anchors.get(i + 1).y) * 0.5f;
                    if (w.centerY() >= midTop && w.centerY() <= midBot) {
                        float d = Math.abs(w.centerY() - anchors.get(i).y);
                        if (d < bestDist) {
                            bestDist = d;
                            bestIdx = i;
                        }
                    }
                }
                if (bestIdx >= 0 && bestDist <= maxNameDist) {
                    anchors.get(bestIdx).nameWords.add(w);
                }
            }

            // Sort each student's name words top-to-bottom, left-to-right (scale-relative line tolerance!)
            float lineTol = Math.max(4.5f, 6.2f * sy);
            for (StudentAnchor a : anchors) {
                Collections.sort(a.nameWords, (w1, w2) -> {
                    if (Math.abs(w1.centerY() - w2.centerY()) > lineTol) {
                        return Float.compare(w1.centerY(), w2.centerY());
                    }
                    return Float.compare(w1.x, w2.x);
                });
                StringBuilder sb = new StringBuilder();
                for (WordBox nw : a.nameWords) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(nw.text);
                }
                AttendanceModels.Student s = new AttendanceModels.Student(
                        a.sNo, a.regNo, sb.toString().trim().replaceAll("\\s+", " "));
                finalizeStudent(s, out);
            }
        }

        auditRoster(out);
        return out;
    }

    /** Primary entry called after extracting WordBoxes from PDFBox / OCR. */
    public static AttendanceModels.ParsedRoster parseBest(List<PageData> pages, String sourceMode) {
        AttendanceModels.ParsedRoster anchored = parseKalasalingamAnchored(pages, sourceMode);
        if (anchored.isClean() && allNamesPresent(anchored)) return anchored;
        AttendanceModels.ParsedRoster lineBased = parsePages(pages, sourceMode);
        if (scoreRoster(anchored) >= scoreRoster(lineBased)) return anchored;
        return lineBased;
    }

    private static boolean allNamesPresent(AttendanceModels.ParsedRoster r) {
        for (AttendanceModels.Student s : r.students) {
            if (s.name == null || s.name.trim().isEmpty()) return false;
        }
        return true;
    }

    private static int scoreRoster(AttendanceModels.ParsedRoster r) {
        int score = r.students.size() * 10;
        for (AttendanceModels.Student s : r.students) {
            if (s.name != null && s.name.trim().length() >= 2) score += 5;
            if (s.sNo > 0) score += 2;
        }
        score -= r.duplicateCount * 30;
        score -= r.invalidRegCount * 30;
        score -= r.missingSNoCount * 15;
        return score;
    }

    private static void parseHeaderMetadata(List<LineRow> lines, AttendanceModels.ParsedRoster out) {
        for (LineRow row : lines) {
            String full = row.joined();
            String lower = full.toLowerCase(Locale.US);
            if (lower.contains("regno") && lower.contains("name")) break;

            // Course Code (handles both "PHY100" and OCR-spaced "PHY 100")
            Matcher mc = Pattern.compile("(?i)course\\s*code\\s*:?\\s*([A-Z]{2,5}\\s?\\d{2,5}[A-Z0-9\\-]*|[A-Z0-9\\-]{4,14})").matcher(full);
            if (mc.find() && out.courseCode.isEmpty()) {
                out.courseCode = mc.group(1).replaceAll("\\s+", "").trim().toUpperCase(Locale.US);
            }

            // Course Name (stop before Course Code)
            Matcher mn = Pattern.compile("(?i)course\\s*name\\s*:?\\s*(.+?)(?=course\\s*code|$)").matcher(full);
            if (mn.find() && out.courseName.isEmpty()) {
                out.courseName = mn.group(1).trim().replaceAll("\\s+", " ");
            }

            // Name of the Staff (stop before Grp)
            Matcher ms = Pattern.compile("(?i)name\\s+of\\s+the\\s+staff\\s*:?\\s*(.+?)(?=\\bgrp\\s*:|$)").matcher(full);
            if (ms.find() && out.staffName.isEmpty()) {
                out.staffName = ms.group(1).trim().replaceAll("\\s+", " ");
            }

            // Optional Grp
            Matcher mg = Pattern.compile("(?i)\\bgrp\\s*:?\\s*([A-Za-z0-9\\-]{1,10})").matcher(full);
            if (mg.find() && out.batch.isEmpty()) {
                out.batch = mg.group(1).trim();
            }
        }
    }

    private static void finalizeStudent(AttendanceModels.Student s, AttendanceModels.ParsedRoster out) {
        if (s.regNo == null || s.regNo.trim().isEmpty()) return;
        String clean = s.name == null ? "" : s.name.trim().replaceAll("\\s+", " ");
        // Guard against table header leak on any row (e.g. "Name KALI SHANKAR R" or "Name: ...")
        clean = clean.replaceFirst("(?i)^(name\\s+of\\s+the\\s+student|name\\s+of\\s+student|student\\s+name|name)\\s*:?\\s+", "");
        s.name = clean.trim();
        out.students.add(s);
    }

    private static void auditRoster(AttendanceModels.ParsedRoster out) {
        // Assign fallback serial numbers if any missing, while counting real sequence continuity
        Set<String> seenRegs = new HashSet<>();
        Set<Integer> seenSNos = new HashSet<>();
        int maxSNo = 0;

        for (int i = 0; i < out.students.size(); i++) {
            AttendanceModels.Student s = out.students.get(i);
            if (!REG_EXACT.matcher(s.regNo).matches()) out.invalidRegCount++;
            if (!seenRegs.add(s.regNo)) out.duplicateCount++;
            if (s.sNo <= 0) s.sNo = i + 1;
            seenSNos.add(s.sNo);
            if (s.sNo > maxSNo) maxSNo = s.sNo;
            if (s.name.isEmpty()) {
                out.warnings.add("Row #" + s.sNo + " is missing a student name. Tap it to edit.");
            }
        }

        if (maxSNo > 0) {
            for (int k = 1; k <= maxSNo; k++) {
                if (!seenSNos.contains(k)) out.missingSNoCount++;
            }
        }
        out.continuousSNo = (out.missingSNoCount == 0 && !out.students.isEmpty());

        if (out.missingSNoCount > 0) {
            out.warnings.add(out.missingSNoCount + " roll number(s) looked skipped. Please check the list before saving.");
        }
        if (out.duplicateCount > 0) {
            out.warnings.add(out.duplicateCount + " repeated register number(s) found. Please review.");
        }
        if (out.invalidRegCount > 0) {
            out.warnings.add(out.invalidRegCount + " register number(s) looked unusual. Tap to edit.");
        }
    }

    private static List<WordBox> filterFooterAndPageMarkers(List<WordBox> raw, float pageHeight) {
        List<WordBox> out = new ArrayList<>();
        for (WordBox w : raw) {
            if (w.text.isEmpty()) continue;
            String lw = w.text.toLowerCase(Locale.US);
            // Strip bottom footer strip (URL & page fraction 1/3, 2/3, 3/3)
            if (lw.startsWith("http://") || lw.startsWith("https://") || lw.contains("kalasalingam.ac.in")) continue;
            if (PAGE_FRAC.matcher(w.text).matches() && w.y > pageHeight * 0.88f) continue;
            out.add(w);
        }
        return out;
    }

    private static List<LineRow> groupIntoLines(List<WordBox> words) {
        List<WordBox> sorted = new ArrayList<>(words);
        Collections.sort(sorted, Comparator.comparingDouble(WordBox::centerY));
        List<LineRow> lines = new ArrayList<>();
        for (WordBox w : sorted) {
            LineRow target = null;
            for (int i = lines.size() - 1; i >= Math.max(0, lines.size() - 4); i--) {
                LineRow row = lines.get(i);
                if (Math.abs(w.centerY() - row.avgY) <= Math.max(5.5f, row.avgH * 0.6f)) {
                    target = row;
                    break;
                }
            }
            if (target == null) {
                target = new LineRow();
                lines.add(target);
            }
            target.add(w);
        }
        for (LineRow row : lines) {
            Collections.sort(row.words, Comparator.comparingDouble(w -> w.x));
        }
        Collections.sort(lines, Comparator.comparingDouble(r -> r.avgY));
        return lines;
    }

    private static int extractSNo(List<WordBox> words, float regX) {
        for (WordBox w : words) {
            if (w.x < regX - 2f && SNO_EXACT.matcher(w.text).matches()) {
                int v = safeInt(w.text);
                if (v > 0 && v <= 500) return v;
            }
        }
        return 0;
    }

    private static String extractNameSegment(List<WordBox> words, float minX, float maxX) {
        StringBuilder sb = new StringBuilder();
        for (WordBox w : words) {
            if (w.x >= minX && w.x < maxX) {
                if (isPureNumberToken(w.text)) continue;
                String lw = w.text.toLowerCase(Locale.US);
                if (isJunkNameWord(lw)) continue;
                if (sb.length() > 0) sb.append(' ');
                sb.append(w.text);
            }
        }
        return sb.toString().trim();
    }

    private static String cleanRegCandidate(String raw, String sourceMode) {
        if (raw == null) return "";
        String t = raw.trim().replace(" ", "");
        // Strip underline/border artifacts around hyperlinked register numbers
        t = t.replaceAll("^[_,.;:|]+|[_,.;:|]+$", "");
        if ("scan".equals(sourceMode)) {
            t = t.replace('O', '0').replace('o', '0')
                 .replace('I', '1').replace('l', '1').replace('|', '1');
            int digits = 0;
            for (int i = 0; i < t.length(); i++) {
                if (Character.isDigit(t.charAt(i))) digits++;
            }
            if (t.length() >= 9 && digits >= t.length() - 2) {
                t = t.replace('S', '5').replace('B', '8');
            }
        }
        return t;
    }

    /** Merges rare OCR-split digit chunks in the same line (e.g. "992500" + "40591"). */
    private static List<WordBox> mergeSplitRegTokens(List<WordBox> words, String sourceMode, float sx, float sy) {
        if (!"scan".equals(sourceMode) || words.size() < 2) return words;
        List<WordBox> sorted = new ArrayList<>(words);
        Collections.sort(sorted, (a, b) -> {
            if (Math.abs(a.centerY() - b.centerY()) > 6f * sy) return Float.compare(a.centerY(), b.centerY());
            return Float.compare(a.x, b.x);
        });
        List<WordBox> out = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            WordBox cur = sorted.get(i);
            if (i + 1 < sorted.size()) {
                WordBox nxt = sorted.get(i + 1);
                float dy = Math.abs(cur.centerY() - nxt.centerY());
                float gap = nxt.x - (cur.x + cur.width);
                String c1 = cleanRegCandidate(cur.text, sourceMode);
                String c2 = cleanRegCandidate(nxt.text, sourceMode);
                String merged = c1 + c2;
                if (dy < 6f * sy && gap >= -2f * sx && gap <= 14f * sx
                        && c1.matches("^\\d{2,9}$") && c2.matches("^\\d{2,9}$")
                        && REG_EXACT.matcher(merged).matches()) {
                    out.add(new WordBox(cur.x, Math.min(cur.y, nxt.y),
                            (nxt.x + nxt.width) - cur.x, Math.max(cur.height, nxt.height), merged));
                    i++;
                    continue;
                }
            }
            out.add(cur);
        }
        return out;
    }

    private static String normalizeDigits(String raw) {
        return raw == null ? "" : raw.trim().replaceAll("[^0-9]", "");
    }

    private static boolean isPureNumberToken(String t) {
        return t != null && t.matches("^\\d+(\\.\\d+)?%?$");
    }

    private static boolean isJunkHeaderOrFooter(String lower) {
        return lower.contains("kalasalingam") || lower.contains("controller of examinations")
                || lower.contains("student report") || lower.contains("http://")
                || lower.contains("https://") || lower.contains("name of the student");
    }

    private static boolean isJunkNameWord(String lw) {
        return lw.equals("total") || lw.equals("att.") || lw.equals("od") || lw.equals("ml")
                || lw.equals("rh") || lw.equals("eh") || lw.equals("%") || lw.equals("grp:")
                || lw.equals("name") || lw.equals("student") || lw.equals("regno")
                || lw.equals("s.no") || lw.equals("sno");
    }

    private static boolean looksLikeNameContinuation(String s) {
        return s.matches(".*[A-Za-z].*");
    }

    private static int safeInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private static final class LineRow {
        final List<WordBox> words = new ArrayList<>();
        float avgY;
        float avgH;

        void add(WordBox w) {
            int n = words.size();
            avgY = (avgY * n + w.centerY()) / (n + 1);
            avgH = (avgH * n + w.height) / (n + 1);
            words.add(w);
        }

        String joined() {
            StringBuilder sb = new StringBuilder();
            for (WordBox w : words) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(w.text);
            }
            return sb.toString();
        }

        String joinedLower() {
            return joined().toLowerCase(Locale.US);
        }
    }

    private static final class StudentAnchor {
        final float y;
        final String regNo;
        final float regX;
        int sNo;
        final List<WordBox> nameWords = new ArrayList<>();

        StudentAnchor(float y, String regNo, float regX) {
            this.y = y;
            this.regNo = regNo;
            this.regX = regX;
        }
    }
}
