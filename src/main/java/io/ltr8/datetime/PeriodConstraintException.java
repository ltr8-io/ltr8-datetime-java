package io.ltr8.datetime;

import java.time.Period;

/**
 * Thrown by a read of {@link PeriodFormat} when the format's options refuse a text for its length, or the period it is,
 * and by its write of a period they refuse, or whose text is outside its lengths: a different type from {@link
 * SpanSyntaxException}, so that text not of the form and what is outside the options are told apart. {@link
 * #constraint()} names the option, and {@link #bound()} the figure a length was held to and {@link #count()} the text's
 * code points. The message states the option and its value, the format's own, and nothing of the text or the period
 * refused, so that a refusal is safe to log; it is for reading, and may change.
 */
public final class PeriodConstraintException extends SpanParserException {

    /**
     * The option that refused the text or the period, in the order a format judges them. Each compares a number of
     * months. A minor version may add a constraint; a caller that matches every constraint keeps a default arm. A new
     * kind of refusal is a change a caller sees too (see {@link SpanParserException}).
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no period. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no period. */
        MAX_LENGTH,

        /** The period is fewer months than {@code min}. */
        MIN,

        /** The period is not more months than {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The period is more months than {@code max}. */
        MAX,

        /** The period is not fewer months than {@code exclusiveMax}. */
        EXCLUSIVE_MAX,

        /** The period's months, sign ignored, are not a whole multiple of {@code multipleOf}'s. */
        MULTIPLE_OF
    }

    private final Constraint constraint;
    /** The option's figure, a length; or 0, where the option is a {@code Period}. */
    private final long figure;
    /** The code points of the text a length was held to, or -1. */
    private final long count;
    private final Period value;

    PeriodConstraintException(Constraint constraint, long figure) {
        this(constraint, figure, -1);
    }

    PeriodConstraintException(Constraint constraint, long figure, long count) {
        super(null);
        this.constraint = constraint;
        this.figure = figure;
        this.count = count;
        this.value = null;
    }

    PeriodConstraintException(Constraint constraint, Period value) {
        super(null);
        this.constraint = constraint;
        this.figure = 0;
        this.count = -1;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("period", constraint.name(), value == null ? Long.toString(figure) : value.toString());
    }

    /** The option that refused the text or the period. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure {@link #constraint()} held the text to, in code points: the format's {@code minLength} for
     * {@link Constraint#MIN_LENGTH} and its {@code maxLength} for {@link Constraint#MAX_LENGTH}; and -1 for any other
     * constraint, a bound or {@code MULTIPLE_OF}, each a {@code Period} and no whole number. A
     * {@link Constraint#MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be
     * moved by raising the option.
     */
    public long bound() {
        return constraint == Constraint.MIN_LENGTH || constraint == Constraint.MAX_LENGTH ? figure : -1;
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
