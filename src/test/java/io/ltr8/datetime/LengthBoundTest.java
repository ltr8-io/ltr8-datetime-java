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

    private static final DurationFormat LONG_DURATIONS = DurationFormat.builder().maxLength(512).build();
    private static final PeriodFormat LONG_PERIODS = PeriodFormat.builder().maxLength(512).build();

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
            DurationFormat durations = DurationFormat.builder().minLength(min).maxLength(max).build();
            PeriodFormat periods = PeriodFormat.builder().minLength(min).maxLength(max).build();
            String duration = refused != null ? refused : answer(0, () -> LONG_DURATIONS.readDuration(text));
            String period = refused != null ? refused : answer(0, () -> LONG_PERIODS.readPeriod(text));
            String of = Quote.of(text) + ", " + points + " code points, min " + min + ", max " + max;
            assertEquals(duration, answer(0, () -> durations.readDuration(text)), of);
            assertEquals(period, answer(0, () -> periods.readPeriod(text)), of);
            assertEquals(duration.startsWith("read"), durations.isValid(text), of);
            assertEquals(period.startsWith("read"), periods.isValid(text), of);
            assertEquals(duration.startsWith("read"), durations.tryReadDuration(text).isPresent(), of);
            assertEquals(period.startsWith("read"), periods.tryReadPeriod(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(duration, answer(1, () -> durations.readDuration(buffer, 1, 1 + text.length())), of);
            assertEquals(period, answer(1, () -> periods.readPeriod(buffer, 1, 1 + text.length())), of);
            if (text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("€" + text + "€").getBytes(StandardCharsets.UTF_8);
                int end = 3 + text.getBytes(StandardCharsets.UTF_8).length;
                assertEquals(refused != null ? refused : answer(3, () -> LONG_DURATIONS.readDuration(octets, 3, end)),
                        answer(3, () -> durations.readDuration(octets, 3, end)), of);
                assertEquals(refused != null ? refused : answer(3, () -> LONG_PERIODS.readPeriod(octets, 3, end)),
                        answer(3, () -> periods.readPeriod(octets, 3, end)), of);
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
    void aFigureOptionIsALongAndBuildRefusesOneOutOfRangeWithoutNarrowingIt() {
        long wide = (1L << 32) + 64;
        List<Runnable> builds = List.of(
                () -> DurationFormat.builder().maxLength(wide).build(),
                () -> DurationFormat.builder().minLength(Long.MIN_VALUE).build(),
                () -> PeriodFormat.builder().maxLength(Long.MAX_VALUE).build(),
                () -> EpochSecondsFormat.builder().maxLength(wide).build(),
                () -> EpochSecondsFormat.builder().maxDigits(wide).build(),
                () -> TimeFormat.builder().fractionDigits((1L << 32) + 3).build(),
                () -> DateTimeFormat.builder().fractionDigits(Long.MIN_VALUE).build(),
                () -> DurationFormat.builder().fractionDigits(wide).build());
        for (Runnable build : builds) {
            String message = assertThrows(IllegalArgumentException.class, build::run).getMessage();
            assertTrue(message.contains(Long.toString(wide)) || message.contains("9223372036854775807")
                    || message.contains("-9223372036854775808") || message.contains("4294967299"), message);
        }
        assertEquals(512L, EpochSecondsFormat.builder().maxLength(512L).build().maxLength());
    }

    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheBoundInUnits() {
        for (int length : new int[] {129, 1 << 20, Integer.MAX_VALUE}) {
            for (String repeated : new String[] {"0", " ", "\uD800", "\uD83D\uDE00"}) {
                Watched text = new Watched(length, repeated);
                assertFalse(DurationFormat.STANDARD.isValid(text));
                assertFalse(PeriodFormat.STANDARD.isValid(text));
                assertEquals(Optional.empty(), DurationFormat.STANDARD.tryReadDuration(text));
                assertEquals(Optional.empty(), PeriodFormat.STANDARD.tryReadPeriod(text));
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
            assertFalse(PeriodFormat.STANDARD.isValid(text));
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
        DurationFormat durations = DurationFormat.builder().maxLength(64).build();
        for (String repeated : new String[] {"0", "\u20AC"}) {
            Watched text = new Watched(100, repeated);
            assertEquals("MAX_LENGTH", answer(0, () -> durations.readDuration(text)));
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
            assertEquals(expected, answer(0,
                    () -> PeriodFormat.builder().maxLength(length).build().readPeriod(octets, 0, 9)));
            assertEquals(expected, answer(0,
                    () -> DurationFormat.builder().maxLength(length).build().readDuration(octets, 0, 9)));
            String least = length > 7 ? "MIN_LENGTH" : "DESIGNATOR 2";
            assertEquals(least, answer(0, () -> PeriodFormat.builder().minLength(length).maxLength(9).build()
                    .readPeriod(octets, 0, 9)));
        }
    }

    @Test
    void aRefusalStatesTheBoundInForceAndNothingOfTheText() {
        DurationFormat durations = DurationFormat.builder().minLength(5).maxLength(6).build();
        assertEquals("the text is longer than maxLength, 6 code points", assertThrows(
                DurationConstraintException.class, () -> durations.readDuration("PT1H30M")).getMessage());
        assertEquals("the text is shorter than minLength, 5 code points", assertThrows(
                DurationConstraintException.class, () -> durations.readDuration("PT1H30M", 0, 4)).getMessage());
        PeriodFormat periods = PeriodFormat.builder().minLength(5).maxLength(6).build();
        assertEquals("the text is longer than maxLength, 6 code points", assertThrows(
                PeriodConstraintException.class, () -> periods.readPeriod("P100Y6M")).getMessage());
        assertEquals(-1, assertThrows(DateConstraintException.class,
                () -> DateFormat.builder().min(LocalDate.of(2026, 1, 1)).build().readLocalDate("2025-12-31")).bound());
        assertEquals(2, assertThrows(TimeConstraintException.class,
                () -> TimeFormat.builder().fractionDigits(2).build().readOffsetTime("10:15:30.555Z")).bound());
        assertEquals(2, assertThrows(DateTimeConstraintException.class,
                () -> DateTimeFormat.builder().fractionDigits(2).build().readOffsetDateTime("2026-01-31T10:15:30.555Z"))
                .bound());
        byte[] octets = "<P1Y>".getBytes(StandardCharsets.US_ASCII);
        assertEquals("the text is shorter than minLength, 5 code points", assertThrows(
                PeriodConstraintException.class, () -> periods.readPeriod(octets, 1, 4)).getMessage());
        String longer = "P" + "0".repeat(63) + "M";
        String message = "the text is longer than maxLength, 64 code points";
        assertEquals(message, assertThrows(
                DurationConstraintException.class, () -> DurationFormat.STANDARD.readDuration(longer))
                .getMessage());
        assertEquals(message, assertThrows(
                PeriodConstraintException.class, () -> PeriodFormat.STANDARD.readPeriod(longer)).getMessage());
    }

    /**
     * A length refusal carries its bound as data, and so does a refusal for {@code fractionDigits}, a whole number; a
     * refusal for a bound held in the value's own type, a date, a time, a date-time, a duration or a period, -1.
     */
    @Test
    void aLengthRefusalCarriesItsBoundAndARefusalOfTheValueNone() {
        String longest = "P" + "0".repeat(511) + "1D";
        assertEquals(512, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().maxLength(512).build().readDuration(longest)).bound());
        assertEquals(64, assertThrows(
                DurationConstraintException.class, () -> DurationFormat.STANDARD.readDuration(longest)).bound());
        assertEquals(64, assertThrows(
                PeriodConstraintException.class, () -> PeriodFormat.STANDARD.readPeriod(longest)).bound());
        assertEquals(5, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().minLength(5).build().readDuration("P1D")).bound());
        assertEquals(5, assertThrows(PeriodConstraintException.class,
                () -> PeriodFormat.builder().minLength(5).build().readPeriod("P1Y")).bound());
        assertEquals(-1, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).build().readDuration("PT10M")).bound(
                ));
        assertEquals(2, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().fractionDigits(2).build().readDuration("PT0.555S")).bound());
        assertEquals(0, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().fractionDigits(0).build().readDuration("PT0.5S")).bound());
        assertEquals(-1, assertThrows(PeriodConstraintException.class,
                () -> PeriodFormat.builder().max(Period.ofYears(1)).build().readPeriod("P2Y")).bound());
        assertEquals(-1, assertThrows(DateConstraintException.class,
                () -> DateFormat.builder().min(LocalDate.of(2026, 1, 1)).build().readLocalDate("2025-12-31")).bound());
        assertEquals(2, assertThrows(TimeConstraintException.class,
                () -> TimeFormat.builder().fractionDigits(2).build().readOffsetTime("10:15:30.555Z")).bound());
        assertEquals(2, assertThrows(DateTimeConstraintException.class,
                () -> DateTimeFormat.builder().fractionDigits(2).build().readOffsetDateTime("2026-01-31T10:15:30.555Z"))
                .bound());
        byte[] octets = "<P1Y>".getBytes(StandardCharsets.US_ASCII);
        assertEquals(5, assertThrows(PeriodConstraintException.class,
                () -> PeriodFormat.builder().minLength(5).build().readPeriod(octets, 1, 4)).bound());
    }

    /**
     * A refusal for a length, thrown by a read or a write, carries the count its text was held to: of a read, the text's
     * code points, a pair one and of octets a maximal subpart one; of a write, the text the write would have written.
     * A refusal for any other constraint carries -1.
     */
    @Test
    void aLengthRefusalCarriesTheCountOfItsText() {
        String longest = "P" + "0".repeat(511) + "1D";
        assertEquals(514, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().maxLength(512).build().readDuration(longest)).count());
        assertEquals(514, assertThrows(
                PeriodConstraintException.class, () -> PeriodFormat.STANDARD.readPeriod(longest)).count());
        assertEquals(3, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().minLength(5).build().readDuration("P1D")).count());
        String pairs = "P" + "\uD83D\uDE00".repeat(64);
        DurationConstraintException ofPairs = assertThrows(DurationConstraintException.class,
                () -> DurationFormat.STANDARD.readDuration(pairs));
        assertEquals(65, ofPairs.count());
        assertEquals(64, ofPairs.bound());
        byte[] subparts = new byte[66];
        java.util.Arrays.fill(subparts, (byte) 0xE2);
        assertEquals(66, assertThrows(EpochSecondsConstraintException.class,
                () -> EpochSecondsFormat.STANDARD.readLong(subparts, 0, subparts.length)).count());
        assertEquals(5, assertThrows(DurationConstraintException.class,
                () -> written(s -> DurationFormat.builder().maxLength(3).build().write(s, Duration.ofDays(1)))).count());
        assertEquals(3, assertThrows(PeriodConstraintException.class,
                () -> written(s -> PeriodFormat.builder().minLength(4).build().write(s, Period.ofMonths(12)))).count());
        assertEquals(11, assertThrows(EpochSecondsConstraintException.class,
                () -> written(s -> EpochSecondsFormat.builder().maxLength(10).build().write(s, -1_700_000_000L)))
                .count());
        assertEquals(4, assertThrows(DurationConstraintException.class,
                () -> written(s -> DurationFormat.builder().maxLength(3).build().write(s, "PT1H"))).count());
        assertEquals(-1, assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).build().readDuration("PT10M")).count(
                ));
        assertEquals(-1, assertThrows(PeriodConstraintException.class,
                () -> PeriodFormat.builder().max(Period.ofYears(1)).build().readPeriod("P2Y")).count());
        assertEquals(-1, assertThrows(EpochSecondsConstraintException.class,
                () -> EpochSecondsFormat.STANDARD.readLong("253402300800")).count());
        assertEquals(-1, assertThrows(EpochSecondsConstraintException.class,
                () -> written(s -> EpochSecondsFormat.STANDARD.write(s, 253_402_300_800L))).count());
    }

    private static String written(java.util.function.Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder();
        write.accept(sink);
        return sink.toString();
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
        assertEquals(message, assertThrows(
                IllegalArgumentException.class, DurationFormat.builder().minLength(65)::build)
                .getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class, PeriodFormat.builder().minLength(65)::build)
                .getMessage());
        DurationFormat durations = DurationFormat.builder().minLength(4).maxLength(4).build();
        assertEquals(List.of(4L, 4L), List.of(durations.minLength(), durations.maxLength()));
        assertEquals(List.of(false, true, false), List.of(durations.isValid("P1D"), durations.isValid("P10D"),
                durations.isValid("P100D")));
        PeriodFormat periods = PeriodFormat.builder().minLength(4).maxLength(4).build();
        assertEquals(List.of(4L, 4L), List.of(periods.minLength(), periods.maxLength()));
        assertEquals(List.of(false, true, false), List.of(periods.isValid("P1Y"), periods.isValid("P10Y"),
                periods.isValid("P100Y")));
        assertEquals(List.of(0L, 64L, 0L, 64L), List.of(
                DurationFormat.STANDARD.minLength(), DurationFormat.STANDARD.maxLength(),
                PeriodFormat.STANDARD.minLength(), PeriodFormat.STANDARD.maxLength()));
    }

    private static List<String> refused(int min, int max) {
        return List.of(
                assertThrows(IllegalArgumentException.class, DurationFormat.builder().minLength(min).maxLength(
                max)::build)
                        .getMessage(),
                assertThrows(IllegalArgumentException.class, PeriodFormat.builder().minLength(min).maxLength(
                max)::build)
                        .getMessage());
    }

    /**
     * No value's text is past the default, and a write of a value judges the length of the text it would make.
     */
    @Test
    void aValuesWriteIsJudgedByTheLengthOfTheTextItWouldMake() {
        DurationFormat durations = DurationFormat.builder().maxLength(1).build();
        assertEquals(Optional.of(DurationConstraintException.Constraint.MAX_LENGTH),
                Broken.of(out -> durations.write(out, SpanText.LONGEST)));
        assertEquals(Optional.of(DurationConstraintException.Constraint.MIN_LENGTH),
                Broken.of(out -> DurationFormat.builder().minLength(5).build().write(out, Duration.ofSeconds(1))));
        assertEquals(Optional.empty(),
                Broken.of(out -> DurationFormat.builder().minLength(4).build().write(out, 1, 0)));
        assertEquals(Optional.of(PeriodConstraintException.Constraint.MAX_LENGTH),
                Broken.of(out -> PeriodFormat.builder().maxLength(4).build().write(out, Periods.of(18))));
        assertEquals(Optional.empty(), Broken.of(out -> PeriodFormat.builder().maxLength(5).build().write(out, 18)));
        assertEquals(Optional.empty(),
                Broken.of(out -> DurationFormat.STANDARD.write(out, SpanText.LONGEST.negated())));
        assertEquals(Optional.empty(), Broken.of(out -> PeriodFormat.STANDARD.write(out, Integer.MIN_VALUE)));
        DurationFormat five = DurationFormat.builder().minLength(5).build();
        assertEquals(Optional.of(DurationConstraintException.Constraint.MIN_LENGTH),
                Broken.of(out -> five.write(out, five.readDuration("PT05S"))));
        assertTrue(Written.duration(SpanText.LONGEST.negated()).length() <= 64);
        assertTrue(Written.period(Periods.of(Integer.MIN_VALUE)).length() <= 64);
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
        EpochSecondsFormat zeros = EpochSecondsFormat.builder().allowLeadingZeros(true).build();
        assertTrue(zeros.isValid("0".repeat(count - 1) + "1"));
        assertEquals("MAX_LENGTH", answer(0, () -> zeros.readInstant("0".repeat(count) + "1")));
        assertTrue(EpochSecondsFormat.builder().allowLeadingZeros(true).maxLength(countMost).build()
                .isValid("0".repeat(countMost - 1) + "1"));
        assertThrows(IllegalArgumentException.class, () -> EpochSecondsFormat.builder().maxLength(countMost + 1).build(
                ));
        for (int i = 0; i < 2; i++) {
            int bound = number(rows.get(i)[2]);
            int most = number(rows.get(i)[3]);
            String unit = i == 0 ? "D" : "M";
            String atBound = "P" + "0".repeat(bound - 3) + "1" + unit;
            String atMost = "P" + "0".repeat(most - 3) + "1" + unit;
            assertEquals(i == 0, DurationFormat.STANDARD.isValid(atBound));
            assertEquals(i == 1, PeriodFormat.STANDARD.isValid(atBound));
            assertEquals("MAX_LENGTH", answer(0, () -> DurationFormat.STANDARD.readDuration(atBound + "1")));
            assertEquals("MAX_LENGTH", answer(0, () -> PeriodFormat.STANDARD.readPeriod(atBound + "1")));
            assertEquals(i == 0, DurationFormat.builder().maxLength(most).build().isValid(atMost));
            assertEquals(i == 1, PeriodFormat.builder().maxLength(most).build().isValid(atMost));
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
        assertTrue(readme.contains("DurationFormat longer = DurationFormat.builder().maxLength(128).build();"));
        assertTrue(readme.contains("longer.readDuration(\"PT\" + \"0\".repeat(80) + \"90M\");"));
        String text = "PT" + "0".repeat(80) + "90M";
        assertEquals(Duration.ofMinutes(90), DurationFormat.builder().maxLength(128).build().readDuration(text));
        assertEquals("MAX_LENGTH", answer(0, () -> DurationFormat.STANDARD.readDuration(text)));
    }
}
