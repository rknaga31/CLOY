package app.cloy.devnote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Dreamy Twilight Meadow Firefly Drift — layered sky, milky-way band, shooting star,
 * crescent moon with water reflection, pines, swaying grass, and orbiting fireflies.
 */
final class FireflyDriftView extends View {
    private static final class Firefly {
        float x, y, vx, vy, ph, sp, depth;
        int hue;
        final float[] tx = new float[16];
        final float[] ty = new float[16];
        int tCount = 0;
    }

    private final float density;
    private final boolean sunset;
    private final Random rng = new Random();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path hillPath = new Path();
    private final Path grassPath = new Path();
    private final RectF bounds = new RectF();

    private final float[] starX = new float[46];
    private final float[] starY = new float[46];
    private final float[] starR = new float[46];
    private final float[] starPh = new float[46];

    private final float[] wispX = new float[14];
    private final float[] wispY = new float[14];
    private final float[] wispVy = new float[14];
    private final float[] wispPh = new float[14];

    private final float[] grassX = new float[54];
    private final float[] grassH = new float[54];
    private final float[] grassLean = new float[54];
    private final float[] grassPh = new float[54];
    private final boolean[] grassBud = new boolean[54];
    private final boolean[] grassDew = new boolean[54];

    private final Firefly[] flies = new Firefly[20];
    private float time = 0f;
    private boolean touching = false;
    private float touchX = 0f, touchY = 0f;
    private boolean hasMeteor = false;
    private float mX, mY, mLife, nextMeteor = 3.2f;
    private Runnable onOrbitStart, onOrbitEnd;

    FireflyDriftView(Context ctx, boolean sunset) {
        super(ctx);
        this.sunset = sunset;
        this.density = ctx.getResources().getDisplayMetrics().density;
    }

    void setOnOrbitListener(Runnable onStart, Runnable onEnd) {
        this.onOrbitStart = onStart;
        this.onOrbitEnd = onEnd;
    }

    void scatter() {
        float cx = getWidth() * 0.5f, cy = getHeight() * 0.5f;
        for (Firefly f : flies) {
            if (f == null) continue;
            double a = Math.atan2(f.y - cy, f.x - cx) + (rng.nextFloat() - 0.5f) * 0.7f;
            float spd = (2.6f + rng.nextFloat() * 1.4f) * density;
            f.vx = (float) Math.cos(a) * spd;
            f.vy = (float) Math.sin(a) * spd;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        bounds.set(0, 0, w, h);
        clipPath.reset();
        clipPath.addRoundRect(bounds, 24f * density, 24f * density, Path.Direction.CW);

        int[] skyCols = sunset
                ? new int[]{Color.parseColor("#0F0824"), Color.parseColor("#2E144E"),
                        Color.parseColor("#7E2A64"), Color.parseColor("#B4535E"), Color.parseColor("#240E2F")}
                : new int[]{Color.parseColor("#04091A"), Color.parseColor("#0B2142"),
                        Color.parseColor("#0F4C5C"), Color.parseColor("#1D6F7A"), Color.parseColor("#041322")};
        bgPaint.setShader(new LinearGradient(0, 0, 0, h, skyCols,
                new float[]{0f, 0.36f, 0.68f, 0.85f, 1f}, Shader.TileMode.CLAMP));

        for (int i = 0; i < starX.length; i++) {
            starX[i] = rng.nextFloat() * w;
            starY[i] = rng.nextFloat() * h * 0.58f;
            starR[i] = (0.6f + rng.nextFloat() * 1.3f) * density;
            starPh[i] = rng.nextFloat() * 6.28f;
        }
        for (int i = 0; i < wispX.length; i++) {
            wispX[i] = rng.nextFloat() * w;
            wispY[i] = h * (0.64f + rng.nextFloat() * 0.32f);
            wispVy[i] = (0.18f + rng.nextFloat() * 0.25f) * density;
            wispPh[i] = rng.nextFloat() * 6.28f;
        }
        for (int i = 0; i < grassX.length; i++) {
            grassX[i] = (i / (float) (grassX.length - 1)) * w + (rng.nextFloat() - 0.5f) * 5f * density;
            grassH[i] = (16f + rng.nextFloat() * 34f) * density;
            grassLean[i] = (rng.nextFloat() - 0.5f) * 7f * density;
            grassPh[i] = rng.nextFloat() * 6.28f;
            grassBud[i] = rng.nextFloat() < 0.20f;
            grassDew[i] = !grassBud[i] && rng.nextFloat() < 0.14f;
        }
        for (int i = 0; i < flies.length; i++) {
            Firefly f = new Firefly();
            f.x = w * 0.1f + rng.nextFloat() * w * 0.8f;
            f.y = h * 0.16f + rng.nextFloat() * h * 0.58f;
            f.vx = (rng.nextFloat() - 0.5f) * 0.9f * density;
            f.vy = (rng.nextFloat() - 0.5f) * 0.8f * density;
            f.ph = rng.nextFloat() * 6.28f;
            f.sp = 0.04f + rng.nextFloat() * 0.04f;
            f.depth = i < 6 ? 0.65f : (i < 14 ? 1.0f : 1.32f);
            f.hue = (i % 5 == 0) ? Color.parseColor("#99F6E4")
                    : (i % 3 == 0 ? Color.parseColor("#FEF08A") : Color.parseColor("#FDE68A"));
            flies[i] = f;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            touching = true;
            touchX = ev.getX();
            touchY = ev.getY();
            if (onOrbitStart != null) onOrbitStart.run();
            invalidate();
            return true;
        } else if (act == MotionEvent.ACTION_MOVE) {
            touchX = ev.getX();
            touchY = ev.getY();
            return true;
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            touching = false;
            if (onOrbitEnd != null) onOrbitEnd.run();
            return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || flies[0] == null) return;
        time += 0.018f;

        c.save();
        c.clipPath(clipPath);

        // 1. Rich twilight sky
        c.drawRect(bounds, bgPaint);

        // 2. Soft diagonal milky-way band
        c.save();
        c.translate(w * 0.5f, h * 0.30f);
        c.rotate(-27f);
        p.setShader(new LinearGradient(0, -52f * density, 0, 52f * density,
                new int[]{Color.TRANSPARENT,
                        sunset ? Color.argb(30, 244, 114, 182) : Color.argb(30, 125, 211, 252),
                        Color.TRANSPARENT},
                null, Shader.TileMode.CLAMP));
        c.drawRect(-w, -52f * density, w, 52f * density, p);
        p.setShader(null);
        c.restore();

        // 3. Twinkling stars
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < starX.length; i++) {
            float a = 0.22f + 0.65f * (0.5f + 0.5f * (float) Math.sin(time * 1.4f + starPh[i]));
            p.setColor(Color.WHITE);
            p.setAlpha(Math.round(a * 255f));
            c.drawCircle(starX[i], starY[i], starR[i], p);
        }
        p.setAlpha(255);

        // 4. Occasional slow shooting star
        if (!hasMeteor && time > nextMeteor) {
            hasMeteor = true;
            mX = w * (0.12f + rng.nextFloat() * 0.52f);
            mY = h * (0.06f + rng.nextFloat() * 0.16f);
            mLife = 1f;
            nextMeteor = time + 5.5f + rng.nextFloat() * 4f;
        }
        if (hasMeteor) {
            float dx = 4.2f * density, dy = 2.0f * density;
            float tx = mX - dx * 12f, ty = mY - dy * 12f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.9f * density);
            p.setShader(new LinearGradient(mX, mY, tx, ty,
                    Color.argb(Math.round(mLife * 255f), 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawLine(mX, mY, tx, ty, p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            mX += dx;
            mY += dy;
            mLife -= 0.025f;
            if (mLife <= 0f) hasMeteor = false;
        }

        // 5. Crescent moon with soft layered halo
        float mx = w * 0.24f, my = h * 0.18f, mr = 18f * density;
        p.setShader(new RadialGradient(mx, my, 74f * density,
                new int[]{sunset ? Color.argb(115, 254, 215, 170) : Color.argb(110, 224, 242, 254),
                        sunset ? Color.argb(32, 244, 114, 182) : Color.argb(32, 56, 189, 248),
                        Color.TRANSPARENT},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(mx, my, 74f * density, p);
        p.setShader(null);
        p.setColor(sunset ? Color.parseColor("#FEF3C7") : Color.parseColor("#F0F9FF"));
        c.drawCircle(mx, my, mr, p);
        p.setColor(sunset ? Color.parseColor("#1C0D34") : Color.parseColor("#06132A"));
        c.drawCircle(mx + 6.5f * density, my - 4.5f * density, mr * 0.88f, p);

        // 6. Far misty ridge + horizon glow + pine tree silhouettes
        p.setShader(new RadialGradient(w * 0.5f, h * 0.78f, w * 0.6f,
                sunset ? Color.argb(56, 253, 186, 116) : Color.argb(52, 94, 234, 212),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, h * 0.55f, w, h, p);
        p.setShader(null);

        hillPath.reset();
        hillPath.moveTo(0, h);
        hillPath.quadTo(w * 0.27f, h * 0.68f, w * 0.55f, h * 0.76f);
        hillPath.quadTo(w * 0.78f, h * 0.82f, w, h * 0.71f);
        hillPath.lineTo(w, h);
        hillPath.close();
        p.setColor(sunset ? Color.argb(195, 38, 14, 52) : Color.argb(192, 7, 25, 46));
        c.drawPath(hillPath, p);

        p.setColor(sunset ? Color.argb(220, 28, 10, 40) : Color.argb(220, 4, 16, 32));
        float[] treeFrac = {0.06f, 0.13f, 0.19f, 0.78f, 0.85f, 0.92f, 0.97f};
        for (int i = 0; i < treeFrac.length; i++) {
            float tx = w * treeFrac[i];
            float th = (24f + (i % 3) * 12f) * density;
            float tw = (11f + (i % 2) * 4f) * density;
            float baseY = h * 0.79f + (treeFrac[i] > 0.5f ? -6f * density : 4f * density);
            hillPath.reset();
            hillPath.moveTo(tx, baseY - th);
            hillPath.lineTo(tx - tw, baseY + 12f * density);
            hillPath.lineTo(tx + tw, baseY + 12f * density);
            hillPath.close();
            c.drawPath(hillPath, p);
        }

        // 7. Quiet moonlit water reflection strip
        float wTop = h * 0.83f, wBot = h * 0.90f;
        p.setShader(new LinearGradient(0, wTop, 0, wBot,
                sunset ? Color.argb(58, 244, 114, 182) : Color.argb(52, 94, 234, 212),
                sunset ? Color.argb(220, 24, 10, 38) : Color.argb(225, 4, 16, 30),
                Shader.TileMode.CLAMP));
        c.drawRect(0, wTop, w, wBot, p);
        p.setShader(null);
        for (int i = 0; i < 5; i++) {
            float ry = wTop + (4f + i * 5f) * density;
            float rw = (26f + (i % 2) * 16f + (float) Math.sin(time * 1.8f + i) * 5f) * density;
            p.setColor(sunset ? Color.parseColor("#FEF3C7") : Color.parseColor("#E0F2FE"));
            p.setAlpha(Math.max(15, 68 - i * 11));
            c.drawRect(mx - rw * 0.5f + 10f * density, ry, mx + rw * 0.5f + 10f * density, ry + 1.5f * density, p);
        }
        p.setAlpha(255);

        // 8. Near curved meadow bank
        hillPath.reset();
        hillPath.moveTo(0, h);
        hillPath.quadTo(w * 0.32f, h * 0.86f, w * 0.65f, h * 0.89f);
        hillPath.quadTo(w * 0.86f, h * 0.91f, w, h * 0.87f);
        hillPath.lineTo(w, h);
        hillPath.close();
        p.setColor(sunset ? Color.parseColor("#170824") : Color.parseColor("#04101F"));
        c.drawPath(hillPath, p);

        // 9. Rising dreamy meadow wisps
        for (int i = 0; i < wispX.length; i++) {
            wispY[i] -= wispVy[i];
            wispX[i] += (float) Math.sin(time + wispPh[i]) * 0.2f * density;
            if (wispY[i] < h * 0.34f) {
                wispY[i] = h * 0.92f;
                wispX[i] = rng.nextFloat() * w;
            }
            float wa = Math.max(0f, Math.min(0.35f, (wispY[i] - h * 0.34f) / (h * 0.6f) * 0.35f));
            p.setColor(sunset ? Color.parseColor("#FDBA74") : Color.parseColor("#99F6E4"));
            p.setAlpha(Math.round(wa * 255f));
            c.drawCircle(wispX[i], wispY[i], 1.1f * density, p);
        }
        p.setAlpha(255);

        // 10. Touch lantern aura + delicate pulse ring
        if (touching) {
            float pulseR = (56f + (float) Math.sin(time * 3.2f) * 6f) * density;
            p.setShader(new RadialGradient(touchX, touchY, pulseR,
                    new int[]{sunset ? Color.argb(104, 254, 215, 170) : Color.argb(95, 224, 242, 254),
                            sunset ? Color.argb(38, 244, 114, 182) : Color.argb(34, 56, 189, 248),
                            Color.TRANSPARENT},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(touchX, touchY, pulseR, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * density);
            p.setColor(sunset ? Color.argb(72, 254, 243, 199) : Color.argb(66, 186, 230, 253));
            c.drawCircle(touchX, touchY, (22f + (float) Math.sin(time * 3.2f) * 4f) * density, p);
            p.setStyle(Paint.Style.FILL);
        }

        // 11. Multi-depth fireflies with silky tapering light ribbon trails
        for (Firefly f : flies) {
            f.ph += f.sp;
            if (touching) {
                float dx = touchX - f.x, dy = touchY - f.y;
                float dist = Math.max(24f * density, (float) Math.hypot(dx, dy));
                f.vx += (dx / dist) * 0.11f * density - (dy / dist) * 0.06f * density;
                f.vy += (dy / dist) * 0.11f * density + (dx / dist) * 0.06f * density;
                f.vx *= 0.965f;
                f.vy *= 0.965f;
            } else {
                f.vx += (rng.nextFloat() - 0.5f) * 0.05f * density;
                f.vy += (rng.nextFloat() - 0.5f) * 0.05f * density + (float) Math.sin(f.ph * 0.7f) * 0.008f * density;
                f.vx *= 0.986f;
                f.vy *= 0.986f;
            }
            float sp = (float) Math.hypot(f.vx, f.vy);
            float maxSp = 2.6f * density;
            if (sp > maxSp) {
                f.vx = f.vx / sp * maxSp;
                f.vy = f.vy / sp * maxSp;
            }
            f.x += f.vx * f.depth * 0.85f;
            f.y += f.vy * f.depth * 0.85f;

            float pad = 12f * density;
            if (f.x < pad) { f.x = pad; f.vx = Math.abs(f.vx) * 0.8f; }
            if (f.x > w - pad) { f.x = w - pad; f.vx = -Math.abs(f.vx) * 0.8f; }
            if (f.y < 26f * density) { f.y = 26f * density; f.vy = Math.abs(f.vy) * 0.8f; }
            if (f.y > h * 0.88f) { f.y = h * 0.88f; f.vy = -Math.abs(f.vy) * 0.8f; }

            if (f.tCount < f.tx.length) {
                f.tx[f.tCount] = f.x;
                f.ty[f.tCount] = f.y;
                f.tCount++;
            } else {
                System.arraycopy(f.tx, 1, f.tx, 0, f.tx.length - 1);
                System.arraycopy(f.ty, 1, f.ty, 0, f.ty.length - 1);
                f.tx[f.tx.length - 1] = f.x;
                f.ty[f.ty.length - 1] = f.y;
            }

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 1; i < f.tCount; i++) {
                float t = i / (float) f.tCount;
                p.setColor(f.hue);
                p.setAlpha(Math.round(t * 78f));
                p.setStrokeWidth(t * 2.0f * f.depth * density);
                c.drawLine(f.tx[i - 1], f.ty[i - 1], f.tx[i], f.ty[i], p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);

            float pulse = 0.42f + 0.58f * (0.5f + 0.5f * (float) Math.sin(f.ph));
            float hr = (11f + f.depth * 5f) * (0.75f + 0.35f * pulse) * density;
            p.setShader(new RadialGradient(f.x, f.y, hr,
                    new int[]{Color.argb(Math.round(240f * pulse), 255, 253, 245),
                            Color.argb(Math.round(180f * pulse), Color.red(f.hue), Color.green(f.hue), Color.blue(f.hue)),
                            Color.TRANSPARENT},
                    new float[]{0f, 0.30f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(f.x, f.y, hr, p);
            p.setShader(null);
            p.setColor(Color.parseColor("#FFFDF7"));
            c.drawCircle(f.x, f.y, 1.5f * f.depth * density, p);
        }

        // 12. Swaying foreground meadow grass, flower buds & dewdrops
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < grassX.length; i++) {
            float sway = (float) Math.sin(time * 1.25f + grassPh[i]) * 4.5f * density + grassLean[i];
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.1f * density);
            p.setColor(sunset ? Color.parseColor("#220B32") : Color.parseColor("#031220"));
            grassPath.reset();
            grassPath.moveTo(grassX[i], h);
            grassPath.quadTo(grassX[i] + sway * 0.38f, h - grassH[i] * 0.58f, grassX[i] + sway, h - grassH[i]);
            c.drawPath(grassPath, p);
            if (grassBud[i]) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(sunset ? Color.argb(185, 244, 114, 182) : Color.argb(175, 153, 246, 228));
                c.drawCircle(grassX[i] + sway, h - grassH[i], 2.3f * density, p);
            } else if (grassDew[i]) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(165, 255, 255, 255));
                c.drawCircle(grassX[i] + sway * 0.7f, h - grassH[i] * 0.72f, 1.3f * density, p);
            }
        }

        // 13. Subtle cinema edge vignette
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(w * 0.5f, h * 0.48f, Math.max(w, h) * 0.65f,
                Color.TRANSPARENT, Color.argb(105, 2, 6, 18), Shader.TileMode.CLAMP));
        c.drawRect(bounds, p);
        p.setShader(null);

        c.restore();
        postInvalidateOnAnimation();
    }
}
