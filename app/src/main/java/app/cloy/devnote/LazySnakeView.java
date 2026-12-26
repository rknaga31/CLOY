package app.cloy.devnote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lazy Hallway Snake — calm pastel wrap-around classic with zero stressful Game Over.
 * Supports both touch swipe gestures and D-pad controls.
 */
final class LazySnakeView extends View {
    private static final int COLS = 12;
    private static final int ROWS = 11;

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
    private int foodX = 8, foodY = 6;
    private boolean running = false;
    private float downX, downY;
    private Runnable onWallNote, onFoodNote;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            step();
            handler.postDelayed(this, 235L);
        }
    };

    LazySnakeView(Context ctx, boolean sunset, boolean dark) {
        super(ctx);
        this.sunset = sunset;
        this.dark = dark;
        this.d = ctx.getResources().getDisplayMetrics().density;
        snake.add(new int[]{5, 5});
        snake.add(new int[]{4, 5});
        snake.add(new int[]{3, 5});
    }

    void setListeners(Runnable onWall, Runnable onFood) {
        this.onWallNote = onWall;
        this.onFoodNote = onFood;
    }

    boolean isRunning() {
        return running;
    }

    void toggle() {
        if (running) pause();
        else {
            running = true;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 200L);
        }
    }

    void pause() {
        running = false;
        handler.removeCallbacks(tick);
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
            if (onFoodNote != null) onFoodNote.run();
            if (snake.size() > 14) snake.remove(snake.size() - 1);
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
                downX = ev.getX();
                downY = ev.getY();
                return true;
            case MotionEvent.ACTION_UP:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                float min = 18f * d;
                if (Math.abs(dx) > min || Math.abs(dy) > min) {
                    if (Math.abs(dx) > Math.abs(dy)) setDirection(dx > 0 ? 1 : -1, 0);
                    else setDirection(0, dy > 0 ? 1 : -1);
                }
                return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        float rad = 20f * d;
        rf.set(0, 0, w, h);
        p.setColor(dark ? Color.argb(215, 22, 33, 52) : (sunset ? Color.parseColor("#FFF7F5") : Color.parseColor("#F8FAFC")));
        c.drawRoundRect(rf, rad, rad, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * d);
        p.setColor(dark ? Color.argb(40, 255, 255, 255) : Color.argb(35, 30, 58, 95));
        c.drawRoundRect(rf, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        float cell = Math.min((w - 12f * d) / COLS, (h - 12f * d) / ROWS);
        float ox = (w - COLS * cell) * 0.5f;
        float oy = (h - ROWS * cell) * 0.5f;

        // Subtle grid dots
        p.setColor(dark ? Color.argb(20, 255, 255, 255) : Color.argb(18, 30, 58, 95));
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                c.drawCircle(ox + (col + 0.5f) * cell, oy + (r + 0.5f) * cell, 1.3f * d, p);
            }
        }

        // Amber snack dot
        p.setColor(Color.parseColor("#FBBF24"));
        c.drawCircle(ox + (foodX + 0.5f) * cell, oy + (foodY + 0.5f) * cell, cell * 0.34f, p);

        // Snake segments
        int headCol = Color.parseColor(sunset ? "#DB2777" : "#0284C7");
        int bodyCol = Color.parseColor(sunset ? "#FB923C" : "#6366F1");
        for (int i = snake.size() - 1; i >= 0; i--) {
            int[] seg = snake.get(i);
            float pad = 2f * d;
            rf.set(ox + seg[0] * cell + pad, oy + seg[1] * cell + pad,
                    ox + (seg[0] + 1) * cell - pad, oy + (seg[1] + 1) * cell - pad);
            p.setColor(i == 0 ? headCol : bodyCol);
            c.drawRoundRect(rf, 5.5f * d, 5.5f * d, p);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        pause();
        super.onDetachedFromWindow();
    }
}
