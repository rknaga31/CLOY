package app.cloy.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import app.cloy.R;
import app.cloy.data.Prefs;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {
    private static final long SPLASH_MS = 1100L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable navigateRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        navigateRunnable = () -> {
            Prefs prefs = new Prefs(this);
            Intent next;
            if (!prefs.isIntroSeen() && !prefs.isOnboarded()) {
                next = new Intent(this, IntroActivity.class);
            } else if (!prefs.isOnboarded()) {
                next = new Intent(this, WelcomeActivity.class);
            } else {
                next = new Intent(this, MainActivity.class);
            }
            startActivity(next);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        };
        handler.postDelayed(navigateRunnable, SPLASH_MS);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (navigateRunnable != null) handler.removeCallbacks(navigateRunnable);
    }
}
