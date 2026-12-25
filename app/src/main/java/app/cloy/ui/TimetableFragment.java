package app.cloy.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.List;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.util.TimeUtil;

public class TimetableFragment extends Fragment {
    private int selectedDay = 1;
    private LinearLayout dayTabRow, timetableList, missingBanner;
    private TextView tvTtMissing, tvEmptyTimetable;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_timetable, container, false);
        dayTabRow = v.findViewById(R.id.dayTabRow);
        timetableList = v.findViewById(R.id.timetableList);
        missingBanner = v.findViewById(R.id.ttMissingBanner);
        tvTtMissing = v.findViewById(R.id.tvTtMissing);
        tvEmptyTimetable = v.findViewById(R.id.tvEmptyTimetable);

        CalendarDay today = CloyDbHelper.get(requireContext()).getCalendarDay(TimeUtil.todayIso());
        if (today != null) selectedDay = today.dayOrder;

        v.findViewById(R.id.btnShareCode).setOnClickListener(x ->
                UiDialogs.showShareExportDialog(requireContext(), CloyDbHelper.get(requireContext()).getAllClasses()));
        v.findViewById(R.id.btnImportImages).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.btnAddSlot).setOnClickListener(x ->
                UiDialogs.showEditClassDialog(requireContext(), null, selectedDay, entry -> {
                    CloyDbHelper.get(requireContext()).insertClass(entry);
                    AlarmScheduler.rescheduleAll(requireContext());
                    selectedDay = entry.dayOrder;
                    render();
                }, null));

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (!isAdded()) return;
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        dayTabRow.removeAllViews();
        for (int d = 1; d <= 5; d++) {
            final int day = d;
            TextView tab = new TextView(requireContext());
            tab.setText("DO " + d);
            tab.setTextSize(12);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, UiDialogs.dp(requireContext(), 8), 0, UiDialogs.dp(requireContext(), 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(d == 1 ? 0 : UiDialogs.dp(requireContext(), 4), 0, d == 5 ? 0 : UiDialogs.dp(requireContext(), 4), 0);
            tab.setLayoutParams(lp);
            if (d == selectedDay) {
                tab.setBackgroundResource(R.drawable.bg_brand_icon);
                tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent_text));
                tab.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tab.setBackgroundResource(R.drawable.bg_card);
                tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
            }
            tab.setOnClickListener(v -> {
                selectedDay = day;
                render();
            });
            dayTabRow.addView(tab);
        }

        // Missing rooms banner
        Map<String, ClassEntry> missing = db.getMissingRoomCourses();
        if (missing.isEmpty()) {
            missingBanner.setVisibility(View.GONE);
        } else {
            Map.Entry<String, ClassEntry> first = missing.entrySet().iterator().next();
            String label = first.getValue().courseCode.isEmpty()
                    ? first.getValue().getDisplayTitle()
                    : first.getValue().courseCode;
            tvTtMissing.setText("Room missing for " + label);
            missingBanner.setVisibility(View.VISIBLE);
            requireView().findViewById(R.id.btnTtSetRoom).setOnClickListener(v ->
                    UiDialogs.showSetRoomDialog(requireContext(), label, room -> {
                        db.applyRoomToCourse(first.getKey(), room);
                        AlarmScheduler.rescheduleAll(requireContext());
                        render();
                    }));
        }

        List<ClassEntry> list = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(selectedDay));
        timetableList.removeAllViews();
        if (list.isEmpty()) {
            tvEmptyTimetable.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyTimetable.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (ClassEntry e : list) {
            View card = inflater.inflate(R.layout.item_class_card, timetableList, false);
            try {
                card.findViewById(R.id.colorStripe).setBackgroundColor(Color.parseColor(e.colorHex));
            } catch (Exception ignored) {}
            ((TextView) card.findViewById(R.id.tvStartTime)).setText(TimeUtil.format12(e.startMin));
            ((TextView) card.findViewById(R.id.tvEndTime)).setText(TimeUtil.format12(e.endMin));
            ((TextView) card.findViewById(R.id.tvClassTitle)).setText(e.getDisplayTitle());

            TextView sectionTv = card.findViewById(R.id.tvClassSection);
            boolean isFaculty = new app.cloy.data.Prefs(requireContext()).isFaculty();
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
                roomPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_warn_text));
            } else {
                roomPill.setText(e.room);
                roomPill.setBackgroundResource(R.drawable.bg_pill_muted);
                roomPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
            }

            card.setOnClickListener(v ->
                    UiDialogs.showEditClassDialog(requireContext(), e, selectedDay,
                            updated -> {
                                db.updateClass(updated);
                                boolean fac = new app.cloy.data.Prefs(requireContext()).isFaculty();
                                for (ClassEntry r : db.getAllClasses()) {
                                    boolean sameCode = r.getCourseKey().equals(updated.getCourseKey());
                                    if (!sameCode) continue;
                                    boolean changed = false;
                                    if (!updated.title.isEmpty() && r.title.isEmpty()) {
                                        r.title = updated.title;
                                        changed = true;
                                    }
                                    if (!updated.isMissingRoom() && (!fac || r.faculty.equalsIgnoreCase(updated.faculty)) && r.isMissingRoom()) {
                                        r.room = updated.room;
                                        changed = true;
                                    }
                                    if (changed) db.updateClass(r);
                                }
                                AlarmScheduler.rescheduleAll(requireContext());
                                render();
                            },
                            deleted -> {
                                db.deleteClass(deleted.id);
                                AlarmScheduler.rescheduleAll(requireContext());
                                render();
                            }));
            timetableList.addView(card);
        }
    }
}
