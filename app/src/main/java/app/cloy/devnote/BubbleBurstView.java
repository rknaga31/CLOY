package app.cloy.devnote;

import android.content.Context;
import android.graphics.Bitmap;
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
 * Giant recognizable alphabets (A–Z), numbers (0–9), and shapes (Heart, Star, Cloud, Moon, Diamond)
 * filled with glossy bubbles. Bursting triggers a shockwave ring + flying droplets + mini recoil
 * + floating POP word + optional synthesized crisp offline pop sound.
 */
final class BubbleBurstView extends View {
    private static final String[] POP_WORDS = {"POP!", "BOOM!", "SNAP!", "POW!", "YES!", "CRISP!"};
    private static final List<String> GLYPH_POOL = buildGlyphPool();

    private static List<String> buildGlyphPool() {
        List<String> list = new ArrayList<>();
        for (char c = 'A'; c <= 'Z'; c++) list.add(String.valueOf(c));
        for (char c = '0'; c <= '9'; c++) list.add(String.valueOf(c));
        list.add("♥");
        list.add("★");
        list.add("◆");
        list.add("●");
        list.add("☾");
        return list;
    }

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

    private String currentGlyph;
    private int wordIdx = 0;
    private float shakePx = 0f;
    private boolean soundEnabled = true;
    private Runnable onBurstNote;
    private Runnable onMorphNote;
    private GlyphListener onGlyphChanged;
    private boolean morphScheduled = false;

    interface GlyphListener {
        void onGlyph(String glyph);
    }

    BubbleBurstView(Context ctx, boolean sunset) {
        super(ctx);
        this.sunset = sunset;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.currentGlyph = pickRandomGlyph(null);
        specPaint.setColor(Color.argb(235, 255, 255, 255));
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(14f * density);
    }

    void setListeners(Runnable onBurstNote, Runnable onMorphNote) {
        this.onBurstNote = onBurstNote;
        this.onMorphNote = onMorphNote;
    }

    void setGlyphListener(GlyphListener listener) {
        this.onGlyphChanged = listener;
        if (listener != null) listener.onGlyph(currentGlyph);
    }

    String getCurrentGlyph() {
        return currentGlyph;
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
        currentGlyph = pickRandomGlyph(currentGlyph);
        if (onGlyphChanged != null) onGlyphChanged.onGlyph(currentGlyph);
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
            delay += 24;
        }
    }

    private String pickRandomGlyph(String avoid) {
        String pick = GLYPH_POOL.get(rng.nextInt(GLYPH_POOL.size()));
        if (avoid != null && pick.equals(avoid) && GLYPH_POOL.size() > 1) {
            pick = GLYPH_POOL.get((GLYPH_POOL.indexOf(pick) + 1 + rng.nextInt(GLYPH_POOL.size() - 1)) % GLYPH_POOL.size());
        }
        return pick;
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

        // Render the active A–Z / 0–9 / shape glyph into a crisp offscreen mask
        int size = 240;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bmp);
        Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        maskPaint.setColor(Color.BLACK);
        maskPaint.setTextAlign(Paint.Align.CENTER);
        maskPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        maskPaint.setTextSize(currentGlyph.matches("[A-Z0-9]") ? 186f : 168f);

        Paint.FontMetrics fm = maskPaint.getFontMetrics();
        float baseline = size * 0.5f - (fm.ascent + fm.descent) * 0.5f;
        bc.drawText(currentGlyph, size * 0.5f, baseline, maskPaint);

        int[] pixels = new int[size * size];
        bmp.getPixels(pixels, 0, size, 0, 0, size, size);
        bmp.recycle();

        int step = 18;
        int minX = size, maxX = 0, minY = size, maxY = 0;
        List<int[]> pts = new ArrayList<>();
        for (int y = step / 2; y < size; y += step) {
            for (int x = step / 2; x < size; x += step) {
                int alpha = Color.alpha(pixels[y * size + x]);
                if (alpha > 110) {
                    pts.add(new int[]{x, y});
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (pts.isEmpty()) return;

        float spanX = Math.max(step, (maxX - minX) + step);
        float spanY = Math.max(step, (maxY - minY) + step);
        float pad = 22f * density;
        float scale = Math.min((w - pad * 2f) / spanX, (h - pad * 2f) / spanY);
        float ox = (w - spanX * scale) * 0.5f - (minX - step * 0.5f) * scale;
        float oy = (h - spanY * scale) * 0.5f - (minY - step * 0.5f) * scale;
        float baseRad = Math.max(9.5f * density, Math.min(20f * density, (step * scale) * 0.48f));

        for (int[] pt : pts) {
            Bubble b = new Bubble();
            b.cx = ox + pt[0] * scale;
            b.cy = oy + pt[1] * scale;
            b.r = baseRad * (0.94f + rng.nextFloat() * 0.12f);
            bubbles.add(b);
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
                float hitR = b.r * 1.25f;
                if (Math.hypot(tx - b.cx, ty - b.cy) <= hitR) {
                    burstBubble(b);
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
        for (int i = 0; i < 14; i++) {
            float ang = (float) ((Math.PI * 2 * i) / 14 + (rng.nextFloat() - 0.5f) * 0.28f);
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
            currentGlyph = pickRandomGlyph(currentGlyph);
            if (onGlyphChanged != null) onGlyphChanged.onGlyph(currentGlyph);
            layoutBubbles();
            if (onMorphNote != null) onMorphNote.run();
            invalidate();
        }, 560L);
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

        // Draw glossy bubbles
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
