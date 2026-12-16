package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * What {@code Z} says, read and written: the unknown offset under {@link ZReading#RFC_9557}, the default, and a known 0
 * under {@link ZReading#RFC_3339}; and the caller's word for a zero offset of a {@code java.time} value, which holds
 * no mark of it.
 */
class ZReadingTest {

    private static final ZoneOffset PLUS_FIVE_THIRTY = ZoneOffset.ofHoursMinutes(5, 30);

    private static final TimeValue<String> TIME = (hour, minute, second, nano, offset, unknown) ->
            offset + (unknown ? " unknown" : " known");
    private static final DateTimeValue<String> DATE_TIME = (year, month, day, hour, minute, second, nano, offset,
            unknown) -> offset + (unknown ? " unknown" : " known");

    /** Each offset's text, and whether it is the unknown offset under the reading the test names. */
    private static final Map<String, String> BY_DEFAULT = Map.of("Z", "0 unknown", "z", "0 unknown",
            "+00:00", "0 known", "-00:00", "0 unknown", "+05:30", "19800 known", "-05:30", "-19800 known");
    private static final Map<String, String> BY_RFC_3339 = Map.of("Z", "0 known", "z", "0 known",
            "+00:00", "0 known", "-00:00", "0 unknown", "+05:30", "19800 known", "-05:30", "-19800 known");

    @Test
    void zAndMinusZeroAreTheUnknownOffsetAndPlusZeroAKnownZeroByDefault() {
        TimeParser<String> times = Times.parser().reading(TIME, TimeRefusal.throwing()).build();
        DateTimeParser<String> dateTimes = DateTimes.parser().reading(DATE_TIME, DateTimeRefusal.throwing()).build();
        TimeParser<String> timesRfc9557 = Times.parser().zReading(ZReading.RFC_9557).reading(TIME,
                TimeRefusal.throwing()).build();
        BY_DEFAULT.forEach((offset, read) -> {
            assertEquals(read, times.parse("10:15:30" + offset), offset);
            byte[] octets = ("10:15:30" + offset).getBytes(StandardCharsets.US_ASCII);
            assertEquals(read, times.parse(octets, 0, octets.length), offset);
            assertEquals(read, timesRfc9557.parse("10:15:30" + offset), offset);
            assertEquals(read, dateTimes.parse("2026-01-31T10:15:30" + offset), offset);
            assertEquals(read, dateTimes.tryParse("2026-01-31T10:15:30" + offset).orElseThrow(), offset);
        });
    }

    @Test
    void underRfc3339ZAndPlusZeroAreAKnownZeroAndMinusZeroTheUnknownOffset() {
        TimeParser<String> times = Times.parser().zReading(ZReading.RFC_3339).reading(TIME, TimeRefusal.throwing())
                .build();
        DateTimeParser<String> dateTimes = DateTimes.parser().zReading(ZReading.RFC_3339).reading(DATE_TIME,
                DateTimeRefusal.throwing()).build();
        BY_RFC_3339.forEach((offset, read) -> {
            assertEquals(read, times.parse("10:15:30" + offset), offset);
            assertEquals(read, dateTimes.parse("2026-01-31T10:15:30" + offset), offset);
            assertEquals(read, dateTimes.tryParse("2026-01-31T10:15:30" + offset).orElseThrow(), offset);
        });
    }

    @Test
    void theParserAnswersItsReading() {
        assertEquals(List.of(ZReading.RFC_9557, ZReading.RFC_3339, ZReading.RFC_9557, ZReading.RFC_3339), List.of(
                TimeParser.ANY.zReading(), Times.parser().zReading(ZReading.RFC_3339).build().zReading(),
                DateTimeParser.ANY.zReading(), DateTimes.parser().zReading(ZReading.RFC_3339).build().zReading()));
    }

    @Test
    void theReadingIsKeptByReadingAndTheLastGivenIsTheOne() {
        TimeParser<String> times = Times.parser().zReading(ZReading.RFC_3339).reading(TIME, TimeRefusal.throwing())
                .build();
        assertEquals("0 known", times.parse("10:15:30Z"));
        DateTimeParser<String> dateTimes = DateTimes.parser().zReading(ZReading.RFC_3339)
                .zReading(ZReading.RFC_9557).reading(DATE_TIME, DateTimeRefusal.throwing()).build();
        assertEquals("0 unknown", dateTimes.parse("2026-01-31T10:15:30Z"));
    }

    @Test
    void theReadingMovesNoValueOrBound() {
        OffsetDateTime noon = OffsetDateTime.of(2026, 1, 31, 12, 0, 0, 0, ZoneOffset.UTC);
        OffsetTime twelve = OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC);
        for (ZReading reading : ZReading.values()) {
            DateTimeParser<OffsetDateTime> from = DateTimes.parser().zReading(reading).min(noon).build();
            DateTimeParser<OffsetDateTime> after = DateTimes.parser().zReading(reading).exclusiveMin(noon).build();
            TimeParser<OffsetTime> times = Times.parser().zReading(reading).max(twelve).build();
            for (String offset : new String[] {"Z", "z", "+00:00", "-00:00"}) {
                assertEquals(noon, from.parse("2026-01-31T12:00:00" + offset), offset);
                assertEquals(DateTimeConstraintException.Constraint.EXCLUSIVE_MIN, assertThrows(
                        DateTimeConstraintException.class, () -> after.parse("2026-01-31T12:00:00" + offset))
                        .constraint(), offset);
                assertEquals(twelve, times.parse("12:00:00" + offset), offset);
            }
        }
    }

    @Test
    void theReadingIsRequired() {
        assertEquals("zReading", assertThrows(NullPointerException.class, () -> Times.parser().zReading(null))
                .getMessage());
        assertEquals("zReading", assertThrows(NullPointerException.class, () -> DateTimes.parser().zReading(null))
                .getMessage());
        byte[] destination = new byte[40];
        assertEquals("zReading", assertThrows(NullPointerException.class,
                () -> Times.writeText(10, 15, 30, 0, 0, true, null, destination, 0)).getMessage());
        assertEquals("zReading", assertThrows(NullPointerException.class,
                () -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, 0, 0, true, null, destination, 0)).getMessage());
    }

    @Test
    void theWriterOfATimeWritesAZeroOffsetAsTheCallerSaysAndAnyOtherAsItIs() {
        OffsetTime zero = OffsetTime.of(10, 15, 30, 250_000_000, ZoneOffset.UTC);
        OffsetTime other = OffsetTime.of(10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
        assertEquals("10:15:30.25+00:00", Times.text(zero, ZeroOffset.KNOWN));
        assertEquals("10:15:30.25Z", Times.text(zero, ZeroOffset.UNKNOWN));
        assertEquals("10:15:30.25+05:30", Times.text(other, ZeroOffset.KNOWN));
        assertEquals("10:15:30.25+05:30", Times.text(other, ZeroOffset.UNKNOWN));
    }

    @Test
    void theWriterOfADateTimeWritesAZeroOffsetAsTheCallerSaysAndAnyOtherAsItIs() {
        OffsetDateTime zero = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 0, ZoneOffset.UTC);
        OffsetDateTime other = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 0, ZoneOffset.ofHours(-8));
        assertEquals("2026-01-31T10:15:30+00:00", DateTimes.text(zero, ZeroOffset.KNOWN));
        assertEquals("2026-01-31T10:15:30Z", DateTimes.text(zero, ZeroOffset.UNKNOWN));
        assertEquals("2026-01-31T10:15:30-08:00", DateTimes.text(other, ZeroOffset.KNOWN));
        assertEquals("2026-01-31T10:15:30-08:00", DateTimes.text(other, ZeroOffset.UNKNOWN));
    }

    @Test
    void theWritersFromFieldsWriteAZeroOffsetUnderTheReading() {
        assertEquals("10:15:30Z", time(0, true, ZReading.RFC_9557));
        assertEquals("10:15:30+00:00", time(0, false, ZReading.RFC_9557));
        assertEquals("10:15:30-00:00", time(0, true, ZReading.RFC_3339));
        assertEquals("10:15:30Z", time(0, false, ZReading.RFC_3339));
        assertEquals("2026-01-31T10:15:30Z", dateTime(0, true, ZReading.RFC_9557));
        assertEquals("2026-01-31T10:15:30+00:00", dateTime(0, false, ZReading.RFC_9557));
        assertEquals("2026-01-31T10:15:30-00:00", dateTime(0, true, ZReading.RFC_3339));
        assertEquals("2026-01-31T10:15:30Z", dateTime(0, false, ZReading.RFC_3339));
        for (ZReading reading : ZReading.values()) {
            assertEquals("10:15:30+05:30", time(19_800, false, reading));
            assertEquals("2026-01-31T10:15:30-05:30", dateTime(-19_800, false, reading));
        }
    }

    /** A text read and written under one reading says what it said: each offset of zero, under each. */
    @Test
    void aTextReadAndWrittenUnderOneReadingKeepsItsMeaning() {
        Map<ZReading, Map<String, String>> written = Map.of(
                ZReading.RFC_9557, Map.of("Z", "Z", "z", "Z", "+00:00", "+00:00", "-00:00", "Z"),
                ZReading.RFC_3339, Map.of("Z", "Z", "z", "Z", "+00:00", "Z", "-00:00", "-00:00"));
        written.forEach((reading, texts) -> {
            TimeParser<String> times = Times.parser().zReading(reading).reading((hour, minute, second, nano, offset,
                    unknown) -> time(offset, unknown, reading), TimeRefusal.throwing()).build();
            texts.forEach((read, writes) -> assertEquals("10:15:30" + writes, times.parse("10:15:30" + read),
                    reading + " " + read));
        });
    }

    @Test
    void anInstantIsTheUnknownOffset() {
        Instant instant = Instant.parse("2026-01-31T10:15:30.5Z");
        String text = DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN);
        assertEquals("2026-01-31T10:15:30.5Z", text);
        assertEquals("0 unknown", DateTimes.parser().reading(DATE_TIME, DateTimeRefusal.throwing()).build()
                .parse(text));
        assertEquals(instant, DateTimes.parse(text).toInstant());
    }

    private static String time(int offsetSeconds, boolean unknownOffset, ZReading reading) {
        byte[] destination = new byte[40];
        int end = Times.writeText(10, 15, 30, 0, offsetSeconds, unknownOffset, reading, destination, 0);
        return new String(destination, 0, end, StandardCharsets.US_ASCII);
    }

    private static String dateTime(int offsetSeconds, boolean unknownOffset, ZReading reading) {
        byte[] destination = new byte[40];
        int end = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 0, offsetSeconds, unknownOffset, reading, destination,
                0);
        return new String(destination, 0, end, StandardCharsets.US_ASCII);
    }
}
