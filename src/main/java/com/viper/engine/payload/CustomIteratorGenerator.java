package com.viper.engine.payload;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Custom iterator: up to 8 positions, each with its own item list and an optional
 * separator placed before it. Emits the full product across positions, joining the
 * chosen item from each with the separators. Generated lazily in odometer order.
 */
public final class CustomIteratorGenerator implements PayloadGenerator {

    private final List<List<String>> positions;
    private final List<String> separators;  // separators.get(i) precedes position i (i > 0)

    public CustomIteratorGenerator(List<List<String>> positions, List<String> separators) {
        // Keep only non-empty positions, carrying each one's separator along.
        List<List<String>> keptPositions = new ArrayList<>();
        List<String> keptSeparators = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) {
            if (!positions.get(i).isEmpty()) {
                keptPositions.add(List.copyOf(positions.get(i)));
                keptSeparators.add(i < separators.size() ? separators.get(i) : "");
            }
        }
        this.positions = List.copyOf(keptPositions);
        this.separators = List.copyOf(keptSeparators);
    }

    @Override
    public Iterator<String> iterator() {
        if (positions.isEmpty()) {
            return java.util.Collections.emptyIterator();
        }
        return new Iterator<>() {
            private final int[] indices = new int[positions.size()];
            private boolean done = false;

            @Override
            public boolean hasNext() {
                return !done;
            }

            @Override
            public String next() {
                if (done) {
                    throw new NoSuchElementException();
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < positions.size(); i++) {
                    if (i > 0 && i < separators.size()) {
                        sb.append(separators.get(i));
                    }
                    sb.append(positions.get(i).get(indices[i]));
                }
                advance();
                return sb.toString();
            }

            private void advance() {
                int carry = positions.size() - 1;
                while (carry >= 0) {
                    indices[carry]++;
                    if (indices[carry] < positions.get(carry).size()) {
                        return;
                    }
                    indices[carry] = 0;
                    carry--;
                }
                done = true;
            }
        };
    }

    @Override
    public long estimatedCount() {
        long product = 1;
        for (List<String> position : positions) {
            product *= position.size();
            if (product < 0) {
                return Long.MAX_VALUE;
            }
        }
        return positions.isEmpty() ? 0 : product;
    }
}
