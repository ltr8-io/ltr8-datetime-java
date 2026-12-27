package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class ConfigurableParserTest {

    private static LocalDate date(String text) {
        return DateFormat.STANDARD.readLocalDate(text);
    }

    private static OffsetTime time(String text) {
        return TimeFormat.STANDARD.readOffsetTime(text);
    }

    private static OffsetDateTime dateTime(String text) {
        return DateTimeFormat.STANDARD.readOffsetDateTime(text);
    }

    @Test
    void theReadyMadeParsersSetNoOptionAndAdmitEveryValue() {
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()),
                List.of(DateFormat.STANDARD.min(), DateFormat.STANDARD.exclusiveMin(), DateFormat.STANDARD.max(),
                        DateFormat.STANDARD.exclusiveMax()));
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                OptionalLong.empty()), List.of(TimeFormat.STANDARD.min(), TimeFormat.STANDARD.exclusiveMin(),
                TimeFormat.STANDARD.max(), TimeFormat.STANDARD.exclusiveMax(), TimeFormat.STANDARD.fractionDigits()));
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                OptionalLong.empty()), List.of(DateTimeFormat.STANDARD.min(), DateTimeFormat.STANDARD.exclusiveMin(),
                DateTimeFormat.STANDARD.max(), DateTimeFormat.STANDARD.exclusiveMax(),
                DateTimeFormat.STANDARD.fractionDigits()));
        assertEquals(date("0000-01-01"), DateFormat.STANDARD.readLocalDate("0000-01-01"));
        assertEquals(time("23:59:59.999999999-18:00"), TimeFormat.STANDARD.readOffsetTime("23:59:59.999999999-18:00"));
        assertEquals(dateTime("9999-12-31T23:59:59+18:00"),
                DateTimeFormat.STANDARD.readOffsetDateTime("9999-12-31T23:59:59+18:00"));
    }

    @Test
    void theAccessorsAnswerTheOptionsGiven() {
        DateFormat dates = DateFormat.builder().exclusiveMin(date("2000-01-01")).max(date("2000-12-31")).build();
        assertEquals(List.of(Optional.empty(), Optional.of(date("2000-01-01")), Optional.of(date("2000-12-31")),
                Optional.empty()), List.of(dates.min(), dates.exclusiveMin(), dates.max(), dates.exclusiveMax()));
        TimeFormat times = TimeFormat.builder().min(time("09:00:00+01:00")).exclusiveMax(time("17:00:00Z"))
                .fractionDigits(3).build();
        assertEquals(List.of(Optional.of(time("09:00:00+01:00")), Optional.empty(), Optional.empty(),
                Optional.of(time("17:00:00Z")), OptionalLong.of(3)), List.of(times.min(), times.exclusiveMin(),
                times.max(), times.exclusiveMax(), times.fractionDigits()));
        DateTimeFormat dateTimes = DateTimeFormat.builder().min(dateTime("2026-01-01T00:00:00Z")).min(
                dateTime("2026-06-01T00:00:00+10:00")).fractionDigits(0).build();
        assertEquals(Optional.of(dateTime("2026-06-01T00:00:00+10:00")), dateTimes.min());
        assertEquals(OptionalLong.of(0), dateTimes.fractionDigits());
    }

    @Test
    void eachDateBoundRefusesAtItsEdge() {
        LocalDate limit = date("2026-01-01");
        DateFormat min = DateFormat.builder().min(limit).build();
        DateFormat exclusiveMin = DateFormat.builder().exclusiveMin(limit).build();
        DateFormat max = DateFormat.builder().max(limit).build();
        DateFormat exclusiveMax = DateFormat.builder().exclusiveMax(limit).build();
        assertEquals(limit, min.readLocalDate("2026-01-01"));
        assertDate(min, "2025-12-31", DateConstraintException.Constraint.MIN);
        assertEquals(date("2026-01-02"), exclusiveMin.readLocalDate("2026-01-02"));
        assertDate(exclusiveMin, "2026-01-01", DateConstraintException.Constraint.EXCLUSIVE_MIN);
        assertEquals(limit, max.readLocalDate("2026-01-01"));
        assertDate(max, "2026-01-02", DateConstraintException.Constraint.MAX);
        assertEquals(date("2025-12-31"), exclusiveMax.readLocalDate("2025-12-31"));
        assertDate(exclusiveMax, "2026-01-01", DateConstraintException.Constraint.EXCLUSIVE_MAX);
    }

    private static void assertDate(DateFormat parser, String text, DateConstraintException.Constraint constraint) {
        DateConstraintException thrown = assertThrows(DateConstraintException.class, () -> parser.readLocalDate(text));
        assertEquals(constraint, thrown.constraint());
        assertEquals(Optional.of(constraint), Broken.of(out -> parser.write(out, date(text))));
        assertFalse(parser.isValid(text));
        assertTrue(parser.tryReadLocalDate(text).isEmpty());
    }

    @Test
    void eachTimeBoundRefusesAtItsEdgeInAnyOffset() {
        OffsetTime limit = time("10:00:00+01:00");
        TimeFormat min = TimeFormat.builder().min(limit).build();
        TimeFormat exclusiveMin = TimeFormat.builder().exclusiveMin(limit).build();
        TimeFormat max = TimeFormat.builder().max(limit).build();
        TimeFormat exclusiveMax = TimeFormat.builder().exclusiveMax(limit).build();
        assertEquals(time("09:00:00Z"), min.readOffsetTime("09:00:00Z"));
        assertTime(min, "08:59:59.999999999Z", TimeConstraintException.Constraint.MIN);
        assertEquals(time("09:00:00.000000001Z"), exclusiveMin.readOffsetTime("09:00:00.000000001Z"));
        assertTime(exclusiveMin, "07:00:00-02:00", TimeConstraintException.Constraint.EXCLUSIVE_MIN);
        assertEquals(time("11:00:00+02:00"), max.readOffsetTime("11:00:00+02:00"));
        assertTime(max, "09:00:01Z", TimeConstraintException.Constraint.MAX);
        assertEquals(time("08:59:59Z"), exclusiveMax.readOffsetTime("08:59:59Z"));
        assertTime(exclusiveMax, "09:00:00z", TimeConstraintException.Constraint.EXCLUSIVE_MAX);
    }

    /** A time is its time of day in UTC, so an offset can carry it past midnight either way. */
    @Test
    void aTimeIsJudgedAsItsTimeOfDayInUtcWhichWrapsAtMidnight() {
        TimeFormat beforeTwo = TimeFormat.builder().max(time("02:00:00Z")).build();
        assertEquals(time("23:30:00-02:00"), beforeTwo.readOffsetTime("23:30:00-02:00"));
        assertTime(beforeTwo, "00:30:00-02:00", TimeConstraintException.Constraint.MAX);
        TimeFormat afterTen = TimeFormat.builder().min(time("22:00:00Z")).build();
        assertEquals(time("01:00:00+02:00"), afterTen.readOffsetTime("01:00:00+02:00"));
        assertTime(afterTen, "23:00:00+02:00", TimeConstraintException.Constraint.MIN);
        TimeFormat fromMidnight = TimeFormat.builder().min(time("00:00:00+18:00")).max(time("05:59:59-18:00")).build();
        assertEquals(time("06:00:00Z"), fromMidnight.readOffsetTime("06:00:00Z"));
        assertTime(fromMidnight, "05:59:59Z", TimeConstraintException.Constraint.MIN);
        assertTime(fromMidnight, "00:00:00+00:00", TimeConstraintException.Constraint.MIN);
        assertEquals(time("23:59:59Z"), fromMidnight.readOffsetTime("23:59:59Z"));
    }

    private static void assertTime(TimeFormat parser, String text, TimeConstraintException.Constraint constraint) {
        TimeConstraintException thrown = assertThrows(TimeConstraintException.class, () -> parser.readOffsetTime(text));
        assertEquals(constraint, thrown.constraint());
        assertEquals(Optional.of(constraint), Broken.of(out -> parser.write(out, time(text))));
        assertFalse(parser.isValid(text));
        assertTrue(parser.tryReadOffsetTime(text).isEmpty());
    }

    @Test
    void eachDateTimeBoundRefusesAtItsEdgeInAnyOffset() {
        OffsetDateTime limit = dateTime("2026-01-01T01:00:00+01:00");
        DateTimeFormat min = DateTimeFormat.builder().min(limit).build();
        DateTimeFormat exclusiveMin = DateTimeFormat.builder().exclusiveMin(limit).build();
        DateTimeFormat max = DateTimeFormat.builder().max(limit).build();
        DateTimeFormat exclusiveMax = DateTimeFormat.builder().exclusiveMax(limit).build();
        assertEquals(dateTime("2026-01-01T00:00:00Z"), min.readOffsetDateTime("2026-01-01T00:00:00Z"));
        assertDateTime(min, "2025-12-31T23:59:59Z", DateTimeConstraintException.Constraint.MIN);
        assertEquals(dateTime("2025-12-31T14:00:00.1-10:00"),
                exclusiveMin.readOffsetDateTime("2025-12-31T14:00:00.1-10:00"));
        assertDateTime(exclusiveMin, "2025-12-31T14:00:00-10:00", DateTimeConstraintException.Constraint.EXCLUSIVE_MIN);
        assertEquals(limit, max.readOffsetDateTime("2026-01-01T01:00:00+01:00"));
        assertDateTime(max, "2026-01-01T00:00:01Z", DateTimeConstraintException.Constraint.MAX);
        assertEquals(dateTime("2025-12-31T23:59:59Z"), exclusiveMax.readOffsetDateTime("2025-12-31T23:59:59Z"));
        assertDateTime(exclusiveMax, "2026-01-01T00:00:00Z", DateTimeConstraintException.Constraint.EXCLUSIVE_MAX);
    }

    private static void assertDateTime(DateTimeFormat parser, String text,
            DateTimeConstraintException.Constraint constraint) {
        DateTimeConstraintException thrown = assertThrows(DateTimeConstraintException.class,
                () -> parser.readOffsetDateTime(text));
        assertEquals(constraint, thrown.constraint());
        assertEquals(Optional.of(constraint), Broken.of(out -> parser.write(out, dateTime(text))));
        assertFalse(parser.isValid(text));
        assertTrue(parser.tryReadOffsetDateTime(text).isEmpty());
    }

    /** A value read at UTC, its offset beyond what the host holds, is judged as its UTC time of day or instant. */
    @Test
    void aValueReadAtUtcIsJudgedLikeAnyOther() {
        TimeFormat beforeTwo = TimeFormat.builder().max(time("02:00:00Z")).build();
        assertEquals(time("01:30:00Z"), beforeTwo.readOffsetTime("21:30:00+20:00"));
        assertTime(beforeTwo, "22:30:00+20:00", TimeConstraintException.Constraint.MAX);
        TimeFormat afterOne = TimeFormat.builder().exclusiveMin(time("01:29:00Z")).build();
        assertTime(afterOne, "01:30:00-23:59", TimeConstraintException.Constraint.EXCLUSIVE_MIN);
        assertEquals(time("01:29:01Z"), afterOne.readOffsetTime("01:30:01-23:59"));
        TimeFormat tenths = TimeFormat.builder().fractionDigits(1).build();
        assertEquals(time("23:59:00.5Z"), tenths.readOffsetTime("18:00:00.500+18:01"));
        assertTime(tenths, "18:00:00.55+18:01", TimeConstraintException.Constraint.FRACTION_DIGITS);
        DateTimeFormat newYear =
                DateTimeFormat.builder().min(dateTime("2026-01-01T00:00:00Z")).fractionDigits(0).build();
        assertEquals(dateTime("2026-01-01T00:00:00Z"), newYear.readOffsetDateTime("2026-01-01T20:00:00+20:00"));
        assertDateTime(newYear, "2026-01-01T19:59:59+20:00", DateTimeConstraintException.Constraint.MIN);
        assertDateTime(newYear, "2026-01-01T20:00:00.5+20:00", DateTimeConstraintException.Constraint.FRACTION_DIGITS);
        DateTimeFormat beforeYearZero =
                DateTimeFormat.builder().exclusiveMax(dateTime("0000-01-01T00:00:00Z")).build();
        assertEquals(dateTime("0000-01-01T00:00:00+20:00"), beforeYearZero.readOffsetDateTime("0000-01-01T00:00:00+20:00"));
        String pastYear9999 = "9999-12-31T23:00:00-20:00";
        assertEquals(DateTimeConstraintException.Constraint.EXCLUSIVE_MAX, assertThrows(
                DateTimeConstraintException.class, () -> beforeYearZero.readOffsetDateTime(pastYear9999)).constraint());
        // Its value at UTC is of the year 10000, which a write cannot spell: the one value a read answers that its
        // write refuses, as the hub's choice-writing.date-time.6 asks of the same value.
        assertEquals(DateTimeTextException.Reason.YEAR, assertThrows(DateTimeTextException.class,
                () -> Broken.of(out -> beforeYearZero.write(out, dateTime(pastYear9999)))).reason());
        assertFalse(DateTimeFormat.STANDARD.isWritable(dateTime(pastYear9999)));
    }

    /** {@code fractionDigits} judges the value and not the digits written. */
    @Test
    void fractionDigitsJudgesTheValueNotTheSpelling() {
        TimeFormat tenths = TimeFormat.builder().fractionDigits(1).build();
        assertEquals(time("12:00:00.5Z"), tenths.readOffsetTime("12:00:00.500Z"));
        assertEquals(time("12:00:00Z"), tenths.readOffsetTime("12:00:00.000000000Z"));
        assertTime(tenths, "12:00:00.51Z", TimeConstraintException.Constraint.FRACTION_DIGITS);
        TimeFormat whole = TimeFormat.builder().fractionDigits(0).build();
        assertEquals(time("12:00:00Z"), whole.readOffsetTime("12:00:00.0Z"));
        assertTime(whole, "12:00:00.000000001Z", TimeConstraintException.Constraint.FRACTION_DIGITS);
        TimeFormat nanos = TimeFormat.builder().fractionDigits(9).build();
        assertEquals(time("12:00:00.123456789Z"), nanos.readOffsetTime("12:00:00.123456789Z"));
        DateTimeFormat millis = DateTimeFormat.builder().fractionDigits(3).build();
        assertEquals(dateTime("2026-01-01T00:00:00.1Z"), millis.readOffsetDateTime("2026-01-01T00:00:00.100000Z"));
        assertDateTime(millis, "2026-01-01T00:00:00.1234Z", DateTimeConstraintException.Constraint.FRACTION_DIGITS);
    }

    @Test
    void theFractionIsJudgedBeforeTheBounds() {
        TimeFormat times = TimeFormat.builder().min(time("12:00:00Z")).fractionDigits(1).build();
        assertTime(times, "10:00:00.25Z", TimeConstraintException.Constraint.FRACTION_DIGITS);
        assertTime(times, "10:00:00.2Z", TimeConstraintException.Constraint.MIN);
        DateTimeFormat dateTimes =
                DateTimeFormat.builder().max(dateTime("2000-01-01T00:00:00Z")).fractionDigits(0).build();
        assertDateTime(dateTimes, "2026-01-01T00:00:00.5Z", DateTimeConstraintException.Constraint.FRACTION_DIGITS);
    }

    @Test
    void aTextNotOfTheFormOrPastALimitIsRefusedSoWhateverTheOptions() {
        assertThrows(DateTimeSyntaxException.class, () -> DateFormat.builder().max(date("2000-01-01")).build()
                .readLocalDate("2026-02-30"));
        assertThrows(DateTimeLimitException.class, () -> TimeFormat.builder().fractionDigits(0).build()
                .readOffsetTime("12:00:00.1234567890Z"));
        assertThrows(DateTimeSyntaxException.class,
                () -> DateTimeFormat.builder().build().readOffsetDateTime("2026-01-01T23:59:60Z"));
    }

    @Test
    void theConstraintMessageNamesTheOptionAndItsBoundAndNotTheValue() {
        assertEquals("the date is before min 2026-01-01", assertThrows(DateConstraintException.class,
                () -> DateFormat.builder().min(date("2026-01-01")).build().readLocalDate("2025-12-31")).getMessage());
        assertEquals("the time is not a whole number of 10^-1 seconds, as fractionDigits 1 requires",
                assertThrows(TimeConstraintException.class, () -> TimeFormat.builder().fractionDigits(1).build()
                        .readOffsetTime("12:00:00.51Z")).getMessage());
        assertEquals("the date-time is not before exclusiveMax 2026-01-01T01:00+01:00", assertThrows(
                DateTimeConstraintException.class, () -> DateTimeFormat.builder().exclusiveMax(
                        dateTime("2026-01-01T01:00:00+01:00")).build().readOffsetDateTime("2026-01-01T00:00:00Z"))
                        .getMessage());
    }

    @Test
    void theBuilderRefusesBothFormsOfOneSide() {
        assertRefused("min 2026-01-01 and exclusiveMin 2025-01-01 are both set, and a lower bound is one or the "
                + "other", () -> DateFormat.builder().min(date("2026-01-01")).exclusiveMin(date("2025-01-01")).build());
        assertRefused("max 12:00Z and exclusiveMax 13:00Z are both set, and an upper bound is one or the other",
                () -> TimeFormat.builder().max(time("12:00:00Z")).exclusiveMax(time("13:00:00Z")).build());
        assertRefused("max 2026-01-01T00:00Z and exclusiveMax 2026-01-01T00:00Z are both set, and an upper bound is "
                + "one or the other", () -> DateTimeFormat.builder().max(dateTime("2026-01-01T00:00:00Z"))
                .exclusiveMax(dateTime("2026-01-01T00:00:00Z")).build());
    }

    @Test
    void theBuilderRefusesBoundsThatAdmitNothingInTheFormatsOrder() {
        assertRefused("min 2026-01-02 and max 2026-01-01 leave nothing between them: the lower is after the upper",
                () -> DateFormat.builder().min(date("2026-01-02")).max(date("2026-01-01")).build());
        assertRefused("exclusiveMin 2026-01-01 and max 2026-01-01 leave nothing between them: they are one value, "
                + "which an exclusive bound excludes",
                () -> DateFormat.builder().exclusiveMin(date("2026-01-01")).max(date("2026-01-01")).build());
        assertRefused("min 10:00+01:00 and exclusiveMax 09:00Z leave nothing between them: they are one value, "
                + "which an exclusive bound excludes",
                () -> TimeFormat.builder().min(time("10:00:00+01:00")).exclusiveMax(time("09:00:00Z")).build());
        assertRefused("min 22:00Z and max 02:00Z leave nothing between them: the lower is after the upper",
                () -> TimeFormat.builder().min(time("22:00:00Z")).max(time("02:00:00Z")).build());
        assertRefused("exclusiveMin 2026-01-01T01:00+01:00 and exclusiveMax 2026-01-01T00:00Z leave nothing between "
                + "them: they are one value, which an exclusive bound excludes", () -> DateTimeFormat.builder()
                .exclusiveMin(dateTime("2026-01-01T01:00:00+01:00")).exclusiveMax(dateTime("2026-01-01T00:00:00Z"))
                .build());
    }

    @Test
    void boundsAtOneValueBothInclusiveAdmitThatValueInAnySpelling() {
        TimeFormat noon = TimeFormat.builder().min(time("12:00:00Z")).max(time("13:00:00+01:00")).build();
        assertEquals(time("14:00:00+02:00"), noon.readOffsetTime("14:00:00+02:00"));
        assertTime(noon, "12:00:00.000000001Z", TimeConstraintException.Constraint.MAX);
        DateFormat one = DateFormat.builder().min(date("2026-01-01")).max(date("2026-01-01")).build();
        assertTrue(one.isValid("2026-01-01"));
        assertTrue(DateTimeFormat.builder().min(dateTime("2026-01-01T00:00:00Z")).max(dateTime("2026-01-01T00:00:00Z"))
                .build().isValid("2026-01-01T02:00:00+02:00"));
    }

    @Test
    void theBuilderRefusesFractionDigitsOutsideZeroToNine() {
        assertRefused("fractionDigits is 10, outside 0 to 9, the fractional-second digits of a nanosecond",
                () -> TimeFormat.builder().fractionDigits(10).build());
        assertRefused("fractionDigits is -1, outside 0 to 9, the fractional-second digits of a nanosecond",
                () -> DateTimeFormat.builder().fractionDigits(-1).build());
        assertEquals(OptionalLong.of(9), TimeFormat.builder().fractionDigits(9).build().fractionDigits());
        assertEquals(OptionalLong.of(0), DateTimeFormat.builder().fractionDigits(0).build().fractionDigits());
    }

    @Test
    void theBuilderRefusesANullBound() {
        assertEquals("min", assertThrows(NullPointerException.class, () -> DateFormat.builder().min(null)).getMessage());
        assertEquals("exclusiveMax", assertThrows(NullPointerException.class,
                () -> TimeFormat.builder().exclusiveMax(null)).getMessage());
        assertEquals("exclusiveMin", assertThrows(NullPointerException.class,
                () -> DateTimeFormat.builder().exclusiveMin(null)).getMessage());
        assertEquals("date", assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.isWritable((LocalDate) null))
                .getMessage());
    }

    @Test
    void theReadyMadeParsersFindNoViolation() {
        assertEquals(Optional.empty(), Broken.of(out -> DateFormat.STANDARD.write(out, date("0000-01-01"))));
        assertEquals(Optional.empty(), Broken.of(out -> TimeFormat.STANDARD.write(out, time("23:59:59Z"))));
        assertEquals(Optional.empty(),
                Broken.of(out -> DateTimeFormat.STANDARD.write(out, dateTime("0000-01-01T00:00:00+18:00"))));
    }

    private static void assertRefused(String message, Runnable build) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, build::run).getMessage());
    }
}
