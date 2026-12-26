package app.cloy.devnote;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import app.cloy.R;
import app.cloy.ui.CloyTheme;

/**
 * Pure playful word-scramble "DESIGNED BY R. Naga Abisheik" signature.
 * Tapping scrambles the letters through random characters with a gentle bounce,
 * then smoothly unscrambles left-to-right back into "R. Naga Abisheik".
 * Zero hidden messages or comedy notes.
 */
public class GravitySignatureView extends LinearLayout {
    private static final String NAME = "R. Naga Abisheik";
    private static final String GLYPHS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private final List<TextView> letterViews = new ArrayList<>();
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
    private int stepCount = 0;

    private final Runnable scrambleTick = new Runnable() {
        @Override
        public void run() {
            stepCount++;
            int n = NAME.length();
            // Total ~26 ticks @ 45ms ≈ 1.17s scramble + left-to-right lock-in
            int lockFromLeft = Math.max(0, stepCount - 10);
            boolean done = lockFromLeft >= n;

            for (int i = 0; i < n; i++) {
                char orig = NAME.charAt(i);
                TextView tv = letterViews.get(i);
                if (orig == ' ' || orig == '.') {
                    tv.setText(orig == ' ' ? "\u00A0" : ".");
                    tv.setTranslationY(0f);
                    continue;
                }
                if (i < lockFromLeft || done) {
                    tv.setText(String.valueOf(orig));
                    tv.animate().translationY(0f).rotation(0f).setDuration(120L).start();
                } else {
                    char r = GLYPHS.charAt(rng.nextInt(GLYPHS.length()));
                    tv.setText(String.valueOf(r));
                    float d = getResources().getDisplayMetrics().density;
                    tv.setTranslationY((rng.nextFloat() - 0.5f) * 6f * d);
                    tv.setRotation((rng.nextFloat() - 0.5f) * 14f);
                }
            }

            if (done) {
                busy = false;
                if (onCompleteListener != null) onCompleteListener.run();
            } else {
                handler.postDelayed(this, 48L);
            }
        }
    };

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

        lettersRow = new LinearLayout(getContext());
        lettersRow.setOrientation(HORIZONTAL);
        lettersRow.setGravity(Gravity.CENTER);
        lettersRow.setClipChildren(false);
        lettersRow.setClipToPadding(false);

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

        addView(lettersRow);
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

        lineLeft.setBackgroundColor(lineCol);
        lineRight.setBackgroundColor(lineCol);
        eyebrowTv.setTextColor(eyeCol);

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
        if (busy || letterViews.isEmpty()) return;
        busy = true;
        stepCount = 0;
        if (onDropListener != null) onDropListener.run();
        handler.removeCallbacks(scrambleTick);
        handler.post(scrambleTick);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(scrambleTick);
        for (TextView tv : letterViews) tv.animate().cancel();
        busy = false;
        super.onDetachedFromWindow();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
