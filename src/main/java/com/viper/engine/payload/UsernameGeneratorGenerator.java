package com.viper.engine.payload;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Username generator: derives candidate usernames from a name or email via common
 * schemes (first, last, first.last, jsmith, …), lower-cased and de-duplicated, up
 * to a per-item cap.
 */
public final class UsernameGeneratorGenerator implements PayloadGenerator {

    private List<String> usernames;
    private final List<String> inputs;
    private final int maxPerItem;

    public UsernameGeneratorGenerator(List<String> inputs, int maxPerItem) {
        this.inputs=List.copyOf(inputs); this.maxPerItem=maxPerItem;
    }
    private synchronized void prepare() {
        if(usernames!=null)return;
        Set<String> all = new LinkedHashSet<>();
        for (String input : inputs) {
            all.addAll(schemesFor(input, Math.max(1, maxPerItem)));
        }
        this.usernames = new ArrayList<>(all);
    }

    private static List<String> schemesFor(String input, int cap) {
        String local = input.contains("@") ? input.substring(0, input.indexOf('@')) : input;
        String[] tokens = local.toLowerCase().split("[.\\s_\\-]+");
        List<String> parts = new ArrayList<>();
        for (String t : tokens) {
            if (!t.isEmpty()) {
                parts.add(t);
            }
        }
        Set<String> out = new LinkedHashSet<>();
        if (parts.isEmpty()) {
            return List.of();
        }
        String first = parts.get(0);
        String last = parts.get(parts.size() - 1);
        String fi = first.substring(0, 1);
        String li = last.substring(0, 1);

        out.add(first);
        out.add(last);
        if (parts.size() >= 2) {
            out.add(first + last);
            out.add(first + "." + last);
            out.add(first + "_" + last);
            out.add(fi + last);
            out.add(first + li);
            out.add(last + first);
            out.add(li + first);
            out.add(fi + "." + last);
        }

        List<String> capped = new ArrayList<>();
        for (String u : out) {
            if (capped.size() >= cap) {
                break;
            }
            capped.add(u);
        }
        return capped;
    }

    @Override
    public Iterator<String> iterator() {
        prepare(); return usernames.iterator();
    }

    @Override
    public long estimatedCount() {
        return -1; // deduplication requires buffering; do not perform it on the EDT
    }
}
