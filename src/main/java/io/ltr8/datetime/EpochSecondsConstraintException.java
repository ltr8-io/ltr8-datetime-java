package io.ltr8.datetime;

/**
 * Thrown by a read of {@link EpochSecondsFormat} when the format's options refuse a text for its length, or the count
 * of seconds it is, and by its write of a count they refuse, or whose text is outside its lengths: a different type
 * from {@link DateTimeSyntaxException}, so that text not of the form and what is outside the options are told apart.
 * {@link #constraint()} names the option, and {@link #bound()} the option's figure, a length or a count of seconds, and
 * {@link #count()} a length's text's code points. The message states the option and its value, the format's own, and
 * nothing of the text or the count refused, so that a refusal is safe to log; it is for reading, and may change.
 */
public final class EpochSecondsConstraintException extends DateTimeParserException {

    /**
     * The option that refused the text or the count, in the order a format judges them. A bound compares the count
     * of seconds. A minor version may add a constraint; a caller that matches every constraint keeps a default arm. A
     * new kind of refusal is a change a caller sees too (see {@link DateTimeParserException}).
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no count. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no count. */
        MAX_LENGTH,

        /**
         * The count is less than {@code min}, which is {@code -62167219200}, {@code 0000-01-01T00:00:00Z}, where
         * neither {@code min} nor {@code exclusiveMin} is set.
         */
        MIN,

        /** The count is not more than {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /**
         * The count is more than {@code max}, which is {@code 253402300799}, {@code 9999-12-31T23:59:59Z}, where
         * neither {@code max} nor {@code exclusiveMax} is set.
         */
        MAX,

        /** The count is not less than {@code exclusiveMax}. */
        EXCLUSIVE_MAX
    }

    private final Constraint constraint;
    /** The option's figure: a length, or a count of seconds. */
    private final long figure;
    /** The code points of the text a length was held to, or -1. */
    private final long count;

    EpochSecondsConstraintException(Constraint constraint, long figure) {
        this(constraint, figure, -1);
    }

    EpochSecondsConstraintException(Constraint constraint, long figure, long count) {
        super(null);
        this.constraint = constraint;
        this.figure = figure;
        this.count = count;
    }

    @Override
    public String getMessage() {
        return Options.refusal("instant", constraint.name(), Long.toString(figure));
    }

    /** The option that refused the text or the count. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure of the option {@link #constraint()} names: the format's {@code minLength} for
     * {@link Constraint#MIN_LENGTH} and its {@code maxLength} for {@link Constraint#MAX_LENGTH}, in code points; and
     * for a bound the count of seconds it holds, the option's or, where neither option of its side is set, the
     * default's, {@code -62167219200} or {@code 253402300799}. A {@link Constraint#MAX_LENGTH} refusal whose
     * {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long bound() {
        return figure;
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
