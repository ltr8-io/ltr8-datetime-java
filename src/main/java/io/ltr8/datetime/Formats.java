package io.ltr8.datetime;

import io.ltr8.unicode.units.CodePoints;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/** What the formats share: the checks a read makes of its arguments, and the text and the empty a read answers. */
final class Formats {

    static final int LARGEST_YEAR = 9999;

    private Formats() {
    }

    static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    static CharSequence checked(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return text;
    }

    static byte[] checked(byte[] text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        return text;
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and nothing is copied twice. */
    static String string(CharSequence text, int from, int to) {
        if (text instanceof String string) {
            return string.substring(from, to);
        }
        return new StringBuilder(to - from).append(text, from, to).toString();
    }

    /** The range of octets a read admitted, every one an ASCII character. */
    static String string(byte[] text, int from, int to) {
        return new String(text, from, to - from, StandardCharsets.ISO_8859_1);
    }

    /**
     * What a value function made, which must not be null: a null is a {@link NullPointerException} naming the value
     * function, from {@code readValue} and {@code tryReadValue} alike, so that no read answers null and a try read's
     * empty answer is a refusal alone.
     */
    static <T> T made(T value) {
        return Objects.requireNonNull(value, "the value function answered null");
    }

    /** What a quiet read answered, empty where it is {@code refused}. */
    @SuppressWarnings("unchecked")
    static <T> Optional<T> optional(Object answer, Object refused) {
        return answer == refused ? Optional.empty() : Optional.ofNullable((T) answer);
    }

    /**
     * Whether the range's length in code points is within {@code [minLength, maxLength]}: -1 where it is shorter, 1
     * where it is longer, and 0 where it is within.
     */
    static int length(Object text, int from, int to, int minLength, int maxLength) {
        if (text instanceof byte[] octets) {
            return CodePoints.isShorterThan(octets, from, to, minLength) ? -1
                    : CodePoints.isLongerThan(octets, from, to, maxLength) ? 1 : 0;
        }
        CharSequence sequence = (CharSequence) text;
        return CodePoints.isShorterThan(sequence, from, to, minLength) ? -1
                : CodePoints.isLongerThan(sequence, from, to, maxLength) ? 1 : 0;
    }

    /**
     * The range's length in code points, counted for a length refusal only: a {@code byte[]}'s as UTF-8, each
     * ill-formed subpart one code point.
     */
    static long count(Object text, int from, int to) {
        return text instanceof byte[] octets ? CodePoints.length(octets, from, to)
                : CodePoints.length((CharSequence) text, from, to);
    }
}
