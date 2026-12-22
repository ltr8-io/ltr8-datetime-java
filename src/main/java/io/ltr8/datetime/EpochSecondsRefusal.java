package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.EpochSecondsConstraintException.Constraint;
import java.util.Objects;

/**
 * Answers a parse's refusal of a count of seconds from the epoch, given as arguments and not as an exception, as
 * {@link DateRefusal} answers a date's: each method returns the parse's result or throws, receives the sequence and
 * the range the parse was given, and must not retain the sequence past the call. {@link #throwing()} is the refusal a
 * parser has unless it is built with another. A count meets no limit, so there is no method for one.
 *
 * @param <T> the value the parse returns
 */
public interface EpochSecondsRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a count. {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it: {@link Reason#DIGIT}, the one
     *         reason a count is refused for
     * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no count.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code
     *         points: {@link EpochSecondsConstraintException#bound()}
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * Answers a count {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the count
     * of {@code seconds}, as {@link EpochSecondsValue#of} would receive it, and it breaks {@code constraint}, the
     * first option in judging order it breaks. A text of more digits than a bound can reach is handed the nearest
     * count past every bound, of its sign, in place of its own.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, EpochSecondsParser<?> parser, Constraint constraint,
            long seconds);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> EpochSecondsRefusal<T> of(SyntaxFunction<T> syntax, LengthFunction<T> length,
            ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        return new EpochSecondsRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T length(CharSequence text, int from, int to, Constraint option, int bound) {
                return length.length(text, from, to, option, bound);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, EpochSecondsParser<?> parser, Constraint option,
                    long seconds) {
                return constraint.constraint(text, from, to, parser, option, seconds);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link EpochSecondsParser.Builder#reading}: it throws a
     * {@link DateTimeSyntaxException} for text that is not a count, and an {@link EpochSecondsConstraintException}
     * for a text of a length the options refuse or a count they refuse, each with the reason or constraint, the
     * index, the bound and the message {@code parse} gives, and returns nothing, so it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> EpochSecondsRefusal<T> throwing() {
        return (EpochSecondsRefusal<T>) ThrowingRefusals.EPOCH_SECONDS;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link DateTimeSyntaxException#detail()} words it.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        Objects.requireNonNull(reason, "reason");
        return EpochSecondsGrammar.detail(text, from, to, index);
    }

    /** {@link EpochSecondsRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link EpochSecondsRefusal#length} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LengthFunction<T> {
        T length(CharSequence text, int from, int to, Constraint constraint, int bound);
    }

    /** {@link EpochSecondsRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, EpochSecondsParser<?> parser, Constraint constraint,
                long seconds);
    }
}
