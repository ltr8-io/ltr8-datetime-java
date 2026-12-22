package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.datetime.EpochSecondsConstraintException.Constraint;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A count of seconds from the epoch, held to an oracle of its own written from the grammar, {@code ["-"] 1*DIGIT},
 * and the options: what every read answers, in each of its three answers, for every text of a sweep under every set
 * of options, through every holder of text the library reads.
 */
class EpochSecondsTest {

    private static final long WIDEST = 999_999_999_999_999L;
    private static final long LEAST = -62_167_219_200L;
    private static final long GREATEST = 253_402_300_799L;
    private static final BigInteger PAST = BigInteger.TEN.pow(16);
    private static final Pattern FORM = Pattern.compile("(-?)([0-9]*)");

    /** What the oracle answers: a count, a reason's index, or a constraint and its figure. */
    private record Answer(BigInteger count, int digitAt, Constraint constraint, int bound) {

        static Answer count(BigInteger count) {
            return new Answer(count, -1, null, -1);
        }

        static Answer digit(int index) {
            return new Answer(null, index, null, -1);
        }

        static Answer constraint(Constraint constraint, int bound) {
            return new Answer(null, -1, constraint, bound);
        }

        boolean accepted() {
            return count != null;
        }
    }

    /** The options a sweep is asked under, as the oracle reads them. */
    private record Options(boolean leadingZeros, int minLength, int maxLength, Long min, Long exclusiveMin, Long max,
            Long exclusiveMax, int maxDigits) {

        Options(boolean leadingZeros, int minLength, int maxLength, Long min, Long exclusiveMin, Long max,
                Long exclusiveMax) {
            this(leadingZeros, minLength, maxLength, min, exclusiveMin, max, exclusiveMax, 0);
        }

        static Options none() {
            return new Options(false, 0, 64, null, null, null, null);
        }

        EpochSecondsParser.Builder<Instant> builder() {
            EpochSecondsParser.Builder<Instant> builder = EpochSeconds.parser();
            if (leadingZeros) {
                builder.allowLeadingZeros(true);
            }
            if (minLength != 0) {
                builder.minLength(minLength);
            }
            if (maxLength != 64) {
                builder.maxLength(maxLength);
            }
            if (min != null) {
                builder.min(min);
            }
            if (exclusiveMin != null) {
                builder.exclusiveMin(exclusiveMin);
            }
            if (max != null) {
                builder.max(max);
            }
            if (exclusiveMax != null) {
                builder.exclusiveMax(exclusiveMax);
            }
            if (maxDigits != 0) {
                builder.maxDigits(maxDigits);
            }
            return builder;
        }

        /** The grammar and the options, judged with none of the library's code: lengths, form, bounds. */
        Answer judge(String text) {
            int length = text.codePointCount(0, text.length());
            if (length < minLength) {
                return Answer.constraint(Constraint.MIN_LENGTH, minLength);
            }
            if (length > maxLength) {
                return Answer.constraint(Constraint.MAX_LENGTH, maxLength);
            }
            Matcher m = FORM.matcher(text);
            assertTrue(m.lookingAt());
            int sign = m.group(1).length();
            String digits = m.group(2);
            if (digits.isEmpty()) {
                return Answer.digit(sign);
            }
            if (!leadingZeros && digits.charAt(0) == '0' && text.length() > sign + 1) {
                return Answer.digit(sign + 1);
            }
            // Every digit written is counted, leading zeros among them, and the sign is not.
            if (maxDigits != 0 && digits.length() > maxDigits) {
                return Answer.digit(sign + maxDigits);
            }
            if (m.end() < text.length()) {
                return Answer.digit(m.end());
            }
            BigInteger count = new BigInteger(digits);
            count = sign == 1 ? count.negate() : count;
            if (min != null && count.compareTo(BigInteger.valueOf(min)) < 0) {
                return Answer.constraint(Constraint.MIN, -1);
            }
            if (exclusiveMin != null && count.compareTo(BigInteger.valueOf(exclusiveMin)) <= 0) {
                return Answer.constraint(Constraint.EXCLUSIVE_MIN, -1);
            }
            if (min == null && exclusiveMin == null && count.compareTo(BigInteger.valueOf(LEAST)) < 0) {
                return Answer.constraint(Constraint.MIN, -1);
            }
            if (max != null && count.compareTo(BigInteger.valueOf(max)) > 0) {
                return Answer.constraint(Constraint.MAX, -1);
            }
            if (exclusiveMax != null && count.compareTo(BigInteger.valueOf(exclusiveMax)) >= 0) {
                return Answer.constraint(Constraint.EXCLUSIVE_MAX, -1);
            }
            if (max == null && exclusiveMax == null && count.compareTo(BigInteger.valueOf(GREATEST)) > 0) {
                return Answer.constraint(Constraint.MAX, -1);
            }
            return Answer.count(count);
        }
    }

    private static List<Options> optionSets() {
        List<Options> sets = new ArrayList<>();
        for (boolean zeros : List.of(false, true)) {
            sets.add(new Options(zeros, 0, 64, null, null, null, null));
            sets.add(new Options(zeros, 3, 64, null, null, null, null));
            sets.add(new Options(zeros, 0, 5, null, null, null, null));
            sets.add(new Options(zeros, 2, 2, null, null, null, null));
            sets.add(new Options(zeros, 0, 512, null, null, null, null));
            sets.add(new Options(zeros, 0, 1, null, null, null, null));
            sets.add(new Options(zeros, 0, 64, 0L, null, null, null));
            sets.add(new Options(zeros, 0, 64, null, 0L, null, null));
            sets.add(new Options(zeros, 0, 64, null, null, 1_659_578_233L, null));
            sets.add(new Options(zeros, 0, 64, null, null, null, 1_659_578_233L));
            sets.add(new Options(zeros, 0, 64, -1_659_578_233L, null, 1_659_578_233L, null));
            sets.add(new Options(zeros, 0, 64, null, -10L, null, 10L));
            sets.add(new Options(zeros, 0, 64, -WIDEST, null, WIDEST, null));
            sets.add(new Options(zeros, 0, 512, null, -WIDEST, null, WIDEST));
            sets.add(new Options(zeros, 0, 64, 7L, null, 7L, null));
            sets.add(new Options(zeros, 0, 64, null, 5L, null, 6L));
            sets.add(new Options(zeros, 0, 64, LEAST - 1, null, null, null));
            sets.add(new Options(zeros, 0, 64, null, null, GREATEST + 1, null));
            sets.add(new Options(zeros, 0, 64, null, null, null, null, 1));
            sets.add(new Options(zeros, 0, 64, null, null, null, null, 2));
            sets.add(new Options(zeros, 0, 64, -WIDEST, null, WIDEST, null, 15));
            sets.add(new Options(zeros, 0, 64, -WIDEST, null, WIDEST, null, 16));
            sets.add(new Options(zeros, 0, 512, null, null, null, null, 64));
            sets.add(new Options(zeros, 0, 64, null, null, 5L, null, 2));
            sets.add(new Options(zeros, 0, 512, -WIDEST, null, WIDEST, null, 512));
            sets.add(new Options(zeros, 0, 5, null, null, null, null, 100));
            // Admit no count: a text of three code points has two digits at most.
            sets.add(new Options(zeros, 3, 64, null, null, null, null, 1));
        }
        return sets;
    }

    /** The edges of every bound the option sets hold, and one either side of each, as text. */
    private static Set<String> texts() {
        Set<String> texts = new LinkedHashSet<>(List.of("", "-", "+", "+1", "-x", "x", "1.5", "1.", ".5", "1e3",
                "1E3", " 1", "1 ", "1_000", "0x10", "0", "-0", "00", "-00", "000", "007", "-007", "07", "0-", "1-",
                "--1", "-+1", "+-1", "1659578233", "-1659578233", "1659578234", "-1659578234", "1659578232",
                "\uFF11", "1\uFF12", "\u0661", "1\u0662", "\uD83D\uDE00", "1\uD83D\uDE00", "\uD800", "1\uDC00", "\u00E9",
                "1\u0000", "\u00001", "1\n", "\t1", "-\uFF10", "9223372036854775807", "9223372036854775808",
                "-9223372036854775808", "-9223372036854775809", "18446744073709551616", "1" + "0".repeat(63),
                "-" + "9".repeat(63), "9".repeat(64), "9".repeat(65), "0".repeat(63) + "1", "0".repeat(64) + "1",
                "0".repeat(511) + "7", "0".repeat(512) + "7", "-" + "0".repeat(510) + "7", "1".repeat(512),
                "1".repeat(513), "0".repeat(511) + "x", "12", "123", "1234", "12345", "123456", "-1234", "-12345",
                "1" + "0".repeat(14), "1" + "0".repeat(15), "-1" + "0".repeat(14), "-1" + "0".repeat(15),
                "0".repeat(15) + "1", "0".repeat(14) + "1", "-" + "0".repeat(14) + "1", "-" + "0".repeat(15) + "1",
                "9".repeat(15) + "x", "9".repeat(16) + "x", "9".repeat(14) + "x9", "0".repeat(63) + "x",
                "1".repeat(64), "0".repeat(64), "-" + "0".repeat(511), "1x", "12x", "0x", "-0x", "00x"));
        for (long edge : List.of(0L, 5L, 6L, 7L, 10L, -10L, 1_659_578_233L, -1_659_578_233L, LEAST, GREATEST,
                LEAST - 1, GREATEST + 1, WIDEST, -WIDEST, WIDEST + 1, -WIDEST - 1, PAST.longValueExact(),
                -PAST.longValueExact(), Long.MAX_VALUE, Long.MIN_VALUE + 1)) {
            for (long near = edge - 1; near <= edge + 1; near++) {
                texts.add(Long.toString(near));
                texts.add("00" + Long.toString(near).replace("-", ""));
                texts.add("-00" + Long.toString(near).replace("-", ""));
            }
        }
        Random random = new Random(58);
        String[] alphabet = {"0", "1", "2", "5", "9", "-", "+", ".", " ", "e", "\uFF11", "\uD83D\uDE00", "\uD800"};
        for (int i = 0; i < 1_500; i++) {
            StringBuilder text = new StringBuilder();
            int length = random.nextInt(20);
            for (int j = 0; j < length; j++) {
                // Mostly digits, so that many texts are counts and reach the bounds.
                text.append(random.nextInt(4) == 0 ? alphabet[random.nextInt(alphabet.length)]
                        : Integer.toString(random.nextInt(10)));
            }
            texts.add(text.toString());
        }
        return texts;
    }

    /** Every read of the parser, through every holder, against the oracle. */
    @Test
    void everyReadAnswersAsTheGrammarAndTheOptionsSay() {
        Set<String> texts = texts();
        int asked = 0;
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int digits = 0;
        int accepted = 0;
        for (Options options : optionSets()) {
            EpochSecondsParser<Instant> parser = options.builder().build();
            for (String text : texts) {
                Answer expected = options.judge(text);
                asked += everyRead(parser, text, expected);
                if (expected.accepted()) {
                    accepted++;
                } else if (expected.constraint() != null) {
                    constraints.add(expected.constraint());
                } else {
                    digits++;
                }
            }
        }
        assertEquals(EnumSet.allOf(Constraint.class), constraints);
        assertTrue(accepted > 5_000 && digits > 5_000, accepted + " accepted, " + digits + " refused for DIGIT");
        assertEquals(optionSets().size() * texts.size(), asked / ASKED_OF_EACH);
        assertEquals(54, optionSets().size());
    }

    @Test
    void theFacadeReadsAsTheParserOfNoOption() {
        Options none = Options.none();
        int asked = 0;
        for (String text : texts()) {
            Answer expected = none.judge(text);
            asked += everyRead(EpochSecondsParser.ANY, text, expected);
            asked += facade(text, expected);
        }
        assertTrue(asked > 0);
    }

    /** How many questions {@link #everyRead} asks of each text, which a sweep counts. */
    private static final int ASKED_OF_EACH = 1;

    /**
     * Asks every read of {@code parser} of {@code text}: whole, ranged and of each holder, each of the three answers,
     * the verdict, a caller's refusal and the value's judgement. Answers one, for a text asked.
     */
    private static int everyRead(EpochSecondsParser<Instant> parser, String text, Answer expected) {
        String prefix = "ab";
        String buffer = prefix + text + "yz";
        int from = prefix.length();
        int to = from + text.length();
        List<CharSequence> holders = List.of(text, new StringBuilder(text), CharBuffer.wrap(text));
        for (CharSequence holder : holders) {
            String what = text + " as " + holder.getClass().getSimpleName() + " under " + parser.minLength() + ","
                    + parser.maxLength() + "," + parser.allowLeadingZeros() + "," + parser.min() + ","
                    + parser.exclusiveMin() + "," + parser.max() + "," + parser.exclusiveMax() + ","
                    + parser.maxDigits();
            assertRead(expected, 0, what, () -> parser.parse(holder), () -> parser.parseLong(holder),
                    () -> parser.parseText(holder), parser.tryParse(holder), parser.tryParseLong(holder),
                    parser.tryParseText(holder), parser.isValid(holder));
        }
        CharSequence[] ranged = {buffer, new StringBuilder(buffer), CharBuffer.wrap(buffer)};
        for (CharSequence holder : ranged) {
            String what = text + " ranged in " + holder.getClass().getSimpleName();
            assertRead(expected, from, what, () -> parser.parse(holder, from, to),
                    () -> parser.parseLong(holder, from, to), () -> parser.parseText(holder, from, to),
                    parser.tryParse(holder, from, to), parser.tryParseLong(holder, from, to),
                    parser.tryParseText(holder, from, to), parser.isValid(holder, from, to));
        }
        if (text.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF)) {
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetFrom = prefix.length();
            int octetTo = octetFrom + text.getBytes(StandardCharsets.UTF_8).length;
            Answer inOctets = expected;
            String what = text + " as octets";
            assertRead(inOctets, octetFrom, what, () -> parser.parse(octets, octetFrom, octetTo),
                    () -> parser.parseLong(octets, octetFrom, octetTo), () -> parser.parseText(octets, octetFrom,
                            octetTo), parser.isValid(octets, octetFrom, octetTo) ? Optional.of(parser.parse(octets,
                            octetFrom, octetTo)) : Optional.empty(), parser.isValid(octets, octetFrom, octetTo)
                            ? OptionalLong.of(parser.parseLong(octets, octetFrom, octetTo)) : OptionalLong.empty(),
                    parser.isValid(octets, octetFrom, octetTo) ? Optional.of(parser.parseText(octets, octetFrom,
                            octetTo)) : Optional.empty(), parser.isValid(octets, octetFrom, octetTo));
            assertRefusedAsData(parser, expected, octetFrom, r -> r.parse(octets, octetFrom, octetTo));
        }
        assertRefusedAsData(parser, expected, from, r -> r.parse(buffer, from, to));
        assertRefusedAsData(parser, expected, 0, r -> r.parse(text));
        if (expected.accepted()) {
            assertEquals(Optional.empty(), parser.violation(expected.count().longValueExact()), text);
        } else if (expected.constraint() != null && expected.bound() == -1
                && expected.count() == null && fitsLong(text)) {
            assertEquals(Optional.of(expected.constraint()), parser.violation(Long.parseLong(text)), text);
        }
        return ASKED_OF_EACH;
    }

    private static boolean fitsLong(String text) {
        try {
            Long.parseLong(text);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @FunctionalInterface
    private interface Read {
        Object read();
    }

    /** The three answers and the verdict agree with the oracle and with each other. */
    private static void assertRead(Answer expected, int from, String what, Read instant, Read count, Read text,
            Optional<Instant> tryInstant, OptionalLong tryCount, Optional<String> tryText, boolean valid) {
        if (expected.accepted()) {
            long seconds = expected.count().longValueExact();
            assertEquals(Instant.ofEpochSecond(seconds), instant.read(), what);
            assertEquals(seconds, count.read(), what);
            assertEquals(expected.count().toString(), text.read(), what);
            assertEquals(Optional.of(Instant.ofEpochSecond(seconds)), tryInstant, what);
            assertEquals(OptionalLong.of(seconds), tryCount, what);
            assertEquals(Optional.of(expected.count().toString()), tryText, what);
            assertTrue(valid, what);
            return;
        }
        for (Read read : List.of(instant, count, text)) {
            DateTimeParserException refused = assertThrows(DateTimeParserException.class, read::read, what);
            assertRefusal(expected, from, what, refused);
        }
        assertEquals(Optional.empty(), tryInstant, what);
        assertEquals(OptionalLong.empty(), tryCount, what);
        assertEquals(Optional.empty(), tryText, what);
        assertFalse(valid, what);
    }

    private static void assertRefusal(Answer expected, int from, String what, DateTimeParserException refused) {
        assertNull(refused.getCause(), what);
        assertEquals(0, refused.getSuppressed().length, what);
        switch (refused) {
            case DateTimeSyntaxException syntax -> {
                assertTrue(expected.digitAt() >= 0, () -> what + ": " + syntax.getMessage());
                assertEquals(DateTimeSyntaxException.Reason.DIGIT, syntax.reason(), what);
                assertEquals(from + expected.digitAt(), syntax.index(), what);
                assertTrue(syntax.getMessage().contains("index " + syntax.index()), what);
            }
            case EpochSecondsConstraintException constraint -> {
                assertEquals(expected.constraint(), constraint.constraint(), what);
                assertEquals(expected.bound(), constraint.bound(), what);
            }
            default -> fail(what + ": " + refused);
        }
    }

    /** A parser reading a caller's functions is handed what the oracle says, and nothing is thrown. */
    private static void assertRefusedAsData(EpochSecondsParser<Instant> parser, Answer expected, int from,
            Function<EpochSecondsParser<Object>, Object> read) {
        EpochSecondsParser<Object> reading = reading(parser);
        Object answer = read.apply(reading);
        if (expected.accepted()) {
            assertEquals(expected.count().longValueExact(), answer);
        } else if (expected.constraint() == null) {
            assertEquals(List.of("syntax", DateTimeSyntaxException.Reason.DIGIT, from + expected.digitAt()), answer);
        } else if (expected.bound() >= 0) {
            assertEquals(List.of("length", expected.constraint(), expected.bound()), answer);
        } else {
            @SuppressWarnings("unchecked")
            List<Object> refused = (List<Object>) answer;
            assertEquals(List.of("constraint", expected.constraint()), refused.subList(0, 2));
            assertSame(reading, refused.get(2));
        }
    }

    /** The parser's options, reading the count as it is and every refusal as a list of what it is handed. */
    private static EpochSecondsParser<Object> reading(EpochSecondsParser<Instant> parser) {
        EpochSecondsParser.Builder<Instant> builder = EpochSeconds.parser().allowLeadingZeros(parser.allowLeadingZeros())
                .minLength(parser.minLength()).maxLength(parser.maxLength());
        parser.min().ifPresent(builder::min);
        parser.exclusiveMin().ifPresent(builder::exclusiveMin);
        parser.max().ifPresent(builder::max);
        parser.exclusiveMax().ifPresent(builder::exclusiveMax);
        parser.maxDigits().ifPresent(builder::maxDigits);
        return builder.reading(seconds -> seconds, EpochSecondsRefusal.<Object>of(
                (text, from, to, reason, index) -> List.of("syntax", reason, index),
                (text, from, to, constraint, bound) -> List.of("length", constraint, bound),
                (text, from, to, p, constraint, seconds) -> List.of("constraint", constraint, p, seconds))).build();
    }

    private static int facade(String text, Answer expected) {
        String buffer = "ab" + text + "yz";
        int to = 2 + text.length();
        assertRead(expected, 0, text, () -> EpochSeconds.parse(text), () -> EpochSeconds.parseLong(text),
                () -> EpochSeconds.parseText(text), EpochSeconds.tryParse(text), EpochSeconds.tryParseLong(text),
                EpochSeconds.tryParseText(text), EpochSeconds.isValid(text));
        assertRead(expected, 2, text, () -> EpochSeconds.parse(buffer, 2, to),
                () -> EpochSeconds.parseLong(buffer, 2, to), () -> EpochSeconds.parseText(buffer, 2, to),
                EpochSeconds.tryParse(buffer, 2, to), EpochSeconds.tryParseLong(buffer, 2, to),
                EpochSeconds.tryParseText(buffer, 2, to), EpochSeconds.isValid(buffer, 2, to));
        if (text.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF)) {
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetTo = 2 + text.getBytes(StandardCharsets.UTF_8).length;
            boolean valid = EpochSeconds.isValid(octets, 2, octetTo);
            assertRead(expected, 2, text + " as octets", () -> EpochSeconds.parse(octets, 2, octetTo),
                    () -> EpochSeconds.parseLong(octets, 2, octetTo), () -> EpochSeconds.parseText(octets, 2, octetTo),
                    valid ? Optional.of(EpochSeconds.parse(octets, 2, octetTo)) : Optional.empty(),
                    valid ? OptionalLong.of(EpochSeconds.parseLong(octets, 2, octetTo)) : OptionalLong.empty(),
                    valid ? Optional.of(EpochSeconds.parseText(octets, 2, octetTo)) : Optional.empty(), valid);
        }
        return 1;
    }

    @Test
    void theIssuesCasesAreAnsweredAsItStatesThem() {
        assertEquals(0, EpochSeconds.parseLong("0"));
        assertEquals(0, EpochSeconds.parseLong("-0"));
        assertEquals("0", EpochSeconds.parseText("-0"));
        assertEquals(Instant.ofEpochSecond(1_659_578_233), EpochSeconds.parse("1659578233"));
        assertEquals(-1_659_578_233, EpochSeconds.parseLong("-1659578233"));
        assertEquals(Instant.parse("9999-12-31T23:59:59Z"), EpochSeconds.parse("253402300799"));
        assertConstraint(Constraint.MAX, () -> EpochSeconds.parse("253402300800"));
        assertEquals(Instant.parse("0000-01-01T00:00:00Z"), EpochSeconds.parse("-62167219200"));
        assertConstraint(Constraint.MIN, () -> EpochSeconds.parse("-62167219201"));
        assertDigit(1, () -> EpochSeconds.parse("007"));
        EpochSecondsParser<Instant> zeros = EpochSeconds.parser().allowLeadingZeros(true).build();
        assertEquals(7, zeros.parseLong("007"));
        assertEquals("7", zeros.parseText("007"));
        assertEquals(Instant.ofEpochSecond(7), zeros.parse("007"));
        assertEquals("0", zeros.parseText("-000"));
        assertDigit(0, () -> EpochSeconds.parse("+1"));
        assertDigit(1, () -> EpochSeconds.parse("1.5"));
        assertDigit(0, () -> EpochSeconds.parse(""));
        assertDigit(1, () -> EpochSeconds.parse("-"));
        assertDigit(1, () -> EpochSeconds.parse("-x"));
        EpochSecondsParser<Instant> widest = EpochSeconds.parser().min(-WIDEST).max(WIDEST).build();
        assertEquals(WIDEST, widest.parseLong("999999999999999"));
        assertEquals(-WIDEST, widest.parseLong("-999999999999999"));
        assertEquals(Instant.ofEpochSecond(WIDEST), widest.parse("999999999999999"));
        assertConstraint(Constraint.MAX, () -> widest.parse("1000000000000000"));
        assertConstraint(Constraint.MIN, () -> widest.parse("-1000000000000000"));
    }

    @Test
    void aTextOfAnyNumberOfDigitsIsRefusedForItsBoundAndNeverWraps() {
        EpochSecondsParser<Instant> widest = EpochSeconds.parser().min(-WIDEST).max(WIDEST).maxLength(512).build();
        for (int digits = 16; digits <= 511; digits++) {
            for (char lead = '1'; lead <= '9'; lead += 4) {
                String text = lead + "0".repeat(digits - 1);
                assertConstraint(Constraint.MAX, () -> widest.parse(text));
                assertConstraint(Constraint.MIN, () -> widest.parse("-" + text));
                String within = text.substring(0, Math.min(64, digits));
                assertConstraint(Constraint.MAX, () -> EpochSeconds.parse(within));
            }
        }
        // 2^64 and 2^64 + 1 wrap to 0 and 1 in a long, and are past every bound here.
        assertConstraint(Constraint.MAX, () -> widest.parse("18446744073709551616"));
        assertConstraint(Constraint.MAX, () -> widest.parse("18446744073709551617"));
        assertConstraint(Constraint.MIN, () -> widest.parse("-18446744073709551616"));
        assertConstraint(Constraint.MAX, () -> widest.parse("9223372036854775807"));
        assertConstraint(Constraint.MAX, () -> widest.parse("9223372036854775808"));
        assertConstraint(Constraint.MIN, () -> widest.parse("-9223372036854775808"));
        assertConstraint(Constraint.MIN, () -> widest.parse("-9223372036854775809"));
        EpochSecondsParser<Object> handed = EpochSeconds.parser().min(-WIDEST).max(WIDEST).reading(s -> s,
                EpochSecondsRefusal.<Object>of((t, f, e, r, i) -> fail(), (t, f, e, c, b) -> fail(),
                        (t, f, e, p, c, seconds) -> seconds)).build();
        assertEquals(10_000_000_000_000_000L, handed.parse("18446744073709551616"));
        assertEquals(-10_000_000_000_000_000L, handed.parse("-9223372036854775809"));
        assertEquals(1_000_000_000_000_000L, handed.parse("1000000000000000"));
    }

    @Test
    void theLengthIsJudgedFirstThenTheFormThenTheBounds() {
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> EpochSeconds.parse("x".repeat(65)));
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> EpochSeconds.parse("9".repeat(65)));
        assertDigit(63, () -> EpochSeconds.parse("9".repeat(63) + "x"));
        assertConstraint(Constraint.MAX, () -> EpochSeconds.parse("9".repeat(64)));
        assertConstraint(Constraint.MIN_LENGTH, 3, () -> EpochSeconds.parser().minLength(3).build().parse("-x"));
        assertDigit(1, () -> EpochSeconds.parser().minLength(3).build().parse("1x99999999999999"));
        assertDigit(1, () -> EpochSeconds.parser().max(5).build().parse("9.9"));
        // A code point beyond the BMP counts one, and is refused where it stands once the length is admitted.
        assertDigit(1, () -> EpochSeconds.parser().maxLength(2).build().parse("1\uD83D\uDE00"));
        assertConstraint(Constraint.MAX_LENGTH, 2, () -> EpochSeconds.parser().maxLength(2).build()
                .parse("12\uD83D\uDE00"));
        byte[] emoji = "1\uD83D\uDE00".getBytes(StandardCharsets.UTF_8);
        assertDigit(1, () -> EpochSeconds.parser().maxLength(2).build().parse(emoji, 0, emoji.length));
    }

    /** RFC 9651's Date, section 4.2.4: at most fifteen digits, leading zeros among them, and the sign not. */
    @Test
    void theDigitBoundCountsEveryDigitWrittenAndNotTheSign() {
        EpochSecondsParser<Instant> date = EpochSeconds.parser().allowLeadingZeros(true).maxDigits(15)
                .min(-WIDEST).max(WIDEST).build();
        assertEquals(WIDEST, date.parseLong("9".repeat(15)));
        assertEquals(-WIDEST, date.parseLong("-" + "9".repeat(15)));
        assertEquals(1, date.parseLong("0".repeat(14) + "1"));
        assertEquals(-1, date.parseLong("-" + "0".repeat(14) + "1"));
        assertDigit(15, () -> date.parse("1" + "0".repeat(15)));
        assertDigit(16, () -> date.parse("-1" + "0".repeat(15)));
        assertDigit(15, () -> date.parse("0".repeat(15) + "1"));
        assertDigit(16, () -> date.parse("-" + "0".repeat(15) + "1"));
        // Past the bound is refused there, a digit or any other character, and before the count is judged.
        assertDigit(15, () -> date.parse("9".repeat(15) + "x"));
        assertDigit(15, () -> date.parseLong("9".repeat(15) + "."));
        assertDigit(14, () -> date.parseText("9".repeat(14) + "x9"));
        assertFalse(date.isValid("1" + "0".repeat(15)));
        assertEquals(OptionalLong.empty(), date.tryParseLong("1" + "0".repeat(15)));
        byte[] octets = ("ab" + "1" + "0".repeat(15)).getBytes(StandardCharsets.US_ASCII);
        assertDigit(17, () -> date.parse(octets, 2, octets.length));
        assertDigit(17, () -> date.parse("ab" + "1" + "0".repeat(15) + "yz", 2, 18));
        EpochSecondsParser<Instant> two = EpochSeconds.parser().maxDigits(2).max(5).build();
        assertDigit(2, () -> two.parse("123"));
        assertConstraint(Constraint.MAX, () -> two.parse("12"));
        assertEquals(Optional.of(Constraint.MAX), two.violation(123));
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> two.parse("1".repeat(65)));
        assertDigit(1, () -> two.parse("1x3"));
        // A leading zero's refusal is at the first place the bound reaches, so the two are one answer under 1.
        for (boolean zeros : List.of(false, true)) {
            EpochSecondsParser<Instant> one = EpochSeconds.parser().allowLeadingZeros(zeros).maxDigits(1).build();
            assertDigit(1, () -> one.parse("00"));
            assertDigit(2, () -> one.parse("-00"));
            assertDigit(1, () -> one.parse("10"));
            assertEquals(0, one.parseLong("-0"));
            assertEquals(9, one.parseLong("9"));
        }
        assertDigit(2, () -> EpochSeconds.parser().allowLeadingZeros(true).maxDigits(2).build().parse("007"));
        assertDigit(1, () -> EpochSeconds.parser().maxDigits(2).build().parse("007"));
        // A bound the length never lets a text reach refuses nothing; one that admits no count refuses every text.
        EpochSecondsParser<Instant> above = EpochSeconds.parser().allowLeadingZeros(true).maxDigits(100).build();
        assertEquals(7, above.parseLong("0".repeat(63) + "7"));
        EpochSecondsParser<Instant> nothing = EpochSeconds.parser().maxDigits(1).minLength(3).build();
        assertConstraint(Constraint.MIN_LENGTH, 3, () -> nothing.parse("-1"));
        assertDigit(1, () -> nothing.parse("123"));
        assertDigit(2, () -> nothing.parse("-12"));
        EpochSecondsParser<Object> reading = EpochSeconds.parser().maxDigits(3).reading(t -> t,
                EpochSecondsRefusal.<Object>of((t, f, e, r, i) -> r + " " + i, (t, f, e, c, b) -> fail(),
                        (t, f, e, p, c, seconds) -> fail())).build();
        assertEquals("DIGIT 3", reading.parse("1234"));
        assertEquals(123L, reading.parse("123"));
        assertEquals(Optional.empty(), reading.tryParse("1234"));
    }

    @Test
    void aBuilderRefusesTheOptionsThatMakeNoParser() {
        List<EpochSecondsParser.Builder<Instant>> refused = List.of(
                EpochSeconds.parser().min(WIDEST + 1).max(WIDEST + 2),
                EpochSeconds.parser().min(-WIDEST - 1),
                EpochSeconds.parser().max(WIDEST + 1),
                EpochSeconds.parser().exclusiveMin(-WIDEST - 1),
                EpochSeconds.parser().exclusiveMax(WIDEST + 1),
                EpochSeconds.parser().max(Long.MIN_VALUE),
                EpochSeconds.parser().min(Long.MAX_VALUE),
                EpochSeconds.parser().min(1).exclusiveMin(0),
                EpochSeconds.parser().max(1).exclusiveMax(2),
                EpochSeconds.parser().min(2).max(1),
                EpochSeconds.parser().min(1).exclusiveMax(1),
                EpochSeconds.parser().exclusiveMin(1).max(1),
                EpochSeconds.parser().exclusiveMin(1).exclusiveMax(1),
                EpochSeconds.parser().min(GREATEST + 1),
                EpochSeconds.parser().exclusiveMin(GREATEST),
                EpochSeconds.parser().max(LEAST - 1),
                EpochSeconds.parser().exclusiveMax(LEAST),
                EpochSeconds.parser().minLength(-1),
                EpochSeconds.parser().maxLength(0),
                EpochSeconds.parser().maxLength(513),
                EpochSeconds.parser().minLength(65),
                EpochSeconds.parser().minLength(3).maxLength(2),
                EpochSeconds.parser().maxDigits(0),
                EpochSeconds.parser().maxDigits(-1),
                EpochSeconds.parser().maxDigits(513),
                EpochSeconds.parser().maxDigits(Integer.MIN_VALUE),
                EpochSeconds.parser().maxDigits(Integer.MAX_VALUE));
        for (EpochSecondsParser.Builder<Instant> builder : refused) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, builder::build);
            assertFalse(e instanceof DateTimeParserException, e::toString);
        }
        List<EpochSecondsParser.Builder<Instant>> built = List.of(
                EpochSeconds.parser().min(-WIDEST).max(WIDEST),
                EpochSeconds.parser().exclusiveMin(-WIDEST).exclusiveMax(WIDEST),
                EpochSeconds.parser().min(7).max(7),
                EpochSeconds.parser().min(GREATEST),
                EpochSeconds.parser().exclusiveMin(GREATEST - 1),
                EpochSeconds.parser().max(LEAST),
                EpochSeconds.parser().exclusiveMax(LEAST + 1),
                EpochSeconds.parser().min(GREATEST + 1).max(WIDEST),
                EpochSeconds.parser().minLength(64),
                EpochSeconds.parser().maxLength(512).minLength(512),
                // Admit nothing, and yet are no contradiction of a bound: as a date's, the parser refuses every count.
                EpochSeconds.parser().exclusiveMin(5).exclusiveMax(6),
                EpochSeconds.parser().maxDigits(1),
                EpochSeconds.parser().maxDigits(512),
                EpochSeconds.parser().maxDigits(512).maxLength(1),
                EpochSeconds.parser().maxDigits(1).minLength(3));
        for (EpochSecondsParser.Builder<Instant> builder : built) {
            builder.build();
        }
        EpochSecondsParser<Instant> nothing = EpochSeconds.parser().exclusiveMin(5).exclusiveMax(6).build();
        assertConstraint(Constraint.EXCLUSIVE_MIN, () -> nothing.parse("5"));
        assertConstraint(Constraint.EXCLUSIVE_MAX, () -> nothing.parse("6"));
        assertEquals(GREATEST, EpochSeconds.parser().exclusiveMin(GREATEST - 1).build().parseLong("253402300799"));
    }

    @Test
    void theAccessorsAnswerTheOptionsAndTheDefaults() {
        EpochSecondsParser<Instant> any = EpochSecondsParser.ANY;
        assertEquals(List.of(OptionalLong.of(LEAST), OptionalLong.empty(), OptionalLong.of(GREATEST),
                OptionalLong.empty()), List.of(any.min(), any.exclusiveMin(), any.max(), any.exclusiveMax()));
        assertEquals(List.of(false, 0, 64), List.of(any.allowLeadingZeros(), any.minLength(), any.maxLength()));
        EpochSecondsParser<Instant> set = EpochSeconds.parser().exclusiveMin(-3).max(5).max(9).allowLeadingZeros(true)
                .minLength(2).maxLength(100).build();
        assertEquals(List.of(OptionalLong.empty(), OptionalLong.of(-3), OptionalLong.of(9), OptionalLong.empty()),
                List.of(set.min(), set.exclusiveMin(), set.max(), set.exclusiveMax()));
        assertEquals(List.of(true, 2, 100), List.of(set.allowLeadingZeros(), set.minLength(), set.maxLength()));
        EpochSecondsParser<Instant> upper = EpochSeconds.parser().exclusiveMax(0).build();
        assertEquals(List.of(OptionalLong.of(LEAST), OptionalLong.empty(), OptionalLong.empty(), OptionalLong.of(0)),
                List.of(upper.min(), upper.exclusiveMin(), upper.max(), upper.exclusiveMax()));
        assertFalse(EpochSeconds.parser().allowLeadingZeros(true).allowLeadingZeros(false).build()
                .allowLeadingZeros());
        assertEquals(OptionalInt.empty(), any.maxDigits());
        assertEquals(OptionalInt.of(15), EpochSeconds.parser().maxDigits(9).maxDigits(15).build().maxDigits());
        assertEquals(OptionalInt.of(512), EpochSeconds.parser().maxDigits(512).build().maxDigits());
        assertDigit(2, () -> EpochSeconds.parser().maxDigits(2).reading(t -> t, EpochSecondsRefusal.throwing()).build()
                .parse("123"));
    }

    @Test
    void aConstraintRefusalStatesTheOptionAndItsFigure() {
        assertEquals("the instant is after max 253402300799",
                assertThrows(EpochSecondsConstraintException.class, () -> EpochSeconds.parse("253402300800"))
                        .getMessage());
        assertEquals("the instant is before min -62167219200",
                assertThrows(EpochSecondsConstraintException.class, () -> EpochSeconds.parse("-62167219201"))
                        .getMessage());
        assertEquals("the instant is not after exclusiveMin 10",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSeconds.parser().exclusiveMin(10).build().parse("10")).getMessage());
        assertEquals("the instant is not before exclusiveMax 10",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSeconds.parser().exclusiveMax(10).build().parse("10")).getMessage());
        assertEquals("the text is longer than maxLength, 64 code points",
                assertThrows(EpochSecondsConstraintException.class, () -> EpochSeconds.parse("1".repeat(65)))
                        .getMessage());
        assertEquals("the text is shorter than minLength, 3 code points",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSeconds.parser().minLength(3).build().parse("1")).getMessage());
        assertEquals("expected a digit at index 1, where the text ends",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parse("-")).getMessage());
        assertEquals("unexpected character at index 4",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parse("ab-1xy", 2, 5)).getMessage());
        assertEquals("the digit at index 1 follows a leading 0, which allowLeadingZeros admits where maxDigits is not 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parse("007")).getMessage());
        assertEquals("the digit at index 2 follows a leading 0, which allowLeadingZeros admits where maxDigits is not 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parser().allowLeadingZeros(true)
                        .maxDigits(1).build().parse("-00")).getMessage());
        assertEquals("digit past maxDigits at index 15",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parser().maxDigits(15).build()
                        .parse("1" + "0".repeat(15))).getMessage());
        assertEquals("digit past maxDigits at index 3",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parser().allowLeadingZeros(true)
                        .maxDigits(2).build().parse("-007")).getMessage());
        assertEquals("unexpected character at index 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSeconds.parse("0x")).getMessage());
    }

    @Test
    void aRefusalHoldsNothingOfTheText() {
        EpochSecondsParser<Instant> narrow = EpochSeconds.parser().min(-5).max(5).minLength(2).build();
        for (String text : List.of("86x420", "-86x42", "8642.0", "08642", "-08642", "+86420", "86420", "-86420x",
                "8".repeat(70), "86420" + "8".repeat(30), "7", "-8642")) {
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            List<Read> reads = new ArrayList<>(List.<Read>of(() -> narrow.parse(text), () -> narrow.parseLong(text),
                    () -> narrow.parseText(text), () -> narrow.parse(octets, 0, octets.length)));
            if (!EpochSeconds.isValid(text)) {
                reads.addAll(List.<Read>of(() -> EpochSeconds.parse(text),
                        () -> EpochSeconds.parseLong(octets, 0, octets.length)));
            }
            for (Read read : reads) {
                RuntimeException refused = assertThrows(DateTimeParserException.class, read::read, text);
                assertNull(refused.getCause());
                assertEquals(0, refused.getSuppressed().length);
                for (int i = 0; i + 3 <= text.length(); i++) {
                    assertFalse(refused.getMessage().contains(text.substring(i, i + 3)),
                            () -> refused.getMessage() + " holds part of " + text);
                }
            }
        }
        DateTimeTextException written = assertThrows(DateTimeTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(86_420, 135_791)));
        assertEquals(DateTimeTextException.Reason.FRACTION, written.reason());
        assertFalse(written.getMessage().matches(".*[0-9].*"), written.getMessage());
        assertNull(written.getCause());
    }

    @Test
    void theWritersWriteTheCanonicalTextOfEveryCount() {
        byte[] destination = new byte[24];
        for (long seconds : List.of(0L, 1L, -1L, 9L, -9L, 10L, -10L, 1_659_578_233L, -1_659_578_233L, LEAST, GREATEST,
                WIDEST, -WIDEST, Long.MAX_VALUE, Long.MIN_VALUE, Long.MIN_VALUE + 1, 1_000_000_000_000_000_000L)) {
            String expected = Long.toString(seconds);
            assertEquals(expected, EpochSeconds.text(seconds));
            if (seconds >= Instant.MIN.getEpochSecond() && seconds <= Instant.MAX.getEpochSecond()) {
                assertEquals(expected, EpochSeconds.text(Instant.ofEpochSecond(seconds)));
            }
            for (int offset : List.of(0, 3)) {
                java.util.Arrays.fill(destination, (byte) '#');
                int end = EpochSeconds.writeText(seconds, destination, offset);
                assertEquals(offset + expected.length(), end);
                assertEquals(expected, new String(destination, offset, expected.length(), StandardCharsets.US_ASCII));
                assertEquals('#', destination[end]);
                // Exactly the room the text takes, and one octet less is refused before anything is written.
                byte[] exact = new byte[expected.length()];
                assertEquals(exact.length, EpochSeconds.writeText(seconds, exact, 0));
                byte[] short1 = new byte[expected.length() - 1];
                assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.writeText(seconds, short1, 0));
                assertArrayEquals(new byte[short1.length], short1);
            }
            if (seconds >= -WIDEST && seconds <= WIDEST) {
                EpochSecondsParser<Instant> widest = EpochSeconds.parser().min(-WIDEST).max(WIDEST).build();
                assertEquals(seconds, widest.parseLong(EpochSeconds.text(seconds)));
            }
        }
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.writeText(1, new byte[4], -1));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.writeText(1, new byte[4], 4));
        assertThrows(NullPointerException.class, () -> EpochSeconds.writeText(1, null, 0));
        assertThrows(NullPointerException.class, () -> EpochSeconds.text((Instant) null));
        assertEquals(DateTimeTextException.Reason.FRACTION, assertThrows(DateTimeTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(0, 1))).reason());
        assertEquals(DateTimeTextException.Reason.FRACTION, assertThrows(DateTimeTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(-1, 999_999_999))).reason());
        assertEquals("-1", EpochSeconds.text(Instant.parse("1969-12-31T23:59:59Z")));
    }

    @Test
    void aCountIsADateTimeAtTheUnknownOffset() {
        assertEquals(OffsetDateTime.parse("2022-08-04T01:57:13Z"), EpochSeconds.dateTime(1_659_578_233));
        assertEquals(ZoneOffset.UTC, EpochSeconds.dateTime(0).getOffset());
        assertEquals("1970-01-01T00:00:00Z", DateTimes.text(EpochSeconds.dateTime(0), ZeroOffset.UNKNOWN));
        assertEquals("0000-01-01T00:00:00Z", DateTimes.text(EpochSeconds.dateTime(LEAST), ZeroOffset.UNKNOWN));
        assertEquals("9999-12-31T23:59:59Z", DateTimes.text(EpochSeconds.dateTime(GREATEST), ZeroOffset.UNKNOWN));
        assertEquals(OffsetDateTime.of(-1, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC), EpochSeconds.dateTime(LEAST - 1));
        assertEquals(OffsetDateTime.of(10_000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC), EpochSeconds.dateTime(GREATEST + 1));
        assertEquals(DateTimeTextException.Reason.YEAR, assertThrows(DateTimeTextException.class,
                () -> DateTimes.text(EpochSeconds.dateTime(GREATEST + 1), ZeroOffset.UNKNOWN)).reason());
        assertEquals(31_690_708, EpochSeconds.dateTime(WIDEST).getYear());
        assertEquals(-31_686_769, EpochSeconds.dateTime(-WIDEST).getYear());
        assertThrows(DateTimeException.class, () -> EpochSeconds.dateTime(Long.MAX_VALUE));
        assertThrows(DateTimeException.class, () -> EpochSeconds.dateTime(Long.MIN_VALUE));
        EpochSecondsParser<OffsetDateTime> dateTimes = EpochSeconds.parser().reading(EpochSeconds::dateTime,
                EpochSecondsRefusal.throwing()).build();
        assertEquals(OffsetDateTime.parse("2022-08-04T01:57:13Z"), dateTimes.parse("1659578233"));
        for (long seconds = LEAST; seconds <= GREATEST; seconds += 86_399_999L) {
            assertEquals(Instant.ofEpochSecond(seconds), EpochSeconds.dateTime(seconds).toInstant());
        }
    }

    @Test
    void theFunctionsAreCalledAsTheOtherFormatsCallThem() {
        int[] calls = new int[2];
        EpochSecondsParser.Builder<Instant> options = EpochSeconds.parser().max(100);
        EpochSecondsParser.Builder<Object> builder = options.reading(seconds -> {
            calls[0]++;
            return seconds == 13 ? null : seconds;
        }, EpochSecondsRefusal.<Object>of((t, f, e, r, i) -> {
            calls[1]++;
            throw new AssertionError();
        }, (t, f, e, c, b) -> {
            calls[1]++;
            throw new AssertionError();
        }, (t, f, e, p, c, s) -> {
            calls[1]++;
            throw new AssertionError();
        }));
        EpochSecondsParser<Object> parser = builder.build();
        assertEquals(Optional.of(7L), parser.tryParse("7"));
        assertEquals(Optional.empty(), parser.tryParse("x"));
        assertEquals(Optional.empty(), parser.tryParse("101"));
        assertEquals(Optional.empty(), parser.tryParse("1".repeat(65)));
        assertEquals(Optional.empty(), parser.tryParse("13"));
        assertNull(parser.parse("13"));
        assertEquals(List.of(3, 0), List.of(calls[0], calls[1]));
        assertTrue(parser.isValid("7"));
        assertFalse(parser.isValid("101"));
        assertEquals(Optional.of(Constraint.MAX), parser.violation(101));
        assertEquals(7, parser.parseLong("7"));
        assertEquals("7", parser.parseText("7"));
        assertEquals(OptionalLong.empty(), parser.tryParseLong("101"));
        assertEquals(Optional.empty(), parser.tryParseText("x"));
        assertEquals(Constraint.MAX, assertThrows(EpochSecondsConstraintException.class,
                () -> parser.parseLong("101")).constraint());
        assertEquals(List.of(3, 0), List.of(calls[0], calls[1]));
        // reading copies the builder, and the one it was called on still builds a parser of Instant.
        options.allowLeadingZeros(true);
        assertEquals(Instant.ofEpochSecond(7), options.build().parse("07"));
        assertFalse(parser.allowLeadingZeros());
        assertEquals(OptionalLong.of(100), parser.max());
        assertThrows(NullPointerException.class, () -> EpochSeconds.parser().reading(null,
                EpochSecondsRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> EpochSeconds.parser().reading(s -> s, null));
        assertThrows(NullPointerException.class, () -> EpochSecondsRefusal.of(null, (t, f, e, c, b) -> null,
                (t, f, e, p, c, s) -> null));
        assertThrows(NullPointerException.class, () -> EpochSeconds.parse((CharSequence) null));
        assertThrows(NullPointerException.class, () -> EpochSeconds.parseLong((CharSequence) null));
        assertThrows(NullPointerException.class, () -> EpochSeconds.parseLong((byte[]) null, 0, 0));
        assertThrows(NullPointerException.class, () -> EpochSeconds.isValid((CharSequence) null));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.parseLong("12", 1, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.isValid("12", -1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.tryParseLong("12", 2, 1));
    }

    @Test
    void aRefusalOfOctetsIsHandedTheirCharacters() {
        byte[] octets = "at -1x;".getBytes(StandardCharsets.US_ASCII);
        Object handed = EpochSeconds.parser().reading(s -> s, EpochSecondsRefusal.<Object>of(
                (text, from, to, reason, index) -> List.of(text.length(), text.subSequence(from, to).toString(), index),
                (t, f, e, c, b) -> fail(), (t, f, e, p, c, s) -> fail())).build().parse(octets, 3, 6);
        assertEquals(List.of(7, "-1x", 5), handed);
    }

    private static void assertDigit(int index, Read read) {
        DateTimeSyntaxException e = assertThrows(DateTimeSyntaxException.class, read::read);
        assertEquals(DateTimeSyntaxException.Reason.DIGIT, e.reason());
        assertEquals(index, e.index());
    }

    private static void assertConstraint(Constraint constraint, Read read) {
        assertConstraint(constraint, -1, read);
    }

    private static void assertConstraint(Constraint constraint, int bound, Read read) {
        EpochSecondsConstraintException e = assertThrows(EpochSecondsConstraintException.class, read::read);
        assertEquals(constraint, e.constraint());
        assertEquals(bound, e.bound());
    }
}
