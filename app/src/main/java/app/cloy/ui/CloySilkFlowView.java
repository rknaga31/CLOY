package app.cloy.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Pure visual overlay for the Splash opening screen.
 * Launches the 4 living letters of "Cloy" (C · l · o · y) from the bottom-right corner
 * along staggered sweeping curves with a soft mist wake, magnetic settle, gentle
 * micro-haptic ticks, and a breathing center halo — while matching the exact font,
 * size, position, and Aurora/Sunset palette of {@link SplashActivity}'s wordmark.
 */
public class CloySilkFlowView extends View {
    private static final String WORD = "Cloy";

    private static final class Glyph {
        final String ch;
        final int color;
        final long delayMs;
        final long durMs;
        final float p0x, p0y, p1x, p1y, p2x, p2y, p3x, p3y;
        final float startRotDeg;
        boolean arrived;

        Glyph(String ch, int color, long delayMs, long durMs,
              float p0x, float p0y, float p1x, float p1y,
              float p2x, float p2y, float p3x, float p3y,
              float startRotDeg) {
            this.ch = ch;
            this.color = color;
            this.delayMs = delayMs;
            this.durMs = durMs;
            this.p0x = p0x;
            this.p0y = p0y;
            this.p1x = p1x;
            this.p1y = p1y;
            this.p2x = p2x;
            this.p2y = p2y;
            this.p3x = p3x;
            this.p3y = p3y;
            this.startRotDeg = startRotDeg;
        }
    }

    private static final class Mist {
        float x, y, r, life;
        int color;
    }

    private final List<Glyph> glyphs = new ArrayList<>(4);
    private final List<Mist> particles = new ArrayList<>();
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mistPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix haloMatrix = new Matrix();
    private RadialGradient haloShader;
    private final Random rng = new Random();

    private boolean running = false;
    private boolean wordmarkRestored = false;
    private long startTimeNs = 0L;
    private float rippleCx, rippleCy;
    private float centerCx, centerCy;
    private long haloStartMs = -1L;
    private int accentColor;
    private int haloColor;
    private float density;
    private TextView targetWordmark;
    private Runnable onComplete;
    private boolean completionFired = false;

    public CloySilkFlowView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);

        textPaint.setTextAlign(Paint.Align.LEFT);
        mistPaint.setStyle(Paint.Style.FILL);
        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(1.5f * density);
        haloPaint.setStyle(Paint.Style.FILL);
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * Plays the soulful C · l · o · y silk arrival into the exact resting bounds of {@code wordmark}.
     */
    public void play(@NonNull TextView wordmark, @NonNull View tapOrigin, Runnable onComplete) {
        if (getWidth() <= 0 || getHeight() <= 0) {
            if (onComplete != null) onComplete.run();
            return;
        }
        cancel();

        this.targetWordmark = wordmark;
        this.onComplete = onComplete;
        this.completionFired = false;
        this.wordmarkRestored = false;
        this.haloStartMs = -1L;

        float W = getWidth();
        float H = getHeight();
        float d = density;

        // Match exact wordmark typeface, size, and bold flags
        textPaint.setTypeface(wordmark.getTypeface() != null
                ? wordmark.getTypeface()
                : Typeface.create("cursive", Typeface.BOLD));
        textPaint.setTextSize(wordmark.getTextSize());
        textPaint.setFakeBoldText(wordmark.getPaint().isFakeBoldText());
        textPaint.setLetterSpacing(wordmark.getLetterSpacing());

        int[] myLoc = new int[2];
        int[] wmLoc = new int[2];
        int[] tapLoc = new int[2];
        getLocationInWindow(myLoc);
        wordmark.getLocationInWindow(wmLoc);
        tapOrigin.getLocationInWindow(tapLoc);

        float textLeft = (wmLoc[0] - myLoc[0]) + wordmark.getPaddingLeft();
        float baselineY = (wmLoc[1] - myLoc[1]) + wordmark.getBaseline();

        centerCx = (wmLoc[0] - myLoc[0]) + wordmark.getWidth() * 0.5f;
        centerCy = (wmLoc[1] - myLoc[1]) + wordmark.getHeight() * 0.5f;
        rippleCx = (tapLoc[0] - myLoc[0]) + tapOrigin.getWidth() * 0.5f;
        rippleCy = (tapLoc[1] - myLoc[1]) + tapOrigin.getHeight() * 0.5f;

        // Palette matches SplashActivity's exact Aurora / Sunset wordmark colors
        boolean sunset = CloyTheme.isSunset(getContext());
        int[] glyphColors = sunset
                ? new int[]{
                        Color.parseColor("#EA580C"),
                        Color.parseColor("#F97316"),
                        Color.parseColor("#DB2777"),
                        Color.parseColor("#7C3AED")}
                : new int[]{
                        Color.parseColor("#3730A3"),
                        Color.parseColor("#4F46E5"),
                        Color.parseColor("#0284C7"),
                        Color.parseColor("#0D9488")};

        accentColor = sunset ? Color.parseColor("#DB2777") : Color.parseColor("#4F46E5");
        haloColor = sunset
                ? Color.argb(56, 219, 39, 119)
                : Color.argb(58, 79, 70, 229);
        haloShader = new RadialGradient(
                0f, 0f, 1f,
                Color.rgb(Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP);
        haloPaint.setShader(haloShader);

        // Compute exact cumulative advance positions so each glyph lands pixel-aligned
        glyphs.clear();
        for (int i = 0; i < WORD.length(); i++) {
            String ch = String.valueOf(WORD.charAt(i));
            float advBefore = i == 0 ? 0f : textPaint.measureText(WORD, 0, i);
            float p3x = textLeft + advBefore;
            float p3y = baselineY;

            // Gentle staggered lift from bottom-right corner with graceful airy arc
            float p0x = W - (26f + i * 10f) * d;
            float p0y = H - (56f - i * 6f) * d;
            float p1x = W + (18f - i * 32f) * d;
            float p1y = H * 0.42f - i * 18f * d;
            float p2x = W * 0.16f + i * 26f * d;
            float p2y = H * 0.18f + i * 24f * d;

            long delay = i * 165L;
            long dur = 1550L + i * 70L;
            float startRot = 28f - i * 16f;

            glyphs.add(new Glyph(ch, glyphColors[i], delay, dur,
                    p0x, p0y, p1x, p1y, p2x, p2y, p3x, p3y, startRot));
        }

        // Gently dissolve the static wordmark so the 4 living letters take flight cleanly
        wordmark.animate().cancel();
        wordmark.animate().alpha(0f).setDuration(140L).start();

        particles.clear();
        startTimeNs = System.nanoTime();
        running = true;
        setVisibility(VISIBLE);
        setAlpha(1f);
        postInvalidateOnAnimation();
    }

    public void cancel() {
        running = false;
        particles.clear();
        glyphs.clear();
        onComplete = null;
        haloStartMs = -1L;
        animate().cancel();
        if (targetWordmark != null) {
            targetWordmark.animate().cancel();
            targetWordmark.setAlpha(1f);
        }
        setVisibility(GONE);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (!running) return;

        float d = density;
        long elapsedMs = (System.nanoTime() - startTimeNs) / 1_000_000L;

        // 1. Soft touch ripple expanding from the tap under R. Naga Abisheik
        if (elapsedMs < 850L) {
            float rt = elapsedMs / 850f;
            float eased = 1f - (float) Math.pow(1f - rt, 3.0);
            float rad = (10f + 92f * eased) * d;
            int alpha = Math.round(140f * (1f - eased));
            ripplePaint.setColor(accentColor);
            ripplePaint.setAlpha(alpha);
            canvas.drawCircle(rippleCx, rippleCy, rad, ripplePaint);
        }

        // 2. Delicate breathing halo bloom when the final letter 'y' settles at center
        boolean haloActive = false;
        if (haloStartMs >= 0L) {
            long hElapsed = elapsedMs - haloStartMs;
            if (hElapsed < 1100L) {
                haloActive = true;
                float ht = hElapsed / 1100f;
                float eased = 1f - (float) Math.pow(1f - ht, 3.0);
                float rad = (48f + 100f * eased) * d;
                float env = ht < 0.45f ? (ht / 0.45f) : (1f - (ht - 0.45f) / 0.55f);
                int a = Math.round(Color.alpha(haloColor) * Math.max(0f, env));
                if (haloShader != null && a > 0) {
                    haloMatrix.reset();
                    haloMatrix.setScale(rad, rad);
                    haloMatrix.postTranslate(centerCx, centerCy);
                    haloShader.setLocalMatrix(haloMatrix);
                    haloPaint.setAlpha(a);
                    canvas.drawCircle(centerCx, centerCy, rad, haloPaint);
                }
            }
        }

        // 3. Draw & fade mist wake particles behind the flying letters
        Iterator<Mist> it = particles.iterator();
        while (it.hasNext()) {
            Mist p = it.next();
            p.life -= 0.028f;
            p.r *= 0.985f;
            if (p.life <= 0f) {
                it.remove();
                continue;
            }
            mistPaint.setColor(p.color);
            mistPaint.setAlpha(Math.round(p.life * 0.48f * 255f));
            canvas.drawCircle(p.x, p.y, p.r, mistPaint);
        }

        // 4. Advance & draw the 4 living letters along their silky cubic curves
        boolean allLanded = true;
        float glyphFadeOut = 1f;
        if (wordmarkRestored && haloStartMs >= 0L) {
            float ft = Math.min(1f, (elapsedMs - haloStartMs) / 260f);
            glyphFadeOut = 1f - ft;
        }

        for (int i = 0; i < glyphs.size(); i++) {
            Glyph g = glyphs.get(i);
            float local = (elapsedMs - g.delayMs) / (float) g.durMs;
            if (local < 0f) {
                allLanded = false;
                continue;
            }

            if (local < 1f) {
                allLanded = false;
                float eased = easeOutBackSoft(local);
                float pathT = clamp01(1f - (float) Math.pow(1f - local, 2.7));
                float u = 1f - pathT;
                float x = u * u * u * g.p0x
                        + 3f * u * u * pathT * g.p1x
                        + 3f * u * pathT * pathT * g.p2x
                        + pathT * pathT * pathT * g.p3x;
                float y = u * u * u * g.p0y
                        + 3f * u * u * pathT * g.p1y
                        + 3f * u * pathT * pathT * g.p2y
                        + pathT * pathT * pathT * g.p3y;

                float scale = 0.28f + 0.72f * Math.min(1.06f, eased);
                float rot = g.startRotDeg * (float) Math.pow(1f - local, 2.2);
                int alpha = Math.round(clamp01(local * 4.5f) * 255f);

                // Spawn delicate mist wake droplet
                if (rng.nextFloat() < 0.75f && particles.size() < 160) {
                    Mist m = new Mist();
                    m.x = x + (rng.nextFloat() - 0.5f) * 14f * d;
                    m.y = y - 16f * d + (rng.nextFloat() - 0.5f) * 14f * d;
                    m.r = (2.0f + rng.nextFloat() * 3.5f) * d;
                    m.life = 1f;
                    m.color = g.color;
                    particles.add(m);
                }

                drawGlyph(canvas, g, x, y, scale, rot, alpha);
            } else {
                if (!g.arrived) {
                    g.arrived = true;
                    performHapticFeedback(
                            i == glyphs.size() - 1
                                    ? HapticFeedbackConstants.VIRTUAL_KEY
                                    : HapticFeedbackConstants.CLOCK_TICK);
                    if (i == glyphs.size() - 1) {
                        haloStartMs = elapsedMs;
                        if (!wordmarkRestored && targetWordmark != null) {
                            wordmarkRestored = true;
                            targetWordmark.animate().cancel();
                            targetWordmark.animate().alpha(1f).setDuration(260L).start();
                        }
                    }
                }
                if (glyphFadeOut > 0.01f) {
                    drawGlyph(canvas, g, g.p3x, g.p3y, 1f, 0f, Math.round(glyphFadeOut * 255f));
                }
            }
        }

        if (!allLanded || !particles.isEmpty() || haloActive) {
            postInvalidateOnAnimation();
        } else {
            running = false;
            setVisibility(GONE);
            if (!completionFired) {
                completionFired = true;
                Runnable cb = onComplete;
                onComplete = null;
                if (cb != null) cb.run();
            }
        }
    }

    private void drawGlyph(Canvas canvas, Glyph g, float x, float baselineY,
                           float scale, float rotDeg, int alpha) {
        if (alpha <= 0) return;
        float w = textPaint.measureText(g.ch);
        float pivotX = x + w * 0.5f;
        float pivotY = baselineY - textPaint.getTextSize() * 0.34f;

        textPaint.setColor(g.color);
        textPaint.setAlpha(alpha);
        textPaint.setShader(null);

        canvas.save();
        canvas.translate(pivotX, pivotY);
        canvas.rotate(rotDeg);
        canvas.scale(scale, scale);
        canvas.translate(-pivotX, -pivotY);
        canvas.drawText(g.ch, x, baselineY, textPaint);
        canvas.restore();
    }

    private static float easeOutBackSoft(float t) {
        float c1 = 1.25f;
        float c3 = c1 + 1f;
        float tm1 = t - 1f;
        return 1f + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancel();
        super.onDetachedFromWindow();
    }
}
