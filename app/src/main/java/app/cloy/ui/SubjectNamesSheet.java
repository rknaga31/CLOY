package app.cloy.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.Spanned;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.ClassEntry;
import app.cloy.data.SubjectNamesPrefs;
import app.cloy.widget.CloyWidgetProvider;

/**
 * Clean optional sheet letting users add short subject names (max 25 chars) once per unique
 * course code. Shows clear short-form examples (DBMS, DSA, PQT) and a friendly inline reason
 * whenever someone hits the 25-character cap so cards and notifications always stay tidy.
 */
public final class SubjectNamesSheet {
    private SubjectNamesSheet() {}

    public static void show(Context ctx, List<ClassEntry> entries, boolean isPostImport, Runnable onDone) {
        List<String> codes = SubjectNamesPrefs.getUniqueCodes(entries);
        if (codes.isEmpty()) {
            if (isPostImport && onDone != null) onDone.run();
            else Toast.makeText(ctx, "Add your timetable first", Toast.LENGTH_SHORT).show();
            return;
        }

        // Count total slots & whether Lab/Skill variants are merged under each unique base code
        Map<String, Integer> slotCounts = new LinkedHashMap<>();
        Map<String, Boolean> hasLabVariant = new LinkedHashMap<>();
        Map<String, String> existingHint = new LinkedHashMap<>();
        for (String c : codes) {
            slotCounts.put(c, 0);
            hasLabVariant.put(c, false);
            existingHint.put(c, SubjectNamesPrefs.get(ctx, c));
        }
        for (ClassEntry e : entries) {
            if (e == null) continue;
            String k = SubjectNamesPrefs.normalizeKey(e.getCourseKey());
            Integer prev = slotCounts.get(k);
            if (prev != null) {
                slotCounts.put(k, prev + 1);
                if (e.isLab || (e.courseCode != null && e.courseCode.toUpperCase().contains("LAB"))) {
                    hasLabVariant.put(k, true);
                }
                if (existingHint.get(k) == null || existingHint.get(k).isEmpty()) {
                    String legacy = SubjectNamesPrefs.get(ctx, e.getCourseKey());
                    if (!legacy.isEmpty()) existingHint.put(k, legacy);
                }
            }
        }

        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_quick_guide_sheet);
        root.setPadding(dp(ctx, 18), dp(ctx, 10), dp(ctx, 18), dp(ctx, 20));

        // Drag handle
        View handle = new View(ctx);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(ctx, 14);
        handle.setLayoutParams(hlp);
        handle.setBackgroundColor(ContextCompat.getColor(ctx, R.color.cloy_border_strong));
        root.addView(handle);

        // Top row: Optional pill + Skip for now
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(ctx);
        badge.setText(isPostImport ? "OPTIONAL STEP" : "SHORT NAMES");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setLetterSpacing(0.10f);
        badge.setTextColor(CloyTheme.accentColor(ctx));
        badge.setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4));
        badge.setBackground(CloyTheme.makeSoftPill(ctx, 999f));
        topRow.addView(badge);

        View topSpacer = new View(ctx);
        topRow.addView(topSpacer, new LinearLayout.LayoutParams(0, 0, 1f));

        TextView btnSkip = new TextView(ctx);
        btnSkip.setText(isPostImport ? "Skip for now" : "Close");
        btnSkip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnSkip.setTypeface(null, Typeface.BOLD);
        btnSkip.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_secondary));
        btnSkip.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        btnSkip.setClickable(true);
        btnSkip.setFocusable(true);
        topRow.addView(btnSkip);
        root.addView(topRow);

        // Title & clear beginner-friendly instruction
        TextView title = new TextView(ctx);
        title.setText("Add short subject names?");
        title.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(ctx, 10);
        root.addView(title, tlp);

        TextView desc = new TextView(ctx);
        desc.setText("Use short names (max 25 chars) instead of full titles so class cards and notifications stay neat and easy to read in one glance.");
        desc.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_secondary));
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        desc.setLineSpacing(dp(ctx, 2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(ctx, 4);
        root.addView(desc, dlp);

        // Concrete examples box (DBMS / DSA / PQT)
        LinearLayout exBox = new LinearLayout(ctx);
        exBox.setOrientation(LinearLayout.VERTICAL);
        exBox.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        GradientDrawable exBg = new GradientDrawable();
        exBg.setCornerRadius(dp(ctx, 12));
        exBg.setColor(CloyTheme.accentSoftColor(ctx));
        exBox.setBackground(exBg);
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exLp.topMargin = dp(ctx, 10);
        exLp.bottomMargin = dp(ctx, 12);

        TextView exLabel = new TextView(ctx);
        exLabel.setText("Examples of good short names:");
        exLabel.setTextColor(CloyTheme.accentColor(ctx));
        exLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        exLabel.setTypeface(null, Typeface.BOLD);
        exBox.addView(exLabel);

        TextView exBody = new TextView(ctx);
        exBody.setText("DBMS (Database Management) · DSA (Data Structures) · PQT (Probability & Queuing)");
        exBody.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
        exBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        LinearLayout.LayoutParams eblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eblp.topMargin = dp(ctx, 2);
        exBox.addView(exBody, eblp);
        root.addView(exBox, exLp);

        // Scrollable list of unique course codes
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);

        int maxScrollPx = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.44f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.weight = 1f;
        root.addView(scroll, slp);

        Map<String, EditText> inputs = new LinkedHashMap<>();
        String[] sampleHints = {"e.g. DBMS", "e.g. DSA", "e.g. PQT", "e.g. OS", "e.g. Networks"};
        for (int i = 0; i < codes.size(); i++) {
            String code = codes.get(i);
            String existing = existingHint.get(code) == null ? "" : existingHint.get(code);
            int count = slotCounts.get(code) == null ? 0 : slotCounts.get(code);
            boolean mergedLab = Boolean.TRUE.equals(hasLabVariant.get(code));

            LinearLayout rowCard = new LinearLayout(ctx);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setBackgroundResource(R.drawable.bg_card);
            rowCard.setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11));
            LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rclp.bottomMargin = dp(ctx, 9);

            LinearLayout head = new LinearLayout(ctx);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvCode = new TextView(ctx);
            tvCode.setText(code);
            tvCode.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
            tvCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tvCode.setTypeface(null, Typeface.BOLD);
            head.addView(tvCode);

            TextView tvMeta = new TextView(ctx);
            tvMeta.setText("  ·  " + count + (count == 1 ? " slot" : " slots") + (mergedLab ? " · incl. Lab" : ""));
            tvMeta.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
            tvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            head.addView(tvMeta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvCounter = new TextView(ctx);
            tvCounter.setText(existing.length() + "/" + SubjectNamesPrefs.MAX_LEN);
            tvCounter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tvCounter.setTypeface(null, Typeface.BOLD);
            tvCounter.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
            head.addView(tvCounter);
            rowCard.addView(head);

            TextView tvReason = new TextView(ctx);
            tvReason.setText("Keep it short (max 25 chars) — try a short form like DBMS, DSA, or PQT so cards & alerts stay clean.");
            tvReason.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_warn_text));
            tvReason.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tvReason.setVisibility(View.GONE);
            LinearLayout.LayoutParams rnlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rnlp.topMargin = dp(ctx, 5);

            EditText et = new EditText(ctx);
            et.setSingleLine(true);
            et.setHint(sampleHints[i % sampleHints.length] + " (optional)");
            et.setText(existing);
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            et.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
            et.setHintTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
            et.setBackgroundResource(R.drawable.bg_input);
            et.setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9));

            // Hard 25-char cap + instant friendly reason message when limit is exceeded
            InputFilter limitWithNotice = (CharSequence src, int start, int end, Spanned dest, int dstart, int dend) -> {
                int keep = SubjectNamesPrefs.MAX_LEN - (dest.length() - (dend - dstart));
                if (keep <= 0) {
                    tvReason.setVisibility(View.VISIBLE);
                    return "";
                } else if (keep >= end - start) {
                    return null;
                } else {
                    tvReason.setVisibility(View.VISIBLE);
                    keep += start;
                    if (Character.isHighSurrogate(src.charAt(keep - 1))) {
                        --keep;
                        if (keep == start) return "";
                    }
                    return src.subSequence(start, keep);
                }
            };
            et.setFilters(new InputFilter[]{limitWithNotice});
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    int n = s == null ? 0 : s.length();
                    tvCounter.setText(n + "/" + SubjectNamesPrefs.MAX_LEN);
                    if (n >= SubjectNamesPrefs.MAX_LEN) {
                        tvCounter.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_warn_text));
                        tvReason.setVisibility(View.VISIBLE);
                    } else {
                        tvCounter.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
                        tvReason.setVisibility(View.GONE);
                    }
                }
            });

            LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            etlp.topMargin = dp(ctx, 7);
            rowCard.addView(et, etlp);
            rowCard.addView(tvReason, rnlp);

            inputs.put(code, et);
            list.addView(rowCard, rclp);
        }

        // Constrain scroll height gently if many subjects
        if (codes.size() >= 5) {
            scroll.getLayoutParams().height = maxScrollPx;
        }

        // Primary Save button
        MaterialButton btnSave = new MaterialButton(ctx);
        btnSave.setText(isPostImport ? "Save Short Names & Continue" : "Save Short Names");
        btnSave.setAllCaps(false);
        btnSave.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnSave.setTypeface(null, Typeface.BOLD);
        btnSave.setCornerRadius(dp(ctx, 14));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 48));
        blp.topMargin = dp(ctx, 12);
        root.addView(btnSave, blp);

        TextView footNote = new TextView(ctx);
        footNote.setText("You can edit these anytime in Settings → Timetable → Short subject names.");
        footNote.setGravity(Gravity.CENTER);
        footNote.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
        footNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(ctx, 6);
        root.addView(footNote, flp);

        boolean[] doneCalled = {false};
        Runnable finishOnce = () -> {
            if (doneCalled[0]) return;
            doneCalled[0] = true;
            if (onDone != null) onDone.run();
        };

        btnSkip.setOnClickListener(v -> {
            dialog.dismiss();
            finishOnce.run();
        });

        btnSave.setOnClickListener(v -> {
            for (Map.Entry<String, EditText> en : inputs.entrySet()) {
                SubjectNamesPrefs.set(ctx, en.getKey(), en.getValue().getText().toString());
            }
            AlarmScheduler.rescheduleAll(ctx);
            CloyWidgetProvider.updateAll(ctx);
            Toast.makeText(ctx, "Short names saved", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            finishOnce.run();
        });

        dialog.setOnCancelListener(d -> finishOnce.run());
        dialog.setContentView(root);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }

    private static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
