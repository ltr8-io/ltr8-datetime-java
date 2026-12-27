package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A date-time format reads and writes an {@link Instant}: the instant the text names, at every offset the form spells,
 * and a write at UTC at the format's zero offset: by default the unknown offset, which is what a bare instant is.
 */
class DateTimeInstantTest {

    private static final DateTimeFormat KNOWN = DateTimeFormat.builder().zeroOffset(ZeroOffset.KNOWN).build();
    private static final DateTimeFormat RFC_3339 = DateTimeFormat.builder().zReading(ZReading.RFC_3339).build();
    private static final DateTimeFormat RFC_3339_KNOWN = DateTimeFormat.builder().zReading(ZReading.RFC_3339)
            .zeroOffset(ZeroOffset.KNOWN).build();

    @Test
    void anInstantIsTheInstantTheTextNamesAtEveryOffset() {
        for (String text : List.of("2026-01-31T10:15:30.25+05:30", "2026-01-31T10:15:30Z", "1970-01-01T00:00:00-00:00",
                "0000-01-01T00:00:00+23:59", "9999-12-31T23:59:59.999999999-23:59", "2026-01-31T10:00:00+20:00")) {
            Instant read = DateTimeFormat.STANDARD.readInstant(text);
            assertEquals(DateTimeFormat.STANDARD.readOffsetDateTime(text).toInstant(), read, text);
            String padded = "at " + text + ";";
            assertEquals(read, DateTimeFormat.STANDARD.readInstant(padded, 3, 3 + text.length()), text);
            assertEquals(read, DateTimeFormat.STANDARD.readInstant(padded.getBytes(StandardCharsets.US_ASCII), 3,
                    3 + text.length()), text);
            assertEquals(Optional.of(read), DateTimeFormat.STANDARD.tryReadInstant(text), text);
            assertEquals(Optional.of(read), DateTimeFormat.STANDARD.tryReadInstant(padded, 3, 3 + text.length()));
        }
        assertEquals(Instant.parse("-0001-12-31T00:01:00Z"),
                DateTimeFormat.STANDARD.readInstant("0000-01-01T00:00:00+23:59"));
        assertEquals(Optional.empty(), DateTimeFormat.STANDARD.tryReadInstant("2026-01-31T10:15:30"));
        DateTimeSyntaxException refused = assertThrows(DateTimeSyntaxException.class,
                () -> DateTimeFormat.STANDARD.readInstant("at 2026-01-31T10:15:30;", 3, 22));
        assertEquals(22, refused.index());
    }

    /**
     * An instant is written at UTC at the format's zero offset, spelt as its {@code ZReading} spells it: by default
     * the unknown offset, as the hub's cases have a bare instant, which is {@code Z} under RFC 9557 and
     * {@code -00:00} under RFC 3339; under {@code ZeroOffset.KNOWN}, {@code +00:00} and {@code Z}. Each reads back to
     * the same instant.
     */
    @Test
    void anInstantIsWrittenAtUtcAtTheFormatsZeroOffset() {
        Instant instant = Instant.parse("2026-01-31T10:15:30.250Z");
        assertEquals("2026-01-31T10:15:30.25Z", written(DateTimeFormat.STANDARD, instant));
        assertEquals("2026-01-31T10:15:30.25+00:00", written(KNOWN, instant));
        assertEquals("2026-01-31T10:15:30.25-00:00", written(RFC_3339, instant));
        assertEquals("2026-01-31T10:15:30.25Z", written(RFC_3339_KNOWN, instant));
        for (DateTimeFormat each : List.of(DateTimeFormat.STANDARD, KNOWN, RFC_3339, RFC_3339_KNOWN)) {
            assertEquals(instant, each.readInstant(written(each, instant)));
        }
        assertEquals("2026-01-31T10:15:30.25Z", written(RFC_3339, instant.atOffset(ZoneOffset.UTC), ZeroOffset.KNOWN));
        for (String text : List.of("0000-01-01T00:00:00Z", "0000-03-01T00:00:00Z", "1969-12-31T23:59:59.999999999Z",
                "2000-02-29T12:00:00Z", "2100-03-01T00:00:00Z", "9999-12-31T23:59:59.999999999Z",
                "1970-01-01T00:00:00Z", "0000-02-29T23:59:59Z", "0400-02-29T00:00:00Z", "1600-12-31T00:00:00Z",
                "1900-03-01T00:00:00Z")) {
            Instant each = Instant.parse(text);
            assertTrue(DateTimeFormat.STANDARD.isWritable(each), text);
            assertEquals(text, written(DateTimeFormat.STANDARD, each));
            assertEquals(each, DateTimeFormat.STANDARD.readInstant(text));
        }
    }

    /**
     * An instant whose year at UTC is outside 0000 to 9999 has no text at an offset of zero, and is refused
     * {@code YEAR}, handed nothing of the instant: the same exception as the date-time's, and of a wider set of texts,
     * since an {@code Instant} keeps no offset at all. {@code 0000-01-01T00:00:00+00:01} is read as an instant of the
     * year -1.
     */
    @Test
    void anInstantOutsideTheYearsAtUtcIsRefusedAndIsTheWriteRulesOtherException() {
        for (String text : List.of("0000-01-01T00:00:00+00:01", "9999-12-31T23:59:59.999999999-00:01",
                "0000-01-01T17:59:59+18:00")) {
            Instant read = DateTimeFormat.STANDARD.readInstant(text);
            assertFalse(DateTimeFormat.STANDARD.isWritable(read), text);
            DateTimeTextException refused = assertThrows(DateTimeTextException.class,
                    () -> written(DateTimeFormat.STANDARD, read));
            assertEquals(DateTimeTextException.Reason.YEAR, refused.reason());
            // Its date-time, at an offset the JDK holds, is written as read.
            assertEquals(text, written(DateTimeFormat.STANDARD, DateTimeFormat.STANDARD.readOffsetDateTime(text)));
        }
        Instant far = Instant.MAX;
        assertFalse(DateTimeFormat.STANDARD.isWritable(far));
        assertEquals(DateTimeTextException.Reason.YEAR, assertThrows(DateTimeTextException.class,
                () -> written(DateTimeFormat.STANDARD, far)).reason());
        assertEquals(DateTimeTextException.Reason.YEAR, assertThrows(DateTimeTextException.class,
                () -> written(DateTimeFormat.STANDARD, Instant.MIN)).reason());
    }

    /** The date a write of an instant counts from its seconds is the JDK's, on every day of the years 0000 to 9999. */
    @Test
    void theDateOfEveryDayIsCountedAsTheJdkCountsIt() {
        StringBuilder sink = new StringBuilder();
        long first = java.time.LocalDate.of(0, 1, 1).toEpochDay();
        long last = java.time.LocalDate.of(9999, 12, 31).toEpochDay();
        for (long day = first; day <= last; day++) {
            sink.setLength(0);
            long second = day * 86_400 + (day & 0xffff);
            DateTimeFormat.STANDARD.write(sink, Instant.ofEpochSecond(second));
            String expected = java.time.LocalDateTime.ofEpochSecond(second, 0, ZoneOffset.UTC).toString();
            if (!sink.toString().startsWith(expected.length() == 16 ? expected + ":00" : expected)) {
                assertEquals(expected, sink.toString(), "day " + day);
            }
        }
    }

    @Test
    void anInstantIsJudgedByTheOptionsAsItsDateTimeIs() {
        DateTimeFormat after = DateTimeFormat.builder().min(OffsetDateTime.parse("2026-01-01T00:00:00+01:00"))
                .fractionDigits(1).build();
        assertFalse(after.isWritable(Instant.parse("2025-12-31T22:59:59Z")));
        assertTrue(after.isWritable(Instant.parse("2025-12-31T23:00:00Z")));
        assertFalse(after.isWritable(Instant.parse("2026-01-31T00:00:00.25Z")));
        assertEquals(DateTimeConstraintException.Constraint.MIN, assertThrows(DateTimeConstraintException.class,
                () -> written(after, Instant.parse("2025-12-31T22:59:59Z"))).constraint());
        assertEquals(DateTimeConstraintException.Constraint.FRACTION_DIGITS, assertThrows(
                DateTimeConstraintException.class, () -> written(after, Instant.parse("2026-01-31T00:00:00.25Z")))
                .constraint());
        assertEquals(DateTimeConstraintException.Constraint.MIN, assertThrows(DateTimeConstraintException.class,
                () -> after.readInstant("2025-12-31T23:59:59+01:00")).constraint());
        StringBuilder sink = new StringBuilder("kept");
        assertThrows(DateTimeConstraintException.class, () -> after.write(sink, Instant.EPOCH));
        assertEquals("kept", sink.toString());
    }

    private static String written(DateTimeFormat format, Instant instant) {
        StringBuilder sink = new StringBuilder();
        format.write(sink, instant);
        return sink.toString();
    }

    private static String written(DateTimeFormat format, OffsetDateTime dateTime) {
        StringBuilder sink = new StringBuilder();
        format.write(sink, dateTime);
        return sink.toString();
    }

    private static String written(DateTimeFormat format, OffsetDateTime dateTime, ZeroOffset zeroOffset) {
        StringBuilder sink = new StringBuilder();
        format.write(sink, dateTime, zeroOffset);
        return sink.toString();
    }
}
