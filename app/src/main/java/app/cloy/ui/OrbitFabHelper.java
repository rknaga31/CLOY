package app.cloy.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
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
    private static final long HOLD_DELAY_MS = 150L;
    private static final int SNAP_RADIUS_DP = 42;

    private final Context ctx;
    private final FrameLayout root;
    private final View scrim;
    private final ArcRingView ringView;
    private final LiquidTetherView tetherView;
    private final TextView dragHintPill;
    private final View pulseView;
    private final FrameLayout fabBtn;
    private final ImageView fabIcon;
    private final List<FrameLayout> nodeContainers = new ArrayList<>();
    private final List<TextView> nodeLabels = new ArrayList<>();
    private final List<Action> currentActions = new ArrayList<>();
    private final List<Float> targetTx = new ArrayList<>();
    private final List<Float> targetTy = new ArrayList<>();

    private final Handler holdHandler = new Handler(Looper.getMainLooper());
    private Runnable holdRunnable;
    private boolean isDragging = false;
    private int snappedIdx = -1;
    private float downRawX = 0f;
    private float downRawY = 0f;
    private final int[] rootLoc = new int[2];

    private LinearLayout whisperCard;
    private ObjectAnimator pulseAnim;
    private Runnable onFirstOpenListener;
    private boolean isOpen = false;
    private boolean whisperActive = false;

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

        // 02 · Gooey Liquid Tether overlay (waist-pinched metaball droplet bridge on hold-drag)
        tetherView = new LiquidTetherView(ctx);
        tetherView.setVisibility(View.GONE);
        root.addView(tetherView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating drag preview pill above arc ("Slide onto an icon" / "Release to open ...")
        dragHintPill = new TextView(ctx);
        dragHintPill.setVisibility(View.GONE);
        dragHintPill.setAlpha(0f);
        dragHintPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        dragHintPill.setTypeface(null, Typeface.BOLD);
        dragHintPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        dragHintPill.setElevation(dp(12));
        dragHintPill.setSingleLine(true);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM | Gravity.END;
        hlp.rightMargin = fabEnd;
        hlp.bottomMargin = fabBottom + fabSize + radiusPx + dp(20);
        root.addView(dragHintPill, hlp);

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
        fabBtn.setContentDescription("Quick actions — tap or hold and slide");
        fabIcon = new ImageView(ctx);
        fabIcon.setImageResource(R.drawable.ic_quick_bento);
        fabBtn.addView(fabIcon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(fabSize, fabSize);
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.rightMargin = fabEnd;
        flp.bottomMargin = fabBottom;
        fabBtn.setOnTouchListener(this::handleFabTouch);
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
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setSingleLine(true);
            pill.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
            pill.setBackgroundResource(R.drawable.bg_card);
            pill.setElevation(dp(6));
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
            if (i == 0) {
                // Top (90°): right-aligned directly ABOVE the circle
                llp.rightMargin = fabCenterEnd - nodeSize / 2;
                llp.bottomMargin = fabCenterBottom + nodeSize / 2 + dp(6);
            } else {
                // Diagonal & leftmost (0°) nodes: cleanly to the LEFT of the circle
                // (never drops below into the floating bottom dock!)
                llp.rightMargin = fabCenterEnd + nodeSize / 2 + dp(8);
                llp.bottomMargin = fabCenterBottom - dp(10);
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
        tetherView.setSunset(CloyTheme.isSunset(ctx));
        dragHintPill.setTextColor(ContextCompat.getColor(ctx, R.color.cloy_text));
        dragHintPill.setBackgroundResource(R.drawable.bg_card);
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
            animateNodeView(node, open, animate, tx, ty, i * 32L, true);
            if (pill != null) {
                animateNodeView(pill, open, animate, tx, ty, i * 32L + 25L, false);
            }
        }
    }

    private void animateNodeView(View v, boolean open, boolean animate, float tx, float ty, long delay, boolean spring) {
        v.animate().cancel();
        if (open) {
            v.setVisibility(View.VISIBLE);
            if (animate) {
                v.setAlpha(0f);
                v.setTranslationX(spring ? 0f : tx * 0.65f);
                v.setTranslationY(spring ? 0f : ty * 0.65f);
                v.setScaleX(spring ? 0.38f : 0.85f);
                v.setScaleY(spring ? 0.38f : 0.85f);
                v.animate()
                        .alpha(1f)
                        .translationX(tx)
                        .translationY(ty)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(delay)
                        .setDuration(spring ? 290L : 220L)
                        .setInterpolator(spring ? new OvershootInterpolator(1.15f) : new DecelerateInterpolator())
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

    public void cleanup() {
        cancelHoldTimer();
        endTetherVisuals();
        if (isOpen) setOpen(false, false);
        setPulseVisible(false);
    }

    // ---- 02 · Gooey Liquid Tether Hold-Drag-Release Gesture ----

    private boolean handleFabTouch(View v, MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = ev.getRawX();
                downRawY = ev.getRawY();
                isDragging = false;
                snappedIdx = -1;
                fabBtn.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start();
                cancelHoldTimer();
                holdRunnable = () -> {
                    isDragging = true;
                    root.getLocationOnScreen(rootLoc);
                    fabBtn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (!isOpen) setOpen(true, true);
                    showDragHint("Slide onto an icon");
                    tetherView.setVisibility(View.VISIBLE);
                    tetherView.setActive(false, 0f, 0f, 0f, 0f, false);
                    fabBtn.getParent().requestDisallowInterceptTouchEvent(true);
                };
                holdHandler.postDelayed(holdRunnable, HOLD_DELAY_MS);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!isDragging) return true;
                updateDragPosition(ev.getRawX(), ev.getRawY());
                return true;

            case MotionEvent.ACTION_UP:
                cancelHoldTimer();
                fabBtn.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                if (isDragging) {
                    int chosen = snappedIdx;
                    isDragging = false;
                    snappedIdx = -1;
                    endTetherVisuals();
                    if (chosen >= 0 && chosen < currentActions.size()) {
                        fireConfirmHaptic();
                        Action act = currentActions.get(chosen);
                        setOpen(false, true);
                        if (act.onClick != null) act.onClick.run();
                    } else {
                        setOpen(false, true);
                    }
                } else {
                    // Quick tap toggles Orbit normally
                    float dx = Math.abs(ev.getRawX() - downRawX);
                    float dy = Math.abs(ev.getRawY() - downRawY);
                    if (dx < dp(24) && dy < dp(24)) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        setOpen(!isOpen, true);
                    }
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                cancelHoldTimer();
                fabBtn.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                if (isDragging) {
                    isDragging = false;
                    snappedIdx = -1;
                    endTetherVisuals();
                    setOpen(false, true);
                }
                return true;
        }
        return false;
    }

    private void updateDragPosition(float rawX, float rawY) {
        root.getLocationOnScreen(rootLoc);
        float px = rawX - rootLoc[0];
        float py = rawY - rootLoc[1];
        float fx = fabBtn.getX() + fabBtn.getWidth() / 2f;
        float fy = fabBtn.getY() + fabBtn.getHeight() / 2f;

        int bestIdx = -1;
        float bestDist = dp(SNAP_RADIUS_DP);
        for (int i = 0; i < currentActions.size(); i++) {
            float nx = fx + targetTx.get(i);
            float ny = fy + targetTy.get(i);
            float d = (float) Math.hypot(px - nx, py - ny);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }

        if (bestIdx != snappedIdx) {
            snappedIdx = bestIdx;
            applySnappedNodeStyles(snappedIdx);
            if (snappedIdx >= 0) {
                fabBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showDragHint("Release to open " + currentActions.get(snappedIdx).label);
            } else {
                showDragHint("Slide onto an icon");
            }
        }

        if (snappedIdx >= 0) {
            float nx = fx + targetTx.get(snappedIdx);
            float ny = fy + targetTy.get(snappedIdx);
            tetherView.setActive(true, fx, fy, nx, ny, true);
        } else {
            float dragDist = (float) Math.hypot(px - fx, py - fy);
            if (dragDist > dp(16)) {
                tetherView.setActive(true, fx, fy, px, py, false);
            } else {
                tetherView.setActive(false, fx, fy, px, py, false);
            }
        }
    }

    private void applySnappedNodeStyles(int activeIdx) {
        int textCol = ContextCompat.getColor(ctx, R.color.cloy_text);
        int solidCol = ContextCompat.getColor(ctx, R.color.cloy_surface_solid);
        int borderCol = ContextCompat.getColor(ctx, R.color.cloy_border);
        int accentCol = CloyTheme.accentColor(ctx);

        for (int i = 0; i < nodeContainers.size(); i++) {
            FrameLayout circle = nodeContainers.get(i);
            ImageView iv = (ImageView) circle.getChildAt(0);
            TextView pill = i < nodeLabels.size() ? nodeLabels.get(i) : null;
            boolean active = (i == activeIdx);
            boolean primary = "primary".equals(circle.getTag());

            circle.animate().cancel();
            if (active) {
                circle.setBackground(CloyTheme.makeAccentGradientButton(ctx, 21f));
                iv.setImageTintList(ColorStateList.valueOf(Color.WHITE));
                circle.animate().scaleX(1.28f).scaleY(1.28f).setDuration(130L)
                        .setInterpolator(new OvershootInterpolator(1.5f)).start();
                if (pill != null) pill.setTextColor(accentCol);
            } else {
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
                circle.animate().scaleX(1f).scaleY(1f).setDuration(130L).start();
                if (pill != null) pill.setTextColor(textCol);
            }
        }
    }

    private void showDragHint(String text) {
        dragHintPill.setText(text);
        if (dragHintPill.getVisibility() != View.VISIBLE) {
            dragHintPill.setVisibility(View.VISIBLE);
            dragHintPill.animate().alpha(1f).setDuration(140L).start();
        }
    }

    private void endTetherVisuals() {
        tetherView.setActive(false, 0f, 0f, 0f, 0f, false);
        tetherView.setVisibility(View.GONE);
        dragHintPill.animate().cancel();
        dragHintPill.setAlpha(0f);
        dragHintPill.setVisibility(View.GONE);
    }

    private void cancelHoldTimer() {
        if (holdRunnable != null) {
            holdHandler.removeCallbacks(holdRunnable);
            holdRunnable = null;
        }
    }

    private void fireConfirmHaptic() {
        int code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY;
        fabBtn.performHapticFeedback(code);
    }

    /** 02 · Gooey Liquid Tether Canvas View — waist-pinched Aurora/Sunset metaball droplet bridge. */
    private static final class LiquidTetherView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean active = false;
        private boolean snapped = false;
        private boolean sunset = false;
        private float fx, fy, tx, ty;
        private final float density;

        LiquidTetherView(Context ctx) {
            super(ctx);
            this.density = ctx.getResources().getDisplayMetrics().density;
            fillPaint.setStyle(Paint.Style.FILL);
            glowPaint.setStyle(Paint.Style.FILL);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(2.2f * density);
        }

        void setSunset(boolean sunset) {
            this.sunset = sunset;
            invalidate();
        }

        void setActive(boolean active, float fx, float fy, float tx, float ty, boolean snapped) {
            this.active = active;
            this.fx = fx;
            this.fy = fy;
            this.tx = tx;
            this.ty = ty;
            this.snapped = snapped;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!active) return;

            float dx = tx - fx;
            float dy = ty - fy;
            float dist = (float) Math.hypot(dx, dy);
            if (dist < 16f * density) return;

            float ux = dx / dist;
            float uy = dy / dist;
            float nx = -uy;
            float ny = ux;

            float r1 = 22f * density;
            float r2 = (snapped ? 19f : 11f) * density;
            float waist = Math.max(3.5f * density, 12f * density - dist * 0.055f);
            float mx = (fx + tx) * 0.5f;
            float my = (fy + ty) * 0.5f;

            path.reset();
            path.moveTo(fx + nx * r1, fy + ny * r1);
            path.quadTo(mx + nx * waist, my + ny * waist, tx + nx * r2, ty + ny * r2);
            path.lineTo(tx - nx * r2, ty - ny * r2);
            path.quadTo(mx - nx * waist, my - ny * waist, fx - nx * r1, fy - ny * r1);
            path.close();

            int cStart = sunset ? 0xDDF97316 : 0xDD4F46E5;
            int cMid = sunset ? 0xCCDB2777 : 0xCC0EA5E9;
            int cEnd = sunset ? 0xDD7C3AED : 0xDD0D9488;
            LinearGradient grad = new LinearGradient(fx, fy, tx, ty,
                    new int[]{cStart, cMid, cEnd}, null, Shader.TileMode.CLAMP);

            // Soft outer halo behind the liquid tether
            glowPaint.setShader(grad);
            glowPaint.setAlpha(72);
            canvas.save();
            canvas.drawPath(path, glowPaint);
            canvas.restore();

            // Crisp liquid droplet bridge
            fillPaint.setShader(grad);
            fillPaint.setAlpha(185);
            canvas.drawPath(path, fillPaint);

            // Subtle glowing bead at the tip / halo ring when snapped
            ringPaint.setColor(sunset ? 0xFFDB2777 : 0xFF0EA5E9);
            ringPaint.setAlpha(snapped ? 210 : 140);
            canvas.drawCircle(tx, ty, (snapped ? 27f : 10f) * density, ringPaint);
        }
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
