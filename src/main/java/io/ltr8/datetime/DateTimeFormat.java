package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.DateTimeConstraintException.Constraint;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads RFC 3339's {@code date-time} and writes it, under one set of options: from {@link #builder()}. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>RFC 3339's {@code date-time} read strictly to an {@link OffsetDateTime}: a date as {@link DateFormat} reads it,
 * {@code T} or {@code t}, and a time as {@link TimeFormat} reads it, offset included. A space in place of the
 * {@code T}, which RFC 3339 §5.6 lets an application choose, is refused, and so is every other separator; so are a
 * leap second and a fraction of more than nine digits, for the reasons {@link TimeFormat} gives.
 *
 * <p><b>The offset is kept as written where {@link java.time.ZoneOffset} holds it, to {@code -18:00} and
 * {@code +18:00}; beyond that the value is returned at {@link java.time.ZoneOffset#UTC}</b>, the same instant:
 * {@code 2026-01-01T20:00:00+20:00} is {@code 2026-01-01T00:00:00Z}. Its date is then the UTC date, which can lie
 * outside {@code 0000} to {@code 9999}: {@code 0000-01-01T00:00:00+20:00} is {@code -0001-12-31T04:00:00Z}.
 *
 * <p><b>An {@link OffsetDateTime} holds no mark of the unknown offset</b>, as {@link TimeFormat} says of a time: the
 * format's {@link ZReading} says which offset of zero is the unknown offset, a caller's {@link DateTimeValue} is told
 * it as {@code unknownOffset}, and a write of the fields writes it back; a write of an {@link OffsetDateTime} takes the
 * format's {@link #zeroOffset()}, or the one given, for what a zero offset means ({@link ZeroOffset}). An
 * {@link Instant} names no offset, and is the unknown offset, as the hub's rule has a bare instant:
 * {@link #readInstant} answers the instant the text names at any offset, and {@link #write(StringBuilder, Instant)}
 * writes it at UTC as the unknown offset, whatever the format's {@code zeroOffset}.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads the form strictly, as above, then judges the date-time against
 * {@code fractionDigits}, then its lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or
 * {@code exclusiveMax}. <b>The bounds compare the instant</b>, as {@link OffsetDateTime#timeLineOrder()} does: the
 * offset is a spelling, so {@code 2026-01-01T10:00:00+01:00} and {@code 2026-01-01T09:00:00Z} are one date-time. Each
 * read is named for what it answers: {@link #readOffsetDateTime}, {@link #readString}, the text as given, and
 * {@link #readValue(CharSequence, DateTimeValue)}, what the caller's value function makes of the fields, given at the
 * read, {@code unknownOffset} among them under the format's {@link ZReading}. A refused read throws what the format's
 * {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. The one exception is the JDK's: a date-time read at an offset past ±18:00
 * is held at UTC, and where its year at UTC is outside 0000 to 9999, as {@code 0000-01-01T00:00:00+20:00}'s is, its
 * write is refused; its fields are written as read. An {@link Instant} keeps no offset, so of {@link #readInstant}
 * the exception is every text whose instant's year at UTC is outside 0000 to 9999, at any offset:
 * {@code 0000-01-01T00:00:00+00:01} is an instant of the year -1, and its write as the unknown offset is refused.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same value: the
 * date, {@code T}, and the time: the seconds always, a fraction in the fewest digits that state it and none for a whole
 * second, and the offset, an offset of zero spelt under the format's {@link ZReading}. It refuses where that read would
 * refuse the text, and a value the form has no text for, through the format's {@link WriteRefusal}, and the sink is
 * then as it was. A write of a {@code String} appends it as given, where a read of it would succeed. A write of the
 * parts also writes into a {@code byte[]}, from an offset, and answers the index after the text, under the same
 * refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class DateTimeFormat {

    /**
     * The standard's reading, the format of every date-time: no option set, {@link ZReading#RFC_9557}, and the
     * library's refusals.
     */
    public static final DateTimeFormat STANDARD = builder().build();

    private static final long SECONDS_PER_DAY = 86_400L;
    /** The days from 0000-03-01, where an era of the civil count begins, to 1970-01-01. */
    private static final long DAYS_0000_03_01_TO_1970 = 719_468L;
    /** The days of 400 years of the proleptic Gregorian calendar. */
    private static final long DAYS_PER_ERA = 146_097L;
    /** The days from 0000-01-01 to 1970-01-01, where an epoch day counts from. */
    private static final long DAYS_0000_TO_1970 = 719_528L;

    private static final DateTimeValue<OffsetDateTime> OFFSET_DATE_TIME = DateTimes::of;
    private static final DateTimeValue<Instant> INSTANT = (year, month, day, hour, minute, second, nano,
            offsetSeconds, unknownOffset) -> Instant.ofEpochSecond(
                    epochSecond(year, month, day, hour, minute, second, offsetSeconds), nano);
    private static final DateTimeValue<Boolean> ADMITTED = (year, month, day, hour, minute, second, nano,
            offsetSeconds, unknownOffset) -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    /** Each null where unset. */
    private final OffsetDateTime min;
    private final OffsetDateTime exclusiveMin;
    private final OffsetDateTime max;
    private final OffsetDateTime exclusiveMax;
    private final Long fractionDigits;
    private final int fractionStep;
    private final ZReading zReading;
    private final ZeroOffset zeroOffset;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private DateTimeFormat(Builder builder, int fractionStep) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.fractionDigits = builder.fractionDigits;
        this.fractionStep = fractionStep;
        this.zReading = builder.zReading;
        this.zeroOffset = builder.zeroOffset;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of RFC 3339's {@code date-time}, no option set, {@link ZReading#RFC_9557}, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readOffsetDateTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public OffsetDateTime readOffsetDateTime(CharSequence text) {
        return readOffsetDateTime(text, 0, Formats.length(text));
    }

    /**
     * The date-time {@code [from, to)} of {@code text} names, if the options admit it, with the offset it is written
     * in where {@link java.time.ZoneOffset} holds it, and otherwise the same instant at UTC.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link DateTimeSyntaxException}, a {@link DateTimeConstraintException} or a
     *         {@link DateTimeLimitException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public OffsetDateTime readOffsetDateTime(CharSequence text, int from, int to) {
        return (OffsetDateTime) judged(Formats.checked(text, from, to), from, to, OFFSET_DATE_TIME, READ);
    }

    /**
     * As {@link #readOffsetDateTime(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets.
     */
    public OffsetDateTime readOffsetDateTime(byte[] text, int from, int to) {
        return (OffsetDateTime) judged(Formats.checked(text, from, to), from, to, OFFSET_DATE_TIME, READ);
    }

    /** As {@link #readInstant(CharSequence, int, int)}, of the whole of {@code text}. */
    public Instant readInstant(CharSequence text) {
        return readInstant(text, 0, Formats.length(text));
    }

    /**
     * The instant {@code [from, to)} of {@code text} names, if the options admit it, under the same refusals as
     * {@link #readOffsetDateTime(CharSequence, int, int)}. An {@link Instant} holds every instant the form names, at
     * every offset to ±23:59 and in the years before 0000 and after 9999 at UTC that such offsets reach, and holds no
     * offset: what the text names beyond its instant is lost.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, as the read of an
     *         {@link OffsetDateTime} refuses
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Instant readInstant(CharSequence text, int from, int to) {
        return (Instant) judged(Formats.checked(text, from, to), from, to, INSTANT, READ);
    }

    /** As {@link #readInstant(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Instant readInstant(byte[] text, int from, int to) {
        return (Instant) judged(Formats.checked(text, from, to), from, to, INSTANT, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DateTimeValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, DateTimeValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the fields of the date-time {@code [from, to)} of {@code text} names, if the options
     * admit it. The options are judged before {@code value} is called, so a refused date-time is never made; what it
     * returns or throws is the read's, null included.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function returns null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, DateTimeValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DateTimeValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, DateTimeValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readOffsetDateTime(CharSequence, int, int)} would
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

    /** As {@link #tryReadOffsetDateTime(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<OffsetDateTime> tryReadOffsetDateTime(CharSequence text) {
        return tryReadOffsetDateTime(text, 0, Formats.length(text));
    }

    /**
     * The date-time {@link #readOffsetDateTime(CharSequence, int, int)} would answer, or empty where it would refuse
     * the text. The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<OffsetDateTime> tryReadOffsetDateTime(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, OFFSET_DATE_TIME, QUIET), REFUSED);
    }

    /** As {@link #tryReadInstant(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Instant> tryReadInstant(CharSequence text) {
        return tryReadInstant(text, 0, Formats.length(text));
    }

    /**
     * The instant {@link #readInstant(CharSequence, int, int)} would answer, or empty where it would refuse the text.
     * The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<Instant> tryReadInstant(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, INSTANT, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, DateTimeValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, DateTimeValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, DateTimeValue)} would answer, or empty where it would refuse the
     * text. The refusal is not called. A value function that returns null is a {@code NullPointerException}, as at
     * {@code readValue}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function returns null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, DateTimeValue<T> value) {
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

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would answer a date-time: no refusal is called, and no exception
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
     * Whether a write of {@code dateTime} would succeed: true exactly when the same format's write of it would write
     * it, and false where it would refuse it, for a year outside 0000 to 9999, an offset with seconds, or an option. It
     * calls neither refusal, makes no text, and allocates nothing. Every date-time a read of this format answers is
     * writable but one: a text at an offset past ±18:00, which the JDK's {@code ZoneOffset} cannot hold, is read as the
     * instant at UTC, and its year at UTC may be outside 0000 to 9999, which a write refuses as the hub's cases ask:
     * {@code 0000-01-01T00:00:00+20:00} reads as {@code -0001-12-31T04:00Z}. Its fields, from {@code readValue}, are
     * written as read.
     *
     * @throws NullPointerException if {@code dateTime} is null
     */
    public boolean isWritable(OffsetDateTime dateTime) {
        Objects.requireNonNull(dateTime, "dateTime");
        int year = dateTime.getYear();
        return year >= 0 && year <= Formats.LARGEST_YEAR && dateTime.getOffset().getTotalSeconds() % 60 == 0
                && judge(dateTime.toEpochSecond(), dateTime.getNano()) == null;
    }

    /**
     * Whether a write of {@code instant} would succeed, as {@link #isWritable(OffsetDateTime)} answers it: false for an
     * instant whose year at UTC is outside 0000 to 9999, and for one the options refuse. It never throws but for a
     * null, calls neither refusal, and allocates nothing.
     *
     * @throws NullPointerException if {@code instant} is null
     */
    public boolean isWritable(Instant instant) {
        Objects.requireNonNull(instant, "instant");
        long seconds = instant.getEpochSecond();
        return seconds >= EpochSecondsGrammar.LEAST_DEFAULT && seconds <= EpochSecondsGrammar.GREATEST_DEFAULT
                && judge(seconds, instant.getNano()) == null;
    }

    /**
     * Whether a write of the parts would succeed, as {@link #isWritable(OffsetDateTime)} answers it: false too for
     * parts no read hands a value function, which the write refuses as an {@link IllegalArgumentException}.
     */
    public boolean isWritable(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
        return year >= 0 && year <= Formats.LARGEST_YEAR && month >= 1 && month <= 12 && day >= 1
                && day <= DateTimeGrammar.lengthOfMonth(year, month)
                && TimeFormat.timeFields(hour, minute, second, nano, offsetSeconds) && offsetSeconds % 60 == 0
                && !(unknownOffset && offsetSeconds != 0)
                && judge(epochSecond(year, month, day, hour, minute, second, offsetSeconds), nano) == null;
    }

    public Optional<OffsetDateTime> min() {
        return Optional.ofNullable(min);
    }

    public Optional<OffsetDateTime> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<OffsetDateTime> max() {
        return Optional.ofNullable(max);
    }

    public Optional<OffsetDateTime> exclusiveMax() {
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
     * Appends {@code dateTime} to {@code sink} as {@link #write(StringBuilder, OffsetDateTime, ZeroOffset)} does, an
     * offset of zero being the format's {@link #zeroOffset()}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write given a {@code ZeroOffset} does
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, OffsetDateTime dateTime) {
        write(sink, dateTime, zeroOffset);
    }

    /**
     * Appends {@code dateTime} to {@code sink}, which {@link #readOffsetDateTime} reads back to an equal date-time. An
     * offset of zero is the unknown offset where {@code zeroOffset} is {@link ZeroOffset#UNKNOWN}, and a known 0 where
     * it is {@link ZeroOffset#KNOWN}, since the value cannot say which; each is spelt as the format's {@link ZReading}
     * spells it, as {@link TimeFormat#write(StringBuilder, java.time.OffsetTime, ZeroOffset)} spells it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link DateTimeTextException} for a year outside {@code 0000} to {@code 9999} or an offset with seconds,
     *         which the form cannot spell, or a {@link DateTimeConstraintException} for a date-time the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, OffsetDateTime dateTime, ZeroOffset zeroOffset) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(dateTime, "dateTime");
        Objects.requireNonNull(zeroOffset, "zeroOffset");
        int offset = dateTime.getOffset().getTotalSeconds();
        write(sink, dateTime.getYear(), dateTime.getMonthValue(), dateTime.getDayOfMonth(), dateTime.getHour(),
                dateTime.getMinute(), dateTime.getSecond(), dateTime.getNano(), offset,
                offset == 0 && zeroOffset == ZeroOffset.UNKNOWN, dateTime);
    }

    /**
     * Appends {@code instant} at UTC as the unknown offset, spelt as the format's {@link ZReading} spells it, which
     * {@link #readInstant} reads back to an equal instant. An {@link Instant} names no offset, and the hub's rule
     * makes a bare instant the unknown offset, so the format's {@link #zeroOffset()} is not asked: it says what a 0
     * of a value that holds an offset and no mark means. A caller who means a known 0 writes
     * {@code write(sink, instant.atOffset(ZoneOffset.UTC), ZeroOffset.KNOWN)}. Nothing is allocated: the fields at
     * UTC are counted from the instant's seconds.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, handed {@code instant}: by default a
     *         {@link DateTimeTextException} for a year at UTC outside {@code 0000} to {@code 9999}, which the form
     *         cannot spell as the unknown offset, or a {@link DateTimeConstraintException} for an instant the options
     *         refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Instant instant) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(instant, "instant");
        long seconds = instant.getEpochSecond();
        if (seconds < EpochSecondsGrammar.LEAST_DEFAULT || seconds > EpochSecondsGrammar.GREATEST_DEFAULT) {
            throw writeRefusal.unwritable(instant, this, DateTimeTextException.Reason.YEAR);
        }
        // The civil date of a count of days from 0000-03-01 (H. Hinnant's algorithm), within the years 0000 to 9999.
        long days = Math.floorDiv(seconds, SECONDS_PER_DAY) + DAYS_0000_03_01_TO_1970;
        int secondOfDay = (int) Math.floorMod(seconds, SECONDS_PER_DAY);
        int era = (int) Math.floorDiv(days, DAYS_PER_ERA);
        int dayOfEra = (int) (days - (long) era * DAYS_PER_ERA);
        int yearOfEra = (dayOfEra - dayOfEra / 1_460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365;
        int dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100);
        int shifted = (5 * dayOfYear + 2) / 153;
        int day = dayOfYear - (153 * shifted + 2) / 5 + 1;
        int month = shifted < 10 ? shifted + 3 : shifted - 9;
        int year = yearOfEra + era * 400 + (month <= 2 ? 1 : 0);
        write(sink, year, month, day, secondOfDay / 3600, secondOfDay / 60 % 60, secondOfDay % 60, instant.getNano(),
                0, true, instant);
    }

    /**
     * Appends the date-time the fields state, the fields a {@link DateTimeValue} is handed, which
     * {@link #readValue(CharSequence, DateTimeValue)} reads back to the same fields: the unknown offset,
     * {@code unknownOffset} set, and a known 0 spelt as the format's {@link ZReading} spells them.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link DateTimeTextException} for a year outside {@code 0000} to {@code 9999} or {@code offsetSeconds}
     *         that is not a whole number of minutes, or a {@link DateTimeConstraintException} for a date-time the
     *         options refuse
     * @throws IllegalArgumentException if a field is outside the range a read hands a value function, or
     *         {@code unknownOffset} is set with an offset other than 0
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
        Objects.requireNonNull(sink, "sink");
        write(sink, year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset, null);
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
     * Writes the date-time the fields state, the fields a {@link DateTimeValue} is handed, into {@code destination}
     * from {@code offset}: ASCII octets, as the write of the fields to a {@code StringBuilder} appends them, under the
     * same refusals.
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
    public int write(byte[] destination, int offset, int year, int month, int day, int hour, int minute, int second,
            int nano, int offsetSeconds, boolean unknownOffset) {
        Objects.requireNonNull(destination, "destination");
        check(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset, null);
        return DateTimeText.writeDateTime(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset,
                zReading, destination, offset);
    }

    /**
     * {@code value} is the {@link OffsetDateTime} or the {@link Instant} where one is written, and null where the
     * parts are, which are then a caller's.
     */
    private void write(StringBuilder sink, int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset, Object value) {
        check(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset, value);
        DateTimeText.appendDateTime(sink, year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset,
                zReading);
    }

    /**
     * Refuses a date-time the form cannot spell or the options refuse, handing the refusal {@code value}, the
     * {@link OffsetDateTime} or the {@link Instant}, or the parts where it is null.
     */
    private void check(int year, int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset, Object value) {
        Constraint broken = broken(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset,
                value == null, writeRefusal, value);
        if (broken != null) {
            throw value instanceof Instant instant ? writeRefusal.constraint(instant, this, broken)
                    : value != null ? writeRefusal.constraint((OffsetDateTime) value, this, broken)
                    : writeRefusal.constraint(year, month, day, hour, minute, second, nano, offsetSeconds,
                            unknownOffset, this, broken);
        }
    }

    /**
     * The option the parts break, or null where every one admits them, refusing through {@code refusal} what the
     * form cannot spell, handed {@code dateTime} or, where it is null, the parts, and as an
     * {@link IllegalArgumentException} a part no read hands a value function.
     */
    private Constraint broken(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset, boolean fields, WriteRefusal refusal, Object dateTime) {
        if (year < 0 || year > Formats.LARGEST_YEAR) {
            throw unwritable(refusal, DateTimeTextException.Reason.YEAR, dateTime, year, month, day, hour, minute,
                    second, nano, offsetSeconds, unknownOffset);
        }
        if (fields) {
            DateTimeText.checkField("month", month, 1, 12);
            DateTimeText.checkField("day", day, 1, DateTimeGrammar.lengthOfMonth(year, month));
            TimeFormat.checkTime(hour, minute, second, nano, offsetSeconds);
        }
        if (offsetSeconds % 60 != 0) {
            throw unwritable(refusal, DateTimeTextException.Reason.OFFSET_SECONDS, dateTime, year, month, day, hour,
                    minute, second, nano, offsetSeconds, unknownOffset);
        }
        if (unknownOffset && offsetSeconds != 0) {
            throw new IllegalArgumentException("unknownOffset is set with offsetSeconds " + offsetSeconds
                    + ", where the unknown offset is 0");
        }
        return judge(epochSecond(year, month, day, hour, minute, second, offsetSeconds), nano);
    }

    /**
     * What {@code refusal} answers of a date-time it cannot spell: {@code dateTime}, an {@link OffsetDateTime} or an
     * {@link Instant}, or the parts where it is null.
     */
    private RuntimeException unwritable(WriteRefusal refusal, DateTimeTextException.Reason reason, Object dateTime,
            int year, int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        return dateTime instanceof Instant instant ? refusal.unwritable(instant, this, reason)
                : dateTime != null ? refusal.unwritable((OffsetDateTime) dateTime, this, reason)
                : refusal.unwritable(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset, this,
                        reason);
    }

    /**
     * The one scan and the one judgement behind every read and the write of a text: a read throws what the read
     * refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so that it
     * makes no exception.
     */
    private Object judged(Object text, int from, int to, DateTimeValue<?> value, int mode) {
        long scanned = DateTimeGrammar.dateTime(text, from, to);
        if (scanned < 0) {
            if (mode == QUIET) {
                return REFUSED;
            }
            throw refused(text, from, to, scanned, mode);
        }
        int offset = (int) scanned;
        int at = from + DateTimeGrammar.TIME_AT;
        int year = DateTimeGrammar.number(text, from, 4);
        int month = DateTimeGrammar.number(text, from + 5, 2);
        int day = DateTimeGrammar.number(text, from + 8, 2);
        int hour = DateTimeGrammar.number(text, at, 2);
        int minute = DateTimeGrammar.number(text, at + 3, 2);
        int second = DateTimeGrammar.number(text, at + 6, 2);
        int nano = DateTimeGrammar.nano(text, at, offset);
        int offsetSeconds = DateTimeGrammar.offsetSeconds(text, offset);
        boolean unknownOffset = DateTimeGrammar.unknownOffset(text, offset, offsetSeconds, zReading);
        Constraint broken = judge(epochSecond(year, month, day, hour, minute, second, offsetSeconds), nano);
        if (broken == null) {
            return Formats.made(value.of(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset));
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        throw mode == READ ? readRefusal.constraint(Input.sequence(text), from, to, this, broken, year, month, day,
                hour, minute, second, nano, offsetSeconds, unknownOffset)
                : writeRefusal.constraint((CharSequence) text, this, broken);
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

    private Constraint judge(long epochSecond, int nano) {
        if (nano % fractionStep != 0) {
            return Constraint.FRACTION_DIGITS;
        }
        if (min != null && compare(epochSecond, nano, min) < 0) {
            return Constraint.MIN;
        }
        if (exclusiveMin != null && compare(epochSecond, nano, exclusiveMin) <= 0) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (max != null && compare(epochSecond, nano, max) > 0) {
            return Constraint.MAX;
        }
        return exclusiveMax != null && compare(epochSecond, nano, exclusiveMax) >= 0 ? Constraint.EXCLUSIVE_MAX : null;
    }

    /** The instant's order, as {@link OffsetDateTime#timeLineOrder()} compares. */
    private static int compare(long epochSecond, int nano, OffsetDateTime bound) {
        int order = Long.compare(epochSecond, bound.toEpochSecond());
        return order != 0 ? order : Integer.compare(nano, bound.getNano());
    }

    /**
     * The seconds from 1970-01-01T00:00:00Z, as {@link java.time.LocalDate#toEpochDay()} counts the days of a year not
     * negative, which every year read or written is.
     */
    private static long epochSecond(int year, int month, int day, int hour, int minute, int second,
            int offsetSeconds) {
        long days = 365L * year + (year + 3) / 4 - (year + 99) / 100 + (year + 399) / 400
                + (367 * month - 362) / 12 + day - 1;
        if (month > 2) {
            days -= DateTimeGrammar.lengthOfMonth(year, 2) == 29 ? 1 : 2;
        }
        return (days - DAYS_0000_TO_1970) * SECONDS_PER_DAY + hour * 3600 + minute * 60 + second - offsetSeconds;
    }

    long digits() {
        return fractionDigits;
    }

    OffsetDateTime bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            case FRACTION_DIGITS -> throw new IllegalArgumentException(constraint + " has no bound");
        };
    }

    /**
     * What a read of a {@link DateTimeFormat} throws in place of a date-time it refuses: the format is built with one,
     * and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given what
     * the read was, the sequence and the range, then the format that refused, then why it refused, and answers the
     * exception to throw, which must not be null. It is called only where a read refuses, and never by a
     * {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No method has a default, so
     * that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a {@code date-time}. {@link #detail}
         * words it.
         *
         * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
         * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, DateTimeFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, the date-time the fields state, as
         * {@link DateTimeValue#of} is handed them, which breaks {@code constraint} of {@code format}, the first option
         * in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format, Constraint constraint,
                int year, int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset);

        /**
         * The exception for {@code [from, to)} of {@code text}, of the form and past {@code limit}, which no option
         * moves: a fraction of more than nine digits.
         *
         * @param bound the figure passed, as {@link DateTimeLimitException#bound()} says it
         * @param index where, as {@link DateTimeLimitException#index()} says it: into {@code text}, not the range
         */
        RuntimeException limit(CharSequence text, int from, int to, DateTimeFormat format, Limit limit, long bound,
                int index);

        /**
         * The refusal a format reads with where it is given none: a {@link DateTimeSyntaxException}, a
         * {@link DateTimeConstraintException} or a
     *         {@link DateTimeLimitException}, with what its method is given and
         * nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.DATE_TIME_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link DateTimeSyntaxException#detail()} words it.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            return DateTimeGrammar.detail(DateTimeGrammar::dateTime, text, from, to, reason, index);
        }
    }

    /**
     * What a write of a {@link DateTimeFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write, and a value
     * the form has no text for. Each method answers the exception to throw, which must not be null; it is called only
     * where a write refuses, and the sink is then as it was. Each method is handed first what the write was asked to
     * write: the text of a write of a {@code String}, the value of a write of a value, or the parts of a write of
     * parts, into a {@code StringBuilder} or a {@code byte[]}, as the write took them, then the format that refused,
     * with nothing boxed or allocated to hand them over. The library's refusal, {@link #throwing()}, ignores them and
     * holds nothing of them. No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}.
         */
        RuntimeException syntax(CharSequence text, DateTimeFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written, that breaks {@code constraint} of
         * {@code format}.
         */
        RuntimeException constraint(CharSequence text, DateTimeFormat format, Constraint constraint);

        /** The exception for {@code dateTime}, a value written, that breaks {@code constraint} of {@code format}. */
        RuntimeException constraint(OffsetDateTime dateTime, DateTimeFormat format, Constraint constraint);

        /** The exception for {@code instant}, an instant written, that breaks {@code constraint} of {@code format}. */
        RuntimeException constraint(Instant instant, DateTimeFormat format, Constraint constraint);

        /**
         * The exception for the parts of a write by parts, into a {@code StringBuilder} or a {@code byte[]}, that break
         * {@code constraint} of {@code format}.
         */
        RuntimeException constraint(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format, Constraint constraint);

        /** The exception for {@code text}, a {@code String} written, past {@code limit}, at {@code index} of it. */
        RuntimeException limit(CharSequence text, DateTimeFormat format, Limit limit, long bound, int index);

        /** The exception for {@code dateTime}, which the form has no text for: {@code reason} says which part. */
        RuntimeException unwritable(OffsetDateTime dateTime, DateTimeFormat format,
                DateTimeTextException.Reason reason);

        /**
         * The exception for {@code instant}, which the form has no text for as the unknown offset: {@code reason} is
         * {@code YEAR}, its year at UTC being outside 0000 to 9999.
         */
        RuntimeException unwritable(Instant instant, DateTimeFormat format, DateTimeTextException.Reason reason);

        /** The exception for the parts of a write by parts, which the form has no text for, for {@code reason}. */
        RuntimeException unwritable(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format, DateTimeTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link DateTimeSyntaxException}, a
         * {@link DateTimeConstraintException}, a {@link DateTimeLimitException} or a {@link DateTimeTextException},
         * holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.DATE_TIME_WRITE;
        }
    }

    /**
     * The options of a {@link DateTimeFormat} and its refusals, each unset or the library's until given; an option given
     * twice is the second.
     */
    public static final class Builder {

        private OffsetDateTime min;
        private OffsetDateTime exclusiveMin;
        private OffsetDateTime max;
        private OffsetDateTime exclusiveMax;
        private Long fractionDigits;
        private ZReading zReading = ZReading.RFC_9557;
        private ZeroOffset zeroOffset = ZeroOffset.UNKNOWN;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The earliest instant admitted. */
        public Builder min(OffsetDateTime min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The instant every date-time admitted is after. */
        public Builder exclusiveMin(OffsetDateTime exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest instant admitted. */
        public Builder max(OffsetDateTime max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The instant every date-time admitted is before. */
        public Builder exclusiveMax(OffsetDateTime exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a date-time that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It constrains
         * the value and not a spelling: {@code 12:00:00.500} is admitted under 1, being the half-second.
         */
        public Builder fractionDigits(long fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /**
         * What {@code Z} says of a date-time read, {@link ZReading#RFC_9557} until given: whether its offset is known, which
         * a value function is told as {@code unknownOffset}; and how a write spells an offset of zero. It is no
         * constraint, and admits every date-time.
         *
         * @throws NullPointerException if {@code zReading} is null
         */
        public Builder zReading(ZReading zReading) {
            this.zReading = Objects.requireNonNull(zReading, "zReading");
            return this;
        }

        /**
         * What a write of a date-time at an offset of zero says of it, where the write is given no {@link ZeroOffset}:
         * {@link ZeroOffset#UNKNOWN} until given, which claims nothing of the local offset, since the value cannot
         * say. It is spelt as the format's {@link ZReading} spells it. It is no constraint, and changes no read.
         *
         * @throws NullPointerException if {@code zeroOffset} is null
         */
        public Builder zeroOffset(ZeroOffset zeroOffset) {
            this.zeroOffset = Objects.requireNonNull(zeroOffset, "zeroOffset");
            return this;
        }

        /** What a read throws in place of a date-time it refuses: {@link ReadRefusal#throwing()} until given. */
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
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no instant: the lower after the
         *         upper, or the two one instant and either exclusive; or where {@code fractionDigits} is outside 0
         *         to 9
         */
        public DateTimeFormat build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, OffsetDateTime.timeLineOrder());
            return new DateTimeFormat(this, fractionDigits == null ? 1 : Options.fractionStep(fractionDigits));
        }
    }
}
