package io.ltr8.datetime;

/**
 * Thrown by {@link TimeParser#parse} when the text is a time and the parser's options refuse it: a different type
 * from {@link DateTimeSyntaxException} so that text not of the form and a time outside the options are told apart.
 * {@link #constraint()} names the option. The message states the option and its value, the parser's own, and nothing
 * of the time refused, so that a refusal is safe to log; it is for reading, and may change.
 */
public final class TimeConstraintException extends DateTimeParserException {

    /**
     * The option that refused the time, in the order a parser judges them. The bounds compare the time of day in
     * UTC, as {@link TimeParser} states. A minor version may add a constraint; a caller that matches every constraint
     * keeps a default arm. A new kind of refusal is a change a caller sees too (see {@link DateTimeParserException}).
     */
    public enum Constraint {

        /** The time is not a whole number of 10<sup>-N</sup> seconds, {@code N} being {@code fractionDigits}. */
        FRACTION_DIGITS,

        /** The time is before {@code min}. */
        MIN,

        /** The time is not after {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The time is after {@code max}. */
        MAX,

        /** The time is not before {@code exclusiveMax}. */
        EXCLUSIVE_MAX
    }

    private final Constraint constraint;
    /**
     * The option's value, which the message states: an {@code Integer} of {@code fractionDigits}, or an
     * {@code OffsetTime}.
     */
    private final Object bound;

    TimeConstraintException(Constraint constraint, Object bound) {
        super(null);
        this.constraint = constraint;
        this.bound = bound;
    }

    @Override
    public String getMessage() {
        return Options.refusal("time", constraint.name(), bound);
    }

    /** The option that refused the time. */
    public Constraint constraint() {
        return constraint;
    }
}
