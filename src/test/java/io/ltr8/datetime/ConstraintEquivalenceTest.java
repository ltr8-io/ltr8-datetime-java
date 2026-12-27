package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Each format's options judge as {@link RegexDateTimeReads} judges, over its order, and its builder refuses exactly
 * the incoherent options: both forms of one side, a lower bound above the upper or equal to it where either is
 * exclusive, and a {@code fractionDigits} outside 0 to 9.
 */
class ConstraintEquivalenceTest {

    private static final int CONFIGURATIONS = 3_000;
    private static final int VALUES = 40;

    @Test
    void dateOptionsJudgeAsTheOracleOverTheCalendar() {
        Random random = new Random(1);
        List<LocalDate> pool = pool(random, ConstraintEquivalenceTest::randomDate, DateFormat.STANDARD::readLocalDate);
        for (int n = 0; n < CONFIGURATIONS; n++) {
            Bounds<LocalDate> bounds = Bounds.random(random, pool);
            DateFormat.Builder builder = DateFormat.builder();
            bounds.min.ifPresent(builder::min);
            bounds.exclusiveMin.ifPresent(builder::exclusiveMin);
            bounds.max.ifPresent(builder::max);
            bounds.exclusiveMax.ifPresent(builder::exclusiveMax);
            if (!bounds.coherent(LocalDate::compareTo, Optional.empty())) {
                assertThrows(IllegalArgumentException.class, builder::build, bounds::toString);
                continue;
            }
            DateFormat format = builder.build();
            for (int v = 0; v < VALUES; v++) {
                LocalDate value = pool.get(random.nextInt(pool.size()));
                assertEquals(bounds.judge(value, LocalDate::compareTo).map(Enum::name),
                        Broken.of(out -> format.write(out, value)).map(Enum::name), () -> bounds + " " + value);
            }
        }
    }

    @Test
    void timeOptionsJudgeAsTheOracleOverTheTimeOfDayInUtc() {
        Random random = new Random(2);
        List<OffsetTime> pool = pool(
                random, ConstraintEquivalenceTest::randomTime, TimeFormat.STANDARD::readOffsetTime);
        for (int n = 0; n < CONFIGURATIONS; n++) {
            Bounds<OffsetTime> bounds = Bounds.random(random, pool);
            Optional<Long> fractionDigits = randomFractionDigits(random);
            TimeFormat.Builder builder = TimeFormat.builder();
            bounds.min.ifPresent(builder::min);
            bounds.exclusiveMin.ifPresent(builder::exclusiveMin);
            bounds.max.ifPresent(builder::max);
            bounds.exclusiveMax.ifPresent(builder::exclusiveMax);
            fractionDigits.ifPresent(digits -> builder.fractionDigits(digits.intValue()));
            if (!bounds.coherent(RegexDateTimeReads.TIME_ORDER, fractionDigits)) {
                assertThrows(IllegalArgumentException.class, builder::build, bounds::toString);
                continue;
            }
            TimeFormat format = builder.build();
            for (int v = 0; v < VALUES; v++) {
                OffsetTime value = pool.get(random.nextInt(pool.size()));
                Optional<RegexDateTimeReads.Broken> expected = RegexDateTimeReads.judgeFraction(fractionDigits,
                        value.getNano()).or(() -> bounds.judge(value, RegexDateTimeReads.TIME_ORDER));
                assertEquals(expected.map(Enum::name), Broken.of(out -> format.write(out, value)).map(Enum::name),
                        () -> bounds + " " + fractionDigits + " " + value);
            }
        }
    }

    @Test
    void dateTimeOptionsJudgeAsTheOracleOverTheInstant() {
        Random random = new Random(3);
        List<OffsetDateTime> pool = pool(random, ConstraintEquivalenceTest::randomDateTime,
                DateTimeFormat.STANDARD::readOffsetDateTime);
        for (int n = 0; n < CONFIGURATIONS; n++) {
            Bounds<OffsetDateTime> bounds = Bounds.random(random, pool);
            Optional<Long> fractionDigits = randomFractionDigits(random);
            DateTimeFormat.Builder builder = DateTimeFormat.builder();
            bounds.min.ifPresent(builder::min);
            bounds.exclusiveMin.ifPresent(builder::exclusiveMin);
            bounds.max.ifPresent(builder::max);
            bounds.exclusiveMax.ifPresent(builder::exclusiveMax);
            fractionDigits.ifPresent(digits -> builder.fractionDigits(digits.intValue()));
            if (!bounds.coherent(RegexDateTimeReads.DATE_TIME_ORDER, fractionDigits)) {
                assertThrows(IllegalArgumentException.class, builder::build, bounds::toString);
                continue;
            }
            DateTimeFormat format = builder.build();
            for (int v = 0; v < VALUES; v++) {
                OffsetDateTime value = pool.get(random.nextInt(pool.size()));
                Optional<RegexDateTimeReads.Broken> expected = RegexDateTimeReads.judgeFraction(fractionDigits,
                        value.getNano()).or(() -> bounds.judge(value, RegexDateTimeReads.DATE_TIME_ORDER));
                assertEquals(expected.map(Enum::name), Broken.of(out -> format.write(out, value)).map(Enum::name),
                        () -> bounds + " " + fractionDigits + " " + value);
            }
        }
    }

    /**
     * A parse counts a text's seconds itself, where a write of a value takes them from {@code java.time}. The two meet
     * where a format whose one instant is {@code java.time}'s admits the text: every day a text names, each at a time
     * and an offset of its own.
     */
    @Test
    void aDateTimeReadIsJudgedAtTheInstantJavaTimeCounts() {
        Random random = new Random(4);
        byte[] text = new byte[40];
        LocalDate last = LocalDate.of(9999, 12, 31);
        for (LocalDate date = LocalDate.of(0, 1, 1); !date.isAfter(last); date = date.plusDays(1)) {
            LocalTime time = LocalTime.ofSecondOfDay(random.nextInt(86_400));
            int offsetMinutes = random.nextInt(-1439, 1440);
            int end = DateTimeFormat.STANDARD.write(
                    text, 0, date.getYear(), date.getMonthValue(), date.getDayOfMonth(), time.getHour(), time.getMinute(
                    ), time.getSecond(), 0, offsetMinutes * 60, false);
            OffsetDateTime instant = OffsetDateTime.of(LocalDateTime.of(date, time).minusMinutes(offsetMinutes),
                    ZoneOffset.UTC);
            assertTrue(DateTimeFormat.builder().min(instant).max(instant).build().isValid(text, 0, end),
                    () -> new String(text, 0, end, StandardCharsets.US_ASCII) + " is not at " + instant);
        }
    }

    /** Few enough values that bounds and values often meet, each one in several spellings. */
    private static <T> List<T> pool(Random random, Function<Random, String> text, Function<String, T> parse) {
        List<T> pool = new ArrayList<>();
        while (pool.size() < 60) {
            pool.add(parse.apply(text.apply(random)));
        }
        return pool;
    }

    private static Optional<Long> randomFractionDigits(Random random) {
        return random.nextInt(3) == 0 ? Optional.empty() : Optional.of((long) random.nextInt(12) - 1);
    }

    private static String randomDate(Random random) {
        return String.format("%04d-%02d-%02d", 2025 + random.nextInt(2), 1 + random.nextInt(2), 1 + random.nextInt(3));
    }

    private static String randomTime(Random random) {
        return String.format("%02d:%02d:00%s%s", random.nextInt(24), random.nextInt(2) * 30,
                List.of("", ".5", ".25", ".000000001").get(random.nextInt(4)), offset(random));
    }

    private static String randomDateTime(Random random) {
        return String.format("2026-01-%02dT%02d:%02d:00%s%s", 1 + random.nextInt(2), random.nextInt(24),
                random.nextInt(2) * 30, List.of("", ".5", ".25").get(random.nextInt(3)), offset(random));
    }

    private static String offset(Random random) {
        return List.of("Z", "+00:00", "-00:00", "+01:00", "-02:00", "+05:30", "+18:00", "-18:00", "+12:30", "+20:00",
                "-23:59", "+18:30").get(random.nextInt(12));
    }

    /** One draw of the four bounds, at most one per side, each set or not. */
    private record Bounds<T>(Optional<T> min, Optional<T> exclusiveMin, Optional<T> max, Optional<T> exclusiveMax) {

        static <T> Bounds<T> random(Random random, List<T> pool) {
            return new Bounds<>(draw(random, pool), draw(random, pool), draw(random, pool), draw(random, pool));
        }

        private static <T> Optional<T> draw(Random random, List<T> pool) {
            return random.nextInt(3) == 0 ? Optional.of(pool.get(random.nextInt(pool.size()))) : Optional.empty();
        }

        boolean coherent(Comparator<? super T> order, Optional<Long> fractionDigits) {
            if (min.isPresent() && exclusiveMin.isPresent() || max.isPresent() && exclusiveMax.isPresent()) {
                return false;
            }
            if (fractionDigits.filter(digits -> digits < 0 || digits > 9).isPresent()) {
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

        Optional<RegexDateTimeReads.Broken> judge(T value, Comparator<? super T> order) {
            return RegexDateTimeReads.judgeBounds(value, order, min, exclusiveMin, max, exclusiveMax);
        }
    }
}
