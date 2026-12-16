package io.ltr8.datetime;

/**
 * What an offset of zero of a {@code java.time} value means, which the value cannot say: an {@link java.time.OffsetTime}
 * or {@link java.time.OffsetDateTime} at {@link java.time.ZoneOffset#UTC} is one value for {@code Z}, {@code +00:00}
 * and {@code -00:00} alike. {@link Times#text} and {@link DateTimes#text} take it from the caller, with no default, and
 * write under {@link ZReading#RFC_9557}; a value at any other offset names it, and is written so whichever is given.
 *
 * <p>An {@link java.time.Instant}, which names no offset, is the unknown offset: written as
 * {@code DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN)}.
 */
public enum ZeroOffset {

    /** The offset is known to be zero, UTC the preferred reference: written {@code +00:00}. */
    KNOWN,

    /** The time is known in UTC and the local offset is not: written {@code Z}. */
    UNKNOWN
}
