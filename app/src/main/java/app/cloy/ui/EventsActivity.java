package app.cloy.ui;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.cloy.R;
import app.cloy.data.CampusEvents;

public class EventsActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_events);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        List<CampusEvents.CampusEvent> all = CampusEvents.all();
        ((TextView) findViewById(R.id.tvEventCount)).setText(all.size() + " dates");

        LinearLayout container = findViewById(R.id.eventsMonthContainer);
        Map<String, List<CampusEvents.CampusEvent>> byMonth = new LinkedHashMap<>();
        SimpleDateFormat inFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat outFmt = new SimpleDateFormat("MMMM yyyy", Locale.US);

        for (CampusEvents.CampusEvent ev : all) {
            String monthTitle = ev.startIso.substring(0, 7);
            try {
                Date d = inFmt.parse(ev.startIso);
                if (d != null) monthTitle = outFmt.format(d).toUpperCase(Locale.US);
            } catch (Exception ignored) {}
            byMonth.computeIfAbsent(monthTitle, k -> new ArrayList<>()).add(ev);
        }

        for (Map.Entry<String, List<CampusEvents.CampusEvent>> group : byMonth.entrySet()) {
            TextView heading = new TextView(this);
            heading.setText(group.getKey());
            heading.setTextSize(11f);
            heading.setTypeface(null, Typeface.BOLD);
            heading.setLetterSpacing(0.06f);
            heading.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_tertiary));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = UiDialogs.dp(this, 6);
            hlp.bottomMargin = UiDialogs.dp(this, 6);
            heading.setLayoutParams(hlp);
            container.addView(heading);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = UiDialogs.dp(this, 14);
            card.setLayoutParams(clp);

            List<CampusEvents.CampusEvent> list = group.getValue();
            for (int i = 0; i < list.size(); i++) {
                CampusEvents.CampusEvent ev = list.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int padH = UiDialogs.dp(this, 14);
                int padV = UiDialogs.dp(this, 12);
                row.setPadding(padH, padV, padH, padV);

                View dot = new View(this);
                int dsz = UiDialogs.dp(this, 7);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dsz, dsz);
                dlp.rightMargin = UiDialogs.dp(this, 10);
                dot.setLayoutParams(dlp);
                GradientDrawable dg = new GradientDrawable();
                dg.setShape(GradientDrawable.OVAL);
                dg.setColor(dotColor(ev.type));
                dot.setBackground(dg);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView title = new TextView(this);
                title.setText(ev.title);
                title.setTextSize(13.5f);
                title.setTypeface(null, Typeface.BOLD);
                title.setTextColor(ContextCompat.getColor(this, R.color.cloy_text));

                TextView range = new TextView(this);
                range.setText(CampusEvents.formatRange(ev));
                range.setTextSize(11.5f);
                range.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_secondary));
                range.setPadding(0, UiDialogs.dp(this, 2), 0, 0);

                col.addView(title);
                col.addView(range);

                TextView badge = new TextView(this);
                badge.setText(ev.type.label);
                badge.setTextSize(10f);
                badge.setTypeface(null, Typeface.BOLD);
                badge.setTextColor(textColor(ev.type));
                badge.setPadding(UiDialogs.dp(this, 8), UiDialogs.dp(this, 3),
                        UiDialogs.dp(this, 8), UiDialogs.dp(this, 3));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(UiDialogs.dp(this, 999));
                bg.setColor(bgColor(ev.type));
                badge.setBackground(bg);

                row.addView(dot);
                row.addView(col);
                row.addView(badge);
                card.addView(row);

                if (i < list.size() - 1) {
                    View div = new View(this);
                    LinearLayout.LayoutParams dvp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, UiDialogs.dp(this, 1));
                    dvp.setMargins(UiDialogs.dp(this, 14), 0, UiDialogs.dp(this, 14), 0);
                    div.setLayoutParams(dvp);
                    div.setBackgroundColor(ContextCompat.getColor(this, R.color.cloy_border));
                    card.addView(div);
                }
            }
            container.addView(card);
        }
    }

    private int bgColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(this, R.color.ev_holiday_bg);
            case EXAM: return ContextCompat.getColor(this, R.color.ev_exam_bg);
            case DEADLINE: return ContextCompat.getColor(this, R.color.ev_deadline_bg);
            case MILESTONE: return ContextCompat.getColor(this, R.color.ev_milestone_bg);
            default: return ContextCompat.getColor(this, R.color.ev_event_bg);
        }
    }

    private int textColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(this, R.color.ev_holiday_text);
            case EXAM: return ContextCompat.getColor(this, R.color.ev_exam_text);
            case DEADLINE: return ContextCompat.getColor(this, R.color.ev_deadline_text);
            case MILESTONE: return ContextCompat.getColor(this, R.color.ev_milestone_text);
            default: return ContextCompat.getColor(this, R.color.ev_event_text);
        }
    }

    private int dotColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(this, R.color.ev_holiday_dot);
            case EXAM: return ContextCompat.getColor(this, R.color.ev_exam_dot);
            case DEADLINE: return ContextCompat.getColor(this, R.color.ev_deadline_dot);
            case MILESTONE: return ContextCompat.getColor(this, R.color.ev_milestone_dot);
            default: return ContextCompat.getColor(this, R.color.ev_event_dot);
        }
    }
}
