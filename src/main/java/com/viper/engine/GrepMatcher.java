package com.viper.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Burp-Intruder-style "Grep - Match": a fixed, ordered list of needle strings
 * that each response is tested against. Every needle becomes one boolean result
 * per response (and, in the UI, one results-table column), so an anomalous
 * response — the one login attempt that says {@code "Welcome"} instead of
 * {@code "Invalid"}, the one object id that returns {@code "admin"} — stands out
 * at a glance instead of hiding behind an identical status/length.
 *
 * <p>Matching is a plain substring test over the full response text (status
 * line + headers + body). It is intentionally pure and Burp-free so the whole
 * grep pipeline is unit-testable without a running Burp; the executor feeds it
 * {@code response.toString()}.
 */
public final class GrepMatcher {

    private final List<String> needles;
    private final boolean caseSensitive;

    /**
     * @param needles       the match strings; blank entries are dropped so an
     *                      empty line in the config never matches everything
     * @param caseSensitive whether matching respects case
     */
    public GrepMatcher(List<String> needles, boolean caseSensitive) {
        List<String> cleaned = new ArrayList<>();
        for (String needle : needles) {
            if (needle != null && !needle.isEmpty()) {
                cleaned.add(needle);
            }
        }
        this.needles = List.copyOf(cleaned);
        this.caseSensitive = caseSensitive;
    }

    /** The active needles, in order — one results column each. */
    public List<String> needles() {
        return needles;
    }

    /** True when there is nothing to match (no columns to add). */
    public boolean isEmpty() {
        return needles.isEmpty();
    }

    /**
     * Test {@code responseText} against every needle, in order.
     *
     * @return one flag per needle; all {@code false} for a null/empty response
     */
    public List<Boolean> match(String responseText) {
        List<Boolean> flags = new ArrayList<>(needles.size());
        String haystack = responseText == null ? "" : responseText;
        String haystackCmp = caseSensitive ? haystack : haystack.toLowerCase();
        for (String needle : needles) {
            String n = caseSensitive ? needle : needle.toLowerCase();
            flags.add(!haystack.isEmpty() && haystackCmp.contains(n));
        }
        return flags;
    }
}
