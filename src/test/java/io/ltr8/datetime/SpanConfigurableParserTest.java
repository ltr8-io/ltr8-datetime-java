package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class SpanConfigurableParserTest {

    @Test
    void theReadyMadeParsersSetNoOptionAndAdmitEveryValue() {
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                OptionalLong.empty(), Optional.empty()), List.of(DurationFormat.STANDARD.min(),
                DurationFormat.STANDARD.exclusiveMin(), DurationFormat.STANDARD.max(),
                DurationFormat.STANDARD.exclusiveMax(),
                DurationFormat.STANDARD.fractionDigits(), DurationFormat.STANDARD.multipleOf()));
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty()), List.of(PeriodFormat.STANDARD.min(), PeriodFormat.STANDARD.exclusiveMin(),
                PeriodFormat.STANDARD.max(), PeriodFormat.STANDARD.exclusiveMax(), PeriodFormat.STANDARD.multipleOf()));
        assertEquals(Duration.ofNanos(-Long.MAX_VALUE), DurationFormat.STANDARD.readDuration("-PT9223372036.854775807S"));
        assertEquals(Period.ofMonths(Integer.MIN_VALUE).normalized(), PeriodFormat.STANDARD.readPeriod("-P2147483648M"));
    }

    @Test
    void theAccessorsAnswerTheOptionsGiven() {
        DurationFormat durations = DurationFormat.builder().exclusiveMin(Duration.ZERO).max(Duration.ofHours(1))
                .fractionDigits(3).multipleOf(Duration.ofMinutes(1)).multipleOf(Duration.ofMinutes(15)).build();
        assertEquals(List.of(Optional.empty(), Optional.of(Duration.ZERO), Optional.of(Duration.ofHours(1)),
                Optional.empty(), OptionalLong.of(3), Optional.of(Duration.ofMinutes(15))), List.of(durations.min(),
                durations.exclusiveMin(), durations.max(), durations.exclusiveMax(), durations.fractionDigits(),
                durations.multipleOf()));
        PeriodFormat periods = PeriodFormat.builder().min(Period.ofMonths(1)).exclusiveMax(Period.ofYears(2))
                .multipleOf(Period.ofMonths(3)).build();
        assertEquals(List.of(Optional.of(Period.ofMonths(1)), Optional.empty(), Optional.empty(),
                Optional.of(Period.ofYears(2)), Optional.of(Period.ofMonths(3))), List.of(periods.min(),
                periods.exclusiveMin(), periods.max(), periods.exclusiveMax(), periods.multipleOf()));
    }

    @Test
    void eachDurationOptionRefusesAtItsEdge() {
        Duration hour = Duration.ofHours(1);
        DurationFormat min = DurationFormat.builder().min(hour).build();
        DurationFormat exclusiveMin = DurationFormat.builder().exclusiveMin(hour).build();
        DurationFormat max = DurationFormat.builder().max(hour).build();
        DurationFormat exclusiveMax = DurationFormat.builder().exclusiveMax(hour).build();
        assertEquals(hour, min.readDuration("PT60M"));
        assertDuration(min, "PT59M59.999999999S", DurationConstraintException.Constraint.MIN);
        assertDuration(min, "-PT2H", DurationConstraintException.Constraint.MIN);
        assertEquals(Duration.ofSeconds(3601), exclusiveMin.readDuration("PT3601S"));
        assertDuration(exclusiveMin, "PT1H", DurationConstraintException.Constraint.EXCLUSIVE_MIN);
        assertEquals(hour, max.readDuration("PT1H"));
        assertDuration(max, "P1D", DurationConstraintException.Constraint.MAX);
        assertEquals(Duration.ofMinutes(-90), exclusiveMax.readDuration("-PT90M"));
        assertDuration(exclusiveMax, "PT3600S", DurationConstraintException.Constraint.EXCLUSIVE_MAX);
    }

    /** {@code fractionDigits} constrains the value, {@code multipleOf} its magnitude, and each is judged in turn. */
    @Test
    void theGridAndTheStepJudgeTheValueInOrder() {
        DurationFormat tenths = DurationFormat.builder().fractionDigits(1).build();
        assertEquals(Duration.ofMillis(500), tenths.readDuration("PT0.50000S"));
        assertEquals(Duration.ofMillis(-500), tenths.readDuration("-PT0.5S"));
        assertDuration(tenths, "PT0.05S", DurationConstraintException.Constraint.FRACTION_DIGITS);
        DurationFormat quarters = DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).build();
        assertEquals(Duration.ofMinutes(-30), quarters.readDuration("-PT30M"));
        assertDuration(quarters, "PT20M", DurationConstraintException.Constraint.MULTIPLE_OF);
        DurationFormat all = DurationFormat.builder().min(Duration.ofHours(1)).fractionDigits(0)
                .multipleOf(Duration.ofMinutes(15)).build();
        assertDuration(all, "PT1M0.5S", DurationConstraintException.Constraint.FRACTION_DIGITS);
        assertDuration(all, "PT1M", DurationConstraintException.Constraint.MIN);
        assertDuration(all, "PT61M", DurationConstraintException.Constraint.MULTIPLE_OF);
        assertEquals(Optional.of(DurationConstraintException.Constraint.MULTIPLE_OF),
                Broken.of(out -> all.write(out, Duration.ofMinutes(61))));
    }

    @Test
    void eachPeriodOptionComparesTheMonths() {
        PeriodFormat atLeastAYear = PeriodFormat.builder().min(Period.ofMonths(12)).build();
        assertEquals(Period.ofYears(1), atLeastAYear.readPeriod("P12M"));
        assertPeriod(atLeastAYear, "P11M", PeriodConstraintException.Constraint.MIN);
        assertPeriod(PeriodFormat.builder().exclusiveMin(Period.ofYears(1)).build(), "P12M",
                PeriodConstraintException.Constraint.EXCLUSIVE_MIN);
        assertPeriod(PeriodFormat.builder().max(Period.of(1, 6, 0)).build(), "P19M",
                PeriodConstraintException.Constraint.MAX);
        assertPeriod(PeriodFormat.builder().exclusiveMax(Period.ofMonths(-3)).build(), "-P3M",
                PeriodConstraintException.Constraint.EXCLUSIVE_MAX);
        PeriodFormat quarters = PeriodFormat.builder().multipleOf(Period.ofMonths(3)).build();
        assertEquals(Period.of(-1, -6, 0), quarters.readPeriod("-P18M"));
        assertPeriod(quarters, "P1Y1M", PeriodConstraintException.Constraint.MULTIPLE_OF);
        assertEquals(Optional.of(PeriodConstraintException.Constraint.MIN),
                Broken.of(out -> atLeastAYear.write(out, Period.ofMonths(11))));
        refused("the value has no text of the form: it has days, where the form's period is a number of months",
                () -> Broken.of(out -> atLeastAYear.write(out, Period.of(1, 0, 40))));
    }

    @Test
    void theRefusalNamesTheOptionAndTheBound() {
        DurationConstraintException duration = assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().multipleOf(Duration.ofMinutes(15)).build().readDuration("PT20M"));
        assertEquals("the duration is not a multiple of multipleOf PT15M", duration.getMessage());
        PeriodConstraintException period = assertThrows(PeriodConstraintException.class,
                () -> PeriodFormat.builder().min(Period.ofYears(1)).build().readPeriod("P11M"));
        assertEquals("the period is before min P1Y", period.getMessage());
    }

    @Test
    void theBuilderRefusesOptionsThatAdmitNothingOrNoValueRead() {
        refused("min PT1H and exclusiveMin PT1H are both set, and a lower bound is one or the other",
                () -> DurationFormat.builder().min(Duration.ofHours(1)).exclusiveMin(Duration.ofHours(1)).build());
        refused("min PT2H and max PT1H leave nothing between them: the lower is after the upper",
                () -> DurationFormat.builder().min(Duration.ofHours(2)).max(Duration.ofHours(1)).build());
        refused("exclusiveMin P1Y and max P12M leave nothing between them: they are one value, which an exclusive "
                + "bound excludes", () -> PeriodFormat.builder().exclusiveMin(Period.ofYears(1)).max(Period.ofMonths(12))
                        .build());
        refused("fractionDigits is 10, outside 0 to 9, the fractional-second digits of a nanosecond",
                () -> DurationFormat.builder().fractionDigits(10).build());
        refused("multipleOf PT0S is not greater than zero, and a step is",
                () -> DurationFormat.builder().multipleOf(Duration.ZERO).build());
        refused("multipleOf PT-1H is not greater than zero, and a step is",
                () -> DurationFormat.builder().multipleOf(Duration.ofHours(-1)).build());
        refused("multipleOf P-3M is not more than zero months, and a step is",
                () -> PeriodFormat.builder().multipleOf(Period.ofMonths(-3)).build());
        refused("multipleOf P3D has days, where a period is a number of months",
                () -> PeriodFormat.builder().multipleOf(Period.ofDays(3)).build());
        refused("min P1M3D has days, where a period is a number of months",
                () -> PeriodFormat.builder().min(Period.of(0, 1, 3)).build());
        refused("exclusiveMax P1Y-1D has days, where a period is a number of months",
                () -> PeriodFormat.builder().exclusiveMax(Period.of(1, 0, -1)).build());
        refused("min PT-2562047788015215H-30M-8S has a magnitude past 2^63 - 1 nanoseconds, which no duration read "
                + "has", () -> DurationFormat.builder().min(Duration.ofSeconds(Long.MIN_VALUE)).build());
        refused("multipleOf PT2562047H47M16.854775808S has a magnitude past 2^63 - 1 nanoseconds, which no duration "
                + "read has", () -> DurationFormat.builder().multipleOf(Duration.ofNanos(Long.MAX_VALUE).plusNanos(1))
                        .build());
        assertTrue(DurationFormat.builder().min(Duration.ofHours(1)).max(Duration.ofHours(1)).build().isValid("PT1H"));
        assertFalse(PeriodFormat.builder().min(Period.ofYears(1)).max(Period.ofMonths(12)).build().isValid("P13M"));
        assertEquals("min", assertThrows(NullPointerException.class, () -> DurationFormat.builder().min(null)).getMessage());
        assertEquals("multipleOf", assertThrows(NullPointerException.class,
                () -> PeriodFormat.builder().multipleOf(null)).getMessage());
    }

    private static void refused(String message, Runnable build) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, build::run).getMessage());
    }

    private static void assertDuration(DurationFormat parser, String text,
            DurationConstraintException.Constraint constraint) {
        DurationConstraintException thrown = assertThrows(DurationConstraintException.class,
                () -> parser.readDuration(text));
        assertEquals(constraint, thrown.constraint());
        assertEquals(Optional.of(constraint),
                Broken.of(out -> parser.write(out, DurationFormat.STANDARD.readDuration(text))));
        assertFalse(parser.isValid(text));
        assertTrue(parser.tryReadDuration(text).isEmpty());
    }

    private static void assertPeriod(PeriodFormat parser, String text, PeriodConstraintException.Constraint constraint) {
        PeriodConstraintException thrown = assertThrows(PeriodConstraintException.class, () -> parser.readPeriod(text));
        assertEquals(constraint, thrown.constraint());
        assertEquals(Optional.of(constraint),
                Broken.of(out -> parser.write(out, PeriodFormat.STANDARD.readPeriod(text))));
        assertFalse(parser.isValid(text));
        assertTrue(parser.tryReadPeriod(text).isEmpty());
    }
}
