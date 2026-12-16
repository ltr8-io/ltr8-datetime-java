package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.TimeConstraintException.Constraint;
import java.util.Objects;

/**
 * Answers a parse's refusal of a time, given as arguments and not as an exception, as {@link DateRefusal} answers a
 * date's: each method returns the parse's result or throws, receives the sequence and the range the parse was given,
 * and must not retain the sequence past the call. {@link #throwing()} is the refusal a parser has unless it is built
 * with another.
 *
 * @param <T> the value the parse returns
 */
public interface TimeRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a {@code full-time}. {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
     * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a time {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the time
     * the fields state, as {@link TimeValue#of} receives them, and it breaks {@code constraint}, the first option in
     * judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, TimeParser<?> parser, Constraint constraint, int hour,
            int minute, int second, int nano, int offsetSeconds, boolean unknownOffset);

    /**
     * Answers text over {@code [from, to)} of {@code text} that is of the form and passes {@code limit}, a limit of
     * this library's that no option moves: a fraction of more than nine digits.
     *
     * @param bound the figure passed, as {@link DateTimeLimitException#bound()} says it
     * @param index where, as {@link DateTimeLimitException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T limit(CharSequence text, int from, int to, Limit limit, int bound, int index);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> TimeRefusal<T> of(SyntaxFunction<T> syntax, ConstraintFunction<T> constraint,
            LimitFunction<T> limit) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        Objects.requireNonNull(limit, "limit");
        return new TimeRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, TimeParser<?> parser, Constraint option, int hour,
                    int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
                return constraint.constraint(text, from, to, parser, option, hour, minute, second, nano,
                        offsetSeconds, unknownOffset);
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit passed, int bound, int index) {
                return limit.limit(text, from, to, passed, bound, index);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link TimeParser.Builder#reading}: it throws a
     * {@link DateTimeSyntaxException} for text that is not a time, a {@link TimeConstraintException} for one the
     * options refuse and a {@link DateTimeLimitException} for one past a limit, each with the reason, constraint or
     * limit, the index and the message {@code parse} gives, and returns nothing, so it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> TimeRefusal<T> throwing() {
        return (TimeRefusal<T>) ThrowingRefusals.TIME;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link DateTimeSyntaxException#detail()} words it.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return DateTimeGrammar.detail(DateTimeGrammar::time, text, from, to, reason, index);
    }

    /** {@link TimeRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link TimeRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, TimeParser<?> parser, Constraint constraint, int hour,
                int minute, int second, int nano, int offsetSeconds, boolean unknownOffset);
    }

    /** {@link TimeRefusal#limit} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LimitFunction<T> {
        T limit(CharSequence text, int from, int to, Limit limit, int bound, int index);
    }
}
