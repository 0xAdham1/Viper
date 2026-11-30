package com.viper.engine;

import com.viper.engine.payload.PayloadGenerator;
import com.viper.engine.payload.PayloadProcessor;
import com.viper.engine.payload.SimpleListGenerator;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * A named payload set: a {@link PayloadGenerator} that produces raw payloads, an
 * ordered pipeline of {@link PayloadProcessor}s applied to each, and a final set
 * of characters to URL-encode.
 *
 * <p>{@link #resolve(long)} runs the full pipeline (generator → processors →
 * URL-encoding) and returns the final payload strings.
 */
public final class PayloadSet {

    private final String name;
    private final PayloadGenerator generator;
    private final List<PayloadProcessor> processors;
    private final String urlEncodeChars;

    /**
     * Backward-compatible convenience: a plain simple-list set with no
     * processing. Kept so existing callers/tests that pass a raw list still work.
     */
    public PayloadSet(String name, List<String> items) {
        this(name, new SimpleListGenerator(items), List.of(), "");
    }

    public PayloadSet(String name,
                      PayloadGenerator generator,
                      List<PayloadProcessor> processors,
                      String urlEncodeChars) {
        this.name = name;
        this.generator = generator;
        this.processors = List.copyOf(processors);
        this.urlEncodeChars = urlEncodeChars == null ? "" : urlEncodeChars;
    }

    public String name() {
        return name;
    }

    public PayloadGenerator generator() {
        return generator;
    }

    /** Estimated number of raw payloads (before processing may skip some). */
    public long estimatedCount() {
        return generator.estimatedCount();
    }

    /**
     * Run the full pipeline and return the final payloads.
     *
     * @param limit maximum number of final payloads to produce, or a negative
     *              value for no limit. Bounding this keeps preview/generation
     *              from materialising an unbounded set (e.g. brute force).
     */
    public List<String> resolve(long limit) {
        List<String> out = new ArrayList<>();
        try (var it = iterator()) {
            while ((limit < 0 || out.size() < limit) && it.hasNext()) out.add(it.next());
        }
        return out;
    }

    /** Unknown when processing can discard items; never enumerate to count. */
    public long count() { return processors.isEmpty() ? estimatedCount() : -1; }

    public CloseableIterator<String> iterator() {
        Iterator<String> raw = generator.iterator();
        return new CloseableIterator<>() {
            String pending;
            boolean closed;
            public boolean hasNext() {
                while (!closed && pending == null) {
                    if (Thread.currentThread().isInterrupted()) { close(); return false; }
                    if (!raw.hasNext()) { close(); return false; }
                    String value = applyProcessors(raw.next());
                    if (value != null) pending = urlEncode(value, urlEncodeChars);
                }
                return pending != null;
            }
            public String next() {
                if (!hasNext()) throw new java.util.NoSuchElementException();
                String value = pending; pending = null; return value;
            }
            public void close() { if (!closed) { closed = true; pending = null; CloseableIterator.closeIterator(raw); } }
        };
    }

    /** Run the full pipeline with no limit. */
    public List<String> resolve() {
        return resolve(-1);
    }

    private String applyProcessors(String value) {
        for (PayloadProcessor processor : processors) {
            value = processor.process(value);
            if (value == null) {
                return null;
            }
        }
        return value;
    }

    // Percent-encode only the user-specified characters, byte by byte (UTF-8).
    private static String urlEncode(String value, String charsToEncode) {
        if (charsToEncode.isEmpty()) {
            return value;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (charsToEncode.indexOf(c) >= 0) {
                for (byte b : String.valueOf(c).getBytes(StandardCharsets.UTF_8)) {
                    sb.append('%').append(String.format("%02X", b & 0xFF));
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
