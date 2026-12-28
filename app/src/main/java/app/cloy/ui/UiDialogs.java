package app.cloy.ui;

import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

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
    public interface OnShareImported { void onImported(ShareCodeUtil.DecodedShare decoded); }
    public interface OnImportConfirmed { void onConfirm(boolean switchToQrRole); }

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
        View lblSection = view.findViewById(R.id.lblSection);
        EditText etSection = view.findViewById(R.id.etSection);
        EditText etRoom = view.findViewById(R.id.etRoom);
        boolean isFaculty = new Prefs(ctx).isFaculty();
        lblSection.setVisibility(isFaculty ? View.VISIBLE : View.GONE);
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
            showModernTimePicker(ctx, "Start time", h, m, (hourOfDay, minute) -> {
                chosenStart[0] = hourOfDay * 60 + minute;
                tvStartPick.setText(TimeUtil.format12(chosenStart[0]));
                if (chosenEnd[0] <= chosenStart[0]) {
                    chosenEnd[0] = Math.min(23 * 60 + 59, chosenStart[0] + 50);
                    tvEndPick.setText(TimeUtil.format12(chosenEnd[0]));
                }
            });
        });

        btnPickEnd.setOnClickListener(v -> {
            int h = (chosenEnd[0] / 60) % 24;
            int m = chosenEnd[0] % 60;
            showModernTimePicker(ctx, "End time", h, m, (hourOfDay, minute) -> {
                int picked = hourOfDay * 60 + minute;
                if (picked <= chosenStart[0]) {
                    Toast.makeText(ctx, "End time must be after start time", Toast.LENGTH_SHORT).show();
                    return;
                }
                chosenEnd[0] = picked;
                tvEndPick.setText(TimeUtil.format12(chosenEnd[0]));
            });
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

    private interface OnTimeChosen { void onTime(int hourOfDay, int minute); }

    private static void showModernTimePicker(Context ctx, String title, int hour24, int minute, OnTimeChosen listener) {
        if (ctx instanceof FragmentActivity) {
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_12H)
                    .setHour(hour24)
                    .setMinute(minute)
                    .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                    .setTitleText(title)
                    .setTheme(R.style.Theme_CLOY_TimePicker)
                    .build();
            picker.addOnPositiveButtonClickListener(v -> listener.onTime(picker.getHour(), picker.getMinute()));
            picker.show(((FragmentActivity) ctx).getSupportFragmentManager(), "cloy_time_picker");
        } else {
            new TimePickerDialog(ctx, (p, h, m) -> listener.onTime(h, m), hour24, minute, false).show();
        }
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

        boolean isFaculty = new Prefs(ctx).isFaculty();
        String roomMsg = isFaculty
                ? "Updates every weekly session at once. Tap the QR icon afterward to refresh your backup QR."
                : "Updates every weekly session at once. Tap the QR icon afterward to share updated rooms with classmates.";
        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Set room for " + courseLabel)
                .setMessage(roomMsg)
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
        showPasteShareCodeDialog(ctx, new Prefs(ctx).isFaculty(), onImported);
    }

    public static void showPasteShareCodeDialog(Context ctx, boolean isFaculty, OnShareImported onImported) {
        EditText input = new EditText(ctx);
        input.setHint(isFaculty ? "Paste the backup or colleague code here" : "Paste a classmate's share code here");
        input.setMinLines(3);
        input.setMaxLines(5);
        input.setBackgroundResource(R.drawable.bg_input);
        int pad = dp(ctx, 12);
        input.setPadding(pad, pad, pad, pad);

        android.widget.FrameLayout container = new android.widget.FrameLayout(ctx);
        container.setPadding(dp(ctx, 20), dp(ctx, 10), dp(ctx, 20), dp(ctx, 4));
        container.addView(input);

        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle(isFaculty ? "Import Backup or Share Code" : "Import Classmate's Code")
                .setMessage(isFaculty
                        ? "Works offline — automatically detects Faculty or Student schedules."
                        : "Works offline — automatically detects Student or Faculty schedules.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        ShareCodeUtil.DecodedShare decoded = ShareCodeUtil.decodeWithNames(input.getText().toString());
                        if (decoded.entries.isEmpty()) {
                            Toast.makeText(ctx, "Share code contains no classes", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        onImported.onImported(decoded);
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
        showQrSheet(ctx, entries, new Prefs(ctx).isFaculty(), onScanCamera, onPickScreenshot, onImported);
    }

    /** Offline QR Share & Scan bottom sheet with explicit Student/Faculty role context. */
    public static void showQrSheet(Context ctx, List<ClassEntry> entries, boolean isFaculty,
                                   Runnable onScanCamera, Runnable onPickScreenshot,
                                   OnShareImported onImported) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_qr, null);

        TextView tvQrSheetTitle = sheet.findViewById(R.id.tvQrSheetTitle);
        TextView tvQrRoleBadge = sheet.findViewById(R.id.tvQrRoleBadge);
        TextView tabMyQr = sheet.findViewById(R.id.tabMyQr);
        TextView tabScanQr = sheet.findViewById(R.id.tabScanQr);
        LinearLayout panelMyQr = sheet.findViewById(R.id.panelMyQr);
        LinearLayout panelScanQr = sheet.findViewById(R.id.panelScanQr);
        ImageView imgQrPreview = sheet.findViewById(R.id.imgQrPreview);
        View layoutQrEmpty = sheet.findViewById(R.id.layoutQrEmpty);
        TextView tvQrEmptyTitle = sheet.findViewById(R.id.tvQrEmptyTitle);
        TextView tvQrEmptySub = sheet.findViewById(R.id.tvQrEmptySub);
        TextView tvQrHint = sheet.findViewById(R.id.tvQrHint);
        TextView tvScanCameraHint = sheet.findViewById(R.id.tvScanCameraHint);
        View btnCopyQrCode = sheet.findViewById(R.id.btnCopyQrCode);
        View btnShareQrImage = sheet.findViewById(R.id.btnShareQrImage);

        tvQrSheetTitle.setText(isFaculty ? "Backup or Share Timetable" : "Share or Scan Timetable");
        tvQrRoleBadge.setText(isFaculty ? "Faculty QR" : "Student QR");
        tvQrRoleBadge.setBackground(CloyTheme.makeSoftPill(ctx, 999));
        tvQrRoleBadge.setTextColor(CloyTheme.accentColor(ctx));
        tvScanCameraHint.setText(isFaculty
                ? "Snap a backup or colleague's QR — auto-detects Faculty or Student"
                : "Snap a classmate's QR — auto-detects Student or Faculty");

        final String[] encodedHolder = new String[]{null};
        final Bitmap[] qrBmpHolder = new Bitmap[]{null};
        final String roleForEncode = isFaculty ? ShareCodeUtil.ROLE_FACULTY : ShareCodeUtil.ROLE_STUDENT;

        if (entries != null && !entries.isEmpty()) {
            try {
                encodedHolder[0] = ShareCodeUtil.encode(ctx, entries, roleForEncode);
                qrBmpHolder[0] = QrUtil.encodeToBitmap(encodedHolder[0], 560);
                imgQrPreview.setImageBitmap(qrBmpHolder[0]);
                imgQrPreview.setVisibility(View.VISIBLE);
                layoutQrEmpty.setVisibility(View.GONE);
                tvQrHint.setText(isFaculty
                        ? "Colleagues can scan this, or screenshot it to back up your schedule — zero internet."
                        : "Classmates scan once to get your full timetable — zero internet.");
            } catch (Exception e) {
                imgQrPreview.setVisibility(View.GONE);
                layoutQrEmpty.setVisibility(View.VISIBLE);
                tvQrEmptyTitle.setText("QR unavailable");
                tvQrEmptySub.setText("Try again after saving");
                tvQrHint.setText("Could not generate QR code for this timetable.");
            }
        } else {
            imgQrPreview.setVisibility(View.GONE);
            layoutQrEmpty.setVisibility(View.VISIBLE);
            tvQrEmptyTitle.setText("No timetable yet");
            tvQrEmptySub.setText(isFaculty
                    ? "Upload your sheet or scan a backup QR"
                    : "Add classes or scan a classmate's QR");
            tvQrHint.setText(isFaculty
                    ? "Upload your sheet first, or switch to Scan QR."
                    : "Add or upload your classes first, or scan a classmate's QR.");
        }

        boolean hasQr = encodedHolder[0] != null && qrBmpHolder[0] != null;
        btnCopyQrCode.setEnabled(hasQr);
        btnCopyQrCode.setAlpha(hasQr ? 1f : 0.45f);
        btnShareQrImage.setEnabled(hasQr);
        btnShareQrImage.setAlpha(hasQr ? 1f : 0.45f);

        Runnable selectMy = () -> {
            styleQrTab(ctx, tabMyQr, true);
            styleQrTab(ctx, tabScanQr, false);
            panelMyQr.setVisibility(View.VISIBLE);
            panelScanQr.setVisibility(View.GONE);
            tvQrRoleBadge.setVisibility(View.VISIBLE);
        };
        Runnable selectScan = () -> {
            styleQrTab(ctx, tabMyQr, false);
            styleQrTab(ctx, tabScanQr, true);
            panelMyQr.setVisibility(View.GONE);
            panelScanQr.setVisibility(View.VISIBLE);
            tvQrRoleBadge.setVisibility(View.GONE);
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
                cm.setPrimaryClip(ClipData.newPlainText(
                        isFaculty ? "CLOY Faculty Timetable" : "CLOY Student Timetable",
                        encodedHolder[0]));
                Toast.makeText(ctx, isFaculty ? "Backup code copied" : "Share code copied", Toast.LENGTH_SHORT).show();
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
                share.putExtra(Intent.EXTRA_TEXT, isFaculty
                        ? "Scan this Faculty QR in CLOY to load this teaching schedule — 100% offline."
                        : "Scan this Student QR in CLOY to get our timetable — 100% offline.");
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ctx.startActivity(Intent.createChooser(share, isFaculty ? "Share Faculty QR" : "Share Student QR"));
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
            showPasteShareCodeDialog(ctx, isFaculty, onImported);
        });

        dialog.setContentView(sheet);
        View parent = (View) sheet.getParent();
        if (parent != null) parent.setBackgroundColor(Color.TRANSPARENT);
        dialog.show();
    }

    private static void styleQrTab(Context ctx, TextView tv, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(ctx, 8));
            gd.setColor(ContextCompat.getColor(ctx, R.color.cloy_surface_solid));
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

    /** Q1 Tap-to-Expand Quick Guide with I4 Glow Orbs — role-aware for Student vs Faculty. */
    public static void showQuickGuideSheet(Context ctx) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_quick_guide, null);

        boolean isFaculty = new Prefs(ctx).isFaculty();
        boolean sunset = CloyTheme.isSunset(ctx);
        int accent = CloyTheme.accentColor(ctx);
        int accentSoft = CloyTheme.accentSoftColor(ctx);
        int borderCol = ContextCompat.getColor(ctx, R.color.cloy_border);
        int textPrimary = ContextCompat.getColor(ctx, R.color.cloy_text);
        int textSecondary = ContextCompat.getColor(ctx, R.color.cloy_text_secondary);
        int textTertiary = ContextCompat.getColor(ctx, R.color.cloy_text_tertiary);

        TextView roleChip = sheet.findViewById(R.id.tvQuickGuideRole);
        roleChip.setText(isFaculty ? "Faculty" : "Student");
        roleChip.setBackground(CloyTheme.makeSoftPill(ctx, 999));
        roleChip.setTextColor(accent);

        LinearLayout container = sheet.findViewById(R.id.guideTimelineContainer);

        final int[] icons = isFaculty ? new int[]{
                R.drawable.ic_qg_qr,
                R.drawable.ic_qg_calendar,
                R.drawable.ic_qg_bell,
                R.drawable.ic_qg_shield,
                R.drawable.ic_qg_edit,
                R.drawable.ic_qg_widget
        } : new int[]{
                R.drawable.ic_qg_qr,
                R.drawable.ic_qg_merge,
                R.drawable.ic_qg_bell,
                R.drawable.ic_qg_offline,
                R.drawable.ic_qg_calendar,
                R.drawable.ic_qg_edit
        };

        final String[][] items = isFaculty ? new String[][]{
                {"Back up with QR", "Screenshot your QR code to keep a backup, or restore your timetable on a new phone offline."},
                {"Day Order calendar built in", "Today automatically knows if it is DO 1–5, a holiday, or exam week — no checking circulars."},
                {"Room alert before class", "Shows your room, course code, section, and time 10 minutes before class starts."},
                {"100% offline & private", "Your timetable stays only on your phone. No internet, no logins, no tracking."},
                {"Skip today or edit anytime", "Cancel just today’s class without deleting it from your weekly timetable, or re-upload anytime."},
                {"Home Screen Widget", "Long-press your home screen → Widgets → CLOY to keep your next room always visible."}
        } : new String[][]{
                {"Share with friends by QR", "Let classmates scan your QR code to copy your full schedule in one second — no internet needed."},
                {"All timetables in one app", "Combines your SIS Portal periods, Excel room numbers, and the Day Order calendar inside one clean screen."},
                {"Class & room reminders", "Sends a clean notification showing your exact room number before class starts, even with the screen locked."},
                {"Works with no internet", "Everything runs offline directly on your phone — zero mobile data or Wi-Fi required."},
                {"76-day semester calendar", "Every working day (21 Dec 2026 → 23 Apr 2027), holiday, and exam week is already synced accurately."},
                {"Edit or skip any class", "Fix a room number once to update every slot, long-press a class to skip today, or re-upload anytime."}
        };

        final int[] openIndex = new int[]{0};
        final FrameLayout[] orbFrames = new FrameLayout[items.length];
        final ImageView[] orbIcons = new ImageView[items.length];
        final TextView[] detailViews = new TextView[items.length];
        final ImageView[] chevrons = new ImageView[items.length];

        final int[] gradCols = sunset
                ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                : new int[]{Color.parseColor("#4F46E5"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};

        Runnable applyState = () -> {
            for (int i = 0; i < items.length; i++) {
                boolean isOpen = (i == openIndex[0]);

                if (isOpen) {
                    // I4 active Glow Orb: outer soft ring + inner Aurora/Sunset gradient circle
                    GradientDrawable halo = new GradientDrawable();
                    halo.setShape(GradientDrawable.OVAL);
                    halo.setColor(accentSoft);

                    GradientDrawable inner = new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradCols);
                    inner.setShape(GradientDrawable.OVAL);

                    LayerDrawable layered = new LayerDrawable(new GradientDrawable[]{halo, inner});
                    int inset = dp(ctx, 4);
                    layered.setLayerInset(1, inset, inset, inset, inset);
                    orbFrames[i].setBackground(layered);
                    orbFrames[i].animate().scaleX(1.06f).scaleY(1.06f).setDuration(180).start();
                    orbIcons[i].setImageTintList(ColorStateList.valueOf(Color.WHITE));

                    detailViews[i].setVisibility(View.VISIBLE);
                    chevrons[i].animate().rotation(90f).setDuration(180).start();
                    chevrons[i].setImageTintList(ColorStateList.valueOf(accent));
                } else {
                    // I4 resting Glow Orb: soft tinted circle with subtle border
                    GradientDrawable resting = new GradientDrawable();
                    resting.setShape(GradientDrawable.OVAL);
                    resting.setColor(accentSoft);
                    resting.setStroke(dp(ctx, 1), borderCol);

                    LayerDrawable layered = new LayerDrawable(new GradientDrawable[]{resting});
                    int inset = dp(ctx, 4);
                    layered.setLayerInset(0, inset, inset, inset, inset);
                    orbFrames[i].setBackground(layered);
                    orbFrames[i].animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                    orbIcons[i].setImageTintList(ColorStateList.valueOf(accent));

                    detailViews[i].setVisibility(View.GONE);
                    chevrons[i].animate().rotation(0f).setDuration(180).start();
                    chevrons[i].setImageTintList(ColorStateList.valueOf(textTertiary));
                }
            }
        };

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            if (i > 0) {
                View divider = new View(ctx);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1));
                dlp.leftMargin = dp(ctx, 64);
                divider.setLayoutParams(dlp);
                divider.setBackgroundColor(borderCol);
                container.addView(divider);
            }

            LinearLayout itemWrap = new LinearLayout(ctx);
            itemWrap.setOrientation(LinearLayout.VERTICAL);
            itemWrap.setBackgroundResource(R.drawable.bg_row_ripple);
            itemWrap.setClickable(true);
            itemWrap.setFocusable(true);

            LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));

            FrameLayout orb = new FrameLayout(ctx);
            int orbOuter = dp(ctx, 42);
            orb.setLayoutParams(new LinearLayout.LayoutParams(orbOuter, orbOuter));

            ImageView icon = new ImageView(ctx);
            int iconSize = dp(ctx, 18);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
            icon.setLayoutParams(ilp);
            icon.setImageResource(icons[i]);
            orb.addView(icon);

            TextView title = new TextView(ctx);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(ctx, 10);
            tlp.rightMargin = dp(ctx, 8);
            title.setLayoutParams(tlp);
            title.setText(items[i][0]);
            title.setTextSize(13.5f);
            title.setTypeface(null, Typeface.BOLD);
            title.setTextColor(textPrimary);

            ImageView chevron = new ImageView(ctx);
            chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, 16), dp(ctx, 16)));
            chevron.setImageResource(R.drawable.ic_chevron_right);

            header.addView(orb);
            header.addView(title);
            header.addView(chevron);

            TextView detail = new TextView(ctx);
            detail.setText(items[i][1]);
            detail.setTextSize(12.2f);
            detail.setLineSpacing(dp(ctx, 2), 1f);
            detail.setTextColor(textSecondary);
            detail.setPadding(dp(ctx, 64), 0, dp(ctx, 16), dp(ctx, 13));

            itemWrap.addView(header);
            itemWrap.addView(detail);

            orbFrames[i] = orb;
            orbIcons[i] = icon;
            detailViews[i] = detail;
            chevrons[i] = chevron;

            itemWrap.setOnClickListener(v -> {
                TransitionSet ts = new TransitionSet()
                        .addTransition(new ChangeBounds())
                        .addTransition(new Fade())
                        .setDuration(190);
                TransitionManager.beginDelayedTransition(container, ts);
                openIndex[0] = (openIndex[0] == idx) ? -1 : idx;
                applyState.run();
            });

            container.addView(itemWrap);
        }

        applyState.run();

        View gotIt = sheet.findViewById(R.id.btnQuickGuideGotIt);
        gotIt.setBackground(CloyTheme.makeAccentGradientButton(ctx, 14));
        gotIt.setOnClickListener(v -> dialog.dismiss());

        dialog.setContentView(sheet);
        View parent = (View) sheet.getParent();
        if (parent != null) parent.setBackgroundColor(Color.TRANSPARENT);
        dialog.show();
    }

    public static void confirmImportDecoded(Context ctx, ShareCodeUtil.DecodedShare decoded,
                                            int existingCount, String currentRole,
                                            OnImportConfirmed onConfirm) {
        if (decoded == null || decoded.entries == null) return;
        int newCount = decoded.entries.size();
        String normCurrent = ShareCodeUtil.normalizeRole(currentRole);
        String curLabel = ShareCodeUtil.ROLE_FACULTY.equals(normCurrent) ? "Faculty" : "Student";

        if (decoded.hasRole() && !decoded.role.equals(normCurrent)) {
            String qrLabel = decoded.getRoleLabel();
            String msg = existingCount > 0
                    ? "This QR contains a " + qrLabel + " timetable (" + newCount + " classes), while your profile is set to " + curLabel + ".\n\nSwitch your profile to " + qrLabel + " and replace your " + existingCount + " saved classes?"
                    : "This QR contains a " + qrLabel + " timetable (" + newCount + " classes), while your profile is set to " + curLabel + ".\n\nSwitch your profile to " + qrLabel + " and import it?";
            new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                    .setTitle(qrLabel + " QR detected")
                    .setMessage(msg)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Switch & Import", (d, w) -> onConfirm.onConfirm(true))
                    .show();
            return;
        }

        if (existingCount <= 0) {
            onConfirm.onConfirm(false);
            return;
        }

        String msg = decoded.hasRole()
                ? "This " + decoded.getRoleLabel() + " QR will replace your " + existingCount + " saved classes with " + newCount + " new classes."
                : "This will replace your " + existingCount + " saved classes with " + newCount + " new classes.";
        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Replace current timetable?")
                .setMessage(msg)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Replace", (d, w) -> onConfirm.onConfirm(false))
                .show();
    }

    public static String formatImportToast(ShareCodeUtil.DecodedShare decoded, boolean switchedRole) {
        int count = (decoded == null || decoded.entries == null) ? 0 : decoded.entries.size();
        String base = "Imported " + count + (count == 1 ? " class" : " classes");
        if (decoded != null && decoded.hasRole()) {
            if (switchedRole) {
                return base + " · Switched to " + decoded.getRoleLabel();
            }
            return base + " · " + decoded.getRoleLabel() + " QR";
        }
        return base + " offline";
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
