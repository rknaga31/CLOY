package app.cloy.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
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
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.data.Prefs;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {
    private static final long SPLASH_MS = 1650L;
    private static final long LETTER_START_MS = 90L;
    private static final long LETTER_STAGGER_MS = 75L;
    private static final long LETTER_ANIM_MS = 360L;
    private static final long SHEEN_START_MS = 520L;
    private static final long SHEEN_ANIM_MS = 540L;
    private static final long SIG_ROW_START_MS = 400L;
    private static final long SIG_TYPE_START_MS = 480L;
    private static final long SIG_TYPE_DURATION_MS = 720L;

    private static final String SIG_PREFIX = "by ";
    private static final String SIG_NAME = "r. naga abisheik";
    private static final String SIG_DOT = ".";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ValueAnimator> runningAnimators = new ArrayList<>();
    private Runnable navigateRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));

        View wordmarkRow = findViewById(R.id.wordmarkRow);
        TextView[] letters = new TextView[]{
                findViewById(R.id.tvCloyC),
                findViewById(R.id.tvCloyL),
                findViewById(R.id.tvCloyO),
                findViewById(R.id.tvCloyY)
        };
        View sigRow = findViewById(R.id.sigRow);
        TextView tvSig = findViewById(R.id.tvSigText);

        // Prepare M1 wordmark letter-by-letter float reveal
        float density = getResources().getDisplayMetrics().density;
        float startY = 10f * density;
        PathInterpolator easeOut = new PathInterpolator(0.22f, 1f, 0.36f, 1f);

        for (int i = 0; i < letters.length; i++) {
            TextView tv = letters[i];
            tv.setAlpha(0f);
            tv.setTranslationY(startY);
            tv.setScaleX(0.92f);
            tv.setScaleY(0.92f);
            tv.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(LETTER_START_MS + i * LETTER_STAGGER_MS)
                    .setDuration(LETTER_ANIM_MS)
                    .setInterpolator(easeOut)
                    .start();
        }

        // Schedule silky diagonal sheen sweep across Cloy strokes
        wordmarkRow.post(() -> startSheenSweep(wordmarkRow, letters));

        // Prepare S6 tilted autograph letter-by-letter reveal (single TextView keeps true cursive kerning)
        int prefixColor = ContextCompat.getColor(this, R.color.cloy_text_tertiary);
        int nameColor = ContextCompat.getColor(this, R.color.cloy_text_secondary);
        int dotColor = ContextCompat.getColor(this, R.color.cloy_sig_accent);
        String fullSig = SIG_PREFIX + SIG_NAME + SIG_DOT;
        SpannableString span = new SpannableString(fullSig);
        span.setSpan(new ForegroundColorSpan(prefixColor), 0, SIG_PREFIX.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new AbsoluteSizeSpan(12, true), 0, SIG_PREFIX.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int nameStart = SIG_PREFIX.length();
        int nameEnd = nameStart + SIG_NAME.length();
        for (int i = nameStart; i < nameEnd; i++) {
            span.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        span.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), nameEnd, fullSig.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvSig.setText(span);

        sigRow.setTranslationY(4f * density);
        sigRow.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(SIG_ROW_START_MS)
                .setDuration(240L)
                .setInterpolator(easeOut)
                .start();

        startSignatureReveal(tvSig, fullSig, nameStart, nameEnd, prefixColor, nameColor, dotColor);

        // Navigate smoothly after ~1.65s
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

    private void startSheenSweep(View wordmarkRow, TextView[] letters) {
        if (isFinishing() || isDestroyed()) return;
        int totalW = wordmarkRow.getWidth();
        int totalH = wordmarkRow.getHeight();
        if (totalW <= 0) return;

        boolean sunset = CloyTheme.isSunset(this);
        int[] cols = sunset
                ? new int[]{
                        Color.parseColor("#EA580C"),
                        Color.parseColor("#F97316"),
                        Color.parseColor("#DB2777"),
                        Color.WHITE,
                        Color.parseColor("#7C3AED"),
                        Color.parseColor("#DB2777"),
                        Color.parseColor("#EA580C")}
                : new int[]{
                        Color.parseColor("#312E81"),
                        Color.parseColor("#4F46E5"),
                        Color.parseColor("#0284C7"),
                        Color.WHITE,
                        Color.parseColor("#0D9488"),
                        Color.parseColor("#4F46E5"),
                        Color.parseColor("#312E81")};

        float gradW = Math.max(totalW * 2.2f, 220f);
        float tilt = totalH * 0.18f;
        // One gradient + matrix per letter keeps true cursive spacing while shining together
        LinearGradient[] gradients = new LinearGradient[letters.length];
        Matrix[] matrices = new Matrix[letters.length];
        for (int i = 0; i < letters.length; i++) {
            gradients[i] = new LinearGradient(
                    0f, 0f, gradW, tilt, cols,
                    new float[]{0f, 0.22f, 0.38f, 0.50f, 0.62f, 0.78f, 1f},
                    Shader.TileMode.CLAMP);
            matrices[i] = new Matrix();
            letters[i].getPaint().setShader(gradients[i]);
            matrices[i].setTranslate(-letters[i].getLeft() - gradW * 0.25f, 0f);
            gradients[i].setLocalMatrix(matrices[i]);
            letters[i].invalidate();
        }

        ValueAnimator sheen = ValueAnimator.ofFloat(-gradW * 0.62f, totalW * 0.15f);
        sheen.setStartDelay(120L);
        sheen.setDuration(1100L);
        sheen.setInterpolator(new PathInterpolator(0.35f, 0f, 0.25f, 1f));
        sheen.addUpdateListener(anim -> {
            float x = (float) anim.getAnimatedValue();
            for (int i = 0; i < letters.length; i++) {
                TextView tv = letters[i];
                matrices[i].reset();
                matrices[i].setTranslate(x - tv.getLeft(), 0f);
                gradients[i].setLocalMatrix(matrices[i]);
                tv.invalidate();
            }
        });
        runningAnimators.add(sheen);
        sheen.start();
    }

    private void startSignatureReveal(
            TextView tvSig,
            String fullSig,
            int nameStart,
            int nameEnd,
            int prefixColor,
            int nameColor,
            int dotColor
    ) {
        int animatedCount = (nameEnd - nameStart) + 1; // includes trailing accent dot
        ValueAnimator typeAnim = ValueAnimator.ofFloat(0f, animatedCount + 1.2f);
        typeAnim.setStartDelay(SIG_TYPE_START_MS);
        typeAnim.setDuration(SIG_TYPE_DURATION_MS);
        typeAnim.setInterpolator(new DecelerateInterpolator(1.05f));
        typeAnim.addUpdateListener(anim -> {
            float progress = (float) anim.getAnimatedValue();
            SpannableString span = new SpannableString(fullSig);
            span.setSpan(new ForegroundColorSpan(prefixColor), 0, nameStart, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new AbsoluteSizeSpan(12, true), 0, nameStart, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            int baseAlpha = Color.alpha(nameColor);
            for (int i = nameStart; i < nameEnd; i++) {
                int idx = i - nameStart;
                float t = Math.max(0f, Math.min(1f, (progress - idx) / 1.4f));
                int alpha = Math.round(t * baseAlpha);
                int col = ColorUtils.setAlphaComponent(nameColor, alpha);
                span.setSpan(new ForegroundColorSpan(col), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            float dotT = Math.max(0f, Math.min(1f, (progress - (nameEnd - nameStart)) / 1.2f));
            int dotAlpha = Math.round(dotT * Color.alpha(dotColor));
            span.setSpan(
                    new ForegroundColorSpan(ColorUtils.setAlphaComponent(dotColor, dotAlpha)),
                    nameEnd, fullSig.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
            tvSig.setText(span);
        });
        runningAnimators.add(typeAnim);
        typeAnim.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (navigateRunnable != null) handler.removeCallbacks(navigateRunnable);
        // Also cancel any in-flight view property animations
        for (int id : new int[]{R.id.tvCloyC, R.id.tvCloyL, R.id.tvCloyO, R.id.tvCloyY, R.id.sigRow}) {
            View v = findViewById(id);
            if (v != null) v.animate().cancel();
        }
        for (ValueAnimator anim : runningAnimators) {
            anim.cancel();
        }
        runningAnimators.clear();
    }
}
