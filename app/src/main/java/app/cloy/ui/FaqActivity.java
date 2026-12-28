package app.cloy.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.data.Prefs;

/**
 * Personalized, calm, tap-to-expand Help & FAQ experience tailored separately
 * for Faculty and Student — zero jargon, 100% offline.
 */
public class FaqActivity extends AppCompatActivity {

    private static final class FaqItem {
        final String category;
        final String question;
        final String answer;

        FaqItem(String category, String question, String answer) {
            this.category = category;
            this.question = question;
            this.answer = answer;
        }
    }

    private LinearLayout chipRow;
    private LinearLayout listContainer;
    private List<FaqItem> allItems = new ArrayList<>();
    private String[] categories;
    private String selectedCategory = "All";
    private int expandedIndex = 0; // open the very first question gently so users see how it works

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_faq);
        CloyTheme.applyWindowBackground(this, findViewById(R.id.faqRoot));

        boolean isFaculty = new Prefs(this).isFaculty();

        findViewById(R.id.btnFaqBack).setOnClickListener(v -> finish());
        TextView roleBadge = findViewById(R.id.tvFaqRoleBadge);
        TextView tvTitle = findViewById(R.id.tvFaqTitle);
        TextView tvSub = findViewById(R.id.tvFaqSub);
        TextView tvStarter = findViewById(R.id.tvStarterEyebrow);
        TextView tvWrite = findViewById(R.id.tvFaqWriteAction);
        LinearLayout starterSteps = findViewById(R.id.faqStarterSteps);
        chipRow = findViewById(R.id.faqChipRow);
        listContainer = findViewById(R.id.faqListContainer);
        if (chipRow.getParent() instanceof View) {
            ((View) chipRow.getParent()).setVisibility(View.GONE);
        }

        int accent = CloyTheme.accentColor(this);
        roleBadge.setText(isFaculty ? "Faculty" : "Student");
        roleBadge.setTextColor(accent);
        tvStarter.setTextColor(accent);
        tvWrite.setTextColor(accent);

        if (isFaculty) {
            tvTitle.setText("Calm, fast, clear.");
            tvSub.setText("Your personal guide to teaching days, custom alerts, and 20-second offline attendance.");
            categories = new String[]{"All"};
            allItems = buildFacultyFaqs();
            bindStarterSteps(starterSteps, new String[]{
                    "Upload your single faculty timetable screenshot once.",
                    "Set your custom alert lead time (10 min up to 3 hr).",
                    "Hold & slide the bottom-right button straight to Attendance."
            });
        } else {
            tvTitle.setText("Simple answers.");
            tvSub.setText("Everything a first-time student needs to know — in plain language.");
            categories = new String[]{"All"};
            allItems = buildStudentFaqs();
            bindStarterSteps(starterSteps, new String[]{
                    "Snap your SIS screenshot — or scan a classmate's QR in 1 sec.",
                    "Rename codes like CSE207 to short names once (optional).",
                    "Hold & slide the bottom-right button to jump anywhere."
            });
        }

        findViewById(R.id.cardFaqFeedback).setOnClickListener(v -> openFeedbackEmail(isFaculty));

        renderChips();
        renderQuestions(false);
    }

    private void bindStarterSteps(LinearLayout container, String[] steps) {
        container.removeAllViews();
        int accent = CloyTheme.accentColor(this);
        int textCol = ContextCompat.getColor(this, R.color.cloy_text);

        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = dp(9);
            row.setLayoutParams(rlp);

            TextView num = new TextView(this);
            num.setText(String.valueOf(i + 1));
            num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            num.setTypeface(null, Typeface.BOLD);
            num.setTextColor(Color.WHITE);
            num.setGravity(Gravity.CENTER);
            num.setBackground(CloyTheme.makeAccentGradientButton(this, 11f));
            row.addView(num, new LinearLayout.LayoutParams(dp(22), dp(22)));

            TextView tv = new TextView(this);
            tv.setText(steps[i]);
            tv.setTextColor(textCol);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setLineSpacing(dp(1), 1f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(dp(10));
            row.addView(tv, tlp);

            // Keep unused warning quiet if theme color swaps later
            if (i == 0) num.setTag(accent);
            container.addView(row);
        }
    }

    private void renderChips() {
        chipRow.removeAllViews();
        int textSec = ContextCompat.getColor(this, R.color.cloy_text_secondary);
        for (int i = 0; i < categories.length; i++) {
            final String cat = categories[i];
            boolean active = cat.equals(selectedCategory);

            TextView chip = new TextView(this);
            chip.setText(cat);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            chip.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setClickable(true);
            chip.setFocusable(true);
            if (active) {
                chip.setBackground(CloyTheme.makeAccentGradientButton(this, 18f));
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_card);
                chip.setTextColor(textSec);
            }

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(dp(8));
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                if (!selectedCategory.equals(cat)) {
                    selectedCategory = cat;
                    expandedIndex = 0;
                    renderChips();
                    renderQuestions(true);
                }
            });
            chipRow.addView(chip);
        }
    }

    private void renderQuestions(boolean animate) {
        if (animate) {
            AutoTransition tr = new AutoTransition();
            tr.setDuration(190L);
            TransitionManager.beginDelayedTransition(listContainer, tr);
        }
        listContainer.removeAllViews();

        List<FaqItem> filtered = new ArrayList<>();
        for (FaqItem item : allItems) {
            if ("All".equals(selectedCategory) || item.category.equals(selectedCategory)) {
                filtered.add(item);
            }
        }

        int textCol = ContextCompat.getColor(this, R.color.cloy_text);
        int textSec = ContextCompat.getColor(this, R.color.cloy_text_secondary);
        int borderCol = ContextCompat.getColor(this, R.color.cloy_border);
        int solidCol = ContextCompat.getColor(this, R.color.cloy_surface_solid);
        int accentCol = CloyTheme.accentColor(this);

        for (int i = 0; i < filtered.size(); i++) {
            final int idx = i;
            FaqItem item = filtered.get(i);
            boolean open = (i == expandedIndex);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(16));
            gd.setColor(solidCol);
            gd.setStroke(dp(open ? 1 : 1), open ? accentCol : borderCol);
            card.setBackground(gd);
            card.setPadding(dp(15), dp(13), dp(14), dp(13));
            card.setClickable(true);
            card.setFocusable(true);

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) clp.topMargin = dp(10);
            card.setLayoutParams(clp);

            // Header row: Category hint + Question + +/− indicator
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);

            TextView q = new TextView(this);
            q.setText(item.question);
            q.setTextColor(textCol);
            q.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            q.setTypeface(null, Typeface.BOLD);
            q.setLineSpacing(dp(1), 1f);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            qlp.setMarginEnd(dp(10));
            head.addView(q, qlp);

            TextView sign = new TextView(this);
            sign.setText(open ? "−" : "+");
            sign.setTextColor(open ? accentCol : textSec);
            sign.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
            sign.setTypeface(null, Typeface.BOLD);
            sign.setGravity(Gravity.CENTER);
            head.addView(sign, new LinearLayout.LayoutParams(dp(24), dp(24)));

            card.addView(head);

            if (open) {
                View div = new View(this);
                div.setBackgroundColor(borderCol);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                dlp.topMargin = dp(10);
                dlp.bottomMargin = dp(10);
                card.addView(div, dlp);

                TextView tag = new TextView(this);
                tag.setText(item.category.toUpperCase());
                tag.setTextColor(accentCol);
                tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                tag.setTypeface(null, Typeface.BOLD);
                tag.setLetterSpacing(0.06f);
                card.addView(tag);

                TextView ans = new TextView(this);
                ans.setText(item.answer);
                ans.setTextColor(textSec);
                ans.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                ans.setLineSpacing(dp(2), 1.06f);
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                alp.topMargin = dp(4);
                card.addView(ans, alp);
            }

            card.setOnClickListener(v -> {
                expandedIndex = (expandedIndex == idx) ? -1 : idx;
                renderQuestions(true);
            });

            listContainer.addView(card);
        }
    }

    private List<FaqItem> buildStudentFaqs() {
        List<FaqItem> list = new ArrayList<>();
        list.add(new FaqItem("Rooms",
                "Why are some rooms missing or blank?",
                "SIS prints (0) or (1) when a room isn't set yet. Add your section's Excel sheet in slot 2, or tap Set venue once on Review — it fills every period of that course."));
        list.add(new FaqItem("Setup",
                "My friend already set it up — can I skip uploading?",
                "Yes, and it's faster. Hold the bento button → QR, scan their screen (or paste their code), and get the exact timetable in 1 second offline."));
        list.add(new FaqItem("Alerts",
                "Why didn't my class alert ring on time?",
                "Battery saver pauses background apps. Open Settings → Reminders → Battery → Unrestricted, allow On-time alerts, and tap Send test alert."));
        list.add(new FaqItem("Schedule",
                "A class was cancelled or Day Order changed — what now?",
                "Tap a class card to skip just that session, mute today on Today, or open Calendar → Edit Day when the college swaps a Day Order."));
        list.add(new FaqItem("Names",
                "Can I rename CSE207 to DBMS?",
                "Yes. Open Timetable → Edit subject names. Your short names show everywhere and carry over when you share your QR code."));
        return list;
    }

    private List<FaqItem> buildFacultyFaqs() {
        List<FaqItem> list = new ArrayList<>();
        list.add(new FaqItem("Alerts",
                "How do I get alerts 1 hr or 2 hr before class?",
                "Open Settings → Reminders → Notify before class. Pick 15m, 30m, 1 hr, 2 hr, or dial in any custom time up to 3 hr."));
        list.add(new FaqItem("Attendance",
                "Where do I take roll call quickly?",
                "Hold and slide the bento button → Attendance (or tap the whisper card during class). Mark only the absentees and save — everyone else stays Present."));
        list.add(new FaqItem("Records",
                "Where are past records & absent reg. nos.?",
                "Open Attendance → Past Attendance, tap any saved session, and hit Copy Reg. Nos. to paste into SIS or WhatsApp. Sessions stay saved for 30 days."));
        list.add(new FaqItem("Safety",
                "If I replace a class PDF, will old attendance break?",
                "No. Every saved session freezes the student's reg. no. and name snapshot, so updating a roster never shifts past attendance."));
        list.add(new FaqItem("Alerts",
                "Why didn't my reminder ring on time?",
                "Open Settings → Reminders → Battery → Unrestricted, allow On-time alerts, and check that Exam-week pause is off if you have exam duties."));
        return list;
    }

    private void openFeedbackEmail(boolean isFaculty) {
        try {
            Intent email = new Intent(Intent.ACTION_SENDTO);
            email.setData(Uri.parse("mailto:" + IntroActivity.FEEDBACK_EMAIL));
            email.putExtra(Intent.EXTRA_SUBJECT,
                    "CLOY Question (" + (isFaculty ? "Faculty" : "Student") + ")");
            startActivity(email);
        } catch (Exception e) {
            Toast.makeText(this, "Email: " + IntroActivity.FEEDBACK_EMAIL, Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int v) {
        return UiDialogs.dp(this, v);
    }
}
