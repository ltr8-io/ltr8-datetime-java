package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every limit is refused as the limit kind of its family, with its figure and its index, through every entry point:
 * the format's {@code STANDARD} and the format, whole, over a range and over octets, the throwing refusal and a
 * caller's own.
 */
class LimitTest {

    /** What a refusal is, whichever entry point answered it. */
    private record Limited(Enum<?> limit, long bound, int index) {
    }

    /** What a caller's refusal answers for a limit: the exception carries what the refusal was handed. */
    private static final class Answered extends RuntimeException {

        private final Limited limited;

        Answered(Enum<?> limit, long bound, int index) {
            super(null, null, false, false);
            this.limited = new Limited(limit, bound, index);
        }
    }

    private static RuntimeException notALimit() {
        return new IllegalStateException("a refusal of another kind");
    }

    private static final TimeFormat.ReadRefusal TIME_REFUSAL = new TimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return notALimit();
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return notALimit();
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound) {
            return notALimit();
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, TimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return new Answered(limit, bound, index);
        }
    };

    private static final DateTimeFormat.ReadRefusal DATE_TIME_REFUSAL = new DateTimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return notALimit();
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return notALimit();
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DateTimeFormat format, long bound) {
            return notALimit();
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return new Answered(limit, bound, index);
        }
    };

    private static final DurationFormat.ReadRefusal DURATION_REFUSAL = new DurationFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return notALimit();
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return notALimit();
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return notALimit();
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DurationFormat format, long bound) {
            return notALimit();
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return new Answered(limit, bound, index);
        }
    };

    private static final PeriodFormat.ReadRefusal PERIOD_REFUSAL = new PeriodFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return notALimit();
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return notALimit();
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return notALimit();
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return new Answered(limit, bound, index);
        }
    };

    enum Format {
        TIME, DATE_TIME, DURATION, PERIOD;

        Object standard(CharSequence text, int from, int to) {
            return switch (this) {
                case TIME -> TimeFormat.STANDARD.readOffsetTime(text, from, to);
                case DATE_TIME -> DateTimeFormat.STANDARD.readOffsetDateTime(text, from, to);
                case DURATION -> DurationFormat.STANDARD.readDuration(text, from, to);
                case PERIOD -> PeriodFormat.STANDARD.readPeriod(text, from, to);
            };
        }

        Object standard(byte[] text, int from, int to) {
            return switch (this) {
                case TIME -> TimeFormat.STANDARD.readOffsetTime(text, from, to);
                case DATE_TIME -> DateTimeFormat.STANDARD.readOffsetDateTime(text, from, to);
                case DURATION -> DurationFormat.STANDARD.readDuration(text, from, to);
                case PERIOD -> PeriodFormat.STANDARD.readPeriod(text, from, to);
            };
        }

        Object any(CharSequence text, int from, int to) {
            return switch (this) {
                case TIME -> TimeFormat.STANDARD.readOffsetTime(text, from, to);
                case DATE_TIME -> DateTimeFormat.STANDARD.readOffsetDateTime(text, from, to);
                case DURATION -> DurationFormat.STANDARD.readDuration(text, from, to);
                case PERIOD -> PeriodFormat.STANDARD.readPeriod(text, from, to);
            };
        }

        /** A format built with a caller's refusal that answers a limit with what it is handed, and fails any other. */
        Object reading(CharSequence text, int from, int to) {
            try {
                return switch (this) {
                    case TIME -> TimeFormat.builder().readRefusal(TIME_REFUSAL).build().readValue(text, from, to,
                            (h, m, s, n, o, u) -> "a time");
                    case DATE_TIME -> DateTimeFormat.builder().readRefusal(DATE_TIME_REFUSAL).build().readValue(text,
                            from, to, (y, mo, d, h, m, s, n, o, u) -> "a date-time");
                    case DURATION -> DurationFormat.builder().readRefusal(DURATION_REFUSAL).build().readValue(text,
                            from, to, (seconds, nano) -> "a duration");
                    case PERIOD -> PeriodFormat.builder().readRefusal(PERIOD_REFUSAL).build().readValue(text, from,
                            to, months -> "a period");
                };
            } catch (Answered answered) {
                return answered.limited;
            }
        }

        boolean tryParses(CharSequence text) {
            return switch (this) {
                case TIME -> TimeFormat.STANDARD.tryReadOffsetTime(text).isPresent();
                case DATE_TIME -> DateTimeFormat.STANDARD.tryReadOffsetDateTime(text).isPresent();
                case DURATION -> DurationFormat.STANDARD.tryReadDuration(text).isPresent();
                case PERIOD -> PeriodFormat.STANDARD.tryReadPeriod(text).isPresent();
            };
        }

        boolean isValid(CharSequence text) {
            return switch (this) {
                case TIME -> TimeFormat.STANDARD.isValid(text);
                case DATE_TIME -> DateTimeFormat.STANDARD.isValid(text);
                case DURATION -> DurationFormat.STANDARD.isValid(text);
                case PERIOD -> PeriodFormat.STANDARD.isValid(text);
            };
        }
    }

    static Stream<Arguments> limits() {
        return Stream.of(
                Arguments.of(Format.TIME, "12:00:00.0000000000Z", DateTimeLimitException.Limit.FRACTION_LENGTH, 9, 18),
                Arguments.of(Format.TIME, "24:00:00.1234567890Z", DateTimeLimitException.Limit.FRACTION_LENGTH, 9, 18),
                Arguments.of(Format.DATE_TIME, "2026-01-01T00:00:00.1234567890Z",
                        DateTimeLimitException.Limit.FRACTION_LENGTH, 9, 29),
                Arguments.of(Format.DATE_TIME, "2026-02-30T00:00:00.1234567890Z",
                        DateTimeLimitException.Limit.FRACTION_LENGTH, 9, 29),
                Arguments.of(Format.DURATION, "PT0.1234567890S", SpanLimitException.Limit.FRACTION_LENGTH, 9, 13),
                Arguments.of(Format.DURATION, "P99999999999999999999DT0.0000000000S",
                        SpanLimitException.Limit.FRACTION_LENGTH, 9, 34),
                Arguments.of(Format.DURATION, "PT9223372036.854775808S", SpanLimitException.Limit.MAGNITUDE,
                        Long.MAX_VALUE, 2),
                Arguments.of(Format.DURATION, "-P106752D", SpanLimitException.Limit.MAGNITUDE, Long.MAX_VALUE, 2),
                Arguments.of(Format.DURATION, "P106751DT23H47M16.854775808S", SpanLimitException.Limit.MAGNITUDE,
                        Long.MAX_VALUE, 15),
                Arguments.of(Format.DURATION, "P106751DT24H", SpanLimitException.Limit.MAGNITUDE, Long.MAX_VALUE, 9),
                Arguments.of(Format.DURATION, "PT99999999999999999999999H", SpanLimitException.Limit.MAGNITUDE,
                        Long.MAX_VALUE, 2),
                Arguments.of(Format.DURATION, "PT99999999H1M", SpanLimitException.Limit.MAGNITUDE, Long.MAX_VALUE, 2),
                Arguments.of(Format.PERIOD, "P2147483648M", SpanLimitException.Limit.MONTHS_RANGE,
                        (long) Integer.MAX_VALUE, 1),
                Arguments.of(Format.PERIOD, "-P2147483649M", SpanLimitException.Limit.MONTHS_RANGE,
                        (long) Integer.MIN_VALUE, 2),
                Arguments.of(Format.PERIOD, "P178956970Y8M", SpanLimitException.Limit.MONTHS_RANGE,
                        (long) Integer.MAX_VALUE, 11),
                Arguments.of(Format.PERIOD, "P178956971Y1M", SpanLimitException.Limit.MONTHS_RANGE,
                        (long) Integer.MAX_VALUE, 1),
                Arguments.of(Format.PERIOD, "-P99999999999999999999Y", SpanLimitException.Limit.MONTHS_RANGE,
                        (long) Integer.MIN_VALUE, 2));
    }

    @Test
    void theTableCoversEveryLimit() {
        Set<Enum<?>> covered = new HashSet<>();
        limits().forEach(arguments -> covered.add((Enum<?>) arguments.get()[2]));
        Set<Enum<?>> every = new HashSet<>(EnumSet.allOf(DateTimeLimitException.Limit.class));
        every.addAll(EnumSet.allOf(SpanLimitException.Limit.class));
        assertEquals(every, covered);
    }

    @ParameterizedTest
    @MethodSource("limits")
    void everyEntryPointRefusesALimitAsTheLimitKindWithItsBoundAndIndex(Format format, String text, Enum<?> limit,
            long bound, int index) {
        Limited expected = new Limited(limit, bound, index);
        Limited shifted = new Limited(limit, bound, index + 2);
        String buffer = "P1" + text + "D-";
        byte[] octets = buffer.getBytes(StandardCharsets.UTF_8);
        int to = 2 + text.length();
        assertEquals(expected, thrown(() -> format.standard(text, 0, text.length())), "STANDARD");
        assertEquals(shifted, thrown(() -> format.standard(buffer, 2, to)), "STANDARD over a range");
        assertEquals(shifted, thrown(() -> format.standard(octets, 2, to)), "STANDARD over octets");
        assertEquals(expected, thrown(() -> format.any(text, 0, text.length())), "the format");
        assertEquals(shifted, thrown(() -> format.any(buffer, 2, to)), "the format over a range");
        assertEquals(expected, format.reading(text, 0, text.length()), "a caller's refusal");
        assertEquals(shifted, format.reading(buffer, 2, to), "a caller's refusal over a range");
        assertFalse(format.tryParses(text));
        assertFalse(format.isValid(text));
    }

    @ParameterizedTest
    @MethodSource("limits")
    void theMessageNamesTheIndexAndTheBound(Format format, String text, Enum<?> limit, long bound, int index) {
        String message = assertThrows(IllegalArgumentException.class, () -> format.standard(text, 0, text.length()))
                .getMessage();
        assertTrue(Pattern.compile("\\bindex " + index + "\\b").matcher(message).find(), message);
        assertTrue(Pattern.compile("(^|[^0-9-])" + bound + "\\b").matcher(message).find(), message);
    }

    /** A switch over the base with no {@code default}: the compiler holds it to every kind the base permits. */
    @Test
    void aSwitchOverEachBaseNeedsNoDefault() {
        assertEquals("limit", kind(assertThrows(DateTimeParserException.class,
                () -> TimeFormat.STANDARD.readOffsetTime("12:00:00.0000000000Z"))));
        assertEquals("syntax", kind(
                assertThrows(DateTimeParserException.class, () -> DateFormat.STANDARD.readLocalDate("2026-13-01"))));
        assertEquals("constraint", kind(assertThrows(DateTimeParserException.class,
                () -> TimeFormat.builder().fractionDigits(0).build().readOffsetTime("12:00:00.5Z"))));
        assertEquals("constraint", kind(assertThrows(DateTimeParserException.class,
                () -> EpochSecondsFormat.STANDARD.readInstant("253402300800"))));
        assertEquals("syntax", kind(
                assertThrows(DateTimeParserException.class, () -> EpochSecondsFormat.STANDARD.readInstant("007"))));
        assertEquals("limit", kind(
                assertThrows(SpanParserException.class, () -> PeriodFormat.STANDARD.readPeriod("P2147483648M"))));
        assertEquals("syntax", kind(
                assertThrows(SpanParserException.class, () -> DurationFormat.STANDARD.readDuration("P1M"))));
        assertEquals("constraint", kind(assertThrows(SpanParserException.class,
                () -> DurationFormat.STANDARD.readDuration("PT" + "0".repeat(64) + "1S"))));
    }

    private static String kind(DateTimeParserException refusal) {
        return switch (refusal) {
            case DateTimeSyntaxException e -> "syntax";
            case DateConstraintException e -> "constraint";
            case TimeConstraintException e -> "constraint";
            case DateTimeConstraintException e -> "constraint";
            case EpochSecondsConstraintException e -> "constraint";
            case DateTimeLimitException e -> "limit";
        };
    }

    private static String kind(SpanParserException refusal) {
        return switch (refusal) {
            case SpanSyntaxException e -> "syntax";
            case DurationConstraintException e -> "constraint";
            case PeriodConstraintException e -> "constraint";
            case SpanLimitException e -> "limit";
        };
    }

    private static Limited thrown(Supplier<?> read) {
        try {
            read.get();
            return null;
        } catch (DateTimeLimitException e) {
            return new Limited(e.limit(), e.bound(), e.index());
        } catch (SpanLimitException e) {
            return new Limited(e.limit(), e.bound(), e.index());
        }
    }
}
