package app.cloy.attendance.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;
import java.util.Locale;

import app.cloy.R;
import app.cloy.attendance.data.AttendanceDbHelper;
import app.cloy.attendance.data.AttendanceModels;
import app.cloy.ui.CloyTheme;

/**
 * Clean read-only "Students" browser so faculty can view & search any class's
 * full student list anytime (one unified search bar for both register number & name).
 */
public class AttendanceStudentsActivity extends AppCompatActivity {
    public static final String EXTRA_ROSTER_ID = "roster_id";

    private AttendanceModels.Roster roster;
    private List<AttendanceModels.Student> students;
    private LinearLayout listHost;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long rosterId = getIntent().getLongExtra(EXTRA_ROSTER_ID, -1L);
        AttendanceDbHelper db = AttendanceDbHelper.get(this);
        roster = db.getRosterById(rosterId);
        if (roster == null) {
            finish();
            return;
        }
        students = db.getActiveStudents(rosterId);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        CloyTheme.applyWindowBackground(this, root);

        TextView countView = new TextView(this);
        countView.setText(String.valueOf(students.size()));
        countView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        countView.setTypeface(null, android.graphics.Typeface.BOLD);
        countView.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        countView.setFontFeatureSettings("tnum");

        root.addView(AttendanceViews.makeTopBar(this, "← Back", roster.courseCode + " Students", countView, this::finish));
        root.addView(AttendanceViews.makeHairline(this));

        // Unified single search bar (register number OR name)
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setPadding(dp(16), dp(10), dp(16), dp(10));
        searchWrap.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));

        EditText etSearch = new EditText(this);
        etSearch.setHint("Search register number or name…");
        etSearch.setSingleLine(true);
        etSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        etSearch.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        etSearch.setHintTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        etSearch.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface_muted),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(12)));
        etSearch.setPadding(dp(14), dp(10), dp(14), dp(10));
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                renderList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchWrap.addView(etSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(searchWrap);
        root.addView(AttendanceViews.makeHairline(this));

        // Column header
        LinearLayout col = new LinearLayout(this);
        col.setPadding(dp(16), dp(7), dp(16), dp(7));
        col.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView h1 = new TextView(this);
        h1.setText("#");
        h1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        h1.setTypeface(null, android.graphics.Typeface.BOLD);
        h1.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        h1.setLayoutParams(new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView h2 = new TextView(this);
        h2.setText("REGISTER NO. & NAME");
        h2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        h2.setLetterSpacing(0.06f);
        h2.setTypeface(null, android.graphics.Typeface.BOLD);
        h2.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        col.addView(h1);
        col.addView(h2);
        root.addView(col);
        root.addView(AttendanceViews.makeHairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface_solid));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listHost);
        root.addView(scroll);

        // Bottom CTA
        root.addView(AttendanceViews.makeHairline(this));
        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(dp(16), dp(12), dp(16), dp(14));
        footer.setBackgroundColor(AttendanceViews.color(this, R.color.cloy_surface));
        TextView btnTake = new TextView(this);
        btnTake.setText("Take Attendance →");
        btnTake.setGravity(Gravity.CENTER);
        btnTake.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnTake.setTypeface(null, android.graphics.Typeface.BOLD);
        btnTake.setTextColor(0xFFFFFFFF);
        btnTake.setBackground(CloyTheme.makeAccentGradientButton(this, 13));
        btnTake.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnTake.setOnClickListener(v -> {
            Intent i = new Intent(this, AttendanceSessionActivity.class);
            i.putExtra(AttendanceSessionActivity.EXTRA_ROSTER_ID, roster.id);
            startActivity(i);
            finish();
        });
        footer.addView(btnTake, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(footer);

        setContentView(root);
        renderList();
    }

    private void renderList() {
        listHost.removeAllViews();
        int shown = 0;
        for (AttendanceModels.Student s : students) {
            if (!query.isEmpty()
                    && !s.regNo.toLowerCase(Locale.US).contains(query)
                    && !s.name.toLowerCase(Locale.US).contains(query)) {
                continue;
            }
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(11), dp(16), dp(11));

            TextView tvNo = new TextView(this);
            tvNo.setText(String.format(Locale.US, "%02d", s.sNo));
            tvNo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvNo.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
            tvNo.setFontFeatureSettings("tnum");
            tvNo.setLayoutParams(new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(tvNo);

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvReg = new TextView(this);
            tvReg.setText(s.regNo);
            tvReg.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            tvReg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            tvReg.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
            tvReg.setFontFeatureSettings("tnum");
            txt.addView(tvReg);

            TextView tvName = new TextView(this);
            tvName.setText(s.name);
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvName.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
            txt.addView(tvName);

            row.addView(txt);
            listHost.addView(row);
            listHost.addView(AttendanceViews.makeHairline(this));
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("No matching students");
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(40), dp(20), dp(40));
            empty.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
            listHost.addView(empty);
        }
    }

    private int dp(int v) {
        return AttendanceViews.dp(this, v);
    }
}
