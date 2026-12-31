package io.ltr8.datetime;

/**
 * Makes the value of a date-time a read admits, from its fields: given to a format's {@code readValue}, read by read,
 * so that the caller decides what is built. {@link DateTimes#of} is the one {@link DateTimeFormat#readOffsetDateTime}
 * makes its value with.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and never
 * for a text it refuses, nor from {@code isValid}. A function that captures nothing and builds nothing makes a read
 * that allocates nothing. {@link DateTimeFormat}'s write of the parts it receives appends a text that a read hands back
 * to it.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface DateTimeValue<T> {

    /**
     * The value of the date-time the fields state, the date's as {@link DateValue#of} receives them and the time's as
     * {@link TimeValue#of} does: the local date and time as written, and the offset they are written in. What it
     * returns is the read's result. A value function may not answer null: a read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException}, "the value function answered null", so that no
     * read answers null and an empty {@code tryReadValue} is a refusal.
     */
    T of(int year, int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset);
}
