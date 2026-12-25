package app.cloy.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.List;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.CampusEvents;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.util.TimeUtil;

public class TodayFragment extends Fragment {
    private TextView tvGreeting, tvTodayDate, badgeDayOrder;
    private View dotDayOrder, heroStripe, dotHeadsUp;
    private LinearLayout pillDayOrderWrap, stripHeadsUp, stripExamPause, daySwitchRow;
    private TextView tvHeadsUp, btnExamPauseToggle, btnTabToday, btnTabNextDay, btnMuteToday;
    private TextView tvHeroLabel, tvHeroTitle, tvHeroRoom, tvHeroSub, tvScheduleHeading, tvClassCount;
    private LinearLayout heroRoomChip, heroEmptyActions, todayListContainer;
    private ProgressBar progressHero;
    private boolean viewingNextDay = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_today, container, false);
        tvGreeting = v.findViewById(R.id.tvGreeting);
        tvTodayDate = v.findViewById(R.id.tvTodayDate);
        badgeDayOrder = v.findViewById(R.id.badgeDayOrder);
        dotDayOrder = v.findViewById(R.id.dotDayOrder);
        pillDayOrderWrap = v.findViewById(R.id.pillDayOrderWrap);
        stripHeadsUp = v.findViewById(R.id.stripHeadsUp);
        dotHeadsUp = v.findViewById(R.id.dotHeadsUp);
        tvHeadsUp = v.findViewById(R.id.tvHeadsUp);
        stripExamPause = v.findViewById(R.id.stripExamPause);
        btnExamPauseToggle = v.findViewById(R.id.btnExamPauseToggle);
        daySwitchRow = v.findViewById(R.id.daySwitchRow);
        btnTabToday = v.findViewById(R.id.btnTabToday);
        btnTabNextDay = v.findViewById(R.id.btnTabNextDay);
        heroStripe = v.findViewById(R.id.heroStripe);
        tvHeroLabel = v.findViewById(R.id.tvHeroLabel);
        tvHeroTitle = v.findViewById(R.id.tvHeroTitle);
        tvHeroRoom = v.findViewById(R.id.tvHeroRoom);
        tvHeroSub = v.findViewById(R.id.tvHeroSub);
        btnMuteToday = v.findViewById(R.id.btnMuteToday);
        progressHero = v.findViewById(R.id.progressHero);
        heroRoomChip = v.findViewById(R.id.heroRoomChip);
        heroEmptyActions = v.findViewById(R.id.heroEmptyActions);
        tvScheduleHeading = v.findViewById(R.id.tvScheduleHeading);
        tvClassCount = v.findViewById(R.id.tvClassCount);
        todayListContainer = v.findViewById(R.id.todayListContainer);

        v.findViewById(R.id.btnQuickGuide).setOnClickListener(x ->
                UiDialogs.showQuickGuideSheet(requireContext()));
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

        btnTabToday.setOnClickListener(x -> {
            viewingNextDay = false;
            refresh();
        });
        btnTabNextDay.setOnClickListener(x -> {
            viewingNextDay = true;
            refresh();
        });
        btnExamPauseToggle.setOnClickListener(x -> {
            Prefs prefs = new Prefs(requireContext());
            boolean next = !prefs.isExamPauseEnabled();
            prefs.setExamPauseEnabled(next);
            AlarmScheduler.rescheduleAll(requireContext());
            Toast.makeText(requireContext(),
                    next ? "Class alerts paused during exams" : "Class alerts turned on",
                    Toast.LENGTH_SHORT).show();
            refresh();
        });
        btnMuteToday.setOnClickListener(x -> {
            Prefs prefs = new Prefs(requireContext());
            String todayIso = TimeUtil.todayIso();
            if (prefs.isDateMuted(todayIso)) {
                prefs.setMutedDateIso("");
                Toast.makeText(requireContext(), "Today's alerts unmuted", Toast.LENGTH_SHORT).show();
            } else {
                prefs.setMutedDateIso(todayIso);
                Toast.makeText(requireContext(), "Today's alerts muted", Toast.LENGTH_SHORT).show();
            }
            AlarmScheduler.rescheduleAll(requireContext());
            refresh();
        });
        stripHeadsUp.setOnClickListener(x -> {
            if (getActivity() != null) {
                BottomNavigationView nav = getActivity().findViewById(R.id.bottomNav);
                if (nav != null) nav.setSelectedItemId(R.id.nav_calendar);
            }
        });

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

        String todayIso = TimeUtil.todayIso();
        String eventGreeting = CampusEvents.greetingForDate(todayIso);
        if (eventGreeting != null) {
            tvGreeting.setText(eventGreeting);
        } else {
            tvGreeting.setText(GreetingUtil.formatGreeting(prefs.getUserName(), prefs.getGreetingStyle()));
        }

        CalendarDay todayCal = db.getCalendarDay(todayIso);
        CalendarDay nextDay = db.getNextWorkingDayAfter(todayIso);
        boolean isHolidayToday = (todayCal == null) || CampusEvents.isHoliday(todayIso);
        boolean isExamToday = CampusEvents.isExamDate(todayIso);
        boolean mutedToday = prefs.isDateMuted(todayIso);
        boolean pausedForExam = isExamToday && prefs.isExamPauseEnabled();
        int totalSaved = db.getTotalClassCount();

        todayListContainer.removeAllViews();
        progressHero.setVisibility(View.GONE);
        btnMuteToday.setVisibility(View.GONE);

        // Upcoming event / exam / deadline heads-up strip (hide if hero already displays today's holiday)
        CampusEvents.SoonEvent soon = CampusEvents.nextWithinDays(todayIso, 7);
        boolean suppressHeadsUp = (soon != null && soon.daysAway == 0 && soon.event.type == CampusEvents.Type.HOLIDAY);
        if (soon != null && !suppressHeadsUp) {
            stripHeadsUp.setVisibility(View.VISIBLE);
            String prefix = soon.daysAway == 0 ? "Today · "
                    : (soon.daysAway == 1 ? "Tomorrow · " : "In " + soon.daysAway + " days · ");
            tvHeadsUp.setText(prefix + soon.event.title);
            int bgCol = eventBgColor(soon.event.type);
            int textCol = eventTextColor(soon.event.type);
            int dotCol = eventDotColor(soon.event.type);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(UiDialogs.dp(requireContext(), 12));
            bg.setColor(bgCol);
            stripHeadsUp.setBackground(bg);
            tvHeadsUp.setTextColor(textCol);
            setCircleColor(dotHeadsUp, dotCol);
        } else {
            stripHeadsUp.setVisibility(View.GONE);
        }

        // Empty timetable state
        if (totalSaved == 0) {
            daySwitchRow.setVisibility(View.GONE);
            stripExamPause.setVisibility(View.GONE);
            tvTodayDate.setText(TimeUtil.displayHeaderDate() + " · Offline ready");
            styleDoPill(isHolidayToday ? "Holiday" : "DO " + todayCal.dayOrder,
                    isHolidayToday ? R.color.ev_holiday_bg : R.color.cloy_accent_soft,
                    isHolidayToday ? R.color.ev_holiday_text : R.color.cloy_accent,
                    isHolidayToday ? R.color.ev_holiday_dot : colorForDo(todayCal.dayOrder));
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            tvHeroLabel.setText("GET STARTED");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            tvHeroTitle.setText("Your timetable is empty");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText("Upload your timetable screenshots or add classes manually to turn on offline reminders.");
            heroEmptyActions.setVisibility(View.VISIBLE);
            tvScheduleHeading.setText("Today's Schedule");
            tvClassCount.setText("");
            return;
        }

        heroEmptyActions.setVisibility(View.GONE);

        // Today / Next Day switcher
        if (nextDay != null) {
            daySwitchRow.setVisibility(View.VISIBLE);
            styleTab(btnTabToday, !viewingNextDay);
            styleTab(btnTabNextDay, viewingNextDay);
            btnTabNextDay.setText("Next Day (DO " + nextDay.dayOrder + ")");
        } else {
            daySwitchRow.setVisibility(View.GONE);
            viewingNextDay = false;
        }

        // Exam-week quick toggle on Today
        if (isExamToday && !viewingNextDay) {
            stripExamPause.setVisibility(View.VISIBLE);
            boolean paused = prefs.isExamPauseEnabled();
            btnExamPauseToggle.setText(paused ? "Paused" : "On");
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(UiDialogs.dp(requireContext(), 8));
            pill.setColor(ContextCompat.getColor(requireContext(),
                    paused ? R.color.ev_exam_bg : R.color.cloy_accent_soft));
            btnExamPauseToggle.setBackground(pill);
            btnExamPauseToggle.setTextColor(ContextCompat.getColor(requireContext(),
                    paused ? R.color.ev_exam_text : R.color.cloy_accent));
        } else {
            stripExamPause.setVisibility(View.GONE);
        }

        // Next Day preview mode
        if (viewingNextDay && nextDay != null) {
            tvTodayDate.setText(TimeUtil.formatFriendlyDate(nextDay.dateIso) + " · Next working day");
            styleDoPill("DO " + nextDay.dayOrder, R.color.cloy_accent_soft, R.color.cloy_accent, colorForDo(nextDay.dayOrder));
            List<ClassEntry> nextClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(nextDay.dayOrder));
            setStripeColor(ContextCompat.getColor(requireContext(), colorForDo(nextDay.dayOrder)));
            if (!nextClasses.isEmpty()) {
                showHeroClass("FIRST CLASS", nextClasses.get(0),
                        TimeUtil.format12(nextClasses.get(0).startMin) + " – " + TimeUtil.format12(nextClasses.get(0).endMin),
                        R.color.cloy_accent);
            } else {
                tvHeroLabel.setText("NEXT WORKING DAY");
                tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
                tvHeroTitle.setText("Free day");
                heroRoomChip.setVisibility(View.GONE);
                tvHeroSub.setText("No classes saved for Day Order " + nextDay.dayOrder + ".");
            }
            tvScheduleHeading.setText("Next Day · DO " + nextDay.dayOrder);
            tvClassCount.setText(nextClasses.size() + (nextClasses.size() == 1 ? " class" : " classes"));
            renderClassList(nextClasses, -1, false, true);
            return;
        }

        // Today view
        tvTodayDate.setText(TimeUtil.displayHeaderDate() + " · Offline ready");

        if (isHolidayToday) {
            styleDoPill("Holiday", R.color.ev_holiday_bg, R.color.ev_holiday_text, R.color.ev_holiday_dot);
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.ev_holiday_dot));
            List<CampusEvents.CampusEvent> evs = CampusEvents.forDate(todayIso);
            String holTitle = (!evs.isEmpty() && evs.get(0).type == CampusEvents.Type.HOLIDAY)
                    ? evs.get(0).title : "No classes today";
            tvHeroLabel.setText("HOLIDAY · ALERTS PAUSED");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.ev_holiday_text));
            tvHeroTitle.setText(holTitle);
            heroRoomChip.setVisibility(View.GONE);
            if (nextDay != null) {
                tvHeroSub.setText("Next working day: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")");
                List<ClassEntry> nextClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(nextDay.dayOrder));
                tvScheduleHeading.setText("Up next · " + TimeUtil.formatFriendlyDate(nextDay.dateIso));
                tvClassCount.setText(nextClasses.size() + (nextClasses.size() == 1 ? " class" : " classes"));
                renderClassList(nextClasses, -1, false, true);
            } else {
                tvHeroSub.setText("No classes today. Enjoy your break!");
                tvScheduleHeading.setText("Schedule");
                tvClassCount.setText("");
            }
            return;
        }

        if (isExamToday) {
            styleDoPill("Exam Week", R.color.ev_exam_bg, R.color.ev_exam_text, R.color.ev_exam_dot);
        } else if (mutedToday) {
            styleDoPill("Muted", R.color.cloy_surface_muted, R.color.cloy_text_secondary, R.color.cloy_text_tertiary);
        } else {
            styleDoPill("DO " + todayCal.dayOrder, R.color.cloy_accent_soft, R.color.cloy_accent, colorForDo(todayCal.dayOrder));
        }

        List<ClassEntry> todayClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(todayCal.dayOrder));
        int nowMin = TimeUtil.nowMinutes();
        tvScheduleHeading.setText("Today's Schedule");
        tvClassCount.setText(todayClasses.size() + (todayClasses.size() == 1 ? " class" : " classes"));

        if (mutedToday || pausedForExam) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroLabel.setText(pausedForExam ? "EXAM WEEK · PAUSED" : "ALERTS MUTED TODAY");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroTitle.setText(pausedForExam ? "All the best for your exams" : "No regular class alerts today");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText("Your saved timetable stays below.");
            if (!pausedForExam) {
                btnMuteToday.setVisibility(View.VISIBLE);
                btnMuteToday.setText("Unmute");
            }
            renderClassList(todayClasses, nowMin, false, true);
            return;
        }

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

        btnMuteToday.setVisibility(View.VISIBLE);
        btnMuteToday.setText("No class?");

        if (ongoing != null) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            int left = Math.max(1, ongoing.endMin - nowMin);
            int span = Math.max(1, ongoing.endMin - ongoing.startMin);
            int pct = Math.max(5, Math.min(100, Math.round(((nowMin - ongoing.startMin) * 100f) / span)));
            showHeroClass("ONGOING NOW", ongoing,
                    "Ends at " + TimeUtil.format12(ongoing.endMin) + " · " + left + " min left",
                    R.color.cloy_accent);
            progressHero.setVisibility(View.VISIBLE);
            progressHero.setProgress(pct);
            progressHero.setProgressTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.cloy_accent)));
            progressHero.setProgressBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.cloy_surface_muted)));
        } else if (upcoming != null) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            showHeroClass("UP NEXT · " + TimeUtil.formatCountdown(upcoming.startMin - nowMin).toUpperCase(),
                    upcoming,
                    TimeUtil.format12(upcoming.startMin) + " – " + TimeUtil.format12(upcoming.endMin),
                    R.color.cloy_accent);
        } else {
            btnMuteToday.setVisibility(View.GONE);
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroLabel.setText("ALL DONE");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroTitle.setText(todayClasses.isEmpty() ? "Free day today" : "Classes finished for today");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText(nextDay != null
                    ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")"
                    : "Enjoy the rest of your day.");
        }

        renderClassList(todayClasses, nowMin, true, true);
    }

    private void showHeroClass(String label, ClassEntry e, String timeInfo, int labelColorRes) {
        tvHeroLabel.setText(label);
        tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), labelColorRes));
        tvHeroTitle.setText(e.getDisplayTitle());
        heroRoomChip.setVisibility(View.VISIBLE);
        tvHeroRoom.setText(e.isMissingRoom() ? "Set venue" : e.room);
        boolean isFaculty = new Prefs(requireContext()).isFaculty();
        String sub = (isFaculty && e.faculty != null && !e.faculty.trim().isEmpty())
                ? timeInfo + " · " + e.faculty.trim()
                : timeInfo;
        tvHeroSub.setText(sub);
    }

    private void renderClassList(List<ClassEntry> list, int nowMin, boolean dimPast, boolean showBreaks) {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < list.size(); i++) {
            ClassEntry e = list.get(i);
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

            // Subtle break gap line between non-adjacent periods
            if (showBreaks && i < list.size() - 1) {
                int gapMin = list.get(i + 1).startMin - e.endMin;
                if (gapMin >= 10) {
                    boolean isLunch = (e.endMin >= 720 && e.endMin <= 840 && gapMin >= 45);
                    addBreakLine(formatGapLabel(gapMin, isLunch));
                }
            }
        }
    }

    private String formatGapLabel(int gapMin, boolean isLunch) {
        String dur;
        if (gapMin < 60) {
            dur = gapMin + "m";
        } else {
            int h = gapMin / 60;
            int m = gapMin % 60;
            dur = m == 0 ? h + "h" : h + "h " + m + "m";
        }
        if (isLunch) return dur + " lunch";
        if (gapMin >= 180) return dur + " free";
        return dur + " break";
    }

    private void addBreakLine(String label) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(UiDialogs.dp(requireContext(), 14), UiDialogs.dp(requireContext(), 1),
                UiDialogs.dp(requireContext(), 14), UiDialogs.dp(requireContext(), 7));
        row.setLayoutParams(rlp);

        int lineCol = ContextCompat.getColor(requireContext(), R.color.cloy_border);
        View leftLine = new View(requireContext());
        leftLine.setLayoutParams(new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 1), 1f));
        leftLine.setBackgroundColor(lineCol);

        TextView tv = new TextView(requireContext());
        tv.setText(label);
        tv.setTextSize(10.5f);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
        tv.setPadding(UiDialogs.dp(requireContext(), 10), 0, UiDialogs.dp(requireContext(), 10), 0);

        View rightLine = new View(requireContext());
        rightLine.setLayoutParams(new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 1), 1f));
        rightLine.setBackgroundColor(lineCol);

        row.addView(leftLine);
        row.addView(tv);
        row.addView(rightLine);
        todayListContainer.addView(row);
    }

    private void styleTab(TextView tv, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(UiDialogs.dp(requireContext(), 8));
            gd.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_surface));
            tv.setBackground(gd);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        } else {
            tv.setBackground(null);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
        }
    }

    private void styleDoPill(String text, int bgRes, int textRes, int dotRes) {
        badgeDayOrder.setText(text);
        badgeDayOrder.setTextColor(ContextCompat.getColor(requireContext(), textRes));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiDialogs.dp(requireContext(), 999));
        bg.setColor(ContextCompat.getColor(requireContext(), bgRes));
        pillDayOrderWrap.setBackground(bg);
        setCircleColor(dotDayOrder, ContextCompat.getColor(requireContext(), dotRes));
    }

    private void setCircleColor(View view, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        view.setBackground(d);
    }

    private void setStripeColor(int color) {
        heroStripe.setBackgroundColor(color);
    }

    private int colorForDo(int d) {
        switch (d) {
            case 1: return R.color.do_1;
            case 2: return R.color.do_2;
            case 3: return R.color.do_3;
            case 4: return R.color.do_4;
            default: return R.color.do_5;
        }
    }

    private int eventBgColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_bg);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_bg);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_bg);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_bg);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_bg);
        }
    }

    private int eventTextColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_text);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_text);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_text);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_text);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_text);
        }
    }

    private int eventDotColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_dot);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_dot);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_dot);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_dot);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_dot);
        }
    }
}
