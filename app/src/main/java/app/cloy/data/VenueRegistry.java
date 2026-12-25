package app.cloy.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 100% offline Closed-Set Venue Registry & Allocation Guardrail.
 * Seeded from assets/venues_allowlist.json (52 canonical venues + aliases + rules).
 * Persisted locally in SharedPreferences so user edits survive restarts with zero DB migration risk.
 *
 * STRICT INVARIANT:
 *  resolveCanonical(...) NEVER invents or returns a venue outside the active allowlist.
 */
public final class VenueRegistry {
    private static final String ASSET_FILE = "venues_allowlist.json";
    private static final String PREF_NAME = "cloy_venue_registry";
    private static final String KEY_ACTIVE_VENUES = "active_venues_json";
    private static final String KEY_ALIASES = "aliases_json";
    private static final String KEY_FALLBACK_MSG = "fallback_msg";

    private static VenueRegistry instance;

    private final Context appCtx;
    private final SharedPreferences sp;
    private final List<String> activeVenues = new ArrayList<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private String fallbackMessage = "Venue not found in the official 52-venue timetable.";

    public static synchronized VenueRegistry get(Context ctx) {
        if (instance == null) {
            instance = new VenueRegistry(ctx.getApplicationContext());
        }
        return instance;
    }

    private VenueRegistry(Context appCtx) {
        this.appCtx = appCtx;
        this.sp = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        loadOrSeed();
    }

    private void loadOrSeed() {
        String savedVenues = sp.getString(KEY_ACTIVE_VENUES, null);
        if (savedVenues == null) {
            resetToDefaults();
            return;
        }
        try {
            activeVenues.clear();
            JSONArray arr = new JSONArray(savedVenues);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) activeVenues.add(v);
            }
            aliases.clear();
            String savedAliases = sp.getString(KEY_ALIASES, "{}");
            JSONObject obj = new JSONObject(savedAliases);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                aliases.put(k.toLowerCase(Locale.US).trim(), obj.optString(k, "").trim());
            }
            fallbackMessage = sp.getString(KEY_FALLBACK_MSG, fallbackMessage);
        } catch (Exception e) {
            resetToDefaults();
        }
    }

    public synchronized void resetToDefaults() {
        try (InputStream is = appCtx.getAssets().open(ASSET_FILE);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');

            JSONObject root = new JSONObject(sb.toString());
            activeVenues.clear();
            Set<String> seen = new LinkedHashSet<>();
            JSONArray arr = root.getJSONArray("canonical_venues");
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty() && seen.add(v)) activeVenues.add(v);
            }

            aliases.clear();
            if (root.has("aliases")) {
                JSONObject aObj = root.getJSONObject("aliases");
                Iterator<String> keys = aObj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    aliases.put(k.toLowerCase(Locale.US).trim(), aObj.optString(k, "").trim());
                }
            }

            if (root.has("rules")) {
                JSONObject rObj = root.getJSONObject("rules");
                fallbackMessage = rObj.optString("fallback_message",
                        "Venue not found in the official 52-venue timetable.");
            }
            persist();
        } catch (Exception ignored) {}
    }

    private void persist() {
        JSONArray arr = new JSONArray();
        for (String v : activeVenues) arr.put(v);
        JSONObject aObj = new JSONObject();
        try {
            for (Map.Entry<String, String> e : aliases.entrySet()) {
                aObj.put(e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {}
        sp.edit()
                .putString(KEY_ACTIVE_VENUES, arr.toString())
                .putString(KEY_ALIASES, aObj.toString())
                .putString(KEY_FALLBACK_MSG, fallbackMessage)
                .apply();
    }

    public synchronized List<String> getActiveVenues() {
        return new ArrayList<>(activeVenues);
    }

    public synchronized int getActiveCount() {
        return activeVenues.size();
    }

    public synchronized String getFallbackMessage() {
        return fallbackMessage;
    }

    public synchronized boolean isAllowed(String venue) {
        if (venue == null) return false;
        String clean = venue.trim();
        for (String v : activeVenues) {
            if (v.equalsIgnoreCase(clean)) return true;
        }
        return false;
    }

    /**
     * Resolves any OCR / user raw venue string strictly to an ACTIVE canonical venue.
     * Returns "" if the venue does NOT match any active allowlist entry (ZERO hallucination).
     */
    public synchronized String resolveCanonical(String raw) {
        if (raw == null) return "";
        String cleaned = ClassEntry.normalizeRoom(raw);
        if (cleaned.isEmpty()) return "";
        String low = cleaned.toLowerCase(Locale.US).replaceAll("\\s+", " ").trim();

        // 1) Exact case-insensitive match against active canonical list
        for (String canon : activeVenues) {
            if (canon.equalsIgnoreCase(cleaned)) return canon;
        }

        // 2) Exact alias match (ONLY if target is still active in allowlist!)
        String aliasTarget = aliases.get(low);
        if (aliasTarget != null && isAllowed(aliasTarget)) {
            return findExactCase(aliasTarget);
        }

        // 3) Compact alphanumeric normalization against active canonical venues & aliases
        //    Handles OCR formatting like "8501A" -> "8501-A", "8501 A" -> "8501-A", "8205A" -> "8205 / 8205-A",
        //    "venue: 8609" -> "8609", "dsp325" -> "DSP Lab 325" — strictly ONLY returning an ACTIVE venue!
        String stripPrefix = low.replaceFirst("^venue\\s*:\\s*", "").trim();
        String compact = compactKey(stripPrefix);
        if (compact.isEmpty()) return "";

        // 3a) Check compact alias keys first
        for (Map.Entry<String, String> e : aliases.entrySet()) {
            if (compactKey(e.getKey()).equals(compact) && isAllowed(e.getValue())) {
                return findExactCase(e.getValue());
            }
        }

        // 3b) Check compact canonical venues (and slash-separated parts like "8205 / 8205-A", "11507 / 11509")
        for (String canon : activeVenues) {
            if (compactKey(canon).equals(compact)) return canon;
            if (canon.contains("/")) {
                for (String part : canon.split("/")) {
                    if (compactKey(part).equals(compact)) return canon;
                }
            }
        }

        // 4) Strict fallback: NEVER return an unapproved string!
        return "";
    }

    private String findExactCase(String target) {
        for (String v : activeVenues) {
            if (v.equalsIgnoreCase(target)) return v;
        }
        return target;
    }

    private static String compactKey(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    // ---- Explicit User Registry Editing ----

    public synchronized boolean addVenue(String name) {
        String clean = ClassEntry.normalizeRoom(name);
        if (clean.isEmpty()) return false;
        if (isAllowed(clean)) return false;
        activeVenues.add(clean);
        Collections.sort(activeVenues, String::compareToIgnoreCase);
        persist();
        return true;
    }

    public synchronized boolean renameVenue(String oldName, String newName) {
        String cleanNew = ClassEntry.normalizeRoom(newName);
        if (cleanNew.isEmpty()) return false;
        int idx = -1;
        for (int i = 0; i < activeVenues.size(); i++) {
            if (activeVenues.get(i).equalsIgnoreCase(oldName)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return false;
        String exactOld = activeVenues.get(idx);
        // Prevent renaming onto another existing venue
        for (int i = 0; i < activeVenues.size(); i++) {
            if (i != idx && activeVenues.get(i).equalsIgnoreCase(cleanNew)) return false;
        }

        activeVenues.set(idx, cleanNew);
        // Update alias targets pointing to the renamed venue
        for (Map.Entry<String, String> e : aliases.entrySet()) {
            if (e.getValue().equalsIgnoreCase(exactOld)) {
                e.setValue(cleanNew);
            }
        }
        persist();

        // Update any already-saved classes in SQLite referencing oldName
        CloyDbHelper db = CloyDbHelper.get(appCtx);
        for (ClassEntry c : db.getAllClasses()) {
            if (c.room.equalsIgnoreCase(exactOld)) {
                c.room = cleanNew;
                db.updateClass(c);
            }
        }
        return true;
    }

    public synchronized boolean removeVenue(String name) {
        for (int i = 0; i < activeVenues.size(); i++) {
            if (activeVenues.get(i).equalsIgnoreCase(name)) {
                activeVenues.remove(i);
                persist();
                return true;
            }
        }
        return false;
    }

    // ---- Time-slot clash detection (for explicit manual override warnings) ----

    public List<ClassEntry> findClashes(List<ClassEntry> existingSlots,
                                        int dayOrder, int startMin, int endMin,
                                        String venue, long excludeId) {
        List<ClassEntry> clashes = new ArrayList<>();
        if (venue == null || venue.trim().isEmpty()) return clashes;
        String target = resolveCanonical(venue);
        if (target.isEmpty()) target = venue.trim();

        for (ClassEntry c : existingSlots) {
            if (excludeId > 0 && c.id == excludeId) continue;
            if (c.dayOrder != dayOrder) continue;
            if (c.room == null || c.room.trim().isEmpty()) continue;

            String slotVenue = resolveCanonical(c.room);
            if (slotVenue.isEmpty()) slotVenue = c.room.trim();
            if (!slotVenue.equalsIgnoreCase(target)) continue;

            // Check strict time overlap: [startMin, endMin) intersects [c.startMin, c.endMin)
            if (startMin < c.endMin && endMin > c.startMin) {
                clashes.add(c);
            }
        }
        return clashes;
    }
}
