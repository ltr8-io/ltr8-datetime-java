package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import io.ltr8.vectors.HubSuite.Refusal;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code ltr8-datetime/conformance/cases/}). A case of a read format is judged through
 * each entry point of its parser and, where it sets no option, of its facade: the value function, which receives the
 * fields as written, bound to a parser with its refusal and answered by {@code parse} and {@code tryParse}, and the
 * {@code java.time} value; whole and over a range; as text and as UTF-8 octets. An accepted case's {@code written} is
 * {@code writeText} of the fields read, under the case's {@code z_reading}. A case of a {@code value} is a host value
 * written by {@code text}, given the value's {@code unknown_offset} as the caller's word for a zero offset, and its
 * fields by {@code writeText}; {@code text} writes under {@code rfc9557} alone.
 */
class HubVectorsTest {

    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max");
    private static final Map<String, Format> FORMATS = formats();
    /** The most offset, in minutes, a {@code ZoneOffset} holds; a read past it is the instant at UTC. */
    private static final int MOST_OFFSET = 18 * 60;
    private static final BigInteger NANOS = BigInteger.valueOf(1_000_000_000);

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer, and a
    // read that ran past the range would meet a digit.
    private static final String BEFORE = "xyz";
    private static final String AFTER = "00";

    private static Map<String, Format> formats() {
        Map<String, Boolean> dateTime = indexed(DateTimeSyntaxException.Reason.values(), true);
        dateTime.putAll(indexed(DateTimeLimitException.Limit.values(), true));
        Map<String, Boolean> span = indexed(SpanSyntaxException.Reason.values(), true);
        span.putAll(indexed(SpanLimitException.Limit.values(), true));
        Set<String> fraction = with(BOUNDS, "fraction_digits");
        Set<String> offset = with(fraction, "z_reading");
        Set<String> step = with(fraction, "multiple_of", "min_length", "max_length");
        Set<String> periodOptions = with(BOUNDS, "multiple_of", "min_length", "max_length");
        Set<String> limits = Set.of("max_length");
        return Map.of(
                "date", new Format(BOUNDS, writes(dateTime, "YEAR"), BOUNDS),
                "time", new Format(offset, dateTime, fraction),
                "date-time", new Format(offset, writes(dateTime, "YEAR"), fraction),
                "duration", new Format(step, span, step, limits),
                "period", new Format(periodOptions, span, periodOptions, limits),
                "epoch-seconds", HubEpochSeconds.format());
    }

    /** {@code reasons} with those only a writer gives. */
    private static Map<String, Boolean> writes(Map<String, Boolean> reasons, String... written) {
        Map<String, Boolean> map = new HashMap<>(reasons);
        for (String reason : written) {
            map.put(reason, false);
        }
        return map;
    }

    private static Map<String, Boolean> indexed(Enum<?>[] reasons, boolean index) {
        Map<String, Boolean> map = new HashMap<>();
        for (Enum<?> reason : reasons) {
            map.put(reason.name(), index);
        }
        return map;
    }

    private static Set<String> with(Set<String> names, String... more) {
        Set<String> set = new HashSet<>(names);
        set.addAll(List.of(more));
        return set;
    }

    /**
     * The suite's README, The limits: each reason that is a limit, the formats that read it, and the figures this port
     * answers as its bound. A period's months are past one end of a signed 32-bit count or the other.
     */
    private static final Map<String, Set<String>> LIMITS = Map.of(
            "MAGNITUDE", Set.of("duration"),
            "MONTHS_RANGE", Set.of("period"),
            "FRACTION_LENGTH", Set.of("date-time", "duration", "time"));
    private static final Map<String, Set<Long>> LIMIT_BOUNDS = Map.of(
            "MAGNITUDE", Set.of(Long.MAX_VALUE),
            "MONTHS_RANGE", Set.of((long) Integer.MAX_VALUE, (long) Integer.MIN_VALUE),
            "FRACTION_LENGTH", Set.of(9L));

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(6815, Map.of());

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return HubSuite.tests("ltr8-datetime", FORMATS, HubEpochSeconds::marks, Set.of(), COUNTS, HubVectorsTest::judge);
    }

    /**
     * The README's list of limits is the port's: each row's reason is a limit of the kind of each format it reads, and
     * no reason of a syntax refusal.
     */
    @Test
    void theReadmesLimitsAreThisPortsLimitKinds() throws IOException {
        String readme = Files.readString(Path.of(".suite", "cases", "README.md"), StandardCharsets.UTF_8);
        int from = readme.indexOf("\n## The limits\n");
        assertTrue(from >= 0, "the suite's README has no section The limits");
        int to = readme.indexOf("\n## ", from + 1);
        Map<String, Set<String>> listed = new HashMap<>();
        Matcher row = Pattern.compile("(?m)^\\| `([A-Z_]+)` \\| ([^|]+) \\|").matcher(readme.substring(from, to));
        while (row.find()) {
            Set<String> reads = new HashSet<>();
            for (String format : row.group(2).split(",")) {
                reads.add(format.trim().replace("`", ""));
            }
            listed.put(row.group(1), reads);
        }
        assertEquals(LIMITS, listed);
        Set<String> dateTimeLimits = names(DateTimeLimitException.Limit.values());
        Set<String> spanLimits = names(SpanLimitException.Limit.values());
        LIMITS.forEach((limit, reads) -> {
            for (String format : reads) {
                Set<String> kind = format.equals("duration") || format.equals("period") ? spanLimits : dateTimeLimits;
                assertTrue(kind.contains(limit), limit + " of " + format);
            }
        });
        Set<String> limits = new HashSet<>(dateTimeLimits);
        limits.addAll(spanLimits);
        assertEquals(LIMITS.keySet(), limits);
        assertTrue(Collections.disjoint(limits, names(DateTimeSyntaxException.Reason.values())));
        assertTrue(Collections.disjoint(limits, names(SpanSyntaxException.Reason.values())));
    }

    private static Set<String> names(Enum<?>[] constants) {
        Set<String> names = new HashSet<>();
        for (Enum<?> constant : constants) {
            names.add(constant.name());
        }
        return names;
    }

    private static List<String> judge(Case c) {
        if (c.format().equals("epoch-seconds")) {
            return HubEpochSeconds.judge(c);
        }
        if (c.value() != null) {
            return written(c);
        }
        List<Reads> readers = new ArrayList<>();
        List<String> built = new ArrayList<>();
        for (Supplier<Reads> reads : List.<Supplier<Reads>>of(() -> parser(c), () -> format(c))) {
            try {
                readers.add(reads.get());
            } catch (IllegalArgumentException e) {
                built.add("building was refused: " + e.getMessage());
            }
        }
        if (c.refused() != null && c.refused().options()) {
            return readers.isEmpty() ? List.of() : List.of(readers.stream().map(Reads::name).toList()
                    + " built, and the case refuses its options");
        }
        if (!built.isEmpty()) {
            return built;
        }
        if (c.options() == null) {
            readers.add(facade(c.format()));
        }
        List<String> differences = new ArrayList<>();
        Object host = c.accepted() == null ? null : host(c.format(), fields(c.accepted()));
        for (Reads r : readers) {
            if (c.octets() != null) {
                octets(r, c, c.octets(), host, index -> index, differences);
            } else {
                text(r, c, host, differences);
            }
        }
        formatted(c, formatted(c), host, differences);
        if (c.accepted() != null) {
            Map<String, Object> fields = fields(c.accepted());
            String writes = writeText(c.format(), fields, zReading(c));
            if (!writes.equals(c.written())) {
                differences.add(HubSuite.differs("writeText", c.written(), writes));
            }
            if (exact(fields) && zReading(c) == ZReading.RFC_9557) {
                String text = text(host, fields);
                if (!text.equals(c.written())) {
                    differences.add(HubSuite.differs("text of the value read", c.written(), text));
                }
            }
            for (Reads r : readers.subList(0, 2)) {
                r.violation().apply(host).ifPresent(broken -> differences.add(r.name() + ".violation answered "
                        + broken));
            }
        } else if (c.refused().constraint() != null && !c.refused().constraint().endsWith("_length")) {
            Object read = facade(c.format()).host().whole(c.input());
            for (Reads r : readers.subList(0, 2)) {
                Optional<String> broken = r.violation().apply(read);
                if (!broken.equals(Optional.of(c.refused().constraint().toUpperCase(Locale.ROOT)))) {
                    differences.add(HubSuite.differs(r.name() + ".violation", c.refused().constraint(), broken));
                }
            }
        }
        return differences;
    }

    private static void text(Reads r, Case c, Object host, List<String> differences) {
        String text = c.input();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        IntUnaryOperator utf16 = index -> Case.utf16(text, index);
        String p = r.name();
        if (r.fields() != null) {
            String q = p + " reading the fields";
            same(q + " of a text", r.fields().whole(text), c, 0, utf16, differences);
            same(q + " of a text's range", r.fields().ranged(buffer, from, to), c, from, utf16, differences);
            same(q + " of a CharBuffer's range", r.fields().ranged(CharBuffer.wrap(buffer), from, to), c, from, utf16,
                    differences);
            quiet(q + ", tryParse(text)", (Optional<?>) r.fieldsTryParse().whole(text), c.accepted(),
                    c.accepted() != null, differences);
            quiet(q + ", tryParse(text, from, to)", (Optional<?>) r.fieldsTryParse().ranged(buffer, from, to),
                    c.accepted(), c.accepted() != null, differences);
        }
        sameHost(p + ".parse(text)", r.host().whole(text), c, host, 0, utf16, differences);
        sameHost(p + ".parse(text, from, to)", r.host().ranged(new StringBuilder(buffer), from, to), c, host, from,
                utf16, differences);
        boolean accepts = c.accepted() != null;
        quiet(p + ".tryParse(text)", (Optional<?>) r.tryParse().whole(text), host, accepts, differences);
        quiet(p + ".tryParse(text, from, to)", (Optional<?>) r.tryParse().ranged(buffer, from, to), host, accepts,
                differences);
        answered(p + ".isValid(text)", r.isValid().whole(text), accepts, differences);
        answered(p + ".isValid(text, from, to)", r.isValid().ranged(buffer, from, to), accepts, differences);
        // A text of a lone surrogate has no octets: getBytes answers those of another text.
        if (StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
            octets(r, c, text.getBytes(StandardCharsets.UTF_8), host, index -> Case.utf8(text, index), differences);
        }
    }

    /** {@code unit} is the octet a case's index is of. */
    private static void octets(Reads r, Case c, byte[] octets, Object host, IntUnaryOperator unit,
            List<String> differences) {
        byte[] buffer = new byte[octets.length + BEFORE.length() + AFTER.length()];
        System.arraycopy(octets, 0, buffer, BEFORE.length(), octets.length);
        Arrays.fill(buffer, BEFORE.length() + octets.length, buffer.length, (byte) '0');
        int from = BEFORE.length();
        int to = from + octets.length;
        String p = r.name();
        if (r.fields() != null) {
            String q = p + " reading the fields";
            same(q + " of a byte[]", r.fieldsOctets().at(octets, 0, octets.length), c, 0, unit, differences);
            same(q + " of a byte[]'s range", r.fieldsOctets().at(buffer, from, to), c, from, unit, differences);
        }
        sameHost(p + ".parse(byte[], from, to)", r.hostOctets().at(buffer, from, to), c, host, from, unit,
                differences);
        answered(p + ".isValid(byte[], from, to)", r.isValidOctets().at(buffer, from, to), c.accepted() != null,
                differences);
    }

    /** One read's answer, fields or a refusal, against the case's; {@code units} takes the case's index to its own. */
    private static void same(String name, Object answer, Case c, int offset, IntUnaryOperator units,
            List<String> differences) {
        if (answer instanceof Refusal refusal) {
            refused(name, refusal, c, offset, units, differences);
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + answer + ", expected " + HubSuite.expected(c.refused()));
        } else if (!answer.equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), answer));
        }
    }

    private static void sameHost(String name, Object answer, Case c, Object host, int offset, IntUnaryOperator units,
            List<String> differences) {
        if (answer instanceof Refusal refusal) {
            refused(name, refusal, c, offset, units, differences);
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + answer + ", expected " + HubSuite.expected(c.refused()));
        } else if (!answer.equals(host)) {
            differences.add(HubSuite.differs(name + " read", host, answer));
        }
    }

    private static void refused(String name, Refusal refusal, Case c, int offset, IntUnaryOperator units,
            List<String> differences) {
        Refusal expected = c.refused();
        String answered = refusal.reason() != null ? refusal.reason() + " at " + (refusal.index() - offset)
                : "the constraint " + refusal.constraint();
        if (expected == null) {
            differences.add(name + " refused " + answered + ", expected " + c.accepted());
        } else if (expected.reason() != null ? !expected.reason().equals(refusal.reason())
                || units.applyAsInt(expected.index()) != refusal.index() - offset
                : !expected.constraint().toUpperCase(Locale.ROOT).equals(refusal.constraint())) {
            differences.add(name + " refused " + answered + ", expected " + HubSuite.expected(expected)
                    + (expected.index() == null ? "" : " (" + units.applyAsInt(expected.index()) + " in its units)"));
        }
    }

    private static void quiet(String name, Optional<?> read, Object host, boolean accepts, List<String> differences) {
        if (read.isPresent() != accepts) {
            differences.add(name + (accepts ? " refused" : " accepted " + read.get()));
        } else if (accepts && !read.get().equals(host)) {
            differences.add(HubSuite.differs(name + " read", host, read.get()));
        }
    }

    private static void answered(String name, boolean answered, boolean expected, List<String> differences) {
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }

    // The entry points of one parser or facade, each answering fields, a value or a refusal.

    private interface Ranged {
        Object ranged(CharSequence text, int from, int to);
    }

    private interface Whole {
        Object whole(CharSequence text);
    }

    private interface Octets {
        Object at(byte[] text, int from, int to);
    }

    /**
     * Each entry point, the whole-text forms called as themselves so that each is judged. The three of the fields are a
     * parser's built {@code reading} the fields and a refusal, and a facade, which binds no function, has none.
     */
    private record Reads(String name, Both fields, Octets fieldsOctets, Both fieldsTryParse, Both host,
            Octets hostOctets, Both tryParse, BothTest isValid, OctetsTest isValidOctets,
            Function<Object, Optional<String>> violation) {
    }

    private record Both(Whole w, Ranged r) {
        Object whole(CharSequence text) {
            return w.whole(text);
        }

        Object ranged(CharSequence text, int from, int to) {
            return r.ranged(text, from, to);
        }
    }

    private interface WholeTest {
        boolean whole(CharSequence text);
    }

    private interface RangedTest {
        boolean ranged(CharSequence text, int from, int to);
    }

    private interface OctetsTest {
        boolean at(byte[] text, int from, int to);
    }

    private record BothTest(WholeTest w, RangedTest r) {
        boolean whole(CharSequence text) {
            return w.whole(text);
        }

        boolean ranged(CharSequence text, int from, int to) {
            return r.ranged(text, from, to);
        }
    }

    private static Reads parser(Case c) {
        return switch (c.format()) {
            case "date" -> {
                DateParser.Builder<LocalDate> b = Dates.parser();
                bounds(c, Dates::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
                DateParser<LocalDate> p = b.build();
                DateParser<Object> r = b.reading(DATE, DATE_REFUSAL).build();
                yield new Reads("parser", new Both(r::parse, r::parse), r::parse, new Both(r::tryParse, r::tryParse),
                        new Both(t -> raising(() -> p.parse(t)), (t, f, e) -> raising(() -> p.parse(t, f, e))),
                        (t, f, e) -> raising(() -> p.parse(t, f, e)),
                        new Both(p::tryParse, p::tryParse), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((LocalDate) v).map(HubVectorsTest::name));
            }
            case "time" -> {
                TimeParser.Builder<OffsetTime> b = Times.parser();
                bounds(c, Times::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
                if (c.option("fraction_digits") != null) {
                    b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
                }
                if (c.option("z_reading") != null) {
                    b.zReading(zReading(c));
                }
                TimeParser<OffsetTime> p = b.build();
                TimeParser<Object> r = b.reading(TIME, TIME_REFUSAL).build();
                yield new Reads("parser", new Both(r::parse, r::parse), r::parse, new Both(r::tryParse, r::tryParse),
                        new Both(t -> raising(() -> p.parse(t)), (t, f, e) -> raising(() -> p.parse(t, f, e))),
                        (t, f, e) -> raising(() -> p.parse(t, f, e)),
                        new Both(p::tryParse, p::tryParse), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((OffsetTime) v).map(HubVectorsTest::name));
            }
            case "date-time" -> {
                DateTimeParser.Builder<OffsetDateTime> b = DateTimes.parser();
                bounds(c, DateTimes::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
                if (c.option("fraction_digits") != null) {
                    b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
                }
                if (c.option("z_reading") != null) {
                    b.zReading(zReading(c));
                }
                DateTimeParser<OffsetDateTime> p = b.build();
                DateTimeParser<Object> r = b.reading(DATE_TIME, DATE_TIME_REFUSAL).build();
                yield new Reads("parser", new Both(r::parse, r::parse), r::parse, new Both(r::tryParse, r::tryParse),
                        new Both(t -> raising(() -> p.parse(t)), (t, f, e) -> raising(() -> p.parse(t, f, e))),
                        (t, f, e) -> raising(() -> p.parse(t, f, e)),
                        new Both(p::tryParse, p::tryParse), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((OffsetDateTime) v).map(HubVectorsTest::name));
            }
            case "duration" -> {
                DurationParser.Builder<Duration> b = Durations.parser();
                bounds(c, Durations::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
                length(c, "min_length", b::minLength);
                length(c, "max_length", b::maxLength);
                if (c.option("fraction_digits") != null) {
                    b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
                }
                if (c.option("multiple_of") != null) {
                    b.multipleOf(Durations.parse((String) c.option("multiple_of")));
                }
                DurationParser<Duration> p = b.build();
                DurationParser<Object> r = b.reading(DURATION, DURATION_REFUSAL).build();
                yield new Reads("parser", new Both(r::parse, r::parse), r::parse, new Both(r::tryParse, r::tryParse),
                        new Both(t -> raising(() -> p.parse(t)), (t, f, e) -> raising(() -> p.parse(t, f, e))),
                        (t, f, e) -> raising(() -> p.parse(t, f, e)),
                        new Both(p::tryParse, p::tryParse), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((Duration) v).map(HubVectorsTest::name));
            }
            case "period" -> {
                PeriodParser.Builder<Period> b = Periods.parser();
                bounds(c, Periods::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
                length(c, "min_length", b::minLength);
                length(c, "max_length", b::maxLength);
                if (c.option("multiple_of") != null) {
                    b.multipleOf(Periods.parse((String) c.option("multiple_of")));
                }
                PeriodParser<Period> p = b.build();
                PeriodParser<Object> r = b.reading(PERIOD, PERIOD_REFUSAL).build();
                yield new Reads("parser", new Both(r::parse, r::parse), r::parse, new Both(r::tryParse, r::tryParse),
                        new Both(t -> raising(() -> p.parse(t)), (t, f, e) -> raising(() -> p.parse(t, f, e))),
                        (t, f, e) -> raising(() -> p.parse(t, f, e)),
                        new Both(p::tryParse, p::tryParse), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((Period) v).map(HubVectorsTest::name));
            }
            default -> throw new IllegalStateException(c.format());
        };
    }

    /**
     * The format the case's options build, with the library's refusals, and one built alike with a caller's read
     * refusal, which answers {@link AnsweredRefusal}, read through {@code readValue} with the value function: the
     * entry points a parser has, each named for what it answers.
     */
    private static Reads format(Case c) {
        return switch (c.format()) {
            case "date" -> {
                DateFormat p = dateFormat(c).build();
                DateFormat r = dateFormat(c).readRefusal(DATE_ANSWER).build();
                yield new Reads("format", new Both(t -> raising(() -> r.readValue(t, DATE)),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DATE))),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DATE)),
                        new Both(t -> r.tryReadValue(t, DATE), (t, f, e) -> r.tryReadValue(t, f, e, DATE)),
                        new Both(t -> raising(() -> p.readLocalDate(t)),
                                (t, f, e) -> raising(() -> p.readLocalDate(t, f, e))),
                        (t, f, e) -> raising(() -> p.readLocalDate(t, f, e)),
                        new Both(p::tryReadLocalDate, p::tryReadLocalDate), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((LocalDate) v).map(HubVectorsTest::name));
            }
            case "time" -> {
                TimeFormat p = timeFormat(c).build();
                TimeFormat r = timeFormat(c).readRefusal(TIME_ANSWER).build();
                yield new Reads("format", new Both(t -> raising(() -> r.readValue(t, TIME)),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, TIME))),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, TIME)),
                        new Both(t -> r.tryReadValue(t, TIME), (t, f, e) -> r.tryReadValue(t, f, e, TIME)),
                        new Both(t -> raising(() -> p.readOffsetTime(t)),
                                (t, f, e) -> raising(() -> p.readOffsetTime(t, f, e))),
                        (t, f, e) -> raising(() -> p.readOffsetTime(t, f, e)),
                        new Both(p::tryReadOffsetTime, p::tryReadOffsetTime), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((OffsetTime) v).map(HubVectorsTest::name));
            }
            case "date-time" -> {
                DateTimeFormat p = dateTimeFormat(c).build();
                DateTimeFormat r = dateTimeFormat(c).readRefusal(DATE_TIME_ANSWER).build();
                yield new Reads("format", new Both(t -> raising(() -> r.readValue(t, DATE_TIME)),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DATE_TIME))),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DATE_TIME)),
                        new Both(t -> r.tryReadValue(t, DATE_TIME), (t, f, e) -> r.tryReadValue(t, f, e, DATE_TIME)),
                        new Both(t -> raising(() -> p.readOffsetDateTime(t)),
                                (t, f, e) -> raising(() -> p.readOffsetDateTime(t, f, e))),
                        (t, f, e) -> raising(() -> p.readOffsetDateTime(t, f, e)),
                        new Both(p::tryReadOffsetDateTime, p::tryReadOffsetDateTime),
                        new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((OffsetDateTime) v).map(HubVectorsTest::name));
            }
            case "duration" -> {
                DurationFormat p = durationFormat(c).build();
                DurationFormat r = durationFormat(c).readRefusal(DURATION_ANSWER).build();
                yield new Reads("format", new Both(t -> raising(() -> r.readValue(t, DURATION)),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DURATION))),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, DURATION)),
                        new Both(t -> r.tryReadValue(t, DURATION), (t, f, e) -> r.tryReadValue(t, f, e, DURATION)),
                        new Both(t -> raising(() -> p.readDuration(t)),
                                (t, f, e) -> raising(() -> p.readDuration(t, f, e))),
                        (t, f, e) -> raising(() -> p.readDuration(t, f, e)),
                        new Both(p::tryReadDuration, p::tryReadDuration), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((Duration) v).map(HubVectorsTest::name));
            }
            case "period" -> {
                PeriodFormat p = periodFormat(c).build();
                PeriodFormat r = periodFormat(c).readRefusal(PERIOD_ANSWER).build();
                yield new Reads("format", new Both(t -> raising(() -> r.readValue(t, PERIOD)),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, PERIOD))),
                        (t, f, e) -> raising(() -> r.readValue(t, f, e, PERIOD)),
                        new Both(t -> r.tryReadValue(t, PERIOD), (t, f, e) -> r.tryReadValue(t, f, e, PERIOD)),
                        new Both(t -> raising(() -> p.readPeriod(t)),
                                (t, f, e) -> raising(() -> p.readPeriod(t, f, e))),
                        (t, f, e) -> raising(() -> p.readPeriod(t, f, e)),
                        new Both(p::tryReadPeriod, p::tryReadPeriod), new BothTest(p::isValid, p::isValid),
                        p::isValid, v -> p.violation((Period) v).map(HubVectorsTest::name));
            }
            default -> throw new IllegalStateException(c.format());
        };
    }

    private static DateFormat.Builder dateFormat(Case c) {
        DateFormat.Builder b = DateFormat.builder();
        bounds(c, Dates::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        return b;
    }

    private static TimeFormat.Builder timeFormat(Case c) {
        TimeFormat.Builder b = TimeFormat.builder();
        bounds(c, Times::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        return b.zReading(zReading(c));
    }

    private static DateTimeFormat.Builder dateTimeFormat(Case c) {
        DateTimeFormat.Builder b = DateTimeFormat.builder();
        bounds(c, DateTimes::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        return b.zReading(zReading(c));
    }

    private static DurationFormat.Builder durationFormat(Case c) {
        DurationFormat.Builder b = DurationFormat.builder();
        bounds(c, Durations::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        length(c, "min_length", b::minLength);
        length(c, "max_length", b::maxLength);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        if (c.option("multiple_of") != null) {
            b.multipleOf(Durations.parse((String) c.option("multiple_of")));
        }
        return b;
    }

    private static PeriodFormat.Builder periodFormat(Case c) {
        PeriodFormat.Builder b = PeriodFormat.builder();
        bounds(c, Periods::parse, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        length(c, "min_length", b::minLength);
        length(c, "max_length", b::maxLength);
        if (c.option("multiple_of") != null) {
            b.multipleOf(Periods.parse((String) c.option("multiple_of")));
        }
        return b;
    }

    /** A write to a sink of a value, or of the fields a case states. */
    private interface Writes {
        void write(StringBuilder sink, Object value, Map<String, Object> fields);
    }

    /** What a format reads and writes beyond what a parser does: the text as given, and the three writes. */
    private record Formatted(Both readString, Octets readStringOctets, Both tryReadString, Writes text, Writes fields,
            Writes host) {
    }

    private static Formatted formatted(Case c) {
        return switch (c.format()) {
            case "date" -> {
                DateFormat p = dateFormat(c).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> p.write(sink, (String) v),
                        (sink, v, f) -> p.write(sink, field(f, "year"), field(f, "month"), field(f, "day")),
                        (sink, v, f) -> p.write(sink, (LocalDate) v));
            }
            case "time" -> {
                TimeFormat p = timeFormat(c).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> p.write(sink, (String) v),
                        (sink, v, f) -> p.write(sink, field(f, "hour"), field(f, "minute"), field(f, "second"),
                                field(f, "nanosecond"), field(f, "offset_minutes") * 60,
                                (Boolean) f.get("unknown_offset")),
                        (sink, v, f) -> p.write(sink, (OffsetTime) v, zeroOffset(f)));
            }
            case "date-time" -> {
                DateTimeFormat p = dateTimeFormat(c).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> p.write(sink, (String) v),
                        (sink, v, f) -> p.write(sink, field(f, "year"), field(f, "month"), field(f, "day"),
                                field(f, "hour"), field(f, "minute"), field(f, "second"), field(f, "nanosecond"),
                                field(f, "offset_minutes") * 60, (Boolean) f.get("unknown_offset")),
                        (sink, v, f) -> p.write(sink, (OffsetDateTime) v, zeroOffset(f)));
            }
            case "duration" -> {
                DurationFormat p = durationFormat(c).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> p.write(sink, (String) v),
                        (sink, v, f) -> {
                            Duration d = duration(f);
                            p.write(sink, d.getSeconds(), d.getNano());
                        },
                        (sink, v, f) -> p.write(sink, (Duration) v));
            }
            case "period" -> {
                PeriodFormat p = periodFormat(c).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> p.write(sink, (String) v),
                        (sink, v, f) -> p.write(sink, Math.toIntExact(HubSuite.longValue(f.get("months")))),
                        (sink, v, f) -> p.write(sink, (Period) v));
            }
            default -> throw new IllegalStateException(c.format());
        };
    }

    /**
     * A read case through what a format has beyond a parser: {@code readString} answers the text as given, or refuses
     * as the read does; a write of the text appends it as given, or refuses as the read does and appends nothing; and
     * an accepted case's fields, and its value where it holds them, are written as {@code written}, under the case's
     * {@code z_reading}.
     */
    private static void formatted(Case c, Formatted w, Object host, List<String> differences) {
        boolean accepts = c.accepted() != null;
        if (c.input() != null) {
            String text = c.input();
            String buffer = BEFORE + text + AFTER;
            int from = BEFORE.length();
            int to = from + text.length();
            IntUnaryOperator utf16 = index -> Case.utf16(text, index);
            asGiven("format.readString(text)", w.readString().whole(text), c, text, 0, utf16, differences);
            asGiven("format.readString(text, from, to)", w.readString().ranged(new StringBuilder(buffer), from, to), c,
                    text, from, utf16, differences);
            quiet("format.tryReadString(text)", (Optional<?>) w.tryReadString().whole(text), text, accepts,
                    differences);
            quiet("format.tryReadString(text, from, to)", (Optional<?>) w.tryReadString().ranged(buffer, from, to),
                    text, accepts, differences);
            if (StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
                stringOfOctets(w, c, text.getBytes(StandardCharsets.UTF_8), index -> Case.utf8(text, index),
                        differences);
            }
            StringBuilder sink = new StringBuilder(BEFORE);
            Object wrote = raising(() -> {
                w.text().write(sink, text, null);
                return sink.toString();
            });
            if (wrote instanceof Refusal refusal) {
                refused("format.write(sink, text)", refusal, c, 0, utf16, differences);
                if (!sink.toString().equals(BEFORE)) {
                    differences.add("format.write(sink, text) refused and appended " + HubSuite.show(sink.toString()));
                }
            } else if (!accepts) {
                differences.add("format.write(sink, text) wrote, expected " + HubSuite.expected(c.refused()));
            } else if (!wrote.equals(BEFORE + text)) {
                differences.add(HubSuite.differs("format.write(sink, text)", BEFORE + text, wrote));
            }
        } else {
            stringOfOctets(w, c, c.octets(), index -> index, differences);
        }
        if (accepts) {
            Map<String, Object> fields = fields(c.accepted());
            appended("format.write(sink, fields)", c, (sink, v, f) -> w.fields().write(sink, null, fields),
                    differences);
            if (exact(fields)) {
                appended("format.write(sink, value)", c, (sink, v, f) -> w.host().write(sink, host, fields),
                        differences);
            }
        }
    }

    private static void stringOfOctets(Formatted w, Case c, byte[] octets, IntUnaryOperator unit,
            List<String> differences) {
        byte[] buffer = new byte[octets.length + BEFORE.length() + AFTER.length()];
        System.arraycopy(octets, 0, buffer, BEFORE.length(), octets.length);
        Arrays.fill(buffer, BEFORE.length() + octets.length, buffer.length, (byte) '0');
        // An accepted text is ASCII, so each octet is its character.
        String text = new String(octets, StandardCharsets.ISO_8859_1);
        asGiven("format.readString(byte[], from, to)", w.readStringOctets().at(buffer, BEFORE.length(),
                BEFORE.length() + octets.length), c, text, BEFORE.length(), unit, differences);
    }

    private static void asGiven(String name, Object answer, Case c, String text, int offset, IntUnaryOperator units,
            List<String> differences) {
        if (answer instanceof Refusal refusal) {
            refused(name, refusal, c, offset, units, differences);
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + answer + ", expected " + HubSuite.expected(c.refused()));
        } else if (!answer.equals(text)) {
            differences.add(HubSuite.differs(name + " read", text, answer));
        }
    }

    /**
     * A write that the case's {@code written} states, after what the sink held. A format's write refuses where its
     * read would refuse the text written, so that a span whose {@code written} is outside the case's lengths is
     * refused for the length it breaks: a read of a longer spelling, {@code PT0000000005S} or {@code P1D}, is no text
     * the format writes.
     */
    private static void appended(String name, Case c, Writes write, List<String> differences) {
        StringBuilder sink = new StringBuilder(BEFORE);
        String reason = null;
        String length = null;
        try {
            write.write(sink, null, null);
        } catch (DateTimeTextException e) {
            reason = e.reason().name();
        } catch (SpanTextException e) {
            reason = e.reason().name();
        } catch (DurationConstraintException e) {
            length = e.constraint().name();
        } catch (PeriodConstraintException e) {
            length = e.constraint().name();
        }
        String broken = lengthBroken(c, c.written());
        if (length != null || broken != null) {
            if (!String.valueOf(length).equals(broken)) {
                differences.add(name + " refused for the length " + length + ", where the text written breaks "
                        + broken);
            }
            if (length != null && !sink.toString().equals(BEFORE)) {
                differences.add(name + " refused and appended " + HubSuite.show(sink.toString()));
            }
        } else if (reason != null) {
            if (c.refused() == null || !reason.equals(c.refused().reason())) {
                differences.add(name + " refused " + reason + ", expected " + (c.written() != null
                        ? HubSuite.show(c.written()) : HubSuite.expected(c.refused())));
            }
            if (!sink.toString().equals(BEFORE)) {
                differences.add(name + " refused and appended " + HubSuite.show(sink.toString()));
            }
        } else if (c.written() == null) {
            differences.add(name + " wrote " + HubSuite.show(sink.toString()) + ", expected "
                    + HubSuite.expected(c.refused()));
        } else if (!sink.toString().equals(BEFORE + c.written())) {
            differences.add(HubSuite.differs(name, BEFORE + c.written(), sink.toString()));
        }
    }

    /** The length a span's text breaks, of the case's {@code min_length} and {@code max_length}, or null. */
    private static String lengthBroken(Case c, String text) {
        if (text == null || !(c.format().equals("duration") || c.format().equals("period"))) {
            return null;
        }
        int length = text.codePointCount(0, text.length());
        Object min = c.option("min_length");
        Object max = c.option("max_length");
        if (min != null && length < HubSuite.integer(min)) {
            return "MIN_LENGTH";
        }
        return length > (max != null ? HubSuite.integer(max) : 64) ? "MAX_LENGTH" : null;
    }

    /**
     * A case of a {@code value} through a format of its {@code z_reading}: the host value written, given the value's
     * {@code unknown_offset} as the caller's word, under that reading and not {@code rfc9557} alone; and the fields
     * written, where they fit the fields a value function is handed.
     */
    private static void formattedValue(Case c, Map<String, Object> f, List<String> differences) {
        Formatted w = formatted(c);
        Object value = switch (c.format()) {
            case "date" -> date(f);
            case "time" -> OffsetTime.of(clock(f), offset(f));
            case "date-time" -> OffsetDateTime.of(date(f), clock(f), offset(f));
            case "duration" -> duration(f);
            case "period" -> {
                long months = HubSuite.longValue(f.get("months"));
                yield Period.of(Math.toIntExact(months / 12), (int) (months % 12), 0);
            }
            default -> throw new IllegalStateException(c.format());
        };
        appended("format.write(sink, value)", c, (sink, v, g) -> w.host().write(sink, value, f), differences);
        boolean fits = !c.format().equals("period") || HubSuite.longValue(f.get("months")) == (int) HubSuite.longValue(
                f.get("months"));
        if (fits) {
            appended("format.write(sink, fields)", c, (sink, v, g) -> w.fields().write(sink, null, f), differences);
        }
    }

    private static AnsweredRefusal answered(Refusal refusal) {
        return new AnsweredRefusal(refusal);
    }

    private static final DateFormat.ReadRefusal DATE_ANSWER = new DateFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return answered(HubVectorsTest.constraint(constraint));
        }
    };
    private static final TimeFormat.ReadRefusal TIME_ANSWER = new TimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final DateTimeFormat.ReadRefusal DATE_TIME_ANSWER = new DateTimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour,
                int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit,
                int bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final DurationFormat.ReadRefusal DURATION_ANSWER = new DurationFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason,
                int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                DurationConstraintException.Constraint constraint, int bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final PeriodFormat.ReadRefusal PERIOD_ANSWER = new PeriodFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason,
                int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                PeriodConstraintException.Constraint constraint, int bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, int months) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound,
                int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };

    private static Reads facade(String format) {
        return switch (format) {
            case "date" -> new Reads("Dates", null, null, null,
                    new Both(t -> raising(() -> Dates.parse(t)), (t, f, e) -> raising(() -> Dates.parse(t, f, e))),
                    (t, f, e) -> raising(() -> Dates.parse(t, f, e)),
                    new Both(Dates::tryParse, Dates::tryParse), new BothTest(Dates::isValid, Dates::isValid),
                    Dates::isValid, v -> Optional.empty());
            case "time" -> new Reads("Times", null, null, null,
                    new Both(t -> raising(() -> Times.parse(t)), (t, f, e) -> raising(() -> Times.parse(t, f, e))),
                    (t, f, e) -> raising(() -> Times.parse(t, f, e)),
                    new Both(Times::tryParse, Times::tryParse), new BothTest(Times::isValid, Times::isValid),
                    Times::isValid, v -> Optional.empty());
            case "date-time" -> new Reads("DateTimes", null, null, null,
                    new Both(t -> raising(() -> DateTimes.parse(t)),
                            (t, f, e) -> raising(() -> DateTimes.parse(t, f, e))),
                    (t, f, e) -> raising(() -> DateTimes.parse(t, f, e)),
                    new Both(DateTimes::tryParse, DateTimes::tryParse),
                    new BothTest(DateTimes::isValid, DateTimes::isValid),
                    DateTimes::isValid, v -> Optional.empty());
            case "duration" -> new Reads("Durations", null, null, null,
                    new Both(t -> raising(() -> Durations.parse(t)),
                            (t, f, e) -> raising(() -> Durations.parse(t, f, e))),
                    (t, f, e) -> raising(() -> Durations.parse(t, f, e)),
                    new Both(Durations::tryParse, Durations::tryParse),
                    new BothTest(Durations::isValid, Durations::isValid),
                    Durations::isValid, v -> Optional.empty());
            case "period" -> new Reads("Periods", null, null, null,
                    new Both(t -> raising(() -> Periods.parse(t)),
                            (t, f, e) -> raising(() -> Periods.parse(t, f, e))),
                    (t, f, e) -> raising(() -> Periods.parse(t, f, e)),
                    new Both(Periods::tryParse, Periods::tryParse),
                    new BothTest(Periods::isValid, Periods::isValid),
                    Periods::isValid, v -> Optional.empty());
            default -> throw new IllegalStateException(format);
        };
    }

    private static <T> void bounds(Case c, Function<String, T> parse, Function<T, ?> min, Function<T, ?> exclusiveMin,
            Function<T, ?> max, Function<T, ?> exclusiveMax) {
        Map<String, Function<T, ?>> setters = Map.of("min", min, "exclusive_min", exclusiveMin, "max", max,
                "exclusive_max", exclusiveMax);
        setters.forEach((option, setter) -> {
            if (c.option(option) != null) {
                setter.apply(parse.apply((String) c.option(option)));
            }
        });
    }

    private static void length(Case c, String option, IntFunction<?> setter) {
        if (c.option(option) != null) {
            setter.apply(HubSuite.integer(c.option(option)));
        }
    }

    private static Object raising(Supplier<?> read) {
        try {
            return read.get();
        } catch (AnsweredRefusal e) {
            return e.refusal();
        } catch (DateTimeSyntaxException e) {
            return new Refusal(e.reason().name(), e.index(), null, false);
        } catch (SpanSyntaxException e) {
            return new Refusal(e.reason().name(), e.index(), null, false);
        } catch (DateTimeLimitException e) {
            return limit(e.limit(), e.bound(), e.index());
        } catch (SpanLimitException e) {
            return limit(e.limit(), e.bound(), e.index());
        } catch (DateConstraintException e) {
            return constraint(e.constraint());
        } catch (TimeConstraintException e) {
            return constraint(e.constraint());
        } catch (DateTimeConstraintException e) {
            return constraint(e.constraint());
        } catch (DurationConstraintException e) {
            return constraint(e.constraint());
        } catch (PeriodConstraintException e) {
            return constraint(e.constraint());
        }
    }

    private static Refusal constraint(Enum<?> constraint) {
        return new Refusal(null, null, name(constraint), false);
    }

    private static Refusal syntax(Enum<?> reason, int index) {
        return new Refusal(reason.name(), index, null, false);
    }

    /**
     * A limit's refusal, named as the suite names its reason, its kind the port's limit kind by its type: a figure
     * other than the one the suite's README states makes the name differ, so that the case fails.
     */
    private static Refusal limit(Enum<?> limit, long bound, int index) {
        return new Refusal(LIMIT_BOUNDS.get(limit.name()).contains(bound) ? limit.name()
                : limit.name() + " at the bound " + bound, index, null, false);
    }

    /** The constant's name, which a port gives as its option's name in its own casing: the case's, in upper case. */
    private static String name(Enum<?> constraint) {
        return constraint.name();
    }

    // The value functions, each answering the fields it receives as the case states them.

    private static final DateValue<Object> DATE = (year, month, day) -> map("year", year, "month", month, "day", day);
    private static final TimeValue<Object> TIME = (hour, minute, second, nano, offsetSeconds, unknownOffset) -> map(
            "hour", hour, "minute", minute, "second", second, "nanosecond", nano, "offset_minutes",
            minutes(offsetSeconds), "unknown_offset", unknownOffset);
    private static final DateTimeValue<Object> DATE_TIME = (year, month, day, hour, minute, second, nano,
            offsetSeconds, unknownOffset) -> map("year", year, "month", month, "day", day, "hour", hour, "minute",
            minute, "second", second, "nanosecond", nano, "offset_minutes", minutes(offsetSeconds), "unknown_offset",
            unknownOffset);
    private static final DurationValue<Object> DURATION = (seconds, nano) -> map("nanoseconds",
            BigInteger.valueOf(seconds).multiply(NANOS).add(BigInteger.valueOf(nano)).toString());

    /** The offset in the suite's minutes, or, where it has seconds, a value no case holds, so that it differs. */
    private static Object minutes(int offsetSeconds) {
        return offsetSeconds % 60 == 0 ? offsetSeconds / 60 : offsetSeconds + " seconds";
    }
    private static final PeriodValue<Object> PERIOD = months -> map("months", months);

    private static final DateRefusal<Object> DATE_REFUSAL = new DateRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return HubVectorsTest.syntax(reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateParser<?> parser,
                DateConstraintException.Constraint constraint, int year, int month, int day) {
            return HubVectorsTest.constraint(constraint);
        }
    };
    private static final TimeRefusal<Object> TIME_REFUSAL = new TimeRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return HubVectorsTest.syntax(reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, TimeParser<?> parser,
                TimeConstraintException.Constraint constraint, int hour, int minute, int second, int nano,
                int offsetSeconds, boolean unknownOffset) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound, int index) {
            return HubVectorsTest.limit(limit, bound, index);
        }
    };
    private static final DateTimeRefusal<Object> DATE_TIME_REFUSAL = new DateTimeRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason, int index) {
            return HubVectorsTest.syntax(reason, index);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DateTimeParser<?> parser,
                DateTimeConstraintException.Constraint constraint, int year, int month, int day, int hour,
                int minute, int second, int nano, int offsetSeconds, boolean unknownOffset) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object limit(CharSequence text, int from, int to, DateTimeLimitException.Limit limit, int bound, int index) {
            return HubVectorsTest.limit(limit, bound, index);
        }
    };
    private static final DurationRefusal<Object> DURATION_REFUSAL = new DurationRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            return HubVectorsTest.syntax(reason, index);
        }

        @Override
        public Object length(CharSequence text, int from, int to, DurationConstraintException.Constraint constraint,
                int bound) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, DurationParser<?> parser,
                DurationConstraintException.Constraint constraint, long seconds, int nano) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound, int index) {
            return HubVectorsTest.limit(limit, bound, index);
        }
    };
    private static final PeriodRefusal<Object> PERIOD_REFUSAL = new PeriodRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, SpanSyntaxException.Reason reason, int index) {
            return HubVectorsTest.syntax(reason, index);
        }

        @Override
        public Object length(CharSequence text, int from, int to, PeriodConstraintException.Constraint constraint,
                int bound) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, PeriodParser<?> parser,
                PeriodConstraintException.Constraint constraint, int months) {
            return HubVectorsTest.constraint(constraint);
        }

        @Override
        public Object limit(CharSequence text, int from, int to, SpanLimitException.Limit limit, long bound, int index) {
            return HubVectorsTest.limit(limit, bound, index);
        }
    };

    /** The fields as the suite's JSON holds them: each integer a {@code BigInteger}. */
    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            map.put((String) pairs[i], value instanceof Number n ? BigInteger.valueOf(n.longValue()) : value);
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> fields(Object value) {
        return (Map<String, Object>) value;
    }

    private static int field(Map<String, Object> fields, String name) {
        return HubSuite.integer(fields.get(name));
    }

    // The java.time value of the fields read, and the text of each, derived here and not by the module.

    private static Object host(String format, Map<String, Object> f) {
        return switch (format) {
            case "date" -> date(f);
            case "time" -> {
                LocalTime local = clock(f);
                int offset = field(f, "offset_minutes");
                yield Math.abs(offset) <= MOST_OFFSET ? OffsetTime.of(local, offset(f))
                        : OffsetTime.of(local.minusMinutes(offset), ZoneOffset.UTC);
            }
            case "date-time" -> {
                LocalDateTime local = LocalDateTime.of(date(f), clock(f));
                int offset = field(f, "offset_minutes");
                yield Math.abs(offset) <= MOST_OFFSET ? OffsetDateTime.of(local, offset(f))
                        : OffsetDateTime.of(local.minusMinutes(offset), ZoneOffset.UTC);
            }
            case "duration" -> duration(f);
            case "period" -> Period.ofMonths(field(f, "months")).normalized();
            default -> throw new IllegalStateException(format);
        };
    }

    private static LocalDate date(Map<String, Object> f) {
        return LocalDate.of(field(f, "year"), field(f, "month"), field(f, "day"));
    }

    private static LocalTime clock(Map<String, Object> f) {
        return LocalTime.of(field(f, "hour"), field(f, "minute"), field(f, "second"), field(f, "nanosecond"));
    }

    private static ZoneOffset offset(Map<String, Object> f) {
        return ZoneOffset.ofTotalSeconds(field(f, "offset_minutes") * 60);
    }

    /** The case's {@code nanoseconds}, split as a {@code Duration} holds it: the nanosecond never negative. */
    private static Duration duration(Map<String, Object> f) {
        BigInteger[] split = new BigInteger((String) f.get("nanoseconds")).divideAndRemainder(NANOS);
        if (split[1].signum() < 0) {
            split[0] = split[0].subtract(BigInteger.ONE);
            split[1] = split[1].add(NANOS);
        }
        return Duration.ofSeconds(split[0].longValueExact(), split[1].intValueExact());
    }

    /**
     * The case's {@code z_reading}, {@code rfc9557} where it names none. The suite's names are each constant's in
     * lower case without its underscore.
     */
    private static ZReading zReading(Case c) {
        Object named = c.option("z_reading");
        if (named == null) {
            return ZReading.RFC_9557;
        }
        for (ZReading reading : ZReading.values()) {
            if (reading.name().replace("_", "").toLowerCase(Locale.ROOT).equals(named)) {
                return reading;
            }
        }
        throw new IllegalArgumentException("z_reading " + named + " is no reading of this port");
    }

    /**
     * Whether the value read holds the fields as written, so that its text is the text written from them: its offset
     * is within what a {@code ZoneOffset} holds. The mark of the unknown offset, which it does not hold, is given to
     * the writer as the caller's word.
     */
    private static boolean exact(Map<String, Object> f) {
        return !f.containsKey("offset_minutes") || Math.abs(field(f, "offset_minutes")) <= MOST_OFFSET;
    }

    /** The caller's word for a zero offset, which a {@code java.time} value cannot hold: the case's own. */
    private static ZeroOffset zeroOffset(Map<String, Object> f) {
        return Boolean.TRUE.equals(f.get("unknown_offset")) ? ZeroOffset.UNKNOWN : ZeroOffset.KNOWN;
    }

    private static String text(Object value, Map<String, Object> f) {
        return switch (value) {
            case LocalDate date -> Dates.text(date);
            case OffsetTime time -> Times.text(time, zeroOffset(f));
            case OffsetDateTime dateTime -> DateTimes.text(dateTime, zeroOffset(f));
            case Duration duration -> Durations.text(duration);
            case Period period -> Periods.text(period);
            default -> throw new IllegalStateException(String.valueOf(value));
        };
    }

    private static String writeText(String format, Map<String, Object> f, ZReading zReading) {
        byte[] destination = new byte[64];
        int at = 3;
        int end = switch (format) {
            case "date" -> Dates.writeText(field(f, "year"), field(f, "month"), field(f, "day"), destination, at);
            case "time" -> Times.writeText(field(f, "hour"), field(f, "minute"), field(f, "second"),
                    field(f, "nanosecond"), field(f, "offset_minutes") * 60, (Boolean) f.get("unknown_offset"),
                    zReading, destination, at);
            case "date-time" -> DateTimes.writeText(field(f, "year"), field(f, "month"), field(f, "day"),
                    field(f, "hour"), field(f, "minute"), field(f, "second"), field(f, "nanosecond"),
                    field(f, "offset_minutes") * 60, (Boolean) f.get("unknown_offset"), zReading, destination, at);
            case "duration" -> {
                Duration d = duration(f);
                yield Durations.writeText(d.getSeconds(), d.getNano(), destination, at);
            }
            case "period" -> Periods.writeText(field(f, "months"), destination, at);
            default -> throw new IllegalStateException(format);
        };
        return new String(destination, at, end - at, StandardCharsets.US_ASCII);
    }

    /**
     * A case of a {@code value}: the host value its fields make, written by {@code text}, the writer that meets a
     * value wider than its form, and which writes under {@code rfc9557} alone; and, of a time and a date-time the form
     * writes, the fields written by {@code writeText} under the case's {@code z_reading}. A period's months past an
     * {@code int} are years and months, as a {@code Period} holds them.
     */
    private static List<String> written(Case c) {
        Map<String, Object> f = fields(c.value());
        ZReading zReading = zReading(c);
        List<String> differences = new ArrayList<>();
        formattedValue(c, f, differences);
        if (c.written() != null && (c.format().equals("time") || c.format().equals("date-time"))) {
            String writes = writeText(c.format(), f, zReading);
            if (!writes.equals(c.written())) {
                differences.add(HubSuite.differs("writeText", c.written(), writes));
            }
        }
        if (zReading != ZReading.RFC_9557) {
            return differences;
        }
        Object value = switch (c.format()) {
            case "date" -> date(f);
            case "time" -> OffsetTime.of(clock(f), offset(f));
            case "date-time" -> OffsetDateTime.of(date(f), clock(f), offset(f));
            case "duration" -> duration(f);
            case "period" -> {
                long months = HubSuite.longValue(f.get("months"));
                yield Period.of(Math.toIntExact(months / 12), (int) (months % 12), 0);
            }
            default -> throw new IllegalStateException(c.format());
        };
        String text;
        try {
            text = text(value, f);
        } catch (DateTimeTextException e) {
            differences.addAll(refusedText(c, e.reason().name()));
            return differences;
        } catch (SpanTextException e) {
            differences.addAll(refusedText(c, e.reason().name()));
            return differences;
        }
        if (c.written() == null) {
            differences.add("text wrote " + HubSuite.show(text) + ", expected " + HubSuite.expected(c.refused()));
        } else if (!text.equals(c.written())) {
            differences.add(HubSuite.differs("text", c.written(), text));
        }
        return differences;
    }

    private static List<String> refusedText(Case c, String reason) {
        return c.refused() != null && reason.equals(c.refused().reason()) ? List.of()
                : List.of("text refused " + reason + ", expected " + (c.written() != null
                ? HubSuite.show(c.written()) : HubSuite.expected(c.refused())));
    }
}
