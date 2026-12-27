package io.ltr8.datetime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.function.Consumer;

/**
 * Write refusals that answer what the library's own answer and record what each was handed: the text, nothing for a
 * value the form cannot spell, or no text for a length, which is handed the count and the bound alone. A runner writes
 * a text through {@link #writingText}, which asks that a refused write handed its refusal the very text it was given,
 * and a value through {@link #writingValue}, which asks that it handed the text the write would have appended had it
 * not been refused: the text a format of the same spelling and no bound writes, or nothing where that format cannot
 * spell the value either. The record is the test's alone; the library's exceptions hold none of it.
 */
final class HandedWrites {

    /** What an {@code unwritable} refusal records: it is handed nothing of the value. */
    static final Object NOTHING = new Object() {
        @Override
        public String toString() {
            return "nothing";
        }
    };

    /** What a {@code length} refusal records: it is handed no text, of a {@code String} or of a value. */
    static final Object NO_TEXT = new Object() {
        @Override
        public String toString() {
            return "no text";
        }
    };

    private static final ThreadLocal<Object> HANDED = new ThreadLocal<>();

    private HandedWrites() {
    }

    private static RuntimeException handed(Object what, RuntimeException answer) {
        HANDED.set(what);
        return answer;
    }

    /**
     * Runs {@code write}, a write of {@code text}; where it is refused, its refusal must have been handed
     * {@code text} itself, the same reference, or no text for a length, or an {@link AssertionError} is thrown in
     * place of the refusal.
     */
    static void writingText(String text, Runnable write) {
        HANDED.remove();
        try {
            write.run();
        } catch (DateTimeParserException | SpanParserException | DateTimeTextException | SpanTextException
                | EpochSecondsTextException e) {
            Object handed = HANDED.get();
            if (handed != text && handed != NO_TEXT) {
                throw new AssertionError("a refused write of a text handed its refusal " + handed
                        + ", where it was given " + text, e);
            }
            throw e;
        } finally {
            HANDED.remove();
        }
    }

    /**
     * Runs {@code write}, a write of a value; where it is refused, its refusal must have been handed what
     * {@code spelt} appends, a write of the same value by a format of the same spelling and no bound, or
     * {@link #NOTHING} where {@code spelt} refuses it too, or no text for a length, or an {@link AssertionError} is
     * thrown in place of the refusal.
     */
    static void writingValue(Consumer<StringBuilder> spelt, Runnable write) {
        HANDED.remove();
        try {
            write.run();
        } catch (DateTimeParserException | SpanParserException | DateTimeTextException | SpanTextException
                | EpochSecondsTextException e) {
            Object handed = HANDED.get();
            HANDED.remove();
            Object expected;
            try {
                StringBuilder sink = new StringBuilder();
                spelt.accept(sink);
                expected = sink.toString();
            } catch (DateTimeTextException | SpanTextException | EpochSecondsTextException unwritable) {
                expected = NOTHING;
            }
            boolean same = expected == NOTHING ? handed == NOTHING
                    : handed == NO_TEXT || handed instanceof String s && s.equals(expected);
            if (!same) {
                throw new AssertionError("a refused write of a value handed its refusal " + handed
                        + ", where the write would have appended " + expected, e);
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
            return handed(text, DateFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return handed(text, DateFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason) {
            return handed(NOTHING, DateFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };

    /** A {@link TimeFormat} write refusal answering the library's exception, recording what it is handed. */
    static final TimeFormat.WriteRefusal TIME = new TimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                int index) {
            return handed(text, TimeFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return handed(text, TimeFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, TimeFormat format, long bound) {
            return handed(text, TimeFormat.WriteRefusal.throwing().fractionDigits(text, format, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return handed(text, TimeFormat.WriteRefusal.throwing().limit(text, format, limit, bound, index));
        }

        @Override
        public RuntimeException unwritable(TimeFormat format, DateTimeTextException.Reason reason) {
            return handed(NOTHING, TimeFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };

    /** A {@link DateTimeFormat} write refusal answering the library's exception, recording what it is handed. */
    static final DateTimeFormat.WriteRefusal DATE_TIME = new DateTimeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return handed(text, DateTimeFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return handed(text, DateTimeFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DateTimeFormat format, long bound) {
            return handed(text, DateTimeFormat.WriteRefusal.throwing().fractionDigits(text, format, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                long bound, int index) {
            return handed(text, DateTimeFormat.WriteRefusal.throwing().limit(text, format, limit, bound, index));
        }

        @Override
        public RuntimeException unwritable(DateTimeFormat format, DateTimeTextException.Reason reason) {
            return handed(NOTHING, DateTimeFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };

    /** A {@link DurationFormat} write refusal answering the library's exception, recording what it is handed. */
    static final DurationFormat.WriteRefusal DURATION = new DurationFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return handed(text, DurationFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException length(DurationFormat format, DurationConstraintException.Constraint constraint,
                long count, long bound) {
            return handed(NO_TEXT, DurationFormat.WriteRefusal.throwing().length(format, constraint, count, bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return handed(text, DurationFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, DurationFormat format, long bound) {
            return handed(text, DurationFormat.WriteRefusal.throwing().fractionDigits(text, format, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return handed(text, DurationFormat.WriteRefusal.throwing().limit(text, format, limit, bound, index));
        }

        @Override
        public RuntimeException unwritable(DurationFormat format, SpanTextException.Reason reason) {
            return handed(NOTHING, DurationFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };

    /** A {@link PeriodFormat} write refusal answering the library's exception, recording what it is handed. */
    static final PeriodFormat.WriteRefusal PERIOD = new PeriodFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                int index) {
            return handed(text, PeriodFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException length(PeriodFormat format, PeriodConstraintException.Constraint constraint,
                long count, long bound) {
            return handed(NO_TEXT, PeriodFormat.WriteRefusal.throwing().length(format, constraint, count, bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return handed(text, PeriodFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                long bound, int index) {
            return handed(text, PeriodFormat.WriteRefusal.throwing().limit(text, format, limit, bound, index));
        }

        @Override
        public RuntimeException unwritable(PeriodFormat format, SpanTextException.Reason reason) {
            return handed(NOTHING, PeriodFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };

    /** A {@link EpochSecondsFormat} write refusal answering the library's exception, recording what it is handed. */
    static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS = new EpochSecondsFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return handed(text, EpochSecondsFormat.WriteRefusal.throwing().syntax(text, format, reason, index));
        }

        @Override
        public RuntimeException maxDigits(CharSequence text, EpochSecondsFormat format, long bound, int index) {
            return handed(text, EpochSecondsFormat.WriteRefusal.throwing().maxDigits(text, format, bound, index));
        }

        @Override
        public RuntimeException length(EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
            return handed(NO_TEXT, EpochSecondsFormat.WriteRefusal.throwing().length(format, constraint, count, bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return handed(text, EpochSecondsFormat.WriteRefusal.throwing().bound(text, format, constraint, bound));
        }

        @Override
        public RuntimeException unwritable(EpochSecondsFormat format, EpochSecondsTextException.Reason reason) {
            return handed(NOTHING, EpochSecondsFormat.WriteRefusal.throwing().unwritable(format, reason));
        }
    };
}
