package app.cloy.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import app.cloy.R;
import app.cloy.data.Prefs;

/**
 * Pure UI atmosphere helper for A1 Aurora Calm (default) and A4 Sunset Coral.
 * Zero data / OCR / alarm logic.
 */
public final class CloyTheme {
    private CloyTheme() {}

    public static boolean isSunset(Context ctx) {
        return new Prefs(ctx).isSunset();
    }

    public static int accentColor(Context ctx) {
        return ContextCompat.getColor(ctx, isSunset(ctx) ? R.color.sunset_accent : R.color.cloy_accent);
    }

    public static int accentSoftColor(Context ctx) {
        return ContextCompat.getColor(ctx, isSunset(ctx) ? R.color.sunset_accent_soft : R.color.cloy_accent_soft);
    }

    public static int windowBgRes(Context ctx) {
        return isSunset(ctx) ? R.drawable.bg_sunset_window : R.drawable.bg_aurora_window;
    }

    public static int heroBgRes(Context ctx) {
        return isSunset(ctx) ? R.drawable.bg_sunset_hero : R.drawable.bg_aurora_hero;
    }

    public static void applyWindowBackground(Context ctx, View root) {
        if (root != null) root.setBackgroundResource(windowBgRes(ctx));
        if (ctx instanceof Activity) {
            boolean edgeToEdge = (ctx instanceof MainActivity) || (ctx instanceof SplashActivity);
            syncSystemBars((Activity) ctx, edgeToEdge);
        }
    }

    /** Keeps status & navigation bars in seamless harmony with Aurora Calm / Sunset Coral. */
    public static void syncSystemBars(Activity activity, boolean edgeToEdge) {
        if (activity == null) return;
        Window window = activity.getWindow();
        if (window == null) return;
        boolean isDark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean sunset = isSunset(activity);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }

        if (edgeToEdge) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        } else {
            int statusCol = ContextCompat.getColor(activity, sunset ? R.color.sunset_bg_start : R.color.cloy_bg);
            int navCol = ContextCompat.getColor(activity, sunset ? R.color.sunset_bg_end : R.color.cloy_bg_end);
            window.setStatusBarColor(statusCol);
            window.setNavigationBarColor(navCol);
        }

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!isDark);
            controller.setAppearanceLightNavigationBars(!isDark);
        }
    }

    public static GradientDrawable makeSoftPill(Context ctx, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(UiDialogs.dp(ctx, Math.round(radiusDp)));
        gd.setColor(accentSoftColor(ctx));
        return gd;
    }

    public static GradientDrawable makeAccentGradientButton(Context ctx, float radiusDp) {
        int[] colors = isSunset(ctx)
                ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                : new int[]{Color.parseColor("#4F46E5"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        gd.setCornerRadius(UiDialogs.dp(ctx, Math.round(radiusDp)));
        return gd;
    }

    /** Applies the Aurora or Sunset gradient shader directly to cursive Cloy TextViews. */
    public static void applyWordmarkGradient(Context ctx, TextView tv) {
        if (tv == null) return;
        tv.post(() -> {
            float w = Math.max(1f, tv.getWidth());
            boolean sunset = isSunset(ctx);
            int[] cols = sunset
                    ? new int[]{Color.parseColor("#EA580C"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                    : new int[]{Color.parseColor("#312E81"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};
            Shader s = new LinearGradient(0, 0, w, 0, cols, null, Shader.TileMode.CLAMP);
            tv.getPaint().setShader(s);
            tv.invalidate();
        });
    }

    /**
     * Live shining colorful Aurora/Sunset gradient sweep across cursive Cloy wordmarks.
     * Auto-cancels safely when detached from window (zero memory leaks, zero libraries).
     */
    public static void startWordmarkShine(Context ctx, TextView tv) {
        if (tv == null) return;
        tv.post(() -> {
            float w = Math.max(64f, tv.getWidth());
            boolean sunset = isSunset(ctx);
            int[] cols = sunset
                    ? new int[]{
                            Color.parseColor("#EA580C"),
                            Color.parseColor("#F97316"),
                            Color.parseColor("#DB2777"),
                            Color.parseColor("#F59E0B"),
                            Color.parseColor("#7C3AED"),
                            Color.parseColor("#DB2777"),
                            Color.parseColor("#EA580C")}
                    : new int[]{
                            Color.parseColor("#312E81"),
                            Color.parseColor("#4F46E5"),
                            Color.parseColor("#0284C7"),
                            Color.parseColor("#06B6D4"),
                            Color.parseColor("#0D9488"),
                            Color.parseColor("#4F46E5"),
                            Color.parseColor("#312E81")};
            float gradW = w * 2.4f;
            LinearGradient shader = new LinearGradient(
                    0f, 0f, gradW, 0f, cols,
                    new float[]{0f, 0.22f, 0.38f, 0.50f, 0.62f, 0.78f, 1f},
                    Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            tv.getPaint().setShader(shader);

            ValueAnimator anim = ValueAnimator.ofFloat(-gradW * 0.6f, 0f);
            anim.setDuration(2800L);
            anim.setRepeatMode(ValueAnimator.REVERSE);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(va -> {
                matrix.setTranslate((float) va.getAnimatedValue(), 0f);
                shader.setLocalMatrix(matrix);
                tv.invalidate();
            });
            anim.start();

            tv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {}
                @Override
                public void onViewDetachedFromWindow(View v) {
                    anim.cancel();
                    tv.removeOnAttachStateChangeListener(this);
                }
            });
        });
    }
}
