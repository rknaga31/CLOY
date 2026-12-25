package app.cloy.ui;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.CampusEvents;
import app.cloy.data.CloyDbHelper;
import app.cloy.util.TimeUtil;

public class CalendarFragment extends Fragment {
    private Calendar displayMonth;
    private String selectedIso;
    private boolean showAllEvents = false;
    private TextView tvMonthTitle, tvSelectedDate, tvSelectedStatus, tvSelectedEvent;
    private TextView tvEventsHeading, btnScopeMonth, btnScopeAll;
    private LinearLayout calendarGrid, legendRow, eventLegendRow, eventsListContainer;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_calendar, container, false);
        tvMonthTitle = v.findViewById(R.id.tvMonthTitle);
        tvSelectedDate = v.findViewById(R.id.tvSelectedDate);
        tvSelectedStatus = v.findViewById(R.id.tvSelectedStatus);
        tvSelectedEvent = v.findViewById(R.id.tvSelectedEvent);
        tvEventsHeading = v.findViewById(R.id.tvEventsHeading);
        btnScopeMonth = v.findViewById(R.id.btnScopeMonth);
        btnScopeAll = v.findViewById(R.id.btnScopeAll);
        calendarGrid = v.findViewById(R.id.calendarGrid);
        legendRow = v.findViewById(R.id.legendRow);
        eventLegendRow = v.findViewById(R.id.eventLegendRow);
        eventsListContainer = v.findViewById(R.id.eventsListContainer);

        displayMonth = Calendar.getInstance();
        displayMonth.set(Calendar.DAY_OF_MONTH, 1);
        selectedIso = TimeUtil.todayIso();

        v.findViewById(R.id.btnPrevMonth).setOnClickListener(x -> {
            displayMonth.add(Calendar.MONTH, -1);
            render();
        });
        v.findViewById(R.id.btnNextMonth).setOnClickListener(x -> {
            displayMonth.add(Calendar.MONTH, 1);
            render();
        });
        v.findViewById(R.id.btnEditDate).setOnClickListener(x -> showDateEditDialog(selectedIso));
        btnScopeMonth.setOnClickListener(x -> {
            showAllEvents = false;
            renderEventsList();
        });
        btnScopeAll.setOnClickListener(x -> {
            showAllEvents = true;
            renderEventsList();
        });

        buildLegend();
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
    }

    private void buildLegend() {
        legendRow.removeAllViews();
        int[] colors = {R.color.do_1, R.color.do_2, R.color.do_3, R.color.do_4, R.color.do_5};
        for (int i = 0; i < 5; i++) {
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            View dot = new View(requireContext());
            int sz = UiDialogs.dp(requireContext(), 8);
            dot.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(ContextCompat.getColor(requireContext(), colors[i]));
            dot.setBackground(gd);

            TextView label = new TextView(requireContext());
            label.setText("DO " + (i + 1));
            label.setTextSize(10.5f);
            label.setTypeface(null, Typeface.BOLD);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
            label.setPadding(UiDialogs.dp(requireContext(), 4), 0, 0, 0);

            item.addView(dot);
            item.addView(label);
            legendRow.addView(item);
        }

        eventLegendRow.removeAllViews();
        CampusEvents.Type[] types = {
                CampusEvents.Type.HOLIDAY,
                CampusEvents.Type.EXAM,
                CampusEvents.Type.EVENT,
                CampusEvents.Type.DEADLINE
        };
        for (CampusEvents.Type t : types) {
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            View chip = new View(requireContext());
            chip.setLayoutParams(new LinearLayout.LayoutParams(
                    UiDialogs.dp(requireContext(), 11), UiDialogs.dp(requireContext(), 8)));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(UiDialogs.dp(requireContext(), 3));
            bg.setColor(eventBgColor(t));
            bg.setStroke(UiDialogs.dp(requireContext(), 1), ColorUtils.setAlphaComponent(eventDotColor(t), 120));
            chip.setBackground(bg);

            TextView label = new TextView(requireContext());
            label.setText(t.label);
            label.setTextSize(10f);
            label.setTypeface(null, Typeface.BOLD);
            label.setTextColor(eventTextColor(t));
            label.setPadding(UiDialogs.dp(requireContext(), 4), 0, 0, 0);

            item.addView(chip);
            item.addView(label);
            eventLegendRow.addView(item);
        }
    }

    private void render() {
        if (!isAdded()) return;
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        int year = displayMonth.get(Calendar.YEAR);
        int month1 = displayMonth.get(Calendar.MONTH) + 1;
        tvMonthTitle.setText(new SimpleDateFormat("MMMM yyyy", Locale.US).format(displayMonth.getTime()));

        Map<String, CalendarDay> monthMap = db.getCalendarForMonth(year, month1);
        int firstDow = displayMonth.get(Calendar.DAY_OF_WEEK) - 1;
        int daysInMonth = displayMonth.getActualMaximum(Calendar.DAY_OF_MONTH);
        String todayIso = TimeUtil.todayIso();

        calendarGrid.removeAllViews();
        int totalCells = (int) Math.ceil((firstDow + daysInMonth) / 7.0) * 7;
        LinearLayout row = null;

        for (int i = 0; i < totalCells; i++) {
            if (i % 7 == 0) {
                row = new LinearLayout(requireContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                calendarGrid.addView(row);
            }
            LinearLayout box = new LinearLayout(requireContext());
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 46), 1f);
            lp.setMargins(UiDialogs.dp(requireContext(), 1), UiDialogs.dp(requireContext(), 1),
                    UiDialogs.dp(requireContext(), 1), UiDialogs.dp(requireContext(), 1));
            box.setLayoutParams(lp);

            int dayNum = i - firstDow + 1;
            if (dayNum >= 1 && dayNum <= daysInMonth) {
                String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month1, dayNum);
                CalendarDay info = monthMap.get(iso);
                List<CampusEvents.CampusEvent> evs = CampusEvents.forDate(iso);
                CampusEvents.CampusEvent primaryEv = evs.isEmpty() ? null : evs.get(0);

                // Cell tint = event/holiday/exam/deadline; Dot = Day Order 1-5 (fallback to event dot on holidays)
                if (iso.equals(selectedIso)) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
                    bg.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent_soft));
                    bg.setStroke(UiDialogs.dp(requireContext(), 2),
                            ContextCompat.getColor(requireContext(), R.color.cloy_accent));
                    box.setBackground(bg);
                } else if (primaryEv != null) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
                    bg.setColor(eventBgColor(primaryEv.type));
                    bg.setStroke(UiDialogs.dp(requireContext(), 1),
                            ColorUtils.setAlphaComponent(eventDotColor(primaryEv.type), 90));
                    box.setBackground(bg);
                } else if (iso.equals(todayIso)) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
                    bg.setStroke(UiDialogs.dp(requireContext(), 1),
                            ContextCompat.getColor(requireContext(), R.color.cloy_border_strong));
                    box.setBackground(bg);
                }

                TextView numTv = new TextView(requireContext());
                numTv.setText(String.valueOf(dayNum));
                numTv.setTextSize(12.5f);
                numTv.setGravity(Gravity.CENTER);
                int numCol = primaryEv != null ? eventTextColor(primaryEv.type)
                        : ContextCompat.getColor(requireContext(),
                                info != null ? R.color.cloy_text : R.color.cloy_text_tertiary);
                numTv.setTextColor(numCol);
                if (iso.equals(todayIso) || iso.equals(selectedIso) || primaryEv != null || info != null) {
                    numTv.setTypeface(null, Typeface.BOLD);
                }
                box.addView(numTv);

                // Dot shows DO 1-5 distinct color for working days, or event dot for holidays/weekends with events
                int dotColor = 0;
                if (info != null && !CampusEvents.isHoliday(iso)) {
                    dotColor = ContextCompat.getColor(requireContext(), colorForDayOrder(info.dayOrder));
                } else if (primaryEv != null) {
                    dotColor = eventDotColor(primaryEv.type);
                }
                if (dotColor != 0) {
                    View dot = new View(requireContext());
                    int sz = UiDialogs.dp(requireContext(), 6);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
                    dlp.topMargin = UiDialogs.dp(requireContext(), 3);
                    dot.setLayoutParams(dlp);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setShape(GradientDrawable.OVAL);
                    gd.setColor(dotColor);
                    dot.setBackground(gd);
                    box.addView(dot);
                }

                box.setOnClickListener(v -> {
                    selectedIso = iso;
                    render();
                });
            }
            if (row != null) row.addView(box);
        }

        // Selected day card shows BOTH Day Order + Event name
        CalendarDay sel = db.getCalendarDay(selectedIso);
        tvSelectedDate.setText(TimeUtil.formatFriendlyDate(selectedIso));
        if (sel != null && !CampusEvents.isHoliday(selectedIso)) {
            String extra = sel.dayNo > 0 ? " · Working Day " + sel.dayNo : "";
            tvSelectedStatus.setText("Day Order " + sel.dayOrder + extra);
            tvSelectedStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
        } else {
            tvSelectedStatus.setText("Holiday / Weekend (No classes)");
            tvSelectedStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.ev_holiday_text));
        }

        List<CampusEvents.CampusEvent> selEvents = CampusEvents.forDate(selectedIso);
        if (!selEvents.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < selEvents.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(selEvents.get(i).title);
            }
            tvSelectedEvent.setText(sb.toString());
            tvSelectedEvent.setTextColor(eventTextColor(selEvents.get(0).type));
            tvSelectedEvent.setVisibility(View.VISIBLE);
        } else {
            tvSelectedEvent.setVisibility(View.GONE);
        }

        renderEventsList();
    }

    private void renderEventsList() {
        int year = displayMonth.get(Calendar.YEAR);
        int month1 = displayMonth.get(Calendar.MONTH) + 1;
        String monthShort = new SimpleDateFormat("MMMM", Locale.US).format(displayMonth.getTime());

        tvEventsHeading.setText(showAllEvents ? "All Semester Events" : "Events in " + monthShort);
        styleScopePill(btnScopeMonth, !showAllEvents);
        styleScopePill(btnScopeAll, showAllEvents);

        eventsListContainer.removeAllViews();
        List<CampusEvents.CampusEvent> list = showAllEvents
                ? CampusEvents.all()
                : CampusEvents.forMonth(year, month1);

        if (list.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("No special events this month.");
            empty.setTextSize(12f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, UiDialogs.dp(requireContext(), 14), 0, UiDialogs.dp(requireContext(), 14));
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            eventsListContainer.addView(empty);
            return;
        }

        for (CampusEvents.CampusEvent ev : list) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            int padH = UiDialogs.dp(requireContext(), 12);
            int padV = UiDialogs.dp(requireContext(), 11);
            card.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = UiDialogs.dp(requireContext(), 8);
            card.setLayoutParams(clp);

            View dot = new View(requireContext());
            int dsz = UiDialogs.dp(requireContext(), 8);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
            dlp.rightMargin = UiDialogs.dp(requireContext(), 10);
            dot.setLayoutParams(dlp);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(eventDotColor(ev.type));
            dot.setBackground(dg);

            LinearLayout textCol = new LinearLayout(requireContext());
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView titleTv = new TextView(requireContext());
            titleTv.setText(ev.title);
            titleTv.setTextSize(12.5f);
            titleTv.setTypeface(null, Typeface.BOLD);
            titleTv.setMaxLines(1);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));

            TextView dateTv = new TextView(requireContext());
            dateTv.setText(CampusEvents.formatRange(ev));
            dateTv.setTextSize(11f);
            dateTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));

            textCol.addView(titleTv);
            textCol.addView(dateTv);

            TextView badge = new TextView(requireContext());
            badge.setText(ev.type.label);
            badge.setTextSize(10f);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setTextColor(eventTextColor(ev.type));
            badge.setPadding(UiDialogs.dp(requireContext(), 8), UiDialogs.dp(requireContext(), 3),
                    UiDialogs.dp(requireContext(), 8), UiDialogs.dp(requireContext(), 3));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(UiDialogs.dp(requireContext(), 999));
            bg.setColor(eventBgColor(ev.type));
            badge.setBackground(bg);

            card.addView(dot);
            card.addView(textCol);
            card.addView(badge);

            card.setOnClickListener(v -> jumpToIso(ev.startIso));
            eventsListContainer.addView(card);
        }
    }

    private void jumpToIso(String iso) {
        try {
            Calendar cal = Calendar.getInstance();
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            cal.setTime(fmt.parse(iso));
            cal.set(Calendar.DAY_OF_MONTH, 1);
            displayMonth = cal;
            selectedIso = iso;
            render();
        } catch (Exception ignored) {}
    }

    private void styleScopePill(TextView tv, boolean active) {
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

    private void showDateEditDialog(String dateIso) {
        String[] options = new String[]{"Holiday (No classes)", "Day Order 1", "Day Order 2", "Day Order 3", "Day Order 4", "Day Order 5"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle(TimeUtil.formatFriendlyDate(dateIso))
                .setItems(options, (d, which) -> {
                    CloyDbHelper db = CloyDbHelper.get(requireContext());
                    if (which == 0) {
                        db.markHoliday(dateIso);
                        Toast.makeText(requireContext(), "Marked as holiday", Toast.LENGTH_SHORT).show();
                    } else {
                        db.setCalendarDayOrder(dateIso, which, "");
                        Toast.makeText(requireContext(), "Set to Day Order " + which, Toast.LENGTH_SHORT).show();
                    }
                    AlarmScheduler.rescheduleAll(requireContext());
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int colorForDayOrder(int d) {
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
