package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * The formats: a write appends what the same format's read gives back as the same value, over generated values and
 * several formats of each type; a refused read or write throws what the format's refusal answers, handed what the
 * library's own refusal is handed, and a refused write appends nothing; {@code isValid} and {@code tryRead} call
 * neither refusal; and a part no read hands a value function is a caller's error.
 */
class FormatTest {

    private static final int VALUES = 2_000;
    private static final long SEED = 0x5EED_DA7EL;
    private static final int MOST_OFFSET_MINUTES = 23 * 60 + 59;
    private static final int MOST_ZONE_OFFSET_MINUTES = 18 * 60;
    private static final long LONGEST_NANOS = Long.MAX_VALUE;

    private record DateFields(int year, int month, int day) {
    }

    private record TimeFields(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
    }

    private record DateTimeFields(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset) {
    }

    private record DurationFields(long seconds, int nano) {
    }

    // Round trips over generated values.

    @Test
    void aDateWrittenReadsBackTheSameDate() {
        SplittableRandom random = new SplittableRandom(SEED);
        List<DateFormat> formats = List.of(DateFormat.STANDARD, DateFormat.builder().min(LocalDate.of(0, 1, 1))
                .max(LocalDate.of(9999, 12, 31)).build());
        for (int i = 0; i < VALUES; i++) {
            int year = random.nextInt(10_000);
            int month = 1 + random.nextInt(12);
            int day = 1 + random.nextInt(DateTimeGrammar.lengthOfMonth(year, month));
            LocalDate date = LocalDate.of(year, month, day);
            for (DateFormat f : formats) {
                StringBuilder sink = new StringBuilder("on ");
                f.write(sink, date);
                String text = sink.substring(3);
                assertEquals(Written.date(date), text);
                assertEquals(date, f.readLocalDate(sink, 3, sink.length()));
                assertEquals(new DateFields(year, month, day), f.readValue(text, DateFields::new));
                assertEquals(text, written(s -> f.write(s, year, month, day)));
                assertEquals(text, f.readString(text));
                assertEquals(text, written(s -> f.write(s, text)));
            }
        }
    }

    @Test
    void aTimeWrittenReadsBackTheSameTime() {
        SplittableRandom random = new SplittableRandom(SEED);
        List<TimeFormat> formats = List.of(TimeFormat.STANDARD, TimeFormat.builder().zReading(ZReading.RFC_3339).build(),
                TimeFormat.builder().fractionDigits(9).build());
        for (int i = 0; i < VALUES; i++) {
            TimeFields t = time(random);
            for (TimeFormat f : formats) {
                String text = written(s -> f.write(s, t.hour(), t.minute(), t.second(), t.nano(), t.offsetSeconds(),
                        t.unknownOffset()));
                assertEquals(t, f.readValue(text, TimeFields::new), text);
                assertEquals(text, f.readString(text));
                assertEquals(text, written(s -> f.write(s, text)));
                if (Math.abs(t.offsetSeconds()) <= MOST_ZONE_OFFSET_MINUTES * 60) {
                    OffsetTime value = Times.of(t.hour(), t.minute(), t.second(), t.nano(), t.offsetSeconds(),
                            t.unknownOffset());
                    ZeroOffset zero = t.unknownOffset() ? ZeroOffset.UNKNOWN : ZeroOffset.KNOWN;
                    assertEquals(text, written(s -> f.write(s, value, zero)));
                    if (t.offsetSeconds() != 0 || zero == f.zeroOffset()) {
                        assertEquals(text, written(s -> f.write(s, value)));
                    }
                    assertEquals(value, f.readOffsetTime(text));
                    if (f.zReading() == ZReading.RFC_9557) {
                        assertEquals(Written.time(value, zero), text);
                    }
                }
            }
        }
    }

    @Test
    void aDateTimeWrittenReadsBackTheSameDateTime() {
        SplittableRandom random = new SplittableRandom(SEED);
        List<DateTimeFormat> formats = List.of(DateTimeFormat.STANDARD,
                DateTimeFormat.builder().zReading(ZReading.RFC_3339).build(),
                DateTimeFormat.builder().min(OffsetDateTime.of(0, 1, 2, 0, 0, 0, 0, ZoneOffset.UTC))
                        .max(OffsetDateTime.of(9999, 12, 30, 0, 0, 0, 0, ZoneOffset.UTC)).build());
        for (int i = 0; i < VALUES; i++) {
            int year = 1 + random.nextInt(9998);
            int month = 1 + random.nextInt(12);
            int day = 1 + random.nextInt(DateTimeGrammar.lengthOfMonth(year, month));
            TimeFields t = time(random);
            DateTimeFields d = new DateTimeFields(year, month, day, t.hour(), t.minute(), t.second(), t.nano(),
                    t.offsetSeconds(), t.unknownOffset());
            for (DateTimeFormat f : formats) {
                String text = written(s -> f.write(s, year, month, day, t.hour(), t.minute(), t.second(), t.nano(),
                        t.offsetSeconds(), t.unknownOffset()));
                assertEquals(d, f.readValue(text, DateTimeFields::new), text);
                assertEquals(text, written(s -> f.write(s, text)));
                if (Math.abs(t.offsetSeconds()) <= MOST_ZONE_OFFSET_MINUTES * 60) {
                    OffsetDateTime value = DateTimes.of(year, month, day, t.hour(), t.minute(), t.second(), t.nano(),
                            t.offsetSeconds(), t.unknownOffset());
                    ZeroOffset zero = t.unknownOffset() ? ZeroOffset.UNKNOWN : ZeroOffset.KNOWN;
                    assertEquals(text, written(s -> f.write(s, value, zero)));
                    if (t.offsetSeconds() != 0 || zero == f.zeroOffset()) {
                        assertEquals(text, written(s -> f.write(s, value)));
                    }
                    assertEquals(value, f.readOffsetDateTime(text));
                    if (f.zReading() == ZReading.RFC_9557) {
                        assertEquals(Written.dateTime(value, zero), text);
                    }
                }
            }
        }
    }

    /**
     * A write given no {@link ZeroOffset} spells an offset of zero as the format's, the unknown offset unless the
     * builder says otherwise, under the format's {@link ZReading}; a write given one uses it; no read changes.
     */
    @Test
    void aZeroOffsetIsTheFormatsWhereAWriteIsGivenNone() {
        OffsetTime utc = OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC);
        OffsetTime east = OffsetTime.of(10, 0, 0, 0, ZoneOffset.ofHours(1));
        OffsetDateTime at = OffsetDateTime.of(2026, 1, 31, 10, 0, 0, 0, ZoneOffset.UTC);
        assertEquals(ZeroOffset.UNKNOWN, TimeFormat.STANDARD.zeroOffset());
        assertEquals(ZeroOffset.UNKNOWN, DateTimeFormat.STANDARD.zeroOffset());
        for (ZReading reading : ZReading.values()) {
            for (ZeroOffset zero : ZeroOffset.values()) {
                TimeFormat time = TimeFormat.builder().zReading(reading).zeroOffset(zero).build();
                DateTimeFormat dateTime = DateTimeFormat.builder().zReading(reading).zeroOffset(zero).build();
                String what = reading + " " + zero;
                assertEquals(zero, time.zeroOffset(), what);
                String text = written(s -> time.write(s, utc));
                assertEquals(written(s -> time.write(s, utc, zero)), text, what);
                assertEquals(zero == ZeroOffset.UNKNOWN, time.<Boolean>readValue(text, (h, m, sec, n, o, u) -> u),
                        what);
                assertEquals("10:00:00+01:00", written(s -> time.write(s, east)), what);
                ZeroOffset other = zero == ZeroOffset.KNOWN ? ZeroOffset.UNKNOWN : ZeroOffset.KNOWN;
                assertEquals(written(s -> TimeFormat.builder().zReading(reading).build().write(s, utc, other)),
                        written(s -> time.write(s, utc, other)), what);
                String dateTimeText = written(s -> dateTime.write(s, at));
                assertEquals("2026-01-31T" + text, dateTimeText, what);
                assertEquals(zero == ZeroOffset.UNKNOWN, dateTime.<Boolean>readValue(dateTimeText,
                        (y, mo, d, h, mi, sec, n, o, u) -> u), what);
                for (String read : List.of("10:00:00Z", "10:00:00+00:00", "10:00:00-00:00", "10:00:00z")) {
                    TimeFormat plain = TimeFormat.builder().zReading(reading).build();
                    assertEquals(plain.<Boolean>readValue(read, (h, m, sec, n, o, u) -> u),
                            time.<Boolean>readValue(read, (h, m, sec, n, o, u) -> u), what + " " + read);
                }
            }
        }
        assertEquals("10:00:00Z", written(s -> TimeFormat.STANDARD.write(s, utc)));
        assertEquals("10:00:00-00:00", written(s -> TimeFormat.builder().zReading(ZReading.RFC_3339).build()
                .write(s, utc)));
        assertEquals("10:00:00+00:00", written(s -> TimeFormat.builder().zeroOffset(ZeroOffset.KNOWN).build()
                .write(s, utc)));
        assertEquals("10:00:00Z", written(s -> TimeFormat.builder().zReading(ZReading.RFC_3339)
                .zeroOffset(ZeroOffset.KNOWN).build().write(s, utc)));
        assertEquals("zeroOffset", assertThrows(NullPointerException.class,
                () -> TimeFormat.builder().zeroOffset(null)).getMessage());
        assertEquals("zeroOffset", assertThrows(NullPointerException.class,
                () -> DateTimeFormat.builder().zeroOffset(null)).getMessage());
        assertEquals("time", assertThrows(NullPointerException.class,
                () -> TimeFormat.STANDARD.write(new StringBuilder(), (OffsetTime) null)).getMessage());
    }

    @Test
    void aDurationWrittenReadsBackAnEqualDuration() {
        SplittableRandom random = new SplittableRandom(SEED);
        List<DurationFormat> formats = List.of(DurationFormat.STANDARD, DurationFormat.builder().maxLength(40).build(),
                DurationFormat.builder().min(Duration.ofNanos(Long.MIN_VALUE + 1)).build());
        for (int i = 0; i < VALUES; i++) {
            long nanos = switch (random.nextInt(3)) {
                case 0 -> random.nextLong(-LONGEST_NANOS, LONGEST_NANOS);
                case 1 -> random.nextLong(-86_400_000_000_000L, 86_400_000_000_000L);
                default -> random.nextLong(-3_600L, 3_600L) * 1_000_000_000L;
            };
            Duration value = Duration.ofNanos(nanos);
            for (DurationFormat f : formats) {
                String text = written(s -> f.write(s, value));
                assertEquals(Written.duration(value), text);
                assertEquals(value, f.readDuration(text));
                assertEquals(new DurationFields(value.getSeconds(), value.getNano()),
                        f.readValue(text, DurationFields::new));
                assertEquals(text, written(s -> f.write(s, value.getSeconds(), value.getNano())));
                assertEquals(text, written(s -> f.write(s, text)));
            }
        }
    }

    @Test
    void aPeriodWrittenReadsBackTheSameMonths() {
        SplittableRandom random = new SplittableRandom(SEED);
        List<PeriodFormat> formats = List.of(PeriodFormat.STANDARD, PeriodFormat.builder().maxLength(20).build());
        for (int i = 0; i < VALUES; i++) {
            int months = random.nextBoolean() ? random.nextInt() : random.nextInt(-1200, 1200);
            Period value = Period.ofMonths(months);
            for (PeriodFormat f : formats) {
                String text = written(s -> f.write(s, value));
                assertEquals(Written.period(value), text);
                assertEquals(value.normalized(), f.readPeriod(text));
                assertEquals(Integer.valueOf(months), f.<Integer>readValue(text, m -> m));
                assertEquals(text, written(s -> f.write(s, months)));
                assertEquals(text, written(s -> f.write(s, text)));
            }
        }
    }

    @Test
    void aCountWrittenReadsBackTheSameCount() {
        SplittableRandom random = new SplittableRandom(SEED);
        EpochSecondsFormat widest = EpochSecondsFormat.builder().min(-EpochSecondsGrammar.WIDEST)
                .max(EpochSecondsGrammar.WIDEST).build();
        EpochSecondsFormat padded = EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(15)
                .min(-EpochSecondsGrammar.WIDEST).max(EpochSecondsGrammar.WIDEST).build();
        for (int i = 0; i < VALUES; i++) {
            long seconds = random.nextLong(-EpochSecondsGrammar.WIDEST, EpochSecondsGrammar.WIDEST + 1);
            long within = random.nextLong(EpochSecondsGrammar.LEAST_DEFAULT, EpochSecondsGrammar.GREATEST_DEFAULT + 1);
            for (EpochSecondsFormat f : List.of(widest, padded)) {
                String text = written(s -> f.write(s, seconds));
                assertEquals(EpochSeconds.text(seconds), text);
                assertEquals(seconds, f.readLong(text));
                assertEquals(Instant.ofEpochSecond(seconds), f.readInstant(text));
                assertEquals(text, written(s -> f.write(s, Instant.ofEpochSecond(seconds))));
                assertEquals(text, written(s -> f.write(s, text)));
            }
            String text = written(s -> EpochSecondsFormat.STANDARD.write(s, within));
            assertEquals(within, EpochSecondsFormat.STANDARD.readLong(text));
        }
        // A text led by zeros is read as given, and its count written without them.
        assertEquals("007", padded.readString("007"));
        assertEquals("7", written(s -> padded.write(s, padded.readLong("007"))));
        assertEquals("007", written(s -> padded.write(s, "007")));
    }

    private static TimeFields time(SplittableRandom random) {
        int offsetMinutes = switch (random.nextInt(4)) {
            case 0 -> 0;
            case 1 -> random.nextInt(-MOST_ZONE_OFFSET_MINUTES, MOST_ZONE_OFFSET_MINUTES + 1);
            case 2 -> random.nextInt(-MOST_OFFSET_MINUTES, MOST_OFFSET_MINUTES + 1);
            default -> 60 * random.nextInt(-12, 13);
        };
        int nano = switch (random.nextInt(3)) {
            case 0 -> 0;
            case 1 -> random.nextInt(1000) * 1_000_000;
            default -> random.nextInt(1_000_000_000);
        };
        return new TimeFields(random.nextInt(24), random.nextInt(60), random.nextInt(60), nano, offsetMinutes * 60,
                offsetMinutes == 0 && random.nextBoolean());
    }

    // A refusal is handed what the library's own is handed, and a refused write appends nothing.

    /** What a caller's refusal answers: the exception that names the method called and what it was handed. */
    private static final class Answered extends RuntimeException {
        Answered(String what) {
            super(what, null, false, false);
        }
    }

    private static final DateFormat.ReadRefusal DATE_READ = new DateFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new Answered("syntax " + text.subSequence(from, to) + " " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return new Answered("constraint " + text.subSequence(from, to) + " " + constraint + " " + year + "-"
                    + month + "-" + day);
        }
    };

    private static final DateFormat.WriteRefusal DATE_WRITE = new DateFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new Answered("syntax " + text + " " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " text " + text);
        }

        @Override
        public RuntimeException constraint(LocalDate date, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " date " + date);
        }

        @Override
        public RuntimeException constraint(int year, int month, int day, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " parts " + year + "-" + month + "-" + day);
        }

        @Override
        public RuntimeException unwritable(LocalDate date, DateFormat format, DateTimeTextException.Reason reason) {
            return new Answered("unwritable " + reason + " date " + date);
        }

        @Override
        public RuntimeException unwritable(int year, int month, int day, DateFormat format,
                DateTimeTextException.Reason reason) {
            return new Answered("unwritable " + reason + " parts " + year + "-" + month + "-" + day);
        }
    };

    @Test
    void aDateRefusalIsHandedWhatTheLibrarysIs() {
        DateFormat f = DateFormat.builder().min(LocalDate.of(2026, 1, 1)).readRefusal(DATE_READ)
                .writeRefusal(DATE_WRITE).build();
        DateTimeSyntaxException thrown = assertThrows(DateTimeSyntaxException.class,
                () -> DateFormat.STANDARD.readLocalDate("2026-02-30"));
        assertAnswered("syntax 2026-02-30 " + thrown.reason() + " " + (thrown.index() + 3),
                () -> f.readLocalDate("on 2026-02-30;", 3, 13));
        assertAnswered("constraint 2025-12-31 MIN 2025-12-31", () -> f.readValue("2025-12-31", DateFields::new));
        assertAnswered("syntax 2026-02-30 " + thrown.reason() + " " + thrown.index(), () -> f.write(new StringBuilder(),
                "2026-02-30"));
        assertRefusedWrite("constraint MIN date 2025-12-31", s -> f.write(s, LocalDate.of(2025, 12, 31)));
        assertRefusedWrite("constraint MIN parts 2025-12-31", s -> f.write(s, 2025, 12, 31));
        assertRefusedWrite("constraint MIN parts 2025-12-31", s -> f.write(new byte[10], 0, 2025, 12, 31));
        assertRefusedWrite("constraint MIN text 2025-12-31", s -> f.write(s, "2025-12-31"));
        assertRefusedWrite("unwritable YEAR date +10000-01-01", s -> f.write(s, LocalDate.of(10_000, 1, 1)));
        assertRefusedWrite("unwritable YEAR parts -1-1-1", s -> f.write(s, -1, 1, 1));
        DateTimeTextException year = assertThrows(DateTimeTextException.class,
                () -> DateFormat.STANDARD.write(new StringBuilder(), LocalDate.of(-1, 1, 1)));
        assertEquals(DateTimeTextException.Reason.YEAR, year.reason());
        DateConstraintException min = assertThrows(DateConstraintException.class,
                () -> DateFormat.builder().min(LocalDate.of(2026, 1, 1)).build().write(new StringBuilder(), 2025, 1, 1));
        assertEquals(DateConstraintException.Constraint.MIN, min.constraint());
    }

    private static final TimeFormat.ReadRefusal TIME_READ = new TimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new Answered("syntax " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return new Answered("constraint " + constraint + " " + new TimeFields(hour, minute, second, nano,
                    offsetSeconds, unknownOffset));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, TimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return new Answered("limit " + limit + " " + bound + " " + index);
        }
    };

    private static final TimeFormat.WriteRefusal TIME_WRITE = new TimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new Answered("syntax " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " text " + text);
        }

        @Override
        public RuntimeException constraint(OffsetTime time, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " time " + time);
        }

        @Override
        public RuntimeException constraint(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, TimeConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " parts " + new TimeFields(hour, minute, second, nano,
                    offsetSeconds, unknownOffset));
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return new Answered("limit " + limit + " " + bound + " " + index);
        }

        @Override
        public RuntimeException unwritable(OffsetTime time, TimeFormat format, DateTimeTextException.Reason reason) {
            return new Answered("unwritable " + reason + " time " + time);
        }

        @Override
        public RuntimeException unwritable(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, DateTimeTextException.Reason reason) {
            return new Answered("unwritable " + reason + " parts " + new TimeFields(hour, minute, second, nano,
                    offsetSeconds, unknownOffset));
        }
    };

    @Test
    void aTimeRefusalIsHandedWhatTheLibrarysIs() {
        TimeFormat f = TimeFormat.builder().fractionDigits(3).readRefusal(TIME_READ).writeRefusal(TIME_WRITE).build();
        String tenDigits = "10:00:00.1234567890Z";
        DateTimeLimitException limit = assertThrows(DateTimeLimitException.class,
                () -> TimeFormat.STANDARD.readOffsetTime(tenDigits));
        assertAnswered("limit FRACTION_LENGTH 9 " + limit.index(), () -> f.readOffsetTime(tenDigits));
        assertAnswered("limit FRACTION_LENGTH 9 " + limit.index(), () -> f.write(new StringBuilder(), tenDigits));
        DateTimeSyntaxException syntax = assertThrows(DateTimeSyntaxException.class,
                () -> TimeFormat.STANDARD.readOffsetTime("10:00:60Z"));
        assertAnswered("syntax " + syntax.reason() + " " + syntax.index(), () -> f.readOffsetTime("10:00:60Z"));
        assertAnswered("constraint FRACTION_DIGITS " + new TimeFields(10, 0, 0, 123_400_000, 0, true),
                () -> f.readOffsetTime("10:00:00.1234Z"));
        assertRefusedWrite("constraint FRACTION_DIGITS parts " + new TimeFields(10, 0, 0, 123_400_000, 0, false),
                s -> f.write(s, 10, 0, 0, 123_400_000, 0, false));
        OffsetTime fraction = OffsetTime.of(10, 0, 0, 123_400_000, ZoneOffset.UTC);
        assertRefusedWrite("constraint FRACTION_DIGITS time " + fraction, s -> f.write(s, fraction));
        assertRefusedWrite("constraint FRACTION_DIGITS text 10:00:00.1234Z", s -> f.write(s, "10:00:00.1234Z"));
        assertRefusedWrite("unwritable OFFSET_SECONDS parts " + new TimeFields(10, 0, 0, 0, 3_601, false),
                s -> f.write(s, 10, 0, 0, 0, 3_601, false));
        OffsetTime seconds = OffsetTime.of(10, 0, 0, 0, ZoneOffset.ofTotalSeconds(3_601));
        assertRefusedWrite("unwritable OFFSET_SECONDS time " + seconds, s -> f.write(s, seconds, ZeroOffset.KNOWN));
    }

    private static final DurationFormat.ReadRefusal DURATION_READ = new DurationFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return new Answered("syntax " + reason + " " + index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " " + bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            return new Answered("constraint " + constraint + " " + seconds + " " + nano);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return new Answered("limit " + limit + " " + bound + " " + index);
        }
    };

    private static final DurationFormat.WriteRefusal DURATION_WRITE = new DurationFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return new Answered("syntax " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " text " + text);
        }

        @Override
        public RuntimeException constraint(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " duration " + duration);
        }

        @Override
        public RuntimeException constraint(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " parts " + seconds + " " + nano);
        }

        @Override
        public RuntimeException length(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " text " + text + " " + bound);
        }

        @Override
        public RuntimeException length(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " duration " + duration + " " + bound);
        }

        @Override
        public RuntimeException length(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " parts " + seconds + " " + nano + " " + bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return new Answered("limit " + limit + " " + bound + " " + index);
        }

        @Override
        public RuntimeException unwritable(Duration duration, DurationFormat format, SpanTextException.Reason reason) {
            return new Answered("unwritable " + reason + " duration " + duration);
        }

        @Override
        public RuntimeException unwritable(long seconds, int nano, DurationFormat format,
                SpanTextException.Reason reason) {
            return new Answered("unwritable " + reason + " parts " + seconds + " " + nano);
        }
    };

    @Test
    void aDurationRefusalIsHandedWhatTheLibrarysIs() {
        DurationFormat f = DurationFormat.builder().maxLength(8).multipleOf(Duration.ofMinutes(15))
                .readRefusal(DURATION_READ).writeRefusal(DURATION_WRITE).build();
        assertAnswered("length MAX_LENGTH 8", () -> f.readDuration("PT1H30M00S"));
        assertAnswered("constraint MULTIPLE_OF -600 0", () -> f.readDuration("-PT10M"));
        SpanSyntaxException syntax = assertThrows(SpanSyntaxException.class, () -> DurationFormat.STANDARD.readDuration(
                "PT1H1H"));
        assertAnswered("syntax " + syntax.reason() + " " + syntax.index(), () -> f.readValue("PT1H1H",
                DurationFields::new));
        assertAnswered("syntax " + syntax.reason() + " " + syntax.index(), () -> f.write(new StringBuilder(),
                "PT1H1H"));
        SpanLimitException limit = assertThrows(SpanLimitException.class,
                () -> DurationFormat.STANDARD.readDuration("PT9223372037S"));
        assertAnswered("limit MAGNITUDE " + Long.MAX_VALUE + " " + limit.index(), () -> DurationFormat.builder()
                .readRefusal(DURATION_READ).build().readDuration("PT9223372037S"));
        assertRefusedWrite("length MAX_LENGTH duration PT10000H15S 8",
                s -> f.write(s, Duration.ofSeconds(36_000_015)));
        assertRefusedWrite("constraint MULTIPLE_OF duration PT10M", s -> f.write(s, Duration.ofMinutes(10)));
        assertRefusedWrite("constraint MULTIPLE_OF parts 600 0", s -> f.write(s, 600, 0));
        assertRefusedWrite("constraint MULTIPLE_OF text PT10M", s -> f.write(s, "PT10M"));
        assertRefusedWrite("length MAX_LENGTH text PT1H30M00S 8", s -> f.write(s, "PT1H30M00S"));
        assertRefusedWrite("length MAX_LENGTH parts 36000015 0 8", s -> f.write(s, 36_000_015, 0));
        assertRefusedWrite("unwritable MAGNITUDE duration PT2562047H47M17S",
                s -> f.write(s, Duration.ofSeconds(9_223_372_037L)));
        assertRefusedWrite("unwritable MAGNITUDE parts " + Long.MIN_VALUE + " 0", s -> f.write(s, Long.MIN_VALUE, 0));
        SpanTextException magnitude = assertThrows(SpanTextException.class,
                () -> DurationFormat.STANDARD.write(new StringBuilder(), Duration.ofSeconds(Long.MAX_VALUE)));
        assertEquals(SpanTextException.Reason.MAGNITUDE, magnitude.reason());
        DurationConstraintException length = assertThrows(DurationConstraintException.class,
                () -> DurationFormat.builder().maxLength(3).build().write(new StringBuilder(), Duration.ofHours(1)));
        assertEquals(DurationConstraintException.Constraint.MAX_LENGTH, length.constraint());
        assertEquals(3, length.bound());
    }

    private static final PeriodFormat.WriteRefusal PERIOD_WRITE = new PeriodFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return new Answered("syntax " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " text " + text);
        }

        @Override
        public RuntimeException constraint(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " period " + period);
        }

        @Override
        public RuntimeException length(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " text " + text + " " + bound);
        }

        @Override
        public RuntimeException length(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " period " + period + " " + bound);
        }

        @Override
        public RuntimeException length(int months, PeriodFormat format, PeriodConstraintException.Constraint constraint,
                long bound) {
            return new Answered("length " + constraint + " months " + months + " " + bound);
        }

        @Override
        public RuntimeException constraint(int months, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " months " + months);
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return new Answered("limit " + limit + " " + bound + " " + index);
        }

        @Override
        public RuntimeException unwritable(Period period, PeriodFormat format, SpanTextException.Reason reason) {
            return new Answered("unwritable " + reason + " period " + period);
        }
    };

    @Test
    void aPeriodWriteRefusesWhatHasNoText() {
        PeriodFormat f = PeriodFormat.builder().min(Period.ZERO).writeRefusal(PERIOD_WRITE).build();
        assertRefusedWrite("unwritable DAYS period P1D", s -> f.write(s, Period.ofDays(1)));
        assertRefusedWrite("unwritable MONTHS_RANGE period P" + Integer.MAX_VALUE + "Y",
                s -> f.write(s, Period.ofYears(Integer.MAX_VALUE)));
        assertRefusedWrite("constraint MIN months -1", s -> f.write(s, -1));
        assertRefusedWrite("constraint MIN period P-1M", s -> f.write(s, Period.ofMonths(-1)));
        assertRefusedWrite("constraint MIN text -P1M", s -> f.write(s, "-P1M"));
        SpanLimitException limit = assertThrows(SpanLimitException.class,
                () -> PeriodFormat.STANDARD.readPeriod("P178956971Y"));
        assertRefusedWrite("limit MONTHS_RANGE " + Integer.MAX_VALUE + " " + limit.index(),
                s -> f.write(s, "P178956971Y"));
        SpanSyntaxException syntax = assertThrows(SpanSyntaxException.class, () -> PeriodFormat.STANDARD.readPeriod("P1D"));
        assertRefusedWrite("syntax " + syntax.reason() + " " + syntax.index(), s -> f.write(s, "P1D"));
        PeriodFormat longer = PeriodFormat.builder().minLength(4).writeRefusal(PERIOD_WRITE).build();
        assertRefusedWrite("length MIN_LENGTH months 12 4", s -> longer.write(s, 12));
        assertRefusedWrite("length MIN_LENGTH period P1Y 4", s -> longer.write(s, Period.ofYears(1)));
        assertRefusedWrite("length MIN_LENGTH text P1Y 4", s -> longer.write(s, "P1Y"));
    }

    private static final EpochSecondsFormat.WriteRefusal COUNT_WRITE = new EpochSecondsFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new Answered("syntax " + text + " " + reason + " " + index);
        }

        @Override
        public RuntimeException syntax(long seconds, EpochSecondsFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new Answered("syntax count " + seconds + " " + reason + " " + index);
        }

        @Override
        public RuntimeException syntax(Instant instant, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new Answered("syntax instant " + instant + " " + reason + " " + index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " text " + text);
        }

        @Override
        public RuntimeException constraint(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " count " + seconds);
        }

        @Override
        public RuntimeException length(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " text " + text + " " + bound);
        }

        @Override
        public RuntimeException length(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " count " + seconds + " " + bound);
        }

        @Override
        public RuntimeException length(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new Answered("length " + constraint + " instant " + instant + " " + bound);
        }

        @Override
        public RuntimeException constraint(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return new Answered("constraint " + constraint + " instant " + instant);
        }

        @Override
        public RuntimeException unwritable(Instant instant, EpochSecondsFormat format,
                EpochSecondsTextException.Reason reason) {
            return new Answered("unwritable " + reason + " instant " + instant);
        }
    };

    @Test
    void aCountWriteRefusesWhereItsReadWould() {
        EpochSecondsFormat f = EpochSecondsFormat.builder().maxDigits(3).minLength(2).writeRefusal(COUNT_WRITE)
                .build();
        assertRefusedWrite("syntax count 1000 DIGIT 3", s -> f.write(s, 1000));
        assertRefusedWrite("syntax count -1000 DIGIT 4", s -> f.write(s, -1000));
        assertRefusedWrite("syntax instant 1970-01-01T00:16:40Z DIGIT 3",
                s -> f.write(s, Instant.ofEpochSecond(1000)));
        assertRefusedWrite("length MIN_LENGTH count 7 2", s -> f.write(s, 7));
        assertRefusedWrite("length MIN_LENGTH instant 1970-01-01T00:00:07Z 2",
                s -> f.write(s, Instant.ofEpochSecond(7)));
        assertRefusedWrite("length MIN_LENGTH text 7 2", s -> f.write(s, "7"));
        assertRefusedWrite("unwritable FRACTION instant 1970-01-01T00:00:10.000000001Z",
                s -> f.write(s, Instant.ofEpochSecond(10, 1)));
        assertRefusedWrite("constraint MAX count " + (EpochSecondsGrammar.GREATEST_DEFAULT + 1),
                s -> EpochSecondsFormat.builder().writeRefusal(COUNT_WRITE).build()
                        .write(s, EpochSecondsGrammar.GREATEST_DEFAULT + 1));
        assertRefusedWrite("syntax 0010 DIGIT 1", s -> f.write(s, "0010"));
        assertEquals("10", written(s -> f.write(s, 10)));
        DateTimeSyntaxException digits = assertThrows(DateTimeSyntaxException.class,
                () -> EpochSecondsFormat.builder().maxDigits(3).build().write(new StringBuilder(), 1000));
        assertEquals(3, digits.index());
        EpochSecondsTextException fraction = assertThrows(EpochSecondsTextException.class,
                () -> EpochSecondsFormat.STANDARD.write(new StringBuilder(), Instant.ofEpochSecond(0, 1)));
        assertEquals(EpochSecondsTextException.Reason.FRACTION, fraction.reason());
    }

    // Neither refusal is called by isValid or a try read.

    private static <T> T never(Class<T> refusal) {
        return refusal.cast(java.lang.reflect.Proxy.newProxyInstance(refusal.getClassLoader(), new Class<?>[] {refusal},
                (proxy, method, arguments) -> {
                    throw new AssertionError(method.getName() + " was called");
                }));
    }

    @Test
    void isValidAndATryReadCallNeitherRefusal() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2026, 1, 1)).readRefusal(never(
                DateFormat.ReadRefusal.class)).writeRefusal(never(DateFormat.WriteRefusal.class)).build();
        for (String text : List.of("2026-02-30", "2025-12-31", "", "x")) {
            assertFalse(date.isValid(text));
            assertFalse(date.isValid(text.getBytes(StandardCharsets.UTF_8), 0, text.length()));
            assertEquals(Optional.empty(), date.tryReadLocalDate(text));
            assertEquals(Optional.empty(), date.tryReadValue(text, DateFields::new));
            assertEquals(Optional.empty(), date.tryReadString(text));
        }
        TimeFormat time = TimeFormat.builder().fractionDigits(0).readRefusal(never(TimeFormat.ReadRefusal.class))
                .writeRefusal(never(TimeFormat.WriteRefusal.class)).build();
        for (String text : List.of("10:00:00.5Z", "10:00:00.1234567890Z", "24:00:00Z")) {
            assertFalse(time.isValid(text));
            assertEquals(Optional.empty(), time.tryReadOffsetTime(text));
            assertEquals(Optional.empty(), time.tryReadValue(text, TimeFields::new));
            assertEquals(Optional.empty(), time.tryReadString(text));
        }
        DateTimeFormat dateTime = DateTimeFormat.builder().readRefusal(never(DateTimeFormat.ReadRefusal.class))
                .writeRefusal(never(DateTimeFormat.WriteRefusal.class)).build();
        assertEquals(Optional.empty(), dateTime.tryReadOffsetDateTime("2026-01-01T00:00:00"));
        assertFalse(dateTime.isValid("2026-01-01T00:00:00.1234567890Z"));
        DurationFormat duration = DurationFormat.builder().maxLength(6).readRefusal(never(
                DurationFormat.ReadRefusal.class)).writeRefusal(never(DurationFormat.WriteRefusal.class)).build();
        for (String text : List.of("PT1H30M", "PT1", "PT9223372037S")) {
            assertFalse(duration.isValid(text));
            assertEquals(Optional.empty(), duration.tryReadDuration(text));
            assertEquals(Optional.empty(), duration.tryReadValue(text, DurationFields::new));
            assertEquals(Optional.empty(), duration.tryReadString(text));
        }
        PeriodFormat period = PeriodFormat.builder().readRefusal(never(PeriodFormat.ReadRefusal.class))
                .writeRefusal(never(PeriodFormat.WriteRefusal.class)).build();
        assertEquals(Optional.empty(), period.tryReadPeriod("P1D"));
        assertFalse(period.isValid("P178956971Y"));
        EpochSecondsFormat count = EpochSecondsFormat.builder().readRefusal(never(EpochSecondsFormat.ReadRefusal.class))
                .writeRefusal(never(EpochSecondsFormat.WriteRefusal.class)).build();
        for (String text : List.of("007", "253402300800", "", "0".repeat(65))) {
            assertFalse(count.isValid(text));
            assertEquals(OptionalLong.empty(), count.tryReadLong(text));
            assertEquals(Optional.empty(), count.tryReadInstant(text));
            assertEquals(Optional.empty(), count.tryReadValue(text, s -> s));
            assertEquals(Optional.empty(), count.tryReadString(text));
        }
    }

    // The value function at the read, and what is the caller's error.

    @Test
    void aValueFunctionIsGivenAtTheReadAndItsNullIsANullPointerException() {
        assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.readValue("2026-01-31",
                (year, month, day) -> null));
        assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.tryReadValue("2026-01-31",
                (year, month, day) -> null));
        Object made = new Object();
        assertSame(made, PeriodFormat.STANDARD.readValue("P1M", months -> made));
        assertEquals(Optional.of(18), PeriodFormat.STANDARD.tryReadValue("P1Y6M", months -> months));
        assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.readValue("2026-01-31", null));
        assertThrows(NullPointerException.class, () -> DateFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> DateFormat.builder().writeRefusal(null));
        assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.write(null, LocalDate.EPOCH));
        assertThrows(NullPointerException.class, () -> DateFormat.STANDARD.write(new StringBuilder(), (String) null));
        assertThrows(NullPointerException.class, () -> TimeFormat.STANDARD.write(new StringBuilder(), OffsetTime.MIN,
                null));
        assertThrows(IndexOutOfBoundsException.class, () -> DateFormat.STANDARD.readString("2026-01-31", 2, 11));
    }

    @Test
    void aPartNoReadHandsAValueFunctionIsTheCallersError() {
        StringBuilder sink = new StringBuilder("ab");
        List<Executable> errors = List.of(
                () -> DateFormat.STANDARD.write(sink, 2026, 13, 1),
                () -> DateFormat.STANDARD.write(sink, 2026, 2, 29),
                () -> TimeFormat.STANDARD.write(sink, 24, 0, 0, 0, 0, false),
                () -> TimeFormat.STANDARD.write(sink, 10, 0, 0, 1_000_000_000, 0, false),
                () -> TimeFormat.STANDARD.write(sink, 10, 0, 0, 0, 3_600, true),
                () -> TimeFormat.STANDARD.write(sink, 10, 0, 0, 0, 24 * 3600, false),
                () -> DateTimeFormat.STANDARD.write(sink, 2026, 4, 31, 0, 0, 0, 0, 0, false),
                () -> DurationFormat.STANDARD.write(sink, 0, -1));
        for (Executable error : errors) {
            assertThrows(IllegalArgumentException.class, error);
            assertEquals("ab", sink.toString());
        }
        assertTrue(DateFormat.STANDARD.isValid("2024-02-29"));
    }

    private static String written(java.util.function.Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder();
        write.accept(sink);
        return sink.toString();
    }

    private static void assertAnswered(String expected, Executable read) {
        assertEquals(expected, assertThrows(Answered.class, read).getMessage());
    }

    private static void assertRefusedWrite(String expected, java.util.function.Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder("ab");
        assertEquals(expected, assertThrows(Answered.class, () -> write.accept(sink)).getMessage());
        assertEquals("ab", sink.toString(), expected);
    }

    private interface ByteWrite {
        int write(byte[] destination, int offset);
    }

    /**
     * A write of the parts into a {@code byte[]} writes what the same write appends to a {@code StringBuilder}, from
     * the offset, answers the index after it, and is refused as that write is, writing nothing; too little room is
     * refused before anything is written.
     */
    @Test
    void aWriteIntoOctetsIsTheWriteOfTheSamePartsUnderTheSameRefusals() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build();
        TimeFormat time = TimeFormat.builder().zReading(ZReading.RFC_3339).fractionDigits(3).build();
        DateTimeFormat dateTime = DateTimeFormat.builder().max(OffsetDateTime.parse("2030-01-01T00:00:00Z")).build();
        DurationFormat duration = DurationFormat.builder().max(Duration.ofHours(1)).build();
        PeriodFormat period = PeriodFormat.builder().max(Period.ofYears(2)).build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().min(0).build();
        StringBuilder sink = new StringBuilder();
        date.write(sink, 2026, 1, 31);
        octets(sink, (d, at) -> date.write(d, at, 2026, 1, 31));
        time.write(sink, 10, 15, 30, 250_000_000, 0, false);
        octets(sink, (d, at) -> time.write(d, at, 10, 15, 30, 250_000_000, 0, false));
        dateTime.write(sink, 2026, 1, 31, 10, 15, 30, 0, -19_800, false);
        octets(sink, (d, at) -> dateTime.write(d, at, 2026, 1, 31, 10, 15, 30, 0, -19_800, false));
        duration.write(sink, -90, 5);
        octets(sink, (d, at) -> duration.write(d, at, -90, 5));
        period.write(sink, 18);
        octets(sink, (d, at) -> period.write(d, at, 18));
        count.write(sink, 1_659_578_233L);
        octets(sink, (d, at) -> count.write(d, at, 1_659_578_233L));

        refused(DateConstraintException.class, (d, at) -> date.write(d, at, 1999, 12, 31));
        refused(TimeConstraintException.class, (d, at) -> time.write(d, at, 10, 15, 30, 250_000_001, 0, false));
        refused(DateTimeConstraintException.class, (d, at) -> dateTime.write(d, at, 2030, 1, 1, 0, 0, 1, 0, 0, false));
        refused(DurationConstraintException.class, (d, at) -> duration.write(d, at, 3601, 0));
        refused(PeriodConstraintException.class, (d, at) -> period.write(d, at, 25));
        refused(EpochSecondsConstraintException.class, (d, at) -> count.write(d, at, -1));
        refused(EpochSecondsConstraintException.class, (d, at) -> EpochSecondsFormat.STANDARD.write(d, at,
                253_402_300_800L));
        EpochSecondsFormat wide = EpochSecondsFormat.builder().max(999_999_999_999_999L).build();
        wide.write(sink, 253_402_300_800L);
        octets(sink, (d, at) -> wide.write(d, at, 253_402_300_800L));
    }

    /** Writes into octets from offsets 0 and 3, as {@code sink} last had appended, and refuses too little room. */
    private static void octets(StringBuilder sink, ByteWrite write) {
        String text = sink.toString();
        sink.setLength(0);
        byte[] expected = text.getBytes(StandardCharsets.US_ASCII);
        for (int offset : new int[] {0, 3}) {
            byte[] destination = new byte[offset + expected.length];
            assertEquals(destination.length, write.write(destination, offset), text);
            assertEquals(text, new String(destination, offset, expected.length, StandardCharsets.US_ASCII));
        }
        byte[] tooShort = new byte[expected.length - 1];
        assertThrows(IndexOutOfBoundsException.class, () -> write.write(tooShort, 0), text);
        assertArrayEquals(new byte[tooShort.length], tooShort, text);
        assertThrows(IndexOutOfBoundsException.class, () -> write.write(new byte[64], -1), text);
        assertThrows(NullPointerException.class, () -> write.write(null, 0), text);
    }

    private static void refused(Class<? extends RuntimeException> type, ByteWrite write) {
        byte[] destination = new byte[64];
        assertThrows(type, () -> write.write(destination, 0));
        assertArrayEquals(new byte[64], destination);
    }

    /**
     * A {@code violation}, of a value and of parts, answers what a write of the same would be refused for: the option
     * it breaks, a length of the text it would make among them, or empty where it is written; and what the form
     * cannot spell, or a count's digits past {@code maxDigits}, it throws as the library's write refusal does.
     */
    @Test
    void aViolationAnswersWhatAWriteWouldBeRefusedFor() {
        DateFormat date = DateFormat.builder().min(LocalDate.of(2000, 1, 1)).build();
        TimeFormat time = TimeFormat.builder().fractionDigits(3).build();
        DateTimeFormat dateTime = DateTimeFormat.builder().max(OffsetDateTime.parse("2030-01-01T00:00:00Z")).build();
        DurationFormat duration = DurationFormat.builder().minLength(5).max(Duration.ofHours(1)).build();
        PeriodFormat period = PeriodFormat.builder().maxLength(4).multipleOf(Period.ofMonths(3)).build();
        EpochSecondsFormat count = EpochSecondsFormat.builder().minLength(2).maxDigits(3).min(0).build();
        StringBuilder sink = new StringBuilder();
        for (LocalDate d : List.of(LocalDate.of(1999, 12, 31), LocalDate.of(2026, 1, 31), LocalDate.of(10_000, 1, 1))) {
            agree(() -> date.violation(d), () -> date.write(sink, d));
            agree(() -> date.violation(d.getYear(), d.getMonthValue(), d.getDayOfMonth()),
                    () -> date.write(sink, d.getYear(), d.getMonthValue(), d.getDayOfMonth()));
        }
        for (OffsetTime t : List.of(OffsetTime.parse("10:15:30.25Z"), OffsetTime.parse("10:15:30.2501Z"),
                OffsetTime.parse("10:15:30+05:30:15"))) {
            agree(() -> time.violation(t), () -> time.write(sink, t));
            int offset = t.getOffset().getTotalSeconds();
            agree(() -> time.violation(t.getHour(), t.getMinute(), t.getSecond(), t.getNano(), offset, false),
                    () -> time.write(sink, t.getHour(), t.getMinute(), t.getSecond(), t.getNano(), offset, false));
        }
        for (OffsetDateTime dt : List.of(OffsetDateTime.parse("2029-12-31T23:59:59Z"),
                OffsetDateTime.parse("2030-01-01T00:00:01Z"), OffsetDateTime.parse("+10000-01-01T00:00:00Z"))) {
            agree(() -> dateTime.violation(dt), () -> dateTime.write(sink, dt));
            agree(() -> dateTime.violation(dt.getYear(), dt.getMonthValue(), dt.getDayOfMonth(), dt.getHour(),
                    dt.getMinute(), dt.getSecond(), dt.getNano(), 0, false), () -> dateTime.write(sink, dt.getYear(),
                    dt.getMonthValue(), dt.getDayOfMonth(), dt.getHour(), dt.getMinute(), dt.getSecond(), dt.getNano(),
                    0, false));
        }
        for (Duration d : List.of(Duration.ofSeconds(1), Duration.ofMinutes(30), Duration.ofHours(2),
                Duration.ofSeconds(Long.MAX_VALUE))) {
            agree(() -> duration.violation(d), () -> duration.write(sink, d));
            agree(() -> duration.violation(d.getSeconds(), d.getNano()),
                    () -> duration.write(sink, d.getSeconds(), d.getNano()));
        }
        for (Period p : List.of(Period.ofMonths(3), Period.ofMonths(4), Period.ofMonths(18), Period.ofDays(1),
                Period.ofYears(Integer.MAX_VALUE))) {
            agree(() -> period.violation(p), () -> period.write(sink, p));
        }
        for (int months : new int[] {3, 4, 18}) {
            agree(() -> period.violation(months), () -> period.write(sink, months));
        }
        for (long seconds : new long[] {7, 12, -12, 999, 1000}) {
            agree(() -> count.violation(seconds), () -> count.write(sink, seconds));
            agree(() -> count.violation(Instant.ofEpochSecond(seconds)),
                    () -> count.write(sink, Instant.ofEpochSecond(seconds)));
        }
        Instant fraction = Instant.ofEpochSecond(12, 1);
        agree(() -> count.violation(fraction), () -> count.write(sink, fraction));
        assertThrows(IllegalArgumentException.class, () -> date.violation(2026, 13, 1));
        assertThrows(IllegalArgumentException.class, () -> time.violation(24, 0, 0, 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> duration.violation(0, -1));
    }

    private interface Violation {
        Optional<? extends Enum<?>> violation();
    }

    /** A violation and a write answer alike: empty and written, the constraint broken, or the same refusal thrown. */
    private static void agree(Violation violation, Executable write) {
        String violated;
        try {
            violated = violation.violation().map(Enum::name).orElse("written");
        } catch (DateTimeParserException | SpanParserException | DateTimeTextException | SpanTextException
                | EpochSecondsTextException e) {
            violated = e.getClass().getSimpleName() + " " + e.getMessage();
        }
        String written;
        try {
            write.execute();
            written = "written";
        } catch (DateConstraintException e) {
            written = e.constraint().name();
        } catch (TimeConstraintException e) {
            written = e.constraint().name();
        } catch (DateTimeConstraintException e) {
            written = e.constraint().name();
        } catch (DurationConstraintException e) {
            written = e.constraint().name();
        } catch (PeriodConstraintException e) {
            written = e.constraint().name();
        } catch (EpochSecondsConstraintException e) {
            written = e.constraint().name();
        } catch (DateTimeParserException | SpanParserException | DateTimeTextException | SpanTextException
                | EpochSecondsTextException e) {
            written = e.getClass().getSimpleName() + " " + e.getMessage();
        } catch (Throwable e) {
            throw new AssertionError(e);
        }
        assertEquals(written, violated);
    }
}
