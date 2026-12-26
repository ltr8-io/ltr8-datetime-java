package io.ltr8.datetime;

/**
 * Every refusal of a text by a read of {@link Dates}, {@link Times}, {@link DateTimes} and {@link EpochSeconds} and
 * their formats, and of a value by a format's write, of one of three kinds, each asking its receiver for a different
 * remedy:
 * <ul>
 * <li>{@link DateTimeSyntaxException}: the text is not of the form, or a field is out of its range, and the text
 * must change;</li>
 * <li>{@link DateConstraintException}, {@link TimeConstraintException}, {@link DateTimeConstraintException} and
 * {@link EpochSecondsConstraintException}: an option of the format refuses the value, or the length of a count's
 * text, and the option can be moved;</li>
 * <li>{@link DateTimeLimitException}: the text passes a limit of this library's that no option moves, and the value
 * needs another reader.</li>
 * </ul>
 * A caller catches this and switches over it, with no {@code default}, or catches {@link IllegalArgumentException}.
 * A minor version may add a kind, which a switch checked for completeness then fails to compile against: a new kind
 * is a change a caller sees. A writer's refusal, {@link DateTimeTextException}, is none of them.
 *
 * <p>A refusal holds nothing of the text, and has no cause, so it is safe to log. Refusals are not meant to be
 * serialized; no serialized form is kept between versions.
 */
public sealed abstract class DateTimeParserException extends IllegalArgumentException
        permits DateTimeSyntaxException, DateConstraintException, TimeConstraintException, DateTimeConstraintException,
        EpochSecondsConstraintException, DateTimeLimitException {

    DateTimeParserException(String message) {
        super(message);
    }
}
