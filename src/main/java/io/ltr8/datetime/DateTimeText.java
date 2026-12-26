package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeTextException.Reason;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * The RFC 3339 text of a value or of its fields, written as ASCII octets: what {@link DateTimeGrammar} reads, its
 * fraction the fewest digits that state the value. The value is judged and the room counted before an octet is
 * written, so a refusal is the only way out and no partial text escapes.
 */
final class DateTimeText {

    private static final int DATE = 10;
    private static final int TIME = 8;
    private static final int NUMERIC_OFFSET = 6;
    private static final int NANO_DIGITS = 9;
    private static final int LONGEST_TIME = TIME + 1 + NANO_DIGITS + NUMERIC_OFFSET;
    private static final int LARGEST_YEAR = 9999;
    private static final int LARGEST_NANO = 999_999_999;
    private static final int MOST_OFFSET_SECONDS = 23 * 3600 + 59 * 60;
    private static final int[] POWERS_OF_TEN = {1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000,
        100_000_000};

    private DateTimeText() {
    }

    static String date(LocalDate date) {
        Objects.requireNonNull(date, "date");
        checkYear(date.getYear());
        byte[] text = new byte[DATE];
        writeDate(text, 0, date.getYear(), date.getMonthValue(), date.getDayOfMonth());
        return new String(text, StandardCharsets.ISO_8859_1);
    }

    static String time(OffsetTime time, ZeroOffset zeroOffset) {
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(zeroOffset, "zeroOffset");
        int offset = offsetSeconds(time.getOffset());
        byte[] text = new byte[LONGEST_TIME];
        int end = writeTime(text, 0, time.getHour(), time.getMinute(), time.getSecond(), time.getNano(), offset,
                unknown(offset, zeroOffset), ZReading.RFC_9557);
        return new String(text, 0, end, StandardCharsets.ISO_8859_1);
    }

    static String dateTime(OffsetDateTime dateTime, ZeroOffset zeroOffset) {
        Objects.requireNonNull(dateTime, "dateTime");
        Objects.requireNonNull(zeroOffset, "zeroOffset");
        checkYear(dateTime.getYear());
        int offset = offsetSeconds(dateTime.getOffset());
        byte[] text = new byte[DATE + 1 + LONGEST_TIME];
        int end = writeDateTime(text, 0, dateTime.getYear(), dateTime.getMonthValue(), dateTime.getDayOfMonth(),
                dateTime.getHour(), dateTime.getMinute(), dateTime.getSecond(), dateTime.getNano(), offset,
                unknown(offset, zeroOffset), ZReading.RFC_9557);
        return new String(text, 0, end, StandardCharsets.ISO_8859_1);
    }

    /** The caller's word is asked only of an offset of zero: a value at any other names its offset. */
    private static boolean unknown(int offsetSeconds, ZeroOffset zeroOffset) {
        return offsetSeconds == 0 && zeroOffset == ZeroOffset.UNKNOWN;
    }

    static int writeDate(int year, int month, int day, byte[] destination, int offset) {
        checkDate(year, month, day);
        Objects.checkFromIndexSize(offset, DATE, Objects.requireNonNull(destination, "destination").length);
        return writeDate(destination, offset, year, month, day);
    }

    static int writeTime(int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset,
            ZReading zReading, byte[] destination, int offset) {
        checkTime(hour, minute, second, nano, offsetSeconds, unknownOffset);
        Objects.requireNonNull(zReading, "zReading");
        checkRoom(destination, offset, 0, nano, letter(offsetSeconds, unknownOffset, zReading));
        return writeTime(destination, offset, hour, minute, second, nano, offsetSeconds, unknownOffset, zReading);
    }

    static int writeDateTime(int year, int month, int day, int hour, int minute, int second, int nano,
            int offsetSeconds, boolean unknownOffset, ZReading zReading, byte[] destination, int offset) {
        checkDate(year, month, day);
        checkTime(hour, minute, second, nano, offsetSeconds, unknownOffset);
        Objects.requireNonNull(zReading, "zReading");
        checkRoom(destination, offset, DATE + 1, nano, letter(offsetSeconds, unknownOffset, zReading));
        return writeDateTime(destination, offset, year, month, day, hour, minute, second, nano, offsetSeconds,
                unknownOffset, zReading);
    }

    private static void checkYear(int year) {
        if (year < 0 || year > LARGEST_YEAR) {
            throw new DateTimeTextException(Reason.YEAR);
        }
    }

    private static int offsetSeconds(ZoneOffset offset) {
        int seconds = offset.getTotalSeconds();
        if (seconds % 60 != 0) {
            throw new DateTimeTextException(Reason.OFFSET_SECONDS);
        }
        return seconds;
    }

    /** The fields of a date a read gives, and no other: a writer writes only what its reader reads back. */
    private static void checkDate(int year, int month, int day) {
        checkField("year", year, 0, LARGEST_YEAR);
        checkField("month", month, 1, 12);
        checkField("day", day, 1, DateTimeGrammar.lengthOfMonth(year, month));
    }

    private static void checkTime(int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset) {
        checkField("hour", hour, 0, 23);
        checkField("minute", minute, 0, 59);
        checkField("second", second, 0, 59);
        checkField("nano", nano, 0, LARGEST_NANO);
        checkField("offsetSeconds", offsetSeconds, -MOST_OFFSET_SECONDS, MOST_OFFSET_SECONDS);
        if (offsetSeconds % 60 != 0) {
            throw new IllegalArgumentException("offsetSeconds " + offsetSeconds + " is not a whole number of minutes, "
                    + "where the form's offset is hours and minutes");
        }
        if (unknownOffset && offsetSeconds != 0) {
            throw new IllegalArgumentException("unknownOffset is set with offsetSeconds " + offsetSeconds
                    + ", where the unknown offset is 0");
        }
    }

    static void checkField(String name, long value, long least, long most) {
        if (value < least || value > most) {
            throw new IllegalArgumentException(name + " " + value + " is outside " + least + " to " + most);
        }
    }

    /**
     * Refuses {@code destination} where it has too little room from {@code offset} for {@code before} octets and a
     * time: counted only where the room might be short, counting a fraction costing as much as writing it.
     */
    private static void checkRoom(byte[] destination, int offset, int before, int nano, boolean letter) {
        int size = Objects.requireNonNull(destination, "destination").length;
        if (offset < 0 || size - offset < before + LONGEST_TIME) {
            Objects.checkFromIndexSize(offset, before + timeLength(nano, letter), size);
        }
    }

    private static int timeLength(int nano, boolean letter) {
        int fraction = fractionDigits(nano);
        return TIME + (fraction == 0 ? 0 : 1 + fraction) + (letter ? 1 : NUMERIC_OFFSET);
    }

    /**
     * Whether the offset is written {@code Z}: the unknown offset under {@link ZReading#RFC_9557}, and a known 0
     * under {@link ZReading#RFC_3339}. Every other offset is written in digits, the unknown one under RFC 3339 as
     * {@code -00:00}.
     */
    private static boolean letter(int offsetSeconds, boolean unknownOffset, ZReading zReading) {
        return offsetSeconds == 0 && unknownOffset == (zReading == ZReading.RFC_9557);
    }

    /** The fewest digits that state {@code nano}: {@code .500} is {@code .5}, and a whole second has none. */
    static int fractionDigits(int nano) {
        if (nano == 0) {
            return 0;
        }
        int digits = NANO_DIGITS;
        for (int rest = nano; rest % 10 == 0; rest /= 10) {
            digits--;
        }
        return digits;
    }

    private static int writeDate(byte[] text, int at, int year, int month, int day) {
        pair(text, at, year / 100);
        pair(text, at + 2, year % 100);
        text[at + 4] = '-';
        pair(text, at + 5, month);
        text[at + 7] = '-';
        pair(text, at + 8, day);
        return at + DATE;
    }

    private static int writeDateTime(byte[] text, int at, int year, int month, int day, int hour, int minute,
            int second, int nano, int offsetSeconds, boolean unknownOffset, ZReading zReading) {
        writeDate(text, at, year, month, day);
        text[at + DATE] = 'T';
        return writeTime(text, at + DATE + 1, hour, minute, second, nano, offsetSeconds, unknownOffset, zReading);
    }

    private static int writeTime(byte[] text, int at, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset, ZReading zReading) {
        pair(text, at, hour);
        text[at + 2] = ':';
        pair(text, at + 3, minute);
        text[at + 5] = ':';
        pair(text, at + 6, second);
        int end = at + TIME;
        int fraction = fractionDigits(nano);
        if (fraction != 0) {
            text[end] = '.';
            fraction(text, end + 1, nano, fraction);
            end += 1 + fraction;
        }
        if (letter(offsetSeconds, unknownOffset, zReading)) {
            text[end] = 'Z';
            return end + 1;
        }
        text[end] = (byte) (offsetSeconds < 0 || unknownOffset ? '-' : '+');
        int minutes = Math.abs(offsetSeconds) / 60;
        pair(text, end + 1, minutes / 60);
        text[end + 3] = ':';
        pair(text, end + 4, minutes % 60);
        return end + NUMERIC_OFFSET;
    }

    /**
     * Appends the date's text to {@code sink}, as {@link #writeDate} writes it into octets: a format's write, which has
     * judged the fields and the options before a character is appended.
     */
    static void appendDate(StringBuilder sink, int year, int month, int day) {
        pair(sink, year / 100);
        pair(sink, year % 100);
        sink.append('-');
        pair(sink, month);
        sink.append('-');
        pair(sink, day);
    }

    /** Appends the date-time's text to {@code sink}, as {@link #appendDate} and {@link #appendTime} do. */
    static void appendDateTime(StringBuilder sink, int year, int month, int day, int hour, int minute, int second,
            int nano, int offsetSeconds, boolean unknownOffset, ZReading zReading) {
        appendDate(sink, year, month, day);
        sink.append('T');
        appendTime(sink, hour, minute, second, nano, offsetSeconds, unknownOffset, zReading);
    }

    /** Appends the time's text to {@code sink}, as {@link #writeTime} writes it into octets, under {@code zReading}. */
    static void appendTime(StringBuilder sink, int hour, int minute, int second, int nano, int offsetSeconds,
            boolean unknownOffset, ZReading zReading) {
        pair(sink, hour);
        sink.append(':');
        pair(sink, minute);
        sink.append(':');
        pair(sink, second);
        int fraction = fractionDigits(nano);
        if (fraction != 0) {
            sink.append('.');
            appendFraction(sink, nano, fraction);
        }
        if (letter(offsetSeconds, unknownOffset, zReading)) {
            sink.append('Z');
            return;
        }
        sink.append(offsetSeconds < 0 || unknownOffset ? '-' : '+');
        int minutes = Math.abs(offsetSeconds) / 60;
        pair(sink, minutes / 60);
        sink.append(':');
        pair(sink, minutes % 60);
    }

    /** The fraction of {@code nano} in its first {@code fraction} digits, appended. */
    static void appendFraction(StringBuilder sink, int nano, int fraction) {
        int value = nano / POWERS_OF_TEN[NANO_DIGITS - fraction];
        for (int power = POWERS_OF_TEN[fraction - 1]; power > 0; power /= 10) {
            sink.append((char) ('0' + value / power % 10));
        }
    }

    private static void pair(StringBuilder sink, int value) {
        sink.append((char) ('0' + value / 10)).append((char) ('0' + value % 10));
    }

    /** {@code value}, {@code 0} to {@code 99}, as two digits from {@code at}: no loop for the fields of two. */
    private static void pair(byte[] text, int at, int value) {
        text[at] = (byte) ('0' + value / 10);
        text[at + 1] = (byte) ('0' + value % 10);
    }

    /** {@code value}, not negative, as {@code width} decimal digits from {@code at}, zero padded. */
    static void digits(byte[] text, int at, int value, int width) {
        for (int i = at + width - 1; i >= at; i--) {
            text[i] = (byte) ('0' + value % 10);
            value /= 10;
        }
    }

    /** The fraction of {@code nano} in its first {@code fraction} digits from {@code at}, the rest being zeros. */
    static void fraction(byte[] text, int at, int nano, int fraction) {
        digits(text, at, nano / POWERS_OF_TEN[NANO_DIGITS - fraction], fraction);
    }
}
