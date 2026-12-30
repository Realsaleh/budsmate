package com.pixelspark.freebuds;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Huawei FreeBuds SPP wire protocol (facts documented by the OpenFreebuds
 * project, GPL-3.0; this is an independent implementation).
 *
 * Frame: 0x5A | length(2, big-endian, = body+1) | 0x00 | command(2) |
 *        TLVs (type, length, value) | CRC16-XMODEM(2, big-endian)
 * The CRC covers everything before it.
 */
public final class Protocol {
    private Protocol() {}

    public static final int CMD_INFO = 0x0107;
    public static final int CMD_BATTERY_READ = 0x0108;
    public static final int CMD_BATTERY_NOTIFY = 0x0127;
    public static final int CMD_EQ_SET = 0x2B49;
    public static final int CMD_EQ_READ = 0x2B4A;
    // Confirmed for SE 2 in OpenFreebuds driver (buds_se_2.py handlers):
    // double-tap, triple-tap, low-latency. No wear / auto-pause /
    // dual-connect handler exists for SE 2. Find-earbuds (2B5D) is
    // documented for 6i/7i; since v2.5.0 it is offered on all models
    // with an untested note where it is not documented.
    public static final int CMD_DOUBLE_TAP_READ = 0x0120;
    public static final int CMD_DOUBLE_TAP_WRITE = 0x011F;
    public static final int CMD_TRIPLE_TAP_READ = 0x0126;
    public static final int CMD_TRIPLE_TAP_WRITE = 0x0125;
    public static final int CMD_LOW_LATENCY = 0x2B6C;
    // Documented in OpenFreebuds spp_commands (facts only):
    public static final int CMD_AUTO_PAUSE_WRITE = 0x2B10;
    public static final int CMD_AUTO_PAUSE_READ = 0x2B11;
    public static final int CMD_LONG_TAP_WRITE_BASE = 0x2B16;
    public static final int CMD_LONG_TAP_READ_BASE = 0x2B17;
    public static final int CMD_LONG_TAP_WRITE_ANC = 0x2B18;
    public static final int CMD_LONG_TAP_READ_ANC = 0x2B19;
    public static final int CMD_SWIPE_WRITE = 0x2B1E;
    public static final int CMD_SWIPE_READ = 0x2B1F;
    public static final int CMD_DUAL_CONNECT_WRITE = 0x2B2E;
    public static final int CMD_DUAL_CONNECT_READ = 0x2B2F;
    // ANC / awareness (OpenFreebuds handler facts):
    public static final int CMD_ANC_WRITE = 0x2B04;
    public static final int CMD_ANC_READ = 0x2B2A;
    public static final int CMD_ANC_EVENT = 0x2B03; // also in-ear notify
    public static final int CMD_ANC = CMD_ANC_READ;
    public static final int CMD_FIND_WRITE = 0x2B5D;
    public static final int CMD_FIND_READ = 0x2B5E;
    public static final int CMD_FIND_EARBUDS = CMD_FIND_WRITE;
    public static final int CMD_SPATIAL = 0x2BB4;
    public static final int CMD_SQP_WRITE = 0x2BA2;
    public static final int CMD_SQP_READ = 0x2BA3;
    public static final int CMD_SOUND_QUALITY = CMD_SQP_READ;
    public static final int CMD_PINCH_WRITE = 0x2B92;
    // Voice-prompt language command ids are known, but the language
    // code values are NOT documented in our sources, so there is
    // deliberately no UI for it yet (guessing codes could set an
    // unknown language on the device).
    public static final int CMD_VOICE_LANGUAGE_WRITE = 0x0C01;
    public static final int CMD_VOICE_LANGUAGE_READ = 0x0C02;
    public static final int CMD_IN_EAR_READ = 0x2B25;

    /** Gesture action codes (signed byte) shared by double/triple tap. */
    public static final int[] TAP_ACTION_CODES = {1, 2, 7, 0, -1};
    public static final String[] TAP_ACTION_NAMES = {
            "پخش / مکث", "آهنگ بعدی", "آهنگ قبلی", "دستیار صوتی", "خاموش"
    };

    public static final String[] TAP_ACTION_NAMES_EN = {
            "Play / Pause", "Next track", "Previous track", "Voice assistant", "Off"
    };

    public static String tapActionName(int code) { return tapActionName(code, true); }

    public static String tapActionName(int code, boolean fa) {
        String[] names = fa ? TAP_ACTION_NAMES : TAP_ACTION_NAMES_EN;
        for (int i = 0; i < TAP_ACTION_CODES.length; i++) {
            if (TAP_ACTION_CODES[i] == code) return names[i];
        }
        return (fa ? "نامشخص (" : "Unknown (") + code + ")";
    }

    /** SE 2 built-in EQ presets: id -> Persian label. No custom bands on SE 2. */
    public static final int[] EQ_PRESET_IDS = {1, 2, 3, 9};
    public static final String[] EQ_PRESET_NAMES = {
            "پیش‌فرض", "بیس قوی", "صدای زیر (تریبل)", "صدای انسان"
    };
    public static final String[] EQ_PRESET_NAMES_EN = {
            "Default", "Hard Bass", "Treble", "Voices"
    };

    public static int crc16Xmodem(byte[] data, int off, int len) {
        int crc = 0;
        for (int i = off; i < off + len; i++) {
            crc ^= (data[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = ((crc & 0x8000) != 0) ? ((crc << 1) ^ 0x1021) : (crc << 1);
                crc &= 0xFFFF;
            }
        }
        return crc;
    }

    /** Build a frame. params: alternating (type, value-bytes); empty value = read request. */
    public static byte[] buildFrame(int command, Object... typeValuePairs) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write((command >> 8) & 0xFF);
        body.write(command & 0xFF);
        if (typeValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("type/value pairs required");
        }
        for (int i = 0; i + 1 < typeValuePairs.length; i += 2) {
            int type = (Integer) typeValuePairs[i];
            byte[] value = (byte[]) typeValuePairs[i + 1];
            if (type < 0 || type > 255 || value == null || value.length > 255) {
                throw new IllegalArgumentException("TLV type/value out of range");
            }
            body.write(type & 0xFF);
            body.write(value.length & 0xFF);
            body.write(value, 0, value.length);
        }
        byte[] b = body.toByteArray();
        int length = b.length + 1; // +1 for the 0x00 transport flag
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        frame.write(0x5A);
        frame.write((length >> 8) & 0xFF);
        frame.write(length & 0xFF);
        frame.write(0x00);
        frame.write(b, 0, b.length);
        byte[] f = frame.toByteArray();
        int crc = crc16Xmodem(f, 0, f.length);
        frame.write((crc >> 8) & 0xFF);
        frame.write(crc & 0xFF);
        return frame.toByteArray();
    }

    public static byte[] batteryReadRequest() {
        return buildFrame(CMD_BATTERY_READ, 1, new byte[0], 2, new byte[0], 3, new byte[0]);
    }

    public static byte[] eqReadRequest() {
        return buildFrame(CMD_EQ_READ,
                1, new byte[0], 2, new byte[0], 3, new byte[0], 4, new byte[0],
                5, new byte[0], 6, new byte[0], 7, new byte[0], 8, new byte[0]);
    }

    public static byte[] eqSetRequest(int presetId) {
        return buildFrame(CMD_EQ_SET, 1, new byte[]{(byte) presetId});
    }

    public static byte[] infoReadRequest() {
        // 7 = software version, 15 = device model (avoid serial numbers)
        return buildFrame(CMD_INFO, 7, new byte[0], 15, new byte[0]);
    }

    public static final class Frame {
        public final int command;
        public final Map<Integer, byte[]> params;
        public final byte[] raw;

        Frame(int command, Map<Integer, byte[]> params, byte[] raw) {
            this.command = command;
            this.params = params;
            this.raw = raw;
        }

        public byte[] param(int type) {
            byte[] v = params.get(type);
            return v == null ? new byte[0] : v;
        }
    }

    /** Incremental stream parser: feed bytes, get complete valid frames. */
    public static final class Parser {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        public List<Frame> feed(byte[] data, int off, int len) {
            buffer.write(data, off, len);
            byte[] buf = buffer.toByteArray();
            List<Frame> out = new ArrayList<Frame>();
            int pos = 0;
            while (true) {
                // resync to magic byte
                while (pos < buf.length && (buf[pos] & 0xFF) != 0x5A) pos++;
                if (buf.length - pos < 4) break;
                int length = ((buf[pos + 1] & 0xFF) << 8) | (buf[pos + 2] & 0xFF);
                int total = 3 + length + 2; // magic+len, flag+body, crc
                if (length < 3 || length > 4096 || buf[pos + 3] != 0) { pos++; continue; }
                if (buf.length - pos < total) break;
                int crcExpected = ((buf[pos + total - 2] & 0xFF) << 8) | (buf[pos + total - 1] & 0xFF);
                int crcActual = crc16Xmodem(buf, pos, total - 2);
                if (crcExpected != crcActual) { pos++; continue; }
                int command = ((buf[pos + 4] & 0xFF) << 8) | (buf[pos + 5] & 0xFF);
                Map<Integer, byte[]> params = new LinkedHashMap<Integer, byte[]>();
                int p = pos + 6;
                int end = pos + 3 + length;
                boolean ok = true;
                while (p < end) {
                    if (p + 2 > end) { ok = false; break; }
                    int type = buf[p] & 0xFF;
                    int plen = buf[p + 1] & 0xFF;
                    if (p + 2 + plen > end) { ok = false; break; }
                    byte[] value = new byte[plen];
                    System.arraycopy(buf, p + 2, value, 0, plen);
                    params.put(type, value);
                    p += 2 + plen;
                }
                if (ok) {
                    byte[] raw = new byte[total];
                    System.arraycopy(buf, pos, raw, 0, total);
                    out.add(new Frame(command, params, raw));
                }
                pos += total;
            }
            buffer.reset();
            // Never retain more than one maximum-size incomplete frame:
            // a peer streaming endless partial/garbage data must not be
            // able to grow this buffer without bound.
            if (pos < buf.length && buf.length - pos <= 4101) {
                buffer.write(buf, pos, buf.length - pos);
            }
            return out;
        }
    }

    public static final class Battery {
        public int left = -1, right = -1, caseLevel = -1, global = -1;
        public boolean charging = false;
        public boolean chargingLeft = false, chargingRight = false,
                chargingCase = false;
        public boolean hasData() { return left >= 0 || right >= 0 || caseLevel >= 0 || global >= 0; }
    }

    /** Parse battery frame (0x0108 response or 0x0127 notify). */
    public static Battery parseBattery(Frame f) {
        Battery b = new Battery();
        byte[] p1 = f.param(1);
        if (p1.length == 1) b.global = level(p1[0]);
        byte[] p2 = f.param(2);
        if (p2.length == 3) {
            b.left = level(p2[0]);
            b.right = level(p2[1]);
            b.caseLevel = level(p2[2]);
        }
        byte[] p3 = f.param(3);
        // Charging flags are per component (left, right, case).
        if (p3.length > 0) b.chargingLeft = p3[0] == 1;
        if (p3.length > 1) b.chargingRight = p3[1] == 1;
        if (p3.length > 2) b.chargingCase = p3[2] == 1;
        b.charging = b.chargingLeft || b.chargingRight || b.chargingCase;
        return b;
    }

    private static int level(byte v) {
        int n = v & 0xFF;
        return n <= 100 ? n : -1; // 0xFF etc. mean "unknown"
    }

    /** Current EQ preset id from 0x2B4A response, or -1. */
    public static int parseEqCurrent(Frame f) {
        byte[] p2 = f.param(2);
        return p2.length == 1 ? (p2[0] & 0xFF) : -1;
    }

    /** Gesture read: param1=left, param2=right, param3=options, param4=in-call. */
    public static byte[] gestureReadRequest(int readCmd) {
        return buildFrame(readCmd, 1, new byte[0], 2, new byte[0]);
    }

    /** Gesture write: paramType 1=left, 2=right; code is a signed byte. */
    public static byte[] gestureSetRequest(int writeCmd, int paramType, int code) {
        return buildFrame(writeCmd, paramType, new byte[]{(byte) code});
    }

    public static int parseGesture(Frame f, int paramType) {
        byte[] v = f.param(paramType);
        return v.length == 1 ? v[0] : Integer.MIN_VALUE; // signed byte
    }

    public static byte[] lowLatencyReadRequest() {
        return buildFrame(CMD_LOW_LATENCY, 2, new byte[0]);
    }

    public static byte[] lowLatencySetRequest(boolean on) {
        return buildFrame(CMD_LOW_LATENCY, 1, new byte[]{(byte) (on ? 1 : 0)});
    }

    /** Low-latency state from response param2: 1=on, 0=off, -1=unknown. */
    public static int parseLowLatency(Frame f) {
        byte[] v = f.param(2);
        return v.length == 1 ? (v[0] & 0xFF) : -1;
    }

    // ---- Generic boolean toggle (auto-pause, dual-connect, ...) ----
    // Read: param1 empty. Write: param1 = 1/0. Response param1 = state.
    public static byte[] toggleReadRequest(int readCmd) {
        return buildFrame(readCmd, 1, new byte[0]);
    }
    public static byte[] toggleSetRequest(int writeCmd, boolean on) {
        return buildFrame(writeCmd, 1, new byte[]{(byte) (on ? 1 : 0)});
    }
    /** Toggle state from param1 (or param2 fallback): 1/0, -1 unknown. */
    public static int parseToggle(Frame f) {
        byte[] v = f.param(1);
        if (v.length == 1) return v[0] & 0xFF;
        v = f.param(2);
        return v.length == 1 ? (v[0] & 0xFF) : -1;
    }

    // Custom EQ (models with eqCustom)
    // Payload (OpenFreebuds facts): (1,id)(2,bandCount)(3,bands signed bytes)
    // (4,label utf8)(5,action: 1=apply/save, 2=delete). Ids >=100 are custom.
    public static byte[] eqCustomSetRequest(int id, String label, int[] bands) {
        byte[] data = new byte[bands.length];
        for (int i = 0; i < bands.length; i++) {
            int v = Math.max(-60, Math.min(60, bands[i]));
            data[i] = (byte) v;
        }
        byte[] labelBytes;
        try { labelBytes = label.getBytes("UTF-8"); }
        catch (Exception e) { labelBytes = new byte[0]; }
        if (labelBytes.length > 24) {
            // Truncate without splitting a multi-byte UTF-8 sequence:
            // back off while the first dropped byte is a continuation.
            int cut = 24;
            while (cut > 0 && (labelBytes[cut] & 0xC0) == 0x80) cut--;
            byte[] t = new byte[cut];
            System.arraycopy(labelBytes, 0, t, 0, cut);
            labelBytes = t;
        }
        return buildFrame(CMD_EQ_SET,
                1, new byte[]{(byte) id},
                2, new byte[]{(byte) data.length},
                3, data,
                4, labelBytes,
                5, new byte[]{1});
    }

    /** Built-in preset ids the device reports (EQ read param3). */
    public static int[] parseEqAvailable(Frame f) {
        byte[] p = f.param(3);
        int[] out = new int[p.length];
        for (int i = 0; i < p.length; i++) out[i] = p[i] & 0xFF;
        return out;
    }

    public static final class CustomEq {
        public int id; public String label; public int[] bands;
    }

    /** Custom presets from EQ read param8: 36-byte records
     *  [id][bandCount][bands...][label utf8 NUL-padded]. */
    public static java.util.List<CustomEq> parseEqCustom(Frame f) {
        java.util.List<CustomEq> out = new ArrayList<CustomEq>();
        byte[] p = f.param(8);
        for (int off = 0; off + 36 <= p.length; off += 36) {
            CustomEq c = new CustomEq();
            c.id = p[off] & 0xFF;
            int n = p[off + 1] & 0xFF;
            if (n < 0 || n > 34) continue;
            c.bands = new int[n];
            for (int i = 0; i < n; i++) c.bands[i] = p[off + 2 + i];
            int end = off + 2 + n;
            int stop = end;
            while (stop < off + 36 && p[stop] != 0) stop++;
            try { c.label = new String(p, end, stop - end, "UTF-8"); }
            catch (Exception e) { c.label = ""; }
            out.add(c);
        }
        return out;
    }

    /** Extra documented presets (Symphony / Hi-Fi Live curves) for
     *  custom-EQ models, applied as custom payloads. */
    public static final String[] EXTRA_EQ_NAMES_EN = {"Symphony", "Hi-Fi Live"};
    public static final String[] EXTRA_EQ_NAMES = {"سمفونی", "های‌فای زنده"};
    public static final int[][] EXTRA_EQ_BANDS = {
        {15, 15, 10, -5, 15, 25, 15, 11, 50, 45},
        {-5, 20, 30, 10, 0, 0, -25, -10, 10, 0}
    };

    // ANC / awareness
    // Read 2B2A p1,p2 empty; resp p1=[level,mode]:
    //   mode 0=off 1=cancellation 2=awareness
    //   cancel level 1=comfort 0=general 2=ultra 3=dynamic
    //   awareness level 1=voice boost 2=normal 4=adaptive
    // Write 2B04 p1=[mode,level]; mode-only writes use level 0xFF.
    public static byte[] ancReadRequest() {
        return buildFrame(CMD_ANC_READ, 1, new byte[0], 2, new byte[0]);
    }
    public static byte[] ancSetRequest(String mode) {
        int m, level;
        if ("off".equals(mode)) { m = 0; level = 0xFF; }
        else if ("comfort".equals(mode)) { m = 1; level = 1; }
        else if ("general".equals(mode) || "on".equals(mode)) { m = 1; level = 0; }
        else if ("ultra".equals(mode)) { m = 1; level = 2; }
        else if ("dynamic".equals(mode)) { m = 1; level = 3; }
        else if ("voice".equals(mode)) { m = 2; level = 1; }
        else { m = 2; level = 0xFF; } // awareness
        return buildFrame(CMD_ANC_WRITE, 1, new byte[]{(byte) m, (byte) level});
    }
    public static String parseAncMode(Frame f) {
        byte[] p = f.param(1);
        if (p.length < 2) return "";
        int level = p[0] & 0xFF, mode = p[1] & 0xFF;
        if (mode == 0) return "off";
        if (mode == 2) return level == 1 ? "voice" : "awareness";
        if (mode == 1) {
            if (level == 1) return "comfort";
            if (level == 2) return "ultra";
            if (level == 3) return "dynamic";
            return "general";
        }
        return "";
    }

    // Find earbuds: write 2B5D p1=[side,state], state 0=ring 1=stop
    public static byte[] findEarbudsRequest(int side) {
        return buildFrame(CMD_FIND_WRITE, 1, new byte[]{(byte) side, 0});
    }
    public static byte[] findEarbudsStopRequest(int side) {
        return buildFrame(CMD_FIND_WRITE, 1, new byte[]{(byte) side, 1});
    }

    // Sound quality preference: read 2BA3 resp p2, write 2BA2 p1
    // 1 = quality (LDAC-leaning), 0 = connectivity (AAC-leaning)
    public static byte[] sqpReadRequest() {
        return buildFrame(CMD_SQP_READ, 1, new byte[0]);
    }
    public static byte[] sqpSetRequest(boolean quality) {
        return buildFrame(CMD_SQP_WRITE, 1, new byte[]{(byte) (quality ? 1 : 0)});
    }
    public static int parseSqp(Frame f) {
        byte[] v = f.param(2);
        return v.length == 1 ? v[0] : -1;
    }

    // Spatial audio: 2BB4, p1=24 feature id
    // mode p2: 0=off 2=fixed 1=head tracking; effect p3: 0..3
    public static byte[] spatialReadRequest() {
        return buildFrame(CMD_SPATIAL, 1, new byte[]{24}, 2, new byte[0], 3, new byte[0]);
    }
    public static byte[] spatialSetRequest(boolean on) {
        return buildFrame(CMD_SPATIAL, 1, new byte[]{24},
                2, new byte[]{(byte) (on ? 2 : 0)});
    }
    public static int parseSpatial(Frame f) {
        byte[] v = f.param(2);
        return v.length == 1 ? (v[0] & 0xFF) : -1;
    }

    // ---- Pinch gesture (write-only): 2B92 p1=slot p2=2 p3=p4=action ----
    // slots 0=once 1=twice 2=thrice; enabled actions 2/4/3; disabled 0xFF
    public static byte[] pinchSetRequest(int slot, boolean enabled) {
        int action = enabled ? (slot == 0 ? 2 : slot == 1 ? 4 : 3) : 0xFF;
        return buildFrame(CMD_PINCH_WRITE,
                1, new byte[]{(byte) slot}, 2, new byte[]{2},
                3, new byte[]{(byte) action}, 4, new byte[]{(byte) action});
    }

    public static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte v : data) sb.append(String.format("%02x", v & 0xFF));
        return sb.toString();
    }
}
