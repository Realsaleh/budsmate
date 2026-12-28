package com.pixelspark.freebuds;

import java.util.Locale;

/**
 * Model auto-detection (from Bluetooth name, refined by the info response)
 * and per-model feature gating.
 *
 * Feature sets follow the OpenFreebuds per-model drivers (protocol facts;
 * independent implementation). Only the FreeBuds SE 2 is verified on real
 * hardware by us; every other model is marked untested in the UI, but its
 * documented features are shown and attempted, the device simply ignores
 * commands it does not support.
 */
public final class ModelSupport {
    private ModelSupport() {}

    public enum Model {
        SE2, SE, SE3, SE4_ANC,
        PRO, PRO2, PRO3, PRO4, PRO5,
        BUDS3, BUDS4, BUDS4I, BUDS5, BUDS5I, BUDS6, BUDS6I, BUDS7, BUDS7I,
        STUDIO, FREECLIP, FREECLIP2, LACE_PRO, LACE_PRO2,
        HONOR_EARBUDS2,
        UNKNOWN_FREEBUDS, UNKNOWN
    }

    /** Immutable feature flags for one model. */
    public static final class Features {
        public boolean anc;
        public boolean ancLevels;
        public boolean dynamicAnc;
        public boolean voiceBoost;
        public boolean eqPresets;
        public boolean eqCustom;
        public boolean doubleTap;
        public boolean tripleTap;
        public boolean longTap;
        public boolean swipe;
        public boolean pinch;
        public boolean wearDetection;
        public boolean dualConnect;
        public boolean lowLatency;
        public boolean soundQuality;
        public boolean spatialAudio;
        public boolean findEarbuds;
        public boolean inEarStatus;
        public boolean voiceLanguage;
        public boolean twsBattery = true;
        public boolean tested;
    }

    private static String norm(String name) {
        if (name == null) return "";
        return name.toLowerCase(Locale.US)
                .replace("-", " ").replace("_", " ")
                .replaceAll("\\s+", " ").trim();
    }

    public static boolean isFreeBuds(String name) {
        String n = norm(name);
        return n.contains("freebuds") || n.contains("freeclip")
                || n.contains("freelace") || n.contains("honor earbuds");
    }

    public static boolean isSe2(String name) { return detect(name) == Model.SE2; }

    /** Detect model from a Bluetooth / info-response name. Order matters:
     *  more specific names first. */
    public static Model detect(String name) {
        String n = norm(name);
        if (n.isEmpty()) return Model.UNKNOWN;
        String c = n.replace(" ", "");
        if (c.contains("freeclip2")) return Model.FREECLIP2;
        if (c.contains("freeclip")) return Model.FREECLIP;
        if (c.contains("freelacepro2")) return Model.LACE_PRO2;
        if (c.contains("freelacepro")) return Model.LACE_PRO;
        if (c.contains("honorearbuds")) return Model.HONOR_EARBUDS2;
        if (!c.contains("freebuds")) return Model.UNKNOWN;
        if (c.contains("studio")) return Model.STUDIO;
        if (c.contains("se4")) return Model.SE4_ANC;
        if (c.contains("se3")) return Model.SE3;
        if (c.contains("se2")) return Model.SE2;
        if (c.contains("pro5")) return Model.PRO5;
        if (c.contains("pro4")) return Model.PRO4;
        if (c.contains("pro3")) return Model.PRO3;
        if (c.contains("pro2")) return Model.PRO2;
        if (c.contains("pro")) return Model.PRO;
        if (c.contains("7i")) return Model.BUDS7I;
        if (c.contains("6i")) return Model.BUDS6I;
        if (c.contains("5i")) return Model.BUDS5I;
        if (c.contains("4i")) return Model.BUDS4I;
        if (c.contains("freebuds7")) return Model.BUDS7;
        if (c.contains("freebuds6")) return Model.BUDS6;
        if (c.contains("freebuds5")) return Model.BUDS5;
        if (c.contains("freebuds4")) return Model.BUDS4;
        if (c.contains("freebuds3")) return Model.BUDS3;
        if (c.endsWith("se") || c.contains("freebudsse")) return Model.SE;
        return Model.UNKNOWN_FREEBUDS;
    }

    public static Features features(Model m) {
        Features f = new Features();
        switch (m) {
            case SE2:
                f.eqPresets = true; f.doubleTap = true; f.tripleTap = true;
                f.longTap = true; f.lowLatency = true; f.voiceLanguage = true;
                f.tested = true;
                break;
            case SE:
                f.eqPresets = true; f.doubleTap = true; f.longTap = true;
                f.wearDetection = true; f.voiceLanguage = true;
                break;
            case SE3:
                f.eqPresets = true; f.doubleTap = true; f.tripleTap = true;
                f.longTap = true; f.lowLatency = true; f.voiceLanguage = true;
                break;
            case SE4_ANC:
                // Doc: no swipe / in-ear / auto-pause / dual-connect.
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.eqPresets = true; f.eqCustom = true;
                f.doubleTap = true; f.tripleTap = true;
                f.longTap = true; f.lowLatency = true;
                f.voiceLanguage = true;
                break;
            case PRO:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.voiceBoost = true;
                f.doubleTap = true; f.pinch = true; f.longTap = true;
                f.dualConnect = true; f.wearDetection = true;
                f.inEarStatus = true; f.voiceLanguage = true;
                break;
            case PRO2:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.voiceBoost = true;
                f.eqPresets = true;
                f.doubleTap = true; f.tripleTap = true; f.longTap = true;
                f.swipe = true; f.pinch = true;
                f.wearDetection = true; f.dualConnect = true;
                f.soundQuality = true; f.inEarStatus = true;
                f.voiceLanguage = true;
                break;
            case PRO3:
            case PRO4:
            case PRO5:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.voiceBoost = true;
                f.eqPresets = true; f.eqCustom = true;
                f.doubleTap = true; f.tripleTap = true; f.longTap = true;
                f.swipe = true; f.pinch = true;
                f.wearDetection = true; f.dualConnect = true;
                f.lowLatency = true; f.soundQuality = true;
                f.inEarStatus = true; f.voiceLanguage = true;
                break;
            case BUDS4I:
            case HONOR_EARBUDS2:
                // SPP port 16 on 4i/5i (connect tries it as fallback).
                f.anc = true;
                f.doubleTap = true; f.longTap = true;
                f.wearDetection = true; f.inEarStatus = true;
                f.voiceLanguage = true;
                break;
            case BUDS5I:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.eqPresets = true;
                f.doubleTap = true; f.tripleTap = true; f.longTap = true;
                f.swipe = true; f.wearDetection = true; f.inEarStatus = true;
                f.dualConnect = true; f.lowLatency = true;
                f.soundQuality = true; f.voiceLanguage = true;
                break;
            case BUDS6I:
            case BUDS7I:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.eqPresets = true; f.eqCustom = true;
                f.doubleTap = true; f.tripleTap = true; f.longTap = true;
                f.swipe = true; f.wearDetection = true; f.inEarStatus = true;
                f.dualConnect = true; f.lowLatency = true;
                f.soundQuality = true;
                f.voiceLanguage = true;
                break;
            case BUDS3:
            case BUDS4:
            case BUDS5:
            case BUDS6:
            case BUDS7:
                f.anc = true; f.eqPresets = true;
                f.doubleTap = true; f.longTap = true; f.swipe = true;
                f.wearDetection = true; f.dualConnect = true;
                f.lowLatency = true; f.voiceLanguage = true;
                break;
            case STUDIO:
                f.anc = true; f.ancLevels = true; f.dynamicAnc = true;
                f.voiceBoost = true; f.eqPresets = true;
                f.wearDetection = true; f.twsBattery = false;
                break;
            case FREECLIP:
            case FREECLIP2:
                f.eqPresets = true;
                f.doubleTap = true; f.swipe = true; f.pinch = true;
                f.dualConnect = true; f.lowLatency = true;
                f.soundQuality = true; f.wearDetection = true;
                f.inEarStatus = true; f.voiceLanguage = true;
                break;
            case LACE_PRO:
                f.anc = true; f.ancLevels = true; f.longTap = true;
                f.voiceLanguage = true; f.twsBattery = false;
                break;
            case LACE_PRO2:
                f.anc = true; f.ancLevels = true; f.voiceBoost = true;
                f.eqCustom = true; f.longTap = true;
                f.wearDetection = true; f.dualConnect = true;
                f.soundQuality = true; f.voiceLanguage = true;
                f.twsBattery = false;
                break;
            case UNKNOWN_FREEBUDS:
                f.anc = true; f.eqPresets = true;
                f.doubleTap = true; f.tripleTap = true; f.longTap = true;
                f.lowLatency = true;
                break;
            default:
                f.eqPresets = true; f.doubleTap = true; f.tripleTap = true;
                f.longTap = true; f.lowLatency = true;
                break;
        }
        // Find-my-earbuds (ring, CMD 2B5D) is offered for every model
        // since v2.5.0: it was documented only for 6i/7i, so on other
        // models the UI carries an honest untested note and the device
        // simply ignores the command if it does not support it.
        f.findEarbuds = true;
        return f;
    }

    public static Features featuresFor(String name) { return features(detect(name)); }

    public static boolean advancedSupported(String name) {
        Features f = featuresFor(name);
        return f.eqPresets || f.anc || f.doubleTap || f.lowLatency;
    }

    public static boolean isUntestedFreeBuds(String name) {
        return isFreeBuds(name) && !featuresFor(name).tested;
    }

    public static String displayName(Model m) {
        switch (m) {
            case SE2: return "HUAWEI FreeBuds SE 2";
            case SE: return "HUAWEI FreeBuds SE";
            case SE3: return "HUAWEI FreeBuds SE 3";
            case SE4_ANC: return "HUAWEI FreeBuds SE 4 ANC";
            case PRO: return "HUAWEI FreeBuds Pro";
            case PRO2: return "HUAWEI FreeBuds Pro 2";
            case PRO3: return "HUAWEI FreeBuds Pro 3";
            case PRO4: return "HUAWEI FreeBuds Pro 4";
            case PRO5: return "HUAWEI FreeBuds Pro 5";
            case BUDS3: return "HUAWEI FreeBuds 3";
            case BUDS4: return "HUAWEI FreeBuds 4";
            case BUDS4I: return "HUAWEI FreeBuds 4i";
            case BUDS5: return "HUAWEI FreeBuds 5";
            case BUDS5I: return "HUAWEI FreeBuds 5i";
            case BUDS6: return "HUAWEI FreeBuds 6";
            case BUDS6I: return "HUAWEI FreeBuds 6i";
            case BUDS7: return "HUAWEI FreeBuds 7";
            case BUDS7I: return "HUAWEI FreeBuds 7i";
            case STUDIO: return "HUAWEI FreeBuds Studio";
            case FREECLIP: return "HUAWEI FreeClip";
            case FREECLIP2: return "HUAWEI FreeClip 2";
            case LACE_PRO: return "HUAWEI FreeLace Pro";
            case LACE_PRO2: return "HUAWEI FreeLace Pro 2";
            case HONOR_EARBUDS2: return "HONOR Earbuds 2";
            default: return "HUAWEI FreeBuds";
        }
    }
}
