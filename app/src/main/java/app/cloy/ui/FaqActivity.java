package app.cloy.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.data.Prefs;

/**
 * Calm, ChatGPT-style offline Help & FAQ experience tailored separately for
 * Faculty and Student. Tapping any question elevates it into a soft user bubble
 * and streams CLOY's answer word-by-word beside a glowing pulsing dot cursor —
 * 100% offline with zero network calls.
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

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable thinkRunnable;
    private Runnable streamRunnable;
    private View activeBadge;
    private ObjectAnimator dotPulseAnim;

    private ScrollView faqScroll;
    private LinearLayout chatStage;
    private LinearLayout listContainer;
    private List<FaqItem> allItems = new ArrayList<>();
    private int activeIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_faq);
        CloyTheme.applyWindowBackground(this, findViewById(R.id.faqRoot));

        boolean isFaculty = new Prefs(this).isFaculty();
        int accent = CloyTheme.accentColor(this);

        findViewById(R.id.btnFaqBack).setOnClickListener(v -> finish());
        TextView roleBadge = findViewById(R.id.tvFaqRoleBadge);
        TextView tvWrite = findViewById(R.id.tvFaqWriteAction);
        View onlineDot = findViewById(R.id.dotFaqOnline);
        LinearLayout starterSteps = findViewById(R.id.faqStarterSteps);
        faqScroll = findViewById(R.id.faqScroll);
        chatStage = findViewById(R.id.faqChatStage);
        listContainer = findViewById(R.id.faqListContainer);

        roleBadge.setText(isFaculty ? "Faculty" : "Student");
        roleBadge.setTextColor(accent);
        tvWrite.setTextColor(accent);

        GradientDrawable dotGd = new GradientDrawable();
        dotGd.setShape(GradientDrawable.OVAL);
        dotGd.setColor(CloyTheme.isSunset(this)
                ? Color.parseColor("#FB923C")
                : Color.parseColor("#2DD4BF"));
        onlineDot.setBackground(dotGd);

        if (isFaculty) {
            allItems = buildFacultyFaqs();
            bindStarterChips(starterSteps, new String[]{
                    "1 · Upload sheet",
                    "2 · 10m–3hr alert",
                    "3 · Attendance"
            });
        } else {
            allItems = buildStudentFaqs();
            bindStarterChips(starterSteps, new String[]{
                    "1 · Snap SIS / QR",
                    "2 · Rename codes",
                    "3 · Bento button"
            });
        }

        findViewById(R.id.cardFaqFeedback).setOnClickListener(v -> openFeedbackEmail(isFaculty));

        renderQuestionList();
        showChatAnswer(allItems.get(activeIndex), true);
    }

    private void bindStarterChips(LinearLayout container, String[] steps) {
        container.removeAllViews();
        int textSec = ContextCompat.getColor(this, R.color.cloy_text_secondary);
        int borderCol = ContextCompat.getColor(this, R.color.cloy_border);
        int cardCol = ContextCompat.getColor(this, R.color.cloy_surface_solid);

        for (int i = 0; i < steps.length; i++) {
            TextView chip = new TextView(this);
            chip.setText(steps[i]);
            chip.setTextColor(textSec);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));

            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(999));
            gd.setColor(cardCol);
            gd.setStroke(dp(1), borderCol);
            chip.setBackground(gd);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(dp(7));
            chip.setLayoutParams(lp);
            container.addView(chip);
        }
    }

    private void renderQuestionList() {
        listContainer.removeAllViews();
        int textCol = ContextCompat.getColor(this, R.color.cloy_text);
        int textTert = ContextCompat.getColor(this, R.color.cloy_text_tertiary);
        int borderCol = ContextCompat.getColor(this, R.color.cloy_border);
        int solidCol = ContextCompat.getColor(this, R.color.cloy_surface_solid);
        int accentCol = CloyTheme.accentColor(this);
        int activeTint = Color.argb(
                isDarkMode() ? 46 : 22,
                Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol));
        int dotActiveCol = CloyTheme.isSunset(this)
                ? Color.parseColor("#FB923C")
                : Color.parseColor("#2DD4BF");

        for (int i = 0; i < allItems.size(); i++) {
            final int idx = i;
            FaqItem item = allItems.get(i);
            boolean active = (i == activeIndex);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(16));
            gd.setColor(active ? activeTint : solidCol);
            gd.setStroke(dp(1), active ? accentCol : borderCol);
            row.setBackground(gd);
            row.setPadding(dp(13), dp(12), dp(13), dp(12));
            row.setClickable(true);
            row.setFocusable(true);

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = dp(8);
            row.setLayoutParams(rlp);

            View dot = new View(this);
            GradientDrawable dgd = new GradientDrawable();
            dgd.setShape(GradientDrawable.OVAL);
            dgd.setColor(active ? dotActiveCol : textTert);
            dot.setBackground(dgd);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(7), dp(7));
            dlp.setMarginEnd(dp(10));
            row.addView(dot, dlp);

            TextView q = new TextView(this);
            q.setText(item.question);
            q.setTextColor(textCol);
            q.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            q.setTypeface(null, Typeface.BOLD);
            q.setLineSpacing(dp(1), 1f);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            qlp.setMarginEnd(dp(8));
            row.addView(q, qlp);

            TextView chev = new TextView(this);
            chev.setText("›");
            chev.setTextColor(active ? accentCol : textTert);
            chev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            chev.setAlpha(active ? 0.95f : 0.6f);
            row.addView(chev);

            row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                activeIndex = idx;
                renderQuestionList();
                showChatAnswer(item, true);
                if (faqScroll != null) {
                    faqScroll.post(() -> faqScroll.smoothScrollTo(0, 0));
                }
            });

            listContainer.addView(row);
        }
    }

    private void showChatAnswer(FaqItem item, boolean stream) {
        stopStream();
        chatStage.removeAllViews();

        int textCol = ContextCompat.getColor(this, R.color.cloy_text);
        int textTert = ContextCompat.getColor(this, R.color.cloy_text_tertiary);
        int accentCol = CloyTheme.accentColor(this);
        boolean dark = isDarkMode();

        // 1. Right-aligned soft user question bubble
        LinearLayout userRow = new LinearLayout(this);
        userRow.setOrientation(LinearLayout.HORIZONTAL);
        userRow.setGravity(Gravity.END);
        LinearLayout.LayoutParams urlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        urlp.bottomMargin = dp(12);
        userRow.setLayoutParams(urlp);

        TextView userBubble = new TextView(this);
        userBubble.setText(item.question);
        userBubble.setTextColor(textCol);
        userBubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        userBubble.setTypeface(null, Typeface.BOLD);
        userBubble.setLineSpacing(dp(1), 1.05f);
        userBubble.setMaxWidth(Math.round(getResources().getDisplayMetrics().widthPixels * 0.78f));
        userBubble.setPadding(dp(14), dp(10), dp(14), dp(10));

        GradientDrawable bubbleBg = new GradientDrawable();
        float r = dp(16);
        float rTail = dp(5);
        bubbleBg.setCornerRadii(new float[]{r, r, rTail, rTail, r, r, r, r});
        bubbleBg.setColor(Color.argb(
                dark ? 58 : 26,
                Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
        userBubble.setBackground(bubbleBg);
        userRow.addView(userBubble);

        userRow.setAlpha(0f);
        userRow.setTranslationY(dp(6));
        chatStage.addView(userRow);
        userRow.animate().alpha(1f).translationY(0f).setDuration(200L).start();

        // 2. Left-aligned CLOY glowing dot badge + streaming answer body
        LinearLayout botRow = new LinearLayout(this);
        botRow.setOrientation(LinearLayout.HORIZONTAL);
        botRow.setGravity(Gravity.TOP);

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable badgeBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                CloyTheme.isSunset(this)
                        ? new int[]{Color.parseColor("#FB923C"), Color.parseColor("#DB2777")}
                        : new int[]{Color.parseColor("#6366F1"), Color.parseColor("#14B8A6")});
        badgeBg.setShape(GradientDrawable.OVAL);
        badge.setBackground(badgeBg);

        View coreDot = new View(this);
        GradientDrawable coreBg = new GradientDrawable();
        coreBg.setShape(GradientDrawable.OVAL);
        coreBg.setColor(Color.WHITE);
        coreDot.setBackground(coreBg);
        badge.addView(coreDot, new FrameLayout.LayoutParams(dp(7), dp(7), Gravity.CENTER));

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(22), dp(22));
        blp.topMargin = dp(2);
        blp.setMarginEnd(dp(10));
        botRow.addView(badge, blp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Meta header: CATEGORY · Thinking… / Answering… / Answered offline · 0 KB
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView catTv = new TextView(this);
        catTv.setText(item.category.toUpperCase());
        catTv.setTextColor(accentCol);
        catTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        catTv.setTypeface(null, Typeface.BOLD);
        catTv.setLetterSpacing(0.08f);
        metaRow.addView(catTv);

        TextView statusTv = new TextView(this);
        statusTv.setText("  ·  Thinking…");
        statusTv.setTextColor(textTert);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        metaRow.addView(statusTv);

        body.addView(metaRow);

        // Answer text with live ChatGPT ● dot cursor
        TextView ansTv = new TextView(this);
        ansTv.setTextColor(textCol);
        ansTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        ansTv.setLineSpacing(dp(3), 1.12f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(5);
        body.addView(ansTv, alp);

        botRow.addView(body);
        botRow.setAlpha(0f);
        botRow.setTranslationY(dp(6));
        chatStage.addView(botRow);
        botRow.animate().alpha(1f).translationY(0f).setDuration(220L).start();

        // Tap the answer to replay the stream gently anytime
        botRow.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            showChatAnswer(item, true);
        });

        if (!stream) {
            ansTv.setText(item.answer);
            statusTv.setText("  ·  Instant offline");
            return;
        }

        // Start gentle pulsing animation on the glowing dot badge while thinking & streaming
        activeBadge = badge;
        dotPulseAnim = ObjectAnimator.ofPropertyValuesHolder(
                badge,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.90f, 1.14f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.90f, 1.14f));
        dotPulseAnim.setDuration(420L);
        dotPulseAnim.setRepeatMode(ValueAnimator.REVERSE);
        dotPulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        dotPulseAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        dotPulseAnim.start();

        // Thinking dot beat
        ansTv.setText(withCursorDot("", accentCol));
        final String[] words = item.answer.split(" ");
        final int[] wordIdx = {0};

        thinkRunnable = () -> {
            statusTv.setText("  ·  Answering…");
            streamRunnable = new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    wordIdx[0]++;
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k < wordIdx[0] && k < words.length; k++) {
                        if (k > 0) sb.append(' ');
                        sb.append(words[k]);
                    }
                    if (wordIdx[0] < words.length) {
                        ansTv.setText(withCursorDot(sb.toString(), accentCol));
                        handler.postDelayed(this, 46L);
                    } else {
                        ansTv.setText(item.answer);
                        statusTv.setText("  ·  Answered offline · 0 KB");
                        stopPulse();
                    }
                }
            };
            handler.post(streamRunnable);
        };
        handler.postDelayed(thinkRunnable, 260L);
    }

    private CharSequence withCursorDot(String text, int accentCol) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(text);
        if (!text.isEmpty()) ssb.append(" ");
        int start = ssb.length();
        ssb.append("●");
        ssb.setSpan(new ForegroundColorSpan(accentCol), start, ssb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ssb;
    }

    private void stopPulse() {
        if (dotPulseAnim != null) {
            dotPulseAnim.cancel();
            dotPulseAnim = null;
        }
        if (activeBadge != null) {
            activeBadge.setScaleX(1f);
            activeBadge.setScaleY(1f);
        }
    }

    private void stopStream() {
        if (thinkRunnable != null) {
            handler.removeCallbacks(thinkRunnable);
            thinkRunnable = null;
        }
        if (streamRunnable != null) {
            handler.removeCallbacks(streamRunnable);
            streamRunnable = null;
        }
        stopPulse();
    }

    @Override
    protected void onDestroy() {
        stopStream();
        super.onDestroy();
    }

    private List<FaqItem> buildStudentFaqs() {
        List<FaqItem> list = new ArrayList<>();
        list.add(new FaqItem("Rooms",
                "Why are some rooms missing or blank?",
                "SIS prints (0) or (1) when a room isn't set yet. Add your section's Excel sheet in slot 2, or tap Set venue once on Review — it fills every period of that course."));
        list.add(new FaqItem("Setup",
                "My friend already set it up — can I skip uploading?",
                "Yes, and it's faster. Tap the bento button → QR, scan their screen (or paste their code), and get the exact timetable in 1 second offline."));
        list.add(new FaqItem("Alerts",
                "Why didn't my class alert ring on time?",
                "Battery saver pauses background apps. Open Settings → Reminders → Battery → Unrestricted, allow On-time alerts, and tap Send test alert."));
        list.add(new FaqItem("Schedule",
                "A class was cancelled or Day Order changed — what now?",
                "Long-press a class card to skip just that session, mute today on Today, or open Calendar → Edit Day when the college swaps a Day Order."));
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
                "Tap the bento button → Attendance (or tap the whisper card during class). Mark only the absentees and save — everyone else stays Present."));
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

    private boolean isDarkMode() {
        return (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private int dp(int v) {
        return UiDialogs.dp(this, v);
    }
}
