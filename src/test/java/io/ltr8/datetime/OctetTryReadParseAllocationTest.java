package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a {@code tryRead…} of octets allocates: nothing where it refuses, as the {@code tryRead…} of the same text as a
 * {@code CharSequence} does, and where it reads, no more than that try read, but for {@code tryReadString}, whose
 * {@code String} is made of octets and not cut from a {@code String}: it allocates no more than {@code readString} of
 * the same octets and its {@code Optional}, which on a JDK of compact headers is more than a substring. Each is called
 * on a range of a larger array, and its text as a range of a larger {@code String}. Runs in {@code parseAllocation}, in
 * the interpreter.
 */
class OctetTryReadParseAllocationTest {

    private static final DateValue<Object> DATE = (year, month, day) -> Boolean.TRUE;
    private static final TimeValue<Object> TIME = (hour, minute, second, nano, offset, unknown) -> Boolean.TRUE;
    private static final DateTimeValue<Object> DATE_TIME = (year, month, day, hour, minute, second, nano, offset,
            unknown) -> Boolean.TRUE;
    private static final DurationValue<Object> DURATION = (seconds, nano) -> Boolean.TRUE;
    private static final PeriodValue<Object> PERIOD = months -> Boolean.TRUE;
    private static final EpochSecondsValue<Object> COUNT = seconds -> Boolean.TRUE;

    /** A text in a buffer, as a {@code String} and as octets, with the range of the text. */
    private record Input(String text, byte[] octets, int from, int to) {
        static Input of(String text) {
            String buffer = "<" + text + ">";
            return new Input(buffer, buffer.getBytes(StandardCharsets.US_ASCII), 1, buffer.length() - 1);
        }
    }

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    /** One try read of octets, held to what the try read of the text allocates, and refused to nothing. */
    private static void held(AllocationProbe.Ledger ledger, String entry, Input accepted, Input refused,
            Reading<?> octets, TextReading<?> text) {
        held(ledger, entry, accepted, refused, octets, text, () -> sink = text.read(accepted.text(), accepted.from(),
                accepted.to()));
    }

    /** As the other, a read of the accepted octets held to what {@code ceiling} allocates. */
    private static void held(AllocationProbe.Ledger ledger, String entry, Input accepted, Input refused,
            Reading<?> octets, TextReading<?> text, Runnable ceiling) {
        assertTrue(present(octets.read(accepted.octets(), accepted.from(), accepted.to())), entry);
        assertFalse(present(octets.read(refused.octets(), refused.from(), refused.to())), entry + " refused");
        ledger.atMost(entry + " byte[]", () -> sink = octets.read(accepted.octets(), accepted.from(), accepted.to()),
                ceiling);
        ledger.atMost(entry + " byte[] refused", () -> sink = octets.read(refused.octets(), refused.from(),
                refused.to()), () -> sink = text.read(refused.text(), refused.from(), refused.to()));
        ledger.none(entry + " byte[] refused", () -> sink = octets.read(refused.octets(), refused.from(),
                refused.to()));
    }

    private interface Reading<T> {
        T read(byte[] octets, int from, int to);
    }

    private interface TextReading<T> {
        T read(CharSequence text, int from, int to);
    }

    private static boolean present(Object answer) {
        return answer instanceof Optional<?> o ? o.isPresent() : answer instanceof OptionalLong o ? o.isPresent()
                : ((OptionalInt) answer).isPresent();
    }

    @Test
    void date() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DateFormat tryRead of octets");
        Input yes = Input.of("2026-01-31");
        Input no = Input.of("2025-02-30");
        for (DateFormat f : new DateFormat[] {DateFormat.STANDARD,
                DateFormat.builder().min(java.time.LocalDate.of(2026, 1, 1)).build()}) {
            held(ledger, "tryReadLocalDate", yes, no, f::tryReadLocalDate, f::tryReadLocalDate);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, DATE),
                    (t, a, b) -> f.tryReadValue(t, a, b, DATE));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }

    @Test
    void time() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("TimeFormat tryRead of octets");
        Input yes = Input.of("10:15:30.25+05:30");
        Input no = Input.of("10:15:61Z");
        Input past = Input.of("10:15:30.1234567890Z");
        for (TimeFormat f : new TimeFormat[] {TimeFormat.STANDARD, TimeFormat.builder().fractionDigits(3).build()}) {
            held(ledger, "tryReadOffsetTime", yes, no, f::tryReadOffsetTime, f::tryReadOffsetTime);
            held(ledger, "tryReadOffsetTime past its limit", yes, past, f::tryReadOffsetTime, f::tryReadOffsetTime);
            held(ledger, "tryReadLocalTime", yes, no, f::tryReadLocalTime, f::tryReadLocalTime);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, TIME),
                    (t, a, b) -> f.tryReadValue(t, a, b, TIME));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }

    @Test
    void dateTime() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DateTimeFormat tryRead of octets");
        Input yes = Input.of("2026-01-31T10:15:30.25+05:30");
        Input no = Input.of("2026-01-31T10:15:30");
        for (DateTimeFormat f : new DateTimeFormat[] {DateTimeFormat.STANDARD,
                DateTimeFormat.builder().fractionDigits(3).build()}) {
            held(ledger, "tryReadOffsetDateTime", yes, no, f::tryReadOffsetDateTime, f::tryReadOffsetDateTime);
            held(ledger, "tryReadInstant", yes, no, f::tryReadInstant, f::tryReadInstant);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, DATE_TIME),
                    (t, a, b) -> f.tryReadValue(t, a, b, DATE_TIME));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }

    @Test
    void duration() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("DurationFormat tryRead of octets");
        Input yes = Input.of("PT1H30M0.5S");
        Input no = Input.of("PT1H30M0.5");
        Input longer = Input.of("PT" + "0".repeat(70) + "1S");
        for (DurationFormat f : new DurationFormat[] {DurationFormat.STANDARD,
                DurationFormat.builder().maxLength(20).multipleOf(java.time.Duration.ofMillis(500)).build()}) {
            held(ledger, "tryReadDuration", yes, no, f::tryReadDuration, f::tryReadDuration);
            held(ledger, "tryReadDuration past its length", yes, longer, f::tryReadDuration, f::tryReadDuration);
            held(ledger, "tryReadLong", yes, no, f::tryReadLong, f::tryReadLong);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, DURATION),
                    (t, a, b) -> f.tryReadValue(t, a, b, DURATION));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }

    @Test
    void period() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("PeriodFormat tryRead of octets");
        Input yes = Input.of("P1Y6M");
        Input no = Input.of("P1Y6");
        for (PeriodFormat f : new PeriodFormat[] {PeriodFormat.STANDARD,
                PeriodFormat.builder().maxLength(20).multipleOf(java.time.Period.ofMonths(3)).build()}) {
            held(ledger, "tryReadPeriod", yes, no, f::tryReadPeriod, f::tryReadPeriod);
            held(ledger, "tryReadInt", yes, no, f::tryReadInt, f::tryReadInt);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, PERIOD),
                    (t, a, b) -> f.tryReadValue(t, a, b, PERIOD));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }

    @Test
    void count() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("EpochSecondsFormat tryRead of octets");
        Input yes = Input.of("1659578233");
        Input no = Input.of("1659578233.5");
        Input outside = Input.of("999999999999");
        for (EpochSecondsFormat f : new EpochSecondsFormat[] {EpochSecondsFormat.STANDARD,
                EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(15).min(0).build()}) {
            held(ledger, "tryReadLong", yes, no, f::tryReadLong, f::tryReadLong);
            held(ledger, "tryReadLong outside its bounds", yes, outside, f::tryReadLong, f::tryReadLong);
            held(ledger, "tryReadInstant", yes, no, f::tryReadInstant, f::tryReadInstant);
            held(ledger, "tryReadValue", yes, no, (t, a, b) -> f.tryReadValue(t, a, b, COUNT),
                    (t, a, b) -> f.tryReadValue(t, a, b, COUNT));
            held(ledger, "tryReadString", yes, no, f::tryReadString, f::tryReadString,
                    () -> sink = Optional.of(f.readString(yes.octets(), yes.from(), yes.to())));
        }
    }
}
