package app.cloy.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import app.cloy.R;
import app.cloy.data.Prefs;
import app.cloy.devnote.GravitySignatureView;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {
    private static final long SPLASH_MS = 2500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueAnimator colorShiftAnim;
    private Runnable navigateRunnable;
    private CloySilkFlowView silkFlowView;
    private boolean silkPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

        if (!app.cloy.devnote.CreditGuard.verifyOrBlock(this)) {
            return;
        }

        TextView tvWordmark = findViewById(R.id.tvSplashWordmark);
        View sigRow = findViewById(R.id.sigRow);

        FrameLayout contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null && contentRoot.getChildCount() > 0
                && contentRoot.getChildAt(0) instanceof FrameLayout) {
            FrameLayout splashRoot = (FrameLayout) contentRoot.getChildAt(0);
            silkFlowView = new CloySilkFlowView(this);
            // Insert between wordmark and signature so sigRow stays crisp and tappable on top
            int insertIdx = Math.max(0, splashRoot.getChildCount() - 1);
            splashRoot.addView(silkFlowView, insertIdx,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }

        if (tvWordmark != null) {
            tvWordmark.setAlpha(0f);
            tvWordmark.animate().alpha(1f).setDuration(260L).start();
            tvWordmark.post(() -> startMildColorShift(tvWordmark));
        }
        if (sigRow != null) {
            sigRow.setAlpha(0f);
            sigRow.animate().alpha(1f).setStartDelay(160L).setDuration(300L).start();
            if (sigRow instanceof GravitySignatureView) {
                GravitySignatureView sig = (GravitySignatureView) sigRow;
                sig.setOnDropListener(() -> {
                    if (navigateRunnable != null) handler.removeCallbacks(navigateRunnable);
                    if (silkFlowView != null && tvWordmark != null) {
                        silkPlaying = true;
                        silkFlowView.play(tvWordmark, sigRow, () -> {
                            silkPlaying = false;
                            if (!isFinishing() && !isDestroyed() && navigateRunnable != null) {
                                handler.removeCallbacks(navigateRunnable);
                                handler.postDelayed(navigateRunnable, 750L);
                            }
                        });
                    }
                });
                sig.setOnCompleteListener(() -> {
                    if (silkPlaying) return;
                    if (!isFinishing() && !isDestroyed() && navigateRunnable != null) {
                        handler.removeCallbacks(navigateRunnable);
                        handler.postDelayed(navigateRunnable, 650L);
                    }
                });
            }
        }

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

    /** Mild, velvety palette drift across Cloy — zero white glare streak, zero flash. */
    private void startMildColorShift(TextView tv) {
        if (isFinishing() || isDestroyed()) return;
        float w = Math.max(120f, tv.getWidth());
        boolean sunset = CloyTheme.isSunset(this);
        int[] colors = sunset
                ? new int[]{
                        Color.parseColor("#EA580C"),
                        Color.parseColor("#DB2777"),
                        Color.parseColor("#7C3AED"),
                        Color.parseColor("#DB2777"),
                        Color.parseColor("#EA580C")}
                : new int[]{
                        Color.parseColor("#3730A3"),
                        Color.parseColor("#4F46E5"),
                        Color.parseColor("#0284C7"),
                        Color.parseColor("#0D9488"),
                        Color.parseColor("#3730A3")};

        float span = w * 2.2f;
        LinearGradient shader = new LinearGradient(0f, 0f, span, 0f, colors, null, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        tv.getPaint().setShader(shader);

        colorShiftAnim = ValueAnimator.ofFloat(0f, -span * 0.45f);
        colorShiftAnim.setDuration(2600L);
        colorShiftAnim.setRepeatMode(ValueAnimator.REVERSE);
        colorShiftAnim.setRepeatCount(ValueAnimator.INFINITE);
        colorShiftAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        colorShiftAnim.addUpdateListener(va -> {
            matrix.setTranslate((float) va.getAnimatedValue(), 0f);
            shader.setLocalMatrix(matrix);
            tv.invalidate();
        });
        colorShiftAnim.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (navigateRunnable != null) handler.removeCallbacks(navigateRunnable);
        if (colorShiftAnim != null) colorShiftAnim.cancel();
        if (silkFlowView != null) silkFlowView.cancel();
        View wordmark = findViewById(R.id.tvSplashWordmark);
        View sigRow = findViewById(R.id.sigRow);
        if (wordmark != null) wordmark.animate().cancel();
        if (sigRow != null) sigRow.animate().cancel();
    }
}
