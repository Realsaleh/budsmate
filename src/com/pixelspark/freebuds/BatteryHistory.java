package com.pixelspark.freebuds;

import java.util.ArrayList;
import java.util.List;

/** Battery sample history: pure logic, persisted as a compact string. */
public final class BatteryHistory {
    public static final int MAX_SAMPLES = 288; // ~24h at 5-minute spacing
    public static final long MIN_INTERVAL_MS = 5 * 60 * 1000L;

    public static final class Sample {
        public final long time; public final int left, right, caseLevel;
        public Sample(long t, int l, int r, int c) { time = t; left = l; right = r; caseLevel = c; }
    }

    private BatteryHistory() {}

    /** Append if enough time passed or a level changed; trims to MAX_SAMPLES. */
    public static List<Sample> add(List<Sample> in, Sample s) {
        List<Sample> out = new ArrayList<Sample>(in);
        if (!out.isEmpty()) {
            Sample last = out.get(out.size() - 1);
            boolean changed = last.left != s.left || last.right != s.right
                    || last.caseLevel != s.caseLevel;
            if (!changed && s.time - last.time < MIN_INTERVAL_MS) return out;
            if (changed && s.time - last.time < 30000L) {
                out.set(out.size() - 1, s);
                return out;
            }
        }
        out.add(s);
        while (out.size() > MAX_SAMPLES) out.remove(0);
        return out;
    }

    public static String encode(List<Sample> samples) {
        StringBuilder sb = new StringBuilder();
        for (Sample s : samples) {
            if (sb.length() > 0) sb.append(';');
            sb.append(s.time).append(',').append(s.left).append(',')
              .append(s.right).append(',').append(s.caseLevel);
        }
        return sb.toString();
    }

    public static List<Sample> decode(String raw) {
        List<Sample> out = new ArrayList<Sample>();
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(";")) {
            String[] f = part.split(",");
            if (f.length != 4) continue;
            try {
                long t = Long.parseLong(f[0]);
                int l = Integer.parseInt(f[1]);
                int r = Integer.parseInt(f[2]);
                int c = Integer.parseInt(f[3]);
                if (t <= 0 || !valid(l) || !valid(r) || !valid(c)) continue;
                out.add(new Sample(t, l, r, c));
            } catch (NumberFormatException ignored) {}
        }
        while (out.size() > MAX_SAMPLES) out.remove(0);
        return out;
    }

    private static boolean valid(int v) { return v >= -1 && v <= 100; }
}
