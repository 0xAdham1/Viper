package com.viper.engine.payload;

/**
 * A single payload processing rule. Processors run in order; each transforms the
 * payload string produced by the previous one.
 *
 * <p>Returning {@code null} signals "skip this payload entirely" — the runner
 * drops it and moves on (used by the "Skip if matches regex" rule).
 */
@FunctionalInterface
public interface PayloadProcessor {

    /**
     * @param payload the payload as produced by the previous processor
     * @return the transformed payload, or {@code null} to drop the payload
     */
    String process(String payload);
}
