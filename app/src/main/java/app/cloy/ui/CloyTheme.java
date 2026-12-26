package app.cloy.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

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
}
