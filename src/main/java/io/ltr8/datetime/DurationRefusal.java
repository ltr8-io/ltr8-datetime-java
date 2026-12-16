package io.ltr8.datetime;

import io.ltr8.datetime.DurationConstraintException.Constraint;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a duration, given as arguments and not as an exception, as {@link DateRefusal} answers a
 * date's: each method returns the parse's result or throws, receives the sequence and the range the parse was given,
 * and must not retain the sequence past the call. {@link #throwing()} is the refusal a parser has unless it is built
 * with another.
 *
 * @param <T> the value the parse returns
 */
public interface DurationRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a duration. {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link SpanSyntaxException#reason()} says it
     * @param index where, as {@link SpanSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no duration.
     *
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code
     *         points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int limit);

    /**
     * Answers a duration {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the
     * duration of {@code seconds} and {@code nano}, as {@link DurationValue#of} receives them, and it breaks
     * {@code constraint}, the first option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, DurationParser<?> parser, Constraint constraint,
            long seconds, int nano);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> DurationRefusal<T> of(SyntaxFunction<T> syntax, LengthFunction<T> length,
            ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        return new DurationRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T length(CharSequence text, int from, int to, Constraint option, int limit) {
                return length.length(text, from, to, option, limit);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, DurationParser<?> parser, Constraint option,
                    long seconds, int nano) {
                return constraint.constraint(text, from, to, parser, option, seconds, nano);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link DurationParser.Builder#reading}: it throws a
     * {@link SpanSyntaxException} for text that is not a duration, and a {@link DurationConstraintException} for a text
     * of a length the options refuse or a duration they refuse, each with the reason, index, constraint and message
     * {@code parse} gives, and returns nothing, so it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> DurationRefusal<T> throwing() {
        return (DurationRefusal<T>) ThrowingRefusals.DURATION;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link SpanSyntaxException#detail()} words it.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return SpanGrammar.detail(true, text, from, to, reason, index);
    }

    /** {@link DurationRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link DurationRefusal#length} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LengthFunction<T> {
        T length(CharSequence text, int from, int to, Constraint constraint, int limit);
    }

    /** {@link DurationRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, DurationParser<?> parser, Constraint constraint,
                long seconds, int nano);
    }
}
