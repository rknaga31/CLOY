package app.cloy.attendance.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import app.cloy.R;
import app.cloy.attendance.data.AttendanceDbHelper;
import app.cloy.attendance.data.AttendanceIntegrity;
import app.cloy.attendance.data.AttendanceModels;
import app.cloy.attendance.data.AttendancePrefs;
import app.cloy.attendance.pdf.AttendancePdfExporter;
import app.cloy.data.CalendarDay;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.ui.CloyTheme;
import app.cloy.util.TimeUtil;

/**
 * Cohesive 4-step offline attendance experience:
 * 1. Today's Topic (auto-filled from CLOY's 76-day synced calendar & timetable, optional, Skip + quick chips)
 * 2. Take Attendance (R1 Classic Ledger synced to CLOY Aurora/Sunset Light & Dark, ← Back, single search, Undo)
 * 3. Check Absentees (quiet continuous readout sheet, still ring -> drawn crimson X + struck name, quiet Edit toggle)
 * 4. Attendance Summary (D1 Boarding Ticket with notches, ruled columns, untouched cursive Cloy stub, Save PDF / Copy List)
 *
 * Also runs Practice Class (Indian legends) and views/edits Past Attendance (30-day offline lists).
 */
public class AttendanceSessionActivity extends AppCompatActivity {
    public static final String EXTRA_ROSTER_ID = "roster_id";
    public static final String EXTRA_SESSION_ID = "session_id";
    public static final String EXTRA_PRACTICE = "practice";

    private enum Stage { TOPIC, ROLL, CONFIRM, SUMMARY }

    private Stage stage = Stage.TOPIC;
    private boolean isPractice = false;
    private boolean viewingSaved = false;
    private boolean summarySaved = false;
    private boolean editAbsentsMode = false;

    private AttendanceModels.Roster roster;
    private AttendanceModels.Session editingSession;
    private List<AttendanceModels.Student> students = new ArrayList<>();
    private final Set<Long> struckIds = new HashSet<>();

    private String courseCode = "";
    private String courseName = "";
    private String batch = "All batches";
    private String facultyName = "";
    private String dateIso = "";
    private String dateLabel = "";
    private int dayOrder = 0;
    private String periodLabel = "";
    private String room = "";
    private String topic = "";
    private String searchQuery = "";

    private AttendanceModels.Student undoStudent;
    private boolean undoPrevAbsent;

    private LinearLayout root;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        CloyTheme.applyWindowBackground(this, root);
        setContentView(root);

        isPractice = getIntent().getBooleanExtra(EXTRA_PRACTICE, false);
        long sessionId = getIntent().getLongExtra(EXTRA_SESSION_ID, -1L);
        long rosterId = getIntent().getLongExtra(EXTRA_ROSTER_ID, -1L);

        AttendancePrefs attPrefs = new AttendancePrefs(this);
        Prefs mainPrefs = new Prefs(this);
        String defaultFaculty = mainPrefs.getUserName().isEmpty() ? "Faculty" : mainPrefs.getUserName();

        if (isPractice) {
            courseCode = "PRACTICE";
            courseName = "Practice Class";
            facultyName = defaultFaculty;
            dateIso = TimeUtil.todayIso();
            dateLabel = TimeUtil.formatFriendlyDate(dateIso);
            periodLabel = "Period 1 · 09:00–09:50";
            room = "Demo";
            topic = "Wave Optics";
            students = AttendanceModels.buildPracticeStudents();
            stage = Stage.TOPIC;
        } else if (sessionId > 0) {
            editingSession = AttendanceDbHelper.get(this).getSessionById(sessionId);
            if (editingSession == null) {
                finish();
                return;
            }
            // Silent integrity verification behind the scenes — zero hash text shown in UI!
            if (!AttendanceIntegrity.isIntact(editingSession)) {
                Toast.makeText(this, "Could not verify this saved list safely. Please double-check numbers.", Toast.LENGTH_LONG).show();
            }
            hydrateFromSession(editingSession);
            viewingSaved = true;
            summarySaved = true;
            stage = Stage.SUMMARY;
        } else {
            roster = AttendanceDbHelper.get(this).getRosterById(rosterId);
            if (roster == null) {
                finish();
                return;
            }
            courseCode = roster.courseCode;
            courseName = roster.courseName.isEmpty() ? roster.courseCode : roster.courseName;
            batch = roster.batch;
            facultyName = roster.staffName.isEmpty() ? defaultFaculty : roster.staffName;
            topic = attPrefs.getLastTopic(courseCode);
            students = AttendanceDbHelper.get(this).getActiveStudents(roster.id);

            // Auto-fill date, Day Order, timing & room from CLOY's existing 76-day synced database (READ-ONLY)
            autoFillFromTimetable();

            // Restore draft if a phone call interrupted an earlier roll call
            Set<String> draftRegs = AttendanceDbHelper.get(this).loadDraftAbsentRegs(roster.id);
            for (AttendanceModels.Student s : students) {
                s.absent = draftRegs.contains(s.regNo);
            }
            stage = Stage.TOPIC;
        }

        render();
    }

    private void hydrateFromSession(AttendanceModels.Session s) {
        courseCode = s.courseCode;
        courseName = s.courseName;
        batch = s.batch;
        facultyName = s.facultyName;
        dateIso = s.dateIso;
        dateLabel = s.dateLabel;
        dayOrder = s.dayOrder;
        periodLabel = s.periodLabel;
        room = s.room;
        topic = s.topic;
        roster = AttendanceDbHelper.get(this).getRosterById(s.rosterId);
    }

    private final List<ClassEntry> matchingSlots = new ArrayList<>();

    private void autoFillFromTimetable() {
        CloyDbHelper db = CloyDbHelper.get(this);
        dateIso = TimeUtil.todayIso();
        dateLabel = TimeUtil.formatFriendlyDate(dateIso);
        CalendarDay cal = db.getCalendarDay(dateIso);
        dayOrder = cal != null ? cal.dayOrder : 0;

        String targetBase = AttendanceModels.normalizeBaseCourseCode(courseCode);
        matchingSlots.clear();
        List<ClassEntry> candidates = dayOrder > 0
                ? CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(dayOrder))
                : new ArrayList<>();
        int nowMin = TimeUtil.nowMinutes();
        ClassEntry best = null;
        for (ClassEntry c : candidates) {
            if (!AttendanceModels.normalizeBaseCourseCode(c.courseCode).equalsIgnoreCase(targetBase)) continue;
            matchingSlots.add(c);
            if (best == null) best = c;
            if (nowMin >= c.startMin && nowMin < c.endMin) {
                best = c;
            }
        }
        if (best != null) {
            periodLabel = formatSlotLabel(best);
            room = best.isMissingRoom() ? "" : best.room;
            if (courseName.equalsIgnoreCase(courseCode) && !best.title.isEmpty()) {
                courseName = best.title;
            }
        } else {
            periodLabel = "9:00 AM – 9:50 AM (1 hr)";
            room = "";
        }
    }

    private String formatSlotLabel(ClassEntry c) {
        String base = TimeUtil.format12(c.startMin) + " – " + TimeUtil.format12(c.endMin);
        int mins = Math.max(0, c.endMin - c.startMin);
        int hrs = Math.max(1, Math.round(mins / 60f));
        boolean isLab = c.isLab || (c.courseCode != null && c.courseCode.toUpperCase(Locale.US).contains("LAB"));
        return base + " (" + hrs + (hrs == 1 ? " hr" : " hrs") + (isLab ? " · Lab" : "") + ")";
    }

    private void persistDraft() {
        if (isPractice || roster == null || viewingSaved) return;
        Set<String> regs = new HashSet<>();
        for (AttendanceModels.Student s : students) {
            if (s.absent) regs.add(s.regNo);
        }
        AttendanceDbHelper.get(this).saveDraft(roster.id, topic, regs);
    }

    private void render() {
        root.removeAllViews();
        if (isPractice) {
            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            banner.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_muted));
            banner.setPadding(dp(16), dp(7), dp(16), dp(7));
            TextView tv = new TextView(this);
            tv.setText("Practice Class (not saved)");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ex = new TextView(this);
            ex.setText("Exit");
            ex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            ex.setTypeface(null, Typeface.BOLD);
            ex.setTextColor(CloyTheme.accentColor(this));
            ex.setOnClickListener(v -> finish());
            banner.addView(tv);
            banner.addView(ex);
            root.addView(banner);
            root.addView(AttendanceViews.makeHairline(this));
        }

        switch (stage) {
            case TOPIC:   renderTopicStage(); break;
            case ROLL:    renderRollStage(); break;
            case CONFIRM: renderConfirmStage(); break;
            case SUMMARY: renderSummaryStage(); break;
        }
    }

    // ---- STAGE 1: Today's Topic (optional, pre-filled, quick chips, Skip) ----
    private void renderTopicStage() {
        TextView btnSkip = new TextView(this);
        btnSkip.setText("Skip");
        btnSkip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnSkip.setTypeface(null, Typeface.BOLD);
        btnSkip.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        btnSkip.setPadding(dp(8), dp(6), dp(2), dp(6));
        btnSkip.setOnClickListener(v -> {
            topic = "";
            stage = Stage.ROLL;
            render();
        });

        root.addView(AttendanceViews.makeTopBar(this, "← Back", courseCode, btnSkip, this::finish));
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(18), dp(16), dp(24));

        // Auto-filled details card (zero time picker!)
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(16)));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        TextView lbl = new TextView(this);
        lbl.setText("FILLED AUTOMATICALLY");
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setLetterSpacing(0.06f);
        lbl.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView doTv = new TextView(this);
        doTv.setText(isPractice ? "Practice" : (dayOrder > 0 ? "Day Order " + dayOrder : "Offline"));
        doTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        doTv.setTypeface(null, Typeface.BOLD);
        doTv.setTextColor(CloyTheme.accentColor(this));
        hdr.addView(lbl);
        hdr.addView(doTv);
        card.addView(hdr);

        TextView cn = new TextView(this);
        cn.setText(courseName);
        cn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        cn.setTypeface(null, Typeface.BOLD);
        cn.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        LinearLayout.LayoutParams cnlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cnlp.topMargin = dp(6);
        cnlp.bottomMargin = dp(10);
        cn.setLayoutParams(cnlp);
        card.addView(cn);
        card.addView(AttendanceViews.makeHairline(this));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setPadding(0, dp(10), 0, 0);
        meta.addView(metaCol("Date", dateLabel), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String right = room.isEmpty() ? periodLabel : periodLabel + " · " + room;
        meta.addView(metaCol("Period & Room", right), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        card.addView(meta);
        body.addView(card);

        // Class period / duration picker (handles Theory 1 hr vs Lab 2 hrs / 3 hrs from ONE course PDF!)
        if (!isPractice) {
            TextView pLbl = new TextView(this);
            pLbl.setText("Class timing / duration");
            pLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            pLbl.setTypeface(null, Typeface.BOLD);
            pLbl.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            pLbl.setPadding(dp(2), dp(16), dp(2), dp(8));
            body.addView(pLbl);

            android.widget.HorizontalScrollView pScroll = new android.widget.HorizontalScrollView(this);
            pScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pRow = new LinearLayout(this);
            pRow.setOrientation(LinearLayout.HORIZONTAL);

            List<String[]> periodChoices = new ArrayList<>();
            for (ClassEntry mc : matchingSlots) {
                periodChoices.add(new String[]{formatSlotLabel(mc), mc.isMissingRoom() ? "" : mc.room});
            }
            String[] defaults = {
                    "9:00 AM – 9:50 AM (1 hr)",
                    "9:00 AM – 10:50 AM (2 hrs)",
                    "9:00 AM – 11:50 AM (3 hrs)"
            };
            for (String def : defaults) {
                boolean dup = false;
                for (String[] pc : periodChoices) {
                    if (pc[0].equals(def)) { dup = true; break; }
                }
                if (!dup) periodChoices.add(new String[]{def, room});
            }

            for (String[] pc : periodChoices) {
                final String lblChoice = pc[0];
                final String roomChoice = pc[1];
                boolean selected = lblChoice.equals(periodLabel);
                TextView pChip = new TextView(this);
                pChip.setText(lblChoice);
                pChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                pChip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
                pChip.setTextColor(selected ? 0xFFFFFFFF : AttendanceViews.color(this, R.color.cloy_text));
                pChip.setBackground(selected
                        ? AttendanceViews.roundedBox(CloyTheme.accentColor(this), 0, 0, dp(99))
                        : AttendanceViews.roundedBox(
                                AttendanceViews.color(this, R.color.cloy_surface),
                                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(99)));
                pChip.setPadding(dp(13), dp(8), dp(13), dp(8));
                pChip.setOnClickListener(v -> {
                    periodLabel = lblChoice;
                    if (!roomChoice.isEmpty()) room = roomChoice;
                    render();
                });
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.rightMargin = dp(8);
                pRow.addView(pChip, plp);
            }

            TextView customChip = new TextView(this);
            customChip.setText("Custom time…");
            customChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            customChip.setTypeface(null, Typeface.BOLD);
            customChip.setTextColor(CloyTheme.accentColor(this));
            customChip.setBackground(AttendanceViews.roundedBox(
                    CloyTheme.accentSoftColor(this), CloyTheme.accentColor(this), dp(1), dp(99)));
            customChip.setPadding(dp(13), dp(8), dp(13), dp(8));
            customChip.setOnClickListener(v -> showCustomPeriodDialog());
            pRow.addView(customChip);

            pScroll.addView(pRow);
            body.addView(pScroll);
        }

        // Topic input
        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        tRow.setPadding(dp(2), dp(20), dp(2), dp(6));
        TextView tLbl = new TextView(this);
        tLbl.setText("Topic taken today");
        tLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tLbl.setTypeface(null, Typeface.BOLD);
        tLbl.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        tLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tOpt = new TextView(this);
        tOpt.setText("Optional");
        tOpt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tOpt.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        tRow.addView(tLbl);
        tRow.addView(tOpt);
        body.addView(tRow);

        EditText etTopic = new EditText(this);
        etTopic.setText(topic);
        etTopic.setHint("Leave blank if rushing…");
        etTopic.setMinLines(2);
        etTopic.setGravity(Gravity.TOP | Gravity.START);
        etTopic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        etTopic.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        etTopic.setHintTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        etTopic.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_solid),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(14)));
        etTopic.setPadding(dp(14), dp(12), dp(14), dp(12));
        etTopic.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                topic = s == null ? "" : s.toString();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        body.addView(etTopic, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Quick 1-tap chips
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(10), 0, 0);
        String[] opts = {"Revision", "Problems", "Lab"};
        for (String o : opts) {
            TextView chip = new TextView(this);
            chip.setText(o);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            chip.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            chip.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(99)));
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setOnClickListener(v -> {
                topic = o;
                etTopic.setText(o);
                etTopic.setSelection(o.length());
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chips.addView(chip, clp);
        }
        body.addView(chips);

        scroll.addView(body);
        root.addView(scroll);

        root.addView(AttendanceViews.makeHairline(this));
        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(dp(16), dp(12), dp(16), dp(14));
        footer.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView btnStart = new TextView(this);
        btnStart.setText("Take Attendance →");
        btnStart.setGravity(Gravity.CENTER);
        btnStart.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnStart.setTypeface(null, Typeface.BOLD);
        btnStart.setTextColor(0xFFFFFFFF);
        btnStart.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
        btnStart.setPadding(dp(14), dp(13), dp(14), dp(13));
        btnStart.setOnClickListener(v -> {
            undoStudent = null;
            searchQuery = "";
            stage = Stage.ROLL;
            render();
        });
        footer.addView(btnStart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(footer);
    }

    private void showCustomPeriodDialog() {
        String[] starts = {"9:00 AM", "10:00 AM", "11:00 AM", "12:00 PM", "1:00 PM", "2:00 PM", "3:00 PM", "4:00 PM"};
        int[] startMins = {540, 600, 660, 720, 780, 840, 900, 960};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Pick start time")
                .setItems(starts, (d, which) -> {
                    int sMin = startMins[which];
                    String[] durations = {
                            "1 hour (" + TimeUtil.format12(sMin) + " – " + TimeUtil.format12(sMin + 50) + ")",
                            "2 hours (" + TimeUtil.format12(sMin) + " – " + TimeUtil.format12(sMin + 110) + ")",
                            "3 hours (" + TimeUtil.format12(sMin) + " – " + TimeUtil.format12(sMin + 170) + ")"
                    };
                    int[] endOffsets = {50, 110, 170};
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                            .setTitle("How long is this class?")
                            .setItems(durations, (d2, durIdx) -> {
                                int hrs = durIdx + 1;
                                periodLabel = TimeUtil.format12(sMin) + " – " + TimeUtil.format12(sMin + endOffsets[durIdx])
                                        + " (" + hrs + (hrs == 1 ? " hr" : " hrs") + ")";
                                render();
                            })
                            .show();
                })
                .show();
    }

    // ---- STAGE 2: Take Attendance (R1 Classic Ledger synced to CLOY colors) ----
    private void renderRollStage() {
        int absentCount = countAbsent();
        int presentCount = students.size() - absentCount;

        // Top Bar with ← Back + quiet P / A numbers (NO bubbles, NO bars)
        LinearLayout countsBox = new LinearLayout(this);
        countsBox.setOrientation(LinearLayout.HORIZONTAL);
        TextView tvP = new TextView(this);
        tvP.setText(presentCount + " P");
        tvP.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvP.setTypeface(null, Typeface.BOLD);
        tvP.setTextColor(AttendanceViews.color(this, R.color.cloy_ok_text));
        tvP.setFontFeatureSettings("tnum");

        TextView tvA = new TextView(this);
        tvA.setText(absentCount + " A");
        tvA.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvA.setTypeface(null, Typeface.BOLD);
        tvA.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
        tvA.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = dp(10);
        tvA.setLayoutParams(alp);
        countsBox.addView(tvP);
        countsBox.addView(tvA);

        root.addView(AttendanceViews.makeTopBar(this, "← Back", courseCode, countsBox, () -> {
            if (viewingSaved) {
                stage = Stage.SUMMARY;
            } else {
                stage = Stage.TOPIC;
            }
            render();
        }));

        // Unified single search bar (matches register number AND name together)
        LinearLayout sw = new LinearLayout(this);
        sw.setPadding(dp(16), 0, dp(16), dp(10));
        sw.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        EditText etSearch = new EditText(this);
        etSearch.setHint("Search register number or name…");
        etSearch.setSingleLine(true);
        etSearch.setText(searchQuery);
        etSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        etSearch.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        etSearch.setHintTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        etSearch.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(12)));
        etSearch.setPadding(dp(14), dp(9), dp(14), dp(9));
        sw.addView(etSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sw);
        root.addView(AttendanceViews.makeHairline(this));

        // Undo bar
        LinearLayout undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setPadding(dp(16), dp(7), dp(16), dp(7));
        undoBar.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_muted));
        undoBar.setVisibility(undoStudent != null ? View.VISIBLE : View.GONE);
        TextView tvUndoLbl = new TextView(this);
        tvUndoLbl.setText(undoStudent == null ? ""
                : undoStudent.regNo + " → " + (undoStudent.absent ? "Absent" : "Present"));
        tvUndoLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvUndoLbl.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        tvUndoLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView btnUndo = new TextView(this);
        btnUndo.setText("Undo");
        btnUndo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnUndo.setTypeface(null, Typeface.BOLD);
        btnUndo.setTextColor(CloyTheme.accentColor(this));
        btnUndo.setPadding(dp(10), dp(4), dp(2), dp(4));
        btnUndo.setOnClickListener(v -> {
            if (undoStudent != null) {
                undoStudent.absent = undoPrevAbsent;
                undoStudent = null;
                persistDraft();
                render();
            }
        });
        undoBar.addView(tvUndoLbl);
        undoBar.addView(btnUndo);
        root.addView(undoBar);

        // Column header
        LinearLayout col = new LinearLayout(this);
        col.setPadding(dp(16), dp(6), dp(16), dp(6));
        col.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView c1 = new TextView(this);
        c1.setText("#");
        c1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        c1.setTypeface(null, Typeface.BOLD);
        c1.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        c1.setLayoutParams(new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView c2 = new TextView(this);
        c2.setText("REGISTER NO. & NAME");
        c2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        c2.setLetterSpacing(0.05f);
        c2.setTypeface(null, Typeface.BOLD);
        c2.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        c2.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView c3 = new TextView(this);
        c3.setText("STATUS");
        c3.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        c3.setTypeface(null, Typeface.BOLD);
        c3.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        col.addView(c1);
        col.addView(c2);
        col.addView(c3);
        root.addView(col);
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_solid));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listHost);
        root.addView(scroll);

        // Bottom CTA
        root.addView(AttendanceViews.makeHairline(this));
        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(dp(16), dp(12), dp(16), dp(14));
        footer.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView btnNext = new TextView(this);
        btnNext.setText(absentCount == 0 ? "View Summary →" : "Check Absentees (" + absentCount + ") →");
        btnNext.setGravity(Gravity.CENTER);
        btnNext.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnNext.setTypeface(null, Typeface.BOLD);
        btnNext.setTextColor(0xFFFFFFFF);
        btnNext.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
        btnNext.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnNext.setOnClickListener(v -> {
            editAbsentsMode = false;
            stage = absentCount == 0 ? Stage.SUMMARY : Stage.CONFIRM;
            render();
        });
        footer.addView(btnNext, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(footer);

        // Live list builder without losing EditText focus
        Runnable rebuildRows = () -> {
            listHost.removeAllViews();
            String q = searchQuery.trim().toLowerCase(Locale.US);
            for (AttendanceModels.Student s : students) {
                if (!q.isEmpty() && !s.regNo.toLowerCase(Locale.US).contains(q)
                        && !s.name.toLowerCase(Locale.US).contains(q)) {
                    continue;
                }
                listHost.addView(buildLedgerRow(s, tvP, tvA, btnNext, undoBar, tvUndoLbl));
                listHost.addView(AttendanceViews.makeHairline(this));
            }
        };

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString();
                rebuildRows.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        rebuildRows.run();
    }

    private View buildLedgerRow(AttendanceModels.Student s, TextView tvP, TextView tvA,
                                TextView btnNext, LinearLayout undoBar, TextView tvUndoLbl) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(s.absent ? AttendanceViews.color(this, R.color.cloy_err_bg) : 0x00000000);
        row.setClickable(true);
        row.setFocusable(true);

        View edge = new View(this);
        edge.setLayoutParams(new LinearLayout.LayoutParams(dp(3), ViewGroup.LayoutParams.MATCH_PARENT));
        edge.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_err_text));
        edge.setAlpha(s.absent ? 1f : 0f);
        row.addView(edge);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(13), dp(11), dp(16), dp(11));
        inner.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvNo = new TextView(this);
        tvNo.setText(String.format(Locale.US, "%02d", s.sNo));
        tvNo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvNo.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        tvNo.setFontFeatureSettings("tnum");
        tvNo.setLayoutParams(new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
        inner.addView(tvNo);

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvReg = new TextView(this);
        tvReg.setText(s.regNo);
        tvReg.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tvReg.setTextColor(AttendanceViews.color(this, s.absent ? R.color.cloy_err_text : R.color.cloy_text));
        tvReg.setFontFeatureSettings("tnum");
        txt.addView(tvReg);

        TextView tvName = new TextView(this);
        tvName.setText(s.name);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvName.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        tvName.setSingleLine(true);
        txt.addView(tvName);
        inner.addView(txt);

        TextView mark = new TextView(this);
        mark.setGravity(Gravity.CENTER);
        applyLedgerMark(mark, s.absent);
        inner.addView(mark, new LinearLayout.LayoutParams(dp(28), dp(28)));
        row.addView(inner);

        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            undoStudent = s;
            undoPrevAbsent = s.absent;
            s.absent = !s.absent;
            if (!s.absent) struckIds.remove(s.id);
            persistDraft();

            row.setBackgroundColor(s.absent ? AttendanceViews.color(this, R.color.cloy_err_bg) : 0x00000000);
            edge.setAlpha(s.absent ? 1f : 0f);
            tvReg.setTextColor(AttendanceViews.color(this, s.absent ? R.color.cloy_err_text : R.color.cloy_text));
            applyLedgerMark(mark, s.absent);
            mark.setScaleX(0.75f); mark.setScaleY(0.75f);
            mark.animate().scaleX(1f).scaleY(1f).setDuration(200).start();

            int ac = countAbsent();
            int pc = students.size() - ac;
            tvP.setText(pc + " P");
            tvA.setText(ac + " A");
            btnNext.setText(ac == 0 ? "View Summary →" : "Check Absentees (" + ac + ") →");
            tvUndoLbl.setText(s.regNo + " → " + (s.absent ? "Absent" : "Present"));
            undoBar.setVisibility(View.VISIBLE);
        });
        return row;
    }

    private void applyLedgerMark(TextView mark, boolean absent) {
        if (absent) {
            mark.setText("A");
            mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            mark.setTypeface(null, Typeface.BOLD);
            mark.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
            mark.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface_solid),
                    AttendanceViews.color(this, R.color.cloy_err_text), dp(1), dp(7)));
        } else {
            mark.setText("·");
            mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            mark.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
            mark.setBackground(null);
        }
    }

    // ---- STAGE 3: Check Absentees (Continuous readout sheet, still ring -> drawn X + struck name, quiet Edit) ----
    private void renderConfirmStage() {
        List<AttendanceModels.Student> absents = getAbsentStudents();
        int done = 0;
        for (AttendanceModels.Student s : absents) if (struckIds.contains(s.id)) done++;

        // Option A: quiet top-right "Edit" toggle so rows stay spotless (no ugly green Present link!)
        TextView btnEdit = new TextView(this);
        btnEdit.setText(editAbsentsMode ? "Done" : "Edit");
        btnEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnEdit.setTypeface(null, Typeface.BOLD);
        btnEdit.setTextColor(CloyTheme.accentColor(this));
        btnEdit.setPadding(dp(8), dp(6), dp(2), dp(6));
        btnEdit.setOnClickListener(v -> {
            editAbsentsMode = !editAbsentsMode;
            render();
        });

        root.addView(AttendanceViews.makeTopBar(this, "← Back", "Check Absentees", btnEdit, () -> {
            editAbsentsMode = false;
            stage = Stage.ROLL;
            render();
        }));
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(14), dp(16), dp(24));

        TextView hint = new TextView(this);
        hint.setText(editAbsentsMode
                ? "Tap − to move a student back to Present."
                : "Tap as you read each number — name strikes out cleanly.");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hint.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(12);
        hint.setLayoutParams(hlp);
        body.addView(hint);

        // One continuous sleek readout card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(16)));

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(dp(16), dp(10), dp(16), dp(10));
        strip.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_muted));
        TextView sc = new TextView(this);
        sc.setText(courseCode);
        sc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sc.setTypeface(null, Typeface.BOLD);
        sc.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        sc.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sa = new TextView(this);
        sa.setText(absents.size() + " Absent");
        sa.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sa.setTypeface(null, Typeface.BOLD);
        sa.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
        strip.addView(sc);
        strip.addView(sa);
        card.addView(strip);
        card.addView(AttendanceViews.makeHairline(this));

        for (int i = 0; i < absents.size(); i++) {
            AttendanceModels.Student s = absents.get(i);
            boolean marked = struckIds.contains(s.id);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(marked ? AttendanceViews.color(this, R.color.cloy_err_bg) : 0x00000000);
            row.setClickable(true);
            row.setFocusable(true);

            View edge = new View(this);
            edge.setLayoutParams(new LinearLayout.LayoutParams(dp(3), ViewGroup.LayoutParams.MATCH_PARENT));
            edge.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_err_text));
            edge.setAlpha(marked ? 1f : 0f);
            row.addView(edge);

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(dp(13), dp(14), dp(16), dp(14));
            inner.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (editAbsentsMode) {
                TextView btnMinus = new TextView(this);
                btnMinus.setText("−");
                btnMinus.setGravity(Gravity.CENTER);
                btnMinus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                btnMinus.setTypeface(null, Typeface.BOLD);
                btnMinus.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
                btnMinus.setBackground(AttendanceViews.roundedBox(
                        AttendanceViews.color(this, R.color.cloy_surface_solid),
                        AttendanceViews.color(this, R.color.cloy_border_strong), dp(1), dp(99)));
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(26), dp(26));
                mlp.rightMargin = dp(12);
                btnMinus.setLayoutParams(mlp);
                btnMinus.setOnClickListener(v -> {
                    s.absent = false;
                    struckIds.remove(s.id);
                    persistDraft();
                    if (countAbsent() == 0) {
                        editAbsentsMode = false;
                        stage = Stage.ROLL;
                    }
                    render();
                });
                inner.addView(btnMinus);
            }

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvReg = new TextView(this);
            tvReg.setText(s.regNo);
            tvReg.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
            tvReg.setLetterSpacing(0.03f);
            tvReg.setTextColor(AttendanceViews.color(this, marked ? R.color.cloy_err_text : R.color.cloy_text));
            tvReg.setFontFeatureSettings("tnum");
            txt.addView(tvReg);

            AttendanceViews.StrikeNameView tvName = new AttendanceViews.StrikeNameView(this);
            tvName.setText(s.name);
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvName.setTextColor(AttendanceViews.color(this, marked ? R.color.cloy_text_tertiary : R.color.cloy_text_secondary));
            tvName.setSingleLine(true);
            tvName.setStruck(marked, false);
            txt.addView(tvName);
            inner.addView(txt);

            AttendanceViews.QuietRingXView ring = new AttendanceViews.QuietRingXView(this);
            ring.setMarked(marked, false);
            if (!editAbsentsMode) inner.addView(ring);

            row.addView(inner);
            row.setOnClickListener(v -> {
                if (editAbsentsMode) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                boolean nowMarked = !struckIds.contains(s.id);
                if (nowMarked) struckIds.add(s.id);
                else struckIds.remove(s.id);
                row.setBackgroundColor(nowMarked ? AttendanceViews.color(this, R.color.cloy_err_bg) : 0x00000000);
                edge.setAlpha(nowMarked ? 1f : 0f);
                tvReg.setTextColor(AttendanceViews.color(this, nowMarked ? R.color.cloy_err_text : R.color.cloy_text));
                tvName.setTextColor(AttendanceViews.color(this, nowMarked ? R.color.cloy_text_tertiary : R.color.cloy_text_secondary));
                tvName.setStruck(nowMarked, true);
                ring.setMarked(nowMarked, true);
            });

            card.addView(row);
            if (i < absents.size() - 1) card.addView(AttendanceViews.makeHairline(this));
        }

        body.addView(card);
        scroll.addView(body);
        root.addView(scroll);

        root.addView(AttendanceViews.makeHairline(this));
        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(dp(16), dp(12), dp(16), dp(14));
        footer.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView btnSum = new TextView(this);
        btnSum.setText("See Summary →");
        btnSum.setGravity(Gravity.CENTER);
        btnSum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnSum.setTypeface(null, Typeface.BOLD);
        btnSum.setTextColor(0xFFFFFFFF);
        btnSum.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
        btnSum.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnSum.setOnClickListener(v -> {
            editAbsentsMode = false;
            stage = Stage.SUMMARY;
            render();
        });
        footer.addView(btnSum, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(footer);
    }

    // ---- STAGE 4: Attendance Summary (D1 Boarding Ticket + Untouched cursive Cloy bottom-right stub) ----
    private void renderSummaryStage() {
        AttendanceModels.Session snap = buildCurrentSessionSnapshot();

        root.addView(AttendanceViews.makeTopBar(this,
                viewingSaved ? "← Past" : "← Back",
                summarySaved ? "Saved Summary" : "Attendance Summary",
                null,
                () -> {
                    if (viewingSaved) finish();
                    else { stage = countAbsent() == 0 ? Stage.ROLL : Stage.CONFIRM; render(); }
                }));
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(24));

        // D1 Ticket Card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_solid),
                AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(16)));

        // Header block
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.VERTICAL);
        hdr.setPadding(dp(16), dp(16), dp(16), dp(12));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView k = new TextView(this);
        k.setText(isPractice ? "ATTENDANCE  ·  PRACTICE"
                : (snap.dayOrder > 0 ? "ATTENDANCE  ·  DAY ORDER " + snap.dayOrder : "ATTENDANCE"));
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        k.setLetterSpacing(0.08f);
        k.setTypeface(null, Typeface.BOLD);
        k.setTextColor(CloyTheme.accentColor(this));
        left.addView(k);

        TextView cc = new TextView(this);
        cc.setText(snap.courseCode);
        cc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        cc.setTypeface(null, Typeface.BOLD);
        cc.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        left.addView(cc);

        TextView cn = new TextView(this);
        String cName = snap.courseName + ((snap.batch != null && !snap.batch.equals("All batches") && !snap.batch.isEmpty())
                ? " · " + snap.batch : "");
        cn.setText(cName);
        cn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        cn.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        left.addView(cn);
        topRow.addView(left);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView rm = new TextView(this);
        rm.setText(snap.room.isEmpty() ? "—" : "Room " + snap.room);
        rm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        rm.setTypeface(null, Typeface.BOLD);
        rm.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        TextView tm = new TextView(this);
        tm.setText(snap.periodLabel);
        tm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tm.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        right.addView(rm);
        right.addView(tm);
        topRow.addView(right);
        hdr.addView(topRow);

        View div = AttendanceViews.makeHairline(this);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dlp.topMargin = dp(10);
        dlp.bottomMargin = dp(10);
        hdr.addView(div, dlp);

        LinearLayout fm = new LinearLayout(this);
        fm.setOrientation(LinearLayout.HORIZONTAL);
        fm.addView(metaCol("Faculty", snap.facultyName.isEmpty() ? "—" : snap.facultyName),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fm.addView(metaCol("Topic", snap.topic.isEmpty() ? "—" : snap.topic),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(fm);
        card.addView(hdr);

        // First Ticket Perforation
        card.addView(new AttendanceViews.NotchedPerforationView(this));

        // 4-Column Divided KPI Strip (Total | Present | Absent | %)
        LinearLayout kpi = new LinearLayout(this);
        kpi.setOrientation(LinearLayout.HORIZONTAL);
        kpi.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_muted));
        card.addView(AttendanceViews.makeHairline(this));
        kpi.addView(kpiCell("Total", String.valueOf(snap.totalCount), R.color.cloy_text, false));
        kpi.addView(kpiCell("Present", String.valueOf(snap.presentCount), R.color.cloy_ok_text, true));
        kpi.addView(kpiCell("Absent", String.valueOf(snap.absentCount), R.color.cloy_err_text, true));
        kpi.addView(kpiCell("%", snap.getRateLabel(), R.color.cloy_text, true));
        card.addView(kpi);
        card.addView(AttendanceViews.makeHairline(this));

        // Absent Students Table
        LinearLayout tblWrap = new LinearLayout(this);
        tblWrap.setOrientation(LinearLayout.VERTICAL);
        tblWrap.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout tblTop = new LinearLayout(this);
        tblTop.setOrientation(LinearLayout.HORIZONTAL);
        tblTop.setGravity(Gravity.CENTER_VERTICAL);
        TextView ta = new TextView(this);
        ta.setText("ABSENT STUDENTS (" + snap.absentCount + ")");
        ta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        ta.setTypeface(null, Typeface.BOLD);
        ta.setLetterSpacing(0.06f);
        ta.setTextColor(AttendanceViews.color(this, R.color.cloy_err_text));
        ta.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tblTop.addView(ta);

        if (!snap.absents.isEmpty()) {
            TextView btnCopyRegs = new TextView(this);
            btnCopyRegs.setText("Copy Reg. Nos.");
            btnCopyRegs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            btnCopyRegs.setTypeface(null, Typeface.BOLD);
            btnCopyRegs.setTextColor(CloyTheme.accentColor(this));
            btnCopyRegs.setBackground(AttendanceViews.roundedBox(
                    CloyTheme.accentSoftColor(this),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(99)));
            btnCopyRegs.setPadding(dp(10), dp(4), dp(10), dp(4));
            btnCopyRegs.setClickable(true);
            btnCopyRegs.setFocusable(true);
            btnCopyRegs.setOnClickListener(v -> {
                StringBuilder regs = new StringBuilder();
                for (int i = 0; i < snap.absents.size(); i++) {
                    if (i > 0) regs.append(", ");
                    regs.append(snap.absents.get(i).regNo);
                }
                copyText(regs.toString(), "Copied " + snap.absents.size() + " register numbers");
            });
            tblTop.addView(btnCopyRegs);
        }
        tblWrap.addView(tblTop);

        if (snap.absents.isEmpty()) {
            TextView ok = new TextView(this);
            ok.setText("All " + snap.totalCount + " students present");
            ok.setGravity(Gravity.CENTER);
            ok.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            ok.setTypeface(null, Typeface.BOLD);
            ok.setTextColor(AttendanceViews.color(this, R.color.cloy_ok_text));
            ok.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_ok_bg), 0, 0, dp(10)));
            ok.setPadding(dp(12), dp(14), dp(12), dp(14));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.topMargin = dp(8);
            tblWrap.addView(ok, olp);
        } else {
            LinearLayout tbl = new LinearLayout(this);
            tbl.setOrientation(LinearLayout.VERTICAL);
            tbl.setBackground(AttendanceViews.roundedBox(0, AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(10)));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(8);
            tbl.setLayoutParams(tlp);

            // Header
            tbl.addView(tableRow("#", "Register No.", "Name", "Status", true, null));
            for (int i = 0; i < snap.absents.size(); i++) {
                AttendanceModels.AbsentItem a = snap.absents.get(i);
                tbl.addView(AttendanceViews.makeHairline(this));
                tbl.addView(tableRow(String.valueOf(i + 1), a.regNo, a.name, "A", false,
                        () -> copyText(a.regNo, "Copied " + a.regNo)));
            }
            tblWrap.addView(tbl);
        }
        card.addView(tblWrap);

        // Second Ticket Perforation + Bottom Stub with untouched cursive Cloy wordmark (ZERO SHA / DEMO text!)
        card.addView(new AttendanceViews.NotchedPerforationView(this));
        LinearLayout stub = new LinearLayout(this);
        stub.setOrientation(LinearLayout.HORIZONTAL);
        stub.setGravity(Gravity.CENTER_VERTICAL);
        stub.setPadding(dp(16), dp(8), dp(16), dp(14));
        TextView tvDate = new TextView(this);
        tvDate.setText(snap.dateLabel + (snap.updated ? " · Updated" : ""));
        tvDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvDate.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        tvDate.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stub.addView(tvDate);
        stub.addView(AttendanceViews.makeHeaderBrand(this));
        card.addView(stub);

        body.addView(card);

        // When viewing a previously saved attendance list: Portal checkbox + Latecomer edit
        if (viewingSaved && editingSession != null && !isPractice) {
            CheckBox cbPortal = new CheckBox(this);
            cbPortal.setText(editingSession.portalEntered
                    ? "Entered in college portal ✓"
                    : "Mark entered in college portal");
            cbPortal.setChecked(editingSession.portalEntered);
            cbPortal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            cbPortal.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            cbPortal.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(14)));
            cbPortal.setPadding(dp(10), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cblp.topMargin = dp(12);
            cbPortal.setOnCheckedChangeListener((bv, chk) -> {
                editingSession.portalEntered = chk;
                AttendanceDbHelper.get(this).setPortalEntered(editingSession.id, chk);
                cbPortal.setText(chk ? "Entered in college portal ✓" : "Mark entered in college portal");
            });
            body.addView(cbPortal, cblp);

            if (roster != null) {
                TextView btnLate = new TextView(this);
                btnLate.setText("Student came late? Edit");
                btnLate.setGravity(Gravity.CENTER);
                btnLate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                btnLate.setTypeface(null, Typeface.BOLD);
                btnLate.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
                btnLate.setBackground(AttendanceViews.roundedBox(
                        AttendanceViews.color(this, R.color.cloy_surface),
                        AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(13)));
                btnLate.setPadding(dp(14), dp(12), dp(14), dp(12));
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                llp.topMargin = dp(10);
                btnLate.setOnClickListener(v -> {
                    students = AttendanceDbHelper.get(this).getActiveStudents(roster.id);
                    Set<String> absRegs = new HashSet<>();
                    for (AttendanceModels.AbsentItem a : editingSession.absents) absRegs.add(a.regNo);
                    for (AttendanceModels.Student s : students) s.absent = absRegs.contains(s.regNo);
                    viewingSaved = false;
                    summarySaved = false;
                    stage = Stage.ROLL;
                    render();
                });
                body.addView(btnLate, llp);
            }
        }

        scroll.addView(body);
        root.addView(scroll);

        // Footer actions
        root.addView(AttendanceViews.makeHairline(this));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(dp(16), dp(12), dp(16), dp(14));
        footer.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));

        if (isPractice) {
            TextView btnDone = new TextView(this);
            btnDone.setText("Done Practicing → My Classes");
            btnDone.setGravity(Gravity.CENTER);
            btnDone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            btnDone.setTypeface(null, Typeface.BOLD);
            btnDone.setTextColor(0xFFFFFFFF);
            btnDone.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
            btnDone.setPadding(dp(14), dp(13), dp(14), dp(13));
            btnDone.setOnClickListener(v -> {
                startActivity(new Intent(this, AttendanceHubActivity.class));
                finish();
            });
            footer.addView(btnDone, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else if (!summarySaved) {
            TextView btnSave = new TextView(this);
            btnSave.setText("Save Attendance (30 days)");
            btnSave.setGravity(Gravity.CENTER);
            btnSave.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            btnSave.setTypeface(null, Typeface.BOLD);
            btnSave.setTextColor(0xFFFFFFFF);
            btnSave.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
            btnSave.setPadding(dp(14), dp(13), dp(14), dp(13));
            btnSave.setOnClickListener(v -> {
                AttendanceModels.Session toSave = buildCurrentSessionSnapshot();
                if (editingSession != null) {
                    toSave.id = editingSession.id;
                    toSave.createdAtMs = editingSession.createdAtMs;
                    toSave.portalEntered = editingSession.portalEntered;
                    toSave.updated = true;
                }
                AttendanceDbHelper.get(this).saveOrUpdateSession(toSave);
                if (!toSave.topic.trim().isEmpty()) {
                    new AttendancePrefs(this).setLastTopic(courseCode, toSave.topic);
                }
                editingSession = toSave;
                summarySaved = true;
                viewingSaved = true;
                Toast.makeText(this, "Saved offline for 30 days", Toast.LENGTH_SHORT).show();
                render();
            });
            footer.addView(btnSave, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            TextView btnCopy = new TextView(this);
            btnCopy.setText("Copy List");
            btnCopy.setGravity(Gravity.CENTER);
            btnCopy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            btnCopy.setTypeface(null, Typeface.BOLD);
            btnCopy.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            btnCopy.setBackground(AttendanceViews.roundedBox(
                    AttendanceViews.color(this, R.color.cloy_surface_muted),
                    AttendanceViews.color(this, R.color.cloy_border), dp(1), dp(12)));
            btnCopy.setPadding(dp(12), dp(12), dp(12), dp(12));
            btnCopy.setOnClickListener(v -> copyText(formatPlainText(snap), "List copied"));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = dp(8);
            footer.addView(btnCopy, clp);

            TextView btnPdf = new TextView(this);
            btnPdf.setText("Save PDF");
            btnPdf.setGravity(Gravity.CENTER);
            btnPdf.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            btnPdf.setTypeface(null, Typeface.BOLD);
            btnPdf.setTextColor(0xFFFFFFFF);
            btnPdf.setBackground(CloyTheme.makeAccentGradientButton(this, 12));
            btnPdf.setPadding(dp(12), dp(12), dp(12), dp(12));
            btnPdf.setOnClickListener(v -> {
                try {
                    File pdf = AttendancePdfExporter.exportToPdf(this, snap);
                    AttendancePdfExporter.sharePdf(this, pdf, snap.courseCode + " Attendance " + snap.dateLabel);
                } catch (Exception e) {
                    Toast.makeText(this, "Could not create PDF", Toast.LENGTH_SHORT).show();
                }
            });
            footer.addView(btnPdf, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        root.addView(footer);
    }

    private LinearLayout kpiCell(String label, String value, int valueColorRes, boolean leftDivider) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (leftDivider) {
            View div = new View(this);
            div.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, dp(1)), ViewGroup.LayoutParams.MATCH_PARENT));
            div.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_border));
            wrap.addView(div);
        }
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(10), dp(4), dp(10));
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        l.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        cell.addView(l);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        v.setTypeface(null, Typeface.BOLD);
        v.setTextColor(AttendanceViews.color(this, valueColorRes));
        v.setFontFeatureSettings("tnum");
        cell.addView(v);

        wrap.addView(cell);
        return wrap;
    }

    private View tableRow(String no, String reg, String name, String mark, boolean isHeader, Runnable onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        if (isHeader) r.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_muted));
        if (onClick != null) {
            r.setClickable(true);
            r.setFocusable(true);
            r.setOnClickListener(v -> onClick.run());
        }

        TextView c1 = new TextView(this);
        c1.setText(no);
        c1.setTextSize(TypedValue.COMPLEX_UNIT_SP, isHeader ? 10.5f : 11.5f);
        c1.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        c1.setPadding(dp(8), dp(8), dp(4), dp(8));
        c1.setLayoutParams(new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(c1);

        r.addView(vLine());

        TextView c2 = new TextView(this);
        c2.setText(reg);
        c2.setTypeface(isHeader ? Typeface.DEFAULT : Typeface.MONOSPACE, Typeface.BOLD);
        c2.setTextSize(TypedValue.COMPLEX_UNIT_SP, isHeader ? 10.5f : 12f);
        c2.setTextColor(AttendanceViews.color(this, isHeader ? R.color.cloy_text_tertiary : R.color.cloy_text));
        c2.setFontFeatureSettings("tnum");
        c2.setPadding(dp(8), dp(8), dp(8), dp(8));
        c2.setLayoutParams(new LinearLayout.LayoutParams(dp(116), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(c2);

        r.addView(vLine());

        TextView c3 = new TextView(this);
        c3.setText(name);
        c3.setTextSize(TypedValue.COMPLEX_UNIT_SP, isHeader ? 10.5f : 11.5f);
        c3.setTypeface(null, isHeader ? Typeface.BOLD : Typeface.NORMAL);
        c3.setTextColor(AttendanceViews.color(this, isHeader ? R.color.cloy_text_tertiary : R.color.cloy_text));
        c3.setPadding(dp(8), dp(8), dp(6), dp(8));
        c3.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(c3);

        r.addView(vLine());

        TextView c4 = new TextView(this);
        c4.setText(mark);
        c4.setGravity(Gravity.CENTER);
        c4.setTextSize(TypedValue.COMPLEX_UNIT_SP, isHeader ? 10.5f : 12f);
        c4.setTypeface(null, Typeface.BOLD);
        c4.setTextColor(AttendanceViews.color(this, isHeader ? R.color.cloy_text_tertiary : R.color.cloy_err_text));
        c4.setPadding(dp(4), dp(8), dp(4), dp(8));
        c4.setLayoutParams(new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(c4);

        return r;
    }

    private View vLine() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, dp(1)), ViewGroup.LayoutParams.MATCH_PARENT));
        v.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_border));
        return v;
    }

    private LinearLayout metaCol(String label, String val) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        l.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        TextView v = new TextView(this);
        v.setText(val);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        v.setTypeface(null, Typeface.BOLD);
        v.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        col.addView(l);
        col.addView(v);
        return col;
    }

    private AttendanceModels.Session buildCurrentSessionSnapshot() {
        if (viewingSaved && editingSession != null) return editingSession;

        AttendanceModels.Session s = new AttendanceModels.Session();
        s.rosterId = roster != null ? roster.id : -1L;
        s.courseCode = courseCode;
        s.courseName = courseName;
        s.batch = batch;
        s.facultyName = facultyName;
        s.dateIso = dateIso;
        s.dateLabel = dateLabel;
        s.dayOrder = dayOrder;
        s.periodLabel = periodLabel;
        s.room = room;
        s.topic = topic == null ? "" : topic.trim();
        s.totalCount = students.size();
        s.absents = new ArrayList<>();
        for (AttendanceModels.Student st : students) {
            if (st.absent) {
                s.absents.add(new AttendanceModels.AbsentItem(st.id, st.sNo, st.regNo, st.name));
            }
        }
        s.absentCount = s.absents.size();
        s.presentCount = s.totalCount - s.absentCount;
        return s;
    }

    private List<AttendanceModels.Student> getAbsentStudents() {
        List<AttendanceModels.Student> out = new ArrayList<>();
        for (AttendanceModels.Student s : students) {
            if (s.absent) out.add(s);
        }
        return out;
    }

    private int countAbsent() {
        int n = 0;
        for (AttendanceModels.Student s : students) if (s.absent) n++;
        return n;
    }

    private String formatPlainText(AttendanceModels.Session s) {
        StringBuilder sb = new StringBuilder();
        sb.append(s.courseCode).append(" · ").append(s.courseName).append('\n');
        sb.append(s.dateLabel).append(" · ").append(s.periodLabel);
        if (!s.room.isEmpty()) sb.append(" · Room ").append(s.room);
        sb.append('\n');
        if (!s.topic.isEmpty()) sb.append("Topic: ").append(s.topic).append('\n');
        sb.append("Total: ").append(s.totalCount)
          .append(" | Present: ").append(s.presentCount)
          .append(" | Absent: ").append(s.absentCount)
          .append(" (").append(s.getRateLabel()).append(")\n\n");
        sb.append("Absent Students:\n");
        if (s.absents.isEmpty()) {
            sb.append("None");
        } else {
            for (int i = 0; i < s.absents.size(); i++) {
                AttendanceModels.AbsentItem a = s.absents.get(i);
                sb.append(i + 1).append(". ").append(a.regNo).append(" - ").append(a.name).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private void copyText(String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("CLOY Attendance", text));
        Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return AttendanceViews.dp(this, v);
    }
}
