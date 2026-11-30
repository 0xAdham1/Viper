package com.viper.engine;
import com.viper.engine.payload.CopyOtherPayloadGenerator;
import java.util.*;

/** Streaming attack combinations. Reopens inner sources instead of caching a Cartesian product. */
public final class AttackRunner {
    public List<String> generateRequests(AttackConfig c) { return generateRequests(c, -1); }
    public List<String> generateRequests(AttackConfig c, long max) {
        return generate(c, max).stream().map(GeneratedRequest::request).toList();
    }
    public List<GeneratedRequest> generate(AttackConfig c) { return generate(c, -1); }
    /** Materializing convenience for tests/previews only. Attacks use iterator(). */
    public List<GeneratedRequest> generate(AttackConfig c, long max) {
        List<GeneratedRequest> out = new ArrayList<>();
        try (var it = iterator(c)) {
            while ((max < 0 || out.size() < max) && it.hasNext()) out.add(it.next());
        }
        return out;
    }
    /** -1 means unknown or exceeds signed long; processing may skip values. */
    public long count(AttackConfig c) {
        if (c.positions().isEmpty()) return 0;
        try {
            if (c.mode() == AttackMode.SNIPER || c.mode() == AttackMode.BATTERING_RAM) {
                long n = c.payloadSets().isEmpty() ? 0 : c.payloadSets().get(0).count();
                return n < 0 || n == Long.MAX_VALUE ? -1 : Math.multiplyExact(n, c.mode() == AttackMode.SNIPER ? c.positions().size() : 1);
            }
            long total = c.mode() == AttackMode.PITCHFORK ? Long.MAX_VALUE : 1;
            boolean real = false, unknown = false;
            for (int i = 0; i < c.positions().size(); i++) {
                if (copyMask(c)[i]) continue;
                real = true;
                long n = i < c.payloadSets().size() ? c.payloadSets().get(i).count() : 0;
                if (n == 0) return 0;
                if (n < 0 || n == Long.MAX_VALUE) { unknown = true; continue; }
                total = c.mode() == AttackMode.PITCHFORK ? Math.min(total,n) : Math.multiplyExact(total,n);
            }
            return !real ? 0 : unknown ? -1 : total;
        } catch (ArithmeticException e) { return -1; }
    }
    public CloseableIterator<GeneratedRequest> iterator(AttackConfig c) {
        return new CloseableIterator<>() {
            final int n = c.positions().size();
            final boolean[] copies = copyMask(c);
            final int[] sources = copySources(c);
            final List<CloseableIterator<String>> iterators = new ArrayList<>();
            final String[] values = new String[n];
            boolean initialized, ended, advance;
            int sniperPosition;
            private CloseableIterator<String> open(int pos) {
                return (pos < c.payloadSets().size() ? c.payloadSets().get(pos) : new PayloadSet("", List.of())).iterator();
            }
            private boolean single() { return c.mode() == AttackMode.SNIPER || c.mode() == AttackMode.BATTERING_RAM; }
            public boolean hasNext() {
                if (ended) return false;
                if (!initialized) {
                    initialized = true;
                    if (n == 0) { close(); return false; }
                    if (single()) iterators.add(open(0));
                    else {
                        boolean real = false;
                        for (int i=0;i<n;i++) {
                            iterators.add(copies[i] ? null : open(i));
                            values[i] = "";
                            if (!copies[i]) { real = true; if (!iterators.get(i).hasNext()) { close(); return false; }
                                if (c.mode() == AttackMode.CLUSTER_BOMB) values[i] = iterators.get(i).next(); }
                        }
                        if (!real) { close(); return false; }
                    }
                }
                if (single()) {
                    while (!iterators.get(0).hasNext()) {
                        if (c.mode() != AttackMode.SNIPER || ++sniperPosition >= n) { close(); return false; }
                        iterators.get(0).close(); iterators.set(0,open(0));
                    }
                } else if (c.mode() == AttackMode.PITCHFORK) {
                    for (var it : iterators) if (it != null && !it.hasNext()) { close(); return false; }
                } else if (advance) {
                    advance = false;
                    int i = n-1;
                    for (; i>=0; i--) {
                        if (copies[i]) continue;
                        var it = iterators.get(i);
                        if (it.hasNext()) { values[i] = it.next(); break; }
                        it.close(); it = open(i); iterators.set(i,it);
                        if (!it.hasNext()) { close(); return false; }
                        values[i] = it.next();
                    }
                    if (i < 0) { close(); return false; }
                }
                return true;
            }
            public GeneratedRequest next() {
                if (!hasNext()) throw new NoSuchElementException();
                String[] replacements;
                List<String> payloads;
                if (single()) {
                    String p = iterators.get(0).next();
                    replacements = originalValues(c);
                    if (c.mode() == AttackMode.SNIPER) replacements[sniperPosition] = p;
                    else Arrays.fill(replacements,p);
                    payloads = List.of(p);
                } else {
                    if (c.mode() == AttackMode.PITCHFORK)
                        for (int i=0;i<n;i++) if (!copies[i]) values[i] = iterators.get(i).next();
                    replacements = values.clone(); applyCopies(replacements,copies,sources);
                    payloads = List.of(replacements);
                    advance = true;
                }
                return new GeneratedRequest(payloads,splice(c,replacements));
            }
            public void close() {
                ended = true;
                for (var it : iterators) if (it != null) it.close();
            }
        };
    }
    private boolean[] copyMask(AttackConfig config) {
        List<PayloadPosition> positions = config.positions();
        boolean[] mask = new boolean[positions.size()];
        for (int i = 0; i < positions.size(); i++) {
            if (i < config.payloadSets().size()
                    && config.payloadSets().get(i).generator() instanceof CopyOtherPayloadGenerator) {
                mask[i] = true;
            }
        }
        return mask;
    }

    private int[] copySources(AttackConfig config) {
        List<PayloadPosition> positions = config.positions();
        int[] sources = new int[positions.size()];
        for (int i = 0; i < positions.size(); i++) {
            if (i < config.payloadSets().size()
                    && config.payloadSets().get(i).generator()
                            instanceof CopyOtherPayloadGenerator copy) {
                sources[i] = copy.sourceIndex();
            } else {
                sources[i] = -1;
            }
        }
        return sources;
    }

    // Resolve copy positions to their source's value, tolerating copy-of-copy
    // chains via repeated passes.
    private void applyCopies(String[] replacements, boolean[] isCopy, int[] source) {
        for (int pass = 0; pass < replacements.length; pass++) {
            boolean changed = false;
            for (int pos = 0; pos < replacements.length; pos++) {
                if (!isCopy[pos]) {
                    continue;
                }
                int src = source[pos];
                String value = (src >= 0 && src < replacements.length) ? replacements[src] : "";
                if (!Objects.equals(replacements[pos], value)) {
                    replacements[pos] = value;
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
    }

    // The verbatim base text under each position, used to leave a position
    // untouched (Sniper's non-active positions).
    private String[] originalValues(AttackConfig config) {
        List<PayloadPosition> positions = config.positions();
        String base = config.baseRequest();
        String[] values = new String[positions.size()];
        for (int i = 0; i < positions.size(); i++) {
            PayloadPosition pos = positions.get(i);
            values[i] = base.substring(pos.startIndex(), pos.endIndex());
        }
        return values;
    }

    // Rebuild the request by copying unmarked base text and inserting the given
    // replacement for each position. Positions are assumed non-overlapping and
    // in ascending order of startIndex.
    private String splice(AttackConfig config, String[] replacements) {
        String base = config.baseRequest();
        List<PayloadPosition> positions = config.positions();

        StringBuilder out = new StringBuilder();
        int cursor = 0;
        for (int i = 0; i < positions.size(); i++) {
            PayloadPosition pos = positions.get(i);
            out.append(base, cursor, pos.startIndex());
            out.append(replacements[i]);
            cursor = pos.endIndex();
        }
        out.append(base.substring(cursor));
        return out.toString();
    }
}
