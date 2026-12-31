package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * What a constraint refusal's {@code bound()} answers, constant by constant: the figure of the option broken where it
 * is a whole number, a length, {@code fractionDigits} or a count of seconds, and -1 where the option is a value of the
 * value's own type; and that a caller's refusal is handed the same figure. Then each format's ceiling of
 * {@code maxLength}, which its builder takes and no option moves past.
 */
class RefusalFiguresTest {

    private static final long LEAST = -62_167_219_200L;
    private static final long GREATEST = 253_402_300_799L;
    /** What a caller's refusal records where it is handed a value of the value's type in place of a figure. */
    private static final long A_VALUE = -1;

    /**
     * One constant: the format that refuses {@code text} for it, built once with the library's refusal and once with
     * a caller's that answers what it is handed, and the figure both must carry.
     */
    private record Row(Enum<?> constraint, long figure, String text, Function<String, RuntimeException> read,
            Function<String, RuntimeException> write, Function<String, Object> handed) {
    }

    private static <E extends RuntimeException> Function<String, RuntimeException> thrown(Class<E> type,
            Function<String, Executable> read) {
        return text -> assertThrows(type, read.apply(text), text);
    }

    private static Function<String, Object> handed(Function<String, Supplier<?>> read) {
        return text -> Handed.handed(read.apply(text));
    }

    private static List<Row> dates() {
        LocalDate day = LocalDate.of(2026, 1, 1);
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {DateConstraintException.Constraint.MIN, DateFormat.builder().min(day), "2025-12-31"},
            {DateConstraintException.Constraint.EXCLUSIVE_MIN, DateFormat.builder().exclusiveMin(day), "2026-01-01"},
            {DateConstraintException.Constraint.MAX, DateFormat.builder().max(day), "2026-01-02"},
            {DateConstraintException.Constraint.EXCLUSIVE_MAX, DateFormat.builder().exclusiveMax(day), "2026-01-01"}};
        for (Object[] row : each) {
            DateFormat.Builder builder = (DateFormat.Builder) row[1];
            DateFormat format = builder.build();
            DateFormat caller = builder.readRefusal(Handed.date((t, f, e, r, i) -> List.of(r),
                    (t, f, e, p, c, bound) -> List.of(c, A_VALUE))).build();
            rows.add(new Row((Enum<?>) row[0], -1, (String) row[2],
                    thrown(DateConstraintException.class, text -> () -> format.readLocalDate(text)),
                    thrown(DateConstraintException.class, text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readLocalDate(text))));
        }
        return rows;
    }

    private static List<Row> times() {
        OffsetTime ten = OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC);
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {TimeConstraintException.Constraint.FRACTION_DIGITS, 2L, TimeFormat.builder().fractionDigits(2),
                "10:15:30.555Z"},
            {TimeConstraintException.Constraint.MIN, -1L, TimeFormat.builder().min(ten), "09:00:00Z"},
            {TimeConstraintException.Constraint.EXCLUSIVE_MIN, -1L, TimeFormat.builder().exclusiveMin(ten),
                "10:00:00Z"},
            {TimeConstraintException.Constraint.MAX, -1L, TimeFormat.builder().max(ten), "11:00:00Z"},
            {TimeConstraintException.Constraint.EXCLUSIVE_MAX, -1L, TimeFormat.builder().exclusiveMax(ten),
                "10:00:00Z"}};
        for (Object[] row : each) {
            TimeFormat.Builder builder = (TimeFormat.Builder) row[2];
            TimeFormat format = builder.build();
            TimeFormat caller = builder.readRefusal(Handed.time((t, f, e, r, i) -> List.of(r),
                    (t, f, e, p, c, bound) -> List.of(c, A_VALUE),
                    (t, f, e, p, bound) -> List.of(TimeConstraintException.Constraint.FRACTION_DIGITS, bound),
                    (t, f, e, l, b, i) -> List.of(l))).build();
            rows.add(new Row((Enum<?>) row[0], (long) row[1], (String) row[3],
                    thrown(TimeConstraintException.class, text -> () -> format.readOffsetTime(text)),
                    thrown(TimeConstraintException.class, text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readOffsetTime(text))));
        }
        return rows;
    }

    private static List<Row> dateTimes() {
        OffsetDateTime noon = OffsetDateTime.of(2026, 1, 31, 12, 0, 0, 0, ZoneOffset.UTC);
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {DateTimeConstraintException.Constraint.FRACTION_DIGITS, 3L, DateTimeFormat.builder().fractionDigits(3),
                "2026-01-31T10:15:30.5555Z"},
            {DateTimeConstraintException.Constraint.MIN, -1L, DateTimeFormat.builder().min(noon),
                "2026-01-31T11:00:00Z"},
            {DateTimeConstraintException.Constraint.EXCLUSIVE_MIN, -1L, DateTimeFormat.builder().exclusiveMin(noon),
                "2026-01-31T12:00:00Z"},
            {DateTimeConstraintException.Constraint.MAX, -1L, DateTimeFormat.builder().max(noon),
                "2026-01-31T13:00:00Z"},
            {DateTimeConstraintException.Constraint.EXCLUSIVE_MAX, -1L, DateTimeFormat.builder().exclusiveMax(noon),
                "2026-01-31T12:00:00Z"}};
        for (Object[] row : each) {
            DateTimeFormat.Builder builder = (DateTimeFormat.Builder) row[2];
            DateTimeFormat format = builder.build();
            DateTimeFormat caller = builder.readRefusal(Handed.dateTime((t, f, e, r, i) -> List.of(r),
                    (t, f, e, p, c, bound) -> List.of(c, A_VALUE),
                    (t, f, e, p, bound) -> List.of(DateTimeConstraintException.Constraint.FRACTION_DIGITS, bound),
                    (t, f, e, l, b, i) -> List.of(l))).build();
            rows.add(new Row((Enum<?>) row[0], (long) row[1], (String) row[3],
                    thrown(DateTimeConstraintException.class, text -> () -> format.readOffsetDateTime(text)),
                    thrown(DateTimeConstraintException.class, text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readOffsetDateTime(text))));
        }
        return rows;
    }

    private static List<Row> durations() {
        Duration hour = Duration.ofHours(1);
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {DurationConstraintException.Constraint.MIN_LENGTH, 5L, DurationFormat.builder().minLength(5), "P1D"},
            {DurationConstraintException.Constraint.MAX_LENGTH, 4L, DurationFormat.builder().maxLength(4), "PT10M"},
            {DurationConstraintException.Constraint.FRACTION_DIGITS, 1L, DurationFormat.builder().fractionDigits(1),
                "PT0.55S"},
            {DurationConstraintException.Constraint.MIN, -1L, DurationFormat.builder().min(hour), "PT30M"},
            {DurationConstraintException.Constraint.EXCLUSIVE_MIN, -1L, DurationFormat.builder().exclusiveMin(hour),
                "PT1H"},
            {DurationConstraintException.Constraint.MAX, -1L, DurationFormat.builder().max(hour), "PT2H"},
            {DurationConstraintException.Constraint.EXCLUSIVE_MAX, -1L, DurationFormat.builder().exclusiveMax(hour),
                "PT1H"},
            {DurationConstraintException.Constraint.MULTIPLE_OF, -1L,
                DurationFormat.builder().multipleOf(Duration.ofMinutes(15)), "PT10M"}};
        for (Object[] row : each) {
            DurationFormat.Builder builder = (DurationFormat.Builder) row[2];
            DurationFormat format = builder.build();
            DurationFormat caller = builder.readRefusal(Handed.duration((t, f, e, r, i) -> List.of(r),
                    (t, f, e, c, count, bound) -> List.of(c, bound),
                    (t, f, e, p, c, bound) -> List.of(c, A_VALUE),
                    (t, f, e, p, bound) -> List.of(DurationConstraintException.Constraint.FRACTION_DIGITS, bound),
                    (t, f, e, l, b, i) -> List.of(l))).build();
            rows.add(new Row((Enum<?>) row[0], (long) row[1], (String) row[3],
                    thrown(DurationConstraintException.class, text -> () -> format.readDuration(text)),
                    thrown(DurationConstraintException.class, text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readDuration(text))));
        }
        return rows;
    }

    private static List<Row> periods() {
        Period year = Period.ofYears(1);
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {PeriodConstraintException.Constraint.MIN_LENGTH, 5L, PeriodFormat.builder().minLength(5), "P1Y"},
            {PeriodConstraintException.Constraint.MAX_LENGTH, 4L, PeriodFormat.builder().maxLength(4), "P100Y"},
            {PeriodConstraintException.Constraint.MIN, -1L, PeriodFormat.builder().min(year), "P6M"},
            {PeriodConstraintException.Constraint.EXCLUSIVE_MIN, -1L, PeriodFormat.builder().exclusiveMin(year),
                "P1Y"},
            {PeriodConstraintException.Constraint.MAX, -1L, PeriodFormat.builder().max(year), "P2Y"},
            {PeriodConstraintException.Constraint.EXCLUSIVE_MAX, -1L, PeriodFormat.builder().exclusiveMax(year),
                "P1Y"},
            {PeriodConstraintException.Constraint.MULTIPLE_OF, -1L,
                PeriodFormat.builder().multipleOf(Period.ofMonths(3)), "P1M"}};
        for (Object[] row : each) {
            PeriodFormat.Builder builder = (PeriodFormat.Builder) row[2];
            PeriodFormat format = builder.build();
            PeriodFormat caller = builder.readRefusal(Handed.period((t, f, e, r, i) -> List.of(r),
                    (t, f, e, c, count, bound) -> List.of(c, bound),
                    (t, f, e, p, c, bound) -> List.of(c, A_VALUE),
                    (t, f, e, l, b, i) -> List.of(l))).build();
            rows.add(new Row((Enum<?>) row[0], (long) row[1], (String) row[3],
                    thrown(PeriodConstraintException.class, text -> () -> format.readPeriod(text)),
                    thrown(PeriodConstraintException.class, text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readPeriod(text))));
        }
        return rows;
    }

    private static List<Row> epochSeconds() {
        List<Row> rows = new ArrayList<>();
        Object[][] each = {
            {EpochSecondsConstraintException.Constraint.MIN_LENGTH, 3L, EpochSecondsFormat.builder().minLength(3),
                "12"},
            {EpochSecondsConstraintException.Constraint.MAX_LENGTH, 4L, EpochSecondsFormat.builder().maxLength(4),
                "12345"},
            {EpochSecondsConstraintException.Constraint.MIN, 100L, EpochSecondsFormat.builder().min(100), "99"},
            {EpochSecondsConstraintException.Constraint.MIN, LEAST, EpochSecondsFormat.builder(), "-62167219201"},
            {EpochSecondsConstraintException.Constraint.EXCLUSIVE_MIN, 100L,
                EpochSecondsFormat.builder().exclusiveMin(100), "100"},
            {EpochSecondsConstraintException.Constraint.MAX, 100L, EpochSecondsFormat.builder().max(100), "101"},
            {EpochSecondsConstraintException.Constraint.MAX, GREATEST, EpochSecondsFormat.builder(), "253402300800"},
            {EpochSecondsConstraintException.Constraint.EXCLUSIVE_MAX, 100L,
                EpochSecondsFormat.builder().exclusiveMax(100), "100"}};
        for (Object[] row : each) {
            EpochSecondsFormat.Builder builder = (EpochSecondsFormat.Builder) row[2];
            EpochSecondsFormat format = builder.build();
            EpochSecondsFormat caller = builder.readRefusal(Handed.epochSeconds((t, f, e, r, i) -> List.of(r),
                    (t, f, e, b, i) -> List.of(b), (t, f, e, c, count, bound) -> List.of(c, bound),
                    (t, f, e, p, c, bound) -> List.of(c, bound))).build();
            rows.add(new Row((Enum<?>) row[0], (long) row[1], (String) row[3],
                    thrown(EpochSecondsConstraintException.class, text -> () -> format.readLong(text)),
                    thrown(EpochSecondsConstraintException.class,
                            text -> () -> format.write(new StringBuilder(), text)),
                    handed(text -> () -> caller.readLong(text))));
        }
        return rows;
    }

    private static Enum<?> constraint(RuntimeException e) {
        return switch (e) {
            case DateConstraintException c -> c.constraint();
            case TimeConstraintException c -> c.constraint();
            case DateTimeConstraintException c -> c.constraint();
            case DurationConstraintException c -> c.constraint();
            case PeriodConstraintException c -> c.constraint();
            case EpochSecondsConstraintException c -> c.constraint();
            default -> throw new AssertionError(e);
        };
    }

    private static long bound(RuntimeException e) {
        return switch (e) {
            case DateConstraintException c -> c.bound();
            case TimeConstraintException c -> c.bound();
            case DateTimeConstraintException c -> c.bound();
            case DurationConstraintException c -> c.bound();
            case PeriodConstraintException c -> c.bound();
            case EpochSecondsConstraintException c -> c.bound();
            default -> throw new AssertionError(e);
        };
    }

    @Test
    void everyConstantsBoundIsTheOptionsWholeNumberAndItsHookIsHandedTheSame() {
        List<List<Row>> formats = List.of(dates(), times(), dateTimes(), durations(), periods(), epochSeconds());
        List<Set<? extends Enum<?>>> constants = List.of(EnumSet.allOf(DateConstraintException.Constraint.class),
                EnumSet.allOf(TimeConstraintException.Constraint.class),
                EnumSet.allOf(DateTimeConstraintException.Constraint.class),
                EnumSet.allOf(DurationConstraintException.Constraint.class),
                EnumSet.allOf(PeriodConstraintException.Constraint.class),
                EnumSet.allOf(EpochSecondsConstraintException.Constraint.class));
        for (int i = 0; i < formats.size(); i++) {
            Set<Enum<?>> asked = new HashSet<>();
            for (Row row : formats.get(i)) {
                String what = row.constraint() + " of " + row.text();
                for (RuntimeException refused : List.of(row.read().apply(row.text()),
                        row.write().apply(row.text()))) {
                    assertEquals(row.constraint(), constraint(refused), what);
                    assertEquals(row.figure(), bound(refused), what);
                }
                assertEquals(List.of(row.constraint(), row.figure()), row.handed().apply(row.text()), what);
                asked.add(row.constraint());
            }
            assertEquals(constants.get(i), asked, "every constant is asked");
        }
    }

    @Test
    void aBoundsMessageStatesTheOptionsFigureAndNoneReadFromTheText() {
        assertEquals("the time is not a whole number of 10^-2 seconds, as fractionDigits 2 requires",
                times().getFirst().read().apply("10:15:30.555Z").getMessage());
        assertEquals("the instant is before min 100", epochSeconds().get(2).read().apply("99").getMessage());
        assertEquals("the instant is before min -62167219200",
                epochSeconds().get(3).read().apply("-99999999999").getMessage());
        assertEquals("the instant is after max 253402300799",
                epochSeconds().get(6).read().apply("999999999999").getMessage());
    }

    /** Each format of a {@code maxLength}, and what its builder takes. */
    private record Ceiling(String name, long ceiling, Function<Long, Object> built, Function<String, RuntimeException>
            atTheCeiling) {
    }

    private static List<Ceiling> ceilings() {
        return List.of(
                new Ceiling("duration", DurationFormat.STANDARD.maxLengthCeiling(),
                        n -> DurationFormat.builder().maxLength(n).build(),
                        thrown(DurationConstraintException.class, text -> () -> DurationFormat.builder()
                                .maxLength(DurationFormat.STANDARD.maxLengthCeiling()).build().readDuration(text))),
                new Ceiling("period", PeriodFormat.STANDARD.maxLengthCeiling(),
                        n -> PeriodFormat.builder().maxLength(n).build(),
                        thrown(PeriodConstraintException.class, text -> () -> PeriodFormat.builder()
                                .maxLength(PeriodFormat.STANDARD.maxLengthCeiling()).build().readPeriod(text))),
                new Ceiling("count of seconds", EpochSecondsFormat.STANDARD.maxLengthCeiling(),
                        n -> EpochSecondsFormat.builder().maxLength(n).build(),
                        thrown(EpochSecondsConstraintException.class, text -> () -> EpochSecondsFormat.builder()
                                .maxLength(EpochSecondsFormat.STANDARD.maxLengthCeiling()).build().readLong(text))));
    }

    @Test
    void eachFormatAnswersItsCeilingWhateverItsMaxLength() {
        for (long maxLength : List.of(1L, 64L, 100L, 512L)) {
            assertEquals(512, DurationFormat.builder().maxLength(maxLength).build().maxLengthCeiling());
            assertEquals(512, PeriodFormat.builder().maxLength(maxLength).build().maxLengthCeiling());
            assertEquals(512, EpochSecondsFormat.builder().maxLength(maxLength).build().maxLengthCeiling());
        }
        assertEquals(512, DurationFormat.STANDARD.maxLengthCeiling());
        assertEquals(512, PeriodFormat.STANDARD.maxLengthCeiling());
        assertEquals(512, EpochSecondsFormat.STANDARD.maxLengthCeiling());
    }

    @Test
    void theBuilderTakesTheCeilingAndRefusesOneMore() {
        for (Ceiling each : ceilings()) {
            each.built().apply(each.ceiling());
            assertThrows(IllegalArgumentException.class, () -> each.built().apply(each.ceiling() + 1), each.name());
        }
    }

    @Test
    void aTextOfOneMoreCodePointThanTheCeilingIsRefusedWithTheCeilingAsItsBound() {
        List<String> past = List.of("P" + "0".repeat(510) + "1D", "P" + "0".repeat(510) + "1Y", "1".repeat(513));
        List<Ceiling> ceilings = ceilings();
        for (int i = 0; i < ceilings.size(); i++) {
            Ceiling each = ceilings.get(i);
            assertEquals(each.ceiling() + 1, past.get(i).codePointCount(0, past.get(i).length()), each.name());
            RuntimeException refused = each.atTheCeiling().apply(past.get(i));
            assertEquals("MAX_LENGTH", constraint(refused).name(), each.name());
            assertEquals(each.ceiling(), bound(refused), each.name());
        }
    }

    @Test
    void aSpansDetailIsASpansOwn() {
        String detail = "expected the end of the text at index 3, where its form is complete";
        assertEquals(detail, assertThrows(SpanSyntaxException.class, () -> DurationFormat.STANDARD.readDuration(
                "P1W1D")).detail());
        assertEquals(SpanSyntaxException.Reason.TRAILING, assertThrows(SpanSyntaxException.class,
                () -> DurationFormat.STANDARD.readDuration("P1W1D")).reason());
    }
}
