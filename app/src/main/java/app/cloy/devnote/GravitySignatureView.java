package app.cloy.devnote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import app.cloy.R;
import app.cloy.ui.CloyTheme;

/**
 * Self-contained "DESIGNED BY R. Naga Abisheik" Gravity Drop & Bounce signature.
 * Tapping pops every letter upward, tumbles them down to bounce at the bottom,
 * reveals a hidden rotating funny note right behind the name, and rewinds home.
 */
public class GravitySignatureView extends LinearLayout {
    private static final String NAME = "R. Naga Abisheik";
    private static final String PREF_NAME = "cloy_devnote_prefs";
    private static final String KEY_DROPS = "sig_drop_count";
    private static final String KEY_JOKE_IDX = "sig_joke_idx";
    private static final long DROP_HOLD_MS = 3200L;
    private static final long MAX_DROP_MS = 1400L;

    private static final String[] JOKES = new String[]{
            "Yes, I checked all 76 Day Orders by hand.",
            "8th Block signal died. This app didn’t.",
            "Running on 12% battery & pure stubbornness.",
            "If you made it to 9 AM on time, you’re welcome.",
            "Your CR can finally breathe in peace.",
            "Zero ads. Zero Wi-Fi. Zero excuses for being late.",
            "Two screenshots felt like way too much cardio.",
            "Totally not a bot. (Probably.)",
            "Even my alarms take Sundays off.",
            "Made so you stop asking “what room?”",
            "No laptop left sweating in the hostel required.",
            "Warning: may accidentally improve attendance.",
            "Plot twist: you still have to walk to the room."
    };

    private final List<TextView> letterViews = new ArrayList<>();
    private final Random rng = new Random();
    private TextView eyebrowTv;
    private View lineLeft, lineRight;
    private TextView jokeTv;
    private LinearLayout lettersRow;
    private ValueAnimator physicsAnim;
    private boolean darkSkyMode = false;
    private boolean busy = false;
    private boolean landed = false;
    private float textSizeSp = 22f;
    private Runnable onDropListener;
    private Runnable onCompleteListener;
    private Runnable autoRewindRunnable;

    public GravitySignatureView(Context context) {
        this(context, null);
    }

    public GravitySignatureView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipChildren(false);
        setClipToPadding(false);
        setClickable(true);
        setFocusable(true);
        build();
        setOnClickListener(v -> triggerDrop());
    }

    public void setDarkSkyMode(boolean darkSky) {
        this.darkSkyMode = darkSky;
        applyStyle();
    }

    public void setNameSizeSp(float sp) {
        this.textSizeSp = sp;
        for (TextView tv : letterViews) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        }
        lettersRow.post(this::applyGradient);
    }

    public void setOnDropListener(Runnable listener) {
        this.onDropListener = listener;
    }

    public void setOnCompleteListener(Runnable listener) {
        this.onCompleteListener = listener;
    }

    private void build() {
        removeAllViews();
        letterViews.clear();

        // Eyebrow row: ── DESIGNED BY ──
        LinearLayout eyeRow = new LinearLayout(getContext());
        eyeRow.setOrientation(HORIZONTAL);
        eyeRow.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams erlp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        erlp.bottomMargin = dp(2);
        eyeRow.setLayoutParams(erlp);

        lineLeft = new View(getContext());
        LayoutParams llp = new LayoutParams(dp(18), dp(1));
        llp.rightMargin = dp(8);
        lineLeft.setLayoutParams(llp);

        eyebrowTv = new TextView(getContext());
        eyebrowTv.setText("DESIGNED BY");
        eyebrowTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        eyebrowTv.setTypeface(null, Typeface.BOLD);
        eyebrowTv.setLetterSpacing(0.24f);

        lineRight = new View(getContext());
        LayoutParams rlp = new LayoutParams(dp(18), dp(1));
        rlp.leftMargin = dp(8);
        lineRight.setLayoutParams(rlp);

        eyeRow.addView(lineLeft);
        eyeRow.addView(eyebrowTv);
        eyeRow.addView(lineRight);
        addView(eyeRow);

        // Reveal zone: hidden joke BEHIND the falling cursive letters
        FrameLayout revealZone = new FrameLayout(getContext());
        revealZone.setClipChildren(false);
        revealZone.setClipToPadding(false);
        LayoutParams zlp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        zlp.topMargin = dp(1);
        revealZone.setLayoutParams(zlp);

        jokeTv = new TextView(getContext());
        jokeTv.setGravity(Gravity.CENTER);
        jokeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        jokeTv.setTypeface(null, Typeface.BOLD);
        jokeTv.setAlpha(0f);
        jokeTv.setPadding(dp(12), dp(2), dp(12), dp(2));
        FrameLayout.LayoutParams jlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        jokeTv.setLayoutParams(jlp);

        lettersRow = new LinearLayout(getContext());
        lettersRow.setOrientation(HORIZONTAL);
        lettersRow.setGravity(Gravity.CENTER);
        lettersRow.setClipChildren(false);
        lettersRow.setClipToPadding(false);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        lettersRow.setLayoutParams(flp);

        Typeface cursive = Typeface.create("cursive", Typeface.BOLD);
        for (int i = 0; i < NAME.length(); i++) {
            char c = NAME.charAt(i);
            TextView tv = new TextView(getContext());
            tv.setText(c == ' ' ? "\u00A0" : String.valueOf(c));
            tv.setTypeface(cursive, Typeface.BOLD);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
            tv.setIncludeFontPadding(false);
            letterViews.add(tv);
            lettersRow.addView(tv);
        }

        revealZone.addView(jokeTv);
        revealZone.addView(lettersRow);
        addView(revealZone);

        applyStyle();
    }

    private void applyStyle() {
        boolean isSysDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = darkSkyMode || isSysDark;
        boolean sunset = CloyTheme.isSunset(getContext());

        int lineCol = dark
                ? (sunset ? Color.argb(115, 244, 114, 182) : Color.argb(115, 125, 211, 252))
                : Color.argb(72, 100, 116, 139);
        int eyeCol = dark
                ? (sunset ? Color.argb(210, 253, 186, 116) : Color.argb(210, 165, 180, 252))
                : ContextCompat.getColor(getContext(), R.color.cloy_text_tertiary);
        int jokeCol = dark ? Color.WHITE : ContextCompat.getColor(getContext(), R.color.cloy_text);

        lineLeft.setBackgroundColor(lineCol);
        lineRight.setBackgroundColor(lineCol);
        eyebrowTv.setTextColor(eyeCol);
        jokeTv.setTextColor(jokeCol);

        lettersRow.post(this::applyGradient);
    }

    private void applyGradient() {
        int totalW = lettersRow.getWidth();
        if (totalW <= 0) return;
        boolean isSysDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = darkSkyMode || isSysDark;
        boolean sunset = CloyTheme.isSunset(getContext());

        int[] cols;
        if (dark) {
            cols = sunset
                    ? new int[]{Color.parseColor("#FDBA74"), Color.parseColor("#F472B6"), Color.parseColor("#C4B5FD")}
                    : new int[]{Color.parseColor("#A5B4FC"), Color.parseColor("#38BDF8"), Color.parseColor("#5EEAD4")};
        } else {
            cols = sunset
                    ? new int[]{Color.parseColor("#EA580C"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                    : new int[]{Color.parseColor("#312E81"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};
        }

        LinearGradient shared = new LinearGradient(0f, 0f, totalW, 0f, cols, null, Shader.TileMode.CLAMP);
        for (TextView tv : letterViews) {
            tv.getPaint().setShader(shared);
            tv.invalidate();
        }
    }

    public void triggerDrop() {
        if (letterViews.isEmpty()) return;
        if (busy) {
            // Allow tapping again once landed to rewind early if user finished reading.
            if (landed) {
                cancelAutoRewind();
                rewindHome();
            }
            return;
        }
        busy = true;
        landed = false;
        cancelAutoRewind();
        if (onDropListener != null) onDropListener.run();

        jokeTv.setText(nextJokeLine());
        jokeTv.animate().cancel();
        jokeTv.setAlpha(0f);
        jokeTv.animate().alpha(1f).setStartDelay(180L).setDuration(260L).start();

        int n = letterViews.size();
        float d = getResources().getDisplayMetrics().density;
        float floor = 44f * d;

        final float[] x = new float[n];
        final float[] y = new float[n];
        final float[] vx = new float[n];
        final float[] vy = new float[n];
        final float[] rot = new float[n];
        final float[] vr = new float[n];
        final boolean[] rest = new boolean[n];

        for (int i = 0; i < n; i++) {
            vx[i] = (rng.nextFloat() - 0.5f) * 3.8f * d;
            vy[i] = -(2.8f + rng.nextFloat() * 3.2f) * d;
            vr[i] = (rng.nextFloat() - 0.5f) * 14f;
        }

        final long startMs = SystemClock.uptimeMillis();
        final long[] lastMs = new long[]{startMs};
        if (physicsAnim != null) physicsAnim.cancel();
        physicsAnim = ValueAnimator.ofFloat(0f, 1f);
        physicsAnim.setDuration(MAX_DROP_MS + 400L);
        physicsAnim.addUpdateListener(va -> {
            long now = SystemClock.uptimeMillis();
            float dtMs = Math.max(4f, Math.min(36f, now - lastMs[0]));
            lastMs[0] = now;
            float dtScale = dtMs / 16.6667f;
            long elapsed = now - startMs;

            boolean allRest = true;
            for (int i = 0; i < n; i++) {
                if (!rest[i]) {
                    allRest = false;
                    vy[i] += 0.42f * d * dtScale;
                    x[i] += vx[i] * dtScale;
                    y[i] += vy[i] * dtScale;
                    rot[i] += vr[i] * dtScale;
                    if (y[i] >= floor) {
                        y[i] = floor;
                        vy[i] *= -0.44f;
                        vx[i] *= 0.72f;
                        vr[i] *= 0.65f;
                        if (Math.abs(vy[i]) < 0.65f * d) {
                            vy[i] = 0f;
                            rest[i] = true;
                        }
                    }
                }
                TextView tv = letterViews.get(i);
                tv.setTranslationX(x[i]);
                tv.setTranslationY(y[i]);
                tv.setRotation(rot[i]);
            }

            if (allRest || elapsed >= MAX_DROP_MS) {
                va.cancel();
                landed = true;
                autoRewindRunnable = this::rewindHome;
                postDelayed(autoRewindRunnable, DROP_HOLD_MS);
            }
        });
        physicsAnim.start();
    }

    private void cancelAutoRewind() {
        if (autoRewindRunnable != null) {
            removeCallbacks(autoRewindRunnable);
            autoRewindRunnable = null;
        }
    }

    private void rewindHome() {
        landed = false;
        cancelAutoRewind();
        jokeTv.animate().alpha(0f).setDuration(240L).start();
        OvershootInterpolator spring = new OvershootInterpolator(1.35f);
        int n = letterViews.size();
        for (int i = 0; i < n; i++) {
            TextView tv = letterViews.get(i);
            tv.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .rotation(0f)
                    .setStartDelay(i * 18L)
                    .setDuration(560L)
                    .setInterpolator(spring)
                    .start();
        }
        postDelayed(() -> {
            busy = false;
            if (onCompleteListener != null) onCompleteListener.run();
        }, n * 18L + 600L);
    }

    private String nextJokeLine() {
        SharedPreferences sp = getContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        int drops = sp.getInt(KEY_DROPS, 0) + 1;
        int idx = sp.getInt(KEY_JOKE_IDX, 0);
        String msg;
        if (drops == 5) {
            msg = "Stop it now — it’s already time, go to class!";
        } else if (drops == 10) {
            msg = "My letters are getting dizzy now.";
        } else if (drops == 15) {
            msg = "Nothing unlocks at Drop #100. (Or does it?)";
        } else if (drops % 5 == 0) {
            msg = "Seriously, go to class! Your room won’t wait.";
        } else {
            msg = JOKES[idx % JOKES.length];
            idx++;
        }
        sp.edit().putInt(KEY_DROPS, drops).putInt(KEY_JOKE_IDX, idx).apply();
        return msg;
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAutoRewind();
        if (physicsAnim != null) {
            physicsAnim.cancel();
            physicsAnim = null;
        }
        for (TextView tv : letterViews) tv.animate().cancel();
        jokeTv.animate().cancel();
        super.onDetachedFromWindow();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
