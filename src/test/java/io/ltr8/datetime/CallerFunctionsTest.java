package io.ltr8.datetime;

import static io.ltr8.datetime.Handed.handed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A caller's value function, given at the read, and a caller's refusal, given to the builder: what each is handed,
 * which read calls which, that the throwing refusal is what a read throws by default, that octets read as the
 * characters they hold, and that a writer writes the text a read gives back the fields of, refusing before it writes
 * anything. A refusal answers the exception to throw; {@link Handed} carries what a test's refusal is handed.
 */
class CallerFunctionsTest {

    @Test
    void aDateIsGivenItsFields() {
        assertEquals("2026-1-31", DateFormat.STANDARD.readValue("2026-01-31", (y, m, d) -> y + "-" + m + "-" + d));
        DateFormat told = DateFormat.builder().readRefusal(Handed.date((text, from, to, reason, index) -> reason + " "
                + index + " " + DateFormat.ReadRefusal.detail(text, from, to, reason, index) + " in " + text,
                (text, from, to, format, constraint, bound) -> fail())).build();
        assertEquals("MONTH 5 the month at index 5 is outside 01 to 12 in 2026-13-01",
                handed(() -> told.readValue("2026-13-01", (y, m, d) -> "")));
    }

    @Test
    void aTimeIsGivenItsOffsetAsWrittenAndWhetherItIsUnknown() {
        TimeValue<String> fields = (h, m, s, n, offset, unknown) -> h + ":" + m + ":" + s + "." + n + " " + offset
                + (unknown ? " unknown" : "");
        assertEquals("23:59:59.999999999 86340", TimeFormat.STANDARD.readValue("23:59:59.999999999+23:59", fields));
        assertEquals("12:0:0.0 0 unknown", TimeFormat.STANDARD.readValue("12:00:00-00:00", fields));
        assertEquals("12:0:0.0 0", TimeFormat.STANDARD.readValue("12:00:00+00:00", fields));
        assertEquals("12:0:0.500000000 -3600", TimeFormat.STANDARD.readValue("12:00:00.5-01:00", fields));
    }

    @Test
    void anOffsetBeyondWhatJavaTimeHoldsIsTheSameInstantAtUtc() {
        assertEquals(OffsetDateTime.of(2026, 1, 31, 1, 30, 0, 0, ZoneOffset.UTC), DateTimeFormat.STANDARD.readValue(
                "2026-01-31T21:30:00+20:00", DateTimes::of));
        assertEquals(OffsetTime.of(1, 30, 0, 0, ZoneOffset.UTC), Times.of(21, 30, 0, 0, 72_000, false));
        assertEquals(DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-31T21:30:00+20:00"),
                DateTimes.of(2026, 1, 31, 21, 30, 0, 0, 72_000, false));
        assertEquals(TimeFormat.STANDARD.readOffsetTime("21:30:00+20:00"), Times.of(21, 30, 0, 0, 72_000, false));
    }

    @Test
    void aSpanIsGivenWhatItsValueHolds() {
        DurationValue<String> fields = (seconds, nano) -> seconds + " " + nano;
        assertEquals("-2 500000000", DurationFormat.STANDARD.readValue("-PT1.5S", fields));
        assertEquals("-9223372037 145224193", DurationFormat.STANDARD.readValue("-PT2562047H47M16.854775807S", fields));
        assertEquals("1 0", DurationFormat.STANDARD.readValue("PT1S", fields));
        assertEquals(Integer.valueOf(-18), PeriodFormat.STANDARD.<Integer>readValue("-P1Y6M", months -> months));
        assertEquals(Period.of(1, 6, 0), Periods.of(18));
        assertEquals(Period.of(-1, -6, 0), Periods.of(-18));
    }

    @Test
    void theThrowingRefusalIsWhatAReadThrows() {
        DateFormat given = DateFormat.builder().readRefusal(DateFormat.ReadRefusal.throwing()).build();
        for (String text : List.of("2026-02-30", "2026-01-31T", "x")) {
            DateTimeSyntaxException expected = assertThrows(DateTimeSyntaxException.class,
                    () -> DateFormat.STANDARD.readLocalDate(text));
            DateTimeSyntaxException thrown = assertThrows(DateTimeSyntaxException.class,
                    () -> given.readValue(text, LocalDate::of));
            assertEquals(expected.getMessage(), thrown.getMessage());
            assertEquals(expected.index(), thrown.index());
        }
        DateFormat.Builder fromTwentySix = DateFormat.builder().min(LocalDate.of(2026, 1, 1));
        DateConstraintException expected = assertThrows(DateConstraintException.class,
                () -> fromTwentySix.build().readLocalDate("2025-12-31"));
        DateFormat delegating = fromTwentySix.readRefusal(new DateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, DateFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return new IllegalStateException("syntax");
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, DateFormat format,
                    DateConstraintException.Constraint constraint, LocalDate bound) {
                return DateFormat.ReadRefusal.throwing().bound(text, from, to, format, constraint, bound);
            }
        }).build();
        DateConstraintException thrown = assertThrows(DateConstraintException.class,
                () -> delegating.readValue("2025-12-31", (y, m, d) -> ""));
        assertEquals(expected.getMessage(), thrown.getMessage());
        assertEquals(expected.constraint(), thrown.constraint());
        assertEquals("syntax", assertThrows(IllegalStateException.class, () -> delegating.readLocalDate("x"))
                .getMessage());
    }

    @Test
    void aRefusalOfOctetsIsHandedTheirCharactersAndIndexesIntoTheArray() {
        byte[] octets = "at 10:15:61Z;".getBytes(StandardCharsets.US_ASCII);
        TimeFormat format = TimeFormat.builder().readRefusal(Handed.time(
                (text, from, to, reason, index) -> text.subSequence(from, to) + " " + reason + " " + index,
                (text, from, to, f, constraint, bound) -> fail(), (text, from, to, f, bound) -> fail(),
                (text, from, to, limit, b, i) -> fail())).build();
        assertEquals("10:15:61Z SECOND 9", handed(() -> format.readOffsetTime(octets, 3, 12)));
        assertEquals(assertThrows(DateTimeSyntaxException.class,
                () -> TimeFormat.STANDARD.readOffsetTime("at 10:15:61Z;", 3, 12))
                .getMessage(), assertThrows(
                DateTimeSyntaxException.class, () -> TimeFormat.STANDARD.readOffsetTime(octets, 3, 12))
                .getMessage());
    }

    /**
     * A format hands each function what it reads, whole, over a range of a larger text and over the octets of that
     * range: the value function given at the read the fields, and the refusal the text, the range, the reason or
     * constraint and the index or the bound broken, and the format whose options refused.
     */
    @Test
    void theFunctionsReceiveWhatEachInputHandsThem() {
        List<Object> formats = new ArrayList<>();
        DateFormat dates = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).readRefusal(Handed.date(
                (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                (text, from, to, format, constraint, bound) -> {
                    formats.add(format);
                    return told(text, from, to) + constraint + " " + bound;
                })).build();
        DateValue<String> date = (year, month, day) -> year + "-" + month + "-" + day;
        everyWay("2026-01-31", at -> "2026-1-31", t -> dates.readValue(t, date),
                (t, f, e) -> dates.readValue(t, f, e, date), (t, f, e) -> dates.readValue(t, f, e, date));
        everyWay("2026-13-01", at -> "2026-13-01 " + at + " " + (at + 10) + " MONTH " + (at + 5),
                t -> dates.readValue(t, date), (t, f, e) -> dates.readValue(t, f, e, date),
                (t, f, e) -> dates.readValue(t, f, e, date));
        everyWay("1999-12-31", at -> "1999-12-31 " + at + " " + (at + 10) + " MIN 2000-01-01",
                t -> dates.readValue(t, date), (t, f, e) -> dates.readValue(t, f, e, date),
                (t, f, e) -> dates.readValue(t, f, e, date));

        TimeFormat times = TimeFormat.builder().fractionDigits(0).readRefusal(Handed.time(
                (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                (text, from, to, format, constraint, bound) -> fail("constraint"),
                (text, from, to, format, bound) -> {
                    formats.add(format);
                    return told(text, from, to) + "FRACTION_DIGITS " + bound;
                },
                (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " " + index))
                .build();
        TimeValue<String> time = (hour, minute, second, nano, offset, unknown) -> hour + ":" + minute + ":" + second
                + "." + nano + " " + offset + " " + unknown;
        Whole timeWhole = t -> times.readValue(t, time);
        Ranged timeRanged = (t, f, e) -> times.readValue(t, f, e, time);
        Octets timeOctets = (t, f, e) -> times.readValue(t, f, e, time);
        everyWay("10:15:30-00:00", at -> "10:15:30.0 0 true", timeWhole, timeRanged, timeOctets);
        everyWay("24:00:00Z", at -> "24:00:00Z " + at + " " + (at + 9) + " HOUR " + at, timeWhole, timeRanged,
                timeOctets);
        everyWay("12:00:00.5+01:00", at -> "12:00:00.5+01:00 " + at + " " + (at + 16)
                + " FRACTION_DIGITS 0", timeWhole, timeRanged, timeOctets);
        everyWay("12:00:00.1234567890Z", at -> "12:00:00.1234567890Z " + at + " " + (at + 20) + " FRACTION_LENGTH 9 "
                + (at + 18), timeWhole, timeRanged, timeOctets);

        DateTimeFormat dateTimes = DateTimeFormat.builder().max(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                ZoneOffset.UTC)).readRefusal(Handed.dateTime(
                        (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, format, constraint, bound) -> {
                            formats.add(format);
                            return told(text, from, to) + constraint + " " + bound;
                        },
                        (text, from, to, format, bound) -> fail("fractionDigits"),
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index)).build();
        DateTimeValue<String> dateTime = (year, month, day, hour, minute, second, nano, offset, unknown) -> year + "-"
                + month + "-" + day + "T" + hour + ":" + minute + ":" + second + "." + nano + " " + offset + " "
                + unknown;
        Whole dateTimeWhole = t -> dateTimes.readValue(t, dateTime);
        Ranged dateTimeRanged = (t, f, e) -> dateTimes.readValue(t, f, e, dateTime);
        Octets dateTimeOctets = (t, f, e) -> dateTimes.readValue(t, f, e, dateTime);
        everyWay("1999-12-31T23:59:59.25+05:30", at -> "1999-12-31T23:59:59.250000000 19800 false", dateTimeWhole,
                dateTimeRanged, dateTimeOctets);
        everyWay("2026-01-01", at -> "2026-01-01 " + at + " " + (at + 10) + " END " + (at + 10), dateTimeWhole,
                dateTimeRanged, dateTimeOctets);
        everyWay("2026-01-01T00:00:00+05:30", at -> "2026-01-01T00:00:00+05:30 " + at + " " + (at + 25)
                + " MAX 2000-01-01T00:00Z", dateTimeWhole, dateTimeRanged, dateTimeOctets);
        everyWay("1999-01-01T00:00:00.1234567890Z", at -> "1999-01-01T00:00:00.1234567890Z " + at + " " + (at + 31)
                + " FRACTION_LENGTH 9 " + (at + 29), dateTimeWhole, dateTimeRanged, dateTimeOctets);

        DurationFormat durations = DurationFormat.builder().maxLength(12).multipleOf(Duration.ofMinutes(15))
                .readRefusal(Handed.duration(
                        (text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, constraint, count, bound) -> told(text, from, to) + constraint + " " + count
                                + " " + bound,
                        (text, from, to, format, constraint, bound) -> {
                            formats.add(format);
                            return told(text, from, to) + constraint + " " + bound;
                        },
                        (text, from, to, format, bound) -> fail("fractionDigits"),
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index)).build();
        DurationValue<String> duration = (seconds, nano) -> seconds + " " + nano;
        Whole durationWhole = t -> durations.readValue(t, duration);
        Ranged durationRanged = (t, f, e) -> durations.readValue(t, f, e, duration);
        Octets durationOctets = (t, f, e) -> durations.readValue(t, f, e, duration);
        everyWay("-PT1H15M", at -> "-4500 0", durationWhole, durationRanged, durationOctets);
        everyWay("P1M", at -> "P1M " + at + " " + (at + 3) + " COMPONENT " + (at + 2), durationWhole, durationRanged,
                durationOctets);
        everyWay("PT1234567890H", at -> "PT1234567890H " + at + " " + (at + 13) + " MAX_LENGTH 13 12", durationWhole,
                durationRanged, durationOctets);
        everyWay("PT10M", at -> "PT10M " + at + " " + (at + 5) + " MULTIPLE_OF PT15M", durationWhole, durationRanged,
                durationOctets);
        everyWay("-P106752D", at -> "-P106752D " + at + " " + (at + 9) + " MAGNITUDE 9223372036854775807 " + (at + 2),
                durationWhole, durationRanged, durationOctets);

        PeriodFormat periods = PeriodFormat.builder().minLength(3).multipleOf(Period.ofYears(1)).readRefusal(
                Handed.period((text, from, to, reason, index) -> told(text, from, to) + reason + " " + index,
                        (text, from, to, constraint, count, bound) -> told(text, from, to) + constraint + " " + count
                                + " " + bound,
                        (text, from, to, format, constraint, bound) -> {
                            formats.add(format);
                            return told(text, from, to) + constraint + " " + bound;
                        },
                        (text, from, to, limit, bound, index) -> told(text, from, to) + limit + " " + bound + " "
                                + index)).build();
        PeriodValue<String> period = months -> "months " + months;
        Whole periodWhole = t -> periods.readValue(t, period);
        Ranged periodRanged = (t, f, e) -> periods.readValue(t, f, e, period);
        Octets periodOctets = (t, f, e) -> periods.readValue(t, f, e, period);
        everyWay("-P2Y", at -> "months -24", periodWhole, periodRanged, periodOctets);
        everyWay("P1D", at -> "P1D " + at + " " + (at + 3) + " COMPONENT " + (at + 2), periodWhole, periodRanged,
                periodOctets);
        everyWay("P1", at -> "P1 " + at + " " + (at + 2) + " MIN_LENGTH 2 3", periodWhole, periodRanged, periodOctets);
        everyWay("P1Y6M", at -> "P1Y6M " + at + " " + (at + 5) + " MULTIPLE_OF P1Y", periodWhole, periodRanged,
                periodOctets);
        everyWay("P2147483648M", at -> "P2147483648M " + at + " " + (at + 12) + " MONTHS_RANGE 2147483647 "
                + (at + 1), periodWhole, periodRanged, periodOctets);

        List<Object> each = List.of(dates, times, dateTimes, durations, periods);
        assertEquals(5 * 4, formats.size());
        for (int i = 0; i < formats.size(); i++) {
            assertSame(each.get(i / 4), formats.get(i));
        }
    }

    /** {@code text} read whole, over a range of a larger text and of its octets, each answering {@code expected}. */
    private static void everyWay(String text, IntFunction<Object> expected, Whole whole, Ranged ranged,
            Octets octets) {
        String buffer = "[" + text + "]";
        int to = 1 + text.length();
        byte[] bytes = buffer.getBytes(StandardCharsets.US_ASCII);
        assertEquals(expected.apply(0), handed(() -> whole.read(text)), text);
        assertEquals(expected.apply(1), handed(() -> ranged.read(buffer, 1, to)), text);
        assertEquals(expected.apply(1), handed(() -> octets.read(bytes, 1, to)), text);
        assertEquals(expected.apply(1), handed(() -> ranged.read(CharBuffer.wrap(buffer), 1, to)), text);
    }

    private interface Whole {
        Object read(CharSequence text);
    }

    private interface Ranged {
        Object read(CharSequence text, int from, int to);
    }

    private interface Octets {
        Object read(byte[] text, int from, int to);
    }

    private static String told(CharSequence text, int from, int to) {
        return text.subSequence(from, to) + " " + from + " " + to + " ";
    }

    @Test
    void tryReadValueMakesItsValueWithTheFunctionAndNeverCallsTheRefusal() {
        DateFormat dates = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).readRefusal(dateNever()).build();
        DateValue<String> date = (year, month, day) -> "date " + year;
        assertEquals(Optional.of("date 2026"), dates.tryReadValue("2026-01-31", date));
        assertEquals(Optional.of("date 2026"), dates.tryReadValue("[2026-01-31]", 1, 11, date));
        assertEquals(Optional.empty(), dates.tryReadValue("2026-13-01", date));
        assertEquals(Optional.empty(), dates.tryReadValue("[1999-12-31]", 1, 11, date));

        TimeFormat times = TimeFormat.builder().fractionDigits(0).readRefusal(timeNever()).build();
        TimeValue<String> time = (hour, minute, second, nano, offset, unknown) -> "time " + hour;
        assertEquals(Optional.of("time 10"), times.tryReadValue("10:15:30Z", time));
        assertEquals(Optional.of("time 10"), times.tryReadValue("[10:15:30Z]", 1, 10, time));
        assertEquals(Optional.empty(), times.tryReadValue("24:00:00Z", time));
        assertEquals(Optional.empty(), times.tryReadValue("10:15:30.5Z", time));

        DateTimeFormat dateTimes = DateTimeFormat.builder().fractionDigits(0).readRefusal(dateTimeNever()).build();
        DateTimeValue<String> dateTime = (year, month, day, hour, minute, second, nano, offset, unknown) ->
                "date-time " + year;
        assertEquals(Optional.of("date-time 2026"), dateTimes.tryReadValue("2026-01-31T10:15:30Z", dateTime));
        assertEquals(Optional.of("date-time 2026"), dateTimes.tryReadValue("[2026-01-31T10:15:30Z]", 1, 21,
                dateTime));
        assertEquals(Optional.empty(), dateTimes.tryReadValue("2026-01-31", dateTime));
        assertEquals(Optional.empty(), dateTimes.tryReadValue("2026-01-31T10:15:30.5Z", dateTime));

        DurationFormat durations = DurationFormat.builder().maxLength(8).multipleOf(Duration.ofMinutes(15))
                .readRefusal(durationNever()).build();
        DurationValue<String> duration = (seconds, nano) -> "duration " + seconds;
        assertEquals(Optional.of("duration 900"), durations.tryReadValue("PT15M", duration));
        assertEquals(Optional.of("duration 900"), durations.tryReadValue("[PT15M]", 1, 6, duration));
        assertEquals(Optional.empty(), durations.tryReadValue("P1M", duration));
        assertEquals(Optional.empty(), durations.tryReadValue("PT10M", duration));
        assertEquals(Optional.empty(), durations.tryReadValue("PT000015M", duration));

        PeriodFormat periods = PeriodFormat.builder().minLength(3).multipleOf(Period.ofYears(1))
                .readRefusal(periodNever()).build();
        PeriodValue<String> period = months -> "period " + months;
        assertEquals(Optional.of("period 24"), periods.tryReadValue("P2Y", period));
        assertEquals(Optional.of("period 24"), periods.tryReadValue("[P2Y]", 1, 4, period));
        assertEquals(Optional.empty(), periods.tryReadValue("P1D", period));
        assertEquals(Optional.empty(), periods.tryReadValue("P1", period));
        assertEquals(Optional.empty(), periods.tryReadValue("P18M", period));
    }

    /** A refusal of {@code type} that fails the test where any of its methods is called. */
    private static <T> T never(Class<T> type) {
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> {
                    throw new AssertionError(type.getSimpleName() + "." + method.getName() + " was called");
                }));
    }

    /** {@code isValid} and {@code isWritable} state what the options admit, and call neither refusal. */
    @Test
    void isValidAndIsWritableCallNeitherRefusal() {
        byte[] octets = "[2026-01-31][1999-12-31]".getBytes(StandardCharsets.US_ASCII);
        DateFormat dates = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).readRefusal(dateNever())
                .writeRefusal(never(DateFormat.WriteRefusal.class)).build();
        assertTrue(dates.isValid("2026-01-31"));
        assertTrue(dates.isValid("[2026-01-31]", 1, 11));
        assertTrue(dates.isValid(octets, 1, 11));
        assertFalse(dates.isValid("2026-13-01"));
        assertFalse(dates.isValid(octets, 13, 23));
        assertFalse(dates.isWritable(LocalDate.of(1999, 1, 1)));
        assertFalse(dates.isWritable(10_000, 1, 1));
        assertTrue(dates.isWritable(2026, 1, 31));

        TimeFormat times = TimeFormat.builder().fractionDigits(0).readRefusal(timeNever())
                .writeRefusal(never(TimeFormat.WriteRefusal.class)).build();
        assertTrue(times.isValid("10:15:30Z"));
        assertFalse(times.isValid("10:15:30.5Z"));
        assertFalse(times.isValid("24:00:00Z".getBytes(StandardCharsets.US_ASCII), 0, 9));
        assertTrue(times.isWritable(OffsetTime.of(10, 15, 30, 0, ZoneOffset.UTC)));
        assertFalse(times.isWritable(OffsetTime.of(10, 15, 30, 0, ZoneOffset.ofTotalSeconds(3_630))));
        assertFalse(times.isWritable(10, 15, 30, 5, 0, false));

        DateTimeFormat dateTimes = DateTimeFormat.builder().fractionDigits(0).readRefusal(dateTimeNever())
                .writeRefusal(never(DateTimeFormat.WriteRefusal.class)).build();
        assertTrue(dateTimes.isValid("[2026-01-31T10:15:30Z]", 1, 21));
        assertFalse(dateTimes.isValid("2026-01-31T10:15:30.5Z"));
        assertFalse(dateTimes.isValid("2026-01-31"));
        assertFalse(dateTimes.isWritable(OffsetDateTime.of(2026, 1, 31, 10, 0, 0, 5, ZoneOffset.UTC)));
        assertFalse(dateTimes.isWritable(OffsetDateTime.of(10_000, 1, 1, 0, 0, 0, 0, ZoneOffset.ofHours(1))));

        DurationFormat durations = DurationFormat.builder().maxLength(8).multipleOf(Duration.ofMinutes(15))
                .readRefusal(durationNever()).writeRefusal(never(DurationFormat.WriteRefusal.class)).build();
        assertTrue(durations.isValid("PT15M"));
        assertFalse(durations.isValid("PT10M"));
        assertFalse(durations.isValid("PT000015M"));
        assertFalse(durations.isValid("P1M".getBytes(StandardCharsets.US_ASCII), 0, 3));
        assertFalse(durations.isWritable(Duration.ofMinutes(10)));
        assertFalse(durations.isWritable(Duration.ofSeconds(Long.MAX_VALUE)));
        assertFalse(durations.isWritable(Duration.ofSeconds(1)));

        PeriodFormat periods = PeriodFormat.builder().minLength(3).multipleOf(Period.ofYears(1))
                .readRefusal(periodNever()).writeRefusal(never(PeriodFormat.WriteRefusal.class)).build();
        assertTrue(periods.isValid("P2Y"));
        assertFalse(periods.isValid("P1"));
        assertFalse(periods.isValid("P18M"));
        assertFalse(periods.isValid("P1D".getBytes(StandardCharsets.US_ASCII), 0, 3));
        assertTrue(periods.isWritable(Period.ofYears(3)));
        assertFalse(periods.isWritable(Period.ofDays(1)));
        assertFalse(periods.isWritable(Period.ofYears(Integer.MAX_VALUE)));
        assertFalse(periods.isWritable(1));
        EpochSecondsFormat counts = EpochSecondsFormat.builder().maxDigits(2).minLength(2)
                .writeRefusal(never(EpochSecondsFormat.WriteRefusal.class)).build();
        assertTrue(counts.isWritable(12));
        assertFalse(counts.isWritable(7));
        assertFalse(counts.isWritable(123));
        assertFalse(counts.isWritable(Instant.ofEpochSecond(12, 1)));
    }

    /** A value function's null is a {@code NullPointerException} to {@code readValue} and {@code tryReadValue}. */
    @Test
    void aValueFunctionsNullIsANullPointerExceptionToReadValueAndTryReadValue() {
        byte[] date = octets("2026-01-31");
        byte[] time = octets("10:15:30Z");
        byte[] dateTime = octets("2026-01-31T10:15:30Z");
        byte[] duration = octets("PT1H");
        byte[] period = octets("P1Y");
        byte[] seconds = octets("7");
        List<Executable> reads = List.of(
                () -> DateFormat.STANDARD.readValue("2026-01-31", (year, month, day) -> null),
                () -> DateFormat.STANDARD.tryReadValue("2026-01-31", (year, month, day) -> null),
                () -> DateFormat.STANDARD.readValue(date, 0, date.length, (year, month, day) -> null),
                () -> DateFormat.STANDARD.tryReadValue(date, 0, date.length, (year, month, day) -> null),
                () -> TimeFormat.STANDARD.readValue("10:15:30Z", (hour, minute, second, nano, offset, unknown) -> null),
                () -> TimeFormat.STANDARD.tryReadValue("10:15:30Z",
                        (hour, minute, second, nano, offset, unknown) -> null),
                () -> TimeFormat.STANDARD.readValue(time, 0, time.length,
                        (hour, minute, second, nano, offset, unknown) -> null),
                () -> TimeFormat.STANDARD.tryReadValue(time, 0, time.length,
                        (hour, minute, second, nano, offset, unknown) -> null),
                () -> DateTimeFormat.STANDARD.readValue("2026-01-31T10:15:30Z",
                        (year, month, day, hour, minute, second, nano, offset, unknown) -> null),
                () -> DateTimeFormat.STANDARD.tryReadValue("2026-01-31T10:15:30Z",
                        (year, month, day, hour, minute, second, nano, offset, unknown) -> null),
                () -> DateTimeFormat.STANDARD.readValue(dateTime, 0, dateTime.length,
                        (year, month, day, hour, minute, second, nano, offset, unknown) -> null),
                () -> DateTimeFormat.STANDARD.tryReadValue(dateTime, 0, dateTime.length,
                        (year, month, day, hour, minute, second, nano, offset, unknown) -> null),
                () -> DurationFormat.STANDARD.readValue("PT1H", (s, nano) -> null),
                () -> DurationFormat.STANDARD.tryReadValue("PT1H", (s, nano) -> null),
                () -> DurationFormat.STANDARD.readValue(duration, 0, duration.length, (s, nano) -> null),
                () -> DurationFormat.STANDARD.tryReadValue(duration, 0, duration.length, (s, nano) -> null),
                () -> PeriodFormat.STANDARD.readValue("P1Y", months -> null),
                () -> PeriodFormat.STANDARD.tryReadValue("P1Y", months -> null),
                () -> PeriodFormat.STANDARD.readValue(period, 0, period.length, months -> null),
                () -> PeriodFormat.STANDARD.tryReadValue(period, 0, period.length, months -> null),
                () -> EpochSecondsFormat.STANDARD.readValue("7", s -> null),
                () -> EpochSecondsFormat.STANDARD.tryReadValue("7", s -> null),
                () -> EpochSecondsFormat.STANDARD.readValue(seconds, 0, seconds.length, s -> null),
                () -> EpochSecondsFormat.STANDARD.tryReadValue(seconds, 0, seconds.length, s -> null));
        for (Executable read : reads) {
            assertEquals("the value function answered null", assertThrows(NullPointerException.class, read)
                    .getMessage());
        }
        String refused = "a refused text is empty, and the value function is not called";
        assertEquals(Optional.empty(), DateFormat.STANDARD.tryReadValue("2026-02-30", (year, month, day) -> null),
                refused);
        assertEquals(Optional.empty(), TimeFormat.STANDARD.tryReadValue("25:15:30Z",
                (hour, minute, second, nano, offset, unknown) -> null), refused);
        assertEquals(Optional.empty(), DateTimeFormat.STANDARD.tryReadValue("2026-02-30T10:15:30Z",
                (year, month, day, hour, minute, second, nano, offset, unknown) -> null), refused);
        assertEquals(Optional.empty(), DurationFormat.STANDARD.tryReadValue("PT", (s, nano) -> null), refused);
        assertEquals(Optional.empty(), PeriodFormat.STANDARD.tryReadValue("P1D", months -> null), refused);
        assertEquals(Optional.empty(), EpochSecondsFormat.STANDARD.tryReadValue("7x", s -> null), refused);
    }

    private static byte[] octets(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** A builder changed after it built a format leaves that format as it was. */
    @Test
    void aBuilderChangedAfterItBuildsLeavesTheFormatAsItWas() {
        LocalDate first = LocalDate.of(2000, 1, 1);
        DateFormat.Builder dates = DateFormat.builder().min(first);
        DateFormat built = dates.build();
        dates.min(LocalDate.of(2010, 1, 1)).readRefusal(dateNever());
        assertEquals(Optional.of(first), built.min());
        assertEquals(LocalDate.of(2005, 1, 1), built.readLocalDate("2005-01-01"));
        assertEquals(Optional.of(LocalDate.of(2010, 1, 1)), dates.build().min());

        DurationFormat.Builder durations = DurationFormat.builder().maxLength(8);
        DurationFormat durationsBuilt = durations.build();
        durations.maxLength(16);
        assertEquals(8L, durationsBuilt.maxLength());
        assertEquals(16L, durations.build().maxLength());
        assertThrows(DurationConstraintException.class, () -> durationsBuilt.readDuration("PT0000001H"));
    }

    @Test
    void noReadOrBuilderTakesANullFunction() {
        List<Executable> nullValues = List.of(
                () -> DateFormat.STANDARD.readValue("2026-01-31", null),
                () -> TimeFormat.STANDARD.readValue("10:15:30Z", null),
                () -> DateTimeFormat.STANDARD.readValue("2026-01-31T10:15:30Z", null),
                () -> DurationFormat.STANDARD.readValue("PT1H", null),
                () -> PeriodFormat.STANDARD.readValue("P1Y", null),
                () -> EpochSecondsFormat.STANDARD.readValue("1", null),
                () -> DateFormat.STANDARD.tryReadValue("2026-01-31", null),
                () -> PeriodFormat.STANDARD.tryReadValue("x", null));
        for (Executable each : nullValues) {
            assertEquals("value", assertThrows(NullPointerException.class, each).getMessage());
        }
        List<Executable> nullRefusals = List.of(
                () -> DateFormat.builder().readRefusal(null),
                () -> TimeFormat.builder().writeRefusal(null),
                () -> DateTimeFormat.builder().readRefusal(null),
                () -> DurationFormat.builder().writeRefusal(null),
                () -> PeriodFormat.builder().readRefusal(null),
                () -> EpochSecondsFormat.builder().writeRefusal(null));
        for (Executable each : nullRefusals) {
            assertEquals("refusal", assertThrows(NullPointerException.class, each).getMessage());
        }
    }

    /** Every field of a format is final, so a format built is immutable whatever its builder does after. */
    @Test
    void aFormatIsImmutableByConstruction() {
        for (Class<?> format : List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class, DurationFormat.class,
                PeriodFormat.class, EpochSecondsFormat.class)) {
            for (Field field : format.getDeclaredFields()) {
                assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
            }
        }
    }

    /** A refusal for a read that must not refuse through it: each method fails the test. */
    private static DateFormat.ReadRefusal dateNever() {
        return Handed.date((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, format, constraint, bound) -> fail("constraint"));
    }

    private static TimeFormat.ReadRefusal timeNever() {
        return Handed.time((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, format, constraint, bound) -> fail("constraint"),
                (text, from, to, format, bound) -> fail("fractionDigits"), (text, from, to, limit, bound, index) ->
                        fail("limit"));
    }

    private static DateTimeFormat.ReadRefusal dateTimeNever() {
        return Handed.dateTime((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, format, constraint, bound) -> fail("constraint"),
                (text, from, to, format, bound) -> fail("fractionDigits"), (text, from, to, limit, bound, index) ->
                        fail("limit"));
    }

    private static DurationFormat.ReadRefusal durationNever() {
        return Handed.duration((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, constraint, count, bound) -> fail("length"),
                (text, from, to, format, constraint, bound) -> fail("constraint"),
                (text, from, to, format, bound) -> fail("fractionDigits"), (text, from, to, limit, bound, index) ->
                        fail("limit"));
    }

    private static PeriodFormat.ReadRefusal periodNever() {
        return Handed.period((text, from, to, reason, index) -> fail("syntax"),
                (text, from, to, constraint, count, bound) -> fail("length"),
                (text, from, to, format, constraint, bound) -> fail("constraint"),
                (text, from, to, limit, bound, index) -> fail("limit"));
    }

    @Test
    void aWriterWritesWhatAReadGivesTheFieldsOf() {
        byte[] destination = new byte[40];
        Arrays.fill(destination, (byte) '#');
        int end = DateTimeFormat.STANDARD.write(destination, 2, 2026, 1, 31, 10, 15, 30, 250_000_000, -19_800, false);
        assertEquals("##2026-01-31T10:15:30.25-05:30#", new String(destination, 0, end + 1,
                StandardCharsets.US_ASCII));
        end = Written.times(ZReading.RFC_3339).write(destination, 0, 12, 0, 0, 0, 0, true);
        assertEquals("12:00:00-00:00", new String(destination, 0, end, StandardCharsets.US_ASCII));
        assertEquals("12:0:0.0 0 true", TimeFormat.STANDARD.readValue(destination, 0, end, (h, m, s, n, o, u) -> h + ":"
                + m + ":" + s + "." + n + " " + o + " " + u));
        end = DateFormat.STANDARD.write(destination, 0, 2024, 2, 29);
        assertEquals("2024-02-29", new String(destination, 0, end, StandardCharsets.US_ASCII));
        end = DurationFormat.STANDARD.write(destination, 0, -2, 500_000_000);
        assertEquals("-PT1.5S", new String(destination, 0, end, StandardCharsets.US_ASCII));
        end = DurationFormat.STANDARD.write(destination, 0, -9_223_372_037L, 145_224_193);
        assertEquals(Written.duration(SpanText.LONGEST_NEGATED), new String(destination, 0, end,
                StandardCharsets.US_ASCII));
        end = PeriodFormat.STANDARD.write(destination, 0, Integer.MIN_VALUE);
        assertEquals("-P178956970Y8M", new String(destination, 0, end, StandardCharsets.US_ASCII));
    }

    @Test
    void aWriterRefusesTooLittleRoomBeforeWritingAnything() {
        byte[] destination = new byte[30];
        Arrays.fill(destination, (byte) '#');
        byte[] untouched = destination.clone();
        assertThrows(IndexOutOfBoundsException.class, () -> DateFormat.STANDARD.write(destination, 21, 2026, 1, 31));
        assertThrows(IndexOutOfBoundsException.class, () -> DateTimeFormat.STANDARD.write(
                destination, 11, 2026, 1, 31, 10, 15, 30, 0, 0, false));
        assertThrows(IndexOutOfBoundsException.class, () -> TimeFormat.STANDARD.write(
                destination, 10, 10, 15, 30, 1, 3600, false));
        assertThrows(IndexOutOfBoundsException.class, () -> DurationFormat.STANDARD.write(destination, 20, 1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> DurationFormat.STANDARD.write(destination, -1, 1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> PeriodFormat.STANDARD.write(destination, 26, 18));
        assertArrayEquals(untouched, destination);
        assertEquals(30, Written.times(ZReading.RFC_3339).write(destination, 21, 10, 15, 30, 0, 0, false));
        assertEquals(30, DurationFormat.STANDARD.write(destination, 16, 1, 1));
    }

    /** Each writer's count of the room it needs is the length of what it writes: that much room is enough, and no less. */
    @Test
    void aWriterNeedsExactlyTheRoomItsTextTakes() {
        List<Writer> writers = new ArrayList<>(List.of((d, at) -> DateFormat.STANDARD.write(d, at, 2026, 1, 31)));
        for (int nano : new int[] {0, 500_000_000, 250_000_000, 123_000_000, 100_010_000, 123_456_780, 1}) {
            for (ZReading z : ZReading.values()) {
                for (int offset : new int[] {0, 3600, -19_800, 86_340}) {
                    writers.add((d, at) -> Written.times(z).write(d, at, 10, 15, 30, nano, offset, false));
                    writers.add((d, at) -> Written.dateTimes(z).write(
                            d, at, 2026, 1, 31, 10, 15, 30, nano, offset, false));
                }
                writers.add((d, at) -> Written.times(z).write(d, at, 10, 15, 30, nano, 0, true));
                writers.add((d, at) -> Written.dateTimes(z).write(d, at, 2026, 1, 31, 10, 15, 30, nano, 0, true));
            }
            for (long seconds : new long[] {0, 5, 59, 60, 600, 3600, 3605, 36_000, 91_815, 9_223_372_035L, -1, -2, -60,
                -61, -3600, -3601, -36_011, -9_223_372_036L}) {
                writers.add((d, at) -> DurationFormat.STANDARD.write(d, at, seconds, nano));
            }
        }
        for (int months : new int[] {0, 1, 11, 12, 18, 119, 120, 131, -1, -12, -23, Integer.MAX_VALUE,
            Integer.MIN_VALUE}) {
            writers.add((d, at) -> PeriodFormat.STANDARD.write(d, at, months));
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

    /**
     * One field out of its range at a time, below and above, of each writer, which names it and writes nothing; a year
     * the form cannot spell and an offset's seconds are the write refusal's, as a value's are.
     */
    @Test
    void aWriterRefusesEachFieldOutOfItsRange() {
        for (int year : new int[] {-1, 10_000}) {
            unwritable(DateTimeTextException.Reason.YEAR, (d, at) -> DateFormat.STANDARD.write(d, at, year, 1, 1));
            unwritable(DateTimeTextException.Reason.YEAR,
                    (d, at) -> DateTimeFormat.STANDARD.write(d, at, year, 1, 1, 10, 15, 30, 0, 0, false));
        }
        unwritable(DateTimeTextException.Reason.OFFSET_SECONDS,
                (d, at) -> TimeFormat.STANDARD.write(d, at, 0, 0, 0, 0, -3601, false));
        unwritable(DateTimeTextException.Reason.OFFSET_SECONDS,
                (d, at) -> DateTimeFormat.STANDARD.write(d, at, 2026, 1, 31, 0, 0, 0, 0, -3601, false));
        int[][] dates = {{2026, 0, 1}, {2026, 13, 1}, {2026, 1, 0}, {2026, 1, 32},
            {2026, 2, 29}, {2024, 2, 30}, {2026, 4, 31}};
        String[] dateMessages = {"month 0 is outside 1 to 12", "month 13 is outside 1 to 12",
                "day 0 is outside 1 to 31",
            "day 32 is outside 1 to 31", "day 29 is outside 1 to 28", "day 30 is outside 1 to 29",
            "day 31 is outside 1 to 30"};
        for (int i = 0; i < dates.length; i++) {
            int[] f = dates[i];
            refuses(dateMessages[i], (d, at) -> DateFormat.STANDARD.write(d, at, f[0], f[1], f[2]));
            refuses(dateMessages[i], (d, at) -> DateTimeFormat.STANDARD.write(
                    d, at, f[0], f[1], f[2], 10, 15, 30, 0, 0, false));
        }
        int[][] times = {{-1, 0, 0, 0, 0}, {24, 0, 0, 0, 0}, {0, -1, 0, 0, 0}, {0, 60, 0, 0, 0}, {0, 0, -1, 0, 0},
            {0, 0, 60, 0, 0}, {0, 0, 0, -1, 0}, {0, 0, 0, 1_000_000_000, 0}, {0, 0, 0, 0, -86_400},
            {0, 0, 0, 0, 86_400}};
        String[] timeMessages = {"hour -1 is outside 0 to 23", "hour 24 is outside 0 to 23",
            "minute -1 is outside 0 to 59", "minute 60 is outside 0 to 59", "second -1 is outside 0 to 59",
            "second 60 is outside 0 to 59", "nano -1 is outside 0 to 999999999",
            "nano 1000000000 is outside 0 to 999999999", "offsetSeconds -86400 is outside -86340 to 86340",
            "offsetSeconds 86400 is outside -86340 to 86340"};
        for (int i = 0; i < times.length; i++) {
            int[] f = times[i];
            refuses(timeMessages[i], (d, at) -> TimeFormat.STANDARD.write(d, at, f[0], f[1], f[2], f[3], f[4], false));
            refuses(timeMessages[i], (d, at) -> DateTimeFormat.STANDARD.write(
                    d, at, 2026, 1, 31, f[0], f[1], f[2], f[3], f[4], false));
        }
        String unknown = "unknownOffset is set with offsetSeconds 3600, where the unknown offset is 0";
        refuses(unknown, (d, at) -> TimeFormat.STANDARD.write(d, at, 0, 0, 0, 0, 3600, true));
        refuses(unknown, (d, at) -> Written.dateTimes(ZReading.RFC_3339).write(d, at, 2026, 1, 31, 0, 0, 0, 0, 3600,
                true));
        refuses("nano -1 is outside 0 to 999999999", (d, at) -> DurationFormat.STANDARD.write(d, at, 0, -1));
        refuses("nano 1000000000 is outside 0 to 999999999", (d, at) -> DurationFormat.STANDARD.write(
                d, at, 0, 1_000_000_000));
        for (long[] f : new long[][] {{9_223_372_036L, 854_775_808}, {9_223_372_037L, 0}, {Long.MAX_VALUE, 0},
            {-9_223_372_037L, 145_224_192}, {-9_223_372_038L, 999_999_999}, {Long.MIN_VALUE, 0}}) {
            byte[] destination = new byte[64];
            assertEquals(SpanTextException.Reason.MAGNITUDE, assertThrows(SpanTextException.class,
                    () -> DurationFormat.STANDARD.write(destination, 0, f[0], (int) f[1])).reason());
            assertArrayEquals(new byte[64], destination);
        }
    }

    /** A year the form cannot spell, or an offset's seconds, is the write refusal's to answer, as a value's is. */
    private static void unwritable(DateTimeTextException.Reason reason, Writer writer) {
        byte[] destination = new byte[64];
        assertEquals(reason, assertThrows(DateTimeTextException.class, () -> writer.write(destination, 0)).reason());
        assertArrayEquals(new byte[64], destination, reason::name);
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
                () -> DurationFormat.STANDARD.readDuration("PT9223372036.854775808S")).limit());
        assertEquals(Duration.ofSeconds(9_223_372_036L, 854_775_807), DurationFormat.STANDARD.readDuration(
                "PT9223372036.854775807S"));
        int end = DurationFormat.STANDARD.write(destination, 0, 9_223_372_036L, 854_775_807);
        assertEquals(Written.duration(SpanText.LONGEST), new String(destination, 0, end, StandardCharsets.US_ASCII));
    }

    /** The refusal is told which bound, the text's length in code points, the bound and the range given. */
    @Test
    void aSpansRefusalIsToldOfALength() {
        DurationFormat.ReadRefusal told = Handed.duration(
                (text, from, to, reason, index) -> text + " " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, count, bound) -> text + " " + from + " " + to + " " + constraint + " "
                        + count + " " + bound,
                (text, from, to, format, constraint, bound) -> fail(), (text, from, to, format, bound) -> fail(),
                (text, from, to, limit, bound, index) -> fail());
        DurationFormat format = DurationFormat.builder().minLength(4).maxLength(5).readRefusal(told).build();
        String text = "<PT1H30M>";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 1 8 MAX_LENGTH 7 5", handed(() -> format.readDuration(text, 1, 8)));
        assertEquals(text + " 1 4 MIN_LENGTH 3 4", handed(() -> format.readDuration(text, 1, 4)));
        assertEquals(text + " 1 6 END 6", handed(() -> format.readDuration(octets, 1, 6)));
        assertEquals(text + " 1 8 MAX_LENGTH 7 5", handed(() -> format.readDuration(octets, 1, 8)));
        assertEquals(text + " 1 4 MIN_LENGTH 3 4", handed(() -> format.readDuration(octets, 1, 4)));
        String longer = "P" + "0".repeat(63) + "D";
        DurationFormat byDefault = DurationFormat.builder().readRefusal(told).build();
        assertEquals(longer + " 0 65 MAX_LENGTH 65 64", handed(() -> byDefault.readDuration(longer)));
        PeriodFormat.ReadRefusal bound = Handed.period((of, from, to, reason, index) -> {
            throw new AssertionError(reason);
        }, (of, from, to, constraint, count, most) -> count + " " + most, (of, from, to, f, constraint, b) -> fail(),
                (of, from, to, limit, most, index) -> fail());
        assertEquals("65 64", handed(() -> PeriodFormat.builder().readRefusal(bound).build().readPeriod(longer)));
        PeriodFormat between = PeriodFormat.builder().minLength(4).maxLength(5).readRefusal(bound).build();
        assertEquals("7 5", handed(() -> between.readPeriod(octets, 1, 8)));
        assertEquals("3 4", handed(() -> between.readPeriod(octets, 1, 4)));
        assertEquals("7 5", handed(() -> between.readPeriod(text, 1, 8)));
        assertEquals("3 4", handed(() -> between.readPeriod(text, 1, 4)));
    }

    /** Each kind reaches its own method of the refusal, and none of the library's: no default throws in its place. */
    @Test
    void eachKindOfRefusalReachesItsOwnMethod() {
        DateFormat.ReadRefusal date = Handed.date((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, format, constraint, bound) -> "constraint " + constraint + " " + bound);
        assertEquals("syntax MONTH", handed(() -> DateFormat.builder().readRefusal(date).build()
                .readLocalDate("2026-13-01")));
        assertEquals("constraint MIN 2000-01-01", handed(() -> DateFormat.builder().min(LocalDate.of(2000, 1, 1))
                .readRefusal(date).build().readLocalDate("1999-12-31")));
        TimeFormat.ReadRefusal time = Handed.time((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, format, constraint, bound) -> "constraint " + constraint + " " + bound,
                (text, from, to, format, bound) -> "fractionDigits " + bound,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        assertEquals("syntax HOUR", handed(() -> TimeFormat.builder().readRefusal(time).build()
                .readOffsetTime("24:00:00Z")));
        assertEquals("fractionDigits 0", handed(() -> TimeFormat.builder().fractionDigits(0)
                .readRefusal(time).build().readOffsetTime("12:00:00.5Z")));
        assertEquals("limit FRACTION_LENGTH 9 18", handed(() -> TimeFormat.builder().readRefusal(time).build()
                .readOffsetTime("12:00:00.1234567890Z")));
        DateTimeFormat.ReadRefusal dateTime = Handed.dateTime((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, format, constraint, bound) -> "constraint " + constraint + " " + bound,
                (text, from, to, format, bound) -> "fractionDigits " + bound,
                (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index);
        assertEquals("syntax END", handed(() -> DateTimeFormat.builder().readRefusal(dateTime).build()
                .readOffsetDateTime("2026-01-01")));
        assertEquals("constraint MAX 2000-01-01T00:00Z", handed(() -> DateTimeFormat.builder()
                .max(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)).readRefusal(dateTime).build()
                .readOffsetDateTime("2026-01-01T00:00:00Z")));
        assertEquals("limit FRACTION_LENGTH 9 29", handed(() -> DateTimeFormat.builder().readRefusal(dateTime).build()
                .readOffsetDateTime("2026-01-01T00:00:00.1234567890Z")));
        DurationFormat quarters = DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).readRefusal(
                Handed.duration((text, from, to, reason, index) -> "syntax " + reason,
                        (text, from, to, constraint, count, bound) -> "length " + constraint + " " + count + " "
                                + bound,
                        (text, from, to, format, constraint, bound) -> "constraint " + constraint + " " + bound,
                        (text, from, to, format, bound) -> "fractionDigits " + bound,
                        (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index))
                .build();
        assertEquals("syntax COMPONENT", handed(() -> quarters.readDuration("P1M")));
        assertEquals("length MAX_LENGTH 1004 64", handed(() -> quarters.readDuration("PT" + "0".repeat(1_000)
                + "1H")));
        assertEquals("constraint MULTIPLE_OF PT15M", handed(() -> quarters.readDuration("PT10M")));
        assertEquals("limit FRACTION_LENGTH 9 13", handed(() -> quarters.readDuration("PT0.1234567890S")));
        assertEquals("limit MAGNITUDE 9223372036854775807 1", handed(() -> quarters.readDuration("P106752D")));
        PeriodFormat years = PeriodFormat.builder().multipleOf(Period.ofYears(1)).minLength(3).readRefusal(
                Handed.period((text, from, to, reason, index) -> "syntax " + reason,
                        (text, from, to, constraint, count, bound) -> "length " + constraint + " " + count + " "
                                + bound,
                        (text, from, to, format, constraint, bound) -> "constraint " + constraint + " " + bound,
                        (text, from, to, limit, bound, index) -> "limit " + limit + " " + bound + " " + index))
                .build();
        assertEquals("syntax COMPONENT", handed(() -> years.readPeriod("P1D")));
        assertEquals("length MIN_LENGTH 2 3", handed(() -> years.readPeriod("P1")));
        assertEquals("length MAX_LENGTH 1003 64", handed(() -> years.readPeriod("P" + "0".repeat(1_000) + "1Y")));
        assertEquals("constraint MULTIPLE_OF P1Y", handed(() -> years.readPeriod("P1Y6M")));
        assertEquals("limit MONTHS_RANGE -2147483648 2", handed(() -> years.readPeriod("-P2147483649M")));
    }

    /** A caller's refusal is handed a text past every format's bound on its length whole, and nothing else throws. */
    @Test
    void aCallersRefusalIsHandedALongTextAndNothingElseThrows() {
        String longest = "PT" + "0".repeat(100_000) + "1H";
        byte[] octets = longest.getBytes(StandardCharsets.US_ASCII);
        DurationFormat.ReadRefusal none = Handed.duration((text, from, to, reason, index) -> null,
                (text, from, to, constraint, count, bound) -> count, (text, from, to, format, constraint, b) -> null,
                (text, from, to, format, bound) -> null, (text, from, to, limit, bound, index) -> null);
        PeriodFormat.ReadRefusal nothing = Handed.period((text, from, to, reason, index) -> null,
                (text, from, to, constraint, count, bound) -> count, (text, from, to, format, constraint, b) -> null,
                (text, from, to, limit, bound, index) -> null);
        for (DurationFormat.Builder options : List.of(DurationFormat.builder(),
                DurationFormat.builder().maxLength(512))) {
            DurationFormat format = options.readRefusal(none).build();
            assertEquals((long) longest.length(), handed(() -> format.readDuration(longest)));
            assertEquals((long) longest.length(), handed(() -> format.readDuration(octets, 0, octets.length)));
        }
        for (PeriodFormat.Builder options : List.of(PeriodFormat.builder(),
                PeriodFormat.builder().maxLength(512))) {
            PeriodFormat format = options.readRefusal(nothing).build();
            assertEquals((long) longest.length(), handed(() -> format.readPeriod(longest)));
            assertEquals((long) longest.length(), handed(() -> format.readPeriod(octets, 0, octets.length)));
        }
    }

    /**
     * A null value function is a {@code NullPointerException} from every {@code readValue} and {@code tryReadValue},
     * of a whole text, of a range and of a range of octets, on a refused text as on an admitted one: a try read never
     * answers empty for a function it was not given.
     */
    @Test
    void aNullValueFunctionIsRefusedBeforeTheText() throws Exception {
        record Texts(Object format, String admitted, String refused) {
        }
        List<Texts> all = List.of(new Texts(DateFormat.STANDARD, "2026-01-31", "2026-02-30"),
                new Texts(TimeFormat.STANDARD, "10:15:30Z", "10:15:61Z"),
                new Texts(DateTimeFormat.STANDARD, "2026-01-31T10:15:30Z", "2026-01-31T10:15:30"),
                new Texts(DurationFormat.STANDARD, "PT1H", "PT1"), new Texts(PeriodFormat.STANDARD, "P1Y", "P1"),
                new Texts(EpochSecondsFormat.STANDARD, "1659578233", "1.5"));
        int calls = 0;
        for (Texts texts : all) {
            for (java.lang.reflect.Method method : texts.format().getClass().getMethods()) {
                if (!method.getName().equals("readValue") && !method.getName().equals("tryReadValue")) {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                for (String text : List.of(texts.admitted(), texts.refused())) {
                    Object[] arguments = new Object[parameters.length];
                    arguments[0] = parameters[0] == byte[].class ? text.getBytes(StandardCharsets.US_ASCII) : text;
                    if (parameters.length == 4) {
                        arguments[1] = 0;
                        arguments[2] = text.length();
                    }
                    String name = method + " of " + text;
                    java.lang.reflect.InvocationTargetException thrown = assertThrows(
                            java.lang.reflect.InvocationTargetException.class,
                            () -> method.invoke(texts.format(), arguments), name);
                    assertEquals(NullPointerException.class, thrown.getCause().getClass(), name);
                    assertEquals("value", thrown.getCause().getMessage(), name);
                    calls++;
                }
            }
        }
        assertEquals(6 * 6 * 2, calls, "readValue and tryReadValue, each whole, of a range and of octets, of six formats");
    }
}
