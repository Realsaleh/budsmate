package com.pixelspark.freebuds;

import java.util.ArrayList;
import java.util.List;

/**
 * Locally stored, named custom-EQ presets (pure logic, unit-tested).
 *
 * Presets live only in the app's private preferences as
 * "name|band,band,..." lines (10 bands). Applying one sends the bands
 * to the earbuds through the existing custom-EQ command; nothing is
 * uploaded anywhere. Names are sanitised and capped so they cannot
 * break the storage format or spoof the UI.
 */
public final class CustomEqPresets {
    private CustomEqPresets() {}

    public static final int BAND_COUNT = 10;
    public static final int MAX_PRESETS = 20;
    public static final int MAX_NAME_CHARS = 24;

    public static final class Preset {
        public final String name;
        public final int[] bands;

        public Preset(String name, int[] bands) {
            this.name = name;
            this.bands = bands;
        }
    }

    /** Clean a user-entered preset name; "" if nothing usable remains. */
    public static String sanitizeName(String name) {
        String clean = Privacy.sanitizeText(name, MAX_NAME_CHARS)
                .replace('|', ' ').replace(',', ' ').trim();
        return clean;
    }

    public static int[] clampBands(int[] bands) {
        int[] out = new int[BAND_COUNT];
        if (bands != null) {
            for (int i = 0; i < Math.min(BAND_COUNT, bands.length); i++) {
                out[i] = Math.max(-60, Math.min(60, bands[i]));
            }
        }
        return out;
    }

    public static String encode(List<Preset> presets) {
        StringBuilder sb = new StringBuilder();
        if (presets != null) {
            for (Preset p : presets) {
                String name = sanitizeName(p.name);
                if (name.isEmpty()) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(name).append('|');
                int[] bands = clampBands(p.bands);
                for (int i = 0; i < BAND_COUNT; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(bands[i]);
                }
            }
        }
        return sb.toString();
    }

    /** Tolerant decode: malformed lines are skipped, never fatal. */
    public static List<Preset> decode(String stored) {
        List<Preset> out = new ArrayList<Preset>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            if (out.size() >= MAX_PRESETS) break;
            int sep = line.indexOf('|');
            if (sep <= 0) continue;
            String name = sanitizeName(line.substring(0, sep));
            if (name.isEmpty()) continue;
            String[] parts = line.substring(sep + 1).split(",");
            if (parts.length != BAND_COUNT) continue;
            int[] bands = new int[BAND_COUNT];
            boolean ok = true;
            for (int i = 0; i < BAND_COUNT; i++) {
                try {
                    bands[i] = Integer.parseInt(parts[i].trim());
                } catch (NumberFormatException e) {
                    ok = false;
                    break;
                }
            }
            if (ok) out.add(new Preset(name, clampBands(bands)));
        }
        return out;
    }

    /** Add or replace (same name, case-insensitive); returns new list. */
    public static List<Preset> upsert(List<Preset> presets, Preset preset) {
        List<Preset> out = new ArrayList<Preset>();
        String name = sanitizeName(preset.name);
        if (presets != null) {
            for (Preset p : presets) {
                if (!p.name.equalsIgnoreCase(name)) out.add(p);
            }
        }
        if (!name.isEmpty() && out.size() < MAX_PRESETS) {
            out.add(new Preset(name, clampBands(preset.bands)));
        }
        return out;
    }

    public static List<Preset> remove(List<Preset> presets, String name) {
        List<Preset> out = new ArrayList<Preset>();
        if (presets != null) {
            for (Preset p : presets) {
                if (!p.name.equalsIgnoreCase(name)) out.add(p);
            }
        }
        return out;
    }
}
