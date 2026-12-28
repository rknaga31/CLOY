package app.cloy.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import app.cloy.R;
import app.cloy.alarm.AlarmScheduler;
import app.cloy.data.CalendarDay;
import app.cloy.data.ClassEntry;
import app.cloy.data.CloyDbHelper;
import app.cloy.data.Prefs;
import app.cloy.util.QrUtil;
import app.cloy.util.ShareCodeUtil;
import app.cloy.util.TimeUtil;
import app.cloy.widget.CloyWidgetProvider;

public class TimetableFragment extends Fragment {
    private int selectedDay = 1;
    private LinearLayout dayTabRow, timetableList, missingBanner, rowEditSubjectNames;
    private TextView tvTtMissing, tvEmptyTimetable;
    private OrbitFabHelper orbitFab;
    private File pendingScanFile;
    private Uri pendingScanUri;

    private final ActivityResultLauncher<String> cameraPermLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted) {
                    launchCameraQrCapture();
                } else if (isAdded()) {
                    Toast.makeText(requireContext(), "Camera permission denied — you can pick a QR screenshot instead", Toast.LENGTH_LONG).show();
                }
            }
    );

    private final ActivityResultLauncher<Uri> takePictureLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            saved -> {
                if (saved && pendingScanUri != null && isAdded()) {
                    importQrFromUri(pendingScanUri);
                }
                if (pendingScanFile != null && pendingScanFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    pendingScanFile.delete();
                }
            }
    );

    private final ActivityResultLauncher<String> pickQrImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null && isAdded()) {
                    importQrFromUri(uri);
                }
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_timetable, container, false);
        dayTabRow = v.findViewById(R.id.dayTabRow);
        timetableList = v.findViewById(R.id.timetableList);
        rowEditSubjectNames = v.findViewById(R.id.rowEditSubjectNames);
        missingBanner = v.findViewById(R.id.ttMissingBanner);
        rowEditSubjectNames.setOnClickListener(x ->
                SubjectNamesSheet.show(requireContext(),
                        CloyDbHelper.get(requireContext()).getAllClasses(),
                        false,
                        this::render));
        tvTtMissing = v.findViewById(R.id.tvTtMissing);
        tvEmptyTimetable = v.findViewById(R.id.tvEmptyTimetable);

        CalendarDay today = CloyDbHelper.get(requireContext()).getCalendarDay(TimeUtil.todayIso());
        if (today != null) selectedDay = today.dayOrder;

        FrameLayout ttRoot = v.findViewById(R.id.timetableRoot);
        orbitFab = new OrbitFabHelper(ttRoot, Arrays.asList(
                new OrbitFabHelper.Action(R.drawable.ic_plus, "Add", true, () ->
                        UiDialogs.showEditClassDialog(requireContext(), null, selectedDay, entry -> {
                            CloyDbHelper.get(requireContext()).insertClass(entry);
                            AlarmScheduler.rescheduleAll(requireContext());
                            CloyWidgetProvider.updateAll(requireContext());
                            selectedDay = entry.dayOrder;
                            render();
                        }, null)),
                new OrbitFabHelper.Action(R.drawable.ic_upload, "Upload", false, () ->
                        startActivity(new Intent(requireContext(), ImportActivity.class))),
                new OrbitFabHelper.Action(R.drawable.ic_qr_code, "QR", false, () ->
                        UiDialogs.showQrSheet(
                                requireContext(),
                                CloyDbHelper.get(requireContext()).getAllClasses(),
                                this::requestCameraAndScanQr,
                                () -> pickQrImageLauncher.launch("image/*"),
                                this::importDecodedShare
                        ))
        ));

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
            render();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (orbitFab != null) orbitFab.refreshTheme();
        render();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (orbitFab != null) orbitFab.cleanup();
    }

    private void render() {
        if (!isAdded()) return;
        CloyDbHelper db = CloyDbHelper.get(requireContext());

        dayTabRow.removeAllViews();
        for (int d = 1; d <= 5; d++) {
            final int day = d;
            TextView tab = new TextView(requireContext());
            tab.setText("DO " + d);
            tab.setTextSize(12);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, UiDialogs.dp(requireContext(), 8), 0, UiDialogs.dp(requireContext(), 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(d == 1 ? 0 : UiDialogs.dp(requireContext(), 4), 0, d == 5 ? 0 : UiDialogs.dp(requireContext(), 4), 0);
            tab.setLayoutParams(lp);
            if (d == selectedDay) {
                tab.setBackgroundResource(R.drawable.bg_brand_icon);
                tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_accent_text));
                tab.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tab.setBackgroundResource(R.drawable.bg_card);
                tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.cloy_text_secondary));
            }
            tab.setOnClickListener(v -> {
                selectedDay = day;
                render();
            });
            dayTabRow.addView(tab);
        }

        // Missing rooms banner
        Map<String, ClassEntry> missing = db.getMissingRoomCourses();
        if (missing.isEmpty()) {
            missingBanner.setVisibility(View.GONE);
        } else {
            Map.Entry<String, ClassEntry> first = missing.entrySet().iterator().next();
            String label = first.getValue().courseCode.isEmpty()
                    ? first.getValue().getDisplayTitle()
                    : first.getValue().courseCode;
            tvTtMissing.setText("Room missing for " + label);
            missingBanner.setVisibility(View.VISIBLE);
            requireView().findViewById(R.id.btnTtSetRoom).setOnClickListener(v ->
                    UiDialogs.showSetRoomDialog(requireContext(), label, room -> {
                        db.applyRoomToCourse(first.getKey(), room);
                        AlarmScheduler.rescheduleAll(requireContext());
                        CloyWidgetProvider.updateAll(requireContext());
                        render();
                    }));
        }

        List<ClassEntry> list = CloyDbHelper.groupConsecutive(db.getClassesForDayOrder(selectedDay));
        if (rowEditSubjectNames != null) {
            rowEditSubjectNames.setVisibility(db.getTotalClassCount() > 0 ? View.VISIBLE : View.GONE);
        }
        timetableList.removeAllViews();
        if (list.isEmpty()) {
            tvEmptyTimetable.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyTimetable.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        boolean isFaculty = new Prefs(requireContext()).isFaculty();
        for (ClassEntry e : list) {
            View card = inflater.inflate(R.layout.item_class_card, timetableList, false);
            try {
                card.findViewById(R.id.colorStripe).setBackgroundColor(Color.parseColor(e.colorHex));
            } catch (Exception ignored) {}
            ((TextView) card.findViewById(R.id.tvStartTime)).setText(TimeUtil.format12(e.startMin));
            ((TextView) card.findViewById(R.id.tvEndTime)).setText(TimeUtil.format12(e.endMin));
            ((TextView) card.findViewById(R.id.tvClassTitle)).setText(e.getDisplayTitle());

            TextView sectionTv = card.findViewById(R.id.tvClassSection);
            String subText = app.cloy.data.SubjectNamesPrefs.formatCardSubtitle(requireContext(), e, isFaculty);
            if (!subText.isEmpty()) {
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

            card.setOnClickListener(v -> {
                    final int origDay = e.dayOrder;
                    final int origStart = e.startMin;
                    final int origEnd = e.endMin;
                    final String origKey = e.getCourseKey();
                    final String origFac = e.faculty;
                    UiDialogs.showEditClassDialog(requireContext(), e, selectedDay,
                            updated -> {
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
                                render();
                            },
                            deleted -> {
                                db.deleteBlockMembersExcept(origDay, origStart, origEnd, origKey, origFac, -1L);
                                AlarmScheduler.rescheduleAll(requireContext());
                                CloyWidgetProvider.updateAll(requireContext());
                                render();
                            });
            });
            timetableList.addView(card);
        }
    }
}
