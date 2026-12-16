package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeConstraintException.Constraint;
import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a date-time as {@link DateTimes#parse} does, judges it against the options, and answers with the value function
 * and the refusal it was built with: from {@link DateTimes#parser()}. Immutable, and safe to share between threads
 * where those two functions are.
 *
 * <p>A date-time is judged against {@code fractionDigits}, then its lower bound, {@code min} or
 * {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax}. <b>The bounds compare the instant</b>,
 * as {@link OffsetDateTime#timeLineOrder()} does: the offset is a spelling, so {@code 2026-01-01T10:00:00+01:00} and
 * {@code 2026-01-01T09:00:00Z} are one date-time. {@link OffsetDateTime#compareTo} breaks a tie on the local
 * date-time, and is not that order.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@link DateTimes#of} and refuses with {@link DateTimeRefusal#throwing()}. {@link #parse} answers through the two;
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>Text is read as {@link DateTimes} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains
 * it after the call returns. The same two functions serve text and octets: over octets the refusal is handed them as a
 * {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class DateTimeParser<T> {

    /**
     * The parser of every date-time: no option set, and the value and refusal
     * {@link DateTimes#parse} has.
     */
    public static final DateTimeParser<OffsetDateTime> ANY = DateTimes.parser().build();

    private static final long SECONDS_PER_DAY = 86_400L;
    /** The days from 0000-01-01 to 1970-01-01, where an epoch day counts from. */
    private static final long DAYS_0000_TO_1970 = 719_528L;

    private static final DateTimeValue<Boolean> ADMITTED = (year, month, day, hour, minute, second, nano,
            offsetSeconds, unknownOffset) -> Boolean.TRUE;
    private static final DateTimeRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final DateTimeRefusal EMPTY = new Answer<>(Optional.empty());

    /** Each null where unset. */
    private final OffsetDateTime min;
    private final OffsetDateTime exclusiveMin;
    private final OffsetDateTime max;
    private final OffsetDateTime exclusiveMax;
    private final Integer fractionDigits;
    private final int fractionStep;
    private final ZReading zReading;

    private final DateTimeValue<T> value;
    private final DateTimeRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final DateTimeValue<Optional<T>> present;

    private DateTimeParser(Builder<T> builder, int fractionStep) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.fractionDigits = builder.fractionDigits;
        this.fractionStep = fractionStep;
        this.zReading = builder.zReading;
        DateTimeValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset) ->
                Optional.ofNullable(value.of(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset));
    }

    /**
     * What the value function makes of the date-time {@code text} names, if the options admit it, and otherwise what
     * the refusal answers. The options are judged before the value function is called, so a refused date-time is never
     * made, and whatever either function returns or throws is the parse's, null included. With the builder's defaults
     * it is the date-time, and a refusal throws.
     *
     * @throws DateTimeSyntaxException with the default refusal, if the text is not a date-time
     * @throws DateTimeConstraintException with the default refusal, if it is one and an option refuses it
     * @throws DateTimeLimitException with the default refusal, if it passes a limit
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
     * place, a refusal's index counting octets as {@link DateParser#parse(byte[], int, int)}'s does.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the date-time {@code text} names, or empty where it is not one or an option
     * refuses it. The refusal is never called: a refusal is answered empty. A value function that returns null is
     * answered empty too.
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
        return read(text, from, to, present, (DateTimeRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a date-time the options admit; neither the value function nor the refusal is called. */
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

    /** The first option {@code dateTime} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(OffsetDateTime dateTime) {
        Objects.requireNonNull(dateTime, "dateTime");
        return Optional.ofNullable(judge(dateTime.toEpochSecond(), dateTime.getNano()));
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

    public OptionalInt fractionDigits() {
        return fractionDigits == null ? OptionalInt.empty() : OptionalInt.of(fractionDigits);
    }

    /** What {@code Z} says of a date-time this parser reads: {@link ZReading#RFC_9557} unless the builder had another. */
    public ZReading zReading() {
        return zReading;
    }

    private <R> R read(CharSequence text, int from, int to, DateTimeValue<R> value, DateTimeRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return judged(text, from, to, value, refusal);
    }

    private <R> R read(byte[] text, int from, int to, DateTimeValue<R> value, DateTimeRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        return judged(text, from, to, value, refusal);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R judged(Object text, int from, int to, DateTimeValue<R> value, DateTimeRefusal<R> refusal) {
        long scanned = DateTimeGrammar.dateTime(text, from, to);
        if (scanned < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refused(refusal, text, from, to, scanned);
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
            return value.of(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset);
        }
        return refusal instanceof Answer<R> answer ? answer.answer() : refusal.constraint(Input.sequence(text), from,
                to, this, broken, year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset);
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private static <R> R refused(DateTimeRefusal<R> refusal, Object text, int from, int to, long scanned) {
        int index = DateTimeGrammar.index(scanned);
        if (DateTimeGrammar.isLimit(scanned)) {
            Limit limit = DateTimeGrammar.limit(scanned);
            return refusal.limit(Input.sequence(text), from, to, limit, DateTimeGrammar.bound(limit), index);
        }
        return refusal.syntax(Input.sequence(text), from, to, DateTimeGrammar.reason(scanned), index);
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
     * negative, which every year read is.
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

    int digits() {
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

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements DateTimeRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, DateTimeParser<?> parser, Constraint constraint,
                int year, int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset) {
            return answer;
        }

        @Override
        public A limit(CharSequence text, int from, int to, Limit limit, int bound, int index) {
            return answer;
        }
    }

    /**
     * The options of a {@link DateTimeParser}, and the value function and refusal it answers with, each unset until
     * given; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private OffsetDateTime min;
        private OffsetDateTime exclusiveMin;
        private OffsetDateTime max;
        private OffsetDateTime exclusiveMax;
        private Integer fractionDigits;
        private ZReading zReading = ZReading.RFC_9557;

        private final DateTimeValue<T> value;
        private final DateTimeRefusal<T> refusal;

        Builder(DateTimeValue<T> value, DateTimeRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link DateTimes#of} and {@link DateTimeRefusal#throwing()}. This builder is
         * left as it was, so that no reference to it builds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(DateTimeValue<U> value, DateTimeRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.min = min;
            reading.exclusiveMin = exclusiveMin;
            reading.max = max;
            reading.exclusiveMax = exclusiveMax;
            reading.fractionDigits = fractionDigits;
            reading.zReading = zReading;
            return reading;
        }

        /** The earliest instant admitted. */
        public Builder<T> min(OffsetDateTime min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The instant every date-time admitted is after. */
        public Builder<T> exclusiveMin(OffsetDateTime exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest instant admitted. */
        public Builder<T> max(OffsetDateTime max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The instant every date-time admitted is before. */
        public Builder<T> exclusiveMax(OffsetDateTime exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a date-time that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It
         * constrains the value and not a spelling, as {@link TimeParser.Builder#fractionDigits} does.
         */
        public Builder<T> fractionDigits(int fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /**
         * What {@code Z} says of a date-time read, {@link ZReading#RFC_9557} until given: whether its offset is known,
         * which the value function is told as {@code unknownOffset}. It is no constraint, and admits every date-time.
         *
         * @throws NullPointerException if {@code zReading} is null
         */
        public Builder<T> zReading(ZReading zReading) {
            this.zReading = Objects.requireNonNull(zReading, "zReading");
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException naming the options, where {@code min} and {@code exclusiveMin} are both
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no instant: the lower after the
         *         upper, or the two one instant and either exclusive; or where {@code fractionDigits} is outside 0
         *         to 9
         */
        public DateTimeParser<T> build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, OffsetDateTime.timeLineOrder());
            return new DateTimeParser<>(this, fractionDigits == null ? 1 : Options.fractionStep(fractionDigits));
        }
    }
}
