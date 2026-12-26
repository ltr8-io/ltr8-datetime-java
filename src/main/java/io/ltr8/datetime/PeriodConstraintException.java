package io.ltr8.datetime;

import java.time.Period;

/**
 * Thrown by a read of {@link PeriodFormat} when the format's options refuse a text for its length, or the period it is,
 * and by its write of a period they refuse, or whose text is outside its lengths: a different type from {@link
 * SpanSyntaxException}, so that text not of the form and what is outside the options are told apart. {@link
 * #constraint()} names the option, and {@link #bound()} the figure a length was held to. The message states the option
 * and its value, the format's own, and nothing of the text or the period refused, so that a refusal is safe to log; it
 * is for reading, and may change.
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
    private final int figure;
    private final Period value;

    PeriodConstraintException(Constraint constraint, int figure) {
        super(null);
        this.constraint = constraint;
        this.figure = figure;
        this.value = null;
    }

    PeriodConstraintException(Constraint constraint, Period value) {
        super(null);
        this.constraint = constraint;
        this.figure = 0;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("period", constraint.name(), value == null ? Integer.toString(figure) : value.toString());
    }

    /** The option that refused the text or the period. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure {@link #constraint()} held the text to, in code points: the format's {@code minLength} for
     * {@link Constraint#MIN_LENGTH} and its {@code maxLength} for {@link Constraint#MAX_LENGTH}; and -1 for any other
     * constraint, which judges the period and not its text. A {@code maxLength} of 512, the most it may be set to, is
     * one no option moves further.
     */
    public int bound() {
        return constraint == Constraint.MIN_LENGTH || constraint == Constraint.MAX_LENGTH ? figure : -1;
    }
}
