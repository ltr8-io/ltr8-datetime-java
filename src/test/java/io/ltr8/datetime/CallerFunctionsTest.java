package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A caller's value and refusal functions, bound to a parser by its builder: what each is given, which read calls which,
 * that the throwing refusal is what {@code parse} throws by default, that octets read as the characters they hold, and
 * that a writer writes the text a read gives back the fields of, refusing before it writes anything.
 */
class CallerFunctionsTest {

    @Test
    void aDateIsGivenItsFields() {
        assertEquals("2026-1-31", Dates.parser().reading((y, m, d) -> y + "-" + m + "-" + d, DateRefusal.throwing())
                .build().parse("2026-01-31"));
        assertEquals("MONTH 5 the month at index 5 is outside 01 to 12 in 2026-13-01", Dates.parser().reading(
                (y, m, d) -> "", DateRefusal.of((text, from, to, reason, index) -> reason + " " + index + " "
                        + DateRefusal.detail(text, from, to, reason, index) + " in " + text,
                        DateRefusal.<String>throwing()::constraint)).build().parse("2026-13-01"));
    }

    @Test
    void aTimeIsGivenItsOffsetAsWrittenAndWhetherItIsUnknown() {
        TimeParser<String> fields = Times.parser().reading((h, m, s, n, offset, unknown) -> h + ":" + m + ":" + s + "."
                + n + " " + offset + (unknown ? " unknown" : ""), TimeRefusal.throwing()).build();
        assertEquals("23:59:59.999999999 86340", fields.parse("23:59:59.999999999+23:59"));
        assertEquals("12:0:0.0 0 unknown", fields.parse("12:00:00-00:00"));
        assertEquals("12:0:0.0 0", fields.parse("12:00:00+00:00"));
        assertEquals("12:0:0.500000000 -3600", fields.parse("12:00:00.5-01:00"));
    }

    @Test
    void anOffsetBeyondWhatJavaTimeHoldsIsTheSameInstantAtUtc() {
        assertEquals(OffsetDateTime.of(2026, 1, 31, 1, 30, 0, 0, ZoneOffset.UTC), DateTimes.parser()
                .reading(DateTimes::of, DateTimeRefusal.throwing()).build().parse("2026-01-31T21:30:00+20:00"));
        assertEquals(OffsetTime.of(1, 30, 0, 0, ZoneOffset.UTC), Times.of(21, 30, 0, 0, 72_000, false));
        assertEquals(DateTimes.parse("2026-01-31T21:30:00+20:00"),
                DateTimes.of(2026, 1, 31, 21, 30, 0, 0, 72_000, false));
        assertEquals(Times.parse("21:30:00+20:00"), Times.of(21, 30, 0, 0, 72_000, false));
    }

    @Test
    void aSpanIsGivenWhatItsValueHolds() {
        DurationParser<String> durations = Durations.parser().reading((seconds, nano) -> seconds + " " + nano,
                DurationRefusal.throwing()).build();
        assertEquals("-2 500000000", durations.parse("-PT1.5S"));
        assertEquals("-9223372037 145224193", durations.parse("-PT2562047H47M16.854775807S"));
        assertEquals("1 0", durations.parse("PT1S"));
        assertEquals(Integer.valueOf(-18), Periods.parser().reading(months -> months, PeriodRefusal.throwing()).build()
                .parse("-P1Y6M"));
        assertEquals(Period.of(1, 6, 0), Periods.of(18));
        assertEquals(Period.of(-1, -6, 0), Periods.of(-18));
    }

    @Test
    void theThrowingRefusalIsWhatParseThrows() {
        assertSame(DateRefusal.throwing(), DateRefusal.<LocalDate>throwing());
        DateParser<LocalDate> bound = Dates.parser().reading(LocalDate::of, DateRefusal.throwing()).build();
        for (String text : List.of("2026-02-30", "2026-01-31T", "x")) {
            DateTimeSyntaxException expected = assertThrows(DateTimeSyntaxException.class, () -> Dates.parse(text));
            DateTimeSyntaxException given = assertThrows(DateTimeSyntaxException.class, () -> bound.parse(text));
            assertEquals(expected.getMessage(), given.getMessage());
            assertEquals(expected.index(), given.index());
        }
        DateParser.Builder<LocalDate> fromTwentySix = Dates.parser().min(LocalDate.of(2026, 1, 1));
        DateConstraintException expected = assertThrows(DateConstraintException.class,
                () -> fromTwentySix.build().parse("2025-12-31"));
        DateConstraintException given = assertThrows(DateConstraintException.class,
                () -> fromTwentySix.reading((y, m, d) -> "", DateRefusal.of((text, from, to, reason, index) -> "syntax",
                        DateRefusal.<String>throwing()::constraint)).build().parse("2025-12-31"));
        assertEquals(expected.getMessage(), given.getMessage());
        assertEquals(expected.constraint(), given.constraint());
        PeriodParser.Builder<Period> fromAYear = Periods.parser().min(Period.ofYears(1));
        assertEquals(assertThrows(PeriodConstraintException.class, () -> fromAYear.build().parse("P11M")).getMessage(),
                assertThrows(PeriodConstraintException.class, () -> fromAYear.reading(months -> months,
                        PeriodRefusal.of((text, from, to, reason, index) -> -1, PeriodRefusal.<Integer>throwing()::length,
                                PeriodRefusal.<Integer>throwing()::constraint, PeriodRefusal.<Integer>throwing()::limit))
                        .build().parse("P11M")).getMessage());
    }

    @Test
    void aRefusalOfOctetsIsHandedTheirCharactersAndIndexesIntoTheArray() {
        byte[] octets = "at 10:15:61Z;".getBytes(StandardCharsets.US_ASCII);
        String answer = Times.parser().reading((h, m, s, n, o, u) -> "", TimeRefusal.of(
                (text, from, to, reason, index) -> text.subSequence(from, to) + " " + reason + " " + index,
                TimeRefusal.<String>throwing()::constraint, TimeRefusal.<String>throwing()::limit)).build()
                .parse(octets, 3, 12);
        assertEquals("10:15:61Z SECOND 9", answer);
        assertEquals(assertThrows(DateTimeSyntaxException.class, () -> Times.parse("at 10:15:61Z;", 3, 12))
                .getMessage(), assertThrows(DateTimeSyntaxException.class, () -> Times.parse(octets, 3, 12))
                .getMessage());
    }

    /**
     * A parser built {@code reading} two functions hands each what it reads, whole, over a range of a larger text and
     * over the octets of that range: the value function the fields, and the refusal the text, the range, the reason
     * or constraint and the index or fields, and the parser whose options refused.
     */
    @Test
    void theBoundFunctionsReceiveWhatEachInputHandsThem() {
        List<Object> parsers = new ArrayList<>();
        DateParser<String> dates = Dates.parser().min(LocalDate.of(2000, 1, 1)).reading(
                (year, month, day) -> year + "-" + month + "-" + day,
                DateRefusal.of((text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, parser, constraint, year, month, day) -> {
                            parsers.add(parser);
                            return told(text, from, to) + constraint + " " + year + "-" + month + "-" + day;
                        }))
                .build();
        everyWay("2026-01-31", at -> "2026-1-31", dates::parse, dates::parse, dates::parse);
        everyWay("2026-13-01", at -> "2026-13-01 " + at + " " + (at + 10) + " MONTH " + (at + 5), dates::parse,
                dates::parse, dates::parse);
        everyWay("1999-12-31", at -> "1999-12-31 " + at + " " + (at + 10) + " MIN 1999-12-31", dates::parse,
                dates::parse, dates::parse);

        TimeParser<String> times = Times.parser().fractionDigits(0).reading(
                (hour, minute, second, nano, offset, unknown) -> hour + ":" + minute + ":" + second + "." + nano + " "
                        + offset + " " + unknown,
                TimeRefusal.of((text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, parser, constraint, hour, minute, second, nano, offset, unknown) -> {
                            parsers.add(parser);
                            return told(text, from, to) + constraint + " " + hour + ":" + minute + ":" + second + "."
                                    + nano + " " + offset + " " + unknown;
                        },
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index))
                .build();
        everyWay("10:15:30-00:00", at -> "10:15:30.0 0 true", times::parse, times::parse, times::parse);
        everyWay("24:00:00Z", at -> "24:00:00Z " + at + " " + (at + 9) + " HOUR " + at, times::parse, times::parse,
                times::parse);
        everyWay("12:00:00.5+01:00", at -> "12:00:00.5+01:00 " + at + " " + (at + 16)
                + " FRACTION_DIGITS 12:0:0.500000000 3600 false", times::parse, times::parse, times::parse);
        everyWay("12:00:00.1234567890Z", at -> "12:00:00.1234567890Z " + at + " " + (at + 20) + " FRACTION_LENGTH 9 "
                + (at + 18), times::parse, times::parse, times::parse);

        DateTimeParser<String> dateTimes = DateTimes.parser().max(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                ZoneOffset.UTC)).reading(
                (year, month, day, hour, minute, second, nano, offset, unknown) -> year + "-" + month + "-" + day + "T"
                        + hour + ":" + minute + ":" + second + "." + nano + " " + offset + " " + unknown,
                DateTimeRefusal.of((text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, parser, constraint, year, month, day, hour, minute, second, nano, offset,
                                unknown) -> {
                            parsers.add(parser);
                            return told(text, from, to) + constraint + " " + year + "-" + month + "-" + day + "T"
                                    + hour + ":" + minute + " " + offset;
                        },
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index))
                .build();
        everyWay("1999-12-31T23:59:59.25+05:30", at -> "1999-12-31T23:59:59.250000000 19800 false", dateTimes::parse,
                dateTimes::parse, dateTimes::parse);
        everyWay("2026-01-01", at -> "2026-01-01 " + at + " " + (at + 10) + " END " + (at + 10), dateTimes::parse,
                dateTimes::parse, dateTimes::parse);
        everyWay("2026-01-01T00:00:00+05:30", at -> "2026-01-01T00:00:00+05:30 " + at + " " + (at + 25)
                + " MAX 2026-1-1T0:0 19800", dateTimes::parse, dateTimes::parse, dateTimes::parse);
        everyWay("1999-01-01T00:00:00.1234567890Z", at -> "1999-01-01T00:00:00.1234567890Z " + at + " " + (at + 31)
                + " FRACTION_LENGTH 9 " + (at + 29), dateTimes::parse, dateTimes::parse, dateTimes::parse);

        DurationParser<String> durations = Durations.parser().maxLength(12).multipleOf(Duration.ofMinutes(15))
                .reading((seconds, nano) -> seconds + " " + nano, DurationRefusal.of(
                        (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, constraint, bound) -> told(text, from, to) + constraint + " " + bound,
                        (text, from, to, parser, constraint, seconds, nano) -> {
                            parsers.add(parser);
                            return told(text, from, to) + constraint + " " + seconds + " " + nano;
                        },
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index))
                .build();
        everyWay("-PT1H15M", at -> "-4500 0", durations::parse, durations::parse, durations::parse);
        everyWay("P1M", at -> "P1M " + at + " " + (at + 3) + " COMPONENT " + (at + 2), durations::parse,
                durations::parse, durations::parse);
        everyWay("PT1234567890H", at -> "PT1234567890H " + at + " " + (at + 13) + " MAX_LENGTH 12", durations::parse,
                durations::parse, durations::parse);
        everyWay("PT10M", at -> "PT10M " + at + " " + (at + 5) + " MULTIPLE_OF 600 0", durations::parse,
                durations::parse, durations::parse);
        everyWay("-P106752D", at -> "-P106752D " + at + " " + (at + 9) + " MAGNITUDE 9223372036854775807 " + (at + 2),
                durations::parse, durations::parse, durations::parse);

        PeriodParser<String> periods = Periods.parser().minLength(3).multipleOf(Period.ofYears(1)).reading(
                months -> "months " + months, PeriodRefusal.of(
                        (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, constraint, bound) -> told(text, from, to) + constraint + " " + bound,
                        (text, from, to, parser, constraint, months) -> {
                            parsers.add(parser);
                            return told(text, from, to) + constraint + " " + months;
                        },
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index))
                .build();
        everyWay("-P2Y", at -> "months -24", periods::parse, periods::parse, periods::parse);
        everyWay("P1D", at -> "P1D " + at + " " + (at + 3) + " COMPONENT " + (at + 2), periods::parse,
                periods::parse, periods::parse);
        everyWay("P1", at -> "P1 " + at + " " + (at + 2) + " MIN_LENGTH 3", periods::parse, periods::parse,
                periods::parse);
        everyWay("P1Y6M", at -> "P1Y6M " + at + " " + (at + 5) + " MULTIPLE_OF 18", periods::parse, periods::parse,
                periods::parse);
        everyWay("P2147483648M", at -> "P2147483648M " + at + " " + (at + 12) + " MONTHS_RANGE 2147483647 "
                + (at + 1), periods::parse, periods::parse, periods::parse);

        List<Object> each = List.of(dates, times, dateTimes, durations, periods);
        assertEquals(5 * 4, parsers.size());
        for (int i = 0; i < parsers.size(); i++) {
            assertSame(each.get(i / 4), parsers.get(i));
        }
    }

    /** {@code text} read whole, over a range of a larger text and of its octets, each answering {@code expected}. */
    private static void everyWay(String text, IntFunction<Object> expected, Whole whole, Ranged ranged,
            Octets octets) {
        String buffer = "[" + text + "]";
        int to = 1 + text.length();
        byte[] bytes = buffer.getBytes(StandardCharsets.US_ASCII);
        assertEquals(expected.apply(0), whole.parse(text), text);
        assertEquals(expected.apply(1), ranged.parse(buffer, 1, to), text);
        assertEquals(expected.apply(1), octets.parse(bytes, 1, to), text);
        assertEquals(expected.apply(1), ranged.parse(CharBuffer.wrap(buffer), 1, to), text);
    }

    private interface Whole {
        Object parse(CharSequence text);
    }

    private interface Ranged {
        Object parse(CharSequence text, int from, int to);
    }

    private interface Octets {
        Object parse(byte[] text, int from, int to);
    }

    private static String told(CharSequence text, int from, int to) {
        return text.subSequence(from, to) + " " + from + " " + to + " ";
    }

    @Test
    void tryParseMakesItsValueWithTheBoundFunctionAndNeverCallsTheBoundRefusal() {
        DateParser<String> dates = Dates.parser().min(LocalDate.of(2000, 1, 1))
                .reading((year, month, day) -> "date " + year, dateNever()).build();
        assertEquals(Optional.of("date 2026"), dates.tryParse("2026-01-31"));
        assertEquals(Optional.of("date 2026"), dates.tryParse("[2026-01-31]", 1, 11));
        assertEquals(Optional.empty(), dates.tryParse("2026-13-01"));
        assertEquals(Optional.empty(), dates.tryParse("[1999-12-31]", 1, 11));

        TimeParser<String> times = Times.parser().fractionDigits(0)
                .reading((hour, minute, second, nano, offset, unknown) -> "time " + hour, timeNever()).build();
        assertEquals(Optional.of("time 10"), times.tryParse("10:15:30Z"));
        assertEquals(Optional.of("time 10"), times.tryParse("[10:15:30Z]", 1, 10));
        assertEquals(Optional.empty(), times.tryParse("24:00:00Z"));
        assertEquals(Optional.empty(), times.tryParse("10:15:30.5Z"));

        DateTimeParser<String> dateTimes = DateTimes.parser().fractionDigits(0)
                .reading((year, month, day, hour, minute, second, nano, offset, unknown) -> "date-time " + year,
                        dateTimeNever()).build();
        assertEquals(Optional.of("date-time 2026"), dateTimes.tryParse("2026-01-31T10:15:30Z"));
        assertEquals(Optional.of("date-time 2026"), dateTimes.tryParse("[2026-01-31T10:15:30Z]", 1, 21));
        assertEquals(Optional.empty(), dateTimes.tryParse("2026-01-31"));
        assertEquals(Optional.empty(), dateTimes.tryParse("2026-01-31T10:15:30.5Z"));

        DurationParser<String> durations = Durations.parser().maxLength(8).multipleOf(Duration.ofMinutes(15))
                .reading((seconds, nano) -> "duration " + seconds, durationNever())
                .build();
        assertEquals(Optional.of("duration 900"), durations.tryParse("PT15M"));
        assertEquals(Optional.of("duration 900"), durations.tryParse("[PT15M]", 1, 6));
        assertEquals(Optional.empty(), durations.tryParse("P1M"));
        assertEquals(Optional.empty(), durations.tryParse("PT10M"));
        assertEquals(Optional.empty(), durations.tryParse("PT000015M"));

        PeriodParser<String> periods = Periods.parser().minLength(3).multipleOf(Period.ofYears(1))
                .reading(months -> "period " + months, periodNever()).build();
        assertEquals(Optional.of("period 24"), periods.tryParse("P2Y"));
        assertEquals(Optional.of("period 24"), periods.tryParse("[P2Y]", 1, 4));
        assertEquals(Optional.empty(), periods.tryParse("P1D"));
        assertEquals(Optional.empty(), periods.tryParse("P1"));
        assertEquals(Optional.empty(), periods.tryParse("P18M"));
    }

    /** {@code isValid} and {@code violation} state what the options admit, and call neither function. */
    @Test
    void isValidAndViolationCallNeitherFunction() {
        byte[] octets = "[2026-01-31][1999-12-31]".getBytes(StandardCharsets.US_ASCII);
        DateParser<Object> dates = Dates.parser().min(LocalDate.of(2000, 1, 1))
                .reading((year, month, day) -> fail("value"), dateNever()).build();
        assertTrue(dates.isValid("2026-01-31"));
        assertTrue(dates.isValid("[2026-01-31]", 1, 11));
        assertTrue(dates.isValid(octets, 1, 11));
        assertFalse(dates.isValid("2026-13-01"));
        assertFalse(dates.isValid(octets, 13, 23));
        assertEquals(Optional.of(DateConstraintException.Constraint.MIN), dates.violation(LocalDate.of(1999, 1, 1)));

        TimeParser<Object> times = Times.parser().fractionDigits(0)
                .reading((hour, minute, second, nano, offset, unknown) -> fail("value"), timeNever()).build();
        assertTrue(times.isValid("10:15:30Z"));
        assertFalse(times.isValid("10:15:30.5Z"));
        assertFalse(times.isValid("24:00:00Z".getBytes(StandardCharsets.US_ASCII), 0, 9));
        assertEquals(Optional.empty(), times.violation(OffsetTime.of(10, 15, 30, 0, ZoneOffset.UTC)));

        DateTimeParser<Object> dateTimes = DateTimes.parser().fractionDigits(0)
                .reading((year, month, day, hour, minute, second, nano, offset, unknown) -> fail("value"),
                        dateTimeNever()).build();
        assertTrue(dateTimes.isValid("[2026-01-31T10:15:30Z]", 1, 21));
        assertFalse(dateTimes.isValid("2026-01-31T10:15:30.5Z"));
        assertFalse(dateTimes.isValid("2026-01-31"));

        DurationParser<Object> durations = Durations.parser().maxLength(8).multipleOf(Duration.ofMinutes(15))
                .reading((seconds, nano) -> fail("value"), durationNever()).build();
        assertTrue(durations.isValid("PT15M"));
        assertFalse(durations.isValid("PT10M"));
        assertFalse(durations.isValid("PT000015M"));
        assertFalse(durations.isValid("P1M".getBytes(StandardCharsets.US_ASCII), 0, 3));
        assertEquals(Optional.of(DurationConstraintException.Constraint.MULTIPLE_OF),
                durations.violation(Duration.ofMinutes(10)));

        PeriodParser<Object> periods = Periods.parser().minLength(3).multipleOf(Period.ofYears(1))
                .reading(months -> fail("value"), periodNever()).build();
        assertTrue(periods.isValid("P2Y"));
        assertFalse(periods.isValid("P1"));
        assertFalse(periods.isValid("P18M"));
        assertFalse(periods.isValid("P1D".getBytes(StandardCharsets.US_ASCII), 0, 3));
        assertEquals(Optional.empty(), periods.violation(Period.ofYears(3)));
    }

    /** A value function that returns null makes {@code parse} return null and {@code tryParse} empty. */
    @Test
    void aValueReturningNullIsNullToParseAndEmptyToTryParse() {
        DateParser<Object> dates = Dates.parser().reading((year, month, day) -> null, DateRefusal.throwing()).build();
        assertNull(dates.parse("2026-01-31"));
        assertEquals(Optional.empty(), dates.tryParse("2026-01-31"));
        TimeParser<Object> times = Times.parser().reading((hour, minute, second, nano, offset, unknown) -> null,
                TimeRefusal.throwing()).build();
        assertNull(times.parse("10:15:30Z"));
        assertEquals(Optional.empty(), times.tryParse("10:15:30Z"));
        DateTimeParser<Object> dateTimes = DateTimes.parser().reading(
                (year, month, day, hour, minute, second, nano, offset, unknown) -> null, DateTimeRefusal.throwing())
                .build();
        assertNull(dateTimes.parse("2026-01-31T10:15:30Z"));
        assertEquals(Optional.empty(), dateTimes.tryParse("2026-01-31T10:15:30Z"));
        DurationParser<Object> durations = Durations.parser().reading((seconds, nano) -> null,
                DurationRefusal.throwing()).build();
        assertNull(durations.parse("PT1H"));
        assertEquals(Optional.empty(), durations.tryParse("PT1H"));
        PeriodParser<Object> periods = Periods.parser().reading(months -> null, PeriodRefusal.throwing()).build();
        assertNull(periods.parse("P1Y"));
        assertEquals(Optional.empty(), periods.tryParse("P1Y"));
    }

    /** The README's validating parser: it agrees with {@code isValid}, and its refusal is told why and where. */
    @Test
    void aBooleanParserValidatesAndItsRefusalKeepsTheReasonAndIndex() {
        final class Why {
            Enum<?> code;
            int index = -1;
        }
        Why why = new Why();
        DateTimeParser<Boolean> valid = DateTimes.parser()
                .min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC))
                .reading((year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE,
                        DateTimeRefusal.of(
                                (text, from, to, reason, index) -> {
                                    why.code = reason;
                                    why.index = index;
                                    return Boolean.FALSE;
                                },
                                (text, from, to, parser, constraint, year, month, day, hour, minute, second, nano,
                                        offset, unknown) -> {
                                    why.code = constraint;
                                    return Boolean.FALSE;
                                },
                                (text, from, to, limit, bound, index) -> {
                                    why.code = limit;
                                    why.index = index;
                                    return Boolean.FALSE;
                                }))
                .build();
        assertSame(Boolean.TRUE, valid.parse("2026-01-31T10:15:30Z"));
        assertSame(Boolean.TRUE, valid.parse("[2026-01-31T10:15:30Z]", 1, 21));
        assertSame(Boolean.TRUE, valid.parse("2026-01-31T10:15:30Z".getBytes(StandardCharsets.US_ASCII), 0, 20));
        assertNull(why.code, "no refusal was called");

        assertSame(Boolean.FALSE, valid.parse("[2026-01-31T24:15:30Z]", 1, 21));
        assertEquals(DateTimeSyntaxException.Reason.HOUR + " 12", why.code + " " + why.index);
        assertSame(Boolean.FALSE, valid.parse("1999-12-31T23:59:59Z"));
        assertSame(DateTimeConstraintException.Constraint.MIN, why.code);
        assertSame(Boolean.FALSE, valid.parse("2026-01-31T10:15:30.1234567890Z"));
        assertEquals(DateTimeLimitException.Limit.FRACTION_LENGTH + " 29", why.code + " " + why.index);

        DateTimeParser<OffsetDateTime> plain = DateTimes.parser()
                .min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)).build();
        for (String text : List.of("2026-01-31T10:15:30Z", "2026-01-31T10:15:60Z", "2026-01-31", "1999-12-31T00:00:00Z",
                "2026-02-29T00:00:00Z", "")) {
            assertEquals(plain.isValid(text), valid.parse(text), text);
        }
    }

    @Test
    void readingLeavesTheBuilderItIsCalledOnAsItWas() {
        LocalDate first = LocalDate.of(2000, 1, 1);
        DateParser.Builder<LocalDate> dates = Dates.parser().min(first);
        DateParser<String> datesReading = dates.reading((year, month, day) -> "read", DateRefusal.throwing()).build();
        dates.min(LocalDate.of(2010, 1, 1));
        assertEquals(Optional.of(first), datesReading.min());
        assertEquals(Optional.of(LocalDate.of(2010, 1, 1)), dates.build().min());
        assertEquals("read", datesReading.parse("2005-01-01"));
        assertThrows(DateConstraintException.class, () -> dates.build().parse("2005-01-01"));

        TimeParser.Builder<OffsetTime> times = Times.parser().fractionDigits(3);
        TimeParser<String> timesReading = times.reading((hour, minute, second, nano, offset, unknown) -> "read",
                TimeRefusal.throwing()).build();
        times.fractionDigits(0);
        assertEquals(OptionalInt.of(3), timesReading.fractionDigits());
        assertEquals("read", timesReading.parse("10:15:30.5Z"));
        assertEquals(OptionalInt.of(0), times.build().fractionDigits());

        DateTimeParser.Builder<OffsetDateTime> dateTimes = DateTimes.parser().fractionDigits(3);
        DateTimeParser<String> dateTimesReading = dateTimes.reading(
                (year, month, day, hour, minute, second, nano, offset, unknown) -> "read", DateTimeRefusal.throwing())
                .build();
        dateTimes.fractionDigits(0);
        assertEquals(OptionalInt.of(3), dateTimesReading.fractionDigits());
        assertEquals(OptionalInt.of(0), dateTimes.build().fractionDigits());

        DurationParser.Builder<Duration> durations = Durations.parser().maxLength(8);
        DurationParser<String> durationsReading = durations.reading((seconds, nano) -> "read",
                DurationRefusal.throwing()).build();
        durations.maxLength(16);
        assertEquals(8, durationsReading.maxLength());
        assertEquals(16, durations.build().maxLength());
        assertThrows(DurationConstraintException.class, () -> durationsReading.parse("PT0000001H"));

        PeriodParser.Builder<Period> periods = Periods.parser().multipleOf(Period.ofYears(1));
        PeriodParser<String> periodsReading = periods.reading(months -> "read", PeriodRefusal.throwing()).build();
        periods.multipleOf(Period.ofMonths(6));
        assertEquals(Optional.of(Period.ofYears(1)), periodsReading.multipleOf());
        assertEquals(Optional.of(Period.ofMonths(6)), periods.build().multipleOf());
    }

    /** Every option given before {@code reading} is the new builder's, each read back from the parser built. */
    @Test
    void readingKeepsTheOptionsGivenBeforeIt() {
        LocalDate early = LocalDate.of(2000, 1, 1);
        LocalDate late = LocalDate.of(2030, 1, 1);
        for (DateParser.Builder<LocalDate> dates : List.of(Dates.parser().min(early).max(late),
                Dates.parser().exclusiveMin(early).exclusiveMax(late))) {
            DateParser<LocalDate> plain = dates.build();
            DateParser<String> reading = dates.reading((year, month, day) -> "", DateRefusal.throwing()).build();
            assertEquals(List.of(plain.min(), plain.exclusiveMin(), plain.max(), plain.exclusiveMax()),
                    List.of(reading.min(), reading.exclusiveMin(), reading.max(), reading.exclusiveMax()));
        }
        OffsetTime morning = OffsetTime.of(6, 0, 0, 0, ZoneOffset.UTC);
        OffsetTime evening = OffsetTime.of(18, 0, 0, 0, ZoneOffset.UTC);
        for (TimeParser.Builder<OffsetTime> times : List.of(Times.parser().min(morning).max(evening).fractionDigits(3),
                Times.parser().exclusiveMin(morning).exclusiveMax(evening))) {
            TimeParser<OffsetTime> plain = times.build();
            TimeParser<String> reading = times.reading((hour, minute, second, nano, offset, unknown) -> "",
                    TimeRefusal.throwing()).build();
            assertEquals(List.of(plain.min(), plain.exclusiveMin(), plain.max(), plain.exclusiveMax(),
                    plain.fractionDigits()), List.of(reading.min(), reading.exclusiveMin(), reading.max(),
                    reading.exclusiveMax(), reading.fractionDigits()));
        }
        OffsetDateTime first = OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime last = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        for (DateTimeParser.Builder<OffsetDateTime> dateTimes : List.of(
                DateTimes.parser().min(first).max(last).fractionDigits(3),
                DateTimes.parser().exclusiveMin(first).exclusiveMax(last))) {
            DateTimeParser<OffsetDateTime> plain = dateTimes.build();
            DateTimeParser<String> reading = dateTimes.reading(
                    (year, month, day, hour, minute, second, nano, offset, unknown) -> "", DateTimeRefusal.throwing())
                    .build();
            assertEquals(List.of(plain.min(), plain.exclusiveMin(), plain.max(), plain.exclusiveMax(),
                    plain.fractionDigits()), List.of(reading.min(), reading.exclusiveMin(), reading.max(),
                    reading.exclusiveMax(), reading.fractionDigits()));
        }
        Duration least = Duration.ofMinutes(15);
        Duration most = Duration.ofHours(8);
        for (DurationParser.Builder<Duration> durations : List.of(
                Durations.parser().minLength(3).maxLength(20).min(least).max(most).fractionDigits(3)
                        .multipleOf(least),
                Durations.parser().exclusiveMin(least).exclusiveMax(most))) {
            DurationParser<Duration> plain = durations.build();
            DurationParser<String> reading = durations.reading((seconds, nano) -> "", DurationRefusal.throwing())
                    .build();
            assertEquals(List.of(plain.minLength(), plain.maxLength(), plain.min(), plain.exclusiveMin(), plain.max(),
                    plain.exclusiveMax(), plain.fractionDigits(), plain.multipleOf()), List.of(reading.minLength(),
                    reading.maxLength(), reading.min(), reading.exclusiveMin(), reading.max(), reading.exclusiveMax(),
                    reading.fractionDigits(), reading.multipleOf()));
        }
        Period fewest = Period.ofMonths(6);
        Period longest = Period.ofYears(10);
        for (PeriodParser.Builder<Period> periods : List.of(
                Periods.parser().minLength(3).maxLength(20).min(fewest).max(longest).multipleOf(fewest),
                Periods.parser().exclusiveMin(fewest).exclusiveMax(longest))) {
            PeriodParser<Period> plain = periods.build();
            PeriodParser<String> reading = periods.reading(months -> "", PeriodRefusal.throwing()).build();
            assertEquals(List.of(plain.minLength(), plain.maxLength(), plain.min(), plain.exclusiveMin(), plain.max(),
                    plain.exclusiveMax(), plain.multipleOf()), List.of(reading.minLength(), reading.maxLength(),
                    reading.min(), reading.exclusiveMin(), reading.max(), reading.exclusiveMax(),
                    reading.multipleOf()));
        }
    }

    @Test
    void readingTakesNoNullFunction() {
        List<Executable> nullValues = List.of(
                () -> Dates.parser().reading(null, DateRefusal.throwing()),
                () -> Times.parser().reading(null, TimeRefusal.throwing()),
                () -> DateTimes.parser().reading(null, DateTimeRefusal.throwing()),
                () -> Durations.parser().reading(null, DurationRefusal.throwing()),
                () -> Periods.parser().reading(null, PeriodRefusal.throwing()));
        for (Executable each : nullValues) {
            assertEquals("value", assertThrows(NullPointerException.class, each).getMessage());
        }
        List<Executable> nullRefusals = List.of(
                () -> Dates.parser().reading(LocalDate::of, null),
                () -> Times.parser().reading(Times::of, null),
                () -> DateTimes.parser().reading(DateTimes::of, null),
                () -> Durations.parser().reading(Duration::ofSeconds, null),
                () -> Periods.parser().reading(Periods::of, null));
        for (Executable each : nullRefusals) {
            assertEquals("refusal", assertThrows(NullPointerException.class, each).getMessage());
        }
    }

    /** Every field of a parser is final, so a parser built is immutable whatever its builder does after. */
    @Test
    void aParserIsImmutableByConstruction() {
        for (Class<?> parser : List.of(DateParser.class, TimeParser.class, DateTimeParser.class, DurationParser.class,
                PeriodParser.class)) {
            for (Field field : parser.getDeclaredFields()) {
                assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            }
        }
    }

    /** A refusal for a parse that must not refuse through it: each method fails the test. */
    private static <T> DateRefusal<T> dateNever() {
        return DateRefusal.of((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, parser, constraint, year, month, day) -> fail("constraint"));
    }

    private static <T> TimeRefusal<T> timeNever() {
        return TimeRefusal.of((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, parser, constraint, hour, minute, second, nano, offset, unknown) -> fail("constraint"),
                (text, from, to, limit, bound, index) -> fail("limit"));
    }

    private static <T> DateTimeRefusal<T> dateTimeNever() {
        return DateTimeRefusal.of((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, parser, constraint, year, month, day, hour, minute, second, nano, offset, unknown) ->
                        fail("constraint"), (text, from, to, limit, bound, index) -> fail("limit"));
    }

    private static <T> DurationRefusal<T> durationNever() {
        return DurationRefusal.of((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, constraint, bound) -> fail("length"),
                (text, from, to, parser, constraint, seconds, nano) -> fail("constraint"),
                (text, from, to, limit, bound, index) -> fail("limit"));
    }

    private static <T> PeriodRefusal<T> periodNever() {
        return PeriodRefusal.of((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, constraint, bound) -> fail("length"),
                (text, from, to, parser, constraint, months) -> fail("constraint"),
                (text, from, to, limit, bound, index) -> fail("limit"));
    }

    @Test
    void aWriterWritesWhatAReadGivesTheFieldsOf() {
        byte[] destination = new byte[40];
        Arrays.fill(destination, (byte) '#');
        int end = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 250_000_000, -19_800, false, ZReading.RFC_9557,
                destination, 2);
        assertEquals("##2026-01-31T10:15:30.25-05:30#", new String(destination, 0, end + 1,
                StandardCharsets.US_ASCII));
        end = Times.writeText(12, 0, 0, 0, 0, true, ZReading.RFC_3339, destination, 0);
        assertEquals("12:00:00-00:00", new String(destination, 0, end, StandardCharsets.US_ASCII));
        assertEquals("12:0:0.0 0 true", Times.parser().reading((h, m, s, n, o, u) -> h + ":" + m + ":" + s + "." + n
                + " " + o + " " + u, TimeRefusal.throwing()).build().parse(destination, 0, end));
        end = Dates.writeText(2024, 2, 29, destination, 0);
        assertEquals("2024-02-29", new String(destination, 0, end, StandardCharsets.US_ASCII));
        end = Durations.writeText(-2, 500_000_000, destination, 0);
        assertEquals("-PT1.5S", new String(destination, 0, end, StandardCharsets.US_ASCII));
        end = Durations.writeText(-9_223_372_037L, 145_224_193, destination, 0);
        assertEquals(Durations.text(Durations.LONGEST_NEGATED), new String(destination, 0, end,
                StandardCharsets.US_ASCII));
        end = Periods.writeText(Integer.MIN_VALUE, destination, 0);
        assertEquals("-P178956970Y8M", new String(destination, 0, end, StandardCharsets.US_ASCII));
    }

    @Test
    void aWriterRefusesTooLittleRoomBeforeWritingAnything() {
        byte[] destination = new byte[30];
        Arrays.fill(destination, (byte) '#');
        byte[] untouched = destination.clone();
        assertThrows(IndexOutOfBoundsException.class, () -> Dates.writeText(2026, 1, 31, destination, 21));
        assertThrows(IndexOutOfBoundsException.class, () -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, 0, 0, false,
                ZReading.RFC_9557, destination, 11));
        assertThrows(IndexOutOfBoundsException.class, () -> Times.writeText(10, 15, 30, 1, 3600, false,
                ZReading.RFC_9557, destination, 10));
        assertThrows(IndexOutOfBoundsException.class, () -> Durations.writeText(1, 1, destination, 20));
        assertThrows(IndexOutOfBoundsException.class, () -> Durations.writeText(1, 0, destination, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> Periods.writeText(18, destination, 26));
        assertArrayEquals(untouched, destination);
        assertEquals(30, Times.writeText(10, 15, 30, 0, 0, false, ZReading.RFC_3339, destination, 21));
        assertEquals(30, Durations.writeText(1, 1, destination, 16));
    }

    /** Each writer's count of the room it needs is the length of what it writes: that much room is enough, and no less. */
    @Test
    void aWriterNeedsExactlyTheRoomItsTextTakes() {
        List<Writer> writers = new ArrayList<>(List.of((d, at) -> Dates.writeText(2026, 1, 31, d, at)));
        for (int nano : new int[] {0, 500_000_000, 250_000_000, 123_000_000, 100_010_000, 123_456_780, 1}) {
            for (ZReading z : ZReading.values()) {
                for (int offset : new int[] {0, 3600, -19_800, 86_340}) {
                    writers.add((d, at) -> Times.writeText(10, 15, 30, nano, offset, false, z, d, at));
                    writers.add((d, at) -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, nano, offset, false, z, d, at));
                }
                writers.add((d, at) -> Times.writeText(10, 15, 30, nano, 0, true, z, d, at));
                writers.add((d, at) -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, nano, 0, true, z, d, at));
            }
            for (long seconds : new long[] {0, 5, 59, 60, 600, 3600, 3605, 36_000, 91_815, 9_223_372_035L, -1, -2, -60,
                -61, -3600, -3601, -36_011, -9_223_372_036L}) {
                writers.add((d, at) -> Durations.writeText(seconds, nano, d, at));
            }
        }
        for (int months : new int[] {0, 1, 11, 12, 18, 119, 120, 131, -1, -12, -23, Integer.MAX_VALUE,
            Integer.MIN_VALUE}) {
            writers.add((d, at) -> Periods.writeText(months, d, at));
        }
        for (Writer writer : writers) {
            byte[] roomy = new byte[64];
            int length = writer.write(roomy, 0);
            String text = new String(roomy, 0, length, StandardCharsets.US_ASCII);
            byte[] exact = new byte[3 + length];
            assertEquals(3 + length, writer.write(exact, 3), text);
            assertEquals(text, new String(exact, 3, length, StandardCharsets.US_ASCII));
            byte[] shorter = new byte[3 + length - 1];
            assertThrows(IndexOutOfBoundsException.class, () -> writer.write(shorter, 3), text);
            assertArrayEquals(new byte[shorter.length], shorter, text);
        }
    }

    private interface Writer {
        int write(byte[] destination, int offset);
    }

    /** One field out of its range at a time, below and above, of each writer, which names it and writes nothing. */
    @Test
    void aWriterRefusesEachFieldOutOfItsRange() {
        int[][] dates = {{-1, 1, 1}, {10_000, 1, 1}, {2026, 0, 1}, {2026, 13, 1}, {2026, 1, 0}, {2026, 1, 32},
            {2026, 2, 29}, {2024, 2, 30}, {2026, 4, 31}};
        String[] dateMessages = {"year -1 is outside 0 to 9999", "year 10000 is outside 0 to 9999",
            "month 0 is outside 1 to 12", "month 13 is outside 1 to 12", "day 0 is outside 1 to 31",
            "day 32 is outside 1 to 31", "day 29 is outside 1 to 28", "day 30 is outside 1 to 29",
            "day 31 is outside 1 to 30"};
        for (int i = 0; i < dates.length; i++) {
            int[] f = dates[i];
            refuses(dateMessages[i], (d, at) -> Dates.writeText(f[0], f[1], f[2], d, at));
            refuses(dateMessages[i], (d, at) -> DateTimes.writeText(f[0], f[1], f[2], 10, 15, 30, 0, 0, false,
                    ZReading.RFC_9557, d, at));
        }
        int[][] times = {{-1, 0, 0, 0, 0}, {24, 0, 0, 0, 0}, {0, -1, 0, 0, 0}, {0, 60, 0, 0, 0}, {0, 0, -1, 0, 0},
            {0, 0, 60, 0, 0}, {0, 0, 0, -1, 0}, {0, 0, 0, 1_000_000_000, 0}, {0, 0, 0, 0, -86_400}, {0, 0, 0, 0, 86_400},
            {0, 0, 0, 0, -3601}};
        String[] timeMessages = {"hour -1 is outside 0 to 23", "hour 24 is outside 0 to 23",
            "minute -1 is outside 0 to 59", "minute 60 is outside 0 to 59", "second -1 is outside 0 to 59",
            "second 60 is outside 0 to 59", "nano -1 is outside 0 to 999999999",
            "nano 1000000000 is outside 0 to 999999999", "offsetSeconds -86400 is outside -86340 to 86340",
            "offsetSeconds 86400 is outside -86340 to 86340",
            "offsetSeconds -3601 is not a whole number of minutes, where the form's offset is hours and minutes"};
        for (int i = 0; i < times.length; i++) {
            int[] f = times[i];
            refuses(timeMessages[i], (d, at) -> Times.writeText(f[0], f[1], f[2], f[3], f[4], false,
                    ZReading.RFC_9557, d, at));
            refuses(timeMessages[i], (d, at) -> DateTimes.writeText(2026, 1, 31, f[0], f[1], f[2], f[3], f[4], false,
                    ZReading.RFC_9557, d, at));
        }
        String unknown = "unknownOffset is set with offsetSeconds 3600, where the unknown offset is 0";
        refuses(unknown, (d, at) -> Times.writeText(0, 0, 0, 0, 3600, true, ZReading.RFC_9557, d, at));
        refuses(unknown, (d, at) -> DateTimes.writeText(2026, 1, 31, 0, 0, 0, 0, 3600, true, ZReading.RFC_3339, d,
                at));
        refuses("nano -1 is outside 0 to 999999999", (d, at) -> Durations.writeText(0, -1, d, at));
        refuses("nano 1000000000 is outside 0 to 999999999", (d, at) -> Durations.writeText(0, 1_000_000_000, d, at));
        for (long[] f : new long[][] {{9_223_372_036L, 854_775_808}, {9_223_372_037L, 0}, {Long.MAX_VALUE, 0},
            {-9_223_372_037L, 145_224_192}, {-9_223_372_038L, 999_999_999}, {Long.MIN_VALUE, 0}}) {
            refuses("seconds " + f[0] + " and nano " + f[1] + " have a magnitude past 2^63 - 1 nanoseconds, which no "
                    + "duration read has", (d, at) -> Durations.writeText(f[0], (int) f[1], d, at));
        }
    }

    private static void refuses(String message, Writer writer) {
        byte[] destination = new byte[64];
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> writer.write(destination, 0))
                .getMessage());
        assertArrayEquals(new byte[64], destination, message);
    }

    @Test
    void theLongestDurationIsReadAndWritten() {
        byte[] destination = new byte[64];
        assertEquals(SpanLimitException.Limit.MAGNITUDE, assertThrows(SpanLimitException.class,
                () -> Durations.parse("PT9223372036.854775808S")).limit());
        assertEquals(Duration.ofSeconds(9_223_372_036L, 854_775_807), Durations.parse("PT9223372036.854775807S"));
        int end = Durations.writeText(9_223_372_036L, 854_775_807, destination, 0);
        assertEquals(Durations.text(Durations.LONGEST), new String(destination, 0, end, StandardCharsets.US_ASCII));
    }

    /** The refusal is told which bound, what it is and the range given. */
    @Test
    void aSpansRefusalIsToldOfALength() {
        DurationRefusal<String> told = DurationRefusal.of(
                (text, from, to, reason, index) -> text + " " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, bound) -> text + " " + from + " " + to + " " + constraint + " " + bound,
                DurationRefusal.<String>throwing()::constraint, DurationRefusal.<String>throwing()::limit);
        DurationParser<String> parser = Durations.parser().minLength(4).maxLength(5)
                .reading((seconds, nano) -> "", told).build();
        String text = "<PT1H30M>";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 1 8 MAX_LENGTH 5", parser.parse(text, 1, 8));
        assertEquals(text + " 1 4 MIN_LENGTH 4", parser.parse(text, 1, 4));
        assertEquals(text + " 1 6 END 6", parser.parse(octets, 1, 6));
        assertEquals(text + " 1 8 MAX_LENGTH 5", parser.parse(octets, 1, 8));
        assertEquals(text + " 1 4 MIN_LENGTH 4", parser.parse(octets, 1, 4));
        String longer = "P" + "0".repeat(63) + "D";
        assertEquals(longer + " 0 65 MAX_LENGTH 64", Durations.parser().reading((seconds, nano) -> "", told).build()
                .parse(longer));
        PeriodRefusal<Integer> bound = PeriodRefusal.of((of, from, to, reason, index) -> {
            throw new AssertionError(reason);
        }, (of, from, to, constraint, most) -> most, PeriodRefusal.<Integer>throwing()::constraint,
                PeriodRefusal.<Integer>throwing()::limit);
        assertEquals(64, Periods.parser().reading(months -> months, bound).build().parse(longer));
        PeriodParser<Integer> between = Periods.parser().minLength(4).maxLength(5).reading(months -> months, bound)
                .build();
        assertEquals(5, between.parse(octets, 1, 8));
        assertEquals(4, between.parse(octets, 1, 4));
        assertEquals(5, between.parse(text, 1, 8));
        assertEquals(4, between.parse(text, 1, 4));
    }

    /** Each kind reaches its own function, and none of the library's: no default throws in its place. */
    @Test
    void aRefusalMadeByOfAnswersEachKindByItsOwnFunction() {
        DateRefusal<String> date = DateRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, year, month, day) -> "constraint " + constraint + " " + year);
        assertEquals("syntax MONTH", Dates.parser().reading((y, m, d) -> "", date).build().parse("2026-13-01"));
        assertEquals("constraint MIN 1999", Dates.parser().min(LocalDate.of(2000, 1, 1)).reading((y, m, d) -> "", date)
                .build().parse("1999-12-31"));
        TimeRefusal<String> time = TimeRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, h, m, s, n, o, u) -> "constraint " + constraint + " " + h,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        assertEquals("syntax HOUR", Times.parser().reading((h, m, s, n, o, u) -> "", time).build()
                .parse("24:00:00Z"));
        assertEquals("constraint FRACTION_DIGITS 12", Times.parser().fractionDigits(0)
                .reading((h, m, s, n, o, u) -> "", time).build().parse("12:00:00.5Z"));
        assertEquals("limit FRACTION_LENGTH 9 18", Times.parser().reading((h, m, s, n, o, u) -> "", time).build()
                .parse("12:00:00.1234567890Z"));
        DateTimeRefusal<String> dateTime = DateTimeRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, y, mo, d, h, mi, s, n, o, u) -> "constraint " + constraint,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        assertEquals("syntax END", DateTimes.parser().reading((y, mo, d, h, mi, s, n, o, u) -> "", dateTime).build()
                .parse("2026-01-01"));
        assertEquals("constraint MAX", DateTimes.parser().max(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                ZoneOffset.UTC)).reading((y, mo, d, h, mi, s, n, o, u) -> "", dateTime).build()
                .parse("2026-01-01T00:00:00Z"));
        assertEquals("limit FRACTION_LENGTH 9 29", DateTimes.parser().reading((y, mo, d, h, mi, s, n, o, u) -> "",
                dateTime).build().parse("2026-01-01T00:00:00.1234567890Z"));
        DurationRefusal<String> duration = DurationRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, bound) -> "length " + constraint + " " + bound,
                (text, from, to, parser, constraint, seconds, nano) -> "constraint " + constraint + " " + seconds,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        DurationParser<String> quarters = Durations.parser().multipleOf(Duration.ofMinutes(15))
                .reading((seconds, nano) -> "", duration).build();
        assertEquals("syntax COMPONENT", quarters.parse("P1M"));
        assertEquals("length MAX_LENGTH 64", quarters.parse("PT" + "0".repeat(1_000) + "1H"));
        assertEquals("constraint MULTIPLE_OF 600", quarters.parse("PT10M"));
        assertEquals("limit FRACTION_LENGTH 9 13", quarters.parse("PT0.1234567890S"));
        assertEquals("limit MAGNITUDE 9223372036854775807 1", quarters.parse("P106752D"));
        PeriodRefusal<String> period = PeriodRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, bound) -> "length " + constraint + " " + bound,
                (text, from, to, parser, constraint, months) -> "constraint " + constraint + " " + months,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        PeriodParser<String> years = Periods.parser().multipleOf(Period.ofYears(1)).minLength(3)
                .reading(months -> "", period).build();
        assertEquals("syntax COMPONENT", years.parse("P1D"));
        assertEquals("length MIN_LENGTH 3", years.parse("P1"));
        assertEquals("length MAX_LENGTH 64", years.parse("P" + "0".repeat(1_000) + "1Y"));
        assertEquals("constraint MULTIPLE_OF 18", years.parse("P1Y6M"));
        assertEquals("limit MONTHS_RANGE -2147483648 2", years.parse("-P2147483649M"));
        assertThrows(NullPointerException.class, () -> DateRefusal.of(null, DateRefusal.throwing()::constraint));
        assertThrows(NullPointerException.class, () -> PeriodRefusal.of((text, from, to, reason, index) -> "",
                (text, from, to, constraint, bound) -> "", null, (text, from, to, limit, bound, index) -> ""));
        assertThrows(NullPointerException.class, () -> TimeRefusal.of((text, from, to, reason, index) -> "",
                TimeRefusal.<String>throwing()::constraint, null));
    }

    /** A refusal of lambdas that never throw never throws, for a text past every parser's bound on its length. */
    @Test
    void aRefusalMadeByOfNeverThrowsForALongText() {
        String longest = "PT" + "0".repeat(100_000) + "1H";
        byte[] octets = longest.getBytes(StandardCharsets.US_ASCII);
        DurationRefusal<Duration> none = DurationRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, bound) -> null, (text, from, to, parser, constraint, s, n) -> null,
                (text, from, to, limit, bound, index) -> null);
        PeriodRefusal<Period> nothing = PeriodRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, bound) -> null, (text, from, to, parser, constraint, months) -> null,
                (text, from, to, limit, bound, index) -> null);
        for (DurationParser.Builder<Duration> options : List.of(Durations.parser(), Durations.parser().maxLength(512))) {
            DurationParser<Duration> parser = options.reading(Duration::ofSeconds, none).build();
            assertNull(parser.parse(longest));
            assertNull(parser.parse(octets, 0, octets.length));
        }
        for (PeriodParser.Builder<Period> options : List.of(Periods.parser(), Periods.parser().maxLength(512))) {
            PeriodParser<Period> parser = options.reading(Periods::of, nothing).build();
            assertNull(parser.parse(longest));
            assertNull(parser.parse(octets, 0, octets.length));
        }
    }
}
