package com.viper.engine.payload;

import java.util.Iterator;
import java.util.List;

/**
 * Emits a fixed, user-managed list of strings (the classic "one per line"
 * behaviour).
 */
public final class SimpleListGenerator implements PayloadGenerator {

    private final List<String> items;

    public SimpleListGenerator(List<String> items) {
        this.items = List.copyOf(items);
    }

    public List<String> items() {
        return items;
    }

    @Override
    public Iterator<String> iterator() {
        return items.iterator();
    }

    @Override
    public long estimatedCount() {
        return items.size();
    }
}
