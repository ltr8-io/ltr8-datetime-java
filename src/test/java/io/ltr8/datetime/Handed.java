package io.ltr8.datetime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A test's refusal that answers what it is handed. A format's refusal answers the exception to throw, so a caller's
 * function of what a refusal is handed is answered here by this exception, which carries what the function
 * returned, and {@link #handed} gives it back. Each factory makes a format's read refusal of one function a method,
 * so that a test asks what a refusal is handed and not only what it throws. A function may throw, and what it throws
 * is the read's.
 */
final class Handed extends RuntimeException {

    private final Object answer;

    Handed(Object answer) {
        super(null, null, false, false);
        this.answer = answer;
    }

    /** What {@code read} returns, or what the refusal it threw was handed. */
    static Object handed(Supplier<?> read) {
        try {
            return read.get();
        } catch (Handed handed) {
            return handed.answer;
        }
    }

    /** A read refusal of a DateFormat answering each method by its function. */
    static DateFormat.ReadRefusal date(DateSyntax onSyntax, DateBound onBound) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onBound, "bound");
        return new DateFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, DateFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, DateFormat format,
                    DateConstraintException.Constraint constraint, LocalDate bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }
        };
    }

    @FunctionalInterface
    interface DateSyntax {
        Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface DateBound {
        Object bound(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound);
    }

    /** A read refusal of a TimeFormat answering each method by its function. */
    static TimeFormat.ReadRefusal time(TimeSyntax onSyntax, TimeBound onBound, TimeFractionDigits onFractionDigits,
            TimeLimit onLimit) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onBound, "bound");
        Objects.requireNonNull(onFractionDigits, "fractionDigits");
        Objects.requireNonNull(onLimit, "limit");
        return new TimeFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, TimeFormat format,
                    TimeConstraintException.Constraint constraint, OffsetTime bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound) {
                return new Handed(onFractionDigits.fractionDigits(text, from, to, format, bound));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, TimeFormat format,
                    DateTimeLimitException.Limit limit, long bound, int index) {
                return new Handed(onLimit.limit(text, from, to, limit, bound, index));
            }
        };
    }

    @FunctionalInterface
    interface TimeSyntax {
        Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface TimeBound {
        Object bound(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound);
    }

    @FunctionalInterface
    interface TimeFractionDigits {
        Object fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound);
    }

    @FunctionalInterface
    interface TimeLimit {
        Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, long bound, int index);
    }

    /** A read refusal of a DateTimeFormat answering each method by its function. */
    static DateTimeFormat.ReadRefusal dateTime(DateTimeSyntax onSyntax, DateTimeBound onBound,
            DateTimeFractionDigits onFractionDigits, DateTimeLimit onLimit) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onBound, "bound");
        Objects.requireNonNull(onFractionDigits, "fractionDigits");
        Objects.requireNonNull(onLimit, "limit");
        return new DateTimeFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, DateTimeFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, DateTimeFormat format,
                    DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, int from, int to, DateTimeFormat format,
                    long bound) {
                return new Handed(onFractionDigits.fractionDigits(text, from, to, format, bound));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, DateTimeFormat format,
                    DateTimeLimitException.Limit limit, long bound, int index) {
                return new Handed(onLimit.limit(text, from, to, limit, bound, index));
            }
        };
    }

    @FunctionalInterface
    interface DateTimeSyntax {
        Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface DateTimeBound {
        Object bound(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound);
    }

    @FunctionalInterface
    interface DateTimeFractionDigits {
        Object fractionDigits(CharSequence text, int from, int to, DateTimeFormat format, long bound);
    }

    @FunctionalInterface
    interface DateTimeLimit {
        Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, long bound, int index);
    }

    /** A read refusal of a DurationFormat answering each method by its function. */
    static DurationFormat.ReadRefusal duration(DurationSyntax onSyntax, DurationLength onLength,
            DurationBound onBound, DurationFractionDigits onFractionDigits, DurationLimit onLimit) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onLength, "length");
        Objects.requireNonNull(onBound, "bound");
        Objects.requireNonNull(onFractionDigits, "fractionDigits");
        Objects.requireNonNull(onLimit, "limit");
        return new DurationFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                    SpanSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                    DurationConstraintException.Constraint constraint, long count, long bound) {
                return new Handed(onLength.length(text, from, to, constraint, count, bound));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, DurationFormat format,
                    DurationConstraintException.Constraint constraint, Duration bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, int from, int to, DurationFormat format,
                    long bound) {
                return new Handed(onFractionDigits.fractionDigits(text, from, to, format, bound));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                    SpanLimitException.Limit limit, long bound, int index) {
                return new Handed(onLimit.limit(text, from, to, limit, bound, index));
            }
        };
    }

    @FunctionalInterface
    interface DurationSyntax {
        Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface DurationLength {
        Object length(CharSequence text, int from, int to, DurationConstraintException.Constraint constraint,
                long count, long bound);
    }

    @FunctionalInterface
    interface DurationBound {
        Object bound(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound);
    }

    @FunctionalInterface
    interface DurationFractionDigits {
        Object fractionDigits(CharSequence text, int from, int to, DurationFormat format, long bound);
    }

    @FunctionalInterface
    interface DurationLimit {
        Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound, int index);
    }

    /** A read refusal of a PeriodFormat answering each method by its function. */
    static PeriodFormat.ReadRefusal period(PeriodSyntax onSyntax, PeriodLength onLength, PeriodBound onBound,
            PeriodLimit onLimit) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onLength, "length");
        Objects.requireNonNull(onBound, "bound");
        Objects.requireNonNull(onLimit, "limit");
        return new PeriodFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format,
                    SpanSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, PeriodFormat format,
                    PeriodConstraintException.Constraint constraint, long count, long bound) {
                return new Handed(onLength.length(text, from, to, constraint, count, bound));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, PeriodFormat format,
                    PeriodConstraintException.Constraint constraint, Period bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format,
                    SpanLimitException.Limit limit, long bound, int index) {
                return new Handed(onLimit.limit(text, from, to, limit, bound, index));
            }
        };
    }

    @FunctionalInterface
    interface PeriodSyntax {
        Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface PeriodLength {
        Object length(CharSequence text, int from, int to, PeriodConstraintException.Constraint constraint,
                long count, long bound);
    }

    @FunctionalInterface
    interface PeriodBound {
        Object bound(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound);
    }

    @FunctionalInterface
    interface PeriodLimit {
        Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound, int index);
    }

    /** A read refusal of a EpochSecondsFormat answering each method by its function. */
    static EpochSecondsFormat.ReadRefusal epochSeconds(EpochSecondsSyntax onSyntax, EpochSecondsMaxDigits onMaxDigits,
            EpochSecondsLength onLength, EpochSecondsBound onBound) {
        Objects.requireNonNull(onSyntax, "syntax");
        Objects.requireNonNull(onMaxDigits, "maxDigits");
        Objects.requireNonNull(onLength, "length");
        Objects.requireNonNull(onBound, "bound");
        return new EpochSecondsFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, EpochSecondsFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return new Handed(onSyntax.syntax(text, from, to, reason, index));
            }

            @Override
            public RuntimeException maxDigits(CharSequence text, int from, int to, EpochSecondsFormat format,
                    long bound, int index) {
                return new Handed(onMaxDigits.maxDigits(text, from, to, bound, index));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, EpochSecondsFormat format,
                    EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
                return new Handed(onLength.length(text, from, to, constraint, count, bound));
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, EpochSecondsFormat format,
                    EpochSecondsConstraintException.Constraint constraint, long bound) {
                return new Handed(onBound.bound(text, from, to, format, constraint, bound));
            }
        };
    }

    @FunctionalInterface
    interface EpochSecondsSyntax {
        Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index);
    }

    @FunctionalInterface
    interface EpochSecondsMaxDigits {
        Object maxDigits(CharSequence text, int from, int to, long bound, int index);
    }

    @FunctionalInterface
    interface EpochSecondsLength {
        Object length(CharSequence text, int from, int to, EpochSecondsConstraintException.Constraint constraint,
                long count, long bound);
    }

    @FunctionalInterface
    interface EpochSecondsBound {
        Object bound(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound);
    }
}
