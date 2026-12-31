package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.TimeConstraintException.Constraint;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads RFC 3339's {@code full-time} and writes it, under one set of options: from {@link #builder()}. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>RFC 3339's {@code full-time} read strictly to an {@link OffsetTime}: {@code HH:MM:SS}, an optional fraction of a
 * second of one to nine digits after a {@code .}, and an offset, {@code Z} or {@code z}, or {@code +HH:MM} or
 * {@code -HH:MM}, its hour {@code 00} to {@code 23} and its minute {@code 00} to {@code 59}. The offset is
 * required.
 *
 * <p><b>The offset is kept as written where {@link java.time.ZoneOffset} holds it, to {@code -18:00} and
 * {@code +18:00}; beyond that the value is returned at {@link java.time.ZoneOffset#UTC}</b>, its local time the time
 * of day the text names in UTC: {@code 21:30:00+20:00} is {@code 01:30:00Z}. The time of day in UTC is the same
 * either way, and it is what {@link TimeFormat}'s bounds compare.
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
 * Which of them is the unknown offset is the format's {@link ZReading}, and a caller's {@link TimeValue} is told it
 * as {@code unknownOffset}; a write of the fields writes it back, and a write of an {@link OffsetTime} takes the
 * format's {@link #zeroOffset()}, or the one given, for what a zero offset
 * means ({@link ZeroOffset}). <b>A {@link LocalTime} is the time of day at UTC</b>: {@link #readLocalTime} answers
 * the time the text names, taken to UTC, so that two texts of one instant of the day read equal, and
 * {@link #write(StringBuilder, LocalTime)} writes it at an offset of zero, under the format's {@code zeroOffset}.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads the form strictly, as above, then judges the time against {@code fractionDigits},
 * then its lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax}.
 * <b>The bounds compare the time of day in UTC</b>, on {@code [00:00:00, 24:00:00)}: the offset is a spelling, so
 * {@code 10:00:00+01:00} and {@code 09:00:00Z} are one time, and {@code 23:30:00-02:00} is {@code 01:30:00Z}, which is
 * before {@code 02:00:00Z}. Each read is named for what it answers: {@link #readOffsetTime}, {@link #readString}, the
 * text as given, and {@link #readValue(CharSequence, TimeValue)}, what the caller's value function makes of the fields,
 * given at the read, {@code unknownOffset} among them under the format's {@link ZReading}. A refused read throws what
 * the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. Every time read is written: one read at an offset past ±18:00 is held at
 * UTC, and written so.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same value: the
 * seconds always, a fraction in the fewest digits that state it and none for a whole second, and the offset, an offset
 * of zero spelt under the format's {@link ZReading}. It refuses where that read would refuse the text, and a value the
 * form has no text for, through the format's {@link WriteRefusal}, and the sink is then as it was. A write of a
 * {@code String} appends it as given, where a read of it would succeed. A write of the parts also writes into a
 * {@code byte[]}, from an offset, and answers the index after the text, under the same refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class TimeFormat {

    /**
     * The standard's reading, the format of every time: no option set, {@link ZReading#RFC_9557}, and the library's
     * refusals.
     */
    public static final TimeFormat STANDARD = builder().build();

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long NANOS_PER_DAY = 86_400L * NANOS_PER_SECOND;
    private static final int MOST_OFFSET_SECONDS = 23 * 3600 + 59 * 60;

    private static final TimeValue<OffsetTime> OFFSET_TIME = Times::of;
    private static final TimeValue<LocalTime> LOCAL_TIME_AT_UTC = (hour, minute, second, nano, offsetSeconds,
            unknownOffset) -> LocalTime.ofNanoOfDay(utcNanoOfDay(hour, minute, second, nano, offsetSeconds));
    private static final TimeValue<Boolean> ADMITTED = (hour, minute, second, nano, offsetSeconds, unknownOffset) ->
            Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    /** Each null where unset. */
    private final OffsetTime min;
    private final OffsetTime exclusiveMin;
    private final OffsetTime max;
    private final OffsetTime exclusiveMax;
    private final Long fractionDigits;
    private final int fractionStep;
    private final ZReading zReading;
    private final ZeroOffset zeroOffset;
    /** Each bound as {@link #utcNanoOfDay} orders it, so that a time read is judged on its fields. */
    private final long minUtc;
    private final long exclusiveMinUtc;
    private final long maxUtc;
    private final long exclusiveMaxUtc;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private TimeFormat(Builder builder, int fractionStep) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.fractionDigits = builder.fractionDigits;
        this.fractionStep = fractionStep;
        this.zReading = builder.zReading;
        this.zeroOffset = builder.zeroOffset;
        this.minUtc = min == null ? Long.MIN_VALUE : utcNanoOfDay(min);
        this.exclusiveMinUtc = exclusiveMin == null ? Long.MIN_VALUE : utcNanoOfDay(exclusiveMin);
        this.maxUtc = max == null ? Long.MAX_VALUE : utcNanoOfDay(max);
        this.exclusiveMaxUtc = exclusiveMax == null ? Long.MAX_VALUE : utcNanoOfDay(exclusiveMax);
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of RFC 3339's {@code full-time}, no option set, {@link ZReading#RFC_9557}, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readOffsetTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public OffsetTime readOffsetTime(CharSequence text) {
        return readOffsetTime(text, 0, Formats.length(text));
    }

    /**
     * The time {@code [from, to)} of {@code text} names, if the options admit it, with the offset it is written in
     * where {@link java.time.ZoneOffset} holds it, and otherwise the same time of day at UTC.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link DateTimeSyntaxException}, a {@link TimeConstraintException} or a {@link DateTimeLimitException},
     *         where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public OffsetTime readOffsetTime(CharSequence text, int from, int to) {
        return (OffsetTime) judged(Formats.checked(text, from, to), from, to, OFFSET_TIME, READ);
    }

    /**
     * As {@link #readOffsetTime(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets.
     */
    public OffsetTime readOffsetTime(byte[] text, int from, int to) {
        return (OffsetTime) judged(Formats.checked(text, from, to), from, to, OFFSET_TIME, READ);
    }

    /** As {@link #readLocalTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public LocalTime readLocalTime(CharSequence text) {
        return readLocalTime(text, 0, Formats.length(text));
    }

    /**
     * The time of day at UTC that {@code [from, to)} of {@code text} names, if the options admit it, under the same
     * refusals as {@link #readOffsetTime(CharSequence, int, int)}: {@code 10:15:30+05:30} is {@code 04:45:30}, and
     * {@code 01:00:00+02:00} is {@code 23:00:00}, the day being no part of a time. The offset is lost, and every
     * offset to ±23:59 is read.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, as the read of an {@link OffsetTime}
     *         refuses
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public LocalTime readLocalTime(CharSequence text, int from, int to) {
        return (LocalTime) judged(Formats.checked(text, from, to), from, to, LOCAL_TIME_AT_UTC, READ);
    }

    /** As {@link #readLocalTime(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public LocalTime readLocalTime(byte[] text, int from, int to) {
        return (LocalTime) judged(Formats.checked(text, from, to), from, to, LOCAL_TIME_AT_UTC, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, TimeValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, TimeValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the fields of the time {@code [from, to)} of {@code text} names, if the options admit
     * it. The options are judged before {@code value} is called, so a refused time is never made; what it returns or
     * throws is the read's. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, TimeValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, TimeValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, TimeValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readOffsetTime(CharSequence, int, int)} would
     * read it: judged by every option, and refused as that read refuses it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        judged(Formats.checked(text, from, to), from, to, ADMITTED, READ);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public String readString(byte[] text, int from, int to) {
        judged(Formats.checked(text, from, to), from, to, ADMITTED, READ);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadOffsetTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<OffsetTime> tryReadOffsetTime(CharSequence text) {
        return tryReadOffsetTime(text, 0, Formats.length(text));
    }

    /**
     * The time {@link #readOffsetTime(CharSequence, int, int)} would answer, or empty where it would refuse the text.
     * The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<OffsetTime> tryReadOffsetTime(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, OFFSET_TIME, QUIET), REFUSED);
    }

    /** As {@link #tryReadOffsetTime(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<OffsetTime> tryReadOffsetTime(byte[] text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, OFFSET_TIME, QUIET), REFUSED);
    }

    /** As {@link #tryReadLocalTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<LocalTime> tryReadLocalTime(CharSequence text) {
        return tryReadLocalTime(text, 0, Formats.length(text));
    }

    /**
     * The time {@link #readLocalTime(CharSequence, int, int)} would answer, or empty where it would refuse the text.
     * The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<LocalTime> tryReadLocalTime(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, LOCAL_TIME_AT_UTC, QUIET), REFUSED);
    }

    /** As {@link #tryReadLocalTime(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<LocalTime> tryReadLocalTime(byte[] text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, LOCAL_TIME_AT_UTC, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, TimeValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, TimeValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, TimeValue)} would answer, or empty where it would refuse the text.
     * The refusal is not called. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, TimeValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /**
     * As {@link #tryReadValue(CharSequence, int, int, TimeValue)}, of the octets {@code [from, to)} of {@code text}.
     */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, TimeValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return judged(Formats.checked(text, from, to), from, to, ADMITTED, QUIET) == REFUSED ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return judged(Formats.checked(text, from, to), from, to, ADMITTED, QUIET) == REFUSED ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would answer a time: no refusal is called, and no exception
     * made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return judged(Formats.checked(text, from, to), from, to, ADMITTED, QUIET) != REFUSED;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return judged(Formats.checked(text, from, to), from, to, ADMITTED, QUIET) != REFUSED;
    }

    /**
     * Whether a write of {@code text} as a {@code String} would succeed: the same answer as {@link #isValid}, since a
     * write of a text writes it as given where the read reads it. It calls neither refusal and makes no exception.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(text);
    }

    /**
     * Whether a write of {@code time}, a time of day at UTC, would succeed, as {@link #isWritable(OffsetTime)} answers
     * it: false only where an option refuses it, since every time of day has a text at an offset of zero.
     *
     * @throws NullPointerException if {@code time} is null
     */
    public boolean isWritable(LocalTime time) {
        Objects.requireNonNull(time, "time");
        return judge(time.getNano(), time.toNanoOfDay()) == null;
    }

    /**
     * Whether a write of {@code time} would succeed: true exactly when the same format's write of it would write it,
     * and false where it would refuse it, for an offset with seconds, which the form cannot spell, or an option. It
     * calls neither refusal, makes no text, and allocates nothing. Every time a read of this format answers is
     * writable.
     *
     * @throws NullPointerException if {@code time} is null
     */
    public boolean isWritable(OffsetTime time) {
        Objects.requireNonNull(time, "time");
        int offsetSeconds = time.getOffset().getTotalSeconds();
        return offsetSeconds % 60 == 0 && judge(time.getNano(), utcNanoOfDay(time.getHour(), time.getMinute(),
                time.getSecond(), time.getNano(), offsetSeconds)) == null;
    }

    /**
     * Whether a write of the parts would succeed, as {@link #isWritable(OffsetTime)} answers it: false too for parts
     * no read hands a value function, which the write refuses as an {@link IllegalArgumentException}.
     */
    public boolean isWritable(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
        return timeFields(hour, minute, second, nano, offsetSeconds) && !(unknownOffset && offsetSeconds != 0)
                && offsetSeconds % 60 == 0 && judge(nano, utcNanoOfDay(hour, minute, second, nano, offsetSeconds)) == null;
    }

    /** Whether the fields are within what a read hands a value function, as {@link #checkTime} judges them. */
    static boolean timeFields(int hour, int minute, int second, int nano, int offsetSeconds) {
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59 && second >= 0 && second <= 59 && nano >= 0
                && nano < NANOS_PER_SECOND && offsetSeconds >= -MOST_OFFSET_SECONDS
                && offsetSeconds <= MOST_OFFSET_SECONDS;
    }

    /** The earliest time of day in UTC admitted, as given, or empty where it is unset. */
    public Optional<OffsetTime> min() {
        return Optional.ofNullable(min);
    }

    /** The time of day in UTC every time admitted is after, as given, or empty where it is unset. */
    public Optional<OffsetTime> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    /** The latest time of day in UTC admitted, as given, or empty where it is unset. */
    public Optional<OffsetTime> max() {
        return Optional.ofNullable(max);
    }

    /** The time of day in UTC every time admitted is before, as given, or empty where it is unset. */
    public Optional<OffsetTime> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    /** The digits of a second a value is held to a whole number of, as given, or empty where it is unset. */
    public OptionalLong fractionDigits() {
        return Options.given(fractionDigits);
    }

    /**
     * What {@code Z} says of a value read, and how a zero offset is written, in force: {@link ZReading#RFC_9557} unless
     * it is set.
     */
    public ZReading zReading() {
        return zReading;
    }

    /**
     * What a write of a value at an offset of zero says of it, where the write is given no {@link ZeroOffset}, in
     * force: {@link ZeroOffset#UNKNOWN} unless it is set.
     */
    public ZeroOffset zeroOffset() {
        return zeroOffset;
    }

    /**
     * Appends {@code time} to {@code sink} as {@link #write(StringBuilder, OffsetTime, ZeroOffset)} does, an offset of zero
     * being the format's {@link #zeroOffset()}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write given a {@code ZeroOffset} does
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, OffsetTime time) {
        write(sink, time, zeroOffset);
    }

    /**
     * Appends {@code time} to {@code sink}, which {@link #readOffsetTime} reads back to an equal time. An offset of
     * zero is the unknown offset where {@code zeroOffset} is {@link ZeroOffset#UNKNOWN}, and a known 0 where it is
     * {@link ZeroOffset#KNOWN}, since the value cannot say which; each is spelt as the format's {@link ZReading}
     * spells it: under {@link ZReading#RFC_9557} the unknown offset {@code Z} and a known 0 {@code +00:00}, under
     * {@link ZReading#RFC_3339} {@code -00:00} and {@code Z}. Any other offset is written {@code +HH:MM} or
     * {@code -HH:MM}, whichever is given.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link DateTimeTextException} for an offset with seconds, which the form cannot spell, or a
     *         {@link TimeConstraintException} for a time the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, OffsetTime time, ZeroOffset zeroOffset) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(zeroOffset, "zeroOffset");
        int offset = time.getOffset().getTotalSeconds();
        write(sink, time.getHour(), time.getMinute(), time.getSecond(), time.getNano(), offset,
                offset == 0 && zeroOffset == ZeroOffset.UNKNOWN, false);
    }

    /**
     * Appends {@code time}, a time of day at UTC, at an offset of zero, which {@link #readLocalTime} reads back to an
     * equal time: the unknown offset where the format's {@link #zeroOffset()} is {@link ZeroOffset#UNKNOWN}, its
     * default, and a known 0 where it is {@link ZeroOffset#KNOWN}, each spelt as the format's {@link ZReading} spells
     * it. Every time of day has a text, so only an option refuses one.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link TimeConstraintException} for a time the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, LocalTime time) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(time, "time");
        write(sink, time.getHour(), time.getMinute(), time.getSecond(), time.getNano(), 0,
                zeroOffset == ZeroOffset.UNKNOWN, false);
    }

    /**
     * Appends the time the fields state, the fields a {@link TimeValue} is handed, which
     * {@link #readValue(CharSequence, TimeValue)} reads back to the same fields: the unknown offset, {@code unknownOffset}
     * set, and a known 0 spelt as the format's {@link ZReading} spells them. The parts are checked in one order: first
     * that each is a part some time has, an hour of 0 to 23, a minute and a second of 0 to 59, a nano of 0 to
     * 999,999,999, an offset within ±23:59, and no {@code unknownOffset} with an offset other than 0, which is the
     * caller's error where it fails; then that the form can spell the offset, a whole number of minutes; then the
     * options, in judging order.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link DateTimeTextException} for {@code offsetSeconds} that is not a whole number of minutes, or a
     *         {@link TimeConstraintException} for a time the options refuse
     * @throws IllegalArgumentException if a field is outside the range a read hands a value function, or
     *         {@code unknownOffset} is set with an offset other than 0
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        Objects.requireNonNull(sink, "sink");
        write(sink, hour, minute, second, nano, offsetSeconds, unknownOffset, true);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, the constraint, or the limit the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        judged(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, WRITE);
        sink.append(text);
    }

    /**
     * Writes the time the fields state, the fields a {@link TimeValue} is handed, into {@code destination} from
     * {@code offset}: ASCII octets, as {@link #write(StringBuilder, int, int, int, int, int, boolean)} appends them,
     * under the same refusals.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write to a {@code StringBuilder}
     *         refuses
     * @throws IllegalArgumentException if a field is outside the range a read hands a value function, or
     *         {@code unknownOffset} is set with an offset other than 0
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        Objects.requireNonNull(destination, "destination");
        check(hour, minute, second, nano, offsetSeconds, unknownOffset, true);
        return DateTimeText.writeTime(hour, minute, second, nano, offsetSeconds, unknownOffset, zReading, destination,
                offset);
    }

    /** {@code parts} where the parts are a caller's, and false where they are a value's. */
    private void write(StringBuilder sink, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset, boolean parts) {
        check(hour, minute, second, nano, offsetSeconds, unknownOffset, parts);
        DateTimeText.appendTime(sink, hour, minute, second, nano, offsetSeconds, unknownOffset, zReading);
    }

    /**
     * Refuses a time in one order: a part no time has, as an {@link IllegalArgumentException}; an offset the form
     * cannot spell, through {@code unwritable}, handed nothing of the time; and the first option it breaks, handed the
     * time's text, which is spelt only here, where it is refused.
     */
    private void check(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset,
            boolean parts) {
        if (parts) {
            checkTime(hour, minute, second, nano, offsetSeconds);
            if (unknownOffset && offsetSeconds != 0) {
                throw new IllegalArgumentException("unknownOffset is set with offsetSeconds " + offsetSeconds
                        + ", where the unknown offset is 0");
            }
        }
        if (offsetSeconds % 60 != 0) {
            throw writeRefusal.unwritable(this, DateTimeTextException.Reason.OFFSET_SECONDS);
        }
        Constraint broken = judge(nano, utcNanoOfDay(hour, minute, second, nano, offsetSeconds));
        if (broken != null) {
            StringBuilder text = new StringBuilder(32);
            DateTimeText.appendTime(text, hour, minute, second, nano, offsetSeconds, unknownOffset, zReading);
            throw refused(text.toString(), broken);
        }
    }

    /** What the write refusal answers of {@code text}, a text written, that breaks {@code broken}. */
    private RuntimeException refused(CharSequence text, Constraint broken) {
        return broken == Constraint.FRACTION_DIGITS ? writeRefusal.fractionDigits(text, this, fractionDigits)
                : writeRefusal.bound(text, this, broken, bound(broken));
    }

    /** The fields of a time a read gives, and no other, but an offset's seconds, which the form cannot spell. */
    static void checkTime(int hour, int minute, int second, int nano, int offsetSeconds) {
        DateTimeText.checkField("hour", hour, 0, 23);
        DateTimeText.checkField("minute", minute, 0, 59);
        DateTimeText.checkField("second", second, 0, 59);
        DateTimeText.checkField("nano", nano, 0, NANOS_PER_SECOND - 1);
        DateTimeText.checkField("offsetSeconds", offsetSeconds, -MOST_OFFSET_SECONDS, MOST_OFFSET_SECONDS);
    }

    /**
     * The one scan and the one judgement behind every read and the write of a text: a read throws what the read
     * refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so that it
     * makes no exception.
     */
    private Object judged(Object text, int from, int to, TimeValue<?> value, int mode) {
        long scanned = DateTimeGrammar.time(text, from, to);
        if (scanned < 0) {
            if (mode == QUIET) {
                return REFUSED;
            }
            throw refused(text, from, to, scanned, mode);
        }
        int offset = (int) scanned;
        int hour = DateTimeGrammar.number(text, from, 2);
        int minute = DateTimeGrammar.number(text, from + 3, 2);
        int second = DateTimeGrammar.number(text, from + 6, 2);
        int nano = DateTimeGrammar.nano(text, from, offset);
        int offsetSeconds = DateTimeGrammar.offsetSeconds(text, offset);
        boolean unknownOffset = DateTimeGrammar.unknownOffset(text, offset, offsetSeconds, zReading);
        Constraint broken = judge(nano, utcNanoOfDay(hour, minute, second, nano, offsetSeconds));
        if (broken == null) {
            return Objects.requireNonNull(value.of(hour, minute, second, nano, offsetSeconds, unknownOffset),
                    "the value function answered null");
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        if (mode == WRITE) {
            throw refused((CharSequence) text, broken);
        }
        throw broken == Constraint.FRACTION_DIGITS
                ? readRefusal.fractionDigits(Input.sequence(text), from, to, this, fractionDigits)
                : readRefusal.bound(Input.sequence(text), from, to, this, broken, bound(broken));
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private RuntimeException refused(Object text, int from, int to, long scanned, int mode) {
        int index = DateTimeGrammar.index(scanned);
        if (DateTimeGrammar.isLimit(scanned)) {
            Limit limit = DateTimeGrammar.limit(scanned);
            int bound = DateTimeGrammar.bound(limit);
            return mode == READ ? readRefusal.limit(Input.sequence(text), from, to, this, limit, bound, index)
                    : writeRefusal.limit((CharSequence) text, this, limit, bound, index);
        }
        Reason reason = DateTimeGrammar.reason(scanned);
        return mode == READ ? readRefusal.syntax(Input.sequence(text), from, to, this, reason, index)
                : writeRefusal.syntax((CharSequence) text, this, reason, index);
    }

    private Constraint judge(int nano, long utc) {
        if (nano % fractionStep != 0) {
            return Constraint.FRACTION_DIGITS;
        }
        if (utc < minUtc) {
            return Constraint.MIN;
        }
        if (utc <= exclusiveMinUtc) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (utc > maxUtc) {
            return Constraint.MAX;
        }
        return utc >= exclusiveMaxUtc ? Constraint.EXCLUSIVE_MAX : null;
    }

    OffsetTime bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            case FRACTION_DIGITS -> throw new IllegalArgumentException(constraint + " has no bound");
        };
    }

    private static long utcNanoOfDay(OffsetTime time) {
        return utcNanoOfDay(time.getHour(), time.getMinute(), time.getSecond(), time.getNano(),
                time.getOffset().getTotalSeconds());
    }

    /** The order the bounds compare in: the time of day in UTC, in nanoseconds from midnight. */
    private static long utcNanoOfDay(int hour, int minute, int second, int nano, int offsetSeconds) {
        long local = (hour * 3600L + minute * 60L + second) * NANOS_PER_SECOND + nano;
        return Math.floorMod(local - offsetSeconds * NANOS_PER_SECOND, NANOS_PER_DAY);
    }

    /**
     * What a read of a {@link TimeFormat} throws in place of a time it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is handed the very
     * sequence the read was given, the same reference, and the range, then the format that refused, then why it
     * refused, and answers the exception to throw, which must not be null; a read of octets hands a view of the same
     * array, made only for the refusal, whose every character is the octet of its value. It is called only where a read
     * refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No
     * method has a default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a {@code full-time}. {@link #detail}
         * words it.
         *
         * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
         * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, a time that breaks {@code constraint} of
         * {@code format}, a bound, the first option in judging order it breaks, whose value is {@code bound}.
         * {@code FRACTION_DIGITS} never arrives here, but at {@link #fractionDigits}.
         */
        RuntimeException bound(CharSequence text, int from, int to, TimeFormat format, Constraint constraint,
                OffsetTime bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a time whose fraction has more digits than
         * {@code bound}, the format's {@code fractionDigits}: the constraint {@code FRACTION_DIGITS}.
         */
        RuntimeException fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, of the form and past {@code limit}, which no option
         * moves: a fraction of more than nine digits.
         *
         * @param bound the figure passed, as {@link DateTimeLimitException#bound()} says it
         * @param index where, as {@link DateTimeLimitException#index()} says it: into {@code text}, not the range
         */
        RuntimeException limit(CharSequence text, int from, int to, TimeFormat format, Limit limit, long bound,
                int index);

        /**
         * The refusal a format reads with where it is given none: a {@link DateTimeSyntaxException}, a
         * {@link TimeConstraintException} or a {@link DateTimeLimitException}, with what its method is given and
         * nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.TIME_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link DateTimeSyntaxException#detail()} words it.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            return DateTimeGrammar.detail(DateTimeGrammar::time, text, from, to, reason, index);
        }
    }

    /**
     * What a write of a {@link TimeFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write, and a value
     * the form has no text for. Each method answers the exception to throw, which must not be null; it is called only
     * where a write refuses, and the sink is then as it was. A method is handed text alone, never the value: a write of
     * a {@code String} hands the caller's own text, and a write of a value or of parts hands the text the write would
     * have made, spelt only when the refusal is called. A time the form has no text for is handed nothing of the value,
     * only the format and the reason. The library's refusal, {@link #throwing()}, holds nothing of what it is handed.
     * No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}. No write of a value reaches it.
         */
        RuntimeException syntax(CharSequence text, TimeFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a time or of parts written, that
         * breaks {@code constraint} of {@code format}, a bound, whose value is {@code bound}. {@code FRACTION_DIGITS}
         * never arrives here, but at {@link #fractionDigits}.
         */
        RuntimeException bound(CharSequence text, TimeFormat format, Constraint constraint, OffsetTime bound);

        /**
         * The exception for {@code text}, written, whose fraction has more digits than {@code bound}, the format's
         * {@code fractionDigits}.
         */
        RuntimeException fractionDigits(CharSequence text, TimeFormat format, long bound);

        /**
         * The exception for {@code text}, a {@code String} written, past {@code limit}, at {@code index} of it. No
         * write of a value reaches it.
         */
        RuntimeException limit(CharSequence text, TimeFormat format, Limit limit, long bound, int index);

        /**
         * The exception for a time, given as a value or as parts, that the form has no text for: {@code reason} is
         * {@code OFFSET_SECONDS}, an offset that is not a whole number of minutes. It is handed nothing of the time.
         */
        RuntimeException unwritable(TimeFormat format, DateTimeTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link DateTimeSyntaxException}, a
         * {@link TimeConstraintException}, a {@link DateTimeLimitException} or a {@link DateTimeTextException},
         * holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.TIME_WRITE;
        }
    }

    /**
     * The options of a {@link TimeFormat} and its refusals, each unset or the library's until given; an option given
     * twice is the second.
     */
    public static final class Builder {

        private OffsetTime min;
        private OffsetTime exclusiveMin;
        private OffsetTime max;
        private OffsetTime exclusiveMax;
        private Long fractionDigits;
        private ZReading zReading = ZReading.RFC_9557;
        private ZeroOffset zeroOffset = ZeroOffset.UNKNOWN;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The earliest time of day in UTC admitted. */
        public Builder min(OffsetTime min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The time of day in UTC every time admitted is after. */
        public Builder exclusiveMin(OffsetTime exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest time of day in UTC admitted. */
        public Builder max(OffsetTime max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The time of day in UTC every time admitted is before. */
        public Builder exclusiveMax(OffsetTime exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a time that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It constrains
         * the value and not a spelling: {@code 12:00:00.500} is admitted under 1, being the half-second.
         */
        public Builder fractionDigits(long fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /**
         * What {@code Z} says of a time read, {@link ZReading#RFC_9557} until given: whether its offset is known, which
         * a value function is told as {@code unknownOffset}; and how a write spells an offset of zero. It is no
         * constraint, and admits every time.
         *
         * @throws NullPointerException if {@code zReading} is null
         */
        public Builder zReading(ZReading zReading) {
            this.zReading = Objects.requireNonNull(zReading, "zReading");
            return this;
        }

        /**
         * What a write of a time at an offset of zero says of it, where the write is given no {@link ZeroOffset}:
         * {@link ZeroOffset#UNKNOWN} until given, which claims nothing of the local offset, since the value cannot
         * say. It is spelt as the format's {@link ZReading} spells it. It is no constraint, and changes no read.
         *
         * @throws NullPointerException if {@code zeroOffset} is null
         */
        public Builder zeroOffset(ZeroOffset zeroOffset) {
            this.zeroOffset = Objects.requireNonNull(zeroOffset, "zeroOffset");
            return this;
        }

        /** What a read throws in place of a time it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where {@code min} and {@code exclusiveMin} are both
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no time of day: the lower after
         *         the upper, or the two one time of day and either exclusive; or where {@code fractionDigits} is
         *         outside 0 to 9
         */
        public TimeFormat build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, Comparator.comparingLong(
                    TimeFormat::utcNanoOfDay));
            return new TimeFormat(this, fractionDigits == null ? 1 : Options.fractionStep(fractionDigits));
        }
    }
}
