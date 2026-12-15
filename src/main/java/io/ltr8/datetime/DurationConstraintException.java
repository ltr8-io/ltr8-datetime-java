package io.ltr8.datetime;

import java.io.Serializable;

/**
 * Thrown by {@link DurationParser#parse}, and by {@link DurationRefusal#throwing()}, when the parser's options refuse
 * a text for its length, or the duration it is: a different type from {@link SpanSyntaxException}, so that text not
 * of the form and what is outside the options are told apart. {@link #constraint()} names the option. The message
 * states the option and its value, the parser's own, and nothing of the text or the duration refused, so that a
 * refusal is safe to log; it is for reading, and may change.
 */
public final class DurationConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or the duration, in the order a parser judges them. The bounds compare signed
     * values.
     * A minor version may add a constraint; a caller that matches every constraint keeps a default
     * arm.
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
    private final Serializable limit;

    DurationConstraintException(Constraint constraint, Serializable limit) {
        this.constraint = constraint;
        this.limit = limit;
    }

    @Override
    public String getMessage() {
        return Options.refusal("duration", constraint.name(), limit);
    }

    /** The option that refused the text or the duration. */
    public Constraint constraint() {
        return constraint;
    }
}
