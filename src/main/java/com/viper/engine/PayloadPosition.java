package com.viper.engine;

/**
 * A payload insertion point in the base request string, expressed as a
 * half-open range {@code [startIndex, endIndex)} of character offsets.
 *
 * <p>The marked text is {@code baseRequest.substring(startIndex, endIndex)};
 * {@code endIndex} is exclusive, matching {@link String#substring(int, int)}.
 */
public final class PayloadPosition {

    private final int startIndex;
    private final int endIndex;

    public PayloadPosition(int startIndex, int endIndex) {
        if (startIndex < 0 || endIndex < startIndex) {
            throw new IllegalArgumentException(
                    "Invalid position range: [" + startIndex + ", " + endIndex + ")");
        }
        this.startIndex = startIndex;
        this.endIndex = endIndex;
    }

    public int startIndex() {
        return startIndex;
    }

    public int endIndex() {
        return endIndex;
    }

    @Override
    public String toString() {
        return "PayloadPosition[" + startIndex + ", " + endIndex + ")";
    }
}
