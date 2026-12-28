package com.pixelspark.freebuds;

/**
 * Fires once per component when it drops below 20%, re-arms after it
 * recovers above 25% or starts charging. Pure logic, unit-testable.
 */
public final class LowBatteryTracker {
    public static final int LOW = 20;
    public static final int REARM = 25;
    private final boolean[] alerted = new boolean[3]; // left, right, case

    /** Returns bitmask of components to alert now (1=left, 2=right, 4=case). */
    public int check(int left, int right, int caseLevel, boolean charging) {
        int[] levels = {left, right, caseLevel};
        int mask = 0;
        for (int i = 0; i < 3; i++) {
            int v = levels[i];
            if (v < 0 || v > 100) continue;
            if (charging || v > REARM) { alerted[i] = false; continue; }
            if (v < LOW && !alerted[i]) { alerted[i] = true; mask |= (1 << i); }
        }
        return mask;
    }
}
