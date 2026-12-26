package io.ltr8.datetime;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.List;

/**
 * Write refusals that answer what the library's own answer and record what each was handed: a write's text, its
 * value, or its parts. A runner writes through {@link #writing}, which asks that a refused write handed its refusal
 * exactly what it was asked to write. The record is the test's alone; the library's exceptions hold none of it.
 */
final class HandedWrites {

    private static final ThreadLocal<List<Object>> HANDED = new ThreadLocal<>();

    private HandedWrites() {
    }

    private static RuntimeException handed(List<Object> what, RuntimeException answer) {
        HANDED.set(what);
        return answer;
    }

    /**
     * Runs {@code write}; where it is refused by one of the library's exceptions, its refusal must have been handed
     * {@code asked}, the text, the value or the parts in order, or an {@link AssertionError} is thrown in place of
     * the refusal.
     */
    static void writing(List<?> asked, Runnable write) {
        HANDED.remove();
        try {
            write.run();
        } catch (DateTimeParserException | SpanParserException | DateTimeTextException | SpanTextException
                | EpochSecondsTextException e) {
            List<Object> handed = HANDED.get();
            if (!asked.equals(handed)) {
                throw new AssertionError("a refused write handed its refusal " + handed
                        + ", where it was asked to write " + asked, e);
            }
            throw e;
        } finally {
            HANDED.remove();
        }
    }

    /** A {@link DateFormat} write refusal answering the library's exception, recording what it is handed. */
    static final DateFormat.WriteRefusal DATE = new DateFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return handed(List.of(text.toString()), DateFormat.WriteRefusal.throwing().syntax(text, format, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), DateFormat.WriteRefusal.throwing().constraint(text, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(LocalDate date, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return handed(List.of(date), DateFormat.WriteRefusal.throwing().constraint(date, format, constraint));
        }

        @Override
        public RuntimeException constraint(int year, int month, int day, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return handed(List.of(year, month, day), DateFormat.WriteRefusal.throwing().constraint(year, month, day,
                    format, constraint));
        }

        @Override
        public RuntimeException unwritable(LocalDate date, DateFormat format, DateTimeTextException.Reason reason) {
            return handed(List.of(date), DateFormat.WriteRefusal.throwing().unwritable(date, format, reason));
        }

        @Override
        public RuntimeException unwritable(int year, int month, int day, DateFormat format,
                DateTimeTextException.Reason reason) {
            return handed(List.of(year, month, day), DateFormat.WriteRefusal.throwing().unwritable(year, month, day,
                    format, reason));
        }
    };

    /** A {@link TimeFormat} write refusal answering the library's exception, recording what it is handed. */
    static final TimeFormat.WriteRefusal TIME = new TimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return handed(List.of(text.toString()), TimeFormat.WriteRefusal.throwing().syntax(text, format, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), TimeFormat.WriteRefusal.throwing().constraint(text, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(OffsetTime time, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return handed(List.of(time), TimeFormat.WriteRefusal.throwing().constraint(time, format, constraint));
        }

        @Override
        public RuntimeException constraint(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, TimeConstraintException.Constraint constraint) {
            return handed(List.of(hour, minute, second, nano, offsetSeconds, unknownOffset),
                    TimeFormat.WriteRefusal.throwing().constraint(hour, minute, second, nano, offsetSeconds,
                    unknownOffset, format, constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return handed(List.of(text.toString()), TimeFormat.WriteRefusal.throwing().limit(text, format, limit,
                    bound, index));
        }

        @Override
        public RuntimeException unwritable(OffsetTime time, TimeFormat format, DateTimeTextException.Reason reason) {
            return handed(List.of(time), TimeFormat.WriteRefusal.throwing().unwritable(time, format, reason));
        }

        @Override
        public RuntimeException unwritable(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, DateTimeTextException.Reason reason) {
            return handed(List.of(hour, minute, second, nano, offsetSeconds, unknownOffset),
                    TimeFormat.WriteRefusal.throwing().unwritable(hour, minute, second, nano, offsetSeconds,
                    unknownOffset, format, reason));
        }
    };

    /** A {@link DateTimeFormat} write refusal answering the library's exception, recording what it is handed. */
    static final DateTimeFormat.WriteRefusal DATE_TIME = new DateTimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return handed(List.of(text.toString()), DateTimeFormat.WriteRefusal.throwing().syntax(text, format,
                    reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), DateTimeFormat.WriteRefusal.throwing().constraint(text, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(OffsetDateTime dateTime, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return handed(List.of(dateTime), DateTimeFormat.WriteRefusal.throwing().constraint(dateTime, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(Instant instant, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return handed(List.of(instant), DateTimeFormat.WriteRefusal.throwing().constraint(instant, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return handed(List.of(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset),
                    DateTimeFormat.WriteRefusal.throwing().constraint(year, month, day, hour, minute, second, nano,
                    offsetSeconds, unknownOffset, format, constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return handed(List.of(text.toString()), DateTimeFormat.WriteRefusal.throwing().limit(text, format, limit,
                    bound, index));
        }

        @Override
        public RuntimeException unwritable(OffsetDateTime dateTime, DateTimeFormat format,
                DateTimeTextException.Reason reason) {
            return handed(List.of(dateTime), DateTimeFormat.WriteRefusal.throwing().unwritable(dateTime, format,
                    reason));
        }

        @Override
        public RuntimeException unwritable(Instant instant, DateTimeFormat format,
                DateTimeTextException.Reason reason) {
            return handed(List.of(instant), DateTimeFormat.WriteRefusal.throwing().unwritable(instant, format, reason));
        }

        @Override
        public RuntimeException unwritable(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format, DateTimeTextException.Reason reason) {
            return handed(List.of(year, month, day, hour, minute, second, nano, offsetSeconds, unknownOffset),
                    DateTimeFormat.WriteRefusal.throwing().unwritable(year, month, day, hour, minute, second, nano,
                    offsetSeconds, unknownOffset, format, reason));
        }
    };

    /** A {@link DurationFormat} write refusal answering the library's exception, recording what it is handed. */
    static final DurationFormat.WriteRefusal DURATION = new DurationFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return handed(List.of(text.toString()), DurationFormat.WriteRefusal.throwing().syntax(text, format,
                    reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), DurationFormat.WriteRefusal.throwing().constraint(text, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return handed(List.of(duration), DurationFormat.WriteRefusal.throwing().constraint(duration, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return handed(List.of(seconds, nano), DurationFormat.WriteRefusal.throwing().constraint(seconds, nano,
                    format, constraint));
        }

        @Override
        public RuntimeException length(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return handed(List.of(text.toString()), DurationFormat.WriteRefusal.throwing().length(text, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException length(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return handed(List.of(duration), DurationFormat.WriteRefusal.throwing().length(duration, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException length(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return handed(List.of(seconds, nano), DurationFormat.WriteRefusal.throwing().length(seconds, nano, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return handed(List.of(text.toString()), DurationFormat.WriteRefusal.throwing().limit(text, format, limit,
                    bound, index));
        }

        @Override
        public RuntimeException unwritable(Duration duration, DurationFormat format, SpanTextException.Reason reason) {
            return handed(List.of(duration), DurationFormat.WriteRefusal.throwing().unwritable(duration, format,
                    reason));
        }

        @Override
        public RuntimeException unwritable(long seconds, int nano, DurationFormat format,
                SpanTextException.Reason reason) {
            return handed(List.of(seconds, nano), DurationFormat.WriteRefusal.throwing().unwritable(seconds, nano,
                    format, reason));
        }
    };

    /** A {@link PeriodFormat} write refusal answering the library's exception, recording what it is handed. */
    static final PeriodFormat.WriteRefusal PERIOD = new PeriodFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return handed(List.of(text.toString()), PeriodFormat.WriteRefusal.throwing().syntax(text, format, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), PeriodFormat.WriteRefusal.throwing().constraint(text, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return handed(List.of(period), PeriodFormat.WriteRefusal.throwing().constraint(period, format, constraint));
        }

        @Override
        public RuntimeException constraint(int months, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return handed(List.of(months), PeriodFormat.WriteRefusal.throwing().constraint(months, format, constraint));
        }

        @Override
        public RuntimeException length(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return handed(List.of(text.toString()), PeriodFormat.WriteRefusal.throwing().length(text, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException length(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return handed(List.of(period), PeriodFormat.WriteRefusal.throwing().length(period, format, constraint,
                    bound));
        }

        @Override
        public RuntimeException length(int months, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return handed(List.of(months), PeriodFormat.WriteRefusal.throwing().length(months, format, constraint,
                    bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return handed(List.of(text.toString()), PeriodFormat.WriteRefusal.throwing().limit(text, format, limit,
                    bound, index));
        }

        @Override
        public RuntimeException unwritable(Period period, PeriodFormat format, SpanTextException.Reason reason) {
            return handed(List.of(period), PeriodFormat.WriteRefusal.throwing().unwritable(period, format, reason));
        }
    };

    /** A {@link EpochSecondsFormat} write refusal answering the library's exception, recording what it is handed. */
    static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS = new EpochSecondsFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return handed(List.of(text.toString()), EpochSecondsFormat.WriteRefusal.throwing().syntax(text, format,
                    reason, index));
        }

        @Override
        public RuntimeException syntax(long seconds, EpochSecondsFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return handed(List.of(seconds), EpochSecondsFormat.WriteRefusal.throwing().syntax(seconds, format, reason,
                    index));
        }

        @Override
        public RuntimeException syntax(Instant instant, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return handed(List.of(instant), EpochSecondsFormat.WriteRefusal.throwing().syntax(instant, format, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return handed(List.of(text.toString()), EpochSecondsFormat.WriteRefusal.throwing().constraint(text,
                    format, constraint));
        }

        @Override
        public RuntimeException constraint(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return handed(List.of(seconds), EpochSecondsFormat.WriteRefusal.throwing().constraint(seconds, format,
                    constraint));
        }

        @Override
        public RuntimeException constraint(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return handed(List.of(instant), EpochSecondsFormat.WriteRefusal.throwing().constraint(instant, format,
                    constraint));
        }

        @Override
        public RuntimeException length(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return handed(List.of(text.toString()), EpochSecondsFormat.WriteRefusal.throwing().length(text, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException length(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return handed(List.of(seconds), EpochSecondsFormat.WriteRefusal.throwing().length(seconds, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException length(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return handed(List.of(instant), EpochSecondsFormat.WriteRefusal.throwing().length(instant, format,
                    constraint, bound));
        }

        @Override
        public RuntimeException unwritable(Instant instant, EpochSecondsFormat format,
                EpochSecondsTextException.Reason reason) {
            return handed(List.of(instant), EpochSecondsFormat.WriteRefusal.throwing().unwritable(instant, format,
                    reason));
        }
    };
}
