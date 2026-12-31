package io.ltr8.datetime;

/**
 * Makes the value of a count of seconds from the epoch a read admits, from the count: given to a format's
 * {@code readValue}, read by read, so that the caller decides what is built.
 * {@link java.time.Instant#ofEpochSecond(long)} is the one {@link EpochSecondsFormat#readInstant} makes its value with,
 * and {@link EpochSeconds#dateTime(long)} is another.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and never
 * for a text it refuses, nor from {@code isValid}. A function that captures nothing and builds nothing makes a read
 * that allocates nothing. {@link EpochSecondsFormat}'s write of the parts it receives appends a text that a read hands
 * back to it.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface EpochSecondsValue<T> {

    /**
     * The value of the count of {@code seconds} from 1970-01-01T00:00:00Z, leap seconds not counted, within the
     * format's bounds. What it returns is the read's result. A value function may not answer null: a read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException}, "the value function
     * answered null", so that no read answers null and an empty {@code tryReadValue} is a refusal.
     */
    T of(long seconds);
}
