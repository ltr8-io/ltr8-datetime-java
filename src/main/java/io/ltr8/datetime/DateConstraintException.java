package io.ltr8.datetime;

import java.time.LocalDate;

/**
 * Thrown by {@link DateParser#parse} when the text is a date and the parser's options refuse it: a different type
 * from {@link DateTimeSyntaxException} so that text not of the form and a date outside the options are told apart.
 * {@link #constraint()} names the option and {@link #date()} is the date refused; the message is for reading, and
 * may change.
 */
public final class DateConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the date, in the order a parser judges them. A minor version may add
     * a constraint; a caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The date is before {@code min}. */
        MIN,

        /** The date is not after {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The date is after {@code max}. */
        MAX,

        /** The date is not before {@code exclusiveMax}. */
        EXCLUSIVE_MAX
    }

    private final Constraint constraint;
    private final LocalDate date;
    private final LocalDate limit;

    DateConstraintException(Constraint constraint, LocalDate date, LocalDate limit) {
        this.constraint = constraint;
        this.date = date;
        this.limit = limit;
    }

    @Override
    public String getMessage() {
        return Options.refusal(constraint.name(), date, limit);
    }

    /** The option that refused the date. */
    public Constraint constraint() {
        return constraint;
    }

    public LocalDate date() {
        return date;
    }
}
