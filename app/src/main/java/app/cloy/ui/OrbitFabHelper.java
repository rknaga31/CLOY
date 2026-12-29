package app.cloy.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import app.cloy.R;

/**
 * Shared 01 · Orbit Radial Thumb Arc overlay anchored to CLOY's existing bottom-right
 * 56dp Bento FAB (ic_quick_bento). Exact R = 104dp quarter-circle geometry with centered
 * 42dp nodes, non-clipping pill labels, translucent scrim, and optional whisper nudge.
 */
public final class OrbitFabHelper {
    public static final class Action {
        public final int iconRes;
        public final String label;
        public final boolean primary;
        public final Runnable onClick;

        public Action(int iconRes, String label, boolean primary, Runnable onClick) {
            this.iconRes = iconRes;
            this.label = label;
            this.primary = primary;
            this.onClick = onClick;
        }
    }

    private static final int FAB_SIZE_DP = 56;
    private static final int FAB_END_DP = 16;
    private static final int FAB_BOTTOM_DP = 98; // clears floating dock (62+14=76dp) + 22dp breathing gap
    private static final int NODE_SIZE_DP = 42;
    private static final int RADIUS_DP = 104;

    private final Context ctx;
    private final FrameLayout root;
    private final View scrim;
    private final ArcRingView ringView;
    private final View pulseView;
    private final FrameLayout fabBtn;
    private final ImageView fabIcon;
    private final List<FrameLayout> nodeContainers = new ArrayList<>();
    private final List<TextView> nodeLabels = new ArrayList<>();
    private final List<Action> currentActions = new ArrayList<>();
    private final List<Float> targetTx = new ArrayList<>();
    private final List<Float> targetTy = new ArrayList<>();

    private LinearLayout whisperCard;
    private ObjectAnimator pulseAnim;
    private Runnable onFirstOpenListener;
    private boolean isOpen = false;
    private boolean whisperActive = false;
    private boolean scrollTucked = false;

    public OrbitFabHelper(@NonNull FrameLayout root, @NonNull List<Action> actions) {
        this.ctx = root.getContext();
        this.root = root;

        int fabSize = dp(FAB_SIZE_DP);
        int fabEnd = dp(FAB_END_DP);
        int fabBottom = dp(FAB_BOTTOM_DP);
        int fabCenterEnd = fabEnd + fabSize / 2;
        int fabCenterBottom = fabBottom + fabSize / 2;

        // Translucent scrim
        scrim = new View(ctx);
        scrim.setBackgroundColor(0x3D0F172A);
        scrim.setAlpha(0f);
        scrim.setVisibility(View.GONE);
        scrim.setClickable(true);
        scrim.setFocusable(true);
        scrim.setOnClickListener(v -> setOpen(false, true));
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Dashed orbital guide arc centered mathematically on FAB center
        int radiusPx = dp(RADIUS_DP);
        ringView = new ArcRingView(ctx, radiusPx);
        ringView.setAlpha(0f);
        ringView.setVisibility(View.GONE);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(radiusPx * 2, radiusPx * 2);
        rlp.gravity = Gravity.BOTTOM | Gravity.END;
        rlp.rightMargin = fabCenterEnd - radiusPx;
        rlp.bottomMargin = fabCenterBottom - radiusPx;
        root.addView(ringView, rlp);

        // Optional gentle pulse ring behind FAB (for Today smart whisper nudge)
        pulseView = new View(ctx);
        pulseView.setVisibility(View.GONE);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(fabSize, fabSize);
        plp.gravity = Gravity.BOTTOM | Gravity.END;
        plp.rightMargin = fabEnd;
        plp.bottomMargin = fabBottom;
        root.addView(pulseView, plp);

        // Existing 56dp Bento FAB (ic_quick_bento kept untouched!)
        fabBtn = new FrameLayout(ctx);
        fabBtn.setElevation(dp(10));
        fabBtn.setClickable(true);
        fabBtn.setFocusable(true);
        fabBtn.setContentDescription("Quick actions");
        fabIcon = new ImageView(ctx);
        fabIcon.setImageResource(R.drawable.ic_quick_bento);
        fabBtn.addView(fabIcon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(fabSize, fabSize);
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.rightMargin = fabEnd;
        flp.bottomMargin = fabBottom;
        fabBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            setOpen(!isOpen, true);
        });
        root.addView(fabBtn, flp);

        setActions(actions);
        refreshTheme();
    }

    public void setOnOpenListener(Runnable listener) {
        this.onFirstOpenListener = listener;
    }

    public void setActions(@NonNull List<Action> actions) {
        for (View v : nodeContainers) root.removeView(v);
        for (View v : nodeLabels) root.removeView(v);
        nodeContainers.clear();
        nodeLabels.clear();
        targetTx.clear();
        targetTy.clear();
        currentActions.clear();
        currentActions.addAll(actions);

        int count = actions.size();
        if (count == 0) return;

        int nodeSize = dp(NODE_SIZE_DP);
        int fabSize = dp(FAB_SIZE_DP);
        int fabCenterEnd = dp(FAB_END_DP) + fabSize / 2;
        int fabCenterBottom = dp(FAB_BOTTOM_DP) + fabSize / 2;
        int radiusPx = dp(RADIUS_DP);

        for (int i = 0; i < count; i++) {
            Action act = actions.get(i);
            double angleDeg = (count == 1) ? 90.0 : (90.0 - (90.0 * i) / (count - 1));
            double rad = Math.toRadians(angleDeg);
            float tx = (float) (-radiusPx * Math.cos(rad));
            float ty = (float) (-radiusPx * Math.sin(rad));
            targetTx.add(tx);
            targetTy.add(ty);

            FrameLayout circle = new FrameLayout(ctx);
            circle.setVisibility(View.GONE);
            circle.setAlpha(0f);
            circle.setElevation(dp(7));
            circle.setClickable(true);
            circle.setFocusable(true);
            circle.setContentDescription(act.label);
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(act.iconRes);
            circle.addView(iv, new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
            circle.setTag(act.primary ? "primary" : "normal");
            circle.setOnClickListener(v -> {
                setOpen(false, false);
                if (act.onClick != null) act.onClick.run();
            });
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(nodeSize, nodeSize);
            clp.gravity = Gravity.BOTTOM | Gravity.END;
            clp.rightMargin = fabCenterEnd - nodeSize / 2;
            clp.bottomMargin = fabCenterBottom - nodeSize / 2;

            TextView pill = new TextView(ctx);
            pill.setVisibility(View.GONE);
            pill.setAlpha(0f);
            pill.setText(act.label);
            // Use DIP so extreme system font-scaling never blows pills into neighboring radial circles
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setSingleLine(true);
            pill.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
            pill.setBackgroundResource(R.drawable.bg_card);
            pill.setElevation(dp(8));
            pill.setPadding(dp(8), dp(3), dp(8), dp(3));
            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setOnClickListener(v -> {
                setOpen(false, false);
                if (act.onClick != null) act.onClick.run();
            });
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.gravity = Gravity.BOTTOM | Gravity.END;
            if (i == 0 && count >= 4) {
                // 4-node Faculty arc: place top "Attendance" pill cleanly ABOVE its circle
                // so it can NEVER collide with the 60° "QR" circle underneath.
                llp.rightMargin = dp(FAB_END_DP);
                llp.bottomMargin = fabCenterBottom + nodeSize / 2 + dp(6);
            } else if (i == 0) {
                // 3-node arc (Calendar/Timetable/Student): left of circle, raised 9dp
                // to clear both the 45° circle below and Calendar's Events card above.
                llp.rightMargin = fabCenterEnd + nodeSize / 2 + dp(10);
                llp.bottomMargin = fabCenterBottom - dp(2);
            } else {
                // Diagonal & leftmost (0°) nodes: cleanly to the LEFT of their circle.
                llp.rightMargin = fabCenterEnd + nodeSize / 2 + dp(10);
                llp.bottomMargin = fabCenterBottom - dp(11);
            }

            int fabIdx = root.indexOfChild(fabBtn);
            root.addView(circle, Math.max(0, fabIdx), clp);
            root.addView(pill, Math.max(0, root.indexOfChild(fabBtn)), llp);
            nodeContainers.add(circle);
            nodeLabels.add(pill);
        }
        styleNodes();
    }

    public void refreshTheme() {
        fabBtn.setBackground(CloyTheme.makeAccentGradientButton(ctx, 18f));
        pulseView.setBackground(CloyTheme.makeAccentGradientButton(ctx, 18f));
        ringView.setRingColor(CloyTheme.accentColor(ctx));
        styleNodes();
    }

    private void styleNodes() {
        int textCol = ContextCompat.getColor(ctx, R.color.cloy_text);
        int solidCol = ContextCompat.getColor(ctx, R.color.cloy_surface_solid);
        int borderCol = ContextCompat.getColor(ctx, R.color.cloy_border);
        for (int i = 0; i < nodeContainers.size(); i++) {
            FrameLayout circle = nodeContainers.get(i);
            ImageView iv = (ImageView) circle.getChildAt(0);
            boolean primary = "primary".equals(circle.getTag());
            if (primary) {
                circle.setBackground(CloyTheme.makeAccentGradientButton(ctx, 21f));
                iv.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            } else {
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(solidCol);
                gd.setStroke(dp(1), borderCol);
                circle.setBackground(gd);
                iv.setImageTintList(ColorStateList.valueOf(textCol));
            }
            if (i < nodeLabels.size()) {
                TextView pill = nodeLabels.get(i);
                pill.setTextColor(textCol);
                pill.setBackgroundResource(R.drawable.bg_card);
            }
        }
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void setOpen(boolean open, boolean animate) {
        if (isOpen == open && animate) return;
        isOpen = open;
        fabIcon.setImageResource(open ? R.drawable.ic_close : R.drawable.ic_quick_bento);
        fabBtn.setContentDescription(open ? "Close quick actions" : "Quick actions");
        if (animate) {
            fabIcon.setRotation(open ? -45f : 45f);
            fabIcon.animate().rotation(0f).setDuration(200L).start();
        } else {
            fabIcon.setRotation(0f);
        }

        // Hide whisper/pulse while Orbit is open
        if (open) {
            setPulseVisible(false);
            if (whisperCard != null) whisperCard.setVisibility(View.GONE);
            if (onFirstOpenListener != null) onFirstOpenListener.run();
        } else if (whisperActive && whisperCard != null) {
            whisperCard.setVisibility(View.VISIBLE);
            setPulseVisible(true);
        }

        scrim.animate().cancel();
        ringView.animate().cancel();
        if (ctx instanceof MainActivity) {
            MainActivity act = (MainActivity) ctx;
            act.setTopScrimVisible(open, animate, () -> setOpen(false, true));
            act.setActiveOrbit(open ? this : null);
        }
        if (open) {
            scrim.setVisibility(View.VISIBLE);
            ringView.setVisibility(View.VISIBLE);
            if (animate) {
                scrim.animate().alpha(1f).setDuration(190L).start();
                ringView.setScaleX(0.45f);
                ringView.setScaleY(0.45f);
                ringView.animate().alpha(0.42f).scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator(1.1f))
                        .setDuration(280L).start();
            } else {
                scrim.setAlpha(1f);
                ringView.setAlpha(0.42f);
                ringView.setScaleX(1f);
                ringView.setScaleY(1f);
            }
        } else {
            if (animate) {
                scrim.animate().alpha(0f).setDuration(160L)
                        .withEndAction(() -> {
                            if (!isOpen) scrim.setVisibility(View.GONE);
                        }).start();
                ringView.animate().alpha(0f).scaleX(0.45f).scaleY(0.45f).setDuration(160L)
                        .withEndAction(() -> {
                            if (!isOpen) ringView.setVisibility(View.GONE);
                        }).start();
            } else {
                scrim.setAlpha(0f);
                scrim.setVisibility(View.GONE);
                ringView.setAlpha(0f);
                ringView.setVisibility(View.GONE);
            }
        }

        for (int i = 0; i < nodeContainers.size(); i++) {
            View node = nodeContainers.get(i);
            View pill = i < nodeLabels.size() ? nodeLabels.get(i) : null;
            float tx = targetTx.get(i);
            float ty = targetTy.get(i);
            animateNodeView(node, open, animate, tx, ty, i * 16L, true);
            if (pill != null) {
                animateNodeView(pill, open, animate, tx, ty, i * 16L + 12L, false);
            }
        }
    }

    private void animateNodeView(View v, boolean open, boolean animate, float tx, float ty, long delay, boolean spring) {
        v.animate().cancel();
        if (open) {
            v.setVisibility(View.VISIBLE);
            if (animate) {
                v.setAlpha(0f);
                v.setTranslationX(spring ? tx * 0.25f : tx * 0.72f);
                v.setTranslationY(spring ? ty * 0.25f : ty * 0.72f);
                v.setScaleX(spring ? 0.55f : 0.88f);
                v.setScaleY(spring ? 0.55f : 0.88f);
                v.animate()
                        .alpha(1f)
                        .translationX(tx)
                        .translationY(ty)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(delay)
                        .setDuration(spring ? 185L : 160L)
                        .setInterpolator(spring ? new OvershootInterpolator(1.12f) : new DecelerateInterpolator())
                        .start();
            } else {
                v.setAlpha(1f);
                v.setTranslationX(tx);
                v.setTranslationY(ty);
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        } else if (animate) {
            v.animate()
                    .alpha(0f)
                    .translationX(spring ? 0f : tx * 0.65f)
                    .translationY(spring ? 0f : ty * 0.65f)
                    .scaleX(spring ? 0.38f : 0.85f)
                    .scaleY(spring ? 0.38f : 0.85f)
                    .setStartDelay(0L)
                    .setDuration(140L)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        if (!isOpen) v.setVisibility(View.GONE);
                    }).start();
        } else {
            v.setAlpha(0f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setVisibility(View.GONE);
        }
    }

    /** Shows or updates the quiet whisper nudge bubble directly above the Bento FAB. */
    public void showWhisper(String title, String subtitle, String ctaLabel,
                            Runnable onCta, Runnable onDismiss) {
        hideWhisper();
        whisperActive = true;

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(ContextCompat.getColor(ctx, R.color.cloy_surface_solid));
        bg.setStroke(dp(1), ContextCompat.getColor(ctx, R.color.cloy_border));
        card.setBackground(bg);
        card.setElevation(dp(10));
        card.setPadding(dp(12), dp(10), dp(10), dp(10));

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.TOP);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        texts.addView(tvTitle);

        TextView tvSub = new TextView(ctx);
        tvSub.setText(subtitle);
        tvSub.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_secondary));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        texts.addView(tvSub, slp);
        top.addView(texts);

        TextView btnClose = new TextView(ctx);
        btnClose.setText("×");
        btnClose.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text_tertiary));
        btnClose.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        btnClose.setTypeface(null, Typeface.BOLD);
        btnClose.setPadding(dp(8), 0, dp(2), dp(4));
        btnClose.setClickable(true);
        btnClose.setFocusable(true);
        btnClose.setOnClickListener(v -> {
            hideWhisper();
            if (onDismiss != null) onDismiss.run();
        });
        top.addView(btnClose);
        card.addView(top);

        if (ctaLabel != null && !ctaLabel.isEmpty()) {
            TextView cta = new TextView(ctx);
            cta.setText(ctaLabel);
            cta.setGravity(Gravity.CENTER);
            cta.setTextColor(Color.WHITE);
            cta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            cta.setTypeface(null, Typeface.BOLD);
            cta.setBackground(CloyTheme.makeAccentGradientButton(ctx, 11f));
            cta.setPadding(dp(10), dp(7), dp(10), dp(7));
            cta.setClickable(true);
            cta.setFocusable(true);
            cta.setOnClickListener(v -> {
                hideWhisper();
                if (onCta != null) onCta.run();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(8);
            card.addView(cta, clp);
        }

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(224), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.rightMargin = dp(FAB_END_DP);
        lp.bottomMargin = dp(FAB_BOTTOM_DP + FAB_SIZE_DP + 12);
        whisperCard = card;
        root.addView(whisperCard, lp);

        if (isOpen) {
            whisperCard.setVisibility(View.GONE);
        } else {
            whisperCard.setAlpha(0f);
            whisperCard.setTranslationY(dp(8));
            whisperCard.animate().alpha(1f).translationY(0f).setDuration(240L).start();
            setPulseVisible(true);
        }
    }

    public void hideWhisper() {
        whisperActive = false;
        setPulseVisible(false);
        if (whisperCard != null) {
            root.removeView(whisperCard);
            whisperCard = null;
        }
    }

    /** Softly tucks the FAB away while scrolling down so room pills stay 100% readable. */
    public void setScrollTucked(boolean tucked) {
        if (isOpen || whisperActive || scrollTucked == tucked) return;
        scrollTucked = tucked;
        fabBtn.animate().cancel();
        if (tucked) {
            fabBtn.setClickable(false);
            fabBtn.animate()
                    .translationY(dp(18))
                    .scaleX(0.72f)
                    .scaleY(0.72f)
                    .alpha(0f)
                    .setDuration(210L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            fabBtn.setClickable(true);
            fabBtn.animate()
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(230L)
                    .setInterpolator(new OvershootInterpolator(1.1f))
                    .start();
        }
    }

    public void cleanup() {
        if (isOpen) setOpen(false, false);
        scrollTucked = false;
        fabBtn.animate().cancel();
        fabBtn.setTranslationY(0f);
        fabBtn.setScaleX(1f);
        fabBtn.setScaleY(1f);
        fabBtn.setAlpha(1f);
        fabBtn.setClickable(true);
        setPulseVisible(false);
    }

    private void setPulseVisible(boolean show) {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
        if (show) {
            pulseView.setVisibility(View.VISIBLE);
            pulseView.setScaleX(1f);
            pulseView.setScaleY(1f);
            pulseView.setAlpha(0.55f);
            pulseAnim = ObjectAnimator.ofPropertyValuesHolder(
                    pulseView,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.42f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.42f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.52f, 0f)
            );
            pulseAnim.setDuration(2100L);
            pulseAnim.setRepeatCount(ObjectAnimator.INFINITE);
            pulseAnim.setInterpolator(new DecelerateInterpolator());
            pulseAnim.start();
        } else {
            pulseView.setScaleX(1f);
            pulseView.setScaleY(1f);
            pulseView.setAlpha(0f);
            pulseView.setVisibility(View.GONE);
        }
    }

    private int dp(int v) {
        return UiDialogs.dp(ctx, v);
    }

    private static final class ArcRingView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int radiusPx;

        ArcRingView(Context ctx, int radiusPx) {
            super(ctx);
            this.radiusPx = radiusPx;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(UiDialogs.dp(ctx, 2) * 0.75f);
            float dash = UiDialogs.dp(ctx, 6);
            paint.setPathEffect(new DashPathEffect(new float[]{dash, dash}, 0f));
        }

        void setRingColor(int color) {
            paint.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            canvas.drawCircle(cx, cy, Math.max(1f, radiusPx - paint.getStrokeWidth()), paint);
        }
    }
}
