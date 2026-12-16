package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a parse of a date, a time or a date-time allocates: on success, beyond the value it returns; on a refusal, by
 * the throwing form and by the forms that do not throw; and what {@code text} allocates beyond the string it returns.
 * The README states these figures, and this test holds each as a ceiling.
 *
 * <p>The text is read in place, so a {@code String}, another {@link CharSequence}, a range of a larger buffer and a
 * range of octets cost the same, and each is measured. A parser built reading a caller's functions that capture
 * nothing and build nothing makes a parse that allocates nothing, and a validating parser, whose value is
 * {@code Boolean.TRUE} and whose refusal keeps why in a static field, is measured as one.
 */
class DateTimeParseAllocationTest {

    private static final DateValue<Object> DATE_FIELDS = (year, month, day) -> Boolean.TRUE;
    private static final DateRefusal<Object> DATE_REFUSAL = new DateRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return Boolean.FALSE;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateParser<?> parser,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return Boolean.FALSE;
        }
    };
    private static final TimeValue<Object> TIME_FIELDS = (hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final TimeRefusal<Object> TIME_REFUSAL = new TimeRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return Boolean.FALSE;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, TimeParser<?> parser,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return Boolean.FALSE;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound,
                int index) {
            return Boolean.FALSE;
        }
    };
    private static final DateTimeValue<Object> DATE_TIME_FIELDS =
            (year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final DateTimeRefusal<Object> DATE_TIME_REFUSAL = new DateTimeRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return Boolean.FALSE;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateTimeParser<?> parser,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour, int minute,
                int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return Boolean.FALSE;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound,
                int index) {
            return Boolean.FALSE;
        }
    };
    private static final byte[] DESTINATION = new byte[64];
    /** What a validating parser's refusal records: a refusal writes them, and allocates nothing to. */
    private static Enum<?> why;
    private static int at;

    private static final String DATE = "2026-01-31";
    private static final String DATE_IN_BUFFER = "on 2026-01-31;";
    private static final int DATE_FROM = 3;
    private static final int DATE_TO = DATE_FROM + DATE.length();
    private static final byte[] DATE_OCTETS = DATE_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder DATE_BUILDER = new StringBuilder(DATE);
    private static final String DATE_REFUSED = "2026-02-30";
    private static final byte[] DATE_REFUSED_OCTETS = DATE_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final String DATE_OUTSIDE = "2025-12-31";
    private static final LocalDate DATE_VALUE = LocalDate.of(2026, 1, 31);
    // The value of a text row is its String made as text makes it, from octets: Java 26 makes one from chars in 24
    // bytes fewer, which a baseline of chars would count against the library.
    private static final byte[] DATE_TEXT = DATE.getBytes(StandardCharsets.ISO_8859_1);
    private static final DateParser<Object> DATE_READING = Dates.parser().reading(DATE_FIELDS, DATE_REFUSAL).build();
    private static final DateValue<Boolean> DATE_VALID = (year, month, day) -> Boolean.TRUE;
    private static final DateRefusal<Boolean> DATE_RECORDING = DateRefusal.of(
            (text, from, to, reason, index) -> {
                why = reason;
                at = index;
                return Boolean.FALSE;
            },
            (text, from, to, parser, constraint, year, month, day) -> {
                why = constraint;
                return Boolean.FALSE;
            });
    private static final DateParser<Boolean> DATE_VALIDATING = Dates.parser().reading(DATE_VALID, DATE_RECORDING)
            .build();
    private static final DateParser.Builder<LocalDate> DATE_OPTIONS = Dates.parser().min(LocalDate.of(2026, 1, 1))
            .exclusiveMax(LocalDate.of(2027, 1, 1));
    private static final DateParser<LocalDate> DATE_CONFIGURED = DATE_OPTIONS.build();
    private static final DateParser<Object> DATE_CONFIGURED_READING = DATE_OPTIONS.reading(DATE_FIELDS, DATE_REFUSAL)
            .build();
    private static final DateParser<Boolean> DATE_CONFIGURED_VALIDATING = DATE_OPTIONS.reading(DATE_VALID,
            DATE_RECORDING).build();

    private static final ZoneOffset PLUS_FIVE_THIRTY = ZoneOffset.ofHoursMinutes(5, 30);
    private static final String TIME = "10:15:30.25+05:30";
    private static final String TIME_IN_BUFFER = "at 10:15:30.25+05:30;";
    private static final int TIME_FROM = 3;
    private static final int TIME_TO = TIME_FROM + TIME.length();
    private static final byte[] TIME_OCTETS = TIME_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder TIME_BUILDER = new StringBuilder(TIME);
    private static final String TIME_REFUSED = "10:15:30.25+05:60";
    private static final byte[] TIME_REFUSED_OCTETS = TIME_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final String TIME_OUTSIDE = "03:15:30.25Z";
    private static final String TIME_PAST = "10:15:30.1234567890Z";
    private static final OffsetTime TIME_VALUE = OffsetTime.of(10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
    private static final byte[] TIME_TEXT = TIME.getBytes(StandardCharsets.ISO_8859_1);
    private static final TimeParser<Object> TIME_READING = Times.parser().reading(TIME_FIELDS, TIME_REFUSAL).build();
    private static final TimeValue<Boolean> TIME_VALID = (hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final TimeRefusal<Boolean> TIME_RECORDING = TimeRefusal.of(
            (text, from, to, reason, index) -> {
                why = reason;
                at = index;
                return Boolean.FALSE;
            },
            (text, from, to, parser, constraint, hour, minute, second, nano, offset, unknown) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, limit, bound, index) -> {
                why = limit;
                at = index;
                return Boolean.FALSE;
            });
    private static final TimeParser<Boolean> TIME_VALIDATING = Times.parser().reading(TIME_VALID, TIME_RECORDING)
            .build();
    private static final TimeParser.Builder<OffsetTime> TIME_OPTIONS = Times.parser()
            .min(OffsetTime.of(4, 0, 0, 0, ZoneOffset.UTC))
            .fractionDigits(3);
    private static final TimeParser<OffsetTime> TIME_CONFIGURED = TIME_OPTIONS.build();
    private static final TimeParser<Object> TIME_CONFIGURED_READING = TIME_OPTIONS.reading(TIME_FIELDS, TIME_REFUSAL)
            .build();
    private static final TimeParser<Boolean> TIME_CONFIGURED_VALIDATING = TIME_OPTIONS.reading(TIME_VALID,
            TIME_RECORDING).build();

    private static final String DATE_TIME = "2026-01-31T10:15:30.25+05:30";
    private static final String DATE_TIME_IN_BUFFER = "at 2026-01-31T10:15:30.25+05:30;";
    private static final int DATE_TIME_FROM = 3;
    private static final int DATE_TIME_TO = DATE_TIME_FROM + DATE_TIME.length();
    private static final byte[] DATE_TIME_OCTETS = DATE_TIME_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final StringBuilder DATE_TIME_BUILDER = new StringBuilder(DATE_TIME);
    private static final String DATE_TIME_REFUSED = "2026-01-31T24:15:30.25+05:30";
    private static final byte[] DATE_TIME_REFUSED_OCTETS = DATE_TIME_REFUSED.getBytes(StandardCharsets.US_ASCII);
    private static final OffsetDateTime DATE_TIME_MIN = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String DATE_TIME_OUTSIDE = "2025-12-31T10:15:30.25+05:30";
    private static final String DATE_TIME_PAST = "2026-01-31T10:15:30.1234567890Z";
    private static final OffsetDateTime DATE_TIME_VALUE =
            OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
    private static final byte[] DATE_TIME_TEXT = DATE_TIME.getBytes(StandardCharsets.ISO_8859_1);
    private static final DateTimeParser<Object> DATE_TIME_READING = DateTimes.parser()
            .reading(DATE_TIME_FIELDS, DATE_TIME_REFUSAL).build();
    private static final DateTimeValue<Boolean> DATE_TIME_VALID =
            (year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final DateTimeRefusal<Boolean> DATE_TIME_RECORDING = DateTimeRefusal.of(
            (text, from, to, reason, index) -> {
                why = reason;
                at = index;
                return Boolean.FALSE;
            },
            (text, from, to, parser, constraint, year, month, day, hour, minute, second, nano,
                    offset, unknown) -> {
                why = constraint;
                return Boolean.FALSE;
            },
            (text, from, to, limit, bound, index) -> {
                why = limit;
                at = index;
                return Boolean.FALSE;
            });
    private static final DateTimeParser<Boolean> DATE_TIME_VALIDATING = DateTimes.parser()
            .reading(DATE_TIME_VALID, DATE_TIME_RECORDING).build();
    private static final DateTimeParser.Builder<OffsetDateTime> DATE_TIME_OPTIONS = DateTimes.parser()
            .min(DATE_TIME_MIN).fractionDigits(3);
    private static final DateTimeParser<OffsetDateTime> DATE_TIME_CONFIGURED = DATE_TIME_OPTIONS.build();
    private static final DateTimeParser<Object> DATE_TIME_CONFIGURED_READING = DATE_TIME_OPTIONS
            .reading(DATE_TIME_FIELDS, DATE_TIME_REFUSAL).build();
    private static final DateTimeParser<Boolean> DATE_TIME_CONFIGURED_VALIDATING = DATE_TIME_OPTIONS
            .reading(DATE_TIME_VALID, DATE_TIME_RECORDING).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void date() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Date");
        Runnable value = () -> sink = LocalDate.of(2026, 1, 31);
        ledger.noneBeyond("Dates.parse \"" + DATE + "\"", () -> sink = Dates.parse(DATE), value);
        ledger.noneBeyond("Dates.parse ranged", () -> sink = Dates.parse(DATE_IN_BUFFER, DATE_FROM, DATE_TO), value);
        ledger.noneBeyond("Dates.parse StringBuilder", () -> sink = Dates.parse(DATE_BUILDER), value);
        ledger.noneBeyond("Dates.parse byte[]", () -> sink = Dates.parse(DATE_OCTETS, DATE_FROM, DATE_TO), value);
        ledger.beyondAtMost("Dates.tryParse", () -> sink = Dates.tryParse(DATE), value, OPTIONAL);
        ledger.beyondAtMost("Dates.tryParse ranged", () -> sink = Dates.tryParse(DATE_IN_BUFFER, DATE_FROM, DATE_TO),
                value, OPTIONAL);
        ledger.none("Dates.isValid", () -> sink = Dates.isValid(DATE));
        ledger.none("Dates.isValid ranged", () -> sink = Dates.isValid(DATE_IN_BUFFER, DATE_FROM, DATE_TO));
        ledger.none("Dates.isValid byte[]", () -> sink = Dates.isValid(DATE_OCTETS, DATE_FROM, DATE_TO));
        ledger.throwsAtMost("Dates.parse refused \"" + DATE_REFUSED + "\"", DateTimeSyntaxException.class,
                () -> sink = Dates.parse(DATE_REFUSED), 2880);
        ledger.none("Dates.tryParse refused", () -> sink = Dates.tryParse(DATE_REFUSED));
        ledger.none("Dates.isValid refused", () -> sink = Dates.isValid(DATE_REFUSED));

        ledger.none("a parser reading the caller's functions", () -> sink = DATE_READING.parse(DATE));
        ledger.none("the same, ranged", () -> sink = DATE_READING.parse(DATE_IN_BUFFER, DATE_FROM, DATE_TO));
        ledger.none("the same, StringBuilder", () -> sink = DATE_READING.parse(DATE_BUILDER));
        ledger.none("the same, byte[]", () -> sink = DATE_READING.parse(DATE_OCTETS, DATE_FROM, DATE_TO));
        ledger.none("the same, refused", () -> sink = DATE_READING.parse(DATE_REFUSED));
        ledger.atMost("the same, byte[] refused: the octets' view", () -> sink = DATE_READING.parse(
                DATE_REFUSED_OCTETS, 0, DATE_REFUSED_OCTETS.length), () -> sink = Input.sequence(DATE_REFUSED_OCTETS));
        ledger.atMost("the same, tryParse: the Optional", () -> sink = DATE_READING.tryParse(DATE), OPTIONAL);
        ledger.none("the same, tryParse refused", () -> sink = DATE_READING.tryParse(DATE_REFUSED));
        ledger.none("a validating Boolean parser", () -> sink = DATE_VALIDATING.parse(DATE));
        ledger.none("the same, ranged", () -> sink = DATE_VALIDATING.parse(DATE_IN_BUFFER, DATE_FROM, DATE_TO));
        ledger.none("the same, refused, its refusal recording why", () -> sink = DATE_VALIDATING.parse(DATE_REFUSED));

        ledger.noneBeyond("DateParser.ANY.parse", () -> sink = DateParser.ANY.parse(DATE), value);
        ledger.noneBeyond("DateParser.ANY.parse ranged", () -> sink = DateParser.ANY.parse(DATE_IN_BUFFER, DATE_FROM,
                DATE_TO), value);
        ledger.beyondAtMost("DateParser.ANY.tryParse", () -> sink = DateParser.ANY.tryParse(DATE), value, OPTIONAL);
        ledger.none("DateParser.ANY.isValid", () -> sink = DateParser.ANY.isValid(DATE));
        ledger.throwsAtMost("DateParser.ANY.parse refused", DateTimeSyntaxException.class,
                () -> sink = DateParser.ANY.parse(DATE_REFUSED), 2880);
        ledger.none("DateParser.ANY.tryParse refused", () -> sink = DateParser.ANY.tryParse(DATE_REFUSED));
        ledger.none("DateParser.ANY.isValid refused", () -> sink = DateParser.ANY.isValid(DATE_REFUSED));

        ledger.noneBeyond("bounded parser .parse", () -> sink = DATE_CONFIGURED.parse(DATE), value);
        ledger.beyondAtMost("bounded parser .tryParse", () -> sink = DATE_CONFIGURED.tryParse(DATE), value, OPTIONAL);
        ledger.none("bounded parser .isValid", () -> sink = DATE_CONFIGURED.isValid(DATE));
        ledger.throwsAtMost("bounded parser .parse refused \"" + DATE_OUTSIDE + "\"", DateConstraintException.class,
                () -> sink = DATE_CONFIGURED.parse(DATE_OUTSIDE), 2800);
        ledger.none("bounded parser .tryParse refused", () -> sink = DATE_CONFIGURED.tryParse(DATE_OUTSIDE));
        ledger.none("bounded parser .isValid refused", () -> sink = DATE_CONFIGURED.isValid(DATE_OUTSIDE));
        ledger.none("bounded parser reading the caller's functions, refused",
                () -> sink = DATE_CONFIGURED_READING.parse(DATE_OUTSIDE));
        ledger.none("a bounded validating Boolean parser, refused", () -> sink = DATE_CONFIGURED_VALIDATING.parse(
                DATE_OUTSIDE));

        ledger.beyondAtMost("Dates.text", () -> sink = Dates.text(DATE_VALUE),
                () -> sink = new String(DATE_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[10]);
        ledger.none("Dates.writeText", () -> sink = Dates.writeText(2026, 1, 31, DESTINATION, 0));
    }

    @Test
    void time() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Time");
        Runnable value = () -> sink = OffsetTime.of(10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
        ledger.noneBeyond("Times.parse \"" + TIME + "\"", () -> sink = Times.parse(TIME), value);
        ledger.noneBeyond("Times.parse ranged", () -> sink = Times.parse(TIME_IN_BUFFER, TIME_FROM, TIME_TO), value);
        ledger.noneBeyond("Times.parse StringBuilder", () -> sink = Times.parse(TIME_BUILDER), value);
        ledger.noneBeyond("Times.parse byte[]", () -> sink = Times.parse(TIME_OCTETS, TIME_FROM, TIME_TO), value);
        ledger.beyondAtMost("Times.tryParse", () -> sink = Times.tryParse(TIME), value, OPTIONAL);
        ledger.beyondAtMost("Times.tryParse ranged", () -> sink = Times.tryParse(TIME_IN_BUFFER, TIME_FROM, TIME_TO),
                value, OPTIONAL);
        ledger.none("Times.isValid", () -> sink = Times.isValid(TIME));
        ledger.none("Times.isValid ranged", () -> sink = Times.isValid(TIME_IN_BUFFER, TIME_FROM, TIME_TO));
        ledger.none("Times.isValid byte[]", () -> sink = Times.isValid(TIME_OCTETS, TIME_FROM, TIME_TO));
        ledger.throwsAtMost("Times.parse refused \"" + TIME_REFUSED + "\"", DateTimeSyntaxException.class,
                () -> sink = Times.parse(TIME_REFUSED), 2888);
        ledger.none("Times.tryParse refused", () -> sink = Times.tryParse(TIME_REFUSED));
        ledger.none("Times.isValid refused", () -> sink = Times.isValid(TIME_REFUSED));
        ledger.throwsAtMost("Times.parse refused for a limit \"" + TIME_PAST + "\"", DateTimeLimitException.class,
                () -> sink = Times.parse(TIME_PAST), 2968);
        ledger.none("Times.tryParse refused for a limit", () -> sink = Times.tryParse(TIME_PAST));
        ledger.none("Times.isValid refused for a limit", () -> sink = Times.isValid(TIME_PAST));
        ledger.none("a parser reading the caller's functions, refused for a limit",
                () -> sink = TIME_READING.parse(TIME_PAST));
        ledger.none("a validating Boolean parser, refused for a limit",
                () -> sink = TIME_VALIDATING.parse(TIME_PAST));

        ledger.none("a parser reading the caller's functions", () -> sink = TIME_READING.parse(TIME));
        ledger.none("the same, ranged", () -> sink = TIME_READING.parse(TIME_IN_BUFFER, TIME_FROM, TIME_TO));
        ledger.none("the same, StringBuilder", () -> sink = TIME_READING.parse(TIME_BUILDER));
        ledger.none("the same, byte[]", () -> sink = TIME_READING.parse(TIME_OCTETS, TIME_FROM, TIME_TO));
        ledger.none("the same, refused", () -> sink = TIME_READING.parse(TIME_REFUSED));
        ledger.atMost("the same, byte[] refused: the octets' view", () -> sink = TIME_READING.parse(
                TIME_REFUSED_OCTETS, 0, TIME_REFUSED_OCTETS.length), () -> sink = Input.sequence(TIME_REFUSED_OCTETS));
        ledger.atMost("the same, tryParse: the Optional", () -> sink = TIME_READING.tryParse(TIME), OPTIONAL);
        ledger.none("the same, tryParse refused", () -> sink = TIME_READING.tryParse(TIME_REFUSED));
        ledger.none("a validating Boolean parser", () -> sink = TIME_VALIDATING.parse(TIME));
        ledger.none("the same, ranged", () -> sink = TIME_VALIDATING.parse(TIME_IN_BUFFER, TIME_FROM, TIME_TO));
        ledger.none("the same, refused, its refusal recording why", () -> sink = TIME_VALIDATING.parse(TIME_REFUSED));

        ledger.noneBeyond("TimeParser.ANY.parse", () -> sink = TimeParser.ANY.parse(TIME), value);
        ledger.noneBeyond("TimeParser.ANY.parse ranged", () -> sink = TimeParser.ANY.parse(TIME_IN_BUFFER, TIME_FROM,
                TIME_TO), value);
        ledger.beyondAtMost("TimeParser.ANY.tryParse", () -> sink = TimeParser.ANY.tryParse(TIME), value, OPTIONAL);
        ledger.none("TimeParser.ANY.isValid", () -> sink = TimeParser.ANY.isValid(TIME));
        ledger.throwsAtMost("TimeParser.ANY.parse refused", DateTimeSyntaxException.class,
                () -> sink = TimeParser.ANY.parse(TIME_REFUSED), 2888);
        ledger.none("TimeParser.ANY.tryParse refused", () -> sink = TimeParser.ANY.tryParse(TIME_REFUSED));
        ledger.none("TimeParser.ANY.isValid refused", () -> sink = TimeParser.ANY.isValid(TIME_REFUSED));

        ledger.noneBeyond("bounded parser .parse", () -> sink = TIME_CONFIGURED.parse(TIME), value);
        ledger.beyondAtMost("bounded parser .tryParse", () -> sink = TIME_CONFIGURED.tryParse(TIME), value, OPTIONAL);
        ledger.none("bounded parser .isValid", () -> sink = TIME_CONFIGURED.isValid(TIME));
        ledger.throwsAtMost("bounded parser .parse refused \"" + TIME_OUTSIDE + "\"", TimeConstraintException.class,
                () -> sink = TIME_CONFIGURED.parse(TIME_OUTSIDE), 2800);
        ledger.none("bounded parser .tryParse refused", () -> sink = TIME_CONFIGURED.tryParse(TIME_OUTSIDE));
        ledger.none("bounded parser .isValid refused", () -> sink = TIME_CONFIGURED.isValid(TIME_OUTSIDE));
        ledger.none("bounded parser reading the caller's functions, refused",
                () -> sink = TIME_CONFIGURED_READING.parse(TIME_OUTSIDE));
        ledger.none("a bounded validating Boolean parser, refused", () -> sink = TIME_CONFIGURED_VALIDATING.parse(
                TIME_OUTSIDE));

        ledger.beyondAtMost("Times.text", () -> sink = Times.text(TIME_VALUE, ZeroOffset.KNOWN),
                () -> sink = new String(TIME_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[24]);
        ledger.none("Times.writeText", () -> sink = Times.writeText(10, 15, 30, 250_000_000, 19_800, false,
                ZReading.RFC_9557, DESTINATION, 0));
    }

    @Test
    void dateTime() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Date-time");
        Runnable value = () -> sink = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
        ledger.noneBeyond("DateTimes.parse \"" + DATE_TIME + "\"", () -> sink = DateTimes.parse(DATE_TIME), value);
        ledger.noneBeyond("DateTimes.parse ranged", () -> sink = DateTimes.parse(DATE_TIME_IN_BUFFER, DATE_TIME_FROM,
                DATE_TIME_TO), value);
        ledger.noneBeyond("DateTimes.parse StringBuilder", () -> sink = DateTimes.parse(DATE_TIME_BUILDER), value);
        ledger.noneBeyond("DateTimes.parse byte[]", () -> sink = DateTimes.parse(DATE_TIME_OCTETS, DATE_TIME_FROM,
                DATE_TIME_TO), value);
        ledger.beyondAtMost("DateTimes.tryParse", () -> sink = DateTimes.tryParse(DATE_TIME), value, OPTIONAL);
        ledger.beyondAtMost("DateTimes.tryParse ranged", () -> sink = DateTimes.tryParse(DATE_TIME_IN_BUFFER,
                DATE_TIME_FROM, DATE_TIME_TO), value, OPTIONAL);
        ledger.none("DateTimes.isValid", () -> sink = DateTimes.isValid(DATE_TIME));
        ledger.none("DateTimes.isValid ranged", () -> sink = DateTimes.isValid(DATE_TIME_IN_BUFFER, DATE_TIME_FROM,
                DATE_TIME_TO));
        ledger.none("DateTimes.isValid byte[]", () -> sink = DateTimes.isValid(DATE_TIME_OCTETS, DATE_TIME_FROM,
                DATE_TIME_TO));
        ledger.throwsAtMost("DateTimes.parse refused \"" + DATE_TIME_REFUSED + "\"", DateTimeSyntaxException.class,
                () -> sink = DateTimes.parse(DATE_TIME_REFUSED), 2872);
        ledger.none("DateTimes.tryParse refused", () -> sink = DateTimes.tryParse(DATE_TIME_REFUSED));
        ledger.none("DateTimes.isValid refused", () -> sink = DateTimes.isValid(DATE_TIME_REFUSED));
        ledger.throwsAtMost("DateTimes.parse refused for a limit \"" + DATE_TIME_PAST + "\"", DateTimeLimitException.class,
                () -> sink = DateTimes.parse(DATE_TIME_PAST), 2968);
        ledger.none("DateTimes.tryParse refused for a limit", () -> sink = DateTimes.tryParse(DATE_TIME_PAST));
        ledger.none("DateTimes.isValid refused for a limit", () -> sink = DateTimes.isValid(DATE_TIME_PAST));
        ledger.none("a parser reading the caller's functions, refused for a limit",
                () -> sink = DATE_TIME_READING.parse(DATE_TIME_PAST));
        ledger.none("a validating Boolean parser, refused for a limit",
                () -> sink = DATE_TIME_VALIDATING.parse(DATE_TIME_PAST));

        ledger.none("a parser reading the caller's functions", () -> sink = DATE_TIME_READING.parse(DATE_TIME));
        ledger.none("the same, ranged", () -> sink = DATE_TIME_READING.parse(DATE_TIME_IN_BUFFER, DATE_TIME_FROM,
                DATE_TIME_TO));
        ledger.none("the same, StringBuilder", () -> sink = DATE_TIME_READING.parse(DATE_TIME_BUILDER));
        ledger.none("the same, byte[]", () -> sink = DATE_TIME_READING.parse(DATE_TIME_OCTETS, DATE_TIME_FROM,
                DATE_TIME_TO));
        ledger.none("the same, refused", () -> sink = DATE_TIME_READING.parse(DATE_TIME_REFUSED));
        ledger.atMost("the same, byte[] refused: the octets' view", () -> sink = DATE_TIME_READING.parse(
                DATE_TIME_REFUSED_OCTETS, 0, DATE_TIME_REFUSED_OCTETS.length),
                () -> sink = Input.sequence(DATE_TIME_REFUSED_OCTETS));
        ledger.atMost("the same, tryParse: the Optional", () -> sink = DATE_TIME_READING.tryParse(DATE_TIME),
                OPTIONAL);
        ledger.none("the same, tryParse refused", () -> sink = DATE_TIME_READING.tryParse(DATE_TIME_REFUSED));
        ledger.none("a validating Boolean parser", () -> sink = DATE_TIME_VALIDATING.parse(DATE_TIME));
        ledger.none("the same, ranged", () -> sink = DATE_TIME_VALIDATING.parse(DATE_TIME_IN_BUFFER, DATE_TIME_FROM,
                DATE_TIME_TO));
        ledger.none("the same, refused, its refusal recording why", () -> sink = DATE_TIME_VALIDATING.parse(
                DATE_TIME_REFUSED));

        ledger.noneBeyond("DateTimeParser.ANY.parse", () -> sink = DateTimeParser.ANY.parse(DATE_TIME), value);
        ledger.noneBeyond("DateTimeParser.ANY.parse ranged", () -> sink = DateTimeParser.ANY.parse(
                DATE_TIME_IN_BUFFER, DATE_TIME_FROM, DATE_TIME_TO), value);
        ledger.beyondAtMost("DateTimeParser.ANY.tryParse", () -> sink = DateTimeParser.ANY.tryParse(DATE_TIME), value,
                OPTIONAL);
        ledger.none("DateTimeParser.ANY.isValid", () -> sink = DateTimeParser.ANY.isValid(DATE_TIME));
        ledger.throwsAtMost("DateTimeParser.ANY.parse refused", DateTimeSyntaxException.class,
                () -> sink = DateTimeParser.ANY.parse(DATE_TIME_REFUSED), 2872);
        ledger.none("DateTimeParser.ANY.tryParse refused", () -> sink = DateTimeParser.ANY.tryParse(
                DATE_TIME_REFUSED));
        ledger.none("DateTimeParser.ANY.isValid refused", () -> sink = DateTimeParser.ANY.isValid(DATE_TIME_REFUSED));

        ledger.noneBeyond("bounded parser .parse", () -> sink = DATE_TIME_CONFIGURED.parse(DATE_TIME), value);
        ledger.beyondAtMost("bounded parser .tryParse", () -> sink = DATE_TIME_CONFIGURED.tryParse(DATE_TIME), value,
                OPTIONAL);
        ledger.none("bounded parser .isValid", () -> sink = DATE_TIME_CONFIGURED.isValid(DATE_TIME));
        ledger.throwsAtMost("bounded parser .parse refused \"" + DATE_TIME_OUTSIDE + "\"",
                DateTimeConstraintException.class, () -> sink = DATE_TIME_CONFIGURED.parse(DATE_TIME_OUTSIDE), 2800);
        ledger.none("bounded parser .tryParse refused", () -> sink = DATE_TIME_CONFIGURED.tryParse(
                DATE_TIME_OUTSIDE));
        ledger.none("bounded parser .isValid refused", () -> sink = DATE_TIME_CONFIGURED.isValid(DATE_TIME_OUTSIDE));
        ledger.none("bounded parser reading the caller's functions, refused",
                () -> sink = DATE_TIME_CONFIGURED_READING.parse(DATE_TIME_OUTSIDE));
        ledger.none("a bounded validating Boolean parser, refused", () -> sink = DATE_TIME_CONFIGURED_VALIDATING.parse(
                DATE_TIME_OUTSIDE));

        ledger.beyondAtMost("DateTimes.text", () -> sink = DateTimes.text(DATE_TIME_VALUE, ZeroOffset.KNOWN),
                () -> sink = new String(DATE_TIME_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[35]);
        ledger.none("DateTimes.writeText", () -> sink = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 250_000_000,
                19_800, false, ZReading.RFC_9557, DESTINATION, 0));
    }

    /**
     * The limits of "nothing beyond the value": an offset {@link ZoneOffset} does not hand out from its cache is made
     * on each call, and one it cannot hold costs a value at UTC in the fields' own time, dropped for the one moved
     * back by the offset. Neither is made for a parser reading a caller's functions or for {@code isValid}.
     */
    @Test
    void offsetsThatCostMore() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Offsets that cost more");
        ZoneOffset held = ZoneOffset.ofTotalSeconds(19_860);
        ledger.noneBeyond("Times.parse \"10:15:30Z\"", () -> sink = Times.parse("10:15:30Z"),
                () -> sink = OffsetTime.of(10, 15, 30, 0, ZoneOffset.UTC));
        ledger.noneBeyond("Times.parse \"10:15:30+05:30\"", () -> sink = Times.parse("10:15:30+05:30"),
                () -> sink = OffsetTime.of(10, 15, 30, 0, PLUS_FIVE_THIRTY));
        ledger.beyondAtMost("Times.parse \"10:15:30+05:31\"", () -> sink = Times.parse("10:15:30+05:31"),
                () -> sink = OffsetTime.of(10, 15, 30, 0, held), () -> sink = ZoneOffset.ofTotalSeconds(19_860));
        ledger.beyondAtMost("Times.parse \"21:30:00+20:00\"", () -> sink = Times.parse("21:30:00+20:00"),
                () -> sink = OffsetTime.of(1, 30, 0, 0, ZoneOffset.UTC),
                () -> sink = OffsetTime.of(21, 30, 0, 0, ZoneOffset.UTC));
        ledger.beyondAtMost("DateTimes.parse \"2026-01-31T10:15:30+05:31\"",
                () -> sink = DateTimes.parse("2026-01-31T10:15:30+05:31"),
                () -> sink = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 0, held),
                () -> sink = ZoneOffset.ofTotalSeconds(19_860));
        // Where the date at UTC is the date written, the two values hold the one LocalDate.
        LocalDate date = LocalDate.of(2026, 1, 1);
        ledger.beyondAtMost("DateTimes.parse \"2026-01-01T21:30:00+20:00\"",
                () -> sink = DateTimes.parse("2026-01-01T21:30:00+20:00"),
                () -> sink = OffsetDateTime.of(2026, 1, 1, 1, 30, 0, 0, ZoneOffset.UTC),
                () -> sink = OffsetDateTime.of(date, LocalTime.of(21, 30), ZoneOffset.UTC));
        ledger.beyondAtMost("DateTimes.parse \"2026-01-31T10:15:30+20:00\"",
                () -> sink = DateTimes.parse("2026-01-31T10:15:30+20:00"),
                () -> sink = OffsetDateTime.of(2026, 1, 30, 14, 15, 30, 0, ZoneOffset.UTC),
                () -> sink = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 0, ZoneOffset.UTC));

        for (String offset : List.of("+05:31", "+20:00")) {
            String timeText = "10:15:30" + offset;
            String dateTimeText = "2026-01-31T10:15:30" + offset;
            ledger.none("Times.isValid \"" + timeText + "\"", () -> sink = Times.isValid(timeText));
            ledger.none("the same, a parser reading the caller's functions", () -> sink = TIME_READING.parse(
                    timeText));
            ledger.none("DateTimes.isValid \"" + dateTimeText + "\"", () -> sink = DateTimes.isValid(dateTimeText));
            ledger.none("the same, a parser reading the caller's functions", () -> sink = DATE_TIME_READING.parse(
                    dateTimeText));
        }
    }
}
