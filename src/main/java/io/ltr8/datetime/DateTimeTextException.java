package io.ltr8.datetime;

/**
 * Thrown by {@link Dates#text}, {@link Times#text} and {@link DateTimes#text} when RFC 3339 has no text for the
 * value: the value is a {@code java.time} one, which holds more than the form spells, and it is refused rather than
 * written as text {@code parse} would refuse or read to another value. {@link #reason()} says which part the form
 * cannot spell. The message says it too, and holds nothing of the value, which may be personal data; it is for
 * reading, and may change.
 */
public final class DateTimeTextException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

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
        super("the value has no RFC 3339 text: " + switch (reason) {
            case YEAR -> "its year is outside 0000 to 9999";
            case OFFSET_SECONDS -> "its offset has seconds, where the form's offset is hours and minutes";
        });
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
