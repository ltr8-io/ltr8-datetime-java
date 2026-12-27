package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every index a refusal is handed is into the text as it was given, counted from its start and not from {@code from}:
 * a ranged read of a text at 3 of a buffer refuses at the whole read's index and 3, over a {@code CharSequence} and
 * over a {@code byte[]} alike; a write of a {@code String} at the whole read's index; and a write of a count past
 * {@code maxDigits} at the index of the first digit past them in the text the write would make. The suite's runners
 * hold the same of every case's ranged read.
 */
class IndexFromTheStartTest {

    private static final String BEFORE = "at ";

    private record Read(String name, Ranged ranged, Octets octets) {
    }

    private interface Ranged {
        void read(CharSequence text, int from, int to);
    }

    private interface Octets {
        void read(byte[] text, int from, int to);
    }

    private static final List<Read> READS = List.of(
            new Read("date", DateFormat.STANDARD::readLocalDate, DateFormat.STANDARD::readLocalDate),
            new Read("time", TimeFormat.STANDARD::readOffsetTime, TimeFormat.STANDARD::readOffsetTime),
            new Read("date-time", DateTimeFormat.STANDARD::readOffsetDateTime,
                    DateTimeFormat.STANDARD::readOffsetDateTime),
            new Read("instant", DateTimeFormat.STANDARD::readInstant, DateTimeFormat.STANDARD::readInstant),
            new Read("duration", DurationFormat.STANDARD::readDuration, DurationFormat.STANDARD::readDuration),
            new Read("period", PeriodFormat.STANDARD::readPeriod, PeriodFormat.STANDARD::readPeriod),
            new Read("count", EpochSecondsFormat.STANDARD::readLong, EpochSecondsFormat.STANDARD::readLong));

    private static int index(Executable refused) {
        RuntimeException e = assertThrows(RuntimeException.class, refused);
        if (e instanceof DateTimeSyntaxException s) {
            return s.index();
        } else if (e instanceof SpanSyntaxException s) {
            return s.index();
        } else if (e instanceof DateTimeLimitException l) {
            return l.index();
        } else if (e instanceof SpanLimitException l) {
            return l.index();
        }
        throw new AssertionError("no index: " + e);
    }

    @Test
    void aRangedReadsIndexIsIntoTheTextFromItsStart() {
        List<List<String>> refused = List.of(
                List.of("2026-13-01", "2026-01-3x", "2026-01-31T"),
                List.of("25:00:00Z", "10:15:30.1234567890Z", "10:15:30"),
                List.of("2026-01-31T10:15:30", "2026-01-31T10:15:30.1234567890Z", "2026-01-31 10:15:30Z"),
                List.of("2026-01-31T10:15:30", "2026-01-31T10:15:30.1234567890Z", "2026-01-31 10:15:30Z"),
                List.of("PT1.1234567890S", "P1M", "PT", "PT9223372037S"),
                List.of("P1D", "P1Y1", "P99999999999Y"),
                List.of("1x", "-", "01"));
        int asked = 0;
        for (int i = 0; i < READS.size(); i++) {
            Read read = READS.get(i);
            for (String text : refused.get(i)) {
                String buffer = BEFORE + text + ";";
                int from = BEFORE.length();
                int to = from + text.length();
                int whole = index(() -> read.ranged().read(text, 0, text.length()));
                assertEquals(whole + from, index(() -> read.ranged().read(buffer, from, to)), read.name() + " " + text);
                byte[] octets = buffer.getBytes(StandardCharsets.US_ASCII);
                assertEquals(whole + from, index(() -> read.octets().read(octets, from, to)), read.name() + " " + text);
                asked++;
            }
        }
        assertEquals(22, asked);
    }

    @Test
    void aWriteOfAStringIsRefusedAtTheIndexOfTheWholeRead() {
        StringBuilder sink = new StringBuilder();
        assertEquals(index(() -> DateFormat.STANDARD.readLocalDate("2026-13-01")),
                index(() -> DateFormat.STANDARD.write(sink, "2026-13-01")));
        assertEquals(index(() -> DateTimeFormat.STANDARD.readOffsetDateTime("2026-01-31T10:15:30.1234567890Z")),
                index(() -> DateTimeFormat.STANDARD.write(sink, "2026-01-31T10:15:30.1234567890Z")));
        assertEquals(index(() -> DurationFormat.STANDARD.readDuration("PT1.1234567890S")),
                index(() -> DurationFormat.STANDARD.write(sink, "PT1.1234567890S")));
        assertEquals(index(() -> PeriodFormat.STANDARD.readPeriod("P1D")),
                index(() -> PeriodFormat.STANDARD.write(sink, "P1D")));
        assertEquals(index(() -> EpochSecondsFormat.STANDARD.readLong("1x")),
                index(() -> EpochSecondsFormat.STANDARD.write(sink, "1x")));
        assertEquals("", sink.toString());
    }

    /** A count's write past {@code maxDigits} is refused at the first digit past them in the text it would make. */
    @Test
    void aCountsWriteIsRefusedAtAnIndexIntoTheTextItWouldMake() {
        EpochSecondsFormat two = EpochSecondsFormat.builder().maxDigits(2).build();
        StringBuilder sink = new StringBuilder();
        assertEquals(2, index(() -> two.write(sink, 123)));
        assertEquals(3, index(() -> two.write(sink, -123)));
        assertEquals(3, index(() -> two.write(sink, java.time.Instant.ofEpochSecond(-123))));
        assertEquals(index(() -> two.readLong("-123")), index(() -> two.write(sink, -123)));
    }
}
