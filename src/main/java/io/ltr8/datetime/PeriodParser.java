package io.ltr8.datetime;

import io.ltr8.datetime.PeriodConstraintException.Constraint;
import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.time.Period;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a period as {@link Periods#parse} does, judges it against the options, and answers with the value function and
 * the refusal it was built with: from {@link Periods#parser()}. Immutable, and safe to share between threads where
 * those two functions are.
 *
 * <p>A text's length is judged first, against {@code minLength} and {@code maxLength}, in code points: a text of more
 * than {@code maxLength}, 64 unless it is set, is refused whatever it spells. A surrogate pair is one code point and
 * so is a lone surrogate; of octets, each character of their UTF-8 is one, and so is each maximal subpart of an
 * ill-formed sequence, the U+FFFD a decoder substitutes for it. A bound of {@code n} reads at most {@code 2n} UTF-16
 * units or {@code 4n} octets of a text, and none of one of at most {@code n} units or octets. A period is judged
 * against its lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax},
 * then {@code multipleOf}. <b>Each compares the number of months</b>, {@link Period#toTotalMonths()}: {@code P1Y} and
 * {@code P12M} are one bound. {@link Period} has no order of its own, its days having no fixed number of months, so a
 * period with days is refused as an option and as a period judged, as {@link Periods#text} refuses it; a period read
 * has none. {@code multipleOf} judges the magnitude, so {@code -P6M} is a multiple of {@code P3M}.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@link Periods#of} and refuses with {@link PeriodRefusal#throwing()}. {@link #parse} answers through the two;
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>Text is read as {@link Periods} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains
 * it after the call returns. The same two functions serve text and octets: over octets the refusal is handed them as a
 * {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class PeriodParser<T> {

    private static final Comparator<Period> MONTHS = Comparator.comparingLong(Period::toTotalMonths);

    /**
     * The parser of every period of up to 64 code points: no option set, and the value and refusal
     * {@link Periods#parse} has.
     */
    public static final PeriodParser<Period> ANY = Periods.parser().build();

    private static final PeriodValue<Boolean> ADMITTED = months -> Boolean.TRUE;
    private static final PeriodRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final PeriodRefusal EMPTY = new Answer<>(Optional.empty());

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

    private final PeriodValue<T> value;
    private final PeriodRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final PeriodValue<Optional<T>> present;

    private PeriodParser(Builder<T> builder) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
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
        PeriodValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = months -> Optional.ofNullable(value.of(months));
    }

    /**
     * What the value function makes of the period {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused period is never made,
     * and whatever either function returns or throws is the parse's, null included. With the builder's defaults it is
     * the period, and a refusal throws.
     *
     * @throws SpanSyntaxException with the default refusal, if the text is not a period
     * @throws PeriodConstraintException with the default refusal, if an option refuses its length or the period it is
     * @throws SpanLimitException with the default refusal, if the period passes a limit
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
     * What the value function makes of the period {@code text} names, or empty where it is not one or an option refuses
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
        return read(text, from, to, present, (PeriodRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a period the options admit; neither the value function nor the refusal is called. */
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
     * The first option {@code period} breaks, or empty where every one admits it. A length is of a text, so a value
     * breaks neither {@code minLength} nor {@code maxLength}.
     *
     * @throws IllegalArgumentException if it has days, which have no number of months to compare
     */
    public Optional<Constraint> violation(Period period) {
        Options.checkNoDays("period", Objects.requireNonNull(period, "period"));
        return Optional.ofNullable(judge(period.toTotalMonths()));
    }

    /** The least length of a text, in code points; 0 unless it is set. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points; 64 unless it is set. */
    public int maxLength() {
        return maxLength;
    }

    public Optional<Period> min() {
        return Optional.ofNullable(min);
    }

    public Optional<Period> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<Period> max() {
        return Optional.ofNullable(max);
    }

    public Optional<Period> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    public Optional<Period> multipleOf() {
        return Optional.ofNullable(multipleOf);
    }

    private <R> R read(CharSequence text, int from, int to, PeriodValue<R> value, PeriodRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        return judged(text, from, to, value, refusal);
    }

    private <R> R read(byte[] text, int from, int to, PeriodValue<R> value, PeriodRefusal<R> refusal) {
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
    private static <R> R refuseLength(PeriodRefusal<R> refusal, byte[] text, int from, int to, Constraint broken,
            int bound) {
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.length(Input.sequence(text), from, to, broken, bound);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R judged(Object text, int from, int to, PeriodValue<R> value, PeriodRefusal<R> refusal) {
        long magnitude = SpanGrammar.period(text, from, to);
        if (magnitude < 0) {
            return refusal instanceof Answer<R> answer ? answer.answer() : refused(refusal, text, from, to, magnitude);
        }
        int months = (int) (SpanGrammar.negative(text, from, to) ? -magnitude : magnitude);
        Constraint broken = judge(months);
        if (broken == null) {
            return value.of(months);
        }
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.constraint(Input.sequence(text), from, to, this, broken, months);
    }

    /** A scan's refusal, a reason or a limit, answered by the refusal's method of its kind. */
    private static <R> R refused(PeriodRefusal<R> refusal, Object text, int from, int to, long scanned) {
        int index = SpanGrammar.index(scanned);
        if (SpanGrammar.isLimit(scanned)) {
            Limit limit = SpanGrammar.limit(scanned);
            return refusal.limit(Input.sequence(text), from, to, limit, SpanGrammar.bound(text, from, to, limit),
                    index);
        }
        return refusal.syntax(Input.sequence(text), from, to, SpanGrammar.reason(scanned), index);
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

    Period bound(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            case MULTIPLE_OF -> multipleOf;
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        };
    }

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements PeriodRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, PeriodParser<?> parser, Constraint constraint,
                int months) {
            return answer;
        }

        @Override
        public A limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            return answer;
        }
    }

    /**
     * The options of a {@link PeriodParser}, and the value function and refusal it answers with, each unset until given
     * but for {@code maxLength}; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private int minLength;
        private int maxLength = Options.DEFAULT_MAX_LENGTH;
        private Period min;
        private Period exclusiveMin;
        private Period max;
        private Period exclusiveMax;
        private Period multipleOf;

        private final PeriodValue<T> value;
        private final PeriodRefusal<T> refusal;

        Builder(PeriodValue<T> value, PeriodRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link Periods#of} and {@link PeriodRefusal#throwing()}. This builder is left as
         * it was, so that no reference to it builds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(PeriodValue<U> value, PeriodRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.min = min;
            reading.exclusiveMin = exclusiveMin;
            reading.max = max;
            reading.exclusiveMax = exclusiveMax;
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

        /** The fewest months admitted. */
        public Builder<T> min(Period min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The months every period admitted is more than. */
        public Builder<T> exclusiveMin(Period exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The most months admitted. */
        public Builder<T> max(Period max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The months every period admitted is fewer than. */
        public Builder<T> exclusiveMax(Period exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only a period whose months, sign ignored, are a whole multiple of {@code multipleOf}'s: {@code P3M}. */
        public Builder<T> multipleOf(Period multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; naming the option, where an option has days; naming the options, where {@code min} and
         *         {@code exclusiveMin} are both set, or {@code max} and {@code exclusiveMax}, or the bounds admit no
         *         number of months: the lower more than the upper, or the two one number and either exclusive; or
         *         where {@code multipleOf} is not more than zero months
         */
        public PeriodParser<T> build() {
            Options.checkLengths(minLength, maxLength);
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
            return new PeriodParser<>(this);
        }
    }
}
