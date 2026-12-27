package io.ltr8.datetime;

import static io.ltr8.datetime.AllocationProbe.MADE;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;

/**
 * Write refusals that answer an exception held from before, {@link AllocationProbe#MADE}, and make nothing: a refused
 * write through one allocates only what the write does to hand its refusal the text.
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
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason) {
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
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return MADE;
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, TimeFormat format, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(TimeFormat format, DateTimeTextException.Reason reason) {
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
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return MADE;
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DateTimeFormat format, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(DateTimeFormat format, DateTimeTextException.Reason reason) {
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
        public RuntimeException length(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return MADE;
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DurationFormat format, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(DurationFormat format, SpanTextException.Reason reason) {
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
        public RuntimeException length(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return MADE;
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(PeriodFormat format, SpanTextException.Reason reason) {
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
        public RuntimeException maxDigits(CharSequence text, EpochSecondsFormat format, long bound, int index) {
            return MADE;
        }

        @Override
        public RuntimeException length(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException constraint(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return MADE;
        }

        @Override
        public RuntimeException unwritable(EpochSecondsFormat format, EpochSecondsTextException.Reason reason) {
            return MADE;
        }
    };
}
