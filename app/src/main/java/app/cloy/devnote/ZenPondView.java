package app.cloy.devnote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Calming Zen Pond Ripples — tap or glide slowly to send concentric pastel rings.
 */
final class ZenPondView extends View {
    private static final class Ripple {
        float x, y, rad, alpha;
        int color;
        Ripple(float x, float y, float rad, float alpha, int color) {
            this.x = x; this.y = y; this.rad = rad; this.alpha = alpha; this.color = color;
        }
    }

    private final List<Ripple> ripples = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private final Random rng = new Random();
    private final boolean sunset;
    private final float density;
    private long lastDragMs = 0L;
    private Runnable onTapNote;

    ZenPondView(Context context, boolean sunset) {
        super(context);
        this.sunset = sunset;
        this.density = context.getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
    }

    void setOnTapNote(Runnable r) {
        this.onTapNote = r;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(0, 0, w, h);
        clipPath.reset();
        clipPath.addRoundRect(rect, 24f * density, 24f * density, Path.Direction.CW);
        int c1 = sunset ? Color.parseColor("#FFF1F2") : Color.parseColor("#EFF6FF");
        int c2 = sunset ? Color.parseColor("#FCE7F3") : Color.parseColor("#ECFEFF");
        bgPaint.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
        if (ripples.isEmpty() && w > 0 && h > 0) {
            addRipple(w * 0.5f, h * 0.48f);
        }
    }

    private void addRipple(float x, float y) {
        int[] cols = sunset
                ? new int[]{Color.parseColor("#EC4899"), Color.parseColor("#FB923C"), Color.parseColor("#A855F7")}
                : new int[]{Color.parseColor("#0284C7"), Color.parseColor("#6366F1"), Color.parseColor("#14B8A6")};
        ripples.add(new Ripple(x, y, 4f * density, 0.78f, cols[rng.nextInt(cols.length)]));
        if (ripples.size() > 18) ripples.remove(0);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            addRipple(ev.getX(), ev.getY());
            if (onTapNote != null) onTapNote.run();
            invalidate();
            return true;
        } else if (act == MotionEvent.ACTION_MOVE) {
            long now = System.currentTimeMillis();
            if (now - lastDragMs > 85L) {
                lastDragMs = now;
                addRipple(ev.getX(), ev.getY());
                invalidate();
            }
            return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        c.save();
        c.clipPath(clipPath);
        c.drawRect(rect, bgPaint);

        if (rng.nextFloat() < 0.016f && ripples.size() < 7) {
            addRipple(w * 0.14f + rng.nextFloat() * w * 0.72f,
                    h * 0.14f + rng.nextFloat() * h * 0.72f);
        }

        Iterator<Ripple> it = ripples.iterator();
        while (it.hasNext()) {
            Ripple rp = it.next();
            rp.rad += 1.15f * density;
            rp.alpha *= 0.976f;
            if (rp.alpha < 0.025f) {
                it.remove();
                continue;
            }
            paint.setColor(rp.color);
            paint.setAlpha(Math.round(rp.alpha * 255f));
            paint.setStrokeWidth(2.4f * density);
            c.drawCircle(rp.x, rp.y, rp.rad, paint);

            if (rp.rad > 14f * density) {
                paint.setAlpha(Math.round(rp.alpha * 0.42f * 255f));
                paint.setStrokeWidth(1.3f * density);
                c.drawCircle(rp.x, rp.y, rp.rad - 11f * density, paint);
            }
        }
        c.restore();
        postInvalidateOnAnimation();
    }
}
