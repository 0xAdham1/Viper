package com.viper.engine.payload;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * ECB block shuffler: splits ECB-encrypted input into fixed-size blocks and emits
 * reorderings (permutations) of those blocks. Optional additional encrypted samples
 * contribute extra blocks to the pool. Input/output are either literal bytes or
 * ASCII hex. Permutations are produced lazily in lexicographic order.
 */
public final class EcbBlockShufflerGenerator implements PayloadGenerator {

    public enum Format { LITERAL, ASCII_HEX }

    private final List<byte[]> blocks;
    private final Format format;

    public EcbBlockShufflerGenerator(String input, int blockSize, Format format,
                                     List<String> additionalSamples) {
        this.format = format;
        int size = Math.max(1, blockSize);
        List<byte[]> pool = new ArrayList<>();
        addBlocks(pool, decode(input), size);
        for (String sample : additionalSamples) {
            addBlocks(pool, decode(sample), size);
        }
        this.blocks = pool;
    }

    private byte[] decode(String input) {
        if (format == Format.ASCII_HEX) {
            String hex = input.replaceAll("[^0-9a-fA-F]", "");
            int len = hex.length() - (hex.length() % 2);
            byte[] out = new byte[len / 2];
            for (int i = 0; i < len; i += 2) {
                out[i / 2] = (byte) Integer.parseInt(hex.substring(i, i + 2), 16);
            }
            return out;
        }
        return input.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static void addBlocks(List<byte[]> pool, byte[] data, int size) {
        for (int i = 0; i + size <= data.length; i += size) {
            byte[] block = new byte[size];
            System.arraycopy(data, i, block, 0, size);
            pool.add(block);
        }
    }

    private String render(int[] order) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int index : order) {
            out.write(blocks.get(index), 0, blocks.get(index).length);
        }
        byte[] bytes = out.toByteArray();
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

    // Lexicographic next-permutation on the index array; false when it wraps.
    private static boolean nextPermutation(int[] a) {
        int i = a.length - 2;
        while (i >= 0 && a[i] >= a[i + 1]) {
            i--;
        }
        if (i < 0) {
            return false;
        }
        int j = a.length - 1;
        while (a[j] <= a[i]) {
            j--;
        }
        int tmp = a[i];
        a[i] = a[j];
        a[j] = tmp;
        for (int lo = i + 1, hi = a.length - 1; lo < hi; lo++, hi--) {
            tmp = a[lo];
            a[lo] = a[hi];
            a[hi] = tmp;
        }
        return true;
    }

    @Override
    public Iterator<String> iterator() {
        if (blocks.isEmpty()) {
            return java.util.Collections.emptyIterator();
        }
        return new Iterator<>() {
            private int[] order = firstOrder();
            private boolean done = false;

            private int[] firstOrder() {
                int[] a = new int[blocks.size()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = i;
                }
                return a;
            }

            @Override
            public boolean hasNext() {
                return !done;
            }

            @Override
            public String next() {
                if (done) {
                    throw new NoSuchElementException();
                }
                String value = render(order);
                if (!nextPermutation(order)) {
                    done = true;
                }
                return value;
            }
        };
    }

    @Override
    public long estimatedCount() {
        long factorial = 1;
        for (int i = 2; i <= blocks.size(); i++) {
            factorial *= i;
            if (factorial < 0) {
                return Long.MAX_VALUE;
            }
        }
        return blocks.isEmpty() ? 0 : factorial;
    }
}
