package app.cloy.ui;

import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import app.cloy.R;
import app.cloy.data.ClassEntry;
import app.cloy.data.Prefs;
import app.cloy.util.QrUtil;
import app.cloy.util.ShareCodeUtil;
import app.cloy.util.TimeUtil;

public final class UiDialogs {
    public interface OnClassSaved { void onSave(ClassEntry entry); }
    public interface OnClassDeleted { void onDelete(ClassEntry entry); }
    public interface OnTextSaved { void onSave(String value); }
    public interface OnShareImported { void onImported(List<ClassEntry> entries); }

    private static final String[] PALETTE = new String[]{
            "#3B6B9A", "#2B7A69", "#9B6B28", "#5A4B8A", "#8A4B5C", "#4A6FA5", "#3E7A56"
    };

    private UiDialogs() {}

    public static void showEditClassDialog(Context ctx, ClassEntry existing, int defaultDayOrder,
                                           OnClassSaved onSave, OnClassDeleted onDelete) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.dialog_edit_class, null);
        Spinner spDay = view.findViewById(R.id.spDayOrder);
        View btnPickStart = view.findViewById(R.id.btnPickStart);
        View btnPickEnd = view.findViewById(R.id.btnPickEnd);
        TextView tvStartPick = view.findViewById(R.id.tvStartPick);
        TextView tvEndPick = view.findViewById(R.id.tvEndPick);
        EditText etCode = view.findViewById(R.id.etCourseCode);
        EditText etSection = view.findViewById(R.id.etSection);
        EditText etRoom = view.findViewById(R.id.etRoom);
        boolean isFaculty = new Prefs(ctx).isFaculty();
        etSection.setVisibility(isFaculty ? View.VISIBLE : View.GONE);

        String[] dayLabels = new String[]{"Day Order 1", "Day Order 2", "Day Order 3", "Day Order 4", "Day Order 5"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, dayLabels);
        spDay.setAdapter(adapter);

        boolean isEdit = existing != null;
        final int[] chosenStart = new int[]{isEdit ? existing.startMin : 540};
        final int[] chosenEnd = new int[]{isEdit ? existing.endMin : 590};

        if (isEdit) {
            spDay.setSelection(Math.max(0, Math.min(4, existing.dayOrder - 1)));
            etCode.setText(existing.courseCode.isEmpty() ? existing.title : existing.courseCode);
            etSection.setText(existing.faculty);
            etRoom.setText(existing.room);
        } else {
            spDay.setSelection(Math.max(0, Math.min(4, defaultDayOrder - 1)));
        }

        tvStartPick.setText(TimeUtil.format12(chosenStart[0]));
        tvEndPick.setText(TimeUtil.format12(chosenEnd[0]));

        btnPickStart.setOnClickListener(v -> {
            int h = (chosenStart[0] / 60) % 24;
            int m = chosenStart[0] % 60;
            new TimePickerDialog(ctx, (picker, hourOfDay, minute) -> {
                chosenStart[0] = hourOfDay * 60 + minute;
                tvStartPick.setText(TimeUtil.format12(chosenStart[0]));
                if (chosenEnd[0] <= chosenStart[0]) {
                    chosenEnd[0] = Math.min(23 * 60 + 59, chosenStart[0] + 50);
                    tvEndPick.setText(TimeUtil.format12(chosenEnd[0]));
                }
            }, h, m, false).show();
        });

        btnPickEnd.setOnClickListener(v -> {
            int h = (chosenEnd[0] / 60) % 24;
            int m = chosenEnd[0] % 60;
            new TimePickerDialog(ctx, (picker, hourOfDay, minute) -> {
                int picked = hourOfDay * 60 + minute;
                if (picked <= chosenStart[0]) {
                    Toast.makeText(ctx, "End time must be after start time", Toast.LENGTH_SHORT).show();
                    return;
                }
                chosenEnd[0] = picked;
                tvEndPick.setText(TimeUtil.format12(chosenEnd[0]));
            }, h, m, false).show();
        });

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle(isEdit ? "Edit class" : "Add class")
                .setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(isEdit ? "Save" : "Add", (d, w) -> {
                    String code = etCode.getText().toString().trim().toUpperCase();
                    if (code.isEmpty()) {
                        Toast.makeText(ctx, "Enter a course code", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int startMin = chosenStart[0];
                    int endMin = chosenEnd[0];
                    if (endMin <= startMin) endMin = startMin + 50;

                    ClassEntry target = isEdit ? existing : new ClassEntry();
                    target.dayOrder = spDay.getSelectedItemPosition() + 1;
                    target.startMin = startMin;
                    target.endMin = endMin;
                    target.courseCode = code;
                    target.title = "";
                    if (isFaculty) {
                        target.faculty = etSection.getText().toString().trim();
                    }
                    target.room = ClassEntry.normalizeRoom(etRoom.getText().toString());
                    target.isLab = false;
                    if (!isEdit) {
                        int idx = Math.abs(target.getCourseKey().hashCode()) % PALETTE.length;
                        target.colorHex = PALETTE[idx];
                    }
                    onSave.onSave(target);
                });

        if (isEdit && onDelete != null) {
            builder.setNeutralButton("Delete", (d, w) -> onDelete.onDelete(existing));
        }
        builder.show();
    }

    public static void showSetRoomDialog(Context ctx, String courseLabel, OnTextSaved onSave) {
        EditText input = new EditText(ctx);
        input.setHint("e.g. 11412");
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        int pad = dp(ctx, 14);
        input.setPadding(pad, pad, pad, pad);

        android.widget.FrameLayout container = new android.widget.FrameLayout(ctx);
        int m = dp(ctx, 20);
        container.setPadding(m, dp(ctx, 10), m, dp(ctx, 4));
        container.addView(input);

        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Set room for " + courseLabel)
                .setMessage("Updates every weekly session at once. Tap the QR icon afterward to share updated rooms with classmates.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (d, w) -> {
                    String room = ClassEntry.normalizeRoom(input.getText().toString());
                    if (room.isEmpty()) {
                        Toast.makeText(ctx, "Enter a valid room number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    onSave.onSave(room);
                })
                .show();
    }

    public static void showPasteShareCodeDialog(Context ctx, OnShareImported onImported) {
        EditText input = new EditText(ctx);
        input.setHint("Paste CLOY1:... code here");
        input.setMinLines(3);
        input.setMaxLines(5);
        input.setBackgroundResource(R.drawable.bg_input);
        int pad = dp(ctx, 12);
        input.setPadding(pad, pad, pad, pad);

        android.widget.FrameLayout container = new android.widget.FrameLayout(ctx);
        container.setPadding(dp(ctx, 20), dp(ctx, 10), dp(ctx, 20), dp(ctx, 4));
        container.addView(input);

        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Import Share Code")
                .setMessage("Decodes 100% offline — no internet needed.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        List<ClassEntry> entries = ShareCodeUtil.decode(input.getText().toString());
                        if (entries.isEmpty()) {
                            Toast.makeText(ctx, "Share code contains no classes", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        onImported.onImported(entries);
                    } catch (Exception e) {
                        Toast.makeText(ctx, "Invalid share code", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    /** Offline QR Share & Scan bottom sheet (ZXing core pure Java). */
    public static void showQrSheet(Context ctx, List<ClassEntry> entries,
                                   Runnable onScanCamera, Runnable onPickScreenshot,
                                   OnShareImported onImported) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_qr, null);

        TextView tabMyQr = sheet.findViewById(R.id.tabMyQr);
        TextView tabScanQr = sheet.findViewById(R.id.tabScanQr);
        LinearLayout panelMyQr = sheet.findViewById(R.id.panelMyQr);
        LinearLayout panelScanQr = sheet.findViewById(R.id.panelScanQr);
        ImageView imgQrPreview = sheet.findViewById(R.id.imgQrPreview);
        TextView tvQrHint = sheet.findViewById(R.id.tvQrHint);

        final String[] encodedHolder = new String[]{null};
        final Bitmap[] qrBmpHolder = new Bitmap[]{null};

        if (entries != null && !entries.isEmpty()) {
            try {
                encodedHolder[0] = ShareCodeUtil.encode(entries);
                qrBmpHolder[0] = QrUtil.encodeToBitmap(encodedHolder[0], 560);
                imgQrPreview.setImageBitmap(qrBmpHolder[0]);
            } catch (Exception e) {
                tvQrHint.setText("Could not generate QR code for this timetable.");
            }
        } else {
            tvQrHint.setText("Add or upload your classes first, or switch to Scan QR.");
        }

        Runnable selectMy = () -> {
            styleQrTab(ctx, tabMyQr, true);
            styleQrTab(ctx, tabScanQr, false);
            panelMyQr.setVisibility(View.VISIBLE);
            panelScanQr.setVisibility(View.GONE);
        };
        Runnable selectScan = () -> {
            styleQrTab(ctx, tabMyQr, false);
            styleQrTab(ctx, tabScanQr, true);
            panelMyQr.setVisibility(View.GONE);
            panelScanQr.setVisibility(View.VISIBLE);
        };

        tabMyQr.setOnClickListener(v -> selectMy.run());
        tabScanQr.setOnClickListener(v -> selectScan.run());

        // Default to Scan tab if user has no classes yet
        if (entries == null || entries.isEmpty()) selectScan.run();
        else selectMy.run();

        sheet.findViewById(R.id.btnCopyQrCode).setOnClickListener(v -> {
            if (encodedHolder[0] == null) {
                Toast.makeText(ctx, "Add classes first", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("CLOY Timetable", encodedHolder[0]));
                Toast.makeText(ctx, "Share code copied", Toast.LENGTH_SHORT).show();
            }
        });

        sheet.findViewById(R.id.btnShareQrImage).setOnClickListener(v -> {
            if (qrBmpHolder[0] == null) {
                Toast.makeText(ctx, "Add classes first", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                Uri pngUri = QrUtil.saveQrPngToCache(ctx, qrBmpHolder[0]);
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("image/png");
                share.putExtra(Intent.EXTRA_STREAM, pngUri);
                share.putExtra(Intent.EXTRA_TEXT, "Scan this QR in CLOY to get our timetable — 100% offline.");
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ctx.startActivity(Intent.createChooser(share, "Share QR"));
            } catch (Exception e) {
                Toast.makeText(ctx, "Could not share QR image", Toast.LENGTH_SHORT).show();
            }
        });

        sheet.findViewById(R.id.btnScanCamera).setOnClickListener(v -> {
            dialog.dismiss();
            if (onScanCamera != null) onScanCamera.run();
        });

        sheet.findViewById(R.id.btnPickQrScreenshot).setOnClickListener(v -> {
            dialog.dismiss();
            if (onPickScreenshot != null) onPickScreenshot.run();
        });

        sheet.findViewById(R.id.btnPasteCodeFromQr).setOnClickListener(v -> {
            dialog.dismiss();
            showPasteShareCodeDialog(ctx, onImported);
        });

        dialog.setContentView(sheet);
        dialog.show();
    }

    private static void styleQrTab(Context ctx, TextView tv, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(ctx, 8));
            gd.setColor(ContextCompat.getColor(ctx, R.color.cloy_surface));
            tv.setBackground(gd);
            tv.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
        } else {
            tv.setBackground(null);
            tv.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
        }
    }

    public static void shareApp(Context ctx) {
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, "CLOY");
        share.putExtra(Intent.EXTRA_TEXT,
                "Try CLOY — 100% offline timetable reminder app for students & faculty.\n" +
                "Download: https://github.com/rknaga31/CLOY/releases/latest");
        ctx.startActivity(Intent.createChooser(share, "Share CLOY"));
    }

    public static void openFeedbackEmail(Context ctx) {
        try {
            Intent mail = new Intent(Intent.ACTION_SENDTO);
            mail.setData(Uri.parse("mailto:" + IntroActivity.FEEDBACK_EMAIL));
            mail.putExtra(Intent.EXTRA_SUBJECT, "CLOY Feedback");
            ctx.startActivity(Intent.createChooser(mail, "Send feedback"));
        } catch (Exception e) {
            Toast.makeText(ctx, "Mail: " + IntroActivity.FEEDBACK_EMAIL, Toast.LENGTH_LONG).show();
        }
    }

    /** G3 Minimal Vertical Timeline Quick Guide — role-aware for Student vs Faculty. */
    public static void showQuickGuideSheet(Context ctx) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_quick_guide, null);

        boolean isFaculty = new Prefs(ctx).isFaculty();
        TextView roleChip = sheet.findViewById(R.id.tvQuickGuideRole);
        roleChip.setText(isFaculty ? "Faculty" : "Student");

        LinearLayout container = sheet.findViewById(R.id.guideTimelineContainer);
        String[][] items = isFaculty ? new String[][]{
                {"Zero Day Order confusion", "76-day Even Sem calendar & DO 1–5 synced automatically."},
                {"100% offline & private", "No internet permission, no accounts, no cloud servers."},
                {"Checked & on-device", "Your schedule never leaves your phone — zero tracking."},
                {"Section & room alerts", "Class code, section chip, and exact room before every period."},
                {"76 days verified", "Every working day, holiday & exam date double-checked."},
                {"Edit anytime", "Re-upload a sheet or tweak any period in seconds."}
        } : new String[][]{
                {"Share via QR", "One scan shares the full timetable with classmates — offline."},
                {"Three in one", "Replaces SIS screenshots, Excel room sheets & DO tables."},
                {"Right room, early", "Clean alert shows your course & venue before class starts."},
                {"Zero internet", "Works in every corridor, basement & flight mode."},
                {"Edit anytime", "Re-upload updated screenshots or adjust any slot fast."},
                {"76 days verified", "Full Even Sem Day Order calendar synced with zero guesswork."}
        };

        int accent = ContextCompat.getColor(ctx, R.color.cloy_accent);
        int lineCol = ContextCompat.getColor(ctx, R.color.cloy_border_strong);
        int textPrimary = ContextCompat.getColor(ctx, R.color.cloy_text);
        int textSecondary = ContextCompat.getColor(ctx, R.color.cloy_text_secondary);

        for (int i = 0; i < items.length; i++) {
            boolean isFirst = (i == 0);
            boolean isLast = (i == items.length - 1);

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);

            // Timeline rail (dot + delicate vertical line)
            LinearLayout rail = new LinearLayout(ctx);
            rail.setOrientation(LinearLayout.VERTICAL);
            rail.setGravity(Gravity.CENTER_HORIZONTAL);
            rail.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(ctx, 18), LinearLayout.LayoutParams.MATCH_PARENT));

            View dot = new View(ctx);
            int dsz = dp(ctx, isFirst ? 9 : 7);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.topMargin = dp(ctx, 4);
            dot.setLayoutParams(dlp);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(isFirst ? accent : lineCol);
            dot.setBackground(dg);
            rail.addView(dot);

            if (!isLast) {
                View line = new View(ctx);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        dp(ctx, 1), 0, 1f);
                llp.topMargin = dp(ctx, 3);
                line.setLayoutParams(llp);
                line.setBackgroundColor(lineCol);
                rail.addView(line);
            }

            // Text column
            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(ctx, 12);
            tlp.bottomMargin = isLast ? dp(ctx, 2) : dp(ctx, 14);
            textCol.setLayoutParams(tlp);

            TextView title = new TextView(ctx);
            title.setText(items[i][0]);
            title.setTextSize(13.5f);
            title.setTypeface(null, Typeface.BOLD);
            title.setTextColor(isFirst ? accent : textPrimary);

            TextView sub = new TextView(ctx);
            sub.setText(items[i][1]);
            sub.setTextSize(12f);
            sub.setLineSpacing(dp(ctx, 1), 1f);
            sub.setTextColor(textSecondary);
            sub.setPadding(0, dp(ctx, 2), 0, 0);

            textCol.addView(title);
            textCol.addView(sub);

            row.addView(rail);
            row.addView(textCol);
            container.addView(row);
        }

        sheet.findViewById(R.id.btnQuickGuideGotIt).setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(sheet);
        dialog.show();
    }

    public static void confirmReplaceIfNeeded(Context ctx, int existingCount, int newCount, Runnable onProceed) {
        if (existingCount <= 0) {
            onProceed.run();
            return;
        }
        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Replace current timetable?")
                .setMessage("This will replace your " + existingCount + " saved classes with " + newCount + " new classes.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Replace", (d, w) -> onProceed.run())
                .show();
    }

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
