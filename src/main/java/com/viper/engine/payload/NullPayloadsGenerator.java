package com.viper.engine.payload;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Null payloads: empty-string payloads that simply reissue the base request. Either
 * a fixed count, or "continue indefinitely" — bounded internally so materialising
 * generation can't run away (preview also applies its own cap).
 */
public final class NullPayloadsGenerator implements PayloadGenerator {

    /** Safety cap for the "indefinite" mode so generation stays finite. */
    public static final int INDEFINITE_CAP = 100_000;

    private final int count;

    /**
     * @param count      number of empty payloads
     * @param indefinite if true, {@code count} is ignored and {@link #INDEFINITE_CAP}
     *                   payloads are produced
     */
    public NullPayloadsGenerator(int count, boolean indefinite) {
        this.count = indefinite ? INDEFINITE_CAP : Math.max(0, count);
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int index = 0;

            @Override
            public boolean hasNext() {
                return index < count;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                index++;
                return "";
            }
        };
    }

    @Override
    public long estimatedCount() {
        return count;
    }
}
