package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every method of every refusal is handed the format that refused, the very one, so that a caller's refusal reads its
 * options back from it: each refusal here answers the format it was handed and the method's signature, and each
 * refusal method of each format, every overload, is reached.
 */
class RefusalHandedTheFormatTest {

    private static final class Carried extends RuntimeException {
        final Object format;

        Carried(Object format, String method) {
            super(method, null, false, false);
            this.format = format;
        }
    }

    /** A refusal of {@code type} answering the argument of the format's type, and the method's name. */
    private static <T> T carrying(Class<T> type, Class<?> format) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            Object handed = null;
            for (int i = 0; i < method.getParameterCount(); i++) {
                if (method.getParameterTypes()[i] == format) {
                    handed = args[i];
                }
            }
            return new Carried(handed, signature(method));
        }));
    }

    /** A method's name and its parameters' simple names, which tells each overload from the others. */
    private static String signature(Method method) {
        StringBuilder signature = new StringBuilder(method.getName()).append('(');
        for (Class<?> parameter : method.getParameterTypes()) {
            signature.append(signature.charAt(signature.length() - 1) == '(' ? "" : ",")
                    .append(parameter.getSimpleName());
        }
        return signature.append(')').toString();
    }

    /** Runs each refused read or write, asks that it was handed {@code format}, and answers the methods reached. */
    private static Set<String> reached(Object format, List<Executable> refused) {
        Set<String> methods = new TreeSet<>();
        for (Executable each : refused) {
            Carried carried = assertThrows(Carried.class, each);
            assertSame(format, carried.format, carried.getMessage());
            methods.add(carried.getMessage());
        }
        return methods;
    }

    /** The signatures of the methods a refusal interface declares, its statics aside. */
    private static Set<String> declared(Class<?> refusal) {
        Set<String> names = new TreeSet<>();
        for (Method method : refusal.getDeclaredMethods()) {
            if (!Modifier.isStatic(method.getModifiers())) {
                names.add(signature(method));
            }
        }
        return names;
    }

    @Test
    void aDateRefusalIsHandedItsFormat() {
        DateFormat f = DateFormat.builder().min(LocalDate.of(2000, 1, 1))
                .readRefusal(carrying(DateFormat.ReadRefusal.class, DateFormat.class))
                .writeRefusal(carrying(DateFormat.WriteRefusal.class, DateFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        assertEquals(declared(DateFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readLocalDate("2026-13-01"), () -> f.readLocalDate("1999-12-31"))));
        assertEquals(declared(DateFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, "x"), () -> f.write(sink, "1999-12-31"),
                () -> f.write(sink, LocalDate.of(1999, 1, 1)),
                () -> f.write(sink, 1999, 1, 1), () -> f.write(sink, LocalDate.of(10_000, 1, 1)),
                () -> f.write(sink, 10_000, 1, 1))));
    }

    @Test
    void aTimeRefusalIsHandedItsFormat() {
        TimeFormat f = TimeFormat.builder().min(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC)).fractionDigits(3)
                .readRefusal(carrying(TimeFormat.ReadRefusal.class, TimeFormat.class))
                .writeRefusal(carrying(TimeFormat.WriteRefusal.class, TimeFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        OffsetTime seconds = OffsetTime.of(10, 0, 0, 0, ZoneOffset.ofTotalSeconds(3_630));
        assertEquals(declared(TimeFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readOffsetTime("25:00:00Z"), () -> f.readOffsetTime("08:00:00Z"),
                () -> f.readOffsetTime("10:15:30.1234567890Z"), () -> f.readOffsetTime("10:15:30.1234Z"))));
        assertEquals(declared(TimeFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, "x"), () -> f.write(sink, "08:00:00Z"), () -> f.write(sink, "10:15:30.1234567890Z"),
                () -> f.write(sink, OffsetTime.of(8, 0, 0, 0, ZoneOffset.UTC)),
                () -> f.write(sink, 8, 0, 0, 0, 0, true),
                () -> f.write(sink, seconds), () -> f.write(sink, 10, 0, 0, 0, 3_630, false),
                () -> f.write(sink, "10:15:30.1234Z"), () -> f.write(sink, LocalTime.of(10, 0, 0, 123_400_000)),
                () -> f.write(sink, LocalTime.of(8, 0)))));
    }

    @Test
    void aDateTimeRefusalIsHandedItsFormat() {
        DateTimeFormat f = DateTimeFormat.builder().min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC))
                .fractionDigits(3)
                .readRefusal(carrying(DateTimeFormat.ReadRefusal.class, DateTimeFormat.class))
                .writeRefusal(carrying(DateTimeFormat.WriteRefusal.class, DateTimeFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        OffsetDateTime seconds = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.ofTotalSeconds(3_630));
        assertEquals(declared(DateTimeFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readOffsetDateTime("x"), () -> f.readOffsetDateTime("1999-01-01T00:00:00Z"),
                () -> f.readOffsetDateTime("2026-01-31T10:15:30.1234567890Z"),
                () -> f.readInstant("1999-01-01T00:00:00Z"), () -> f.readInstant("2026-01-01T00:00:00.1234Z"))));
        assertEquals(declared(DateTimeFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, Instant.parse("1999-01-01T00:00:00Z")),
                () -> f.write(sink, Instant.parse("-0001-12-31T23:59:59Z")),
                () -> f.write(sink, "x"), () -> f.write(sink, "1999-01-01T00:00:00Z"),
                () -> f.write(sink, "2026-01-31T10:15:30.1234567890Z"),
                () -> f.write(sink, OffsetDateTime.of(1999, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)),
                () -> f.write(sink, 1999, 1, 1, 0, 0, 0, 0, 0, true), () -> f.write(sink, seconds),
                () -> f.write(sink, 2026, 1, 1, 0, 0, 0, 0, 3_630, false),
                () -> f.write(sink, Instant.parse("2026-01-01T00:00:00.1234Z")))));
    }

    @Test
    void aDurationRefusalIsHandedItsFormat() {
        DurationFormat f = DurationFormat.builder().maxLength(15).multipleOf(Duration.ofMinutes(1)).fractionDigits(3)
                .readRefusal(carrying(DurationFormat.ReadRefusal.class, DurationFormat.class))
                .writeRefusal(carrying(DurationFormat.WriteRefusal.class, DurationFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        Duration seconds = Duration.ofSeconds(1);
        Duration longer = Duration.ofSeconds(9_000_000_000L, 1);
        assertEquals(declared(DurationFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readDuration("x"), () -> f.readDuration("PT00000000000001H"), () -> f.readDuration("PT1S"),
                () -> f.readDuration("PT1.0000000000S"), () -> f.readDuration("PT60.0001S"))));
        assertEquals(declared(DurationFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, "x"), () -> f.write(sink, "PT00000000000001H"), () -> f.write(sink, "PT1S"),
                () -> f.write(sink, "PT1.0000000000S"), () -> f.write(sink, seconds), () -> f.write(sink, 1, 0),
                () -> f.write(sink, longer), () -> f.write(sink, 9_000_000_000L, 1),
                () -> f.write(sink, Duration.ofSeconds(Long.MAX_VALUE)), () -> f.write(sink, Long.MIN_VALUE, 0),
                () -> f.write(sink, Duration.ofSeconds(60, 100_000)), () -> f.write(sink, 1_000_000_000L),
                () -> f.write(sink, Long.MIN_VALUE))));
    }

    @Test
    void aPeriodRefusalIsHandedItsFormat() {
        PeriodFormat f = PeriodFormat.builder().minLength(4).min(Period.ZERO)
                .readRefusal(carrying(PeriodFormat.ReadRefusal.class, PeriodFormat.class))
                .writeRefusal(carrying(PeriodFormat.WriteRefusal.class, PeriodFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        assertEquals(declared(PeriodFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readPeriod("P10D"), () -> f.readPeriod("P1Y"), () -> f.readPeriod("-P10M"),
                () -> f.readPeriod("P178956971Y"))));
        assertEquals(declared(PeriodFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, "P10D"), () -> f.write(sink, "P1Y"), () -> f.write(sink, "-P10M"),
                () -> f.write(sink, "P178956971Y"), () -> f.write(sink, Period.ofYears(1)), () -> f.write(sink, 12),
                () -> f.write(sink, Period.ofMonths(-10)), () -> f.write(sink, -10),
                () -> f.write(sink, Period.ofDays(1)))));
    }

    @Test
    void aCountRefusalIsHandedItsFormat() {
        EpochSecondsFormat f = EpochSecondsFormat.builder().minLength(2).maxDigits(3).min(0)
                .readRefusal(carrying(EpochSecondsFormat.ReadRefusal.class, EpochSecondsFormat.class))
                .writeRefusal(carrying(EpochSecondsFormat.WriteRefusal.class, EpochSecondsFormat.class)).build();
        StringBuilder sink = new StringBuilder();
        assertEquals(declared(EpochSecondsFormat.ReadRefusal.class), reached(f, List.of(
                () -> f.readLong("x1"), () -> f.readLong("7"), () -> f.readLong("-10"), () -> f.readLong("1000"))));
        assertEquals(declared(EpochSecondsFormat.WriteRefusal.class), reached(f, List.of(
                () -> f.write(sink, "x1"), () -> f.write(sink, 1000), () -> f.write(sink, Instant.ofEpochSecond(1000)),
                () -> f.write(sink, "7"), () -> f.write(sink, 7), () -> f.write(sink, Instant.ofEpochSecond(7)),
                () -> f.write(sink, "-10"), () -> f.write(sink, -10), () -> f.write(sink, Instant.ofEpochSecond(-10)),
                () -> f.write(sink, Instant.ofEpochSecond(10, 1)))));
    }
}
