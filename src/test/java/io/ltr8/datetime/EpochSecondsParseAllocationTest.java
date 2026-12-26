package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.MADE;
import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.answered;
import static io.ltr8.datetime.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a read of a count of seconds allocates, in each of its three answers: the count, a {@code long}, allocates
 * nothing; the instant and the text allocate their value and nothing beyond it; and a caller's refusal that answers an
 * exception it made once allocates nothing. The README states these figures, and this test holds each as a ceiling.
 */
class EpochSecondsParseAllocationTest {

    private static final EpochSecondsValue<Object> COUNT = seconds -> Boolean.TRUE;
    private static final EpochSecondsFormat.ReadRefusal REFUSAL = new EpochSecondsFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                EpochSecondsConstraintException.Constraint constraint, int bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long seconds) {
            return MADE;
        }
    };
    private static final byte[] DESTINATION = new byte[24];

    private static final String COUNT_TEXT = "1659578233";
    private static final long SECONDS = 1_659_578_233L;
    private static final String IN_BUFFER = "at 1659578233;";
    private static final int FROM = 3;
    private static final int TO = FROM + COUNT_TEXT.length();
    private static final byte[] OCTETS = IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder BUILDER = new StringBuilder(COUNT_TEXT);
    private static final String REFUSED = "1659578233.5";
    private static final byte[] REFUSED_OCTETS = REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final String OUTSIDE = "253402300800";
    private static final String LONG = "0".repeat(64) + "1";
    private static final byte[] TEXT = COUNT_TEXT.getBytes(StandardCharsets.ISO_8859_1);
    private static final EpochSecondsFormat READING = EpochSecondsFormat.builder().readRefusal(REFUSAL).build();
    private static final EpochSecondsFormat CONFIGURED = EpochSecondsFormat.builder().allowLeadingZeros(true)
            .min(0).exclusiveMax(2_000_000_000L).maxLength(20).build();
    /** RFC 9651's Date: fifteen digits, led by zeros or not, over its range. */
    private static final EpochSecondsFormat DIGITS = EpochSecondsFormat.builder().allowLeadingZeros(true)
            .maxDigits(15).min(-999_999_999_999_999L).max(999_999_999_999_999L).build();
    private static final EpochSecondsFormat DIGITS_READING = EpochSecondsFormat.builder().allowLeadingZeros(true)
            .maxDigits(15).min(-999_999_999_999_999L).max(999_999_999_999_999L).readRefusal(REFUSAL).build();
    private static final String PAST_DIGITS = "1000000000000000";
    private static final EpochSecondsFormat CONFIGURED_READING = EpochSecondsFormat.builder().allowLeadingZeros(true)
            .min(0).exclusiveMax(2_000_000_000L).maxLength(20).readRefusal(REFUSAL).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void count() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Epoch seconds");
        Runnable instant = () -> sink = Instant.ofEpochSecond(SECONDS);
        Runnable text = () -> sink = new String(TEXT, StandardCharsets.ISO_8859_1);
        Runnable optionalLong = () -> sink = OptionalLong.of(SECONDS);

        ledger.none("EpochSeconds.parseLong \"" + COUNT_TEXT + "\"", () -> sink = EpochSeconds.parseLong(COUNT_TEXT)
                == 0);
        ledger.none("EpochSeconds.parseLong ranged", () -> sink = EpochSeconds.parseLong(IN_BUFFER, FROM, TO) == 0);
        ledger.none("EpochSeconds.parseLong StringBuilder", () -> sink = EpochSeconds.parseLong(BUILDER) == 0);
        ledger.none("EpochSeconds.parseLong byte[]", () -> sink = EpochSeconds.parseLong(OCTETS, FROM, TO) == 0);
        ledger.atMost("EpochSeconds.tryParseLong: the OptionalLong", () -> sink = EpochSeconds.tryParseLong(
                COUNT_TEXT), optionalLong);
        ledger.noneBeyond("EpochSeconds.parse", () -> sink = EpochSeconds.parse(COUNT_TEXT), instant);
        ledger.noneBeyond("EpochSeconds.parse ranged", () -> sink = EpochSeconds.parse(IN_BUFFER, FROM, TO), instant);
        ledger.noneBeyond("EpochSeconds.parse StringBuilder", () -> sink = EpochSeconds.parse(BUILDER), instant);
        ledger.noneBeyond("EpochSeconds.parse byte[]", () -> sink = EpochSeconds.parse(OCTETS, FROM, TO), instant);
        ledger.beyondAtMost("EpochSeconds.tryParse", () -> sink = EpochSeconds.tryParse(COUNT_TEXT), instant,
                OPTIONAL);
        ledger.beyondAtMost("EpochSeconds.parseText", () -> sink = EpochSeconds.parseText(COUNT_TEXT), text,
                () -> sink = new byte[10]);
        ledger.beyondAtMost("EpochSeconds.tryParseText", () -> sink = EpochSeconds.tryParseText(COUNT_TEXT), text,
                () -> {
                    sink = new byte[10];
                    sink = java.util.Optional.of(Boolean.TRUE);
                });
        ledger.none("EpochSeconds.isValid", () -> sink = EpochSeconds.isValid(COUNT_TEXT));
        ledger.none("EpochSeconds.isValid ranged", () -> sink = EpochSeconds.isValid(IN_BUFFER, FROM, TO));
        ledger.none("EpochSeconds.isValid byte[]", () -> sink = EpochSeconds.isValid(OCTETS, FROM, TO));

        ledger.throwsAtMost("EpochSeconds.parse refused \"" + REFUSED + "\"", DateTimeSyntaxException.class,
                () -> sink = EpochSeconds.parse(REFUSED), 2872);
        ledger.throwsAtMost("EpochSeconds.parseLong refused", DateTimeSyntaxException.class,
                () -> sink = EpochSeconds.parseLong(REFUSED) == 0, 2872);
        ledger.none("EpochSeconds.tryParse refused", () -> sink = EpochSeconds.tryParse(REFUSED));
        ledger.none("EpochSeconds.tryParseLong refused", () -> sink = EpochSeconds.tryParseLong(REFUSED));
        ledger.none("EpochSeconds.tryParseText refused", () -> sink = EpochSeconds.tryParseText(REFUSED));
        ledger.none("EpochSeconds.isValid refused", () -> sink = EpochSeconds.isValid(REFUSED));
        ledger.throwsAtMost("EpochSeconds.parse outside its bounds \"" + OUTSIDE + "\"",
                EpochSecondsConstraintException.class, () -> sink = EpochSeconds.parse(OUTSIDE), 2800);
        ledger.none("EpochSeconds.tryParseLong outside its bounds", () -> sink = EpochSeconds.tryParseLong(OUTSIDE));
        ledger.throwsAtMost("EpochSeconds.parse refused for its length", EpochSecondsConstraintException.class,
                () -> sink = EpochSeconds.parse(LONG), 2800);
        ledger.none("EpochSeconds.isValid refused for its length", () -> sink = EpochSeconds.isValid(LONG));

        ledger.none("a format reading the caller's functions", () -> sink = READING.readValue(COUNT_TEXT, COUNT));
        ledger.none("the same, ranged", () -> sink = READING.readValue(IN_BUFFER, FROM, TO, COUNT));
        ledger.none("the same, byte[]", () -> sink = READING.readValue(OCTETS, FROM, TO, COUNT));
        ledger.none("the same, refused", answered(() -> sink = READING.readValue(REFUSED, COUNT)));
        ledger.none("the same, outside its bounds", answered(() -> sink = READING.readValue(OUTSIDE, COUNT)));
        ledger.none("the same, refused for its length", answered(() -> sink = READING.readValue(LONG, COUNT)));
        ledger.atMost("the same, byte[] refused: the octets' view", answered(() -> sink = READING.readValue(
                REFUSED_OCTETS, 0, REFUSED_OCTETS.length, COUNT)), () -> sink = Input.sequence(REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = READING.tryReadValue(COUNT_TEXT, COUNT),
                OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = READING.tryReadValue(REFUSED, COUNT));

        ledger.none("a configured format, .readLong", () -> sink = CONFIGURED.readLong("007") == 0);
        ledger.noneBeyond("the same, .readInstant", () -> sink = CONFIGURED.readInstant(COUNT_TEXT), instant);
        ledger.none("the same, .isValid", () -> sink = CONFIGURED.isValid(COUNT_TEXT));
        ledger.throwsAtMost("the same, .readInstant outside its bounds", EpochSecondsConstraintException.class,
                () -> sink = CONFIGURED.readInstant("2000000000"), 2800);
        ledger.none("the same, .tryReadLong outside its bounds", () -> sink = CONFIGURED.tryReadLong("2000000000"));
        ledger.none("a configured format reading the caller's functions, outside",
                answered(() -> sink = CONFIGURED_READING.readValue("2000000000", COUNT)));

        ledger.none("a format of maxDigits 15, .readLong", () -> sink = DIGITS.readLong(COUNT_TEXT) == 0);
        ledger.none("the same, .readLong ranged", () -> sink = DIGITS.readLong(IN_BUFFER, FROM, TO) == 0);
        ledger.none("the same, .readLong byte[]", () -> sink = DIGITS.readLong(OCTETS, FROM, TO) == 0);
        ledger.noneBeyond("the same, .readInstant", () -> sink = DIGITS.readInstant(COUNT_TEXT), instant);
        ledger.none("the same, .isValid", () -> sink = DIGITS.isValid(COUNT_TEXT));
        ledger.throwsAtMost("the same, .readInstant past its digits \"" + PAST_DIGITS + "\"",
                DateTimeSyntaxException.class,
                () -> sink = DIGITS.readInstant(PAST_DIGITS), 2872);
        ledger.none("the same, .tryReadLong past its digits", () -> sink = DIGITS.tryReadLong(PAST_DIGITS));
        ledger.none("the same, .isValid past its digits", () -> sink = DIGITS.isValid(PAST_DIGITS));
        ledger.none("the same, reading the caller's functions, past its digits",
                answered(() -> sink = DIGITS_READING.readValue(PAST_DIGITS, COUNT)));

        ledger.beyondAtMost("EpochSeconds.text", () -> sink = EpochSeconds.text(SECONDS), text,
                () -> sink = new byte[10]);
        ledger.none("EpochSeconds.writeText", () -> sink = EpochSeconds.writeText(SECONDS, DESTINATION, 0));
    }
}
