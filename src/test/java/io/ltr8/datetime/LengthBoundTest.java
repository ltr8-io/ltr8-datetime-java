package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The bounds on a span's text: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds texts at the bounds and
 * past them; what no case states is here.
 */
class LengthBoundTest {

    private static final DurationParser<Duration> LONG_DURATIONS = Durations.parser().maxLength(512).build();
    private static final PeriodParser<Period> LONG_PERIODS = Periods.parser().maxLength(512).build();

    private static String answer(int from, Supplier<?> parse) {
        try {
            return "read " + parse.get();
        } catch (SpanSyntaxException e) {
            return e.reason() + " " + (e.index() - from);
        } catch (SpanLimitException e) {
            return e.limit() + " " + (e.index() - from);
        } catch (DurationConstraintException e) {
            return e.constraint().name();
        } catch (PeriodConstraintException e) {
            return e.constraint().name();
        } catch (EpochSecondsConstraintException e) {
            return e.constraint().name();
        }
    }

    /** The rule with no shortcut: a pair one code point, and a lone surrogate one. */
    private static int points(String text) {
        return (int) text.codePoints().count();
    }

    /** Spans and not, of every width of character, under lengths about their own, as text and as octets. */
    @Test
    void everyTextIsHeldToItsCodePoints() {
        String[] pieces = {"1", "0", "D", "T1H", "Y", "2M", " ", "é", "߿", "ࠀ", "€", "￿", "😀", "\uD83D",
            "\uDE00"};
        Random random = new Random(14);
        for (int i = 0; i < 40_000; i++) {
            StringBuilder written = new StringBuilder(random.nextInt(8) == 0 ? "" : "P1");
            for (int n = random.nextInt(8); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? pieces.length : 6)]);
            }
            String text = written.toString();
            int points = points(text);
            int max = Math.max(1, points + random.nextInt(-3, 4));
            int min = Math.clamp(points + random.nextInt(-3, 4), 0, max);
            String refused = points < min ? "MIN_LENGTH" : points > max ? "MAX_LENGTH" : null;
            DurationParser<Duration> durations = Durations.parser().minLength(min).maxLength(max).build();
            PeriodParser<Period> periods = Periods.parser().minLength(min).maxLength(max).build();
            String duration = refused != null ? refused : answer(0, () -> LONG_DURATIONS.parse(text));
            String period = refused != null ? refused : answer(0, () -> LONG_PERIODS.parse(text));
            String of = Quote.of(text) + ", " + points + " code points, min " + min + ", max " + max;
            assertEquals(duration, answer(0, () -> durations.parse(text)), of);
            assertEquals(period, answer(0, () -> periods.parse(text)), of);
            assertEquals(duration.startsWith("read"), durations.isValid(text), of);
            assertEquals(period.startsWith("read"), periods.isValid(text), of);
            assertEquals(duration.startsWith("read"), durations.tryParse(text).isPresent(), of);
            assertEquals(period.startsWith("read"), periods.tryParse(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(duration, answer(1, () -> durations.parse(buffer, 1, 1 + text.length())), of);
            assertEquals(period, answer(1, () -> periods.parse(buffer, 1, 1 + text.length())), of);
            if (text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("€" + text + "€").getBytes(StandardCharsets.UTF_8);
                int end = 3 + text.getBytes(StandardCharsets.UTF_8).length;
                assertEquals(refused != null ? refused : answer(3, () -> LONG_DURATIONS.parse(octets, 3, end)),
                        answer(3, () -> durations.parse(octets, 3, end)), of);
                assertEquals(refused != null ? refused : answer(3, () -> LONG_PERIODS.parse(octets, 3, end)),
                        answer(3, () -> periods.parse(octets, 3, end)), of);
                assertEquals(duration.startsWith("read"), durations.isValid(octets, 3, end), of);
                assertEquals(period.startsWith("read"), periods.isValid(octets, 3, end), of);
            }
        }
    }

    /** A {@code P} and {@code repeated} over and over, to {@code length}, that counts how many were read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final String repeated;
        private long read;

        Watched(int length, String repeated) {
            this.length = length;
            this.repeated = repeated;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return index == 0 ? 'P' : repeated.charAt((index - 1) % repeated.length());
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the bound was copied");
        }
    }

    /** Two units are at least one code point, so a text of more than twice the bound is past it, read or not. */
    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheBoundInUnits() {
        for (int length : new int[] {129, 1 << 20, Integer.MAX_VALUE}) {
            for (String repeated : new String[] {"0", " ", "\uD800", "\uD83D\uDE00"}) {
                Watched text = new Watched(length, repeated);
                assertFalse(Durations.isValid(text));
                assertFalse(Periods.isValid(text));
                assertEquals(Optional.empty(), Durations.tryParse(text));
                assertEquals(Optional.empty(), Periods.tryParse(text));
                assertEquals(0, text.read);
            }
        }
    }

    /** A unit is at most one code point, so a text of up to the bound in units is not counted: the scan alone reads. */
    @Test
    void aTextOfUpToItsBoundInUnitsIsNotCounted() {
        long[] read = new long[4];
        for (int i = 0; i < 4; i++) {
            Watched text = new Watched(62 + i, "0");
            assertFalse(Periods.isValid(text));
            read[i] = text.read;
        }
        assertEquals(read[0] + 1, read[1]);
        assertEquals(read[1] + 1, read[2]);
        // One unit past it, no pair is found before the last unit, and the text is refused unscanned.
        assertEquals(64, read[3]);
    }

    /**
     * Between the bound and twice it, a text is read only until what is left can change nothing. Of 100 units at a
     * bound of 64, 36 pairs would bring it to the bound: after 29 units of no pair, the 71 left hold too few, and the
     * text is refused; of pairs, the count reads the 73 units that hold the 36, and the text is then scanned.
     */
    @Test
    void aTextIsCountedNoFurtherThanTells() {
        DurationParser<Duration> durations = Durations.parser().maxLength(64).build();
        for (String repeated : new String[] {"0", "\u20AC"}) {
            Watched text = new Watched(100, repeated);
            assertEquals("MAX_LENGTH", answer(0, () -> durations.parse(text)));
            text.read = 0;
            assertFalse(durations.isValid(text));
            assertEquals(29, text.read);
        }
        Watched pairs = new Watched(100, "\uD83D\uDE00");
        assertFalse(durations.isValid(pairs));
        Watched scanned = new Watched(64, "\uD83D\uDE00");
        assertFalse(durations.isValid(scanned));
        assertEquals(73 + scanned.read, pairs.read);
    }

    /**
     * Octets count one a character of their UTF-8 and one a maximal subpart of an ill-formed sequence: {@code E2 82},
     * a character cut short, is one, and {@code ED A0 80}, the octets of an encoded surrogate, three.
     */
    @Test
    void octetsCountOneACharacterAndOneAMaximalSubpart() {
        byte[] octets = {'P', '1', (byte) 0xC3, (byte) 0xA9, (byte) 0xE2, (byte) 0x82, (byte) 0xED, (byte) 0xA0,
            (byte) 0x80};
        for (int each = 1; each <= 9; each++) {
            int length = each;
            String expected = length < 7 ? "MAX_LENGTH" : "DESIGNATOR 2";
            assertEquals(expected, answer(0, () -> Periods.parser().maxLength(length).build().parse(octets, 0, 9)));
            assertEquals(expected, answer(0, () -> Durations.parser().maxLength(length).build().parse(octets, 0, 9)));
            String least = length > 7 ? "MIN_LENGTH" : "DESIGNATOR 2";
            assertEquals(least, answer(0, () -> Periods.parser().minLength(length).maxLength(9).build()
                    .parse(octets, 0, 9)));
        }
    }

    @Test
    void aRefusalStatesTheBoundInForceAndNothingOfTheText() {
        DurationParser<Duration> durations = Durations.parser().minLength(5).maxLength(6).build();
        assertEquals("the text is longer than maxLength, 6 code points", assertThrows(
                DurationConstraintException.class, () -> durations.parse("PT1H30M")).getMessage());
        assertEquals("the text is shorter than minLength, 5 code points", assertThrows(
                DurationConstraintException.class, () -> durations.parse("PT1H30M", 0, 4)).getMessage());
        PeriodParser<Period> periods = Periods.parser().minLength(5).maxLength(6).build();
        assertEquals("the text is longer than maxLength, 6 code points", assertThrows(
                PeriodConstraintException.class, () -> periods.parse("P100Y6M")).getMessage());
        assertEquals(-1, assertThrows(DateConstraintException.class,
                () -> Dates.parser().min(LocalDate.of(2026, 1, 1)).build().parse("2025-12-31")).bound());
        assertEquals(-1, assertThrows(TimeConstraintException.class,
                () -> Times.parser().fractionDigits(0).build().parse("10:15:30.5Z")).bound());
        assertEquals(-1, assertThrows(DateTimeConstraintException.class,
                () -> DateTimes.parser().fractionDigits(0).build().parse("2026-01-31T10:15:30.5Z")).bound());
        byte[] octets = "<P1Y>".getBytes(StandardCharsets.US_ASCII);
        assertEquals("the text is shorter than minLength, 5 code points", assertThrows(
                PeriodConstraintException.class, () -> periods.parse(octets, 1, 4)).getMessage());
        String longer = "P" + "0".repeat(63) + "M";
        String message = "the text is longer than maxLength, 64 code points";
        assertEquals(message, assertThrows(DurationConstraintException.class, () -> Durations.parse(longer))
                .getMessage());
        assertEquals(message, assertThrows(PeriodConstraintException.class, () -> Periods.parse(longer)).getMessage());
    }

    /** A length refusal carries its bound as data; a refusal of a value, of a date, a time or a date-time, -1. */
    @Test
    void aLengthRefusalCarriesItsBoundAndARefusalOfTheValueNone() {
        String longest = "P" + "0".repeat(511) + "1D";
        assertEquals(512, assertThrows(DurationConstraintException.class,
                () -> Durations.parser().maxLength(512).build().parse(longest)).bound());
        assertEquals(64, assertThrows(DurationConstraintException.class, () -> Durations.parse(longest)).bound());
        assertEquals(64, assertThrows(PeriodConstraintException.class, () -> Periods.parse(longest)).bound());
        assertEquals(5, assertThrows(DurationConstraintException.class,
                () -> Durations.parser().minLength(5).build().parse("P1D")).bound());
        assertEquals(5, assertThrows(PeriodConstraintException.class,
                () -> Periods.parser().minLength(5).build().parse("P1Y")).bound());
        assertEquals(-1, assertThrows(DurationConstraintException.class,
                () -> Durations.parser().multipleOf(Duration.ofMinutes(15)).build().parse("PT10M")).bound());
        assertEquals(-1, assertThrows(DurationConstraintException.class,
                () -> Durations.parser().fractionDigits(0).build().parse("PT0.5S")).bound());
        assertEquals(-1, assertThrows(PeriodConstraintException.class,
                () -> Periods.parser().max(Period.ofYears(1)).build().parse("P2Y")).bound());
        assertEquals(-1, assertThrows(DateConstraintException.class,
                () -> Dates.parser().min(LocalDate.of(2026, 1, 1)).build().parse("2025-12-31")).bound());
        assertEquals(-1, assertThrows(TimeConstraintException.class,
                () -> Times.parser().fractionDigits(0).build().parse("10:15:30.5Z")).bound());
        assertEquals(-1, assertThrows(DateTimeConstraintException.class,
                () -> DateTimes.parser().fractionDigits(0).build().parse("2026-01-31T10:15:30.5Z")).bound());
        byte[] octets = "<P1Y>".getBytes(StandardCharsets.US_ASCII);
        assertEquals(5, assertThrows(PeriodConstraintException.class,
                () -> Periods.parser().minLength(5).build().parse(octets, 1, 4)).bound());
    }

    @Test
    void lengthsThatAdmitNothingOrPastTheGreatestAreRefused() {
        assertEquals(List.of("minLength is negative: -1", "minLength is negative: -1"), refused(-1, 64));
        for (int max : new int[] {-1, 0, 513}) {
            String message = "maxLength is " + max + ", and is from 1 to 512";
            assertEquals(List.of(message, message), refused(0, max));
        }
        String message = "minLength, 6, is greater than maxLength, 5";
        assertEquals(List.of(message, message), refused(6, 5));
        message = "minLength, 65, is greater than maxLength, 64";
        assertEquals(message, assertThrows(IllegalArgumentException.class, Durations.parser().minLength(65)::build)
                .getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class, Periods.parser().minLength(65)::build)
                .getMessage());
        DurationParser<Duration> durations = Durations.parser().minLength(4).maxLength(4).build();
        assertEquals(List.of(4, 4), List.of(durations.minLength(), durations.maxLength()));
        assertEquals(List.of(false, true, false), List.of(durations.isValid("P1D"), durations.isValid("P10D"),
                durations.isValid("P100D")));
        PeriodParser<Period> periods = Periods.parser().minLength(4).maxLength(4).build();
        assertEquals(List.of(4, 4), List.of(periods.minLength(), periods.maxLength()));
        assertEquals(List.of(false, true, false), List.of(periods.isValid("P1Y"), periods.isValid("P10Y"),
                periods.isValid("P100Y")));
        assertEquals(List.of(0, 64, 0, 64), List.of(DurationParser.ANY.minLength(), DurationParser.ANY.maxLength(),
                PeriodParser.ANY.minLength(), PeriodParser.ANY.maxLength()));
    }

    private static List<String> refused(int min, int max) {
        return List.of(
                assertThrows(IllegalArgumentException.class, Durations.parser().minLength(min).maxLength(max)::build)
                        .getMessage(),
                assertThrows(IllegalArgumentException.class, Periods.parser().minLength(min).maxLength(max)::build)
                        .getMessage());
    }

    /** No value's text is past the default, and a length is no option a value breaks. */
    @Test
    void aValueIsWrittenWhateverABoundSays() {
        DurationParser<Duration> durations = Durations.parser().maxLength(1).build();
        assertEquals(Optional.empty(), durations.violation(Durations.LONGEST));
        assertEquals(Optional.empty(), Periods.parser().maxLength(1).build().violation(Periods.of(18)));
        assertTrue(Durations.text(Durations.LONGEST.negated()).length() <= 64);
        assertTrue(Periods.text(Periods.of(Integer.MIN_VALUE)).length() <= 64);
    }

    @Test
    void theReadmeStatesTheBounds() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        List<String[]> rows = readme.lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | At most |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(3, rows.size());
        int count = number(rows.get(2)[2]);
        int countMost = number(rows.get(2)[3]);
        EpochSecondsParser<Instant> zeros = EpochSeconds.parser().allowLeadingZeros(true).build();
        assertTrue(zeros.isValid("0".repeat(count - 1) + "1"));
        assertEquals("MAX_LENGTH", answer(0, () -> zeros.parse("0".repeat(count) + "1")));
        assertTrue(EpochSeconds.parser().allowLeadingZeros(true).maxLength(countMost).build()
                .isValid("0".repeat(countMost - 1) + "1"));
        assertThrows(IllegalArgumentException.class, () -> EpochSeconds.parser().maxLength(countMost + 1).build());
        for (int i = 0; i < 2; i++) {
            int bound = number(rows.get(i)[2]);
            int most = number(rows.get(i)[3]);
            String unit = i == 0 ? "D" : "M";
            String atBound = "P" + "0".repeat(bound - 3) + "1" + unit;
            String atMost = "P" + "0".repeat(most - 3) + "1" + unit;
            assertEquals(i == 0, Durations.isValid(atBound));
            assertEquals(i == 1, Periods.isValid(atBound));
            assertEquals("MAX_LENGTH", answer(0, () -> Durations.parse(atBound + "1")));
            assertEquals("MAX_LENGTH", answer(0, () -> Periods.parse(atBound + "1")));
            assertEquals(i == 0, Durations.parser().maxLength(most).build().isValid(atMost));
            assertEquals(i == 1, Periods.parser().maxLength(most).build().isValid(atMost));
            refused(0, most + 1);
        }
        assertTrue(readme.contains("of more than " + rows.get(0)[2].strip() + " code points is refused for its"));
    }

    private static int number(String cell) {
        int number = Integer.parseInt(cell.strip());
        assertEquals(cell.strip(), String.format(Locale.ROOT, "%d", number));
        return number;
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("DurationParser<Duration> longer = Durations.parser().maxLength(128).build();"));
        assertTrue(readme.contains("longer.parse(\"PT\" + \"0\".repeat(80) + \"90M\");"));
        String text = "PT" + "0".repeat(80) + "90M";
        assertEquals(Duration.ofMinutes(90), Durations.parser().maxLength(128).build().parse(text));
        assertEquals("MAX_LENGTH", answer(0, () -> Durations.parse(text)));
    }
}
