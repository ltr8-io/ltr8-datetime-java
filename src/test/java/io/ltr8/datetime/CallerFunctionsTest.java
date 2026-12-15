package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.datetime.SpanSyntaxException.Reason;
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
import org.junit.jupiter.api.Test;

/**
 * A caller's value and refusal functions: what each is given, that the throwing refusal is what {@code parse} uses,
 * that a reader is the parse with its functions bound, that octets read as the characters they hold, and that a
 * writer writes the text a read gives back the fields of, refusing before it writes anything.
 */
class CallerFunctionsTest {

    @Test
    void aDateIsGivenItsFields() {
        assertEquals("2026-1-31", Dates.parse("2026-01-31", (y, m, d) -> y + "-" + m + "-" + d, DateRefusal.throwing()));
        assertEquals("MONTH 5 the month at index 5 is outside 01 to 12 in 2026-13-01",
                Dates.parse("2026-13-01", (y, m, d) -> "", DateRefusal.of((text, from, to, reason, index) -> reason
                        + " " + index + " " + DateRefusal.detail(text, from, to, reason, index) + " in " + text,
                        DateRefusal.<String>throwing()::constraint)));
    }

    @Test
    void aTimeIsGivenItsOffsetAsWrittenAndWhetherItIsUnknown() {
        TimeValue<String> fields = (h, m, s, n, offset, unknown) -> h + ":" + m + ":" + s + "." + n + " " + offset
                + (unknown ? " unknown" : "");
        assertEquals("23:59:59.999999999 86340", Times.parse("23:59:59.999999999+23:59", fields,
                TimeRefusal.throwing()));
        assertEquals("12:0:0.0 0 unknown", Times.parse("12:00:00-00:00", fields, TimeRefusal.throwing()));
        assertEquals("12:0:0.0 0", Times.parse("12:00:00+00:00", fields, TimeRefusal.throwing()));
        assertEquals("12:0:0.500000000 -3600", Times.parse("12:00:00.5-01:00", fields, TimeRefusal.throwing()));
    }

    @Test
    void anOffsetBeyondWhatJavaTimeHoldsIsTheSameInstantAtUtc() {
        assertEquals(OffsetDateTime.of(2026, 1, 31, 1, 30, 0, 0, ZoneOffset.UTC),
                DateTimes.parse("2026-01-31T21:30:00+20:00", DateTimes::of, DateTimeRefusal.throwing()));
        assertEquals(OffsetTime.of(1, 30, 0, 0, ZoneOffset.UTC), Times.of(21, 30, 0, 0, 72_000, false));
        assertEquals(DateTimes.parse("2026-01-31T21:30:00+20:00"),
                DateTimes.of(2026, 1, 31, 21, 30, 0, 0, 72_000, false));
        assertEquals(Times.parse("21:30:00+20:00"), Times.of(21, 30, 0, 0, 72_000, false));
    }

    @Test
    void aSpanIsGivenWhatItsValueHolds() {
        DurationValue<String> duration = (seconds, nano) -> seconds + " " + nano;
        assertEquals("-2 500000000", Durations.parse("-PT1.5S", duration, DurationRefusal.throwing()));
        assertEquals("-9223372037 145224193", Durations.parse("-PT2562047H47M16.854775807S", duration,
                DurationRefusal.throwing()));
        assertEquals("1 0", Durations.parse("PT1S", duration, DurationRefusal.throwing()));
        assertEquals(Integer.valueOf(-18), Periods.parse("-P1Y6M", months -> months, PeriodRefusal.throwing()));
        assertEquals(Period.of(1, 6, 0), Periods.of(18));
        assertEquals(Period.of(-1, -6, 0), Periods.of(-18));
    }

    @Test
    void theThrowingRefusalIsWhatParseThrows() {
        assertSame(DateRefusal.throwing(), DateRefusal.<LocalDate>throwing());
        for (String text : List.of("2026-02-30", "2026-01-31T", "x")) {
            DateTimeSyntaxException expected = assertThrows(DateTimeSyntaxException.class, () -> Dates.parse(text));
            DateTimeSyntaxException given = assertThrows(DateTimeSyntaxException.class,
                    () -> Dates.parse(text, LocalDate::of, DateRefusal.throwing()));
            assertEquals(expected.getMessage(), given.getMessage());
            assertEquals(expected.index(), given.index());
        }
        DateParser bounded = Dates.parser().min(LocalDate.of(2026, 1, 1)).build();
        DateConstraintException expected = assertThrows(DateConstraintException.class,
                () -> bounded.parse("2025-12-31"));
        DateConstraintException given = assertThrows(DateConstraintException.class,
                () -> bounded.parse("2025-12-31", (y, m, d) -> "", DateRefusal.of(
                        (text, from, to, reason, index) -> "syntax", DateRefusal.<String>throwing()::constraint)));
        assertEquals(expected.getMessage(), given.getMessage());
        assertEquals(expected.constraint(), given.constraint());
        PeriodParser stepped = Periods.parser().min(Period.ofYears(1)).build();
        assertEquals(assertThrows(PeriodConstraintException.class, () -> stepped.parse("P11M")).getMessage(),
                assertThrows(PeriodConstraintException.class, () -> stepped.parse("P11M", months -> months,
                        PeriodRefusal.of((text, from, to, reason, index) -> -1, PeriodRefusal.<Integer>throwing()::length,
                                PeriodRefusal.<Integer>throwing()::constraint))).getMessage());
    }

    @Test
    void aRefusalOfOctetsIsHandedTheirCharactersAndIndexesIntoTheArray() {
        byte[] octets = "at 10:15:61Z;".getBytes(StandardCharsets.US_ASCII);
        String answer = Times.parse(octets, 3, 12, (h, m, s, n, o, u) -> "", TimeRefusal.of(
                (text, from, to, reason, index) -> text.subSequence(from, to) + " " + reason + " " + index,
                TimeRefusal.<String>throwing()::constraint));
        assertEquals("10:15:61Z SECOND 9", answer);
        assertEquals(assertThrows(DateTimeSyntaxException.class, () -> Times.parse("at 10:15:61Z;", 3, 12))
                .getMessage(), assertThrows(DateTimeSyntaxException.class, () -> Times.parse(octets, 3, 12))
                .getMessage());
    }

    @Test
    void aReaderIsTheParseWithItsFunctionsBound() {
        DateTimeReader<String> reader = DateTimeParser.ANY.reader((y, mo, d, h, mi, s, n, o, u) -> y + "/" + o,
                DateTimeRefusal.of((text, from, to, reason, index) -> reason.name(),
                        DateTimeRefusal.<String>throwing()::constraint));
        assertSame(DateTimeParser.ANY, reader.parser());
        assertEquals("2026/19800", reader.read("2026-01-31T10:15:30+05:30"));
        assertEquals("2026/0", reader.read("[2026-01-31T10:15:30Z]", 1, 21));
        assertEquals("2026/0", reader.read("2026-01-31T10:15:30Z".getBytes(StandardCharsets.US_ASCII), 0, 20));
        assertEquals("LEAP_SECOND", reader.read("2026-12-31T23:59:60Z"));
        assertThrows(NullPointerException.class, () -> DateParser.ANY.reader(null, DateRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> DateParser.ANY.reader(LocalDate::of, null));
    }

    @Test
    void aWriterWritesWhatAReadGivesTheFieldsOf() {
        byte[] destination = new byte[40];
        Arrays.fill(destination, (byte) '#');
        int end = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 250_000_000, -19_800, false, destination, 2);
        assertEquals("##2026-01-31T10:15:30.25-05:30#", new String(destination, 0, end + 1,
                StandardCharsets.US_ASCII));
        end = Times.writeText(12, 0, 0, 0, 0, true, destination, 0);
        assertEquals("12:00:00-00:00", new String(destination, 0, end, StandardCharsets.US_ASCII));
        assertEquals("12:0:0.0 0 true", Times.parse(destination, 0, end, (h, m, s, n, o, u) -> h + ":" + m + ":" + s
                + "." + n + " " + o + " " + u, TimeRefusal.throwing()));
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
                destination, 11));
        assertThrows(IndexOutOfBoundsException.class, () -> Times.writeText(10, 15, 30, 1, 3600, false, destination,
                10));
        assertThrows(IndexOutOfBoundsException.class, () -> Durations.writeText(1, 1, destination, 20));
        assertThrows(IndexOutOfBoundsException.class, () -> Durations.writeText(1, 0, destination, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> Periods.writeText(18, destination, 26));
        assertArrayEquals(untouched, destination);
        assertEquals(30, Times.writeText(10, 15, 30, 0, 0, false, destination, 21));
        assertEquals(30, Durations.writeText(1, 1, destination, 16));
    }

    /** Each writer's count of the room it needs is the length of what it writes: that much room is enough, and no less. */
    @Test
    void aWriterNeedsExactlyTheRoomItsTextTakes() {
        List<Writer> writers = new ArrayList<>(List.of((d, at) -> Dates.writeText(2026, 1, 31, d, at)));
        for (int nano : new int[] {0, 500_000_000, 250_000_000, 123_000_000, 100_010_000, 123_456_780, 1}) {
            for (int offset : new int[] {0, 3600, -19_800, 86_340}) {
                writers.add((d, at) -> Times.writeText(10, 15, 30, nano, offset, false, d, at));
                writers.add((d, at) -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, nano, offset, false, d, at));
            }
            writers.add((d, at) -> Times.writeText(10, 15, 30, nano, 0, true, d, at));
            writers.add((d, at) -> DateTimes.writeText(2026, 1, 31, 10, 15, 30, nano, 0, true, d, at));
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
            refuses(dateMessages[i], (d, at) -> DateTimes.writeText(f[0], f[1], f[2], 10, 15, 30, 0, 0, false, d, at));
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
            refuses(timeMessages[i], (d, at) -> Times.writeText(f[0], f[1], f[2], f[3], f[4], false, d, at));
            refuses(timeMessages[i], (d, at) -> DateTimes.writeText(2026, 1, 31, f[0], f[1], f[2], f[3], f[4], false, d,
                    at));
        }
        String unknown = "unknownOffset is set with offsetSeconds 3600, where the unknown local offset, -00:00, is 0";
        refuses(unknown, (d, at) -> Times.writeText(0, 0, 0, 0, 3600, true, d, at));
        refuses(unknown, (d, at) -> DateTimes.writeText(2026, 1, 31, 0, 0, 0, 0, 3600, true, d, at));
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
        assertEquals(Reason.MAGNITUDE, assertThrows(SpanSyntaxException.class,
                () -> Durations.parse("PT9223372036.854775808S")).reason());
        assertEquals(Duration.ofSeconds(9_223_372_036L, 854_775_807), Durations.parse("PT9223372036.854775807S"));
        int end = Durations.writeText(9_223_372_036L, 854_775_807, destination, 0);
        assertEquals(Durations.text(Durations.LONGEST), new String(destination, 0, end, StandardCharsets.US_ASCII));
    }

    /** The refusal is told which limit, what it is and the range given. */
    @Test
    void aSpansRefusalIsToldOfALength() {
        DurationRefusal<String> told = DurationRefusal.of(
                (text, from, to, reason, index) -> text + " " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, limit) -> text + " " + from + " " + to + " " + constraint + " " + limit,
                DurationRefusal.<String>throwing()::constraint);
        DurationParser parser = Durations.parser().minLength(4).maxLength(5).build();
        String text = "<PT1H30M>";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 1 8 MAX_LENGTH 5", parser.parse(text, 1, 8, (seconds, nano) -> "", told));
        assertEquals(text + " 1 4 MIN_LENGTH 4", parser.reader((seconds, nano) -> "", told).read(text, 1, 4));
        assertEquals(text + " 1 6 END 6", parser.parse(octets, 1, 6, (seconds, nano) -> "", told));
        assertEquals(text + " 1 8 MAX_LENGTH 5", parser.parse(octets, 1, 8, (seconds, nano) -> "", told));
        assertEquals(text + " 1 4 MIN_LENGTH 4", parser.parse(octets, 1, 4, (seconds, nano) -> "", told));
        String longer = "P" + "0".repeat(63) + "D";
        assertEquals(longer + " 0 65 MAX_LENGTH 64", Durations.parse(longer, (seconds, nano) -> "", told));
        PeriodRefusal<Integer> limit = PeriodRefusal.of((of, from, to, reason, index) -> {
            throw new AssertionError(reason);
        }, (of, from, to, constraint, most) -> most, PeriodRefusal.<Integer>throwing()::constraint);
        assertEquals(64, Periods.parse(longer, months -> months, limit));
        PeriodParser between = Periods.parser().minLength(4).maxLength(5).build();
        assertEquals(5, between.parse(octets, 1, 8, months -> months, limit));
        assertEquals(4, between.parse(octets, 1, 4, months -> months, limit));
        assertEquals(5, between.parse(text, 1, 8, months -> months, limit));
        assertEquals(4, between.parse(text, 1, 4, months -> months, limit));
    }

    /** Each kind reaches its own function, and none of the library's: no default throws in its place. */
    @Test
    void aRefusalMadeByOfAnswersEachKindByItsOwnFunction() {
        DateRefusal<String> date = DateRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, year, month, day) -> "constraint " + constraint + " " + year);
        DateParser fromTwoThousand = Dates.parser().min(LocalDate.of(2000, 1, 1)).build();
        assertEquals("syntax MONTH", Dates.parse("2026-13-01", (y, m, d) -> "", date));
        assertEquals("constraint MIN 1999", fromTwoThousand.parse("1999-12-31", (y, m, d) -> "", date));
        TimeRefusal<String> time = TimeRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, h, m, s, n, o, u) -> "constraint " + constraint + " " + h);
        assertEquals("syntax HOUR", Times.parse("24:00:00Z", (h, m, s, n, o, u) -> "", time));
        assertEquals("constraint FRACTION_DIGITS 12", Times.parser().fractionDigits(0).build()
                .parse("12:00:00.5Z", (h, m, s, n, o, u) -> "", time));
        DateTimeRefusal<String> dateTime = DateTimeRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, parser, constraint, y, mo, d, h, mi, s, n, o, u) -> "constraint " + constraint);
        assertEquals("syntax END", DateTimes.parse("2026-01-01", (y, mo, d, h, mi, s, n, o, u) -> "", dateTime));
        assertEquals("constraint MAX", DateTimes.parser().max(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                ZoneOffset.UTC)).build().parse("2026-01-01T00:00:00Z", (y, mo, d, h, mi, s, n, o, u) -> "", dateTime));
        DurationRefusal<String> duration = DurationRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit,
                (text, from, to, parser, constraint, seconds, nano) -> "constraint " + constraint + " " + seconds);
        DurationParser quarters = Durations.parser().multipleOf(Duration.ofMinutes(15)).build();
        assertEquals("syntax COMPONENT", quarters.parse("P1M", (seconds, nano) -> "", duration));
        assertEquals("length MAX_LENGTH 64", quarters.parse("PT" + "0".repeat(1_000) + "1H", (seconds, nano) -> "",
                duration));
        assertEquals("constraint MULTIPLE_OF 600", quarters.parse("PT10M", (seconds, nano) -> "", duration));
        PeriodRefusal<String> period = PeriodRefusal.of((text, from, to, reason, index) -> "syntax " + reason,
                (text, from, to, constraint, limit) -> "length " + constraint + " " + limit,
                (text, from, to, parser, constraint, months) -> "constraint " + constraint + " " + months);
        PeriodParser years = Periods.parser().multipleOf(Period.ofYears(1)).minLength(3).build();
        assertEquals("syntax COMPONENT", years.parse("P1D", months -> "", period));
        assertEquals("length MIN_LENGTH 3", years.parse("P1", months -> "", period));
        assertEquals("length MAX_LENGTH 64", years.reader(months -> "", period).read("P" + "0".repeat(1_000) + "1Y"));
        assertEquals("constraint MULTIPLE_OF 18", years.parse("P1Y6M", months -> "", period));
        assertThrows(NullPointerException.class, () -> DateRefusal.of(null, DateRefusal.throwing()::constraint));
        assertThrows(NullPointerException.class, () -> PeriodRefusal.of((text, from, to, reason, index) -> "",
                (text, from, to, constraint, limit) -> "", null));
    }

    /** A refusal of lambdas that never throw never throws, for a text past every parser's limit on its length. */
    @Test
    void aRefusalMadeByOfNeverThrowsForALongText() {
        String longest = "PT" + "0".repeat(100_000) + "1H";
        byte[] octets = longest.getBytes(StandardCharsets.US_ASCII);
        DurationRefusal<Duration> none = DurationRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null, (text, from, to, parser, constraint, s, n) -> null);
        PeriodRefusal<Period> nothing = PeriodRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null, (text, from, to, parser, constraint, months) -> null);
        for (DurationParser parser : List.of(DurationParser.ANY, Durations.parser().maxLength(512).build())) {
            assertEquals(null, parser.parse(longest, Duration::ofSeconds, none));
            assertEquals(null, parser.parse(octets, 0, octets.length, Duration::ofSeconds, none));
            assertEquals(null, parser.reader(Duration::ofSeconds, none).read(longest));
        }
        for (PeriodParser parser : List.of(PeriodParser.ANY, Periods.parser().maxLength(512).build())) {
            assertEquals(null, parser.parse(longest, Periods::of, nothing));
            assertEquals(null, parser.parse(octets, 0, octets.length, Periods::of, nothing));
        }
        assertEquals(null, Durations.parse(longest, Duration::ofSeconds, none));
        assertEquals(null, Periods.parse(longest, Periods::of, nothing));
    }
}
