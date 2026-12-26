package io.ltr8.datetime;

import java.time.LocalDate;

/**
 * Thrown by a read of {@link DateFormat} when the text is a date and the format's options refuse it, and by its write
 * of a date they refuse: a different type from {@link DateTimeSyntaxException} so that text not of the form and a date
 * outside the options are told apart. {@link #constraint()} names the option. The message states the option and its
 * value, the format's own, and nothing of the date refused, so that a refusal is safe to log; it is for reading, and
 * may change.
 */
public final class DateConstraintException extends DateTimeParserException {

    /**
     * The option that refused the date, in the order a format judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm. A new kind of refusal is a change a caller sees too
     * (see {@link DateTimeParserException}).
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
    private final LocalDate value;

    DateConstraintException(Constraint constraint, LocalDate value) {
        super(null);
        this.constraint = constraint;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("date", constraint.name(), value.toString());
    }

    /** The option that refused the date. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The length {@link #constraint()} held the text to, in code points: -1, since no constraint of a date judges the
     * length of its text. Every constraint refusal answers it, so that a caller reads each alike.
     */
    public long bound() {
        return -1;
    }
}
