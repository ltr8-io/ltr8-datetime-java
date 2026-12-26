package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.MADE;
import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.answered;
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
 * range of octets cost the same, and each is measured. A format's {@code readValue} of a caller's function that
 * captures nothing and builds nothing allocates nothing, and so does its refusal, where the format is built with a
 * caller's refusal that answers an exception made once ({@link AllocationProbe#MADE}).
 */
class DateTimeParseAllocationTest {

    private static final DateValue<Object> DATE_FIELDS = (year, month, day) -> Boolean.TRUE;
    private static final DateFormat.ReadRefusal DATE_REFUSAL = new DateFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return MADE;
        }
    };
    private static final TimeValue<Object> TIME_FIELDS = (hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final TimeFormat.ReadRefusal TIME_REFUSAL = new TimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return MADE;
        }
    };
    private static final DateTimeValue<Object> DATE_TIME_FIELDS =
            (year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final DateTimeFormat.ReadRefusal DATE_TIME_REFUSAL = new DateTimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour, int minute,
                int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return MADE;
        }
    };
    private static final byte[] DESTINATION = new byte[64];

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
    private static final DateFormat DATE_READING = DateFormat.builder().readRefusal(DATE_REFUSAL).build();
    private static final DateFormat.Builder DATE_OPTIONS = DateFormat.builder().min(LocalDate.of(2026, 1, 1))
            .exclusiveMax(LocalDate.of(2027, 1, 1));
    private static final DateFormat DATE_CONFIGURED = DATE_OPTIONS.build();
    private static final DateFormat DATE_CONFIGURED_READING = DATE_OPTIONS.readRefusal(DATE_REFUSAL)
            .build();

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
    private static final TimeFormat TIME_READING = TimeFormat.builder().readRefusal(TIME_REFUSAL).build();
    private static final TimeFormat.Builder TIME_OPTIONS = TimeFormat.builder()
            .min(OffsetTime.of(4, 0, 0, 0, ZoneOffset.UTC))
            .fractionDigits(3);
    private static final TimeFormat TIME_CONFIGURED = TIME_OPTIONS.build();
    private static final TimeFormat TIME_CONFIGURED_READING = TIME_OPTIONS.readRefusal(TIME_REFUSAL)
            .build();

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
    private static final DateTimeFormat DATE_TIME_READING = DateTimeFormat.builder()
            .readRefusal(DATE_TIME_REFUSAL).build();
    private static final DateTimeValue<Boolean> DATE_TIME_VALID =
            (year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final DateTimeFormat.Builder DATE_TIME_OPTIONS = DateTimeFormat.builder()
            .min(DATE_TIME_MIN).fractionDigits(3);
    private static final DateTimeFormat DATE_TIME_CONFIGURED = DATE_TIME_OPTIONS.build();
    private static final DateTimeFormat DATE_TIME_CONFIGURED_READING = DATE_TIME_OPTIONS
            .readRefusal(DATE_TIME_REFUSAL).build();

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

        ledger.none("a format reading the caller's functions", () -> sink = DATE_READING.readValue(DATE, DATE_FIELDS));
        ledger.none("the same, ranged", () -> sink = DATE_READING.readValue(DATE_IN_BUFFER, DATE_FROM, DATE_TO,
                DATE_FIELDS));
        ledger.none("the same, StringBuilder", () -> sink = DATE_READING.readValue(DATE_BUILDER, DATE_FIELDS));
        ledger.none("the same, byte[]", () -> sink = DATE_READING.readValue(DATE_OCTETS, DATE_FROM, DATE_TO,
                DATE_FIELDS));
        ledger.none("the same, refused", answered(() -> sink = DATE_READING.readValue(DATE_REFUSED, DATE_FIELDS)));
        ledger.atMost("the same, byte[] refused: the octets' view",
                answered(() -> sink = DATE_READING.readValue(DATE_REFUSED_OCTETS, 0, DATE_REFUSED_OCTETS.length,
                DATE_FIELDS)), () -> sink = Input.sequence(DATE_REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = DATE_READING.tryReadValue(DATE,
                DATE_FIELDS), OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = DATE_READING.tryReadValue(DATE_REFUSED,
                DATE_FIELDS));

        ledger.noneBeyond("DateFormat.STANDARD.read", () -> sink = DateFormat.STANDARD.readLocalDate(DATE), value);
        ledger.noneBeyond("DateFormat.STANDARD.read ranged", () -> sink = DateFormat.STANDARD.readLocalDate(DATE_IN_BUFFER,
                DATE_FROM, DATE_TO), value);
        ledger.beyondAtMost("DateFormat.STANDARD.tryRead", () -> sink = DateFormat.STANDARD.tryReadLocalDate(DATE), value,
                OPTIONAL);
        ledger.none("DateFormat.STANDARD.isValid", () -> sink = DateFormat.STANDARD.isValid(DATE));
        ledger.throwsAtMost("DateFormat.STANDARD.read refused", DateTimeSyntaxException.class,
                () -> sink = DateFormat.STANDARD.readLocalDate(DATE_REFUSED), 2880);
        ledger.none("DateFormat.STANDARD.tryRead refused", () -> sink = DateFormat.STANDARD.tryReadLocalDate(DATE_REFUSED));
        ledger.none("DateFormat.STANDARD.isValid refused", () -> sink = DateFormat.STANDARD.isValid(DATE_REFUSED));

        ledger.noneBeyond("a bounded format .read", () -> sink = DATE_CONFIGURED.readLocalDate(DATE), value);
        ledger.beyondAtMost("a bounded format .tryRead", () -> sink = DATE_CONFIGURED.tryReadLocalDate(DATE), value,
                OPTIONAL);
        ledger.none("a bounded format .isValid", () -> sink = DATE_CONFIGURED.isValid(DATE));
        ledger.throwsAtMost("a bounded format .read refused \"" + DATE_OUTSIDE + "\"", DateConstraintException.class,
                () -> sink = DATE_CONFIGURED.readLocalDate(DATE_OUTSIDE), 2800);
        ledger.none("a bounded format .tryRead refused", () -> sink = DATE_CONFIGURED.tryReadLocalDate(DATE_OUTSIDE));
        ledger.none("a bounded format .isValid refused", () -> sink = DATE_CONFIGURED.isValid(DATE_OUTSIDE));
        ledger.none("a bounded format reading the caller's functions, refused",
                answered(() -> sink = DATE_CONFIGURED_READING.readValue(DATE_OUTSIDE, DATE_FIELDS)));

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
        ledger.none("a format reading the caller's functions, refused for a limit",
                answered(() -> sink = TIME_READING.readValue(TIME_PAST, TIME_FIELDS)));

        ledger.none("a format reading the caller's functions", () -> sink = TIME_READING.readValue(TIME, TIME_FIELDS));
        ledger.none("the same, ranged", () -> sink = TIME_READING.readValue(TIME_IN_BUFFER, TIME_FROM, TIME_TO,
                TIME_FIELDS));
        ledger.none("the same, StringBuilder", () -> sink = TIME_READING.readValue(TIME_BUILDER, TIME_FIELDS));
        ledger.none("the same, byte[]", () -> sink = TIME_READING.readValue(TIME_OCTETS, TIME_FROM, TIME_TO,
                TIME_FIELDS));
        ledger.none("the same, refused", answered(() -> sink = TIME_READING.readValue(TIME_REFUSED, TIME_FIELDS)));
        ledger.atMost("the same, byte[] refused: the octets' view",
                answered(() -> sink = TIME_READING.readValue(TIME_REFUSED_OCTETS, 0, TIME_REFUSED_OCTETS.length,
                TIME_FIELDS)), () -> sink = Input.sequence(TIME_REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = TIME_READING.tryReadValue(TIME,
                TIME_FIELDS), OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = TIME_READING.tryReadValue(TIME_REFUSED,
                TIME_FIELDS));

        ledger.noneBeyond("TimeFormat.STANDARD.read", () -> sink = TimeFormat.STANDARD.readOffsetTime(TIME), value);
        ledger.noneBeyond("TimeFormat.STANDARD.read ranged", () -> sink = TimeFormat.STANDARD.readOffsetTime(TIME_IN_BUFFER,
                TIME_FROM, TIME_TO), value);
        ledger.beyondAtMost("TimeFormat.STANDARD.tryRead", () -> sink = TimeFormat.STANDARD.tryReadOffsetTime(TIME), value,
                OPTIONAL);
        ledger.none("TimeFormat.STANDARD.isValid", () -> sink = TimeFormat.STANDARD.isValid(TIME));
        ledger.throwsAtMost("TimeFormat.STANDARD.read refused", DateTimeSyntaxException.class,
                () -> sink = TimeFormat.STANDARD.readOffsetTime(TIME_REFUSED), 2888);
        ledger.none("TimeFormat.STANDARD.tryRead refused", () -> sink = TimeFormat.STANDARD.tryReadOffsetTime(TIME_REFUSED));
        ledger.none("TimeFormat.STANDARD.isValid refused", () -> sink = TimeFormat.STANDARD.isValid(TIME_REFUSED));

        ledger.noneBeyond("a bounded format .read", () -> sink = TIME_CONFIGURED.readOffsetTime(TIME), value);
        ledger.beyondAtMost("a bounded format .tryRead", () -> sink = TIME_CONFIGURED.tryReadOffsetTime(TIME), value,
                OPTIONAL);
        ledger.none("a bounded format .isValid", () -> sink = TIME_CONFIGURED.isValid(TIME));
        ledger.throwsAtMost("a bounded format .read refused \"" + TIME_OUTSIDE + "\"", TimeConstraintException.class,
                () -> sink = TIME_CONFIGURED.readOffsetTime(TIME_OUTSIDE), 2800);
        ledger.none("a bounded format .tryRead refused", () -> sink = TIME_CONFIGURED.tryReadOffsetTime(TIME_OUTSIDE));
        ledger.none("a bounded format .isValid refused", () -> sink = TIME_CONFIGURED.isValid(TIME_OUTSIDE));
        ledger.none("a bounded format reading the caller's functions, refused",
                answered(() -> sink = TIME_CONFIGURED_READING.readValue(TIME_OUTSIDE, TIME_FIELDS)));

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
        ledger.throwsAtMost("DateTimes.parse refused for a limit \"" + DATE_TIME_PAST + "\"",
                DateTimeLimitException.class, () -> sink = DateTimes.parse(DATE_TIME_PAST), 2968);
        ledger.none("DateTimes.tryParse refused for a limit", () -> sink = DateTimes.tryParse(DATE_TIME_PAST));
        ledger.none("DateTimes.isValid refused for a limit", () -> sink = DateTimes.isValid(DATE_TIME_PAST));
        ledger.none("a format reading the caller's functions, refused for a limit",
                answered(() -> sink = DATE_TIME_READING.readValue(DATE_TIME_PAST, DATE_TIME_FIELDS)));

        ledger.none("a format reading the caller's functions", () -> sink = DATE_TIME_READING.readValue(DATE_TIME,
                DATE_TIME_FIELDS));
        ledger.none("the same, ranged", () -> sink = DATE_TIME_READING.readValue(DATE_TIME_IN_BUFFER, DATE_TIME_FROM,
                DATE_TIME_TO, DATE_TIME_FIELDS));
        ledger.none("the same, StringBuilder", () -> sink = DATE_TIME_READING.readValue(DATE_TIME_BUILDER,
                DATE_TIME_FIELDS));
        ledger.none("the same, byte[]", () -> sink = DATE_TIME_READING.readValue(DATE_TIME_OCTETS, DATE_TIME_FROM,
                DATE_TIME_TO, DATE_TIME_FIELDS));
        ledger.none("the same, refused", answered(() -> sink = DATE_TIME_READING.readValue(DATE_TIME_REFUSED,
                DATE_TIME_FIELDS)));
        ledger.atMost("the same, byte[] refused: the octets' view", answered(() -> sink = DATE_TIME_READING.readValue(
                DATE_TIME_REFUSED_OCTETS, 0, DATE_TIME_REFUSED_OCTETS.length, DATE_TIME_FIELDS)),
                () -> sink = Input.sequence(DATE_TIME_REFUSED_OCTETS));
        ledger.atMost("the same, tryReadValue: the Optional", () -> sink = DATE_TIME_READING.tryReadValue(DATE_TIME,
                DATE_TIME_FIELDS), OPTIONAL);
        ledger.none("the same, tryReadValue refused", () -> sink = DATE_TIME_READING.tryReadValue(DATE_TIME_REFUSED,
                DATE_TIME_FIELDS));

        ledger.noneBeyond("DateTimeFormat.STANDARD.read", () -> sink = DateTimeFormat.STANDARD.readOffsetDateTime(DATE_TIME),
                value);
        ledger.noneBeyond("DateTimeFormat.STANDARD.read ranged", () -> sink = DateTimeFormat.STANDARD.readOffsetDateTime(
                DATE_TIME_IN_BUFFER, DATE_TIME_FROM, DATE_TIME_TO), value);
        ledger.beyondAtMost("DateTimeFormat.STANDARD.tryRead", () -> sink = DateTimeFormat.STANDARD.tryReadOffsetDateTime(
                DATE_TIME), value, OPTIONAL);
        ledger.none("DateTimeFormat.STANDARD.isValid", () -> sink = DateTimeFormat.STANDARD.isValid(DATE_TIME));
        ledger.throwsAtMost("DateTimeFormat.STANDARD.read refused", DateTimeSyntaxException.class,
                () -> sink = DateTimeFormat.STANDARD.readOffsetDateTime(DATE_TIME_REFUSED), 2872);
        ledger.none("DateTimeFormat.STANDARD.tryRead refused", () -> sink = DateTimeFormat.STANDARD.tryReadOffsetDateTime(
                DATE_TIME_REFUSED));
        ledger.none("DateTimeFormat.STANDARD.isValid refused",
                () -> sink = DateTimeFormat.STANDARD.isValid(DATE_TIME_REFUSED));

        ledger.noneBeyond("a bounded format .read", () -> sink = DATE_TIME_CONFIGURED.readOffsetDateTime(DATE_TIME),
                value);
        ledger.beyondAtMost("a bounded format .tryRead", () -> sink = DATE_TIME_CONFIGURED.tryReadOffsetDateTime(
                DATE_TIME), value, OPTIONAL);
        ledger.none("a bounded format .isValid", () -> sink = DATE_TIME_CONFIGURED.isValid(DATE_TIME));
        ledger.throwsAtMost("a bounded format .read refused \"" + DATE_TIME_OUTSIDE + "\"",
                DateTimeConstraintException.class, () -> sink = DATE_TIME_CONFIGURED.readOffsetDateTime(
                DATE_TIME_OUTSIDE), 2800);
        ledger.none("a bounded format .tryRead refused", () -> sink = DATE_TIME_CONFIGURED.tryReadOffsetDateTime(
                DATE_TIME_OUTSIDE));
        ledger.none("a bounded format .isValid refused", () -> sink = DATE_TIME_CONFIGURED.isValid(DATE_TIME_OUTSIDE));
        ledger.none("a bounded format reading the caller's functions, refused",
                answered(() -> sink = DATE_TIME_CONFIGURED_READING.readValue(DATE_TIME_OUTSIDE, DATE_TIME_FIELDS)));

        ledger.beyondAtMost("DateTimes.text", () -> sink = DateTimes.text(DATE_TIME_VALUE, ZeroOffset.KNOWN),
                () -> sink = new String(DATE_TIME_TEXT, StandardCharsets.ISO_8859_1), () -> sink = new byte[35]);
        ledger.none("DateTimes.writeText", () -> sink = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 250_000_000,
                19_800, false, ZReading.RFC_9557, DESTINATION, 0));
    }

    /**
     * The limits of "nothing beyond the value": an offset {@link ZoneOffset} does not hand out from its cache is made
     * on each call, and one it cannot hold costs a value at UTC in the fields' own time, dropped for the one moved
     * back by the offset. Neither is made for a format's {@code readValue} of a caller's function or for {@code isValid}.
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
            ledger.none("the same, a format reading the caller's functions", () -> sink = TIME_READING.readValue(
                    timeText, TIME_FIELDS));
            ledger.none("DateTimes.isValid \"" + dateTimeText + "\"", () -> sink = DateTimes.isValid(dateTimeText));
            ledger.none("the same, a format reading the caller's functions", () -> sink = DATE_TIME_READING.readValue(
                    dateTimeText, DATE_TIME_FIELDS));
        }
    }
}
