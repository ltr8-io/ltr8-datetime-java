package io.ltr8.datetime;

import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * RFC 3339's {@code full-time} read strictly to an {@link OffsetTime}: {@code HH:MM:SS}, an optional fraction of a
 * second of one to nine digits after a {@code .}, and an offset, {@code Z} or {@code z}, or {@code +HH:MM} or
 * {@code -HH:MM}, its hour {@code 00} to {@code 23} and its minute {@code 00} to {@code 59}. The offset is
 * required.
 *
 * <p><b>The offset is kept as written where {@link java.time.ZoneOffset} holds it, to {@code -18:00} and
 * {@code +18:00}; beyond that the value is returned at {@link java.time.ZoneOffset#UTC}</b>, its local time the time
 * of day the text names in UTC: {@code 21:30:00+20:00} is {@code 01:30:00Z}. The time of day in UTC is the same
 * either way, and it is what {@link TimeParser}'s bounds compare.
 *
 * <p>Two of the times RFC 3339 admits are refused, being outside this library's range, each so that the refusal is
 * never mistaken for one of the form:
 *
 * <ul>
 *   <li><b>A leap second</b>, second {@code 60} ({@link DateTimeSyntaxException.Reason#LEAP_SECOND}). A time of day
 *       here lies on {@code [00:00:00, 24:00:00)}, which a 61st second is not on, so the value could only be another
 *       time; {@link java.time.LocalTime} holds the same range.</li>
 *   <li><b>A fraction of more than nine digits</b>, finer than a nanosecond, whatever the digits are: refused rather
 *       than rounded, for a limit that no option moves ({@link DateTimeLimitException.Limit#FRACTION_LENGTH}).</li>
 * </ul>
 *
 * <p><b>An {@link OffsetTime} holds no mark of the unknown offset</b>, a time known in UTC whose local offset is
 * not: {@code Z}, {@code z}, {@code +00:00} and {@code -00:00} are each read as {@link java.time.ZoneOffset#UTC}.
 * Which of them is the unknown offset is the parser's {@link ZReading}, and a caller's {@link TimeValue} is told it
 * as {@code unknownOffset}; {@link #writeText} writes it back. {@link #text} asks the caller what a zero offset
 * means ({@link ZeroOffset}).
 *
 * <p>Every function refuses a null argument with a {@link NullPointerException} naming it. Text is any
 * {@link CharSequence}, read in place by index: a parse copies none of it, a {@code String} included, unless it
 * throws a refusal, and every form also takes a range {@code [from, to)} of a larger buffer. Text held as ASCII or
 * UTF-8 octets is read in place from a range of a {@code byte[]}. The sequence or array must not change during a
 * call, and nothing retains it after the call returns.
 */
public final class Times {

    /** The most {@link ZoneOffset} holds; beyond it, to RFC 3339's 23:59, a value is made at UTC. */
    private static final int MOST_OFFSET_SECONDS = 18 * 3600;
    private static final int QUARTER_HOUR = 15 * 60;

    /**
     * The offsets of a whole number of quarter hours, each held once it is first read. {@link ZoneOffset} keeps
     * these too, but Java 21 boxes the key it finds one by, 16 bytes on each read. A race stores the one offset the
     * JDK keeps, whose fields are final, so the array needs no lock.
     */
    private static final ZoneOffset[] QUARTER_HOURS = new ZoneOffset[2 * MOST_OFFSET_SECONDS / QUARTER_HOUR + 1];

    private Times() {
    }

    /** The offset of {@code offsetSeconds}, or UTC where it is beyond what {@link ZoneOffset} holds. */
    static ZoneOffset offset(int offsetSeconds) {
        if (beyond(offsetSeconds)) {
            return ZoneOffset.UTC;
        }
        if (offsetSeconds % QUARTER_HOUR != 0) {
            return ZoneOffset.ofTotalSeconds(offsetSeconds);
        }
        int quarter = offsetSeconds / QUARTER_HOUR + MOST_OFFSET_SECONDS / QUARTER_HOUR;
        ZoneOffset offset = QUARTER_HOURS[quarter];
        if (offset == null) {
            offset = ZoneOffset.ofTotalSeconds(offsetSeconds);
            QUARTER_HOURS[quarter] = offset;
        }
        return offset;
    }

    /** Whether {@link #offset} is not the offset of {@code offsetSeconds}, but UTC. */
    static boolean beyond(int offsetSeconds) {
        return Math.abs(offsetSeconds) > MOST_OFFSET_SECONDS;
    }

    /**
     * Reads a time from its text.
     *
     * @param text the text to read; not null
     * @return the time the text names, with the offset it is written in
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetTime parse(CharSequence text) {
        return TimeParser.ANY.parse(text);
    }

    /**
     * Reads a time from the text {@code text} holds over {@code [from, to)}, as {@link #parse(CharSequence)} reads a
     * whole text. A refusal's {@link DateTimeSyntaxException#index()} is into {@code text}, not into the range.
     *
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetTime parse(CharSequence text, int from, int to) {
        return TimeParser.ANY.parse(text, from, to);
    }


    /** The time {@code text} names, or empty where {@link #parse(CharSequence)} would refuse it. */
    public static Optional<OffsetTime> tryParse(CharSequence text) {
        return TimeParser.ANY.tryParse(text);
    }

    /**
     * The time {@code text} names over {@code [from, to)}, or empty where {@link #parse(CharSequence, int, int)}
     * would refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static Optional<OffsetTime> tryParse(CharSequence text, int from, int to) {
        return TimeParser.ANY.tryParse(text, from, to);
    }

    /** Whether {@link #parse(CharSequence)} would return a time. */
    public static boolean isValid(CharSequence text) {
        return TimeParser.ANY.isValid(text);
    }

    /**
     * Whether {@link #parse(CharSequence, int, int)} would return a time.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static boolean isValid(CharSequence text, int from, int to) {
        return TimeParser.ANY.isValid(text, from, to);
    }

    /**
     * Reads a time from the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8:
     * {@link TimeParser#parse(byte[], int, int)} of {@link TimeParser#ANY}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form, or a field is out of its range
     * @throws DateTimeLimitException if its fraction has more than nine digits
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static OffsetTime parse(byte[] text, int from, int to) {
        return TimeParser.ANY.parse(text, from, to);
    }

    /** Whether {@link #parse(byte[], int, int)} would return a time. */
    public static boolean isValid(byte[] text, int from, int to) {
        return TimeParser.ANY.isValid(text, from, to);
    }

    /**
     * The time the fields state, as {@link TimeValue#of} receives them: the {@link TimeValue} of a parser built without
     * {@link TimeParser.Builder#reading}. An offset {@link ZoneOffset} holds is kept, and one beyond it gives the same
     * time of day at UTC.
     *
     * @throws java.time.DateTimeException if a field is outside its range
     */
    public static OffsetTime of(int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        OffsetTime time = OffsetTime.of(hour, minute, second, nano, offset(offsetSeconds));
        return beyond(offsetSeconds) ? time.minusSeconds(offsetSeconds) : time;
    }

    /**
     * {@code time} as RFC 3339's {@code full-time}, under {@link ZReading#RFC_9557}, which {@link #parse(CharSequence)}
     * reads to an equal time: the seconds always written, a fraction in the fewest digits that state it
     * ({@code 12:00:00.5}, never {@code 12:00:00.500}) and none for a whole second. An offset of zero is written as
     * {@code zeroOffset} says it is, {@code Z} where it is {@link ZeroOffset#UNKNOWN} and {@code +00:00} where it is
     * {@link ZeroOffset#KNOWN}; any other offset is written {@code +HH:MM} or {@code -HH:MM}, whichever is given.
     *
     * @throws DateTimeTextException if its offset has a seconds component, which the form cannot spell
     * @throws NullPointerException if an argument is null
     */
    public static String text(OffsetTime time, ZeroOffset zeroOffset) {
        return DateTimeText.time(time, zeroOffset);
    }

    /**
     * Writes the text of the time the fields state, as {@link TimeValue#of} receives them, into {@code destination}
     * from {@code offset}: ASCII octets, written as {@link #text} writes a time, but for an offset of zero, which is
     * written under {@code zReading}. The unknown offset, {@code unknownOffset} set, is {@code Z} under
     * {@link ZReading#RFC_9557} and {@code -00:00} under {@link ZReading#RFC_3339}; a known 0 is {@code +00:00} under
     * the first and {@code Z} under the second. The reading a parser was built with writes back what its text said.
     *
     * @return the index after the last octet written
     * @throws IllegalArgumentException if a field is outside the range a read gives it
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code zReading} or {@code destination} is null
     */
    public static int writeText(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset,
            ZReading zReading, byte[] destination, int offset) {
        return DateTimeText.writeTime(hour, minute, second, nano, offsetSeconds, unknownOffset, zReading, destination,
                offset);
    }

    /**
     * Makes a {@link TimeParser} that admits only the times within the bounds and on the fraction grid given. Each
     * option is unset until given, and a parser with none set admits every time, as {@link TimeParser#ANY} does. Its
     * parser makes the value with {@link #of} and refuses with {@link TimeRefusal#throwing()}, unless
     * {@link TimeParser.Builder#reading} gives it other functions.
     */
    public static TimeParser.Builder<OffsetTime> parser() {
        return new TimeParser.Builder<>(Times::of, TimeRefusal.throwing());
    }
}
