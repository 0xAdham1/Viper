package com.viper.engine.payload;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Generates every string over a character set whose length is between
 * {@code minLength} and {@code maxLength} inclusive, in odometer order (shortest
 * first, last character varying fastest). The full set is produced lazily so a
 * large space never has to be materialised.
 */
public final class BruteForcerGenerator implements PayloadGenerator {

    private final char[] charset;
    private final int minLength;
    private final int maxLength;

    public BruteForcerGenerator(String charset, int minLength, int maxLength) {
        this.charset = charset.toCharArray();
        this.minLength = Math.max(0, minLength);
        this.maxLength = Math.max(this.minLength, maxLength);
    }

    @Override
    public Iterator<String> iterator() {
        if (charset.length == 0) {
            return java.util.Collections.emptyIterator();
        }
        return new Iterator<>() {
            private int length = minLength;
            private int[] indices = length == 0 ? new int[0] : new int[length];
            private boolean emittedEmpty = false;

            @Override
            public boolean hasNext() {
                if (length == 0) {
                    return !emittedEmpty && maxLength >= 0;
                }
                return length <= maxLength;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                if (length == 0) {
                    emittedEmpty = true;
                    length = 1;
                    indices = new int[1];
                    return "";
                }
                String value = render();
                increment();
                return value;
            }

            private String render() {
                StringBuilder sb = new StringBuilder(length);
                for (int index : indices) {
                    sb.append(charset[index]);
                }
                return sb.toString();
            }

            // Odometer increment; on overflow, grow to the next length.
            private void increment() {
                int pos = length - 1;
                while (pos >= 0) {
                    indices[pos]++;
                    if (indices[pos] < charset.length) {
                        return;
                    }
                    indices[pos] = 0;
                    pos--;
                }
                length++;
                indices = new int[Math.max(0, length)];
            }
        };
    }

    @Override
    public long estimatedCount() {
        if(charset.length==0)return 0;
        long total=0;
        try {
            for(int len=minLength;len<=maxLength;len++) {
                long combos=1;
                for(int i=0;i<len;i++) combos=Math.multiplyExact(combos,charset.length);
                total=Math.addExact(total,combos);
            }
            return total;
        } catch(ArithmeticException e) { return -1; }
    }
}
