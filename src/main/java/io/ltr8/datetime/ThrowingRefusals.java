package io.ltr8.datetime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;

/**
 * Each format's {@code throwing()} refusal: the one place the library's exceptions are built, so that their
 * constructors stay out of the public surface and a caller wanting them passes these refusals. An exception holds
 * the reason, the index, the constraint and the bound it is handed, and nothing of the text or the value refused.
 */
final class ThrowingRefusals {

    static final DateFormat.ReadRefusal DATE_READ = new DateFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, DateFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return new DateConstraintException(constraint, bound);
        }
    };

    static final DateFormat.WriteRefusal DATE_WRITE = new DateFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, DateFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return new DateConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final TimeFormat.ReadRefusal TIME_READ = new TimeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, TimeFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return new TimeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound) {
            return new TimeConstraintException(TimeConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, TimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }
    };

    static final TimeFormat.WriteRefusal TIME_WRITE = new TimeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, TimeFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return new TimeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, TimeFormat format, long bound) {
            return new TimeConstraintException(TimeConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(TimeFormat format, DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final DateTimeFormat.ReadRefusal DATE_TIME_READ = new DateTimeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, DateTimeFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return new DateTimeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DateTimeFormat format,
                long bound) {
            return new DateTimeConstraintException(DateTimeConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }
    };

    static final DateTimeFormat.WriteRefusal DATE_TIME_WRITE = new DateTimeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateTimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, DateTimeFormat.ReadRefusal.detail(text, 0,
                    text.length(), reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return new DateTimeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DateTimeFormat format, long bound) {
            return new DateTimeConstraintException(DateTimeConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(DateTimeFormat format, DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final DurationFormat.ReadRefusal DURATION_READ = new DurationFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return new SpanSyntaxException(reason, index, DurationFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return new DurationConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return new DurationConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DurationFormat format,
                long bound) {
            return new DurationConstraintException(DurationConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }
    };

    static final DurationFormat.WriteRefusal DURATION_WRITE = new DurationFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return new SpanSyntaxException(reason, index, DurationFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return new DurationConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return new DurationConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DurationFormat format, long bound) {
            return new DurationConstraintException(DurationConstraintException.Constraint.FRACTION_DIGITS, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(DurationFormat format, SpanTextException.Reason reason) {
            return new SpanTextException(reason);
        }
    };

    static final PeriodFormat.ReadRefusal PERIOD_READ = new PeriodFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return new SpanSyntaxException(reason, index, PeriodFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return new PeriodConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return new PeriodConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }
    };

    static final PeriodFormat.WriteRefusal PERIOD_WRITE = new PeriodFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return new SpanSyntaxException(reason, index, PeriodFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return new PeriodConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return new PeriodConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(PeriodFormat format, SpanTextException.Reason reason) {
            return new SpanTextException(reason);
        }
    };

    static final EpochSecondsFormat.ReadRefusal EPOCH_SECONDS_READ = new EpochSecondsFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, EpochSecondsFormat.ReadRefusal.detail(text, from, to,
                    reason, index));
        }

        @Override
        public RuntimeException maxDigits(CharSequence text, int from, int to, EpochSecondsFormat format, long bound,
                int index) {
            return new DateTimeSyntaxException(DateTimeSyntaxException.Reason.DIGIT, index,
                    EpochSecondsFormat.ReadRefusal.detail(text, from, to, DateTimeSyntaxException.Reason.DIGIT, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
            return new EpochSecondsConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new EpochSecondsConstraintException(constraint, bound);
        }
    };

    static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS_WRITE = new EpochSecondsFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, EpochSecondsFormat.ReadRefusal.detail(text, 0,
                    text.length(), reason, index));
        }

        @Override
        public RuntimeException maxDigits(CharSequence text, EpochSecondsFormat format, long bound, int index) {
            return new DateTimeSyntaxException(DateTimeSyntaxException.Reason.DIGIT, index,
                    EpochSecondsFormat.ReadRefusal.detail(text, 0, text.length(), DateTimeSyntaxException.Reason.DIGIT,
                            index));
        }

        @Override
        public RuntimeException length(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
            return new EpochSecondsConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new EpochSecondsConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException unwritable(EpochSecondsFormat format, EpochSecondsTextException.Reason reason) {
            return new EpochSecondsTextException(reason);
        }
    };

    private ThrowingRefusals() {
    }
}
