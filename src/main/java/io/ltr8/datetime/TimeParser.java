package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.TimeConstraintException.Constraint;
import java.time.OffsetTime;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a time as {@link Times#parse} does, judges it against the options, and answers with the value function and the
 * refusal it was built with: from {@link Times#parser()}. Immutable, and safe to share between threads where those two
 * functions are.
 *
 * <p>A time is judged against {@code fractionDigits}, then its lower bound, {@code min} or {@code exclusiveMin},
 * then its upper, {@code max} or {@code exclusiveMax}. <b>The bounds compare the time of day in UTC</b>, on
 * {@code [00:00:00, 24:00:00)}: the offset is a spelling, so {@code 10:00:00+01:00} and {@code 09:00:00Z} are one
 * time, and {@code 23:30:00-02:00} is {@code 01:30:00Z}, which is before {@code 02:00:00Z}. Neither
 * {@link OffsetTime#compareTo}, which breaks a tie on the local time, nor {@link OffsetTime#isBefore}, which does not
 * wrap at midnight, is that order.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@link Times#of} and refuses with {@link TimeRefusal#throwing()}. {@link #parse} answers through the two;
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>Text is read as {@link Times} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains
 * it after the call returns. The same two functions serve text and octets: over octets the refusal is handed them as a
 * {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class TimeParser<T> {

    /**
     * The parser of every time: no option set, and the value and refusal
     * {@link Times#parse} has.
     */
    public static final TimeParser<OffsetTime> ANY = Times.parser().build();

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long NANOS_PER_DAY = 86_400L * NANOS_PER_SECOND;

    private static final TimeValue<Boolean> ADMITTED = (hour, minute, second, nano, offsetSeconds, unknownOffset) ->
            Boolean.TRUE;
    private static final TimeRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final TimeRefusal EMPTY = new Answer<>(Optional.empty());

    /** Each null where unset. */
    private final OffsetTime min;
    private final OffsetTime exclusiveMin;
    private final OffsetTime max;
    private final OffsetTime exclusiveMax;
    private final Integer fractionDigits;
    private final int fractionStep;
    private final ZReading zReading;
    /** Each bound as {@link #utcNanoOfDay} orders it, so that a time read is judged on its fields. */
    private final long minUtc;
    private final long exclusiveMinUtc;
    private final long maxUtc;
    private final long exclusiveMaxUtc;

    private final TimeValue<T> value;
    private final TimeRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final TimeValue<Optional<T>> present;

    private TimeParser(Builder<T> builder, int fractionStep) {
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.fractionDigits = builder.fractionDigits;
        this.fractionStep = fractionStep;
        this.zReading = builder.zReading;
        this.minUtc = min == null ? Long.MIN_VALUE : utcNanoOfDay(min);
        this.exclusiveMinUtc = exclusiveMin == null ? Long.MIN_VALUE : utcNanoOfDay(exclusiveMin);
        this.maxUtc = max == null ? Long.MAX_VALUE : utcNanoOfDay(max);
        this.exclusiveMaxUtc = exclusiveMax == null ? Long.MAX_VALUE : utcNanoOfDay(exclusiveMax);
        TimeValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (hour, minute, second, nano, offsetSeconds, unknownOffset) ->
                Optional.ofNullable(value.of(hour, minute, second, nano, offsetSeconds, unknownOffset));
    }

    /**
     * What the value function makes of the time {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused time is never made, and
     * whatever either function returns or throws is the parse's, null included. With the builder's defaults it is the
     * time, and a refusal throws.
     *
     * @throws DateTimeSyntaxException with the default refusal, if the text is not a time
     * @throws TimeConstraintException with the default refusal, if it is one and an option refuses it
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
     * What the value function makes of the time {@code text} names, or empty where it is not one or an option refuses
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
        return read(text, from, to, present, (TimeRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a time the options admit; neither the value function nor the refusal is called. */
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

    /** The first option {@code time} breaks, or empty where every one admits it. */
    public Optional<Constraint> violation(OffsetTime time) {
        Objects.requireNonNull(time, "time");
        return Optional.ofNullable(judge(time.getNano(), utcNanoOfDay(time)));
    }

    public Optional<OffsetTime> min() {
        return Optional.ofNullable(min);
    }

    public Optional<OffsetTime> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<OffsetTime> max() {
        return Optional.ofNullable(max);
    }

    public Optional<OffsetTime> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    public OptionalInt fractionDigits() {
        return fractionDigits == null ? OptionalInt.empty() : OptionalInt.of(fractionDigits);
    }

    /** What {@code Z} says of a time this parser reads: {@link ZReading#RFC_9557} unless the builder had another. */
    public ZReading zReading() {
        return zReading;
    }

    private <R> R read(CharSequence text, int from, int to, TimeValue<R> value, TimeRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return judged(text, from, to, value, refusal);
    }

    private <R> R read(byte[] text, int from, int to, TimeValue<R> value, TimeRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        return judged(text, from, to, value, refusal);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R judged(Object text, int from, int to, TimeValue<R> value, TimeRefusal<R> refusal) {
        long scanned = DateTimeGrammar.time(text, from, to);
        if (scanned < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refused(refusal, text, from, to, scanned);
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
            return value.of(hour, minute, second, nano, offsetSeconds, unknownOffset);
        }
        return refusal instanceof Answer<R> answer ? answer.answer() : refusal.constraint(Input.sequence(text), from,
                to, this, broken, hour, minute, second, nano, offsetSeconds, unknownOffset);
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private static <R> R refused(TimeRefusal<R> refusal, Object text, int from, int to, long scanned) {
        int index = DateTimeGrammar.index(scanned);
        if (DateTimeGrammar.isLimit(scanned)) {
            Limit limit = DateTimeGrammar.limit(scanned);
            return refusal.limit(Input.sequence(text), from, to, limit, DateTimeGrammar.bound(limit), index);
        }
        return refusal.syntax(Input.sequence(text), from, to, DateTimeGrammar.reason(scanned), index);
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

    int digits() {
        return fractionDigits;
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

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements TimeRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, TimeParser<?> parser, Constraint constraint, int hour,
                int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return answer;
        }

        @Override
        public A limit(CharSequence text, int from, int to, Limit limit, int bound, int index) {
            return answer;
        }
    }

    /**
     * The options of a {@link TimeParser}, and the value function and refusal it answers with, each unset until given;
     * an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private OffsetTime min;
        private OffsetTime exclusiveMin;
        private OffsetTime max;
        private OffsetTime exclusiveMax;
        private Integer fractionDigits;
        private ZReading zReading = ZReading.RFC_9557;

        private final TimeValue<T> value;
        private final TimeRefusal<T> refusal;

        Builder(TimeValue<T> value, TimeRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link Times#of} and {@link TimeRefusal#throwing()}. This builder is left as it
         * was, so that no reference to it builds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(TimeValue<U> value, TimeRefusal<U> refusal) {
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

        /** The earliest time of day in UTC admitted. */
        public Builder<T> min(OffsetTime min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The time of day in UTC every time admitted is after. */
        public Builder<T> exclusiveMin(OffsetTime exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The latest time of day in UTC admitted. */
        public Builder<T> max(OffsetTime max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The time of day in UTC every time admitted is before. */
        public Builder<T> exclusiveMax(OffsetTime exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a time that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It constrains
         * the value and not a spelling: {@code 12:00:00.500} is admitted under 1, being the half-second.
         */
        public Builder<T> fractionDigits(int fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /**
         * What {@code Z} says of a time read, {@link ZReading#RFC_9557} until given: whether its offset is known,
         * which the value function is told as {@code unknownOffset}. It is no constraint, and admits every time.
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
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds admit no time of day: the lower after
         *         the upper, or the two one time of day and either exclusive; or where {@code fractionDigits} is
         *         outside 0 to 9
         */
        public TimeParser<T> build() {
            Options.checkBounds(min, exclusiveMin, max, exclusiveMax, Comparator.comparingLong(
                    TimeParser::utcNanoOfDay));
            return new TimeParser<>(this, fractionDigits == null ? 1 : Options.fractionStep(fractionDigits));
        }
    }
}
