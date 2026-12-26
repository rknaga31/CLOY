package app.cloy.ui;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.data.Prefs;

/**
 * Lightweight, zero-dependency 1-time 3-tap Spotlight Tour.
 * Highlights real controls on Today right after the user saves their first timetable.
 */
public final class SpotlightTour {
    private static boolean active = false;

    public static final class Step {
        public final View target;
        public final String title;
        public final String body;

        public Step(View target, String title, String body) {
            this.target = target;
            this.title = title;
            this.body = body;
        }
    }

    private SpotlightTour() {}

    public static boolean show(Activity activity, List<Step> rawSteps) {
        if (activity == null || activity.isFinishing() || active) return false;
        List<Step> steps = new ArrayList<>();
        for (Step s : rawSteps) {
            if (s != null && s.target != null && s.target.isShown()
                    && s.target.getWidth() > 0 && s.target.getHeight() > 0) {
                steps.add(s);
            }
        }
        if (steps.isEmpty()) return false;

        ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return false;

        Prefs prefs = new Prefs(activity);
        active = true;

        FrameLayout overlay = new FrameLayout(activity);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrimView scrim = new ScrimView(activity);
        scrim.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.addView(scrim);

        // Tooltip card
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int cardPad = UiDialogs.dp(activity, 16);
        card.setPadding(cardPad, cardPad, cardPad, cardPad);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(UiDialogs.dp(activity, 18));
        cardBg.setColor(ContextCompat.getColor(activity, R.color.cloy_surface_solid));
        cardBg.setStroke(UiDialogs.dp(activity, 1), ContextCompat.getColor(activity, R.color.cloy_border));
        card.setBackground(cardBg);
        card.setElevation(UiDialogs.dp(activity, 8));

        TextView tvStep = new TextView(activity);
        tvStep.setTextSize(10.5f);
        tvStep.setTypeface(null, Typeface.BOLD);
        tvStep.setLetterSpacing(0.06f);
        tvStep.setTextColor(ContextCompat.getColor(activity, R.color.cloy_accent));

        TextView tvTitle = new TextView(activity);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(activity, R.color.cloy_text));
        tvTitle.setPadding(0, UiDialogs.dp(activity, 4), 0, 0);

        TextView tvBody = new TextView(activity);
        tvBody.setTextSize(12.5f);
        tvBody.setTextColor(ContextCompat.getColor(activity, R.color.cloy_text_secondary));
        tvBody.setLineSpacing(UiDialogs.dp(activity, 2), 1f);
        tvBody.setPadding(0, UiDialogs.dp(activity, 4), 0, UiDialogs.dp(activity, 14));

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnSkip = new TextView(activity);
        btnSkip.setText("Skip");
        btnSkip.setTextSize(12.5f);
        btnSkip.setTypeface(null, Typeface.BOLD);
        btnSkip.setTextColor(ContextCompat.getColor(activity, R.color.cloy_text_tertiary));
        btnSkip.setPadding(UiDialogs.dp(activity, 6), UiDialogs.dp(activity, 8), UiDialogs.dp(activity, 14), UiDialogs.dp(activity, 8));

        View spacer = new View(activity);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnNext = new TextView(activity);
        btnNext.setTextSize(12.5f);
        btnNext.setTypeface(null, Typeface.BOLD);
        btnNext.setTextColor(ContextCompat.getColor(activity, R.color.cloy_accent_text));
        btnNext.setPadding(UiDialogs.dp(activity, 18), UiDialogs.dp(activity, 9), UiDialogs.dp(activity, 18), UiDialogs.dp(activity, 9));
        GradientDrawable nextBg = new GradientDrawable();
        nextBg.setCornerRadius(UiDialogs.dp(activity, 10));
        nextBg.setColor(ContextCompat.getColor(activity, R.color.cloy_accent));
        btnNext.setBackground(nextBg);

        btnRow.addView(btnSkip);
        btnRow.addView(spacer);
        btnRow.addView(btnNext);

        card.addView(tvStep);
        card.addView(tvTitle);
        card.addView(tvBody);
        card.addView(btnRow);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int sideMargin = UiDialogs.dp(activity, 18);
        cardLp.leftMargin = sideMargin;
        cardLp.rightMargin = sideMargin;
        overlay.addView(card, cardLp);

        final int[] index = new int[]{0};

        Runnable dismiss = () -> {
            prefs.setTourSeen(true);
            active = false;
            overlay.animate().alpha(0f).setDuration(160).withEndAction(() -> root.removeView(overlay)).start();
        };

        Runnable[] renderStep = new Runnable[1];
        renderStep[0] = () -> {
            Step s = steps.get(index[0]);
            tvStep.setText((index[0] + 1) + " / " + steps.size());
            tvTitle.setText(s.title);
            tvBody.setText(s.body);
            btnNext.setText(index[0] == steps.size() - 1 ? "Got it" : "Next");

            int[] rootLoc = new int[2];
            int[] targetLoc = new int[2];
            root.getLocationInWindow(rootLoc);
            s.target.getLocationInWindow(targetLoc);

            float pad = UiDialogs.dp(activity, 6);
            RectF hole = new RectF(
                    targetLoc[0] - rootLoc[0] - pad,
                    targetLoc[1] - rootLoc[1] - pad,
                    targetLoc[0] - rootLoc[0] + s.target.getWidth() + pad,
                    targetLoc[1] - rootLoc[1] + s.target.getHeight() + pad
            );
            scrim.setHole(hole, UiDialogs.dp(activity, 12));

            card.post(() -> {
                int rootH = root.getHeight();
                int cardH = card.getHeight();
                int gap = UiDialogs.dp(activity, 14);
                float targetTop = hole.top;
                float targetBot = hole.bottom;

                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
                if (targetBot + gap + cardH < rootH - UiDialogs.dp(activity, 20)) {
                    lp.gravity = Gravity.TOP;
                    lp.topMargin = Math.round(targetBot + gap);
                } else {
                    lp.gravity = Gravity.TOP;
                    lp.topMargin = Math.max(UiDialogs.dp(activity, 24), Math.round(targetTop - gap - cardH));
                }
                card.setLayoutParams(lp);
            });
        };

        btnSkip.setOnClickListener(v -> dismiss.run());
        btnNext.setOnClickListener(v -> {
            if (index[0] < steps.size() - 1) {
                index[0]++;
                renderStep[0].run();
            } else {
                dismiss.run();
            }
        });

        overlay.setAlpha(0f);
        root.addView(overlay);
        overlay.animate().alpha(1f).setDuration(180).start();
        overlay.post(renderStep[0]);
        return true;
    }

    private static final class ScrimView extends View {
        private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private RectF hole;
        private float radius;

        ScrimView(Activity ctx) {
            super(ctx);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            dimPaint.setColor(Color.argb(172, 15, 23, 42));
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(UiDialogs.dp(ctx, 2));
            ringPaint.setColor(Color.argb(220, 147, 197, 253));
        }

        void setHole(RectF r, float cornerRadius) {
            this.hole = r;
            this.radius = cornerRadius;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawRect(0, 0, getWidth(), getHeight(), dimPaint);
            if (hole != null) {
                canvas.drawRoundRect(hole, radius, radius, clearPaint);
                canvas.drawRoundRect(hole, radius, radius, ringPaint);
            }
        }
    }
}
