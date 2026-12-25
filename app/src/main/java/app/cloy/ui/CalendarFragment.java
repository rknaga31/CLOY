package app.cloy.ui;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.CloyDbHelper;
import app.cloy.util.TimeUtil;

public class CalendarFragment extends Fragment {
    private Calendar displayMonth;
    private String selectedIso;
    private TextView tvMonthTitle, tvSelectedDate, tvSelectedStatus;
    private LinearLayout calendarGrid, legendRow;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_calendar, container, false);
        tvMonthTitle = v.findViewById(R.id.tvMonthTitle);
        tvSelectedDate = v.findViewById(R.id.tvSelectedDate);
        tvSelectedStatus = v.findViewById(R.id.tvSelectedStatus);
        calendarGrid = v.findViewById(R.id.calendarGrid);
        legendRow = v.findViewById(R.id.legendRow);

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
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            item.setLayoutParams(lp);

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
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
            label.setPadding(UiDialogs.dp(requireContext(), 4), 0, 0, 0);

            item.addView(dot);
            item.addView(label);
            legendRow.addView(item);
        }
    }

    private void render() {
        if (!isAdded()) return;
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        int year = displayMonth.get(Calendar.YEAR);
        int month1 = displayMonth.get(Calendar.MONTH) + 1;
        tvMonthTitle.setText(new SimpleDateFormat("MMMM yyyy", Locale.US).format(displayMonth.getTime()));

        Map<String, CalendarDay> monthMap = db.getCalendarForMonth(year, month1);
        int firstDow = displayMonth.get(Calendar.DAY_OF_WEEK) - 1; // 0 = Sun
        int daysInMonth = displayMonth.getActualMaximum(Calendar.DAY_OF_MONTH);
        String todayIso = TimeUtil.todayIso();

        calendarGrid.removeAllViews();
        int cell = 0;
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
            box.setLayoutParams(lp);

            int dayNum = i - firstDow + 1;
            if (dayNum >= 1 && dayNum <= daysInMonth) {
                String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month1, dayNum);
                CalendarDay info = monthMap.get(iso);

                if (iso.equals(selectedIso)) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
                    bg.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent_soft));
                    bg.setStroke(UiDialogs.dp(requireContext(), 1), ContextCompat.getColor(requireContext(), R.color.cloy_accent));
                    box.setBackground(bg);
                } else if (iso.equals(todayIso)) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
                    bg.setStroke(UiDialogs.dp(requireContext(), 1), ContextCompat.getColor(requireContext(), R.color.cloy_border_strong));
                    box.setBackground(bg);
                }

                TextView numTv = new TextView(requireContext());
                numTv.setText(String.valueOf(dayNum));
                numTv.setTextSize(12.5f);
                numTv.setGravity(Gravity.CENTER);
                numTv.setTextColor(ContextCompat.getColor(requireContext(),
                        info != null ? R.color.cloy_text : R.color.cloy_text_tertiary));
                if (iso.equals(todayIso) || iso.equals(selectedIso)) {
                    numTv.setTypeface(null, android.graphics.Typeface.BOLD);
                }
                box.addView(numTv);

                if (info != null) {
                    View dot = new View(requireContext());
                    int sz = UiDialogs.dp(requireContext(), 6);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
                    dlp.topMargin = UiDialogs.dp(requireContext(), 3);
                    dot.setLayoutParams(dlp);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setShape(GradientDrawable.OVAL);
                    gd.setColor(ContextCompat.getColor(requireContext(), colorForDayOrder(info.dayOrder)));
                    dot.setBackground(gd);
                    box.addView(dot);
                }

                box.setOnClickListener(v -> {
                    selectedIso = iso;
                    render();
                });
            }
            if (row != null) row.addView(box);
            cell++;
        }

        // Selected day card
        CalendarDay sel = db.getCalendarDay(selectedIso);
        tvSelectedDate.setText(TimeUtil.formatFriendlyDate(selectedIso));
        if (sel != null) {
            String extra = sel.dayNo > 0 ? " · Working Day " + sel.dayNo : "";
            tvSelectedStatus.setText("Day Order " + sel.dayOrder + extra);
        } else {
            tvSelectedStatus.setText("Holiday / No classes");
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
}
