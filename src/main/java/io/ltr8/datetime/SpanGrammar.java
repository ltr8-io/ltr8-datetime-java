package io.ltr8.datetime;

import io.ltr8.datetime.SpanLimitException.Limit;
import io.ltr8.datetime.SpanSyntaxException.Reason;

/**
 * The one scanner behind every form of {@link Durations} and {@link Periods}, over a {@link CharSequence} or octets
 * ({@link Input}). A scan answers a {@code long}: the span's magnitude where the text is one, its sign the text's, and
 * otherwise a refusal packed by {@link #refusal}, of a reason or a limit, negative, so that it builds nothing. The form is
 * walked once from the left, each component added to the sum as it is passed, and what the walk found is judged after it in
 * the order {@link SpanSyntaxException} states. The sum is exact in a {@code long}: a component that would take it past the
 * span's range leaves it {@link #PAST}, never wrapped.
 */
final class SpanGrammar {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long NANOS_PER_MINUTE = 60 * NANOS_PER_SECOND;
    private static final long NANOS_PER_HOUR = 60 * NANOS_PER_MINUTE;
    private static final long NANOS_PER_DAY = 24 * NANOS_PER_HOUR;
    private static final long NANOS_PER_WEEK = 7 * NANOS_PER_DAY;
    private static final int NANO_DIGITS = 9;
    private static final int MONTHS_PER_YEAR = 12;
    /** A duration's widest magnitude, the most a signed 64-bit count of nanoseconds holds. */
    private static final long LONGEST_NANOS = Long.MAX_VALUE;
    /** The sum once a component has taken it past the span's range; a sum in range is never negative. */
    private static final long PAST = -1;

    /** What belonged where a refusal's index is, by the number a refusal carries. */
    private static final String[] EXPECTED = {null, "a digit", "'P'", "'-' or 'P'", "'W' or 'D'", "'T'",
        "a digit or 'T'", "'H', 'M', 'S' or '.'", "'M', 'S' or '.'", "'S' or '.'", "'S'", "'Y' or 'M'", "'M'"};
    private static final int NONE = 0;
    private static final int DIGIT = 1;
    private static final int P = 2;
    private static final int SIGN_OR_P = 3;
    private static final int WEEK_OR_DAY = 4;
    private static final int T = 5;
    private static final int DIGIT_OR_T = 6;
    /** What may follow a number of a duration's time part, by the last of {@code H}, {@code M}, {@code S} passed. */
    private static final int TIME_DESIGNATORS = 7;
    private static final int S = 10;
    private static final int YEAR_OR_MONTH = 11;
    private static final int MONTH = 12;

    private static final Reason[] REASONS = Reason.values();
    private static final Limit[] LIMITS = Limit.values();
    /** The bit of a refusal's code that makes it a limit's, above every reason's ordinal. */
    private static final int LIMIT = 0x10;

    /*
     * A reason's ordinal at or past LIMIT would read as a limit, and a limit's past it would spill into the expected
     * field: checked once, as the class loads, so that a scan pays nothing for it.
     */
    static {
        if (REASONS.length > LIMIT || LIMITS.length > LIMIT) {
            throw new IllegalStateException("a reason's or a limit's ordinal reaches the limit bit of a refusal's code");
        }
    }

    private SpanGrammar() {
    }

    /** Whether the span over {@code [from, to)}, admitted, is negative. */
    static boolean negative(Object text, int from, int to) {
        return from < to && Input.charAt(text, from) == '-';
    }

    /** The magnitude in nanoseconds where {@code [from, to)} is a duration. */
    static long duration(Object text, int from, int to) {
        boolean negative = negative(text, from, to);
        int i = negative ? from + 1 : from;
        if (i == to || Input.charAt(text, i) != 'P') {
            return refusal(i == to ? Reason.END : Reason.DESIGNATOR, i, negative ? P : SIGN_OR_P);
        }
        i++;
        long sum = 0;
        int pastAt = -1;
        boolean any = false;
        if (i < to && isDigit(Input.charAt(text, i))) {
            int start = i;
            i = digitsEnd(text, i, to);
            if (i == to) {
                return refusal(Reason.END, i, WEEK_OR_DAY);
            }
            char d = Input.charAt(text, i);
            if (d == 'Y' || d == 'M') {
                return refusal(Reason.COMPONENT, i, NONE);
            }
            if (d != 'W' && d != 'D') {
                return refusal(Reason.DESIGNATOR, i, WEEK_OR_DAY);
            }
            sum = plus(sum, component(text, start, i, d == 'W' ? NANOS_PER_WEEK : NANOS_PER_DAY, 0), LONGEST_NANOS);
            pastAt = sum == PAST ? start : pastAt;
            any = true;
            i++;
            if (d == 'W' && i < to) {
                return refusal(Reason.TRAILING, i, NONE);
            }
        }
        int fraction = -1;
        if (i < to) {
            if (Input.charAt(text, i) != 'T') {
                return any ? refusal(Reason.DESIGNATOR, i, T) : refusal(Reason.DIGIT, i, DIGIT_OR_T);
            }
            i++;
            // RFC 3339's dur-time puts a component after every T; PT, with none at all, is EMPTY.
            if (i == to && any) {
                return refusal(Reason.END, i, DIGIT);
            }
            int passed = 0;
            while (i < to) {
                if (!isDigit(Input.charAt(text, i))) {
                    return refusal(Reason.DIGIT, i, DIGIT);
                }
                int start = i;
                i = digitsEnd(text, i, to);
                int expected = TIME_DESIGNATORS + passed;
                if (i == to) {
                    return refusal(Reason.END, i, expected);
                }
                char c = Input.charAt(text, i);
                long nano = 0;
                int end = i;
                if (c == '.') {
                    fraction = ++i;
                    if (i == to || !isDigit(Input.charAt(text, i))) {
                        return refusal(i == to ? Reason.END : Reason.DIGIT, i, DIGIT);
                    }
                    i = digitsEnd(text, i, to);
                    if (i == to || Input.charAt(text, i) != 'S') {
                        return refusal(i == to ? Reason.END : Reason.DESIGNATOR, i, S);
                    }
                    c = 'S';
                    nano = nano(text, fraction, i);
                }
                int rank = c == 'H' ? 1 : c == 'M' ? 2 : c == 'S' ? 3 : 0;
                if (rank == 0) {
                    return refusal(Reason.DESIGNATOR, i, expected);
                }
                if (rank <= passed) {
                    return refusal(Reason.ORDER, i, NONE);
                }
                long before = sum;
                sum = plus(sum, component(text, start, end, rank == 1 ? NANOS_PER_HOUR : rank == 2 ? NANOS_PER_MINUTE
                        : NANOS_PER_SECOND, nano), LONGEST_NANOS);
                pastAt = sum == PAST && before != PAST ? start : pastAt;
                any = true;
                passed = rank;
                i++;
                if (rank == 3) {
                    break;
                }
            }
            if (i < to) {
                return refusal(Reason.TRAILING, i, NONE);
            }
        }
        if (!any) {
            return refusal(Reason.EMPTY, to, NONE);
        }
        if (fraction >= 0 && fraction + NANO_DIGITS < to && isDigit(Input.charAt(text, fraction + NANO_DIGITS))) {
            return refusal(Limit.FRACTION_LENGTH, fraction + NANO_DIGITS);
        }
        if (sum == PAST) {
            return refusal(Limit.MAGNITUDE, pastAt);
        }
        return sum;
    }

    /** The magnitude in months where {@code [from, to)} is a period. */
    static long period(Object text, int from, int to) {
        boolean negative = negative(text, from, to);
        int i = negative ? from + 1 : from;
        if (i == to || Input.charAt(text, i) != 'P') {
            return refusal(i == to ? Reason.END : Reason.DESIGNATOR, i, negative ? P : SIGN_OR_P);
        }
        i++;
        // An int reaches one further below zero than above it.
        long limit = negative ? -(long) Integer.MIN_VALUE : Integer.MAX_VALUE;
        long sum = 0;
        int pastAt = -1;
        int passed = 0;
        while (i < to) {
            char c = Input.charAt(text, i);
            if (c == 'T') {
                return refusal(Reason.COMPONENT, i, NONE);
            }
            if (!isDigit(c)) {
                return refusal(Reason.DIGIT, i, DIGIT);
            }
            int start = i;
            i = digitsEnd(text, i, to);
            int expected = passed == 0 ? YEAR_OR_MONTH : MONTH;
            if (i == to) {
                return refusal(Reason.END, i, expected);
            }
            c = Input.charAt(text, i);
            int rank = c == 'Y' ? 1 : c == 'M' ? 2 : 0;
            if (rank == 0) {
                return refusal(c == 'W' || c == 'D' ? Reason.COMPONENT : Reason.DESIGNATOR, i, expected);
            }
            if (rank <= passed) {
                return refusal(Reason.ORDER, i, NONE);
            }
            long before = sum;
            sum = plus(sum, component(text, start, i, rank == 1 ? MONTHS_PER_YEAR : 1, 0), limit);
            pastAt = sum == PAST && before != PAST ? start : pastAt;
            passed = rank;
            i++;
            if (rank == 2) {
                break;
            }
        }
        if (i < to) {
            return refusal(Reason.TRAILING, i, NONE);
        }
        if (passed == 0) {
            return refusal(Reason.EMPTY, to, NONE);
        }
        if (sum == PAST) {
            return refusal(Limit.MONTHS_RANGE, pastAt);
        }
        return sum;
    }

    /** {@code sum + component}, or {@link #PAST} where that is past {@code limit} or {@code sum} already is. */
    private static long plus(long sum, long component, long limit) {
        return sum == PAST || component == PAST || component > limit - sum ? PAST : sum + component;
    }

    /**
     * The digits over {@code [start, end)} times {@code unit}, plus {@code extra}, or {@link #PAST} where that is
     * past {@code Long.MAX_VALUE}, which is past every span's range.
     */
    private static long component(Object text, int start, int end, long unit, long extra) {
        long value = 0;
        for (int i = start; i < end; i++) {
            int digit = Input.charAt(text, i) - '0';
            if (value > (Long.MAX_VALUE - digit) / 10) {
                return PAST;
            }
            value = value * 10 + digit;
        }
        return value > (Long.MAX_VALUE - extra) / unit ? PAST : value * unit + extra;
    }

    /** The nanoseconds of the fraction over {@code [at, end)}, from its first nine digits; more is refused. */
    private static long nano(Object text, int at, int end) {
        long nano = 0;
        int digits = 0;
        for (int i = at; i < end && digits < NANO_DIGITS; i++, digits++) {
            nano = nano * 10 + (Input.charAt(text, i) - '0');
        }
        for (; digits < NANO_DIGITS; digits++) {
            nano *= 10;
        }
        return nano;
    }

    private static int digitsEnd(Object text, int at, int to) {
        int i = at;
        while (i < to && isDigit(Input.charAt(text, i))) {
            i++;
        }
        return i;
    }

    /** {@link Character#isDigit} is not used: it takes the digits of every script, a fullwidth one among them. */
    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** A refusal as a scan answers it: negative, whatever the index. */
    private static long refusal(Reason reason, int index, int expected) {
        return ~((long) index << 9 | expected << 5 | reason.ordinal());
    }

    private static long refusal(Limit limit, int index) {
        return ~((long) index << 9 | LIMIT | limit.ordinal());
    }

    static boolean isLimit(long refusal) {
        return (~refusal & LIMIT) != 0;
    }

    static Reason reason(long refusal) {
        return REASONS[(int) (~refusal & 0x1F)];
    }

    static Limit limit(long refusal) {
        return LIMITS[(int) (~refusal & 0xF)];
    }

    /**
     * The figure of {@code limit} that the span over {@code [from, to)} passed, which {@link SpanLimitException#bound()}
     * answers: a period's range ends one further below zero than above it.
     */
    static long bound(Object text, int from, int to, Limit limit) {
        return switch (limit) {
            case FRACTION_LENGTH -> NANO_DIGITS;
            case MAGNITUDE -> LONGEST_NANOS;
            case MONTHS_RANGE -> negative(text, from, to) ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        };
    }

    static int index(long refusal) {
        return (int) (~refusal >>> 9);
    }

    /**
     * {@link SpanSyntaxException#detail()} of a refusal over {@code [from, to)} of a duration, or of a period where
     * {@code duration} is false: what belonged at its index is found by scanning the text again, so that a refusal
     * carries no more than its reason and index. It names no character and no number of the text.
     */
    static String detail(boolean duration, CharSequence text, int from, int to, Reason reason, int index) {
        long scanned = duration ? duration(text, from, to) : period(text, from, to);
        String expected = scanned < 0 ? EXPECTED[(int) (~scanned >>> 5 & 0xF)] : null;
        return switch (reason) {
            case DIGIT, DESIGNATOR -> "expected " + expected + " at index " + index;
            case END -> "expected " + expected + " at index " + index + ", where the text ends";
            case TRAILING -> "expected the end of the text at index " + index + ", where its form is complete";
            case COMPONENT -> "the component at index " + index + (duration
                    ? " is one a duration does not hold: a year and a month have no fixed number of seconds"
                    : " is one a period does not hold: a week, a day and a time part are no number of months");
            case ORDER -> "the designator at index " + index + " is out of order: " + (duration
                    ? "a duration's designators are W or D, then T, then H, M and S"
                    : "a period's designators are Y, then M") + ", each at most once";
            case EMPTY -> "expected a component at index " + index + ", where the text ends";
        };
    }
}
