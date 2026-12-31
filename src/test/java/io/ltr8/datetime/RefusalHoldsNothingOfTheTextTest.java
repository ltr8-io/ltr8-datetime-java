package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Method;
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
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, nor of a value made from it, and is safe to log: a date can be personal data.
 * By every path, text and octets, whole and ranged, syntax, limit, length and constraint, and the writers' refusals
 * of a value, no message and no accessor holds three characters in a row of what was refused, and there is no cause
 * and no suppressed exception. The refused texts are chosen to share no three characters with the library's own wording or
 * with the options' values, which a message may state.
 */
class RefusalHoldsNothingOfTheTextTest {

    /** A parse of a text, a {@code CharSequence} or a {@code byte[]}, over {@code [from, to)}. */
    @FunctionalInterface
    private interface Parse {
        Object parse(Object text, int from, int to);
    }

    private static final List<String> DATES = List.of("1987-0x-15", "1987/06-15", "1987-06-1", "1987-06-155",
            "1987-19-15", "1987-02-30");
    private static final List<String> TIMES = List.of("13:4x:58Z", "13-47:58Z", "13:47:58 Z", "13:47:58",
            "13:47:58ZZ", "13:47:58.1357924680Z", "29:47:58Z", "13:77:58Z", "13:47:78Z", "13:47:60Z",
            "13:47:58+27:00", "13:47:58-05:77");
    private static final List<String> DATE_TIMES = List.of("1987-06-15T13:47:58", "1987-06-15 13:47:58Z",
            "1987-06-31T13:47:58Z", "1987-06-15T13:47:60Z");
    private static final List<String> DURATIONS = List.of("PT13Hx", "P13X", "P13M", "PT13M47H", "PT13",
            "PT13H47M58S9", "-PT", "PT58.1357924680S", "P106752D", "PéééD");
    private static final List<String> PERIODS = List.of("P13Yx", "P13D", "P6M13Y", "P178956971Y", "P13Y6");

    @Test
    void noSyntaxOrLimitRefusalHoldsTheText() {
        Set<Enum<?>> reasons = new HashSet<>();
        int refusals = 0;
        for (List<String> texts : List.of(DATES, TIMES, DATE_TIMES, DURATIONS, PERIODS)) {
            for (String text : texts) {
                for (Parse parse : paths(texts)) {
                    for (RuntimeException refused : refusedEveryWay(text, parse)) {
                        reasons.add(switch (refused) {
                            case DateTimeSyntaxException syntax -> syntax.reason();
                            case DateTimeLimitException limit -> limit.limit();
                            case SpanSyntaxException syntax -> syntax.reason();
                            case SpanLimitException limit -> limit.limit();
                            default -> fail(refused.toString());
                        });
                        refusals++;
                    }
                }
            }
        }
        Set<Enum<?>> every = new HashSet<>(EnumSet.allOf(DateTimeSyntaxException.Reason.class));
        every.addAll(EnumSet.allOf(DateTimeLimitException.Limit.class));
        every.addAll(EnumSet.allOf(SpanSyntaxException.Reason.class));
        every.addAll(EnumSet.allOf(SpanLimitException.Limit.class));
        assertEquals(every, reasons);
        assertEquals(1110, refusals);
    }

    @Test
    void noLengthRefusalHoldsTheText() {
        String longest = "PT" + "13579".repeat(20) + "S";
        String period = "P" + "24680".repeat(20) + "M";
        List<Object[]> refused = List.of(
                new Object[] {durations(DurationFormat.builder(), true), longest},
                new Object[] {durations(DurationFormat.builder().minLength(20), false), "PT13H47M"},
                new Object[] {periods(PeriodFormat.builder(), true), period},
                new Object[] {periods(PeriodFormat.builder().minLength(20), false), "P13Y6M"});
        assertEquals(108, refusedByConstraint(refused));
    }

    @Test
    void noConstraintRefusalHoldsTheValue() {
        List<Object[]> refused = List.of(
                new Object[] {dates(DateFormat.builder().min(LocalDate.of(2000, 1, 1)), false), "1987-06-15"},
                new Object[] {times(TimeFormat.builder().max(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC)), false),
                    "13:47:58Z"},
                new Object[] {times(TimeFormat.builder().fractionDigits(2), false), "13:47:58.135Z"},
                new Object[] {dateTimes(DateTimeFormat.builder().min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                        ZoneOffset.UTC)), false), "1987-06-15T13:47:58Z"},
                new Object[] {durations(DurationFormat.builder().multipleOf(Duration.ofMinutes(15)), false),
                    "PT47M"},
                new Object[] {periods(PeriodFormat.builder().min(Period.ofYears(20)), false), "P13Y6M"},
                // A refusal of a whole number's option holds the option's figure, and nothing of the text.
                new Object[] {dateTimes(DateTimeFormat.builder().fractionDigits(2), false),
                    "1987-06-15T13:47:58.135Z"},
                new Object[] {durations(DurationFormat.builder().fractionDigits(2), false), "PT58.135S"},
                new Object[] {epochSeconds(EpochSecondsFormat.builder().min(2000)), "1357"},
                new Object[] {epochSeconds(EpochSecondsFormat.builder().exclusiveMax(1000)), "13579"},
                new Object[] {epochSeconds(EpochSecondsFormat.builder().exclusiveMin(-5)), "-13"},
                new Object[] {epochSeconds(EpochSecondsFormat.builder()), "999999999999"});
        assertEquals(144 + 6 * (4 + 4 + 4 * 5), refusedByConstraint(refused));
    }

    /** Each text of {@code refused} by each of its paths; every refusal is a constraint exception. */
    private static int refusedByConstraint(List<Object[]> refused) {
        int refusals = 0;
        for (Object[] each : refused) {
            @SuppressWarnings("unchecked")
            List<Parse> paths = (List<Parse>) each[0];
            for (Parse parse : paths) {
                for (RuntimeException thrown : refusedEveryWay((String) each[1], parse)) {
                    assertTrue(thrown.getClass().getSimpleName().endsWith("ConstraintException"), thrown::toString);
                    refusals++;
                }
            }
        }
        return refusals;
    }

    @Test
    void noWriterRefusalHoldsTheValue() {
        for (Object[] each : List.<Object[]>of(
                new Object[] {(Executable) () -> Written.date(LocalDate.of(12_345, 6, 15)), "+12345-06-15"},
                new Object[] {(Executable) () -> Written.time(OffsetTime.of(13, 47, 58, 0,
                        ZoneOffset.ofHoursMinutesSeconds(5, 0, 37)), ZeroOffset.KNOWN), "13:47:58+05:00:37"},
                new Object[] {(Executable) () -> Written.dateTime(OffsetDateTime.of(12_345, 6, 15, 13, 47, 58, 0,
                        ZoneOffset.UTC), ZeroOffset.UNKNOWN), "+12345-06-15T13:47:58Z"},
                new Object[] {(Executable) () -> Written.duration(SpanText.LONGEST.plusNanos(1)),
                    "PT2562047H47M16.854775808S"},
                new Object[] {(Executable) () -> Written.period(Period.of(13, 6, 15)), "P13Y6M15D"},
                new Object[] {(Executable) () -> Written.period(Period.ofYears(178_956_971)), "P178956971Y"},
                new Object[] {(Executable) () -> DateFormat.STANDARD.write(
                new StringBuilder(), LocalDate.of(12_345, 6, 15)),
                    "+12345-06-15"},
                new Object[] {(Executable) () -> TimeFormat.STANDARD.write(
                new StringBuilder(), OffsetTime.of(13, 47, 58, 0,
                        ZoneOffset.ofHoursMinutesSeconds(5, 0, 37)), ZeroOffset.KNOWN), "13:47:58+05:00:37"},
                new Object[] {(Executable) () -> DateTimeFormat.STANDARD.write(
                new StringBuilder(), OffsetDateTime.of(12_345,
                        6, 15, 13, 47, 58, 0, ZoneOffset.UTC), ZeroOffset.UNKNOWN), "+12345-06-15T13:47:58Z"},
                new Object[] {(Executable) () -> DurationFormat.STANDARD.write(new StringBuilder(),
                        SpanText.LONGEST.plusNanos(1)), "PT2562047H47M16.854775808S"},
                new Object[] {(Executable) () -> PeriodFormat.STANDARD.write(new StringBuilder(), Period.of(13, 6, 15)),
                    "P13Y6M15D"},
                new Object[] {(Executable) () -> DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build().write(
                        new StringBuilder(), LocalDate.of(1987, 6, 15)), "1987-06-15"},
                new Object[] {(Executable) () -> EpochSecondsFormat.STANDARD.write(
                new StringBuilder(), 864_208_642_086L),
                    "864208642086"})) {
            assertHoldsNothingOf((String) each[1], assertThrows(IllegalArgumentException.class, (Executable) each[0]));
        }
    }

    /**
     * A write refusal is handed what the write was asked to write, a value, its parts, octets' parts or a text, and
     * the library's refusal holds none of it: by each method of each format's {@code WriteRefusal}, a constraint, a
     * part the form cannot spell and a count past {@code maxDigits}, every exception is as safe to log as a read's.
     */
    @Test
    void noWriteRefusalHoldsWhatItIsHanded() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build();
        TimeFormat time = TimeFormat.builder().max(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC)).build();
        OffsetTime afternoon = OffsetTime.of(13, 47, 58, 0, ZoneOffset.UTC);
        DateTimeFormat dateTime = DateTimeFormat.builder().min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                ZoneOffset.UTC)).build();
        OffsetDateTime then = OffsetDateTime.of(1987, 6, 15, 13, 47, 58, 0, ZoneOffset.UTC);
        DurationFormat duration = DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).build();
        PeriodFormat period = PeriodFormat.builder().min(Period.ofYears(20)).build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().maxDigits(5).max(864).build();
        List<Object[]> writes = List.<Object[]>of(
                new Object[] {(Executable) () -> date.write(new StringBuilder(), LocalDate.of(1987, 6, 15)),
                    "1987-06-15"},
                new Object[] {(Executable) () -> date.write(new StringBuilder(), 1987, 6, 15), "1987-06-15"},
                new Object[] {(Executable) () -> date.write(new byte[10], 0, 1987, 6, 15), "1987-06-15"},
                new Object[] {(Executable) () -> date.write(new StringBuilder(), "1987-06-15"), "1987-06-15"},
                new Object[] {(Executable) () -> date.write(new StringBuilder(), 12_345, 6, 15), "12345-06-15"},
                new Object[] {(Executable) () -> time.write(new StringBuilder(), afternoon), "13:47:58"},
                new Object[] {(Executable) () -> time.write(new StringBuilder(), 13, 47, 58, 0, 0, false), "13:47:58"},
                new Object[] {(Executable) () -> time.write(new byte[20], 0, 13, 47, 58, 0, 0, false), "13:47:58"},
                new Object[] {(Executable) () -> time.write(new StringBuilder(), "13:47:58Z"), "13:47:58"},
                new Object[] {(Executable) () -> time.write(new StringBuilder(), 13, 47, 58, 0, 3_637, false),
                    "13:47:58 3637"},
                new Object[] {(Executable) () -> dateTime.write(new StringBuilder(), then), "1987-06-15T13:47:58"},
                new Object[] {(Executable) () -> dateTime.write(new StringBuilder(), 1987, 6, 15, 13, 47, 58, 0, 0,
                        false), "1987-06-15T13:47:58"},
                new Object[] {(Executable) () -> dateTime.write(new byte[30], 0, 1987, 6, 15, 13, 47, 58, 0, 0, false),
                    "1987-06-15T13:47:58"},
                new Object[] {(Executable) () -> dateTime.write(new StringBuilder(), "1987-06-15T13:47:58Z"),
                    "1987-06-15T13:47:58"},
                new Object[] {(Executable) () -> dateTime.write(new StringBuilder(), 12_345, 6, 15, 13, 47, 58, 0, 0,
                        false), "12345-06-15T13:47:58"},
                new Object[] {(Executable) () -> duration.write(new StringBuilder(), Duration.ofMinutes(47)),
                    "PT47M 2820"},
                new Object[] {(Executable) () -> duration.write(new StringBuilder(), 2_820, 0), "PT47M 2820"},
                new Object[] {(Executable) () -> duration.write(new byte[10], 0, 2_820, 0), "PT47M 2820"},
                new Object[] {(Executable) () -> duration.write(new StringBuilder(), "PT47M"), "PT47M 2820"},
                new Object[] {(Executable) () -> duration.write(new StringBuilder(), 13_579_135_791_357L, 0),
                    "13579135791357"},
                new Object[] {(Executable) () -> period.write(new StringBuilder(), Period.of(13, 6, 0)), "P13Y6M 162"},
                new Object[] {(Executable) () -> period.write(new StringBuilder(), 162), "P13Y6M 162"},
                new Object[] {(Executable) () -> period.write(new byte[10], 0, 162), "P13Y6M 162"},
                new Object[] {(Executable) () -> period.write(new StringBuilder(), "P13Y6M"), "P13Y6M 162"},
                new Object[] {(Executable) () -> period.write(new StringBuilder(), Period.of(13, 6, 15)), "P13Y6M15D"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(), 135_791L), "135791"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(), Instant.ofEpochSecond(135_791)),
                    "135791 1970-01-02T13:43:11Z"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(), 7_531L), "7531"},
                new Object[] {(Executable) () -> count.write(new byte[10], 0, 7_531L), "7531"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(), Instant.ofEpochSecond(7_531)),
                    "7531 1970-01-01T02:05:31Z"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(), "7531"), "7531"},
                new Object[] {(Executable) () -> count.write(new StringBuilder(),
                        Instant.ofEpochSecond(753, 135_791_357)), "753.135791357"});
        for (Object[] each : writes) {
            assertHoldsNothingOf((String) each[1], assertThrows(IllegalArgumentException.class, (Executable) each[0],
                    (String) each[1]));
        }
        assertEquals(32, writes.size());
    }

    @Test
    void aMessageStatesTheReasonTheIndexAndTheBoundAlone() {
        assertEquals("expected a digit at index 6", message(() -> DateFormat.STANDARD.readLocalDate("1987-0x-15")));
        assertEquals("expected a digit at index 8", message(
                () -> DateFormat.STANDARD.readLocalDate("<<1987-0x-15>>", 2, 12)));
        byte[] octets = "<<1987-0x-15>>".getBytes(StandardCharsets.US_ASCII);
        assertEquals("expected a digit at index 8", message(() -> DateFormat.STANDARD.readLocalDate(octets, 2, 12)));
        assertEquals("the day at index 8 is outside its month", message(
                () -> DateFormat.STANDARD.readLocalDate("1987-02-30")));
        assertEquals("the text is longer than maxLength, 64 code points",
                message(() -> DurationFormat.STANDARD.readDuration("PT" + "13579".repeat(20) + "S")));
        assertEquals("the fraction has more than 9 digits, the next at index 18, finer than a nanosecond, the finest "
                + "resolution java.time holds", message(
                () -> TimeFormat.STANDARD.readOffsetTime("13:47:58.1357924680Z")));
        assertEquals("the component at index 1 takes the magnitude past 9223372036854775807 nanoseconds, 2^63 - 1",
                message(() -> DurationFormat.STANDARD.readDuration("P106752D")));
        assertEquals("the component at index 1 takes the number of months past 2147483647, the end of a signed 32-bit "
                + "count", message(() -> PeriodFormat.STANDARD.readPeriod("P178956971Y")));
        assertEquals("the date is before min 2000-01-01",
                message(() -> DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build().readLocalDate("1987-06-15")));
        assertEquals("the value has no RFC 3339 text: its year is outside 0000 to 9999",
                message(() -> Written.date(LocalDate.of(12_345, 6, 15))));
    }

    private static String message(Executable parse) {
        return assertThrows(IllegalArgumentException.class, parse).getMessage();
    }

    /**
     * {@code text} refused by {@code parse} whole, as a {@code String}, another {@code CharSequence} and octets, and
     * ranged within a larger buffer of each; every refusal holds nothing of it.
     */
    private static List<RuntimeException> refusedEveryWay(String text, Parse parse) {
        String buffer = "«" + text + "»";
        int to = 1 + text.length();
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        byte[] octetsBuffer = buffer.getBytes(StandardCharsets.UTF_8);
        int octetsFrom = 2;
        int octetsTo = octetsBuffer.length - 2;
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable each : List.<Executable>of(
                () -> parse.parse(text, 0, text.length()),
                () -> parse.parse(new StringBuilder(text), 0, text.length()),
                () -> parse.parse(buffer, 1, to),
                () -> parse.parse(CharBuffer.wrap(buffer), 1, to),
                () -> parse.parse(octets, 0, octets.length),
                () -> parse.parse(octetsBuffer, octetsFrom, octetsTo))) {
            RuntimeException thrown = assertThrows(IllegalArgumentException.class, each, () -> text);
            assertHoldsNothingOf(text, thrown);
            refused.add(thrown);
        }
        return refused;
    }

    /** No three characters in a row of {@code refused} are in the message or in what an accessor returns. */
    private static void assertHoldsNothingOf(String refused, RuntimeException thrown) {
        assertNull(thrown.getCause(), thrown::toString);
        assertEquals(0, thrown.getSuppressed().length, thrown::toString);
        List<String> said = new ArrayList<>();
        said.add(thrown.getMessage());
        for (Method method : thrown.getClass().getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
                    || method.getParameterCount() != 0) {
                continue;
            }
            Object answer;
            try {
                answer = method.invoke(thrown);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(method.toString(), e);
            }
            if (answer instanceof String string) {
                said.add(string);
            } else if (!(answer instanceof Enum<?>) && !(answer instanceof Integer) && !(answer instanceof Long)) {
                fail(method + " answers " + answer + ", which may be made from the input");
            }
        }
        for (String each : said) {
            for (int i = 0; i + 3 <= refused.length(); i++) {
                String piece = refused.substring(i, i + 3);
                assertFalse(each.contains(piece), () -> refused + ": " + each);
            }
        }
    }

    private static List<Parse> paths(List<String> texts) {
        if (texts == DATES) {
            return dates(DateFormat.builder(), true);
        }
        if (texts == TIMES) {
            return times(TimeFormat.builder(), true);
        }
        if (texts == DATE_TIMES) {
            return dateTimes(DateTimeFormat.builder(), true);
        }
        return texts == DURATIONS ? durations(DurationFormat.builder(), true) : periods(PeriodFormat.builder(), true);
    }

    /**
     * Each way a text reaches a format of {@code options}: its read of the host's value, its {@code readValue} of
     * another value, its {@code readString}, and its write of the text as a {@code String}, which refuses what the
     * read refuses; and with {@code standard} the same of the format's {@code STANDARD}.
     */
    private static List<Parse> dates(DateFormat.Builder options, boolean standard) {
        DateFormat format = options.build();
        DateValue<String> value = (year, month, day) -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readLocalDate(octets, from, to)
                : format.readLocalDate((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        if (standard) {
            paths.add((text, from, to) -> text instanceof byte[] octets
                    ? DateFormat.STANDARD.readLocalDate(octets, from, to)
                    : DateFormat.STANDARD.readLocalDate((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> times(TimeFormat.Builder options, boolean standard) {
        TimeFormat format = options.build();
        TimeValue<String> value = (hour, minute, second, nano, offset, unknown) -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readOffsetTime(octets, from, to)
                : format.readOffsetTime((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        if (standard) {
            paths.add((text, from, to) -> text instanceof byte[] octets
                    ? TimeFormat.STANDARD.readOffsetTime(octets, from, to)
                    : TimeFormat.STANDARD.readOffsetTime((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> dateTimes(DateTimeFormat.Builder options, boolean standard) {
        DateTimeFormat format = options.build();
        DateTimeValue<String> value = (year, month, day, hour, minute, second, nano, offset, unknown) -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readOffsetDateTime(octets, from, to)
                : format.readOffsetDateTime((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        if (standard) {
            paths.add((text, from, to) -> text instanceof byte[] octets
                    ? DateTimeFormat.STANDARD.readOffsetDateTime(octets, from, to)
                    : DateTimeFormat.STANDARD.readOffsetDateTime((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> durations(DurationFormat.Builder options, boolean standard) {
        DurationFormat format = options.build();
        DurationValue<String> value = (seconds, nano) -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readDuration(octets, from, to)
                : format.readDuration((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        if (standard) {
            paths.add((text, from, to) -> text instanceof byte[] octets
                    ? DurationFormat.STANDARD.readDuration(octets, from, to)
                    : DurationFormat.STANDARD.readDuration((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> epochSeconds(EpochSecondsFormat.Builder options) {
        EpochSecondsFormat format = options.build();
        EpochSecondsValue<String> value = seconds -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readLong(octets, from, to)
                : format.readLong((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readInstant(octets, from, to)
                : format.readInstant((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        return paths;
    }

    private static List<Parse> periods(PeriodFormat.Builder options, boolean standard) {
        PeriodFormat format = options.build();
        PeriodValue<String> value = months -> "";
        List<Parse> paths = new ArrayList<>();
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readPeriod(octets, from, to)
                : format.readPeriod((CharSequence) text, from, to));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readValue(octets, from, to, value)
                : format.readValue((CharSequence) text, from, to, value));
        paths.add((text, from, to) -> text instanceof byte[] octets ? format.readString(octets, from, to)
                : format.readString((CharSequence) text, from, to));
        paths.add((text, from, to) -> written(format::write, text, from, to));
        if (standard) {
            paths.add((text, from, to) -> text instanceof byte[] octets
                    ? PeriodFormat.STANDARD.readPeriod(octets, from, to)
                    : PeriodFormat.STANDARD.readPeriod((CharSequence) text, from, to));
        }
        return paths;
    }

    /** A format's write of the text over {@code [from, to)} as a {@code String}, read from octets as UTF-8. */
    private static Object written(BiConsumer<StringBuilder, String> write, Object text, int from, int to) {
        String given = text instanceof byte[] octets ? new String(octets, from, to - from, StandardCharsets.UTF_8)
                : ((CharSequence) text).subSequence(from, to).toString();
        StringBuilder sink = new StringBuilder();
        write.accept(sink, given);
        return sink.toString();
    }
}
