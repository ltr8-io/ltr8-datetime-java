package io.ltr8.datetime;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * RFC 3339's {@code date-time} read strictly to an {@link OffsetDateTime}: a date as {@link Dates} reads it,
 * {@code T} or {@code t}, and a time as {@link Times} reads it, offset included. A space in place of the {@code T},
 * which RFC 3339 §5.6 lets an application choose, is refused, and so is every other separator; so are a leap second
 * and a fraction of more than nine digits, for the reasons {@link Times} gives.
 *
 * <p><b>The offset is kept as written where {@link java.time.ZoneOffset} holds it, to {@code -18:00} and
 * {@code +18:00}; beyond that the value is returned at {@link java.time.ZoneOffset#UTC}</b>, the same instant:
 * {@code 2026-01-01T20:00:00+20:00} is {@code 2026-01-01T00:00:00Z}. Its date is then the UTC date, which can lie
 * outside {@code 0000} to {@code 9999}: {@code 0000-01-01T00:00:00+20:00} is {@code -0001-12-31T04:00:00Z}.
 *
 * <p><b>An {@link OffsetDateTime} holds no mark of the unknown offset</b>, as {@link Times} says of a time: the
 * parser's {@link ZReading} says which offset of zero is the unknown offset, a caller's {@link DateTimeValue} is told it
 * as {@code unknownOffset}, and {@link #writeText} writes it back. {@link #text} asks the caller what a zero offset
 * means ({@link ZeroOffset}). An {@link java.time.Instant} names no offset, and is the unknown offset:
 * {@code text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN)}.
 *
 * <p>Every function refuses a null argument with a {@link NullPointerException} naming it. Text is any
 * {@link CharSequence}, read in place by index: a parse copies none of it, a {@code String} included, unless it
 * throws a refusal, and every form also takes a range {@code [from, to)} of a larger buffer. Text held as ASCII or
 * UTF-8 octets is read in place from a range of a {@code byte[]}. The sequence or array must not change during a
 * call, and nothing retains it after the call returns.
 */
public final class DateTimes {

    private DateTimes() {
    }

    /**
     * Reads a date-time from its text.
     *
     * @param text the text to read; not null
     * @return the date-time the text names, with the offset it is written in
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetDateTime parse(CharSequence text) {
        return DateTimeParser.ANY.parse(text);
    }

    /**
     * Reads a date-time from the text {@code text} holds over {@code [from, to)}, as {@link #parse(CharSequence)}
     * reads a whole text. A refusal's {@link DateTimeSyntaxException#index()} is into {@code text}, not into the
     * range.
     *
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetDateTime parse(CharSequence text, int from, int to) {
        return DateTimeParser.ANY.parse(text, from, to);
    }


    /** The date-time {@code text} names, or empty where {@link #parse(CharSequence)} would refuse it. */
    public static Optional<OffsetDateTime> tryParse(CharSequence text) {
        return DateTimeParser.ANY.tryParse(text);
    }

    /**
     * The date-time {@code text} names over {@code [from, to)}, or empty where
     * {@link #parse(CharSequence, int, int)} would refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static Optional<OffsetDateTime> tryParse(CharSequence text, int from, int to) {
        return DateTimeParser.ANY.tryParse(text, from, to);
    }

    /** Whether {@link #parse(CharSequence)} would return a date-time. */
    public static boolean isValid(CharSequence text) {
        return DateTimeParser.ANY.isValid(text);
    }

    /**
     * Whether {@link #parse(CharSequence, int, int)} would return a date-time.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static boolean isValid(CharSequence text, int from, int to) {
        return DateTimeParser.ANY.isValid(text, from, to);
    }

    /**
     * Reads a date-time from the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8:
     * {@link DateTimeParser#parse(byte[], int, int)} of {@link DateTimeParser#ANY}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetDateTime parse(byte[] text, int from, int to) {
        return DateTimeParser.ANY.parse(text, from, to);
    }

    /** Whether {@link #parse(byte[], int, int)} would return a date-time. */
    public static boolean isValid(byte[] text, int from, int to) {
        return DateTimeParser.ANY.isValid(text, from, to);
    }

    /**
     * The date-time the fields state, as {@link DateTimeValue#of} receives them: the {@link DateTimeValue} of a parser
     * built without {@link DateTimeParser.Builder#reading}. An offset {@link ZoneOffset} holds is kept, and one beyond
     * it gives the same instant at UTC.
     *
     * @throws java.time.DateTimeException if a field is outside its range
     */
    public static OffsetDateTime of(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
        OffsetDateTime dateTime = OffsetDateTime.of(year, month, day, hour, minute, second, nano,
                Times.offset(offsetSeconds));
        return Times.beyond(offsetSeconds) ? dateTime.minusSeconds(offsetSeconds) : dateTime;
    }

    /**
     * {@code dateTime} as RFC 3339's {@code date-time}, under {@link ZReading#RFC_9557}, which
     * {@link #parse(CharSequence)} reads to an equal date-time: its date as {@link Dates#text} writes one, {@code T},
     * and its time as {@link Times#text} does, an offset of zero {@code Z} where {@code zeroOffset} is
     * {@link ZeroOffset#UNKNOWN} and {@code +00:00} where it is {@link ZeroOffset#KNOWN}.
     *
     * @throws DateTimeTextException if its year is outside {@code 0000} to {@code 9999}, or its offset has a seconds
     *     component
     * @throws NullPointerException if an argument is null
     */
    public static String text(OffsetDateTime dateTime, ZeroOffset zeroOffset) {
        return DateTimeText.dateTime(dateTime, zeroOffset);
    }

    /**
     * Writes the text of the date-time the fields state, as {@link DateTimeValue#of} receives them, into
     * {@code destination} from {@code offset}: ASCII octets, written as {@link #text} writes a date-time, but for an
     * offset of zero, which is written under {@code zReading}, as {@link Times#writeText} writes it.
     *
     * @return the index after the last octet written
     * @throws IllegalArgumentException if a field is outside the range a read gives it
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code zReading} or {@code destination} is null
     */
    public static int writeText(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset, ZReading zReading, byte[] destination, int offset) {
        return DateTimeText.writeDateTime(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset,
                zReading, destination, offset);
    }

    /**
     * Makes a {@link DateTimeParser} that admits only the date-times within the bounds and on the fraction grid given.
     * Each option is unset until given, and a parser with none set admits every date-time, as
     * {@link DateTimeParser#ANY} does. Its parser makes the value with {@link #of} and refuses with
     * {@link DateTimeRefusal#throwing()}, unless {@link DateTimeParser.Builder#reading} gives it other functions.
     */
    public static DateTimeParser.Builder<OffsetDateTime> parser() {
        return new DateTimeParser.Builder<>(DateTimes::of, DateTimeRefusal.throwing());
    }
}
