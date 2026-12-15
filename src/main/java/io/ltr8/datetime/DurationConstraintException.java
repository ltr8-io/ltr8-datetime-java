package io.ltr8.datetime;

import java.io.Serializable;
import java.time.Duration;
import java.util.Optional;

/**
 * Thrown by {@link DurationParser#parse}, and by {@link DurationRefusal#length} and
 * {@link DurationRefusal#constraint} unless a caller overrides them, when the parser's options refuse a text for its
 * length, or the duration it is: a different type from {@link SpanSyntaxException}, so that text not of the form and
 * what is outside the options are told apart. {@link #constraint()} names the option and {@link #duration()} is the
 * duration refused; the message is for reading, and may change.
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
    private final Duration duration;
    private final Serializable limit;

    DurationConstraintException(Constraint constraint, Duration duration, Serializable limit) {
        this.constraint = constraint;
        this.duration = duration;
        this.limit = limit;
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no duration. */
    DurationConstraintException(Constraint constraint, int limit, CharSequence text, int from, int to) {
        super(Options.lengthRefusal(constraint == Constraint.MIN_LENGTH, limit, text, from, to));
        this.constraint = constraint;
        this.duration = null;
        this.limit = null;
    }

    @Override
    public String getMessage() {
        return duration == null ? super.getMessage() : Options.refusal(constraint.name(), duration, limit);
    }

    /** The option that refused the text or the duration. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The duration refused, or empty where {@link #constraint()} is {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}: a text refused for its length is not read.
     */
    public Optional<Duration> duration() {
        return Optional.ofNullable(duration);
    }
}
