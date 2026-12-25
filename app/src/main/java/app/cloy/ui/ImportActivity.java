package app.cloy.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.VisionParser;

public class ImportActivity extends AppCompatActivity {
    private Prefs prefs;
    private final Uri[] slotUris = new Uri[3];
    private int activeSlot = 0;
    private boolean fromWelcome = false;

    private ImageView img1, img2, img3;
    private TextView badge1, badge2, badge3, tvApiStatus, tvError, tvScanHint;
    private ProgressBar progressScan;
    private MaterialButton btnDetect;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> imagePicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    slotUris[activeSlot] = uri;
                    refreshSlotUI();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import);

        prefs = new Prefs(this);
        fromWelcome = getIntent().getBooleanExtra("from_welcome", false);

        ImageView btnBack = findViewById(R.id.btnBack);
        LinearLayout slot1Card = findViewById(R.id.slot1Card);
        LinearLayout slot2Card = findViewById(R.id.slot2Card);
        LinearLayout slot3Card = findViewById(R.id.slot3Card);
        img1 = findViewById(R.id.imgSlot1);
        img2 = findViewById(R.id.imgSlot2);
        img3 = findViewById(R.id.imgSlot3);
        badge1 = findViewById(R.id.badgeSlot1);
        badge2 = findViewById(R.id.badgeSlot2);
        badge3 = findViewById(R.id.badgeSlot3);
        tvApiStatus = findViewById(R.id.tvApiStatus);
        tvError = findViewById(R.id.tvScanError);
        tvScanHint = findViewById(R.id.tvScanningHint);
        progressScan = findViewById(R.id.progressScan);
        btnDetect = findViewById(R.id.btnDetect);

        // Adapt cleanly for Faculty vs Student
        if (prefs.isFaculty()) {
            ((TextView) findViewById(R.id.tvUploadHeading)).setText("Add your faculty timetable");
            ((TextView) findViewById(R.id.tvUploadSub)).setText("Faculty only need 1 screenshot. CLOY reads your classes, times, and rooms automatically.");
            ((TextView) findViewById(R.id.tvSlot1Title)).setText("Faculty Timetable Sheet");
            ((TextView) findViewById(R.id.tvSlot1Sub)).setText("Classes, sections & rooms");
            slot2Card.setVisibility(View.GONE);
        }

        btnBack.setOnClickListener(v -> finish());

        slot1Card.setOnClickListener(v -> { activeSlot = 0; imagePicker.launch("image/*"); });
        slot2Card.setOnClickListener(v -> { activeSlot = 1; imagePicker.launch("image/*"); });
        slot3Card.setOnClickListener(v -> { activeSlot = 2; imagePicker.launch("image/*"); });

        findViewById(R.id.cardApiKey).setOnClickListener(v ->
                UiDialogs.showApiKeyDialog(this, prefs, this::refreshApiStatus));

        findViewById(R.id.cardPasteCode).setOnClickListener(v ->
                UiDialogs.showPasteShareCodeDialog(this, entries -> {
                    CloyDbHelper.get(this).replaceAllClasses(entries);
                    AlarmScheduler.rescheduleAll(this);
                    Toast.makeText(this, "Imported " + entries.size() + " classes", Toast.LENGTH_SHORT).show();
                    goToMain();
                }));

        findViewById(R.id.tvSkipManual).setOnClickListener(v -> goToMain());

        btnDetect.setOnClickListener(v -> runDetection());

        refreshSlotUI();
        refreshApiStatus();
    }

    private void refreshSlotUI() {
        applySlot(img1, badge1, slotUris[0]);
        applySlot(img2, badge2, slotUris[1]);
        applySlot(img3, badge3, slotUris[2]);
    }

    private void applySlot(ImageView img, TextView badge, Uri uri) {
        if (uri != null) {
            img.setPadding(0, 0, 0, 0);
            img.setImageURI(uri);
            badge.setText("Added");
            badge.setBackgroundResource(R.drawable.bg_pill_ok);
            badge.setTextColor(ContextCompat.getColor(this, R.color.cloy_ok_text));
        } else {
            int p = UiDialogs.dp(this, 15);
            img.setPadding(p, p, p, p);
            img.setImageResource(R.drawable.ic_upload);
            badge.setText("Add");
            badge.setBackgroundResource(R.drawable.bg_pill_muted);
            badge.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_secondary));
        }
    }

    private void refreshApiStatus() {
        String key = prefs.getGeminiApiKey();
        if (key.isEmpty()) {
            tvApiStatus.setText("Not set — tap to add Gemini API key");
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_secondary));
        } else {
            String masked = key.length() > 8 ? key.substring(0, 4) + "••••" + key.substring(key.length() - 4) : "Saved";
            tvApiStatus.setText("Ready (" + masked + ") · stored on device");
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.cloy_ok_text));
        }
    }

    private void runDetection() {
        List<Uri> chosen = new ArrayList<>();
        for (Uri u : slotUris) {
            if (u != null) chosen.add(u);
        }
        if (chosen.isEmpty()) {
            showError("Please upload at least 1 timetable image first.");
            return;
        }
        String key = prefs.getGeminiApiKey();
        if (key.isEmpty()) {
            showError("Add your Gemini API key above to scan images automatically, or tap 'Start empty & add classes manually'.");
            return;
        }

        tvError.setVisibility(View.GONE);
        setLoading(true);

        boolean isFaculty = prefs.isFaculty();
        executor.execute(() -> {
            try {
                List<ClassEntry> parsed = VisionParser.parseImages(this, chosen, isFaculty, key);
                runOnUiThread(() -> {
                    setLoading(false);
                    if (parsed.isEmpty()) {
                        showError("No classes detected in those images. Try clearer screenshots or add classes manually.");
                        return;
                    }
                    Intent intent = new Intent(this, ReviewActivity.class);
                    intent.putExtra("entries", (Serializable) new ArrayList<>(parsed));
                    startActivity(intent);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showError(e.getMessage() == null ? "Could not scan images. Check your internet and API key." : e.getMessage());
                });
            }
        });
    }

    private void setLoading(boolean loading) {
        progressScan.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvScanHint.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnDetect.setEnabled(!loading);
        btnDetect.setText(loading ? "Scanning..." : "Detect & Preview Schedule");
    }

    private void showError(String msg) {
        tvError.setText(msg);
        tvError.setVisibility(View.VISIBLE);
    }

    private void goToMain() {
        if (fromWelcome) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
