package io.ltr8.datetime;

/**
 * Each format's {@code throwing()} refusal: the one place the library's exceptions are built, so that their
 * constructors stay out of the public surface and a caller wanting them passes these refusals. A constraint
 * exception holds the option's value, which the parser handed to the refusal holds, and nothing of what it refused.
 */
final class ThrowingRefusals {

    static final DateRefusal<Object> DATE = new DateRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            throw new DateTimeSyntaxException(reason, index, DateRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateParser<?> parser,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            throw new DateConstraintException(constraint, parser.bound(constraint));
        }
    };

    static final TimeRefusal<Object> TIME = new TimeRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            throw new DateTimeSyntaxException(reason, index, TimeRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, TimeParser<?> parser,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            throw constraint == TimeConstraintException.Constraint.FRACTION_DIGITS
                    ? new TimeConstraintException(constraint, parser.digits())
                    : new TimeConstraintException(constraint, parser.bound(constraint));
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound,
                int index) {
            throw new DateTimeLimitException(limit, bound, index);
        }
    };

    static final DateTimeRefusal<Object> DATE_TIME = new DateTimeRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            throw new DateTimeSyntaxException(reason, index, DateTimeRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateTimeParser<?> parser,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour, int minute,
                int second, int nano, int offsetSeconds, boolean unknownOffset) {
            throw constraint == DateTimeConstraintException.Constraint.FRACTION_DIGITS
                    ? new DateTimeConstraintException(constraint, parser.digits())
                    : new DateTimeConstraintException(constraint, parser.bound(constraint));
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound,
                int index) {
            throw new DateTimeLimitException(limit, bound, index);
        }
    };

    static final DurationRefusal<Object> DURATION = new DurationRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            throw new SpanSyntaxException(reason, index, DurationRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object length(CharSequence text, int from, int to, DurationConstraintException.Constraint constraint,
                int bound) {
            throw new DurationConstraintException(constraint, bound);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DurationParser<?> parser,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            throw constraint == DurationConstraintException.Constraint.FRACTION_DIGITS
                    ? new DurationConstraintException(constraint, parser.digits())
                    : new DurationConstraintException(constraint, parser.bound(constraint));
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            throw new SpanLimitException(limit, bound, index);
        }
    };

    static final PeriodRefusal<Object> PERIOD = new PeriodRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            throw new SpanSyntaxException(reason, index, PeriodRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object length(CharSequence text, int from, int to, PeriodConstraintException.Constraint constraint,
                int bound) {
            throw new PeriodConstraintException(constraint, bound);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, PeriodParser<?> parser,
                PeriodConstraintException.Constraint constraint, int months) {
            throw new PeriodConstraintException(constraint, parser.bound(constraint));
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            throw new SpanLimitException(limit, bound, index);
        }
    };

    static final EpochSecondsRefusal<Object> EPOCH_SECONDS = new EpochSecondsRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            throw new DateTimeSyntaxException(reason, index, EpochSecondsRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object length(CharSequence text, int from, int to, EpochSecondsConstraintException.Constraint constraint,
                int bound) {
            throw new EpochSecondsConstraintException(constraint, bound);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, EpochSecondsParser<?> parser,
                EpochSecondsConstraintException.Constraint constraint, long seconds) {
            throw new EpochSecondsConstraintException(constraint, parser.bound(constraint));
        }
    };

    private ThrowingRefusals() {
    }
}
