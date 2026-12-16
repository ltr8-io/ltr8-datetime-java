package io.ltr8.datetime;

/**
 * Makes the value of a period a parse admits, from its number of months: given to a parser's builder in place of
 * {@link Periods#of}, the function a parser has unless it is built with another, so that the caller decides what is
 * built.
 *
 * <p>A parse calls it once for a text it admits, after the text is read and the parser's options are judged, and
 * never for a text it refuses. A function that captures nothing and builds nothing makes a parse that allocates
 * nothing.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
public interface PeriodValue<T> {

    /**
     * The value of the period of {@code months}, signed, a year being twelve. What it returns, null included, is the
     * parse's result, and {@code tryParse} answers a null empty.
     */
    T of(int months);
}
