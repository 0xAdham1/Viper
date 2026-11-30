package com.viper.engine;

import burp.api.montoya.http.message.HttpRequestResponse;

import java.util.List;

/**
 * One discrete attack result: everything the results table renders directly
 * (index, payloads, status, length, time, error, grep matches) plus the
 * request/response pair for lazy full display when the row is clicked.
 *
 * <p>Kept as an independent record in the model's backing list so a future
 * clustering/grouping layer can read and group results without reshaping this.
 * The {@link #requestResponse()} is expected to be temp-file-backed (see
 * {@code HttpRequestResponse.copyToTempFile()}) to keep memory reasonable for
 * large attacks.
 *
 * @param error       {@code true} when the request could not be sent / got no
 *                    response (even after retries), so a failed row is visible
 *                    instead of masquerading as a 0-status, 0-length success
 * @param grepMatches one flag per configured {@link GrepMatcher} needle, in the
 *                    same order as {@link GrepMatcher#needles()}
 */
public record AttackResult(
        long index,
        List<String> payloads,
        int statusCode,
        int responseLength,
        long timeMillis,
        boolean error,
        List<Boolean> grepMatches,
        HttpRequestResponse requestResponse,
        Outcome outcome, int attempts, String errorMessage, String attemptedRequest,
        burp.api.montoya.http.message.requests.HttpRequest request, String contentType) {
    public enum Outcome { COMPLETED, FAILED, CANCELLED_BEFORE_SEND, UNCERTAIN }
    public AttackResult(long index, List<String> payloads, int status, int length, long time,
                        boolean error, List<Boolean> matches, HttpRequestResponse rr) {
        this(index,payloads,status,length,time,error,matches,rr,
            error ? Outcome.UNCERTAIN : Outcome.COMPLETED,1,"","",rr == null ? null : rr.request(), "");
    }

    public AttackResult {
        payloads = List.copyOf(payloads);
        grepMatches = List.copyOf(grepMatches);
    }

    /** Payload values joined for the single "Payload(s)" column. */
    public String payloadLabel() {
        return String.join(", ", payloads);
    }
}
