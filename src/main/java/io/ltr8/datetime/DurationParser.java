package io.ltr8.datetime;

import io.ltr8.datetime.DurationConstraintException.Constraint;
import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads a duration as {@link Durations#parse} does, judges it against the options, and answers with the value function
 * and the refusal it was built with: from {@link Durations#parser()}. Immutable, and safe to share between threads
 * where those two functions are.
 *
 * <p>A text's length is judged first, against {@code minLength} and {@code maxLength}, in code points: a text of more
 * than {@code maxLength}, 64 unless it is set, is refused whatever it spells. A surrogate pair is one code point and so
 * is a lone surrogate; of octets, each character of their UTF-8 is one, and so is each maximal subpart of an ill-formed
 * sequence, the U+FFFD a decoder substitutes for it. A bound of {@code n} reads at most {@code 2n} UTF-16 units or
 * {@code 4n} octets of a text, and none of one of at most {@code n} units or octets. A duration is judged against
 * {@code fractionDigits}, then its lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or
 * {@code exclusiveMax}, then {@code multipleOf}. The bounds compare the signed value, as {@link Duration#compareTo}
 * does, so {@code -PT1H} is less than {@code PT0S}; {@code multipleOf} judges the magnitude, so {@code -PT30M} is a
 * multiple of {@code PT15M}.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@code Duration::ofSeconds} and refuses with {@link DurationRefusal#throwing()}. {@link #parse} answers through the
 * two; {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>Text is read as {@link Durations} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains
 * it after the call returns. The same two functions serve text and octets: over octets the refusal is handed them as a
 * {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class DurationParser<T> {

    /**
     * The parser of every duration of up to 64 code points: no option set, and the value and refusal
     * {@link Durations#parse} has.
     */
    public static final DurationParser<Duration> ANY = Durations.parser().build();

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private static final DurationValue<Boolean> ADMITTED = (seconds, nano) -> Boolean.TRUE;
    private static final DurationRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final DurationRefusal EMPTY = new Answer<>(Optional.empty());

    private final int minLength;
    private final int maxLength;
    /** Each null where unset. */
    private final Duration min;
    private final Duration exclusiveMin;
    private final Duration max;
    private final Duration exclusiveMax;
    private final Integer fractionDigits;
    private final Duration multipleOf;
    private final int fractionStep;
    /** Each bound in nanoseconds, which every one fits, so that a duration read is judged on its sum. */
    private final long minNanos;
    private final long exclusiveMinNanos;
    private final long maxNanos;
    private final long exclusiveMaxNanos;
    /** {@code multipleOf} in nanoseconds, 1 where it is unset. */
    private final long step;

    private final DurationValue<T> value;
    private final DurationRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final DurationValue<Optional<T>> present;

    private DurationParser(Builder<T> builder, int fractionStep) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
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
        DurationValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (seconds, nano) -> Optional.ofNullable(value.of(seconds, nano));
    }

    /**
     * What the value function makes of the duration {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused duration is never made,
     * and whatever either function returns or throws is the parse's, null included. With the builder's defaults it is
     * the duration, and a refusal throws.
     *
     * @throws SpanSyntaxException with the default refusal, if the text is not a duration
     * @throws DurationConstraintException with the default refusal, if an option refuses its length or the duration it
     *         is
     * @throws SpanLimitException with the default refusal, if the duration passes a limit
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
     * What the value function makes of the duration {@code text} names, or empty where it is not one or an option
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
        return read(text, from, to, present, (DurationRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a duration the options admit; neither the value function nor the refusal is called. */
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

    /**
     * The first option {@code duration} breaks, or empty where every one admits it. A length is of a text, so a value
     * breaks neither {@code minLength} nor {@code maxLength}.
     *
     * @throws IllegalArgumentException if its magnitude is past 2<sup>63</sup> - 1 nanoseconds, which no text reads to
     */
    public Optional<Constraint> violation(Duration duration) {
        Options.checkMagnitude("duration", Objects.requireNonNull(duration, "duration"));
        return Optional.ofNullable(judge(duration.toNanos()));
    }

    /** The least length of a text, in code points; 0 unless it is set. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points; 64 unless it is set. */
    public int maxLength() {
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

    public OptionalInt fractionDigits() {
        return fractionDigits == null ? OptionalInt.empty() : OptionalInt.of(fractionDigits);
    }

    public Optional<Duration> multipleOf() {
        return Optional.ofNullable(multipleOf);
    }

    private <R> R read(CharSequence text, int from, int to, DurationValue<R> value, DurationRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        return judged(text, from, to, value, refusal);
    }

    private <R> R read(byte[] text, int from, int to, DurationValue<R> value, DurationRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return refuseLength(refusal, text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return refuseLength(refusal, text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        return judged(text, from, to, value, refusal);
    }

    /** The view of the octets a refusal is handed is made only for one that is the caller's or throws. */
    private static <R> R refuseLength(DurationRefusal<R> refusal, byte[] text, int from, int to, Constraint broken,
            int bound) {
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.length(Input.sequence(text), from, to, broken, bound);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R judged(Object text, int from, int to, DurationValue<R> value, DurationRefusal<R> refusal) {
        long magnitude = SpanGrammar.duration(text, from, to);
        if (magnitude < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refused(refusal, text, from, to, magnitude);
        }
        long nanos = SpanGrammar.negative(text, from, to) ? -magnitude : magnitude;
        long seconds = Math.floorDiv(nanos, NANOS_PER_SECOND);
        int nano = (int) Math.floorMod(nanos, NANOS_PER_SECOND);
        Constraint broken = judge(nanos);
        if (broken == null) {
            return value.of(seconds, nano);
        }
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.constraint(Input.sequence(text), from, to, this, broken, seconds, nano);
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private static <R> R refused(DurationRefusal<R> refusal, Object text, int from, int to, long scanned) {
        int index = SpanGrammar.index(scanned);
        if (SpanGrammar.isLimit(scanned)) {
            Limit limit = SpanGrammar.limit(scanned);
            return refusal.limit(Input.sequence(text), from, to, limit, SpanGrammar.bound(text, from, to, limit),
                    index);
        }
        return refusal.syntax(Input.sequence(text), from, to, SpanGrammar.reason(scanned), index);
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

    int digits() {
        return fractionDigits;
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

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements DurationRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, DurationParser<?> parser, Constraint constraint,
                long seconds, int nano) {
            return answer;
        }

        @Override
        public A limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            return answer;
        }
    }

    /**
     * The options of a {@link DurationParser}, and the value function and refusal it answers with, each unset until
     * given but for {@code maxLength}; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private int minLength;
        private int maxLength = Options.DEFAULT_MAX_LENGTH;
        private Duration min;
        private Duration exclusiveMin;
        private Duration max;
        private Duration exclusiveMax;
        private Integer fractionDigits;
        private Duration multipleOf;

        private final DurationValue<T> value;
        private final DurationRefusal<T> refusal;

        Builder(DurationValue<T> value, DurationRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@code Duration::ofSeconds} and {@link DurationRefusal#throwing()}. This builder
         * is left as it was, so that no reference to it builds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(DurationValue<U> value, DurationRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.min = min;
            reading.exclusiveMin = exclusiveMin;
            reading.max = max;
            reading.exclusiveMax = exclusiveMax;
            reading.fractionDigits = fractionDigits;
            reading.multipleOf = multipleOf;
            return reading;
        }

        /** The greatest length of a text, in code points: 64 unless it is given, and 1 to 512. */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder<T> minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The least duration admitted. */
        public Builder<T> min(Duration min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The duration every duration admitted is greater than. */
        public Builder<T> exclusiveMin(Duration exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest duration admitted. */
        public Builder<T> max(Duration max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The duration every duration admitted is less than. */
        public Builder<T> exclusiveMax(Duration exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /**
         * Admits only a duration that is a whole number of 10<sup>-N</sup> seconds, {@code N} at most 9. It
         * constrains the value and not a spelling: {@code PT0.50S} is admitted under 1, being half a second.
         */
        public Builder<T> fractionDigits(int fractionDigits) {
            this.fractionDigits = fractionDigits;
            return this;
        }

        /** Admits only a duration whose magnitude is a whole multiple of {@code multipleOf}: {@code PT15M}. */
        public Builder<T> multipleOf(Duration multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; where {@code min} and {@code exclusiveMin} are both set, or {@code max} and
         *         {@code exclusiveMax}, or the bounds admit no duration: the lower greater than the upper, or the two
         *         one duration and either exclusive; where {@code fractionDigits} is outside 0 to 9; where
         *         {@code multipleOf} is zero or negative; or where a bound or {@code multipleOf} has a magnitude past
         *         2<sup>63</sup> - 1 nanoseconds, which no text reads to
         */
        public DurationParser<T> build() {
            Options.checkLengths(minLength, maxLength);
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
            return new DurationParser<>(this, fractionStep);
        }
    }
}
