package app.cloy.attendance.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.cloy.R;
import app.cloy.attendance.data.AttendanceDbHelper;
import app.cloy.attendance.data.AttendanceModels;
import app.cloy.attendance.pdf.PdfRosterParser;
import app.cloy.ui.CloyTheme;

/**
 * One-time semester PDF upload + "Check Student List" screen.
 * - Reads PDF strictly on-device (embedded text + X/Y bounds first, scan fallback second).
 * - Lets faculty edit ANY student's Name or Register Number before saving.
 * - Shows expandable "View all students" so every single row can be verified.
 * - Reassures faculty on Replace PDF: "Your past saved attendance will not change."
 */
public class AttendanceImportActivity extends AppCompatActivity {
    public static final String EXTRA_COURSE_CODE = "course_code";
    public static final String EXTRA_BATCH = "batch";
    public static final String EXTRA_IS_REPLACE = "is_replace";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String presetCourse = "";
    private String presetBatch = "All batches";
    private boolean isReplace = false;

    private AttendanceModels.ParsedRoster parsed;
    private boolean showAllRows = false;
    private boolean confirmedCheck = false;

    private LinearLayout bodyHost;
    private LinearLayout footerHost;
    private EditText etCourseCode, etBatch;

    private final ActivityResultLauncher<String[]> pdfPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) parsePdf(uri);
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        presetCourse = safe(getIntent().getStringExtra(EXTRA_COURSE_CODE));
        String b = safe(getIntent().getStringExtra(EXTRA_BATCH));
        if (!b.isEmpty()) presetBatch = b;
        isReplace = getIntent().getBooleanExtra(EXTRA_IS_REPLACE, false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        CloyTheme.applyWindowBackground(this, root);

        root.addView(AttendanceViews.makeTopBar(this, "← Back", "Check Student List", null, this::finish));
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        bodyHost = new LinearLayout(this);
        bodyHost.setOrientation(LinearLayout.VERTICAL);
        bodyHost.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(bodyHost);
        root.addView(scroll);

        root.addView(AttendanceViews.makeHairline(this));
        footerHost = new LinearLayout(this);
        footerHost.setOrientation(LinearLayout.VERTICAL);
        footerHost.setPadding(dp(16), dp(12), dp(16), dp(14));
        footerHost.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        root.addView(footerHost);

        setContentView(root);
        renderPickerState();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void renderPickerState() {
        bodyHost.removeAllViews();
        footerHost.removeAllViews();

        if (isReplace) {
            LinearLayout banner = new LinearLayout(this);
            banner.setBackground(AttendanceViews.roundedBox(
                    CloyTheme.accentSoftColor(this), 0, 0, dp(12)));
            banner.setPadding(dp(14), dp(11), dp(14), dp(11));
            TextView tv = new TextView(this);
            tv.setText("Your past saved attendance will not change.");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setTextColor(CloyTheme.accentColor(this));
            banner.addView(tv);
            addWithBottom(banner, 14);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                CloyTheme.accentColor(this), dp(1), dp(16)));
        card.setPadding(dp(20), dp(30), dp(20), dp(30));
        card.setOnClickListener(v -> pdfPicker.launch(new String[]{"application/pdf"}));

        TextView t1 = new TextView(this);
        t1.setText(presetCourse.isEmpty() ? "Choose Class List PDF" : "Choose " + presetCourse + " PDF");
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t1.setTypeface(null, android.graphics.Typeface.BOLD);
        t1.setTextColor(CloyTheme.accentColor(this));
        card.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText("Upload once for this semester.\nOnly roll number, register number & name are saved.");
        t2.setGravity(Gravity.CENTER);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t2.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        t2.setLayoutParams(lp);
        card.addView(t2);
        addWithBottom(card, 14);

        TextView btnPick = new TextView(this);
        btnPick.setText("Pick PDF File");
        btnPick.setGravity(Gravity.CENTER);
        btnPick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnPick.setTypeface(null, android.graphics.Typeface.BOLD);
        btnPick.setTextColor(0xFFFFFFFF);
        btnPick.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
        btnPick.setPadding(dp(14), dp(13), dp(14), dp(13));
        btnPick.setOnClickListener(v -> pdfPicker.launch(new String[]{"application/pdf"}));
        footerHost.addView(btnPick, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void renderLoadingState() {
        bodyHost.removeAllViews();
        footerHost.removeAllViews();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(20), dp(80), dp(20), dp(80));
        ProgressBar pb = new ProgressBar(this);
        wrap.addView(pb);
        TextView tv = new TextView(this);
        tv.setText("Reading register numbers & names…");
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        tv.setLayoutParams(lp);
        wrap.addView(tv);
        bodyHost.addView(wrap);
    }

    private void parsePdf(Uri uri) {
        renderLoadingState();
        executor.execute(() -> {
            try {
                AttendanceModels.ParsedRoster result = PdfRosterParser.parseFromUri(this, uri);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (result.students.isEmpty()) {
                        Toast.makeText(this, "Could not find students in this PDF. Please pick the class report PDF.", Toast.LENGTH_LONG).show();
                        renderPickerState();
                        return;
                    }
                    parsed = result;
                    if (!presetCourse.isEmpty()) parsed.courseCode = presetCourse;
                    if (parsed.batch.isEmpty()) parsed.batch = presetBatch;
                    showAllRows = result.students.size() <= 10 || !result.isClean();
                    confirmedCheck = false;
                    renderVerifyState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, "Could not open this PDF file. Please try another PDF.", Toast.LENGTH_LONG).show();
                    renderPickerState();
                });
            }
        });
    }

    private void renderVerifyState() {
        bodyHost.removeAllViews();
        footerHost.removeAllViews();
        if (parsed == null) return;

        if (isReplace) {
            LinearLayout banner = new LinearLayout(this);
            banner.setBackground(AttendanceViews.roundedBox(CloyTheme.accentSoftColor(this), 0, 0, dp(12)));
            banner.setPadding(dp(14), dp(10), dp(14), dp(10));
            TextView tv = new TextView(this);
            tv.setText("Your past saved attendance will not change.");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setTextColor(CloyTheme.accentColor(this));
            banner.addView(tv);
            addWithBottom(banner, 10);
        }

        // Editable Course Code + Batch / Section card
        LinearLayout metaCard = new LinearLayout(this);
        metaCard.setOrientation(LinearLayout.VERTICAL);
        metaCard.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(14)));
        metaCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView lblCode = new TextView(this);
        lblCode.setText("COURSE CODE");
        lblCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lblCode.setTypeface(null, android.graphics.Typeface.BOLD);
        lblCode.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        metaCard.addView(lblCode);

        etCourseCode = new EditText(this);
        etCourseCode.setSingleLine(true);
        etCourseCode.setHint("e.g. PHY100");
        etCourseCode.setText(parsed.courseCode);
        etCourseCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        etCourseCode.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        etCourseCode.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(10)));
        etCourseCode.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(4);
        clp.bottomMargin = dp(10);
        metaCard.addView(etCourseCode, clp);

        TextView lblBatch = new TextView(this);
        lblBatch.setText("BATCH / SECTION (OPTIONAL)");
        lblBatch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lblBatch.setTypeface(null, android.graphics.Typeface.BOLD);
        lblBatch.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        metaCard.addView(lblBatch);

        etBatch = new EditText(this);
        etBatch.setSingleLine(true);
        etBatch.setHint("All batches (or Grp A, Grp B)");
        etBatch.setText(parsed.batch.isEmpty() ? "All batches" : parsed.batch);
        etBatch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        etBatch.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        etBatch.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(10)));
        etBatch.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(4);
        metaCard.addView(etBatch, blp);
        addWithBottom(metaCard, 11);

        // Plain-English Status Summary Card
        boolean clean = parsed.isClean();
        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, clean ? R.color.cloy_ok_bg : R.color.cloy_warn_bg),
                AttendanceViews.color(this, clean ? R.color.cloy_ok_border : R.color.cloy_warn_border),
                dp(1), dp(14)));
        statusCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView tvHead = new TextView(this);
        tvHead.setText(clean ? "Everything looks good" : "Please review carefully");
        tvHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvHead.setTypeface(null, android.graphics.Typeface.BOLD);
        tvHead.setTextColor(AttendanceViews.color(this, clean ? R.color.cloy_ok_text : R.color.cloy_warn_text));
        statusCard.addView(tvHead);

        addCheckLine(statusCard, "Students found", parsed.students.size() + " students");
        addCheckLine(statusCard, "Repeated numbers", parsed.duplicateCount == 0 ? "None" : parsed.duplicateCount + " found");
        addCheckLine(statusCard, "Old attendance & %", "Not saved");
        for (String w : parsed.warnings) {
            TextView tw = new TextView(this);
            tw.setText("• " + w);
            tw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tw.setTextColor(AttendanceViews.color(this, R.color.cloy_warn_text));
            tw.setPadding(0, dp(3), 0, 0);
            statusCard.addView(tw);
        }
        addWithBottom(statusCard, 12);

        // Row header + expandable "View all students"
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(4), 0, dp(4), dp(6));

        TextView tvListTitle = new TextView(this);
        tvListTitle.setText(showAllRows
                ? "All " + parsed.students.size() + " students (tap any row to edit)"
                : "Quick check (tap any row to edit)");
        tvListTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvListTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvListTitle.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        tvListTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(tvListTitle);

        if (parsed.students.size() > 3) {
            TextView btnExpand = new TextView(this);
            btnExpand.setText(showAllRows ? "Show less" : "View all " + parsed.students.size());
            btnExpand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            btnExpand.setTypeface(null, android.graphics.Typeface.BOLD);
            btnExpand.setTextColor(CloyTheme.accentColor(this));
            btnExpand.setOnClickListener(v -> {
                parsed.courseCode = etCourseCode.getText().toString().trim();
                parsed.batch = etBatch.getText().toString().trim();
                showAllRows = !showAllRows;
                renderVerifyState();
            });
            hdr.addView(btnExpand);
        }
        bodyHost.addView(hdr);

        // Student Preview / Full Editable List
        LinearLayout listCard = new LinearLayout(this);
        listCard.setOrientation(LinearLayout.VERTICAL);
        listCard.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_solid),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(14)));

        int total = parsed.students.size();
        for (int i = 0; i < total; i++) {
            if (!showAllRows && i != 0 && i != total / 2 && i != total - 1) continue;
            final int idx = i;
            AttendanceModels.Student s = parsed.students.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> showEditStudentDialog(idx));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvReg = new TextView(this);
            tvReg.setText("#" + s.sNo + "  ·  " + s.regNo);
            tvReg.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tvReg.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            tvReg.setFontFeatureSettings("tnum");
            txt.addView(tvReg);

            TextView tvName = new TextView(this);
            tvName.setText(s.name.isEmpty() ? "(Tap to add name)" : s.name);
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvName.setTextColor(AttendanceViews.color(this,
                    s.name.isEmpty() ? R.color.cloy_err_text : R.color.cloy_text_secondary));
            txt.addView(tvName);
            row.addView(txt);

            TextView btnEdit = new TextView(this);
            btnEdit.setText("Edit");
            btnEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            btnEdit.setTypeface(null, android.graphics.Typeface.BOLD);
            btnEdit.setTextColor(CloyTheme.accentColor(this));
            btnEdit.setPadding(dp(8), dp(4), dp(2), dp(4));
            row.addView(btnEdit);

            listCard.addView(row);
            if (i < total - 1 && (showAllRows || i != total - 1)) {
                listCard.addView(AttendanceViews.makeHairline(this));
            }
        }
        addWithBottom(listCard, 12);

        // Mandatory CheckBox
        CheckBox cb = new CheckBox(this);
        cb.setText("Yes, these numbers match my PDF list.");
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        cb.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        cb.setChecked(confirmedCheck);
        cb.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(14)));
        cb.setPadding(dp(10), dp(10), dp(12), dp(10));
        cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
            confirmedCheck = isChecked;
            updateSaveButton();
        });
        bodyHost.addView(cb);

        updateSaveButton();
    }

    private void updateSaveButton() {
        footerHost.removeAllViews();
        TextView btnSave = new TextView(this);
        btnSave.setText("Save This Class List");
        btnSave.setGravity(Gravity.CENTER);
        btnSave.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnSave.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSave.setPadding(dp(14), dp(13), dp(14), dp(13));
        if (confirmedCheck) {
            btnSave.setTextColor(0xFFFFFFFF);
            btnSave.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
            btnSave.setOnClickListener(v -> saveRoster());
        } else {
            btnSave.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
            btnSave.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface_muted),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(13)));
        }
        footerHost.addView(btnSave, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showEditStudentDialog(int index) {
        AttendanceModels.Student s = parsed.students.get(index);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(6));

        TextView l1 = new TextView(this);
        l1.setText("Register Number");
        l1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        l1.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        form.addView(l1);

        EditText etReg = new EditText(this);
        etReg.setText(s.regNo);
        etReg.setSingleLine(true);
        etReg.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etReg.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        etReg.setBackgroundResource(R.drawable.bg_input);
        etReg.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        rlp.bottomMargin = dp(12);
        form.addView(etReg, rlp);

        TextView l2 = new TextView(this);
        l2.setText("Student Name");
        l2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        l2.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        form.addView(l2);

        EditText etName = new EditText(this);
        etName.setText(s.name);
        etName.setSingleLine(true);
        etName.setBackgroundResource(R.drawable.bg_input);
        etName.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(4);
        form.addView(etName, nlp);

        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Edit student #" + s.sNo)
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", (d, w) -> {
                    String newReg = etReg.getText().toString().trim();
                    String newName = etName.getText().toString().trim().replaceAll("\\s+", " ");
                    if (!newReg.matches("^\\d{6,14}$")) {
                        Toast.makeText(this, "Please enter digits only for register number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (newName.isEmpty()) {
                        Toast.makeText(this, "Please enter the student name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    for (int k = 0; k < parsed.students.size(); k++) {
                        if (k != index && parsed.students.get(k).regNo.equals(newReg)) {
                            Toast.makeText(this, "That register number is already in the list", Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }
                    s.regNo = newReg;
                    s.name = newName;
                    recomputeCounts();
                    parsed.courseCode = etCourseCode.getText().toString().trim();
                    parsed.batch = etBatch.getText().toString().trim();
                    renderVerifyState();
                })
                .show();
    }

    private void recomputeCounts() {
        Set<String> seen = new HashSet<>();
        int dup = 0, inv = 0;
        for (AttendanceModels.Student st : parsed.students) {
            if (!st.regNo.matches("^\\d{9,12}$")) inv++;
            if (!seen.add(st.regNo)) dup++;
        }
        parsed.duplicateCount = dup;
        parsed.invalidRegCount = inv;
    }

    private void saveRoster() {
        String code = etCourseCode.getText().toString().trim().toUpperCase();
        String batch = etBatch.getText().toString().trim();
        if (code.isEmpty()) {
            Toast.makeText(this, "Please enter a course code", Toast.LENGTH_SHORT).show();
            return;
        }
        if (batch.isEmpty()) batch = "All batches";

        // Prevent duplicate reg_no silently corrupting DB
        Set<String> seen = new HashSet<>();
        for (AttendanceModels.Student s : parsed.students) {
            if (!seen.add(s.regNo)) {
                Toast.makeText(this, "Please fix repeated register number: " + s.regNo, Toast.LENGTH_LONG).show();
                return;
            }
        }

        AttendanceModels.Roster r = new AttendanceModels.Roster();
        r.courseCode = code;
        r.courseName = parsed.courseName;
        r.staffName = parsed.staffName;
        r.batch = batch;
        r.sourceMode = parsed.sourceMode;

        AttendanceDbHelper.get(this).saveOrReplaceRoster(r, parsed.students);
        Toast.makeText(this, "Saved " + parsed.students.size() + " students for " + code, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void addCheckLine(LinearLayout parent, String label, String val) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        l.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = new TextView(this);
        v.setText(val);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        v.setFontFeatureSettings("tnum");
        row.addView(l);
        row.addView(v);
        parent.addView(row);
    }

    private void addWithBottom(View v, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        bodyHost.addView(v, lp);
    }

    private String safe(String v) {
        return v == null ? "" : v.trim();
    }

    private int dp(int v) {
        return AttendanceViews.dp(this, v);
    }
}
