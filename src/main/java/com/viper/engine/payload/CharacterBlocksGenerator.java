package com.viper.engine.payload;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Character blocks: repeats a base string to build blocks of increasing length,
 * from {@code minLength} to {@code maxLength} inclusive in {@code step} increments.
 * Each payload is the base repeated (and truncated) to the target length. Generated
 * lazily.
 */
public final class CharacterBlocksGenerator implements PayloadGenerator {

    private final String base;
    private final int minLength;
    private final int maxLength;
    private final int step;

    public CharacterBlocksGenerator(String base, int minLength, int maxLength, int step) {
        this.base = base.isEmpty() ? " " : base;
        this.minLength = Math.max(0, minLength);
        this.maxLength = Math.max(this.minLength, maxLength);
        this.step = step <= 0 ? 1 : step;
    }

    private String block(int length) {
        StringBuilder sb = new StringBuilder(length);
        while (sb.length() < length) {
            sb.append(base);
        }
        sb.setLength(length);
        return sb.toString();
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int length = minLength;

            @Override
            public boolean hasNext() {
                return length <= maxLength;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                String value = block(length);
                length += step;
                return value;
            }
        };
    }

    @Override
    public long estimatedCount() {
        return (maxLength - minLength) / step + 1;
    }
}
