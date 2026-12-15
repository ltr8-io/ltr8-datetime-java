package io.ltr8.datetime;

import java.io.Serializable;
import java.time.OffsetTime;

/**
 * Thrown by {@link TimeParser#parse} when the text is a time and the parser's options refuse it: a different type
 * from {@link DateTimeSyntaxException} so that text not of the form and a time outside the options are told apart.
 * {@link #constraint()} names the option and {@link #time()} is the time refused, as {@code parse} would return it:
 * its offset as written to {@code -18:00} and {@code +18:00}, and beyond that the same time of day at UTC. The message
 * is for reading, and may change.
 */
public final class TimeConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the time, in the order a parser judges them. The bounds compare the time of day in
     * UTC, as {@link TimeParser} states.
     * A minor version may add a constraint; a caller that matches every constraint keeps a default
     * arm.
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
    private final OffsetTime time;
    private final Serializable limit;

    TimeConstraintException(Constraint constraint, OffsetTime time, Serializable limit) {
        this.constraint = constraint;
        this.time = time;
        this.limit = limit;
    }

    @Override
    public String getMessage() {
        return Options.refusal(constraint.name(), time, limit);
    }

    /** The option that refused the time. */
    public Constraint constraint() {
        return constraint;
    }

    public OffsetTime time() {
        return time;
    }
}
