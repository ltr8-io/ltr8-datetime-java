package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.datetime.SpanSyntaxException.Reason;
import java.time.Duration;
import java.time.Period;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SpanReasonTest {

    enum Span {
        DURATION, PERIOD;

        Object parse(CharSequence text, int from, int to) {
            return this == DURATION ? DurationFormat.STANDARD.readDuration(text, from, to)
                    : PeriodFormat.STANDARD.readPeriod(text, from, to);
        }

        boolean isValid(CharSequence text, int from, int to) {
            return this == DURATION ? DurationFormat.STANDARD.isValid(text, from, to) : PeriodFormat.STANDARD.isValid(
                    text, from, to);
        }

        boolean tryParses(CharSequence text, int from, int to) {
            return (this == DURATION ? DurationFormat.STANDARD.tryReadDuration(text, from, to)
                    : PeriodFormat.STANDARD.tryReadPeriod(text, from, to))
                    .isPresent();
        }
    }

    static Stream<Arguments> refusals() {
        return Stream.of(
                Arguments.of(Span.DURATION, "PX", Reason.DIGIT, 1),
                Arguments.of(Span.DURATION, "P-1D", Reason.DIGIT, 1),
                Arguments.of(Span.DURATION, "PT1Hx", Reason.DIGIT, 4),
                Arguments.of(Span.DURATION, "PT.5S", Reason.DIGIT, 2),
                Arguments.of(Span.DURATION, "PT0.xS", Reason.DIGIT, 4),
                Arguments.of(Span.DURATION, "P１D", Reason.DIGIT, 1),
                Arguments.of(Span.DURATION, "pt1h", Reason.DESIGNATOR, 0),
                Arguments.of(Span.DURATION, "+PT1S", Reason.DESIGNATOR, 0),
                Arguments.of(Span.DURATION, "--PT1S", Reason.DESIGNATOR, 1),
                Arguments.of(Span.DURATION, "P1H", Reason.DESIGNATOR, 2),
                Arguments.of(Span.DURATION, "P1.5D", Reason.DESIGNATOR, 2),
                Arguments.of(Span.DURATION, "P1D1H", Reason.DESIGNATOR, 3),
                Arguments.of(Span.DURATION, "PT1.5H", Reason.DESIGNATOR, 5),
                Arguments.of(Span.DURATION, "PT0,5S", Reason.DESIGNATOR, 3),
                Arguments.of(Span.DURATION, "PT1D", Reason.DESIGNATOR, 3),
                Arguments.of(Span.DURATION, "P1Y", Reason.COMPONENT, 2),
                Arguments.of(Span.DURATION, "P1M", Reason.COMPONENT, 2),
                Arguments.of(Span.DURATION, "P1Y2M3DT4H5M6S", Reason.COMPONENT, 2),
                Arguments.of(Span.DURATION, "PT1M1H", Reason.ORDER, 5),
                Arguments.of(Span.DURATION, "PT1H1H", Reason.ORDER, 5),
                Arguments.of(Span.DURATION, "", Reason.END, 0),
                Arguments.of(Span.DURATION, "-", Reason.END, 1),
                Arguments.of(Span.DURATION, "P1", Reason.END, 2),
                Arguments.of(Span.DURATION, "PT1", Reason.END, 3),
                Arguments.of(Span.DURATION, "PT1H5", Reason.END, 5),
                Arguments.of(Span.DURATION, "PT0.", Reason.END, 4),
                Arguments.of(Span.DURATION, "PT0.5", Reason.END, 5),
                Arguments.of(Span.DURATION, "P1DT", Reason.END, 4),
                Arguments.of(Span.DURATION, "-P0DT", Reason.END, 5),
                Arguments.of(Span.DURATION, "P400000DT", Reason.END, 9),
                Arguments.of(Span.DURATION, "P1W2D", Reason.TRAILING, 3),
                Arguments.of(Span.DURATION, "P1WT1H", Reason.TRAILING, 3),
                Arguments.of(Span.DURATION, "PT1S1H", Reason.TRAILING, 4),
                Arguments.of(Span.DURATION, "PT0.5SS", Reason.TRAILING, 6),
                Arguments.of(Span.DURATION, "P", Reason.EMPTY, 1),
                Arguments.of(Span.DURATION, "-PT", Reason.EMPTY, 3),
                Arguments.of(Span.PERIOD, "PX", Reason.DIGIT, 1),
                Arguments.of(Span.PERIOD, "P1Yx", Reason.DIGIT, 3),
                Arguments.of(Span.PERIOD, "1Y", Reason.DESIGNATOR, 0),
                Arguments.of(Span.PERIOD, "P1.5Y", Reason.DESIGNATOR, 2),
                Arguments.of(Span.PERIOD, "P1H", Reason.DESIGNATOR, 2),
                Arguments.of(Span.PERIOD, "P2W", Reason.COMPONENT, 2),
                Arguments.of(Span.PERIOD, "P1Y0D", Reason.COMPONENT, 4),
                Arguments.of(Span.PERIOD, "PT1H", Reason.COMPONENT, 1),
                Arguments.of(Span.PERIOD, "P1YT1H", Reason.COMPONENT, 3),
                Arguments.of(Span.PERIOD, "P1Y1Y", Reason.ORDER, 4),
                Arguments.of(Span.PERIOD, "-", Reason.END, 1),
                Arguments.of(Span.PERIOD, "P1", Reason.END, 2),
                Arguments.of(Span.PERIOD, "P1Y1", Reason.END, 4),
                Arguments.of(Span.PERIOD, "P6M1Y", Reason.TRAILING, 3),
                Arguments.of(Span.PERIOD, "P1M15D", Reason.TRAILING, 3),
                Arguments.of(Span.PERIOD, "P", Reason.EMPTY, 1),
                Arguments.of(Span.PERIOD, "-P", Reason.EMPTY, 2));
    }

    @Test
    void theTableCoversEveryReason() {
        Set<Reason> covered = EnumSet.noneOf(Reason.class);
        refusals().forEach(arguments -> covered.add((Reason) arguments.get()[2]));
        assertEquals(EnumSet.allOf(Reason.class), covered);
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void aTextIsRefusedForItsReasonAtItsIndex(Span span, String text, Reason reason, int index) {
        SpanSyntaxException thrown = assertThrows(SpanSyntaxException.class, () -> span.parse(text, 0,
                text.length()));
        assertEquals(reason, thrown.reason(), thrown::getMessage);
        assertEquals(index, thrown.index(), thrown::getMessage);
        assertFalse(span.isValid(text, 0, text.length()));
        assertFalse(span.tryParses(text, 0, text.length()));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void aRangeOfABufferIsRefusedAtTheIndexIntoTheBuffer(Span span, String text, Reason reason, int index) {
        String buffer = "P1" + text + "D-";
        SpanSyntaxException thrown = assertThrows(SpanSyntaxException.class,
                () -> span.parse(buffer, 2, 2 + text.length()));
        assertEquals(reason, thrown.reason(), thrown::getMessage);
        assertEquals(index + 2, thrown.index(), thrown::getMessage);
        assertFalse(span.isValid(buffer, 2, 2 + text.length()));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void theMessageIsTheDetailAndNamesTheIndex(Span span, String text, Reason reason, int index) {
        SpanSyntaxException thrown = assertThrows(SpanSyntaxException.class, () -> span.parse(text, 0,
                text.length()));
        assertEquals(thrown.detail(), thrown.getMessage());
        assertTrue(thrown.detail().contains(" index " + index), thrown::detail);
    }

    @Test
    void theDetailNamesWhatIsWrongAndNothingOfTheText() {
        assertEquals("the component at index 2 is one a duration does not hold: a year and a month have no fixed "
                + "number of seconds", detail(Span.DURATION, "P1M"));
        assertEquals("the component at index 2 is one a period does not hold: a week, a day and a time part are no "
                + "number of months", detail(Span.PERIOD, "P3D"));
        assertEquals("the designator at index 5 is out of order: a duration's designators are W or D, then T, then "
                + "H, M and S, each at most once", detail(Span.DURATION, "PT1M1H"));
        assertEquals("expected 'H', 'M', 'S' or '.' at index 3, where the text ends", detail(Span.DURATION, "PT1"));
        assertEquals("expected a digit at index 4, where the text ends", detail(Span.DURATION, "P1DT"));
        assertEquals("expected a component at index 1, where the text ends", detail(Span.PERIOD, "P"));
    }

    private static String detail(Span span, String text) {
        return assertThrows(SpanSyntaxException.class, () -> span.parse(text, 0, text.length())).detail();
    }

    /** A day is 86400 seconds and a week seven days, so every spelling of one value reads to it. */
    @Test
    void theValuesAreTheTextsSums() {
        assertEquals(Duration.ofMinutes(90), DurationFormat.STANDARD.readDuration("PT90M"));
        assertEquals(Duration.ofMinutes(90), DurationFormat.STANDARD.readDuration("PT1H30M"));
        assertEquals(Duration.ofMinutes(90), DurationFormat.STANDARD.readDuration("P0DT5400S"));
        assertEquals(Duration.ofDays(21), DurationFormat.STANDARD.readDuration("P3W"));
        assertEquals(Duration.ZERO, DurationFormat.STANDARD.readDuration("-PT0S"));
        assertEquals(Duration.ofMillis(-1500), DurationFormat.STANDARD.readDuration("-PT1.5S"));
        assertEquals(Duration.ofNanos(Long.MAX_VALUE), DurationFormat.STANDARD.readDuration("PT9223372036.854775807S"));
        assertEquals(Duration.ofNanos(-Long.MAX_VALUE), DurationFormat.STANDARD.readDuration(
                "-PT2562047H47M16.854775807S"));
        assertEquals(Period.ofYears(1), PeriodFormat.STANDARD.readPeriod("P12M"));
        assertEquals(Period.of(1, 6, 0), PeriodFormat.STANDARD.readPeriod("P18M"));
        assertEquals(Period.of(-1, -6, 0), PeriodFormat.STANDARD.readPeriod("-P1Y6M"));
        assertEquals(Period.ZERO, PeriodFormat.STANDARD.readPeriod("-P0M"));
        assertEquals(Period.of(-178956970, -8, 0), PeriodFormat.STANDARD.readPeriod("-P2147483648M"));
    }

    @Test
    void aRangeOutsideTheTextIsRefusedAtEntry() {
        assertThrows(IndexOutOfBoundsException.class, () -> DurationFormat.STANDARD.readDuration("PT1S", 3, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> PeriodFormat.STANDARD.isValid("P1Y", 0, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> DurationFormat.STANDARD.tryReadDuration("x", -1, 1));
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> DurationFormat.STANDARD.readDuration(null)).getMessage());
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> PeriodFormat.STANDARD.tryReadPeriod(null)).getMessage());
        assertEquals("text", assertThrows(
                NullPointerException.class, () -> PeriodFormat.STANDARD.isValid(null)).getMessage());
    }
}
