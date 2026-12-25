package app.cloy.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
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

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.util.TimeUtil;

public class TodayFragment extends Fragment {
    private TextView tvGreeting, tvTodayDate, badgeDayOrder;
    private TextView tvHeroLabel, tvHeroTitle, tvHeroRoom, tvHeroSub, tvScheduleHeading, tvClassCount;
    private LinearLayout heroRoomChip, heroEmptyActions, todayListContainer;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_today, container, false);
        tvGreeting = v.findViewById(R.id.tvGreeting);
        tvTodayDate = v.findViewById(R.id.tvTodayDate);
        badgeDayOrder = v.findViewById(R.id.badgeDayOrder);
        tvHeroLabel = v.findViewById(R.id.tvHeroLabel);
        tvHeroTitle = v.findViewById(R.id.tvHeroTitle);
        tvHeroRoom = v.findViewById(R.id.tvHeroRoom);
        tvHeroSub = v.findViewById(R.id.tvHeroSub);
        heroRoomChip = v.findViewById(R.id.heroRoomChip);
        heroEmptyActions = v.findViewById(R.id.heroEmptyActions);
        tvScheduleHeading = v.findViewById(R.id.tvScheduleHeading);
        tvClassCount = v.findViewById(R.id.tvClassCount);
        todayListContainer = v.findViewById(R.id.todayListContainer);

        v.findViewById(R.id.btnShareApp).setOnClickListener(x ->
                UiDialogs.shareApp(requireContext()));
        v.findViewById(R.id.btnUploadNow).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.btnAddNow).setOnClickListener(x ->
                UiDialogs.showEditClassDialog(requireContext(), null, 1, entry -> {
                    CloyDbHelper.get(requireContext()).insertClass(entry);
                    AlarmScheduler.rescheduleAll(requireContext());
                    refresh();
                }, null));

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!isAdded()) return;
        Prefs prefs = new Prefs(requireContext());
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        // Time-aware personal greeting refreshed every time user opens Today
        tvGreeting.setText(GreetingUtil.formatGreeting(prefs.getUserName(), prefs.getGreetingStyle()));
        tvTodayDate.setText(TimeUtil.displayHeaderDate() + " · Offline ready");

        String todayIso = TimeUtil.todayIso();
        CalendarDay todayCal = db.getCalendarDay(todayIso);
        int totalSaved = db.getTotalClassCount();

        todayListContainer.removeAllViews();

        if (totalSaved == 0) {
            badgeDayOrder.setText(todayCal == null ? "Holiday" : "DO " + todayCal.dayOrder);
            tvHeroLabel.setText("GET STARTED");
            tvHeroTitle.setText("Your timetable is empty");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText("Upload your timetable screenshots or add classes manually to turn on offline reminders.");
            heroEmptyActions.setVisibility(View.VISIBLE);
            tvScheduleHeading.setText("Today's Schedule");
            tvClassCount.setText("");
            return;
        }

        heroEmptyActions.setVisibility(View.GONE);

        if (todayCal == null) {
            badgeDayOrder.setText("Holiday");
            CalendarDay nextDay = db.getNextWorkingDayAfter(todayIso);
            tvHeroLabel.setText("TODAY");
            tvHeroTitle.setText("No classes today");
            heroRoomChip.setVisibility(View.GONE);
            if (nextDay != null) {
                tvHeroSub.setText("Next working day: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")");
                List<ClassEntry> nextClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(nextDay.dayOrder));
                tvScheduleHeading.setText("Up next · " + TimeUtil.formatFriendlyDate(nextDay.dateIso));
                tvClassCount.setText(nextClasses.size() + (nextClasses.size() == 1 ? " class" : " classes"));
                renderClassList(nextClasses, -1, false);
            } else {
                tvHeroSub.setText("No upcoming working day found in Calendar.");
                tvScheduleHeading.setText("Schedule");
                tvClassCount.setText("");
            }
            return;
        }

        badgeDayOrder.setText("DO " + todayCal.dayOrder);
        List<ClassEntry> todayClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(todayCal.dayOrder));
        int nowMin = TimeUtil.nowMinutes();

        tvScheduleHeading.setText("Today's Schedule");
        tvClassCount.setText(todayClasses.size() + (todayClasses.size() == 1 ? " class" : " classes"));

        ClassEntry ongoing = null;
        ClassEntry upcoming = null;
        for (ClassEntry c : todayClasses) {
            if (nowMin >= c.startMin && nowMin < c.endMin) {
                ongoing = c;
                break;
            }
            if (c.startMin > nowMin && upcoming == null) {
                upcoming = c;
            }
        }

        if (ongoing != null) {
            showHeroClass("ONGOING NOW", ongoing, "Ends at " + TimeUtil.format12(ongoing.endMin));
        } else if (upcoming != null) {
            showHeroClass("UP NEXT · " + TimeUtil.formatCountdown(upcoming.startMin - nowMin).toUpperCase(),
                    upcoming,
                    TimeUtil.format12(upcoming.startMin) + " – " + TimeUtil.format12(upcoming.endMin));
        } else {
            tvHeroLabel.setText("ALL DONE");
            tvHeroTitle.setText(todayClasses.isEmpty() ? "Free day today" : "Classes finished for today");
            heroRoomChip.setVisibility(View.GONE);
            CalendarDay nextDay = db.getNextWorkingDayAfter(todayIso);
            tvHeroSub.setText(nextDay != null
                    ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")"
                    : "Enjoy the rest of your day.");
        }

        renderClassList(todayClasses, nowMin, true);
    }

    private void showHeroClass(String label, ClassEntry e, String timeInfo) {
        tvHeroLabel.setText(label);
        tvHeroTitle.setText(e.getDisplayTitle());
        heroRoomChip.setVisibility(View.VISIBLE);
        tvHeroRoom.setText(e.isMissingRoom() ? "Set venue" : e.room);
        boolean isFaculty = new Prefs(requireContext()).isFaculty();
        String sub = (isFaculty && e.faculty != null && !e.faculty.trim().isEmpty())
                ? timeInfo + " · " + e.faculty.trim()
                : timeInfo;
        tvHeroSub.setText(sub);
    }

    private void renderClassList(List<ClassEntry> list, int nowMin, boolean dimPast) {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (ClassEntry e : list) {
            View card = inflater.inflate(R.layout.item_class_card, todayListContainer, false);
            try {
                card.findViewById(R.id.colorStripe).setBackgroundColor(Color.parseColor(e.colorHex));
            } catch (Exception ignored) {}
            ((TextView) card.findViewById(R.id.tvStartTime)).setText(TimeUtil.format12(e.startMin));
            ((TextView) card.findViewById(R.id.tvEndTime)).setText(TimeUtil.format12(e.endMin));

            ((TextView) card.findViewById(R.id.tvClassTitle)).setText(e.getDisplayTitle());

            TextView sectionTv = card.findViewById(R.id.tvClassSection);
            boolean isFaculty = new Prefs(requireContext()).isFaculty();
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

            if (dimPast && nowMin >= e.endMin) {
                card.setAlpha(0.55f);
            }

            card.setOnClickListener(v -> {
                if (e.isMissingRoom()) {
                    String label = e.courseCode.isEmpty() ? e.getDisplayTitle() : e.courseCode;
                    UiDialogs.showSetRoomDialog(requireContext(), label, room -> {
                        CloyDbHelper.get(requireContext()).applyRoomToCourse(e.getCourseKey(), room);
                        AlarmScheduler.rescheduleAll(requireContext());
                        refresh();
                    });
                } else {
                    UiDialogs.showEditClassDialog(requireContext(), e, e.dayOrder,
                            updated -> {
                                CloyDbHelper db = CloyDbHelper.get(requireContext());
                                db.updateClass(updated);
                                boolean fac = new Prefs(requireContext()).isFaculty();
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
                                refresh();
                            },
                            deleted -> {
                                CloyDbHelper.get(requireContext()).deleteClass(deleted.id);
                                AlarmScheduler.rescheduleAll(requireContext());
                                refresh();
                            });
                }
            });

            todayListContainer.addView(card);
        }
    }
}
