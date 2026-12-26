package io.ltr8.datetime;

import java.time.Duration;
import java.time.Period;
import java.util.Comparator;
import java.util.OptionalLong;

/** What every builder of this package refuses, stated once over each format's order. */
final class Options {

    /** The greatest length of a span's text, in code points, unless an option sets another, and the most it may set. */
    static final int DEFAULT_MAX_LENGTH = 64;
    static final int GREATEST_MAX_LENGTH = 8 * DEFAULT_MAX_LENGTH;

    private Options() {
    }

    /** The least length a format judges: the one given, or 0. */
    static int minLength(Long given) {
        return given == null ? 0 : (int) (long) given;
    }

    /** The greatest length a format judges: the one given, or 64. */
    static int maxLength(Long given) {
        return given == null ? DEFAULT_MAX_LENGTH : (int) (long) given;
    }

    /** What an accessor answers of a figure whose absence is no restriction: the one given, or empty. */
    static OptionalLong given(Long figure) {
        return figure == null ? OptionalLong.empty() : OptionalLong.of(figure);
    }

    /** Refuses lengths that admit no text, and a greatest length past the most an option may set. */
    static void checkLengths(long minLength, long maxLength) {
        if (minLength < 0) {
            throw new IllegalArgumentException("minLength is negative: " + minLength);
        }
        if (maxLength < 1 || maxLength > GREATEST_MAX_LENGTH) {
            throw new IllegalArgumentException("maxLength is " + maxLength + ", and is from 1 to " + GREATEST_MAX_LENGTH);
        }
        if (minLength > maxLength) {
            throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, " + maxLength);
        }
    }

    /**
     * Refuses both forms of one side, and a range the bounds leave empty: a lower bound after the upper, or the two
     * at one value that an exclusive bound excludes. Two bounds at one value, both inclusive, admit that value.
     */
    static <T> void checkBounds(T min, T exclusiveMin, T max, T exclusiveMax, Comparator<? super T> order) {
        if (min != null && exclusiveMin != null) {
            throw new IllegalArgumentException("min " + min + " and exclusiveMin " + exclusiveMin
                    + " are both set, and a lower bound is one or the other");
        }
        if (max != null && exclusiveMax != null) {
            throw new IllegalArgumentException("max " + max + " and exclusiveMax " + exclusiveMax
                    + " are both set, and an upper bound is one or the other");
        }
        T lower = min != null ? min : exclusiveMin;
        T upper = max != null ? max : exclusiveMax;
        if (lower == null || upper == null) {
            return;
        }
        String bounds = (min != null ? "min " : "exclusiveMin ") + lower + (max != null ? " and max " : " and "
                + "exclusiveMax ") + upper;
        int sign = order.compare(lower, upper);
        if (sign > 0) {
            throw new IllegalArgumentException(bounds + " leave nothing between them: the lower is after the upper");
        }
        if (sign == 0 && (exclusiveMin != null || exclusiveMax != null)) {
            throw new IllegalArgumentException(bounds + " leave nothing between them: they are one value, which an "
                    + "exclusive bound excludes");
        }
    }

    /**
     * The message of a constraint exception, by the name its {@code Constraint} has in each of the five, made when it
     * is asked for and not when the exception is thrown: a bound's {@code toString} is the JDK's, and what it
     * allocates differs from one JDK to the next. It states the option and nothing of what was refused.
     */
    static String refusal(String subject, String constraint, String figure) {
        return switch (constraint) {
            case "MIN_LENGTH" -> "the text is shorter than minLength, " + figure + " code points";
            case "MAX_LENGTH" -> "the text is longer than maxLength, " + figure + " code points";
            case "FRACTION_DIGITS" -> "the " + subject + " is not a whole number of 10^-" + figure
                    + " seconds, as fractionDigits " + figure + " requires";
            case "MIN" -> "the " + subject + " is before min " + figure;
            case "EXCLUSIVE_MIN" -> "the " + subject + " is not after exclusiveMin " + figure;
            case "MAX" -> "the " + subject + " is after max " + figure;
            case "EXCLUSIVE_MAX" -> "the " + subject + " is not before exclusiveMax " + figure;
            default -> "the " + subject + " is not a multiple of multipleOf " + figure;
        };
    }

    /** Refuses a duration, unless null, whose magnitude is past what {@link DurationFormat} reads. */
    static void checkMagnitude(String name, Duration duration) {
        if (duration != null && (duration.compareTo(SpanText.LONGEST) > 0
                || duration.compareTo(SpanText.LONGEST_NEGATED) < 0)) {
            throw new IllegalArgumentException(name + " " + duration + " has a magnitude past 2^63 - 1 nanoseconds, "
                    + "which no duration read has");
        }
    }

    /** Refuses a period, unless null, with days, which have no number of months to compare. */
    static void checkNoDays(String name, Period period) {
        if (period != null && period.getDays() != 0) {
            throw new IllegalArgumentException(name + " " + period + " has days, where a period is a number of "
                    + "months");
        }
    }

    /** The step a value's nano-of-second must be a multiple of, 1 admitting every value. */
    static int fractionStep(long fractionDigits) {
        if (fractionDigits < 0 || fractionDigits > 9) {
            throw new IllegalArgumentException("fractionDigits is " + fractionDigits
                    + ", outside 0 to 9, the fractional-second digits of a nanosecond");
        }
        int step = 1;
        for (long i = fractionDigits; i < 9; i++) {
            step *= 10;
        }
        return step;
    }
}
