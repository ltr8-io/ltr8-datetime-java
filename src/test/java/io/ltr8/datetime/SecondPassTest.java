package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * What a refusal is handed, and the reads and writes the second pass adds: a read's refusal is handed the very sequence
 * the read was given, the same reference, with the range; a write of a text hands the caller's text, the same
 * reference; a length refusal hands the count before the bound, and a write's no text; a write by parts is checked in
 * one order; and the reads of a primitive, the time of day at UTC, and an instant at the format's zero offset.
 */
class SecondPassTest {

    /** A refusal that answers, as an exception, the first argument it is handed, and the method it was. */
    private static final class Got extends RuntimeException {
        final Object first;
        final Object[] arguments;

        Got(Method method, Object[] arguments) {
            super(method.getName(), null, false, false);
            this.first = arguments[0];
            this.arguments = arguments;
        }
    }

    private static <T> T got(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, arguments) -> new Got(method, arguments)));
    }

    private static Got refused(Executable read) {
        return assertThrows(Got.class, read);
    }

    /** Each read of a text is refused handing its refusal that text, the same reference, and the range. */
    private static void handsTheSequence(String method, List<String> texts, Reader read) {
        for (String text : texts) {
            for (CharSequence given : List.of(text, new StringBuilder(text), CharBuffer.wrap(text))) {
                Got whole = refused(() -> read.read(given, -1, -1));
                assertSame(given, whole.first, method + " " + text);
                CharSequence buffer = given instanceof String ? "[" + text + "]" : new StringBuilder("[" + text + "]");
                Got ranged = refused(() -> read.read(buffer, 1, 1 + text.length()));
                assertSame(buffer, ranged.first, method + " " + text);
                assertEquals(1, ranged.arguments[1], method + " " + text);
                assertEquals(1 + text.length(), ranged.arguments[2], method + " " + text);
            }
        }
    }

    private interface Reader {
        Object read(CharSequence text, int from, int to);
    }

    private static Object whole(CharSequence text, int from, int to, Reader whole, Reader ranged) {
        return from < 0 ? whole.read(text, 0, 0) : ranged.read(text, from, to);
    }

    @Test
    void aReadsRefusalIsHandedTheVerySequenceItWasGiven() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).readRefusal(got(DateFormat.ReadRefusal.class))
                .build();
        handsTheSequence("date", List.of("x", "1999-12-31"), (t, f, e) -> whole(t, f, e,
                (w, a, b) -> date.readLocalDate(w), date::readLocalDate));
        TimeFormat time = TimeFormat.builder().fractionDigits(0).min(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC))
                .readRefusal(got(TimeFormat.ReadRefusal.class)).build();
        handsTheSequence("time", List.of("x", "10:00:00.5Z", "08:00:00Z", "10:00:00.1234567890Z"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> time.readOffsetTime(w), time::readOffsetTime));
        handsTheSequence("local time", List.of("x", "08:00:00Z"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> time.readLocalTime(w), time::readLocalTime));
        DateTimeFormat dateTime = DateTimeFormat.builder().fractionDigits(0).readRefusal(got(
                DateTimeFormat.ReadRefusal.class)).min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC))
                .build();
        handsTheSequence("date-time", List.of("x", "2026-01-01T00:00:00.5Z", "1999-01-01T00:00:00Z"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> dateTime.readOffsetDateTime(w), dateTime::readOffsetDateTime));
        handsTheSequence("instant", List.of("x", "1999-01-01T00:00:00Z"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> dateTime.readInstant(w), dateTime::readInstant));
        DurationFormat duration = DurationFormat.builder().maxLength(10).fractionDigits(0)
                .multipleOf(Duration.ofMinutes(1)).readRefusal(got(DurationFormat.ReadRefusal.class)).build();
        handsTheSequence("duration", List.of("x", "PT1.5S", "PT1S", "PT0000000001H", "PT9223372037S"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> duration.readDuration(w), duration::readDuration));
        handsTheSequence("nanoseconds", List.of("x", "PT1S"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> duration.readLong(w), duration::readLong));
        PeriodFormat period = PeriodFormat.builder().minLength(3).min(Period.ZERO)
                .readRefusal(got(PeriodFormat.ReadRefusal.class)).build();
        handsTheSequence("period", List.of("P1D", "P1", "-P1M", "P178956971Y"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> period.readPeriod(w), period::readPeriod));
        handsTheSequence("months", List.of("P1D", "-P1M"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> period.readInt(w), period::readInt));
        EpochSecondsFormat count = EpochSecondsFormat.builder().minLength(2).maxDigits(3).min(0)
                .readRefusal(got(EpochSecondsFormat.ReadRefusal.class)).build();
        handsTheSequence("count", List.of("x1", "7", "-10", "1000"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> count.readLong(w), count::readLong));
        handsTheSequence("count's instant", List.of("x1", "1000"),
                (t, f, e) -> whole(t, f, e, (w, a, b) -> count.readInstant(w), count::readInstant));
    }

    /** A read of octets hands a view of the same array, its characters the octets, made only where it is refused. */
    @Test
    void aReadOfOctetsHandsAViewOfTheArray() {
        byte[] octets = "[1999-12-31]".getBytes(StandardCharsets.US_ASCII);
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).readRefusal(got(DateFormat.ReadRefusal.class))
                .build();
        Got got = refused(() -> date.readLocalDate(octets, 1, 11));
        CharSequence view = (CharSequence) got.first;
        assertEquals(octets.length, view.length());
        assertEquals("[1999-12-31]", view.toString());
        octets[1] = '0';
        assertEquals('0', view.charAt(1), "the view is of the same array, not a copy");
    }

    /** A write of a text is refused handing its refusal the caller's text, the same reference. */
    @Test
    void aWriteOfATextHandsTheCallersText() {
        List<Executable> writes = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        StringBuilder sink = new StringBuilder();
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1))
                .writeRefusal(got(DateFormat.WriteRefusal.class)).build();
        TimeFormat time = TimeFormat.builder().fractionDigits(0).writeRefusal(got(TimeFormat.WriteRefusal.class))
                .build();
        DateTimeFormat dateTime = DateTimeFormat.builder().fractionDigits(0)
                .writeRefusal(got(DateTimeFormat.WriteRefusal.class)).build();
        DurationFormat duration = DurationFormat.builder().maxLength(8).writeRefusal(got(DurationFormat.WriteRefusal.class))
                .build();
        PeriodFormat period = PeriodFormat.builder().min(Period.ZERO).writeRefusal(got(PeriodFormat.WriteRefusal.class))
                .build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().maxDigits(3)
                .writeRefusal(got(EpochSecondsFormat.WriteRefusal.class)).build();
        for (String text : List.of("x", "1999-12-31")) {
            texts.add(text);
            writes.add(() -> date.write(sink, text));
        }
        for (String text : List.of("x", "10:00:00.5Z", "10:00:00.1234567890Z")) {
            texts.add(text);
            writes.add(() -> time.write(sink, text));
        }
        for (String text : List.of("x", "2026-01-01T00:00:00.5Z")) {
            texts.add(text);
            writes.add(() -> dateTime.write(sink, text));
        }
        DurationFormat unbounded = DurationFormat.builder().writeRefusal(got(DurationFormat.WriteRefusal.class)).build();
        for (String text : List.of("x", "PT9223372037S")) {
            texts.add(text);
            writes.add(() -> unbounded.write(sink, text));
        }
        for (String text : List.of("P1D", "-P1M")) {
            texts.add(text);
            writes.add(() -> period.write(sink, text));
        }
        for (String text : List.of("x", "1000")) {
            texts.add(text);
            writes.add(() -> count.write(sink, text));
        }
        for (int i = 0; i < writes.size(); i++) {
            assertSame(texts.get(i), refused(writes.get(i)).first, texts.get(i));
        }
        Got length = refused(() -> duration.write(sink, "PT1H30M00S"));
        assertEquals("length", length.getMessage());
        assertSame(duration, length.first, "a write's length is handed no text, but the format first");
        assertEquals("", sink.toString());
    }

    /** {@code isWritable} of a text is {@code isValid} of it, on every format. */
    @Test
    void aTextIsWritableWhereItIsValid() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build();
        TimeFormat time = TimeFormat.builder().fractionDigits(0).build();
        DateTimeFormat dateTime = DateTimeFormat.builder().fractionDigits(0).build();
        DurationFormat duration = DurationFormat.builder().maxLength(8).build();
        PeriodFormat period = PeriodFormat.builder().min(Period.ZERO).build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().maxDigits(3).build();
        for (String text : List.of("x", "", "2026-01-31", "1999-12-31", "10:00:00Z", "10:00:00.5Z",
                "2026-01-01T00:00:00Z", "2026-01-01T00:00:00.5Z", "PT1H", "PT1H30M00S", "P1Y", "-P1M", "100", "1000")) {
            assertEquals(date.isValid(text), date.isWritable(text), text);
            assertEquals(time.isValid(text), time.isWritable(text), text);
            assertEquals(dateTime.isValid(text), dateTime.isWritable(text), text);
            assertEquals(duration.isValid(text), duration.isWritable(text), text);
            assertEquals(period.isValid(text), period.isWritable(text), text);
            assertEquals(count.isValid(text), count.isWritable(text), text);
        }
        assertTrue(date.isWritable((CharSequence) "2026-01-31"));
        assertFalse(count.isWritable((CharSequence) "1000"));
        assertThrows(NullPointerException.class, () -> date.isWritable((CharSequence) null));
    }

    /** A length refusal is handed the count, in code points, before the bound: a range of octets counted as UTF-8. */
    @Test
    void aLengthRefusalIsHandedTheCountBeforeTheBound() {
        DurationFormat duration = DurationFormat.builder().maxLength(4).readRefusal(got(DurationFormat.ReadRefusal.class))
                .writeRefusal(got(DurationFormat.WriteRefusal.class)).build();
        Got read = refused(() -> duration.readDuration("PT10H"));
        assertEquals(List.of(DurationConstraintException.Constraint.MAX_LENGTH, 5L, 4L),
                List.of(read.arguments).subList(4, 7));
        String wide = "PT1\u00e9\u00e9";
        byte[] octets = wide.getBytes(StandardCharsets.UTF_8);
        Got ofOctets = refused(() -> duration.readDuration(octets, 0, octets.length));
        assertEquals(5L, ofOctets.arguments[5]);
        assertEquals(7, ((CharSequence) ofOctets.first).length());
        String astral = "PT\uD83D\uDE001H";
        Got ofText = refused(() -> duration.readDuration(astral));
        assertEquals(5L, ofText.arguments[5]);
        Got written = refused(() -> duration.write(new StringBuilder(), Duration.ofHours(10)));
        assertEquals(List.of(duration, DurationConstraintException.Constraint.MAX_LENGTH, 5L, 4L),
                List.of(written.arguments), "a write's length is handed the count of the text it would make, no text");
        Got writtenText = refused(() -> duration.write(new StringBuilder(), "PT\uD83D\uDE001H"));
        assertEquals(List.of(duration, DurationConstraintException.Constraint.MAX_LENGTH, 5L, 4L),
                List.of(writtenText.arguments));
        PeriodFormat period = PeriodFormat.builder().minLength(4).readRefusal(got(PeriodFormat.ReadRefusal.class))
                .build();
        assertEquals(3L, refused(() -> period.readPeriod("P1Y")).arguments[5]);
        EpochSecondsFormat count = EpochSecondsFormat.builder().minLength(3)
                .readRefusal(got(EpochSecondsFormat.ReadRefusal.class)).build();
        assertEquals(List.of(2L, 3L), List.of(refused(() -> count.readLong("-1")).arguments).subList(5, 7));
    }

    /**
     * Every format's {@code length}, of a read of a text, of a read of octets and of a write of a text, counts code
     * points: two characters outside the Basic Multilingual Plane, four UTF-16 units and eight octets, count 2.
     */
    @Test
    void everyLengthIsCountedInCodePoints() {
        String text = "\uD83D\uDE00\uD83D\uDE00";
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        StringBuilder sink = new StringBuilder();
        DurationFormat duration = DurationFormat.builder().minLength(3)
                .readRefusal(got(DurationFormat.ReadRefusal.class)).writeRefusal(got(DurationFormat.WriteRefusal.class))
                .build();
        PeriodFormat period = PeriodFormat.builder().minLength(3).readRefusal(got(PeriodFormat.ReadRefusal.class))
                .writeRefusal(got(PeriodFormat.WriteRefusal.class)).build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().minLength(3)
                .readRefusal(got(EpochSecondsFormat.ReadRefusal.class))
                .writeRefusal(got(EpochSecondsFormat.WriteRefusal.class)).build();
        List<Executable> reads = List.of(() -> duration.readDuration(text), () -> duration.readDuration(octets, 0, 8),
                () -> period.readPeriod(text), () -> period.readPeriod(octets, 0, 8), () -> count.readLong(text),
                () -> count.readLong(octets, 0, 8));
        for (Executable read : reads) {
            Got got = refused(read);
            assertEquals("length", got.getMessage());
            assertEquals(List.of(2L, 3L), List.of(got.arguments).subList(5, 7));
        }
        List<Executable> writes = List.of(() -> duration.write(sink, text), () -> period.write(sink, text),
                () -> count.write(sink, text));
        for (Executable write : writes) {
            Got got = refused(write);
            assertEquals("length", got.getMessage());
            assertEquals(List.of(2L, 3L), List.of(got.arguments).subList(2, 4));
        }
    }

    /**
     * A write of a duration under {@code minLength}, of a value, of nanoseconds and by parts, is handed
     * {@code minLength} as its bound, and one over {@code maxLength} is handed {@code maxLength}.
     */
    @Test
    void aDurationWritesLengthIsHandedTheBoundItBroke() {
        StringBuilder sink = new StringBuilder();
        DurationFormat longer = DurationFormat.builder().minLength(6)
                .writeRefusal(got(DurationFormat.WriteRefusal.class)).build();
        List<Object> under = List.of(longer, DurationConstraintException.Constraint.MIN_LENGTH, 4L, 6L);
        assertEquals(under, List.of(refused(() -> longer.write(sink, Duration.ofHours(1))).arguments));
        assertEquals(under, List.of(refused(() -> longer.write(sink, 3_600_000_000_000L)).arguments));
        assertEquals(under, List.of(refused(() -> longer.write(sink, 3600, 0)).arguments));
        assertEquals(under, List.of(refused(() -> longer.write(new byte[32], 0, 3600, 0)).arguments));
        DurationFormat shorter = DurationFormat.builder().maxLength(3)
                .writeRefusal(got(DurationFormat.WriteRefusal.class)).build();
        List<Object> over = List.of(shorter, DurationConstraintException.Constraint.MAX_LENGTH, 4L, 3L);
        assertEquals(over, List.of(refused(() -> shorter.write(sink, Duration.ofHours(1))).arguments));
        assertEquals(over, List.of(refused(() -> shorter.write(sink, 3_600_000_000_000L)).arguments));
        assertEquals(over, List.of(refused(() -> shorter.write(sink, 3600, 0)).arguments));
        assertEquals("", sink.toString());
    }

    /**
     * A write by parts is checked in one order: a part no value has is the caller's error; then a value the form
     * cannot spell goes to {@code unwritable}; then the options, in judging order.
     */
    @Test
    void aWriteByPartsChecksInOneOrder() {
        StringBuilder sink = new StringBuilder();
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).writeRefusal(got(DateFormat.WriteRefusal.class))
                .build();
        assertEquals("month 13 is outside 1 to 12", assertThrows(IllegalArgumentException.class,
                () -> date.write(sink, 10_000, 13, 40)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> date.write(sink, -1, 2, 30));
        assertThrows(IllegalArgumentException.class, () -> date.write(new byte[16], 0, 10_000, 13, 40));
        assertEquals("unwritable", refused(() -> date.write(sink, 10_000, 1, 1)).getMessage());
        assertEquals("bound", refused(() -> date.write(sink, 1999, 1, 1)).getMessage());
        assertFalse(date.isWritable(10_000, 13, 40));
        TimeFormat time = TimeFormat.builder().fractionDigits(0).writeRefusal(got(TimeFormat.WriteRefusal.class))
                .build();
        assertThrows(IllegalArgumentException.class, () -> time.write(sink, 24, 0, 0, 0, 1, false));
        assertThrows(IllegalArgumentException.class, () -> time.write(sink, 10, 0, 0, 0, 1, true));
        assertEquals("unwritable", refused(() -> time.write(sink, 10, 0, 0, 5, 1, false)).getMessage());
        assertEquals("fractionDigits", refused(() -> time.write(sink, 10, 0, 0, 5, 60, false)).getMessage());
        DateTimeFormat dateTime = DateTimeFormat.builder().fractionDigits(0)
                .writeRefusal(got(DateTimeFormat.WriteRefusal.class)).build();
        assertThrows(IllegalArgumentException.class, () -> dateTime.write(sink, 10_000, 13, 1, 0, 0, 0, 0, 1, false));
        assertThrows(IllegalArgumentException.class, () -> dateTime.write(sink, 10_000, 1, 1, 0, 0, 0, 0, 60, true));
        assertEquals("unwritable", refused(() -> dateTime.write(sink, 10_000, 1, 1, 0, 0, 0, 5, 1, false))
                .getMessage());
        assertEquals(DateTimeTextException.Reason.YEAR, refused(() -> dateTime.write(sink, 10_000, 1, 1, 0, 0, 0, 5, 1,
                false)).arguments[1]);
        assertEquals("fractionDigits", refused(() -> dateTime.write(sink, 2026, 1, 1, 0, 0, 0, 5, 60, false))
                .getMessage());
        DurationFormat duration = DurationFormat.builder().maxLength(3).writeRefusal(got(DurationFormat.WriteRefusal.class))
                .build();
        assertThrows(IllegalArgumentException.class, () -> duration.write(sink, Long.MIN_VALUE, -1));
        assertEquals("unwritable", refused(() -> duration.write(sink, Long.MIN_VALUE, 0)).getMessage());
        assertEquals("length", refused(() -> duration.write(sink, 3_600, 0)).getMessage());
        assertEquals("", sink.toString());
    }

    @Test
    void aDurationIsReadAndWrittenAsALongOfNanoseconds() {
        assertEquals(-1_500_000_000L, DurationFormat.STANDARD.readLong("-PT1.5S"));
        assertEquals(Long.MAX_VALUE, DurationFormat.STANDARD.readLong("PT9223372036.854775807S"));
        assertEquals(-Long.MAX_VALUE, DurationFormat.STANDARD.readLong("-PT9223372036.854775807S"));
        assertEquals(3_600_000_000_000L, DurationFormat.STANDARD.readLong("[PT1H]", 1, 5));
        assertEquals(3_600_000_000_000L, DurationFormat.STANDARD.readLong("[PT1H]".getBytes(StandardCharsets.US_ASCII),
                1, 5));
        assertEquals(OptionalLong.of(1L), DurationFormat.STANDARD.tryReadLong("PT0.000000001S"));
        assertEquals(OptionalLong.empty(), DurationFormat.STANDARD.tryReadLong("P1M"));
        assertEquals(OptionalLong.empty(), DurationFormat.builder().multipleOf(Duration.ofMinutes(1)).build()
                .tryReadLong("[PT1S]", 1, 5));
        assertEquals(SpanLimitException.Limit.MAGNITUDE, assertThrows(SpanLimitException.class,
                () -> DurationFormat.STANDARD.readLong("PT9223372036.854775808S")).limit());
        for (long nanos : List.of(0L, 1L, -1L, 1_500_000_000L, -1_500_000_000L, Long.MAX_VALUE, -Long.MAX_VALUE,
                86_400_000_000_000L)) {
            String text = written(s -> DurationFormat.STANDARD.write(s, nanos));
            assertEquals(written(s -> DurationFormat.STANDARD.write(s, Duration.ofNanos(nanos))), text);
            assertEquals(nanos, DurationFormat.STANDARD.readLong(text));
            assertTrue(DurationFormat.STANDARD.isWritable(nanos));
        }
        assertFalse(DurationFormat.STANDARD.isWritable(Long.MIN_VALUE));
        assertEquals(SpanTextException.Reason.MAGNITUDE, assertThrows(SpanTextException.class,
                () -> DurationFormat.STANDARD.write(new StringBuilder(), Long.MIN_VALUE)).reason());
        assertFalse(DurationFormat.builder().multipleOf(Duration.ofSeconds(1)).build().isWritable(1L));
    }

    @Test
    void aPeriodIsReadAsAnIntOfMonths() {
        assertEquals(-18, PeriodFormat.STANDARD.readInt("-P1Y6M"));
        assertEquals(Integer.MAX_VALUE, PeriodFormat.STANDARD.readInt("P" + Integer.MAX_VALUE + "M"));
        assertEquals(Integer.MIN_VALUE, PeriodFormat.STANDARD.readInt("-P" + Integer.MIN_VALUE / -1L + "M"));
        assertEquals(12, PeriodFormat.STANDARD.readInt("[P1Y]", 1, 4));
        assertEquals(12, PeriodFormat.STANDARD.readInt("[P1Y]".getBytes(StandardCharsets.US_ASCII), 1, 4));
        assertEquals(OptionalInt.of(0), PeriodFormat.STANDARD.tryReadInt("P0D".substring(0, 2) + "M"));
        assertEquals(OptionalInt.empty(), PeriodFormat.STANDARD.tryReadInt("P1D"));
        assertEquals(OptionalInt.empty(), PeriodFormat.builder().min(Period.ZERO).build().tryReadInt("[-P1M]", 1, 5));
        for (int months : List.of(0, 1, -1, 18, Integer.MAX_VALUE, Integer.MIN_VALUE)) {
            String text = written(s -> PeriodFormat.STANDARD.write(s, months));
            assertEquals(months, PeriodFormat.STANDARD.readInt(text));
            assertEquals(Periods.of(months), PeriodFormat.STANDARD.readPeriod(text));
        }
    }

    /**
     * A time of day at UTC: read from a text at any offset to ±23:59, so that two texts of one time read equal, and
     * written at an offset of zero under the format's zero offset.
     */
    @Test
    void aLocalTimeIsTheTimeOfDayAtUtc() {
        assertEquals(LocalTime.of(4, 45, 30), TimeFormat.STANDARD.readLocalTime("10:15:30+05:30"));
        assertEquals(TimeFormat.STANDARD.readLocalTime("04:45:30Z"), TimeFormat.STANDARD.readLocalTime("10:15:30+05:30"));
        assertEquals(LocalTime.of(23, 0), TimeFormat.STANDARD.readLocalTime("01:00:00+02:00"));
        assertEquals(LocalTime.of(1, 30), TimeFormat.STANDARD.readLocalTime("21:30:00+20:00"));
        assertEquals(LocalTime.of(0, 0), TimeFormat.STANDARD.readLocalTime("23:59:00-00:01"));
        assertEquals(LocalTime.of(12, 0, 0, 500_000_000), TimeFormat.STANDARD.readLocalTime("[12:00:00.5Z]", 1, 12));
        assertEquals(LocalTime.of(12, 0), TimeFormat.STANDARD.readLocalTime("[12:00:00Z]"
                .getBytes(StandardCharsets.US_ASCII), 1, 10));
        assertEquals(Optional.of(LocalTime.NOON), TimeFormat.STANDARD.tryReadLocalTime("12:00:00Z"));
        assertEquals(Optional.empty(), TimeFormat.STANDARD.tryReadLocalTime("[24:00:00Z]", 1, 10));
        assertEquals(TimeFormat.STANDARD.readOffsetTime("10:15:30+05:30").withOffsetSameInstant(ZoneOffset.UTC)
                .toLocalTime(), TimeFormat.STANDARD.readLocalTime("10:15:30+05:30"));
        TimeFormat known = TimeFormat.builder().zeroOffset(ZeroOffset.KNOWN).build();
        TimeFormat rfc3339 = TimeFormat.builder().zReading(ZReading.RFC_3339).build();
        TimeFormat rfc3339Known = TimeFormat.builder().zReading(ZReading.RFC_3339).zeroOffset(ZeroOffset.KNOWN).build();
        LocalTime time = LocalTime.of(10, 15, 30, 250_000_000);
        assertEquals("10:15:30.25Z", written(s -> TimeFormat.STANDARD.write(s, time)));
        assertEquals("10:15:30.25+00:00", written(s -> known.write(s, time)));
        assertEquals("10:15:30.25-00:00", written(s -> rfc3339.write(s, time)));
        assertEquals("10:15:30.25Z", written(s -> rfc3339Known.write(s, time)));
        for (TimeFormat each : List.of(TimeFormat.STANDARD, known, rfc3339, rfc3339Known)) {
            assertEquals(time, each.readLocalTime(written(s -> each.write(s, time))));
        }
        TimeFormat morning = TimeFormat.builder().max(OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC)).build();
        assertTrue(morning.isWritable(LocalTime.of(11, 0)));
        assertFalse(morning.isWritable(LocalTime.of(13, 0)));
        assertEquals(TimeConstraintException.Constraint.MAX, assertThrows(TimeConstraintException.class,
                () -> morning.write(new StringBuilder(), LocalTime.of(13, 0))).constraint());
        assertEquals(TimeConstraintException.Constraint.MAX, assertThrows(TimeConstraintException.class,
                () -> morning.readLocalTime("14:00:00+01:00")).constraint());
    }

    private static String written(Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder();
        write.accept(sink);
        return sink.toString();
    }
}
