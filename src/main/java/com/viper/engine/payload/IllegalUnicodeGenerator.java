package com.viper.engine.payload;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Illegal Unicode: for each list item, replaces occurrences of a match character
 * with overlong (illegal) UTF-8 encodings of a replacement character, one payload
 * per encoding byte-length (2..maxBytes).
 */
public final class IllegalUnicodeGenerator implements PayloadGenerator {

    private static final int[] LEAD_PREFIX = {0, 0, 0xC0, 0xE0, 0xF0, 0xF8, 0xFC};

    private final List<String> items;
    private final char matchChar;
    private final int replacementCodePoint;
    private final int maxBytes;
    private final boolean lowercaseHex;
    private final boolean percentPrefix;

    public IllegalUnicodeGenerator(List<String> items, char matchChar, int replacementCodePoint,
                                   int maxBytes, boolean lowercaseHex, boolean percentPrefix) {
        this.items = List.copyOf(items);
        this.matchChar = matchChar;
        this.replacementCodePoint = replacementCodePoint;
        this.maxBytes = Math.min(6, Math.max(2, maxBytes));
        this.lowercaseHex = lowercaseHex;
        this.percentPrefix = percentPrefix;
    }

    /** Overlong UTF-8 encoding of a code point into exactly {@code n} bytes. */
    static byte[] overlong(int codePoint, int n) {
        byte[] bytes = new byte[n];
        int shift = 0;
        for (int i = n - 1; i >= 1; i--) {
            bytes[i] = (byte) (0x80 | ((codePoint >> shift) & 0x3F));
            shift += 6;
        }
        bytes[0] = (byte) (LEAD_PREFIX[n] | ((codePoint >> shift) & 0xFF));
        return bytes;
    }

    private String format(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        String fmt = lowercaseHex ? "%02x" : "%02X";
        for (byte b : bytes) {
            if (percentPrefix) {
                sb.append('%');
            }
            sb.append(String.format(fmt, b & 0xFF));
        }
        return sb.toString();
    }

    @Override
    public Iterator<String> iterator() {
        List<String> out = new ArrayList<>();
        for (String item : items) {
            for (int n = 2; n <= maxBytes; n++) {
                String encoded = format(overlong(replacementCodePoint, n));
                out.add(item.replace(String.valueOf(matchChar), encoded));
            }
        }
        return out.iterator();
    }

    @Override
    public long estimatedCount() {
        return (long) items.size() * (maxBytes - 1);
    }
}
