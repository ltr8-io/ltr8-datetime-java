package io.ltr8.datetime;

import java.time.Period;
import java.util.Optional;

/**
 * Thrown by {@link PeriodParser#parse}, and by {@link PeriodRefusal#length} and {@link PeriodRefusal#constraint}
 * unless a caller overrides them, when the parser's options refuse a text for its length, or the period it is: a
 * different type from {@link SpanSyntaxException}, so that text not of the form and what is outside the options are
 * told apart. {@link #constraint()} names the option and {@link #period()} is the period refused; the message is for
 * reading, and may change.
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
    private final Period period;
    private final Period limit;

    PeriodConstraintException(Constraint constraint, Period period, Period limit) {
        this.constraint = constraint;
        this.period = period;
        this.limit = limit;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no period. */
    PeriodConstraintException(Constraint constraint, int limit, CharSequence text, int from, int to) {
        super(Options.lengthRefusal(constraint == Constraint.MIN_LENGTH, limit, text, from, to));
        this.constraint = constraint;
        this.period = null;
        this.limit = null;
    }

    @Override
    public String getMessage() {
        return period == null ? super.getMessage() : Options.refusal(constraint.name(), period, limit);
    }

    /** The option that refused the text or the period. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The period refused, or empty where {@link #constraint()} is {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}: a text refused for its length is not read.
     */
    public Optional<Period> period() {
        return Optional.ofNullable(period);
    }
}
