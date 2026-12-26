package io.ltr8.datetime;

/**
 * What a trailing {@code Z} says of a time or a date-time, which two texts answer differently: whether the offset of
 * zero is known, so that UTC is the preferred reference, or the local offset is unknown, the time being known only in
 * UTC. The instant is the same either way, and so is every bound's answer.
 *
 * <p>A format reads under it ({@link TimeFormat.Builder#zReading}, {@link DateTimeFormat.Builder#zReading}), giving a
 * caller's value function {@code unknownOffset}, and a writer from fields writes under it
 * ({@link Times#writeText}, {@link DateTimes#writeText}). A text read under one reading and written under the same
 * gives back what it said; written under the other, it says something else.
 *
 * <table>
 *   <caption>Each offset of zero, read and written</caption>
 *   <tr><th>Text</th><th>{@link #RFC_9557}</th><th>{@link #RFC_3339}</th></tr>
 *   <tr><td>{@code Z}, {@code z}</td><td>the unknown offset</td><td>a known 0</td></tr>
 *   <tr><td>{@code +00:00}</td><td>a known 0</td><td>a known 0</td></tr>
 *   <tr><td>{@code -00:00}</td><td>the unknown offset</td><td>the unknown offset</td></tr>
 *   <tr><td>The unknown offset is written</td><td>{@code Z}</td><td>{@code -00:00}</td></tr>
 *   <tr><td>A known 0 is written</td><td>{@code +00:00}</td><td>{@code Z}</td></tr>
 * </table>
 */
public enum ZReading {

    /**
     * RFC 9557 §2.2's, the default: {@code Z} says that the time is known in UTC and the local offset is not, as
     * {@code -00:00} does, and {@code +00:00} alone says that UTC is the preferred reference.
     */
    RFC_9557,

    /**
     * RFC 3339 §4.3's, as first written: {@code Z} and {@code +00:00} say that UTC is the preferred reference, and
     * {@code -00:00} alone that the local offset is not known.
     */
    RFC_3339
}
