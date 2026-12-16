package io.ltr8.datetime;

import io.ltr8.datetime.DateConstraintException.Constraint;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a date as {@link Dates#parse} does, judges it against the options, and answers with the value function and the
 * refusal it was built with: from {@link Dates#parser()}. Immutable, and safe to share between threads where those two
 * functions are.
 *
 * <p>A date is judged against its lower bound, {@code min} or {@code exclusiveMin}, and then its upper,
 * {@code max} or {@code exclusiveMax}, in the calendar's order.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@code LocalDate::of} and refuses with {@link DateRefusal#throwing()}. {@link #parse} answers through the two;
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>Text is read as {@link Dates} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing
 * retains it after the call returns. The same two functions serve text and octets: over octets the refusal is
 * handed them as a {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class DateParser<T> {

    /** The parser of every date: no option set, and the value and refusal {@link Dates#parse} has. */
    public static final DateParser<LocalDate> ANY = Dates.parser().build();

    private static final DateValue<Boolean> ADMITTED = (year, month, day) -> Boolean.TRUE;
    private static final DateRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final DateRefusal EMPTY = new Answer<>(Optional.empty());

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
    private final DateValue<T> value;
    private final DateRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final DateValue<Optional<T>> present;

    private DateParser(Builder<T> builder) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.minKey = min == null ? Long.MIN_VALUE : key(min);
        this.exclusiveMinKey = exclusiveMin == null ? Long.MIN_VALUE : key(exclusiveMin);
        this.maxKey = max == null ? Long.MAX_VALUE : key(max);
        this.exclusiveMaxKey = exclusiveMax == null ? Long.MAX_VALUE : key(exclusiveMax);
        DateValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (year, month, day) -> Optional.ofNullable(value.of(year, month, day));
    }

    /**
     * What the value function makes of the date {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused date is never made,
     * and whatever either function returns or throws is the parse's, null included. With the builder's defaults it is
     * the date, and a refusal throws.
     *
     * @throws DateTimeSyntaxException with the default refusal, if the text is not a date
     * @throws DateConstraintException with the default refusal, if it is one and an option refuses it
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text) {
        return read(text, 0, Objects.requireNonNull(text, "text").length(), value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}. A refusal's index is into
     * {@code text}, not into the range.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, as ASCII or UTF-8, read in
     * place. The refusal is handed the octets as a {@link CharSequence} whose every character is the octet of its
     * value, and its index counts octets into {@code text}; every octet of the range before it is an ASCII character,
     * so it counts characters too.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the date {@code text} names, or empty where it is not one or an option refuses
     * it. The refusal is never called: a refusal is answered empty. A value function that returns null is answered
     * empty too.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text) {
        return tryParse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #tryParse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    @SuppressWarnings("unchecked")
    public Optional<T> tryParse(CharSequence text, int from, int to) {
        return read(text, from, to, present, (DateRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a date the options admit; neither the value function nor the refusal is called. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, REFUSED);
    }

    /** {@link #isValid(CharSequence)} of the octets over {@code [from, to)}, read as {@code parse} reads them. */
    public boolean isValid(byte[] text, int from, int to) {
        return read(text, from, to, ADMITTED, REFUSED);
    }

    /** The first option {@code date} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(LocalDate date) {
        Objects.requireNonNull(date, "date");
        return Optional.ofNullable(judge(key(date.getYear(), date.getMonthValue(), date.getDayOfMonth())));
    }

    public Optional<LocalDate> min() {
        return Optional.ofNullable(min);
    }

    public Optional<LocalDate> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<LocalDate> max() {
        return Optional.ofNullable(max);
    }

    public Optional<LocalDate> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    private <R> R read(CharSequence text, int from, int to, DateValue<R> value, DateRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return judged(text, from, to, value, refusal);
    }

    private <R> R read(byte[] text, int from, int to, DateValue<R> value, DateRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        return judged(text, from, to, value, refusal);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R judged(Object text, int from, int to, DateValue<R> value, DateRefusal<R> refusal) {
        long scanned = DateTimeGrammar.date(text, from, to);
        if (scanned < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refusal.syntax(Input.sequence(text), from,
                    to, DateTimeGrammar.reason(scanned), DateTimeGrammar.index(scanned));
        }
        int year = DateTimeGrammar.number(text, from, 4);
        int month = DateTimeGrammar.number(text, from + 5, 2);
        int day = DateTimeGrammar.number(text, from + 8, 2);
        Constraint broken = judge(key(year, month, day));
        if (broken == null) {
            return value.of(year, month, day);
        }
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.constraint(Input.sequence(text), from, to, this, broken, year, month, day);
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

    LocalDate limit(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
        };
    }

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements DateRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, DateParser<?> parser, Constraint constraint, int year,
                int month, int day) {
            return answer;
        }
    }

    /**
     * The options of a {@link DateParser}, and the value function and refusal it answers with, each unset until given;
     * an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private LocalDate min;
        private LocalDate exclusiveMin;
        private LocalDate max;
        private LocalDate exclusiveMax;
        private final DateValue<T> value;
        private final DateRefusal<T> refusal;

        Builder(DateValue<T> value, DateRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@code LocalDate::of} and {@link DateRefusal#throwing()}. This builder is left
         * as it was, so that no reference to it builds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(DateValue<U> value, DateRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.min = min;
            reading.exclusiveMin = exclusiveMin;
            reading.max = max;
            reading.exclusiveMax = exclusiveMax;
            return reading;
        }

        /** The earliest date admitted. */
        public Builder<T> min(LocalDate min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The date every date admitted is after. */
        public Builder<T> exclusiveMin(LocalDate exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest date admitted. */
        public Builder<T> max(LocalDate max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The date every date admitted is before. */
        public Builder<T> exclusiveMax(LocalDate exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException naming the options, where {@code min} and {@code exclusiveMin} are both
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no date: the lower after the
         *         upper, or the two one date and either exclusive
         */
        public DateParser<T> build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, LocalDate::compareTo);
            return new DateParser<>(this);
        }
    }
}
