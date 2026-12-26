package io.ltr8.datetime;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * What a count of seconds from the epoch is besides a format's read and write: {@link #dateTime}, an
 * {@link EpochSecondsValue} that {@link EpochSecondsFormat#readValue(CharSequence, EpochSecondsValue)} may be given,
 * and the text of any count, which no format writes past its bounds. A count is read, and written within a format's
 * bounds, by {@link EpochSecondsFormat}, {@link EpochSecondsFormat#STANDARD} where no option is set.
 *
 * <p>Every function refuses a null argument with a {@link NullPointerException} naming it.
 */
public final class EpochSeconds {

    private EpochSeconds() {
    }

    /**
     * The date-time of the count of {@code seconds}, at {@link ZoneOffset#UTC}, which is the unknown offset, since a
     * count names no offset: an {@link EpochSecondsValue} a format's {@link EpochSecondsFormat#readValue readValue} may
     * be given. {@link DateTimeFormat#STANDARD}'s write writes it, with {@code Z}. A count outside the years 0000 to
     * 9999, which a format admits only where its bounds are set past them, is a date-time all the same, of a year a
     * format's write refuses for {@link DateTimeTextException.Reason#YEAR}: {@code -62167219201} is
     * {@code -0001-12-31T23:59:59Z}, and {@code 999999999999999} of the year 31690708.
     *
     * @throws java.time.DateTimeException if the count is past the years {@link OffsetDateTime} holds, a billion
     *         either side, which no count a format admits is
     */
    public static OffsetDateTime dateTime(long seconds) {
        return OffsetDateTime.of(LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC), ZoneOffset.UTC);
    }

    /**
     * The count of {@code seconds} as text: {@code -} before a negative count, then its digits with no leading zero,
     * and {@code 0} for zero. Every count has a text, and this writes it: a format reads back those within its
     * bounds, and writes only those, so that a count past {@code 999999999999999}, the widest bound, is written here
     * alone.
     */
    public static String text(long seconds) {
        return EpochSecondsGrammar.text(seconds);
    }

    /**
     * The count of seconds of {@code instant} as text, as {@link #text(long)} writes it.
     *
     * @throws EpochSecondsTextException for {@link EpochSecondsTextException.Reason#FRACTION}, if the instant is not a
     *         whole number of seconds, which a count cannot spell: it is refused rather than cut to one
     * @throws NullPointerException if {@code instant} is null
     */
    public static String text(Instant instant) {
        if (instant.getNano() != 0) {
            throw new EpochSecondsTextException(EpochSecondsTextException.Reason.FRACTION);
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
}
