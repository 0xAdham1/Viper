package com.viper.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Burp-Intruder-style payload markers: payload positions are expressed as pairs
 * of the {@code §} delimiter inside the request text itself. The text between a
 * pair of {@code §}s is a position; everything else is literal request content.
 *
 * <p>This lets the request stay freely editable — positions are defined by the
 * markers in the text, so hand-editing can't drift stored offsets.
 */
public final class PayloadMarkers {

    /** The position delimiter, matching Burp Intruder. */
    public static final char DELIM = '§';  // §

    private static final Pattern PARAM_VALUE = Pattern.compile("=([^&\\s;§]+)");

    private PayloadMarkers() {
    }

    /** The base request (markers removed) plus the derived positions against it. */
    public record Marked(String base, List<PayloadPosition> positions) {
        public Marked {
            positions = List.copyOf(positions);
        }
    }

    /**
     * Parse marked text into its base request and payload positions. Unbalanced
     * trailing markers are ignored.
     */
    public static Marked parse(String marked) {
        StringBuilder base = new StringBuilder(marked.length());
        List<PayloadPosition> positions = new ArrayList<>();
        int openIndex = -1;
        for (int i = 0; i < marked.length(); i++) {
            char c = marked.charAt(i);
            if (c == DELIM) {
                if (openIndex < 0) {
                    openIndex = base.length();
                } else {
                    positions.add(new PayloadPosition(openIndex, base.length()));
                    openIndex = -1;
                }
            } else {
                base.append(c);
            }
        }
        return new Marked(base.toString(), positions);
    }

    /** Number of complete positions in the marked text. */
    public static int countPositions(String marked) {
        return parse(marked).positions().size();
    }

    /** Remove all markers, yielding the plain base request. */
    public static String strip(String marked) {
        return marked.replace(String.valueOf(DELIM), "");
    }

    /**
     * Wrap the half-open selection {@code [start, end)} of {@code text} in a pair
     * of markers. Returns the text unchanged if the selection is empty.
     */
    public static String wrapSelection(String text, int start, int end) {
        if (end <= start || start < 0 || end > text.length()) {
            return text;
        }
        return text.substring(0, start) + DELIM + text.substring(start, end) + DELIM
                + text.substring(end);
    }

    /**
     * Auto-mark every {@code name=value} parameter value (query, body, cookies)
     * in an unmarked base request, wrapping each value in markers — the "Auto §"
     * behaviour.
     */
    public static String autoMark(String base) {
        Matcher matcher = PARAM_VALUE.matcher(strip(base));
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(sb,
                    Matcher.quoteReplacement("=" + DELIM + matcher.group(1) + DELIM));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
