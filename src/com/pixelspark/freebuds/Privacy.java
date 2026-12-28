package com.pixelspark.freebuds;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Privacy / sanitising helpers (pure logic, unit-tested).
 *
 * - MAC addresses are masked before anything reaches the diagnostic log,
 *   which users may share for troubleshooting.
 * - Strings coming from the earbuds (model name, firmware version) or
 *   from a Bluetooth device name are untrusted input: they are decoded
 *   as UTF-8, stripped of control and bidirectional-override characters
 *   (which could spoof the UI), and length-capped.
 */
public final class Privacy {
    private Privacy() {}

    private static final Pattern MAC = Pattern.compile(
            "(?i)\\b[0-9a-f]{2}(?:[:-][0-9a-f]{2}){5}\\b");

    /** "AA:BB:CC:DD:12:34" -> "XX:XX:XX:XX:12:34" (last two octets kept
     *  so log lines about the same device stay distinguishable). */
    public static String maskMacAddresses(String text) {
        if (text == null) return "";
        Matcher m = MAC.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String mac = m.group().replace('-', ':').toUpperCase(Locale.US);
            String masked = "XX:XX:XX:XX:" + mac.substring(12);
            m.appendReplacement(sb, Matcher.quoteReplacement(masked));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Decode untrusted device bytes as UTF-8 and sanitise (see below). */
    public static String sanitizeDeviceString(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        String decoded;
        try {
            // Malformed UTF-8 becomes U+FFFD, never an exception.
            decoded = new String(bytes, "UTF-8");
        } catch (Exception e) {
            return "";
        }
        return sanitizeText(decoded, 64);
    }

    /**
     * Strip control characters and Bidi overrides/isolates, collapse
     * whitespace, trim, and cap at maxChars characters.
     */
    public static String sanitizeText(String text, int maxChars) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        boolean lastWasSpace = true; // also trims leading whitespace
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isBidiControl(c) || c == '\uFEFF') continue;
            if (Character.isISOControl(c) || Character.isWhitespace(c)) {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
                continue;
            }
            sb.append(c);
            lastWasSpace = false;
        }
        String out = sb.toString().trim();
        if (out.length() > maxChars) {
            out = out.substring(0, maxChars);
            // Do not leave a dangling high surrogate at the cut.
            if (out.length() > 0
                    && Character.isHighSurrogate(out.charAt(out.length() - 1))) {
                out = out.substring(0, out.length() - 1);
            }
            out = out.trim();
        }
        return out;
    }

    private static boolean isBidiControl(char c) {
        return (c >= '\u202A' && c <= '\u202E')   // embeddings / overrides
                || (c >= '\u2066' && c <= '\u2069') // isolates
                || c == '\u200E' || c == '\u200F'   // LRM / RLM
                || c == '\u061C';                   // Arabic letter mark
    }
}
