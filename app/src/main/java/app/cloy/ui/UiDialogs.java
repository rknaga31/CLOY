package app.cloy.ui;

import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.cloy.R;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.data.VenueRegistry;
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
        View btnPickRoom = view.findViewById(R.id.btnPickRoom);
        TextView tvRoomPick = view.findViewById(R.id.tvRoomPick);
        boolean isFaculty = new Prefs(ctx).isFaculty();
        etSection.setVisibility(isFaculty ? View.VISIBLE : View.GONE);

        String[] dayLabels = new String[]{"Day Order 1", "Day Order 2", "Day Order 3", "Day Order 4", "Day Order 5"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, dayLabels);
        spDay.setAdapter(adapter);

        boolean isEdit = existing != null;
        final int[] chosenStart = new int[]{isEdit ? existing.startMin : 540};
        final int[] chosenEnd = new int[]{isEdit ? existing.endMin : 590};
        final String[] chosenRoom = new String[]{isEdit ? ClassEntry.normalizeRoom(existing.room) : ""};

        if (isEdit) {
            spDay.setSelection(Math.max(0, Math.min(4, existing.dayOrder - 1)));
            etCode.setText(existing.courseCode.isEmpty() ? existing.title : existing.courseCode);
            etSection.setText(existing.faculty);
        } else {
            spDay.setSelection(Math.max(0, Math.min(4, defaultDayOrder - 1)));
        }

        Runnable renderRoomLabel = () -> {
            if (chosenRoom[0].isEmpty()) {
                tvRoomPick.setText("Select venue");
                tvRoomPick.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
            } else {
                tvRoomPick.setText(chosenRoom[0]);
                tvRoomPick.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
            }
        };
        renderRoomLabel.run();

        btnPickRoom.setOnClickListener(v -> {
            int dayOrder = spDay.getSelectedItemPosition() + 1;
            long excludeId = isEdit ? existing.id : -1;
            showVenuePickerDialog(ctx, "Select Venue", dayOrder, chosenStart[0], chosenEnd[0], excludeId,
                    CloyDbHelper.get(ctx).getAllClasses(),
                    picked -> {
                        chosenRoom[0] = picked;
                        renderRoomLabel.run();
                    });
        });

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
                    target.room = chosenRoom[0];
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

    /** Closed-set searchable venue picker (with optional time-slot clash warning + explicit override). */
    public static void showVenuePickerDialog(Context ctx, String title,
                                             int dayOrder, int startMin, int endMin, long excludeId,
                                             List<ClassEntry> existingSlots,
                                             OnTextSaved onPick) {
        VenueRegistry registry = VenueRegistry.get(ctx);
        List<String> allVenues = registry.getActiveVenues();
        List<String> filtered = new ArrayList<>(allVenues);

        View view = LayoutInflater.from(ctx).inflate(R.layout.dialog_venue_picker, null);
        EditText etSearch = view.findViewById(R.id.etSearchVenue);
        TextView tvEmpty = view.findViewById(R.id.tvVenueEmpty);
        ListView lv = view.findViewById(R.id.lvVenues);
        tvEmpty.setText(registry.getFallbackMessage());

        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_list_item_1, filtered);
        lv.setAdapter(adapter);

        Runnable applyFilter = () -> {
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.US);
            filtered.clear();
            for (String v : allVenues) {
                if (q.isEmpty() || v.toLowerCase(Locale.US).contains(q)) {
                    filtered.add(v);
                }
            }
            adapter.notifyDataSetChanged();
            tvEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
            lv.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
        };

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                .setTitle(title)
                .setView(view)
                .setNeutralButton("Clear", (d, w) -> onPick.onSave(""))
                .setNegativeButton("Cancel", null)
                .create();

        lv.setOnItemClickListener((parent, itemView, pos, id) -> {
            if (pos < 0 || pos >= filtered.size()) return;
            String selected = filtered.get(pos);

            // Check time-slot clash if timing context is supplied
            if (dayOrder >= 1 && dayOrder <= 5 && existingSlots != null && endMin > startMin) {
                List<ClassEntry> clashes = registry.findClashes(existingSlots, dayOrder, startMin, endMin, selected, excludeId);
                if (!clashes.isEmpty()) {
                    ClassEntry c = clashes.get(0);
                    String msg = selected + " is already assigned to " + c.getDisplayTitle()
                            + " (" + TimeUtil.format12(c.startMin) + " – " + TimeUtil.format12(c.endMin)
                            + ", DO " + c.dayOrder + ").\n\nAssign it here anyway?";
                    new MaterialAlertDialogBuilder(ctx, R.style.Theme_CLOY_Dialog)
                            .setTitle("Venue Clash Warning")
                            .setMessage(msg)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Assign Anyway", (cd, cw) -> {
                                onPick.onSave(selected);
                                dialog.dismiss();
                            })
                            .show();
                    return;
                }
            }
            onPick.onSave(selected);
            dialog.dismiss();
        });

        dialog.show();
    }

    public static void showSetRoomDialog(Context ctx, String courseLabel, OnTextSaved onSave) {
        showVenuePickerDialog(ctx, "Set venue for " + courseLabel,
                0, 0, 0, -1, null, picked -> {
                    if (picked.isEmpty()) {
                        Toast.makeText(ctx, "Venue cleared", Toast.LENGTH_SHORT).show();
                    }
                    onSave.onSave(picked);
                });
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
