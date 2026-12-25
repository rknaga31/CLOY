package app.cloy.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.cloy.R;
import app.cloy.data.VenueRegistry;

public class ManageVenuesActivity extends AppCompatActivity {
    private VenueRegistry registry;
    private final List<String> filtered = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private EditText etFilter;
    private TextView tvCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_venues);

        registry = VenueRegistry.get(this);
        etFilter = findViewById(R.id.etFilterVenues);
        tvCount = findViewById(R.id.tvVenueCount);
        ListView lv = findViewById(R.id.lvManageVenues);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, filtered);
        lv.setAdapter(adapter);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddVenue).setOnClickListener(v -> showAddVenueDialog());
        findViewById(R.id.btnResetVenues).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                        .setTitle("Reset to Default 52 Venues?")
                        .setMessage("Restores the official 52-venue allowlist and aliases. Custom added venues will be removed from the allowlist.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Reset", (d, w) -> {
                            registry.resetToDefaults();
                            refresh();
                            Toast.makeText(this, "Reset to default 52 venues", Toast.LENGTH_SHORT).show();
                        })
                        .show());

        etFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        lv.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos >= 0 && pos < filtered.size()) {
                showVenueActionsDialog(filtered.get(pos));
            }
        });

        refresh();
    }

    private void refresh() {
        tvCount.setText(String.valueOf(registry.getActiveCount()));
        applyFilter();
    }

    private void applyFilter() {
        String q = etFilter.getText().toString().trim().toLowerCase(Locale.US);
        filtered.clear();
        for (String v : registry.getActiveVenues()) {
            if (q.isEmpty() || v.toLowerCase(Locale.US).contains(q)) {
                filtered.add(v);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void showAddVenueDialog() {
        EditText input = new EditText(this);
        input.setHint("e.g. 8502-A or Seminar Hall 2");
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        int p = UiDialogs.dp(this, 12);
        input.setPadding(p, p, p, p);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(UiDialogs.dp(this, 20), UiDialogs.dp(this, 10), UiDialogs.dp(this, 20), UiDialogs.dp(this, 4));
        box.addView(input);

        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Add Venue")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (registry.addVenue(name)) {
                        refresh();
                        Toast.makeText(this, "Added " + name, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Invalid or duplicate venue", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showVenueActionsDialog(String venue) {
        String[] actions = {"Rename", "Remove"};
        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle(venue)
                .setItems(actions, (d, which) -> {
                    if (which == 0) showRenameDialog(venue);
                    else showRemoveConfirm(venue);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRenameDialog(String oldName) {
        EditText input = new EditText(this);
        input.setText(oldName);
        input.setSelection(oldName.length());
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        int p = UiDialogs.dp(this, 12);
        input.setPadding(p, p, p, p);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(UiDialogs.dp(this, 20), UiDialogs.dp(this, 10), UiDialogs.dp(this, 20), UiDialogs.dp(this, 4));
        box.addView(input);

        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Rename Venue")
                .setMessage("Also updates any saved classes currently assigned to " + oldName + ".")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (registry.renameVenue(oldName, newName)) {
                        refresh();
                        Toast.makeText(this, "Renamed to " + newName, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Invalid or duplicate name", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showRemoveConfirm(String venue) {
        new MaterialAlertDialogBuilder(this, R.style.Theme_CLOY_Dialog)
                .setTitle("Remove " + venue + "?")
                .setMessage("This venue will no longer be allowed in future scans or allocations.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (d, w) -> {
                    if (registry.removeVenue(venue)) {
                        refresh();
                        Toast.makeText(this, "Removed " + venue, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }
}
