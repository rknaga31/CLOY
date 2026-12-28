package app.cloy.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.alarm.NotificationHelper;
import app.cloy.data.Prefs;
import app.cloy.util.TimeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class RemindersActivity extends AppCompatActivity {
    private Prefs prefs;
    private TextView tvPrefLead;

    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    AlarmScheduler.rescheduleAll(this);
                    sendTestNotification();
                } else {
                    Toast.makeText(this, "Enable Notifications in App Info to receive alerts", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminders);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

        prefs = new Prefs(this);
        tvPrefLead = findViewById(R.id.tvPrefLead);
        SwitchCompat swReminders = findViewById(R.id.swReminders);
        SwitchCompat swExamPause = findViewById(R.id.swExamPause);
        SwitchCompat swFeeAlert = findViewById(R.id.swFeeAlert);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.rowLeadTime).setOnClickListener(v -> showLeadDialog());

        findViewById(R.id.rowTestNotif).setOnClickListener(v -> {
            if (!NotificationHelper.canPostNotifications(this)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                } else {
                    Toast.makeText(this, "Enable Notifications in App Info", Toast.LENGTH_LONG).show();
                    try {
                        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                        startActivity(i);
                    } catch (Exception ignored) {}
                }
                return;
            }
            sendTestNotification();
            checkExactAlarmHint();
        });

        findViewById(R.id.rowBattery).setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.fromParts("package", getPackageName(), null));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(this, "Open App Info → Battery → Unrestricted", Toast.LENGTH_LONG).show();
            }
        });

        swReminders.setChecked(prefs.isRemindersEnabled());
        swReminders.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setRemindersEnabled(checked);
            AlarmScheduler.rescheduleAll(this);
            CloyWidgetProvider.updateAll(this);
        });

        swExamPause.setChecked(prefs.isExamPauseEnabled());
        swExamPause.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setExamPauseEnabled(checked);
            AlarmScheduler.rescheduleAll(this);
            CloyWidgetProvider.updateAll(this);
        });

        swFeeAlert.setChecked(prefs.isFeeAlertEnabled());
        swFeeAlert.setOnCheckedChangeListener((btn, checked) -> {
            prefs.setFeeAlertEnabled(checked);
            AlarmScheduler.rescheduleAll(this);
        });

        // Hide student tuition fee deadline row for Faculty
        if (prefs.isFaculty()) {
            findViewById(R.id.divFeeAlert).setVisibility(android.view.View.GONE);
            findViewById(R.id.rowFeeAlert).setVisibility(android.view.View.GONE);
        }

        refreshLead();
    }

    private void sendTestNotification() {
        NotificationHelper.showClassCardNotification(
                this,
                9999,
                "CSE207",
                prefs.isFaculty() ? "PG1" : "",
                "11312",
                "10:00 – 10:50 AM"
        );
        Toast.makeText(this, "Test alert sent", Toast.LENGTH_SHORT).show();
    }

    private void checkExactAlarmHint() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                        .setTitle("Allow on-time alerts")
                        .setMessage("Android may delay class reminders unless on-time alerts are turned on for CLOY.")
                        .setNegativeButton("Later", null)
                        .setPositiveButton("Allow", (d, w) -> {
                            try {
                                Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                                i.setData(Uri.fromParts("package", getPackageName(), null));
                                startActivity(i);
                            } catch (Exception ignored) {}
                        })
                        .show();
            }
        }
    }

    private void refreshLead() {
        tvPrefLead.setText(Prefs.formatLeadTime(prefs.getReminderMinutes()) + " before your next class");
    }

    private void showLeadDialog() {
        if (prefs.isFaculty()) {
            showFacultyLeadSheet();
            return;
        }
        String[] labels = {"5 min before", "10 min before", "15 min before", "20 min before"};
        int[] values = {5, 10, 15, 20};
        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Notify before class")
                .setItems(labels, (d, which) -> {
                    prefs.setReminderMinutes(values[which]);
                    AlarmScheduler.rescheduleAll(this);
                    CloyWidgetProvider.updateAll(this);
                    refreshLead();
                })
                .show();
    }

    private void showFacultyLeadSheet() {
        final int[] presets = {10, 15, 20, 30, 45, 60, 90, 120};
        final String[] chipLabels = {"10m", "15m", "20m", "30m", "45m", "1 hr", "1.5 hr", "2 hr"};
        final int[] draftMin = {Math.max(5, Math.min(180, prefs.getReminderMinutes()))};

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = getLayoutInflater().inflate(R.layout.sheet_faculty_lead_time, null);
        dialog.setContentView(sheet);
        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) bottomSheet.setBackgroundColor(Color.TRANSPARENT);
        });

        TextView tvBadge = sheet.findViewById(R.id.tvSheetLeadBadge);
        TextView tvHr = sheet.findViewById(R.id.tvCustomHr);
        TextView tvMin = sheet.findViewById(R.id.tvCustomMin);
        TextView tvPreview = sheet.findViewById(R.id.tvSheetFirePreview);
        LinearLayout row1 = sheet.findViewById(R.id.presetRow1);
        LinearLayout row2 = sheet.findViewById(R.id.presetRow2);
        TextView btnSave = sheet.findViewById(R.id.btnLeadSave);
        btnSave.setBackground(CloyTheme.makeAccentGradientButton(this, 13f));
        tvBadge.setTextColor(CloyTheme.accentColor(this));

        TextView[] chips = new TextView[presets.length];
        Runnable syncUi = () -> {
            int val = draftMin[0];
            tvBadge.setText(Prefs.formatLeadTime(val));
            tvHr.setText(String.valueOf(val / 60));
            tvMin.setText(String.valueOf(val % 60));
            int fireMin = Math.max(0, 660 - val);
            tvPreview.setText("For an 11:00 AM class, alert fires at " + TimeUtil.format12(fireMin));
            for (int i = 0; i < presets.length; i++) {
                boolean active = presets[i] == val;
                if (active) {
                    chips[i].setBackground(CloyTheme.makeAccentGradientButton(this, 12f));
                    chips[i].setTextColor(Color.WHITE);
                } else {
                    chips[i].setBackgroundResource(R.drawable.bg_card);
                    chips[i].setTextColor(ContextCompat.getColor(this, R.color.cloy_text));
                }
            }
        };

        int gap = UiDialogs.dp(this, 4);
        int padV = UiDialogs.dp(this, 9);
        for (int i = 0; i < presets.length; i++) {
            final int presetVal = presets[i];
            TextView chip = new TextView(this);
            chip.setText(chipLabels[i]);
            chip.setTextSize(12f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, padV, 0, padV);
            chip.setFontFeatureSettings("tnum");
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            int col = i % 4;
            lp.setMargins(col == 0 ? 0 : gap, 0, col == 3 ? 0 : gap, 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                draftMin[0] = presetVal;
                syncUi.run();
            });
            chips[i] = chip;
            (i < 4 ? row1 : row2).addView(chip);
        }

        sheet.findViewById(R.id.btnHrMinus).setOnClickListener(v -> {
            draftMin[0] = Math.max(5, draftMin[0] - 60);
            syncUi.run();
        });
        sheet.findViewById(R.id.btnHrPlus).setOnClickListener(v -> {
            draftMin[0] = Math.min(180, draftMin[0] + 60);
            syncUi.run();
        });
        sheet.findViewById(R.id.btnMinMinus).setOnClickListener(v -> {
            draftMin[0] = Math.max(5, draftMin[0] - 5);
            syncUi.run();
        });
        sheet.findViewById(R.id.btnMinPlus).setOnClickListener(v -> {
            draftMin[0] = Math.min(180, draftMin[0] + 5);
            syncUi.run();
        });
        sheet.findViewById(R.id.btnLeadCancel).setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            prefs.setReminderMinutes(draftMin[0]);
            AlarmScheduler.rescheduleAll(this);
            CloyWidgetProvider.updateAll(this);
            refreshLead();
            dialog.dismiss();
        });

        syncUi.run();
        dialog.show();
    }
}
