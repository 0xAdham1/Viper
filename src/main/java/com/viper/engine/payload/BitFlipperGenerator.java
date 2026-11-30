package com.viper.engine.payload;

import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Bit flipper: flips each bit of the input in turn (LSB→MSB within each byte, byte
 * order left to right), producing one payload per bit. Output can be the raw
 * (literal) string or its ASCII-hex representation. Generated lazily.
 */
public final class BitFlipperGenerator implements PayloadGenerator {

    public enum Format { LITERAL, ASCII_HEX }

    private final byte[] source;
    private final Format format;

    public BitFlipperGenerator(String source, Format format) {
        this.source = source.getBytes(StandardCharsets.ISO_8859_1);
        this.format = format;
    }

    private String render(byte[] bytes) {
        if (format == Format.ASCII_HEX) {
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        }
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int bit = 0;
            private final int totalBits = source.length * 8;

            @Override
            public boolean hasNext() {
                return bit < totalBits;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                byte[] copy = source.clone();
                int byteIndex = bit / 8;
                int bitIndex = bit % 8;  // 0 = LSB
                copy[byteIndex] = (byte) (copy[byteIndex] ^ (1 << bitIndex));
                bit++;
                return render(copy);
            }
        };
    }

    @Override
    public long estimatedCount() {
        return (long) source.length * 8;
    }
}
