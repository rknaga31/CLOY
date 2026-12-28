package app.cloy.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.util.List;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.util.QrUtil;
import app.cloy.util.ShareCodeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class WelcomeActivity extends AppCompatActivity {
    private Prefs prefs;
    private String selectedRole = "student";
    private EditText etName;
    private TextView tvPreview, tvRoleHint, tvScanQrLabel, tvScanQrSub, tvImportCode;
    private TextView cardStudent, cardFaculty;
    private File pendingScanFile;
    private Uri pendingScanUri;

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
        prefs = new Prefs(this);

        if (prefs.isOnboarded()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_welcome);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));
        CloyTheme.startWordmarkShine(this, findViewById(R.id.tvWelcomeLogo));

        View activeDot = findViewById(R.id.welcomeDotActive);
        if (activeDot != null) activeDot.setBackground(CloyTheme.makeAccentGradientButton(this, 4f));

        TextView btnContinue = findViewById(R.id.btnContinue);
        btnContinue.setBackground(CloyTheme.makeAccentGradientButton(this, 26f));

        TextView tvCredit = findViewById(R.id.tvWelcomeCredit);
        if (tvCredit != null) {
            tvCredit.setText("Built for no reason, just to follow my heart.");
            tvCredit.setTypeface(null, android.graphics.Typeface.ITALIC);
        }

        etName = findViewById(R.id.etName);
        tvPreview = findViewById(R.id.tvGreetingPreview);
        tvRoleHint = findViewById(R.id.tvRoleHint);
        cardStudent = findViewById(R.id.cardStudent);
        cardFaculty = findViewById(R.id.cardFaculty);
        tvScanQrLabel = findViewById(R.id.tvScanQrLabel);
        tvScanQrSub = findViewById(R.id.tvScanQrSub);
        tvImportCode = findViewById(R.id.tvImportCode);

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

        findViewById(R.id.cardScanFriendQr).setOnClickListener(v ->
                UiDialogs.showQrSheet(
                        this,
                        null,
                        "faculty".equals(selectedRole),
                        this::requestCameraAndScanQr,
                        () -> pickQrImageLauncher.launch("image/*"),
                        this::finishWithImported
                ));

        tvImportCode.setOnClickListener(v ->
                UiDialogs.showPasteShareCodeDialog(this, "faculty".equals(selectedRole), this::finishWithImported));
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
            finishWithImported(decoded);
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't read a valid CLOY QR code", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishWithImported(ShareCodeUtil.DecodedShare decoded) {
        UiDialogs.confirmImportDecoded(this, decoded, 0, selectedRole, switchToQrRole -> {
            if (switchToQrRole && decoded.hasRole()) {
                selectedRole = decoded.role;
                updateRoleUI();
            }
            saveChoices();
            ShareCodeUtil.applyNames(this, decoded.subjectNames);
            CloyDbHelper.get(this).replaceAllClasses(decoded.entries);
            AlarmScheduler.rescheduleAll(this);
            CloyWidgetProvider.updateAll(this);
            Toast.makeText(this, UiDialogs.formatImportToast(decoded, switchToQrRole), Toast.LENGTH_SHORT).show();
            CosmicBurstView.queueCelebration();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    private void saveChoices() {
        prefs.setUserName(etName.getText().toString().trim());
        prefs.setRole(selectedRole);
        prefs.setOnboarded(true);
    }

    private void updateRoleUI() {
        boolean isStudent = "student".equals(selectedRole);
        GradientDrawable activePill = new GradientDrawable();
        activePill.setCornerRadius(UiDialogs.dp(this, 11));
        activePill.setColor(ContextCompat.getColor(this, R.color.cloy_surface_solid));

        int activeText = ContextCompat.getColor(this, R.color.cloy_text);
        int idleText = ContextCompat.getColor(this, R.color.cloy_text_tertiary);

        cardStudent.setBackground(isStudent ? activePill : null);
        cardStudent.setTextColor(isStudent ? activeText : idleText);
        cardFaculty.setBackground(!isStudent ? activePill : null);
        cardFaculty.setTextColor(!isStudent ? activeText : idleText);

        if (tvRoleHint != null) {
            tvRoleHint.setText(isStudent
                    ? "Merge 2–3 timetable screenshots"
                    : "Single timetable · built-in offline attendance");
        }
        if (tvScanQrLabel != null) {
            tvScanQrLabel.setText(isStudent
                    ? "Too lazy to upload? Make one friend do it."
                    : "Have a backup or colleague QR?");
        }
        if (tvScanQrSub != null) {
            tvScanQrSub.setText(isStudent
                    ? "Scan their QR in 2 seconds →"
                    : "Restore your schedule offline →");
        }
        if (tvImportCode != null) {
            tvImportCode.setText(isStudent
                    ? "Or paste a classmate's share code"
                    : "Or paste a backup or colleague's code");
        }
    }

    private void updateGreetingPreview() {
        String name = etName.getText().toString().trim();
        tvPreview.setText("Preview · " + GreetingUtil.formatGreeting(name, prefs.getGreetingStyle()));
    }
}
