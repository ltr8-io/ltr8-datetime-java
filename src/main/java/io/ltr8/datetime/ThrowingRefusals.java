package io.ltr8.datetime;

/**
 * Each format's {@code throwing()} refusal: the one place the library's exceptions are built, so that their
 * constructors stay out of the public surface and a caller wanting them passes these refusals. A constraint
 * exception holds the option's value, which the format handed to the refusal holds, and nothing of what it refused.
 */
final class ThrowingRefusals {

    static final DateFormat.ReadRefusal DATE_READ = new DateFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, DateFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return new DateConstraintException(constraint, format.bound(constraint));
        }
    };

    static final DateFormat.WriteRefusal DATE_WRITE = new DateFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, DateFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(DateFormat format, DateConstraintException.Constraint constraint) {
            return new DateConstraintException(constraint, format.bound(constraint));
        }

        @Override
        public RuntimeException unwritable(DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final TimeFormat.ReadRefusal TIME_READ = new TimeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, TimeFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return time(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }
    };

    static final TimeFormat.WriteRefusal TIME_WRITE = new TimeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, TimeFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(TimeFormat format, TimeConstraintException.Constraint constraint) {
            return time(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeLimitException.Limit limit, int bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final DateTimeFormat.ReadRefusal DATE_TIME_READ = new DateTimeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, DateTimeFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour, int minute,
                int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return dateTime(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }
    };

    static final DateTimeFormat.WriteRefusal DATE_TIME_WRITE = new DateTimeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, DateTimeFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(DateTimeFormat format, DateTimeConstraintException.Constraint constraint) {
            return dateTime(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeLimitException.Limit limit, int bound, int index) {
            return new DateTimeLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    static final DurationFormat.ReadRefusal DURATION_READ = new DurationFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason,
                int index) {
            return new SpanSyntaxException(reason, index, DurationFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                DurationConstraintException.Constraint constraint, int bound) {
            return new DurationConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            return duration(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return new SpanLimitException(limit, bound, index);
        }
    };

    static final DurationFormat.WriteRefusal DURATION_WRITE = new DurationFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, SpanSyntaxException.Reason reason, int index) {
            return new SpanSyntaxException(reason, index, DurationFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(DurationFormat format, DurationConstraintException.Constraint constraint) {
            return duration(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, SpanLimitException.Limit limit, long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(SpanTextException.Reason reason) {
            return new SpanTextException(reason);
        }
    };

    static final PeriodFormat.ReadRefusal PERIOD_READ = new PeriodFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason,
                int index) {
            return new SpanSyntaxException(reason, index, PeriodFormat.ReadRefusal.detail(text, from, to, reason,
                    index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                PeriodConstraintException.Constraint constraint, int bound) {
            return new PeriodConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, int months) {
            return period(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return new SpanLimitException(limit, bound, index);
        }
    };

    static final PeriodFormat.WriteRefusal PERIOD_WRITE = new PeriodFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, SpanSyntaxException.Reason reason, int index) {
            return new SpanSyntaxException(reason, index, PeriodFormat.ReadRefusal.detail(text, 0, text.length(),
                    reason, index));
        }

        @Override
        public RuntimeException constraint(PeriodFormat format, PeriodConstraintException.Constraint constraint) {
            return period(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, SpanLimitException.Limit limit, long bound, int index) {
            return new SpanLimitException(limit, bound, index);
        }

        @Override
        public RuntimeException unwritable(SpanTextException.Reason reason) {
            return new SpanTextException(reason);
        }
    };

    static final EpochSecondsFormat.ReadRefusal EPOCH_SECONDS_READ = new EpochSecondsFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return new DateTimeSyntaxException(reason, index, EpochSecondsFormat.ReadRefusal.detail(text, from, to,
                    reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                EpochSecondsConstraintException.Constraint constraint, int bound) {
            return new EpochSecondsConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long seconds) {
            return new EpochSecondsConstraintException(constraint, format.bound(constraint));
        }
    };

    static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS_WRITE = new EpochSecondsFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, DateTimeSyntaxException.Reason reason, int index) {
            return new DateTimeSyntaxException(reason, index, EpochSecondsFormat.ReadRefusal.detail(text, 0,
                    text.length(), reason, index));
        }

        @Override
        public RuntimeException constraint(EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint) {
            return new EpochSecondsConstraintException(constraint, format.bound(constraint));
        }

        @Override
        public RuntimeException unwritable(DateTimeTextException.Reason reason) {
            return new DateTimeTextException(reason);
        }
    };

    private static TimeConstraintException time(TimeFormat format, TimeConstraintException.Constraint constraint) {
        return constraint == TimeConstraintException.Constraint.FRACTION_DIGITS
                ? new TimeConstraintException(constraint, format.digits())
                : new TimeConstraintException(constraint, format.bound(constraint));
    }

    private static DateTimeConstraintException dateTime(DateTimeFormat format,
            DateTimeConstraintException.Constraint constraint) {
        return constraint == DateTimeConstraintException.Constraint.FRACTION_DIGITS
                ? new DateTimeConstraintException(constraint, format.digits())
                : new DateTimeConstraintException(constraint, format.bound(constraint));
    }

    private static DurationConstraintException duration(DurationFormat format,
            DurationConstraintException.Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH, MAX_LENGTH, FRACTION_DIGITS -> new DurationConstraintException(constraint,
                    format.figure(constraint));
            default -> new DurationConstraintException(constraint, format.bound(constraint));
        };
    }

    private static PeriodConstraintException period(PeriodFormat format,
            PeriodConstraintException.Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH, MAX_LENGTH -> new PeriodConstraintException(constraint, format.figure(constraint));
            default -> new PeriodConstraintException(constraint, format.bound(constraint));
        };
    }

    private ThrowingRefusals() {
    }
}
