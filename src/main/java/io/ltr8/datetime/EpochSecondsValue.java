package io.ltr8.datetime;

/**
 * Makes the value of a count of seconds from the epoch a parse admits: given to a parser's builder in place of
 * {@link java.time.Instant#ofEpochSecond(long)}, the function a parser has unless it is built with another, so that
 * the caller decides what is built. {@link EpochSeconds#dateTime(long)} is another.
 *
 * <p>A parse calls it once for a text it admits, after the text is read and the parser's options are judged, and
 * never for a text it refuses. A function that captures nothing and builds nothing makes a parse that allocates
 * nothing.
 *
 * @param <T> the value the parse returns
 */
@FunctionalInterface
public interface EpochSecondsValue<T> {

    /**
     * The value of the count of {@code seconds} from 1970-01-01T00:00:00Z, leap seconds not counted, within the
     * parser's bounds. What it returns, null included, is the parse's result, and {@code tryParse} answers a null
     * empty.
     */
    T of(long seconds);
}
