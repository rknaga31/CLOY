package app.cloy.attendance.ui;

import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.cloy.R;
import app.cloy.attendance.data.AttendanceDbHelper;
import app.cloy.attendance.data.AttendanceModels;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.ui.CloyTheme;

/**
 * Main Faculty Attendance hub with two simple tabs:
 * - My Classes (1 PDF per course, once this semester — Take Attendance / Students / Replace PDF)
 * - Past Attendance (saved offline lists kept for 30 days)
 *
 * Reads CLOY's existing CloyDbHelper strictly READ-ONLY to list unique course codes.
 */
public class AttendanceHubActivity extends AppCompatActivity {
    public static final String EXTRA_TAB = "tab"; // "classes" or "past"

    private boolean showPast = false;
    private boolean pendingOnly = false;
    private TextView tabClasses, tabPast;
    private LinearLayout bodyHost;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showPast = "past".equals(getIntent().getStringExtra(EXTRA_TAB));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        CloyTheme.applyWindowBackground(this, root);

        root.addView(AttendanceViews.makeTopBar(this, "← Today", "Attendance", null, this::finish));

        // Tab switcher strip
        LinearLayout tabWrap = new LinearLayout(this);
        tabWrap.setPadding(dp(16), 0, dp(16), dp(12));
        tabWrap.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted), 0, 0, dp(12)));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));

        tabClasses = makeTab("My Classes");
        tabClasses.setOnClickListener(v -> { showPast = false; render(); });
        tabPast = makeTab("Past (0)");
        tabPast.setOnClickListener(v -> { showPast = true; render(); });
        tabs.addView(tabClasses, new LinearLayout.LayoutParams(0, dp(36), 1f));
        tabs.addView(tabPast, new LinearLayout.LayoutParams(0, dp(36), 1f));
        tabWrap.addView(tabs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(tabWrap);
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        bodyHost = new LinearLayout(this);
        bodyHost.setOrientation(LinearLayout.VERTICAL);
        bodyHost.setPadding(dp(16), dp(14), dp(16), dp(28));
        scroll.addView(bodyHost);
        root.addView(scroll);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private TextView makeTab(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private void render() {
        AttendanceDbHelper attDb = AttendanceDbHelper.get(this);
        List<AttendanceModels.Roster> rosters = attDb.getAllRosters();
        List<AttendanceModels.Session> sessions = attDb.getRecentSessions();

        int pendingCount = 0;
        for (AttendanceModels.Session s : sessions) {
            if (!s.portalEntered) pendingCount++;
        }
        tabPast.setText(pendingCount > 0
                ? "Past (" + sessions.size() + " · " + pendingCount + " left)"
                : "Past (" + sessions.size() + ")");
        int accent = CloyTheme.accentColor(this);
        tabClasses.setBackground(!showPast ? AttendanceViews.roundedBox(accent, 0, 0, dp(9)) : null);
        tabClasses.setTextColor(!showPast ? 0xFFFFFFFF : AttendanceViews.color(this, R.color.cloy_text_secondary));
        tabPast.setBackground(showPast ? AttendanceViews.roundedBox(accent, 0, 0, dp(9)) : null);
        tabPast.setTextColor(showPast ? 0xFFFFFFFF : AttendanceViews.color(this, R.color.cloy_text_secondary));

        bodyHost.removeAllViews();
        if (!showPast) {
            renderClasses(rosters);
        } else {
            renderPast(sessions);
        }
    }

    private void renderClasses(List<AttendanceModels.Roster> rosters) {
        // Gentle plain-English note
        LinearLayout note = new LinearLayout(this);
        note.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(14)));
        note.setPadding(dp(14), dp(11), dp(14), dp(11));
        TextView tvNote = new TextView(this);
        tvNote.setText("Optional & works without internet. Add each class PDF once this semester. Past attendance stays for 30 days.");
        tvNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvNote.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        note.addView(tvNote);
        addWithBottomMargin(note, 12);

        // Index uploaded rosters by normalized base course code (CSE204 & CSE204 - LAB share ONE PDF!)
        Map<String, Boolean> shownCode = new LinkedHashMap<>();

        // 1. Show all saved semester rosters first
        for (AttendanceModels.Roster r : rosters) {
            shownCode.put(AttendanceModels.normalizeBaseCourseCode(r.courseCode), true);
            addUploadedRosterCard(r);
        }

        // 2. Read unique base course codes from existing timetable (strictly read-only!)
        Map<String, ClassEntry> timetableCourses = new LinkedHashMap<>();
        for (ClassEntry e : CloyDbHelper.get(this).getAllClasses()) {
            String base = AttendanceModels.normalizeBaseCourseCode(e.courseCode);
            if (base.isEmpty()) continue;
            if (!timetableCourses.containsKey(base)) {
                timetableCourses.put(base, e);
            }
        }

        for (Map.Entry<String, ClassEntry> entry : timetableCourses.entrySet()) {
            if (shownCode.containsKey(entry.getKey())) continue;
            addMissingRosterCard(entry.getKey(), entry.getValue().title);
        }

        // 3. Always allow adding another class / batch PDF
        TextView btnAddOther = new TextView(this);
        btnAddOther.setText("+ Add Class PDF (or another batch)");
        btnAddOther.setGravity(Gravity.CENTER);
        btnAddOther.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnAddOther.setTypeface(null, android.graphics.Typeface.BOLD);
        btnAddOther.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        btnAddOther.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(14)));
        btnAddOther.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddOther.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceImportActivity.class);
            startActivity(i);
        });
        addWithBottomMargin(btnAddOther, 14);

        // Quiet links for How it works / Practice Class
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.setGravity(Gravity.CENTER);
        links.setPadding(0, dp(4), 0, dp(8));

        TextView tvGuide = new TextView(this);
        tvGuide.setText("How it works");
        tvGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvGuide.setTypeface(null, android.graphics.Typeface.BOLD);
        tvGuide.setTextColor(CloyTheme.accentColor(this));
        tvGuide.setPadding(dp(10), dp(6), dp(10), dp(6));
        tvGuide.setOnClickListener(v -> startActivity(new Intent(this, AttendanceGuideActivity.class)));

        TextView sep = new TextView(this);
        sep.setText("·");
        sep.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));

        TextView tvDemo = new TextView(this);
        tvDemo.setText("Try Practice Class");
        tvDemo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvDemo.setTypeface(null, android.graphics.Typeface.BOLD);
        tvDemo.setTextColor(CloyTheme.accentColor(this));
        tvDemo.setPadding(dp(10), dp(6), dp(10), dp(6));
        tvDemo.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceSessionActivity.class);
            i.putExtra(AttendanceSessionActivity.EXTRA_PRACTICE, true);
            startActivity(i);
        });

        links.addView(tvGuide);
        links.addView(sep);
        links.addView(tvDemo);
        bodyHost.addView(links);
    }

    private void addUploadedRosterCard(AttendanceModels.Roster r) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(16)));
        card.setPadding(dp(15), dp(14), dp(15), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvCode = new TextView(this);
        tvCode.setText(r.courseCode);
        tvCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvCode.setTypeface(null, android.graphics.Typeface.BOLD);
        tvCode.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        top.addView(tvCode);

        TextView pill = new TextView(this);
        pill.setText("Ready");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        pill.setTypeface(null, android.graphics.Typeface.BOLD);
        pill.setTextColor(AttendanceViews.color(this, R.color.cloy_ok_text));
        pill.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_ok_bg), 0, 0, dp(99)));
        pill.setPadding(dp(9), dp(3), dp(9), dp(3));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = dp(8);
        pill.setLayoutParams(plp);
        top.addView(pill);
        card.addView(top);

        String sub = (r.courseName == null || r.courseName.isEmpty() ? "Class list" : r.courseName);
        if (r.batch != null && !r.batch.isEmpty() && !"All batches".equalsIgnoreCase(r.batch)) {
            sub += " · " + r.batch;
        }
        sub += " · " + r.studentCount + " students";

        TextView tvSub = new TextView(this);
        tvSub.setText(sub);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvSub.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        slp.bottomMargin = dp(12);
        tvSub.setLayoutParams(slp);
        card.addView(tvSub);

        // Primary Take Attendance + Students anytime
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView btnTake = new TextView(this);
        btnTake.setText("Take Attendance →");
        btnTake.setGravity(Gravity.CENTER);
        btnTake.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnTake.setTypeface(null, android.graphics.Typeface.BOLD);
        btnTake.setTextColor(0xFFFFFFFF);
        btnTake.setBackground(CloyTheme.makeAccentGradientButton(this, 11));
        btnTake.setPadding(dp(12), dp(10), dp(12), dp(10));
        btnTake.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceSessionActivity.class);
            i.putExtra(AttendanceSessionActivity.EXTRA_ROSTER_ID, r.id);
            startActivity(i);
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = dp(8);
        btnRow.addView(btnTake, tlp);

        TextView btnStudents = new TextView(this);
        btnStudents.setText("Students");
        btnStudents.setGravity(Gravity.CENTER);
        btnStudents.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnStudents.setTypeface(null, android.graphics.Typeface.BOLD);
        btnStudents.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        btnStudents.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(11)));
        btnStudents.setPadding(dp(14), dp(10), dp(14), dp(10));
        btnStudents.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceStudentsActivity.class);
            i.putExtra(AttendanceStudentsActivity.EXTRA_ROSTER_ID, r.id);
            startActivity(i);
        });
        btnRow.addView(btnStudents);
        card.addView(btnRow);

        // Quiet Replace PDF + Delete row tucked underneath
        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        utilRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        utilRow.setPadding(0, dp(6), 0, 0);

        TextView tvDelete = new TextView(this);
        tvDelete.setText("Delete PDF");
        tvDelete.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvDelete.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
        tvDelete.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvDelete.setOnClickListener(v -> confirmDeleteRoster(r));

        TextView tvSep = new TextView(this);
        tvSep.setText("·");
        tvSep.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));

        TextView tvReplace = new TextView(this);
        tvReplace.setText("Replace PDF");
        tvReplace.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvReplace.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        tvReplace.setPadding(dp(10), dp(4), dp(2), dp(4));
        tvReplace.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceImportActivity.class);
            i.putExtra(AttendanceImportActivity.EXTRA_COURSE_CODE, r.courseCode);
            i.putExtra(AttendanceImportActivity.EXTRA_BATCH, r.batch);
            i.putExtra(AttendanceImportActivity.EXTRA_IS_REPLACE, true);
            startActivity(i);
        });

        utilRow.addView(tvDelete);
        utilRow.addView(tvSep);
        utilRow.addView(tvReplace);
        card.addView(utilRow);

        addWithBottomMargin(card, 11);
    }

    private void confirmDeleteRoster(AttendanceModels.Roster r) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Delete " + r.courseCode + " PDF?")
                .setMessage("Removes this saved student list from your phone. Past saved attendance stays safe for 30 days.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    AttendanceDbHelper.get(this).deleteRoster(r.id);
                    android.widget.Toast.makeText(this, r.courseCode + " list removed", android.widget.Toast.LENGTH_SHORT).show();
                    render();
                })
                .show();
    }

    private void addMissingRosterCard(String code, String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(16)));
        card.setPadding(dp(15), dp(14), dp(15), dp(14));

        TextView tvCode = new TextView(this);
        tvCode.setText(code);
        tvCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvCode.setTypeface(null, android.graphics.Typeface.BOLD);
        tvCode.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        card.addView(tvCode);

        String sub = (title == null || title.trim().isEmpty()) ? "No PDF added yet" : title.trim() + " · No PDF added yet";
        TextView tvSub = new TextView(this);
        tvSub.setText(sub);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvSub.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        slp.bottomMargin = dp(10);
        tvSub.setLayoutParams(slp);
        card.addView(tvSub);

        TextView btnAdd = new TextView(this);
        btnAdd.setText("+ Add " + code + " PDF (Once)");
        btnAdd.setGravity(Gravity.CENTER);
        btnAdd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnAdd.setTypeface(null, android.graphics.Typeface.BOLD);
        btnAdd.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        btnAdd.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(11)));
        btnAdd.setPadding(dp(12), dp(10), dp(12), dp(10));
        btnAdd.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceImportActivity.class);
            i.putExtra(AttendanceImportActivity.EXTRA_COURSE_CODE, code);
            startActivity(i);
        });
        card.addView(btnAdd);

        addWithBottomMargin(card, 11);
    }

    private void renderPast(List<AttendanceModels.Session> sessions) {
        if (sessions.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface),
                    AttendanceViews.color(this, R.color.cloy_border),
                    dp(1), dp(16)));
            empty.setPadding(dp(20), dp(34), dp(20), dp(34));

            TextView t1 = new TextView(this);
            t1.setText("Nothing saved yet");
            t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t1.setTypeface(null, android.graphics.Typeface.BOLD);
            t1.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            empty.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText("Saved attendance stays here offline for 30 days.");
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            t2.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
            t2.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(4);
            t2.setLayoutParams(lp);
            empty.addView(t2);
            bodyHost.addView(empty);
            return;
        }

        int pendingCount = 0;
        int expiringCount = 0;
        long nowMs = System.currentTimeMillis();
        for (AttendanceModels.Session s : sessions) {
            if (!s.portalEntered) {
                pendingCount++;
                int daysLeft = daysLeftUntilExpiry(s, nowMs);
                if (daysLeft <= 5) expiringCount++;
            }
        }

        if (expiringCount > 0) {
            LinearLayout warn = new LinearLayout(this);
            warn.setOrientation(LinearLayout.HORIZONTAL);
            warn.setGravity(Gravity.CENTER_VERTICAL);
            warn.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_warn_bg),
                    AttendanceViews.color(this, R.color.cloy_warn_border), dp(1), dp(12)));
            warn.setPadding(dp(12), dp(9), dp(12), dp(9));
            TextView wTv = new TextView(this);
            wTv.setText(expiringCount == 1
                    ? "1 un-entered list expires within 5 days"
                    : expiringCount + " un-entered lists expire within 5 days");
            wTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            wTv.setTypeface(null, android.graphics.Typeface.BOLD);
            wTv.setTextColor(AttendanceViews.color(this, R.color.cloy_warn_text));
            warn.addView(wTv);
            addWithBottomMargin(warn, 10);
        }

        // All / Pending filter pills
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pillAll = makeFilterPill("All (" + sessions.size() + ")", !pendingOnly);
        pillAll.setOnClickListener(v -> { pendingOnly = false; render(); });
        TextView pillPending = makeFilterPill("Pending (" + pendingCount + ")", pendingOnly);
        pillPending.setOnClickListener(v -> { pendingOnly = true; render(); });
        LinearLayout.LayoutParams flp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp1.rightMargin = dp(8);
        filterRow.addView(pillAll, flp1);
        filterRow.addView(pillPending);
        addWithBottomMargin(filterRow, 10);

        List<AttendanceModels.Session> shown = new java.util.ArrayList<>();
        for (AttendanceModels.Session s : sessions) {
            if (!pendingOnly || !s.portalEntered) shown.add(s);
        }
        if (shown.isEmpty()) {
            TextView done = new TextView(this);
            done.setText("All caught up! Nothing pending.");
            done.setGravity(Gravity.CENTER);
            done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            done.setTypeface(null, android.graphics.Typeface.BOLD);
            done.setTextColor(AttendanceViews.color(this, R.color.cloy_ok_text));
            done.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(16)));
            done.setPadding(dp(16), dp(26), dp(16), dp(26));
            bodyHost.addView(done);
            return;
        }

        for (AttendanceModels.Session s : shown) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface),
                    AttendanceViews.color(this, R.color.cloy_border),
                    dp(1), dp(16)));
            card.setPadding(dp(15), dp(13), dp(15), dp(11));
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                Intent i = new Intent(this, AttendanceSessionActivity.class);
                i.putExtra(AttendanceSessionActivity.EXTRA_SESSION_ID, s.id);
                startActivity(i);
            });

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tvCode = new TextView(this);
            tvCode.setText(s.courseCode);
            tvCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tvCode.setTypeface(null, android.graphics.Typeface.BOLD);
            tvCode.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            tvCode.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(tvCode);

            int daysLeft = daysLeftUntilExpiry(s, nowMs);
            boolean expiring = !s.portalEntered && daysLeft <= 5;
            TextView tvStatus = new TextView(this);
            tvStatus.setText(s.portalEntered ? "Entered ✓" : (expiring ? daysLeft + "d left" : "Pending"));
            tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tvStatus.setTypeface(null, android.graphics.Typeface.BOLD);
            int stBg = s.portalEntered ? R.color.cloy_ok_bg : (expiring ? R.color.cloy_warn_bg : R.color.cloy_accent_soft);
            int stFg = s.portalEntered ? R.color.cloy_ok_text : (expiring ? R.color.cloy_warn_text : R.color.cloy_accent);
            tvStatus.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, stBg), 0, 0, dp(99)));
            tvStatus.setTextColor(AttendanceViews.color(this, stFg));
            tvStatus.setPadding(dp(9), dp(3), dp(9), dp(3));
            tvStatus.setClickable(true);
            tvStatus.setOnClickListener(v -> {
                s.portalEntered = !s.portalEntered;
                AttendanceDbHelper.get(this).setPortalEntered(s.id, s.portalEntered);
                render();
            });
            top.addView(tvStatus);
            card.addView(top);

            String mid = (s.topic == null || s.topic.trim().isEmpty())
                    ? s.dateLabel + " · " + s.periodLabel
                    : s.topic.trim() + " · " + s.dateLabel;
            TextView tvMid = new TextView(this);
            tvMid.setText(mid);
            tvMid.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvMid.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
            tvMid.setSingleLine(true);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = dp(3);
            mlp.bottomMargin = dp(8);
            tvMid.setLayoutParams(mlp);
            card.addView(tvMid);

            card.addView(AttendanceViews.makeHairline(this));

            LinearLayout bottomRow = new LinearLayout(this);
            bottomRow.setOrientation(LinearLayout.HORIZONTAL);
            bottomRow.setGravity(Gravity.CENTER_VERTICAL);
            bottomRow.setPadding(0, dp(8), 0, 0);

            TextView tvAbs = new TextView(this);
            tvAbs.setText(s.absentCount == 0 ? "All present" : s.absentCount + " Absent");
            tvAbs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvAbs.setTypeface(null, android.graphics.Typeface.BOLD);
            tvAbs.setTextColor(AttendanceViews.color(this,
                    s.absentCount == 0 ? R.color.cloy_ok_text : R.color.cloy_err_text));
            tvAbs.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bottomRow.addView(tvAbs);

            TextView btnDel = new TextView(this);
            btnDel.setText("Delete");
            btnDel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            btnDel.setTypeface(null, android.graphics.Typeface.BOLD);
            btnDel.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
            btnDel.setPadding(dp(10), dp(3), dp(2), dp(3));
            btnDel.setClickable(true);
            btnDel.setOnClickListener(v -> confirmDeleteSession(s));
            bottomRow.addView(btnDel);

            card.addView(bottomRow);
            addWithBottomMargin(card, 10);
        }

        TextView foot = new TextView(this);
        foot.setText("Old saved lists are removed automatically after 30 days.\nYour semester class lists stay safe until you replace them.");
        foot.setGravity(Gravity.CENTER);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        foot.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        foot.setPadding(dp(8), dp(10), dp(8), dp(6));
        bodyHost.addView(foot);
    }

    private TextView makeFilterPill(String label, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        tv.setClickable(true);
        tv.setFocusable(true);
        if (active) {
            tv.setBackground(CloyTheme.makeAccentGradientButton(this, 99f));
            tv.setTextColor(0xFFFFFFFF);
        } else {
            tv.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface_solid),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(99)));
            tv.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        }
        return tv;
    }

    private int daysLeftUntilExpiry(AttendanceModels.Session s, long nowMs) {
        long expireAt = s.createdAtMs + AttendanceDbHelper.RETENTION_MS;
        long remMs = Math.max(0L, expireAt - nowMs);
        return (int) Math.ceil(remMs / (24.0 * 60.0 * 60.0 * 1000.0));
    }

    private void confirmDeleteSession(AttendanceModels.Session s) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Delete " + s.courseCode + " (" + s.dateLabel + ")?")
                .setMessage("Removes this saved attendance list from your phone. Your semester class PDF stays safe.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    AttendanceDbHelper.get(this).deleteSession(s.id);
                    android.widget.Toast.makeText(this, "Attendance list deleted", android.widget.Toast.LENGTH_SHORT).show();
                    render();
                })
                .show();
    }

    private void addWithBottomMargin(View child, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        bodyHost.addView(child, lp);
    }

    private int dp(int v) {
        return AttendanceViews.dp(this, v);
    }
}
