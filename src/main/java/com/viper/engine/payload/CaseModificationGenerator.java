package com.viper.engine.payload;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Case modification: applies a single case transform to each list item, discarding
 * duplicates.
 */
public final class CaseModificationGenerator implements PayloadGenerator {

    public enum Mode {
        NO_CHANGE,
        TO_LOWER,
        TO_UPPER,
        /** First character upper, the rest lower. */
        TO_PROPERNAME,
        /** First character upper, the rest unchanged. */
        TO_PROPER_NAME
    }

    private List<String> variants;
    private final List<String> items;
    private final Mode mode;

    public CaseModificationGenerator(List<String> items, Mode mode) {
        this.items=List.copyOf(items); this.mode=mode;
    }
    private synchronized void prepare() {
        if(variants!=null)return;
        Set<String> unique = new LinkedHashSet<>();
        for (String item : items) {
            unique.add(apply(item, mode));
        }
        this.variants = new ArrayList<>(unique);
    }

    private static String apply(String item, Mode mode) {
        if (item.isEmpty()) {
            return item;
        }
        return switch (mode) {
            case NO_CHANGE -> item;
            case TO_LOWER -> item.toLowerCase();
            case TO_UPPER -> item.toUpperCase();
            case TO_PROPERNAME -> Character.toUpperCase(item.charAt(0)) + item.substring(1).toLowerCase();
            case TO_PROPER_NAME -> Character.toUpperCase(item.charAt(0)) + item.substring(1);
        };
    }

    @Override
    public Iterator<String> iterator() {
        prepare(); return variants.iterator();
    }

    @Override
    public long estimatedCount() {
        return -1; // deduplication requires buffering; do not perform it on the EDT
    }
}
