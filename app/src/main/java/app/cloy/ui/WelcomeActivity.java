package app.cloy.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;

public class WelcomeActivity extends AppCompatActivity {
    private Prefs prefs;
    private String selectedRole = "student";
    private EditText etName;
    private TextView tvPreview;
    private LinearLayout cardStudent, cardFaculty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);

        if (prefs.isOnboarded()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_welcome);

        etName = findViewById(R.id.etName);
        tvPreview = findViewById(R.id.tvGreetingPreview);
        cardStudent = findViewById(R.id.cardStudent);
        cardFaculty = findViewById(R.id.cardFaculty);
        MaterialButton btnContinue = findViewById(R.id.btnContinue);
        TextView tvImportCode = findViewById(R.id.tvImportCode);

        selectedRole = prefs.getRole();
        etName.setText(prefs.getUserName());
        updateRoleUI();
        updateGreetingPreview();

        etName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateGreetingPreview(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        cardStudent.setOnClickListener(v -> {
            selectedRole = "student";
            updateRoleUI();
        });
        cardFaculty.setOnClickListener(v -> {
            selectedRole = "faculty";
            updateRoleUI();
        });

        btnContinue.setOnClickListener(v -> {
            saveChoices();
            Intent intent = new Intent(this, ImportActivity.class);
            intent.putExtra("from_welcome", true);
            startActivity(intent);
            finish();
        });

        tvImportCode.setOnClickListener(v -> UiDialogs.showPasteShareCodeDialog(this, entries -> {
            saveChoices();
            CloyDbHelper.get(this).replaceAllClasses(entries);
            AlarmScheduler.rescheduleAll(this);
            Toast.makeText(this, "Imported " + entries.size() + " classes offline", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        }));
    }

    private void saveChoices() {
        prefs.setUserName(etName.getText().toString().trim());
        prefs.setRole(selectedRole);
        prefs.setOnboarded(true);
    }

    private void updateRoleUI() {
        boolean isStudent = "student".equals(selectedRole);
        cardStudent.setBackgroundResource(isStudent ? R.drawable.bg_card_selected : R.drawable.bg_card);
        cardFaculty.setBackgroundResource(!isStudent ? R.drawable.bg_card_selected : R.drawable.bg_card);
    }

    private void updateGreetingPreview() {
        String name = etName.getText().toString().trim();
        tvPreview.setText("Preview: " + GreetingUtil.formatGreeting(name, prefs.getGreetingStyle()));
    }
}
