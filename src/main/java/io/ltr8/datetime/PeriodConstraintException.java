package io.ltr8.datetime;

import java.io.Serializable;

/**
 * Thrown by {@link PeriodParser#parse}, and by {@link PeriodRefusal#throwing()}, when the parser's options refuse a
 * text for its length, or the period it is: a different type from {@link SpanSyntaxException}, so that text not of
 * the form and what is outside the options are told apart. {@link #constraint()} names the option. The message states
 * the option and its value, the parser's own, and nothing of the text or the period refused, so that a refusal is
 * safe to log; it is for reading, and may change.
 */
public final class PeriodConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or the period, in the order a parser judges them. Each compares a number of
     * months.
     * A minor version may add a constraint; a caller that matches every constraint keeps a default
     * arm.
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
    private final Serializable limit;

    PeriodConstraintException(Constraint constraint, Serializable limit) {
        this.constraint = constraint;
        this.limit = limit;
    }

    @Override
    public String getMessage() {
        return Options.refusal("period", constraint.name(), limit);
    }

    /** The option that refused the text or the period. */
    public Constraint constraint() {
        return constraint;
    }
}
