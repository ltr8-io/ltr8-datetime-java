package io.ltr8.datetime;

/**
 * Thrown by {@link Dates#text}, {@link Times#text}, {@link DateTimes#text} and {@link
 * EpochSeconds#text(java.time.Instant)}, and by a format's write through its write refusal's {@code unwritable} by
 * default, when the form has no text for the value: the value is a {@code java.time} one, which holds more than the
 * form spells, and it is refused rather than written as text {@code parse} would refuse or read to another value.
 * {@link #reason()} says which part the form cannot spell. The message says it too, and holds nothing of the value,
 * which may be personal data; it is for reading, and may change.
 */
public final class DateTimeTextException extends IllegalArgumentException {

    /**
     * What the form cannot spell, in the order a value is judged. A minor version may add a reason;
     * a caller that matches every reason keeps a default arm.
     */
    public enum Reason {

        /** A year outside {@code 0000} to {@code 9999}, RFC 3339's four digits. */
        YEAR,

        /** An offset with a seconds component, where RFC 3339's offset is hours and minutes. */
        OFFSET_SECONDS,

        /** A fraction of a second, where a count of seconds from the epoch is whole seconds. */
        FRACTION
    }

    private final Reason reason;

    DateTimeTextException(Reason reason) {
        super(switch (reason) {
            case YEAR -> "the value has no RFC 3339 text: its year is outside 0000 to 9999";
            case OFFSET_SECONDS -> "the value has no RFC 3339 text: its offset has seconds, where the form's offset is "
                    + "hours and minutes";
            case FRACTION -> "the value has no text as a count of seconds: it has a fraction of a second";
        });
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
