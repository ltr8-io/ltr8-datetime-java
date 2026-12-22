package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.EpochSecondsConstraintException.Constraint;
import io.ltr8.unicode.units.CodePoints;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Reads a count of seconds from the epoch as {@link EpochSeconds#parse} does, judges it against the options, and
 * answers it three ways: {@link #parse} with the value function and the refusal it was built with, an
 * {@link Instant} unless it is built with others; {@link #parseLong} as the count, a {@code long}; and
 * {@link #parseText} as the count's text. From {@link EpochSeconds#parser()}. Immutable, and safe to share between
 * threads where those two functions are.
 *
 * <p>A text's length is judged first, against {@code minLength} and {@code maxLength}, in code points: a text of more
 * than {@code maxLength}, 64 unless it is set, is refused whatever it spells, since leading zeros, where they are
 * allowed, leave a count's text of any length. A surrogate pair is one code point and so is a lone surrogate; of
 * octets, each character of their UTF-8 is one, and so is each maximal subpart of an ill-formed sequence. Then the
 * form, from the left, {@code maxDigits} among it where it is set. Then the count, against its lower bound,
 * {@code min} or {@code exclusiveMin}, then its upper, {@code max} or {@code exclusiveMax}. <b>Where neither of a
 * side is set, that side is the years 0000 to 9999</b> of the other formats: {@code min} is {@code -62167219200} and
 * {@code max} {@code 253402300799} unless a bound of that side is set. A bound may be set to
 * {@code -999999999999999} to {@code 999999999999999} and no further, so every count admitted is within those, and an
 * {@code Instant} holds each.
 *
 * <p>The caller decides what {@link #parse} builds, once, on the builder: {@link Builder#reading} takes the function
 * that makes the value and the one that answers a refusal, and a parser built without it makes an {@code Instant}
 * with {@link Instant#ofEpochSecond(long)} and refuses with {@link EpochSecondsRefusal#throwing()}.
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit. {@link #parseLong} and {@link #parseText},
 * and their {@code tryParse} forms, consult neither either: the first two refuse as {@code throwing()} does, whatever
 * the parser was built with, and the others answer a refusal empty.
 *
 * <p>Text is read as {@link EpochSeconds} reads it: copied only to build a refusal, and taken whole or as a range
 * {@code [from, to)}, or a range of octets in a {@code byte[]}. It must not change during a call, and nothing retains
 * it after the call returns. The same two functions serve text and octets: over octets the refusal is handed them as a
 * {@link CharSequence} whose every character is the octet of its value.
 *
 * @param <T> the value {@link #parse} returns
 */
public final class EpochSecondsParser<T> {

    /**
     * The parser of every count of the years 0000 to 9999, of a text of up to 64 code points with no leading zero: no
     * option set, and the value and refusal {@link EpochSeconds#parse} has.
     */
    public static final EpochSecondsParser<Instant> ANY = EpochSeconds.parser().build();

    /** What {@link #admitted} answers for a refusal: below every count a parser admits. */
    private static final long NONE = Long.MIN_VALUE;

    private static final EpochSecondsValue<Boolean> ADMITTED = seconds -> Boolean.TRUE;
    @SuppressWarnings("rawtypes")
    private static final EpochSecondsRefusal EMPTY = new Answer<>(Optional.empty());

    private final boolean allowLeadingZeros;
    private final int minLength;
    private final int maxLength;
    /** As given, or {@link Integer#MAX_VALUE} where unset, which no text reaches. */
    private final int maxDigits;
    /** Each as given, or {@code NONE} where unset. */
    private final long min;
    private final long exclusiveMin;
    private final long max;
    private final long exclusiveMax;
    /** The least and greatest counts admitted, and the option each side names. */
    private final long least;
    private final long greatest;
    private final Constraint lower;
    private final Constraint upper;

    private final EpochSecondsValue<T> value;
    private final EpochSecondsRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final EpochSecondsValue<Optional<T>> present;

    private EpochSecondsParser(Builder<T> builder) {
        this.allowLeadingZeros = builder.allowLeadingZeros;
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.maxDigits = builder.maxDigits == null ? Integer.MAX_VALUE : builder.maxDigits;
        this.min = unboxed(builder.min);
        this.exclusiveMin = unboxed(builder.exclusiveMin);
        this.max = unboxed(builder.max);
        this.exclusiveMax = unboxed(builder.exclusiveMax);
        this.least = builder.least();
        this.greatest = builder.greatest();
        this.lower = builder.exclusiveMin != null ? Constraint.EXCLUSIVE_MIN : Constraint.MIN;
        this.upper = builder.exclusiveMax != null ? Constraint.EXCLUSIVE_MAX : Constraint.MAX;
        EpochSecondsValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = seconds -> Optional.ofNullable(value.of(seconds));
    }

    private static long unboxed(Long bound) {
        return bound == null ? NONE : bound;
    }

    /**
     * What the value function makes of the count {@code text} names, if the options admit it, and otherwise what the
     * refusal answers. The options are judged before the value function is called, so a refused count is never made,
     * and whatever either function returns or throws is the parse's, null included. With the builder's defaults it is
     * the {@link Instant}, and a refusal throws.
     *
     * @throws DateTimeSyntaxException with the default refusal, if the text is not a count
     * @throws EpochSecondsConstraintException with the default refusal, if an option refuses its length or the count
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
     * The count of seconds {@code text} names, if the options admit it. Neither of the parser's functions is called,
     * and nothing is allocated for a count admitted.
     *
     * @throws DateTimeSyntaxException if the text is not a count, whatever refusal the parser was built with
     * @throws EpochSecondsConstraintException if an option refuses its length or the count, the same
     * @throws NullPointerException if {@code text} is null
     */
    public long parseLong(CharSequence text) {
        return parseLong(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parseLong(CharSequence)} of the text {@code text} holds over {@code [from, to)}. A refusal's index is into
     * {@code text}, not into the range.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public long parseLong(CharSequence text, int from, int to) {
        long seconds = admitted(text, from, to);
        return seconds != NONE ? seconds : refuse(text, from, to);
    }

    /**
     * {@link #parseLong(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read as
     * {@link #parse(byte[], int, int)} reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public long parseLong(byte[] text, int from, int to) {
        long seconds = admitted(text, from, to);
        return seconds != NONE ? seconds : refuse(text, from, to);
    }

    /**
     * The text of the count {@code text} names, if the options admit it, as {@link EpochSeconds#text(long)} writes it:
     * {@code -} before a negative count, its digits with no leading zero, and {@code 0} for zero, so {@code -0} is
     * {@code 0} and {@code 007}, read with leading zeros allowed, is {@code 7}. Neither of the parser's functions is
     * called.
     *
     * @throws DateTimeSyntaxException if the text is not a count, whatever refusal the parser was built with
     * @throws EpochSecondsConstraintException if an option refuses its length or the count, the same
     * @throws NullPointerException if {@code text} is null
     */
    public String parseText(CharSequence text) {
        return EpochSecondsGrammar.text(parseLong(text));
    }

    /**
     * {@link #parseText(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String parseText(CharSequence text, int from, int to) {
        return EpochSecondsGrammar.text(parseLong(text, from, to));
    }

    /**
     * {@link #parseText(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read as
     * {@link #parse(byte[], int, int)} reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String parseText(byte[] text, int from, int to) {
        return EpochSecondsGrammar.text(parseLong(text, from, to));
    }

    /**
     * What the value function makes of the count {@code text} names, or empty where it is not one or an option refuses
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
        return read(text, from, to, present, (EpochSecondsRefusal<Optional<T>>) EMPTY);
    }

    /**
     * The count of seconds {@code text} names, or empty where it is not one or an option refuses it; neither of the
     * parser's functions is called.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public OptionalLong tryParseLong(CharSequence text) {
        return tryParseLong(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #tryParseLong(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public OptionalLong tryParseLong(CharSequence text, int from, int to) {
        long seconds = admitted(text, from, to);
        return seconds != NONE ? OptionalLong.of(seconds) : OptionalLong.empty();
    }

    /**
     * The text of the count {@code text} names, as {@link #parseText(CharSequence)} answers it, or empty where it is
     * not one or an option refuses it; neither of the parser's functions is called.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<String> tryParseText(CharSequence text) {
        return tryParseText(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #tryParseText(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<String> tryParseText(CharSequence text, int from, int to) {
        long seconds = admitted(text, from, to);
        return seconds != NONE ? Optional.of(EpochSecondsGrammar.text(seconds)) : Optional.empty();
    }

    /** Whether the text is a count the options admit; neither the value function nor the refusal is called. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /** {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}. */
    public boolean isValid(CharSequence text, int from, int to) {
        return admitted(text, from, to) != NONE;
    }

    /** {@link #isValid(CharSequence)} of the octets over {@code [from, to)}, read as {@code parse} reads them. */
    public boolean isValid(byte[] text, int from, int to) {
        return admitted(text, from, to) != NONE;
    }

    /**
     * The first option the count of {@code seconds} breaks, or empty where every one admits it. A length is of a text,
     * so a count breaks neither {@code minLength} nor {@code maxLength}.
     */
    public Optional<Constraint> violation(long seconds) {
        return Optional.ofNullable(judge(seconds));
    }

    /** Whether a count's text may be led by zeros, as {@code 007} and {@code -00}: false unless it is set. */
    public boolean allowLeadingZeros() {
        return allowLeadingZeros;
    }

    /** The least length of a text, in code points; 0 unless it is set. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points; 64 unless it is set. */
    public int maxLength() {
        return maxLength;
    }

    /**
     * The most digits a count's text may have, leading zeros among them and the sign not, or empty where it is unset,
     * which is no bound but the length's.
     */
    public OptionalInt maxDigits() {
        return maxDigits == Integer.MAX_VALUE ? OptionalInt.empty() : OptionalInt.of(maxDigits);
    }

    /**
     * The least count admitted: as set, or {@code -62167219200} where neither it nor {@code exclusiveMin} is set, and
     * empty where {@code exclusiveMin} is.
     */
    public OptionalLong min() {
        return lower == Constraint.MIN ? OptionalLong.of(least) : OptionalLong.empty();
    }

    /** The count every count admitted is more than, or empty where it is unset. */
    public OptionalLong exclusiveMin() {
        return exclusiveMin == NONE ? OptionalLong.empty() : OptionalLong.of(exclusiveMin);
    }

    /**
     * The greatest count admitted: as set, or {@code 253402300799} where neither it nor {@code exclusiveMax} is set,
     * and empty where {@code exclusiveMax} is.
     */
    public OptionalLong max() {
        return upper == Constraint.MAX ? OptionalLong.of(greatest) : OptionalLong.empty();
    }

    /** The count every count admitted is less than, or empty where it is unset. */
    public OptionalLong exclusiveMax() {
        return exclusiveMax == NONE ? OptionalLong.empty() : OptionalLong.of(exclusiveMax);
    }

    /** The count the text over {@code [from, to)} is, if every option admits it, and {@code NONE} if not. */
    private long admitted(Object text, int from, int to) {
        Objects.checkFromToIndex(from, to, length(text));
        if (lengthBroken(text, from, to) != null) {
            return NONE;
        }
        long scanned = EpochSecondsGrammar.scan(text, from, to, allowLeadingZeros, maxDigits);
        return EpochSecondsGrammar.isRefusal(scanned) || judge(scanned) != null ? NONE : scanned;
    }

    /** Throws the refusal {@code throwing()} gives the text over {@code [from, to)}, which {@link #admitted} refused. */
    private long refuse(Object text, int from, int to) {
        read(text, from, to, ADMITTED, EpochSecondsRefusal.<Boolean>throwing());
        throw new IllegalStateException("a refused count was admitted");
    }

    private <R> R read(Object text, int from, int to, EpochSecondsValue<R> value, EpochSecondsRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, length(text));
        Constraint broken = lengthBroken(text, from, to);
        if (broken != null) {
            return refusal instanceof Answer<R> answer ? answer.answer()
                    : refusal.length(Input.sequence(text), from, to, broken,
                            broken == Constraint.MIN_LENGTH ? minLength : maxLength);
        }
        long scanned = EpochSecondsGrammar.scan(text, from, to, allowLeadingZeros, maxDigits);
        if (EpochSecondsGrammar.isRefusal(scanned)) {
            return refusal instanceof Answer<R> answer ? answer.answer()
                    : refusal.syntax(Input.sequence(text), from, to, Reason.DIGIT, EpochSecondsGrammar.index(scanned));
        }
        broken = judge(scanned);
        if (broken == null) {
            return value.of(scanned);
        }
        return refusal instanceof Answer<R> answer ? answer.answer()
                : refusal.constraint(Input.sequence(text), from, to, this, broken, scanned);
    }

    private static int length(Object text) {
        return text instanceof byte[] octets ? octets.length : Objects.requireNonNull((CharSequence) text, "text")
                .length();
    }

    private Constraint lengthBroken(Object text, int from, int to) {
        if (text instanceof byte[] octets) {
            return CodePoints.isShorterThan(octets, from, to, minLength) ? Constraint.MIN_LENGTH
                    : CodePoints.isLongerThan(octets, from, to, maxLength) ? Constraint.MAX_LENGTH : null;
        }
        CharSequence sequence = (CharSequence) text;
        return CodePoints.isShorterThan(sequence, from, to, minLength) ? Constraint.MIN_LENGTH
                : CodePoints.isLongerThan(sequence, from, to, maxLength) ? Constraint.MAX_LENGTH : null;
    }

    private Constraint judge(long seconds) {
        if (seconds < least) {
            return lower;
        }
        return seconds > greatest ? upper : null;
    }

    /** The figure of the option {@code constraint} names, which {@link EpochSecondsConstraintException} states. */
    long bound(Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> minLength;
            case MAX_LENGTH -> maxLength;
            case MIN -> least;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> greatest;
            case EXCLUSIVE_MAX -> exclusiveMax;
        };
    }

    /** The answer of {@code tryParse} to every refusal, a constant, so that none allocates. */
    private record Answer<A>(A answer) implements EpochSecondsRefusal<A> {

        @Override
        public A syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public A length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return answer;
        }

        @Override
        public A constraint(CharSequence text, int from, int to, EpochSecondsParser<?> parser, Constraint constraint,
                long seconds) {
            return answer;
        }
    }

    /**
     * The options of an {@link EpochSecondsParser}, and the value function and refusal it answers with, each unset
     * until given but for {@code maxLength}, 64, and the bounds of a side, which are the years 0000 to 9999 until a
     * bound of that side is given; an option given twice is the second.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private boolean allowLeadingZeros;
        private int minLength;
        private int maxLength = Options.DEFAULT_MAX_LENGTH;
        private Integer maxDigits;
        private Long min;
        private Long exclusiveMin;
        private Long max;
        private Long exclusiveMax;

        private final EpochSecondsValue<T> value;
        private final EpochSecondsRefusal<T> refusal;

        Builder(EpochSecondsValue<T> value, EpochSecondsRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link Instant#ofEpochSecond(long)} and {@link EpochSecondsRefusal#throwing()}.
         * This builder is left as it was, so that no reference to it builds a parser of another value than its type
         * says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(EpochSecondsValue<U> value, EpochSecondsRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.allowLeadingZeros = allowLeadingZeros;
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.maxDigits = maxDigits;
            reading.min = min;
            reading.exclusiveMin = exclusiveMin;
            reading.max = max;
            reading.exclusiveMax = exclusiveMax;
            return reading;
        }

        /**
         * Whether a count's text may be led by zeros: {@code 007} is 7 and {@code -00} is 0 where it is true. False
         * unless it is given, the form's reading, under which a text led by {@code 0} and more is refused for
         * {@link DateTimeSyntaxException.Reason#DIGIT} at the character after that {@code 0}.
         */
        public Builder<T> allowLeadingZeros(boolean allow) {
            this.allowLeadingZeros = allow;
            return this;
        }

        /** The greatest length of a text, in code points: 64 unless it is given, and 1 to 512. */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /**
         * The most digits a count's text may have: every digit written, leading zeros among them, and the sign not, so
         * that {@code 0000000000000001} has sixteen and {@code -000000000000001} fifteen. Unset unless it is given,
         * which is no bound but the length's, and 1 to 512. A digit past it is refused for
         * {@link DateTimeSyntaxException.Reason#DIGIT} at its place, as the form is read and before the count is
         * judged: under 15, {@code 1000000000000000} is refused at index 15 and {@code -1000000000000000} at 16. A
         * figure above {@code maxLength} is one no text reaches.
         */
        public Builder<T> maxDigits(int maxDigits) {
            this.maxDigits = maxDigits;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder<T> minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The least count admitted, from {@code -999999999999999} to {@code 999999999999999}. */
        public Builder<T> min(long min) {
            this.min = min;
            return this;
        }

        /** The count every count admitted is more than, within the same. */
        public Builder<T> exclusiveMin(long exclusiveMin) {
            this.exclusiveMin = exclusiveMin;
            return this;
        }

        /** The greatest count admitted, within the same. */
        public Builder<T> max(long max) {
            this.max = max;
            return this;
        }

        /** The count every count admitted is less than, within the same. */
        public Builder<T> exclusiveMax(long exclusiveMax) {
            this.exclusiveMax = exclusiveMax;
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; naming the option, where {@code maxDigits} is given and is less than 1 or greater than
         *         512, or a bound is past {@code -999999999999999} or
         *         {@code 999999999999999}; naming the options, where {@code min} and {@code exclusiveMin} are both
         *         set, or {@code max} and {@code exclusiveMax}, or the bounds, given or by default, admit no count:
         *         the lower more than the upper, or the two one count and either exclusive
         */
        public EpochSecondsParser<T> build() {
            Options.checkLengths(minLength, maxLength);
            if (maxDigits != null && (maxDigits < 1 || maxDigits > Options.GREATEST_MAX_LENGTH)) {
                throw new IllegalArgumentException("maxDigits " + maxDigits + " is not 1 to " + Options.GREATEST_MAX_LENGTH);
            }
            checkWidest("min", min);
            checkWidest("exclusiveMin", exclusiveMin);
            checkWidest("max", max);
            checkWidest("exclusiveMax", exclusiveMax);
            // A side left unset is the years 0000 to 9999, and is held to the other side as a bound set is.
            Long lowest = min == null && exclusiveMin == null ? Long.valueOf(EpochSecondsGrammar.LEAST_DEFAULT) : min;
            Long highest = max == null && exclusiveMax == null ? Long.valueOf(EpochSecondsGrammar.GREATEST_DEFAULT)
                    : max;
            Options.checkBounds(lowest, exclusiveMin, highest, exclusiveMax, Comparator.<Long>naturalOrder());
            return new EpochSecondsParser<>(this);
        }

        private static void checkWidest(String name, Long bound) {
            if (bound != null && (bound < -EpochSecondsGrammar.WIDEST || bound > EpochSecondsGrammar.WIDEST)) {
                throw new IllegalArgumentException(name + " " + bound + " is past " + EpochSecondsGrammar.WIDEST
                        + " seconds from the epoch, either side, the widest a bound may be");
            }
        }

        private long least() {
            return min != null ? min : exclusiveMin != null ? exclusiveMin + 1 : EpochSecondsGrammar.LEAST_DEFAULT;
        }

        private long greatest() {
            return max != null ? max : exclusiveMax != null ? exclusiveMax - 1 : EpochSecondsGrammar.GREATEST_DEFAULT;
        }
    }
}
