package io.ltr8.datetime;

import java.util.Objects;

/**
 * The one scanner and the one writer behind every read and write of {@link EpochSecondsFormat}, over a
 * {@link CharSequence} or octets ({@link Input}). The form is {@code ["-"] 1*DIGIT}, a digit {@code 0} to {@code 9} and
 * nothing else, with no leading {@code 0} unless the format allows one, and no more digits than the format's
 * {@code maxDigits}, where it is set. A scan answers a {@code long}: the count where the text is of the form, or a
 * refusal at an index, below every count, so that it builds nothing.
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

    /**
     * The count over {@code [from, to)}, held at {@code ±PAST} past it, or a refusal: {@link #isRefusal}. At most
     * {@code maxDigits} digits are read, leading zeros among them and the sign not; whatever follows them is refused
     * where it stands, a digit among them. {@link Integer#MAX_VALUE} is no bound.
     */
    static long scan(Object text, int from, int to, boolean leadingZeros, int maxDigits) {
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
        // The digits the bound admits end here; a character after them is refused there, a digit or any other.
        int end = (int) Math.min(to, (long) i + maxDigits);
        long count = 0;
        for (; i < end; i++) {
            char c = Input.charAt(text, i);
            if (!isDigit(c)) {
                return REFUSED + i;
            }
            count = Math.min(count * 10 + (c - '0'), PAST);
        }
        if (end < to) {
            return REFUSED + end;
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
            // A digit is refused after a leading 0, which maxDigits 1 refuses too, or past maxDigits.
            int start = Input.charAt(text, from) == '-' ? from + 1 : from;
            return index == start + 1 && Input.charAt(text, start) == '0'
                    ? "the digit at index " + index + " follows a leading 0, which allowLeadingZeros admits where"
                            + " maxDigits is not 1"
                    : pastMaxDigits(index);
        }
        return "unexpected character at index " + index;
    }

    /**
     * Whether a scan's refusal at {@code index} is of a digit past {@code maxDigits}: a digit that stands where the
     * digits the bound admits end, and not one after a leading 0 where leading zeros are refused, which is refused
     * whatever the bound.
     */
    static boolean isPastMaxDigits(Object text, int from, int to, boolean leadingZeros, int maxDigits, int index) {
        if (maxDigits == Integer.MAX_VALUE || index >= to || !isDigit(Input.charAt(text, index))) {
            return false;
        }
        int start = Input.charAt(text, from) == '-' ? from + 1 : from;
        return (long) index == (long) start + maxDigits && (leadingZeros || Input.charAt(text, start) != '0');
    }

    /** The detail of a digit past {@code maxDigits} at {@code index}, which needs nothing of the text. */
    static String pastMaxDigits(int index) {
        return "digit past maxDigits at index " + index;
    }

    /**
     * The text of a count, which every write of {@link EpochSecondsFormat} writes:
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

    /** The length of {@link #text} of {@code seconds}, its sign among it. */
    static int length(long seconds) {
        int length = seconds < 0 ? 2 : 1;
        for (long rest = seconds < 0 ? seconds : -seconds; rest <= -10; rest /= 10) {
            length++;
        }
        return length;
    }

    /** Appends {@link #text} of {@code seconds}, as {@link StringBuilder#append(long)} writes it. */
    static void append(StringBuilder sink, long seconds) {
        sink.append(seconds);
    }
}
