package app.cloy.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.Arrays;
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
import app.cloy.widget.CloyWidgetProvider;

public class CalendarFragment extends Fragment {
    private Calendar displayMonth;
    private String selectedIso;
    private TextView tvMonthTitle, tvSelectedDate, tvSelectedStatus, tvSelectedEvent, tvNextEventPreview;
    private LinearLayout calendarGrid;
    private OrbitFabHelper orbitFab;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_calendar, container, false);
        tvMonthTitle = v.findViewById(R.id.tvMonthTitle);
        tvSelectedDate = v.findViewById(R.id.tvSelectedDate);
        tvSelectedStatus = v.findViewById(R.id.tvSelectedStatus);
        tvSelectedEvent = v.findViewById(R.id.tvSelectedEvent);
        tvNextEventPreview = v.findViewById(R.id.tvNextEventPreview);
        calendarGrid = v.findViewById(R.id.calendarGrid);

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
        v.findViewById(R.id.rowEventsFolder).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), EventsActivity.class)));

        FrameLayout calRoot = v.findViewById(R.id.calendarRoot);
        orbitFab = new OrbitFabHelper(calRoot, Arrays.asList(
                new OrbitFabHelper.Action(R.drawable.ic_qg_edit, "Edit Day", true, () -> showDateEditDialog(selectedIso)),
                new OrbitFabHelper.Action(R.drawable.ic_nav_calendar, "Events", false, () ->
                        startActivity(new Intent(requireContext(), EventsActivity.class))),
                new OrbitFabHelper.Action(R.drawable.ic_nav_today, "Today", false, () -> {
                    displayMonth = Calendar.getInstance();
                    displayMonth.set(Calendar.DAY_OF_MONTH, 1);
                    selectedIso = TimeUtil.todayIso();
                    render();
                })
        ));

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (orbitFab != null) orbitFab.refreshTheme();
        render();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (orbitFab != null) orbitFab.cleanup();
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

        int textPrimary = ContextCompat.getColor(requireContext(), R.color.cloy_text);
        int textSecondary = ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary);
        int textTertiary = ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary);
        int accent = ContextCompat.getColor(requireContext(), R.color.cloy_accent);
        int accentText = ContextCompat.getColor(requireContext(), R.color.cloy_accent_text);
        int borderStrong = ContextCompat.getColor(requireContext(), R.color.cloy_border_strong);

        for (int i = 0; i < totalCells; i++) {
            if (i % 7 == 0) {
                row = new LinearLayout(requireContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                calendarGrid.addView(row);
            }

            LinearLayout cell = new LinearLayout(requireContext());
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 48), 1f);
            lp.setMargins(UiDialogs.dp(requireContext(), 1), UiDialogs.dp(requireContext(), 1),
                    UiDialogs.dp(requireContext(), 1), UiDialogs.dp(requireContext(), 1));
            cell.setLayoutParams(lp);

            int dayNum = i - firstDow + 1;
            if (dayNum >= 1 && dayNum <= daysInMonth) {
                String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month1, dayNum);
                CalendarDay info = monthMap.get(iso);
                boolean isHoliday = CampusEvents.isHoliday(iso) && !CloyDbHelper.isWorkingDayOverride(info);
                boolean isWorking = (info != null && !isHoliday);
                boolean isSelected = iso.equals(selectedIso);
                boolean isToday = iso.equals(todayIso);

                // Pure clean monochrome circle highlight on selected/today cell (ZERO rainbow boxes!)
                if (isSelected) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.OVAL);
                    bg.setColor(accent);
                    cell.setBackground(bg);
                } else if (isToday) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.OVAL);
                    bg.setStroke(UiDialogs.dp(requireContext(), 1), borderStrong);
                    cell.setBackground(bg);
                }

                TextView numTv = new TextView(requireContext());
                numTv.setText(String.valueOf(dayNum));
                numTv.setTextSize(13f);
                numTv.setGravity(Gravity.CENTER);
                if (isSelected) {
                    numTv.setTextColor(accentText);
                    numTv.setTypeface(null, Typeface.BOLD);
                } else if (isWorking) {
                    numTv.setTextColor(textPrimary);
                    numTv.setTypeface(null, Typeface.BOLD);
                } else {
                    numTv.setTextColor(textTertiary);
                }
                cell.addView(numTv);

                if (isWorking) {
                    TextView doTv = new TextView(requireContext());
                    doTv.setText("D" + info.dayOrder);
                    doTv.setTextSize(9.5f);
                    doTv.setGravity(Gravity.CENTER);
                    doTv.setTextColor(isSelected ? accentText : textSecondary);
                    if (isSelected) doTv.setAlpha(0.9f);
                    cell.addView(doTv);
                } else {
                    List<CampusEvents.CampusEvent> evs = CampusEvents.forDate(iso);
                    if (!evs.isEmpty()) {
                        View dot = new View(requireContext());
                        int sz = UiDialogs.dp(requireContext(), 4);
                        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
                        dlp.topMargin = UiDialogs.dp(requireContext(), 2);
                        dot.setLayoutParams(dlp);
                        GradientDrawable dg = new GradientDrawable();
                        dg.setShape(GradientDrawable.OVAL);
                        dg.setColor(isSelected ? accentText : textTertiary);
                        dot.setBackground(dg);
                        cell.addView(dot);
                    }
                }

                cell.setOnClickListener(v -> {
                    selectedIso = iso;
                    render();
                });
            }
            if (row != null) row.addView(cell);
        }

        // Selected day card
        CalendarDay sel = db.getCalendarDay(selectedIso);
        String friendly = TimeUtil.formatFriendlyDate(selectedIso);
        List<CampusEvents.CampusEvent> selEvents = CampusEvents.forDate(selectedIso);
        boolean selHoliday = CampusEvents.isHoliday(selectedIso) && !CloyDbHelper.isWorkingDayOverride(sel);

        tvSelectedDate.setText(friendly);
        if (sel != null && !selHoliday) {
            String extra = sel.dayNo > 0 ? " · Working Day " + sel.dayNo : "";
            tvSelectedStatus.setText("Day Order " + sel.dayOrder + extra);
            tvSelectedStatus.setTextColor(textSecondary);
        } else {
            tvSelectedStatus.setText("No classes");
            tvSelectedStatus.setTextColor(textTertiary);
        }

        if (!selEvents.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < selEvents.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(selEvents.get(i).title);
            }
            tvSelectedEvent.setText(sb.toString());
            tvSelectedEvent.setTextColor(textPrimary);
            tvSelectedEvent.setVisibility(View.VISIBLE);
        } else {
            tvSelectedEvent.setVisibility(View.GONE);
        }

        // Upcoming event preview inside the Events & Holidays folder row
        CampusEvents.SoonEvent soon = CampusEvents.nextWithinDays(todayIso, 365);
        if (soon != null) {
            String when = soon.daysAway == 0 ? "Today" : CampusEvents.shortDayMonth(soon.event.startIso);
            tvNextEventPreview.setText("Next: " + soon.event.title + " · " + when);
        } else {
            tvNextEventPreview.setText(CampusEvents.all().size() + " semester dates");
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
                        db.setCalendarDayOrder(dateIso, which, "override");
                        Toast.makeText(requireContext(), "Set to Day Order " + which, Toast.LENGTH_SHORT).show();
                    }
                    AlarmScheduler.rescheduleAll(requireContext());
                    CloyWidgetProvider.updateAll(requireContext());
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
