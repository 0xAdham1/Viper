package com.viper.engine.payload;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Reads payloads from a file on disk, one per line, lazily at iteration time —
 * the file is opened when iteration starts and read line-by-line, so the whole
 * file is never held in memory.
 */
public final class RuntimeFileGenerator implements PayloadGenerator {

    private final Path path;

    public RuntimeFileGenerator(Path path) {
        this.path = path;
    }

    public Path path() {
        return path;
    }

    @Override
    public Iterator<String> iterator() {
        final BufferedReader reader;
        try {
            reader = Files.newBufferedReader(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot open payload file: " + path, e);
        }
        return new com.viper.engine.CloseableIterator<>() {
            private boolean closed;
            public void close() {
                if (!closed) { closed = true; try { reader.close(); } catch (IOException e) { throw new UncheckedIOException(e); } }
            }
            private String next = advance();

            private String advance() {
                try {
                    String line = reader.readLine();
                    if (line == null) {
                        close();
                    }
                    return line;
                } catch (IOException e) {
                    close();
                    throw new UncheckedIOException("Error reading payload file: " + path, e);
                }
            }

            @Override
            public boolean hasNext() {
                return !closed && next != null;
            }

            @Override
            public String next() {
                if (next == null) {
                    throw new NoSuchElementException();
                }
                String value = next;
                next = advance();
                return value;
            }
        };
    }

    // Count is unknown without reading the file, so stay lazy and report -1.
    @Override
    public long estimatedCount() {
        return -1;
    }
}
