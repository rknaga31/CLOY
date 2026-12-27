package app.cloy.attendance.pdf;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

import app.cloy.attendance.data.AttendanceModels;

/**
 * Generates a crisp, white, A4-clean PDF of the locked Attendance Summary
 * using Android's built-in PdfDocument API (zero extra libraries, 100% offline).
 *
 * Matches the locked D1 Boarding Ticket style with ruled columns, side notches,
 * dashed dividers, and the untouched cursive "Cloy" wordmark on the bottom-right stub.
 * Zero technical strings (no SHA/hash/demo labels).
 */
public final class AttendancePdfExporter {
    private static final int PAGE_W = 595; // A4 @ 72dpi
    private static final int PAGE_H = 842;
    private static final int MARGIN = 36;

    private AttendancePdfExporter() {}

    public static File exportToPdf(Context ctx, AttendanceModels.Session s) throws Exception {
        File dir = new File(ctx.getCacheDir(), "attendance_pdf");
        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();

        String safeCode = s.courseCode.replaceAll("[^A-Za-z0-9_-]", "");
        String safeDate = s.dateIso.replaceAll("[^0-9-]", "");
        File outFile = new File(dir, "CLOY_" + safeCode + "_" + safeDate + ".pdf");

        PdfDocument doc = new PdfDocument();
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create();
        PdfDocument.Page page = doc.startPage(info);
        Canvas c = page.getCanvas();

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int cardL = MARGIN;
        int cardR = PAGE_W - MARGIN;
        int cardW = cardR - cardL;
        int y = MARGIN;

        // Calculate dynamic card height based on absentee count (handles long lists on page 1 or paginates)
        List<AttendanceModels.AbsentItem> absents = s.absents;
        int headerH = 128;
        int kpiH = 54;
        int tableHeaderH = 26;
        int rowH = 24;
        int maxFirstPageRows = Math.min(absents.size(), 19);
        int tableH = absents.isEmpty() ? 48 : (tableHeaderH + maxFirstPageRows * rowH);
        int footerH = 44;
        int cardH = headerH + 18 + kpiH + 22 + tableH + 18 + footerH;

        // Outer white ticket card
        RectF cardRect = new RectF(cardL, y, cardR, y + cardH);
        paint.setColor(Color.WHITE);
        c.drawRoundRect(cardRect, 14, 14, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(Color.parseColor("#CBD5E1"));
        c.drawRoundRect(cardRect, 14, 14, paint);
        paint.setStyle(Paint.Style.FILL);

        // Top Header Block
        paint.setColor(Color.parseColor("#4F46E5"));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(9f);
        String doText = s.dayOrder > 0 ? "ATTENDANCE  ·  DAY ORDER " + s.dayOrder : "ATTENDANCE SUMMARY";
        c.drawText(doText, cardL + 20, y + 26, paint);

        paint.setColor(Color.parseColor("#0F172A"));
        paint.setTextSize(20f);
        c.drawText(s.courseCode.toUpperCase(), cardL + 20, y + 50, paint);

        paint.setColor(Color.parseColor("#475569"));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(10.5f);
        String cleanCourseName = safe(s.courseName, "");
        String nameLine;
        if (!cleanCourseName.isEmpty() && !cleanCourseName.equalsIgnoreCase(s.courseCode.trim())) {
            nameLine = cleanCourseName + ((s.batch != null && !s.batch.equals("All batches") && !s.batch.isEmpty())
                    ? "  ·  " + s.batch : "");
        } else {
            nameLine = (s.batch != null && !s.batch.equals("All batches") && !s.batch.isEmpty())
                    ? s.batch : "";
        }
        if (!nameLine.isEmpty()) {
            c.drawText(nameLine, cardL + 20, y + 66, paint);
        }

        // Right meta (skip bare "—" when room is unset so it looks clean)
        paint.setTextAlign(Paint.Align.RIGHT);
        boolean hasRoom = s.room != null && !s.room.trim().isEmpty();
        if (hasRoom) {
            paint.setColor(Color.parseColor("#0F172A"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(11f);
            c.drawText("Room " + s.room.trim(), cardR - 20, y + 40, paint);
            paint.setColor(Color.parseColor("#475569"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            paint.setTextSize(9.5f);
            c.drawText(safe(s.periodLabel, ""), cardR - 20, y + 55, paint);
        } else {
            paint.setColor(Color.parseColor("#0F172A"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(10.5f);
            c.drawText(safe(s.periodLabel, s.dateLabel), cardR - 20, y + 48, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);

        // Divider + Faculty / Topic row
        paint.setColor(Color.parseColor("#E2E8F0"));
        paint.setStrokeWidth(1f);
        c.drawLine(cardL + 20, y + 80, cardR - 20, y + 80, paint);

        paint.setColor(Color.parseColor("#64748B"));
        paint.setTextSize(8.5f);
        c.drawText("FACULTY", cardL + 20, y + 95, paint);
        c.drawText("TOPIC", cardL + cardW / 2f, y + 95, paint);

        paint.setColor(Color.parseColor("#0F172A"));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(10.5f);
        c.drawText(safe(s.facultyName, "—"), cardL + 20, y + 111, paint);
        c.drawText(trimTo(safe(s.topic, "—"), 42), cardL + cardW / 2f, y + 111, paint);

        // First Perforation with semicircular notches
        y += headerH + 9;
        drawPerforation(c, cardL, cardR, y);
        y += 9;

        // 4-Column KPI Strip (Total | Present | Absent | %)
        paint.setColor(Color.parseColor("#F8FAFC"));
        c.drawRect(cardL + 1, y, cardR - 1, y + kpiH, paint);
        paint.setColor(Color.parseColor("#CBD5E1"));
        c.drawLine(cardL, y, cardR, y, paint);
        c.drawLine(cardL, y + kpiH, cardR, y + kpiH, paint);

        float colW = cardW / 4f;
        String[] labels = {"TOTAL", "PRESENT", "ABSENT", "%"};
        String[] vals = {
                String.valueOf(s.totalCount),
                String.valueOf(s.presentCount),
                String.valueOf(s.absentCount),
                s.getRateLabel()
        };
        int[] valColors = {
                Color.parseColor("#0F172A"),
                Color.parseColor("#047857"),
                Color.parseColor("#DC2626"),
                Color.parseColor("#0F172A")
        };

        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 4; i++) {
            float cx = cardL + colW * i + colW / 2f;
            if (i > 0) {
                paint.setColor(Color.parseColor("#E2E8F0"));
                c.drawLine(cardL + colW * i, y, cardL + colW * i, y + kpiH, paint);
            }
            paint.setColor(Color.parseColor("#64748B"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(8.5f);
            c.drawText(labels[i], cx, y + 20, paint);

            paint.setColor(valColors[i]);
            paint.setTextSize(15f);
            c.drawText(vals[i], cx, y + 40, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        y += kpiH + 14;

        // Absent Students Table
        paint.setColor(Color.parseColor("#DC2626"));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(9f);
        c.drawText("ABSENT STUDENTS (" + s.absentCount + ")", cardL + 20, y + 4, paint);
        y += 12;

        int tblL = cardL + 20;
        int tblR = cardR - 20;
        if (absents.isEmpty()) {
            RectF okBox = new RectF(tblL, y, tblR, y + 36);
            paint.setColor(Color.parseColor("#ECFDF3"));
            c.drawRoundRect(okBox, 8, 8, paint);
            paint.setColor(Color.parseColor("#047857"));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(10.5f);
            c.drawText("All " + s.totalCount + " students present", (tblL + tblR) / 2f, y + 22, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            y += 48;
        } else {
            int col1 = tblL + 36;      // #
            int col2 = col1 + 126;     // Register No.
            int col3 = tblR - 52;      // Name | Status

            // Header bar
            paint.setColor(Color.parseColor("#F8FAFC"));
            c.drawRect(tblL, y, tblR, y + tableHeaderH, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.parseColor("#CBD5E1"));
            c.drawRect(tblL, y, tblR, y + tableHeaderH + maxFirstPageRows * rowH, paint);
            paint.setStyle(Paint.Style.FILL);

            paint.setColor(Color.parseColor("#64748B"));
            paint.setTextSize(9f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            c.drawText("#", tblL + 12, y + 17, paint);
            c.drawText("Register No.", col1 + 10, y + 17, paint);
            c.drawText("Student Name", col2 + 10, y + 17, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText("Status", (col3 + tblR) / 2f, y + 17, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            y += tableHeaderH;

            for (int i = 0; i < maxFirstPageRows; i++) {
                AttendanceModels.AbsentItem a = absents.get(i);
                paint.setColor(Color.parseColor("#CBD5E1"));
                c.drawLine(tblL, y, tblR, y, paint);
                c.drawLine(col1, y - (i == 0 ? tableHeaderH : 0), col1, y + rowH, paint);
                c.drawLine(col2, y - (i == 0 ? tableHeaderH : 0), col2, y + rowH, paint);
                c.drawLine(col3, y - (i == 0 ? tableHeaderH : 0), col3, y + rowH, paint);

                paint.setColor(Color.parseColor("#64748B"));
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                paint.setTextSize(9.5f);
                c.drawText(String.valueOf(i + 1), tblL + 12, y + 16, paint);

                paint.setColor(Color.parseColor("#0F172A"));
                paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                paint.setTextSize(10f);
                c.drawText(a.regNo, col1 + 10, y + 16, paint);

                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                paint.setTextSize(9.5f);
                c.drawText(trimTo(a.name, 34), col2 + 10, y + 16, paint);

                paint.setColor(Color.parseColor("#DC2626"));
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paint.setTextAlign(Paint.Align.CENTER);
                c.drawText("A", (col3 + tblR) / 2f, y + 16, paint);
                paint.setTextAlign(Paint.Align.LEFT);
                y += rowH;
            }
        }

        // Second perforation + Bottom stub with untouched cursive Cloy wordmark
        y += 9;
        drawPerforation(c, cardL, cardR, y);
        y += 9;

        paint.setColor(Color.parseColor("#64748B"));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(9.5f);
        String dateNote = s.dateLabel + (s.updated ? "  ·  Updated" : "");
        c.drawText(dateNote, cardL + 20, y + 26, paint);

        // Render cursive "Cloy" wordmark as a crisp 4x Bitmap so ALL PDF viewers
        // (WhatsApp, Google Drive, Chrome, Adobe) display the Aurora gradient properly!
        drawCloyLogoBitmap(c, cardR - 20, y + 22);

        doc.finishPage(page);

        // Handle overflow absentees (>19) cleanly on Page 2 if ever needed
        if (absents.size() > maxFirstPageRows) {
            PdfDocument.PageInfo p2Info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create();
            PdfDocument.Page p2 = doc.startPage(p2Info);
            Canvas c2 = p2.getCanvas();
            int y2 = MARGIN + 20;
            paint.setColor(Color.parseColor("#0F172A"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(12f);
            c2.drawText(s.courseCode + " — Absent Students (continued)", MARGIN, y2, paint);
            y2 += 22;
            paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
            paint.setTextSize(10f);
            for (int i = maxFirstPageRows; i < absents.size(); i++) {
                AttendanceModels.AbsentItem a = absents.get(i);
                c2.drawText((i + 1) + ".  " + a.regNo + "   " + a.name, MARGIN, y2, paint);
                y2 += 18;
                if (y2 > PAGE_H - MARGIN - 20) break;
            }
            doc.finishPage(p2);
        }

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        } finally {
            doc.close();
        }
        return outFile;
    }

    public static void sharePdf(Context ctx, File pdfFile, String subject) {
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", pdfFile);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(Intent.createChooser(intent, "Save or share PDF"));
    }

    private static void drawPerforation(Canvas c, int left, int right, int cy) {
        Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
        dash.setStyle(Paint.Style.STROKE);
        dash.setColor(Color.parseColor("#CBD5E1"));
        dash.setStrokeWidth(1.2f);
        dash.setPathEffect(new DashPathEffect(new float[]{5f, 4f}, 0));
        c.drawLine(left + 12, cy, right - 12, cy, dash);

        Paint notch = new Paint(Paint.ANTI_ALIAS_FLAG);
        notch.setColor(Color.WHITE);
        c.drawCircle(left, cy, 8f, notch);
        c.drawCircle(right, cy, 8f, notch);
        notch.setStyle(Paint.Style.STROKE);
        notch.setColor(Color.parseColor("#CBD5E1"));
        notch.setStrokeWidth(1.2f);
        c.drawArc(new RectF(left - 8, cy - 8, left + 8, cy + 8), -90, 180, false, notch);
        c.drawArc(new RectF(right - 8, cy - 8, right + 8, cy + 8), 90, 180, false, notch);
    }

    /**
     * Android PdfDocument skips LinearGradient shaders on drawText in many PDF viewers.
     * Pre-rendering the untouched cursive "Cloy" wordmark to a 4x ARGB bitmap guarantees
     * crisp Aurora gradient display in WhatsApp, Google Drive, Chrome, and print.
     */
    private static void drawCloyLogoBitmap(Canvas pdfCanvas, float rightX, float centerY) {
        int scale = 4;
        float textSizePt = 21f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("cursive", Typeface.BOLD));
        p.setTextSize(textSizePt * scale);
        String word = "Cloy";
        float tw = p.measureText(word);
        Paint.FontMetrics fm = p.getFontMetrics();
        int bw = Math.max(1, (int) Math.ceil(tw + 16 * scale));
        int bh = Math.max(1, (int) Math.ceil((fm.descent - fm.ascent) + 8 * scale));

        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bmp);
        p.setShader(new LinearGradient(
                4 * scale, 0f, bw - 4 * scale, 0f,
                new int[]{Color.parseColor("#312E81"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")},
                null, Shader.TileMode.CLAMP));
        float baseline = 4 * scale - fm.ascent;
        bc.drawText(word, 8 * scale, baseline, p);

        float drawW = bw / (float) scale;
        float drawH = bh / (float) scale;
        RectF dst = new RectF(rightX - drawW + 4f, centerY - drawH * 0.5f, rightX + 4f, centerY + drawH * 0.5f);
        pdfCanvas.drawBitmap(bmp, null, dst, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        bmp.recycle();
    }

    private static String safe(String v, String fallback) {
        return (v == null || v.trim().isEmpty()) ? fallback : v.trim();
    }

    private static String trimTo(String v, int max) {
        if (v == null) return "";
        return v.length() <= max ? v : v.substring(0, max - 1) + "…";
    }
}
