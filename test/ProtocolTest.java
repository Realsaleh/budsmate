import com.pixelspark.freebuds.ConnState;
import com.pixelspark.freebuds.Protocol;
import com.pixelspark.freebuds.BatteryHistory;
import com.pixelspark.freebuds.LowBatteryTracker;
import com.pixelspark.freebuds.ModelSupport;
import com.pixelspark.freebuds.VersionCompare;
import com.pixelspark.freebuds.Privacy;
import com.pixelspark.freebuds.CustomEqPresets;

import java.util.List;

/** Plain-main unit tests (no JUnit needed): java ProtocolTest */
public class ProtocolTest {
    private static int failures = 0;

    private static void check(String name, Object actual, Object expected) {
        boolean ok = String.valueOf(actual).equals(String.valueOf(expected));
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (ok ? "" : "  expected=" + expected + " actual=" + actual));
        if (!ok) failures++;
    }

    private static byte[] unhex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public static void main(String[] args) {
        // CRC16-XMODEM standard check value for "123456789" is 0x31C3
        byte[] digits = "123456789".getBytes();
        check("crc16-xmodem check value",
                Integer.toHexString(Protocol.crc16Xmodem(digits, 0, digits.length)), "31c3");

        // Reference frames generated from the documented wire format
        check("battery request frame", Protocol.hex(Protocol.batteryReadRequest()),
                "5a0009000108010002000300fbb9");
        check("eq read frame", Protocol.hex(Protocol.eqReadRequest()),
                "5a0013002b4a01000200030004000500060007000800e90c");
        check("eq set hardbass frame", Protocol.hex(Protocol.eqSetRequest(2)),
                "5a0006002b490101021f79");
        check("eq set voices frame", Protocol.hex(Protocol.eqSetRequest(9)),
                "5a0006002b49010109ae12");

        // Parse a battery response: global 80, L85 R90 case60, charging
        Protocol.Parser p = new Protocol.Parser();
        byte[] resp = unhex("5a00100001080101500203555a3c0303000100cafd");
        List<Protocol.Frame> frames = p.feed(resp, 0, resp.length);
        check("battery frame count", frames.size(), 1);
        Protocol.Battery b = Protocol.parseBattery(frames.get(0));
        check("battery left", b.left, 85);
        check("battery right", b.right, 90);
        check("battery case", b.caseLevel, 60);
        check("battery charging", b.charging, true);

        // Parse EQ response: current preset 3
        byte[] eq = unhex("5a000c002b4a0201030304010203095443");
        List<Protocol.Frame> eqFrames = new Protocol.Parser().feed(eq, 0, eq.length);
        check("eq current preset", Protocol.parseEqCurrent(eqFrames.get(0)), 3);

        // Streaming: split frame across chunks + garbage prefix resync
        Protocol.Parser p2 = new Protocol.Parser();
        byte[] junk = {0x01, 0x02, 0x03};
        check("garbage yields no frame", p2.feed(junk, 0, junk.length).size(), 0);
        check("partial frame waits", p2.feed(resp, 0, 5).size(), 0);
        check("rest completes frame", p2.feed(resp, 5, resp.length - 5).size(), 1);

        // Corrupt CRC is rejected
        byte[] bad = resp.clone();
        bad[bad.length - 1] ^= 0xFF;
        check("bad crc rejected", new Protocol.Parser().feed(bad, 0, bad.length).size(), 0);

        // Two frames in one chunk
        byte[] both = new byte[resp.length + eq.length];
        System.arraycopy(resp, 0, both, 0, resp.length);
        System.arraycopy(eq, 0, both, resp.length, eq.length);
        check("two frames one chunk", new Protocol.Parser().feed(both, 0, both.length).size(), 2);

        // Gesture / low-latency frames (SE 2 confirmed handlers)
        check("double-tap read frame",
                Protocol.hex(Protocol.gestureReadRequest(Protocol.CMD_DOUBLE_TAP_READ)),
                "5a000700012001000200e897");
        check("double-tap set left next frame",
                Protocol.hex(Protocol.gestureSetRequest(Protocol.CMD_DOUBLE_TAP_WRITE, 1, 2)),
                "5a000600011f01010203c1");
        check("triple-tap set right off frame",
                Protocol.hex(Protocol.gestureSetRequest(Protocol.CMD_TRIPLE_TAP_WRITE, 2, -1)),
                "5a00060001250201ff2061");
        check("low-latency read frame",
                Protocol.hex(Protocol.lowLatencyReadRequest()),
                "5a0005002b6c0200b820");
        check("low-latency set on frame",
                Protocol.hex(Protocol.lowLatencySetRequest(true)),
                "5a0006002b6c010101a411");

        // Connection state machine transitions
        check("IDLE->CONNECTING", ConnState.IDLE.canGoTo(ConnState.CONNECTING), true);
        check("IDLE->CONNECTED illegal", ConnState.IDLE.canGoTo(ConnState.CONNECTED), false);
        check("CONNECTING->CONNECTED", ConnState.CONNECTING.canGoTo(ConnState.CONNECTED), true);
        check("CONNECTING->DISCONNECTING (cancel)",
                ConnState.CONNECTING.canGoTo(ConnState.DISCONNECTING), true);
        check("CONNECTED->DISCONNECTING", ConnState.CONNECTED.canGoTo(ConnState.DISCONNECTING), true);
        check("CONNECTED->IDLE (link lost)", ConnState.CONNECTED.canGoTo(ConnState.IDLE), true);
        check("DISCONNECTING->IDLE", ConnState.DISCONNECTING.canGoTo(ConnState.IDLE), true);
        check("DISCONNECTING->CONNECTED illegal",
                ConnState.DISCONNECTING.canGoTo(ConnState.CONNECTED), false);
        check("same-state illegal", ConnState.CONNECTED.canGoTo(ConnState.CONNECTED), false);


        // Low-battery tracker: fires once, re-arms after charge/recovery
        LowBatteryTracker lb = new LowBatteryTracker();
        check("low battery left fires", lb.check(15, 80, 90, false), 1);
        check("low battery no repeat", lb.check(14, 80, 90, false), 0);
        check("low battery right+case fire", lb.check(14, 10, 5, false), 6);
        lb.check(14, 10, 5, true);
        check("low battery re-armed by charging", lb.check(14, 80, 90, false), 1);
        check("low battery unknown ignored", new LowBatteryTracker().check(-1, -1, -1, false), 0);
        check("low battery 20 not low", new LowBatteryTracker().check(20, 20, 20, false), 0);

        // Battery history encode/decode + spacing
        java.util.List<BatteryHistory.Sample> hist =
                new java.util.ArrayList<BatteryHistory.Sample>();
        hist = BatteryHistory.add(hist, new BatteryHistory.Sample(1000, 90, 88, 70));
        hist = BatteryHistory.add(hist, new BatteryHistory.Sample(2000, 90, 88, 70));
        check("history dedupes unchanged", hist.size(), 1);
        hist = BatteryHistory.add(hist, new BatteryHistory.Sample(1000 + 6 * 60000, 85, 84, 70));
        check("history adds after interval", hist.size(), 2);
        java.util.List<BatteryHistory.Sample> back =
                BatteryHistory.decode(BatteryHistory.encode(hist));
        check("history roundtrip size", back.size(), 2);
        check("history roundtrip value", back.get(1).left, 85);
        check("history decode garbage", BatteryHistory.decode("x;y,1").size(), 0);

        // Model detection + per-model feature gating (v2.1)
        check("detect SE2", ModelSupport.detect("HUAWEI FreeBuds SE 2"),
                ModelSupport.Model.SE2);
        check("detect SE2 compact", ModelSupport.detect("FreeBuds SE2"),
                ModelSupport.Model.SE2);
        check("detect SE4", ModelSupport.detect("HUAWEI FreeBuds SE 4 ANC"),
                ModelSupport.Model.SE4_ANC);
        check("detect SE3", ModelSupport.detect("FreeBuds SE 3"),
                ModelSupport.Model.SE3);
        check("detect Pro3 not Pro", ModelSupport.detect("HUAWEI FreeBuds Pro 3"),
                ModelSupport.Model.PRO3);
        check("detect Pro", ModelSupport.detect("HUAWEI FreeBuds Pro"),
                ModelSupport.Model.PRO);
        check("detect 6i not 6", ModelSupport.detect("FreeBuds 6i"),
                ModelSupport.Model.BUDS6I);
        check("detect 5", ModelSupport.detect("FreeBuds 5"),
                ModelSupport.Model.BUDS5);
        check("detect Studio", ModelSupport.detect("HUAWEI FreeBuds Studio"),
                ModelSupport.Model.STUDIO);
        check("detect FreeClip2", ModelSupport.detect("HUAWEI FreeClip 2"),
                ModelSupport.Model.FREECLIP2);
        check("detect unknown buds", ModelSupport.detect("FreeBuds X9"),
                ModelSupport.Model.UNKNOWN_FREEBUDS);
        check("detect empty", ModelSupport.detect(""), ModelSupport.Model.UNKNOWN);
        check("SE2 no ANC", ModelSupport.featuresFor("FreeBuds SE 2").anc, false);
        check("SE2 tested", ModelSupport.featuresFor("FreeBuds SE 2").tested, true);
        check("Pro3 ANC+levels+dynamic",
                ModelSupport.featuresFor("FreeBuds Pro 3").anc
                && ModelSupport.featuresFor("FreeBuds Pro 3").ancLevels
                && ModelSupport.featuresFor("FreeBuds Pro 3").dynamicAnc, true);
        check("Pro3 custom EQ", ModelSupport.featuresFor("FreeBuds Pro 3").eqCustom, true);
        check("SE4 no dual", ModelSupport.featuresFor("FreeBuds SE 4 ANC").dualConnect, false);
        check("6i find earbuds", ModelSupport.featuresFor("FreeBuds 6i").findEarbuds, true);
        check("FreeClip no ANC", ModelSupport.featuresFor("FreeClip").anc, false);
        check("Pro untested", ModelSupport.isUntestedFreeBuds("FreeBuds Pro 3"), true);
        check("SE2 not untested", ModelSupport.isUntestedFreeBuds("FreeBuds SE 2"), false);

        // ANC frame build/parse roundtrip
        Protocol.Parser ancParser = new Protocol.Parser();
        java.util.List<Protocol.Frame> ancFrames = ancParser.feed(
                Protocol.buildFrame(Protocol.CMD_ANC_READ, 1, new byte[]{2, 1}), 0,
                Protocol.buildFrame(Protocol.CMD_ANC_READ, 1, new byte[]{2, 1}).length);
        check("ANC parse ultra", Protocol.parseAncMode(ancFrames.get(0)), "ultra");
        Protocol.Parser ancParser2 = new Protocol.Parser();
        byte[] awareFrame = Protocol.buildFrame(Protocol.CMD_ANC_READ, 1, new byte[]{1, 2});
        check("ANC parse voice", Protocol.parseAncMode(
                ancParser2.feed(awareFrame, 0, awareFrame.length).get(0)), "voice");
        check("ANC set cmd", Protocol.ancSetRequest("off")[4] & 0xFF, 0x2B);
        check("toggle parse", Protocol.parseToggle(ancFrames.get(0)), -1);

        // Custom EQ payload + parse
        byte[] customFrame = Protocol.eqCustomSetRequest(102, "Custom",
                new int[]{10, -5, 0, 60, -60, 1, 2, 3, 4, 5});
        Protocol.Parser eqParser = new Protocol.Parser();
        Protocol.Frame eqF = eqParser.feed(customFrame, 0, customFrame.length).get(0);
        check("custom EQ id", eqF.param(1)[0] & 0xFF, 102);
        check("custom EQ band clamp", eqF.param(3)[3], (byte) 60);
        check("find cmd", Protocol.findEarbudsRequest(0)[5] & 0xFF, 0x5D);
        check("pinch cmd", Protocol.pinchSetRequest(1, true)[5] & 0xFF, 0x92);

        // Version compare
        check("v2.1 newer than 2.0", VersionCompare.isNewer("v2.1", "2.0"), true);
        check("2.0 not newer than 2.0", VersionCompare.isNewer("2.0", "2.0"), false);
        check("1.9 not newer than 2.0", VersionCompare.isNewer("1.9", "2.0"), false);
        check("2.0.1 newer than 2.0", VersionCompare.isNewer("2.0.1", "2.0"), true);
        check("tap action en", Protocol.tapActionName(1, false), "Play / Pause");
        check("conn label en", ConnState.CONNECTED.labelEn(), "Connected");

        // v2.5.0: find-earbuds offered on every model
        boolean findAll = true;
        for (ModelSupport.Model m : ModelSupport.Model.values()) {
            if (!ModelSupport.features(m).findEarbuds) findAll = false;
        }
        check("find earbuds all models", findAll, true);
        check("SE2 find earbuds", ModelSupport.featuresFor("FreeBuds SE 2").findEarbuds, true);

        // Log privacy: MAC masking (colon, dash, lowercase, embedded)
        check("mask MAC", Privacy.maskMacAddresses("connect AA:BB:CC:DD:12:34 ok"),
                "connect XX:XX:XX:XX:12:34 ok");
        check("mask MAC lowercase", Privacy.maskMacAddresses("aa:bb:cc:dd:ee:ff"),
                "XX:XX:XX:XX:EE:FF");
        check("mask MAC dashes", Privacy.maskMacAddresses("AA-BB-CC-DD-12-34"),
                "XX:XX:XX:XX:12:34");
        check("mask leaves text", Privacy.maskMacAddresses("no mac here"), "no mac here");
        check("mask null", Privacy.maskMacAddresses(null), "");
        check("mask two MACs",
                Privacy.maskMacAddresses("AA:BB:CC:DD:11:22 and 33:44:55:66:77:88"),
                "XX:XX:XX:XX:11:22 and XX:XX:XX:XX:77:88");

        // Device-string sanitising: UTF-8, control/Bidi strip, 64 cap
        check("sanitize plain", Privacy.sanitizeDeviceString(
                "HUAWEI FreeBuds SE 2".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "HUAWEI FreeBuds SE 2");
        check("sanitize bidi+control", Privacy.sanitizeText(
                "Free\u202EBuds\u0007 SE\u2066 2", 64), "FreeBuds SE 2");
        check("sanitize collapses space", Privacy.sanitizeText("  a \n\t b  ", 64), "a b");
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 100; i++) longName.append('x');
        check("sanitize caps 64", Privacy.sanitizeText(longName.toString(), 64).length(), 64);
        check("sanitize empty bytes", Privacy.sanitizeDeviceString(new byte[0]), "");
        check("sanitize firmware", Privacy.sanitizeDeviceString(
                "1.0.0.120\u0000".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "1.0.0.120");

        // Named custom EQ presets: roundtrip, upsert, remove, clamp
        java.util.List<CustomEqPresets.Preset> presets =
                new java.util.ArrayList<CustomEqPresets.Preset>();
        presets = CustomEqPresets.upsert(presets, new CustomEqPresets.Preset(
                "My Bass", new int[]{30, 20, 10, 0, 0, 0, 0, 0, 0, 99}));
        presets = CustomEqPresets.upsert(presets, new CustomEqPresets.Preset(
                "my bass", new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10}));
        check("preset upsert replaces same name", presets.size(), 1);
        check("preset bands replaced", presets.get(0).bands[9], 10);
        java.util.List<CustomEqPresets.Preset> back2 =
                CustomEqPresets.decode(CustomEqPresets.encode(presets));
        check("preset roundtrip size", back2.size(), 1);
        check("preset roundtrip name", back2.get(0).name, "my bass");
        check("preset roundtrip band", back2.get(0).bands[0], 1);
        check("preset clamp", CustomEqPresets.clampBands(
                new int[]{999, -999})[0], 60);
        check("preset clamp low", CustomEqPresets.clampBands(
                new int[]{999, -999})[1], -60);
        check("preset decode garbage", CustomEqPresets.decode("junk|1,2\n||").size(), 0);
        check("preset remove", CustomEqPresets.remove(presets, "MY BASS").size(), 0);
        check("preset name sanitised",
                CustomEqPresets.sanitizeName("a|b,c\u202E"), "a b c");

        // Version compare against the real current version (2.5.0)
        check("v2.5.0 not newer than 2.5.0",
                VersionCompare.isNewer("v2.5.0", "2.5.0"), false);
        check("v2.4.0 not newer than 2.5.0",
                VersionCompare.isNewer("v2.4.0", "2.5.0"), false);
        check("v2.5.1 newer than 2.5.0",
                VersionCompare.isNewer("v2.5.1", "2.5.0"), true);
        check("v2.10 newer than 2.9", VersionCompare.isNewer("v2.10", "2.9"), true);

        // Malformed-input hardening
        byte[] badFlag = resp.clone();
        badFlag[3] = 0x01;
        int crc = Protocol.crc16Xmodem(badFlag, 0, badFlag.length - 2);
        badFlag[badFlag.length - 2] = (byte) (crc >> 8);
        badFlag[badFlag.length - 1] = (byte) crc;
        check("nonzero transport flag rejected",
                new Protocol.Parser().feed(badFlag, 0, badFlag.length).size(), 0);
        Protocol.Parser flood = new Protocol.Parser();
        byte[] partial = new byte[100000];
        partial[0] = 0x5A; partial[1] = 0x10; partial[2] = 0x00; // len 4096
        flood.feed(partial, 0, partial.length);
        check("parser recovers after oversized partial flood",
                flood.feed(resp, 0, resp.length).size(), 1);
        boolean threw = false;
        try { Protocol.buildFrame(0x0108, 1, new byte[300]); }
        catch (IllegalArgumentException e) { threw = true; }
        check("oversized TLV value rejected", threw, true);
        byte[] unknownBatt = Protocol.buildFrame(Protocol.CMD_BATTERY_NOTIFY,
                2, new byte[]{(byte) 0xFF, 50, (byte) 0xFF},
                3, new byte[]{0, 1, 0});
        Protocol.Battery ub = Protocol.parseBattery(new Protocol.Parser()
                .feed(unknownBatt, 0, unknownBatt.length).get(0));
        check("battery 0xFF means unknown", ub.left, -1);
        check("battery valid side kept", ub.right, 50);
        check("charging is per component", ub.chargingRight && !ub.chargingLeft, true);
        check("prerelease not newer than release",
                VersionCompare.isNewer("v2.6.1-beta", "2.6.1"), false);
        check("release newer than prerelease",
                VersionCompare.isNewer("v2.6.1", "2.6.1-beta"), true);
        check("huge version number does not crash",
                VersionCompare.isNewer("v999999999999.0", "2.6.0"), true);
        check("history rejects out-of-range levels",
                BatteryHistory.decode("1000,255,50,50;2000,50,50,50").size(), 1);
        check("FreeClip counts as supported family",
                ModelSupport.isFreeBuds("HUAWEI FreeClip"), true);
        check("FreeLace counts as supported family",
                ModelSupport.isFreeBuds("HUAWEI FreeLace Pro"), true);

        System.out.println(failures == 0 ? "ALL TESTS PASSED" : failures + " FAILURES");
        if (failures > 0) System.exit(1);
    }
}
