package app.cloy.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.alarm.NotificationHelper;
import app.cloy.data.Prefs;
import app.cloy.widget.CloyWidgetProvider;

public class RemindersActivity extends AppCompatActivity {
    private Prefs prefs;
    private TextView tvPrefLead;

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
            NotificationHelper.showClassCardNotification(
                    this,
                    9999,
                    "CSE207",
                    prefs.isFaculty() ? "PG1" : "",
                    "11312",
                    "10:00 – 10:50 AM"
            );
            Toast.makeText(this, "Test alert sent", Toast.LENGTH_SHORT).show();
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

    private void refreshLead() {
        tvPrefLead.setText(prefs.getReminderMinutes() + " min before your next class");
    }

    private void showLeadDialog() {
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
}
