package app.cloy.ui;

import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import app.cloy.R;
import app.cloy.data.ClassEntry;
import app.cloy.data.Prefs;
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
                .setMessage("Updates every weekly session of this course at once.")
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

    public static void showShareExportDialog(Context ctx, List<ClassEntry> entries) {
        if (entries.isEmpty()) {
            Toast.makeText(ctx, "Add or import classes first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String code = ShareCodeUtil.encode(entries);
            new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                    .setTitle("Share Timetable Offline")
                    .setMessage("Copy this compact code and send it in your class group. Friends paste it into CLOY — zero server needed.\n\n" +
                            (code.length() > 120 ? code.substring(0, 120) + "..." : code))
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Copy Code", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("CLOY Timetable", code));
                            Toast.makeText(ctx, "Share code copied", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .show();
        } catch (Exception e) {
            Toast.makeText(ctx, "Could not generate share code", Toast.LENGTH_SHORT).show();
        }
    }

    public static void shareApp(Context ctx) {
        android.content.Intent share = new android.content.Intent(android.content.Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(android.content.Intent.EXTRA_SUBJECT, "CLOY");
        share.putExtra(android.content.Intent.EXTRA_TEXT,
                "Try CLOY — 100% offline timetable reminder app for students & faculty.\n" +
                "Download: https://github.com/rknaga31/CLOY/releases/latest");
        ctx.startActivity(android.content.Intent.createChooser(share, "Share CLOY"));
    }

    public static void openFeedbackEmail(Context ctx) {
        try {
            android.content.Intent mail = new android.content.Intent(android.content.Intent.ACTION_SENDTO);
            mail.setData(android.net.Uri.parse("mailto:" + IntroActivity.FEEDBACK_EMAIL));
            mail.putExtra(android.content.Intent.EXTRA_SUBJECT, "CLOY Feedback");
            ctx.startActivity(android.content.Intent.createChooser(mail, "Send feedback"));
        } catch (Exception e) {
            Toast.makeText(ctx, "Mail: " + IntroActivity.FEEDBACK_EMAIL, Toast.LENGTH_LONG).show();
        }
    }

    public static void showQuickGuideSheet(Context ctx) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_quick_guide, null);
        sheet.findViewById(R.id.btnQuickGuideGotIt).setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(sheet);
        dialog.show();
    }

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
