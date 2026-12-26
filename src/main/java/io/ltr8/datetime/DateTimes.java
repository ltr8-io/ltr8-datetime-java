package io.ltr8.datetime;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * The {@link OffsetDateTime} of a date-time's fields: {@link #of}, the {@link DateTimeValue} that
 * {@link DateTimeFormat#readOffsetDateTime} makes its value with. A date-time is read and written by
 * {@link DateTimeFormat}, {@link DateTimeFormat#STANDARD} where no option is set.
 */
public final class DateTimes {

    private DateTimes() {
    }

    /**
     * The date-time the fields state, as {@link DateTimeValue#of} receives them: the {@link DateTimeValue} of
     * {@link DateTimeFormat#readOffsetDateTime}. An offset {@link ZoneOffset} holds is kept, and one beyond it gives the
     * same instant at UTC.
     *
     * @throws java.time.DateTimeException if a field is outside its range
     */
    public static OffsetDateTime of(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
        OffsetDateTime dateTime = OffsetDateTime.of(year, month, day, hour, minute, second, nano,
                Times.offset(offsetSeconds));
        return Times.beyond(offsetSeconds) ? dateTime.minusSeconds(offsetSeconds) : dateTime;
    }
}
