package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.OPTIONAL;
import static io.ltr8.datetime.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's read and write allocate, held where the parsers' are held: a read allocates its value and nothing
 * beyond it; a read through a caller's value function, {@code isValid}, a refused {@code tryRead}, the count of
 * seconds as a {@code long}, and {@code readString} of a whole {@code String} allocate nothing; and a write into a
 * sink with room allocates nothing. Runs in {@code parseAllocation}, in the interpreter.
 */
class FormatParseAllocationTest {

    private static final StringBuilder OUT = new StringBuilder(64);

    private static final String DATE = "2026-01-31";
    private static final String DATE_IN_BUFFER = "on 2026-01-31;";
    private static final byte[] DATE_OCTETS = DATE_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final LocalDate DATE_VALUE = LocalDate.of(2026, 1, 31);
    private static final DateFormat DATE_CONFIGURED = DateFormat.builder().min(LocalDate.of(2026, 1, 1)).build();
    private static final DateValue<Object> DATE_FIELDS = (year, month, day) -> Boolean.TRUE;

    private static final ZoneOffset PLUS_FIVE_THIRTY = ZoneOffset.ofHoursMinutes(5, 30);
    private static final String TIME = "10:15:30.25+05:30";
    private static final OffsetTime TIME_VALUE = OffsetTime.of(10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
    private static final TimeFormat TIME_CONFIGURED = TimeFormat.builder().fractionDigits(3)
            .zReading(ZReading.RFC_3339).build();
    private static final TimeValue<Object> TIME_FIELDS = (hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;

    private static final String DATE_TIME = "2026-01-31T10:15:30.25+05:30";
    private static final OffsetDateTime DATE_TIME_VALUE = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 250_000_000,
            PLUS_FIVE_THIRTY);
    private static final DateTimeFormat DATE_TIME_CONFIGURED = DateTimeFormat.builder().fractionDigits(3)
            .max(OffsetDateTime.of(2100, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)).build();
    private static final DateTimeValue<Object> DATE_TIME_FIELDS = (year, month, day, hour, minute, second, nano,
            offset, unknown) -> Boolean.TRUE;

    private static final String DURATION = "PT1H30M0.5S";
    private static final Duration DURATION_VALUE = Duration.ofSeconds(5400, 500_000_000);
    private static final DurationFormat DURATION_CONFIGURED = DurationFormat.builder().maxLength(20)
            .multipleOf(Duration.ofMillis(500)).build();
    private static final DurationValue<Object> DURATION_FIELDS = (seconds, nano) -> Boolean.TRUE;

    private static final String PERIOD = "P1Y6M";
    private static final Period PERIOD_VALUE = Period.of(1, 6, 0);
    private static final PeriodFormat PERIOD_CONFIGURED = PeriodFormat.builder().maxLength(20)
            .multipleOf(Period.ofMonths(3)).build();
    private static final PeriodValue<Object> PERIOD_FIELDS = months -> Boolean.TRUE;

    private static final String COUNT = "1659578233";
    private static final String COUNT_IN_BUFFER = "at 1659578233;";
    private static final byte[] COUNT_OCTETS = COUNT_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final long SECONDS = 1_659_578_233L;
    private static final EpochSecondsFormat COUNT_CONFIGURED = EpochSecondsFormat.builder().allowLeadingZeros(true)
            .maxDigits(15).min(0).build();
    private static final EpochSecondsValue<Object> COUNT_FIELDS = seconds -> Boolean.TRUE;

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void date() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DateFormat");
        Runnable value = () -> sink = LocalDate.of(2026, 1, 31);
        for (DateFormat f : new DateFormat[] {DateFormat.STANDARD, DATE_CONFIGURED}) {
            ledger.noneBeyond("readLocalDate", () -> sink = f.readLocalDate(DATE), value);
            ledger.noneBeyond("readLocalDate ranged", () -> sink = f.readLocalDate(DATE_IN_BUFFER, 3, 13), value);
            ledger.noneBeyond("readLocalDate byte[]", () -> sink = f.readLocalDate(DATE_OCTETS, 3, 13), value);
            ledger.none("readValue", () -> sink = f.readValue(DATE, DATE_FIELDS));
            ledger.none("readValue byte[]", () -> sink = f.readValue(DATE_OCTETS, 3, 13, DATE_FIELDS));
            ledger.none("readString", () -> sink = f.readString(DATE));
            ledger.none("isValid", () -> sink = f.isValid(DATE));
            ledger.none("isValid refused", () -> sink = f.isValid("2025-02-30"));
            ledger.none("tryReadLocalDate refused", () -> sink = f.tryReadLocalDate("2025-02-30"));
            ledger.none("tryReadValue refused", () -> sink = f.tryReadValue("2025-02-30", DATE_FIELDS));
            ledger.atMost("tryReadValue: the Optional", () -> sink = f.tryReadValue(DATE, DATE_FIELDS), OPTIONAL);
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, DATE_VALUE);
            });
            ledger.none("write the fields", () -> {
                OUT.setLength(0);
                f.write(OUT, 2026, 1, 31);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, DATE);
            });
        }
    }

    @Test
    void time() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("TimeFormat");
        Runnable value = () -> sink = OffsetTime.of(10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
        for (TimeFormat f : new TimeFormat[] {TimeFormat.STANDARD, TIME_CONFIGURED}) {
            ledger.noneBeyond("readOffsetTime", () -> sink = f.readOffsetTime(TIME), value);
            ledger.none("readValue", () -> sink = f.readValue(TIME, TIME_FIELDS));
            ledger.none("readString", () -> sink = f.readString(TIME));
            ledger.none("isValid", () -> sink = f.isValid(TIME));
            ledger.none("isValid refused", () -> sink = f.isValid("10:15:60Z"));
            ledger.none("tryReadValue refused", () -> sink = f.tryReadValue("10:15:60Z", TIME_FIELDS));
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, TIME_VALUE, ZeroOffset.KNOWN);
            });
            ledger.none("write at the format's zero offset", () -> {
                OUT.setLength(0);
                f.write(OUT, TIME_VALUE);
            });
            ledger.none("write the fields", () -> {
                OUT.setLength(0);
                f.write(OUT, 10, 15, 30, 250_000_000, 19800, false);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, TIME);
            });
        }
    }

    @Test
    void dateTime() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DateTimeFormat");
        Runnable value = () -> sink = OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 250_000_000, PLUS_FIVE_THIRTY);
        for (DateTimeFormat f : new DateTimeFormat[] {DateTimeFormat.STANDARD, DATE_TIME_CONFIGURED}) {
            ledger.noneBeyond("readOffsetDateTime", () -> sink = f.readOffsetDateTime(DATE_TIME), value);
            ledger.none("readValue", () -> sink = f.readValue(DATE_TIME, DATE_TIME_FIELDS));
            ledger.none("readString", () -> sink = f.readString(DATE_TIME));
            ledger.none("isValid", () -> sink = f.isValid(DATE_TIME));
            ledger.none("isValid refused", () -> sink = f.isValid("2026-01-31T10:15:30"));
            ledger.none("tryReadValue refused", () -> sink = f.tryReadValue("2026-01-31T10:15:30", DATE_TIME_FIELDS));
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, DATE_TIME_VALUE, ZeroOffset.KNOWN);
            });
            ledger.none("write at the format's zero offset", () -> {
                OUT.setLength(0);
                f.write(OUT, DATE_TIME_VALUE);
            });
            ledger.none("write the fields", () -> {
                OUT.setLength(0);
                f.write(OUT, 2026, 1, 31, 10, 15, 30, 250_000_000, 19800, false);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, DATE_TIME);
            });
        }
    }

    @Test
    void duration() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DurationFormat");
        Runnable value = () -> sink = Duration.ofSeconds(5400, 500_000_000);
        for (DurationFormat f : new DurationFormat[] {DurationFormat.STANDARD, DURATION_CONFIGURED}) {
            ledger.noneBeyond("readDuration", () -> sink = f.readDuration(DURATION), value);
            ledger.none("readValue", () -> sink = f.readValue(DURATION, DURATION_FIELDS));
            ledger.none("readString", () -> sink = f.readString(DURATION));
            ledger.none("isValid", () -> sink = f.isValid(DURATION));
            ledger.none("isValid refused", () -> sink = f.isValid("PT1H30"));
            ledger.none("tryReadValue refused", () -> sink = f.tryReadValue("PT1H30", DURATION_FIELDS));
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, DURATION_VALUE);
            });
            ledger.none("write the fields", () -> {
                OUT.setLength(0);
                f.write(OUT, 5400, 500_000_000);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, DURATION);
            });
        }
    }

    @Test
    void period() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("PeriodFormat");
        Runnable value = () -> sink = Period.of(1, 6, 0);
        for (PeriodFormat f : new PeriodFormat[] {PeriodFormat.STANDARD, PERIOD_CONFIGURED}) {
            ledger.noneBeyond("readPeriod", () -> sink = f.readPeriod(PERIOD), value);
            ledger.none("readValue", () -> sink = f.readValue(PERIOD, PERIOD_FIELDS));
            ledger.none("readString", () -> sink = f.readString(PERIOD));
            ledger.none("isValid", () -> sink = f.isValid(PERIOD));
            ledger.none("isValid refused", () -> sink = f.isValid("P1D"));
            ledger.none("tryReadValue refused", () -> sink = f.tryReadValue("P1Y6", PERIOD_FIELDS));
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, PERIOD_VALUE);
            });
            ledger.none("write the months", () -> {
                OUT.setLength(0);
                f.write(OUT, 18);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, PERIOD);
            });
        }
    }

    @Test
    void count() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("EpochSecondsFormat");
        Runnable instant = () -> sink = Instant.ofEpochSecond(SECONDS);
        for (EpochSecondsFormat f : new EpochSecondsFormat[] {EpochSecondsFormat.STANDARD, COUNT_CONFIGURED}) {
            ledger.none("readLong", () -> sink = f.readLong(COUNT) == 0);
            ledger.none("readLong ranged", () -> sink = f.readLong(COUNT_IN_BUFFER, 3, 13) == 0);
            ledger.none("readLong byte[]", () -> sink = f.readLong(COUNT_OCTETS, 3, 13) == 0);
            ledger.atMost("tryReadLong: the OptionalLong", () -> sink = f.tryReadLong(COUNT),
                    () -> sink = OptionalLong.of(SECONDS));
            ledger.none("tryReadLong refused", () -> sink = f.tryReadLong("1659578233.5"));
            ledger.noneBeyond("readInstant", () -> sink = f.readInstant(COUNT), instant);
            ledger.none("readValue", () -> sink = f.readValue(COUNT, COUNT_FIELDS));
            ledger.none("readString", () -> sink = f.readString(COUNT));
            ledger.none("isValid", () -> sink = f.isValid(COUNT));
            ledger.none("isValid refused", () -> sink = f.isValid("-"));
            ledger.none("write", () -> {
                OUT.setLength(0);
                f.write(OUT, SECONDS);
            });
            ledger.none("write a String", () -> {
                OUT.setLength(0);
                f.write(OUT, COUNT);
            });
        }
    }
}
