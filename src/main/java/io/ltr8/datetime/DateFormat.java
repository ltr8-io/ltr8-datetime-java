package io.ltr8.datetime;

import io.ltr8.datetime.DateConstraintException.Constraint;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads RFC 3339's {@code full-date} and writes it, under one set of options: from {@link #builder()}. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>RFC 3339's {@code full-date} read strictly to a {@link LocalDate}: {@code YYYY-MM-DD}, exactly four digits of year
 * and two each of month and day, {@code 0} to {@code 9} only, separated by single hyphens, the day within its month
 * in the proleptic Gregorian calendar. Nothing else is accepted: no sign or fifth digit of year, which
 * {@link LocalDate#parse} accepts, no short field, no space before or after. Every year from {@code 0000} to
 * {@code 9999} is one, {@code 0000} a leap year. {@link LocalDate#toString()} writes the same form for those years.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It reads the form strictly, as above, then judges the date against its lower bound,
 * {@code min} or {@code exclusiveMin}, and then its upper, {@code max} or {@code exclusiveMax}, in the calendar's
 * order. Each read is named for what it answers: {@link #readLocalDate}, {@link #readString}, the text as given, and
 * {@link #readValue(CharSequence, DateValue)}, what the caller's value function makes of the fields, given at the read. A
 * refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in
 * place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. Every date read is written.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same value:
 * {@code YYYY-MM-DD}, the one spelling a date has. It refuses where that read would refuse the text, and a value the
 * form has no text for, through the format's {@link WriteRefusal}, and the sink is then as it was. A write of a
 * {@code String} appends it as given, where a read of it would succeed. A write of the parts also writes into a
 * {@code byte[]}, from an offset, and answers the index after the text, under the same refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class DateFormat {

    /** The standard's reading, the format of every date: no option set, and the library's refusals. */
    public static final DateFormat STANDARD = builder().build();

    private static final DateValue<LocalDate> LOCAL_DATE = LocalDate::of;
    private static final DateValue<Boolean> ADMITTED = (year, month, day) -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    /** Each null where unset. */
    private final LocalDate min;
    private final LocalDate exclusiveMin;
    private final LocalDate max;
    private final LocalDate exclusiveMax;
    /** Each bound as {@link #key} orders it, so that a date read is judged on its fields. */
    private final long minKey;
    private final long exclusiveMinKey;
    private final long maxKey;
    private final long exclusiveMaxKey;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private DateFormat(Builder builder) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.minKey = min == null ? Long.MIN_VALUE : key(min);
        this.exclusiveMinKey = exclusiveMin == null ? Long.MIN_VALUE : key(exclusiveMin);
        this.maxKey = max == null ? Long.MAX_VALUE : key(max);
        this.exclusiveMaxKey = exclusiveMax == null ? Long.MAX_VALUE : key(exclusiveMax);
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of RFC 3339's {@code full-date}, no bound set, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readLocalDate(CharSequence, int, int)}, of the whole of {@code text}. */
    public LocalDate readLocalDate(CharSequence text) {
        return readLocalDate(text, 0, Formats.length(text));
    }

    /**
     * The date {@code [from, to)} of {@code text} names, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link DateTimeSyntaxException} or a {@link DateConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public LocalDate readLocalDate(CharSequence text, int from, int to) {
        return (LocalDate) judged(Formats.checked(text, from, to), from, to, LOCAL_DATE, READ);
    }

    /**
     * As {@link #readLocalDate(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, as ASCII or
     * UTF-8, read in place. The refusal is handed them as a {@link CharSequence} whose every character is the octet of
     * its value, and its index counts octets.
     */
    public LocalDate readLocalDate(byte[] text, int from, int to) {
        return (LocalDate) judged(Formats.checked(text, from, to), from, to, LOCAL_DATE, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DateValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, DateValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the fields of the date {@code [from, to)} of {@code text} names, if the options admit
     * it. The options are judged before {@code value} is called, so a refused date is never made; what it returns or
     * throws is the read's. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, DateValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readValue(CharSequence, int, int, DateValue)}, of the octets {@code [from, to)} of {@code text}. */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, DateValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readLocalDate(CharSequence, int, int)} would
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

    /** As {@link #tryReadLocalDate(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<LocalDate> tryReadLocalDate(CharSequence text) {
        return tryReadLocalDate(text, 0, Formats.length(text));
    }

    /**
     * The date {@link #readLocalDate(CharSequence, int, int)} would answer, or empty where it would refuse the text.
     * The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<LocalDate> tryReadLocalDate(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, LOCAL_DATE, QUIET), REFUSED);
    }

    /** As {@link #tryReadLocalDate(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<LocalDate> tryReadLocalDate(byte[] text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, LOCAL_DATE, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, DateValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, DateValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, DateValue)} would answer, or empty where it would refuse the text.
     * The refusal is not called. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, DateValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /**
     * As {@link #tryReadValue(CharSequence, int, int, DateValue)}, of the octets {@code [from, to)} of {@code text}.
     */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, DateValue<T> value) {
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
     * Whether a read of {@code [from, to)} of {@code text} would answer a date: no refusal is called, and no exception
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
     * Whether a write of {@code date} would succeed: true exactly when the same format's write of it would write it,
     * and false where it would refuse it, for a year the form cannot spell or an option. It calls neither refusal,
     * makes no text, and allocates nothing. Every date a read of this format answers is writable.
     *
     * @throws NullPointerException if {@code date} is null
     */
    public boolean isWritable(LocalDate date) {
        Objects.requireNonNull(date, "date");
        int year = date.getYear();
        return year >= 0 && year <= Formats.LARGEST_YEAR && judge(key(year, date.getMonthValue(),
                date.getDayOfMonth())) == null;
    }

    /**
     * Whether a write of the parts would succeed, as {@link #isWritable(LocalDate)} answers it: false too for parts no
     * read hands a value function, which the write refuses as an {@link IllegalArgumentException}.
     */
    public boolean isWritable(int year, int month, int day) {
        return month >= 1 && month <= 12 && day >= 1 && day <= DateTimeGrammar.lengthOfMonth(year, month)
                && year >= 0 && year <= Formats.LARGEST_YEAR && judge(key(year, month, day)) == null;
    }

    /** The earliest date admitted, as given, or empty where it is unset. */
    public Optional<LocalDate> min() {
        return Optional.ofNullable(min);
    }

    /** The date every date admitted is after, as given, or empty where it is unset. */
    public Optional<LocalDate> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    /** The latest date admitted, as given, or empty where it is unset. */
    public Optional<LocalDate> max() {
        return Optional.ofNullable(max);
    }

    /** The date every date admitted is before, as given, or empty where it is unset. */
    public Optional<LocalDate> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    /**
     * Appends {@code date} as {@code YYYY-MM-DD} to {@code sink}, which {@link #readLocalDate} reads back to an equal
     * date.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link DateTimeTextException} for a year outside {@code 0000} to {@code 9999}, which the form cannot
     *         spell, through {@link WriteRefusal#unwritable}, or a {@link DateConstraintException} for a date the
     *         options refuse, through {@link WriteRefusal#bound}, handed the date's text
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, LocalDate date) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(date, "date");
        write(sink, date.getYear(), date.getMonthValue(), date.getDayOfMonth(), false);
    }

    /**
     * Appends the date {@code year}-{@code month}-{@code day}, the fields a {@link DateValue} is handed, which
     * {@link #readValue(CharSequence, DateValue)} reads back to the same fields. The parts are checked in one order:
     * first that each is a part some date has, a month of 1 to 12 and a day of that month in that year, which is the
     * caller's error where it fails; then that the form can spell the date, a year of {@code 0000} to {@code 9999};
     * then the options, in judging order. So {@code write(sink, 10000, 13, 40)} is an
     * {@link IllegalArgumentException} for the month.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(StringBuilder,
     *         LocalDate)} refuses
     * @throws IllegalArgumentException if the month is outside {@code 1} to {@code 12}, or the day is not of the
     *         month, which no date has
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, int year, int month, int day) {
        Objects.requireNonNull(sink, "sink");
        write(sink, year, month, day, true);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        judged(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, WRITE);
        sink.append(text);
    }

    /**
     * Writes the date {@code year}-{@code month}-{@code day}, the fields a {@link DateValue} is handed, into
     * {@code destination} from {@code offset}: 10 ASCII octets, as {@link #write(StringBuilder, int, int, int)}
     * appends them, under the same refusals.
     *
     * @return the index after the last octet written, {@code offset + 10}
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(StringBuilder,
     *         LocalDate)} refuses
     * @throws IllegalArgumentException if the month is outside {@code 1} to {@code 12}, or the day is not of the
     *         month, which no date has, checked first as the write to a {@code StringBuilder} checks it
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, int year, int month, int day) {
        Objects.requireNonNull(destination, "destination");
        check(year, month, day, true);
        return DateTimeText.writeDate(year, month, day, destination, offset);
    }

    /** {@code parts} where the parts are a caller's, and false where they are a {@code LocalDate}'s. */
    private void write(StringBuilder sink, int year, int month, int day, boolean parts) {
        check(year, month, day, parts);
        DateTimeText.appendDate(sink, year, month, day);
    }

    /**
     * Refuses a date in one order: a part no date has, as an {@link IllegalArgumentException}; a year the form
     * cannot spell, through {@code unwritable}, handed nothing of the date; and the first option it breaks, through
     * {@code bound}, handed the date's text, which is spelt only here, where it is refused.
     */
    private void check(int year, int month, int day, boolean parts) {
        if (parts) {
            DateTimeText.checkField("month", month, 1, 12);
            DateTimeText.checkField("day", day, 1, DateTimeGrammar.lengthOfMonth(year, month));
        }
        if (year < 0 || year > Formats.LARGEST_YEAR) {
            throw writeRefusal.unwritable(this, DateTimeTextException.Reason.YEAR);
        }
        Constraint broken = judge(key(year, month, day));
        if (broken != null) {
            StringBuilder text = new StringBuilder(10);
            DateTimeText.appendDate(text, year, month, day);
            throw writeRefusal.bound(text.toString(), this, broken, bound(broken));
        }
    }

    /**
     * The one scan and the one judgement behind every read and the write of a text: a read throws what the read
     * refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so that it
     * makes no exception.
     */
    private Object judged(Object text, int from, int to, DateValue<?> value, int mode) {
        long scanned = DateTimeGrammar.date(text, from, to);
        if (scanned < 0) {
            if (mode == QUIET) {
                return REFUSED;
            }
            Reason reason = DateTimeGrammar.reason(scanned);
            int index = DateTimeGrammar.index(scanned);
            throw mode == READ ? readRefusal.syntax(Input.sequence(text), from, to, this, reason, index)
                    : writeRefusal.syntax((CharSequence) text, this, reason, index);
        }
        int year = DateTimeGrammar.number(text, from, 4);
        int month = DateTimeGrammar.number(text, from + 5, 2);
        int day = DateTimeGrammar.number(text, from + 8, 2);
        Constraint broken = judge(key(year, month, day));
        if (broken == null) {
            return Objects.requireNonNull(value.of(year, month, day), "the value function answered null");
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        throw mode == READ ? readRefusal.bound(Input.sequence(text), from, to, this, broken, bound(broken))
                : writeRefusal.bound((CharSequence) text, this, broken, bound(broken));
    }

    private Constraint judge(long date) {
        if (date < minKey) {
            return Constraint.MIN;
        }
        if (date <= exclusiveMinKey) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (date > maxKey) {
            return Constraint.MAX;
        }
        return date >= exclusiveMaxKey ? Constraint.EXCLUSIVE_MAX : null;
    }

    /** The calendar's order, for any year {@link LocalDate} holds: a month and a day add less than a year. */
    private static long key(int year, int month, int day) {
        return year * 10_000L + month * 100 + day;
    }

    private static long key(LocalDate date) {
        return key(date.getYear(), date.getMonthValue(), date.getDayOfMonth());
    }

    LocalDate bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
        };
    }

    /**
     * What a read of a {@link DateFormat} throws in place of a date it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is handed the very
     * sequence the read was given, the same reference, and the range, then the format that refused, then why it
     * refused, and answers the exception to throw, which must not be null; a read of octets hands a view of the same
     * array, made only for the refusal, whose every character is the octet of its value. It is called only where a read
     * refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No
     * method has a default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a {@code full-date}. {@link #detail}
         * words it.
         *
         * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
         * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, DateFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, a date that breaks {@code constraint} of
         * {@code format}, the first option in judging order it breaks, whose value is {@code bound}.
         */
        RuntimeException bound(CharSequence text, int from, int to, DateFormat format, Constraint constraint,
                LocalDate bound);

        /**
         * The refusal a format reads with where it is given none: a {@link DateTimeSyntaxException} or a
         * {@link DateConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.DATE_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link DateTimeSyntaxException#detail()} words it, naming no character and no field of the text.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            return DateTimeGrammar.detail(DateTimeGrammar::date, text, from, to, reason, index);
        }
    }

    /**
     * What a write of a {@link DateFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write, and a value
     * the form has no text for. Each method answers the exception to throw, which must not be null; it is called only
     * where a write refuses, and the sink is then as it was. A method is handed text alone, never the value: a write of
     * a {@code String} hands the caller's own text, and a write of a value or of parts hands the text the write would
     * have made, {@code YYYY-MM-DD}, spelt only when the refusal is called. A date the form has no text for is handed
     * nothing of the value, only the format and the reason. The library's refusal, {@link #throwing()}, holds nothing
     * of what it is handed. No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}. No write of a value reaches it.
         */
        RuntimeException syntax(CharSequence text, DateFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a date or of parts written, that
         * breaks {@code constraint} of {@code format}, whose value is {@code bound}.
         */
        RuntimeException bound(CharSequence text, DateFormat format, Constraint constraint, LocalDate bound);

        /**
         * The exception for a date, given as a value or as parts, that the form has no text for: {@code reason} says
         * which part, {@code YEAR}, a year outside {@code 0000} to {@code 9999}. It is handed nothing of the date,
         * which has no text of the form to hand.
         */
        RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link DateTimeSyntaxException}, a
         * {@link DateConstraintException} or a {@link DateTimeTextException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.DATE_WRITE;
        }
    }

    /**
     * The options of a {@link DateFormat} and its refusals, each unset or the library's until given; an option given
     * twice is the second.
     */
    public static final class Builder {

        private LocalDate min;
        private LocalDate exclusiveMin;
        private LocalDate max;
        private LocalDate exclusiveMax;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The earliest date admitted. */
        public Builder min(LocalDate min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The date every date admitted is after. */
        public Builder exclusiveMin(LocalDate exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest date admitted. */
        public Builder max(LocalDate max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The date every date admitted is before. */
        public Builder exclusiveMax(LocalDate exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** What a read throws in place of a date it refuses: {@link ReadRefusal#throwing()} until given. */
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
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no date: the lower after the
         *         upper, or the two one date and either exclusive
         */
        public DateFormat build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, LocalDate::compareTo);
            return new DateFormat(this);
        }
    }
}
