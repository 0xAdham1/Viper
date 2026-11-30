package com.viper.engine.payload;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Character frobber: for each item, walks each character position in turn and
 * increments that character's code by one, producing one payload per position.
 * (e.g. {@code "Get"} → {@code "Het"}, {@code "Gft"}, {@code "Geu"}).
 */
public final class CharacterFrobberGenerator implements PayloadGenerator {

    private final List<String> items;

    public CharacterFrobberGenerator(List<String> items) {
        this.items = List.copyOf(items);
    }

    private static String frob(String item, int position) {
        char[] chars = item.toCharArray();
        chars[position] = (char) (chars[position] + 1);
        return new String(chars);
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int itemIndex = 0;
            private int charIndex = 0;

            @Override
            public boolean hasNext() {
                advance();
                return itemIndex < items.size();
            }

            private void advance() {
                while (itemIndex < items.size() && charIndex >= items.get(itemIndex).length()) {
                    itemIndex++;
                    charIndex = 0;
                }
            }

            @Override
            public String next() {
                advance();
                if (itemIndex >= items.size()) {
                    throw new NoSuchElementException();
                }
                return frob(items.get(itemIndex), charIndex++);
            }
        };
    }

    @Override
    public long estimatedCount() {
        long total = 0;
        for (String item : items) {
            total += item.length();
        }
        return total;
    }
}
