package io.ltr8.datetime;

import java.time.OffsetDateTime;

/**
 * Thrown by a read of {@link DateTimeFormat} when the text is a date-time and the format's options refuse it, and by
 * its write of a date-time they refuse: a different type from {@link DateTimeSyntaxException} so that text not of the
 * form and a date-time outside the options are told apart. {@link #constraint()} names the option. The message states
 * the option and its value, the format's own, and nothing of the date-time refused, so that a refusal is safe to log;
 * it is for reading, and may change.
 */
public final class DateTimeConstraintException extends DateTimeParserException {

    /**
     * The option that refused the date-time, in the order a format judges them. The bounds compare the instant. A
     * minor version may add a constraint; a caller that matches every constraint keeps a default arm. A new kind of
     * refusal is a change a caller sees too (see {@link DateTimeParserException}).
     */
    public enum Constraint {

        /** The date-time is not a whole number of 10<sup>-N</sup> seconds, {@code N} being {@code fractionDigits}. */
        FRACTION_DIGITS,

        /** The date-time is before {@code min}. */
        MIN,

        /** The date-time is not after {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The date-time is after {@code max}. */
        MAX,

        /** The date-time is not before {@code exclusiveMax}. */
        EXCLUSIVE_MAX
    }

    private final Constraint constraint;
    private final long digits;
    private final OffsetDateTime value;

    DateTimeConstraintException(Constraint constraint, long digits) {
        super(null);
        this.constraint = constraint;
        this.digits = digits;
        this.value = null;
    }

    DateTimeConstraintException(Constraint constraint, OffsetDateTime value) {
        super(null);
        this.constraint = constraint;
        this.digits = -1;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("date-time", constraint.name(), value == null ? Long.toString(digits)
                : value.toString());
    }

    /** The option that refused the date-time. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure of the option {@link #constraint()} names, where it is a whole number: {@code fractionDigits} for
     * {@link Constraint#FRACTION_DIGITS}; and -1 for a bound, which is an {@code OffsetDateTime} and no whole number.
     * No constraint of a date-time judges the length of its text. Every constraint refusal answers it, so that a caller
     * reads each alike.
     */
    public long bound() {
        return digits;
    }
}
