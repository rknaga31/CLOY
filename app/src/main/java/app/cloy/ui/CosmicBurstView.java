package app.cloy.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lightweight native Canvas particle overlay for CLOY's E1 Cosmic Stars & Comets.
 * - Zero libraries, zero internet, zero touch interception.
 * - Uses 0% CPU/battery when idle (stops invalidating once particles fade out).
 */
public class CosmicBurstView extends View {
    private static final int[] AURORA_COLORS = new int[]{
            Color.parseColor("#4F46E5"),
            Color.parseColor("#0EA5E9"),
            Color.parseColor("#14B8A6"),
            Color.parseColor("#818CF8"),
            Color.parseColor("#38BDF8")
    };
    private static final int[] SUNSET_COLORS = new int[]{
            Color.parseColor("#F97316"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#FB7185")
    };

    private static volatile boolean pendingCelebration = false;

    public static void queueCelebration() {
        pendingCelebration = true;
    }

    public static boolean consumePendingCelebration() {
        if (pendingCelebration) {
            pendingCelebration = false;
            return true;
        }
        return false;
    }

    private static final class Particle {
        boolean isComet;
        float x, y, vx, vy, r, rot, vrot;
        int color;
        long startMs, durationMs;
        float[] trailX;
        float[] trailY;
        int trailCount;
        int trailHead;
    }

    private final List<Particle> particles = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path starPath = new Path();
    private final Random rng = new Random();
    private long lastFrameMs = 0L;

    public CosmicBurstView(Context context) {
        super(context);
        init();
    }

    public CosmicBurstView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CosmicBurstView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** Full E1 burst: 18 glowing 4-point stars + 2 comets from random DIFFERENT sides. */
    public void burstCosmic(float originX, float originY, boolean sunset) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        spawnStars(originX, originY, 18, sunset, 1.0f);
        spawnRandomComets(2, sunset);
        kickoff();
    }

    /** Gentle mini-sparkle for Today's Holiday / "All classes done" card. */
    public void burstMini(float originX, float originY, boolean sunset) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        spawnStars(originX, originY, 8, sunset, 0.78f);
        kickoff();
    }

    /** Brief reward sparkle after saving a timetable or importing a QR code. */
    public void burstReward(float originX, float originY, boolean sunset) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        spawnStars(originX, originY, 14, sunset, 0.92f);
        spawnRandomComets(1, sunset);
        kickoff();
    }

    private void spawnStars(float ox, float oy, int count, boolean sunset, float scale) {
        int[] cols = sunset ? SUNSET_COLORS : AURORA_COLORS;
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < count; i++) {
            double ang = -Math.PI / 2.0 + (rng.nextDouble() - 0.5) * 2.25;
            float spd = dp(75f + rng.nextFloat() * 145f) * scale;
            Particle p = new Particle();
            p.isComet = false;
            p.x = ox;
            p.y = oy;
            p.vx = (float) Math.cos(ang) * spd;
            p.vy = (float) Math.sin(ang) * spd - dp(24f);
            p.r = dp(5f + rng.nextFloat() * 7.5f) * scale;
            p.color = cols[i % cols.length];
            p.rot = rng.nextFloat() * 360f;
            p.vrot = (rng.nextFloat() - 0.5f) * 140f;
            p.startMs = now;
            p.durationMs = 900L + (long) (rng.nextFloat() * 550f);
            particles.add(p);
        }
    }

    /** Launches shooting comets from 4 different screen edges so every tap feels fresh. */
    private void spawnRandomComets(int count, boolean sunset) {
        int[] cols = sunset ? SUNSET_COLORS : AURORA_COLORS;
        long now = SystemClock.uptimeMillis();
        float w = getWidth();
        float h = getHeight();
        float pad = dp(18f);

        int firstDir = rng.nextInt(4);
        for (int k = 0; k < count; k++) {
            int dir = (firstDir + (k == 0 ? 0 : 1 + rng.nextInt(3))) % 4;
            Particle c = new Particle();
            c.isComet = true;
            float speedX = dp(380f + rng.nextFloat() * 110f);
            float speedY = dp(135f + rng.nextFloat() * 55f);

            if (dir == 0) { // Left-low -> Right-high
                c.x = -pad;
                c.y = h * (0.58f + rng.nextFloat() * 0.24f);
                c.vx = speedX;
                c.vy = -speedY;
            } else if (dir == 1) { // Right-low -> Left-high
                c.x = w + pad;
                c.y = h * (0.58f + rng.nextFloat() * 0.24f);
                c.vx = -speedX;
                c.vy = -speedY;
            } else if (dir == 2) { // Left-high -> Right-low
                c.x = -pad;
                c.y = h * (0.14f + rng.nextFloat() * 0.22f);
                c.vx = speedX;
                c.vy = speedY;
            } else { // Right-high -> Left-low
                c.x = w + pad;
                c.y = h * (0.14f + rng.nextFloat() * 0.22f);
                c.vx = -speedX;
                c.vy = speedY;
            }

            c.color = cols[(k * 2) % cols.length];
            c.r = dp(7.5f);
            c.rot = rng.nextFloat() * 360f;
            c.vrot = 220f;
            c.startMs = now + (k * 120L);
            c.durationMs = 1350L;
            c.trailX = new float[18];
            c.trailY = new float[18];
            c.trailCount = 0;
            c.trailHead = 0;
            particles.add(c);
        }
    }

    private void kickoff() {
        lastFrameMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (particles.isEmpty()) return;

        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, Math.max(0.008f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            if (now < p.startMs) continue;

            float t = (now - p.startMs) / (float) p.durationMs;
            if (t >= 1f) {
                particles.remove(i);
                continue;
            }

            float alpha = t < 0.14f ? (t / 0.14f) : Math.max(0f, 1f - ((t - 0.14f) / 0.86f));

            if (p.isComet) {
                p.trailX[p.trailHead] = p.x;
                p.trailY[p.trailHead] = p.y;
                p.trailHead = (p.trailHead + 1) % p.trailX.length;
                if (p.trailCount < p.trailX.length) p.trailCount++;

                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.rot += p.vrot * dt;

                // Draw smooth glowing comet tail
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                for (int j = 1; j < p.trailCount; j++) {
                    int idxA = (p.trailHead - p.trailCount + j - 1 + p.trailX.length) % p.trailX.length;
                    int idxB = (p.trailHead - p.trailCount + j + p.trailX.length) % p.trailX.length;
                    float frac = j / (float) p.trailCount;
                    paint.setColor(p.color);
                    paint.setAlpha(Math.round(alpha * frac * 210));
                    paint.setStrokeWidth(dp(4.2f) * frac);
                    canvas.drawLine(p.trailX[idxA], p.trailY[idxA], p.trailX[idxB], p.trailY[idxB], paint);
                }

                // Bright comet star head
                paint.setStyle(Paint.Style.FILL);
                drawFourPointStar(canvas, p.x, p.y, p.r, Color.WHITE, alpha, p.rot);
            } else {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.vx *= 0.965f;
                p.vy *= 0.965f;
                p.rot += p.vrot * dt;

                float twinkle = 0.72f + 0.28f * (float) Math.sin((now - p.startMs) * 0.014);
                paint.setStyle(Paint.Style.FILL);
                drawFourPointStar(canvas, p.x, p.y, p.r * twinkle, p.color, alpha, p.rot);
            }
        }

        if (!particles.isEmpty()) {
            postInvalidateOnAnimation();
        }
    }

    private void drawFourPointStar(Canvas canvas, float cx, float cy, float radius,
                                   int color, float alpha, float rotDeg) {
        starPath.reset();
        float inner = radius * 0.28f;
        for (int i = 0; i < 4; i++) {
            double outerAng = (i * Math.PI) / 2.0;
            double innerAng = outerAng + Math.PI / 4.0;
            float ox = (float) Math.cos(outerAng) * radius;
            float oy = (float) Math.sin(outerAng) * radius;
            float ix = (float) Math.cos(innerAng) * inner;
            float iy = (float) Math.sin(innerAng) * inner;
            if (i == 0) starPath.moveTo(ox, oy);
            else starPath.lineTo(ox, oy);
            starPath.lineTo(ix, iy);
        }
        starPath.close();

        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        paint.setColor(color);
        paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255))));
        canvas.drawPath(starPath, paint);
        canvas.restore();
    }
}
