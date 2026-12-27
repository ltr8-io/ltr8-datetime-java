package io.ltr8.datetime;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * What a count of seconds from the epoch is besides a format's read and write: {@link #dateTime}, an
 * {@link EpochSecondsValue} that {@link EpochSecondsFormat#readValue(CharSequence, EpochSecondsValue)} may be given,
 * and the plain writes of a count, which write as {@link EpochSecondsFormat#STANDARD}, the format of no option, writes:
 * a count in the years 0000 to 9999, and no other. A count is read, and written within a format's bounds, by
 * {@link EpochSecondsFormat}; a format whose bounds are set wider writes a count past those years.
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
     * and {@code 0} for zero, as {@link EpochSecondsFormat#STANDARD}'s write appends it. It refuses as that write
     * does: a count before {@code -62167219200}, {@code 0000-01-01T00:00:00Z}, or after {@code 253402300799},
     * {@code 9999-12-31T23:59:59Z}. A format whose bounds are set wider writes such a count.
     *
     * @throws EpochSecondsConstraintException for {@link EpochSecondsConstraintException.Constraint#MIN} or
     *         {@link EpochSecondsConstraintException.Constraint#MAX}, if the count is outside the years 0000 to 9999
     */
    public static String text(long seconds) {
        EpochSecondsFormat.STANDARD.check(seconds);
        return EpochSecondsGrammar.text(seconds);
    }

    /**
     * The count of seconds of {@code instant} as text, as {@link EpochSecondsFormat#STANDARD}'s write appends it: a
     * fraction of a second is refused first, then a count as {@link #text(long)} refuses it.
     *
     * @throws EpochSecondsTextException for {@link EpochSecondsTextException.Reason#FRACTION}, if the instant is not a
     *         whole number of seconds, which a count cannot spell: it is refused rather than cut to one
     * @throws EpochSecondsConstraintException for {@link EpochSecondsConstraintException.Constraint#MIN} or
     *         {@link EpochSecondsConstraintException.Constraint#MAX}, if the count is outside the years 0000 to 9999
     * @throws NullPointerException if {@code instant} is null
     */
    public static String text(Instant instant) {
        if (instant.getNano() != 0) {
            throw new EpochSecondsTextException(EpochSecondsTextException.Reason.FRACTION);
        }
        return text(instant.getEpochSecond());
    }

    /**
     * Writes the text of the count of {@code seconds} into {@code destination} from {@code offset}: ASCII octets,
     * as {@link #text(long)} writes it, under the same refusal, which
     * {@link EpochSecondsFormat#write(byte[], int, long)} of {@link EpochSecondsFormat#STANDARD} gives.
     *
     * @return the index after the last octet written
     * @throws EpochSecondsConstraintException for {@link EpochSecondsConstraintException.Constraint#MIN} or
     *         {@link EpochSecondsConstraintException.Constraint#MAX}, if the count is outside the years 0000 to 9999,
     *         before anything is written
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public static int writeText(long seconds, byte[] destination, int offset) {
        return EpochSecondsFormat.STANDARD.write(destination, offset, seconds);
    }
}
