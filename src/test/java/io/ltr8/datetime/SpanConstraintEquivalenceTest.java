package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * Each span format's options judge as {@link RegexSpanReads} judges, and its builder refuses exactly the incoherent
 * options: both forms of one side, a lower bound above the upper or equal to it where either
 * is exclusive, a step not above zero, a {@code fractionDigits} outside 0 to 9, for a duration a bound or step whose
 * magnitude is past 2^63 - 1 nanoseconds, and for a period a bound or step with days.
 */
class SpanConstraintEquivalenceTest {

    private static final int CONFIGURATIONS = 4_000;
    private static final int VALUES = 40;
    private static final Duration LONGEST = Duration.ofSeconds(9_223_372_036L, 854_775_807);

    private static final List<Duration> DURATIONS = List.of(Duration.ZERO, Duration.ofMinutes(15),
            Duration.ofMinutes(30), Duration.ofMinutes(45), Duration.ofHours(1), Duration.ofHours(-1),
            Duration.ofMinutes(-30), Duration.ofMillis(500), Duration.ofMillis(250), Duration.ofMillis(-250),
            Duration.ofNanos(1), Duration.ofNanos(-1), Duration.ofDays(1), Duration.ofDays(7), LONGEST,
            LONGEST.negated(), Duration.ofSeconds(90, 120_000_000));
    /** What a builder may be given that no text reads to. */
    private static final List<Duration> BEYOND = List.of(LONGEST.plusNanos(1), LONGEST.negated().minusNanos(1),
            Duration.ofSeconds(Long.MIN_VALUE), Duration.ofSeconds(Long.MAX_VALUE, 999_999_999));
    private static final List<Period> PERIODS = List.of(Period.ZERO, Period.ofMonths(1), Period.ofMonths(3),
            Period.ofMonths(6), Period.ofMonths(12), Period.ofYears(1), Period.ofMonths(-3), Period.of(1, 6, 0),
            Period.ofMonths(18), Period.of(-1, -6, 0), Period.ofMonths(Integer.MAX_VALUE).normalized(),
            Period.ofMonths(Integer.MIN_VALUE).normalized());
    /** What a builder may be given that no text reads to. */
    private static final List<Period> UNREAD = List.of(Period.of(0, 1, 3), Period.ofDays(3), Period.ofDays(-3),
            Period.of(Integer.MAX_VALUE, Integer.MAX_VALUE, 0), Period.of(1, -13, 0));

    @Test
    void durationOptionsJudgeAsTheOracleAndRefuseWhatCoherenceRefuses() {
        Random random = new Random(1278);
        int built = 0;
        for (int n = 0; n < CONFIGURATIONS; n++) {
            Optional<Duration> min = draw(random, DURATIONS, BEYOND);
            Optional<Duration> exclusiveMin = draw(random, DURATIONS, BEYOND);
            Optional<Duration> max = draw(random, DURATIONS, BEYOND);
            Optional<Duration> exclusiveMax = draw(random, DURATIONS, BEYOND);
            Optional<Long> fractionDigits = random.nextInt(3) == 0 ? Optional.empty()
                    : Optional.of((long) random.nextInt(12) - 1);
            Optional<Duration> multipleOf = draw(random, DURATIONS, BEYOND);
            DurationFormat.Builder builder = DurationFormat.builder();
            min.ifPresent(builder::min);
            exclusiveMin.ifPresent(builder::exclusiveMin);
            max.ifPresent(builder::max);
            exclusiveMax.ifPresent(builder::exclusiveMax);
            fractionDigits.ifPresent(digits -> builder.fractionDigits(digits.intValue()));
            multipleOf.ifPresent(builder::multipleOf);
            String options = List.of(min, exclusiveMin, max, exclusiveMax, fractionDigits, multipleOf).toString();
            boolean coherent = coherent(min, exclusiveMin, max, exclusiveMax, Duration::compareTo)
                    && fractionDigits.filter(digits -> digits < 0 || digits > 9).isEmpty()
                    && multipleOf.filter(step -> step.isZero() || step.isNegative()).isEmpty()
                    && List.of(min, exclusiveMin, max, exclusiveMax, multipleOf).stream().flatMap(Optional::stream)
                            .noneMatch(BEYOND::contains);
            if (!coherent) {
                assertThrows(IllegalArgumentException.class, builder::build, options);
                continue;
            }
            DurationFormat format = builder.build();
            built++;
            for (int v = 0; v < VALUES; v++) {
                Duration value = DURATIONS.get(random.nextInt(DURATIONS.size()));
                assertEquals(RegexSpanReads.judge(value, fractionDigits, min, exclusiveMin, max, exclusiveMax,
                        multipleOf).map(Enum::name), Broken.of(out -> format.write(out, value)).map(Enum::name),
                        () -> options + " " + value);
            }
        }
        assertTrue(built > CONFIGURATIONS / 10, "built: " + built);
    }

    @Test
    void periodOptionsJudgeAsTheOracleAndRefuseWhatCoherenceRefuses() {
        Random random = new Random(3339);
        int built = 0;
        for (int n = 0; n < CONFIGURATIONS; n++) {
            Optional<Period> min = draw(random, PERIODS, UNREAD);
            Optional<Period> exclusiveMin = draw(random, PERIODS, UNREAD);
            Optional<Period> max = draw(random, PERIODS, UNREAD);
            Optional<Period> exclusiveMax = draw(random, PERIODS, UNREAD);
            Optional<Period> multipleOf = draw(random, PERIODS, UNREAD);
            PeriodFormat.Builder builder = PeriodFormat.builder();
            min.ifPresent(builder::min);
            exclusiveMin.ifPresent(builder::exclusiveMin);
            max.ifPresent(builder::max);
            exclusiveMax.ifPresent(builder::exclusiveMax);
            multipleOf.ifPresent(builder::multipleOf);
            String options = List.of(min, exclusiveMin, max, exclusiveMax, multipleOf).toString();
            boolean coherent = coherent(min, exclusiveMin, max, exclusiveMax,
                    Comparator.comparingLong(Period::toTotalMonths))
                    && multipleOf.filter(step -> step.toTotalMonths() <= 0).isEmpty()
                    && List.of(min, exclusiveMin, max, exclusiveMax, multipleOf).stream().flatMap(Optional::stream)
                            .allMatch(bound -> bound.getDays() == 0);
            if (!coherent) {
                assertThrows(IllegalArgumentException.class, builder::build, options);
                continue;
            }
            PeriodFormat format = builder.build();
            built++;
            for (int v = 0; v < VALUES; v++) {
                Period value = random.nextInt(4) == 0 ? UNREAD.get(random.nextInt(UNREAD.size()))
                        : PERIODS.get(random.nextInt(PERIODS.size()));
                if (value.getDays() != 0) {
                    assertThrows(IllegalArgumentException.class, () -> Broken.of(out -> format.write(out, value)),
                            value::toString);
                    continue;
                }
                if (value.toTotalMonths() != (int) value.toTotalMonths()) {
                    assertEquals(SpanTextException.Reason.MONTHS_RANGE, assertThrows(SpanTextException.class,
                            () -> Broken.of(out -> format.write(out, value)), value::toString).reason());
                    continue;
                }
                assertEquals(RegexSpanReads.judge(value, min, exclusiveMin, max, exclusiveMax, multipleOf)
                        .map(Enum::name), Broken.of(out -> format.write(out, value)).map(Enum::name),
                        () -> options + " " + value);
            }
        }
        assertTrue(built > CONFIGURATIONS / 10, "built: " + built);
    }

    @Test
    void aDurationPastTheMagnitudeHasNoVerdict() {
        for (Duration beyond : BEYOND) {
            assertThrows(IllegalArgumentException.class,
                    () -> Broken.of(out -> DurationFormat.STANDARD.write(out, beyond)), beyond::toString);
        }
    }

    @Test
    void aPeriodWithDaysHasNoVerdict() {
        for (Period days : List.of(Period.ofDays(3), Period.of(0, 1, 3), Period.ofDays(-1))) {
            assertThrows(IllegalArgumentException.class,
                    () -> Broken.of(out -> PeriodFormat.STANDARD.write(out, days)), days::toString);
        }
    }

    private static <T> Optional<T> draw(Random random, List<T> pool, List<T> rare) {
        if (random.nextInt(3) > 0) {
            return Optional.empty();
        }
        List<T> from = random.nextInt(8) == 0 ? rare : pool;
        return Optional.of(from.get(random.nextInt(from.size())));
    }

    private static <T> boolean coherent(Optional<T> min, Optional<T> exclusiveMin, Optional<T> max,
            Optional<T> exclusiveMax, Comparator<? super T> order) {
        Predicate<Optional<T>> set = Optional::isPresent;
        if (set.test(min) && set.test(exclusiveMin) || set.test(max) && set.test(exclusiveMax)) {
            return false;
        }
        Optional<T> lower = min.or(() -> exclusiveMin);
        Optional<T> upper = max.or(() -> exclusiveMax);
        if (lower.isEmpty() || upper.isEmpty()) {
            return true;
        }
        int sign = order.compare(lower.get(), upper.get());
        return sign < 0 || sign == 0 && min.isPresent() && max.isPresent();
    }
}
