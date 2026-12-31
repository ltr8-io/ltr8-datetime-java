package io.ltr8.datetime;

import io.ltr8.datetime.PeriodConstraintException.Constraint;
import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.time.Period;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Reads a period and writes it, under one set of options: from {@link #builder()}. Immutable, and as safe to share
 * between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>A calendar span read strictly to a {@link Period}: a signed whole number of months, of which a year is twelve, so
 * {@code P1Y} and {@code P12M} are one value, and {@code P0Y}, {@code P0M} and {@code -P0M} are one value. The period
 * returned is in years and months, each of the sign of the whole, as {@link Period#normalized()} gives, and has no
 * days.
 *
 * <p><b>The form is RFC 3339 Appendix A's {@code duration}, cut as XML Schema 1.1 Part 2 cuts ISO 8601's duration</b>:
 * this is the calendar cut, {@code yearMonthDuration} (§3.4.26), and {@link DurationFormat} reads the other,
 * {@code dayTimeDuration} (§3.4.27). A week, a day and a time part each have a fixed number of seconds and no number
 * of months, so none is a component here. What is read is an optional {@code -}, then {@code P}, then {@code nY},
 * {@code nM}, or both in that order, each {@code n} one or more of {@code 0} to {@code 9}, with no fraction.
 *
 * <p>Against RFC 3339's {@code duration} that is wider by the sign, and narrower by the cut, which drops the day
 * {@code dur-month} may carry ({@code P1M15D}) and the time part of {@code dur-date}; it is {@code yearMonthDuration}'s
 * form. Its range is narrower than either form's: this library's range is a signed 32-bit number of months,
 * {@code -2147483648} to {@code 2147483647}, which every common host holds, and a text naming more is refused for
 * that limit, which no option moves ({@link SpanLimitException.Limit#MONTHS_RANGE}).
 *
 * <p><b>A text has at most 64 code points</b>, and a longer one is refused whatever it spells, by a
 * {@link PeriodConstraintException}: the bound is this library's, and {@link PeriodFormat#builder()} makes a format of
 * another, 512 at most, and a write refuses a period whose text is outside the lengths.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It judges the text's length first, against {@code minLength} and {@code maxLength}, in code points, a
 * pair one and a lone surrogate one: a text of more than {@code maxLength}, 64 unless it is set, is refused whatever it
 * spells. It then reads the form strictly, as above, and judges the period against its lower bound, {@code min} or
 * {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax}, then {@code multipleOf}.
 * <b>Each compares the number of months</b>, {@link Period#toTotalMonths()}: {@code P1Y} and {@code P12M} are one
 * bound. {@code multipleOf} judges the magnitude, so {@code -P6M} is a multiple of {@code P3M}. Each read is named for
 * what it answers: {@link #readPeriod}, {@link #readString}, the text as given, and
 * {@link #readValue(CharSequence, PeriodValue)}, what the caller's value function makes of the months, given at the read. A
 * refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in
 * place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. A read answers a period's {@code normalized()} value, and never one with
 * days. The one exception is a bound on the text's length, since a write spells a period one way and a read admits
 * others: {@code P12M} reads under {@code minLength(4)}, and its write, {@code P1Y}, is refused for {@code MIN_LENGTH}.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same number of
 * months: {@code P}, then the years, which carry every twelve months, and the months, each left out where it is zero;
 * {@code -} before a negative period; and {@code P0M} for zero. {@code Period.ofMonths(18)} is written {@code P1Y6M},
 * which reads back as {@code Period.of(1, 6, 0)}, its {@code normalized()} value. It refuses where that read would
 * refuse the text, its length among it, and a value the form has no text for, through the format's
 * {@link WriteRefusal}, and the sink is then as it was. A write of a {@code String} appends it as given, where a read
 * of it would succeed. A write of the parts also writes into a {@code byte[]}, from an offset, and answers the index
 * after the text, under the same refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class PeriodFormat {

    private static final Comparator<Period> MONTHS = Comparator.comparingLong(Period::toTotalMonths);

    /**
     * The standard's reading under the library's default bounds, the format of every period of up to 64 code points:
     * no option set, and the library's refusals.
     */
    public static final PeriodFormat STANDARD = builder().build();

    private static final PeriodValue<Period> PERIOD = Periods::of;
    private static final PeriodValue<Boolean> ADMITTED = months -> Boolean.TRUE;
    /** What the judging of a quiet read answers for a refusal: no period is of so many months. */
    private static final long NO_MONTHS = Long.MIN_VALUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    private final int minLength;
    private final int maxLength;
    /** Each null where unset. */
    private final Period min;
    private final Period exclusiveMin;
    private final Period max;
    private final Period exclusiveMax;
    private final Period multipleOf;
    /** Each bound in months, so that a period read is judged on its months. */
    private final long minMonths;
    private final long exclusiveMinMonths;
    private final long maxMonths;
    private final long exclusiveMaxMonths;
    /** {@code multipleOf} in months, 1 where it is unset. */
    private final long step;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private PeriodFormat(Builder builder) {
        this.minLength = Options.minLength(builder.minLength);
        this.maxLength = Options.maxLength(builder.maxLength);
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.multipleOf = builder.multipleOf;
        this.minMonths = min == null ? Long.MIN_VALUE : min.toTotalMonths();
        this.exclusiveMinMonths = exclusiveMin == null ? Long.MIN_VALUE : exclusiveMin.toTotalMonths();
        this.maxMonths = max == null ? Long.MAX_VALUE : max.toTotalMonths();
        this.exclusiveMaxMonths = exclusiveMax == null ? Long.MAX_VALUE : exclusiveMax.toTotalMonths();
        this.step = multipleOf == null ? 1 : multipleOf.toTotalMonths();
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of a period of up to 64 code points, no other option set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readPeriod(CharSequence, int, int)}, of the whole of {@code text}. */
    public Period readPeriod(CharSequence text) {
        return readPeriod(text, 0, Formats.length(text));
    }

    /**
     * The period {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link SpanSyntaxException}, a {@link PeriodConstraintException} or a {@link SpanLimitException},
     *         where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Period readPeriod(CharSequence text, int from, int to) {
        return (Period) judged(Formats.checked(text, from, to), from, to, PERIOD, READ);
    }

    /**
     * As {@link #readPeriod(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets.
     */
    public Period readPeriod(byte[] text, int from, int to) {
        return (Period) judged(Formats.checked(text, from, to), from, to, PERIOD, READ);
    }

    /** As {@link #readInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public int readInt(CharSequence text) {
        return readInt(text, 0, Formats.length(text));
    }

    /**
     * The months of the period {@code [from, to)} of {@code text} names, if the options admit it, under the same
     * refusals as {@link #readPeriod(CharSequence, int, int)}: the one figure a {@link PeriodValue} is handed, since
     * a period here is of years and months alone, within 32 bits. Nothing is allocated where the text is read.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, as the read of a {@link Period} refuses
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public int readInt(CharSequence text, int from, int to) {
        return (int) admitted(Formats.checked(text, from, to), from, to, READ);
    }

    /** As {@link #readInt(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public int readInt(byte[] text, int from, int to) {
        return (int) admitted(Formats.checked(text, from, to), from, to, READ);
    }

    /** As {@link #tryReadInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalInt tryReadInt(CharSequence text) {
        return tryReadInt(text, 0, Formats.length(text));
    }

    /**
     * The months {@link #readInt(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public OptionalInt tryReadInt(CharSequence text, int from, int to) {
        long months = admitted(Formats.checked(text, from, to), from, to, QUIET);
        return months == NO_MONTHS ? OptionalInt.empty() : OptionalInt.of((int) months);
    }

    /** As {@link #tryReadInt(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public OptionalInt tryReadInt(byte[] text, int from, int to) {
        long months = admitted(Formats.checked(text, from, to), from, to, QUIET);
        return months == NO_MONTHS ? OptionalInt.empty() : OptionalInt.of((int) months);
    }

    /** As {@link #readValue(CharSequence, int, int, PeriodValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, PeriodValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the months of the period {@code [from, to)} of {@code text} names, if the options
     * admit it. The options are judged before {@code value} is called, so a refused period is never made; what it
     * returns or throws is the read's. A value function may not answer null: every read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, PeriodValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, PeriodValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, PeriodValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readPeriod(CharSequence, int, int)} would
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

    /** As {@link #tryReadPeriod(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Period> tryReadPeriod(CharSequence text) {
        return tryReadPeriod(text, 0, Formats.length(text));
    }

    /**
     * The period {@link #readPeriod(CharSequence, int, int)} would answer, or empty where it would refuse the
     * text. The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<Period> tryReadPeriod(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, PERIOD, QUIET), REFUSED);
    }

    /** As {@link #tryReadPeriod(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Period> tryReadPeriod(byte[] text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, PERIOD, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, PeriodValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, PeriodValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, PeriodValue)} would answer, or empty where it would refuse the
     * text. The refusal is not called. A value function may not answer null: every read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, PeriodValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /**
     * As {@link #tryReadValue(CharSequence, int, int, PeriodValue)}, of the octets {@code [from, to)} of {@code text}.
     */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, PeriodValue<T> value) {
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
     * Whether a read of {@code [from, to)} of {@code text} would answer a period: no refusal is called, and no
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
     * Whether a write of {@code text} as a {@code String} would succeed: the same answer as {@link #isValid}, since a
     * write of a text writes it as given where the read reads it. It calls neither refusal and makes no exception.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(text);
    }

    /**
     * Whether a write of {@code period} would succeed: true exactly when the same format's write of it would write
     * it, and false where it would refuse it, for days or months the form cannot spell, the length of the text it
     * would make, or another option. It calls neither refusal, makes no text, and allocates nothing. Every period a
     * read of this format answers is writable, but where only {@code minLength} or {@code maxLength} refuses its one
     * spelling, which may be shorter or longer than the text read: {@code P12M} is written {@code P1Y}. A period with
     * days is no period a read answers.
     *
     * @throws NullPointerException if {@code period} is null
     */
    public boolean isWritable(Period period) {
        Objects.requireNonNull(period, "period");
        long months = period.toTotalMonths();
        return period.getDays() == 0 && months >= Integer.MIN_VALUE && months <= Integer.MAX_VALUE
                && broken((int) months) == null;
    }

    /** Whether a write of the period of {@code months} would succeed, as {@link #isWritable(Period)} answers it. */
    public boolean isWritable(int months) {
        return broken(months) == null;
    }

    /** The least length of a text, in code points, in force: the one given, or 0 unless it is set. */
    public long minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, in force: the one given, or 64 unless it is set. */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The largest {@code maxLength} the builder takes, in code points: 512, eight times the default. A
     * {@link PeriodConstraintException.Constraint#MAX_LENGTH} refusal whose {@code bound()} is the format's
     * {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long maxLengthCeiling() {
        return Options.GREATEST_MAX_LENGTH;
    }

    /** The fewest months admitted, as given, or empty where it is unset. */
    public Optional<Period> min() {
        return Optional.ofNullable(min);
    }

    /** The months every period admitted is more than, as given, or empty where it is unset. */
    public Optional<Period> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    /** The most months admitted, as given, or empty where it is unset. */
    public Optional<Period> max() {
        return Optional.ofNullable(max);
    }

    /** The months every period admitted is fewer than, as given, or empty where it is unset. */
    public Optional<Period> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    /** The step a period admitted is a whole multiple of, in months, as given, or empty where it is unset. */
    public Optional<Period> multipleOf() {
        return Optional.ofNullable(multipleOf);
    }

    /**
     * Appends {@code period} to {@code sink} by its months, which {@link #readPeriod} reads back to
     * {@code period.normalized()}: the same months.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a {@link SpanTextException}
     *         for a period with days, or of months outside 32 bits, which the form cannot spell, or a
     *         {@link PeriodConstraintException} for a text whose length, or a period, the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Period period) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(period, "period");
        if (period.getDays() != 0) {
            throw writeRefusal.unwritable(this, SpanTextException.Reason.DAYS);
        }
        long months = period.toTotalMonths();
        if (months < Integer.MIN_VALUE || months > Integer.MAX_VALUE) {
            throw writeRefusal.unwritable(this, SpanTextException.Reason.MONTHS_RANGE);
        }
        check((int) months);
        SpanText.appendPeriod(sink, (int) months);
    }

    /**
     * Appends the period of {@code months}, as a {@link PeriodValue} is handed them, which
     * {@link #readValue(CharSequence, PeriodValue)} reads back to the same months.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link PeriodConstraintException} for a text whose length, or a period, the options refuse
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int months) {
        Objects.requireNonNull(sink, "sink");
        check(months);
        SpanText.appendPeriod(sink, months);
    }

    /**
     * Writes the period of {@code months}, as a {@link PeriodValue} is handed them, into {@code destination} from
     * {@code offset}: ASCII octets, as {@link #write(StringBuilder, int)} appends them, under the same refusals.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write to a {@code StringBuilder}
     *         refuses
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, int months) {
        Objects.requireNonNull(destination, "destination");
        check(months);
        return SpanText.writePeriod(months, destination, offset);
    }

    /**
     * Refuses a period the options refuse: its length, handed the count of its text and no text; then a bound or the
     * step, handing the refusal the text the write would have appended, which is spelt only here, where it is refused.
     */
    private void check(int months) {
        Constraint broken = broken(months);
        if (broken == Constraint.MIN_LENGTH || broken == Constraint.MAX_LENGTH) {
            throw writeRefusal.length(this, broken, SpanText.periodLength(months), figure(broken));
        }
        if (broken != null) {
            StringBuilder text = new StringBuilder(16);
            SpanText.appendPeriod(text, months);
            throw writeRefusal.bound(text.toString(), this, broken, bound(broken));
        }
    }

    /** The option the months break, or null where every one admits them. */
    private Constraint broken(int months) {
        int length = SpanText.periodLength(months);
        if (length < minLength) {
            return Constraint.MIN_LENGTH;
        }
        if (length > maxLength) {
            return Constraint.MAX_LENGTH;
        }
        return judge(months);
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
     * The length, the one scan and the one judgement behind every read and the write of a text: a read throws what
     * the read refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so
     * that it makes no exception.
     */
    private Object judged(Object text, int from, int to, PeriodValue<?> value, int mode) {
        long months = admitted(text, from, to, mode);
        return months == NO_MONTHS ? REFUSED
                : Objects.requireNonNull(value.of((int) months), "the value function answered null");
    }

    /**
     * The months of the period {@code [from, to)} of {@code text} names, where every option admits it: a read throws
     * what the read refusal answers, a write what the write refusal answers, and a quiet read answers
     * {@link #NO_MONTHS}, which no period is.
     */
    private long admitted(Object text, int from, int to, int mode) {
        int judged = Formats.length(text, from, to, minLength, maxLength);
        if (judged != 0) {
            Constraint length = judged < 0 ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
            if (mode == QUIET) {
                return NO_MONTHS;
            }
            long count = Formats.count(text, from, to);
            throw mode == READ ? readRefusal.length(Input.sequence(text), from, to, this, length, count,
                    figure(length)) : writeRefusal.length(this, length, count, figure(length));
        }
        long magnitude = SpanGrammar.period(text, from, to);
        if (magnitude < 0) {
            if (mode == QUIET) {
                return NO_MONTHS;
            }
            throw refused(text, from, to, magnitude, mode);
        }
        int months = (int) (SpanGrammar.negative(text, from, to) ? -magnitude : magnitude);
        Constraint broken = judge(months);
        if (broken == null) {
            return months;
        }
        if (mode == QUIET) {
            return NO_MONTHS;
        }
        throw mode == READ ? readRefusal.bound(Input.sequence(text), from, to, this, broken, bound(broken))
                : writeRefusal.bound((CharSequence) text, this, broken, bound(broken));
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

    private Constraint judge(long months) {
        if (months < minMonths) {
            return Constraint.MIN;
        }
        if (months <= exclusiveMinMonths) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (months > maxMonths) {
            return Constraint.MAX;
        }
        if (months >= exclusiveMaxMonths) {
            return Constraint.EXCLUSIVE_MAX;
        }
        return Math.abs(months) % step != 0 ? Constraint.MULTIPLE_OF : null;
    }

    /** The figure of {@code constraint} a {@link PeriodConstraintException} states: a length. */
    long figure(Constraint constraint) {
        return constraint == Constraint.MIN_LENGTH ? minLength : maxLength;
    }

    Period bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            case MULTIPLE_OF -> multipleOf;
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " has no bound");
        };
    }

    /**
     * What a read of a {@link PeriodFormat} throws in place of a period it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is handed the very
     * sequence the read was given, the same reference, and the range, then the format that refused, then why it
     * refused, and answers the exception to throw, which must not be null; a read of octets hands a view of the same
     * array, made only for the refusal, whose every character is the octet of its value. It is called only where a read
     * refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No
     * method has a default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a period. {@link #detail} words it.
         *
         * @param reason what was wrong, as {@link SpanSyntaxException#reason()} says it
         * @param index where, as {@link SpanSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points, {@code count}, a range of
         * octets counted as UTF-8, is outside the format's lengths: {@code constraint} is {@code MIN_LENGTH} or
         * {@code MAX_LENGTH}, and {@code bound} the length it was held to. The length is judged before the form, so the
         * text may be of any form. The count is counted only here, where the text is refused.
         */
        RuntimeException length(CharSequence text, int from, int to, PeriodFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a period that breaks {@code constraint} of
         * {@code format}, the first option in judging order it breaks: a bound, or {@code MULTIPLE_OF}, whose value
         * is {@code bound}, the step. {@code MIN_LENGTH} and {@code MAX_LENGTH} never arrive here, but at
         * {@link #length}.
         */
        RuntimeException bound(CharSequence text, int from, int to, PeriodFormat format, Constraint constraint,
                Period bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, of the form and past {@code limit}, which no option
         * moves: months outside 32 bits.
         *
         * @param bound the figure passed, as {@link SpanLimitException#bound()} says it
         * @param index where, as {@link SpanLimitException#index()} says it: into {@code text}, not the range
         */
        RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format, Limit limit, long bound,
                int index);

        /**
         * The refusal a format reads with where it is given none: a {@link SpanSyntaxException}, a
         * {@link PeriodConstraintException} or a {@link SpanLimitException}, with what its method is given and
         * nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.PERIOD_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link SpanSyntaxException#detail()} words it.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            return SpanGrammar.detail(false, text, from, to, reason, index);
        }
    }

    /**
     * What a write of a {@link PeriodFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write, and a value
     * the form has no text for. Each method answers the exception to throw, which must not be null; it is called only
     * where a write refuses, and the sink is then as it was. A method is handed text alone, never the value: a write of
     * a {@code String} hands the caller's own text, and a write of a value or of parts hands the text the write would
     * have made, spelt only when the refusal is called. {@link #length} is handed no text, but the count and the bound.
     * A value the form has no text for is handed nothing of the value, only the format and the reason. The library's
     * refusal, {@link #throwing()}, holds nothing of what it is handed. No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}. No write of a value reaches it.
         */
        RuntimeException syntax(CharSequence text, PeriodFormat format, Reason reason, int index);

        /**
         * The exception for a {@code String} written, or a period or its months written, whose text's length in code points,
         * {@code count}, is outside the format's lengths: {@code constraint} is {@code MIN_LENGTH} or
         * {@code MAX_LENGTH}, and {@code bound} the length it was held to. It is handed no text, of a {@code String} or
         * of a value: the count and the bound say what a caller needs, and a value's text is not spelt for it.
         */
        RuntimeException length(PeriodFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, written, that breaks {@code constraint} of {@code format}: a bound, or
         * {@code MULTIPLE_OF}, whose value is {@code bound}. {@code MIN_LENGTH} and {@code MAX_LENGTH} never arrive
         * here, but at {@link #length}.
         */
        RuntimeException bound(CharSequence text, PeriodFormat format, Constraint constraint, Period bound);

        /**
         * The exception for {@code text}, a {@code String} written, past {@code limit}, at {@code index} of it. No
         * write of a value reaches it.
         */
        RuntimeException limit(CharSequence text, PeriodFormat format, Limit limit, long bound, int index);

        /**
         * The exception for a {@link Period} that the form has no text for: {@code reason} is {@code DAYS}, a period
         * with days, or {@code MONTHS_RANGE}, months outside 32 bits. It is handed nothing of the period.
         */
        RuntimeException unwritable(PeriodFormat format, SpanTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link SpanSyntaxException}, a
         * {@link PeriodConstraintException}, a {@link SpanLimitException} or a {@link SpanTextException}, holding
         * nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.PERIOD_WRITE;
        }
    }

    /**
     * The options of a {@link PeriodFormat} and its refusals, each unset or the library's until given but for
     * {@code maxLength}; an option given twice is the second.
     */
    public static final class Builder {

        private Long minLength;
        private Long maxLength;
        private Period min;
        private Period exclusiveMin;
        private Period max;
        private Period exclusiveMax;
        private Period multipleOf;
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

        /** The fewest months admitted. */
        public Builder min(Period min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The months every period admitted is more than. */
        public Builder exclusiveMin(Period exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The most months admitted. */
        public Builder max(Period max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The months every period admitted is fewer than. */
        public Builder exclusiveMax(Period exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only a period whose months, sign ignored, are a whole multiple of {@code multipleOf}'s: {@code P3M}. */
        public Builder multipleOf(Period multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /** What a read throws in place of a period it refuses: {@link ReadRefusal#throwing()} until given. */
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
         *         by default; naming the option, where an option has days; naming the options, where {@code min} and
         *         {@code exclusiveMin} are both set, or {@code max} and {@code exclusiveMax}, or the bounds admit no
         *         number of months: the lower more than the upper, or the two one number and either exclusive; or
         *         where {@code multipleOf} is not more than zero months
         */
        public PeriodFormat build() {
            Options.checkLengths(minLength == null ? 0 : minLength,
                    maxLength == null ? Options.DEFAULT_MAX_LENGTH : maxLength);
            Options.checkNoDays("min", min);
            Options.checkNoDays("exclusiveMin", exclusiveMin);
            Options.checkNoDays("max", max);
            Options.checkNoDays("exclusiveMax", exclusiveMax);
            Options.checkNoDays("multipleOf", multipleOf);
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, MONTHS);
            if (multipleOf != null && multipleOf.toTotalMonths() <= 0) {
                throw new IllegalArgumentException("multipleOf " + multipleOf + " is not more than zero months, and a "
                        + "step is");
            }
            return new PeriodFormat(this);
        }
    }
}
