package app.cloy.devnote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import app.cloy.ui.CloyTheme;

/**
 * Self-contained interactive night-sky view with twinkling stars,
 * drifting nebulae, shooting comets, and tap-for-stardust bursts.
 */
public class StarSkyView extends View {
    private static final class Star {
        float x, y, r, baseAlpha, speed, phase;
    }

    private static final class Comet {
        float x, y, vx, vy, life, len;
        int color;
    }

    private static final class Spark {
        float x, y, vx, vy, r, life;
        int color;
    }

    private final Random rng = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Star> stars = new ArrayList<>();
    private final List<Comet> comets = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private ValueAnimator ticker;
    private int frameCount = 0;
    private boolean sunset = false;
    private int[] starColors;
    private Shader skyShader;
    private Shader glow1Shader;
    private Shader glow2Shader;

    public StarSkyView(Context context) {
        this(context, null);
    }

    public StarSkyView(Context context, AttributeSet attrs) {
        super(context, attrs);
        sunset = CloyTheme.isSunset(context);
        starColors = sunset
                ? new int[]{Color.parseColor("#FDE68A"), Color.parseColor("#F9A8D4"), Color.parseColor("#C4B5FD"), Color.WHITE}
                : new int[]{Color.parseColor("#C7D2FE"), Color.parseColor("#7DD3FC"), Color.parseColor("#5EEAD4"), Color.WHITE};
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;

        int[] skyColors = sunset
                ? new int[]{Color.parseColor("#160A18"), Color.parseColor("#23112B"), Color.parseColor("#120B1F")}
                : new int[]{Color.parseColor("#060B18"), Color.parseColor("#0D1B33"), Color.parseColor("#071921")};
        skyShader = new LinearGradient(0, 0, w * 0.2f, h, skyColors, new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);

        int g1 = sunset ? Color.argb(78, 249, 115, 22) : Color.argb(82, 99, 102, 241);
        int g2 = sunset ? Color.argb(72, 219, 39, 119) : Color.argb(68, 20, 184, 166);
        glow1Shader = new RadialGradient(w * 0.84f, h * 0.16f, Math.max(w, h) * 0.46f, g1, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        glow2Shader = new RadialGradient(w * 0.18f, h * 0.84f, Math.max(w, h) * 0.48f, g2, Color.TRANSPARENT, Shader.TileMode.CLAMP);

        stars.clear();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 84; i++) {
            Star s = new Star();
            s.x = rng.nextFloat() * w;
            s.y = rng.nextFloat() * h;
            s.r = (0.4f + rng.nextFloat() * 1.4f) * d;
            s.baseAlpha = 0.22f + rng.nextFloat() * 0.65f;
            s.speed = 0.02f + rng.nextFloat() * 0.045f;
            s.phase = rng.nextFloat() * (float) (Math.PI * 2);
            stars.add(s);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ticker == null) {
            ticker = ValueAnimator.ofFloat(0f, 1f);
            ticker.setDuration(1000L);
            ticker.setRepeatCount(ValueAnimator.INFINITE);
            ticker.setInterpolator(new LinearInterpolator());
            ticker.addUpdateListener(va -> {
                step();
                invalidate();
            });
            ticker.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        super.onDetachedFromWindow();
    }

    public void burstAt(float x, float y) {
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 16; i++) {
            Spark sp = new Spark();
            double ang = (Math.PI * 2.0 * i) / 16.0 + (rng.nextFloat() - 0.5f) * 0.3;
            float spd = (1.1f + rng.nextFloat() * 2.8f) * d;
            sp.x = x;
            sp.y = y;
            sp.vx = (float) Math.cos(ang) * spd;
            sp.vy = (float) Math.sin(ang) * spd;
            sp.r = (1.2f + rng.nextFloat() * 1.9f) * d;
            sp.life = 1f;
            sp.color = starColors[i % starColors.length];
            sparks.add(sp);
        }
        spawnComet(x - 16f * d, y - 10f * d);
    }

    public void spawnComet(float startX, float startY) {
        float d = getResources().getDisplayMetrics().density;
        Comet c = new Comet();
        float ang = 0.48f + rng.nextFloat() * 0.38f;
        float spd = (4.8f + rng.nextFloat() * 2.6f) * d;
        c.x = startX;
        c.y = startY;
        c.vx = (float) Math.cos(ang) * spd;
        c.vy = (float) Math.sin(ang) * spd;
        c.life = 1f;
        c.len = 9.5f;
        c.color = starColors[rng.nextInt(starColors.length)];
        comets.add(c);
    }

    private void step() {
        frameCount++;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float d = getResources().getDisplayMetrics().density;

        for (Star s : stars) {
            s.y -= 0.06f * d;
            if (s.y < -4f) {
                s.y = h + 4f;
                s.x = rng.nextFloat() * w;
            }
        }
        if (frameCount % 160 == 35) {
            spawnComet(rng.nextFloat() * w * 0.55f, rng.nextFloat() * h * 0.30f);
        }
        for (int i = comets.size() - 1; i >= 0; i--) {
            Comet c = comets.get(i);
            c.x += c.vx;
            c.y += c.vy;
            c.life -= 0.018f;
            if (c.life <= 0.02f) comets.remove(i);
        }
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark sp = sparks.get(i);
            sp.x += sp.vx;
            sp.y += sp.vy;
            sp.vx *= 0.96f;
            sp.vy *= 0.96f;
            sp.life -= 0.026f;
            if (sp.life <= 0.02f) sparks.remove(i);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (skyShader != null) {
            paint.setShader(skyShader);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRect(0, 0, w, h, paint);
        }
        if (glow1Shader != null) {
            paint.setShader(glow1Shader);
            canvas.drawRect(0, 0, w, h, paint);
        }
        if (glow2Shader != null) {
            paint.setShader(glow2Shader);
            canvas.drawRect(0, 0, w, h, paint);
        }
        paint.setShader(null);

        for (Star s : stars) {
            float tw = 0.55f + 0.45f * (float) Math.sin(frameCount * s.speed + s.phase);
            paint.setColor(Color.WHITE);
            paint.setAlpha(Math.min(255, Math.max(0, Math.round(255 * s.baseAlpha * tw))));
            canvas.drawCircle(s.x, s.y, s.r, paint);
        }

        float d = getResources().getDisplayMetrics().density;
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (Comet c : comets) {
            float tx = c.x - c.vx * c.len;
            float ty = c.y - c.vy * c.len;
            paint.setShader(new LinearGradient(c.x, c.y, tx, ty, c.color, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.9f * d);
            paint.setAlpha(Math.min(255, Math.max(0, Math.round(255 * c.life))));
            canvas.drawLine(c.x, c.y, tx, ty, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(c.x, c.y, 2.0f * d, paint);
        }

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        for (Spark sp : sparks) {
            paint.setColor(sp.color);
            paint.setAlpha(Math.min(255, Math.max(0, Math.round(255 * sp.life))));
            canvas.drawCircle(sp.x, sp.y, sp.r * sp.life, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            burstAt(event.getX(), event.getY());
            return true;
        }
        return super.onTouchEvent(event);
    }
}
