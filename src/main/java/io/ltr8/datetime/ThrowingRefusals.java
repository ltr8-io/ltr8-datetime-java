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
            throw new DateConstraintException(constraint, parser.limit(constraint));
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
            throw new TimeConstraintException(constraint, parser.limit(constraint));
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
            throw new DateTimeConstraintException(constraint, parser.limit(constraint));
        }
    };

    static final DurationRefusal<Object> DURATION = new DurationRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            throw new SpanSyntaxException(reason, index, DurationRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object length(CharSequence text, int from, int to, DurationConstraintException.Constraint constraint,
                int limit) {
            throw new DurationConstraintException(constraint, limit);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DurationParser<?> parser,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            throw new DurationConstraintException(constraint, parser.limit(constraint));
        }
    };

    static final PeriodRefusal<Object> PERIOD = new PeriodRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            throw new SpanSyntaxException(reason, index, PeriodRefusal.detail(text, from, to, reason, index));
        }

        @Override
        public Object length(CharSequence text, int from, int to, PeriodConstraintException.Constraint constraint,
                int limit) {
            throw new PeriodConstraintException(constraint, limit);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, PeriodParser<?> parser,
                PeriodConstraintException.Constraint constraint, int months) {
            throw new PeriodConstraintException(constraint, parser.limit(constraint));
        }
    };

    private ThrowingRefusals() {
    }
}
