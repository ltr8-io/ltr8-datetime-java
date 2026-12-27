package io.ltr8.datetime;

/**
 * Thrown by a write of {@link EpochSecondsFormat}, through its write refusal's {@code unwritable} by default, and by
 * {@link EpochSeconds#text(java.time.Instant)}, when a count of seconds has no text for the instant: an
 * {@code Instant} holds a fraction of a second, which a count does not spell, and it is refused rather than cut.
 * {@link #reason()} says why. The message says it too, and holds nothing of the value, which may be personal data; it
 * is for reading, and may change. It is the count's own, apart from {@link DateTimeTextException}, so that a caller
 * of RFC 3339 switches over no reason its reads cannot give.
 */
public final class EpochSecondsTextException extends IllegalArgumentException {

    /**
     * What a count cannot spell. A minor version may add a reason; a caller that matches every reason keeps a
     * default arm.
     */
    public enum Reason {

        /** A fraction of a second, where a count of seconds from the epoch is whole seconds. */
        FRACTION
    }

    private final Reason reason;

    EpochSecondsTextException(Reason reason) {
        super(switch (reason) {
            case FRACTION -> "the value has no text as a count of seconds: it has a fraction of a second";
        });
        this.reason = reason;
    }

    /** What the count cannot spell. */
    public Reason reason() {
        return reason;
    }
}
