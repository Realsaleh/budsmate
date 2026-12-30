package com.pixelspark.freebuds;

/** Dotted version comparison for the GitHub update check. Pure logic. */
public final class VersionCompare {
    private VersionCompare() {}

    public static int compare(String a, String b) {
        int[] pa = parse(a), pb = parse(b);
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int va = i < pa.length ? pa[i] : 0;
            int vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return va < vb ? -1 : 1;
        }
        return 0;
    }

    public static boolean isNewer(String candidate, String current) {
        if (candidate == null) return false;
        int c = compare(candidate, current);
        if (c != 0) return c > 0;
        // Same core version: a pre-release (2.6.1-beta) is not newer
        // than the release, and the release is newer than a pre-release.
        return isPrerelease(current) && !isPrerelease(candidate);
    }

    private static boolean isPrerelease(String v) {
        if (v == null) return false;
        String s = v.trim();
        int dash = s.indexOf('-');
        return dash >= 0 && dash < s.length() - 1;
    }

    private static int[] parse(String v) {
        if (v == null) return new int[0];
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String digits = parts[i].replaceAll("[^0-9]", "");
            if (digits.length() > 9) digits = digits.substring(0, 9);
            try { out[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits); }
            catch (Exception e) { out[i] = 0; }
        }
        return out;
    }
}
