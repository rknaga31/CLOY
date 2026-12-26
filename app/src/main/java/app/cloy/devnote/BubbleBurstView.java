package app.cloy.devnote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Giant recognizable shapes filled with round glossy bubbles (no shape name labels!).
 * Bursting triggers shockwave ring + flying droplets + mini recoil + floating POP word
 * + optional synthesized crisp offline pop sound.
 */
final class BubbleBurstView extends View {
    private static final String[][][] SHAPES = new String[][][]{
            {{"01100110"}, {"11111111"}, {"11111111"}, {"11111111"}, {"01111110"}, {"00111100"}, {"00011000"}}, // Heart
            {{"00111000"}, {"01111100"}, {"11111110"}, {"11111111"}, {"11111111"}, {"01111110"}},               // Cloud
            {{"111111"}, {"111111"}, {"111111"}, {"111111"}, {"111111"}, {"111111"}},                           // Square
            {{"0001000"}, {"0011100"}, {"1111111"}, {"0111110"}, {"0110110"}, {"1100011"}},                     // Star
            {{"0001000"}, {"0011100"}, {"0111110"}, {"1111111"}, {"0111110"}, {"0011100"}, {"0001000"}},        // Diamond
            {{"0011110"}, {"0111000"}, {"1110000"}, {"1110000"}, {"1110000"}, {"0111000"}, {"0011110"}}         // Moon
    };
    private static final String[] POP_WORDS = {"POP!", "BOOM!", "SNAP!", "POW!", "YES!", "CRISP!"};

    private static final class Bubble {
        float cx, cy, r;
        boolean alive = true;
        float burstAnim = 0f;
    }

    private static final class Drop {
        float x, y, vx, vy, s, a;
        int color;
    }

    private static final class Ring {
        float x, y, r, a;
        int color;
    }

    private static final class PopWord {
        String text;
        float x, y, a, scale;
    }

    private final List<Bubble> bubbles = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    private final List<PopWord> words = new ArrayList<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();
    private final boolean sunset;
    private final float density;

    private int shapeIdx = 0;
    private int wordIdx = 0;
    private float shakePx = 0f;
    private boolean soundEnabled = true;
    private Runnable onBurstNote;
    private Runnable onMorphNote;
    private boolean morphScheduled = false;

    BubbleBurstView(Context ctx, boolean sunset) {
        super(ctx);
        this.sunset = sunset;
        this.density = ctx.getResources().getDisplayMetrics().density;
        specPaint.setColor(Color.argb(235, 255, 255, 255));
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(14f * density);
    }

    void setListeners(Runnable onBurstNote, Runnable onMorphNote) {
        this.onBurstNote = onBurstNote;
        this.onMorphNote = onMorphNote;
    }

    void setSoundEnabled(boolean on) {
        this.soundEnabled = on;
    }

    boolean isSoundEnabled() {
        return soundEnabled;
    }

    void nextShape() {
        handler.removeCallbacksAndMessages(null);
        morphScheduled = false;
        shapeIdx = (shapeIdx + 1) % SHAPES.length;
        layoutBubbles();
        invalidate();
    }

    void popAll() {
        int delay = 0;
        for (Bubble b : bubbles) {
            if (!b.alive) continue;
            final Bubble target = b;
            handler.postDelayed(() -> {
                if (target.alive) burstBubble(target);
            }, delay);
            delay += 34;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutBubbles();
    }

    private void layoutBubbles() {
        bubbles.clear();
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        String[][] mask = SHAPES[shapeIdx];
        int rows = mask.length;
        int cols = mask[0][0].length();
        float pad = 16f * density;
        float cell = Math.min((w - pad * 2f) / cols, (h - pad * 2f) / rows);
        float rad = Math.max(10f * density, (cell - 3f * density) * 0.5f);
        float ox = (w - cols * cell) * 0.5f;
        float oy = (h - rows * cell) * 0.5f;

        for (int r = 0; r < rows; r++) {
            String row = mask[r][0];
            for (int c = 0; c < cols; c++) {
                if (row.charAt(c) == '1') {
                    Bubble b = new Bubble();
                    b.cx = ox + (c + 0.5f) * cell;
                    b.cy = oy + (r + 0.5f) * cell;
                    b.r = rad;
                    bubbles.add(b);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float tx = ev.getX(), ty = ev.getY();
            for (Bubble b : bubbles) {
                if (!b.alive) continue;
                float hitR = b.r * 1.15f;
                if (Math.hypot(tx - b.cx, ty - b.cy) <= hitR) {
                    burstBubble(b);
                    break;
                }
            }
            return true;
        }
        return super.onTouchEvent(ev);
    }

    private void burstBubble(Bubble b) {
        b.alive = false;
        b.burstAnim = 1f;
        shakePx = 3.2f * density;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        playCrispPop();

        Ring ring = new Ring();
        ring.x = b.cx; ring.y = b.cy; ring.r = b.r * 0.5f; ring.a = 0.95f;
        ring.color = sunset ? Color.parseColor("#EC4899") : Color.parseColor("#0EA5E9");
        rings.add(ring);

        int[] cols = sunset
                ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#EC4899"),
                        Color.parseColor("#A855F7"), Color.parseColor("#FDE047"), Color.WHITE}
                : new int[]{Color.parseColor("#0EA5E9"), Color.parseColor("#6366F1"),
                        Color.parseColor("#14B8A6"), Color.parseColor("#38BDF8"), Color.WHITE};
        for (int i = 0; i < 16; i++) {
            float ang = (float) ((Math.PI * 2 * i) / 16 + (rng.nextFloat() - 0.5f) * 0.28f);
            float spd = (2.6f + rng.nextFloat() * 4.0f) * density;
            Drop d = new Drop();
            d.x = b.cx; d.y = b.cy;
            d.vx = (float) Math.cos(ang) * spd;
            d.vy = (float) Math.sin(ang) * spd - 1.2f * density;
            d.s = (2.2f + rng.nextFloat() * 3.4f) * density;
            d.a = 1f;
            d.color = cols[i % cols.length];
            drops.add(d);
        }

        PopWord pw = new PopWord();
        pw.text = POP_WORDS[wordIdx % POP_WORDS.length];
        pw.x = b.cx; pw.y = b.cy; pw.a = 1f; pw.scale = 0.7f;
        words.add(pw);
        wordIdx++;

        if (onBurstNote != null) onBurstNote.run();
        checkAllPopped();
        invalidate();
    }

    private void checkAllPopped() {
        if (morphScheduled) return;
        for (Bubble b : bubbles) {
            if (b.alive) return;
        }
        morphScheduled = true;
        handler.postDelayed(() -> {
            morphScheduled = false;
            shapeIdx = (shapeIdx + 1) % SHAPES.length;
            layoutBubbles();
            if (onMorphNote != null) onMorphNote.run();
            invalidate();
        }, 620L);
    }

    private void playCrispPop() {
        if (!soundEnabled) return;
        new Thread(() -> {
            try {
                int sr = 22050;
                int len = (int) (sr * 0.085f);
                short[] buf = new short[len];
                double phase = 0;
                double baseF = 240 + rng.nextInt(120);
                for (int i = 0; i < len; i++) {
                    float t = i / (float) len;
                    double freq = t < 0.45f ? baseF + t * 900 : baseF + 405 - (t - 0.45f) * 600;
                    phase += 2.0 * Math.PI * freq / sr;
                    float env = (float) Math.sin(Math.min(1f, t * 8f) * Math.PI * 0.5f) * (1f - t);
                    buf[i] = (short) (Math.sin(phase) * env * 11000);
                }
                AudioTrack at = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(len * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                at.write(buf, 0, len);
                at.play();
                Thread.sleep(100);
                at.release();
            } catch (Throwable ignored) {}
        }).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean anim = false;
        c.save();
        if (shakePx > 0.2f) {
            c.translate((rng.nextFloat() - 0.5f) * shakePx * 2f, (rng.nextFloat() - 0.5f) * shakePx * 2f);
            shakePx *= 0.72f;
            anim = true;
        }

        // Draw bubbles
        for (Bubble b : bubbles) {
            if (!b.alive) {
                if (b.burstAnim > 0.05f) {
                    b.burstAnim *= 0.76f;
                    float sr = b.r * (1.55f - b.burstAnim * 0.55f);
                    p.setShader(null);
                    p.setColor(sunset ? Color.parseColor("#F472B6") : Color.parseColor("#38BDF8"));
                    p.setAlpha(Math.round(b.burstAnim * 160f));
                    c.drawCircle(b.cx, b.cy, sr, p);
                    p.setAlpha(255);
                    anim = true;
                }
                continue;
            }
            int[] cols = sunset
                    ? new int[]{Color.WHITE, Color.argb(230, 254, 215, 170),
                            Color.argb(175, 244, 114, 182), Color.argb(190, 147, 51, 234)}
                    : new int[]{Color.WHITE, Color.argb(228, 186, 230, 253),
                            Color.argb(170, 14, 165, 233), Color.argb(190, 79, 70, 229)};
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(b.cx - b.r * 0.34f, b.cy - b.r * 0.36f, b.r * 1.45f,
                    cols, new float[]{0f, 0.32f, 0.70f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(b.cx, b.cy, b.r, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * density);
            p.setColor(Color.argb(225, 255, 255, 255));
            c.drawCircle(b.cx, b.cy, b.r - 0.8f * density, p);

            p.setStyle(Paint.Style.FILL);
            c.save();
            c.translate(b.cx - b.r * 0.32f, b.cy - b.r * 0.34f);
            c.rotate(-28f);
            c.drawOval(-b.r * 0.25f, -b.r * 0.14f, b.r * 0.25f, b.r * 0.14f, specPaint);
            c.restore();
        }

        // Shockwave rings
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f * density);
        Iterator<Ring> ri = rings.iterator();
        while (ri.hasNext()) {
            Ring rg = ri.next();
            rg.r += 3.6f * density;
            rg.a *= 0.86f;
            if (rg.a < 0.04f) {
                ri.remove();
                continue;
            }
            p.setColor(rg.color);
            p.setAlpha(Math.round(rg.a * 255f));
            c.drawCircle(rg.x, rg.y, rg.r, p);
            anim = true;
        }
        p.setStyle(Paint.Style.FILL);

        // Flying glossy droplets
        Iterator<Drop> di = drops.iterator();
        while (di.hasNext()) {
            Drop d = di.next();
            d.vy += 0.18f * density;
            d.x += d.vx;
            d.y += d.vy;
            d.vx *= 0.96f;
            d.a -= 0.036f;
            if (d.a < 0.04f) {
                di.remove();
                continue;
            }
            p.setColor(d.color);
            p.setAlpha(Math.round(d.a * 255f));
            c.drawCircle(d.x, d.y, d.s, p);
            anim = true;
        }
        p.setAlpha(255);

        // Floating POP words
        Iterator<PopWord> wi = words.iterator();
        while (wi.hasNext()) {
            PopWord pw = wi.next();
            pw.y -= 1.5f * density;
            pw.a -= 0.032f;
            pw.scale = Math.min(1.2f, pw.scale + 0.08f);
            if (pw.a < 0.04f) {
                wi.remove();
                continue;
            }
            textPaint.setColor(sunset ? Color.parseColor("#DB2777") : Color.parseColor("#0284C7"));
            textPaint.setAlpha(Math.round(pw.a * 255f));
            textPaint.setTextSize(13f * density * pw.scale);
            c.drawText(pw.text, pw.x, pw.y, textPaint);
            anim = true;
        }

        c.restore();
        if (anim) postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
