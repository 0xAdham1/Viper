package com.viper.engine.payload;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Generates date payloads from {@code from} to {@code to} inclusive, advancing
 * by {@code step} units (days/weeks/months/years) and formatting each with a
 * {@link DateTimeFormatter} pattern.
 */
public final class DatesGenerator implements PayloadGenerator {

    public enum Unit { DAYS, WEEKS, MONTHS, YEARS }

    private final LocalDate from;
    private final LocalDate to;
    private final long step;
    private final Unit unit;
    private final DateTimeFormatter formatter;

    public DatesGenerator(LocalDate from, LocalDate to, long step, Unit unit, String pattern) {
        this.from = from;
        this.to = to;
        this.step = step <= 0 ? 1 : step;
        this.unit = unit;
        this.formatter = DateTimeFormatter.ofPattern(pattern);
    }

    private LocalDate advance(LocalDate date) {
        return switch (unit) {
            case DAYS -> date.plusDays(step);
            case WEEKS -> date.plusWeeks(step);
            case MONTHS -> date.plusMonths(step);
            case YEARS -> date.plusYears(step);
        };
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private LocalDate current = from;

            @Override
            public boolean hasNext() {
                return !current.isAfter(to);
            }

            @Override
            public String next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                String value = current.format(formatter);
                current = advance(current);
                return value;
            }
        };
    }

    @Override
    public long estimatedCount() {
        if (from.isAfter(to)) {
            return 0;
        }
        long unitsBetween = switch (unit) {
            case DAYS -> ChronoUnit.DAYS.between(from, to);
            case WEEKS -> ChronoUnit.WEEKS.between(from, to);
            case MONTHS -> ChronoUnit.MONTHS.between(from, to);
            case YEARS -> ChronoUnit.YEARS.between(from, to);
        };
        return unitsBetween / step + 1;
    }
}
