package app.cloy.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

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
        EditText etStart = view.findViewById(R.id.etStart);
        EditText etEnd = view.findViewById(R.id.etEnd);
        EditText etTitle = view.findViewById(R.id.etTitle);
        EditText etCode = view.findViewById(R.id.etCourseCode);
        EditText etFaculty = view.findViewById(R.id.etFaculty);
        EditText etRoom = view.findViewById(R.id.etRoom);
        CheckBox cbLab = view.findViewById(R.id.cbIsLab);

        String[] dayLabels = new String[]{"Day Order 1", "Day Order 2", "Day Order 3", "Day Order 4", "Day Order 5"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, dayLabels);
        spDay.setAdapter(adapter);

        boolean isEdit = existing != null;
        if (isEdit) {
            spDay.setSelection(Math.max(0, Math.min(4, existing.dayOrder - 1)));
            etStart.setText(TimeUtil.format24(existing.startMin));
            etEnd.setText(TimeUtil.format24(existing.endMin));
            etTitle.setText(existing.title);
            etCode.setText(existing.courseCode);
            etFaculty.setText(existing.faculty);
            etRoom.setText(existing.room);
            cbLab.setChecked(existing.isLab);
        } else {
            spDay.setSelection(Math.max(0, Math.min(4, defaultDayOrder - 1)));
            etStart.setText("09:00");
            etEnd.setText("09:50");
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle(isEdit ? "Edit class" : "Add class")
                .setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(isEdit ? "Save" : "Add", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    String code = etCode.getText().toString().trim();
                    if (title.isEmpty() && code.isEmpty()) {
                        Toast.makeText(ctx, "Enter a course name or code", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int startMin = TimeUtil.parseTimeToMinutes(etStart.getText().toString());
                    int endMin = TimeUtil.parseTimeToMinutes(etEnd.getText().toString());
                    if (endMin <= startMin) endMin = startMin + 50;

                    ClassEntry target = isEdit ? existing : new ClassEntry();
                    target.dayOrder = spDay.getSelectedItemPosition() + 1;
                    target.startMin = startMin;
                    target.endMin = endMin;
                    target.courseCode = code;
                    target.title = title.isEmpty() ? code : title;
                    target.faculty = etFaculty.getText().toString().trim();
                    target.room = ClassEntry.normalizeRoom(etRoom.getText().toString());
                    target.isLab = cbLab.isChecked();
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

    public static void showApiKeyDialog(Context ctx, Prefs prefs, Runnable onUpdated) {
        EditText input = new EditText(ctx);
        input.setHint("AIza...");
        input.setText(prefs.getGeminiApiKey());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setBackgroundResource(R.drawable.bg_input);
        int pad = dp(ctx, 12);
        input.setPadding(pad, pad, pad, pad);

        android.widget.FrameLayout container = new android.widget.FrameLayout(ctx);
        container.setPadding(dp(ctx, 20), dp(ctx, 10), dp(ctx, 20), dp(ctx, 4));
        container.addView(input);

        new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle("Image Reader Key (Gemini)")
                .setMessage("Used only when scanning uploaded timetable images. Saved locally on this phone.")
                .setView(container)
                .setNeutralButton("Clear", (d, w) -> {
                    prefs.setGeminiApiKey("");
                    if (onUpdated != null) onUpdated.run();
                })
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.setGeminiApiKey(input.getText().toString().trim());
                    Toast.makeText(ctx, "Key saved locally", Toast.LENGTH_SHORT).show();
                    if (onUpdated != null) onUpdated.run();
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

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
