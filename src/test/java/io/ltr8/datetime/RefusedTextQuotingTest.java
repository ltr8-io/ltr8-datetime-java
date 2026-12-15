package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal's message holds nothing of the text but quotations by ltr8-unicode-units' {@link Quote#of}, each 40 code
 * points at most. The character at the index a refusal names is shown in quotes where it is printable ASCII and
 * otherwise named, by its code point, or of octets past ASCII as the octet it is.
 */
class RefusedTextQuotingTest {

    /**
     * Controls (U+0007, U+0085), a format character in the Basic Multilingual Plane (U+200B) and beyond it (U+E0001),
     * the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default ignorable: each
     * escaped. U+00E9 and the space separators U+00A0 and U+3000 are written as they are.
     */
    private static final String MIXED = "\u0007\u0085\u200B\uDB40\uDC01\u2028\u2029\uD800\u115F\u3164\uFFA0"
            + "\uDC00\u00E9\u00A0\u3000";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00\u00E9\u00A0\u3000\"";

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        for (String message : messages(MIXED)) {
            assertTrue(message.startsWith(QUOTED + " "), message);
        }
    }

    /** Of 45 characters of two {@code char}s, 40 are quoted and not 20. */
    @Test
    void aMessageQuotesFortyCodePointsWhateverTheirWidth() {
        for (String message : messages("\uD83D\uDE00".repeat(45))) {
            assertTrue(message.startsWith("\"" + "\uD83D\uDE00".repeat(40) + "...\" "), message);
        }
    }

    /** The character a refusal names is the code point at its index, a pair whole, and named where not ASCII. */
    @Test
    void aCharacterAtTheIndexIsNamedByItsCodePoint() {
        assertEquals("\"2026-01-\uD83D\uDE00\" has U+1F600 at index 8, where a digit belongs",
                assertThrows(DateTimeSyntaxException.class, () -> Dates.parse("2026-01-\uD83D\uDE00")).getMessage());
        assertEquals("\"2026-01-\\uD800\" has U+D800 at index 8, where a digit belongs",
                assertThrows(DateTimeSyntaxException.class, () -> Dates.parse("2026-01-\uD800")).getMessage());
        assertEquals("\"2026-01-01\u00FF\" has U+00FF at index 10, after its form is complete",
                assertThrows(DateTimeSyntaxException.class, () -> Dates.parse("2026-01-01\u00FF")).getMessage());
        assertEquals("\"P\\u0007\" has U+0007 at index 1, where a digit or 'T' belongs",
                assertThrows(SpanSyntaxException.class, () -> Durations.parse("P\u0007")).getMessage());
    }

    /**
     * Octets are quoted as the text UTF-8 decodes them to. An octet past ASCII is named as the octet it is, never as a
     * code point, which it is not: FF is not U+00FF. An octet of ASCII is the character it encodes.
     */
    @Test
    void octetsAreQuotedAsTheirTextAndAnOctetPastAsciiIsNamedAsAnOctet() {
        assertEquals("\"2026-01-01\uFFFD\" has the octet FF at index 10, after its form is complete",
                refusal(() -> Dates.parse(octets("2026-01-01", 0xFF), 0, 11)));
        byte[] accented = "2026-\u00E9".getBytes(StandardCharsets.UTF_8);
        assertEquals("\"2026-\u00E9\" has the octet C3 at index 5, where a digit belongs",
                refusal(() -> Dates.parse(accented, 0, accented.length)));
        assertEquals("\"P\uFFFD\" has the octet 80 at index 1, where a digit or 'T' belongs",
                refusal(() -> Durations.parse(octets("P", 0x80), 0, 2)));
        assertEquals("\"2026-01-01\\u0007\" has U+0007 at index 10, after its form is complete",
                refusal(() -> Dates.parse(octets("2026-01-01", 0x07), 0, 11)));
        byte[] cut = {'2', '0', '2', '6', '-', (byte) 0xE2, (byte) 0x82, '1'};
        assertEquals("\"2026-\uFFFD1\" has the octet E2 at index 5, where a digit belongs",
                refusal(() -> Dates.parse(cut, 0, cut.length)));
        byte[] longer = "P1\u00E9".getBytes(StandardCharsets.UTF_8);
        assertEquals("\"P1\u00E9\" is longer than maxLength, 3 UTF-8 bytes",
                refusal(() -> Periods.parser().maxLength(3).build().parse(longer, 0, longer.length)));
    }

    private static byte[] octets(String ascii, int last) {
        byte[] octets = Arrays.copyOf(ascii.getBytes(StandardCharsets.US_ASCII), ascii.length() + 1);
        octets[ascii.length()] = (byte) last;
        return octets;
    }

    private static String refusal(Executable parse) {
        return assertThrows(IllegalArgumentException.class, parse).getMessage();
    }

    /**
     * The text is refused after its 40th code point, for a character of none of the first 40, followed by others of
     * none: the message holds the quotation of the text and that of the character, and none of the others, by every
     * path.
     */
    @Test
    void aMessageHoldsNothingOfTheTextButItsQuotations() {
        String date = "2026-01-31" + " ".repeat(36) + "*#$%";
        String duration = "PT" + "0".repeat(44) + "*#$%";
        byte[] octets = duration.getBytes(StandardCharsets.US_ASCII);
        List<String> messages = new ArrayList<>();
        for (Executable parse : List.<Executable>of(
                () -> Durations.parse(duration),
                () -> Durations.parse(new StringBuilder(duration)),
                () -> Durations.parse(CharBuffer.wrap(duration)),
                () -> Durations.parse("x" + duration + "y", 1, 1 + duration.length()),
                () -> Durations.parse(octets, 0, octets.length),
                () -> Durations.parse(octets, 0, octets.length, Duration::ofSeconds, DurationRefusal.throwing()),
                () -> Periods.parse(duration),
                () -> Dates.parse(date),
                () -> Times.parse(date),
                () -> DateTimes.parse(date),
                () -> Durations.parser().maxLength(48).build().parse(duration + "+"),
                () -> Periods.parser().maxLength(48).build().parse(octets, 0, octets.length))) {
            messages.add(assertThrows(IllegalArgumentException.class, parse).getMessage());
        }
        for (String message : messages) {
            assertTrue(message.startsWith("\""), message);
            String rest = message.substring(message.indexOf("...\" ") + 5);
            for (char c : "#$%".toCharArray()) {
                assertFalse(rest.indexOf(c) >= 0, message);
            }
        }
        String quoted = "\"PT" + "0".repeat(38) + "...\"";
        assertEquals(quoted + " has '*' at index 46, where 'H', 'M', 'S' or '.' belongs", messages.get(0));
        assertEquals(messages.get(0), messages.get(4));
        assertEquals(quoted + " is longer than maxLength, 48 UTF-8 bytes", messages.get(10));
    }

    private static List<String> messages(String text) {
        return List.of(assertThrows(DateTimeSyntaxException.class, () -> Dates.parse(text)).getMessage(),
                assertThrows(IllegalArgumentException.class, () -> Durations.parse(text)).getMessage(),
                assertThrows(IllegalArgumentException.class, () -> Periods.parser().maxLength(1).build().parse(text))
                        .getMessage(),
                assertThrows(IllegalArgumentException.class,
                        () -> Durations.parse(CharBuffer.wrap("xy" + text + "z"), 2, 2 + text.length())).getMessage());
    }
}
