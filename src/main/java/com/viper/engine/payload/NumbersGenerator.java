package com.viper.engine.payload;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Random;

/**
 * Generates numeric payloads, either a sequential range ({@code from}, {@code to},
 * {@code step}) or a set of random numbers within {@code [from, to]}. Output is
 * formatted with a chosen base (decimal or hex), a minimum integer-digit count
 * (zero padded) and, for decimal, a fixed number of fraction digits.
 */
public final class NumbersGenerator implements PayloadGenerator {

    public enum Mode { SEQUENTIAL, RANDOM }

    public enum Base { DECIMAL, HEX }

    private final long seed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
    private final Mode mode;
    private final BigDecimal from;
    private final BigDecimal to;
    private final BigDecimal step;
    private final Base base;
    private final int minIntegerDigits;
    private final int fractionDigits;

    public NumbersGenerator(Mode mode, BigDecimal from, BigDecimal to, BigDecimal step,
                            Base base, int minIntegerDigits, int fractionDigits) {
        this.mode = mode;
        this.from = from;
        this.to = to;
        this.step = step;
        this.base = base;
        this.minIntegerDigits = Math.max(0, minIntegerDigits);
        this.fractionDigits = Math.max(0, fractionDigits);
    }

    @Override
    public Iterator<String> iterator() {
        long count = count();
        if (mode == Mode.RANDOM) {
            return randomIterator(count);
        }
        return sequentialIterator(count);
    }

    @Override
    public long estimatedCount() {
        return count();
    }

    // Number of values a sequential range would produce; reused as the count of
    // random values so both modes are finite and previewable.
    private long count() {
        if (step.signum() == 0) {
            return 1;
        }
        BigDecimal span = to.subtract(from);
        if (span.signum() != step.signum()) {
            // Range points the wrong way for the step direction.
            return span.signum() == 0 ? 1 : 0;
        }
        try { return span.divide(step, 0, RoundingMode.DOWN).add(BigDecimal.ONE).longValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Numeric range exceeds signed long; narrow the range",e); }
    }

    private Iterator<String> sequentialIterator(long count) {
        return new Iterator<>() {
            private long index = 0;

            @Override
            public boolean hasNext() {
                return index < count;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                BigDecimal value = from.add(step.multiply(BigDecimal.valueOf(index)));
                index++;
                return format(value);
            }
        };
    }

    private Iterator<String> randomIterator(long count) {
        final Random random = new Random(seed);
        final double lo = Math.min(from.doubleValue(), to.doubleValue());
        final double hi = Math.max(from.doubleValue(), to.doubleValue());
        return new Iterator<>() {
            private long index = 0;

            @Override
            public boolean hasNext() {
                return index < count;
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                index++;
                double value = lo + random.nextDouble() * (hi - lo);
                return format(BigDecimal.valueOf(value));
            }
        };
    }

    private String format(BigDecimal value) {
        if (base == Base.HEX) {
            long rounded = value.setScale(0, RoundingMode.HALF_UP).longValueExact();
            String hex = Long.toHexString(rounded);
            return padInteger(hex);
        }
        BigDecimal scaled = value.setScale(fractionDigits, RoundingMode.HALF_UP);
        String plain = scaled.toPlainString();
        int dot = plain.indexOf('.');
        String intPart = dot < 0 ? plain : plain.substring(0, dot);
        String fracPart = dot < 0 ? "" : plain.substring(dot);
        boolean negative = intPart.startsWith("-");
        if (negative) {
            intPart = intPart.substring(1);
        }
        return (negative ? "-" : "") + padInteger(intPart) + fracPart;
    }

    private String padInteger(String digits) {
        StringBuilder sb = new StringBuilder(digits);
        while (sb.length() < minIntegerDigits) {
            sb.insert(0, '0');
        }
        return sb.toString();
    }
}
