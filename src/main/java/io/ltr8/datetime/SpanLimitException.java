package io.ltr8.datetime;

/**
 * Thrown when a duration or a period is of the form and passes a limit of this library's, which no option moves: the
 * span is stored another way, or read by another reader. {@link #limit()} names the limit, {@link #bound()} its
 * figure and {@link #index()} where the text passes it, each the same in every port of this library; the message is
 * for reading, and may change. It states the limit, its figure and the index, and nothing of the text or the span, so
 * that a refusal is safe to log.
 *
 * <p>A limit is judged where {@link SpanSyntaxException} states, after the form, and the limits in the order they are
 * declared.
 */
public final class SpanLimitException extends SpanParserException {

    /**
     * The limit the span passed, in the order they are judged. A minor version may add a limit; a caller that matches
     * every limit keeps a default arm. A new kind of refusal is a change a caller sees too (see
     * {@link SpanParserException}).
     */
    public enum Limit {

        /**
         * A duration's fraction of more than nine digits, finer than a nanosecond; refused whatever the digits are.
         * The bound is 9, and the index is the tenth digit.
         */
        FRACTION_LENGTH,

        /**
         * A duration whose magnitude is past 2<sup>63</sup> - 1 nanoseconds, the most a signed 64-bit count holds,
         * whatever its sign. The bound is that magnitude, {@link Long#MAX_VALUE}, and the index is the first digit
         * of the component that takes the sum of the components past it.
         */
        MAGNITUDE,

        /**
         * A period whose number of months lies outside {@code -2147483648} to {@code 2147483647}, a signed 32-bit
         * count. The bound is the end of that range the period is past, {@link Integer#MIN_VALUE} or
         * {@link Integer#MAX_VALUE}, and the index is the first digit of the component that takes the sum of the
         * components past it.
         */
        MONTHS_RANGE
    }

    private final Limit limit;
    private final long bound;
    private final int index;

    SpanLimitException(Limit limit, long bound, int index) {
        super(switch (limit) {
            case FRACTION_LENGTH -> "the fraction has more than " + bound + " digits, the next at index " + index
                    + ", finer than a nanosecond";
            case MAGNITUDE -> "the component at index " + index + " takes the magnitude past " + bound
                    + " nanoseconds, 2^63 - 1";
            case MONTHS_RANGE -> "the component at index " + index + " takes the number of months past " + bound
                    + ", the end of a signed 32-bit count";
        });
        this.limit = limit;
        this.bound = bound;
        this.index = index;
    }

    /** The limit the span passed. */
    public Limit limit() {
        return limit;
    }

    /**
     * The figure the span passed, as {@link Limit} gives each: 9 digits for {@link Limit#FRACTION_LENGTH},
     * 2<sup>63</sup> - 1 nanoseconds for {@link Limit#MAGNITUDE}, and -2<sup>31</sup> or 2<sup>31</sup> - 1 months
     * for {@link Limit#MONTHS_RANGE}.
     */
    public long bound() {
        return bound;
    }

    /**
     * The index, from 0, the {@link Limit} names, into the caller's own text, or -1 where it names none: every limit of
     * this version names one.
     */
    public int index() {
        return index;
    }
}
