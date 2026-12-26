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
        TimeFormat times = TimeFormat.builder().build();
        DateTimeFormat dateTimes = DateTimeFormat.builder().build();
        TimeFormat timesRfc9557 = TimeFormat.builder().zReading(ZReading.RFC_9557).build();
        BY_DEFAULT.forEach((offset, read) -> {
            assertEquals(read, times.readValue("10:15:30" + offset, TIME), offset);
            byte[] octets = ("10:15:30" + offset).getBytes(StandardCharsets.US_ASCII);
            assertEquals(read, times.readValue(octets, 0, octets.length, TIME), offset);
            assertEquals(read, timesRfc9557.readValue("10:15:30" + offset, TIME), offset);
            assertEquals(read, dateTimes.readValue("2026-01-31T10:15:30" + offset, DATE_TIME), offset);
            assertEquals(read, dateTimes.tryReadValue("2026-01-31T10:15:30" + offset, DATE_TIME).orElseThrow(), offset);
        });
    }

    @Test
    void underRfc3339ZAndPlusZeroAreAKnownZeroAndMinusZeroTheUnknownOffset() {
        TimeFormat times = TimeFormat.builder().zReading(ZReading.RFC_3339).build();
        DateTimeFormat dateTimes = DateTimeFormat.builder().zReading(ZReading.RFC_3339).build();
        BY_RFC_3339.forEach((offset, read) -> {
            assertEquals(read, times.readValue("10:15:30" + offset, TIME), offset);
            assertEquals(read, dateTimes.readValue("2026-01-31T10:15:30" + offset, DATE_TIME), offset);
            assertEquals(read, dateTimes.tryReadValue("2026-01-31T10:15:30" + offset, DATE_TIME).orElseThrow(), offset);
        });
    }

    @Test
    void theFormatAnswersItsReading() {
        assertEquals(List.of(ZReading.RFC_9557, ZReading.RFC_3339, ZReading.RFC_9557, ZReading.RFC_3339), List.of(
                TimeFormat.STANDARD.zReading(), TimeFormat.builder().zReading(ZReading.RFC_3339).build().zReading(),
                DateTimeFormat.STANDARD.zReading(),
                DateTimeFormat.builder().zReading(ZReading.RFC_3339).build().zReading()));
    }

    @Test
    void theLastReadingGivenIsTheOne() {
        TimeFormat times = TimeFormat.builder().zReading(ZReading.RFC_3339).build();
        assertEquals("0 known", times.readValue("10:15:30Z", TIME));
        DateTimeFormat dateTimes = DateTimeFormat.builder().zReading(ZReading.RFC_3339)
                .zReading(ZReading.RFC_9557).build();
        assertEquals("0 unknown", dateTimes.readValue("2026-01-31T10:15:30Z", DATE_TIME));
    }

    @Test
    void theReadingMovesNoValueOrBound() {
        OffsetDateTime noon = OffsetDateTime.of(2026, 1, 31, 12, 0, 0, 0, ZoneOffset.UTC);
        OffsetTime twelve = OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC);
        for (ZReading reading : ZReading.values()) {
            DateTimeFormat from = DateTimeFormat.builder().zReading(reading).min(noon).build();
            DateTimeFormat after = DateTimeFormat.builder().zReading(reading).exclusiveMin(noon).build();
            TimeFormat times = TimeFormat.builder().zReading(reading).max(twelve).build();
            for (String offset : new String[] {"Z", "z", "+00:00", "-00:00"}) {
                assertEquals(noon, from.readOffsetDateTime("2026-01-31T12:00:00" + offset), offset);
                assertEquals(DateTimeConstraintException.Constraint.EXCLUSIVE_MIN, assertThrows(
                        DateTimeConstraintException.class, () -> after.readOffsetDateTime("2026-01-31T12:00:00" + offset))
                        .constraint(), offset);
                assertEquals(twelve, times.readOffsetTime("12:00:00" + offset), offset);
            }
        }
    }

    @Test
    void theReadingIsRequired() {
        assertEquals("zReading", assertThrows(NullPointerException.class, () -> TimeFormat.builder().zReading(null))
                .getMessage());
        assertEquals("zReading", assertThrows(NullPointerException.class, () -> DateTimeFormat.builder().zReading(null))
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
            TimeFormat times = TimeFormat.builder().zReading(reading).build();
            TimeValue<String> rewritten = (hour, minute, second, nano, offset, unknown) -> time(offset, unknown, reading);
            texts.forEach((read, writes) -> assertEquals("10:15:30" + writes, times.readValue("10:15:30" + read,
                    rewritten), reading + " " + read));
        });
    }

    @Test
    void anInstantIsTheUnknownOffset() {
        Instant instant = Instant.parse("2026-01-31T10:15:30.5Z");
        String text = DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN);
        assertEquals("2026-01-31T10:15:30.5Z", text);
        assertEquals("0 unknown", DateTimeFormat.STANDARD.readValue(text, DATE_TIME));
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
