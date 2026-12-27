package io.ltr8.datetime.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.datetime.DateConstraintException;
import io.ltr8.datetime.DateFormat;
import io.ltr8.datetime.DateTimeFormat;
import io.ltr8.datetime.DateTimeSyntaxException;
import io.ltr8.datetime.DateTimeTextException;
import io.ltr8.datetime.EpochSecondsTextException;
import io.ltr8.datetime.DateValue;
import io.ltr8.datetime.DurationConstraintException;
import io.ltr8.datetime.DurationFormat;
import io.ltr8.datetime.EpochSecondsConstraintException;
import io.ltr8.datetime.EpochSecondsFormat;
import io.ltr8.datetime.PeriodFormat;
import io.ltr8.datetime.SpanTextException;
import io.ltr8.datetime.TimeFormat;
import io.ltr8.datetime.TimeValue;
import io.ltr8.datetime.ZReading;
import io.ltr8.datetime.ZeroOffset;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's temporal records hold them, made into one configured
 * format, and a field's Java type bound to method handles on it, {@code (CharSequence)T} and
 * {@code (StringBuilder,T)void}, by their shape and with no table or name: the one public method of the shape
 * {@code (CharSequence)T}, checks and try reads left out, is the read, and the one of the shape
 * {@code (StringBuilder,T)void} the write. A type of the caller's own is read through {@code readValue} with its value
 * function inserted when the tie is made, and written through the write of its parts, the record's components, in
 * order. No part of it is the library's; the records copy the shape of TSON's {@code DateType}, {@code TimeType},
 * {@code DateTimeType}, {@code DurationType} and {@code PeriodType}, and nothing of TSON is used. TSON has no type of a
 * count of seconds; {@code EpochSecondsType} is this test's, of the same shape.
 */
class TsonTieTest {

    // The facets, as TSON's records hold them, but for its type chain.

    record DateType(Optional<LocalDate> min, Optional<LocalDate> exclusiveMin, Optional<LocalDate> max,
            Optional<LocalDate> exclusiveMax) {
    }

    record TimeType(Optional<OffsetTime> min, Optional<OffsetTime> exclusiveMin, Optional<OffsetTime> max,
            Optional<OffsetTime> exclusiveMax, Optional<Long> fractionDigits) {
    }

    record DateTimeType(Optional<OffsetDateTime> min, Optional<OffsetDateTime> exclusiveMin,
            Optional<OffsetDateTime> max, Optional<OffsetDateTime> exclusiveMax, Optional<Long> fractionDigits) {
    }

    record DurationType(Optional<Duration> min, Optional<Duration> exclusiveMin, Optional<Duration> max,
            Optional<Duration> exclusiveMax, Optional<Long> fractionDigits, Optional<Duration> multipleOf) {
    }

    record PeriodType(Optional<Period> min, Optional<Period> exclusiveMin, Optional<Period> max,
            Optional<Period> exclusiveMax, Optional<Period> multipleOf) {
    }

    record EpochSecondsType(Optional<Long> min, Optional<Long> exclusiveMin, Optional<Long> max,
            Optional<Long> exclusiveMax) {
    }

    // The facets made into one configured format.

    static DateFormat configure(DateType facets) {
        return configure(facets, DateFormat.WriteRefusal.throwing());
    }

    /** The facets and a write refusal of the caller's own, which words what TSON would say of a value refused. */
    static DateFormat configure(DateType facets, DateFormat.WriteRefusal refusal) {
        DateFormat.Builder builder = DateFormat.builder().writeRefusal(refusal);
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        return builder.build();
    }

    /**
     * TSON reads {@code Z} as RFC 3339 does, a known offset of zero, and writes a zero offset {@code Z}, which under
     * that reading is {@link ZeroOffset#KNOWN}: the builder says so once, and every write follows it.
     */
    static TimeFormat configure(TimeType facets) {
        TimeFormat.Builder builder = TimeFormat.builder().zReading(ZReading.RFC_3339).zeroOffset(ZeroOffset.KNOWN);
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.fractionDigits().ifPresent(digits -> builder.fractionDigits(Math.toIntExact(digits)));
        return builder.build();
    }

    static DateTimeFormat configure(DateTimeType facets) {
        DateTimeFormat.Builder builder = DateTimeFormat.builder().zReading(ZReading.RFC_3339)
                .zeroOffset(ZeroOffset.KNOWN);
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.fractionDigits().ifPresent(digits -> builder.fractionDigits(Math.toIntExact(digits)));
        return builder.build();
    }

    static DurationFormat configure(DurationType facets) {
        DurationFormat.Builder builder = DurationFormat.builder();
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.fractionDigits().ifPresent(digits -> builder.fractionDigits(Math.toIntExact(digits)));
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static PeriodFormat configure(PeriodType facets) {
        PeriodFormat.Builder builder = PeriodFormat.builder();
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static EpochSecondsFormat configure(EpochSecondsType facets) {
        EpochSecondsFormat.Builder builder = EpochSecondsFormat.builder();
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        return builder.build();
    }

    // The tie: a Java type to its read and its write, each a method handle bound to the format.

    record Tie(MethodHandle read, MethodHandle write) {
    }

    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    /**
     * Whether {@code method} is a check or a try read, which a tie leaves out of the shapes it binds: {@code isValid},
     * {@code isWritable} and {@code tryRead…} are told apart from a read and a write by name.
     */
    private static boolean leftOut(Method method) {
        String name = method.getName();
        return name.startsWith("tryRead") || name.equals("isValid") || name.equals("isWritable");
    }

    /**
     * The public methods of {@code of} of the shape {@code returns(parameters)}, an instance method's, but those
     * {@link #leftOut}: a tie finds a read and a write by its signature, and not by its name.
     */
    static List<Method> ofShape(Class<?> of, Class<?> returns, Class<?>... parameters) {
        List<Method> found = new ArrayList<>();
        for (Method method : of.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) && !leftOut(method) && method.getReturnType() == returns
                    && Arrays.equals(method.getParameterTypes(), parameters)) {
                found.add(method);
            }
        }
        return found;
    }

    /** The one method of {@code of} of the shape, or {@link NoSuchMethodException} where it has none. */
    private static Method theOne(Class<?> of, Class<?> returns, Class<?>... parameters) throws NoSuchMethodException {
        List<Method> found = ofShape(of, returns, parameters);
        if (found.isEmpty()) {
            throw new NoSuchMethodException(of.getSimpleName() + " has no " + returns.getSimpleName()
                    + Arrays.toString(parameters));
        }
        assertEquals(1, found.size(), () -> of.getSimpleName() + " has more than one of a shape: " + found);
        return found.get(0);
    }

    /**
     * The read and the write of {@code type} on {@code format}, found by their shape alone, {@code (CharSequence)T}
     * and {@code (StringBuilder, T)void}, and nothing inserted: a time's and a date-time's zero offset is the
     * format's. A type the format does not read is refused here, at configuration, and not at a read.
     */
    static Tie tie(Object format, Class<?> type) throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        MethodHandle read = PUBLIC.unreflect(theOne(of, type, CharSequence.class)).bindTo(format);
        MethodHandle write = PUBLIC.unreflect(theOne(of, void.class, StringBuilder.class, type)).bindTo(format);
        return new Tie(read, write);
    }

    /**
     * The read and the write of a record of the caller's own: {@code readValue} of the format's value function that
     * {@code value} is, inserted here, and the write of the record's components, in order, as the value function is
     * handed them.
     */
    static Tie tieRecord(Object format, Class<? extends Record> type, Object value, MethodHandles.Lookup lookup)
            throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        Method readValue = null;
        for (Method method : of.getMethods()) {
            if (method.getName().equals("readValue") && method.getParameterCount() == 2
                    && method.getParameterTypes()[0] == CharSequence.class
                    && method.getParameterTypes()[1].isInstance(value)) {
                readValue = method;
            }
        }
        if (readValue == null) {
            throw new NoSuchMethodException("no readValue of " + of.getSimpleName() + " takes " + value);
        }
        MethodHandle read = MethodHandles.insertArguments(PUBLIC.unreflect(readValue).bindTo(format), 1, value)
                .asType(methodType(type, CharSequence.class));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length + 1];
        parts[0] = StringBuilder.class;
        MethodHandle[] accessors = new MethodHandle[components.length];
        int[] reorder = new int[components.length + 1];
        for (int i = 0; i < components.length; i++) {
            parts[i + 1] = components[i].getType();
            accessors[i] = lookup.unreflect(components[i].getAccessor());
            reorder[i + 1] = 1;
        }
        MethodHandle byParts = PUBLIC.findVirtual(of, "write", methodType(void.class, parts)).bindTo(format);
        MethodHandle write = MethodHandles.permuteArguments(MethodHandles.filterArguments(byParts, 1, accessors),
                methodType(void.class, StringBuilder.class, type), reorder);
        return new Tie(read, write);
    }

    // The tie in use.

    private static final DateType ANY_DATE = new DateType(Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty());

    @Test
    void eachHandleIsOfTheExactTypeAndALongIsNotBoxed() throws ReflectiveOperationException {
        Object[][] ties = {{LocalDate.class, configure(ANY_DATE)},
            {OffsetTime.class, configure(new TimeType(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.of(3L)))},
            {OffsetDateTime.class, configure(new DateTimeType(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty()))},
            {Duration.class, configure(new DurationType(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty()))},
            {Period.class, configure(new PeriodType(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty()))},
            {long.class, EpochSecondsFormat.STANDARD}, {Instant.class, EpochSecondsFormat.STANDARD},
            {String.class, configure(ANY_DATE)}, {String.class, EpochSecondsFormat.STANDARD}};
        for (Object[] each : ties) {
            Class<?> type = (Class<?>) each[0];
            Tie tie = tie(each[1], type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
        }
        assertThrows(NoSuchMethodException.class, () -> tie(configure(ANY_DATE), OffsetTime.class),
                "a type the format does not read is refused at configuration");
        assertThrows(NoSuchMethodException.class, () -> tie(EpochSecondsFormat.STANDARD, int.class));
    }

    /**
     * Each format has, of each host type, exactly one read of the shape {@code (CharSequence)T} and one write of the
     * shape {@code (StringBuilder, T)void}, checks and try reads left out, so that a tie by shape finds one of each.
     * What is left out is counted: one {@code tryRead…(CharSequence)} beside each read, answering an {@code Optional},
     * an {@code OptionalLong} or an {@code OptionalInt}, so that no read is hidden by a name that begins
     * {@code tryRead}.
     */
    @Test
    void eachHostTypeHasExactlyOneReadAndOneWriteByShape() {
        for (Class<?> of : List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class, DurationFormat.class,
                PeriodFormat.class, EpochSecondsFormat.class)) {
            Map<Class<?>, Integer> reads = new HashMap<>();
            Map<Class<?>, Integer> writes = new HashMap<>();
            int tries = 0;
            for (Method method : of.getMethods()) {
                if (Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                if (method.getName().startsWith("tryRead") && Arrays.equals(parameters,
                        new Class<?>[] {CharSequence.class})) {
                    tries++;
                    assertTrue(List.of(Optional.class, OptionalLong.class, OptionalInt.class)
                            .contains(method.getReturnType()), method.toString());
                }
                if (leftOut(method)) {
                    continue;
                }
                if (Arrays.equals(parameters, new Class<?>[] {CharSequence.class})) {
                    reads.merge(method.getReturnType(), 1, Integer::sum);
                }
                if (parameters.length == 2 && parameters[0] == StringBuilder.class
                        && method.getReturnType() == void.class) {
                    writes.merge(parameters[1], 1, Integer::sum);
                }
            }
            for (Map.Entry<Class<?>, Integer> read : reads.entrySet()) {
                assertEquals(1, read.getValue(), of.getSimpleName() + " reads " + read.getKey());
                assertEquals(1, writes.getOrDefault(read.getKey(), 0), of.getSimpleName() + " writes " + read.getKey());
            }
            assertEquals(reads.keySet(), writes.keySet(), of.getSimpleName());
            assertEquals(reads.size(), tries, of.getSimpleName() + ": a tryRead of a text beside each read");
        }
    }

    @Test
    void aDateFieldReadsAndWritesALocalDate() throws Throwable {
        DateType facets = new DateType(Optional.of(LocalDate.of(2000, 1, 1)), Optional.empty(), Optional.empty(),
                Optional.of(LocalDate.of(2100, 1, 1)));
        Tie tie = tie(configure(facets), LocalDate.class);
        LocalDate read = (LocalDate) tie.read().invokeExact((CharSequence) "2026-01-31");
        assertEquals(LocalDate.of(2026, 1, 31), read);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, read);
        assertEquals("2026-01-31", sink.toString());
        DateConstraintException refused = assertThrows(DateConstraintException.class, () -> {
            LocalDate unused = (LocalDate) tie.read().invokeExact((CharSequence) "1999-12-31");
        });
        assertEquals(DateConstraintException.Constraint.MIN, refused.constraint());
        StringBuilder untouched = new StringBuilder("x");
        assertThrows(DateConstraintException.class, () -> {
            tie.write().invokeExact(untouched, LocalDate.of(2100, 1, 1));
        });
        assertEquals("x", untouched.toString(), "a refused write appends nothing");
    }

    /**
     * TSON reads {@code Z} as a known zero and writes a zero offset {@code Z}: under RFC 3339 that is
     * {@link ZeroOffset#KNOWN}, the format's. A format of {@link ZeroOffset#UNKNOWN}, the default, writes
     * {@code -00:00} under that reading.
     */
    @Test
    void aTimeFieldReadsAndWritesAnOffsetTimeAndTheZeroOffsetIsTheFormats() throws Throwable {
        TimeFormat format = configure(new TimeType(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.of(3L)));
        Tie tie = tie(format, OffsetTime.class);
        OffsetTime read = (OffsetTime) tie.read().invokeExact((CharSequence) "10:15:30.250Z");
        assertEquals(OffsetTime.of(10, 15, 30, 250_000_000, ZoneOffset.UTC), read);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, read);
        assertEquals("10:15:30.25Z", sink.toString());
        StringBuilder unknown = new StringBuilder();
        tie(TimeFormat.builder().zReading(ZReading.RFC_3339).build(), OffsetTime.class).write().invokeExact(unknown,
                read);
        assertEquals("10:15:30.25-00:00", unknown.toString());
        assertThrows(io.ltr8.datetime.TimeConstraintException.class, () -> {
            OffsetTime unused = (OffsetTime) tie.read().invokeExact((CharSequence) "10:15:30.2501Z");
        });
    }

    @Test
    void theOtherFieldsReadAndWriteTheirTypes() throws Throwable {
        Tie dateTime = tie(configure(new DateTimeType(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty())), OffsetDateTime.class);
        OffsetDateTime instant = (OffsetDateTime) dateTime.read()
                .invokeExact((CharSequence) "2026-01-31T10:00:00+05:30");
        StringBuilder sink = new StringBuilder();
        dateTime.write().invokeExact(sink, instant);
        assertEquals("2026-01-31T10:00:00+05:30", sink.toString());

        DurationType quarters = new DurationType(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.of(Duration.ofMinutes(15)));
        Tie duration = tie(configure(quarters), Duration.class);
        Duration span = (Duration) duration.read().invokeExact((CharSequence) "P1DT45M");
        sink.setLength(0);
        duration.write().invokeExact(sink, span);
        assertEquals("PT24H45M", sink.toString());
        assertThrows(DurationConstraintException.class, () -> {
            duration.write().invokeExact(new StringBuilder(), Duration.ofMinutes(10));
        });

        Tie period = tie(configure(new PeriodType(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty())), Period.class);
        Period months = (Period) period.read().invokeExact((CharSequence) "P18M");
        assertEquals(Period.of(1, 6, 0), months, "a period is read normalized");
        sink.setLength(0);
        period.write().invokeExact(sink, months);
        assertEquals("P1Y6M", sink.toString());
        assertThrows(SpanTextException.class, () -> {
            period.write().invokeExact(new StringBuilder(), Period.ofDays(1));
        });
    }

    @Test
    void aCountFieldReadsALongUnboxedAndAnInstant() throws Throwable {
        EpochSecondsFormat format = configure(new EpochSecondsType(Optional.of(0L), Optional.empty(), Optional.empty(),
                Optional.empty()));
        Tie count = tie(format, long.class);
        long seconds = (long) count.read().invokeExact((CharSequence) "1659578233");
        assertEquals(1_659_578_233L, seconds);
        StringBuilder sink = new StringBuilder();
        count.write().invokeExact(sink, seconds);
        assertEquals("1659578233", sink.toString());
        assertThrows(EpochSecondsConstraintException.class, () -> {
            long unused = (long) count.read().invokeExact((CharSequence) "-1");
        });
        Tie instant = tie(format, Instant.class);
        assertEquals(Instant.ofEpochSecond(7), (Instant) instant.read().invokeExact((CharSequence) "7"));
        assertThrows(EpochSecondsTextException.class, () -> {
            instant.write().invokeExact(new StringBuilder(), Instant.ofEpochSecond(7, 1));
        });
    }

    /**
     * A field's write refusal of the caller's own, which words its message from what the refusal is handed: the text
     * the write would have appended, the facet it breaks and the facet's value. The library's exception holds nothing
     * of the text, to be safe to log; a caller that may log its data words its own, as TSON's diagnostics name the
     * value refused. The refusal is set on the builder with the facets, and the tie is unchanged.
     */
    static final class FieldWriteException extends RuntimeException {
        FieldWriteException(String message) {
            super(message);
        }
    }

    static final DateFormat.WriteRefusal FIELD_DATE = new DateFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new FieldWriteException("\"" + text + "\" is no date: " + reason + " at index " + index);
        }

        @Override
        public RuntimeException bound(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return new FieldWriteException("\"" + text + "\" breaks " + facet(constraint) + " " + bound);
        }

        @Override
        public RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason) {
            return new FieldWriteException("the date has no text: " + reason);
        }

        private static String facet(DateConstraintException.Constraint constraint) {
            return switch (constraint) {
                case MIN -> "min";
                case EXCLUSIVE_MIN -> "exclusiveMin";
                case MAX -> "max";
                case EXCLUSIVE_MAX -> "exclusiveMax";
            };
        }
    };

    @Test
    void aFieldsWriteRefusalWordsItsMessageFromTheValue() throws Throwable {
        DateType facets = new DateType(Optional.of(LocalDate.of(2000, 1, 1)), Optional.empty(), Optional.empty(),
                Optional.of(LocalDate.of(2100, 1, 1)));
        Tie tie = tie(configure(facets, FIELD_DATE), LocalDate.class);
        StringBuilder sink = new StringBuilder("x");
        FieldWriteException refused = assertThrows(FieldWriteException.class, () -> {
            tie.write().invokeExact(sink, LocalDate.of(2345, 6, 7));
        });
        assertEquals("\"2345-06-07\" breaks exclusiveMax 2100-01-01", refused.getMessage());
        assertEquals("x", sink.toString(), "a refused write appends nothing");
        Tie text = tie(configure(facets, FIELD_DATE), String.class);
        assertEquals("\"1999-12-31\" breaks min 2000-01-01", assertThrows(FieldWriteException.class, () -> {
            text.write().invokeExact(sink, "1999-12-31");
        }).getMessage());
        Tie day = tieRecord(configure(facets, FIELD_DATE), Day.class, (DateValue<Day>) Day::new,
                MethodHandles.lookup());
        assertEquals("\"1999-12-31\" breaks min 2000-01-01", assertThrows(FieldWriteException.class, () -> {
            day.write().invokeExact(sink, new Day(1999, 12, 31));
        }).getMessage());
        DateConstraintException library = assertThrows(DateConstraintException.class, () -> {
            tie(configure(facets), LocalDate.class).write().invokeExact(sink, LocalDate.of(2345, 6, 7));
        });
        assertEquals(DateConstraintException.Constraint.EXCLUSIVE_MAX, library.constraint());
        assertEquals(-1, library.getMessage().indexOf("2345"), "the library's message holds nothing of the value");
    }

    /** A {@code String} field keeps the text as given: every option judges it, and its write appends it. */
    @Test
    void aStringFieldIsJudgedByEveryOptionAndKeptAsGiven() throws Throwable {
        Tie text = tie(configure(new TimeType(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(3L))), String.class);
        String read = (String) text.read().invokeExact((CharSequence) "10:15:30.250z");
        assertEquals("10:15:30.250z", read);
        StringBuilder sink = new StringBuilder();
        text.write().invokeExact(sink, read);
        assertEquals("10:15:30.250z", sink.toString());
        DateTimeSyntaxException refused = assertThrows(DateTimeSyntaxException.class, () -> {
            text.write().invokeExact(sink, "10:15:60Z");
        });
        assertEquals(assertThrows(DateTimeSyntaxException.class, () -> TimeFormat.STANDARD.readOffsetTime("10:15:60Z"))
                .reason(), refused.reason());
        assertEquals("10:15:30.250z", sink.toString());
    }

    /** A date type of the caller's own, and a time of day of its own whose offset is the caller's to keep. */
    record Day(int year, int month, int day) {
    }

    record Clock(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
    }

    @Test
    void aTypeOfTheCallersOwnIsReadThroughItsValueFunctionAndWrittenByItsParts() throws Throwable {
        Tie day = tieRecord(configure(ANY_DATE), Day.class, (DateValue<Day>) Day::new, MethodHandles.lookup());
        assertEquals(methodType(Day.class, CharSequence.class), day.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Day.class), day.write().type());
        Day read = (Day) day.read().invokeExact((CharSequence) "2026-01-31");
        assertEquals(new Day(2026, 1, 31), read);
        StringBuilder sink = new StringBuilder();
        day.write().invokeExact(sink, read);
        assertEquals("2026-01-31", sink.toString());
        assertThrows(IllegalArgumentException.class, () -> {
            day.write().invokeExact(new StringBuilder(), new Day(2026, 2, 30));
        }, "a part no read hands a value function is the caller's error");

        // The unknown offset, which no OffsetTime holds, is kept by a type that holds it.
        TimeFormat format = configure(new TimeType(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty()));
        Tie clock = tieRecord(format, Clock.class, (TimeValue<Clock>) Clock::new, MethodHandles.lookup());
        Clock unknown = (Clock) clock.read().invokeExact((CharSequence) "10:15:30-00:00");
        assertEquals(new Clock(10, 15, 30, 0, 0, true), unknown);
        sink.setLength(0);
        clock.write().invokeExact(sink, unknown);
        assertEquals("10:15:30-00:00", sink.toString());
        assertThrows(NoSuchMethodException.class, () -> tieRecord(format, Day.class, (DateValue<Day>) Day::new,
                MethodHandles.lookup()), "a value function the format does not take is refused at configuration");
    }
}
