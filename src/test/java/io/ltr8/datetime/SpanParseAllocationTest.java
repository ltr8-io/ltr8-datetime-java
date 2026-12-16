package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Period;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a parse of a duration or a period allocates: on success, beyond the value it returns; on a refusal, by the
 * throwing form and by the forms that do not throw; and what {@code text} allocates beyond the string it returns.
 * The README states these figures, and this test holds each as a ceiling.
 *
 * <p>The text is read in place, so a {@code String}, another {@link CharSequence}, a range of a larger buffer and a
 * range of octets cost the same, and each is measured. A parser built reading a caller's functions that capture
 * nothing and build nothing makes a parse that allocates nothing, and a validating parser, whose value is
 * {@code Boolean.TRUE} and whose refusal keeps why in a static field, is measured as one.
 */
class SpanParseAllocationTest {

    private static final DurationValue<Object> DURATION_FIELDS = (seconds, nano) -> Boolean.TRUE;
    private static final DurationRefusal<Object> DURATION_REFUSAL = new DurationRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            return Boolean.FALSE;
        }

        @Override
        public Object length(CharSequence text, int from, int to, DurationConstraintException.Constraint constraint,
                int bound) {
            return Boolean.FALSE;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DurationParser<?> parser,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            return Boolean.FALSE;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return Boolean.FALSE;
        }
    };
    private static final PeriodValue<Object> PERIOD_FIELDS = months -> Boolean.TRUE;
    private static final PeriodRefusal<Object> PERIOD_REFUSAL = new PeriodRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            return Boolean.FALSE;
        }

        @Override
        public Object length(CharSequence text, int from, int to, PeriodConstraintException.Constraint constraint,
                int bound) {
            return Boolean.FALSE;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, PeriodParser<?> parser,
                PeriodConstraintException.Constraint constraint, int months) {
            return Boolean.FALSE;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return Boolean.FALSE;
        }
    };
    private static final byte[] DESTINATION = new byte[64];
    /** What a validating parser's refusal records: a refusal writes them, and allocates nothing to. */
    private static Enum<?> why;
    private static int at;
    private static final String LONG = "P" + "0".repeat(63) + "1M";
    private static final byte[] LONG_OCTETS = LONG.getBytes(StandardCharsets.US_ASCII);

    private static final String DURATION = "P1DT1H30M0.5S";
    private static final String DURATION_IN_BUFFER = "for P1DT1H30M0.5S;";
    private static final int DURATION_FROM = 4;
    private static final int DURATION_TO = DURATION_FROM + DURATION.length();
    private static final byte[] DURATION_OCTETS = DURATION_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder DURATION_BUILDER = new StringBuilder(DURATION);
    private static final String DURATION_REFUSED = "P1DT1H30M0.5H";
    private static final byte[] DURATION_REFUSED_OCTETS = DURATION_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final String DURATION_OUTSIDE = "P1DT1H30M0.25S";
    private static final String DURATION_PAST = "P106752D";
    private static final Duration DURATION_VALUE = Duration.ofSeconds(91_800, 500_000_000);
    // As in DateTimeParseAllocationTest: a text row's value is its String made from octets, as text makes it.
    private static final byte[] DURATION_TEXT = Durations.text(DURATION_VALUE).getBytes(StandardCharsets.ISO_8859_1);
    private static final DurationParser<Object> DURATION_READING = Durations.parser()
            .reading(DURATION_FIELDS, DURATION_REFUSAL).build();
    private static final DurationValue<Boolean> DURATION_VALID = (seconds, nano) -> Boolean.TRUE;
    private static final DurationRefusal<Boolean> DURATION_RECORDING = DurationRefusal.of(
            (text, from, to, reason, index) -> {
                why = reason;
                at = index;
                return Boolean.FALSE;
            },
            (text, from, to, constraint, bound) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, parser, constraint, seconds, nano) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, limit, bound, index) -> {
                why = limit;
                at = index;
                return Boolean.FALSE;
            });
    private static final DurationParser<Boolean> DURATION_VALIDATING = Durations.parser()
            .reading(DURATION_VALID, DURATION_RECORDING).build();
    private static final DurationParser.Builder<Duration> DURATION_OPTIONS = Durations.parser().min(Duration.ZERO)
            .max(Duration.ofDays(7)).fractionDigits(3).multipleOf(Duration.ofMillis(500));
    private static final DurationParser<Duration> DURATION_CONFIGURED = DURATION_OPTIONS.build();
    private static final DurationParser<Object> DURATION_CONFIGURED_READING = DURATION_OPTIONS
            .reading(DURATION_FIELDS, DURATION_REFUSAL).build();
    private static final DurationParser<Boolean> DURATION_CONFIGURED_VALIDATING = DURATION_OPTIONS
            .reading(DURATION_VALID, DURATION_RECORDING).build();

    private static final String PERIOD = "P1Y6M";
    private static final String PERIOD_IN_BUFFER = "for P1Y6M;";
    private static final int PERIOD_FROM = 4;
    private static final int PERIOD_TO = PERIOD_FROM + PERIOD.length();
    private static final byte[] PERIOD_OCTETS = PERIOD_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder PERIOD_BUILDER = new StringBuilder(PERIOD);
    private static final String PERIOD_REFUSED = "P1Y6D";
    private static final byte[] PERIOD_REFUSED_OCTETS = PERIOD_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final String PERIOD_OUTSIDE = "P1Y7M";
    private static final String PERIOD_PAST = "P2147483648M";
    private static final Period PERIOD_VALUE = Period.of(1, 6, 0);
    private static final byte[] PERIOD_TEXT = PERIOD.getBytes(StandardCharsets.ISO_8859_1);
    private static final PeriodParser<Object> PERIOD_READING = Periods.parser().reading(PERIOD_FIELDS, PERIOD_REFUSAL)
            .build();
    private static final PeriodValue<Boolean> PERIOD_VALID = months -> Boolean.TRUE;
    private static final PeriodRefusal<Boolean> PERIOD_RECORDING = PeriodRefusal.of(
            (text, from, to, reason, index) -> {
                why = reason;
                at = index;
                return Boolean.FALSE;
            },
            (text, from, to, constraint, bound) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, parser, constraint, months) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, limit, bound, index) -> {
                why = limit;
                at = index;
                return Boolean.FALSE;
            });
    private static final PeriodParser<Boolean> PERIOD_VALIDATING = Periods.parser()
            .reading(PERIOD_VALID, PERIOD_RECORDING).build();
    private static final PeriodParser.Builder<Period> PERIOD_OPTIONS = Periods.parser().min(Period.ZERO)
            .max(Period.ofYears(10)).multipleOf(Period.ofMonths(3));
    private static final PeriodParser<Period> PERIOD_CONFIGURED = PERIOD_OPTIONS.build();
    private static final PeriodParser<Object> PERIOD_CONFIGURED_READING = PERIOD_OPTIONS
            .reading(PERIOD_FIELDS, PERIOD_REFUSAL).build();
    private static final PeriodParser<Boolean> PERIOD_CONFIGURED_VALIDATING = PERIOD_OPTIONS
            .reading(PERIOD_VALID, PERIOD_RECORDING).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void duration() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Duration");
        Runnable value = () -> sink = Duration.ofSeconds(91_800, 500_000_000);
        ledger.noneBeyond("Durations.parse \"" + DURATION + "\"", () -> sink = Durations.parse(DURATION), value);
        ledger.noneBeyond("Durations.parse ranged", () -> sink = Durations.parse(DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO), value);
        ledger.noneBeyond("Durations.parse StringBuilder", () -> sink = Durations.parse(DURATION_BUILDER), value);
        ledger.noneBeyond("Durations.parse byte[]", () -> sink = Durations.parse(DURATION_OCTETS, DURATION_FROM,
                DURATION_TO), value);
        ledger.beyondAtMost("Durations.tryParse", () -> sink = Durations.tryParse(DURATION), value, OPTIONAL);
        ledger.beyondAtMost("Durations.tryParse ranged", () -> sink = Durations.tryParse(DURATION_IN_BUFFER,
                DURATION_FROM, DURATION_TO), value, OPTIONAL);
        ledger.none("Durations.isValid", () -> sink = Durations.isValid(DURATION));
        ledger.none("Durations.isValid ranged", () -> sink = Durations.isValid(DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO));
        ledger.none("Durations.isValid byte[]", () -> sink = Durations.isValid(DURATION_OCTETS, DURATION_FROM,
                DURATION_TO));
        ledger.throwsAtMost("Durations.parse refused \"" + DURATION_REFUSED + "\"", SpanSyntaxException.class,
                () -> sink = Durations.parse(DURATION_REFUSED), 2864);
        ledger.none("Durations.tryParse refused", () -> sink = Durations.tryParse(DURATION_REFUSED));
        ledger.none("Durations.isValid refused", () -> sink = Durations.isValid(DURATION_REFUSED));
        ledger.throwsAtMost("Durations.parse refused for a limit \"" + DURATION_PAST + "\"", SpanLimitException.class,
                () -> sink = Durations.parse(DURATION_PAST), 2944);
        ledger.none("Durations.tryParse refused for a limit", () -> sink = Durations.tryParse(DURATION_PAST));
        ledger.none("Durations.isValid refused for a limit", () -> sink = Durations.isValid(DURATION_PAST));
        ledger.none("a parser reading the caller's functions, refused for a limit",
                () -> sink = DURATION_READING.parse(DURATION_PAST));
        ledger.none("a validating Boolean parser, refused for a limit",
                () -> sink = DURATION_VALIDATING.parse(DURATION_PAST));

        ledger.throwsAtMost("Durations.parse refused for its length", DurationConstraintException.class,
                () -> sink = Durations.parse(LONG), 2800);
        ledger.none("Durations.tryParse refused for its length", () -> sink = Durations.tryParse(LONG));
        ledger.none("Durations.isValid refused for its length", () -> sink = Durations.isValid(LONG));
        ledger.none("Durations.isValid byte[] refused for its length",
                () -> sink = Durations.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
        ledger.none("a parser reading the caller's functions, refused for its length",
                () -> sink = DURATION_READING.parse(LONG));
        ledger.atMost("the same, byte[]: the octets' view", () -> sink = DURATION_READING.parse(LONG_OCTETS, 0,
                LONG_OCTETS.length), () -> sink = Input.sequence(LONG_OCTETS));

        ledger.none("a parser reading the caller's functions", () -> sink = DURATION_READING.parse(DURATION));
        ledger.none("the same, ranged", () -> sink = DURATION_READING.parse(DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO));
        ledger.none("the same, StringBuilder", () -> sink = DURATION_READING.parse(DURATION_BUILDER));
        ledger.none("the same, byte[]", () -> sink = DURATION_READING.parse(DURATION_OCTETS, DURATION_FROM,
                DURATION_TO));
        ledger.none("the same, refused", () -> sink = DURATION_READING.parse(DURATION_REFUSED));
        ledger.atMost("the same, byte[] refused: the octets' view", () -> sink = DURATION_READING.parse(
                DURATION_REFUSED_OCTETS, 0, DURATION_REFUSED_OCTETS.length),
                () -> sink = Input.sequence(DURATION_REFUSED_OCTETS));
        ledger.atMost("the same, tryParse: the Optional", () -> sink = DURATION_READING.tryParse(DURATION),
                OPTIONAL);
        ledger.none("the same, tryParse refused", () -> sink = DURATION_READING.tryParse(DURATION_REFUSED));
        ledger.none("a validating Boolean parser", () -> sink = DURATION_VALIDATING.parse(DURATION));
        ledger.none("the same, ranged", () -> sink = DURATION_VALIDATING.parse(DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO));
        ledger.none("the same, refused, its refusal recording why", () -> sink = DURATION_VALIDATING.parse(
                DURATION_REFUSED));
        ledger.none("the same, refused for its length", () -> sink = DURATION_VALIDATING.parse(LONG));

        ledger.noneBeyond("DurationParser.ANY.parse", () -> sink = DurationParser.ANY.parse(DURATION), value);
        ledger.noneBeyond("DurationParser.ANY.parse ranged", () -> sink = DurationParser.ANY.parse(DURATION_IN_BUFFER,
                DURATION_FROM, DURATION_TO), value);
        ledger.beyondAtMost("DurationParser.ANY.tryParse", () -> sink = DurationParser.ANY.tryParse(DURATION), value,
                OPTIONAL);
        ledger.none("DurationParser.ANY.isValid", () -> sink = DurationParser.ANY.isValid(DURATION));
        ledger.throwsAtMost("DurationParser.ANY.parse refused", SpanSyntaxException.class,
                () -> sink = DurationParser.ANY.parse(DURATION_REFUSED), 2864);
        ledger.none("DurationParser.ANY.tryParse refused", () -> sink = DurationParser.ANY.tryParse(DURATION_REFUSED));
        ledger.none("DurationParser.ANY.isValid refused", () -> sink = DurationParser.ANY.isValid(DURATION_REFUSED));

        ledger.noneBeyond("configured parser .parse", () -> sink = DURATION_CONFIGURED.parse(DURATION), value);
        ledger.beyondAtMost("configured parser .tryParse", () -> sink = DURATION_CONFIGURED.tryParse(DURATION), value,
                OPTIONAL);
        ledger.none("configured parser .isValid", () -> sink = DURATION_CONFIGURED.isValid(DURATION));
        ledger.throwsAtMost("configured parser .parse refused \"" + DURATION_OUTSIDE + "\"",
                DurationConstraintException.class, () -> sink = DURATION_CONFIGURED.parse(DURATION_OUTSIDE), 2800);
        ledger.none("configured parser .tryParse refused", () -> sink = DURATION_CONFIGURED.tryParse(
                DURATION_OUTSIDE));
        ledger.none("configured parser .isValid refused", () -> sink = DURATION_CONFIGURED.isValid(DURATION_OUTSIDE));
        ledger.none("configured parser reading the caller's functions, refused",
                () -> sink = DURATION_CONFIGURED_READING.parse(DURATION_OUTSIDE));
        ledger.none("a configured validating Boolean parser, refused",
                () -> sink = DURATION_CONFIGURED_VALIDATING.parse(DURATION_OUTSIDE));

        ledger.beyondAtMost("Durations.text", () -> sink = Durations.text(DURATION_VALUE),
                () -> sink = new String(DURATION_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[27]);
        ledger.none("Durations.writeText", () -> sink = Durations.writeText(91_800, 500_000_000, DESTINATION, 0));
    }

    @Test
    void period() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Period");
        Runnable value = () -> sink = Period.of(1, 6, 0);
        ledger.noneBeyond("Periods.parse \"" + PERIOD + "\"", () -> sink = Periods.parse(PERIOD), value);
        ledger.noneBeyond("Periods.parse ranged", () -> sink = Periods.parse(PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO), value);
        ledger.noneBeyond("Periods.parse StringBuilder", () -> sink = Periods.parse(PERIOD_BUILDER), value);
        ledger.noneBeyond("Periods.parse byte[]", () -> sink = Periods.parse(PERIOD_OCTETS, PERIOD_FROM, PERIOD_TO),
                value);
        ledger.beyondAtMost("Periods.tryParse", () -> sink = Periods.tryParse(PERIOD), value, OPTIONAL);
        ledger.beyondAtMost("Periods.tryParse ranged", () -> sink = Periods.tryParse(PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO), value, OPTIONAL);
        ledger.none("Periods.isValid", () -> sink = Periods.isValid(PERIOD));
        ledger.none("Periods.isValid ranged", () -> sink = Periods.isValid(PERIOD_IN_BUFFER, PERIOD_FROM, PERIOD_TO));
        ledger.none("Periods.isValid byte[]", () -> sink = Periods.isValid(PERIOD_OCTETS, PERIOD_FROM, PERIOD_TO));
        ledger.throwsAtMost("Periods.parse refused \"" + PERIOD_REFUSED + "\"", SpanSyntaxException.class,
                () -> sink = Periods.parse(PERIOD_REFUSED), 2952);
        ledger.none("Periods.tryParse refused", () -> sink = Periods.tryParse(PERIOD_REFUSED));
        ledger.none("Periods.isValid refused", () -> sink = Periods.isValid(PERIOD_REFUSED));
        ledger.throwsAtMost("Periods.parse refused for a limit \"" + PERIOD_PAST + "\"", SpanLimitException.class,
                () -> sink = Periods.parse(PERIOD_PAST), 2952);
        ledger.none("Periods.tryParse refused for a limit", () -> sink = Periods.tryParse(PERIOD_PAST));
        ledger.none("Periods.isValid refused for a limit", () -> sink = Periods.isValid(PERIOD_PAST));
        ledger.none("a parser reading the caller's functions, refused for a limit",
                () -> sink = PERIOD_READING.parse(PERIOD_PAST));
        ledger.none("a validating Boolean parser, refused for a limit",
                () -> sink = PERIOD_VALIDATING.parse(PERIOD_PAST));

        ledger.throwsAtMost("Periods.parse refused for its length", PeriodConstraintException.class,
                () -> sink = Periods.parse(LONG), 2800);
        ledger.none("Periods.tryParse refused for its length", () -> sink = Periods.tryParse(LONG));
        ledger.none("Periods.isValid refused for its length", () -> sink = Periods.isValid(LONG));
        ledger.none("Periods.isValid byte[] refused for its length",
                () -> sink = Periods.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
        ledger.none("a parser reading the caller's functions, refused for its length",
                () -> sink = PERIOD_READING.parse(LONG));
        ledger.atMost("the same, byte[]: the octets' view", () -> sink = PERIOD_READING.parse(LONG_OCTETS, 0,
                LONG_OCTETS.length), () -> sink = Input.sequence(LONG_OCTETS));

        ledger.none("a parser reading the caller's functions", () -> sink = PERIOD_READING.parse(PERIOD));
        ledger.none("the same, ranged", () -> sink = PERIOD_READING.parse(PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO));
        ledger.none("the same, StringBuilder", () -> sink = PERIOD_READING.parse(PERIOD_BUILDER));
        ledger.none("the same, byte[]", () -> sink = PERIOD_READING.parse(PERIOD_OCTETS, PERIOD_FROM,
                PERIOD_TO));
        ledger.none("the same, refused", () -> sink = PERIOD_READING.parse(PERIOD_REFUSED));
        ledger.atMost("the same, byte[] refused: the octets' view", () -> sink = PERIOD_READING.parse(
                PERIOD_REFUSED_OCTETS, 0, PERIOD_REFUSED_OCTETS.length),
                () -> sink = Input.sequence(PERIOD_REFUSED_OCTETS));
        ledger.atMost("the same, tryParse: the Optional", () -> sink = PERIOD_READING.tryParse(PERIOD),
                OPTIONAL);
        ledger.none("the same, tryParse refused", () -> sink = PERIOD_READING.tryParse(PERIOD_REFUSED));
        ledger.none("a validating Boolean parser", () -> sink = PERIOD_VALIDATING.parse(PERIOD));
        ledger.none("the same, ranged", () -> sink = PERIOD_VALIDATING.parse(PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO));
        ledger.none("the same, refused, its refusal recording why", () -> sink = PERIOD_VALIDATING.parse(
                PERIOD_REFUSED));
        ledger.none("the same, refused for its length", () -> sink = PERIOD_VALIDATING.parse(LONG));

        ledger.noneBeyond("PeriodParser.ANY.parse", () -> sink = PeriodParser.ANY.parse(PERIOD), value);
        ledger.noneBeyond("PeriodParser.ANY.parse ranged", () -> sink = PeriodParser.ANY.parse(PERIOD_IN_BUFFER,
                PERIOD_FROM, PERIOD_TO), value);
        ledger.beyondAtMost("PeriodParser.ANY.tryParse", () -> sink = PeriodParser.ANY.tryParse(PERIOD), value, OPTIONAL);
        ledger.none("PeriodParser.ANY.isValid", () -> sink = PeriodParser.ANY.isValid(PERIOD));
        ledger.throwsAtMost("PeriodParser.ANY.parse refused", SpanSyntaxException.class,
                () -> sink = PeriodParser.ANY.parse(PERIOD_REFUSED), 2952);
        ledger.none("PeriodParser.ANY.tryParse refused", () -> sink = PeriodParser.ANY.tryParse(PERIOD_REFUSED));
        ledger.none("PeriodParser.ANY.isValid refused", () -> sink = PeriodParser.ANY.isValid(PERIOD_REFUSED));

        ledger.noneBeyond("configured parser .parse", () -> sink = PERIOD_CONFIGURED.parse(PERIOD), value);
        ledger.beyondAtMost("configured parser .tryParse", () -> sink = PERIOD_CONFIGURED.tryParse(PERIOD), value,
                OPTIONAL);
        ledger.none("configured parser .isValid", () -> sink = PERIOD_CONFIGURED.isValid(PERIOD));
        ledger.throwsAtMost("configured parser .parse refused \"" + PERIOD_OUTSIDE + "\"",
                PeriodConstraintException.class, () -> sink = PERIOD_CONFIGURED.parse(PERIOD_OUTSIDE), 2800);
        ledger.none("configured parser .tryParse refused", () -> sink = PERIOD_CONFIGURED.tryParse(PERIOD_OUTSIDE));
        ledger.none("configured parser .isValid refused", () -> sink = PERIOD_CONFIGURED.isValid(PERIOD_OUTSIDE));
        ledger.none("configured parser reading the caller's functions, refused",
                () -> sink = PERIOD_CONFIGURED_READING.parse(PERIOD_OUTSIDE));
        ledger.none("a configured validating Boolean parser, refused",
                () -> sink = PERIOD_CONFIGURED_VALIDATING.parse(PERIOD_OUTSIDE));

        ledger.beyondAtMost("Periods.text", () -> sink = Periods.text(PERIOD_VALUE),
                () -> sink = new String(PERIOD_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[5]);
        ledger.none("Periods.writeText", () -> sink = Periods.writeText(18, DESTINATION, 0));
    }
}
