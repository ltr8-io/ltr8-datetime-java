package io.ltr8.datetime;

/**
 * Thrown by a write of {@link DurationFormat} and {@link PeriodFormat}, through its write refusal's
 * {@code unwritable} by default, when the form has no text for the value: the value is a {@code java.time} one, which
 * holds more than the form spells, and it is refused rather than written as text a read would refuse or read to
 * another value. {@link #reason()} says what the form cannot spell. The message says it too, and holds nothing of the
 * value; it is for reading, and may change.
 */
public final class SpanTextException extends IllegalArgumentException {

    /**
     * What the form cannot spell, in the order a value is judged. A minor version may add a reason;
     * a caller that matches every reason keeps a default arm.
     */
    public enum Reason {

        /** A duration whose magnitude is past 2<sup>63</sup> - 1 nanoseconds, which no text reads to. */
        MAGNITUDE,

        /** A period with days, where a period read is a number of months and has none. */
        DAYS,

        /** A period of a number of months outside {@code -2147483648} to {@code 2147483647}, which no text reads to. */
        MONTHS_RANGE
    }

    private final Reason reason;

    SpanTextException(Reason reason) {
        super("the value has no text of the form: " + switch (reason) {
            case MAGNITUDE -> "its magnitude is past 2^63 - 1 nanoseconds";
            case DAYS -> "it has days, where the form's period is a number of months";
            case MONTHS_RANGE -> "its months are outside -2147483648 to 2147483647";
        });
        this.reason = reason;
    }

    /** What the form cannot spell. */
    public Reason reason() {
        return reason;
    }
}
