package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.MADE;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;

/**
 * Write refusals that answer an exception held from before, {@link AllocationProbe#MADE}, and make nothing: a refused
 * write through one allocates only what the write does, which is nothing, though each is handed what the write was
 * asked to write.
 */
final class MadeWrites {

    private MadeWrites() {
    }

    /** A {@link DateFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final DateFormat.WriteRefusal DATE = new DateFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(LocalDate date, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(int year, int month, int day, DateFormat format,
                DateConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(LocalDate date, DateFormat format, DateTimeTextException.Reason reason) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(int year, int month, int day, DateFormat format,
                DateTimeTextException.Reason reason) {
            return MADE;
        }
    };

    /** A {@link TimeFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final TimeFormat.WriteRefusal TIME = new TimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(OffsetTime time, TimeFormat format,
                TimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, TimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(OffsetTime time, TimeFormat format, DateTimeTextException.Reason reason) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(int hour, int minute, int second, int nano, int offsetSeconds,
                boolean unknownOffset, TimeFormat format, DateTimeTextException.Reason reason) {
            return MADE;
        }
    };

    /** A {@link DateTimeFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final DateTimeFormat.WriteRefusal DATE_TIME = new DateTimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(OffsetDateTime dateTime, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(Instant instant, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(OffsetDateTime dateTime, DateTimeFormat format,
                DateTimeTextException.Reason reason) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(Instant instant, DateTimeFormat format,
                DateTimeTextException.Reason reason) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(int year, int month, int day, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset, DateTimeFormat format, DateTimeTextException.Reason reason) {
            return MADE;
        }
    };

    /** A {@link DurationFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final DurationFormat.WriteRefusal DURATION = new DurationFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(Duration duration, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(long seconds, int nano, DurationFormat format,
                DurationConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(Duration duration, DurationFormat format, SpanTextException.Reason reason) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(long seconds, int nano, DurationFormat format,
                SpanTextException.Reason reason) {
            return MADE;
        }
    };

    /** A {@link PeriodFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final PeriodFormat.WriteRefusal PERIOD = new PeriodFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(int months, PeriodFormat format,
                PeriodConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(Period period, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(int months, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(Period period, PeriodFormat format, SpanTextException.Reason reason) {
            return MADE;
        }
    };

    /** A {@link EpochSecondsFormat} write refusal answering {@link AllocationProbe#MADE}, made once. */
    static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS = new EpochSecondsFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return MADE;
        }

        @Override
        public RuntimeException syntax(long seconds, EpochSecondsFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return MADE;
        }

        @Override
        public RuntimeException syntax(Instant instant, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(long seconds, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException length(Instant instant, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(Instant instant, EpochSecondsFormat format,
                EpochSecondsTextException.Reason reason) {
            return MADE;
        }
    };
}
