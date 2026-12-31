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

    /**
     * What the oracle answers: a count, a reason's index, or a constraint and its figure, a length's or the count of
     * seconds a bound holds.
     */
    private record Answer(BigInteger count, int digitAt, Constraint constraint, long bound) {

        static Answer count(BigInteger count) {
            return new Answer(count, -1, null, -1);
        }

        static Answer digit(int index) {
            return new Answer(null, index, null, -1);
        }

        static Answer constraint(Constraint constraint, long bound) {
            return new Answer(null, -1, constraint, bound);
        }

        boolean accepted() {
            return count != null;
        }

        boolean length() {
            return constraint == Constraint.MIN_LENGTH || constraint == Constraint.MAX_LENGTH;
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

        EpochSecondsFormat.Builder builder() {
            EpochSecondsFormat.Builder builder = EpochSecondsFormat.builder();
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
                return Answer.constraint(Constraint.MIN, min);
            }
            if (exclusiveMin != null && count.compareTo(BigInteger.valueOf(exclusiveMin)) <= 0) {
                return Answer.constraint(Constraint.EXCLUSIVE_MIN, exclusiveMin);
            }
            if (min == null && exclusiveMin == null && count.compareTo(BigInteger.valueOf(LEAST)) < 0) {
                return Answer.constraint(Constraint.MIN, LEAST);
            }
            if (max != null && count.compareTo(BigInteger.valueOf(max)) > 0) {
                return Answer.constraint(Constraint.MAX, max);
            }
            if (exclusiveMax != null && count.compareTo(BigInteger.valueOf(exclusiveMax)) >= 0) {
                return Answer.constraint(Constraint.EXCLUSIVE_MAX, exclusiveMax);
            }
            if (max == null && exclusiveMax == null && count.compareTo(BigInteger.valueOf(GREATEST)) > 0) {
                return Answer.constraint(Constraint.MAX, GREATEST);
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
                "\uFF11", "1\uFF12", "\u0661", "1\u0662", "\uD83D\uDE00", "1\uD83D\uDE00", "\uD800", "1\uDC00",
                "\u00E9",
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

    /** Every read of the format, through every holder, against the oracle. */
    @Test
    void everyReadAnswersAsTheGrammarAndTheOptionsSay() {
        Set<String> texts = texts();
        int asked = 0;
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int digits = 0;
        int accepted = 0;
        for (Options options : optionSets()) {
            EpochSecondsFormat format = options.builder().build();
            for (String text : texts) {
                Answer expected = options.judge(text);
                asked += everyRead(format, text, expected);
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
    void theStandardFormatReadsAsTheOracleOfNoOption() {
        Options none = Options.none();
        int asked = 0;
        for (String text : texts()) {
            Answer expected = none.judge(text);
            asked += everyRead(EpochSecondsFormat.STANDARD, text, expected);
            asked += standard(text, expected);
        }
        assertTrue(asked > 0);
    }

    /** How many questions {@link #everyRead} asks of each text, which a sweep counts. */
    private static final int ASKED_OF_EACH = 1;

    /**
     * Asks every read of {@code format} of {@code text}: whole, ranged and of each holder, each of the three answers,
     * the verdict, a caller's refusal and the value's judgement. Answers one, for a text asked.
     */
    private static int everyRead(EpochSecondsFormat format, String text, Answer expected) {
        String prefix = "ab";
        String buffer = prefix + text + "yz";
        int from = prefix.length();
        int to = from + text.length();
        List<CharSequence> holders = List.of(text, new StringBuilder(text), CharBuffer.wrap(text));
        for (CharSequence holder : holders) {
            String what = text + " as " + holder.getClass().getSimpleName() + " under " + format.minLength() + ","
                    + format.maxLength() + "," + format.allowLeadingZeros() + "," + format.min() + ","
                    + format.exclusiveMin() + "," + format.max() + "," + format.exclusiveMax() + ","
                    + format.maxDigits();
            assertRead(expected, 0, what, text, () -> format.readInstant(holder), () -> format.readLong(holder),
                    () -> format.readString(holder), format.tryReadInstant(holder), format.tryReadLong(holder),
                    format.tryReadString(holder), format.isValid(holder));
        }
        CharSequence[] ranged = {buffer, new StringBuilder(buffer), CharBuffer.wrap(buffer)};
        for (CharSequence holder : ranged) {
            String what = text + " ranged in " + holder.getClass().getSimpleName();
            assertRead(expected, from, what, text, () -> format.readInstant(holder, from, to),
                    () -> format.readLong(holder, from, to), () -> format.readString(holder, from, to),
                    format.tryReadInstant(holder, from, to), format.tryReadLong(holder, from, to),
                    format.tryReadString(holder, from, to), format.isValid(holder, from, to));
        }
        if (text.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF)) {
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetFrom = prefix.length();
            int octetTo = octetFrom + text.getBytes(StandardCharsets.UTF_8).length;
            Answer inOctets = expected;
            String what = text + " as octets";
            boolean valid = format.isValid(octets, octetFrom, octetTo);
            assertRead(inOctets, octetFrom, what, text, () -> format.readInstant(octets, octetFrom, octetTo),
                    () -> format.readLong(octets, octetFrom, octetTo), () -> format.readString(octets, octetFrom,
                            octetTo), valid ? Optional.of(format.readInstant(octets, octetFrom, octetTo))
                            : Optional.empty(), valid ? OptionalLong.of(format.readLong(octets, octetFrom, octetTo))
                            : OptionalLong.empty(), valid ? Optional.of(format.readString(octets, octetFrom, octetTo))
                            : Optional.empty(), valid);
            assertRefusedAsData(format, expected, octetFrom, r -> r.readValue(octets, octetFrom, octetTo, s -> s));
        }
        assertRefusedAsData(format, expected, from, r -> r.readValue(buffer, from, to, s -> s));
        assertRefusedAsData(format, expected, 0, r -> r.readValue(text, s -> s));
        if (expected.accepted()) {
            long count = expected.count().longValueExact();
            assertEquals(written(format, count), Broken.of(out -> format.write(out, count)), text);
        } else if (expected.constraint() != null && !expected.length() && expected.count() == null
                && fitsLong(text)) {
            long count = Long.parseLong(text);
            Optional<Constraint> written = written(format, count);
            assertEquals(written, Broken.of(out -> format.write(out, count)), text);
            if (written.filter(c -> c == Constraint.MIN_LENGTH || c == Constraint.MAX_LENGTH).isEmpty()) {
                assertEquals(Optional.of(expected.constraint()), written, text);
            }
        }
        return ASKED_OF_EACH;
    }

    /**
     * What a write of the count is refused for, empty where it is written: the length of the text it would make, and
     * then the bounds.
     */
    private static Optional<Constraint> written(EpochSecondsFormat format, long seconds) {
        try {
            format.write(new StringBuilder(), seconds);
            return Optional.empty();
        } catch (EpochSecondsConstraintException e) {
            return Optional.of(e.constraint());
        }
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

    /**
     * The three answers and the verdict agree with the oracle and with each other: the text answered is
     * {@code given}, which is the text as it was given for a format's {@code readString} and the writer's for the
     * count's text of {@code STANDARD}'s {@code readLong}.
     */
    private static void assertRead(Answer expected, int from, String what, String given, Read instant, Read count,
            Read text, Optional<Instant> tryInstant, OptionalLong tryCount, Optional<String> tryText, boolean valid) {
        if (expected.accepted()) {
            long seconds = expected.count().longValueExact();
            assertEquals(Instant.ofEpochSecond(seconds), instant.read(), what);
            assertEquals(seconds, count.read(), what);
            assertEquals(given, text.read(), what);
            assertEquals(Optional.of(Instant.ofEpochSecond(seconds)), tryInstant, what);
            assertEquals(OptionalLong.of(seconds), tryCount, what);
            assertEquals(Optional.of(given), tryText, what);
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

    /** A format of a caller's refusal hands it what the oracle says, and a value function the count. */
    private static void assertRefusedAsData(EpochSecondsFormat format, Answer expected, int from,
            Function<EpochSecondsFormat, Object> read) {
        EpochSecondsFormat reading = reading(format);
        Object answer = Handed.handed(() -> read.apply(reading));
        if (expected.accepted()) {
            assertEquals(expected.count().longValueExact(), answer);
        } else if (expected.constraint() == null) {
            assertEquals(List.of("syntax", DateTimeSyntaxException.Reason.DIGIT, from + expected.digitAt()), answer);
        } else if (expected.length()) {
            assertEquals(List.of("length", expected.constraint(), expected.bound()), answer);
        } else {
            @SuppressWarnings("unchecked")
            List<Object> refused = (List<Object>) answer;
            assertEquals(List.of("constraint", expected.constraint()), refused.subList(0, 2));
            assertSame(reading, refused.get(2));
            assertEquals(expected.bound(), refused.get(3));
        }
    }

    /** The format's options, with a refusal answering a list of what it is handed. */
    private static EpochSecondsFormat reading(EpochSecondsFormat format) {
        EpochSecondsFormat.Builder builder = EpochSecondsFormat.builder().allowLeadingZeros(format.allowLeadingZeros())
                .minLength(format.minLength()).maxLength(format.maxLength());
        format.min().ifPresent(builder::min);
        format.exclusiveMin().ifPresent(builder::exclusiveMin);
        format.max().ifPresent(builder::max);
        format.exclusiveMax().ifPresent(builder::exclusiveMax);
        format.maxDigits().ifPresent(builder::maxDigits);
        return builder.readRefusal(Handed.epochSeconds(
                (text, from, to, reason, index) -> List.of("syntax", reason, index),
                (text, from, to, bound, index) -> List.of("syntax", DateTimeSyntaxException.Reason.DIGIT, index),
                (text, from, to, constraint, count, bound) -> List.of("length", constraint, bound),
                (text, from, to, p, constraint, bound) -> List.of("constraint", constraint, p, bound))).build();
    }

    /** {@code STANDARD}'s reads, with the count's text as {@link EpochSeconds#text(long)} writes the count read. */
    private static int standard(String text, Answer expected) {
        EpochSecondsFormat f = EpochSecondsFormat.STANDARD;
        String buffer = "ab" + text + "yz";
        int to = 2 + text.length();
        String written = expected.accepted() ? expected.count().toString() : null;
        assertRead(expected, 0, text, written, () -> f.readInstant(text), () -> f.readLong(text),
                () -> EpochSeconds.text(f.readLong(text)), f.tryReadInstant(text), f.tryReadLong(text),
                Written.text(f.tryReadLong(text)), f.isValid(text));
        assertRead(expected, 2, text, written, () -> f.readInstant(buffer, 2, to), () -> f.readLong(buffer, 2, to),
                () -> EpochSeconds.text(f.readLong(buffer, 2, to)), f.tryReadInstant(buffer, 2, to),
                f.tryReadLong(buffer, 2, to), Written.text(f.tryReadLong(buffer, 2, to)), f.isValid(buffer, 2, to));
        if (text.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF)) {
            byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
            int octetTo = 2 + text.getBytes(StandardCharsets.UTF_8).length;
            boolean valid = f.isValid(octets, 2, octetTo);
            assertRead(expected, 2, text + " as octets", written, () -> f.readInstant(octets, 2, octetTo),
                    () -> f.readLong(octets, 2, octetTo), () -> EpochSeconds.text(f.readLong(octets, 2, octetTo)),
                    valid ? Optional.of(f.readInstant(octets, 2, octetTo)) : Optional.empty(),
                    valid ? OptionalLong.of(f.readLong(octets, 2, octetTo)) : OptionalLong.empty(),
                    valid ? Optional.of(EpochSeconds.text(f.readLong(octets, 2, octetTo))) : Optional.empty(), valid);
        }
        return 1;
    }

    @Test
    void theIssuesCasesAreAnsweredAsItStatesThem() {
        assertEquals(0, EpochSecondsFormat.STANDARD.readLong("0"));
        assertEquals(0, EpochSecondsFormat.STANDARD.readLong("-0"));
        assertEquals("0", EpochSeconds.text(EpochSecondsFormat.STANDARD.readLong("-0")));
        assertEquals(Instant.ofEpochSecond(1_659_578_233), EpochSecondsFormat.STANDARD.readInstant("1659578233"));
        assertEquals(-1_659_578_233, EpochSecondsFormat.STANDARD.readLong("-1659578233"));
        assertEquals(Instant.parse("9999-12-31T23:59:59Z"), EpochSecondsFormat.STANDARD.readInstant("253402300799"));
        assertConstraint(Constraint.MAX, GREATEST, () -> EpochSecondsFormat.STANDARD.readInstant("253402300800"));
        assertEquals(Instant.parse("0000-01-01T00:00:00Z"), EpochSecondsFormat.STANDARD.readInstant("-62167219200"));
        assertConstraint(Constraint.MIN, LEAST, () -> EpochSecondsFormat.STANDARD.readInstant("-62167219201"));
        assertDigit(1, () -> EpochSecondsFormat.STANDARD.readInstant("007"));
        EpochSecondsFormat zeros = EpochSecondsFormat.builder().allowLeadingZeros(true).build();
        assertEquals(7, zeros.readLong("007"));
        assertEquals("7", EpochSeconds.text(zeros.readLong("007")));
        assertEquals("007", zeros.readString("007"));
        assertEquals(Instant.ofEpochSecond(7), zeros.readInstant("007"));
        assertEquals("0", EpochSeconds.text(zeros.readLong("-000")));
        assertDigit(0, () -> EpochSecondsFormat.STANDARD.readInstant("+1"));
        assertDigit(1, () -> EpochSecondsFormat.STANDARD.readInstant("1.5"));
        assertDigit(0, () -> EpochSecondsFormat.STANDARD.readInstant(""));
        assertDigit(1, () -> EpochSecondsFormat.STANDARD.readInstant("-"));
        assertDigit(1, () -> EpochSecondsFormat.STANDARD.readInstant("-x"));
        EpochSecondsFormat widest = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST).build();
        assertEquals(WIDEST, widest.readLong("999999999999999"));
        assertEquals(-WIDEST, widest.readLong("-999999999999999"));
        assertEquals(Instant.ofEpochSecond(WIDEST), widest.readInstant("999999999999999"));
        assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant("1000000000000000"));
        assertConstraint(Constraint.MIN, -WIDEST, () -> widest.readInstant("-1000000000000000"));
    }

    @Test
    void aTextOfAnyNumberOfDigitsIsRefusedForItsBoundAndNeverWraps() {
        EpochSecondsFormat widest = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST).maxLength(512).build();
        for (int digits = 16; digits <= 511; digits++) {
            for (char lead = '1'; lead <= '9'; lead += 4) {
                String text = lead + "0".repeat(digits - 1);
                assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant(text));
                assertConstraint(Constraint.MIN, -WIDEST, () -> widest.readInstant("-" + text));
                String within = text.substring(0, Math.min(64, digits));
                assertConstraint(Constraint.MAX, GREATEST, () -> EpochSecondsFormat.STANDARD.readInstant(within));
            }
        }
        // 2^64 and 2^64 + 1 wrap to 0 and 1 in a long, and are past every bound here.
        assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant("18446744073709551616"));
        assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant("18446744073709551617"));
        assertConstraint(Constraint.MIN, -WIDEST, () -> widest.readInstant("-18446744073709551616"));
        assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant("9223372036854775807"));
        assertConstraint(Constraint.MAX, WIDEST, () -> widest.readInstant("9223372036854775808"));
        assertConstraint(Constraint.MIN, -WIDEST, () -> widest.readInstant("-9223372036854775808"));
        assertConstraint(Constraint.MIN, -WIDEST, () -> widest.readInstant("-9223372036854775809"));
        EpochSecondsFormat handed = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST).readRefusal(
                Handed.epochSeconds((t, f, e, r, i) -> fail(), (t, f, e, b, i) -> fail(), (t, f, e, c, n, b) -> fail(),
                        (t, f, e, p, c, bound) -> c + " " + bound)).build();
        assertEquals("MAX " + WIDEST, Handed.handed(() -> handed.readLong("18446744073709551616")));
        assertEquals("MIN " + -WIDEST, Handed.handed(() -> handed.readLong("-9223372036854775809")));
        assertEquals("MAX " + WIDEST, Handed.handed(() -> handed.readLong("1000000000000000")));
    }

    @Test
    void theLengthIsJudgedFirstThenTheFormThenTheBounds() {
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> EpochSecondsFormat.STANDARD.readInstant("x".repeat(65)));
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> EpochSecondsFormat.STANDARD.readInstant("9".repeat(65)));
        assertDigit(63, () -> EpochSecondsFormat.STANDARD.readInstant("9".repeat(63) + "x"));
        assertConstraint(Constraint.MAX, GREATEST, () -> EpochSecondsFormat.STANDARD.readInstant("9".repeat(64)));
        assertConstraint(Constraint.MIN_LENGTH, 3,
                () -> EpochSecondsFormat.builder().minLength(3).build().readInstant("-x"));
        assertDigit(1, () -> EpochSecondsFormat.builder().minLength(3).build().readInstant("1x99999999999999"));
        assertDigit(1, () -> EpochSecondsFormat.builder().max(5).build().readInstant("9.9"));
        // A code point beyond the BMP counts one, and is refused where it stands once the length is admitted.
        assertDigit(1, () -> EpochSecondsFormat.builder().maxLength(2).build().readInstant("1\uD83D\uDE00"));
        assertConstraint(Constraint.MAX_LENGTH, 2, () -> EpochSecondsFormat.builder().maxLength(2).build()
                .readInstant("12\uD83D\uDE00"));
        byte[] emoji = "1\uD83D\uDE00".getBytes(StandardCharsets.UTF_8);
        assertDigit(1, () -> EpochSecondsFormat.builder().maxLength(2).build().readInstant(emoji, 0, emoji.length));
    }

    /** RFC 9651's Date, section 4.2.4: at most fifteen digits, leading zeros among them, and the sign not. */
    @Test
    void theDigitBoundCountsEveryDigitWrittenAndNotTheSign() {
        EpochSecondsFormat date = EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(15)
                .min(-WIDEST).max(WIDEST).build();
        assertEquals(WIDEST, date.readLong("9".repeat(15)));
        assertEquals(-WIDEST, date.readLong("-" + "9".repeat(15)));
        assertEquals(1, date.readLong("0".repeat(14) + "1"));
        assertEquals(-1, date.readLong("-" + "0".repeat(14) + "1"));
        assertDigit(15, () -> date.readInstant("1" + "0".repeat(15)));
        assertDigit(16, () -> date.readInstant("-1" + "0".repeat(15)));
        assertDigit(15, () -> date.readInstant("0".repeat(15) + "1"));
        assertDigit(16, () -> date.readInstant("-" + "0".repeat(15) + "1"));
        // Past the bound is refused there, a digit or any other character, and before the count is judged.
        assertDigit(15, () -> date.readInstant("9".repeat(15) + "x"));
        assertDigit(15, () -> date.readLong("9".repeat(15) + "."));
        assertDigit(14, () -> date.readString("9".repeat(14) + "x9"));
        assertFalse(date.isValid("1" + "0".repeat(15)));
        assertEquals(OptionalLong.empty(), date.tryReadLong("1" + "0".repeat(15)));
        byte[] octets = ("ab" + "1" + "0".repeat(15)).getBytes(StandardCharsets.US_ASCII);
        assertDigit(17, () -> date.readInstant(octets, 2, octets.length));
        assertDigit(17, () -> date.readInstant("ab" + "1" + "0".repeat(15) + "yz", 2, 18));
        EpochSecondsFormat two = EpochSecondsFormat.builder().maxDigits(2).max(5).build();
        assertDigit(2, () -> two.readInstant("123"));
        assertConstraint(Constraint.MAX, 5, () -> two.readInstant("12"));
        assertDigit(2, () -> Broken.of(out -> two.write(out, 123)));
        assertDigit(3, () -> Broken.of(out -> two.write(out, -123)));
        assertEquals(Optional.of(Constraint.MAX), Broken.of(out -> two.write(out, 12)));
        assertConstraint(Constraint.MAX_LENGTH, 64, () -> two.readInstant("1".repeat(65)));
        assertDigit(1, () -> two.readInstant("1x3"));
        // A leading zero's refusal is at the first place the bound reaches, so the two are one answer under 1.
        for (boolean zeros : List.of(false, true)) {
            EpochSecondsFormat one = EpochSecondsFormat.builder().allowLeadingZeros(zeros).maxDigits(1).build();
            assertDigit(1, () -> one.readInstant("00"));
            assertDigit(2, () -> one.readInstant("-00"));
            assertDigit(1, () -> one.readInstant("10"));
            assertEquals(0, one.readLong("-0"));
            assertEquals(9, one.readLong("9"));
        }
        assertDigit(2, () -> EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(2).build().readInstant(
                "007"));
        assertDigit(1, () -> EpochSecondsFormat.builder().maxDigits(2).build().readInstant("007"));
        // A bound the length never lets a text reach refuses nothing; one that admits no count refuses every text.
        EpochSecondsFormat above = EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(100).build();
        assertEquals(7, above.readLong("0".repeat(63) + "7"));
        EpochSecondsFormat nothing = EpochSecondsFormat.builder().maxDigits(1).minLength(3).build();
        assertConstraint(Constraint.MIN_LENGTH, 3, () -> nothing.readInstant("-1"));
        assertDigit(1, () -> nothing.readInstant("123"));
        assertDigit(2, () -> nothing.readInstant("-12"));
        EpochSecondsFormat reading = EpochSecondsFormat.builder().maxDigits(3).readRefusal(Handed.epochSeconds(
                (t, f, e, r, i) -> r + " " + i, (t, f, e, b, i) -> "maxDigits " + b + " " + i,
                (t, f, e, c, n, b) -> fail(), (t, f, e, p, c, bound) -> fail())).build();
        assertEquals("maxDigits 3 3", Handed.handed(() -> reading.readLong("1234")));
        assertEquals("maxDigits 3 4", Handed.handed(() -> reading.readLong("-1234")));
        assertEquals("DIGIT 3", Handed.handed(() -> reading.readLong("123x")));
        assertEquals("DIGIT 1", Handed.handed(() -> reading.readLong("01")));
        EpochSecondsFormat one = EpochSecondsFormat.builder().maxDigits(1).readRefusal(Handed.epochSeconds(
                (t, f, e, r, i) -> r + " " + i, (t, f, e, b, i) -> "maxDigits " + b + " " + i,
                (t, f, e, c, n, b) -> fail(), (t, f, e, p, c, bound) -> fail())).build();
        assertEquals("DIGIT 1", Handed.handed(() -> one.readLong("01")));
        assertEquals("maxDigits 1 1", Handed.handed(() -> one.readLong("10")));
        EpochSecondsFormat padded = EpochSecondsFormat.builder().maxDigits(1).allowLeadingZeros(true).readRefusal(
                Handed.epochSeconds((t, f, e, r, i) -> r + " " + i, (t, f, e, b, i) -> "maxDigits " + b + " " + i,
                        (t, f, e, c, n, b) -> fail(), (t, f, e, p, c, bound) -> fail())).build();
        assertEquals("maxDigits 1 1", Handed.handed(() -> padded.readLong("01")));
        assertEquals(123L, Handed.handed(() -> reading.readLong("123")));
        assertEquals(Optional.empty(), reading.tryReadInstant("1234"));
    }

    @Test
    void aBuilderRefusesTheOptionsThatMakeNoFormat() {
        List<EpochSecondsFormat.Builder> refused = List.of(
                EpochSecondsFormat.builder().min(WIDEST + 1).max(WIDEST + 2),
                EpochSecondsFormat.builder().min(-WIDEST - 1),
                EpochSecondsFormat.builder().max(WIDEST + 1),
                EpochSecondsFormat.builder().exclusiveMin(-WIDEST - 1),
                EpochSecondsFormat.builder().exclusiveMax(WIDEST + 1),
                EpochSecondsFormat.builder().max(Long.MIN_VALUE),
                EpochSecondsFormat.builder().min(Long.MAX_VALUE),
                EpochSecondsFormat.builder().min(1).exclusiveMin(0),
                EpochSecondsFormat.builder().max(1).exclusiveMax(2),
                EpochSecondsFormat.builder().min(2).max(1),
                EpochSecondsFormat.builder().min(1).exclusiveMax(1),
                EpochSecondsFormat.builder().exclusiveMin(1).max(1),
                EpochSecondsFormat.builder().exclusiveMin(1).exclusiveMax(1),
                EpochSecondsFormat.builder().min(GREATEST + 1),
                EpochSecondsFormat.builder().exclusiveMin(GREATEST),
                EpochSecondsFormat.builder().max(LEAST - 1),
                EpochSecondsFormat.builder().exclusiveMax(LEAST),
                EpochSecondsFormat.builder().minLength(-1),
                EpochSecondsFormat.builder().maxLength(0),
                EpochSecondsFormat.builder().maxLength(513),
                EpochSecondsFormat.builder().minLength(65),
                EpochSecondsFormat.builder().minLength(3).maxLength(2),
                EpochSecondsFormat.builder().maxDigits(0),
                EpochSecondsFormat.builder().maxDigits(-1),
                EpochSecondsFormat.builder().maxDigits(513),
                EpochSecondsFormat.builder().maxDigits(Integer.MIN_VALUE),
                EpochSecondsFormat.builder().maxDigits(Integer.MAX_VALUE));
        for (EpochSecondsFormat.Builder builder : refused) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, builder::build);
            assertFalse(e instanceof DateTimeParserException, e::toString);
        }
        List<EpochSecondsFormat.Builder> built = List.of(
                EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST),
                EpochSecondsFormat.builder().exclusiveMin(-WIDEST).exclusiveMax(WIDEST),
                EpochSecondsFormat.builder().min(7).max(7),
                EpochSecondsFormat.builder().min(GREATEST),
                EpochSecondsFormat.builder().exclusiveMin(GREATEST - 1),
                EpochSecondsFormat.builder().max(LEAST),
                EpochSecondsFormat.builder().exclusiveMax(LEAST + 1),
                EpochSecondsFormat.builder().min(GREATEST + 1).max(WIDEST),
                EpochSecondsFormat.builder().minLength(64),
                EpochSecondsFormat.builder().maxLength(512).minLength(512),
                // Admit nothing, and yet are no contradiction of a bound: as a date's, the format refuses every count.
                EpochSecondsFormat.builder().exclusiveMin(5).exclusiveMax(6),
                EpochSecondsFormat.builder().maxDigits(1),
                EpochSecondsFormat.builder().maxDigits(512),
                EpochSecondsFormat.builder().maxDigits(512).maxLength(1),
                EpochSecondsFormat.builder().maxDigits(1).minLength(3));
        for (EpochSecondsFormat.Builder builder : built) {
            builder.build();
        }
        EpochSecondsFormat nothing = EpochSecondsFormat.builder().exclusiveMin(5).exclusiveMax(6).build();
        assertConstraint(Constraint.EXCLUSIVE_MIN, 5, () -> nothing.readInstant("5"));
        assertConstraint(Constraint.EXCLUSIVE_MAX, 6, () -> nothing.readInstant("6"));
        assertEquals(GREATEST, EpochSecondsFormat.builder().exclusiveMin(GREATEST - 1).build().readLong(
                "253402300799"));
    }

    @Test
    void theAccessorsAnswerTheOptionsAndTheDefaults() {
        EpochSecondsFormat any = EpochSecondsFormat.STANDARD;
        assertEquals(List.of(OptionalLong.of(LEAST), OptionalLong.empty(), OptionalLong.of(GREATEST),
                OptionalLong.empty()), List.of(any.min(), any.exclusiveMin(), any.max(), any.exclusiveMax()));
        assertEquals(List.of(false, 0L, 64L), List.of(any.allowLeadingZeros(), any.minLength(), any.maxLength()));
        EpochSecondsFormat set = EpochSecondsFormat.builder().exclusiveMin(-3).max(5).max(9).allowLeadingZeros(true)
                .minLength(2).maxLength(100).build();
        assertEquals(List.of(OptionalLong.empty(), OptionalLong.of(-3), OptionalLong.of(9), OptionalLong.empty()),
                List.of(set.min(), set.exclusiveMin(), set.max(), set.exclusiveMax()));
        assertEquals(List.of(true, 2L, 100L), List.of(set.allowLeadingZeros(), set.minLength(), set.maxLength()));
        EpochSecondsFormat upper = EpochSecondsFormat.builder().exclusiveMax(0).build();
        assertEquals(List.of(OptionalLong.of(LEAST), OptionalLong.empty(), OptionalLong.empty(), OptionalLong.of(0)),
                List.of(upper.min(), upper.exclusiveMin(), upper.max(), upper.exclusiveMax()));
        assertFalse(EpochSecondsFormat.builder().allowLeadingZeros(true).allowLeadingZeros(false).build()
                .allowLeadingZeros());
        assertEquals(OptionalLong.empty(), any.maxDigits());
        assertEquals(OptionalLong.of(15), EpochSecondsFormat.builder().maxDigits(9).maxDigits(15).build().maxDigits());
        assertEquals(OptionalLong.of(512), EpochSecondsFormat.builder().maxDigits(512).build().maxDigits());
        assertDigit(2, () -> EpochSecondsFormat.builder().maxDigits(2).build().readValue("123", t -> t));
    }

    @Test
    void aConstraintRefusalStatesTheOptionAndItsFigure() {
        assertEquals("the instant is after max 253402300799",
                assertThrows(EpochSecondsConstraintException.class, () -> EpochSecondsFormat.STANDARD.readInstant(
                "253402300800"))
                        .getMessage());
        assertEquals("the instant is before min -62167219200",
                assertThrows(EpochSecondsConstraintException.class, () -> EpochSecondsFormat.STANDARD.readInstant(
                "-62167219201"))
                        .getMessage());
        assertEquals("the instant is not after exclusiveMin 10",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSecondsFormat.builder().exclusiveMin(10).build().readInstant("10")).getMessage());
        assertEquals("the instant is not before exclusiveMax 10",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSecondsFormat.builder().exclusiveMax(10).build().readInstant("10")).getMessage());
        assertEquals("the text is longer than maxLength, 64 code points",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSecondsFormat.STANDARD.readInstant("1".repeat(65))).getMessage());
        assertEquals("the text is shorter than minLength, 3 code points",
                assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSecondsFormat.builder().minLength(3).build().readInstant("1")).getMessage());
        assertEquals("expected a digit at index 1, where the text ends",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.STANDARD.readInstant("-"))
                        .getMessage());
        assertEquals("unexpected character at index 4",
                assertThrows(DateTimeSyntaxException.class,
                        () -> EpochSecondsFormat.STANDARD.readInstant("ab-1xy", 2, 5)).getMessage());
        assertEquals("the digit at index 1 follows a leading 0, which allowLeadingZeros admits where maxDigits is not 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.STANDARD.readInstant("007"))
                        .getMessage());
        assertEquals("the digit at index 2 follows a leading 0, which allowLeadingZeros admits where maxDigits is not 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.builder().allowLeadingZeros(true)
                        .maxDigits(1).build().readInstant("-00")).getMessage());
        assertEquals("digit past maxDigits at index 15",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.builder().maxDigits(15).build()
                        .readInstant("1" + "0".repeat(15))).getMessage());
        assertEquals("digit past maxDigits at index 3",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.builder().allowLeadingZeros(true)
                        .maxDigits(2).build().readInstant("-007")).getMessage());
        assertEquals("unexpected character at index 1",
                assertThrows(DateTimeSyntaxException.class, () -> EpochSecondsFormat.STANDARD.readInstant("0x"))
                .getMessage());
    }

    @Test
    void aRefusalHoldsNothingOfTheText() {
        EpochSecondsFormat narrow = EpochSecondsFormat.builder().min(-5).max(5).minLength(2).build();
        for (String text : List.of("86x420", "-86x42", "8642.0", "08642", "-08642", "+86420", "86420", "-86420x",
                "8".repeat(70), "86420" + "8".repeat(30), "7", "-8642")) {
            byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
            List<Read> reads = new ArrayList<>(
                    List.<Read>of(() -> narrow.readInstant(text), () -> narrow.readLong(text),
                    () -> narrow.readString(text), () -> narrow.readInstant(octets, 0, octets.length)));
            if (!EpochSecondsFormat.STANDARD.isValid(text)) {
                reads.addAll(List.<Read>of(() -> EpochSecondsFormat.STANDARD.readInstant(text),
                        () -> EpochSecondsFormat.STANDARD.readLong(octets, 0, octets.length)));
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
        EpochSecondsTextException written = assertThrows(EpochSecondsTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(86_420, 135_791)));
        assertEquals(EpochSecondsTextException.Reason.FRACTION, written.reason());
        assertFalse(written.getMessage().matches(".*[0-9].*"), written.getMessage());
        assertNull(written.getCause());
    }

    /**
     * The plain writes, {@code EpochSeconds.text} of a count and of an instant and {@code writeText}, write as the
     * format of no option does: the canonical text of a count in the years 0000 to 9999, and a refusal for {@code MIN}
     * or {@code MAX} of one outside them, which writes nothing, as {@link EpochSecondsFormat#STANDARD}'s write gives it.
     * A fraction of a second is refused first, whatever the count.
     */
    @Test
    void thePlainWritesWriteAsTheFormatOfNoOption() {
        byte[] destination = new byte[24];
        for (long seconds : List.of(0L, 1L, -1L, 9L, -9L, 10L, -10L, 1_659_578_233L, -1_659_578_233L, LEAST, GREATEST,
                LEAST - 1, GREATEST + 1, WIDEST, -WIDEST, WIDEST + 1, -WIDEST - 1, Long.MAX_VALUE, Long.MIN_VALUE,
                Long.MIN_VALUE + 1, 1_000_000_000_000_000_000L)) {
            String expected = Long.toString(seconds);
            boolean within = seconds >= LEAST && seconds <= GREATEST;
            Constraint side = seconds < LEAST ? Constraint.MIN : Constraint.MAX;
            boolean instant = seconds >= Instant.MIN.getEpochSecond() && seconds <= Instant.MAX.getEpochSecond();
            if (within) {
                assertEquals(expected, EpochSeconds.text(seconds));
                assertEquals(expected, EpochSeconds.text(Instant.ofEpochSecond(seconds)));
                StringBuilder sink = new StringBuilder();
                EpochSecondsFormat.STANDARD.write(sink, seconds);
                assertEquals(sink.toString(), EpochSeconds.text(seconds));
            } else {
                assertEquals(side, assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSeconds.text(seconds)).constraint());
                assertEquals(side, assertThrows(EpochSecondsConstraintException.class,
                        () -> EpochSecondsFormat.STANDARD.write(new StringBuilder(), seconds)).constraint());
                if (instant) {
                    assertEquals(side, assertThrows(EpochSecondsConstraintException.class,
                            () -> EpochSeconds.text(Instant.ofEpochSecond(seconds))).constraint());
                    assertEquals(EpochSecondsTextException.Reason.FRACTION, assertThrows(
                            EpochSecondsTextException.class, () -> EpochSeconds.text(Instant.ofEpochSecond(seconds,
                                    1))).reason());
                }
            }
            for (int offset : List.of(0, 3)) {
                java.util.Arrays.fill(destination, (byte) '#');
                if (!within) {
                    assertEquals(side, assertThrows(EpochSecondsConstraintException.class,
                            () -> EpochSeconds.writeText(seconds, destination, offset)).constraint());
                    byte[] untouched = new byte[destination.length];
                    java.util.Arrays.fill(untouched, (byte) '#');
                    assertArrayEquals(untouched, destination);
                    continue;
                }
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
                EpochSecondsFormat widest = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST).build();
                StringBuilder sink = new StringBuilder();
                widest.write(sink, seconds);
                assertEquals(expected, sink.toString());
                assertEquals(seconds, widest.readLong(sink));
            }
        }
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.writeText(1, new byte[4], -1));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSeconds.writeText(1, new byte[4], 4));
        assertThrows(NullPointerException.class, () -> EpochSeconds.writeText(1, null, 0));
        assertThrows(NullPointerException.class, () -> EpochSeconds.text((Instant) null));
        assertEquals(EpochSecondsTextException.Reason.FRACTION, assertThrows(EpochSecondsTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(0, 1))).reason());
        assertEquals(EpochSecondsTextException.Reason.FRACTION, assertThrows(EpochSecondsTextException.class,
                () -> EpochSeconds.text(Instant.ofEpochSecond(-1, 999_999_999))).reason());
        assertEquals("-1", EpochSeconds.text(Instant.parse("1969-12-31T23:59:59Z")));
    }

    @Test
    void aCountIsADateTimeAtTheUnknownOffset() {
        assertEquals(OffsetDateTime.parse("2022-08-04T01:57:13Z"), EpochSeconds.dateTime(1_659_578_233));
        assertEquals(ZoneOffset.UTC, EpochSeconds.dateTime(0).getOffset());
        assertEquals("1970-01-01T00:00:00Z", Written.dateTime(EpochSeconds.dateTime(0), ZeroOffset.UNKNOWN));
        assertEquals("0000-01-01T00:00:00Z", Written.dateTime(EpochSeconds.dateTime(LEAST), ZeroOffset.UNKNOWN));
        assertEquals("9999-12-31T23:59:59Z", Written.dateTime(EpochSeconds.dateTime(GREATEST), ZeroOffset.UNKNOWN));
        assertEquals(OffsetDateTime.of(-1, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC), EpochSeconds.dateTime(LEAST - 1));
        assertEquals(OffsetDateTime.of(10_000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC), EpochSeconds.dateTime(GREATEST + 1));
        assertEquals(DateTimeTextException.Reason.YEAR, assertThrows(DateTimeTextException.class,
                () -> Written.dateTime(EpochSeconds.dateTime(GREATEST + 1), ZeroOffset.UNKNOWN)).reason());
        assertEquals(31_690_708, EpochSeconds.dateTime(WIDEST).getYear());
        assertEquals(-31_686_769, EpochSeconds.dateTime(-WIDEST).getYear());
        assertThrows(DateTimeException.class, () -> EpochSeconds.dateTime(Long.MAX_VALUE));
        assertThrows(DateTimeException.class, () -> EpochSeconds.dateTime(Long.MIN_VALUE));
        assertEquals(OffsetDateTime.parse("2022-08-04T01:57:13Z"), EpochSecondsFormat.STANDARD.readValue("1659578233",
                EpochSeconds::dateTime));
        for (long seconds = LEAST; seconds <= GREATEST; seconds += 86_399_999L) {
            assertEquals(Instant.ofEpochSecond(seconds), EpochSeconds.dateTime(seconds).toInstant());
        }
    }

    @Test
    void theFunctionsAreCalledAsTheOtherFormatsCallThem() {
        int[] calls = new int[2];
        EpochSecondsValue<Long> value = seconds -> {
            calls[0]++;
            return seconds == 13 ? null : seconds;
        };
        EpochSecondsFormat.Builder options = EpochSecondsFormat.builder().max(100);
        EpochSecondsFormat format = options.readRefusal(Handed.epochSeconds((t, f, e, r, i) -> {
            calls[1]++;
            throw new AssertionError();
        }, (t, f, e, b, i) -> {
            calls[1]++;
            throw new AssertionError();
        }, (t, f, e, c, n, b) -> {
            calls[1]++;
            throw new AssertionError();
        }, (t, f, e, p, c, s) -> {
            calls[1]++;
            throw new AssertionError();
        })).build();
        assertEquals(Optional.of(7L), format.tryReadValue("7", value));
        assertEquals(Optional.empty(), format.tryReadValue("x", value));
        assertEquals(Optional.empty(), format.tryReadValue("101", value));
        assertEquals(Optional.empty(), format.tryReadValue("1".repeat(65), value));
        assertThrows(NullPointerException.class, () -> format.tryReadValue("13", value));
        assertThrows(NullPointerException.class, () -> format.readValue("13", value));
        assertEquals(List.of(3, 0), List.of(calls[0], calls[1]));
        assertTrue(format.isValid("7"));
        assertFalse(format.isValid("101"));
        assertEquals(Optional.of(Constraint.MAX), Broken.of(out -> format.write(out, 101)));
        assertEquals(7, format.readLong("7"));
        assertEquals("7", format.readString("7"));
        assertEquals(OptionalLong.empty(), format.tryReadLong("101"));
        assertEquals(Optional.empty(), format.tryReadString("x"));
        assertEquals(Optional.empty(), format.tryReadInstant("x"));
        assertEquals(List.of(3, 0), List.of(calls[0], calls[1]));
        assertThrows(AssertionError.class, () -> format.readLong("101"));
        assertEquals(List.of(3, 1), List.of(calls[0], calls[1]));
        // A builder changed after it built a format leaves the format as it was.
        options.allowLeadingZeros(true);
        assertEquals(Instant.ofEpochSecond(7), options.build().readInstant("07"));
        assertFalse(format.allowLeadingZeros());
        assertEquals(OptionalLong.of(100), format.max());
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.builder().writeRefusal(null));
        assertThrows(NullPointerException.class, () -> format.readValue("7", null));
        assertThrows(NullPointerException.class, () -> format.tryReadValue("7", null));
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.STANDARD.readInstant((CharSequence) null));
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.STANDARD.readLong((CharSequence) null));
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.STANDARD.readLong((byte[]) null, 0, 0));
        assertThrows(NullPointerException.class, () -> EpochSecondsFormat.STANDARD.isValid((CharSequence) null));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSecondsFormat.STANDARD.readLong("12", 1, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSecondsFormat.STANDARD.isValid("12", -1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> EpochSecondsFormat.STANDARD.tryReadLong("12", 2, 1));
    }

    @Test
    void aRefusalOfOctetsIsHandedTheirCharacters() {
        byte[] octets = "at -1x;".getBytes(StandardCharsets.US_ASCII);
        EpochSecondsFormat format = EpochSecondsFormat.builder().readRefusal(Handed.epochSeconds(
                (text, from, to, reason, index) -> List.of(text.length(), text.subSequence(from, to).toString(), index),
                (t, f, e, b, i) -> fail(), (t, f, e, c, n, b) -> fail(), (t, f, e, p, c, s) -> fail())).build();
        Object handed = Handed.handed(() -> format.readLong(octets, 3, 6));
        assertEquals(List.of(7, "-1x", 5), handed);
    }

    private static void assertDigit(int index, Read read) {
        DateTimeSyntaxException e = assertThrows(DateTimeSyntaxException.class, read::read);
        assertEquals(DateTimeSyntaxException.Reason.DIGIT, e.reason());
        assertEquals(index, e.index());
    }

    private static void assertConstraint(Constraint constraint, long bound, Read read) {
        EpochSecondsConstraintException e = assertThrows(EpochSecondsConstraintException.class, read::read);
        assertEquals(constraint, e.constraint());
        assertEquals(bound, e.bound());
    }
}
