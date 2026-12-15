package io.ltr8.datetime;

import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Quote;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Objects;

/**
 * The text a scan reads, a {@link CharSequence} or the octets of a {@code byte[]}, each octet the character of its
 * value: one scanner serves both, and octets are never copied into characters to be read.
 */
final class Input {

    private Input() {
    }

    /**
     * The character at {@code index}, as every read of one asks for it. A {@code String} is asked as one, so that its
     * reads stay direct in a program that passes other sequences too, where a sequence's {@code charAt} is an interface
     * call.
     */
    static char charAt(Object text, int index) {
        if (text instanceof String string) {
            return string.charAt(index);
        }
        return text instanceof byte[] octets ? (char) (octets[index] & 0xFF) : ((CharSequence) text).charAt(index);
    }

    /**
     * The text as a caller's refusal is handed it: the sequence itself, or a view of the octets made for the refusal,
     * so that an index into it is an index into the array.
     */
    static CharSequence sequence(Object text) {
        return text instanceof byte[] octets ? new Octets(octets) : (CharSequence) text;
    }

    /**
     * The quotation of {@code [from, to)} of a text a parse refused; of the octets a refusal is handed, of the text
     * UTF-8 decodes them to, each maximal subpart of an ill-formed sequence one U+FFFD.
     */
    static String quote(CharSequence text, int from, int to) {
        return text instanceof Octets view ? Quote.of(view.octets, from, to) : Quote.of(text, from, to);
    }

    /**
     * The character at {@code index}, read no further than {@code to}, as a message shows it: itself in quotes where
     * it is printable ASCII, and otherwise its code point, a pair whole. Octets are scanned as the characters of their
     * values, and one past ASCII is no code point, so it is named as the octet it is.
     */
    static String shownAt(CharSequence text, int index, int to) {
        if (text instanceof Octets view && view.octets[index] < 0) {
            return "the octet " + HexFormat.of().withUpperCase().toHexDigits(view.octets[index]);
        }
        int codePoint = CodePoints.at(text, index, to);
        return codePoint > 0x20 && codePoint < 0x7F ? "'" + (char) codePoint + "'" : CodePoints.name(codePoint);
    }

    /** What {@code toString} and {@code subSequence} return is a copy. */
    private static final class Octets implements CharSequence {

        private final byte[] octets;

        Octets(byte[] octets) {
            this.octets = octets;
        }

        @Override
        public int length() {
            return octets.length;
        }

        @Override
        public char charAt(int index) {
            return (char) (octets[index] & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, octets.length);
            return new String(octets, start, end - start, StandardCharsets.ISO_8859_1);
        }

        @Override
        public String toString() {
            return new String(octets, StandardCharsets.ISO_8859_1);
        }
    }
}
