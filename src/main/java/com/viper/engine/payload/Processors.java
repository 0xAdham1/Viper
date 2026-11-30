package com.viper.engine.payload;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Factory methods for the built-in {@link PayloadProcessor}s (payload processing
 * rules). Each returns a stateless processor; construction validates arguments
 * up front (e.g. compiling regexes) so misconfiguration fails fast.
 */
public final class Processors {

    private Processors() {
    }

    /** Prepend a literal string. */
    public static PayloadProcessor addPrefix(String prefix) {
        return payload -> prefix + payload;
    }

    /** Append a literal string. */
    public static PayloadProcessor addSuffix(String suffix) {
        return payload -> payload + suffix;
    }

    /** Regex match, replacing every match with a (possibly back-referencing) literal. */
    public static PayloadProcessor matchReplace(String regex, String replacement) {
        Pattern pattern = Pattern.compile(regex);
        return payload -> pattern.matcher(payload).replaceAll(replacement);
    }

    /**
     * Take {@code length} characters starting at {@code offset}. Out-of-range
     * offsets/lengths are clamped, matching Burp's forgiving behaviour.
     */
    public static PayloadProcessor substring(int offset, int length) {
        return payload -> {
            if (offset >= payload.length() || offset < 0) {
                return "";
            }
            int end = length < 0 ? payload.length() : Math.min(payload.length(), offset + length);
            return payload.substring(offset, end);
        };
    }

    /** Encode the whole payload using the given scheme. */
    public static PayloadProcessor encode(EncodingScheme scheme) {
        return payload -> switch (scheme) {
            case URL -> urlEncodeAll(payload);
            case HTML -> htmlEncode(payload);
            case BASE64 -> Base64.getEncoder()
                    .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
            case ASCII_HEX -> asciiHexEncode(payload);
        };
    }

    /** Decode the whole payload using the given scheme. */
    public static PayloadProcessor decode(EncodingScheme scheme) {
        return payload -> switch (scheme) {
            case URL -> urlDecode(payload);
            case HTML -> htmlDecode(payload);
            case BASE64 -> new String(Base64.getDecoder().decode(payload), StandardCharsets.UTF_8);
            case ASCII_HEX -> asciiHexDecode(payload);
        };
    }

    /** Replace the payload with its hex digest under the given algorithm. */
    public static PayloadProcessor hash(HashAlgorithm algorithm) {
        return payload -> {
            try {
                MessageDigest digest = MessageDigest.getInstance(algorithm.jcaName());
                byte[] out = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
                return toHex(out);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("Unsupported hash: " + algorithm, e);
            }
        };
    }

    /** Drop the payload (return {@code null}) if the regex is found within it. */
    public static PayloadProcessor skipIfMatches(String regex) {
        Pattern pattern = Pattern.compile(regex);
        return payload -> pattern.matcher(payload).find() ? null : payload;
    }

    // ------------------------------------------------------------------
    // Encoding helpers
    // ------------------------------------------------------------------

    private static String urlEncodeAll(String value) {
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            sb.append('%').append(String.format("%02X", b & 0xFF));
        }
        return sb.toString();
    }

    private static String urlDecode(String value) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                out.write(Integer.parseInt(value.substring(i + 1, i + 3), 16));
                i += 2;
            } else if (c == '+') {
                out.write(' ');
            } else {
                out.write(c);
            }
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String htmlEncode(String value) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> {
                    if (c > 127) {
                        sb.append("&#").append((int) c).append(';');
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(\\d+);");

    private static String htmlDecode(String value) {
        Matcher matcher = NUMERIC_ENTITY.matcher(value);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            int codePoint = Integer.parseInt(matcher.group(1));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) codePoint)));
        }
        matcher.appendTail(sb);
        return sb.toString()
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&");
    }

    private static String asciiHexEncode(String value) {
        return toHex(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String asciiHexDecode(String value) {
        int len = value.length() - (value.length() % 2);
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) Integer.parseInt(value.substring(i, i + 2), 16);
        }
        return new String(out, StandardCharsets.UTF_8);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
