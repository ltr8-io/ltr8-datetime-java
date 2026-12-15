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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, nor of a value made from it, and is safe to log: a date can be personal data.
 * By every path, text and octets, whole and ranged, syntax, length and constraint, and the writers' refusals of a
 * value, no message and no accessor holds three characters in a row of what was refused, and there is no cause and no
 * suppressed exception. The refused texts are chosen to share no three characters with the library's own wording or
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
    void noSyntaxRefusalHoldsTheText() {
        Set<DateTimeSyntaxException.Reason> reasons = EnumSet.noneOf(DateTimeSyntaxException.Reason.class);
        Set<SpanSyntaxException.Reason> spanReasons = EnumSet.noneOf(SpanSyntaxException.Reason.class);
        int refusals = 0;
        for (List<String> texts : List.of(DATES, TIMES, DATE_TIMES, DURATIONS, PERIODS)) {
            for (String text : texts) {
                for (Parse parse : paths(texts)) {
                    for (RuntimeException refused : refusedEveryWay(text, parse)) {
                        if (refused instanceof DateTimeSyntaxException syntax) {
                            reasons.add(syntax.reason());
                        } else {
                            spanReasons.add(((SpanSyntaxException) refused).reason());
                        }
                        refusals++;
                    }
                }
            }
        }
        assertEquals(EnumSet.allOf(DateTimeSyntaxException.Reason.class), reasons);
        assertEquals(EnumSet.allOf(SpanSyntaxException.Reason.class), spanReasons);
        assertEquals(888, refusals);
    }

    @Test
    void noLengthRefusalHoldsTheText() {
        String longest = "PT" + "13579".repeat(20) + "S";
        String period = "P" + "24680".repeat(20) + "M";
        List<Object[]> refused = List.of(
                new Object[] {durations(DurationParser.ANY, true), longest},
                new Object[] {durations(Durations.parser().minLength(20).build(), false), "PT13H47M"},
                new Object[] {periods(PeriodParser.ANY, true), period},
                new Object[] {periods(Periods.parser().minLength(20).build(), false), "P13Y6M"});
        assertEquals(84, refusedByConstraint(refused));
    }

    @Test
    void noConstraintRefusalHoldsTheValue() {
        List<Object[]> refused = List.of(
                new Object[] {dates(Dates.parser().min(LocalDate.of(2000, 1, 1)).build(), false), "1987-06-15"},
                new Object[] {times(Times.parser().max(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC)).build(), false),
                    "13:47:58Z"},
                new Object[] {times(Times.parser().fractionDigits(2).build(), false), "13:47:58.135Z"},
                new Object[] {dateTimes(DateTimes.parser().min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0,
                        ZoneOffset.UTC)).build(), false), "1987-06-15T13:47:58Z"},
                new Object[] {durations(Durations.parser().multipleOf(Duration.ofMinutes(15)).build(), false),
                    "PT47M"},
                new Object[] {periods(Periods.parser().min(Period.ofYears(20)).build(), false), "P13Y6M"});
        assertEquals(108, refusedByConstraint(refused));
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
                new Object[] {(Executable) () -> Dates.text(LocalDate.of(12_345, 6, 15)), "+12345-06-15"},
                new Object[] {(Executable) () -> Times.text(OffsetTime.of(13, 47, 58, 0,
                        ZoneOffset.ofHoursMinutesSeconds(5, 0, 37))), "13:47:58+05:00:37"},
                new Object[] {(Executable) () -> DateTimes.text(OffsetDateTime.of(12_345, 6, 15, 13, 47, 58, 0,
                        ZoneOffset.UTC)), "+12345-06-15T13:47:58Z"},
                new Object[] {(Executable) () -> Durations.text(Durations.LONGEST.plusNanos(1)),
                    "PT2562047H47M16.854775808S"},
                new Object[] {(Executable) () -> Periods.text(Period.of(13, 6, 15)), "P13Y6M15D"},
                new Object[] {(Executable) () -> Periods.text(Period.ofYears(178_956_971)), "P178956971Y"})) {
            assertHoldsNothingOf((String) each[1], assertThrows(IllegalArgumentException.class, (Executable) each[0]));
        }
    }

    @Test
    void aMessageStatesTheReasonTheIndexAndTheLimitAlone() {
        assertEquals("expected a digit at index 6", message(() -> Dates.parse("1987-0x-15")));
        assertEquals("expected a digit at index 8", message(() -> Dates.parse("<<1987-0x-15>>", 2, 12)));
        byte[] octets = "<<1987-0x-15>>".getBytes(StandardCharsets.US_ASCII);
        assertEquals("expected a digit at index 8", message(() -> Dates.parse(octets, 2, 12)));
        assertEquals("the day at index 8 is outside its month", message(() -> Dates.parse("1987-02-30")));
        assertEquals("the text is longer than maxLength, 64 code points",
                message(() -> Durations.parse("PT" + "13579".repeat(20) + "S")));
        assertEquals("the date is before min 2000-01-01",
                message(() -> Dates.parser().min(LocalDate.of(2000, 1, 1)).build().parse("1987-06-15")));
        assertEquals("the value has no RFC 3339 text: its year is outside 0000 to 9999",
                message(() -> Dates.text(LocalDate.of(12_345, 6, 15))));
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
            } else if (!(answer instanceof Enum<?>) && !(answer instanceof Integer)) {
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
            return dates(DateParser.ANY, true);
        }
        if (texts == TIMES) {
            return times(TimeParser.ANY, true);
        }
        if (texts == DATE_TIMES) {
            return dateTimes(DateTimeParser.ANY, true);
        }
        return texts == DURATIONS ? durations(DurationParser.ANY, true) : periods(PeriodParser.ANY, true);
    }

    /** Each way a text reaches {@code parser}, and with {@code facade} the static entries that use it. */
    private static List<Parse> dates(DateParser parser, boolean facade) {
        DateReader<LocalDate> reader = parser.reader(LocalDate::of, DateRefusal.throwing());
        List<Parse> paths = new ArrayList<>(List.of(
                (text, from, to) -> text instanceof byte[] octets ? parser.parse(octets, from, to)
                        : parser.parse((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets ? reader.read(octets, from, to)
                        : reader.read((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets
                        ? parser.parse(octets, from, to, LocalDate::of, DateRefusal.of(
                                DateRefusal.<LocalDate>throwing()::syntax, DateRefusal.<LocalDate>throwing()::constraint))
                        : parser.parse((CharSequence) text, from, to, LocalDate::of, DateRefusal.throwing())));
        if (facade) {
            paths.add((text, from, to) -> text instanceof byte[] octets ? Dates.parse(octets, from, to)
                    : Dates.parse((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> times(TimeParser parser, boolean facade) {
        TimeReader<OffsetTime> reader = parser.reader(Times::of, TimeRefusal.throwing());
        List<Parse> paths = new ArrayList<>(List.of(
                (text, from, to) -> text instanceof byte[] octets ? parser.parse(octets, from, to)
                        : parser.parse((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets ? reader.read(octets, from, to)
                        : reader.read((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets
                        ? parser.parse(octets, from, to, Times::of, TimeRefusal.throwing())
                        : parser.parse((CharSequence) text, from, to, Times::of, TimeRefusal.throwing())));
        if (facade) {
            paths.add((text, from, to) -> text instanceof byte[] octets ? Times.parse(octets, from, to)
                    : Times.parse((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> dateTimes(DateTimeParser parser, boolean facade) {
        DateTimeReader<OffsetDateTime> reader = parser.reader(DateTimes::of, DateTimeRefusal.throwing());
        List<Parse> paths = new ArrayList<>(List.of(
                (text, from, to) -> text instanceof byte[] octets ? parser.parse(octets, from, to)
                        : parser.parse((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets ? reader.read(octets, from, to)
                        : reader.read((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets
                        ? parser.parse(octets, from, to, DateTimes::of, DateTimeRefusal.throwing())
                        : parser.parse((CharSequence) text, from, to, DateTimes::of, DateTimeRefusal.throwing())));
        if (facade) {
            paths.add((text, from, to) -> text instanceof byte[] octets ? DateTimes.parse(octets, from, to)
                    : DateTimes.parse((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> durations(DurationParser parser, boolean facade) {
        DurationReader<Duration> reader = parser.reader(Duration::ofSeconds, DurationRefusal.throwing());
        List<Parse> paths = new ArrayList<>(List.of(
                (text, from, to) -> text instanceof byte[] octets ? parser.parse(octets, from, to)
                        : parser.parse((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets ? reader.read(octets, from, to)
                        : reader.read((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets
                        ? parser.parse(octets, from, to, Duration::ofSeconds, DurationRefusal.throwing())
                        : parser.parse((CharSequence) text, from, to, Duration::ofSeconds,
                                DurationRefusal.throwing())));
        if (facade) {
            paths.add((text, from, to) -> text instanceof byte[] octets ? Durations.parse(octets, from, to)
                    : Durations.parse((CharSequence) text, from, to));
        }
        return paths;
    }

    private static List<Parse> periods(PeriodParser parser, boolean facade) {
        PeriodReader<Period> reader = parser.reader(Periods::of, PeriodRefusal.throwing());
        List<Parse> paths = new ArrayList<>(List.of(
                (text, from, to) -> text instanceof byte[] octets ? parser.parse(octets, from, to)
                        : parser.parse((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets ? reader.read(octets, from, to)
                        : reader.read((CharSequence) text, from, to),
                (text, from, to) -> text instanceof byte[] octets
                        ? parser.parse(octets, from, to, Periods::of, PeriodRefusal.throwing())
                        : parser.parse((CharSequence) text, from, to, Periods::of, PeriodRefusal.throwing())));
        if (facade) {
            paths.add((text, from, to) -> text instanceof byte[] octets ? Periods.parse(octets, from, to)
                    : Periods.parse((CharSequence) text, from, to));
        }
        return paths;
    }
}
