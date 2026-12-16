package io.ltr8.datetime;

import io.ltr8.datetime.PeriodConstraintException.Constraint;
import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a period, given as arguments and not as an exception, as {@link DateRefusal} answers a
 * date's: each method returns the parse's result or throws, receives the sequence and the range the parse was given,
 * and must not retain the sequence past the call. {@link #throwing()} is the refusal a parser has unless it is built
 * with another.
 *
 * @param <T> the value the parse returns
 */
public interface PeriodRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a period. {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link SpanSyntaxException#reason()} says it
     * @param index where, as {@link SpanSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no period.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code
     *         points: {@link PeriodConstraintException#bound()}
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * Answers a period {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the
     * period of {@code months}, as {@link PeriodValue#of} receives it, and it breaks {@code constraint}, the first
     * option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, PeriodParser<?> parser, Constraint constraint, int months);

    /**
     * Answers text over {@code [from, to)} of {@code text} that is of the form and passes {@code limit}, a limit of
     * this library's that no option moves: a number of months outside a signed 32-bit count, {@link Limit#MONTHS_RANGE}.
     *
     * @param bound the figure passed, as {@link SpanLimitException#bound()} says it
     * @param index where, as {@link SpanLimitException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T limit(CharSequence text, int from, int to, Limit limit, long bound, int index);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> PeriodRefusal<T> of(SyntaxFunction<T> syntax, LengthFunction<T> length,
            ConstraintFunction<T> constraint, LimitFunction<T> limit) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        Objects.requireNonNull(limit, "limit");
        return new PeriodRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T length(CharSequence text, int from, int to, Constraint option, int bound) {
                return length.length(text, from, to, option, bound);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, PeriodParser<?> parser, Constraint option, int months) {
                return constraint.constraint(text, from, to, parser, option, months);
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit passed, long bound, int index) {
                return limit.limit(text, from, to, passed, bound, index);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link PeriodParser.Builder#reading}: it throws a
     * {@link SpanSyntaxException} for text that is not a period, a {@link PeriodConstraintException} for a text of a
     * length the options refuse or a period they refuse, and a {@link SpanLimitException} for a period past a limit,
     * each with the reason, constraint or limit, the index, the bound and the message {@code parse} gives, and returns
     * nothing, so it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> PeriodRefusal<T> throwing() {
        return (PeriodRefusal<T>) ThrowingRefusals.PERIOD;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link SpanSyntaxException#detail()} words it.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return SpanGrammar.detail(false, text, from, to, reason, index);
    }

    /** {@link PeriodRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link PeriodRefusal#length} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LengthFunction<T> {
        T length(CharSequence text, int from, int to, Constraint constraint, int bound);
    }

    /** {@link PeriodRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, PeriodParser<?> parser, Constraint constraint, int months);
    }

    /** {@link PeriodRefusal#limit} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LimitFunction<T> {
        T limit(CharSequence text, int from, int to, Limit limit, long bound, int index);
    }
}
