package app.cloy.ui;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.cloy.CloyApp;
import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.widget.CloyWidgetProvider;

public class SettingsFragment extends Fragment {
    private Prefs prefs;
    private TextView tvPrefName, tvPrefGreeting, tvPrefRole, tvRemindersSummary;
    private View pillAurora, pillSunset;
    private TextView tvPillAurora, tvPillSunset, pillLight, pillDark;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        prefs = new Prefs(requireContext());

        tvPrefName = v.findViewById(R.id.tvPrefName);
        tvPrefGreeting = v.findViewById(R.id.tvPrefGreeting);
        tvPrefRole = v.findViewById(R.id.tvPrefRole);
        tvRemindersSummary = v.findViewById(R.id.tvRemindersSummary);

        pillAurora = v.findViewById(R.id.pillAurora);
        pillSunset = v.findViewById(R.id.pillSunset);
        tvPillAurora = v.findViewById(R.id.tvPillAurora);
        tvPillSunset = v.findViewById(R.id.tvPillSunset);
        pillLight = v.findViewById(R.id.pillLight);
        pillDark = v.findViewById(R.id.pillDark);

        TextView tvFeedbackEmail = v.findViewById(R.id.tvFeedbackEmail);
        tvFeedbackEmail.setPaintFlags(tvFeedbackEmail.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);

        pillAurora.setOnClickListener(x -> switchPalette("aurora"));
        pillSunset.setOnClickListener(x -> switchPalette("sunset"));
        pillLight.setOnClickListener(x -> switchMode("light"));
        pillDark.setOnClickListener(x -> switchMode("dark"));

        v.findViewById(R.id.rowRemindersFolder).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), RemindersActivity.class)));
        v.findViewById(R.id.rowFeatures).setOnClickListener(x -> UiDialogs.showQuickGuideSheet(requireContext()));
        v.findViewById(R.id.rowReupload).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.rowShareApp).setOnClickListener(x -> UiDialogs.shareApp(requireContext()));
        v.findViewById(R.id.rowFeedback).setOnClickListener(x -> UiDialogs.openFeedbackEmail(requireContext()));

        v.findViewById(R.id.rowName).setOnClickListener(x -> showNameDialog());
        v.findViewById(R.id.rowGreetingStyle).setOnClickListener(x -> showGreetingDialog());
        v.findViewById(R.id.rowRole).setOnClickListener(x -> showRoleDialog());

        v.findViewById(R.id.rowClearData).setOnClickListener(x ->
                new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                        .setTitle("Clear timetable?")
                        .setMessage("Removes all saved classes and cancels scheduled reminders.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Clear", (d, w) -> {
                            CloyDbHelper.get(requireContext()).clearAllClasses();
                            AlarmScheduler.cancelAll(requireContext());
                            CloyWidgetProvider.updateAll(requireContext());
                            Toast.makeText(requireContext(), "Timetable cleared", Toast.LENGTH_SHORT).show();
                        })
                        .show());

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void switchPalette(String palette) {
        if (palette.equals(prefs.getPalette())) return;
        prefs.setPalette(palette);
        CloyWidgetProvider.updateAll(requireContext());
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).applyAtmosphere();
        }
        refresh();
    }

    private void switchMode(String mode) {
        if (mode.equals(prefs.getThemeMode())) return;
        prefs.setThemeMode(mode);
        CloyApp.applyTheme(mode);
        CloyWidgetProvider.updateAll(requireContext());
        refresh();
    }

    private void refresh() {
        if (!isAdded()) return;
        String name = prefs.getUserName();
        tvPrefName.setText(name.isEmpty() ? "Not set (uses time greeting)" : name);

        String style = prefs.getGreetingStyle();
        String styleLabel = "Time-based (auto)";
        if ("hey".equals(style)) styleLabel = "Hey + Name";
        else if ("hi".equals(style)) styleLabel = "Hi + Name";
        else if ("plain".equals(style)) styleLabel = "Name only";
        tvPrefGreeting.setText(styleLabel + " · \"" + GreetingUtil.formatGreeting(name, style) + "\"");

        tvPrefRole.setText(prefs.isFaculty() ? "Faculty (single sheet)" : "Student (2–3 sheets)");

        if (prefs.isRemindersEnabled()) {
            tvRemindersSummary.setText("On · " + prefs.getReminderMinutes() + " min before");
        } else {
            tvRemindersSummary.setText("Off · Tap to manage");
        }

        // Theme pills
        boolean isSunset = prefs.isSunset();
        styleActivePill(pillAurora, tvPillAurora, !isSunset);
        styleActivePill(pillSunset, tvPillSunset, isSunset);

        // Mode pills
        boolean isDark = "dark".equals(prefs.getThemeMode());
        styleActivePill(pillLight, pillLight, !isDark);
        styleActivePill(pillDark, pillDark, isDark);
    }

    private void styleActivePill(View container, TextView label, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(UiDialogs.dp(requireContext(), 999));
            gd.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_surface_solid));
            container.setBackground(gd);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        } else {
            container.setBackground(null);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
        }
    }

    private void showNameDialog() {
        EditText input = new EditText(requireContext());
        input.setHint("Leave blank to skip");
        input.setText(prefs.getUserName());
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        int p = UiDialogs.dp(requireContext(), 12);
        input.setPadding(p, p, p, p);
        FrameLayout box = new FrameLayout(requireContext());
        box.setPadding(UiDialogs.dp(requireContext(), 20), UiDialogs.dp(requireContext(), 10), UiDialogs.dp(requireContext(), 20), UiDialogs.dp(requireContext(), 4));
        box.addView(input);

        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Your name")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.setUserName(input.getText().toString().trim());
                    refresh();
                })
                .show();
    }

    private void showGreetingDialog() {
        String[] labels = {"Time-based (Good morning / afternoon)", "Hey + Name", "Hi + Name", "Plain (Name or CLOY)"};
        String[] keys = {"time", "hey", "hi", "plain"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Greeting style")
                .setItems(labels, (d, which) -> {
                    prefs.setGreetingStyle(keys[which]);
                    refresh();
                })
                .show();
    }

    private void showRoleDialog() {
        String[] labels = {"Student (2–3 sheets merged)", "Faculty (single timetable)"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Profile")
                .setItems(labels, (d, which) -> {
                    prefs.setRole(which == 1 ? "faculty" : "student");
                    CloyWidgetProvider.updateAll(requireContext());
                    refresh();
                })
                .show();
    }
}
