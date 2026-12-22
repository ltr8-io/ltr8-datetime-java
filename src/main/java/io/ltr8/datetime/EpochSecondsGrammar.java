package io.ltr8.datetime;

import java.util.Objects;

/**
 * The one scanner and the one writer behind every form of {@link EpochSeconds}, over a {@link CharSequence} or octets
 * ({@link Input}). The form is {@code ["-"] 1*DIGIT}, a digit {@code 0} to {@code 9} and nothing else, with no
 * leading {@code 0} unless the parser allows one. A scan answers a {@code long}: the count where the text is of the
 * form, or a refusal at an index, below every count, so that it builds nothing.
 *
 * <p>A count is exact to {@link #PAST}, ten times the widest bound, and every count of more digits is held there:
 * no bound reaches it, so the count is refused for its bound whatever its digits, and the sum never wraps.
 */
final class EpochSecondsGrammar {

    /** The widest a bound may be set, either side of zero: what RFC 9651's {@code sf-integer} of 15 digits holds. */
    static final long WIDEST = 999_999_999_999_999L;
    /** The least and the greatest count admitted where no bound is set: the years 0000 to 9999 of the other formats. */
    static final long LEAST_DEFAULT = -62_167_219_200L;
    static final long GREATEST_DEFAULT = 253_402_300_799L;

    /** Past every bound, and far from overflow when one more digit is added to it. */
    private static final long PAST = 10 * (WIDEST + 1);
    /** A refusal at index {@code i} is {@code REFUSED + i}: below {@code -PAST}, so no count is one. */
    private static final long REFUSED = Long.MIN_VALUE;

    private EpochSecondsGrammar() {
    }

    /** The count over {@code [from, to)}, held at {@code ±PAST} past it, or a refusal: {@link #isRefusal}. */
    static long scan(Object text, int from, int to, boolean leadingZeros) {
        int i = from;
        boolean negative = i < to && Input.charAt(text, i) == '-';
        if (negative) {
            i++;
        }
        if (i == to || !isDigit(Input.charAt(text, i))) {
            return REFUSED + i;
        }
        if (!leadingZeros && Input.charAt(text, i) == '0') {
            // 0 alone is a count; anything after it, a digit among them, is refused where it stands.
            return i + 1 < to ? REFUSED + i + 1 : 0;
        }
        long count = 0;
        for (; i < to; i++) {
            char c = Input.charAt(text, i);
            if (!isDigit(c)) {
                return REFUSED + i;
            }
            count = Math.min(count * 10 + (c - '0'), PAST);
        }
        return negative ? -count : count;
    }

    static boolean isRefusal(long scanned) {
        return scanned < -PAST;
    }

    static int index(long refusal) {
        return (int) (refusal - REFUSED);
    }

    /** {@link Character#isDigit} is not used: it takes the digits of every script, a fullwidth one among them. */
    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /**
     * {@link DateTimeSyntaxException#detail()} of a refusal at {@code index}: what stands there is looked at again, so
     * that a refusal carries no more than its reason and index. It names no character and no number of the text.
     */
    static String detail(CharSequence text, int from, int to, int index) {
        if (index >= to) {
            return "expected a digit at index " + index + ", where the text ends";
        }
        if (index > from && isDigit(Input.charAt(text, index))) {
            return "the digit at index " + index + " follows a leading 0, which only allowLeadingZeros admits";
        }
        return "unexpected character at index " + index;
    }

    /**
     * The text of a count, which every read of {@link EpochSeconds} answers as its text and every writer writes:
     * {@code -} before a negative count, then its digits with no leading zero, and {@code 0} for zero, so that
     * {@code -0} and {@code 007} are answered {@code 0} and {@code 7}.
     */
    static String text(long seconds) {
        return Long.toString(seconds);
    }

    /** Writes {@link #text} of {@code seconds} as ASCII octets, once the room is counted. */
    static int write(long seconds, byte[] destination, int offset) {
        int length = length(seconds);
        Objects.checkFromIndexSize(offset, length, Objects.requireNonNull(destination, "destination").length);
        int end = offset + length;
        // Each digit is taken from the negative magnitude, which holds Long.MIN_VALUE's.
        long rest = seconds < 0 ? seconds : -seconds;
        for (int i = end - 1; i >= offset + (seconds < 0 ? 1 : 0); i--) {
            destination[i] = (byte) ('0' - rest % 10);
            rest /= 10;
        }
        if (seconds < 0) {
            destination[offset] = '-';
        }
        return end;
    }

    private static int length(long seconds) {
        int length = seconds < 0 ? 2 : 1;
        for (long rest = seconds < 0 ? seconds : -seconds; rest <= -10; rest /= 10) {
            length++;
        }
        return length;
    }
}
