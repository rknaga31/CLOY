package app.cloy.devnote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import app.cloy.R;
import app.cloy.ui.CloyTheme;

/**
 * Playful Gravity Drop + phone accelerometer tilt overlay for Settings.
 * Tapping the small cursive "R. Naga Abisheik" signature drops each Settings card
 * and the unbroken signature down to rest above the floating dock, reveals ONLY
 * the Steve Jobs quote in the open space above, reacts to tilting the phone left
 * or right (Sensor.TYPE_ACCELEROMETER — zero permissions), and smoothly reassembles
 * back into place after 6 seconds (or immediately on tap).
 */
public class SettingsGravityOverlay extends FrameLayout implements SensorEventListener {
    private static final long AUTO_REASSEMBLE_MS = 6000L;

    private static final class Body {
        final View source;
        final Bitmap bmp;
        final float origX, origY, w, h;
        float x, y, vx, vy, rot, vrot, bounce, maxY;
        float restStartX, restStartY, restStartRot;

        Body(View source, Bitmap bmp, float origX, float origY, float w, float h,
             float vx, float vy, float vrot, float bounce, float maxY) {
            this.source = source;
            this.bmp = bmp;
            this.origX = origX;
            this.origY = origY;
            this.w = w;
            this.h = h;
            this.vx = vx;
            this.vy = vy;
            this.vrot = vrot;
            this.bounce = bounce;
            this.maxY = maxY;
        }
    }

    private final List<Body> bodies = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix drawMatrix = new Matrix();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();
    private final float density;

    private final LinearLayout quoteBox;
    private final TextView tvQuote;
    private final TextView tvAuthor;
    private final TextView tvHint;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private float tiltX = 0f;
    private boolean active = false;
    private boolean reassembling = false;
    private long reassembleStartMs = 0L;
    private long lastFrameNs = 0L;
    private Runnable autoReassembleRunnable;

    public SettingsGravityOverlay(@NonNull Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setVisibility(GONE);
        setClickable(true);
        setFocusable(true);
        setBackgroundColor(0x00000000);
        setOnClickListener(v -> reassemble());

        // Quiet Steve Jobs quote revealed strictly in the clean open space above
        quoteBox = new LinearLayout(context);
        quoteBox.setOrientation(LinearLayout.VERTICAL);
        quoteBox.setGravity(Gravity.CENTER_HORIZONTAL);
        quoteBox.setPadding(dp(26), dp(24), dp(26), dp(12));
        quoteBox.setAlpha(0f);
        quoteBox.setTranslationY(-dp(10));

        tvQuote = new TextView(context);
        tvQuote.setText("“The people who are crazy enough to think they can change the world are the ones who do.”");
        tvQuote.setGravity(Gravity.CENTER);
        tvQuote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tvQuote.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        tvQuote.setLineSpacing(dp(4), 1f);
        quoteBox.addView(tvQuote);

        tvAuthor = new TextView(context);
        tvAuthor.setText("— Steve Jobs");
        tvAuthor.setGravity(Gravity.CENTER);
        tvAuthor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvAuthor.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(10);
        quoteBox.addView(tvAuthor, alp);

        tvHint = new TextView(context);
        tvHint.setText("Tilt your phone · Tap anywhere to return");
        tvHint.setGravity(Gravity.CENTER);
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(14);
        quoteBox.addView(tvHint, hlp);

        LayoutParams qlp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        qlp.topMargin = dp(86);
        addView(quoteBox, qlp);

        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    public boolean isActive() {
        return active;
    }

    public void triggerDrop(@NonNull List<View> targets, int bottomFloorInsetPx) {
        if (active) {
            reassemble();
            return;
        }
        int hostW = getWidth();
        int hostH = getHeight();
        if ((hostW <= 0 || hostH <= 0) && getParent() instanceof View) {
            View parent = (View) getParent();
            hostW = parent.getWidth();
            hostH = parent.getHeight();
        }
        if (hostW <= 0 || hostH <= 0) return;

        // Refresh quote colors strictly from the live CLOY theme (zero unreadable washes!)
        tvQuote.setTextColor(ContextCompat.getColor(getContext(), R.color.cloy_text));
        tvAuthor.setTextColor(CloyTheme.accentColor(getContext()));
        tvHint.setTextColor(ContextCompat.getColor(getContext(), R.color.cloy_text_tertiary));

        releaseBitmaps();
        int[] myLoc = new int[2];
        getLocationOnScreen(myLoc);
        float floorY = hostH - bottomFloorInsetPx;

        for (int i = 0; i < targets.size(); i++) {
            View src = targets.get(i);
            if (src == null || src.getVisibility() != VISIBLE
                    || src.getWidth() <= 0 || src.getHeight() <= 0) continue;

            Bitmap snap = captureView(src);
            if (snap == null) continue;

            int[] loc = new int[2];
            src.getLocationOnScreen(loc);
            float origX = loc[0] - myLoc[0];
            float origY = loc[1] - myLoc[1];
            float w = src.getWidth();
            float h = src.getHeight();
            float stackLift = Math.min(28f * density, (targets.size() - 1 - i) * 4f * density);
            float maxY = Math.max(0f, (floorY - h - origY) - stackLift * 0.4f);

            float vx = (rng.nextFloat() - 0.5f) * 2.8f * density;
            float vy = -(1.4f + rng.nextFloat() * 2.2f) * density;
            float vrot = (rng.nextFloat() - 0.5f) * 2.8f;
            float bounce = 0.34f + rng.nextFloat() * 0.16f;

            bodies.add(new Body(src, snap, origX, origY, w, h, vx, vy, vrot, bounce, maxY));
            src.setAlpha(0f);
        }

        if (bodies.isEmpty()) return;

        active = true;
        reassembling = false;
        tiltX = 0f;
        lastFrameNs = System.nanoTime();
        setVisibility(VISIBLE);
        setAlpha(1f);

        quoteBox.animate().cancel();
        quoteBox.setAlpha(0f);
        quoteBox.setTranslationY(-dp(10));
        quoteBox.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(320L)
                .setDuration(460L)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .setListener(null)
                .start();

        registerSensor();
        cancelAutoReassemble();
        autoReassembleRunnable = this::reassemble;
        handler.postDelayed(autoReassembleRunnable, AUTO_REASSEMBLE_MS);
        postInvalidateOnAnimation();
    }

    public void reassemble() {
        if (!active || reassembling) return;
        reassembling = true;
        cancelAutoReassemble();
        unregisterSensor();
        reassembleStartMs = System.nanoTime() / 1_000_000L;

        for (Body b : bodies) {
            b.restStartX = b.x;
            b.restStartY = b.y;
            b.restStartRot = b.rot;
        }

        quoteBox.animate().cancel();
        quoteBox.animate()
                .alpha(0f)
                .translationY(-dp(10))
                .setStartDelay(0L)
                .setDuration(240L)
                .setListener(null)
                .start();
        postInvalidateOnAnimation();
    }

    public void resetImmediate() {
        cancelAutoReassemble();
        unregisterSensor();
        quoteBox.animate().cancel();
        quoteBox.setAlpha(0f);
        active = false;
        reassembling = false;
        for (Body b : bodies) {
            if (b.source != null) b.source.setAlpha(1f);
        }
        releaseBitmaps();
        setVisibility(GONE);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (!active || bodies.isEmpty()) return;

        long nowNs = System.nanoTime();
        float dt = Math.min(2.2f, Math.max(0.5f, (nowNs - lastFrameNs) / 16_666_667f));
        lastFrameNs = nowNs;

        if (!reassembling) {
            float g = 0.72f * density * dt;
            float gx = tiltX * 0.58f * density * dt;
            float viewW = getWidth();

            for (Body b : bodies) {
                b.vy += g;
                b.vx += gx;
                b.vx *= (float) Math.pow(0.985, dt);
                b.x += b.vx * dt;
                b.y += b.vy * dt;
                b.rot += b.vrot * dt;

                // Floor bounce above dock
                if (b.y >= b.maxY) {
                    b.y = b.maxY;
                    if (Math.abs(b.vy) > 1.2f * density) {
                        b.vy = -b.vy * b.bounce;
                        b.vrot *= 0.62f;
                        b.vx *= 0.82f;
                    } else {
                        b.vy = 0f;
                        b.vrot *= 0.84f;
                        b.vx *= 0.90f;
                    }
                }

                // Side screen walls
                float minX = -b.origX + 8f * density;
                float maxX = viewW - b.origX - b.w - 8f * density;
                if (b.x < minX) {
                    b.x = minX;
                    b.vx = -b.vx * 0.45f;
                    b.vrot *= 0.7f;
                } else if (b.x > maxX) {
                    b.x = maxX;
                    b.vx = -b.vx * 0.45f;
                    b.vrot *= 0.7f;
                }

                // Gentle lean toward tilt when settled on the floor
                if (Math.abs(b.vy) < 0.5f * density && b.y >= b.maxY - 2f) {
                    b.rot += (tiltX * 14f - b.rot) * 0.045f * dt;
                }

                drawBody(canvas, b);
            }
            postInvalidateOnAnimation();
        } else {
            long elapsed = (nowNs / 1_000_000L) - reassembleStartMs;
            float dur = 700f;
            float t = Math.min(1f, elapsed / dur);
            float eased = new OvershootInterpolator(1.15f).getInterpolation(t);
            for (Body b : bodies) {
                b.x = b.restStartX * (1f - eased);
                b.y = b.restStartY * (1f - eased);
                b.rot = b.restStartRot * (1f - eased);
                drawBody(canvas, b);
            }
            if (t < 1f) {
                postInvalidateOnAnimation();
            } else {
                active = false;
                reassembling = false;
                for (Body b : bodies) {
                    if (b.source != null) {
                        b.source.animate().cancel();
                        b.source.setAlpha(1f);
                    }
                }
                releaseBitmaps();
                setVisibility(GONE);
            }
        }
    }

    private void drawBody(Canvas canvas, Body b) {
        if (b.bmp == null || b.bmp.isRecycled()) return;
        float cx = b.w * 0.5f;
        float cy = b.h * 0.5f;
        drawMatrix.reset();
        drawMatrix.postTranslate(-cx, -cy);
        drawMatrix.postRotate(b.rot);
        drawMatrix.postTranslate(b.origX + cx + b.x, b.origY + cy + b.y);
        canvas.drawBitmap(b.bmp, drawMatrix, paint);
    }

    private Bitmap captureView(View v) {
        try {
            Bitmap bmp = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            v.draw(c);
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void releaseBitmaps() {
        for (Body b : bodies) {
            if (b.bmp != null && !b.bmp.isRecycled()) {
                b.bmp.recycle();
            }
        }
        bodies.clear();
    }

    private void registerSensor() {
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    private void unregisterSensor() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    private void cancelAutoReassemble() {
        if (autoReassembleRunnable != null) {
            handler.removeCallbacks(autoReassembleRunnable);
            autoReassembleRunnable = null;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length < 1) return;
        // Phone tilted right produces negative accel X; invert so cards slide downhill
        float raw = -event.values[0] / 5.5f;
        float clamped = Math.max(-1.2f, Math.min(1.2f, raw));
        tiltX = tiltX * 0.72f + clamped * 0.28f;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    public void onPauseHost() {
        if (active) {
            resetImmediate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        resetImmediate();
        super.onDetachedFromWindow();
    }

    private int dp(int v) {
        return Math.round(v * density);
    }
}
