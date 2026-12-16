package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeConstraintException.Constraint;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a date-time, given as arguments and not as an exception, as {@link DateRefusal} answers
 * a date's: each method returns the parse's result or throws, receives the sequence and the range the parse was given,
 * and must not retain the sequence past the call. {@link #throwing()} is the refusal a parser has unless it is built
 * with another.
 *
 * @param <T> the value the parse returns
 */
public interface DateTimeRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a {@code date-time}. {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
     * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a date-time {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the
     * date-time the fields state, as {@link DateTimeValue#of} receives them, and it breaks {@code constraint}, the
     * first option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, DateTimeParser<?> parser, Constraint constraint, int year,
            int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> DateTimeRefusal<T> of(SyntaxFunction<T> syntax, ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new DateTimeRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, DateTimeParser<?> parser, Constraint option, int year,
                    int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
                    boolean unknownOffset) {
                return constraint.constraint(text, from, to, parser, option, year, month, day, hour,
                        minute, second, nano, offsetSeconds, unknownOffset);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link DateTimeParser.Builder#reading}: it throws a
     * {@link DateTimeSyntaxException} for text that is not a date-time and a {@link DateTimeConstraintException} for
     * one the options refuse, each with the reason, index, constraint and message {@code parse} gives, and returns
     * nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> DateTimeRefusal<T> throwing() {
        return (DateTimeRefusal<T>) ThrowingRefusals.DATE_TIME;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link DateTimeSyntaxException#detail()} words it.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return DateTimeGrammar.detail(DateTimeGrammar::dateTime, text, from, to, reason, index);
    }

    /** {@link DateTimeRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link DateTimeRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, DateTimeParser<?> parser, Constraint constraint, int year,
                int month, int day, int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset);
    }
}
