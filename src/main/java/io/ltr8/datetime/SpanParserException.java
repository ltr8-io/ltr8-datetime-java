package io.ltr8.datetime;

/**
 * Every refusal of a text by a read of {@link Durations} and {@link Periods} and their formats, and of a value by a
 * format's write, of one of three kinds, each asking its receiver for a different remedy:
 * <ul>
 * <li>{@link SpanSyntaxException}: the text is not of the form, and must change;</li>
 * <li>{@link DurationConstraintException} and {@link PeriodConstraintException}: an option of the format refuses the
 * text's length or the span, and the option can be moved;</li>
 * <li>{@link SpanLimitException}: the span passes a limit of this library's that no option moves, and the value
 * needs another reader, or to be stored another way.</li>
 * </ul>
 * A caller catches this and switches over it, with no {@code default}, or catches {@link IllegalArgumentException}.
 * A minor version may add a kind, which a switch checked for completeness then fails to compile against: a new kind
 * is a change a caller sees. A writer's refusal, {@link SpanTextException}, is none of them.
 *
 * <p>A refusal holds nothing of the text, and has no cause, so it is safe to log. Refusals are not meant to be
 * serialized; no serialized form is kept between versions.
 */
public sealed abstract class SpanParserException extends IllegalArgumentException
        permits SpanSyntaxException, DurationConstraintException, PeriodConstraintException, SpanLimitException {

    SpanParserException(String message) {
        super(message);
    }
}
