package app.cloy.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Built-in read-only 2nd Year Section & Venue lookup table (25S01..25S15 + 25-SHIP).
 * Student-extraction helper ONLY — never called in Faculty mode.
 *
 * Automatically fingerprints a 2nd-year student's exact section from their parsed
 * (dayOrder, startHour, courseCode) core slots when SIS shows placeholder rooms (0)/(1).
 * Never overrides real non-placeholder SIS rooms or user-uploaded Excel sheet rooms.
 */
public final class SecondYearVenueDb {

    public static final class SlotSpec {
        public final int dayOrder;
        public final int startHour;
        public final String courseCode;
        public final boolean isLab;
        public final String room;

        SlotSpec(int dayOrder, int startHour, String courseCode, boolean isLab, String room) {
            this.dayOrder = dayOrder;
            this.startHour = startHour;
            this.courseCode = courseCode;
            this.isLab = isLab;
            this.room = room;
        }
    }

    public static final class QuerySlot {
        public final int dayOrder;
        public final int startHour;
        public final String courseCode;

        public QuerySlot(int dayOrder, int startHour, String courseCode) {
            this.dayOrder = dayOrder;
            this.startHour = startHour;
            this.courseCode = courseCode;
        }
    }

    public static final class SectionMatch {
        public final String sectionName;
        public final int matchedSlots;
        public final int totalSectionSlots;
        public final int runnerUpMatched;

        public SectionMatch(String sectionName, int matchedSlots, int totalSectionSlots, int runnerUpMatched) {
            this.sectionName = sectionName;
            this.matchedSlots = matchedSlots;
            this.totalSectionSlots = totalSectionSlots;
            this.runnerUpMatched = runnerUpMatched;
        }
    }

    private static final Map<String, List<SlotSpec>> SECTIONS = new LinkedHashMap<>();

    static {
        add("25S01",
            new SlotSpec(1, 9, "CSE205", false, "11404"),
            new SlotSpec(1, 15, "CSE207", true, "8205"),
            new SlotSpec(1, 16, "CSE207", true, "8205"),
            new SlotSpec(2, 9, "CSE207", false, "11404"),
            new SlotSpec(2, 14, "CSE205", false, "11312"),
            new SlotSpec(2, 15, "CSE209", true, "TPO Lab"),
            new SlotSpec(2, 16, "CSE209", true, "TPO Lab"),
            new SlotSpec(3, 9, "CSE204", false, "11404"),
            new SlotSpec(4, 9, "CSE204", false, "11404"),
            new SlotSpec(4, 11, "CSE209", false, "11404"),
            new SlotSpec(4, 13, "CSE207", false, "11404"),
            new SlotSpec(4, 14, "CSE205", false, "11407"),
            new SlotSpec(4, 15, "CSE204", false, "11406"),
            new SlotSpec(4, 16, "CSE209", false, "11404"),
            new SlotSpec(5, 11, "CSE204", true, "DSP Lab 325"),
            new SlotSpec(5, 12, "CSE204", true, "DSP Lab 325"),
            new SlotSpec(5, 14, "CSE205", false, "11404"),
            new SlotSpec(5, 15, "CSE207", false, "11404"),
            new SlotSpec(5, 16, "CSE209", false, "11404")
        );
        add("25S02",
            new SlotSpec(1, 9, "CSE209", false, "11405"),
            new SlotSpec(1, 15, "CSE204", false, "11405"),
            new SlotSpec(1, 16, "CSE205", false, "11405"),
            new SlotSpec(2, 9, "CSE205", false, "11405"),
            new SlotSpec(2, 14, "CSE209", true, "DSP Lab 325"),
            new SlotSpec(2, 15, "CSE209", true, "DSP Lab 325"),
            new SlotSpec(2, 16, "CSE209", false, "11405"),
            new SlotSpec(3, 9, "CSE207", false, "11405"),
            new SlotSpec(3, 14, "CSE204", false, "11405"),
            new SlotSpec(4, 9, "CSE209", false, "11405"),
            new SlotSpec(4, 11, "CSE207", false, "11510"),
            new SlotSpec(4, 13, "CSE204", true, "TPO Lab"),
            new SlotSpec(4, 14, "CSE204", true, "TPO Lab"),
            new SlotSpec(4, 15, "CSE205", false, "11405"),
            new SlotSpec(4, 16, "CSE207", false, "11405"),
            new SlotSpec(5, 11, "CSE207", true, "11507"),
            new SlotSpec(5, 12, "CSE207", true, "11507"),
            new SlotSpec(5, 14, "CSE205", false, "11405"),
            new SlotSpec(5, 15, "CSE204", false, "11504")
        );
        add("25S03",
            new SlotSpec(1, 9, "CSE209", false, "11406"),
            new SlotSpec(1, 15, "CSE204", false, "11406"),
            new SlotSpec(1, 16, "CSE205", false, "11406"),
            new SlotSpec(2, 9, "CSE207", false, "11406"),
            new SlotSpec(2, 14, "CSE205", false, "11406"),
            new SlotSpec(2, 15, "CSE209", true, "8501-B & 8601-B"),
            new SlotSpec(2, 16, "CSE209", true, "8501-B & 8601-B"),
            new SlotSpec(3, 9, "CSE205", false, "11406"),
            new SlotSpec(3, 14, "CSE209", false, "11311"),
            new SlotSpec(4, 9, "CSE205", false, "11406"),
            new SlotSpec(4, 11, "CSE207", false, "11406"),
            new SlotSpec(4, 13, "CSE204", true, "DSP Lab 325"),
            new SlotSpec(4, 14, "CSE204", true, "DSP Lab 325"),
            new SlotSpec(4, 15, "CSE209", false, "11504"),
            new SlotSpec(4, 16, "CSE204", false, "11406"),
            new SlotSpec(5, 11, "CSE207", false, "11406"),
            new SlotSpec(5, 13, "CSE207", true, "11508"),
            new SlotSpec(5, 14, "CSE207", true, "11508"),
            new SlotSpec(5, 16, "CSE204", false, "11406")
        );
        add("25S04",
            new SlotSpec(1, 9, "CSE207", false, "11407"),
            new SlotSpec(1, 15, "CSE205", false, "11407"),
            new SlotSpec(1, 16, "CSE209", false, "11407"),
            new SlotSpec(2, 9, "CSE209", false, "11407"),
            new SlotSpec(2, 15, "CSE204", false, "11404"),
            new SlotSpec(2, 16, "CSE207", false, "11407"),
            new SlotSpec(3, 9, "CSE205", false, "11407"),
            new SlotSpec(3, 14, "CSE204", false, "11307"),
            new SlotSpec(4, 9, "CSE205", false, "11407"),
            new SlotSpec(4, 11, "CSE204", false, "11407"),
            new SlotSpec(4, 13, "CSE207", true, "5103"),
            new SlotSpec(4, 14, "CSE207", true, "5103"),
            new SlotSpec(4, 15, "CSE209", false, "11407"),
            new SlotSpec(4, 16, "CSE207", false, "11407"),
            new SlotSpec(5, 11, "CSE205", false, "11407"),
            new SlotSpec(5, 13, "CSE204", true, "CompBlk Ground Floor"),
            new SlotSpec(5, 14, "CSE204", true, "CompBlk Ground Floor"),
            new SlotSpec(5, 15, "CSE209", true, "11508"),
            new SlotSpec(5, 16, "CSE209", true, "11508")
        );
        add("25S05",
            new SlotSpec(1, 9, "CSE204", false, "11408"),
            new SlotSpec(1, 15, "CSE204", true, "11508"),
            new SlotSpec(1, 16, "CSE204", true, "11508"),
            new SlotSpec(2, 9, "CSE209", false, "11408"),
            new SlotSpec(2, 14, "CSE204", false, "11408"),
            new SlotSpec(2, 15, "CSE205", false, "11408"),
            new SlotSpec(2, 16, "CSE207", false, "11408"),
            new SlotSpec(3, 9, "CSE209", false, "11408"),
            new SlotSpec(3, 14, "CSE207", false, "11408"),
            new SlotSpec(4, 9, "CSE205", false, "11408"),
            new SlotSpec(4, 11, "CSE209", false, "11408"),
            new SlotSpec(4, 14, "CSE205", false, "11408"),
            new SlotSpec(4, 15, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(4, 16, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(5, 11, "CSE209", true, "8205"),
            new SlotSpec(5, 12, "CSE209", true, "8205"),
            new SlotSpec(5, 14, "CSE205", false, "11408"),
            new SlotSpec(5, 15, "CSE204", false, "11408"),
            new SlotSpec(5, 16, "CSE207", false, "11408")
        );
        add("25S06",
            new SlotSpec(1, 9, "CSE209", false, "11312"),
            new SlotSpec(1, 15, "CSE204", true, "TPO Lab"),
            new SlotSpec(1, 16, "CSE204", true, "TPO Lab"),
            new SlotSpec(2, 9, "CSE205", false, "11312"),
            new SlotSpec(2, 14, "CSE204", false, "11407"),
            new SlotSpec(2, 15, "CSE207", false, "11410"),
            new SlotSpec(2, 16, "CSE207", false, "11410"),
            new SlotSpec(3, 9, "CSE209", false, "11504"),
            new SlotSpec(3, 14, "CSE207", false, "11406"),
            new SlotSpec(4, 9, "CSE205", false, "11312"),
            new SlotSpec(4, 11, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(4, 12, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(4, 14, "CSE205", false, "11411"),
            new SlotSpec(4, 15, "CSE204", false, "11404"),
            new SlotSpec(4, 16, "CSE204", false, "11408"),
            new SlotSpec(5, 11, "CSE209", true, "CompBlk Ground Floor"),
            new SlotSpec(5, 12, "CSE209", true, "CompBlk Ground Floor"),
            new SlotSpec(5, 14, "CSE205", false, "11411"),
            new SlotSpec(5, 15, "CSE209", false, "11311")
        );
        add("25S07",
            new SlotSpec(1, 9, "CSE209", false, "11410"),
            new SlotSpec(1, 15, "CSE207", true, "11507"),
            new SlotSpec(1, 16, "CSE207", true, "11507"),
            new SlotSpec(2, 9, "CSE207", false, "11410"),
            new SlotSpec(2, 14, "CSE205", false, "11410"),
            new SlotSpec(2, 15, "CSE209", true, "CompBlk Ground Floor"),
            new SlotSpec(2, 16, "CSE209", true, "CompBlk Ground Floor"),
            new SlotSpec(3, 9, "CSE205", false, "11410"),
            new SlotSpec(3, 14, "CSE209", false, "11410"),
            new SlotSpec(4, 9, "CSE209", false, "11410"),
            new SlotSpec(4, 11, "CSE205", false, "11410"),
            new SlotSpec(4, 14, "CSE207", false, "11410"),
            new SlotSpec(4, 15, "CSE207", false, "11410"),
            new SlotSpec(4, 16, "CSE204", false, "11410"),
            new SlotSpec(5, 11, "CSE204", true, "11508"),
            new SlotSpec(5, 12, "CSE204", true, "11508"),
            new SlotSpec(5, 14, "CSE205", false, "11410"),
            new SlotSpec(5, 15, "CSE204", false, "11410"),
            new SlotSpec(5, 16, "CSE204", false, "11410")
        );
        add("25S08",
            new SlotSpec(1, 9, "CSE205", false, "11411"),
            new SlotSpec(1, 15, "CSE204", false, "11411"),
            new SlotSpec(1, 16, "CSE207", false, "11411"),
            new SlotSpec(2, 9, "CSE209", false, "11411"),
            new SlotSpec(2, 14, "CSE205", false, "11411"),
            new SlotSpec(2, 15, "CSE207", true, "8205"),
            new SlotSpec(2, 16, "CSE207", true, "8205"),
            new SlotSpec(3, 9, "CSE207", false, "11411"),
            new SlotSpec(3, 14, "CSE205", false, "11411"),
            new SlotSpec(4, 9, "CSE207", false, "11411"),
            new SlotSpec(4, 11, "CSE204", false, "11411"),
            new SlotSpec(4, 13, "CSE204", true, "CompBlk First Floor"),
            new SlotSpec(4, 14, "CSE204", true, "CompBlk First Floor"),
            new SlotSpec(4, 16, "CSE209", false, "11411"),
            new SlotSpec(5, 11, "CSE209", false, "11411"),
            new SlotSpec(5, 12, "CSE205", false, "11411"),
            new SlotSpec(5, 14, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(5, 15, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(5, 16, "CSE204", false, "11411")
        );
        add("25S09",
            new SlotSpec(1, 9, "CSE205", false, "11412"),
            new SlotSpec(1, 15, "CSE207", false, "11510"),
            new SlotSpec(2, 9, "CSE207", false, "11412"),
            new SlotSpec(2, 14, "CSE204", false, "11412"),
            new SlotSpec(2, 15, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(2, 16, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(3, 9, "CSE209", false, "11412"),
            new SlotSpec(3, 14, "CSE209", false, "11412"),
            new SlotSpec(4, 9, "CSE205", false, "11412"),
            new SlotSpec(4, 11, "CSE204", false, "11412"),
            new SlotSpec(4, 13, "CSE204", true, "11507"),
            new SlotSpec(4, 14, "CSE204", true, "11507"),
            new SlotSpec(4, 15, "CSE207", false, "11412"),
            new SlotSpec(4, 16, "CSE205", false, "11412"),
            new SlotSpec(5, 11, "CSE204", false, "11412"),
            new SlotSpec(5, 12, "CSE205", false, "11412"),
            new SlotSpec(5, 14, "CSE209", false, "11412"),
            new SlotSpec(5, 15, "CSE207", true, "11507"),
            new SlotSpec(5, 16, "CSE207", true, "11507")
        );
        add("25S10",
            new SlotSpec(1, 9, "CSE204", false, "11502"),
            new SlotSpec(1, 15, "CSE207", false, "11408"),
            new SlotSpec(1, 16, "CSE209", false, "11408"),
            new SlotSpec(2, 9, "CSE204", false, "11502"),
            new SlotSpec(2, 14, "CSE209", false, "11502"),
            new SlotSpec(2, 15, "CSE205", false, "11502"),
            new SlotSpec(2, 16, "CSE207", false, "11502"),
            new SlotSpec(3, 9, "CSE207", false, "11502"),
            new SlotSpec(3, 14, "CSE205", false, "11502"),
            new SlotSpec(4, 9, "CSE204", false, "11502"),
            new SlotSpec(4, 11, "CSE205", false, "11502"),
            new SlotSpec(4, 13, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(4, 14, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(4, 15, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(4, 16, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(5, 11, "CSE209", false, "11502"),
            new SlotSpec(5, 12, "CSE205", false, "11502"),
            new SlotSpec(5, 15, "CSE204", true, "8205"),
            new SlotSpec(5, 16, "CSE204", true, "8205")
        );
        add("25S11",
            new SlotSpec(1, 9, "CSE205", false, "11503"),
            new SlotSpec(1, 15, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(1, 16, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(2, 9, "CSE204", false, "11503"),
            new SlotSpec(2, 14, "CSE209", false, "11503"),
            new SlotSpec(2, 16, "CSE205", false, "11503"),
            new SlotSpec(3, 9, "CSE204", false, "11503"),
            new SlotSpec(3, 14, "CSE209", false, "11503"),
            new SlotSpec(4, 9, "CSE204", false, "11503"),
            new SlotSpec(4, 11, "CSE207", false, "11503"),
            new SlotSpec(4, 13, "CSE204", true, "8205"),
            new SlotSpec(4, 14, "CSE204", true, "8205"),
            new SlotSpec(4, 15, "CSE205", false, "11503"),
            new SlotSpec(4, 16, "CSE209", false, "11503"),
            new SlotSpec(5, 11, "CSE207", false, "11503"),
            new SlotSpec(5, 12, "CSE205", false, "11503"),
            new SlotSpec(5, 14, "CSE207", false, "11503"),
            new SlotSpec(5, 15, "CSE209", true, "CompBlk Ground Floor"),
            new SlotSpec(5, 16, "CSE209", true, "CompBlk Ground Floor")
        );
        add("25S12",
            new SlotSpec(1, 9, "CSE205", false, "11504"),
            new SlotSpec(1, 15, "CSE209", true, "DSP Lab 325"),
            new SlotSpec(1, 16, "CSE209", true, "DSP Lab 325"),
            new SlotSpec(2, 9, "CSE207", false, "11504"),
            new SlotSpec(2, 14, "CSE204", false, "11504"),
            new SlotSpec(2, 15, "CSE209", false, "11504"),
            new SlotSpec(2, 16, "CSE205", false, "11504"),
            new SlotSpec(3, 14, "CSE204", false, "11504"),
            new SlotSpec(4, 9, "CSE205", false, "11504"),
            new SlotSpec(4, 11, "CSE207", false, "11504"),
            new SlotSpec(4, 13, "CSE209", false, "11504"),
            new SlotSpec(4, 14, "CSE205", false, "11504"),
            new SlotSpec(4, 15, "CSE204", true, "8205"),
            new SlotSpec(4, 16, "CSE204", true, "8205"),
            new SlotSpec(5, 11, "CSE207", false, "11504"),
            new SlotSpec(5, 12, "CSE204", false, "11504"),
            new SlotSpec(5, 14, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(5, 15, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(5, 16, "CSE209", false, "11504")
        );
        add("25S13",
            new SlotSpec(1, 9, "CSE205", false, "11510"),
            new SlotSpec(1, 15, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(1, 16, "CSE209", true, "CompBlk First Floor"),
            new SlotSpec(2, 9, "CSE204", false, "11510"),
            new SlotSpec(2, 14, "CSE207", false, "11510"),
            new SlotSpec(2, 15, "CSE205", false, "11510"),
            new SlotSpec(2, 16, "CSE207", false, "11510"),
            new SlotSpec(3, 9, "CSE209", false, "11510"),
            new SlotSpec(3, 14, "CSE204", false, "11510"),
            new SlotSpec(4, 9, "CSE209", false, "11510"),
            new SlotSpec(4, 11, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(4, 12, "CSE207", true, "CompBlk Ground Floor"),
            new SlotSpec(4, 14, "CSE205", false, "11510"),
            new SlotSpec(4, 15, "CSE204", true, "TPO Lab"),
            new SlotSpec(4, 16, "CSE204", true, "TPO Lab"),
            new SlotSpec(5, 12, "CSE205", false, "11510"),
            new SlotSpec(5, 14, "CSE209", false, "11510"),
            new SlotSpec(5, 15, "CSE207", false, "11510"),
            new SlotSpec(5, 16, "CSE204", false, "11503")
        );
        add("25-SHIP",
            new SlotSpec(1, 9, "CSE204", false, "11311"),
            new SlotSpec(1, 15, "CSE209", false, "11502"),
            new SlotSpec(1, 16, "CSE207-S", false, "11404"),
            new SlotSpec(2, 9, "CSE110", false, "5103"),
            new SlotSpec(2, 10, "CSE110", false, "5103"),
            new SlotSpec(2, 11, "CSE204", false, "11410"),
            new SlotSpec(2, 12, "CSE209", false, "11502"),
            new SlotSpec(2, 14, "CSE207-S", false, "11405"),
            new SlotSpec(2, 15, "CSE110", false, "11406"),
            new SlotSpec(3, 9, "CSE110", false, "8601-B"),
            new SlotSpec(3, 11, "CSE209", false, "11502"),
            new SlotSpec(3, 12, "ADS228", false, "11411"),
            new SlotSpec(3, 14, "CSE204", false, "11507"),
            new SlotSpec(3, 15, "CSE204", true, "8601-B"),
            new SlotSpec(3, 16, "CSE204", true, "8601-B"),
            new SlotSpec(4, 9, "ADS228", false, "11302"),
            new SlotSpec(4, 10, "CSE207-S", false, "11404"),
            new SlotSpec(4, 14, "CSE110", false, "11311"),
            new SlotSpec(4, 15, "CSE209", true, "8601-B"),
            new SlotSpec(4, 16, "CSE209", true, "8601-B"),
            new SlotSpec(5, 10, "ADS228", false, "11507"),
            new SlotSpec(5, 14, "CSE207-S", true, "8501-B"),
            new SlotSpec(5, 15, "CSE207-S", true, "8501-B")
        );
        add("25S14",
            new SlotSpec(1, 10, "ADS206", false, "11311"),
            new SlotSpec(1, 15, "ADS202", false, "11312"),
            new SlotSpec(1, 16, "ADS201", false, "11312"),
            new SlotSpec(2, 9, "ADS206", false, "11311"),
            new SlotSpec(2, 14, "CSE205", false, "11404"),
            new SlotSpec(3, 9, "CSE207", false, "11312"),
            new SlotSpec(3, 10, "ADS206", false, "11311"),
            new SlotSpec(3, 14, "CSE207", false, "11312"),
            new SlotSpec(3, 15, "CSE205", false, "11312"),
            new SlotSpec(3, 16, "ADS202", false, "11312"),
            new SlotSpec(4, 9, "ADS206", false, "11311"),
            new SlotSpec(4, 10, "CSE207", false, "11510"),
            new SlotSpec(4, 11, "ADS202", false, "11312"),
            new SlotSpec(4, 13, "CSE207", true, "11508"),
            new SlotSpec(4, 14, "CSE207", true, "11508"),
            new SlotSpec(4, 15, "CSE205", false, "11312"),
            new SlotSpec(4, 16, "ADS201", false, "11312"),
            new SlotSpec(5, 9, "ADS202", true, "8205"),
            new SlotSpec(5, 10, "ADS202", true, "8205"),
            new SlotSpec(5, 11, "ADS201", false, "11312"),
            new SlotSpec(5, 12, "CSE205", false, "11312"),
            new SlotSpec(5, 14, "ADS201", true, "TPO Lab"),
            new SlotSpec(5, 15, "ADS201", true, "TPO Lab")
        );
        add("25S15",
            new SlotSpec(1, 15, "CSE205", false, "11311"),
            new SlotSpec(1, 16, "CSE207", false, "11311"),
            new SlotSpec(2, 10, "CSE207", false, "11504"),
            new SlotSpec(2, 14, "ADS202", false, "11311"),
            new SlotSpec(2, 15, "ADS201", false, "11311"),
            new SlotSpec(2, 16, "ADS202", false, "11312"),
            new SlotSpec(3, 9, "ADS206", false, "11311"),
            new SlotSpec(3, 10, "ADS206", false, "11410"),
            new SlotSpec(3, 14, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(3, 15, "CSE207", true, "DSP Lab 325"),
            new SlotSpec(3, 16, "ADS201", false, "11311"),
            new SlotSpec(4, 10, "CSE205", false, "11311"),
            new SlotSpec(4, 11, "ADS201", false, "11311"),
            new SlotSpec(4, 13, "CSE205", false, "11311"),
            new SlotSpec(4, 14, "ADS201", true, "8501-B"),
            new SlotSpec(4, 15, "ADS201", true, "8501-B"),
            new SlotSpec(4, 16, "ADS202", false, "11311"),
            new SlotSpec(5, 9, "CSE207", false, "11311"),
            new SlotSpec(5, 10, "ADS206", false, "11503"),
            new SlotSpec(5, 11, "ADS202", true, "8601-B"),
            new SlotSpec(5, 12, "ADS202", true, "8601-B"),
            new SlotSpec(5, 14, "CSE205", false, "11311"),
            new SlotSpec(5, 15, "ADS206", false, "11503")
        );
    }

    private SecondYearVenueDb() {}

    private static void add(String name, SlotSpec... specs) {
        List<SlotSpec> list = new ArrayList<>(specs.length);
        Collections.addAll(list, specs);
        SECTIONS.put(name, list);
    }

    static String baseCode(String raw) {
        if (raw == null) return "";
        String c = raw.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "");
        // Normalize CSE207S -> CSE207 when matching SIS codes against Excel 25-SHIP
        if (c.matches("^[A-Z]{2,5}\\d{3}S$")) {
            return c.substring(0, c.length() - 1);
        }
        return c;
    }

    /**
     * Matches a student's parsed SIS slots against all 16 2nd-year sections.
     * Returns null if confidence is too low (e.g., 1st/3rd/4th year or unrelated dept).
     */
    public static SectionMatch matchSection(List<QuerySlot> studentSlots) {
        if (studentSlots == null || studentSlots.isEmpty()) return null;
        Set<String> exactKeys = new HashSet<>();
        Set<String> studentCodes = new HashSet<>();
        for (QuerySlot q : studentSlots) {
            String bc = baseCode(q.courseCode);
            if (bc.isEmpty()) continue;
            exactKeys.add(q.dayOrder + "_" + q.startHour + "_" + bc);
            studentCodes.add(bc);
        }
        if (exactKeys.size() < 6) return null;

        String bestName = null;
        int bestHits = 0;
        int bestTotal = 0;
        int runnerUp = 0;
        double bestScore = 0.0;

        for (Map.Entry<String, List<SlotSpec>> entry : SECTIONS.entrySet()) {
            List<SlotSpec> specs = entry.getValue();
            int hits = 0;
            int secCourseOverlap = 0;
            Set<String> secCodes = new HashSet<>();
            for (SlotSpec sp : specs) {
                String bc = baseCode(sp.courseCode);
                secCodes.add(bc);
                if (exactKeys.contains(sp.dayOrder + "_" + sp.startHour + "_" + bc)) {
                    hits++;
                }
            }
            for (String sc : secCodes) {
                if (studentCodes.contains(sc)) secCourseOverlap++;
            }
            // Require student to take nearly all of this section's core courses
            if (secCourseOverlap < Math.max(3, secCodes.size() - 1)) continue;
            double score = hits / (double) specs.size();
            if (hits > bestHits || (hits == bestHits && score > bestScore)) {
                runnerUp = bestHits;
                bestHits = hits;
                bestTotal = specs.size();
                bestName = entry.getKey();
                bestScore = score;
            } else if (hits > runnerUp) {
                runnerUp = hits;
            }
        }

        if (bestName == null) return null;
        // Strong confidence threshold: >= 65% of section core slots, >= 10 hits, clear margin >= 3 over runner-up
        if (bestHits < 10 || bestScore < 0.65 || (bestHits - runnerUp) < 3) {
            return null;
        }
        return new SectionMatch(bestName, bestHits, bestTotal, runnerUp);
    }

    /** Returns exact (dayOrder, startHour, code) room, or safe theory/lab fallback for a moved slot in the matched section. */
    public static String lookupRoom(SectionMatch match, int dayOrder, int startHour, String courseCode, boolean isMultiHourBlock) {
        if (match == null) return "";
        List<SlotSpec> specs = SECTIONS.get(match.sectionName);
        if (specs == null) return "";
        String targetCode = baseCode(courseCode);
        if (targetCode.isEmpty()) return "";

        // 1) Exact (day, hour, courseCode) match — captures distinct lab vs theory & one-off room swaps
        for (SlotSpec sp : specs) {
            if (sp.dayOrder == dayOrder && sp.startHour == startHour && baseCode(sp.courseCode).equals(targetCode)) {
                return sp.room;
            }
        }

        // 2) Safe fallback when a single slot shifted slightly between Excel and live SIS (e.g. 25S11 Tue CSE209)
        Map<String, Integer> freq = new LinkedHashMap<>();
        for (SlotSpec sp : specs) {
            if (baseCode(sp.courseCode).equals(targetCode) && sp.isLab == isMultiHourBlock && !sp.room.isEmpty()) {
                freq.put(sp.room, freq.getOrDefault(sp.room, 0) + 1);
            }
        }
        if (freq.isEmpty()) {
            for (SlotSpec sp : specs) {
                if (baseCode(sp.courseCode).equals(targetCode) && !sp.room.isEmpty()) {
                    freq.put(sp.room, freq.getOrDefault(sp.room, 0) + 1);
                }
            }
        }
        String bestRoom = "";
        int bestCount = 0;
        for (Map.Entry<String, Integer> e : freq.entrySet()) {
            if (e.getValue() > bestCount) {
                bestCount = e.getValue();
                bestRoom = e.getKey();
            }
        }
        return bestRoom;
    }

    /** Returns whether a matched section marks the given (day, hour, course) as a LAB period. */
    public static boolean isLabSlot(SectionMatch match, int dayOrder, int startHour, String courseCode) {
        if (match == null) return false;
        List<SlotSpec> specs = SECTIONS.get(match.sectionName);
        if (specs == null) return false;
        String targetCode = baseCode(courseCode);
        for (SlotSpec sp : specs) {
            if (sp.dayOrder == dayOrder && sp.startHour == startHour && baseCode(sp.courseCode).equals(targetCode)) {
                return sp.isLab;
            }
        }
        return false;
    }
}
