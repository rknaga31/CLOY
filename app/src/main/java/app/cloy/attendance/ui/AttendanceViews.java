package app.cloy.attendance.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import app.cloy.R;
import app.cloy.ui.CloyTheme;
import app.cloy.ui.UiDialogs;

/**
 * Custom tactile UI primitives exclusively for the Faculty Attendance module:
 * - NotchedPerforationView: crisp ticket notches + dashed divider synced to CLOY window color
 * - QuietRingXView: completely still hollow ring -> fills crimson & draws white X strokes on tap
 * - StrikeNameView: smooth horizontal pen strike across student name (register number untouched)
 * - Styling helpers matching CLOY's Aurora/Sunset Light & Dark theme colors
 */
final class AttendanceViews {
    private AttendanceViews() {}

    static int dp(Context ctx, int value) {
        return UiDialogs.dp(ctx, value);
    }

    static int color(Context ctx, int resId) {
        return ContextCompat.getColor(ctx, resId);
    }

    static GradientDrawable roundedBox(int fillColor, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) gd.setStroke(strokePx, strokeColor);
        return gd;
    }

    static TextView makeHeaderBrand(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setText("Cloy");
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        tv.setTypeface(android.graphics.Typeface.create("cursive", android.graphics.Typeface.BOLD));
        tv.setPadding(dp(ctx, 2), 0, dp(ctx, 2), 0);
        CloyTheme.applyWordmarkGradient(ctx, tv);
        return tv;
    }

    static LinearLayout makeTopBar(Context ctx, String backLabel, String title, View rightView, Runnable onBack) {
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12));
        bar.setBackgroundColor(color(ctx, R.color.cloy_surface));

        TextView btnBack = new TextView(ctx);
        btnBack.setText(backLabel == null ? "← Back" : backLabel);
        btnBack.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnBack.setTypeface(null, android.graphics.Typeface.BOLD);
        btnBack.setTextColor(CloyTheme.accentColor(ctx));
        btnBack.setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6));
        btnBack.setClickable(true);
        btnBack.setFocusable(true);
        if (onBack != null) btnBack.setOnClickListener(v -> onBack.run());
        bar.addView(btnBack);

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(color(ctx, R.color.cloy_text));
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(tvTitle);

        if (rightView != null) {
            bar.addView(rightView);
        } else {
            bar.addView(makeHeaderBrand(ctx));
        }
        return bar;
    }

    static View makeHairline(Context ctx) {
        View v = new View(ctx);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1))));
        v.setBackgroundColor(color(ctx, R.color.cloy_border));
        return v;
    }

    /** Crisp D1 boarding-ticket perforation divider with semicircular side cutouts. */
    static final class NotchedPerforationView extends View {
        private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        NotchedPerforationView(Context ctx) {
            super(ctx);
            int lineCol = color(ctx, R.color.cloy_border_strong);
            int winCol = CloyTheme.isSunset(ctx)
                    ? color(ctx, R.color.sunset_bg_mid)
                    : color(ctx, R.color.cloy_bg_mid);

            dashPaint.setColor(lineCol);
            dashPaint.setStyle(Paint.Style.STROKE);
            dashPaint.setStrokeWidth(dp(ctx, 1) * 1.4f);
            dashPaint.setPathEffect(new DashPathEffect(new float[]{dp(ctx, 5), dp(ctx, 4)}, 0f));

            cutPaint.setColor(winCol);
            cutPaint.setStyle(Paint.Style.FILL);

            strokePaint.setColor(color(ctx, R.color.cloy_border));
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(1f, dp(ctx, 1)));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(getContext(), 18));
        }

        @Override
        protected void onDraw(Canvas c) {
            float cy = getHeight() * 0.5f;
            float r = dp(getContext(), 9);
            c.drawLine(r + dp(getContext(), 4), cy, getWidth() - r - dp(getContext(), 4), cy, dashPaint);
            c.drawCircle(0, cy, r, cutPaint);
            c.drawCircle(getWidth(), cy, r, cutPaint);
            c.drawArc(new RectF(-r, cy - r, r, cy + r), -90f, 180f, false, strokePaint);
            c.drawArc(new RectF(getWidth() - r, cy - r, getWidth() + r, cy + r), 90f, 180f, false, strokePaint);
        }
    }

    /** Completely still hollow circle that fills crimson & draws a white X stroke on tap (zero blinking). */
    static final class QuietRingXView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint xPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress = 0f;
        private boolean marked = false;
        private ValueAnimator anim;

        QuietRingXView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(ctx, 1) * 1.6f);
            ringPaint.setColor(color(ctx, R.color.cloy_border_strong));

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(color(ctx, R.color.cloy_err_text));

            xPaint.setStyle(Paint.Style.STROKE);
            xPaint.setStrokeWidth(dp(ctx, 2));
            xPaint.setStrokeCap(Paint.Cap.ROUND);
            xPaint.setColor(0xFFFFFFFF);
        }

        void setMarked(boolean isMarked, boolean animate) {
            if (this.marked == isMarked && !animate) {
                progress = isMarked ? 1f : 0f;
                invalidate();
                return;
            }
            this.marked = isMarked;
            if (anim != null) anim.cancel();
            if (!animate) {
                progress = isMarked ? 1f : 0f;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(progress, isMarked ? 1f : 0f);
            anim.setDuration(240L);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(va -> {
                progress = (float) va.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int sz = dp(getContext(), 28);
            setMeasuredDimension(sz, sz);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float r = Math.min(cx, cy) - dp(getContext(), 2);

            if (progress > 0.01f) {
                fillPaint.setAlpha(Math.round(255 * Math.min(1f, progress * 1.4f)));
                c.drawCircle(cx, cy, r, fillPaint);
            }
            ringPaint.setColor(progress > 0.2f
                    ? color(getContext(), R.color.cloy_err_text)
                    : color(getContext(), R.color.cloy_border_strong));
            c.drawCircle(cx, cy, r, ringPaint);

            if (progress > 0.15f) {
                float p1 = Math.min(1f, Math.max(0f, (progress - 0.15f) / 0.45f));
                float p2 = Math.min(1f, Math.max(0f, (progress - 0.45f) / 0.55f));
                float d = r * 0.44f;
                c.drawLine(cx - d, cy - d, cx - d + 2f * d * p1, cy - d + 2f * d * p1, xPaint);
                if (p2 > 0f) {
                    c.drawLine(cx + d, cy - d, cx + d - 2f * d * p2, cy - d + 2f * d * p2, xPaint);
                }
            }
        }
    }

    /** TextView with smooth horizontal crimson pen strike animation (used strictly on student NAME). */
    static final class StrikeNameView extends TextView {
        private final Paint strikePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float strikeProgress = 0f;
        private boolean struck = false;
        private ValueAnimator anim;

        StrikeNameView(Context ctx) {
            super(ctx);
            strikePaint.setColor(color(ctx, R.color.cloy_err_text));
            strikePaint.setAlpha(200);
            strikePaint.setStrokeWidth(dp(ctx, 1) * 1.6f);
            strikePaint.setStrokeCap(Paint.Cap.ROUND);
        }

        void setStruck(boolean isStruck, boolean animate) {
            this.struck = isStruck;
            if (anim != null) anim.cancel();
            if (!animate) {
                strikeProgress = isStruck ? 1f : 0f;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(strikeProgress, isStruck ? 1f : 0f);
            anim.setDuration(260L);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(va -> {
                strikeProgress = (float) va.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (strikeProgress > 0.01f && getLayout() != null && getLayout().getLineCount() > 0) {
                float y = getHeight() * 0.53f;
                float textW = Math.min(getWidth(), getLayout().getLineWidth(0) + getPaddingLeft() + dp(getContext(), 2));
                canvas.drawLine(0f, y, textW * strikeProgress, y, strikePaint);
            }
        }
    }
}
