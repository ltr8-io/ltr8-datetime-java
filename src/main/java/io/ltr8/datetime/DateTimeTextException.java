package io.ltr8.datetime;

/**
 * Thrown by a write of {@link DateFormat}, {@link TimeFormat} and {@link DateTimeFormat}, through its write refusal's
 * {@code unwritable} by default, when the form has no text for the value: the value is a
 * {@code java.time} one, which holds more than the form spells, and it is refused rather than written as text a read
 * would refuse or read to another value.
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
        OFFSET_SECONDS
    }

    private final Reason reason;

    DateTimeTextException(Reason reason) {
        super(switch (reason) {
            case YEAR -> "the value has no RFC 3339 text: its year is outside 0000 to 9999";
            case OFFSET_SECONDS -> "the value has no RFC 3339 text: its offset has seconds, where the form's offset is "
                    + "hours and minutes";
        });
        this.reason = reason;
    }

    /** What the form cannot spell. */
    public Reason reason() {
        return reason;
    }
}
