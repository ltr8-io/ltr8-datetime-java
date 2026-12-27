package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.MADE;
import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.answered;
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
 * range of octets cost the same, and each is measured. A format's {@code readValue} of a caller's function that
 * captures nothing and builds nothing allocates nothing, and so does its refusal, where the format is built with a
 * caller's refusal that answers an exception made once ({@link AllocationProbe#MADE}).
 */
class SpanParseAllocationTest {

    private static final DurationValue<Object> DURATION_FIELDS = (seconds, nano) -> Boolean.TRUE;
    private static final DurationFormat.ReadRefusal DURATION_REFUSAL = new DurationFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return MADE;
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DurationFormat format, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return MADE;
        }
    };
    private static final PeriodValue<Object> PERIOD_FIELDS = months -> Boolean.TRUE;
    private static final PeriodFormat.ReadRefusal PERIOD_REFUSAL = new PeriodFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return MADE;
        }
    };
    private static final byte[] DESTINATION = new byte[64];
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
    private static final byte[] DURATION_TEXT = Written.duration(DURATION_VALUE).getBytes(StandardCharsets.ISO_8859_1);
    private static final DurationFormat DURATION_READING = DurationFormat.builder()
            .readRefusal(DURATION_REFUSAL).build();
    private static final DurationFormat.Builder DURATION_OPTIONS = DurationFormat.builder().min(Duration.ZERO)
            .max(Duration.ofDays(7)).fractionDigits(3).multipleOf(Duration.ofMillis(500));
    private static final DurationFormat DURATION_CONFIGURED = DURATION_OPTIONS.build();
    private static final DurationFormat DURATION_CONFIGURED_READING = DURATION_OPTIONS
            .readRefusal(DURATION_REFUSAL).build();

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
    private static final PeriodFormat PERIOD_READING = PeriodFormat.builder().readRefusal(PERIOD_REFUSAL)
            .build();
    private static final PeriodFormat.Builder PERIOD_OPTIONS = PeriodFormat.builder().min(Period.ZERO)
            .max(Period.ofYears(10)).multipleOf(Period.ofMonths(3));
    private static final PeriodFormat PERIOD_CONFIGURED = PERIOD_OPTIONS.build();
    private static final PeriodFormat PERIOD_CONFIGURED_READING = PERIOD_OPTIONS
            .readRefusal(PERIOD_REFUSAL).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void duration() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Duration");
        Runnable value = () -> sink = Duration.ofSeconds(91_800, 500_000_000);
        ledger.noneBeyond("DurationFormat.STANDARD.read \"" + DURATION + "\"", () ->
                sink = DurationFormat.STANDARD.readDuration(DURATION), value);
        ledger.noneBeyond("DurationFormat.STANDARD.read ranged", () -> sink = DurationFormat.STANDARD.readDuration(
                DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO), value);
        ledger.noneBeyond("DurationFormat.STANDARD.read StringBuilder", () ->
                sink = DurationFormat.STANDARD.readDuration(DURATION_BUILDER), value);
        ledger.noneBeyond("DurationFormat.STANDARD.read byte[]", () -> sink = DurationFormat.STANDARD.readDuration(
                DURATION_OCTETS, DURATION_FROM,
                DURATION_TO), value);
        ledger.beyondAtMost("DurationFormat.STANDARD.tryRead", () -> sink = DurationFormat.STANDARD.tryReadDuration(
                DURATION), value, OPTIONAL);
        ledger.beyondAtMost("DurationFormat.STANDARD.tryRead ranged", () ->
                sink = DurationFormat.STANDARD.tryReadDuration(DURATION_IN_BUFFER,
                DURATION_FROM, DURATION_TO), value, OPTIONAL);
        ledger.none("DurationFormat.STANDARD.isValid", () -> sink = DurationFormat.STANDARD.isValid(DURATION));
        ledger.none("DurationFormat.STANDARD.isValid ranged", () -> sink = DurationFormat.STANDARD.isValid(
                DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO));
        ledger.none("DurationFormat.STANDARD.isValid byte[]", () -> sink = DurationFormat.STANDARD.isValid(
                DURATION_OCTETS, DURATION_FROM,
                DURATION_TO));
        ledger.throwsAtMost("DurationFormat.STANDARD.read refused \"" + DURATION_REFUSED + "\"",
                SpanSyntaxException.class,
                () -> sink = DurationFormat.STANDARD.readDuration(DURATION_REFUSED), 2864);
        ledger.none("DurationFormat.STANDARD.tryRead refused", () -> sink = DurationFormat.STANDARD.tryReadDuration(
                DURATION_REFUSED));
        ledger.none("DurationFormat.STANDARD.isValid refused", () -> sink = DurationFormat.STANDARD.isValid(
                DURATION_REFUSED));
        ledger.throwsAtMost("DurationFormat.STANDARD.read refused for a limit \"" + DURATION_PAST + "\"",
                SpanLimitException.class,
                () -> sink = DurationFormat.STANDARD.readDuration(DURATION_PAST), 2944);
        ledger.none("DurationFormat.STANDARD.tryRead refused for a limit", () ->
                sink = DurationFormat.STANDARD.tryReadDuration(DURATION_PAST));
        ledger.none("DurationFormat.STANDARD.isValid refused for a limit", () -> sink = DurationFormat.STANDARD.isValid(
                DURATION_PAST));
        ledger.none("a format reading the caller's functions, refused for a limit",
                answered(() -> sink = DURATION_READING.readValue(DURATION_PAST, DURATION_FIELDS)));

        ledger.throwsAtMost("DurationFormat.STANDARD.read refused for its length", DurationConstraintException.class,
                () -> sink = DurationFormat.STANDARD.readDuration(LONG), 2808);
        ledger.none("DurationFormat.STANDARD.tryRead refused for its length", () ->
                sink = DurationFormat.STANDARD.tryReadDuration(LONG));
        ledger.none("DurationFormat.STANDARD.isValid refused for its length", () ->
                sink = DurationFormat.STANDARD.isValid(LONG));
        ledger.none("DurationFormat.STANDARD.isValid byte[] refused for its length",
                () -> sink = DurationFormat.STANDARD.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
        ledger.none("a format reading the caller's functions, refused for its length",
                answered(() -> sink = DURATION_READING.readValue(LONG, DURATION_FIELDS)));
        ledger.atMost("the same, byte[]: the octets' view", answered(() -> sink = DURATION_READING.readValue(
                LONG_OCTETS, 0, LONG_OCTETS.length, DURATION_FIELDS)), () -> sink = Input.sequence(LONG_OCTETS));

        ledger.none("a format reading the caller's functions", () -> sink = DURATION_READING.readValue(DURATION,
                DURATION_FIELDS));
        ledger.none("the same, ranged", () -> sink = DURATION_READING.readValue(DURATION_IN_BUFFER, DURATION_FROM,
                DURATION_TO, DURATION_FIELDS));
        ledger.none("the same, StringBuilder", () -> sink = DURATION_READING.readValue(DURATION_BUILDER,
                DURATION_FIELDS));
        ledger.none("the same, byte[]", () -> sink = DURATION_READING.readValue(DURATION_OCTETS, DURATION_FROM,
                DURATION_TO, DURATION_FIELDS));
        ledger.none("the same, refused", answered(() -> sink = DURATION_READING.readValue(DURATION_REFUSED,
                DURATION_FIELDS)));
        ledger.atMost("the same, byte[] refused: the octets' view", answered(() -> sink = DURATION_READING.readValue(
                DURATION_REFUSED_OCTETS, 0, DURATION_REFUSED_OCTETS.length, DURATION_FIELDS)),
                () -> sink = Input.sequence(DURATION_REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = DURATION_READING.tryReadValue(DURATION,
                DURATION_FIELDS), OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = DURATION_READING.tryReadValue(DURATION_REFUSED,
                DURATION_FIELDS));


        ledger.noneBeyond("a configured format .parse", () -> sink = DURATION_CONFIGURED.readDuration(DURATION), value);
        ledger.beyondAtMost("a configured format .tryParse", () -> sink = DURATION_CONFIGURED.tryReadDuration(
                DURATION), value, OPTIONAL);
        ledger.none("a configured format .isValid", () -> sink = DURATION_CONFIGURED.isValid(DURATION));
        ledger.throwsAtMost("a configured format .parse refused \"" + DURATION_OUTSIDE + "\"",
                DurationConstraintException.class, () -> sink = DURATION_CONFIGURED.readDuration(DURATION_OUTSIDE),
                2808);
        ledger.none("a configured format .tryParse refused", () -> sink = DURATION_CONFIGURED.tryReadDuration(
                DURATION_OUTSIDE));
        ledger.none("a configured format .isValid refused", () -> sink = DURATION_CONFIGURED.isValid(DURATION_OUTSIDE));
        ledger.none("a configured format reading the caller's functions, refused",
                answered(() -> sink = DURATION_CONFIGURED_READING.readValue(DURATION_OUTSIDE, DURATION_FIELDS)));

        ledger.none("DurationFormat.STANDARD.write into a byte[]", () -> sink = DurationFormat.STANDARD.write(
                DESTINATION, 0, 91_800, 500_000_000));
    }

    @Test
    void period() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Period");
        Runnable value = () -> sink = Period.of(1, 6, 0);
        ledger.noneBeyond("PeriodFormat.STANDARD.read \"" + PERIOD + "\"", () ->
                sink = PeriodFormat.STANDARD.readPeriod(PERIOD), value);
        ledger.noneBeyond("PeriodFormat.STANDARD.read ranged", () -> sink = PeriodFormat.STANDARD.readPeriod(
                PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO), value);
        ledger.noneBeyond("PeriodFormat.STANDARD.read StringBuilder", () -> sink = PeriodFormat.STANDARD.readPeriod(
                PERIOD_BUILDER), value);
        ledger.noneBeyond("PeriodFormat.STANDARD.read byte[]", () -> sink = PeriodFormat.STANDARD.readPeriod(
                PERIOD_OCTETS, PERIOD_FROM, PERIOD_TO),
                value);
        ledger.beyondAtMost("PeriodFormat.STANDARD.tryRead", () -> sink = PeriodFormat.STANDARD.tryReadPeriod(PERIOD),
                value, OPTIONAL);
        ledger.beyondAtMost("PeriodFormat.STANDARD.tryRead ranged", () -> sink = PeriodFormat.STANDARD.tryReadPeriod(
                PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO), value, OPTIONAL);
        ledger.none("PeriodFormat.STANDARD.isValid", () -> sink = PeriodFormat.STANDARD.isValid(PERIOD));
        ledger.none("PeriodFormat.STANDARD.isValid ranged", () -> sink = PeriodFormat.STANDARD.isValid(
                PERIOD_IN_BUFFER, PERIOD_FROM, PERIOD_TO));
        ledger.none("PeriodFormat.STANDARD.isValid byte[]", () -> sink = PeriodFormat.STANDARD.isValid(
                PERIOD_OCTETS, PERIOD_FROM, PERIOD_TO));
        ledger.throwsAtMost("PeriodFormat.STANDARD.read refused \"" + PERIOD_REFUSED + "\"", SpanSyntaxException.class,
                () -> sink = PeriodFormat.STANDARD.readPeriod(PERIOD_REFUSED), 2952);
        ledger.none("PeriodFormat.STANDARD.tryRead refused", () -> sink = PeriodFormat.STANDARD.tryReadPeriod(
                PERIOD_REFUSED));
        ledger.none("PeriodFormat.STANDARD.isValid refused", () -> sink = PeriodFormat.STANDARD.isValid(
                PERIOD_REFUSED));
        ledger.throwsAtMost("PeriodFormat.STANDARD.read refused for a limit \"" + PERIOD_PAST + "\"",
                SpanLimitException.class,
                () -> sink = PeriodFormat.STANDARD.readPeriod(PERIOD_PAST), 2952);
        ledger.none("PeriodFormat.STANDARD.tryRead refused for a limit", () ->
                sink = PeriodFormat.STANDARD.tryReadPeriod(PERIOD_PAST));
        ledger.none("PeriodFormat.STANDARD.isValid refused for a limit", () -> sink = PeriodFormat.STANDARD.isValid(
                PERIOD_PAST));
        ledger.none("a format reading the caller's functions, refused for a limit",
                answered(() -> sink = PERIOD_READING.readValue(PERIOD_PAST, PERIOD_FIELDS)));

        ledger.throwsAtMost("PeriodFormat.STANDARD.read refused for its length", PeriodConstraintException.class,
                () -> sink = PeriodFormat.STANDARD.readPeriod(LONG), 2808);
        ledger.none("PeriodFormat.STANDARD.tryRead refused for its length", () ->
                sink = PeriodFormat.STANDARD.tryReadPeriod(LONG));
        ledger.none("PeriodFormat.STANDARD.isValid refused for its length", () -> sink = PeriodFormat.STANDARD.isValid(
                LONG));
        ledger.none("PeriodFormat.STANDARD.isValid byte[] refused for its length",
                () -> sink = PeriodFormat.STANDARD.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
        ledger.none("a format reading the caller's functions, refused for its length",
                answered(() -> sink = PERIOD_READING.readValue(LONG, PERIOD_FIELDS)));
        ledger.atMost("the same, byte[]: the octets' view", answered(() -> sink = PERIOD_READING.readValue(LONG_OCTETS,
                0, LONG_OCTETS.length, PERIOD_FIELDS)), () -> sink = Input.sequence(LONG_OCTETS));

        ledger.none("a format reading the caller's functions", () -> sink = PERIOD_READING.readValue(PERIOD,
                PERIOD_FIELDS));
        ledger.none("the same, ranged", () -> sink = PERIOD_READING.readValue(PERIOD_IN_BUFFER, PERIOD_FROM,
                PERIOD_TO, PERIOD_FIELDS));
        ledger.none("the same, StringBuilder", () -> sink = PERIOD_READING.readValue(PERIOD_BUILDER, PERIOD_FIELDS));
        ledger.none("the same, byte[]", () -> sink = PERIOD_READING.readValue(PERIOD_OCTETS, PERIOD_FROM,
                PERIOD_TO, PERIOD_FIELDS));
        ledger.none("the same, refused", answered(() -> sink = PERIOD_READING.readValue(PERIOD_REFUSED,
                PERIOD_FIELDS)));
        ledger.atMost("the same, byte[] refused: the octets' view", answered(() -> sink = PERIOD_READING.readValue(
                PERIOD_REFUSED_OCTETS, 0, PERIOD_REFUSED_OCTETS.length, PERIOD_FIELDS)),
                () -> sink = Input.sequence(PERIOD_REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = PERIOD_READING.tryReadValue(PERIOD,
                PERIOD_FIELDS), OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = PERIOD_READING.tryReadValue(PERIOD_REFUSED,
                PERIOD_FIELDS));


        ledger.noneBeyond("a configured format .parse", () -> sink = PERIOD_CONFIGURED.readPeriod(PERIOD), value);
        ledger.beyondAtMost("a configured format .tryParse", () -> sink = PERIOD_CONFIGURED.tryReadPeriod(PERIOD),
                value, OPTIONAL);
        ledger.none("a configured format .isValid", () -> sink = PERIOD_CONFIGURED.isValid(PERIOD));
        ledger.throwsAtMost("a configured format .parse refused \"" + PERIOD_OUTSIDE + "\"",
                PeriodConstraintException.class, () -> sink = PERIOD_CONFIGURED.readPeriod(PERIOD_OUTSIDE), 2808);
        ledger.none("a configured format .tryParse refused", () -> sink = PERIOD_CONFIGURED.tryReadPeriod(
                PERIOD_OUTSIDE));
        ledger.none("a configured format .isValid refused", () -> sink = PERIOD_CONFIGURED.isValid(PERIOD_OUTSIDE));
        ledger.none("a configured format reading the caller's functions, refused",
                answered(() -> sink = PERIOD_CONFIGURED_READING.readValue(PERIOD_OUTSIDE, PERIOD_FIELDS)));

        ledger.none("PeriodFormat.STANDARD.write into a byte[]", () -> sink = PeriodFormat.STANDARD.write(
                DESTINATION, 0, 18));
    }
}
