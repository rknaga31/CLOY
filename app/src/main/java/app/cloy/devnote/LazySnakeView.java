package app.cloy.devnote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lazy Hallway Snake — calm pastel wrap-around classic with zero stressful Game Over.
 * Supports smooth live full-board drag steering (auto-starts on first drag!) with zero
 * clunky buttons blocking the playfield.
 */
final class LazySnakeView extends View {
    private static final int COLS = 14;
    private static final int ROWS = 14;

    private final List<int[]> snake = new ArrayList<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();
    private final boolean sunset;
    private final boolean dark;
    private final float d;

    private int dirX = 1, dirY = 0;
    private int nextDirX = 1, nextDirY = 0;
    private int foodX = 9, foodY = 7;
    private boolean running = false;
    private float dragAnchorX, dragAnchorY;
    private Runnable onWallNote, onFoodNote, onStateChanged;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            step();
            handler.postDelayed(this, 200L);
        }
    };

    LazySnakeView(Context ctx, boolean sunset, boolean dark) {
        super(ctx);
        this.sunset = sunset;
        this.dark = dark;
        this.d = ctx.getResources().getDisplayMetrics().density;
        snake.add(new int[]{6, 7});
        snake.add(new int[]{5, 7});
        snake.add(new int[]{4, 7});
    }

    void setListeners(Runnable onWall, Runnable onFood) {
        this.onWallNote = onWall;
        this.onFoodNote = onFood;
    }

    void setOnStateChanged(Runnable listener) {
        this.onStateChanged = listener;
    }

    boolean isRunning() {
        return running;
    }

    void start() {
        if (running) return;
        running = true;
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 140L);
        if (onStateChanged != null) onStateChanged.run();
    }

    void toggle() {
        if (running) pause();
        else start();
    }

    void pause() {
        running = false;
        handler.removeCallbacks(tick);
        if (onStateChanged != null) onStateChanged.run();
    }

    void setDirection(int dx, int dy) {
        if (dx == -dirX && dy == -dirY) return;
        nextDirX = dx;
        nextDirY = dy;
    }

    private void step() {
        dirX = nextDirX;
        dirY = nextDirY;
        int nx = snake.get(0)[0] + dirX;
        int ny = snake.get(0)[1] + dirY;
        if (nx < 0 || nx >= COLS || ny < 0 || ny >= ROWS) {
            nx = (nx + COLS) % COLS;
            ny = (ny + ROWS) % ROWS;
            if (onWallNote != null) onWallNote.run();
        }
        snake.add(0, new int[]{nx, ny});
        if (nx == foodX && ny == foodY) {
            foodX = rng.nextInt(COLS);
            foodY = rng.nextInt(ROWS);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (onFoodNote != null) onFoodNote.run();
            if (snake.size() > 16) snake.remove(snake.size() - 1);
        } else {
            snake.remove(snake.size() - 1);
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragAnchorX = ev.getX();
                dragAnchorY = ev.getY();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - dragAnchorX;
                float dy = ev.getY() - dragAnchorY;
                float threshold = 16f * d;
                if (Math.hypot(dx, dy) >= threshold) {
                    if (Math.abs(dx) > Math.abs(dy)) {
                        setDirection(dx > 0 ? 1 : -1, 0);
                    } else {
                        setDirection(0, dy > 0 ? 1 : -1);
                    }
                    dragAnchorX = ev.getX();
                    dragAnchorY = ev.getY();
                    if (!running) start();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (!running) start();
                return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        float rad = 24f * d;
        rf.set(0, 0, w, h);
        p.setColor(dark ? Color.argb(220, 17, 29, 44) : (sunset ? Color.parseColor("#FFF8F6") : Color.parseColor("#F8FAFC")));
        c.drawRoundRect(rf, rad, rad, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * d);
        p.setColor(dark ? Color.argb(42, 255, 255, 255) : Color.argb(30, 15, 23, 42));
        c.drawRoundRect(rf, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        float cell = Math.min((w - 16f * d) / COLS, (h - 16f * d) / ROWS);
        float ox = (w - COLS * cell) * 0.5f;
        float oy = (h - ROWS * cell) * 0.5f;

        // Subtle calming dot grid
        p.setColor(dark ? Color.argb(22, 255, 255, 255) : Color.argb(18, 15, 23, 42));
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                c.drawCircle(ox + (col + 0.5f) * cell, oy + (r + 0.5f) * cell, 1.25f * d, p);
            }
        }

        // Soft glowing amber snack orb
        float fx = ox + (foodX + 0.5f) * cell;
        float fy = oy + (foodY + 0.5f) * cell;
        p.setColor(Color.argb(65, 245, 158, 11));
        c.drawCircle(fx, fy, cell * 0.50f, p);
        p.setColor(Color.parseColor("#F59E0B"));
        c.drawCircle(fx, fy, cell * 0.31f, p);

        // Smooth rounded snake segments
        int headCol = Color.parseColor(sunset ? "#DB2777" : "#0D9488");
        int bodyCol = Color.parseColor(sunset ? "#F97316" : "#14B8A6");
        for (int i = snake.size() - 1; i >= 0; i--) {
            int[] seg = snake.get(i);
            float pad = 2f * d;
            rf.set(ox + seg[0] * cell + pad, oy + seg[1] * cell + pad,
                    ox + (seg[0] + 1) * cell - pad, oy + (seg[1] + 1) * cell - pad);
            p.setColor(i == 0 ? headCol : bodyCol);
            if (i > 0) {
                p.setAlpha(Math.max(135, 240 - i * 8));
            } else {
                p.setAlpha(255);
            }
            c.drawRoundRect(rf, cell * 0.34f, cell * 0.34f, p);
        }
        p.setAlpha(255);
    }

    @Override
    protected void onDetachedFromWindow() {
        pause();
        super.onDetachedFromWindow();
    }
}
