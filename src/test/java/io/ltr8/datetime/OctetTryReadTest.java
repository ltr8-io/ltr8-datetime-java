package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * A {@code tryRead…} of octets stands beside each read of octets, in the form the {@code CharSequence} ones have, and
 * agrees with it on generated texts: empty exactly where the read refuses, and the read's answer elsewhere, as the
 * suite's runners hold it of every case's text.
 */
class OctetTryReadTest {

    private static final List<Object> FORMATS = List.of(DateFormat.STANDARD,
            DateFormat.builder().min(LocalDate.of(2000, 1, 1)).exclusiveMax(LocalDate.of(2030, 1, 1)).build(),
            TimeFormat.STANDARD, TimeFormat.builder().fractionDigits(3).zReading(ZReading.RFC_3339).build(),
            TimeFormat.builder().max(OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC)).build(), DateTimeFormat.STANDARD,
            DateTimeFormat.builder().fractionDigits(2).min(OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC))
                    .zReading(ZReading.RFC_3339).build(),
            DurationFormat.STANDARD, DurationFormat.builder().minLength(4).maxLength(9).fractionDigits(1)
                    .multipleOf(Duration.ofMillis(500)).max(Duration.ofHours(10)).build(),
            PeriodFormat.STANDARD, PeriodFormat.builder().minLength(3).maxLength(6).multipleOf(Period.ofMonths(3))
                    .min(Period.ZERO).build(),
            EpochSecondsFormat.STANDARD, EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(4).minLength(2)
                    .min(-100).exclusiveMax(5000).build());

    /** Texts each read accepts, which the generator changes one character at a time. */
    private static final List<String> SEEDS = List.of("2026-01-31", "2029-12-31", "0000-02-29", "10:15:30Z",
            "10:15:30.25+05:30", "23:59:60-00:00", "11:00:00.5Z", "2026-01-31T10:15:30Z", "2026-01-31t10:15:30.25-00:00",
            "2010-06-30T23:59:60.12+00:00", "PT1H30M", "PT0.5S", "P1DT2H", "PT9H59M59.5S", "P1Y6M", "P3M", "P2W",
            "P0D", "1659578233", "-0", "0042", "4999", "-100");

    private static final String ALPHABET = "0123456789-:.+TtZzPYMWDHS\u00e9\u0661\uD83D\uDE00 ";

    @Test
    void eachReadOfOctetsHasATryReadBesideIt() {
        int tries = 0;
        for (Class<?> format : List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class, DurationFormat.class,
                PeriodFormat.class, EpochSecondsFormat.class)) {
            tries += OctetTries.of(format).size();
        }
        assertEquals(23, tries, "a tryRead of octets beside each of the 23 reads of octets");
    }

    @Test
    void aTryReadOfOctetsAgreesWithTheReadOnGeneratedTexts() {
        Random random = new Random(20261227L);
        List<String> texts = new ArrayList<>(SEEDS);
        for (String seed : SEEDS) {
            for (int i = 0; i < 60; i++) {
                texts.add(changed(seed, random));
            }
        }
        for (int i = 0; i < 400; i++) {
            StringBuilder text = new StringBuilder();
            int length = random.nextInt(24);
            for (int j = 0; j < length; j++) {
                text.appendCodePoint(ALPHABET.codePointAt(ALPHABET.offsetByCodePoints(0,
                        random.nextInt(ALPHABET.codePointCount(0, ALPHABET.length())))));
            }
            texts.add(text.toString());
        }
        int accepted = 0;
        int refused = 0;
        List<String> differences = new ArrayList<>();
        for (String text : texts) {
            byte[] octets = ("ab" + text + "c").getBytes(StandardCharsets.UTF_8);
            int from = 2;
            int to = octets.length - 1;
            for (Object format : FORMATS) {
                differences.addAll(OctetTries.differences(format, octets, from, to));
                boolean valid = isValid(format, octets, from, to);
                accepted += valid ? 1 : 0;
                refused += valid ? 0 : 1;
            }
        }
        assertEquals(List.of(), differences);
        assertTrue(accepted > 500, "accepted " + accepted);
        assertTrue(refused > 500, "refused " + refused);
    }

    /** A try read of octets judges the octets of a range, not the array: a range of an invalid array reads. */
    @Test
    void aTryReadOfOctetsReadsTheRangeAlone() {
        byte[] octets = "\u00e92026-01-31\u00e9".getBytes(StandardCharsets.UTF_8);
        assertEquals(LocalDate.of(2026, 1, 31), DateFormat.STANDARD.tryReadLocalDate(octets, 2, 12).orElseThrow());
        assertFalse(DateFormat.STANDARD.tryReadLocalDate(octets, 0, 12).isPresent());
        assertEquals("PT1H", DurationFormat.STANDARD.tryReadString("xPT1Hx".getBytes(StandardCharsets.US_ASCII), 1, 5)
                .orElseThrow());
        assertEquals(18, PeriodFormat.STANDARD.tryReadInt("P1Y6M".getBytes(StandardCharsets.US_ASCII), 0, 5)
                .getAsInt());
        assertEquals(-5L, EpochSecondsFormat.STANDARD.tryReadLong("-5".getBytes(StandardCharsets.US_ASCII), 0, 2)
                .getAsLong());
    }

    private static boolean isValid(Object format, byte[] octets, int from, int to) {
        try {
            return (boolean) format.getClass().getMethod("isValid", byte[].class, int.class, int.class).invoke(format,
                    octets, from, to);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** {@code seed} with one character replaced, inserted or removed. */
    private static String changed(String seed, Random random) {
        StringBuilder text = new StringBuilder(seed);
        int at = random.nextInt(seed.length() + 1);
        String character = String.valueOf(ALPHABET.charAt(random.nextInt(ALPHABET.length() - 3)));
        switch (random.nextInt(3)) {
            case 0 -> text.insert(at, character);
            case 1 -> {
                if (at < text.length()) {
                    text.deleteCharAt(at);
                }
            }
            default -> {
                if (at < text.length()) {
                    text.replace(at, at + 1, character);
                }
            }
        }
        return text.toString();
    }
}
