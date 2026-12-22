package io.ltr8.datetime;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A count of seconds from the epoch, 1970-01-01T00:00:00Z, leap seconds not counted, as POSIX counts them, read
 * strictly and answered three ways: as an {@link Instant}, by {@link #parse}; as the count, a {@code long}, by
 * {@link #parseLong}; and as the count's text, by {@link #parseText}. RFC 9651's Date after its {@code @}, and RFC
 * 7519's NumericDate without a fraction, are of this form. A parser of {@code allowLeadingZeros(true)},
 * {@code maxDigits(15)} and the widest bounds reads RFC 9651's Date after its {@code @}, its fifteen digits counted by
 * {@link EpochSecondsParser.Builder#maxDigits}.
 *
 * <p><b>The form is {@code ["-"] 1*DIGIT}</b>: an optional {@code -}, then one or more of {@code 0} to {@code 9}, and
 * nothing else: no {@code +}, no fraction, no exponent, no space, and no leading {@code 0} unless a parser allows
 * them ({@link EpochSecondsParser.Builder#allowLeadingZeros}). {@code -0} is 0. The one reason a text is refused for
 * is {@link DateTimeSyntaxException.Reason#DIGIT}, at the first character where a digit belongs and is not, or, where
 * leading zeros are not allowed, at the character after a {@code 0} that leads more: {@code 007} is refused at index
 * 1. The digits are read by this library, as it reads every other digit.
 *
 * <p><b>The count is held to the years 0000 to 9999 of the other formats</b>, {@code -62167219200} to
 * {@code 253402300799}, and a text naming one outside is refused by an {@link EpochSecondsConstraintException},
 * {@code MIN} or {@code MAX}: {@link #parser()} makes a parser of other bounds, to {@code -999999999999999} and
 * {@code 999999999999999} seconds, the fifteen digits of RFC 9651's {@code sf-integer}, some 31.7 million years either
 * side. A count of more digits is refused for its bound whatever its digits are, and never wraps.
 *
 * <p><b>A text has at most 64 code points</b>, and a longer one is refused whatever it spells, by an
 * {@link EpochSecondsConstraintException}: leading zeros, where a parser allows them, leave a count's text of any
 * length. A parser may set another bound, 512 at most. A count is written whatever its length.
 *
 * <p>Every function refuses a null argument with a {@link NullPointerException} naming it. Text is any
 * {@link CharSequence}, read in place by index: a parse copies none of it, a {@code String} included, unless it
 * throws a refusal, and every form also takes a range {@code [from, to)} of a larger buffer. Text held as ASCII or
 * UTF-8 octets is read in place from a range of a {@code byte[]}. The sequence or array must not change during a
 * call, and nothing retains it after the call returns.
 */
public final class EpochSeconds {

    private EpochSeconds() {
    }

    /**
     * Reads a count of seconds from its text, as an instant.
     *
     * @param text the text to read; not null
     * @return the instant the count names
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws NullPointerException if {@code text} is null
     */
    public static Instant parse(CharSequence text) {
        return EpochSecondsParser.ANY.parse(text);
    }

    /**
     * Reads a count of seconds from the text {@code text} holds over {@code [from, to)}, as {@link #parse(CharSequence)}
     * reads a whole text. A refusal's {@link DateTimeSyntaxException#index()} is into {@code text}, not into the
     * range.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static Instant parse(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.parse(text, from, to);
    }

    /**
     * Reads a count of seconds from the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8:
     * {@link EpochSecondsParser#parse(byte[], int, int)} of {@link EpochSecondsParser#ANY}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static Instant parse(byte[] text, int from, int to) {
        return EpochSecondsParser.ANY.parse(text, from, to);
    }

    /**
     * Reads a count of seconds from its text, as the count, allocating nothing.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws NullPointerException if {@code text} is null
     */
    public static long parseLong(CharSequence text) {
        return EpochSecondsParser.ANY.parseLong(text);
    }

    /**
     * {@link #parseLong(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static long parseLong(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.parseLong(text, from, to);
    }

    /**
     * {@link #parseLong(CharSequence)} of the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static long parseLong(byte[] text, int from, int to) {
        return EpochSecondsParser.ANY.parseLong(text, from, to);
    }

    /**
     * Reads a count of seconds from its text, as the count's text, {@link #text(long)} of it: {@code -0} is
     * {@code 0}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseText(CharSequence text) {
        return EpochSecondsParser.ANY.parseText(text);
    }

    /**
     * {@link #parseText(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseText(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.parseText(text, from, to);
    }

    /**
     * {@link #parseText(CharSequence)} of the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8.
     *
     * @throws DateTimeSyntaxException if the text is not of the form
     * @throws EpochSecondsConstraintException if the count is outside the years 0000 to 9999, or the text is longer
     *         than 64 code points
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseText(byte[] text, int from, int to) {
        return EpochSecondsParser.ANY.parseText(text, from, to);
    }

    /** The instant {@code text} names, or empty where {@link #parse(CharSequence)} would refuse it. */
    public static Optional<Instant> tryParse(CharSequence text) {
        return EpochSecondsParser.ANY.tryParse(text);
    }

    /**
     * The instant {@code text} names over {@code [from, to)}, or empty where {@link #parse(CharSequence, int, int)}
     * would refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static Optional<Instant> tryParse(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.tryParse(text, from, to);
    }

    /** The count {@code text} names, or empty where {@link #parseLong(CharSequence)} would refuse it. */
    public static OptionalLong tryParseLong(CharSequence text) {
        return EpochSecondsParser.ANY.tryParseLong(text);
    }

    /**
     * The count {@code text} names over {@code [from, to)}, or empty where
     * {@link #parseLong(CharSequence, int, int)} would refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static OptionalLong tryParseLong(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.tryParseLong(text, from, to);
    }

    /** The count's text, or empty where {@link #parseText(CharSequence)} would refuse it. */
    public static Optional<String> tryParseText(CharSequence text) {
        return EpochSecondsParser.ANY.tryParseText(text);
    }

    /**
     * The count's text over {@code [from, to)}, or empty where {@link #parseText(CharSequence, int, int)} would
     * refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static Optional<String> tryParseText(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.tryParseText(text, from, to);
    }

    /** Whether {@link #parse(CharSequence)} would return an instant. */
    public static boolean isValid(CharSequence text) {
        return EpochSecondsParser.ANY.isValid(text);
    }

    /**
     * Whether {@link #parse(CharSequence, int, int)} would return an instant.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public static boolean isValid(CharSequence text, int from, int to) {
        return EpochSecondsParser.ANY.isValid(text, from, to);
    }

    /** Whether {@link #parse(byte[], int, int)} would return an instant. */
    public static boolean isValid(byte[] text, int from, int to) {
        return EpochSecondsParser.ANY.isValid(text, from, to);
    }

    /**
     * The date-time of the count of {@code seconds}, at {@link ZoneOffset#UTC}, which is the unknown offset, since a
     * count names no offset: an {@link EpochSecondsValue} a parser may be built {@link EpochSecondsParser.Builder#reading
     * reading}. {@code DateTimes.text(dateTime, ZeroOffset.UNKNOWN)} writes it, with {@code Z}. A count outside the
     * years 0000 to 9999, which a parser admits only where its bounds are set past them, is a date-time all the same,
     * of a year {@link DateTimes#text} refuses for {@link DateTimeTextException.Reason#YEAR}: {@code -62167219201} is
     * {@code -0001-12-31T23:59:59Z}, and {@code 999999999999999} of the year 31690708.
     *
     * @throws java.time.DateTimeException if the count is past the years {@link OffsetDateTime} holds, a billion
     *         either side, which no count a parser admits is
     */
    public static OffsetDateTime dateTime(long seconds) {
        return OffsetDateTime.of(LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC), ZoneOffset.UTC);
    }

    /**
     * The count of {@code seconds} as text: {@code -} before a negative count, then its digits with no leading zero,
     * and {@code 0} for zero. Every count has a text; a parser reads back those within its bounds.
     */
    public static String text(long seconds) {
        return EpochSecondsGrammar.text(seconds);
    }

    /**
     * The count of seconds of {@code instant} as text, as {@link #text(long)} writes it.
     *
     * @throws DateTimeTextException for {@link DateTimeTextException.Reason#FRACTION}, if the instant is not a whole
     *         number of seconds, which a count cannot spell: it is refused rather than cut to one
     * @throws NullPointerException if {@code instant} is null
     */
    public static String text(Instant instant) {
        if (instant.getNano() != 0) {
            throw new DateTimeTextException(DateTimeTextException.Reason.FRACTION);
        }
        return EpochSecondsGrammar.text(instant.getEpochSecond());
    }

    /**
     * Writes the text of the count of {@code seconds} into {@code destination} from {@code offset}: ASCII octets,
     * as {@link #text(long)} writes it.
     *
     * @return the index after the last octet written
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public static int writeText(long seconds, byte[] destination, int offset) {
        return EpochSecondsGrammar.write(seconds, destination, offset);
    }

    /**
     * Makes an {@link EpochSecondsParser} that admits only the texts of the lengths given, and the counts within the
     * bounds given. Each option is unset until given but for {@code maxLength}, which is 64, and the bounds of a side,
     * which are the years 0000 to 9999; a parser with none set admits what {@link EpochSecondsParser#ANY} does. Its
     * parser makes an {@link Instant} with {@link Instant#ofEpochSecond(long)} and refuses with
     * {@link EpochSecondsRefusal#throwing()}, unless {@link EpochSecondsParser.Builder#reading} gives it other
     * functions.
     */
    public static EpochSecondsParser.Builder<Instant> parser() {
        return new EpochSecondsParser.Builder<>(Instant::ofEpochSecond, EpochSecondsRefusal.throwing());
    }
}
