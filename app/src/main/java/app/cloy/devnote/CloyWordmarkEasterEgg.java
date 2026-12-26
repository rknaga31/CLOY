package app.cloy.devnote;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.TouchDelegate;
import android.view.View;

import app.cloy.ui.CloyTheme;
import app.cloy.ui.CosmicBurstView;

/**
 * Attaches the hidden gesture to any cursive "Cloy" wordmark:
 *  - 1 tap: soft stars burst out from the wordmark across the screen.
 *  - 3 quick taps: smoothly opens the hidden QuietCornerActivity.
 * Includes a +16dp invisible TouchDelegate so mobile thumbs never miss.
 */
public final class CloyWordmarkEasterEgg {
    private static final long TAP_WINDOW_MS = 950L;

    private CloyWordmarkEasterEgg() {}

    public static void attach(Activity activity, View wordmark, CosmicBurstView overlay) {
        if (activity == null || wordmark == null) return;
        wordmark.setClickable(true);
        wordmark.setFocusable(true);
        expandTouchArea(wordmark, 16);

        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] count = new int[]{0};
        final Runnable reset = () -> count[0] = 0;

        wordmark.setOnClickListener(v -> {
            v.animate().cancel();
            v.setScaleX(0.9f);
            v.setScaleY(0.9f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(180L).start();

            if (overlay != null) {
                int[] ol = new int[2];
                int[] wl = new int[2];
                overlay.getLocationOnScreen(ol);
                v.getLocationOnScreen(wl);
                float cx = wl[0] - ol[0] + v.getWidth() * 0.5f;
                float cy = wl[1] - ol[1] + v.getHeight() * 0.5f;
                overlay.burstCosmic(cx, cy, CloyTheme.isSunset(activity));
            }

            handleTap(activity, handler, count, reset);
        });
    }

    /** Overload for screens without CosmicBurstView (uses StarSkyView burst if provided). */
    public static void attach(Activity activity, View wordmark, StarSkyView skyView) {
        if (activity == null || wordmark == null) return;
        wordmark.setClickable(true);
        wordmark.setFocusable(true);
        expandTouchArea(wordmark, 16);

        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] count = new int[]{0};
        final Runnable reset = () -> count[0] = 0;

        wordmark.setOnClickListener(v -> {
            v.animate().cancel();
            v.setScaleX(0.9f);
            v.setScaleY(0.9f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(180L).start();

            if (skyView != null) {
                int[] sl = new int[2];
                int[] wl = new int[2];
                skyView.getLocationOnScreen(sl);
                v.getLocationOnScreen(wl);
                skyView.burstAt(wl[0] - sl[0] + v.getWidth() * 0.5f,
                        wl[1] - sl[1] + v.getHeight() * 0.5f);
            }

            handleTap(activity, handler, count, reset);
        });
    }

    private static void handleTap(Activity activity, Handler handler, int[] count, Runnable reset) {
        count[0]++;
        handler.removeCallbacks(reset);
        if (count[0] >= 3) {
            count[0] = 0;
            handler.postDelayed(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Intent intent = new Intent(activity, QuietCornerActivity.class);
                    activity.startActivity(intent);
                    activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }
            }, 140L);
        } else {
            handler.postDelayed(reset, TAP_WINDOW_MS);
        }
    }

    private static void expandTouchArea(View target, int dpPad) {
        View parent = (target.getParent() instanceof View) ? (View) target.getParent() : null;
        if (parent == null) return;
        parent.post(() -> {
            Rect r = new Rect();
            target.getHitRect(r);
            int pad = Math.round(dpPad * target.getResources().getDisplayMetrics().density);
            r.left -= pad;
            r.top -= pad;
            r.right += pad;
            r.bottom += pad;
            parent.setTouchDelegate(new TouchDelegate(r, target));
        });
    }
}
