package io.ltr8.datetime;

/**
 * Makes the value of a time a read admits, from its fields: given to a format's {@code readValue}, read by read, so
 * that the caller decides what is built. {@link Times#of} is the one {@link TimeFormat#readOffsetTime} makes its value
 * with.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and never
 * for a text it refuses, nor from {@code isValid}. A function that captures nothing and builds nothing makes a read
 * that allocates nothing. {@link TimeFormat}'s write of the parts it receives appends a text that a read hands back to
 * it.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface TimeValue<T> {

    /**
     * The value of the time the fields state: {@code hour} {@code 0} to {@code 23}, {@code minute} and {@code second}
     * {@code 0} to {@code 59}, {@code nano} the fraction in nanoseconds, {@code 0} to {@code 999999999}, and
     * {@code offsetSeconds} the offset as written, east of UTC positive, a whole number of minutes within
     * {@code -23:59} to {@code +23:59}. {@code unknownOffset} is true for the unknown offset, a time known in UTC whose
     * local offset is not, whose {@code offsetSeconds} is 0: {@code -00:00}, and {@code Z} or {@code z} under the
     * format's {@link ZReading#RFC_9557}, the default. What it returns is the read's result. A value function may not
     * answer null: a read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException}, "the value function answered null", so that no read answers null and an empty
     * {@code tryReadValue} is a refusal.
     */
    T of(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset);
}
