package app.cloy.devnote;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import app.cloy.R;
import app.cloy.ui.CloyTheme;

/**
 * #5 Fade & Redraw Glow — "DESIGNED BY R. Naga Abisheik" signature.
 * Tapping lifts the letters softly as they dissolve into twinkling stardust,
 * pauses quietly, then smoothly redraws left-to-right with a gentle glow pop.
 * Zero hidden messages or scrambling.
 */
public class GravitySignatureView extends LinearLayout {
    private static String creditName() {
        return CreditGuard.name();
    }

    private static final class Spark {
        float x, y, vx, vy, r, alpha;
        int color;
    }

    private final List<TextView> letterViews = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();

    private TextView eyebrowTv;
    private View lineLeft, lineRight;
    private LinearLayout lettersRow;
    private boolean darkSkyMode = false;
    private boolean busy = false;
    private float textSizeSp = 22f;
    private Runnable onDropListener;
    private Runnable onCompleteListener;
    private Runnable redrawRunnable;
    private Runnable finishRunnable;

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
        setWillNotDraw(false);
        sparkPaint.setStyle(Paint.Style.FILL);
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
        eyebrowTv.setText(CreditGuard.eyebrow());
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

        lettersRow = new LinearLayout(getContext());
        lettersRow.setOrientation(HORIZONTAL);
        lettersRow.setGravity(Gravity.CENTER);
        lettersRow.setClipChildren(false);
        lettersRow.setClipToPadding(false);

        String name = creditName();
        Typeface cursive = Typeface.create("cursive", Typeface.BOLD);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            TextView tv = new TextView(getContext());
            tv.setText(c == ' ' ? "\u00A0" : String.valueOf(c));
            tv.setTypeface(cursive, Typeface.BOLD);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
            tv.setIncludeFontPadding(false);
            letterViews.add(tv);
            lettersRow.addView(tv);
        }

        addView(lettersRow);
        applyStyle();
    }

    private boolean isEffectiveDark() {
        boolean isSysDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return darkSkyMode || isSysDark;
    }

    private int[] currentPalette() {
        boolean dark = isEffectiveDark();
        boolean sunset = CloyTheme.isSunset(getContext());
        if (dark) {
            return sunset
                    ? new int[]{Color.parseColor("#FDBA74"), Color.parseColor("#F472B6"), Color.parseColor("#C4B5FD")}
                    : new int[]{Color.parseColor("#A5B4FC"), Color.parseColor("#38BDF8"), Color.parseColor("#5EEAD4")};
        }
        return sunset
                ? new int[]{Color.parseColor("#EA580C"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                : new int[]{Color.parseColor("#312E81"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};
    }

    private void applyStyle() {
        boolean dark = isEffectiveDark();
        boolean sunset = CloyTheme.isSunset(getContext());

        int lineCol = dark
                ? (sunset ? Color.argb(115, 244, 114, 182) : Color.argb(115, 125, 211, 252))
                : Color.argb(72, 100, 116, 139);
        int eyeCol = dark
                ? (sunset ? Color.argb(210, 253, 186, 116) : Color.argb(210, 165, 180, 252))
                : ContextCompat.getColor(getContext(), R.color.cloy_text_tertiary);

        lineLeft.setBackgroundColor(lineCol);
        lineRight.setBackgroundColor(lineCol);
        eyebrowTv.setTextColor(eyeCol);

        lettersRow.post(this::applyGradient);
    }

    private void applyGradient() {
        int totalW = lettersRow.getWidth();
        if (totalW <= 0) return;
        LinearGradient shared = new LinearGradient(0f, 0f, totalW, 0f, currentPalette(), null, Shader.TileMode.CLAMP);
        for (TextView tv : letterViews) {
            tv.getPaint().setShader(shared);
            tv.invalidate();
        }
    }

    public void triggerDrop() {
        if (busy || letterViews.isEmpty()) return;
        busy = true;
        if (onDropListener != null) onDropListener.run();

        float d = getResources().getDisplayMetrics().density;
        spawnSparks(d);

        // Phase 1: Softly lift & dissolve letters left-to-right
        DecelerateInterpolator fadeOut = new DecelerateInterpolator(1.3f);
        int n = letterViews.size();
        for (int i = 0; i < n; i++) {
            TextView tv = letterViews.get(i);
            tv.animate().cancel();
            tv.animate()
                    .alpha(0f)
                    .translationY(-10f * d)
                    .scaleX(0.8f)
                    .scaleY(0.8f)
                    .setStartDelay(i * 24L)
                    .setDuration(320L)
                    .setInterpolator(fadeOut)
                    .start();
        }

        // Phase 2: Quiet pause, then smoothly redraw left-to-right with gentle overshoot
        cancelPending();
        redrawRunnable = () -> {
            OvershootInterpolator drawIn = new OvershootInterpolator(1.45f);
            for (int i = 0; i < n; i++) {
                TextView tv = letterViews.get(i);
                tv.animate().cancel();
                tv.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(i * 42L)
                        .setDuration(480L)
                        .setInterpolator(drawIn)
                        .start();
            }
            finishRunnable = () -> {
                busy = false;
                if (onCompleteListener != null) onCompleteListener.run();
            };
            handler.postDelayed(finishRunnable, n * 42L + 520L);
        };
        handler.postDelayed(redrawRunnable, 950L);
    }

    private void spawnSparks(float d) {
        sparks.clear();
        int[] cols = currentPalette();
        float rowLeft = lettersRow.getLeft();
        float rowW = Math.max(120f * d, lettersRow.getWidth());
        float rowCy = lettersRow.getTop() + lettersRow.getHeight() * 0.5f;

        for (int i = 0; i < 36; i++) {
            Spark s = new Spark();
            s.x = rowLeft + rng.nextFloat() * rowW;
            s.y = rowCy + (rng.nextFloat() - 0.5f) * 24f * d;
            s.vx = (rng.nextFloat() - 0.5f) * 1.4f * d;
            s.vy = -(0.45f + rng.nextFloat() * 1.25f) * d;
            s.r = (1.3f + rng.nextFloat() * 2.1f) * d;
            s.alpha = 0.85f + rng.nextFloat() * 0.15f;
            s.color = cols[i % cols.length];
            sparks.add(s);
        }
        postInvalidateOnAnimation();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (sparks.isEmpty()) return;

        Iterator<Spark> it = sparks.iterator();
        while (it.hasNext()) {
            Spark s = it.next();
            s.x += s.vx;
            s.y += s.vy;
            s.alpha -= 0.018f;
            if (s.alpha <= 0.01f) {
                it.remove();
                continue;
            }
            sparkPaint.setColor(s.color);
            sparkPaint.setAlpha(Math.round(s.alpha * 255f));
            canvas.drawCircle(s.x, s.y, s.r, sparkPaint);
        }
        if (!sparks.isEmpty()) {
            postInvalidateOnAnimation();
        }
    }

    private void cancelPending() {
        if (redrawRunnable != null) {
            handler.removeCallbacks(redrawRunnable);
            redrawRunnable = null;
        }
        if (finishRunnable != null) {
            handler.removeCallbacks(finishRunnable);
            finishRunnable = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPending();
        sparks.clear();
        for (TextView tv : letterViews) tv.animate().cancel();
        busy = false;
        super.onDetachedFromWindow();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
