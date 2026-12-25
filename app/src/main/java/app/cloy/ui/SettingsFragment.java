package app.cloy.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.cloy.CloyApp;
import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.alarm.NotificationHelper;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;

public class SettingsFragment extends Fragment {
    private Prefs prefs;
    private TextView tvPrefName, tvPrefGreeting, tvPrefRole, tvPrefLead, tvPrefTheme;
    private SwitchCompat swReminders, swExamPause, swFeeAlert;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        prefs = new Prefs(requireContext());

        tvPrefName = v.findViewById(R.id.tvPrefName);
        tvPrefGreeting = v.findViewById(R.id.tvPrefGreeting);
        tvPrefRole = v.findViewById(R.id.tvPrefRole);
        tvPrefLead = v.findViewById(R.id.tvPrefLead);
        tvPrefTheme = v.findViewById(R.id.tvPrefTheme);
        swReminders = v.findViewById(R.id.swReminders);
        swExamPause = v.findViewById(R.id.swExamPause);
        swFeeAlert = v.findViewById(R.id.swFeeAlert);

        TextView tvFeedbackEmail = v.findViewById(R.id.tvFeedbackEmail);
        tvFeedbackEmail.setPaintFlags(tvFeedbackEmail.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);

        v.findViewById(R.id.rowFeatures).setOnClickListener(x -> UiDialogs.showQuickGuideSheet(requireContext()));
        v.findViewById(R.id.rowReupload).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.rowShareApp).setOnClickListener(x -> UiDialogs.shareApp(requireContext()));
        v.findViewById(R.id.rowFeedback).setOnClickListener(x -> UiDialogs.openFeedbackEmail(requireContext()));

        v.findViewById(R.id.rowName).setOnClickListener(x -> showNameDialog());
        v.findViewById(R.id.rowGreetingStyle).setOnClickListener(x -> showGreetingDialog());
        v.findViewById(R.id.rowRole).setOnClickListener(x -> showRoleDialog());
        v.findViewById(R.id.rowLeadTime).setOnClickListener(x -> showLeadDialog());
        v.findViewById(R.id.rowTheme).setOnClickListener(x -> showThemeDialog());

        v.findViewById(R.id.rowTestNotif).setOnClickListener(x -> {
            NotificationHelper.showClassNotification(
                    requireContext(),
                    9999,
                    "Sample Class — Room 101",
                    "Reminders are working offline",
                    prefs.getReminderMinutes()
            );
            Toast.makeText(requireContext(), "Test alert sent", Toast.LENGTH_SHORT).show();
        });

        v.findViewById(R.id.rowBattery).setOnClickListener(x -> {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.fromParts("package", requireContext().getPackageName(), null));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Open App Info → Battery → Unrestricted", Toast.LENGTH_LONG).show();
            }
        });

        v.findViewById(R.id.rowClearData).setOnClickListener(x ->
                new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                        .setTitle("Clear timetable?")
                        .setMessage("Removes all saved classes and cancels scheduled reminders.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Clear", (d, w) -> {
                            CloyDbHelper.get(requireContext()).clearAllClasses();
                            AlarmScheduler.cancelAll(requireContext());
                            Toast.makeText(requireContext(), "Timetable cleared", Toast.LENGTH_SHORT).show();
                        })
                        .show());

        swReminders.setChecked(prefs.isRemindersEnabled());
        swReminders.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setRemindersEnabled(checked);
            AlarmScheduler.rescheduleAll(requireContext());
        });

        swExamPause.setChecked(prefs.isExamPauseEnabled());
        swExamPause.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setExamPauseEnabled(checked);
            AlarmScheduler.rescheduleAll(requireContext());
        });

        swFeeAlert.setChecked(prefs.isFeeAlertEnabled());
        swFeeAlert.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setFeeAlertEnabled(checked);
            AlarmScheduler.rescheduleAll(requireContext());
        });

        refresh();
        return v;
    }

    private void refresh() {
        String name = prefs.getUserName();
        tvPrefName.setText(name.isEmpty() ? "Not set (uses time greeting)" : name);

        String style = prefs.getGreetingStyle();
        String styleLabel = "Time-based (auto)";
        if ("hey".equals(style)) styleLabel = "Hey + Name";
        else if ("hi".equals(style)) styleLabel = "Hi + Name";
        else if ("plain".equals(style)) styleLabel = "Name only";
        tvPrefGreeting.setText(styleLabel + " · \"" + GreetingUtil.formatGreeting(name, style) + "\"");

        tvPrefRole.setText(prefs.isFaculty() ? "Faculty (single sheet)" : "Student (2–3 sheets)");
        tvPrefLead.setText(prefs.getReminderMinutes() + " min before your next class");

        String theme = prefs.getThemeMode();
        tvPrefTheme.setText("dark".equals(theme) ? "Dark" : ("system".equals(theme) ? "Follow system" : "Light"));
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
                    refresh();
                })
                .show();
    }

    private void showLeadDialog() {
        String[] labels = {"5 min before", "10 min before", "15 min before", "20 min before"};
        int[] values = {5, 10, 15, 20};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Notify before class")
                .setItems(labels, (d, which) -> {
                    prefs.setReminderMinutes(values[which]);
                    AlarmScheduler.rescheduleAll(requireContext());
                    refresh();
                })
                .show();
    }

    private void showThemeDialog() {
        String[] labels = {"Light", "Dark", "Follow system"};
        String[] values = {"light", "dark", "system"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Theme")
                .setItems(labels, (d, which) -> {
                    prefs.setThemeMode(values[which]);
                    CloyApp.applyTheme(values[which]);
                    refresh();
                })
                .show();
    }
}
