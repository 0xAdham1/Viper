package com.viper.engine.payload;

import java.util.Iterator;

/**
 * Produces the raw payloads for one payload set, before any processing rules
 * are applied.
 *
 * <p>Implementations must be <em>re-iterable</em>: every call to
 * {@link #iterator()} returns a fresh, independent iterator over the same
 * logical sequence. This lets the attack runner walk a set more than once (e.g.
 * the inner loops of a cluster-bomb attack) and lets generators stay lazy —
 * large sets (brute force, runtime files) need not be materialised up front.
 */
public interface PayloadGenerator {

    /** A fresh iterator over the raw payloads. */
    Iterator<String> iterator();

    /**
     * Best-effort count of payloads this generator will emit, or {@code -1} when
     * it isn't known without consuming the sequence (e.g. a runtime file).
     */
    default long estimatedCount() {
        return -1;
    }
}
