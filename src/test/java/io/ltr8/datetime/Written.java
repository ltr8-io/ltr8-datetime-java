package io.ltr8.datetime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The text a format's {@code STANDARD} write appends, as a {@code String}: what the tests ask of a value's text, which
 * 1.0.0's {@code text} functions answered. A write refused throws what the format's write refusal answers, the
 * library's own.
 */
final class Written {

    private static final TimeFormat TIME_3339 = TimeFormat.builder().zReading(ZReading.RFC_3339).build();
    private static final DateTimeFormat DATE_TIME_3339 = DateTimeFormat.builder().zReading(ZReading.RFC_3339).build();

    private Written() {
    }

    static String date(LocalDate date) {
        StringBuilder sink = new StringBuilder();
        DateFormat.STANDARD.write(sink, date);
        return sink.toString();
    }

    static String time(OffsetTime time, ZeroOffset zeroOffset) {
        StringBuilder sink = new StringBuilder();
        TimeFormat.STANDARD.write(sink, time, zeroOffset);
        return sink.toString();
    }

    static String dateTime(OffsetDateTime dateTime, ZeroOffset zeroOffset) {
        StringBuilder sink = new StringBuilder();
        DateTimeFormat.STANDARD.write(sink, dateTime, zeroOffset);
        return sink.toString();
    }

    static String duration(Duration duration) {
        StringBuilder sink = new StringBuilder();
        DurationFormat.STANDARD.write(sink, duration);
        return sink.toString();
    }

    static String period(Period period) {
        StringBuilder sink = new StringBuilder();
        PeriodFormat.STANDARD.write(sink, period);
        return sink.toString();
    }

    /** The count's text of a try read's answer. */
    static Optional<String> text(OptionalLong seconds) {
        return seconds.isPresent() ? Optional.of(EpochSeconds.text(seconds.getAsLong())) : Optional.empty();
    }

    /** The time format of {@code zReading}, of no option else. */
    static TimeFormat times(ZReading zReading) {
        return zReading == ZReading.RFC_3339 ? TIME_3339 : TimeFormat.STANDARD;
    }

    /** The date-time format of {@code zReading}, of no option else. */
    static DateTimeFormat dateTimes(ZReading zReading) {
        return zReading == ZReading.RFC_3339 ? DATE_TIME_3339 : DateTimeFormat.STANDARD;
    }
}
