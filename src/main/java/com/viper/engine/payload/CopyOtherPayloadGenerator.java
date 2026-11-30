package com.viper.engine.payload;

import java.util.Iterator;
import java.util.List;

/**
 * Copy other payload: this position's value is the value chosen at another
 * position, per request. It produces no values of its own — the attack runner
 * detects it and substitutes the source position's value at splice time, so it does
 * not add a dimension to the attack-mode combinatorics.
 *
 * @see com.viper.engine.AttackRunner
 */
public final class CopyOtherPayloadGenerator implements PayloadGenerator {

    private final int sourceIndex;  // 0-based position to copy from

    public CopyOtherPayloadGenerator(int sourceIndex) {
        this.sourceIndex = sourceIndex;
    }

    /** 0-based index of the position whose value is copied. */
    public int sourceIndex() {
        return sourceIndex;
    }

    @Override
    public Iterator<String> iterator() {
        // A single placeholder; the runner overwrites it with the source value.
        return List.of("").iterator();
    }

    @Override
    public long estimatedCount() {
        return 1;
    }
}
