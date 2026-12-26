package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The write rule: a value a format's read answers is a value that format's write writes, and reads back to an equal
 * value, on every host type, through the value function's fields and as the text given. One exception is a bound on
 * the text's length, since a write spells a value one way and a read admits others: {@code P1D} is written
 * {@code PT24H}. The other is a date-time read past ±18:00, or as an {@code Instant} at any offset, whose year at UTC
 * is outside 0000 to 9999. Every text here is an edge of the form: the first and the last year, offsets to ±23:59,
 * those past the ±18:00 the JDK holds among them, the magnitudes a duration and a period reach, and the widest counts.
 */
class WriteRuleTest {

    private record DateFields(int year, int month, int day) {
    }

    private record TimeFields(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
    }

    private record DateTimeFields(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
    }

    private record DurationFields(long seconds, int nano) {
    }

    private static final List<String> OFFSETS = List.of("Z", "z", "-00:00", "+00:00", "+00:01", "-00:01", "+18:00",
            "-18:00", "+18:01", "-18:01", "+20:00", "-20:00", "+23:59", "-23:59");
    private static final List<String> TIMES = List.of("00:00:00", "23:59:59", "00:00:00.000000001",
            "23:59:59.999999999", "12:00:00.5");
    private static final List<String> DATES = List.of("0000-01-01", "0000-12-31", "9999-01-01", "9999-12-31",
            "2000-02-29", "1970-01-01");

    private static final List<DateTimeFormat> DATE_TIMES = List.of(DateTimeFormat.STANDARD,
            DateTimeFormat.builder().zReading(ZReading.RFC_3339).build(),
            DateTimeFormat.builder().zeroOffset(ZeroOffset.KNOWN).build());
    private static final List<TimeFormat> TIMES_OF_DAY = List.of(TimeFormat.STANDARD,
            TimeFormat.builder().zReading(ZReading.RFC_3339).build());

    /**
     * Whether {@code text} is at an offset past ±18:00 and read to a date-time at UTC whose year is outside 0000 to
     * 9999: the one counter-example to the write rule that is no length, which the hub's cases hold as it is.
     */
    private static boolean pastEighteenOutsideTheYears(String text, OffsetDateTime value) {
        String offset = text.substring(text.length() - 6);
        boolean past = (offset.startsWith("+") || offset.startsWith("-"))
                && Integer.parseInt(offset.substring(1, 3)) * 60 + Integer.parseInt(offset.substring(4)) > 18 * 60;
        return past && (value.getYear() < 0 || value.getYear() > 9999);
    }

    @Test
    void everyDateTimeReadIsWrittenOnEveryHostType() {
        int read = 0;
        List<String> unwritable = new ArrayList<>();
        List<String> instants = new ArrayList<>();
        for (DateTimeFormat f : DATE_TIMES) {
            for (String date : DATES) {
                for (String time : TIMES) {
                    for (String offset : OFFSETS) {
                        String text = date + "T" + time + offset;
                        if (!f.isValid(text)) {
                            continue;
                        }
                        read++;
                        OffsetDateTime value = f.readOffsetDateTime(text);
                        if (pastEighteenOutsideTheYears(text, value)) {
                            unwritable.add(text);
                            assertEquals(false, f.isWritable(value), text);
                            assertEquals(DateTimeTextException.Reason.YEAR, refusedText(() -> written(f, value)));
                        } else {
                            assertTrue(f.isWritable(value), text);
                            StringBuilder sink = new StringBuilder();
                            f.write(sink, value);
                            assertEquals(value, f.readOffsetDateTime(sink), text + " written " + sink);
                        }
                        DateTimeFields fields = f.readValue(text, DateTimeFields::new);
                        assertTrue(f.isWritable(fields.year(), fields.month(), fields.day(), fields.hour(),
                                fields.minute(), fields.second(), fields.nano(), fields.offsetSeconds(),
                                fields.unknownOffset()), text);
                        StringBuilder parts = new StringBuilder();
                        f.write(parts, fields.year(), fields.month(), fields.day(), fields.hour(), fields.minute(),
                                fields.second(), fields.nano(), fields.offsetSeconds(), fields.unknownOffset());
                        assertEquals(fields, f.readValue(parts, DateTimeFields::new), text);
                        StringBuilder given = new StringBuilder();
                        f.write(given, f.readString(text));
                        assertEquals(text, given.toString());
                        Instant instant = f.readInstant(text);
                        int utcYear = instant.atOffset(ZoneOffset.UTC).getYear();
                        if (utcYear < 0 || utcYear > 9999) {
                            instants.add(text);
                            assertEquals(false, f.isWritable(instant), text);
                        } else {
                            assertTrue(f.isWritable(instant), text);
                            StringBuilder at = new StringBuilder();
                            f.write(at, instant);
                            assertEquals(instant, f.readInstant(at), text + " written " + at);
                        }
                    }
                }
            }
        }
        assertTrue(read > 1000, "read " + read);
        // Of the texts here, those at +18:01 to +23:59 on 0000-01-01 before the offset's time, and at -18:01 to
        // -23:59 on 9999-12-31 after 24:00 less it: each is read, as the instant at UTC, of the year -1 or 10000.
        assertTrue(!unwritable.isEmpty() && unwritable.stream().allMatch(t -> t.startsWith("0000-01-01")
                || t.startsWith("9999-12-31")), unwritable::toString);
        // An Instant keeps no offset, so every text on those two days at an offset that takes it past the years at UTC
        // is one: from +00:01 on 0000-01-01 and from -00:01 on 9999-12-31, those of the date-time among them.
        assertTrue(instants.containsAll(unwritable) && instants.stream().allMatch(t -> t.startsWith("0000-01-01")
                || t.startsWith("9999-12-31")), instants::toString);
        assertTrue(instants.contains("0000-01-01T00:00:00+00:01"), instants::toString);
    }

    /**
     * The counter-example, stated exactly: a date-time read at an offset past ±18:00 is held by the JDK at UTC, and
     * may then fall outside the years 0000 to 9999. Its write is refused for {@code YEAR}, as the hub's
     * {@code choice-writing.date-time.6} asks of the same value given at offset 0, and {@code isWritable} answers
     * false; its fields, from {@code readValue}, are written as read. A write at an offset past ±18:00 would keep
     * the rule here and break that case, which is the hub's to settle.
     */
    @Test
    void aDateTimeReadPastEighteenHoursOutsideTheYearsIsTheOneOtherException() {
        OffsetDateTime early = DateTimeFormat.STANDARD.readOffsetDateTime("0000-01-01T00:00:00.5+20:00");
        assertEquals(OffsetDateTime.parse("-0001-12-31T04:00:00.5Z"), early);
        assertEquals(false, DateTimeFormat.STANDARD.isWritable(early));
        assertEquals(DateTimeTextException.Reason.YEAR, refusedText(() -> written(DateTimeFormat.STANDARD, early)));
        OffsetDateTime late = DateTimeFormat.STANDARD.readOffsetDateTime("9999-12-31T23:59:59.999999999-23:59");
        assertEquals(OffsetDateTime.parse("+10000-01-01T23:58:59.999999999Z"), late);
        assertEquals(false, DateTimeFormat.STANDARD.isWritable(late));
        DateTimeFields fields = DateTimeFormat.STANDARD.readValue("0000-01-01T00:00:00.5+20:00", DateTimeFields::new);
        StringBuilder sink = new StringBuilder();
        DateTimeFormat.STANDARD.write(sink, fields.year(), fields.month(), fields.day(), fields.hour(), fields.minute(),
                fields.second(), fields.nano(), fields.offsetSeconds(), fields.unknownOffset());
        assertEquals("0000-01-01T00:00:00.5+20:00", sink.toString());
        // Within the years at UTC, a text past ±18:00 is written at UTC, and reads back to the same instant.
        OffsetDateTime within = DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-31T10:00:00+20:00");
        assertEquals("2026-01-30T14:00:00Z", written(DateTimeFormat.STANDARD, within));
    }

    @Test
    void everyTimeReadIsWrittenOnEveryHostType() {
        for (TimeFormat f : TIMES_OF_DAY) {
            for (String time : TIMES) {
                for (String offset : OFFSETS) {
                    String text = time + offset;
                    OffsetTime value = f.readOffsetTime(text);
                    assertTrue(f.isWritable(value), text);
                    StringBuilder sink = new StringBuilder();
                    f.write(sink, value);
                    assertEquals(value, f.readOffsetTime(sink), text + " written " + sink);
                    TimeFields fields = f.readValue(text, TimeFields::new);
                    assertTrue(f.isWritable(fields.hour(), fields.minute(), fields.second(), fields.nano(),
                            fields.offsetSeconds(), fields.unknownOffset()), text);
                    StringBuilder parts = new StringBuilder();
                    f.write(parts, fields.hour(), fields.minute(), fields.second(), fields.nano(),
                            fields.offsetSeconds(), fields.unknownOffset());
                    assertEquals(fields, f.readValue(parts, TimeFields::new), text);
                }
            }
        }
    }

    @Test
    void everyDateReadIsWrittenOnEveryHostType() {
        for (String text : DATES) {
            LocalDate value = DateFormat.STANDARD.readLocalDate(text);
            assertTrue(DateFormat.STANDARD.isWritable(value), text);
            assertEquals(text, written(DateFormat.STANDARD, value));
            DateFields fields = DateFormat.STANDARD.readValue(text, DateFields::new);
            assertTrue(DateFormat.STANDARD.isWritable(fields.year(), fields.month(), fields.day()), text);
        }
    }

    @Test
    void everyDurationReadIsWrittenOnEveryHostType() {
        for (String text : List.of("PT0S", "-PT0S", "PT2562047H47M16.854775807S", "-PT2562047H47M16.854775807S",
                "P106751DT23H47M16.854775807S", "-P106751DT23H47M16.854775807S", "PT0.000000001S", "P1W",
                "-P106751DT23H47M16.854775807S", "PT9223372036.854775807S")) {
            Duration value = DurationFormat.STANDARD.readDuration(text);
            assertTrue(DurationFormat.STANDARD.isWritable(value), text);
            StringBuilder sink = new StringBuilder();
            DurationFormat.STANDARD.write(sink, value);
            assertEquals(value, DurationFormat.STANDARD.readDuration(sink), text);
            DurationFields fields = DurationFormat.STANDARD.readValue(text, DurationFields::new);
            assertTrue(DurationFormat.STANDARD.isWritable(fields.seconds(), fields.nano()), text);
        }
    }

    @Test
    void everyPeriodReadIsWrittenOnEveryHostType() {
        for (String text : List.of("P0Y", "-P0M", "P178956970Y7M", "-P178956970Y8M", "P2147483647M", "-P2147483648M",
                "P12M", "P1Y")) {
            Period value = PeriodFormat.STANDARD.readPeriod(text);
            assertTrue(PeriodFormat.STANDARD.isWritable(value), text);
            StringBuilder sink = new StringBuilder();
            PeriodFormat.STANDARD.write(sink, value);
            assertEquals(value, PeriodFormat.STANDARD.readPeriod(sink), text);
            int months = PeriodFormat.STANDARD.readValue(text, m -> m);
            assertTrue(PeriodFormat.STANDARD.isWritable(months), text);
        }
    }

    @Test
    void everyCountReadIsWrittenOnEveryHostType() {
        EpochSecondsFormat widest = EpochSecondsFormat.builder().min(-EpochSecondsGrammar.WIDEST)
                .max(EpochSecondsGrammar.WIDEST).allowLeadingZeros(true).build();
        for (EpochSecondsFormat f : List.of(EpochSecondsFormat.STANDARD, widest)) {
            for (long seconds : new long[] {0, -1, EpochSecondsGrammar.LEAST_DEFAULT,
                    EpochSecondsGrammar.GREATEST_DEFAULT, -EpochSecondsGrammar.WIDEST, EpochSecondsGrammar.WIDEST}) {
                String text = Long.toString(seconds);
                if (!f.isValid(text)) {
                    continue;
                }
                assertTrue(f.isWritable(f.readLong(text)), text);
                assertTrue(f.isWritable(f.readInstant(text)), text);
                StringBuilder sink = new StringBuilder();
                f.write(sink, f.readInstant(text));
                assertEquals(text, sink.toString());
            }
        }
    }

    /**
     * The one exception, held to exactly its case: a value read that a write refuses is refused for its text's
     * length, {@code MIN_LENGTH} or {@code MAX_LENGTH}, and for nothing else; and the text read, given to
     * {@code write(String)}, is written as given.
     */
    @Test
    void theOneExceptionIsABoundOnTheTextsLength() {
        List<String> refused = new ArrayList<>();
        DurationFormat shortDurations = DurationFormat.builder().maxLength(4).build();
        DurationFormat longDurations = DurationFormat.builder().minLength(5).build();
        PeriodFormat longPeriods = PeriodFormat.builder().minLength(4).build();
        EpochSecondsFormat longCounts = EpochSecondsFormat.builder().allowLeadingZeros(true).minLength(3).build();
        refused.add(length("P1D", shortDurations.readDuration("P1D"), shortDurations));
        refused.add(length("PT05S", longDurations.readDuration("PT05S"), longDurations));
        refused.add(length("P12M", longPeriods.readPeriod("P12M"), longPeriods));
        assertEquals(false, longCounts.isWritable(longCounts.readLong("007")));
        refused.add(Broken.of(out -> longCounts.write(out, longCounts.readLong("007"))).orElseThrow()
                .name());
        assertEquals(List.of("MAX_LENGTH", "MIN_LENGTH", "MIN_LENGTH", "MIN_LENGTH"), refused);
        for (String text : List.of("P1D", "PT05S")) {
            DurationFormat f = text.equals("P1D") ? shortDurations : longDurations;
            StringBuilder given = new StringBuilder();
            f.write(given, f.readString(text));
            assertEquals(text, given.toString());
        }
    }

    private static String length(String text, Object value, Object format) {
        Optional<Enum<?>> broken;
        if (format instanceof DurationFormat f) {
            assertEquals(false, f.isWritable((Duration) value), text);
            broken = Broken.of(out -> f.write(out, (Duration) value));
        } else {
            PeriodFormat f = (PeriodFormat) format;
            assertEquals(false, f.isWritable((Period) value), text);
            broken = Broken.of(out -> f.write(out, (Period) value));
        }
        return broken.orElseThrow().name();
    }

    private static String written(DateTimeFormat f, OffsetDateTime value) {
        StringBuilder sink = new StringBuilder();
        f.write(sink, value);
        return sink.toString();
    }

    private static String written(DateFormat f, LocalDate value) {
        StringBuilder sink = new StringBuilder();
        f.write(sink, value);
        return sink.toString();
    }

    private static DateTimeTextException.Reason refusedText(Runnable write) {
        try {
            write.run();
        } catch (DateTimeTextException e) {
            return e.reason();
        }
        return fail("written");
    }
}
