package app.cloy.attendance.ui;

import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import app.cloy.R;
import app.cloy.attendance.data.AttendancePrefs;
import app.cloy.ui.CloyTheme;

/**
 * One-time plain-English Quick Guide shown only the very first time a Faculty member
 * taps the Attendance icon (or reopened manually via "How it works").
 * Zero technical words — offers Skip or Practice Class (Indian legends).
 */
public class AttendanceGuideActivity extends AppCompatActivity {
    private static final String[] KICKERS = {"1 of 3", "2 of 3", "3 of 3"};
    private static final String[] TITLES = {
            "Add each class list once this semester",
            "Tap your class and mark who is absent",
            "Open your saved list anytime for 30 days"
    };
    private static final String[] BODIES = {
            "Pick your class PDF from the phone — no internet or login needed. CLOY saves only the roll number, register number, and student name.",
            "Date, timing, and room are already filled in. Type today's topic (or skip it) and tap any absent student. Your marks stay saved even if a call interrupts you.",
            "When internet is back, open Past Attendance to see the full absent list. Tap any register number to copy it cleanly, or save it as a PDF."
    };
    private static final String[] TIPS = {
            "Completely optional — great whenever classroom internet is slow or down.",
            "Works smoothly with zero signal inside any classroom.",
            "Want to try it safely first? Open the quick Practice Class below."
    };

    private int slide = 0;
    private TextView tvKicker, tvTitle, tvBody, tvTip, btnPrimary, btnSecondary;
    private View[] bars = new View[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        CloyTheme.applyWindowBackground(this, root);

        // Top Bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(20), dp(14), dp(20), dp(12));

        TextView lbl = new TextView(this);
        lbl.setText("QUICK GUIDE");
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        lbl.setLetterSpacing(0.08f);
        lbl.setTypeface(null, android.graphics.Typeface.BOLD);
        lbl.setTextColor(CloyTheme.accentColor(this));
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(lbl);

        TextView tvSkip = new TextView(this);
        tvSkip.setText("Skip");
        tvSkip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvSkip.setTypeface(null, android.graphics.Typeface.BOLD);
        tvSkip.setTextColor(AttendanceViews.color(this, R.color.cloy_text_tertiary));
        tvSkip.setPadding(dp(10), dp(6), dp(4), dp(6));
        tvSkip.setOnClickListener(v -> finishToHub());
        top.addView(tvSkip);

        root.addView(top);
        root.addView(AttendanceViews.makeHairline(this));

        // Body
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(36), dp(24), dp(24));
        body.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tvKicker = new TextView(this);
        tvKicker.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvKicker.setTypeface(null, android.graphics.Typeface.BOLD);
        tvKicker.setTextColor(CloyTheme.accentColor(this));
        tvKicker.setBackground(CloyTheme.makeSoftPill(this, 99));
        tvKicker.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.bottomMargin = dp(18);
        tvKicker.setLayoutParams(klp);
        body.addView(tvKicker);

        tvTitle = new TextView(this);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        tvTitle.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(12);
        tvTitle.setLayoutParams(tlp);
        body.addView(tvTitle);

        tvBody = new TextView(this);
        tvBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tvBody.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        tvBody.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(20);
        tvBody.setLayoutParams(blp);
        body.addView(tvBody);

        LinearLayout tipCard = new LinearLayout(this);
        tipCard.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(14)));
        tipCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        tvTip = new TextView(this);
        tvTip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvTip.setTextColor(AttendanceViews.color(this, R.color.cloy_text_secondary));
        tipCard.addView(tvTip);
        body.addView(tipCard);

        // Spacer
        body.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        // Minimal step progress bars
        LinearLayout progress = new LinearLayout(this);
        progress.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        plp.bottomMargin = dp(18);
        progress.setLayoutParams(plp);
        for (int i = 0; i < 3; i++) {
            View bar = new View(this);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(4), 1f);
            if (i < 2) slp.rightMargin = dp(6);
            bar.setLayoutParams(slp);
            bars[i] = bar;
            progress.addView(bar);
        }
        body.addView(progress);

        btnPrimary = new TextView(this);
        btnPrimary.setGravity(Gravity.CENTER);
        btnPrimary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnPrimary.setTypeface(null, android.graphics.Typeface.BOLD);
        btnPrimary.setTextColor(0xFFFFFFFF);
        btnPrimary.setBackground(CloyTheme.makeAccentGradientButton(this, 14));
        btnPrimary.setPadding(dp(16), dp(14), dp(16), dp(14));
        btnPrimary.setOnClickListener(v -> {
            if (slide < 2) {
                slide++;
                render();
            } else {
                startPractice();
            }
        });
        body.addView(btnPrimary);

        btnSecondary = new TextView(this);
        btnSecondary.setGravity(Gravity.CENTER);
        btnSecondary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnSecondary.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSecondary.setTextColor(AttendanceViews.color(this, R.color.cloy_text));
        btnSecondary.setBackground(AttendanceViews.roundedBox(
                AttendanceViews.color(this, R.color.cloy_surface),
                AttendanceViews.color(this, R.color.cloy_border),
                dp(1), dp(14)));
        btnSecondary.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bslp.topMargin = dp(8);
        btnSecondary.setLayoutParams(bslp);
        btnSecondary.setOnClickListener(v -> finishToHub());
        body.addView(btnSecondary);

        root.addView(body);
        setContentView(root);
        render();
    }

    private void render() {
        tvKicker.setText(KICKERS[slide]);
        tvTitle.setText(TITLES[slide]);
        tvBody.setText(BODIES[slide]);
        tvTip.setText(TIPS[slide]);

        int accent = CloyTheme.accentColor(this);
        int muted = AttendanceViews.color(this, R.color.cloy_border_strong);
        for (int i = 0; i < 3; i++) {
            bars[i].setBackground(AttendanceViews.roundedBox(i == slide ? accent : muted, 0, 0, dp(4)));
        }

        if (slide < 2) {
            btnPrimary.setText("Next →");
            btnSecondary.setText("Skip");
        } else {
            btnPrimary.setText("Try Practice Class →");
            btnSecondary.setText("Go to My Classes");
        }
    }

    private void finishToHub() {
        new AttendancePrefs(this).setGuideSeen(true);
        startActivity(new Intent(this, AttendanceHubActivity.class));
        finish();
    }

    private void startPractice() {
        new AttendancePrefs(this).setGuideSeen(true);
        Intent i = new Intent(this, AttendanceSessionActivity.class);
        i.putExtra(AttendanceSessionActivity.EXTRA_PRACTICE, true);
        startActivity(i);
        finish();
    }

    private int dp(int v) {
        return AttendanceViews.dp(this, v);
    }
}
