package io.ltr8.datetime;

/**
 * Thrown when text is not a duration or a period of the form {@link DurationFormat} or {@link PeriodFormat} reads.
 * {@link #reason()} and {@link #index()} say what was wrong and where, and are the same in
 * every port of this library; {@link #detail()} and the message are for reading, and may change.
 * The message is {@link #detail()}, which holds nothing of the text: neither a character of it nor a field it
 * states, so that a refusal is safe to log. A caller that shows its text quotes it itself.
 *
 * <p><b>The order a text is judged in</b>, which decides the reason where text breaks two rules: first its form, from
 * the left, so that text out of form is refused for the first character out of place, or for ending early, or for
 * continuing after the form is complete, whatever its numbers hold; then whether it has a component; then the limits,
 * the length of the fraction and the range of the value ({@link SpanLimitException}). The reasons are declared in
 * that order.
 *
 * <p>An index counts from the start of the sequence given, so where a range of it was read the index is into the
 * caller's own buffer. Every character of the text before it is ASCII, so its offset into the text is the same
 * counted in UTF-16 units, in code points or in UTF-8 octets.
 */
public final class SpanSyntaxException extends SpanParserException {

    /**
     * What was wrong with the text, with the index each reports, in the order they are judged. A minor version may add
     * a reason; a caller that matches every reason keeps a default arm. A new kind of refusal is a change a caller
     * sees too (see {@link SpanParserException}).
     */
    public enum Reason {

        /**
         * A character where a digit belongs that is not {@code 0} to {@code 9}: after {@code P} or {@code T}, after a
         * component, or after the {@code .} of a fraction. Directly after {@code P} a {@code T} belongs there too, in
         * a duration. The index is that character.
         */
        DIGIT,

        /**
         * A character where a designator belongs that is not one the form admits there: {@code P} at the start,
         * after a number the designators that may follow it ({@code W} or {@code D} before a duration's {@code T},
         * {@code H}, {@code M}, {@code S} or {@code .} after it, {@code S} after a fraction; {@code Y} or {@code M}
         * in a period), and {@code T} after a duration's {@code D}. The index is that character.
         */
        DESIGNATOR,

        /**
         * A component the span does not hold: in a duration a year or a month, {@code Y} or {@code M} before
         * {@code T}, neither having a fixed number of seconds; in a period a week or a day, {@code W} or {@code D},
         * or a time part, {@code T}, each a fixed number of seconds and no number of months. The index is the
         * designator.
         */
        COMPONENT,

        /**
         * A designator of the span written after one that follows it in the form, or a second time: {@code PT1M1H},
         * {@code P1Y1Y}. The index is the designator.
         */
        ORDER,

        /** The text ends before its form is complete; the index is the end of the text, one past its last character. */
        END,

        /**
         * A character after the form is complete: after a duration's {@code W}, which stands alone, or its
         * {@code S}, or a period's {@code M}. The index is that character.
         */
        TRAILING,

        /**
         * The text is of the form and has no component: {@code P} or {@code PT}, with or without a sign. The index
         * is the end of the text.
         */
        EMPTY
    }

    private final Reason reason;
    private final int index;

    SpanSyntaxException(Reason reason, int index, String detail) {
        super(detail);
        this.reason = reason;
        this.index = index;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names. */
    public int index() {
        return index;
    }

    /**
     * What is wrong, for a person, and where:
     * {@code "expected the end of the text at index 3, where its form is complete"}. It names no character and no field
     * of the text. Its words may change; it is not the contract and not a format to parse.
     */
    public String detail() {
        return getMessage();
    }
}
