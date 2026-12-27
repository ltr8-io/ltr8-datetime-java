package io.ltr8.datetime;

/**
 * Thrown when a time or a date-time is of the form RFC 3339 admits and passes a limit of this library's, which no
 * option moves: the value needs another reader. {@link #limit()} names the limit, {@link #bound()} its figure and
 * {@link #index()} where the text passes it, each the same in every port of this library; the message is for
 * reading, and may change. It states the limit, its figure and the index, and nothing of the text, so that a refusal
 * is safe to log.
 *
 * <p>A limit is judged where {@link DateTimeSyntaxException} states, after the form and before the fields' ranges.
 */
public final class DateTimeLimitException extends DateTimeParserException {

    /**
     * The limit the text passed. A minor version may add a limit; a caller that matches every limit keeps a default
     * arm. A new kind of refusal is a change a caller sees too (see {@link DateTimeParserException}).
     */
    public enum Limit {

        /**
         * A fraction of a second of more than nine digits, which RFC 3339 admits and a nanosecond, the finest
         * resolution {@code java.time} holds, does not; refused whatever the digits are. The bound is 9, and the
         * index is the tenth digit.
         */
        FRACTION_LENGTH
    }

    private final Limit limit;
    private final long bound;
    private final int index;

    DateTimeLimitException(Limit limit, long bound, int index) {
        super(switch (limit) {
            case FRACTION_LENGTH -> "the fraction has more than " + bound + " digits, the next at index " + index
                    + ", finer than a nanosecond, the finest resolution java.time holds";
        });
        this.limit = limit;
        this.bound = bound;
        this.index = index;
    }

    /** The limit the text passed. */
    public Limit limit() {
        return limit;
    }

    /** The figure the text passed, as {@link Limit} gives each: 9 digits for {@link Limit#FRACTION_LENGTH}. */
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
