package io.ltr8.datetime;

import java.time.Duration;

/**
 * Thrown by a read of {@link DurationFormat} when the format's options refuse a text for its length, or the duration it
 * is, and by its write of a duration they refuse, or whose text is outside its lengths: a different type from
 * {@link SpanSyntaxException}, so that text not of the form and what is outside the options are told apart.
 * {@link #constraint()} names the option, and {@link #bound()} the option's figure, a length or {@code fractionDigits},
 * and {@link #count()} a length's text's code points. The message states the option and its value, the format's own,
 * and nothing of the text or the duration refused, so that a refusal is safe to log; it is for reading, and may change.
 */
public final class DurationConstraintException extends SpanParserException {

    /**
     * The option that refused the text or the duration, in the order a format judges them. The bounds compare signed
     * values. A minor version may add a constraint; a caller that matches every constraint keeps a default arm. A new
     * kind of refusal is a change a caller sees too (see {@link SpanParserException}).
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no duration. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no duration. */
        MAX_LENGTH,

        /** The duration is not a whole number of 10<sup>-N</sup> seconds, {@code N} being {@code fractionDigits}. */
        FRACTION_DIGITS,

        /** The duration is less than {@code min}. */
        MIN,

        /** The duration is not greater than {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The duration is greater than {@code max}. */
        MAX,

        /** The duration is not less than {@code exclusiveMax}. */
        EXCLUSIVE_MAX,

        /** The duration's magnitude is not a whole multiple of {@code multipleOf}. */
        MULTIPLE_OF
    }

    private final Constraint constraint;
    /** The option's figure, a length or {@code fractionDigits}; or -1, where the option is a {@code Duration}. */
    private final long figure;
    /** The code points of the text a length was held to, or -1. */
    private final long count;
    private final Duration value;

    DurationConstraintException(Constraint constraint, long figure) {
        this(constraint, figure, -1);
    }

    DurationConstraintException(Constraint constraint, long figure, long count) {
        super(null);
        this.constraint = constraint;
        this.figure = figure;
        this.count = count;
        this.value = null;
    }

    DurationConstraintException(Constraint constraint, Duration value) {
        super(null);
        this.constraint = constraint;
        this.figure = -1;
        this.count = -1;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("duration", constraint.name(), value == null ? Long.toString(figure) : value.toString());
    }

    /** The option that refused the text or the duration. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure of the option {@link #constraint()} names, where it is a whole number: the format's {@code minLength}
     * for {@link Constraint#MIN_LENGTH} and its {@code maxLength} for {@link Constraint#MAX_LENGTH}, in code points,
     * and its {@code fractionDigits} for {@link Constraint#FRACTION_DIGITS}; and -1 for a bound and for
     * {@code MULTIPLE_OF}, each a {@code Duration} and no whole number. A {@link Constraint#MAX_LENGTH} refusal whose
     * {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long bound() {
        return figure;
    }

    /**
     * The code points of the text {@link #constraint()} held to {@link #bound()}, for {@link Constraint#MIN_LENGTH}
     * and {@link Constraint#MAX_LENGTH}: of the text read, or of the text a write would have written; and -1 for any
     * other constraint.
     */
    public long count() {
        return count;
    }
}
