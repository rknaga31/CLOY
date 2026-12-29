package app.cloy.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.CampusEvents;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.GreetingUtil;
import app.cloy.util.QrUtil;
import app.cloy.util.ShareCodeUtil;
import app.cloy.util.TimeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class TodayFragment extends Fragment {
    private TextView tvGreeting, tvTodayDate, badgeDayOrder;
    private View dotDayOrder, heroStripe, dotHeadsUp;
    private LinearLayout pillDayOrderWrap, stripHeadsUp, stripExamPause, stripOemBattery, stripAttendanceTip, daySwitchRow, cardHero;
    private OrbitFabHelper orbitFab;
    private String lastOrbitRole = "";
    private String activeNudgeSlotKey = "";
    private TextView tvHeadsUp, btnExamPauseToggle, btnTabToday, btnTabNextDay, btnMuteToday;
    private TextView tvHeroLabel, tvHeroTitle, tvHeroRoom, tvHeroSub, tvScheduleHeading, tvClassCount;
    private LinearLayout heroRoomChip, heroEmptyActions, todayListContainer;
    private ProgressBar progressHero;
    private boolean viewingNextDay = false;
    private File pendingScanFile;
    private Uri pendingScanUri;

    private final ActivityResultLauncher<String> cameraPermLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted) launchCameraQrCapture();
                else if (isAdded()) {
                    Toast.makeText(requireContext(), "Camera permission denied — pick a QR screenshot instead", Toast.LENGTH_LONG).show();
                }
            }
    );

    private final ActivityResultLauncher<Uri> takePictureLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            saved -> {
                if (saved && pendingScanUri != null && isAdded()) importQrFromUri(pendingScanUri);
                if (pendingScanFile != null && pendingScanFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    pendingScanFile.delete();
                }
            }
    );

    private final ActivityResultLauncher<String> pickQrImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null && isAdded()) importQrFromUri(uri);
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_today, container, false);
        tvGreeting = v.findViewById(R.id.tvGreeting);
        tvTodayDate = v.findViewById(R.id.tvTodayDate);
        badgeDayOrder = v.findViewById(R.id.badgeDayOrder);
        dotDayOrder = v.findViewById(R.id.dotDayOrder);
        pillDayOrderWrap = v.findViewById(R.id.pillDayOrderWrap);
        stripHeadsUp = v.findViewById(R.id.stripHeadsUp);
        dotHeadsUp = v.findViewById(R.id.dotHeadsUp);
        tvHeadsUp = v.findViewById(R.id.tvHeadsUp);
        stripExamPause = v.findViewById(R.id.stripExamPause);
        stripOemBattery = v.findViewById(R.id.stripOemBattery);
        stripOemBattery.setOnClickListener(x -> {
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.fromParts("package", requireContext().getPackageName(), null));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Open App Info → Battery → Unrestricted", Toast.LENGTH_LONG).show();
            }
        });
        v.findViewById(R.id.btnDismissOemBanner).setOnClickListener(x -> {
            new Prefs(requireContext()).setOemBannerDismissed(true);
            stripOemBattery.setVisibility(View.GONE);
        });
        btnExamPauseToggle = v.findViewById(R.id.btnExamPauseToggle);
        daySwitchRow = v.findViewById(R.id.daySwitchRow);
        btnTabToday = v.findViewById(R.id.btnTabToday);
        btnTabNextDay = v.findViewById(R.id.btnTabNextDay);
        heroStripe = v.findViewById(R.id.heroStripe);
        cardHero = v.findViewById(R.id.cardHero);
        tvHeroLabel = v.findViewById(R.id.tvHeroLabel);
        tvHeroTitle = v.findViewById(R.id.tvHeroTitle);
        tvHeroRoom = v.findViewById(R.id.tvHeroRoom);
        tvHeroSub = v.findViewById(R.id.tvHeroSub);
        btnMuteToday = v.findViewById(R.id.btnMuteToday);
        progressHero = v.findViewById(R.id.progressHero);
        heroRoomChip = v.findViewById(R.id.heroRoomChip);
        heroEmptyActions = v.findViewById(R.id.heroEmptyActions);
        tvScheduleHeading = v.findViewById(R.id.tvScheduleHeading);
        tvClassCount = v.findViewById(R.id.tvClassCount);
        todayListContainer = v.findViewById(R.id.todayListContainer);
        stripAttendanceTip = v.findViewById(R.id.stripAttendanceTip);
        if (stripAttendanceTip != null) stripAttendanceTip.setVisibility(View.GONE);
        v.findViewById(R.id.btnDismissAttTip).setOnClickListener(x -> {
            new app.cloy.attendance.data.AttendancePrefs(requireContext()).setHomeTipSeen(true);
            stripAttendanceTip.setVisibility(View.GONE);
        });

        View.OnClickListener openQr = x -> UiDialogs.showQrSheet(
                requireContext(),
                CloyDbHelper.get(requireContext()).getAllClasses(),
                this::requestCameraAndScanQr,
                () -> pickQrImageLauncher.launch("image/*"),
                this::importDecodedShare
        );
        v.findViewById(R.id.btnScanQrEmpty).setOnClickListener(openQr);

        FrameLayout todayRoot = v.findViewById(R.id.todayRoot);
        orbitFab = new OrbitFabHelper(todayRoot, buildOrbitActions(new Prefs(requireContext()).isFaculty()));
        lastOrbitRole = new Prefs(requireContext()).getRole();
        orbitFab.setOnOpenListener(() -> {
            if (!isAdded()) return;
            Prefs p = new Prefs(requireContext());
            if (!p.isBentoNudgeSeen()) p.setBentoNudgeSeen(true);
            if (!activeNudgeSlotKey.isEmpty()) p.setAttNudgeDismissedKey(activeNudgeSlotKey);
        });

        android.widget.ScrollView todayScroll = v.findViewById(R.id.todayScroll);
        if (todayScroll != null) {
            final int scrollThresh = UiDialogs.dp(requireContext(), 4);
            final int topZone = UiDialogs.dp(requireContext(), 20);
            todayScroll.setOnScrollChangeListener((sv, scrollX, scrollY, oldX, oldY) -> {
                if (orbitFab == null) return;
                boolean atBottom = !todayScroll.canScrollVertically(1);
                if (atBottom || scrollY <= topZone) {
                    orbitFab.setScrollTucked(false);
                } else if (scrollY - oldY > scrollThresh) {
                    orbitFab.setScrollTucked(true);
                } else if (oldY - scrollY > scrollThresh) {
                    orbitFab.setScrollTucked(false);
                }
            });
        }
        v.findViewById(R.id.btnUploadNow).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), ImportActivity.class)));
        v.findViewById(R.id.btnAddNow).setOnClickListener(x ->
                UiDialogs.showEditClassDialog(requireContext(), null, 1, entry -> {
                    CloyDbHelper.get(requireContext()).insertClass(entry);
                    AlarmScheduler.rescheduleAll(requireContext());
                    CloyWidgetProvider.updateAll(requireContext());
                    refresh();
                }, null));

        btnTabToday.setOnClickListener(x -> {
            viewingNextDay = false;
            refresh();
        });
        btnTabNextDay.setOnClickListener(x -> {
            viewingNextDay = true;
            refresh();
        });
        btnExamPauseToggle.setOnClickListener(x -> {
            Prefs prefs = new Prefs(requireContext());
            boolean next = !prefs.isExamPauseEnabled();
            prefs.setExamPauseEnabled(next);
            AlarmScheduler.rescheduleAll(requireContext());
            Toast.makeText(requireContext(),
                    next ? "Class alerts paused during exams" : "Class alerts turned on",
                    Toast.LENGTH_SHORT).show();
            refresh();
        });
        btnMuteToday.setOnClickListener(x -> {
            Prefs prefs = new Prefs(requireContext());
            String todayIso = TimeUtil.todayIso();
            if (prefs.isDateMuted(todayIso)) {
                prefs.setMutedDateIso("");
                Toast.makeText(requireContext(), "Today's alerts unmuted", Toast.LENGTH_SHORT).show();
            } else {
                prefs.setMutedDateIso(todayIso);
                Toast.makeText(requireContext(), "Today's alerts muted", Toast.LENGTH_SHORT).show();
            }
            AlarmScheduler.rescheduleAll(requireContext());
            refresh();
        });
        stripHeadsUp.setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).selectTab(R.id.nav_calendar);
            }
        });

        return v;
    }

    private void requestCameraAndScanQr() {
        if (!isAdded()) return;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCameraQrCapture();
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCameraQrCapture() {
        try {
            pendingScanFile = QrUtil.createTempScanFile(requireContext());
            pendingScanUri = QrUtil.tempScanUri(requireContext(), pendingScanFile);
            takePictureLauncher.launch(pendingScanUri);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Could not open camera — try Pick QR Screenshot", Toast.LENGTH_SHORT).show();
        }
    }

    private void importQrFromUri(Uri uri) {
        try {
            String raw = QrUtil.decodeFromUri(requireContext(), uri);
            ShareCodeUtil.DecodedShare decoded = ShareCodeUtil.decodeWithNames(raw);
            List<ClassEntry> entries = decoded.entries;
            if (entries.isEmpty()) {
                Toast.makeText(requireContext(), "QR code has no classes", Toast.LENGTH_SHORT).show();
                return;
            }
            importDecodedShare(decoded);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Couldn't read a valid CLOY QR code", Toast.LENGTH_SHORT).show();
        }
    }

    private void importDecodedShare(ShareCodeUtil.DecodedShare decoded) {
        if (!isAdded()) return;
        Prefs prefs = new Prefs(requireContext());
        int existing = CloyDbHelper.get(requireContext()).getTotalClassCount();
        UiDialogs.confirmImportDecoded(requireContext(), decoded, existing, prefs.getRole(), switchToQrRole -> {
            if (!isAdded()) return;
            if (switchToQrRole && decoded.hasRole()) {
                prefs.setRole(decoded.role);
            }
            CloyDbHelper.get(requireContext()).replaceAllClasses(decoded.entries);
            ShareCodeUtil.applyNames(requireContext(), decoded.subjectNames);
            AlarmScheduler.rescheduleAll(requireContext());
            CloyWidgetProvider.updateAll(requireContext());
            Toast.makeText(requireContext(), UiDialogs.formatImportToast(decoded, switchToQrRole), Toast.LENGTH_SHORT).show();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).burstReward();
            }
            refresh();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (orbitFab != null) orbitFab.refreshTheme();
        refresh();
        CloyWidgetProvider.updateAll(requireContext());
    }

    @Override
    public void onPause() {
        super.onPause();
        if (orbitFab != null) orbitFab.cleanup();
    }

    private List<OrbitFabHelper.Action> buildOrbitActions(boolean isFaculty) {
        List<OrbitFabHelper.Action> list = new ArrayList<>();
        if (isFaculty) {
            list.add(new OrbitFabHelper.Action(R.drawable.ic_attendance_sheet, "Attendance", true, () -> {
                app.cloy.attendance.data.AttendancePrefs ap = new app.cloy.attendance.data.AttendancePrefs(requireContext());
                ap.setHomeTipSeen(true);
                Class<?> target = ap.isGuideSeen()
                        ? app.cloy.attendance.ui.AttendanceHubActivity.class
                        : app.cloy.attendance.ui.AttendanceGuideActivity.class;
                startActivity(new Intent(requireContext(), target));
            }));
        }
        list.add(new OrbitFabHelper.Action(R.drawable.ic_qr_code, "QR", !isFaculty, () ->
                UiDialogs.showQrSheet(
                        requireContext(),
                        CloyDbHelper.get(requireContext()).getAllClasses(),
                        this::requestCameraAndScanQr,
                        () -> pickQrImageLauncher.launch("image/*"),
                        this::importDecodedShare
                )));
        list.add(new OrbitFabHelper.Action(R.drawable.ic_info_circle, "Guide", false, () ->
                UiDialogs.showQuickGuideSheet(requireContext())));
        list.add(new OrbitFabHelper.Action(R.drawable.ic_share_nodes, "Share", false, () ->
                UiDialogs.shareApp(requireContext())));
        return list;
    }

    private void updateOrbitNudge(Prefs prefs, boolean isFaculty, String todayIso, ClassEntry ongoing) {
        if (orbitFab == null) return;
        activeNudgeSlotKey = "";
        if (!isFaculty) {
            orbitFab.hideWhisper();
            return;
        }
        if (!prefs.isBentoNudgeSeen()) {
            orbitFab.showWhisper(
                    "Attendance & QR inside",
                    "Tap this button anytime for offline roll calls & shortcuts.",
                    null, null,
                    () -> prefs.setBentoNudgeSeen(true)
            );
            return;
        }
        if (ongoing != null) {
            String base = app.cloy.attendance.data.AttendanceModels.normalizeBaseCourseCode(ongoing.courseCode);
            if (!base.isEmpty()) {
                app.cloy.attendance.data.AttendanceDbHelper attDb = app.cloy.attendance.data.AttendanceDbHelper.get(requireContext());
                app.cloy.attendance.data.AttendanceModels.Roster roster = attDb.findFirstRosterForCourse(base);
                String slotKey = todayIso + "_" + ongoing.startMin + "_" + base;
                if (roster != null
                        && !attDb.hasSessionForCourseOnDate(base, todayIso)
                        && !slotKey.equals(prefs.getAttNudgeDismissedKey())) {
                    activeNudgeSlotKey = slotKey;
                    String sec = (ongoing.faculty != null && !ongoing.faculty.trim().isEmpty())
                            ? " · " + ongoing.faculty.trim() : "";
                    orbitFab.showWhisper(
                            ongoing.getDisplayTitle() + sec + " is live",
                            "Attendance not saved yet for this slot.",
                            "Take Attendance →",
                            () -> {
                                prefs.setAttNudgeDismissedKey(slotKey);
                                Intent i = new Intent(requireContext(), app.cloy.attendance.ui.AttendanceSessionActivity.class);
                                i.putExtra(app.cloy.attendance.ui.AttendanceSessionActivity.EXTRA_ROSTER_ID, roster.id);
                                startActivity(i);
                            },
                            () -> prefs.setAttNudgeDismissedKey(slotKey)
                    );
                    return;
                }
            }
        }
        orbitFab.hideWhisper();
    }

    private void refresh() {
        if (!isAdded()) return;
        Prefs prefs = new Prefs(requireContext());
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        if (orbitFab != null && !prefs.getRole().equals(lastOrbitRole)) {
            lastOrbitRole = prefs.getRole();
            orbitFab.setActions(buildOrbitActions(prefs.isFaculty()));
        }
        if (stripAttendanceTip != null) stripAttendanceTip.setVisibility(View.GONE);

        String todayIso = TimeUtil.todayIso();
        String eventGreeting = CampusEvents.greetingForDate(todayIso);
        if (eventGreeting != null) {
            tvGreeting.setText(eventGreeting);
        } else {
            tvGreeting.setText(GreetingUtil.formatGreeting(prefs.getUserName(), prefs.getGreetingStyle()));
        }

        CalendarDay todayCal = db.getCalendarDay(todayIso);
        CalendarDay nextDay = db.getNextWorkingDayAfter(todayIso);
        boolean isHolidayToday = (todayCal == null)
                || (CampusEvents.isHoliday(todayIso) && !CloyDbHelper.isWorkingDayOverride(todayCal));
        boolean isExamToday = CampusEvents.isExamDate(todayIso);
        boolean mutedToday = prefs.isDateMuted(todayIso);
        boolean pausedForExam = isExamToday && prefs.isExamPauseEnabled();
        int totalSaved = db.getTotalClassCount();

        todayListContainer.removeAllViews();
        progressHero.setVisibility(View.GONE);
        btnMuteToday.setVisibility(View.GONE);
        resetCalmHeroCard();

        CampusEvents.SoonEvent soon = CampusEvents.nextWithinDays(todayIso, 7);
        boolean hideFeeForFaculty = prefs.isFaculty() && soon != null && soon.event.type == CampusEvents.Type.DEADLINE;
        boolean suppressHeadsUp = hideFeeForFaculty || (soon != null && soon.daysAway == 0 && soon.event.type == CampusEvents.Type.HOLIDAY);
        if (soon != null && !suppressHeadsUp) {
            stripHeadsUp.setVisibility(View.VISIBLE);
            String prefix = soon.daysAway == 0 ? "Today · "
                    : (soon.daysAway == 1 ? "Tomorrow · " : "In " + soon.daysAway + " days · ");
            tvHeadsUp.setText(prefix + soon.event.title);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(UiDialogs.dp(requireContext(), 12));
            bg.setColor(eventBgColor(soon.event.type));
            stripHeadsUp.setBackground(bg);
            tvHeadsUp.setTextColor(eventTextColor(soon.event.type));
            setCircleColor(dotHeadsUp, eventDotColor(soon.event.type));
        } else {
            stripHeadsUp.setVisibility(View.GONE);
        }

        if (totalSaved == 0) {
            stripOemBattery.setVisibility(View.GONE);
            daySwitchRow.setVisibility(View.GONE);
            stripExamPause.setVisibility(View.GONE);
            tvTodayDate.setText(TimeUtil.displayHeaderDate());
            styleDoPill(isHolidayToday ? "Holiday" : "DO " + todayCal.dayOrder,
                    isHolidayToday ? R.color.ev_holiday_bg : R.color.cloy_accent_soft,
                    isHolidayToday ? R.color.ev_holiday_text : R.color.cloy_accent,
                    isHolidayToday ? R.color.ev_holiday_dot : colorForDo(todayCal.dayOrder));
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            tvHeroLabel.setText("GET STARTED");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            tvHeroTitle.setText("Your timetable is empty");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText(prefs.isFaculty()
                    ? "Upload your timetable sheet or scan a backup/colleague QR code to get started offline."
                    : "Upload your screenshots or scan a classmate's QR code to get started offline.");
            heroEmptyActions.setVisibility(View.VISIBLE);
            tvScheduleHeading.setText("Today's Schedule");
            tvClassCount.setText("");
            maybeShowStartGuide(true, isHolidayToday);
            return;
        }

        heroEmptyActions.setVisibility(View.GONE);

        if (nextDay != null) {
            daySwitchRow.setVisibility(View.VISIBLE);
            styleTab(btnTabToday, !viewingNextDay);
            styleTab(btnTabNextDay, viewingNextDay);
            btnTabNextDay.setText("Next Day (DO " + nextDay.dayOrder + ")");
        } else {
            daySwitchRow.setVisibility(View.GONE);
            viewingNextDay = false;
        }

        if (isExamToday && !viewingNextDay) {
            stripExamPause.setVisibility(View.VISIBLE);
            boolean paused = prefs.isExamPauseEnabled();
            btnExamPauseToggle.setText(paused ? "Paused" : "On");
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(UiDialogs.dp(requireContext(), 8));
            pill.setColor(ContextCompat.getColor(requireContext(),
                    paused ? R.color.ev_exam_bg : R.color.cloy_accent_soft));
            btnExamPauseToggle.setBackground(pill);
            btnExamPauseToggle.setTextColor(ContextCompat.getColor(requireContext(),
                    paused ? R.color.ev_exam_text : R.color.cloy_accent));
        } else {
            stripExamPause.setVisibility(View.GONE);
        }

        if (viewingNextDay && nextDay != null) {
            tvTodayDate.setText(TimeUtil.formatFriendlyDate(nextDay.dateIso) + " · Next working day");
            styleDoPill("DO " + nextDay.dayOrder, R.color.cloy_accent_soft, R.color.cloy_accent, colorForDo(nextDay.dayOrder));
            List<ClassEntry> nextClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(nextDay.dayOrder));
            setStripeColor(ContextCompat.getColor(requireContext(), colorForDo(nextDay.dayOrder)));
            if (!nextClasses.isEmpty()) {
                showHeroClass("FIRST CLASS", nextClasses.get(0),
                        TimeUtil.format12(nextClasses.get(0).startMin) + " – " + TimeUtil.format12(nextClasses.get(0).endMin),
                        R.color.cloy_accent);
            } else {
                tvHeroLabel.setText("NEXT WORKING DAY");
                tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
                tvHeroTitle.setText("Free day");
                heroRoomChip.setVisibility(View.GONE);
                tvHeroSub.setText("No classes saved for Day Order " + nextDay.dayOrder + ".");
            }
            tvScheduleHeading.setText("Next Day · DO " + nextDay.dayOrder);
            tvClassCount.setText(buildScheduleMeta(nextClasses, prefs.isFaculty()));
            renderClassList(nextClasses, -1, false, true, null);
            return;
        }

        tvTodayDate.setText(TimeUtil.displayHeaderDate());

        // One-time OEM battery optimization warning ONLY for aggressive battery-saver brands
        if (totalSaved > 0 && !prefs.isOemBannerDismissed() && isAggressiveBatteryOem()) {
            stripOemBattery.setVisibility(View.VISIBLE);
        } else {
            stripOemBattery.setVisibility(View.GONE);
        }

        if (isHolidayToday) {
            styleDoPill("Holiday", R.color.ev_holiday_bg, R.color.ev_holiday_text, R.color.ev_holiday_dot);
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.ev_holiday_dot));
            cardHero.setOnClickListener(hc -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).burstMiniFrom(hc);
                }
            });
            List<CampusEvents.CampusEvent> evs = CampusEvents.forDate(todayIso);
            String holTitle = (!evs.isEmpty() && evs.get(0).type == CampusEvents.Type.HOLIDAY)
                    ? evs.get(0).title : "No classes today";
            tvHeroLabel.setText("HOLIDAY · ALERTS PAUSED");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.ev_holiday_text));
            tvHeroTitle.setText(holTitle);
            heroRoomChip.setVisibility(View.GONE);
            if (nextDay != null) {
                tvHeroSub.setText("Next working day: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")");
                List<ClassEntry> nextClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(nextDay.dayOrder));
                tvScheduleHeading.setText("Up next · " + TimeUtil.formatFriendlyDate(nextDay.dateIso));
                tvClassCount.setText(buildScheduleMeta(nextClasses, prefs.isFaculty()));
                renderClassList(nextClasses, -1, false, true, null);
            } else {
                tvHeroSub.setText("No classes today. Enjoy your break!");
                tvScheduleHeading.setText("Schedule");
                tvClassCount.setText("");
            }
            return;
        }

        if (isExamToday) {
            styleDoPill("Exam Week", R.color.ev_exam_bg, R.color.ev_exam_text, R.color.ev_exam_dot);
        } else if (mutedToday) {
            styleDoPill("Muted", R.color.cloy_surface_muted, R.color.cloy_text_secondary, R.color.cloy_text_tertiary);
        } else {
            styleDoPill("DO " + todayCal.dayOrder, R.color.cloy_accent_soft, R.color.cloy_accent, colorForDo(todayCal.dayOrder));
        }

        List<ClassEntry> todayClasses = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(todayCal.dayOrder));
        int nowMin = TimeUtil.nowMinutes();
        tvScheduleHeading.setText("Today's Schedule");
        tvClassCount.setText(buildScheduleMeta(todayClasses, prefs.isFaculty()));

        if (mutedToday || pausedForExam) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroLabel.setText(pausedForExam ? "EXAM WEEK · PAUSED" : "ALERTS MUTED TODAY");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroTitle.setText(pausedForExam
                    ? (prefs.isFaculty() ? "Regular class alerts paused" : "All the best for your exams")
                    : "No regular class alerts today");
            heroRoomChip.setVisibility(View.GONE);
            tvHeroSub.setText(pausedForExam && prefs.isFaculty()
                    ? "Exam duties & timetable remain below."
                    : "Your saved timetable stays below.");
            if (!pausedForExam) {
                btnMuteToday.setVisibility(View.VISIBLE);
                btnMuteToday.setText("Unmute");
            }
            updateOrbitNudge(prefs, prefs.isFaculty(), todayIso, null);
            renderClassList(todayClasses, nowMin, false, true, todayIso);
            return;
        }

        ClassEntry ongoing = null;
        ClassEntry upcoming = null;
        for (ClassEntry c : todayClasses) {
            if (prefs.isClassSkipped(todayIso, c.startMin, c.getCourseKey())) continue;
            if (nowMin >= c.startMin && nowMin < c.endMin) {
                ongoing = c;
                break;
            }
            if (c.startMin > nowMin && upcoming == null) {
                upcoming = c;
            }
        }

        btnMuteToday.setVisibility(View.VISIBLE);
        btnMuteToday.setText("No class?");

        if (ongoing != null) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            int left = Math.max(1, ongoing.endMin - nowMin);
            int span = Math.max(1, ongoing.endMin - ongoing.startMin);
            int pct = Math.max(5, Math.min(100, Math.round(((nowMin - ongoing.startMin) * 100f) / span)));
            showHeroClass("ONGOING NOW", ongoing,
                    "Ends at " + TimeUtil.format12(ongoing.endMin) + " · " + left + " min left",
                    R.color.cloy_accent);
            progressHero.setVisibility(View.VISIBLE);
            progressHero.setProgress(pct);
        } else if (upcoming != null) {
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent));
            showHeroClass("UP NEXT · " + TimeUtil.formatCountdown(upcoming.startMin - nowMin).toUpperCase(),
                    upcoming,
                    TimeUtil.format12(upcoming.startMin) + " – " + TimeUtil.format12(upcoming.endMin),
                    R.color.cloy_accent);
        } else {
            btnMuteToday.setVisibility(View.GONE);
            setStripeColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroLabel.setText("ALL DONE");
            tvHeroLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
            tvHeroTitle.setText(todayClasses.isEmpty() ? "Free day today" : "Classes finished for today");
            heroRoomChip.setVisibility(View.GONE);
            cardHero.setOnClickListener(hc -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).burstMiniFrom(hc);
                }
            });
            tvHeroSub.setText(nextDay != null
                    ? "Next: " + TimeUtil.formatFriendlyDate(nextDay.dateIso) + " (Day Order " + nextDay.dayOrder + ")"
                    : "Enjoy the rest of your day.");
        }

        renderClassList(todayClasses, nowMin, true, true, todayIso);
        updateOrbitNudge(prefs, prefs.isFaculty(), todayIso, ongoing);

        // One-time Step 1 → Step 2 → Step 3 start guide for both Student & Faculty
        maybeShowStartGuide(false, isHolidayToday);
    }

    private void maybeShowStartGuide(boolean isEmpty, boolean isHol) {
        maybeShowStartGuide(isEmpty, isHol, 0);
    }

    private void maybeShowStartGuide(boolean isEmpty, boolean isHol, int attempt) {
        if (!isAdded() || getView() == null || getActivity() == null) return;
        Prefs prefs = new Prefs(requireContext());
        if (prefs.isTourSeen()) return;
        View root = getView();
        long delayMs = attempt == 0 ? 450L : 650L;
        root.postDelayed(() -> {
            if (!isAdded() || getActivity() == null) return;
            Prefs p = new Prefs(requireContext());
            if (p.isTourSeen()) return;

            View heroCard = root.findViewById(R.id.cardHero);
            View ttTab = getActivity().findViewById(R.id.nav_timetable);
            View firstCard = (!isEmpty && todayListContainer.getChildCount() > 0)
                    ? todayListContainer.getChildAt(0) : ttTab;
            View setTab = getActivity().findViewById(R.id.nav_settings);

            View shareTarget = heroCard;
            View editTarget = (firstCard != null && firstCard.isShown()) ? firstCard : heroCard;

            List<SpotlightTour.Step> steps = new ArrayList<>();
            steps.add(new SpotlightTour.Step(shareTarget,
                    "Step 1 · Share",
                    p.isFaculty()
                            ? "Tap here anytime to back up or share your timetable offline via QR."
                            : "Tap here to share your timetable with friends offline via QR."));
            steps.add(new SpotlightTour.Step(editTarget,
                    "Step 2 · Edit",
                    isEmpty
                            ? "Once you add classes, tap any class here to edit its room or time — or manage it in Timetable."
                            : (isHol
                                    ? "Tap any class card to edit its time or room number anytime."
                                    : "Tap a class card to edit its room or time, or hold to skip just today.")));
            steps.add(new SpotlightTour.Step(setTab,
                    "Step 3 · Reminders & Note",
                    "Manage reminders, theme, Account, Log out, and the Developer's Note here."));
            boolean shown = SpotlightTour.show(getActivity(), steps);
            if (shown) {
                p.setTourSeen(true);
            } else if (attempt < 2) {
                maybeShowStartGuide(isEmpty, isHol, attempt + 1);
            }
        }, delayMs);
    }

    private boolean isAggressiveBatteryOem() {
        String m = android.os.Build.MANUFACTURER == null ? "" : android.os.Build.MANUFACTURER.toLowerCase(java.util.Locale.US);
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
                || m.contains("realme") || m.contains("oppo") || m.contains("vivo")
                || m.contains("iqoo") || m.contains("oneplus");
    }

    /** Subtle Student free-hour summary ("4 classes · 11 AM & 1 PM free") / Faculty ("4 classes · Free at 12 PM"). */
    private String buildScheduleMeta(List<ClassEntry> list, boolean isFaculty) {
        String base = list.size() + (list.size() == 1 ? " class" : " classes");
        if (list.size() < 2) return base;

        List<String> freeLabels = new ArrayList<>();
        for (int i = 0; i < list.size() - 1; i++) {
            int gapMin = list.get(i + 1).startMin - list.get(i).endMin;
            int hours = Math.round(gapMin / 60f);
            if (gapMin >= 45 && hours >= 1) {
                int startHour = roundUpHour(list.get(i).endMin);
                String hLabel = shortHour12(startHour);
                if (isFaculty) {
                    return base + " · Free at " + hLabel;
                }
                freeLabels.add(hLabel);
                if (freeLabels.size() == 2) break;
            }
        }
        if (freeLabels.isEmpty()) return base;
        if (freeLabels.size() == 1) return base + " · " + freeLabels.get(0) + " free";
        return base + " · " + freeLabels.get(0) + " & " + freeLabels.get(1) + " free";
    }

    private int roundUpHour(int endMin) {
        int h = endMin / 60;
        int m = endMin % 60;
        return m >= 40 ? (h + 1) : h;
    }

    private String shortHour12(int h24) {
        int h = h24 % 24;
        String suf = h >= 12 ? "PM" : "AM";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return h12 + " " + suf;
    }

    private void showHeroClass(String label, ClassEntry e, String timeInfo, int labelColorRes) {
        // Apply glowing Aurora / Sunset gradient hero card with crisp white text
        cardHero.setBackgroundResource(CloyTheme.heroBgRes(requireContext()));
        heroStripe.setVisibility(View.GONE);
        tvHeroLabel.setText(label);
        tvHeroLabel.setTextColor(0xE6FFFFFF);
        tvHeroTitle.setText(e.getDisplayTitle());
        tvHeroTitle.setTextColor(0xFFFFFFFF);
        heroRoomChip.setVisibility(View.VISIBLE);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(UiDialogs.dp(requireContext(), 10));
        chipBg.setColor(0x33FFFFFF);
        heroRoomChip.setBackground(chipBg);
        tvHeroRoom.setText(e.isMissingRoom() ? "Set venue" : e.room);
        tvHeroRoom.setTextColor(0xFFFFFFFF);
        boolean isFaculty = new Prefs(requireContext()).isFaculty();
        String shortName = app.cloy.data.SubjectNamesPrefs.get(requireContext(), e.getCourseKey());
        StringBuilder subB = new StringBuilder();
        if (!shortName.isEmpty()) subB.append(shortName).append(" · ");
        subB.append(timeInfo);
        if (isFaculty && e.faculty != null && !e.faculty.trim().isEmpty()) {
            subB.append(" · ").append(e.faculty.trim());
        }
        tvHeroSub.setText(subB.toString());
        tvHeroSub.setTextColor(0xE6FFFFFF);
        progressHero.setProgressTintList(ColorStateList.valueOf(0xFFFFFFFF));
        progressHero.setProgressBackgroundTintList(ColorStateList.valueOf(0x47FFFFFF));
    }

    private void resetCalmHeroCard() {
        cardHero.setOnClickListener(null);
        cardHero.setClickable(false);
        cardHero.setBackgroundResource(R.drawable.bg_card);
        heroStripe.setVisibility(View.VISIBLE);
        tvHeroTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        tvHeroSub.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
    }

    private void renderClassList(List<ClassEntry> list, int nowMin, boolean dimPast,
                                 boolean showBreaks, String skipDateIso) {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        Prefs prefs = new Prefs(requireContext());
        boolean isFaculty = prefs.isFaculty();

        for (int i = 0; i < list.size(); i++) {
            ClassEntry e = list.get(i);
            boolean skipped = skipDateIso != null && prefs.isClassSkipped(skipDateIso, e.startMin, e.getCourseKey());

            View card = inflater.inflate(R.layout.item_class_card, todayListContainer, false);
            try {
                card.findViewById(R.id.colorStripe).setBackgroundColor(Color.parseColor(e.colorHex));
            } catch (Exception ignored) {}
            ((TextView) card.findViewById(R.id.tvStartTime)).setText(TimeUtil.format12(e.startMin));
            ((TextView) card.findViewById(R.id.tvEndTime)).setText(TimeUtil.format12(e.endMin));
            ((TextView) card.findViewById(R.id.tvClassTitle)).setText(e.getDisplayTitle());

            TextView sectionTv = card.findViewById(R.id.tvClassSection);
            String subText = app.cloy.data.SubjectNamesPrefs.formatCardSubtitle(requireContext(), e, isFaculty);
            if (skipped) {
                sectionTv.setText("Skipped today · tap & hold to undo");
                sectionTv.setVisibility(View.VISIBLE);
            } else if (!subText.isEmpty()) {
                sectionTv.setText(subText);
                sectionTv.setVisibility(View.VISIBLE);
            } else {
                sectionTv.setVisibility(View.GONE);
            }

            TextView roomPill = card.findViewById(R.id.tvRoomPill);
            if (e.isMissingRoom()) {
                roomPill.setText("Set venue");
                roomPill.setBackgroundResource(R.drawable.bg_warn_card);
                roomPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_warn_text));
            } else {
                roomPill.setText(e.room);
                roomPill.setBackgroundResource(R.drawable.bg_pill_muted);
                roomPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
            }

            if (skipped || (dimPast && nowMin >= e.endMin)) {
                card.setAlpha(0.50f);
            }

            // Long-press any class card on Today -> Skip today / Undo skip (doesn't delete weekly class!)
            if (skipDateIso != null) {
                card.setOnLongClickListener(v -> {
                    boolean cur = prefs.isClassSkipped(skipDateIso, e.startMin, e.getCourseKey());
                    new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_CLOY_Dialog)
                            .setTitle(e.getDisplayTitle())
                            .setMessage(cur
                                    ? "Turn alerts back on for this class today?"
                                    : "Skip this class today only? It stays saved in your weekly timetable.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton(cur ? "Undo skip" : "Skip today", (d, w) -> {
                                prefs.toggleSkipClass(skipDateIso, e.startMin, e.getCourseKey());
                                AlarmScheduler.rescheduleAll(requireContext());
                                CloyWidgetProvider.updateAll(requireContext());
                                refresh();
                            })
                            .show();
                    return true;
                });
            }

            card.setOnClickListener(v -> {
                if (e.isMissingRoom()) {
                    String label = e.courseCode.isEmpty() ? e.getDisplayTitle() : e.courseCode;
                    UiDialogs.showSetRoomDialog(requireContext(), label, room -> {
                        CloyDbHelper.get(requireContext()).applyRoomToCourse(e.getCourseKey(), room);
                        AlarmScheduler.rescheduleAll(requireContext());
                        CloyWidgetProvider.updateAll(requireContext());
                        refresh();
                    });
                } else {
                    final int origDay = e.dayOrder;
                    final int origStart = e.startMin;
                    final int origEnd = e.endMin;
                    final String origKey = e.getCourseKey();
                    final String origFac = e.faculty;
                    UiDialogs.showEditClassDialog(requireContext(), e, e.dayOrder,
                            updated -> {
                                CloyDbHelper db = CloyDbHelper.get(requireContext());
                                db.deleteBlockMembersExcept(origDay, origStart, origEnd, origKey, origFac, updated.id);
                                db.updateClass(updated);
                                boolean fac = new Prefs(requireContext()).isFaculty();
                                for (ClassEntry r : db.getAllClasses()) {
                                    boolean sameCode = r.getCourseKey().equals(updated.getCourseKey());
                                    if (!sameCode) continue;
                                    boolean changed = false;
                                    if (!updated.title.isEmpty() && r.title.isEmpty()) {
                                        r.title = updated.title;
                                        changed = true;
                                    }
                                    if (!updated.isMissingRoom() && (!fac || r.faculty.equalsIgnoreCase(updated.faculty)) && r.isMissingRoom()) {
                                        r.room = updated.room;
                                        changed = true;
                                    }
                                    if (changed) db.updateClass(r);
                                }
                                AlarmScheduler.rescheduleAll(requireContext());
                                CloyWidgetProvider.updateAll(requireContext());
                                refresh();
                            },
                            deleted -> {
                                CloyDbHelper.get(requireContext()).deleteBlockMembersExcept(origDay, origStart, origEnd, origKey, origFac, -1L);
                                AlarmScheduler.rescheduleAll(requireContext());
                                CloyWidgetProvider.updateAll(requireContext());
                                refresh();
                            });
                }
            });

            todayListContainer.addView(card);

            // Clean whole-hour break lines ONLY (never "10m break", never "1h 10m free" / "4h 10m break")
            if (showBreaks && i < list.size() - 1) {
                int gapMin = list.get(i + 1).startMin - e.endMin;
                if (gapMin >= 45) {
                    int wholeHours = Math.max(1, Math.round(gapMin / 60f));
                    addBreakLine(wholeHours + "h break");
                }
            }
        }
    }

    private void addBreakLine(String label) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(UiDialogs.dp(requireContext(), 14), UiDialogs.dp(requireContext(), 1),
                UiDialogs.dp(requireContext(), 14), UiDialogs.dp(requireContext(), 7));
        row.setLayoutParams(rlp);

        int lineCol = ContextCompat.getColor(requireContext(), R.color.cloy_border);
        View leftLine = new View(requireContext());
        leftLine.setLayoutParams(new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 1), 1f));
        leftLine.setBackgroundColor(lineCol);

        TextView tv = new TextView(requireContext());
        tv.setText(label);
        tv.setTextSize(10.5f);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
        tv.setPadding(UiDialogs.dp(requireContext(), 10), 0, UiDialogs.dp(requireContext(), 10), 0);

        View rightLine = new View(requireContext());
        rightLine.setLayoutParams(new LinearLayout.LayoutParams(0, UiDialogs.dp(requireContext(), 1), 1f));
        rightLine.setBackgroundColor(lineCol);

        row.addView(leftLine);
        row.addView(tv);
        row.addView(rightLine);
        todayListContainer.addView(row);
    }

    private void styleTab(TextView tv, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(UiDialogs.dp(requireContext(), 8));
            gd.setColor(ContextCompat.getColor(requireContext(), R.color.cloy_surface_solid));
            tv.setBackground(gd);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text));
        } else {
            tv.setBackground(null);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_tertiary));
        }
    }

    private void styleDoPill(String text, int bgRes, int textRes, int dotRes) {
        badgeDayOrder.setText(text);
        badgeDayOrder.setTextColor(ContextCompat.getColor(requireContext(), textRes));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiDialogs.dp(requireContext(), 999));
        bg.setColor(ContextCompat.getColor(requireContext(), bgRes));
        pillDayOrderWrap.setBackground(bg);
        setCircleColor(dotDayOrder, ContextCompat.getColor(requireContext(), dotRes));
    }

    private void setCircleColor(View view, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        view.setBackground(d);
    }

    private void setStripeColor(int color) {
        heroStripe.setBackgroundColor(color);
    }

    private int colorForDo(int d) {
        switch (d) {
            case 1: return R.color.do_1;
            case 2: return R.color.do_2;
            case 3: return R.color.do_3;
            case 4: return R.color.do_4;
            default: return R.color.do_5;
        }
    }

    private int eventBgColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_bg);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_bg);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_bg);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_bg);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_bg);
        }
    }

    private int eventTextColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_text);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_text);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_text);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_text);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_text);
        }
    }

    private int eventDotColor(CampusEvents.Type t) {
        switch (t) {
            case HOLIDAY: return ContextCompat.getColor(requireContext(), R.color.ev_holiday_dot);
            case EXAM: return ContextCompat.getColor(requireContext(), R.color.ev_exam_dot);
            case DEADLINE: return ContextCompat.getColor(requireContext(), R.color.ev_deadline_dot);
            case MILESTONE: return ContextCompat.getColor(requireContext(), R.color.ev_milestone_dot);
            default: return ContextCompat.getColor(requireContext(), R.color.ev_event_dot);
        }
    }
}
