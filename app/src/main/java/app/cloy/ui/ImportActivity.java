package app.cloy.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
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

import java.io.File;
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
import app.cloy.util.OfflineOcrParser;
import app.cloy.util.QrUtil;
import app.cloy.util.ShareCodeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class ImportActivity extends AppCompatActivity {
    private Prefs prefs;
    private final Uri[] slotUris = new Uri[3];
    private int activeSlot = 0;
    private boolean fromWelcome = false;

    private ImageView img1, img2, img3;
    private TextView badge1, badge2, badge3, tvError, tvScanHint;
    private ProgressBar progressScan;
    private MaterialButton btnDetect;
    private File pendingScanFile;
    private Uri pendingScanUri;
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

    private final ActivityResultLauncher<String> cameraPermLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted) launchCameraQr();
                else Toast.makeText(this, "Camera permission denied — pick a QR screenshot instead", Toast.LENGTH_LONG).show();
            }
    );

    private final ActivityResultLauncher<Uri> takePictureLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            saved -> {
                if (saved && pendingScanUri != null) importQrFromUri(pendingScanUri);
                if (pendingScanFile != null && pendingScanFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    pendingScanFile.delete();
                }
            }
    );

    private final ActivityResultLauncher<String> pickQrImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) importQrFromUri(uri);
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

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
        tvError = findViewById(R.id.tvScanError);
        tvScanHint = findViewById(R.id.tvScanningHint);
        progressScan = findViewById(R.id.progressScan);
        btnDetect = findViewById(R.id.btnDetect);

        View activeDot = findViewById(R.id.importDotActive);
        if (activeDot != null) activeDot.setBackground(CloyTheme.makeAccentGradientButton(this, 4f));

        if (prefs.isFaculty()) {
            ((TextView) findViewById(R.id.tvUploadHeading)).setText("Add your timetable.");
            ((TextView) findViewById(R.id.tvUploadSub)).setText("One clear screenshot — CLOY reads every section, time, and room offline.");
            ((TextView) findViewById(R.id.tvSlot1Title)).setText("Faculty Timetable Sheet");
            ((TextView) findViewById(R.id.tvSlot1Sub)).setText("Classes, sections & rooms");
            ((TextView) findViewById(R.id.tvQrCardTitle)).setText("Backup / Share QR");
            ((TextView) findViewById(R.id.tvQrCardSub)).setText("Save or restore your schedule offline");
            LinearLayout.LayoutParams s1lp = (LinearLayout.LayoutParams) slot1Card.getLayoutParams();
            s1lp.setMarginEnd(0);
            slot1Card.setLayoutParams(s1lp);
            slot2Card.setVisibility(View.GONE);
            slot3Card.setVisibility(View.GONE);
        }

        btnBack.setOnClickListener(v -> finish());

        slot1Card.setOnClickListener(v -> { activeSlot = 0; imagePicker.launch("image/*"); });
        slot2Card.setOnClickListener(v -> { activeSlot = 1; imagePicker.launch("image/*"); });
        slot3Card.setOnClickListener(v -> { activeSlot = 2; imagePicker.launch("image/*"); });

        View.OnClickListener openQrSheet = v ->
                UiDialogs.showQrSheet(
                        this,
                        CloyDbHelper.get(this).getAllClasses(),
                        this::requestCameraAndScanQr,
                        () -> pickQrImageLauncher.launch("image/*"),
                        this::importEntriesAndFinish
                );
        findViewById(R.id.cardPasteCode).setOnClickListener(openQrSheet);
        findViewById(R.id.btnImportScanQr).setOnClickListener(openQrSheet);
        findViewById(R.id.btnImportPasteCode).setOnClickListener(v ->
                UiDialogs.showPasteShareCodeDialog(this, this::importEntriesAndFinish));

        findViewById(R.id.tvSkipManual).setOnClickListener(v -> goToMain());

        btnDetect.setOnClickListener(v -> runDetection());

        refreshSlotUI();
    }

    private void requestCameraAndScanQr() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCameraQr();
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCameraQr() {
        try {
            pendingScanFile = QrUtil.createTempScanFile(this);
            pendingScanUri = QrUtil.tempScanUri(this, pendingScanFile);
            takePictureLauncher.launch(pendingScanUri);
        } catch (Exception e) {
            Toast.makeText(this, "Could not open camera — pick a QR screenshot instead", Toast.LENGTH_SHORT).show();
        }
    }

    private void importQrFromUri(Uri uri) {
        try {
            String raw = QrUtil.decodeFromUri(this, uri);
            ShareCodeUtil.DecodedShare decoded = ShareCodeUtil.decodeWithNames(raw);
            List<ClassEntry> entries = decoded.entries;
            if (entries.isEmpty()) {
                Toast.makeText(this, "QR code has no classes", Toast.LENGTH_SHORT).show();
                return;
            }
            importEntriesAndFinish(decoded);
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't read a valid CLOY QR code", Toast.LENGTH_SHORT).show();
        }
    }

    private void importEntriesAndFinish(ShareCodeUtil.DecodedShare decoded) {
        int existing = CloyDbHelper.get(this).getTotalClassCount();
        UiDialogs.confirmImportDecoded(this, decoded, existing, prefs.getRole(), switchToQrRole -> {
            if (switchToQrRole && decoded.hasRole()) {
                prefs.setRole(decoded.role);
            }
            ShareCodeUtil.applyNames(this, decoded.subjectNames);
            CloyDbHelper.get(this).replaceAllClasses(decoded.entries);
            AlarmScheduler.rescheduleAll(this);
            CloyWidgetProvider.updateAll(this);
            Toast.makeText(this, UiDialogs.formatImportToast(decoded, switchToQrRole), Toast.LENGTH_SHORT).show();
            CosmicBurstView.queueCelebration();
            goToMain();
        });
    }

    private void refreshSlotUI() {
        applySlot(img1, badge1, slotUris[0], 16);
        applySlot(img2, badge2, slotUris[1], 16);
        applySlot(img3, badge3, slotUris[2], 6);
    }

    private void applySlot(ImageView img, TextView badge, Uri uri, int idlePadDp) {
        if (uri != null) {
            img.setPadding(0, 0, 0, 0);
            img.setImageURI(uri);
            badge.setText("Added");
            badge.setBackgroundResource(R.drawable.bg_pill_ok);
            badge.setTextColor(ContextCompat.getColor(this, R.color.cloy_ok_text));
        } else {
            int p = UiDialogs.dp(this, idlePadDp);
            img.setPadding(p, p, p, p);
            img.setImageResource(R.drawable.ic_upload);
            badge.setText("Add");
            badge.setBackgroundResource(R.drawable.bg_pill_muted);
            badge.setTextColor(ContextCompat.getColor(this, R.color.cloy_text_secondary));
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

        tvError.setVisibility(View.GONE);
        setLoading(true);

        boolean isFaculty = prefs.isFaculty();
        executor.execute(() -> {
            try {
                OfflineOcrParser.ParseResult result = OfflineOcrParser.parseImagesWithReport(this, chosen, isFaculty);
                runOnUiThread(() -> {
                    setLoading(false);
                    if (result.entries.isEmpty()) {
                        showError("Couldn't find your timetable in those images. Try clearer screenshots, or tap 'Start empty & add classes manually'.");
                        return;
                    }
                    Intent intent = new Intent(this, ReviewActivity.class);
                    intent.putExtra("entries", (Serializable) new ArrayList<>(result.entries));
                    intent.putExtra("mismatch", result.mismatchDetected);
                    intent.putExtra("overlap_pct", result.overlapPct);
                    intent.putExtra("exact_sis", result.exactFromSisPortal);
                    startActivity(intent);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showError(e.getMessage() == null ? "Could not read images. Try clearer screenshots or add manually." : e.getMessage());
                });
            }
        });
    }

    private void setLoading(boolean loading) {
        progressScan.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvScanHint.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnDetect.setEnabled(!loading);
        btnDetect.setText(loading ? "Reading your timetable..." : "Build timetable");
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
