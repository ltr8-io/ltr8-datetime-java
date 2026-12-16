package io.ltr8.datetime;

import io.ltr8.datetime.DateConstraintException.Constraint;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal of a date, given as arguments and not as an exception: what a parse calls in place of
 * throwing, so that the caller decides what a refusal is. Each method returns the parse's result or throws: the
 * caller's own exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing serves
 * every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the call.
 * {@link #throwing()} is the refusal a parser has unless it is built with another, and {@link #of} makes one of a
 * function of each kind.
 *
 * @param <T> the value the parse returns
 */
public interface DateRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a {@code full-date}.
     * {@link #detail} words it.
     *
     * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it
     * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers a date {@code parser}'s options refuse: the text over {@code [from, to)} of {@code text} is the date
     * {@code year}-{@code month}-{@code day}, as {@link DateValue#of} receives it, and it breaks {@code constraint},
     * the first option in judging order it breaks.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, DateParser<?> parser, Constraint constraint, int year,
            int month, int day);

    /**
     * The refusal that calls the function of each kind for a refusal of that kind, passing what the method it
     * answers receives. No method of a refusal has a default, since every one may be called: a refusal built here
     * throws only where the caller's own functions do.
     */
    static <T> DateRefusal<T> of(SyntaxFunction<T> syntax, ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new DateRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, DateParser<?> parser, Constraint option, int year,
                    int month, int day) {
                return constraint.constraint(text, from, to, parser, option, year, month, day);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link DateParser.Builder#reading}: it throws a
     * {@link DateTimeSyntaxException} for text that is not a date and a {@link DateConstraintException} for one the
     * options refuse, each with the reason, index, constraint and message {@code parse} gives, and returns nothing, so
     * it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> DateRefusal<T> throwing() {
        return (DateRefusal<T>) ThrowingRefusals.DATE;
    }

    /**
     * What is wrong with text over {@code [from, to)} of {@code text} that a parse refused for {@code reason} at
     * {@code index}, as {@link DateTimeSyntaxException#detail()} words it, naming no character and no field of the
     * text.
     */
    static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return DateTimeGrammar.detail(DateTimeGrammar::date, text, from, to, reason, index);
    }

    /** {@link DateRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link DateRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int from, int to, DateParser<?> parser, Constraint constraint, int year,
                int month, int day);
    }
}
