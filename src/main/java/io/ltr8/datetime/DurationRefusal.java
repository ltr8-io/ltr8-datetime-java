package io.ltr8.datetime;

import io.ltr8.datetime.DurationConstraintException.Constraint;
import io.ltr8.datetime.SpanSyntaxException.Reason;

/**
 * Answers a parse's refusal of a duration, given as arguments and not as an exception, as {@link DateRefusal}
 * answers a date's: each method returns the parse's result or throws, receives the sequence and the range the parse
 * was given, and must not retain the sequence past the call. {@link #throwing()} is the refusal {@code parse} uses.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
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
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in UTF-8 bytes
     * @return the parse's result
     * @throws DurationConstraintException unless overridden, as {@code parse} throws it
     */
    default T length(CharSequence text, int from, int to, Constraint constraint, int limit) {
        return DurationRefusal.<T>throwing().length(text, from, to, constraint, limit);
    }

    /**
     * Answers a duration {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the
     * duration of {@code seconds} and {@code nano}, as {@link DurationValue#of} receives them, and it breaks
     * {@code constraint}, the first option in judging order it breaks.
     *
     * @return the parse's result
     * @throws DurationConstraintException unless overridden, as {@code parse} throws it
     */
    default T constraint(CharSequence text, int from, int to, DurationParser parser, Constraint constraint,
            long seconds, int nano) {
        return DurationRefusal.<T>throwing().constraint(text, from, to, parser, constraint, seconds, nano);
    }

    /**
     * The refusal {@link DurationParser#parse(CharSequence)} uses: it throws a {@link SpanSyntaxException} for text
     * that is not a duration, and a {@link DurationConstraintException} for a text of a length the options refuse or
     * a duration they refuse, each with the reason, index, constraint, duration and message {@code parse} gives, and
     * returns nothing, so it serves a parse of any value.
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
}
