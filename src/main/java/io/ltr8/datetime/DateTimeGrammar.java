package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeLimitException.Limit;
import io.ltr8.datetime.DateTimeSyntaxException.Reason;

/**
 * The one scanner behind every read of {@link DateFormat}, {@link TimeFormat} and {@link DateTimeFormat}, over a
 * {@link CharSequence} or octets ({@link Input}). A scan answers a {@code long}: not negative where the text is of the
 * form and every field in range, and otherwise a refusal packed by {@link #refusal}, of a reason or a limit, so that it
 * builds nothing and a caller's function decides what a refusal is. The form is walked first and the fields judged
 * after it, in the order {@link DateTimeSyntaxException} states. The fields are read from the text once it is admitted,
 * at the places the form puts them.
 */
final class DateTimeGrammar {

    /** {@code d} is a digit and any other character itself. */
    private static final String DATE = "dddd-dd-dd";
    private static final String TIME = "dd:dd:dd";
    private static final String OFFSET_FIELDS = "dd:dd";

    /** What belonged where a refusal's index is, by the number a refusal carries; none for a field out of range. */
    private static final String[] EXPECTED = {null, "a digit", "'-'", "':'", "'T' or 't'",
        "'.', 'Z', 'z', '+' or '-'", "a digit, 'Z', 'z', '+' or '-'"};
    private static final int NONE = 0;
    private static final int DIGIT = 1;
    private static final int HYPHEN = 2;
    private static final int COLON = 3;
    private static final int DATE_TIME_SEPARATOR = 4;
    private static final int AFTER_SECONDS = 5;
    private static final int AFTER_FRACTION_DIGIT = 6;

    private static final Reason[] REASONS = Reason.values();
    private static final Limit[] LIMITS = Limit.values();
    /** The bit of a refusal's code that makes it a limit's, above every reason's ordinal. */
    private static final int LIMIT = 0x10;

    /*
     * A reason's ordinal at or past LIMIT would read as a limit, and a limit's as another limit: checked once, as the
     * class loads, so that a scan pays nothing for it.
     */
    static {
        if (REASONS.length > LIMIT || LIMITS.length > LIMIT) {
            throw new IllegalStateException("a reason's or a limit's ordinal reaches the limit bit of a refusal's code");
        }
    }

    static final int NANO_DIGITS = 9;
    private static final int FRACTION = TIME.length() + 1;
    /** Where a date-time's time begins, after its date and {@code T}. */
    static final int TIME_AT = DATE.length() + 1;
    /** {@code hh:mm:ssZ}. */
    private static final int SHORTEST_TIME = TIME.length() + 1;

    private DateTimeGrammar() {
    }

    /** 0 where {@code [from, to)} is a {@code full-date}. */
    static long date(Object text, int from, int to) {
        return to - from == DATE.length() && exactDate(text, from) ? 0 : scanDate(text, from, to);
    }

    /** The index of the offset where {@code [from, to)} is a {@code full-time}. */
    static long time(Object text, int from, int to) {
        int offset = exactTime(text, from, to);
        return offset >= 0 ? offset : scanTime(text, from, to);
    }

    /** The index of the offset where {@code [from, to)} is a {@code date-time}. */
    static long dateTime(Object text, int from, int to) {
        int at = from + TIME_AT;
        if (to - at >= SHORTEST_TIME && exactDate(text, from)) {
            char c = Input.charAt(text, at - 1);
            int offset = c == 'T' || c == 't' ? exactTime(text, at, to) : -1;
            if (offset >= 0) {
                return offset;
            }
        }
        return scanDateTime(text, from, to);
    }

    /**
     * Whether the {@code full-date} from {@code at} is of the form with every field in range, read in one pass that
     * branches on no character: the text most often given. What it does not admit, the scan judges, so that it decides
     * no refusal.
     */
    private static boolean exactDate(Object text, int at) {
        int y0 = digit(text, at);
        int y1 = digit(text, at + 1);
        int y2 = digit(text, at + 2);
        int y3 = digit(text, at + 3);
        int m0 = digit(text, at + 5);
        int m1 = digit(text, at + 6);
        int d0 = digit(text, at + 8);
        int d1 = digit(text, at + 9);
        if ((y0 | y1 | y2 | y3 | m0 | m1 | d0 | d1) < 0 || Input.charAt(text, at + 4) != '-'
                || Input.charAt(text, at + 7) != '-') {
            return false;
        }
        int month = m0 * 10 + m1;
        int day = d0 * 10 + d1;
        return month >= 1 && month <= 12 && day >= 1
                && day <= lengthOfMonth(((y0 * 10 + y1) * 10 + y2) * 10 + y3, month);
    }

    /**
     * The index of the offset of the {@code full-time} from {@code at} to {@code to}, where it is of the form with
     * every field in range, and otherwise -1, as {@link #exactDate} judges a date: a leap second is the scan's.
     */
    private static int exactTime(Object text, int at, int to) {
        if (to - at < SHORTEST_TIME) {
            return -1;
        }
        int h0 = digit(text, at);
        int h1 = digit(text, at + 1);
        int n0 = digit(text, at + 3);
        int n1 = digit(text, at + 4);
        int s0 = digit(text, at + 6);
        int s1 = digit(text, at + 7);
        if ((h0 | h1 | n0 | n1 | s0 | s1) < 0 || Input.charAt(text, at + 2) != ':' || Input.charAt(text, at + 5) != ':'
                || h0 * 10 + h1 > 23 || n0 > 5 || s0 > 5) {
            return -1;
        }
        int i = at + TIME.length();
        char c = Input.charAt(text, i);
        if (c == '.') {
            int first = ++i;
            while (i < to && isDigit(Input.charAt(text, i))) {
                i++;
            }
            if (i == first || i - first > NANO_DIGITS || i == to) {
                return -1;
            }
            c = Input.charAt(text, i);
        }
        if (c == 'Z' || c == 'z') {
            return i + 1 == to ? i : -1;
        }
        if ((c == '+' || c == '-') && to - i == 1 + OFFSET_FIELDS.length()) {
            int oh0 = digit(text, i + 1);
            int oh1 = digit(text, i + 2);
            int om0 = digit(text, i + 4);
            int om1 = digit(text, i + 5);
            if ((oh0 | oh1 | om0 | om1) >= 0 && Input.charAt(text, i + 3) == ':' && oh0 * 10 + oh1 <= 23 && om0 <= 5) {
                return i;
            }
        }
        return -1;
    }

    /** The digit at {@code index}, or a negative number where the character is not one: no branch is taken. */
    private static int digit(Object text, int index) {
        int digit = Input.charAt(text, index) - '0';
        return digit | (9 - digit) >> 31;
    }

    static long scanDate(Object text, int from, int to) {
        long end = form(text, from, DATE, to);
        if (end < 0) {
            return end;
        }
        if (end < to) {
            return refusal(Reason.TRAILING, (int) end, NONE);
        }
        return dateFault(text, from);
    }

    static long scanTime(Object text, int from, int to) {
        long offset = timeForm(text, from, to);
        if (offset < 0) {
            return offset;
        }
        if (offset - from - FRACTION > NANO_DIGITS) {
            return refusal(Limit.FRACTION_LENGTH, from + FRACTION + NANO_DIGITS);
        }
        long fault = timeFault(text, from, (int) offset);
        return fault < 0 ? fault : offset;
    }

    static long scanDateTime(Object text, int from, int to) {
        long separator = form(text, from, DATE, to);
        if (separator < 0) {
            return separator;
        }
        if (separator == to) {
            return refusal(Reason.END, to, DATE_TIME_SEPARATOR);
        }
        char c = Input.charAt(text, (int) separator);
        if (c != 'T' && c != 't') {
            return refusal(Reason.SEPARATOR, (int) separator, DATE_TIME_SEPARATOR);
        }
        int at = from + TIME_AT;
        long offset = timeForm(text, at, to);
        if (offset < 0) {
            return offset;
        }
        if (offset - at - FRACTION > NANO_DIGITS) {
            return refusal(Limit.FRACTION_LENGTH, at + FRACTION + NANO_DIGITS);
        }
        long fault = dateFault(text, from);
        if (fault < 0) {
            return fault;
        }
        fault = timeFault(text, at, (int) offset);
        return fault < 0 ? fault : offset;
    }

    /** The index after {@code form} matched at {@code at}. */
    private static long form(Object text, int at, String form, int to) {
        for (int k = 0; k < form.length(); k++) {
            int i = at + k;
            char f = Input.charAt(form, k);
            int expected = f == 'd' ? DIGIT : f == '-' ? HYPHEN : COLON;
            if (i == to) {
                return refusal(Reason.END, i, expected);
            }
            char c = Input.charAt(text, i);
            if (f == 'd' ? !isDigit(c) : c != f) {
                return refusal(f == 'd' ? Reason.DIGIT : Reason.SEPARATOR, i, expected);
            }
        }
        return at + form.length();
    }

    /** The index of the offset of the {@code full-time} at {@code at}, which runs to {@code to}. */
    private static long timeForm(Object text, int at, int to) {
        long form = form(text, at, TIME, to);
        if (form < 0) {
            return form;
        }
        int i = (int) form;
        int expected = AFTER_SECONDS;
        if (i < to && Input.charAt(text, i) == '.') {
            i++;
            if (i == to) {
                return refusal(Reason.END, i, DIGIT);
            }
            if (!isDigit(Input.charAt(text, i))) {
                return refusal(Reason.DIGIT, i, DIGIT);
            }
            while (i < to && isDigit(Input.charAt(text, i))) {
                i++;
            }
            expected = AFTER_FRACTION_DIGIT;
        }
        int offset = i;
        if (i == to) {
            return refusal(Reason.END, i, expected);
        }
        char c = Input.charAt(text, i);
        if (c == 'Z' || c == 'z') {
            i++;
        } else if (c == '+' || c == '-') {
            long fields = form(text, i + 1, OFFSET_FIELDS, to);
            if (fields < 0) {
                return fields;
            }
            i = (int) fields;
        } else {
            return refusal(Reason.OFFSET, i, expected);
        }
        if (i < to) {
            return refusal(Reason.TRAILING, i, NONE);
        }
        return offset;
    }

    /** The first of the date's fields at {@code at} out of range, or 0 where none is. */
    private static long dateFault(Object text, int at) {
        int month = number(text, at + 5, 2);
        if (month < 1 || month > 12) {
            return refusal(Reason.MONTH, at + 5, NONE);
        }
        int day = number(text, at + 8, 2);
        return day < 1 || day > lengthOfMonth(number(text, at, 4), month) ? refusal(Reason.DAY, at + 8, NONE) : 0;
    }

    /** The first of the time's fields at {@code at}, its offset at {@code offset}, out of range, or 0. */
    private static long timeFault(Object text, int at, int offset) {
        if (number(text, at, 2) > 23) {
            return refusal(Reason.HOUR, at, NONE);
        }
        if (number(text, at + 3, 2) > 59) {
            return refusal(Reason.MINUTE, at + 3, NONE);
        }
        int second = number(text, at + 6, 2);
        if (second == 60) {
            return refusal(Reason.LEAP_SECOND, at + 6, NONE);
        }
        if (second > 60) {
            return refusal(Reason.SECOND, at + 6, NONE);
        }
        char sign = Input.charAt(text, offset);
        if (sign != '+' && sign != '-') {
            return 0;
        }
        if (number(text, offset + 1, 2) > 23) {
            return refusal(Reason.OFFSET_HOUR, offset + 1, NONE);
        }
        return number(text, offset + 4, 2) > 59 ? refusal(Reason.OFFSET_MINUTE, offset + 4, NONE) : 0;
    }

    /** The nanoseconds of the fraction of the time at {@code at}, whose offset is at {@code offset}. */
    static int nano(Object text, int at, int offset) {
        int nano = 0;
        int digits = 0;
        for (int i = at + FRACTION; i < offset; i++, digits++) {
            nano = nano * 10 + (Input.charAt(text, i) - '0');
        }
        for (; digits < NANO_DIGITS; digits++) {
            nano *= 10;
        }
        return nano;
    }

    /** East of UTC is positive; {@code Z}, {@code +00:00} and {@code -00:00} are each 0. */
    static int offsetSeconds(Object text, int offset) {
        char sign = Input.charAt(text, offset);
        if (sign == 'Z' || sign == 'z') {
            return 0;
        }
        int seconds = number(text, offset + 1, 2) * 3600 + number(text, offset + 4, 2) * 60;
        return sign == '-' ? -seconds : seconds;
    }

    /**
     * Whether the offset at {@code offset}, of {@code offsetSeconds}, is the unknown offset: {@code -00:00}, and
     * under {@link ZReading#RFC_9557} {@code Z} as well.
     */
    static boolean unknownOffset(Object text, int offset, int offsetSeconds, ZReading zReading) {
        if (offsetSeconds != 0) {
            return false;
        }
        char sign = Input.charAt(text, offset);
        return sign == '-' || zReading == ZReading.RFC_9557 && sign != '+';
    }

    /** The proleptic Gregorian calendar's, as {@link java.time.chrono.IsoChronology}'s. */
    static int lengthOfMonth(int year, int month) {
        return switch (month) {
            case 2 -> (year % 4 == 0 && year % 100 != 0) || year % 400 == 0 ? 29 : 28;
            case 4, 6, 9, 11 -> 30;
            default -> 31;
        };
    }

    static int number(Object text, int at, int digits) {
        int value = 0;
        for (int i = at; i < at + digits; i++) {
            value = value * 10 + (Input.charAt(text, i) - '0');
        }
        return value;
    }

    /** {@link Character#isDigit} is not used: it takes the digits of every script, a fullwidth one among them. */
    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** A refusal as a scan answers it: negative, whatever the index. */
    private static long refusal(Reason reason, int index, int expected) {
        return ~((long) index << 8 | expected << 5 | reason.ordinal());
    }

    private static long refusal(Limit limit, int index) {
        return ~((long) index << 8 | LIMIT | limit.ordinal());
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

    /** The figure of {@code limit}, which {@link DateTimeLimitException#bound()} answers. */
    static int bound(Limit limit) {
        return switch (limit) {
            case FRACTION_LENGTH -> NANO_DIGITS;
        };
    }

    static int index(long refusal) {
        return (int) (~refusal >>> 8);
    }

    /**
     * {@link DateTimeSyntaxException#detail()} of a refusal over {@code [from, to)}: what belonged at its index is
     * found by scanning the text again with {@code scan}, so that a refusal carries no more than its reason and
     * index. It names no character and no field of the text, which may be personal data.
     */
    static String detail(Scan scan, CharSequence text, int from, int to, Reason reason, int index) {
        long scanned = scan.scan(text, from, to);
        String expected = scanned < 0 ? EXPECTED[(int) (~scanned >>> 5 & 0x7)] : null;
        return switch (reason) {
            case DIGIT, SEPARATOR, OFFSET -> "expected " + expected + " at index " + index;
            case END -> "expected " + expected + " at index " + index + ", where the text ends";
            case TRAILING -> "expected the end of the text at index " + index + ", where its form is complete";
            case MONTH -> "the month at index " + index + " is outside 01 to 12";
            case DAY -> "the day at index " + index + " is outside its month";
            case HOUR -> "the hour at index " + index + " is past 23";
            case MINUTE -> "the minute at index " + index + " is past 59";
            case SECOND -> "the second at index " + index + " is past 60";
            case LEAP_SECOND -> "the second at index " + index + " is a leap second, which no java.time value holds";
            case OFFSET_HOUR -> "the offset's hour at index " + index + " is past 23";
            case OFFSET_MINUTE -> "the offset's minute at index " + index + " is past 59";
        };
    }

    /** {@link #date}, {@link #time} or {@link #dateTime}. */
    @FunctionalInterface
    interface Scan {
        long scan(Object text, int from, int to);
    }
}
