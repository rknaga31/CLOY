package app.cloy.ui;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.cloy.CloyApp;
import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.widget.CloyWidgetProvider;

public class SettingsFragment extends Fragment {
    private Prefs prefs;
    private TextView tvPrefName, tvPrefGreeting, tvPrefRole, tvRemindersSummary;
    private View pillAurora, pillSunset;
    private TextView tvPillAurora, tvPillSunset, pillLight, pillDark;
    private View f1OrbA, f1OrbB, f1OrbC, f1GlassCard;
    private TextView tvQuoteAuthor, tvBuilderPill;
    private final List<Animator> orbAnimators = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        prefs = new Prefs(requireContext());

        tvPrefName = v.findViewById(R.id.tvPrefName);
        tvPrefGreeting = v.findViewById(R.id.tvPrefGreeting);
        tvPrefRole = v.findViewById(R.id.tvPrefRole);
        tvRemindersSummary = v.findViewById(R.id.tvRemindersSummary);

        pillAurora = v.findViewById(R.id.pillAurora);
        pillSunset = v.findViewById(R.id.pillSunset);
        tvPillAurora = v.findViewById(R.id.tvPillAurora);
        tvPillSunset = v.findViewById(R.id.tvPillSunset);
        pillLight = v.findViewById(R.id.pillLight);
        pillDark = v.findViewById(R.id.pillDark);

        TextView tvFeedbackEmail = v.findViewById(R.id.tvFeedbackEmail);
        tvFeedbackEmail.setPaintFlags(tvFeedbackEmail.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);

        f1OrbA = v.findViewById(R.id.f1OrbA);
        f1OrbB = v.findViewById(R.id.f1OrbB);
        f1OrbC = v.findViewById(R.id.f1OrbC);
        f1GlassCard = v.findViewById(R.id.f1GlassCard);
        tvQuoteAuthor = v.findViewById(R.id.tvQuoteAuthor);
        tvBuilderPill = v.findViewById(R.id.tvBuilderPill);
        f1GlassCard.setOnClickListener(card -> {
            // Tactile bubble bounce + full E1 Cosmic Stars & Comets from random sides!
            card.animate().cancel();
            card.setScaleX(0.94f);
            card.setScaleY(0.94f);
            card.animate().scaleX(1f).scaleY(1f)
                    .setDuration(380)
                    .setInterpolator(new OvershootInterpolator(2.2f))
                    .start();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).burstCosmicFrom(card);
            }
        });
        startOrbDrift();

        pillAurora.setOnClickListener(x -> switchPalette("aurora"));
        pillSunset.setOnClickListener(x -> switchPalette("sunset"));
        pillLight.setOnClickListener(x -> switchMode("light"));
        pillDark.setOnClickListener(x -> switchMode("dark"));

        v.findViewById(R.id.rowRemindersFolder).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), RemindersActivity.class)));
        v.findViewById(R.id.rowFeatures).setOnClickListener(x -> UiDialogs.showQuickGuideSheet(requireContext()));
        v.findViewById(R.id.rowReupload).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.rowShareApp).setOnClickListener(x -> UiDialogs.shareApp(requireContext()));
        v.findViewById(R.id.rowFeedback).setOnClickListener(x -> UiDialogs.openFeedbackEmail(requireContext()));

        v.findViewById(R.id.rowName).setOnClickListener(x -> showNameDialog());
        v.findViewById(R.id.rowGreetingStyle).setOnClickListener(x -> showGreetingDialog());
        v.findViewById(R.id.rowRole).setOnClickListener(x -> showRoleDialog());

        v.findViewById(R.id.rowClearData).setOnClickListener(x ->
                new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                        .setTitle("Clear timetable?")
                        .setMessage("Removes all saved classes and cancels scheduled reminders.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Clear", (d, w) -> {
                            CloyDbHelper.get(requireContext()).clearAllClasses();
                            AlarmScheduler.cancelAll(requireContext());
                            CloyWidgetProvider.updateAll(requireContext());
                            Toast.makeText(requireContext(), "Timetable cleared", Toast.LENGTH_SHORT).show();
                        })
                        .show());

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void switchPalette(String palette) {
        if (palette.equals(prefs.getPalette())) return;
        prefs.setPalette(palette);
        CloyWidgetProvider.updateAll(requireContext());
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).applyAtmosphere();
        }
        refresh();
    }

    private void switchMode(String mode) {
        if (mode.equals(prefs.getThemeMode())) return;
        prefs.setThemeMode(mode);
        CloyApp.applyTheme(mode);
        CloyWidgetProvider.updateAll(requireContext());
        refresh();
    }

    private void refresh() {
        if (!isAdded()) return;
        String name = prefs.getUserName();
        tvPrefName.setText(name.isEmpty() ? "Not set (uses time greeting)" : name);

        String style = prefs.getGreetingStyle();
        String styleLabel = "Time-based (auto)";
        if ("hey".equals(style)) styleLabel = "Hey + Name";
        else if ("hi".equals(style)) styleLabel = "Hi + Name";
        else if ("plain".equals(style)) styleLabel = "Name only";
        tvPrefGreeting.setText(styleLabel + " · \"" + GreetingUtil.formatGreeting(name, style) + "\"");

        tvPrefRole.setText(prefs.isFaculty() ? "Faculty (single sheet)" : "Student (2–3 sheets)");

        if (prefs.isRemindersEnabled()) {
            tvRemindersSummary.setText("On · " + prefs.getReminderMinutes() + " min before");
        } else {
            tvRemindersSummary.setText("Off · Tap to manage");
        }

        // Theme pills
        boolean isSunset = prefs.isSunset();
        styleActivePill(pillAurora, tvPillAurora, !isSunset);
        styleActivePill(pillSunset, tvPillSunset, isSunset);

        // Mode pills
        boolean isDark = "dark".equals(prefs.getThemeMode());
        styleActivePill(pillLight, pillLight, !isDark);
        styleActivePill(pillDark, pillDark, isDark);

        // Live F1 Floating Glass + Orbs palette sync
        applyF1Palette(isSunset);
    }

    private void applyF1Palette(boolean isSunset) {
        if (f1OrbA == null) return;
        int cA = isSunset ? Color.parseColor("#80F97316") : Color.parseColor("#806366F1");
        int cB = isSunset ? Color.parseColor("#78EC4899") : Color.parseColor("#780EA5E9");
        int cC = isSunset ? Color.parseColor("#708B5CF6") : Color.parseColor("#7014B8A6");
        f1OrbA.setBackground(makeRadialOrb(cA, UiDialogs.dp(requireContext(), 66)));
        f1OrbB.setBackground(makeRadialOrb(cB, UiDialogs.dp(requireContext(), 63)));
        f1OrbC.setBackground(makeRadialOrb(cC, UiDialogs.dp(requireContext(), 48)));
        tvQuoteAuthor.setTextColor(CloyTheme.accentColor(requireContext()));
        GradientDrawable pillBg = CloyTheme.makeSoftPill(requireContext(), 999);
        pillBg.setStroke(UiDialogs.dp(requireContext(), 1),
                ContextCompat.getColor(requireContext(), R.color.cloy_glass_stroke));
        tvBuilderPill.setBackground(pillBg);
    }

    private GradientDrawable makeRadialOrb(int centerColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gd.setGradientRadius(radiusPx);
        gd.setColors(new int[]{centerColor, Color.TRANSPARENT});
        return gd;
    }

    private void startOrbDrift() {
        stopOrbDrift();
        float d1 = UiDialogs.dp(requireContext(), 28);
        float d2 = UiDialogs.dp(requireContext(), 20);
        orbAnimators.add(makeDrift(f1OrbA, "translationX", 0f, d1, 6800));
        orbAnimators.add(makeDrift(f1OrbA, "translationY", 0f, d2, 7600));
        orbAnimators.add(makeDrift(f1OrbB, "translationX", 0f, -d1, 8200));
        orbAnimators.add(makeDrift(f1OrbB, "translationY", 0f, -d2, 7200));
        orbAnimators.add(makeDrift(f1OrbC, "translationX", -d2 * 0.7f, d2 * 0.9f, 6000));
        orbAnimators.add(makeDrift(f1OrbC, "translationY", d2 * 0.35f, -d2 * 0.65f, 6600));
        for (Animator a : orbAnimators) a.start();
    }

    private Animator makeDrift(View target, String prop, float from, float to, long duration) {
        ObjectAnimator oa = ObjectAnimator.ofFloat(target, prop, from, to);
        oa.setDuration(duration);
        oa.setRepeatMode(ValueAnimator.REVERSE);
        oa.setRepeatCount(ValueAnimator.INFINITE);
        oa.setInterpolator(new AccelerateDecelerateInterpolator());
        return oa;
    }

    private void stopOrbDrift() {
        for (Animator a : orbAnimators) a.cancel();
        orbAnimators.clear();
    }

    @Override
    public void onDestroyView() {
        stopOrbDrift();
        super.onDestroyView();
    }

    private void styleActivePill(View container, TextView label, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(UiDialogs.dp(requireContext(), 999));
            gd.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_surface_solid));
            container.setBackground(gd);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        } else {
            container.setBackground(null);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
        }
    }

    private void showNameDialog() {
        EditText input = new EditText(requireContext());
        input.setHint("Leave blank to skip");
        input.setText(prefs.getUserName());
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        int p = UiDialogs.dp(requireContext(), 12);
        input.setPadding(p, p, p, p);
        FrameLayout box = new FrameLayout(requireContext());
        box.setPadding(UiDialogs.dp(requireContext(), 20), UiDialogs.dp(requireContext(), 10), UiDialogs.dp(requireContext(), 20), UiDialogs.dp(requireContext(), 4));
        box.addView(input);

        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Your name")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.setUserName(input.getText().toString().trim());
                    refresh();
                })
                .show();
    }

    private void showGreetingDialog() {
        String[] labels = {"Time-based (Good morning / afternoon)", "Hey + Name", "Hi + Name", "Plain (Name or CLOY)"};
        String[] keys = {"time", "hey", "hi", "plain"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Greeting style")
                .setItems(labels, (d, which) -> {
                    prefs.setGreetingStyle(keys[which]);
                    refresh();
                })
                .show();
    }

    private void showRoleDialog() {
        String[] labels = {"Student (2–3 sheets merged)", "Faculty (single timetable)"};
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Profile")
                .setItems(labels, (d, which) -> {
                    prefs.setRole(which == 1 ? "faculty" : "student");
                    CloyWidgetProvider.updateAll(requireContext());
                    refresh();
                })
                .show();
    }
}
