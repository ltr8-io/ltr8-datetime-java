package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.datetime.DateTimeTextException.Reason;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAccessor;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** {@code text} writes what {@code parse} reads back to an equal value, or refuses the value. */
class TextTest {

    private static final ZoneOffset PLUS_FIVE_THIRTY = ZoneOffset.ofHoursMinutes(5, 30);
    private static final ZoneOffset MINUS_EIGHT = ZoneOffset.ofHours(-8);
    private static final ZoneOffset WITH_SECONDS = ZoneOffset.ofHoursMinutesSeconds(1, 0, 30);
    private static final int[] POWERS = {1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000,
        1_000_000_000};

    static Stream<Arguments> written() {
        return Stream.of(
                Arguments.of(LocalDate.of(2026, 1, 1), "2026-01-01"),
                Arguments.of(LocalDate.of(0, 1, 1), "0000-01-01"),
                Arguments.of(LocalDate.of(1, 2, 3), "0001-02-03"),
                Arguments.of(LocalDate.of(9999, 12, 31), "9999-12-31"),
                Arguments.of(OffsetTime.of(10, 15, 0, 0, ZoneOffset.UTC), "10:15:00Z"),
                Arguments.of(OffsetTime.of(0, 0, 0, 0, ZoneOffset.UTC), "00:00:00Z"),
                Arguments.of(OffsetTime.of(10, 15, 0, 0, PLUS_FIVE_THIRTY), "10:15:00+05:30"),
                Arguments.of(OffsetTime.of(10, 15, 30, 0, MINUS_EIGHT), "10:15:30-08:00"),
                Arguments.of(OffsetTime.of(10, 15, 30, 0, ZoneOffset.ofHours(-18)), "10:15:30-18:00"),
                Arguments.of(OffsetTime.of(10, 15, 30, 0, ZoneOffset.ofHoursMinutes(0, -1)), "10:15:30-00:01"),
                Arguments.of(OffsetTime.of(12, 0, 0, 500_000_000, ZoneOffset.UTC), "12:00:00.5Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 123_000_000, ZoneOffset.UTC), "12:00:00.123Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 123_400_000, ZoneOffset.UTC), "12:00:00.1234Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 123_456_000, ZoneOffset.UTC), "12:00:00.123456Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 123_456_789, ZoneOffset.UTC), "12:00:00.123456789Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 1, ZoneOffset.UTC), "12:00:00.000000001Z"),
                Arguments.of(OffsetTime.of(12, 0, 0, 10_000_000, ZoneOffset.UTC), "12:00:00.01Z"),
                Arguments.of(OffsetTime.of(23, 59, 59, 120_000_000, PLUS_FIVE_THIRTY), "23:59:59.12+05:30"),
                Arguments.of(OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC), "2026-01-01T00:00:00Z"),
                Arguments.of(OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, MINUS_EIGHT), "2026-01-01T00:00:00-08:00"),
                Arguments.of(OffsetDateTime.of(2026, 6, 30, 12, 0, 0, 500_000_000, PLUS_FIVE_THIRTY),
                        "2026-06-30T12:00:00.5+05:30"),
                Arguments.of(OffsetDateTime.of(1, 1, 1, 9, 5, 7, 123_456_789, ZoneOffset.UTC),
                        "0001-01-01T09:05:07.123456789Z"),
                Arguments.of(OffsetDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_999, ZoneOffset.UTC),
                        "9999-12-31T23:59:59.999999999Z"));
    }

    @ParameterizedTest
    @MethodSource("written")
    void aValueIsWrittenAsTextParseReadsBackToIt(TemporalAccessor value, String text) {
        assertEquals(text, text(value));
        assertEquals(value, parse(value, text));
    }

    @Test
    void aTextReadIsWrittenInItsShortestSpelling() {
        assertEquals("12:00:00.5Z", Written.time(
                TimeFormat.STANDARD.readOffsetTime("12:00:00.500z"), ZeroOffset.UNKNOWN));
        assertEquals("12:00:00Z", Written.time(
                TimeFormat.STANDARD.readOffsetTime("12:00:00.000000000-00:00"), ZeroOffset.UNKNOWN));
        assertEquals("01:30:00Z", Written.time(
                TimeFormat.STANDARD.readOffsetTime("21:30:00+20:00"), ZeroOffset.UNKNOWN));
        assertEquals("2026-01-01T00:00:00Z", Written.dateTime(
                DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-01t20:00:00+20:00"), ZeroOffset.UNKNOWN));
    }

    static Stream<Arguments> unwritable() {
        return Stream.of(
                Arguments.of(LocalDate.of(-1, 12, 31), Reason.YEAR),
                Arguments.of(LocalDate.of(10_000, 1, 1), Reason.YEAR),
                Arguments.of(OffsetDateTime.of(-1, 12, 31, 4, 0, 0, 0, ZoneOffset.UTC), Reason.YEAR),
                Arguments.of(OffsetDateTime.of(10_000, 1, 1, 19, 0, 0, 0, ZoneOffset.UTC), Reason.YEAR),
                Arguments.of(OffsetDateTime.of(10_000, 1, 1, 19, 0, 0, 0, WITH_SECONDS), Reason.YEAR),
                Arguments.of(OffsetTime.of(10, 0, 0, 0, WITH_SECONDS), Reason.OFFSET_SECONDS),
                Arguments.of(OffsetTime.of(10, 0, 0, 0, ZoneOffset.ofTotalSeconds(-1)), Reason.OFFSET_SECONDS),
                Arguments.of(OffsetDateTime.of(2026, 1, 1, 10, 0, 0, 0, WITH_SECONDS), Reason.OFFSET_SECONDS));
    }

    @ParameterizedTest
    @MethodSource("unwritable")
    void aValueTheFormCannotSpellIsRefused(TemporalAccessor value, Reason reason) {
        DateTimeTextException thrown = assertThrows(DateTimeTextException.class, () -> text(value));
        assertEquals(reason, thrown.reason());
    }

    @Test
    void theRefusalNamesWhatTheFormCannotSpellAndNotTheValue() {
        assertEquals("the value has no RFC 3339 text: its year is outside 0000 to 9999",
                assertThrows(DateTimeTextException.class, () -> Written.date(LocalDate.of(-1, 12, 31))).getMessage());
        assertEquals("the value has no RFC 3339 text: its offset has seconds, where the form's offset is hours "
                + "and minutes", assertThrows(DateTimeTextException.class,
                        () -> Written.time(OffsetTime.of(10, 0, 0, 0, WITH_SECONDS), ZeroOffset.KNOWN)).getMessage());
    }

    @Test
    void aNullValueIsRefusedByName() {
        assertEquals("date", assertThrows(NullPointerException.class, () -> Written.date(null)).getMessage());
        assertEquals("time", assertThrows(NullPointerException.class,
                () -> Written.time(null, ZeroOffset.KNOWN)).getMessage());
        assertEquals("dateTime", assertThrows(NullPointerException.class,
                () -> Written.dateTime(null, ZeroOffset.KNOWN)).getMessage());
        assertEquals("zeroOffset", assertThrows(NullPointerException.class,
                () -> Written.time(OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC), null)).getMessage());
        assertEquals("zeroOffset", assertThrows(NullPointerException.class,
                () -> Written.dateTime(OffsetDateTime.of(2026, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC), null)).getMessage());
    }

    @Test
    void randomHostValuesInRangeRoundTrip() {
        Random random = new Random(3339);
        long firstDay = LocalDate.of(0, 1, 1).toEpochDay();
        long days = LocalDate.of(10_000, 1, 1).toEpochDay() - firstDay;
        for (int n = 0; n < 100_000; n++) {
            LocalDate date = LocalDate.ofEpochDay(firstDay + random.nextLong(days));
            int digits = random.nextInt(10);
            int nano = random.nextInt(POWERS[digits]) * POWERS[9 - digits];
            ZoneOffset offset = ZoneOffset.ofTotalSeconds(60 * (random.nextInt(2 * 18 * 60 + 1) - 18 * 60));
            OffsetTime time = OffsetTime.of(random.nextInt(24), random.nextInt(60), random.nextInt(60),
                    nano, random.nextInt(4) == 0 ? ZoneOffset.UTC : offset);
            OffsetDateTime dateTime = OffsetDateTime.of(date, time.toLocalTime(), time.getOffset());
            assertEquals(date, DateFormat.STANDARD.readLocalDate(Written.date(date)));
            ZeroOffset zero = random.nextBoolean() ? ZeroOffset.KNOWN : ZeroOffset.UNKNOWN;
            assertEquals(time, TimeFormat.STANDARD.readOffsetTime(Written.time(time, zero)));
            assertEquals(dateTime, DateTimeFormat.STANDARD.readOffsetDateTime(Written.dateTime(dateTime, zero)));
        }
    }

    private static String text(TemporalAccessor value) {
        return switch (value) {
            case LocalDate date -> Written.date(date);
            case OffsetTime time -> Written.time(time, ZeroOffset.UNKNOWN);
            case OffsetDateTime dateTime -> Written.dateTime(dateTime, ZeroOffset.UNKNOWN);
            default -> throw new AssertionError(value);
        };
    }

    private static Object parse(TemporalAccessor kind, String text) {
        Function<String, ?> parse = switch (kind) {
            case LocalDate date -> DateFormat.STANDARD::readLocalDate;
            case OffsetTime time -> TimeFormat.STANDARD::readOffsetTime;
            default -> DateTimeFormat.STANDARD::readOffsetDateTime;
        };
        return parse.apply(text);
    }
}
