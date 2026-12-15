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
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The limits on a span's text: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds texts at the limits and
 * past them; what no case states is here.
 */
class LengthLimitTest {

    private static final DurationParser LONG_DURATIONS = Durations.parser().maxLength(512).build();
    private static final PeriodParser LONG_PERIODS = Periods.parser().maxLength(512).build();

    private static String answer(int from, Supplier<?> parse) {
        try {
            return "read " + parse.get();
        } catch (SpanSyntaxException e) {
            return e.reason() + " " + (e.index() - from);
        } catch (DurationConstraintException e) {
            assertEquals(Optional.empty(), e.duration());
            return e.constraint().name();
        } catch (PeriodConstraintException e) {
            assertEquals(Optional.empty(), e.period());
            return e.constraint().name();
        }
    }

    /** The rule with no shortcut: each code point's bytes, a lone surrogate being a code point of three. */
    private static int bytes(String text) {
        return text.codePoints().map(c -> c < 0x80 ? 1 : c < 0x800 ? 2 : c < 0x1_0000 ? 3 : 4).sum();
    }

    /** Spans and not, of every width of character, under lengths about their own, as text and as octets. */
    @Test
    void everyTextIsHeldToItsUtf8Bytes() {
        String[] pieces = {"1", "0", "D", "T1H", "Y", "2M", " ", "é", "߿", "ࠀ", "€", "￿", "😀", "\uD83D",
            "\uDE00"};
        Random random = new Random(14);
        for (int i = 0; i < 40_000; i++) {
            StringBuilder written = new StringBuilder(random.nextInt(8) == 0 ? "" : "P1");
            for (int n = random.nextInt(8); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? pieces.length : 6)]);
            }
            String text = written.toString();
            int bytes = bytes(text);
            int max = Math.max(1, bytes + random.nextInt(-3, 4));
            int min = Math.clamp(bytes + random.nextInt(-3, 4), 0, max);
            String refused = bytes < min ? "MIN_LENGTH" : bytes > max ? "MAX_LENGTH" : null;
            DurationParser durations = Durations.parser().minLength(min).maxLength(max).build();
            PeriodParser periods = Periods.parser().minLength(min).maxLength(max).build();
            String duration = refused != null ? refused : answer(0, () -> LONG_DURATIONS.parse(text));
            String period = refused != null ? refused : answer(0, () -> LONG_PERIODS.parse(text));
            String of = Quote.of(text) + ", " + bytes + " bytes, min " + min + ", max " + max;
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
                assertEquals(refused != null ? refused : answer(3, () -> LONG_DURATIONS.parse(octets, 3, 3 + bytes)),
                        answer(3, () -> durations.parse(octets, 3, 3 + bytes)), of);
                assertEquals(refused != null ? refused : answer(3, () -> LONG_PERIODS.parse(octets, 3, 3 + bytes)),
                        answer(3, () -> periods.parse(octets, 3, 3 + bytes)), of);
                assertEquals(duration.startsWith("read"), durations.isValid(octets, 3, 3 + bytes), of);
                assertEquals(period.startsWith("read"), periods.isValid(octets, 3, 3 + bytes), of);
            }
        }
    }

    /** A {@code P} and one character repeated, to {@code length}, that counts how many were read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final char repeated;
        private long read;

        Watched(int length, char repeated) {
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
            return index == 0 ? 'P' : repeated;
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the limit was copied");
        }
    }

    @Test
    void noCharacterIsReadOfATextOfMoreThanTheLimit() {
        for (int length : new int[] {65, 1 << 20, Integer.MAX_VALUE}) {
            for (char repeated : new char[] {'0', ' ', '\uD800'}) {
                Watched text = new Watched(length, repeated);
                assertFalse(Durations.isValid(text));
                assertFalse(Periods.isValid(text));
                assertEquals(Optional.empty(), Durations.tryParse(text));
                assertEquals(Optional.empty(), Periods.tryParse(text));
                assertEquals(0, text.read);
            }
        }
    }

    /** Each is read as often as one a character shorter is, but for that character, and the one past a third once more. */
    @Test
    void aTextOfUpToAThirdOfItsLimitIsNotCounted() {
        long[] read = new long[3];
        for (int i = 0; i < 3; i++) {
            Watched text = new Watched(20 + i, '0');
            assertFalse(Periods.isValid(text));
            read[i] = text.read;
        }
        assertEquals(read[0] + 1, read[1]);
        assertEquals(read[1] + 2, read[2]);
    }

    /** 43 characters of 127 bytes: 33 of them tell that they are past 106. */
    @Test
    void aTextIsCountedNoFurtherThanTheLimit() {
        Watched text = new Watched(43, '€');
        assertFalse(Durations.parser().maxLength(106).build().isValid(text));
        assertEquals(33, text.read);
    }

    @Test
    void aRefusalStatesTheLimitInForceAndQuotesTheRange() {
        DurationParser durations = Durations.parser().minLength(5).maxLength(6).build();
        assertEquals("\"PT1H30M\" is longer than maxLength, 6 UTF-8 bytes", assertThrows(
                DurationConstraintException.class, () -> durations.parse("PT1H30M")).getMessage());
        assertEquals("\"PT1H\" is shorter than minLength, 5 UTF-8 bytes", assertThrows(
                DurationConstraintException.class, () -> durations.parse("PT1H30M", 0, 4)).getMessage());
        PeriodParser periods = Periods.parser().minLength(5).maxLength(6).build();
        assertEquals("\"P100Y6M\" is longer than maxLength, 6 UTF-8 bytes", assertThrows(
                PeriodConstraintException.class, () -> periods.parse("P100Y6M")).getMessage());
        byte[] octets = "<P1Y>".getBytes(StandardCharsets.US_ASCII);
        assertEquals("\"P1Y\" is shorter than minLength, 5 UTF-8 bytes", assertThrows(
                PeriodConstraintException.class, () -> periods.parse(octets, 1, 4)).getMessage());
        String longer = "P" + "0".repeat(63) + "M";
        String message = "\"P" + "0".repeat(39) + "...\" is longer than maxLength, 64 UTF-8 bytes";
        assertEquals(message, assertThrows(DurationConstraintException.class, () -> Durations.parse(longer))
                .getMessage());
        assertEquals(message, assertThrows(PeriodConstraintException.class, () -> Periods.parse(longer)).getMessage());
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
        DurationParser durations = Durations.parser().minLength(4).maxLength(4).build();
        assertEquals(List.of(4, 4), List.of(durations.minLength(), durations.maxLength()));
        assertEquals(List.of(false, true, false), List.of(durations.isValid("P1D"), durations.isValid("P10D"),
                durations.isValid("P100D")));
        PeriodParser periods = Periods.parser().minLength(4).maxLength(4).build();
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
    void aValueIsWrittenWhateverALimitSays() {
        DurationParser durations = Durations.parser().maxLength(1).build();
        assertEquals(Optional.empty(), durations.violation(Durations.LONGEST));
        assertEquals(Optional.empty(), Periods.parser().maxLength(1).build().violation(Periods.of(18)));
        assertTrue(Durations.text(Durations.LONGEST.negated()).length() <= 64);
        assertTrue(Periods.text(Periods.of(Integer.MIN_VALUE)).length() <= 64);
    }

    @Test
    void theReadmeStatesTheLimits() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        List<String[]> rows = readme.lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | At most |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(2, rows.size());
        for (int i = 0; i < 2; i++) {
            int limit = number(rows.get(i)[2]);
            int most = number(rows.get(i)[3]);
            String unit = i == 0 ? "D" : "M";
            String atLimit = "P" + "0".repeat(limit - 3) + "1" + unit;
            String atMost = "P" + "0".repeat(most - 3) + "1" + unit;
            assertEquals(i == 0, Durations.isValid(atLimit));
            assertEquals(i == 1, Periods.isValid(atLimit));
            assertEquals("MAX_LENGTH", answer(0, () -> Durations.parse(atLimit + "1")));
            assertEquals("MAX_LENGTH", answer(0, () -> Periods.parse(atLimit + "1")));
            assertEquals(i == 0, Durations.parser().maxLength(most).build().isValid(atMost));
            assertEquals(i == 1, Periods.parser().maxLength(most).build().isValid(atMost));
            refused(0, most + 1);
        }
        assertTrue(readme.contains("of more than " + rows.get(0)[2].strip() + " UTF-8 bytes is refused for its"));
    }

    private static int number(String cell) {
        int number = Integer.parseInt(cell.strip());
        assertEquals(cell.strip(), String.format(Locale.ROOT, "%d", number));
        return number;
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("DurationParser longer = Durations.parser().maxLength(128).build();"));
        assertTrue(readme.contains("longer.parse(\"PT\" + \"0\".repeat(80) + \"90M\");"));
        String text = "PT" + "0".repeat(80) + "90M";
        assertEquals(Duration.ofMinutes(90), Durations.parser().maxLength(128).build().parse(text));
        assertEquals("MAX_LENGTH", answer(0, () -> Durations.parse(text)));
    }
}
