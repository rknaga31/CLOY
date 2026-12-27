package app.cloy.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.util.TimeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class ReviewActivity extends AppCompatActivity {
    private final List<ClassEntry> entries = new ArrayList<>();
    private int selectedDay = 1;

    private TextView chipTotal, chipMissing, tvMissingTitle, tvEmptyDay, tvMismatchSub;
    private LinearLayout dayTabRow, missingBanner, mismatchBanner, listContainer;

    @SuppressWarnings("unchecked")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_review);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

        Object extra = getIntent().getSerializableExtra("entries");
        if (extra instanceof List<?>) {
            entries.addAll((List<ClassEntry>) extra);
        }

        chipTotal = findViewById(R.id.chipTotal);
        chipMissing = findViewById(R.id.chipMissing);
        tvMissingTitle = findViewById(R.id.tvMissingTitle);
        tvEmptyDay = findViewById(R.id.tvEmptyDay);
        dayTabRow = findViewById(R.id.dayTabRow);
        missingBanner = findViewById(R.id.missingBanner);
        mismatchBanner = findViewById(R.id.mismatchBanner);
        tvMismatchSub = findViewById(R.id.tvMismatchSub);
        listContainer = findViewById(R.id.listContainer);

        boolean mismatch = getIntent().getBooleanExtra("mismatch", false);
        int overlapPct = getIntent().getIntExtra("overlap_pct", 100);
        if (mismatch) {
            mismatchBanner.setVisibility(View.VISIBLE);
            tvMismatchSub.setText("Only " + overlapPct + "% of slots matched your SIS Portal, so we kept your Portal classes only. Re-upload the right Excel sheet to fill room numbers.");
            findViewById(R.id.btnReuploadImage2).setOnClickListener(v -> finish());
            findViewById(R.id.btnContinuePortalOnly).setOnClickListener(v -> mismatchBanner.setVisibility(View.GONE));
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddClass).setOnClickListener(v ->
                UiDialogs.showEditClassDialog(this, null, selectedDay, newEntry -> {
                    entries.add(newEntry);
                    selectedDay = newEntry.dayOrder;
                    render();
                }, null));

        findViewById(R.id.btnSaveOffline).setOnClickListener(v -> {
            if (entries.isEmpty()) {
                Toast.makeText(this, "Add at least one class first", Toast.LENGTH_SHORT).show();
                return;
            }
            int existing = CloyDbHelper.get(this).getTotalClassCount();
            UiDialogs.confirmReplaceIfNeeded(this, existing, entries.size(), () -> {
                CloyDbHelper.get(this).replaceAllClasses(entries);
                AlarmScheduler.rescheduleAll(this);
                CloyWidgetProvider.updateAll(this);
                Toast.makeText(this, "Saved offline · Reminders scheduled", Toast.LENGTH_SHORT).show();
                CosmicBurstView.queueCelebration();
                Runnable goHome = () -> {
                    Intent intent = new Intent(this, MainActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                };
                SubjectNamesSheet.show(this, entries, true, goHome);
            });
        });

        render();

        // Notify student clearly if any SIS course still needs a venue detail after Excel mapping
        if (!new app.cloy.data.Prefs(this).isFaculty()) {
            int missingCount = 0;
            Map<String, Boolean> seen = new LinkedHashMap<>();
            for (ClassEntry e : entries) {
                if (e.isMissingRoom()) {
                    String k = e.getCourseKey();
                    if (!seen.containsKey(k)) {
                        seen.put(k, true);
                        missingCount++;
                    }
                }
            }
            if (missingCount > 0) {
                Toast.makeText(this,
                        "Set venue details for " + missingCount + (missingCount == 1 ? " course" : " courses") + " not found in Excel",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void render() {
        // Day tabs
        dayTabRow.removeAllViews();
        for (int d = 1; d <= 5; d++) {
            final int day = d;
            TextView tab = new TextView(this);
            tab.setText("DO " + d);
            tab.setTextSize(12);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, UiDialogs.dp(this, 8), 0, UiDialogs.dp(this, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(d == 1 ? 0 : UiDialogs.dp(this, 4), 0, d == 5 ? 0 : UiDialogs.dp(this, 4), 0);
            tab.setLayoutParams(lp);
            if (d == selectedDay) {
                tab.setBackgroundResource(R.drawable.bg_brand_icon);
                tab.setTextColor(ContextCompat.getColor(this, R.color.cloy_accent_text));
                tab.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tab.setBackgroundResource(R.drawable.bg_card);
                tab.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_secondary));
            }
            tab.setOnClickListener(v -> {
                selectedDay = day;
                render();
            });
            dayTabRow.addView(tab);
        }

        // Missing rooms summary
        Map<String, ClassEntry> missing = new LinkedHashMap<>();
        for (ClassEntry e : entries) {
            if (e.isMissingRoom()) {
                String k = e.getCourseKey();
                if (!missing.containsKey(k)) missing.put(k, e);
            }
        }

        boolean exactSis = getIntent().getBooleanExtra("exact_sis", false);
        chipTotal.setText(entries.size() + (entries.size() == 1 ? " period" : " periods")
                + (exactSis ? " · From SIS" : ""));
        if (missing.isEmpty()) {
            chipMissing.setText("All rooms set");
            chipMissing.setBackgroundResource(R.drawable.bg_pill_ok);
            chipMissing.setTextColor(ContextCompat.getColor(this, R.color.cloy_ok_text));
            missingBanner.setVisibility(View.GONE);
        } else {
            int count = missing.size();
            chipMissing.setText(count + (count == 1 ? " room missing" : " rooms missing"));
            chipMissing.setBackgroundResource(R.drawable.bg_warn_card);
            chipMissing.setTextColor(ContextCompat.getColor(this, R.color.cloy_warn_text));

            Map.Entry<String, ClassEntry> first = missing.entrySet().iterator().next();
            String label = first.getValue().courseCode.isEmpty()
                    ? first.getValue().getDisplayTitle()
                    : first.getValue().courseCode;
            tvMissingTitle.setText("Set venue for " + label);
            missingBanner.setVisibility(View.VISIBLE);
            findViewById(R.id.btnSetMissingRoom).setOnClickListener(v ->
                    UiDialogs.showSetRoomDialog(this, label, room -> {
                        String key = first.getKey();
                        for (ClassEntry e : entries) {
                            if (e.getCourseKey().equals(key)) e.room = room;
                        }
                        render();
                    }));
        }

        // Filter and group for selected day
        List<ClassEntry> dayRaw = new ArrayList<>();
        for (ClassEntry e : entries) {
            if (e.dayOrder == selectedDay) dayRaw.add(e);
        }
        Collections.sort(dayRaw, Comparator.comparingInt(a -> a.startMin));
        List<ClassEntry> grouped = CloyDbHelper.groupConsecutive(dayRaw);

        listContainer.removeAllViews();
        if (grouped.isEmpty()) {
            tvEmptyDay.setVisibility(View.VISIBLE);
        } else {
            tvEmptyDay.setVisibility(View.GONE);
            LayoutInflater inflater = LayoutInflater.from(this);
            for (ClassEntry e : grouped) {
                View card = inflater.inflate(R.layout.item_class_card, listContainer, false);
                bindCard(card, e);
                card.setOnClickListener(v -> {
                    // Find raw entry matching start time to edit
                    ClassEntry rawTarget = e;
                    for (ClassEntry r : entries) {
                        if (r.dayOrder == e.dayOrder && r.startMin == e.startMin && r.getCourseKey().equals(e.getCourseKey())) {
                            rawTarget = r;
                            break;
                        }
                    }
                    final int origDay = e.dayOrder;
                    final int origStart = e.startMin;
                    final int origEnd = e.endMin;
                    final String origKey = e.getCourseKey();
                    final String origFac = e.faculty;
                    ClassEntry finalTarget = rawTarget;
                    UiDialogs.showEditClassDialog(this, finalTarget, selectedDay,
                            updated -> {
                                // Remove other raw rows that were merged into this same block before edit
                                List<ClassEntry> toRemove = new ArrayList<>();
                                for (ClassEntry r : entries) {
                                    if (r != updated && CloyDbHelper.isSameBlockMember(r, origDay, origStart, origEnd, origKey, origFac)) {
                                        toRemove.add(r);
                                    }
                                }
                                entries.removeAll(toRemove);
                                boolean fac = new app.cloy.data.Prefs(this).isFaculty();
                                String key = updated.getCourseKey();
                                for (ClassEntry r : entries) {
                                    if (!r.getCourseKey().equals(key)) continue;
                                    if (!updated.title.isEmpty() && r.title.isEmpty()) {
                                        r.title = updated.title;
                                    }
                                    if (!updated.isMissingRoom() && (!fac || r.faculty.equalsIgnoreCase(updated.faculty)) && r.isMissingRoom()) {
                                        r.room = updated.room;
                                    }
                                }
                                render();
                            },
                            deleted -> {
                                List<ClassEntry> toRemove = new ArrayList<>();
                                for (ClassEntry r : entries) {
                                    if (CloyDbHelper.isSameBlockMember(r, origDay, origStart, origEnd, origKey, origFac)) {
                                        toRemove.add(r);
                                    }
                                }
                                entries.removeAll(toRemove);
                                render();
                            });
                });
                listContainer.addView(card);
            }
        }
    }

    private void bindCard(View card, ClassEntry e) {
        try {
            card.findViewById(R.id.colorStripe).setBackgroundColor(Color.parseColor(e.colorHex));
        } catch (Exception ignored) {}
        ((TextView) card.findViewById(R.id.tvStartTime)).setText(TimeUtil.format12(e.startMin));
        ((TextView) card.findViewById(R.id.tvEndTime)).setText(TimeUtil.format12(e.endMin));
        ((TextView) card.findViewById(R.id.tvClassTitle)).setText(e.getDisplayTitle());

        TextView sectionTv = card.findViewById(R.id.tvClassSection);
        boolean isFaculty = new app.cloy.data.Prefs(this).isFaculty();
        if (isFaculty && e.faculty != null && !e.faculty.trim().isEmpty()) {
            sectionTv.setText(e.faculty.trim());
            sectionTv.setVisibility(View.VISIBLE);
        } else {
            sectionTv.setVisibility(View.GONE);
        }

        TextView roomPill = card.findViewById(R.id.tvRoomPill);
        if (e.isMissingRoom()) {
            roomPill.setText("Set venue");
            roomPill.setBackgroundResource(R.drawable.bg_warn_card);
            roomPill.setTextColor(ContextCompat.getColor(this, R.color.cloy_warn_text));
        } else {
            roomPill.setText(e.room);
            roomPill.setBackgroundResource(R.drawable.bg_pill_muted);
            roomPill.setTextColor(ContextCompat.getColor(this, R.color.cloy_text));
        }
    }
}
