package com.viper.engine;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recomputes the {@code Content-Length} header of a raw request so it matches the
 * actual body length. After a payload is spliced into a request, the body length
 * can change while the header still carries the base request's value — a stale
 * {@code Content-Length} can truncate the body or stall the request. This mirrors
 * Burp Intruder's "Update Content-Length header" behaviour.
 *
 * <p>Only an existing {@code Content-Length} header is updated; requests without
 * one (e.g. a bodyless GET) are left untouched.
 */
public final class ContentLength {

    private static final Pattern HEADER =
            Pattern.compile("(?im)^Content-Length:[ \\t]*\\d+[ \\t]*$");

    private ContentLength() {
    }

    /**
     * @return the request with its {@code Content-Length} header set to the real
     *         body byte length, or the request unchanged if it has no body
     *         section or no {@code Content-Length} header.
     */
    public static String update(String request) {
        int separator = request.indexOf("\r\n\r\n");
        int separatorLength = 4;
        if (separator < 0) {
            separator = request.indexOf("\n\n");
            separatorLength = 2;
        }
        if (separator < 0) {
            return request;  // no header/body boundary — nothing to recompute
        }

        String headers = request.substring(0, separator);
        String body = request.substring(separator + separatorLength);

        Matcher matcher = HEADER.matcher(headers);
        if (!matcher.find()) {
            return request;  // no Content-Length header to update
        }

        int bodyLength = body.getBytes(StandardCharsets.ISO_8859_1).length;
        String updatedHeaders = matcher.replaceAll(
                Matcher.quoteReplacement("Content-Length: " + bodyLength));
        return updatedHeaders + request.substring(separator, separator + separatorLength) + body;
    }
}
