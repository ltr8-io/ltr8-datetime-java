package io.ltr8.datetime;

/**
 * Makes the value of a duration a read admits, from its seconds and nanoseconds: given to a format's {@code readValue},
 * read by read, so that the caller decides what is built. {@code Duration::ofSeconds} is one, and the one
 * {@link DurationFormat#readDuration} makes its value with.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and never
 * for a text it refuses, nor from {@code isValid}. A function that captures nothing and builds nothing makes a read
 * that allocates nothing. {@link DurationFormat}'s write of the parts it receives appends a text that a read hands back
 * to it.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface DurationValue<T> {

    /**
     * The value of the duration of {@code seconds} and {@code nano} nanoseconds, as {@link java.time.Duration} holds
     * one: {@code nano} is {@code 0} to {@code 999999999} and added to {@code seconds}, which carries the sign, so
     * {@code -PT0.5S} is {@code -1} and {@code 500000000}. Its magnitude is at most 2<sup>63</sup> - 1 nanoseconds.
     * What it returns is the read's result. A value function may not answer null: a read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException}, "the value function answered null", so
     * that no read answers null and an empty {@code tryReadValue} is a refusal.
     */
    T of(long seconds, int nano);
}
