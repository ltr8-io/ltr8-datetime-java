package io.ltr8.datetime;

import java.time.OffsetTime;
import java.time.ZoneOffset;

/**
 * The {@link OffsetTime} of a time's fields: {@link #of}, the {@link TimeValue} that {@link TimeFormat#readOffsetTime}
 * makes its value with. A time is read and written by {@link TimeFormat}, {@link TimeFormat#STANDARD} where no option
 * is set.
 */
public final class Times {

    /** The most {@link ZoneOffset} holds; beyond it, to RFC 3339's 23:59, a value is made at UTC. */
    private static final int MOST_OFFSET_SECONDS = 18 * 3600;
    private static final int QUARTER_HOUR = 15 * 60;

    /**
     * The offsets of a whole number of quarter hours, each held once it is first read. {@link ZoneOffset} keeps
     * these too, but Java 21 boxes the key it finds one by, 16 bytes on each read. A race stores the one offset the
     * JDK keeps, whose fields are final, so the array needs no lock.
     */
    private static final ZoneOffset[] QUARTER_HOURS = new ZoneOffset[2 * MOST_OFFSET_SECONDS / QUARTER_HOUR + 1];

    private Times() {
    }

    /** The offset of {@code offsetSeconds}, or UTC where it is beyond what {@link ZoneOffset} holds. */
    static ZoneOffset offset(int offsetSeconds) {
        if (beyond(offsetSeconds)) {
            return ZoneOffset.UTC;
        }
        if (offsetSeconds % QUARTER_HOUR != 0) {
            return ZoneOffset.ofTotalSeconds(offsetSeconds);
        }
        int quarter = offsetSeconds / QUARTER_HOUR + MOST_OFFSET_SECONDS / QUARTER_HOUR;
        ZoneOffset offset = QUARTER_HOURS[quarter];
        if (offset == null) {
            offset = ZoneOffset.ofTotalSeconds(offsetSeconds);
            QUARTER_HOURS[quarter] = offset;
        }
        return offset;
    }

    /** Whether {@link #offset} is not the offset of {@code offsetSeconds}, but UTC. */
    static boolean beyond(int offsetSeconds) {
        return Math.abs(offsetSeconds) > MOST_OFFSET_SECONDS;
    }

    /**
     * The time the fields state, as {@link TimeValue#of} receives them: the {@link TimeValue} of
     * {@link TimeFormat#readOffsetTime}. An offset {@link ZoneOffset} holds is kept, and one beyond it gives the same
     * time of day at UTC.
     *
     * @throws java.time.DateTimeException if a field is outside its range
     */
    public static OffsetTime of(int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        OffsetTime time = OffsetTime.of(hour, minute, second, nano, offset(offsetSeconds));
        return beyond(offsetSeconds) ? time.minusSeconds(offsetSeconds) : time;
    }
}
