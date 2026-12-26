package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ReasonTest {

    enum Format {
        DATE, TIME, DATE_TIME;

        Object parse(CharSequence text, int from, int to) {
            return switch (this) {
                case DATE -> DateFormat.STANDARD.readLocalDate(text, from, to);
                case TIME -> TimeFormat.STANDARD.readOffsetTime(text, from, to);
                case DATE_TIME -> DateTimeFormat.STANDARD.readOffsetDateTime(text, from, to);
            };
        }

        boolean isValid(CharSequence text, int from, int to) {
            return switch (this) {
                case DATE -> DateFormat.STANDARD.isValid(text, from, to);
                case TIME -> TimeFormat.STANDARD.isValid(text, from, to);
                case DATE_TIME -> DateTimeFormat.STANDARD.isValid(text, from, to);
            };
        }

        boolean tryParses(CharSequence text, int from, int to) {
            return switch (this) {
                case DATE -> DateFormat.STANDARD.tryReadLocalDate(text, from, to).isPresent();
                case TIME -> TimeFormat.STANDARD.tryReadOffsetTime(text, from, to).isPresent();
                case DATE_TIME -> DateTimeFormat.STANDARD.tryReadOffsetDateTime(text, from, to).isPresent();
            };
        }
    }

    static Stream<Arguments> refusals() {
        return Stream.of(
                Arguments.of(Format.DATE, "2026-0x-01", Reason.DIGIT, 6),
                Arguments.of(Format.DATE, "+2026-01-01", Reason.DIGIT, 0),
                Arguments.of(Format.DATE, "\uFF12026-01-01", Reason.DIGIT, 0),
                Arguments.of(Format.DATE, "2026/01-01", Reason.SEPARATOR, 4),
                Arguments.of(Format.DATE, "20260-01-01", Reason.SEPARATOR, 4),
                Arguments.of(Format.DATE, "2026-01-1", Reason.END, 9),
                Arguments.of(Format.DATE, "", Reason.END, 0),
                Arguments.of(Format.DATE, "2026-01-011", Reason.TRAILING, 10),
                Arguments.of(Format.DATE, "2026-13-01", Reason.MONTH, 5),
                Arguments.of(Format.DATE, "2026-00-01", Reason.MONTH, 5),
                Arguments.of(Format.DATE, "2026-13-32x", Reason.TRAILING, 10),
                Arguments.of(Format.DATE, "2026-01-00", Reason.DAY, 8),
                Arguments.of(Format.DATE, "2026-01-32", Reason.DAY, 8),
                Arguments.of(Format.DATE, "2023-02-29", Reason.DAY, 8),
                Arguments.of(Format.DATE, "1900-02-29", Reason.DAY, 8),
                Arguments.of(Format.DATE, "2026-04-31", Reason.DAY, 8),
                Arguments.of(Format.TIME, "1a:00:00Z", Reason.DIGIT, 1),
                Arguments.of(Format.TIME, "12:00:00.Z", Reason.DIGIT, 9),
                Arguments.of(Format.TIME, "12:00:00+0a:00", Reason.DIGIT, 10),
                Arguments.of(Format.TIME, "12-00:00Z", Reason.SEPARATOR, 2),
                Arguments.of(Format.TIME, "12:00:00+0000", Reason.SEPARATOR, 11),
                Arguments.of(Format.TIME, "12:00:00 Z", Reason.OFFSET, 8),
                Arguments.of(Format.TIME, "12:00:00.5x", Reason.OFFSET, 10),
                Arguments.of(Format.TIME, "12:00:00\u2212" + "01:00", Reason.OFFSET, 8),
                Arguments.of(Format.TIME, "12:00:00", Reason.END, 8),
                Arguments.of(Format.TIME, "12:00:00.", Reason.END, 9),
                Arguments.of(Format.TIME, "12:00:00.5", Reason.END, 10),
                Arguments.of(Format.TIME, "12:00:00+01", Reason.END, 11),
                Arguments.of(Format.TIME, "12:00:00ZZ", Reason.TRAILING, 9),
                Arguments.of(Format.TIME, "12:00:00+01:000", Reason.TRAILING, 14),
                Arguments.of(Format.TIME, "24:00:00.1234567890", Reason.END, 19),
                Arguments.of(Format.TIME, "24:00:00Z", Reason.HOUR, 0),
                Arguments.of(Format.TIME, "99:99:99Z", Reason.HOUR, 0),
                Arguments.of(Format.TIME, "23:60:00Z", Reason.MINUTE, 3),
                Arguments.of(Format.TIME, "23:59:61Z", Reason.SECOND, 6),
                Arguments.of(Format.TIME, "23:59:60Z", Reason.LEAP_SECOND, 6),
                Arguments.of(Format.TIME, "00:00:60+19:00", Reason.LEAP_SECOND, 6),
                Arguments.of(Format.TIME, "12:00:00+24:00", Reason.OFFSET_HOUR, 9),
                Arguments.of(Format.TIME, "12:00:00-00:60", Reason.OFFSET_MINUTE, 12),
                Arguments.of(Format.DATE_TIME, "2026-01-01 00:00:00Z", Reason.SEPARATOR, 10),
                Arguments.of(Format.DATE_TIME, "2026-01-01", Reason.END, 10),
                Arguments.of(Format.DATE_TIME, "2026-01-01T0:00:00Z", Reason.DIGIT, 12),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:00:00", Reason.END, 19),
                Arguments.of(Format.DATE_TIME, "2026-02-30T24:00:00Z", Reason.DAY, 8),
                Arguments.of(Format.DATE_TIME, "2026-13-01T00:00:00Z", Reason.MONTH, 5),
                Arguments.of(Format.DATE_TIME, "2026-01-01T24:00:00Z", Reason.HOUR, 11),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:60:00Z", Reason.MINUTE, 14),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:00:61Z", Reason.SECOND, 17),
                Arguments.of(Format.DATE_TIME, "2016-12-31T23:59:60Z", Reason.LEAP_SECOND, 17),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:00:00+30:00", Reason.OFFSET_HOUR, 20),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:00:00+00:61", Reason.OFFSET_MINUTE, 23),
                Arguments.of(Format.DATE_TIME, "2026-02-29T00:00:00+20:00", Reason.DAY, 8));
    }

    @Test
    void theTableCoversEveryReason() {
        Set<Reason> covered = EnumSet.noneOf(Reason.class);
        refusals().forEach(arguments -> covered.add((Reason) arguments.get()[2]));
        assertEquals(EnumSet.allOf(Reason.class), covered);
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void aTextIsRefusedForItsReasonAtItsIndex(Format format, String text, Reason reason, int index) {
        DateTimeSyntaxException thrown = assertThrows(DateTimeSyntaxException.class,
                () -> format.parse(text, 0, text.length()));
        assertEquals(reason, thrown.reason(), thrown::getMessage);
        assertEquals(index, thrown.index(), thrown::getMessage);
        assertFalse(format.isValid(text, 0, text.length()));
        assertFalse(format.tryParses(text, 0, text.length()));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void aRangeOfABufferIsRefusedAtTheIndexIntoTheBuffer(Format format, String text, Reason reason, int index) {
        String buffer = "9:" + text + "Z0";
        DateTimeSyntaxException thrown = assertThrows(DateTimeSyntaxException.class,
                () -> format.parse(buffer, 2, 2 + text.length()));
        assertEquals(reason, thrown.reason(), thrown::getMessage);
        assertEquals(index + 2, thrown.index(), thrown::getMessage);
        assertFalse(format.isValid(buffer, 2, 2 + text.length()));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void theMessageIsTheDetailAndNamesTheIndex(Format format, String text, Reason reason, int index) {
        DateTimeSyntaxException thrown = assertThrows(DateTimeSyntaxException.class,
                () -> format.parse(text, 0, text.length()));
        assertEquals(thrown.detail(), thrown.getMessage());
        assertTrue(thrown.detail().contains(" index " + index), thrown::detail);
    }

    @Test
    void theDetailNamesTheFieldAndItsRangeAndNothingOfTheText() {
        assertEquals("the day at index 8 is outside its month", detail(Format.DATE, "2023-02-29"));
        assertEquals("the month at index 5 is outside 01 to 12", detail(Format.DATE, "2026-13-01"));
        assertEquals("the second at index 6 is a leap second, which no java.time value holds",
                detail(Format.TIME, "23:59:60Z"));
        assertEquals("expected 'T' or 't' at index 10", detail(Format.DATE_TIME, "2026-01-01 00:00:00Z"));
        assertEquals("expected '.', 'Z', 'z', '+' or '-' at index 8, where the text ends",
                detail(Format.TIME, "12:00:00"));
        assertEquals("expected the end of the text at index 10, where its form is complete",
                detail(Format.DATE, "2026-01-011"));
        assertEquals("the offset's minute at index 12 is past 59", detail(Format.TIME, "12:00:00-00:60"));
    }

    private static String detail(Format format, String text) {
        return assertThrows(DateTimeSyntaxException.class, () -> format.parse(text, 0, text.length())).detail();
    }

    @Test
    void theValuesAreTheTextsFields() {
        assertEquals(LocalDate.of(0, 2, 29), DateFormat.STANDARD.readLocalDate("0000-02-29"));
        assertEquals(LocalDate.of(9999, 12, 31), DateFormat.STANDARD.readLocalDate("9999-12-31"));
        assertEquals(OffsetTime.of(23, 59, 59, 999_999_999, ZoneOffset.ofHoursMinutes(-18, 0)),
                TimeFormat.STANDARD.readOffsetTime("23:59:59.999999999-18:00"));
        assertEquals(OffsetTime.of(12, 0, 0, 500_000_000, ZoneOffset.UTC), TimeFormat.STANDARD.readOffsetTime(
                "12:00:00.5z"));
        assertEquals(ZoneOffset.UTC, TimeFormat.STANDARD.readOffsetTime("12:00:00-00:00").getOffset());
        assertEquals(OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 1, ZoneOffset.ofHoursMinutes(5, 30)),
                DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-01t00:00:00.000000001+05:30"));
    }

    /** Beyond what {@link ZoneOffset} holds, the value is returned at UTC: the same time of day, the same instant. */
    @Test
    void anOffsetBeyondEighteenHoursIsReadAtUtc() {
        assertEquals(OffsetTime.of(1, 30, 0, 0, ZoneOffset.UTC), TimeFormat.STANDARD.readOffsetTime("21:30:00+20:00"));
        assertEquals(OffsetTime.of(1, 29, 0, 0, ZoneOffset.UTC), TimeFormat.STANDARD.readOffsetTime("01:30:00-23:59"));
        assertEquals(OffsetTime.of(23, 59, 0, 500_000_000, ZoneOffset.UTC), TimeFormat.STANDARD.readOffsetTime(
                "18:00:00.5+18:01"));
        assertEquals(OffsetTime.of(18, 1, 0, 0, ZoneOffset.UTC), TimeFormat.STANDARD.readOffsetTime("00:00:00-18:01"));
        assertEquals(OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC),
                DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-01T20:00:00+20:00"));
        assertEquals(OffsetDateTime.of(2026, 1, 1, 0, 1, 0, 0, ZoneOffset.UTC),
                DateTimeFormat.STANDARD.readOffsetDateTime("2025-12-31T00:02:00-23:59"));
        assertEquals(OffsetDateTime.of(-1, 12, 31, 4, 0, 0, 0, ZoneOffset.UTC),
                DateTimeFormat.STANDARD.readOffsetDateTime("0000-01-01T00:00:00+20:00"));
        assertEquals(OffsetDateTime.of(10000, 1, 1, 19, 0, 0, 0, ZoneOffset.UTC),
                DateTimeFormat.STANDARD.readOffsetDateTime("9999-12-31T23:00:00-20:00"));
        assertEquals(ZoneOffset.ofHours(18), TimeFormat.STANDARD.readOffsetTime("12:00:00+18:00").getOffset());
        assertEquals(ZoneOffset.ofHours(-18), DateTimeFormat.STANDARD.readOffsetDateTime(
                "2026-01-01T12:00:00-18:00").getOffset());
        assertEquals(ZoneOffset.UTC, TimeFormat.STANDARD.readOffsetTime("12:00:00-00:00").getOffset());
    }

    @Test
    void aRangeOutsideTheTextIsRefusedAtEntry() {
        assertThrows(IndexOutOfBoundsException.class, () -> DateFormat.STANDARD.readLocalDate("2026-01-01", 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> TimeFormat.STANDARD.isValid("12:00:00Z", 0, 10));
        assertThrows(IndexOutOfBoundsException.class, () -> DateTimeFormat.STANDARD.tryReadOffsetDateTime("x", -1, 1));
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> DateFormat.STANDARD.readLocalDate(null)).getMessage());
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> TimeFormat.STANDARD.tryReadOffsetTime(null)).getMessage());
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> DateTimeFormat.STANDARD.isValid(null)).getMessage());
    }
}
