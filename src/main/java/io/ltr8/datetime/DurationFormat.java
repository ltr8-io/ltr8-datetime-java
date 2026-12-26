package io.ltr8.datetime;

import io.ltr8.datetime.DurationConstraintException.Constraint;
import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a duration and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to share
 * between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>Elapsed time read strictly to a {@link Duration}: a signed exact number of seconds, of which a day is 86400 and a
 * week seven days, so {@code PT90M}, {@code PT1H30M} and {@code P0DT5400S} are one value, and {@code PT0S},
 * {@code P0D} and {@code -PT0S} are one value.
 *
 * <p><b>The form is RFC 3339 Appendix A's {@code duration}, cut as XML Schema 1.1 Part 2 cuts ISO 8601's duration</b>:
 * this is the cut of a fixed length, {@code dayTimeDuration} (§3.4.27), and {@link PeriodFormat} reads the other,
 * {@code yearMonthDuration} (§3.4.26). A year and a month have no fixed number of seconds, so neither is a
 * component here: {@code P1M} is a month and a period's, a minute being {@code PT1M}. What is read is an optional
 * {@code -}, then {@code P}, then either a week, {@code nW}, standing alone as in RFC 3339's ABNF, or an optional
 * day, {@code nD}, and an optional time part, {@code T} with {@code nH}, {@code nM} and {@code nS} in that order,
 * any of them omitted, a {@code T} being followed by at least one. Each {@code n} is one or more of {@code 0} to
 * {@code 9}; the seconds alone may carry a fraction of one to nine digits after a {@code .}.
 *
 * <p>Against RFC 3339's {@code duration} that is wider by the sign, the fraction and a time component omitted
 * between two others ({@code PT1H30S}, as {@link Duration#toString()} writes it); and narrower by the cut, by the
 * nine digits of the fraction, and by the magnitude. Against {@code dayTimeDuration} it is wider by the week, and
 * narrower by the nine digits and the magnitude. {@code P1DT}, a {@code T} with nothing after it, is refused as
 * RFC 3339's {@code dur-time} and XML Schema's production [13] refuse it ({@link SpanSyntaxException.Reason#END}).
 *
 * <p><b>The magnitude is at most 2<sup>63</sup> - 1 nanoseconds</b>, about 292 years, either side of zero, and a
 * text naming a longer span is refused ({@link SpanLimitException.Limit#MAGNITUDE}): that is this library's limit,
 * a signed 64-bit count of nanoseconds, which every common host holds, and a range that depends on which host read
 * the text is not a range. Stated as a magnitude, so that negating a duration read is one that reads. A fraction
 * finer than a nanosecond is refused whatever its digits ({@link SpanLimitException.Limit#FRACTION_LENGTH}), not
 * rounded. No option moves either limit.
 *
 * <p><b>A text has at most 64 code points</b>, and a longer one is refused whatever it spells, by a
 * {@link DurationConstraintException}: the bound is this library's, and {@link DurationFormat#builder()} makes a format
 * of another, 512 at most, and a write refuses a duration whose text is outside the lengths.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It judges the text's length first, against {@code minLength} and {@code maxLength}, in code points, a
 * pair one and a lone surrogate one: a text of more than {@code maxLength}, 64 unless it is set, is refused whatever it
 * spells. It then reads the form strictly, as above, and judges the duration against {@code fractionDigits}, then its
 * lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax}, then
 * {@code multipleOf}. The bounds compare the signed value, as {@link Duration#compareTo} does; {@code multipleOf}
 * judges the magnitude, so {@code -PT30M} is a multiple of {@code PT15M}. Each read is named for what it answers:
 * {@link #readDuration}, {@link #readString}, the text as given, and {@link #readValue(CharSequence, DurationValue)},
 * what the caller's value function makes of the seconds and the nanosecond, given at the read. A refused read throws
 * what the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing,
 * and {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. The one exception is a bound on the text's length, since a write spells a
 * duration one way and a read admits others: {@code P1D} reads under {@code maxLength(3)}, and its write,
 * {@code PT24H}, is refused for {@code MAX_LENGTH}.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as an equal duration:
 * {@code PT}, then hours, minutes and seconds, each left out where it is zero, the hours carrying the days, so that
 * {@code P3W} is written {@code PT504H}; the seconds' fraction in the fewest digits that state it; {@code -} before a
 * negative duration; and {@code PT0S} for zero. It refuses where that read would refuse the text, its length among it,
 * and a value the form has no text for, through the format's {@link WriteRefusal}, and the sink is then as it was. A
 * write of a {@code String} appends it as given, where a read of it would succeed. A write of the parts also writes
 * into a {@code byte[]}, from an offset, and answers the index after the text, under the same refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class DurationFormat {

    /**
     * The standard's reading, the format of every duration of up to 64 code points: no option set, and the library's
     * refusals.
     */
    public static final DurationFormat STANDARD = builder().build();

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private static final DurationValue<Duration> DURATION = Duration::ofSeconds;
    private static final DurationValue<Boolean> ADMITTED = (seconds, nano) -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    private final int minLength;
    private final int maxLength;
    /** Each null where unset. */
    private final Duration min;
    private final Duration exclusiveMin;
    private final Duration max;
    private final Duration exclusiveMax;
    private final Long fractionDigits;
    private final Duration multipleOf;
    private final int fractionStep;
    /** Each bound in nanoseconds, which every one fits, so that a duration read is judged on its sum. */
    private final long minNanos;
    private final long exclusiveMinNanos;
    private final long maxNanos;
    private final long exclusiveMaxNanos;
    /** {@code multipleOf} in nanoseconds, 1 where it is unset. */
    private final long step;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private DurationFormat(Builder builder, int fractionStep) {
        this.minLength = Options.minLength(builder.minLength);
        this.maxLength = Options.maxLength(builder.maxLength);
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.fractionDigits = builder.fractionDigits;
        this.multipleOf = builder.multipleOf;
        this.fractionStep = fractionStep;
        this.minNanos = min == null ? Long.MIN_VALUE : min.toNanos();
        this.exclusiveMinNanos = exclusiveMin == null ? Long.MIN_VALUE : exclusiveMin.toNanos();
        this.maxNanos = max == null ? Long.MAX_VALUE : max.toNanos();
        this.exclusiveMaxNanos = exclusiveMax == null ? Long.MAX_VALUE : exclusiveMax.toNanos();
        this.step = multipleOf == null ? 1 : multipleOf.toNanos();
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of a duration of up to 64 code points, no other option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readDuration(CharSequence, int, int)}, of the whole of {@code text}. */
    public Duration readDuration(CharSequence text) {
        return readDuration(text, 0, Formats.length(text));
    }

    /**
     * The duration {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link SpanSyntaxException}, a {@link DurationConstraintException} or a {@link SpanLimitException},
     *         where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Duration readDuration(CharSequence text, int from, int to) {
        return (Duration) judged(Formats.checked(text, from, to), from, to, DURATION, READ);
    }

    /**
     * As {@link #readDuration(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets.
     */
    public Duration readDuration(byte[] text, int from, int to) {
        return (Duration) judged(Formats.checked(text, from, to), from, to, DURATION, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DurationValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, DurationValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the seconds and the nanosecond of the duration {@code [from, to)} of {@code text}
     * names, if the options admit it. The options are judged before {@code value} is called, so a refused duration is
     * never made; what it returns or throws is the read's, null included.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function returns null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, DurationValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DurationValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, DurationValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readDuration(CharSequence, int, int)} would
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

    /** As {@link #tryReadDuration(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Duration> tryReadDuration(CharSequence text) {
        return tryReadDuration(text, 0, Formats.length(text));
    }

    /**
     * The duration {@link #readDuration(CharSequence, int, int)} would answer, or empty where it would refuse the
     * text. The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<Duration> tryReadDuration(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, DURATION, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, DurationValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, DurationValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, DurationValue)} would answer, or empty where it would refuse the
     * text. The refusal is not called. A value function that returns null is a {@code NullPointerException}, as at
     * {@code readValue}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function returns null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, DurationValue<T> value) {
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
     * Whether a read of {@code [from, to)} of {@code text} would answer a duration: no refusal is called, and no
     * exception made.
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
     * Whether a write of {@code duration} would succeed: true exactly when the same format's write of it would write
     * it, and false where it would refuse it, for a magnitude the form cannot spell, the length of the text it would
     * make, or another option. It calls neither refusal, makes no text, and allocates nothing. Every duration a read
     * of this format answers is writable, but where only {@code minLength} or {@code maxLength} refuses its one
     * spelling, which may be shorter or longer than the text read: {@code P1D} is written {@code PT24H}.
     *
     * @throws NullPointerException if {@code duration} is null
     */
    public boolean isWritable(Duration duration) {
        Objects.requireNonNull(duration, "duration");
        return SpanText.withinMagnitude(duration.getSeconds(), duration.getNano())
                && admitted(duration.getSeconds(), duration.getNano()) == null;
    }

    /**
     * Whether a write of the parts would succeed, as {@link #isWritable(Duration)} answers it: false too for a
     * {@code nano} no read hands a value function, which the write refuses as an {@link IllegalArgumentException}.
     */
    public boolean isWritable(long seconds, int nano) {
        return nano >= 0 && nano < NANOS_PER_SECOND && SpanText.withinMagnitude(seconds, nano)
                && admitted(seconds, nano) == null;
    }

    /** The least length of a text, in code points, in force: the one given, or 0 unless it is set. */
    public long minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, in force: the one given, or 64 unless it is set. */
    public long maxLength() {
        return maxLength;
    }

    public Optional<Duration> min() {
        return Optional.ofNullable(min);
    }

    public Optional<Duration> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<Duration> max() {
        return Optional.ofNullable(max);
    }

    public Optional<Duration> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    /** The digits of a second a value is held to a whole number of, as given, or empty where it is unset. */
    public OptionalLong fractionDigits() {
        return Options.given(fractionDigits);
    }

    public Optional<Duration> multipleOf() {
        return Optional.ofNullable(multipleOf);
    }

    /**
     * Appends {@code duration} to {@code sink}, which {@link #readDuration} reads back to an equal duration.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a {@link SpanTextException}
     *         for a magnitude past 2<sup>63</sup> - 1 nanoseconds, which the form cannot spell, or a
     *         {@link DurationConstraintException} for a text whose length, or a duration, the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Duration duration) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(duration, "duration");
        write(sink, duration.getSeconds(), duration.getNano(), duration);
    }

    /**
     * Appends the duration of {@code seconds} and {@code nano}, as a {@link DurationValue} is handed them, which
     * {@link #readValue(CharSequence, DurationValue)} reads back to the same two.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(StringBuilder,
     *         Duration)} refuses
     * @throws IllegalArgumentException if {@code nano} is outside {@code 0} to {@code 999999999}
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long seconds, int nano) {
        Objects.requireNonNull(sink, "sink");
        write(sink, seconds, nano, null);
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
     * Writes the duration of {@code seconds} and {@code nano}, as a {@link DurationValue} is handed them, into
     * {@code destination} from {@code offset}: ASCII octets, as {@link #write(StringBuilder, long, int)} appends them,
     * under the same refusals.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write to a {@code StringBuilder}
     *         refuses
     * @throws IllegalArgumentException if {@code nano} is outside {@code 0} to {@code 999999999}
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long seconds, int nano) {
        Objects.requireNonNull(destination, "destination");
        check(seconds, nano, null);
        return SpanText.writeDuration(seconds, nano, destination, offset);
    }

    /** {@code duration} where a value is written, and null where its parts are, which are then a caller's. */
    private void write(StringBuilder sink, long seconds, int nano, Duration duration) {
        check(seconds, nano, duration);
        SpanText.appendDuration(sink, seconds, nano);
    }

    /**
     * Refuses a duration the form cannot spell or the options refuse, handing the refusal {@code duration}, or the
     * parts where it is null.
     */
    private void check(long seconds, int nano, Duration duration) {
        Constraint broken = broken(seconds, nano, duration == null, writeRefusal, duration);
        if (broken != null) {
            if (broken == Constraint.MIN_LENGTH || broken == Constraint.MAX_LENGTH) {
                throw duration != null ? writeRefusal.length(duration, this, broken, figure(broken))
                        : writeRefusal.length(seconds, nano, this, broken, figure(broken));
            }
            throw duration != null ? writeRefusal.constraint(duration, this, broken)
                    : writeRefusal.constraint(seconds, nano, this, broken);
        }
    }

    /**
     * The option the parts break, or null where every one admits them, refusing through {@code refusal} what the
     * form cannot spell, handed {@code duration} or, where it is null, the parts, and as an
     * {@link IllegalArgumentException} a part no read hands a value function.
     */
    private Constraint broken(long seconds, int nano, boolean fields, WriteRefusal refusal, Duration duration) {
        if (fields) {
            DateTimeText.checkField("nano", nano, 0, NANOS_PER_SECOND - 1);
        }
        if (!SpanText.withinMagnitude(seconds, nano)) {
            throw duration != null ? refusal.unwritable(duration, this, SpanTextException.Reason.MAGNITUDE)
                    : refusal.unwritable(seconds, nano, this, SpanTextException.Reason.MAGNITUDE);
        }
        return admitted(seconds, nano);
    }

    /**
     * The option a duration within the form's magnitude breaks, the length of the text a write would make first, or
     * null where every one admits it.
     */
    private Constraint admitted(long seconds, int nano) {
        int length = SpanText.durationLength(seconds, nano);
        if (length < minLength) {
            return Constraint.MIN_LENGTH;
        }
        if (length > maxLength) {
            return Constraint.MAX_LENGTH;
        }
        // The product may pass a long's range where the sum does not: it wraps, and the sum comes back exact.
        return judge(seconds * NANOS_PER_SECOND + nano);
    }

    /**
     * The length, the one scan and the one judgement behind every read and the write of a text: a read throws what
     * the read refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so
     * that it makes no exception.
     */
    private Object judged(Object text, int from, int to, DurationValue<?> value, int mode) {
        int judged = Formats.length(text, from, to, minLength, maxLength);
        if (judged != 0) {
            Constraint length = judged < 0 ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
            if (mode == QUIET) {
                return REFUSED;
            }
            throw mode == READ ? readRefusal.length(Input.sequence(text), from, to, this, length, figure(length))
                    : writeRefusal.length((CharSequence) text, this, length, figure(length));
        }
        long magnitude = SpanGrammar.duration(text, from, to);
        if (magnitude < 0) {
            if (mode == QUIET) {
                return REFUSED;
            }
            throw refused(text, from, to, magnitude, mode);
        }
        long nanos = SpanGrammar.negative(text, from, to) ? -magnitude : magnitude;
        long seconds = Math.floorDiv(nanos, NANOS_PER_SECOND);
        int nano = (int) Math.floorMod(nanos, NANOS_PER_SECOND);
        Constraint broken = judge(nanos);
        if (broken == null) {
            return Formats.made(value.of(seconds, nano));
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        throw mode == READ ? readRefusal.constraint(Input.sequence(text), from, to, this, broken, seconds, nano)
                : writeRefusal.constraint((CharSequence) text, this, broken);
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private RuntimeException refused(Object text, int from, int to, long scanned, int mode) {
        int index = SpanGrammar.index(scanned);
        if (SpanGrammar.isLimit(scanned)) {
            Limit limit = SpanGrammar.limit(scanned);
            long bound = SpanGrammar.bound(text, from, to, limit);
            return mode == READ ? readRefusal.limit(Input.sequence(text), from, to, this, limit, bound, index)
                    : writeRefusal.limit((CharSequence) text, this, limit, bound, index);
        }
        Reason reason = SpanGrammar.reason(scanned);
        return mode == READ ? readRefusal.syntax(Input.sequence(text), from, to, this, reason, index)
                : writeRefusal.syntax((CharSequence) text, this, reason, index);
    }

    /** A fraction step divides a second, so a signed sum is on the grid where its nanosecond of the second is. */
    private Constraint judge(long nanos) {
        if (nanos % fractionStep != 0) {
            return Constraint.FRACTION_DIGITS;
        }
        if (nanos < minNanos) {
            return Constraint.MIN;
        }
        if (nanos <= exclusiveMinNanos) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (nanos > maxNanos) {
            return Constraint.MAX;
        }
        if (exclusiveMax != null && nanos >= exclusiveMaxNanos) {
            return Constraint.EXCLUSIVE_MAX;
        }
        return Math.abs(nanos) % step != 0 ? Constraint.MULTIPLE_OF : null;
    }

    /** The figure of {@code constraint} a {@link DurationConstraintException} states, a length or the digits. */
    long figure(Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> minLength;
            case MAX_LENGTH -> maxLength;
            default -> fractionDigits;
        };
    }

    Duration bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            case MULTIPLE_OF -> multipleOf;
            case MIN_LENGTH, MAX_LENGTH, FRACTION_DIGITS ->
                    throw new IllegalArgumentException(constraint + " has no bound");
        };
    }

    /**
     * What a read of a {@link DurationFormat} throws in place of a duration it refuses: the format is built with one,
     * and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given what
     * the read was, the sequence and the range, then the format that refused, then why it refused, and answers the
     * exception to throw, which must not be null. It is called only where a read refuses, and never by a
     * {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No method has a default, so
     * that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a duration. {@link #detail} words it.
         *
         * @param reason what was wrong, as {@link SpanSyntaxException#reason()} says it
         * @param index where, as {@link SpanSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the
         * text, which may be no duration.
         * The text's own length is not handed: a text past the bound is read no further than judging needs.
         *
         * @param bound the format's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code
         *         points
         */
        RuntimeException length(CharSequence text, int from, int to, DurationFormat format, Constraint constraint,
                long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, the duration of {@code seconds} and {@code nano}, as
         * {@link DurationValue#of} is handed them, which breaks {@code constraint} of {@code format}, the first
         * option in judging order it breaks.
         */
        RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format, Constraint constraint,
                long seconds, int nano);

        /**
         * The exception for {@code [from, to)} of {@code text}, of the form and past {@code limit}, which no option
         * moves: a fraction of more than nine digits, or a magnitude past 2<sup>63</sup> - 1 nanoseconds.
         *
         * @param bound the figure passed, as {@link SpanLimitException#bound()} says it
         * @param index where, as {@link SpanLimitException#index()} says it: into {@code text}, not the range
         */
        RuntimeException limit(CharSequence text, int from, int to, DurationFormat format, Limit limit, long bound,
                int index);

        /**
         * The refusal a format reads with where it is given none: a {@link SpanSyntaxException}, a
         * {@link DurationConstraintException} or a {@link SpanLimitException}, with what its method is given and
         * nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.DURATION_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link SpanSyntaxException#detail()} words it.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            return SpanGrammar.detail(true, text, from, to, reason, index);
        }
    }

    /**
     * What a write of a {@link DurationFormat} throws in place of a value it refuses: the format is built with one, and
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
        RuntimeException syntax(CharSequence text, DurationFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written, that breaks {@code constraint} of {@code format},
         * an option of the duration it states.
         */
        RuntimeException constraint(CharSequence text, DurationFormat format, Constraint constraint);

        /**
         * The exception for {@code duration}, a value written, that breaks {@code constraint} of {@code format},
         * an option of the duration.
         */
        RuntimeException constraint(Duration duration, DurationFormat format, Constraint constraint);

        /**
         * The exception for the parts of a write by parts, into a {@code StringBuilder} or a {@code byte[]}, that break
         * {@code constraint} of {@code format}, as a value's do.
         */
        RuntimeException constraint(long seconds, int nano, DurationFormat format, Constraint constraint);

        /**
         * The exception for {@code text}, a {@code String} written, whose length breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH} of {@code format}.
         */
        RuntimeException length(CharSequence text, DurationFormat format, Constraint constraint, long bound);

        /**
         * The exception for {@code duration}, a value written, the length of the text it would be written as breaking
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH} of {@code format}.
         */
        RuntimeException length(Duration duration, DurationFormat format, Constraint constraint, long bound);

        /**
         * The exception for the parts of a write by parts, into a {@code StringBuilder} or a {@code byte[]}, whose
         * text's length breaks {@code constraint}, as a value's does.
         */
        RuntimeException length(long seconds, int nano, DurationFormat format, Constraint constraint, long bound);

        /** The exception for {@code text}, a {@code String} written, past {@code limit}, at {@code index} of it. */
        RuntimeException limit(CharSequence text, DurationFormat format, Limit limit, long bound, int index);

        /** The exception for {@code duration}, which the form has no text for: {@code reason} says why. */
        RuntimeException unwritable(Duration duration, DurationFormat format, SpanTextException.Reason reason);

        /** The exception for the parts of a write by parts, which the form has no text for, for {@code reason}. */
        RuntimeException unwritable(long seconds, int nano, DurationFormat format, SpanTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link SpanSyntaxException}, a
         * {@link DurationConstraintException}, a {@link SpanLimitException} or a {@link SpanTextException}, holding
         * nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.DURATION_WRITE;
        }
    }

    /**
     * The options of a {@link DurationFormat} and its refusals, each unset or the library's until given but for
     * {@code maxLength}; an option given twice is the second.
     */
    public static final class Builder {

        private Long minLength;
        private Long maxLength;
        private Duration min;
        private Duration exclusiveMin;
        private Duration max;
        private Duration exclusiveMax;
        private Long fractionDigits;
        private Duration multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The greatest length of a text, in code points: 64 unless it is given, and 1 to 512. */
        public Builder maxLength(long maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(long minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The least duration admitted. */
        public Builder min(Duration min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The duration every duration admitted is greater than. */
        public Builder exclusiveMin(Duration exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest duration admitted. */
        public Builder max(Duration max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The duration every duration admitted is less than. */
        public Builder exclusiveMax(Duration exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a duration that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It
         * constrains the value and not a spelling: {@code PT0.50S} is admitted under 1, being half a second.
         */
        public Builder fractionDigits(long fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /** Admits only a duration whose magnitude is a whole multiple of {@code multipleOf}: {@code PT15M}. */
        public Builder multipleOf(Duration multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /** What a read throws in place of a duration it refuses: {@link ReadRefusal#throwing()} until given. */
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
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; where {@code min} and {@code exclusiveMin} are both set, or {@code max} and
         *         {@code exclusiveMax}, or the bounds admit no duration: the lower greater than the upper, or the two
         *         one duration and either exclusive; where {@code fractionDigits} is outside 0 to 9; where
         *         {@code multipleOf} is zero or negative; or where a bound or {@code multipleOf} has a magnitude past
         *         2<sup>63</sup> - 1 nanoseconds, which no text reads to
         */
        public DurationFormat build() {
            Options.checkLengths(minLength == null ? 0 : minLength,
                    maxLength == null ? Options.DEFAULT_MAX_LENGTH : maxLength);
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, Duration::compareTo);
            int fractionStep = fractionDigits == null ? 1 : Options.fractionStep(fractionDigits);
            if (multipleOf != null && (multipleOf.isZero() || multipleOf.isNegative())) {
                throw new IllegalArgumentException("multipleOf " + multipleOf + " is not greater than zero, and a "
                        + "step is");
            }
            Options.checkMagnitude("min", min);
            Options.checkMagnitude("exclusiveMin", exclusiveMin);
            Options.checkMagnitude("max", max);
            Options.checkMagnitude("exclusiveMax", exclusiveMax);
            Options.checkMagnitude("multipleOf", multipleOf);
            return new DurationFormat(this, fractionStep);
        }
    }
}
