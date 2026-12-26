package app.cloy.ui;

import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import app.cloy.R;
import app.cloy.data.Prefs;

public class IntroActivity extends AppCompatActivity {
    public static final String FEEDBACK_EMAIL = "nagaabisheik.r@gmail.com";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_intro);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));
        CloyTheme.startWordmarkShine(this, findViewById(R.id.tvIntroLogo));

        TextView tvEmail = findViewById(R.id.tvIntroEmail);
        tvEmail.setPaintFlags(tvEmail.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);

        findViewById(R.id.rowIntroFeedback).setOnClickListener(v -> openFeedbackEmail());

        findViewById(R.id.btnIntroContinue).setOnClickListener(v -> {
            new Prefs(this).setIntroSeen(true);
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
        });
    }

    private void openFeedbackEmail() {
        try {
            Intent mail = new Intent(Intent.ACTION_SENDTO);
            mail.setData(Uri.parse("mailto:" + FEEDBACK_EMAIL));
            mail.putExtra(Intent.EXTRA_SUBJECT, "CLOY Feedback");
            startActivity(Intent.createChooser(mail, "Send feedback"));
        } catch (Exception e) {
            Toast.makeText(this, "Mail: " + FEEDBACK_EMAIL, Toast.LENGTH_LONG).show();
        }
    }
}
