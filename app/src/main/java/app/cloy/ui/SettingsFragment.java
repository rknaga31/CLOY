package app.cloy.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;
import java.util.List;

import app.cloy.CloyApp;
import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.devnote.SettingsGravityOverlay;
import app.cloy.util.GreetingUtil;
import app.cloy.widget.CloyWidgetProvider;

public class SettingsFragment extends Fragment {
    private Prefs prefs;
    private TextView tvAccountSummary, tvRemindersSummary, tvFaqSummary, tvSigName, tvAppearanceSummary;
    private View pillThemeDots, dotAuroraWrap, dotSunsetWrap, dotAurora, dotSunset, btnModeToggle;
    private ImageView ivModeIcon;
    private View cardAppearance, rowRemindersTop, cardFolders, rowFaq, rowDeveloperNote;
    private View sigEyebrowRow, sigHairLeft, sigHairRight, sigFooterWrap;
    private SettingsGravityOverlay gravityOverlay;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        prefs = new Prefs(requireContext());

        tvAccountSummary = v.findViewById(R.id.tvAccountSummary);
        tvRemindersSummary = v.findViewById(R.id.tvRemindersSummary);
        tvFaqSummary = v.findViewById(R.id.tvFaqSummary);

        tvAppearanceSummary = v.findViewById(R.id.tvAppearanceSummary);
        pillThemeDots = v.findViewById(R.id.pillThemeDots);
        dotAuroraWrap = v.findViewById(R.id.dotAuroraWrap);
        dotSunsetWrap = v.findViewById(R.id.dotSunsetWrap);
        dotAurora = v.findViewById(R.id.dotAurora);
        dotSunset = v.findViewById(R.id.dotSunset);
        btnModeToggle = v.findViewById(R.id.btnModeToggle);
        ivModeIcon = v.findViewById(R.id.ivModeIcon);

        cardAppearance = v.findViewById(R.id.cardAppearance);
        rowRemindersTop = v.findViewById(R.id.rowRemindersTop);
        cardFolders = v.findViewById(R.id.cardFolders);
        rowDeveloperNote = v.findViewById(R.id.rowDeveloperNote);
        sigFooterWrap = v.findViewById(R.id.sigFooterWrap);
        sigEyebrowRow = v.findViewById(R.id.sigEyebrowRow);
        sigHairLeft = v.findViewById(R.id.sigHairLeft);
        sigHairRight = v.findViewById(R.id.sigHairRight);
        TextView tvSigEyebrow = v.findViewById(R.id.tvSigEyebrow);
        tvSigName = v.findViewById(R.id.tvSigName);
        if (tvSigEyebrow != null) tvSigEyebrow.setText(app.cloy.devnote.CreditGuard.eyebrow());
        if (tvSigName != null) tvSigName.setText(app.cloy.devnote.CreditGuard.name());

        rowRemindersTop.setOnClickListener(x ->
                startActivity(new Intent(requireContext(), RemindersActivity.class)));
        v.findViewById(R.id.rowAccountFolder).setOnClickListener(x -> showAccountSheet());
        v.findViewById(R.id.rowTimetableFolder).setOnClickListener(x -> showTimetableSheet());
        v.findViewById(R.id.rowCloyFolder).setOnClickListener(x -> showCloySheet());
        rowFaq = v.findViewById(R.id.rowFaq);
        rowFaq.setOnClickListener(x ->
                startActivity(new Intent(requireContext(), FaqActivity.class)));
        rowDeveloperNote.setOnClickListener(x ->
                startActivity(new Intent(requireContext(), app.cloy.devnote.DeveloperNoteActivity.class)));

        View.OnClickListener dropClick = x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            if (tvSigName != null) {
                tvSigName.animate().cancel();
                tvSigName.setScaleX(0.92f);
                tvSigName.setScaleY(0.92f);
                tvSigName.animate().scaleX(1f).scaleY(1f).setDuration(220L).start();
            }
            triggerSettingsGravityDrop();
        };
        sigFooterWrap.setOnClickListener(dropClick);
        sigEyebrowRow.setOnClickListener(dropClick);
        tvSigName.setOnClickListener(dropClick);

        dotAuroraWrap.setOnClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            switchPalette("aurora");
        });
        dotSunsetWrap.setOnClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            switchPalette("sunset");
        });
        btnModeToggle.setOnClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            switchMode("dark".equals(prefs.getThemeMode()) ? "light" : "dark");
        });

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
        String role = prefs.isFaculty() ? "Faculty" : "Student";
        tvAccountSummary.setText(name.isEmpty() ? role + " · Name & greeting" : name + " · " + role);
        String remText = prefs.isRemindersEnabled()
                ? "On · " + Prefs.formatLeadTime(prefs.getReminderMinutes()) + " before class"
                : "Off · Tap to manage";
        if (tvRemindersSummary != null) tvRemindersSummary.setText(remText);
        if (tvFaqSummary != null) {
            tvFaqSummary.setText(prefs.isFaculty()
                    ? "Faculty guide · Alerts & attendance"
                    : "Student guide · SIS, QR & tips");
        }

        // Compact native Appearance row
        boolean isSunset = prefs.isSunset();
        boolean isDark = "dark".equals(prefs.getThemeMode());
        if (tvAppearanceSummary != null) {
            tvAppearanceSummary.setText((isSunset ? "Sunset" : "Aurora") + " · " + (isDark ? "Dark" : "Light"));
        }
        styleAppearanceRow(isSunset, isDark);

        // Live hairline + cursive signature palette sync
        applySignaturePalette(isSunset, isDark);
    }

    private LinearLayout createFolderSheet(BottomSheetDialog dialog, String title) {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_quick_guide_sheet);
        root.setPadding(dp(18), dp(10), dp(18), dp(24));

        View handle = new View(requireContext());
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(14);
        handle.setLayoutParams(hlp);
        handle.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.cloy_border_strong));
        root.addView(handle);

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText(title);
        tvTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(12);
        tlp.leftMargin = dp(4);
        tvTitle.setLayoutParams(tlp);
        root.addView(tvTitle);

        dialog.setContentView(root);
        return root;
    }

    private LinearLayout createCardGroup() {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        return card;
    }

    private void addSectionLabel(LinearLayout parent, String text, int topMarginDp) {
        TextView lbl = new TextView(requireContext());
        lbl.setText(text);
        lbl.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setLetterSpacing(0.10f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(4);
        lp.topMargin = dp(topMarginDp);
        lp.bottomMargin = dp(6);
        lbl.setLayoutParams(lp);
        parent.addView(lbl);
    }

    private void addDivider(LinearLayout card) {
        View div = new View(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(60);
        lp.rightMargin = dp(14);
        div.setLayoutParams(lp);
        div.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.cloy_border));
        card.addView(div);
    }

    private void addSheetRow(LinearLayout card, int iconRes, boolean tintAccent,
                             String title, String subtitle, boolean destructive,
                             boolean underlineSub, Runnable onClick) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_row_ripple);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        FrameLayout iconBox = new FrameLayout(requireContext());
        iconBox.setBackgroundResource(R.drawable.bg_settings_icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ilp.rightMargin = dp(12);
        iconBox.setLayoutParams(ilp);

        ImageView iv = new ImageView(requireContext());
        iv.setImageResource(iconRes);
        if (tintAccent) iv.setColorFilter(CloyTheme.accentColor(requireContext()));
        FrameLayout.LayoutParams ivlp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER);
        iconBox.addView(iv, ivlp);
        row.addView(iconBox);

        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText(title);
        tvTitle.setTextColor(ContextCompat.getColor(requireContext(),
                destructive ? R.color.cloy_err_text : R.color.cloy_text));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        texts.addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(requireContext());
            tvSub.setText(subtitle);
            tvSub.setTextColor(underlineSub
                    ? CloyTheme.accentColor(requireContext())
                    : ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            if (underlineSub) {
                tvSub.setTypeface(null, Typeface.BOLD);
                tvSub.setPaintFlags(tvSub.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            }
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(1);
            tvSub.setLayoutParams(slp);
            texts.addView(tvSub);
        }
        row.addView(texts);

        ImageView chev = new ImageView(requireContext());
        chev.setImageResource(R.drawable.ic_chevron_right);
        row.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));

        card.addView(row);
    }

    private void showAccountSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        LinearLayout content = createFolderSheet(dialog, "Account");

        String name = prefs.getUserName();
        String style = prefs.getGreetingStyle();
        String styleLabel = "Time-based (auto)";
        if ("hey".equals(style)) styleLabel = "Hey + Name";
        else if ("hi".equals(style)) styleLabel = "Hi + Name";
        else if ("plain".equals(style)) styleLabel = "Name only";

        addSectionLabel(content, "ACCOUNT", 0);
        LinearLayout accountCard = createCardGroup();
        addSheetRow(accountCard, R.drawable.ic_person, false,
                "Your name",
                name.isEmpty() ? "Not set (uses time greeting)" : name,
                false, false, () -> {
                    dialog.dismiss();
                    showNameDialog();
                });
        addDivider(accountCard);
        addSheetRow(accountCard, R.drawable.ic_info_circle, true,
                "Greeting style",
                styleLabel + " · \"" + GreetingUtil.formatGreeting(name, style) + "\"",
                false, false, () -> {
                    dialog.dismiss();
                    showGreetingDialog();
                });
        addDivider(accountCard);
        addSheetRow(accountCard, R.drawable.ic_nav_calendar, true,
                "Profile",
                prefs.isFaculty() ? "Faculty (single sheet)" : "Student (2–3 sheets)",
                false, false, () -> {
                    dialog.dismiss();
                    showRoleDialog();
                });
        content.addView(accountCard);

        addSectionLabel(content, "RESET", 14);
        LinearLayout logoutCard = createCardGroup();
        addSheetRow(logoutCard, R.drawable.ic_trash, false,
                "Log out",
                "Clear all data and start fresh",
                true, false, () -> {
                    dialog.dismiss();
                    confirmLogout();
                });
        content.addView(logoutCard);

        dialog.show();
    }

    private void showTimetableSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        LinearLayout content = createFolderSheet(dialog, "Timetable");

        LinearLayout card = createCardGroup();
        addSheetRow(card, R.drawable.ic_info_circle, true,
                "Short subject names",
                "Optional names like DBMS, DSA, PQT (max 25 chars)",
                false, false, () -> {
                    dialog.dismiss();
                    SubjectNamesSheet.show(requireContext(),
                            CloyDbHelper.get(requireContext()).getAllClasses(),
                            false, null);
                });
        addDivider(card);
        addSheetRow(card, R.drawable.ic_upload, true,
                "Re-upload timetable",
                "Import updated screenshots",
                false, false, () -> {
                    dialog.dismiss();
                    startActivity(new Intent(requireContext(), ImportActivity.class));
                });
        addDivider(card);
        addSheetRow(card, R.drawable.ic_trash, false,
                "Clear timetable",
                "Remove all saved classes & alerts",
                true, false, () -> {
                    dialog.dismiss();
                    confirmClearTimetable();
                });
        content.addView(card);
        dialog.show();
    }

    private void showCloySheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        LinearLayout content = createFolderSheet(dialog, "CLOY");

        LinearLayout card = createCardGroup();
        addSheetRow(card, R.drawable.ic_info_circle, true,
                "Features",
                "Quick guide",
                false, false, () -> {
                    dialog.dismiss();
                    UiDialogs.showQuickGuideSheet(requireContext());
                });
        addDivider(card);
        addSheetRow(card, R.drawable.ic_share_nodes, true,
                "Share CLOY",
                "Send link to friends",
                false, false, () -> {
                    dialog.dismiss();
                    UiDialogs.shareApp(requireContext());
                });
        addDivider(card);
        addSheetRow(card, R.drawable.ic_mail, false,
                "Feedback",
                "nagaabisheik.r@gmail.com",
                false, true, () -> {
                    dialog.dismiss();
                    UiDialogs.openFeedbackEmail(requireContext());
                });
        content.addView(card);
        dialog.show();
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                .setTitle("Log out & start fresh?")
                .setMessage("Clears your name, profile, timetable, reminders, and settings. CLOY will restart like a new app.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log out", (d, w) -> {
                    android.content.Context ctx = requireContext().getApplicationContext();
                    AlarmScheduler.cancelAll(ctx);
                    CloyDbHelper.get(ctx).resetAllData();
                    app.cloy.data.SubjectNamesPrefs.clearAll(ctx);
                    app.cloy.attendance.data.AttendanceDbHelper.get(ctx).resetAll();
                    new app.cloy.attendance.data.AttendancePrefs(ctx).clearAll();
                    prefs.clearAll();
                    ctx.getSharedPreferences("cloy_devnote_prefs", android.content.Context.MODE_PRIVATE)
                            .edit().clear().commit();
                    CloyApp.applyTheme("light");
                    CloyWidgetProvider.updateAll(ctx);

                    Intent restart = new Intent(ctx, SplashActivity.class);
                    restart.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(restart);
                    if (getActivity() != null) getActivity().finish();
                })
                .show();
    }

    private void confirmClearTimetable() {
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
                .show();
    }

    private void applySignaturePalette(boolean isSunset, boolean isDark) {
        if (tvSigName == null || sigHairLeft == null || sigHairRight == null) return;
        int lineColor = ContextCompat.getColor(requireContext(), R.color.cloy_border_strong);
        GradientDrawable leftGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Color.TRANSPARENT, lineColor});
        GradientDrawable rightGrad = new GradientDrawable(
                GradientDrawable.Orientation.RIGHT_LEFT, new int[]{Color.TRANSPARENT, lineColor});
        sigHairLeft.setBackground(leftGrad);
        sigHairRight.setBackground(rightGrad);

        int[] cols;
        if (isDark) {
            cols = isSunset
                    ? new int[]{Color.parseColor("#FB923C"), Color.parseColor("#F472B6"), Color.parseColor("#A78BFA")}
                    : new int[]{Color.parseColor("#818CF8"), Color.parseColor("#38BDF8"), Color.parseColor("#2DD4BF")};
        } else {
            cols = isSunset
                    ? new int[]{Color.parseColor("#EA580C"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                    : new int[]{Color.parseColor("#312E81"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")};
        }
        tvSigName.post(() -> {
            if (!isAdded() || tvSigName == null) return;
            float w = Math.max(80f, tvSigName.getWidth());
            tvSigName.getPaint().setShader(
                    new LinearGradient(0f, 0f, w, 0f, cols, null, Shader.TileMode.CLAMP));
            tvSigName.invalidate();
        });
    }

    private void triggerSettingsGravityDrop() {
        if (!isAdded() || getActivity() == null) return;
        FrameLayout contentRoot = getActivity().findViewById(android.R.id.content);
        if (contentRoot == null) return;
        if (gravityOverlay == null) {
            gravityOverlay = new SettingsGravityOverlay(requireContext());
            gravityOverlay.setElevation(dp(8));
            contentRoot.addView(gravityOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        // Make INVISIBLE (not GONE) so Android measures its full width & height before triggering!
        if (!gravityOverlay.isActive()) {
            gravityOverlay.setVisibility(View.INVISIBLE);
        }
        gravityOverlay.bringToFront();
        gravityOverlay.post(() -> {
            if (!isAdded() || gravityOverlay == null) return;
            List<View> targets = Arrays.asList(
                    cardAppearance, rowRemindersTop, cardFolders,
                    rowFaq, rowDeveloperNote, sigFooterWrap);
            gravityOverlay.triggerDrop(targets, dp(90));
        });
    }

    @Override
    public void onPause() {
        if (gravityOverlay != null) gravityOverlay.onPauseHost();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        if (gravityOverlay != null) {
            gravityOverlay.resetImmediate();
            if (gravityOverlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) gravityOverlay.getParent()).removeView(gravityOverlay);
            }
            gravityOverlay = null;
        }
        super.onDestroyView();
    }

    private void styleAppearanceRow(boolean isSunset, boolean isDark) {
        int surfaceMuted = ContextCompat.getColor(requireContext(), R.color.cloy_surface_muted);
        int surfaceSolid = ContextCompat.getColor(requireContext(), R.color.cloy_surface_solid);
        int border = ContextCompat.getColor(requireContext(), R.color.cloy_border);

        if (pillThemeDots != null) {
            GradientDrawable track = new GradientDrawable();
            track.setCornerRadius(dp(999));
            track.setColor(surfaceMuted);
            pillThemeDots.setBackground(track);
        }

        styleSwatchDot(dotAuroraWrap, dotAurora, !isSunset,
                Color.parseColor("#4F46E5"), surfaceSolid);
        styleSwatchDot(dotSunsetWrap, dotSunset, isSunset,
                Color.parseColor("#EA580C"), surfaceSolid);

        if (btnModeToggle != null) {
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(surfaceSolid);
            circle.setStroke(dp(1), border);
            btnModeToggle.setBackground(circle);
            btnModeToggle.setElevation(dp(1));
        }
        if (ivModeIcon != null) {
            ivModeIcon.setImageResource(isDark ? R.drawable.ic_moon : R.drawable.ic_sun);
            ivModeIcon.setColorFilter(CloyTheme.accentColor(requireContext()));
        }
    }

    private void styleSwatchDot(View wrap, View dot, boolean active, int ringColor, int gapColor) {
        if (wrap != null) {
            if (active) {
                GradientDrawable ring = new GradientDrawable();
                ring.setShape(GradientDrawable.OVAL);
                ring.setColor(gapColor);
                ring.setStroke(dp(2), ringColor);
                wrap.setBackground(ring);
            } else {
                wrap.setBackground(null);
            }
        }
        if (dot != null) {
            dot.setAlpha(active ? 1f : 0.42f);
            float scale = active ? 0.92f : 0.88f;
            dot.setScaleX(scale);
            dot.setScaleY(scale);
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

    private int dp(int v) {
        return UiDialogs.dp(requireContext(), v);
    }
}
