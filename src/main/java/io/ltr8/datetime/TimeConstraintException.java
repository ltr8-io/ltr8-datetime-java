package io.ltr8.datetime;

import java.time.OffsetTime;

/**
 * Thrown by a read of {@link TimeFormat} when the text is a time and the format's options refuse it, and by its write
 * of a time they refuse: a different type from {@link DateTimeSyntaxException} so that text not of the form and a time
 * outside the options are told apart. {@link #constraint()} names the option. The message states the option and its
 * value, the format's own, and nothing of the time refused, so that a refusal is safe to log; it is for reading, and
 * may change.
 */
public final class TimeConstraintException extends DateTimeParserException {

    /**
     * The option that refused the time, in the order a format judges them. The bounds compare the time of day in
     * UTC, as {@link TimeFormat} states. A minor version may add a constraint; a caller that matches every constraint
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
    private final long digits;
    private final OffsetTime value;

    TimeConstraintException(Constraint constraint, long digits) {
        super(null);
        this.constraint = constraint;
        this.digits = digits;
        this.value = null;
    }

    TimeConstraintException(Constraint constraint, OffsetTime value) {
        super(null);
        this.constraint = constraint;
        this.digits = -1;
        this.value = value;
    }

    @Override
    public String getMessage() {
        return Options.refusal("time", constraint.name(), value == null ? Long.toString(digits) : value.toString());
    }

    /** The option that refused the time. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure of the option {@link #constraint()} names, where it is a whole number: {@code fractionDigits} for
     * {@link Constraint#FRACTION_DIGITS}; and -1 for a bound, which is an {@code OffsetTime} and no whole number. No
     * constraint of a time judges the length of its text. Every constraint refusal answers it, so that a caller reads
     * each alike.
     */
    public long bound() {
        return digits;
    }
}
