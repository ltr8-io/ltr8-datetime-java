package io.ltr8.datetime;

import io.ltr8.datetime.PeriodConstraintException.Constraint;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.time.Period;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a period as {@link Periods#parse} does and judges it against the options: from {@link Periods#parser()}.
 * Immutable, and safe to share between threads.
 *
 * <p>A text's length is judged first, against {@code minLength} and {@code maxLength}, in code points: a text of more
 * than {@code maxLength}, 64 unless it is set, is refused whatever it spells. A surrogate pair is one code point and
 * so is a lone surrogate; of octets, each character of their UTF-8 is one, and so is each maximal subpart of an
 * ill-formed sequence, the U+FFFD a decoder substitutes for it. A limit of {@code n} reads at most {@code 2n} UTF-16
 * units or {@code 4n} octets of a text, and none of one of at most {@code n} units or octets. A period is judged
 * against its lower bound, {@code min} or {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax},
 * then {@code multipleOf}. <b>Each compares the number of months</b>, {@link Period#toTotalMonths()}: {@code P1Y} and
 * {@code P12M} are one bound. {@link Period} has no order of its own, its days having no fixed number of months, so a
 * period with days is refused as an option and as a period judged, as {@link Periods#text} refuses it; a period read
 * has none. {@code multipleOf} judges the magnitude, so {@code -P6M} is a multiple of {@code P3M}.
 *
 * <p>The caller decides what a parse builds: {@link #parse(CharSequence, PeriodValue, PeriodRefusal)} takes the
 * function that makes the value and the one that answers a refusal, and {@link #reader} binds the two once.
 * {@link #parse(CharSequence)} is that form with {@link Periods#of} and {@link PeriodRefusal#throwing()}.
 * {@code tryParse}, {@code isValid} and {@link #violation} consult no caller's function: they state what the options
 * admit.
 *
 * <p>Text is read as {@link Periods} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing
 * retains it after the call returns.
 */
public final class PeriodParser {

    private static final Comparator<Period> MONTHS = Comparator.comparingLong(Period::toTotalMonths);

    /** The parser of every period of up to 64 code points: no option set. */
    public static final PeriodParser ANY = Periods.parser().build();

    private static final PeriodValue<Period> NEW = Periods::of;
    private static final PeriodValue<Optional<Period>> PRESENT = months -> Optional.of(Periods.of(months));
    private static final PeriodRefusal<Optional<Period>> EMPTY = new Answer<>(Optional.empty());
    private static final PeriodValue<Boolean> ADMITTED = months -> Boolean.TRUE;
    private static final PeriodRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);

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

    private PeriodParser(Builder builder) {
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
    }

    /**
     * The period {@code text} names, if the options admit it.
     *
     * @throws SpanSyntaxException if the text is not a period
     * @throws PeriodConstraintException if an option refuses its length or the period it is
     * @throws NullPointerException if {@code text} is null
     */
    public Period parse(CharSequence text) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * The period {@code text} names over {@code [from, to)}, if the options admit it.
     *
     * @throws SpanSyntaxException if the text is not a period
     * @throws PeriodConstraintException if an option refuses its length or the period it is
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Period parse(CharSequence text, int from, int to) {
        return read(text, from, to, NEW, PeriodRefusal.throwing());
    }

    /**
     * What {@code value} makes of the period {@code text} names, if the options admit it, and otherwise what
     * {@code refusal} answers: {@link #parse(CharSequence)} with the caller deciding what is built. The options are
     * judged before {@code value} is called, so a refused period is never made, and whatever either function returns
     * or throws is the parse's.
     *
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(CharSequence text, PeriodValue<T> value, PeriodRefusal<T> refusal) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length(), value, refusal);
    }

    /**
     * {@link #parse(CharSequence, PeriodValue, PeriodRefusal)} of the text {@code text} holds over
     * {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(CharSequence text, int from, int to, PeriodValue<T> value, PeriodRefusal<T> refusal) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(refusal, "refusal");
        return read(text, from, to, value, refusal);
    }

    /**
     * This parser with {@code value} and {@code refusal} bound to it, for a caller that reads many texts with the
     * same two functions.
     *
     * @throws NullPointerException if an argument is null
     */
    public <T> PeriodReader<T> reader(PeriodValue<T> value, PeriodRefusal<T> refusal) {
        return new PeriodReader<>(this, value, refusal);
    }

    /** The period {@code text} names, or empty where it is not one or an option refuses it. */
    public Optional<Period> tryParse(CharSequence text) {
        return tryParse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /** The period {@code text} names over {@code [from, to)}, or empty where it is not one or is refused. */
    public Optional<Period> tryParse(CharSequence text, int from, int to) {
        return read(text, from, to, PRESENT, EMPTY);
    }

    /** Whether {@link #parse(CharSequence)} would return a period. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /** Whether {@link #parse(CharSequence, int, int)} would return a period. */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, ADMITTED, REFUSED);
    }

    /**
     * The period the octets of {@code text} over {@code [from, to)} name, as ASCII or UTF-8, if the options admit
     * it: {@link #parse(CharSequence, int, int)} of the text they hold, read in place, a refusal's index counting
     * octets as {@link DateParser#parse(byte[], int, int)}'s does.
     *
     * @throws SpanSyntaxException if the text is not a period
     * @throws PeriodConstraintException if an option refuses its length or the period it is
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Period parse(byte[] text, int from, int to) {
        return read(text, from, to, NEW, PeriodRefusal.throwing());
    }

    /**
     * {@link #parse(CharSequence, int, int, PeriodValue, PeriodRefusal)} of the octets of {@code text} over
     * {@code [from, to)}, read as {@link #parse(byte[], int, int)} reads them. A refusal function is handed the octets
     * as a {@link CharSequence} whose every character is the octet of its value.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public <T> T parse(byte[] text, int from, int to, PeriodValue<T> value, PeriodRefusal<T> refusal) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(refusal, "refusal");
        return read(text, from, to, value, refusal);
    }

    /** Whether {@link #parse(byte[], int, int)} would return a period. */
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

    <T> T read(CharSequence text, int from, int to, PeriodValue<T> value, PeriodRefusal<T> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        return judged(text, from, to, value, refusal);
    }

    <T> T read(byte[] text, int from, int to, PeriodValue<T> value, PeriodRefusal<T> refusal) {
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
    private static <T> T refuseLength(PeriodRefusal<T> refusal, byte[] text, int from, int to, Constraint broken,
            int limit) {
        return refusal instanceof Answer<T> answer ? answer.answer()
                : refusal.length(Input.sequence(text), from, to, broken, limit);
    }

    /**
     * The one scan and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions of
     * the library's own that build no refusal, so that they catch nothing.
     */
    private <T> T judged(Object text, int from, int to, PeriodValue<T> value, PeriodRefusal<T> refusal) {
        long magnitude = SpanGrammar.period(text, from, to);
        if (magnitude < 0) {
            return refusal instanceof Answer<T> answer ? answer.answer() : refusal.syntax(Input.sequence(text), from,
                    to, SpanGrammar.reason(magnitude), SpanGrammar.index(magnitude));
        }
        int months = (int) (SpanGrammar.negative(text, from, to) ? -magnitude : magnitude);
        Constraint broken = judge(months);
        if (broken == null) {
            return value.of(months);
        }
        return refusal instanceof Answer<T> answer ? answer.answer()
                : refusal.constraint(Input.sequence(text), from, to, this, broken, months);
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

    Period limit(Constraint constraint) {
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
    private record Answer<T>(T answer) implements PeriodRefusal<T> {

        @Override
        public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public T length(CharSequence text, int from, int to, Constraint constraint, int limit) {
            return answer;
        }

        @Override
        public T constraint(CharSequence text, int from, int to, PeriodParser parser, Constraint constraint,
                int months) {
            return answer;
        }
    }

    /**
     * The options of a {@link PeriodParser}, each unset until given but for {@code maxLength}; an option given twice
     * is the second.
     */
    public static final class Builder {

        private int minLength;
        private int maxLength = Options.DEFAULT_MAX_LENGTH;
        private Period min;
        private Period exclusiveMin;
        private Period max;
        private Period exclusiveMax;
        private Period multipleOf;

        Builder() {
        }

        /** The greatest length of a text, in code points: 64 unless it is given, and 1 to 512. */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(int minLength) {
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

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; naming the option, where an option has days; naming the options, where {@code min} and
         *         {@code exclusiveMin} are both set, or {@code max} and {@code exclusiveMax}, or the bounds admit no
         *         number of months: the lower more than the upper, or the two one number and either exclusive; or
         *         where {@code multipleOf} is not more than zero months
         */
        public PeriodParser build() {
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
            return new PeriodParser(this);
        }
    }
}
