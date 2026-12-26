package io.ltr8.datetime;

/**
 * What an offset of zero of a {@code java.time} value means, which the value cannot say: an {@link java.time.OffsetTime}
 * or {@link java.time.OffsetDateTime} at {@link java.time.ZoneOffset#UTC} is one value for {@code Z}, {@code +00:00}
 * and {@code -00:00} alike. A write of {@link TimeFormat} and {@link DateTimeFormat} takes it from the caller, or from
 * the format, {@link #UNKNOWN} until set ({@link TimeFormat.Builder#zeroOffset}), and spells it under the format's
 * {@link ZReading}; a value at any other offset names it, and is written so whichever is given.
 *
 * <p>An {@link java.time.Instant}, which names no offset, is the unknown offset: written as
 * {@code DateTimeFormat.STANDARD.write(sink, instant.atOffset(ZoneOffset.UTC))}.
 */
public enum ZeroOffset {

    /** The offset is known to be zero, UTC the preferred reference: written {@code +00:00} under RFC 9557. */
    KNOWN,

    /** The time is known in UTC and the local offset is not: written {@code Z} under RFC 9557. */
    UNKNOWN
}
