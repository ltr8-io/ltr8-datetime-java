package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import io.ltr8.vectors.HubSuite.Refusal;
import io.ltr8.datetime.HubWrites.Answer;
import io.ltr8.datetime.HubWrites.Judged;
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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code ltr8-datetime/conformance/cases/}), at version 3 of the case format. A case of a
 * read format is judged through each entry point of its format and, where it sets no option, of the format's
 * {@code STANDARD}: the value function, which receives the fields as written, given to {@code readValue} and
 * {@code tryReadValue}, and the {@code java.time} value; whole and over a range; as text and as UTF-8 octets; and a
 * refusal for a length with its count, thrown and handed to a caller's refusal. Every write of the parsers a case is
 * asked of, of each host type, of the parts, into a {@code byte[]} and the check of each, through the library's
 * refusal and a caller's, writes an accepted case's value read, the value a case refused for a constraint on the
 * value reads again, and a {@code value}, under the case's options, and gives the answer the contract's rule of a
 * write gives: the text, or the refusal of its kind, reason or constraint, and count ({@link HubWrites}).
 */
class HubVectorsTest {

    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max");
    /** The writer's reasons of each format, the README's The writer's reasons. */
    static final Map<String, Set<String>> WRITER_REASONS = Map.of("date", Set.of("YEAR"), "time", Set.of(),
            "date-time", Set.of("YEAR"), "duration", Set.of("MAGNITUDE"), "period", Set.of("MONTHS_RANGE"),
            "epoch-seconds", Set.of("FRACTION"));
    /** The writer's options of each format, the README's The writer's options. */
    static final Map<String, Set<String>> WRITER_OPTIONS = Map.of("date", Set.of(), "time", Set.of("z_reading"),
            "date-time", Set.of("z_reading"), "duration", Set.of(), "period", Set.of(), "epoch-seconds", Set.of());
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
        Map<String, Format> formats = Map.of(
                "date", new Format(BOUNDS, dateTime, BOUNDS),
                "time", new Format(offset, dateTime, fraction),
                "date-time", new Format(offset, dateTime, fraction),
                "duration", new Format(step, span, step, limits),
                "period", new Format(periodOptions, span, periodOptions, limits),
                "epoch-seconds", HubEpochSeconds.format());
        Map<String, Format> written = new HashMap<>();
        formats.forEach((name, format) -> written.put(name, format.writer(WRITER_REASONS.get(name),
                WRITER_OPTIONS.get(name))));
        return Map.copyOf(written);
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
    private static final Counts COUNTS = new Counts(6932, Map.of());

    /**
     * The texts of the suite at the pin that are refused for a constraint on the value and refused again when read
     * without it, so that no write is asked of them. It moves with the pin, as {@link #COUNTS} does.
     */
    private static final int UNREAD = 136;

    /**
     * The texts written of the suite at the pin that the parsers which wrote them read back: each accepted case's
     * {@code written}, once by the parsers of its options or of its options with a bound lifted. It moves with the pin,
     * as {@link #COUNTS} does.
     */
    private static final int READ_BACK = 1988;

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        HubWrites.beginUnread();
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(
                "ltr8-datetime", FORMATS, HubEpochSeconds::marks, Set.of(), COUNTS, HubVectorsTest::judge));
        tests.add(DynamicTest.dynamicTest("the texts read again and refused", () -> {
            assertEquals(COUNTS.run(), HubWrites.judgedSince(),
                    "fault of the reader: the cases judged with the reader's own faults, against the cases run");
            assertEquals(UNREAD, HubWrites.unreadSince(), "fault of the reader: the texts read again without the"
                    + " value's constraints and refused, against the suite's at the pin");
            assertEquals(READ_BACK, HubWrites.readBackSince(), "fault of the reader: the texts written read back,"
                    + " against the suite's at the pin");
        }));
        return tests;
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

    /**
     * The README's The writer's reasons and The writer's options are the runner's lists: each row's reason or option
     * and the formats it is of, both ways; and each writer's reason is the reason of this port's refusal for a value
     * its format cannot write. The README's The bounds of a run of digits is {@code max_digits} of a count alone,
     * refused for {@code DIGIT}, the reason a count's {@code maxDigits} refusal gives.
     */
    @Test
    void theReadmesWritersReasonsAndOptionsAreThisPorts() throws IOException {
        String readme = Files.readString(Path.of(".suite", "cases", "README.md"), StandardCharsets.UTF_8);
        assertEquals(byFormat(WRITER_REASONS), table(readme, "The writer's reasons"));
        assertEquals(byFormat(WRITER_OPTIONS), table(readme, "The writer's options"));
        assertEquals(Map.of("max_digits", Set.of("epoch-seconds")), table(readme, "The bounds of a run of digits"));
        assertTrue(readme.contains("| `max_digits` | `epoch-seconds` | `DIGIT` |"));
        assertTrue(readme.contains("| `duration`, `period`, `epoch-seconds` | " + MAX_LENGTH + " | " + HubWrites.CEILING
                + " |"), "the README's table of ceilings is the reader's default and ceiling");
        assertTrue(names(DateTimeTextException.Reason.values()).contains("YEAR"));
        assertTrue(names(SpanTextException.Reason.values()).containsAll(Set.of("MAGNITUDE", "MONTHS_RANGE")));
        assertTrue(names(EpochSecondsTextException.Reason.values()).contains("FRACTION"));
    }

    /** Each row of the README's table under {@code heading}: its first cell's name, and the formats of its second. */
    private static Map<String, Set<String>> table(String readme, String heading) {
        int from = readme.indexOf("\n## " + heading + "\n");
        assertTrue(from >= 0, "the suite's README has no section " + heading);
        int to = readme.indexOf("\n## ", from + 1);
        Map<String, Set<String>> listed = new HashMap<>();
        Matcher row = Pattern.compile("(?m)^\\| `([A-Za-z_]+)` \\| ([^|]+) \\|").matcher(readme.substring(from, to));
        while (row.find()) {
            Set<String> of = new HashSet<>();
            for (String format : row.group(2).split(",")) {
                of.add(format.trim().replace("`", ""));
            }
            listed.put(row.group(1), of);
        }
        return listed;
    }

    /** {@code lists}, a format's names each, as each name's formats. */
    private static Map<String, Set<String>> byFormat(Map<String, Set<String>> lists) {
        Map<String, Set<String>> named = new HashMap<>();
        lists.forEach((format, names) -> names.forEach(n -> named.computeIfAbsent(n, k -> new HashSet<>()).add(format)));
        return named;
    }

    private static Set<String> names(Enum<?>[] constants) {
        Set<String> names = new HashSet<>();
        for (Enum<?> constant : constants) {
            names.add(constant.name());
        }
        return names;
    }

    private static List<String> judge(Case c) {
        return HubWrites.judged(c, () -> judgeCase(c));
    }

    private static List<String> judgeCase(Case c) {
        if (c.format().equals("epoch-seconds")) {
            return HubEpochSeconds.judge(c);
        }
        if (c.value() != null) {
            return written(c);
        }
        List<Reads> readers = new ArrayList<>();
        List<String> built = new ArrayList<>();
        try {
            readers.add(format(c));
        } catch (IllegalArgumentException e) {
            built.add("building was refused: " + e.getMessage());
        }
        if (c.refused() != null && c.refused().options()) {
            return readers.isEmpty() ? List.of() : List.of(readers.stream().map(Reads::name).toList()
                    + " built, and the case refuses its options");
        }
        if (!built.isEmpty()) {
            return built;
        }
        if (c.options() == null) {
            readers.add(standard(c.format()));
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
        triesOfOctets(c, c.options() == null ? List.of(plain(c), standardFormat(c.format())) : List.of(plain(c)),
                differences);
        Formatted w = formatted(c);
        formatted(c, w, differences);
        if (c.accepted() != null) {
            writtenAsRead(c, w, host, differences);
        } else if (c.refused().constraint() != null && !TEXT_CONSTRAINTS.contains(c.refused().constraint())) {
            writtenAgain(c, differences);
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

    /**
     * Each {@code tryRead…} of octets of each format against its read of octets and its {@code tryRead…} of the text,
     * over the case's octets, or its text's as UTF-8, in a range of a larger array.
     */
    private static void triesOfOctets(Case c, List<Object> formats, List<String> differences) {
        byte[] octets = c.octets();
        if (octets == null) {
            // A text of a lone surrogate has no octets: getBytes answers those of another text.
            if (!StandardCharsets.UTF_8.newEncoder().canEncode(c.input())) {
                return;
            }
            octets = c.input().getBytes(StandardCharsets.UTF_8);
        }
        byte[] buffer = new byte[octets.length + BEFORE.length() + AFTER.length()];
        System.arraycopy(octets, 0, buffer, BEFORE.length(), octets.length);
        Arrays.fill(buffer, BEFORE.length() + octets.length, buffer.length, (byte) '0');
        for (Object format : formats) {
            differences.addAll(OctetTries.differences(format, buffer, BEFORE.length(),
                    BEFORE.length() + octets.length));
        }
    }

    /** The case's format, with the library's refusal. */
    private static Object plain(Case c) {
        return switch (c.format()) {
            case "date" -> dateFormat(c).build();
            case "time" -> timeFormat(c).build();
            case "date-time" -> dateTimeFormat(c).build();
            case "duration" -> durationFormat(c).build();
            case "period" -> periodFormat(c).build();
            default -> throw new IllegalStateException(c.format());
        };
    }

    private static Object standardFormat(String format) {
        return switch (format) {
            case "date" -> DateFormat.STANDARD;
            case "time" -> TimeFormat.STANDARD;
            case "date-time" -> DateTimeFormat.STANDARD;
            case "duration" -> DurationFormat.STANDARD;
            case "period" -> PeriodFormat.STANDARD;
            default -> throw new IllegalStateException(format);
        };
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
    static void same(String name, Object answer, Case c, int offset, IntUnaryOperator units,
            List<String> differences) {
        if (answer instanceof Refusal refusal) {
            refused(name, refusal, c, offset, units, differences);
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + answer + ", expected " + HubSuite.expected(c.refused()));
        } else if (!answer.equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), answer));
        }
    }

    static void sameHost(String name, Object answer, Case c, Object host, int offset, IntUnaryOperator units,
            List<String> differences) {
        if (answer instanceof Refusal refusal) {
            refused(name, refusal, c, offset, units, differences);
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + answer + ", expected " + HubSuite.expected(c.refused()));
        } else if (!answer.equals(host)) {
            differences.add(HubSuite.differs(name + " read", host, answer));
        }
    }

    static void refused(String name, Refusal refusal, Case c, int offset, IntUnaryOperator units,
            List<String> differences) {
        Refusal expected = c.refused();
        String answered = refusal.reason() != null ? refusal.reason() + " at " + (refusal.index() - offset)
                : "the constraint " + refusal.constraint() + (refusal.count() == null ? ""
                : " of the count " + refusal.count()) + (refusal.bound() == null ? "" : " and the bound "
                + refusal.bound());
        if (expected == null) {
            differences.add(name + " refused " + answered + ", expected " + c.accepted());
        } else if (expected.reason() != null ? !expected.reason().equals(refusal.reason())
                || units.applyAsInt(expected.index()) != refusal.index() - offset
                : !expected.constraint().toUpperCase(Locale.ROOT).equals(refusal.constraint())
                || expected.count() != null && HubWrites.differs(expected.count(), refusal.count())) {
            differences.add(name + " refused " + answered + ", expected " + HubSuite.expected(expected)
                    + (expected.index() == null ? "" : " (" + units.applyAsInt(expected.index()) + " in its units)"));
        } else if (expected.constraint() != null && TEXT_CONSTRAINTS.contains(expected.constraint())) {
            long figure = lengthFigure(c.options(), expected.constraint());
            if (refusal.bound() == null || refusal.bound() != figure) {
                differences.add(name + " refused " + answered + ", expected the bound " + figure);
            }
        } else if ("fraction_digits".equals(expected.constraint())) {
            // The option is a whole number, which the refusal holds; a bound's, a span or an instant, it holds none.
            long figure = HubSuite.integer(c.option("fraction_digits"));
            if (refusal.bound() == null || refusal.bound() != figure) {
                differences.add(name + " refused " + answered + ", expected the bound " + figure);
            }
        } else if (expected.constraint() != null && refusal.bound() != null) {
            differences.add(name + " refused " + answered + ", expected no bound");
        }
    }

    /**
     * The figure a length was held to, by the contract's A refusal's figures: the option the constraint names as the
     * case sets it, or its default, 64 code points for a span's {@code max_length} and 0 for {@code min_length}.
     */
    static long lengthFigure(Map<String, Object> options, String constraint) {
        Object set = options == null ? null : options.get(constraint);
        return set != null ? HubSuite.integer(set) : constraint.equals("max_length") ? MAX_LENGTH : 0;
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

    // The entry points of one format or of STANDARD, each answering fields, a value or a refusal.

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
     * format's {@code readValue} of the fields with a caller's refusal, and {@code STANDARD}'s, which takes no
     * function, has none.
     */
    private record Reads(String name, Both fields, Octets fieldsOctets, Both fieldsTryParse, Both host,
            Octets hostOctets, Both tryParse, BothTest isValid, OctetsTest isValidOctets,
            Predicate<Object> writable) {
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

    /**
     * The format the case's options build, with the library's refusals, and one built alike with a caller's read
     * refusal, which answers {@link AnsweredRefusal}, read through {@code readValue} with the value function: the
     * entry points a format has, each named for what it answers.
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
                        p::isValid, v -> p.isWritable((LocalDate) v));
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
                        p::isValid, v -> p.isWritable((OffsetTime) v));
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
                        p::isValid, v -> p.isWritable((OffsetDateTime) v));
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
                        p::isValid, v -> p.isWritable((Duration) v));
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
                        p::isValid, v -> p.isWritable((Period) v));
            }
            default -> throw new IllegalStateException(c.format());
        };
    }

    private static DateFormat.Builder dateFormat(Case c) {
        return dateFormat(c.options());
    }

    private static DateFormat.Builder dateFormat(Map<String, Object> options) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        DateFormat.Builder b = DateFormat.builder();
        bounds(c, DateFormat.STANDARD::readLocalDate, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        return b;
    }

    private static TimeFormat.Builder timeFormat(Case c) {
        return timeFormat(c.options());
    }

    private static TimeFormat.Builder timeFormat(Map<String, Object> options) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        TimeFormat.Builder b = TimeFormat.builder();
        bounds(c, TimeFormat.STANDARD::readOffsetTime, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        return b.zReading(zReading(c));
    }

    private static DateTimeFormat.Builder dateTimeFormat(Case c) {
        return dateTimeFormat(c.options());
    }

    private static DateTimeFormat.Builder dateTimeFormat(Map<String, Object> options) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        DateTimeFormat.Builder b = DateTimeFormat.builder();
        bounds(c, DateTimeFormat.STANDARD::readOffsetDateTime, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        return b.zReading(zReading(c));
    }

    private static DurationFormat.Builder durationFormat(Case c) {
        return durationFormat(c.options());
    }

    private static DurationFormat.Builder durationFormat(Map<String, Object> options) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        DurationFormat.Builder b = DurationFormat.builder();
        bounds(c, DurationFormat.STANDARD::readDuration, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        length(c, "min_length", b::minLength);
        length(c, "max_length", b::maxLength);
        if (c.option("fraction_digits") != null) {
            b.fractionDigits(HubSuite.integer(c.option("fraction_digits")));
        }
        if (c.option("multiple_of") != null) {
            b.multipleOf(DurationFormat.STANDARD.readDuration((String) c.option("multiple_of")));
        }
        return b;
    }

    private static PeriodFormat.Builder periodFormat(Case c) {
        return periodFormat(c.options());
    }

    private static PeriodFormat.Builder periodFormat(Map<String, Object> options) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        PeriodFormat.Builder b = PeriodFormat.builder();
        bounds(c, PeriodFormat.STANDARD::readPeriod, b::min, b::exclusiveMin, b::max, b::exclusiveMax);
        length(c, "min_length", b::minLength);
        length(c, "max_length", b::maxLength);
        if (c.option("multiple_of") != null) {
            b.multipleOf(PeriodFormat.STANDARD.readPeriod((String) c.option("multiple_of")));
        }
        return b;
    }

    /** A write to a sink of a value, or of the fields a case states. */
    private interface Writes {
        void write(StringBuilder sink, Object value, Map<String, Object> fields);
    }

    /** What a format reads and writes beyond its value: the text as given, and the three writes. */
    private record Formatted(Both readString, Octets readStringOctets, Both tryReadString, Writes text, Writes fields,
            Writes host, Predicate<CharSequence> textWritable) {
    }

    private static Formatted formatted(Case c) {
        return switch (c.format()) {
            case "date" -> {
                DateFormat p = dateFormat(c).writeRefusal(HandedWrites.DATE).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> HandedWrites.writingText((String) v, () -> p.write(sink, (String) v)),
                        (sink, v, f) -> {
                            int year = field(f, "year");
                            int month = field(f, "month");
                            int day = field(f, "day");
                            HandedWrites.writingValue(s -> DateFormat.STANDARD.write(s, year, month, day),
                                    () -> p.write(sink, year, month, day));
                        },
                        (sink, v, f) -> HandedWrites.writingValue(s -> DateFormat.STANDARD.write(s, (LocalDate) v),
                                () -> p.write(sink, (LocalDate) v)), p::isWritable);
            }
            case "time" -> {
                TimeFormat p = timeFormat(c).writeRefusal(HandedWrites.TIME).build();
                TimeFormat spelt = TimeFormat.builder().zReading(p.zReading()).zeroOffset(p.zeroOffset()).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> HandedWrites.writingText((String) v, () -> p.write(sink, (String) v)),
                        (sink, v, f) -> {
                            List<Object> parts = List.of(field(f, "hour"), field(f, "minute"), field(f, "second"),
                                    field(f, "nanosecond"), field(f, "offset_minutes") * 60, f.get("unknown_offset"));
                            HandedWrites.writingValue(s -> spelt.write(s, (int) parts.get(0), (int) parts.get(1),
                                    (int) parts.get(2), (int) parts.get(3), (int) parts.get(4),
                                    (boolean) parts.get(5)), () -> p.write(sink, (int) parts.get(0),
                                    (int) parts.get(1), (int) parts.get(2), (int) parts.get(3), (int) parts.get(4),
                                    (boolean) parts.get(5)));
                        },
                        (sink, v, f) -> HandedWrites.writingValue(s -> spelt.write(s, (OffsetTime) v, zeroOffset(f)),
                                () -> p.write(sink, (OffsetTime) v, zeroOffset(f))), p::isWritable);
            }
            case "date-time" -> {
                DateTimeFormat p = dateTimeFormat(c).writeRefusal(HandedWrites.DATE_TIME).build();
                DateTimeFormat spelt = DateTimeFormat.builder().zReading(p.zReading()).zeroOffset(p.zeroOffset())
                        .build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> HandedWrites.writingText((String) v, () -> p.write(sink, (String) v)),
                        (sink, v, f) -> {
                            List<Object> parts = List.of(field(f, "year"), field(f, "month"), field(f, "day"),
                                    field(f, "hour"), field(f, "minute"), field(f, "second"), field(f, "nanosecond"),
                                    field(f, "offset_minutes") * 60, f.get("unknown_offset"));
                            HandedWrites.writingValue(s -> spelt.write(s, (int) parts.get(0), (int) parts.get(1),
                                    (int) parts.get(2), (int) parts.get(3), (int) parts.get(4), (int) parts.get(5),
                                    (int) parts.get(6), (int) parts.get(7), (boolean) parts.get(8)),
                                    () -> p.write(sink, (int) parts.get(0), (int) parts.get(1), (int) parts.get(2),
                                            (int) parts.get(3), (int) parts.get(4), (int) parts.get(5),
                                            (int) parts.get(6), (int) parts.get(7), (boolean) parts.get(8)));
                        },
                        (sink, v, f) -> HandedWrites.writingValue(
                                s -> spelt.write(s, (OffsetDateTime) v, zeroOffset(f)),
                                () -> p.write(sink, (OffsetDateTime) v, zeroOffset(f))), p::isWritable);
            }
            case "duration" -> {
                DurationFormat p = durationFormat(c).writeRefusal(HandedWrites.DURATION).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> HandedWrites.writingText((String) v, () -> p.write(sink, (String) v)),
                        (sink, v, f) -> {
                            Duration d = duration(f);
                            HandedWrites.writingValue(s -> DurationFormat.STANDARD.write(s, d.getSeconds(), d.getNano()),
                                    () -> p.write(sink, d.getSeconds(), d.getNano()));
                        },
                        (sink, v, f) -> HandedWrites.writingValue(s -> DurationFormat.STANDARD.write(s, (Duration) v),
                                () -> p.write(sink, (Duration) v)), p::isWritable);
            }
            case "period" -> {
                PeriodFormat p = periodFormat(c).writeRefusal(HandedWrites.PERIOD).build();
                yield new Formatted(new Both(t -> raising(() -> p.readString(t)),
                        (t, f, e) -> raising(() -> p.readString(t, f, e))),
                        (t, f, e) -> raising(() -> p.readString(t, f, e)),
                        new Both(p::tryReadString, p::tryReadString),
                        (sink, v, f) -> HandedWrites.writingText((String) v, () -> p.write(sink, (String) v)),
                        (sink, v, f) -> {
                            int months = Math.toIntExact(HubSuite.longValue(f.get("months")));
                            HandedWrites.writingValue(s -> PeriodFormat.STANDARD.write(s, months),
                                    () -> p.write(sink, months));
                        },
                        (sink, v, f) -> HandedWrites.writingValue(s -> PeriodFormat.STANDARD.write(s, (Period) v),
                                () -> p.write(sink, (Period) v)), p::isWritable);
            }
            default -> throw new IllegalStateException(c.format());
        };
    }

    /**
     * A read case through what a format has beyond its value: {@code readString} answers the text as given, or refuses
     * as the read does; and a write of the text, by the format and, where the case sets no option, by
     * {@code STANDARD}, appends it as given, or refuses as the read does, with the same reason and index, or the same
     * constraint and count, and appends nothing; and the check of that write answers as the read does.
     */
    private static void formatted(Case c, Formatted w, List<String> differences) {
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
            List<Map.Entry<String, Writes>> writes = new ArrayList<>();
            writes.add(Map.entry("format", w.text()));
            if (c.options() == null) {
                writes.add(Map.entry(standardName(c.format()), (sink, v, f) -> standardText(c.format(), sink, (String) v)));
            }
            for (Map.Entry<String, Writes> write : writes) {
                String name = write.getKey() + ".write(sink, text)";
                StringBuilder sink = new StringBuilder(BEFORE);
                Object wrote = raising(() -> {
                    write.getValue().write(sink, text, null);
                    return sink.toString();
                });
                if (wrote instanceof Refusal refusal) {
                    refused(name, refusal, c, 0, utf16, differences);
                    if (!sink.toString().equals(BEFORE)) {
                        differences.add(name + " refused and appended " + HubSuite.show(sink.toString()));
                    }
                } else if (!accepts) {
                    differences.add(name + " wrote, expected " + HubSuite.expected(c.refused()));
                } else if (!wrote.equals(BEFORE + text)) {
                    differences.add(HubSuite.differs(name, BEFORE + text, wrote));
                }
            }
            answered("format.isWritable(text)", w.textWritable().test(text), accepts, differences);
        } else {
            stringOfOctets(w, c, c.octets(), index -> index, differences);
        }
    }

    private static String standardName(String format) {
        return switch (format) {
            case "date" -> "DateFormat.STANDARD";
            case "time" -> "TimeFormat.STANDARD";
            case "date-time" -> "DateTimeFormat.STANDARD";
            case "duration" -> "DurationFormat.STANDARD";
            case "period" -> "PeriodFormat.STANDARD";
            default -> throw new IllegalStateException(format);
        };
    }

    private static void standardText(String format, StringBuilder sink, String text) {
        switch (format) {
            case "date" -> DateFormat.STANDARD.write(sink, text);
            case "time" -> TimeFormat.STANDARD.write(sink, text);
            case "date-time" -> DateTimeFormat.STANDARD.write(sink, text);
            case "duration" -> DurationFormat.STANDARD.write(sink, text);
            case "period" -> PeriodFormat.STANDARD.write(sink, text);
            default -> throw new IllegalStateException(format);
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

    /** The constraints on a text, whose case asks no write again: no value is judged. */
    private static final Set<String> TEXT_CONSTRAINTS = Set.of("min_length", "max_length");
    /** The options that name a constraint on the value, which a read again leaves out to have the value. */
    private static final Set<String> VALUE_CONSTRAINTS =
            Set.of("min", "exclusive_min", "max", "exclusive_max", "fraction_digits", "multiple_of");
    /** The greatest length of a span's text where a case sets none. */
    private static final int MAX_LENGTH = 64;

    private static Answer expected(Case c, String written, Refusal refused) {
        return HubWrites.expected(written, refused, WRITER_REASONS.get(c.format()),
                LIMITS.entrySet().stream().filter(e -> e.getValue().contains(c.format())).map(Map.Entry::getKey)
                        .collect(java.util.stream.Collectors.toSet()));
    }

    /**
     * An accepted case's value read, written through every write of every parser the case is asked of: each writes
     * {@code written}, but where the case is a spelling out of bounds, a {@code written} that a length of the case
     * breaks, set or by default. Then the write is refused for that length, with the code points of {@code written}
     * as its count, and the parser of the case's options with that length lifted ({@link HubWrites#lifted}) writes
     * {@code written}, but where {@code written} is longer than the ceiling, where the refused write alone is asked.
     * Each parser asked to write {@code written} reads it back as the value the case's read gave. A value read at an
     * offset past 18:00 is held at UTC, whose text is another, so its fields alone are written, and its host value is
     * held to the write rule: written, or refused {@code YEAR} where UTC moves it past the years the form spells, as
     * {@code choice-writing.date-time.6} asks.
     */
    private static void writtenAsRead(Case c, Formatted w, Object host, List<String> differences) {
        Map<String, Object> fields = fields(c.accepted());
        Object value = exact(fields) ? host : null;
        String broken = lengthBroken(c.format(), c.options(), c.written());
        Answer expected = broken == null ? Answer.written(c.written())
                : Answer.refused(HubWrites.Kind.CONSTRAINT, broken.toUpperCase(Locale.ROOT),
                        HubWrites.codePoints(c.written()));
        asks(c.format(), c.options(), true, new Judged(expected.bounded(c.options()), differences), fields, value);
        if (broken == null) {
            readBack(c, c.options(), true, host, differences);
        } else if (HubWrites.codePoints(c.written()) <= HubWrites.CEILING) {
            Map<String, Object> lifted = HubWrites.lifted(c.options(), broken);
            asks(c.format(), lifted, false, new Judged(Answer.written(c.written()), differences), fields, value);
            readBack(c, lifted, false, host, differences);
        }
        if (value == null) {
            boolean writable = standard(c.format()).writable().test(host);
            String written = verdict(() -> {
                w.host().write(new StringBuilder(), host, fields);
                return "";
            });
            if (writable != written.isEmpty()) {
                differences.add(HubSuite.differs("STANDARD.isWritable of the value read", written.isEmpty(), writable));
            }
            if (!written.isEmpty() && !(written.equals("unwritable YEAR") && pastEighteen(fields))) {
                differences.add(HubSuite.differs("a write of the value read", "written", written));
            }
        }
    }

    /**
     * An accepted case's {@code written} read back by the parsers that wrote it: the format of {@code options}, through
     * its value function, whose fields are the case's {@code accepted}, and as its {@code java.time} value, which is
     * {@code host}, the value of the case's read; and {@code STANDARD} where {@code plain} and no option is set.
     */
    private static void readBack(Case c, Map<String, Object> options, boolean plain, Object host,
            List<String> differences) {
        HubWrites.readBack();
        String written = c.written();
        List<Reads> readers = new ArrayList<>();
        readers.add(format(new Case(c.id(), c.format(), options, written, null, null, null, null, null)));
        if (plain && options == null) {
            readers.add(standard(c.format()));
        }
        for (Reads r : readers) {
            String name = r.name() + " reading back " + HubSuite.show(written);
            if (r.fields() != null) {
                Object read = r.fields().whole(written);
                if (!c.accepted().equals(read)) {
                    differences.add(HubSuite.differs(name + ", its fields,", c.accepted(), read));
                }
            }
            Object read = r.host().whole(written);
            if (!host.equals(read)) {
                differences.add(HubSuite.differs(name, host, read));
            }
        }
    }

    /**
     * A case refused for a constraint on the value: the text read again under the case's options, those that name a
     * constraint on the value left out, and the value written through every write of every parser made with them all.
     * Each is refused for the case's constraint, or, where the text the write would write breaks a length the case
     * sets, for that length, whose count is not compared: the case states no text written. Where no read gives the
     * value, no write is asked.
     */
    private static void writtenAgain(Case c, List<String> differences) {
        Map<String, Object> left = HubWrites.without(c.options(), VALUE_CONSTRAINTS);
        Case again = new Case(c.id(), c.format(), left, c.input(), c.octets(), null, null, null, null);
        Reads r;
        try {
            r = format(again);
        } catch (IllegalArgumentException e) {
            differences.add("a read again, its value constraints left out, could not be built: " + e.getMessage());
            return;
        }
        Object read = c.input() != null ? r.fields().whole(c.input())
                : r.fieldsOctets().at(c.octets(), 0, c.octets().length);
        if (read instanceof Refusal refusal) {
            HubWrites.unread(refusal);
            return;
        }
        Map<String, Object> fields = fields(read);
        Object host = c.input() != null ? r.host().whole(c.input())
                : r.hostOctets().at(c.octets(), 0, c.octets().length);
        String spelt = spelling(c.format(), fields, zReading(c));
        String set = lengthSet(c.options(), spelt);
        Answer expected = set != null ? Answer.refused(HubWrites.Kind.CONSTRAINT, set.toUpperCase(Locale.ROOT), null)
                : expected(c, null, c.refused());
        asks(c.format(), c.options(), true, Judged.again(expected.bounded(c.options()), differences), fields,
                exact(fields) ? host : null);
    }

    /**
     * A case of a {@code value}: the value its fields make written through every write of every parser the case is
     * asked of, each writing {@code written} or refusing as {@code refused} states, of the kind the contract gives it.
     */
    private static List<String> written(Case c) {
        Map<String, Object> f = fields(c.value());
        List<String> differences = new ArrayList<>();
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
        Judged judged = new Judged(expected(c, c.written(), c.refused()).bounded(c.options()), differences);
        asks(c.format(), c.options(), true, judged, f, value);
        return differences;
    }

    /**
     * The length that {@code text}, a span's, breaks under {@code options}, set or by default, as the case names it, or
     * null.
     */
    private static String lengthBroken(String format, Map<String, Object> options, String text) {
        if (!(format.equals("duration") || format.equals("period"))) {
            return null;
        }
        long length = HubWrites.codePoints(text);
        Object min = options == null ? null : options.get("min_length");
        Object max = options == null ? null : options.get("max_length");
        if (min != null && length < HubSuite.integer(min)) {
            return "min_length";
        }
        return length > (max != null ? HubSuite.integer(max) : MAX_LENGTH) ? "max_length" : null;
    }

    /** The length that {@code text} breaks of those {@code options} set, as the case names it, or null. */
    private static String lengthSet(Map<String, Object> options, String text) {
        long length = HubWrites.codePoints(text);
        Object min = options == null ? null : options.get("min_length");
        Object max = options == null ? null : options.get("max_length");
        return min != null && length < HubSuite.integer(min) ? "min_length"
                : max != null && length > HubSuite.integer(max) ? "max_length" : null;
    }

    /** The text a write of {@code fields} spells under {@code zReading}, by a format of no bound. */
    private static String spelling(String format, Map<String, Object> f, ZReading zReading) {
        StringBuilder sink = new StringBuilder();
        switch (format) {
            case "date" -> DateFormat.STANDARD.write(sink, field(f, "year"), field(f, "month"), field(f, "day"));
            case "time" -> Written.times(zReading).write(sink, field(f, "hour"), field(f, "minute"),
                    field(f, "second"), field(f, "nanosecond"), field(f, "offset_minutes") * 60,
                    (Boolean) f.get("unknown_offset"));
            case "date-time" -> Written.dateTimes(zReading).write(sink, field(f, "year"), field(f, "month"),
                    field(f, "day"), field(f, "hour"), field(f, "minute"), field(f, "second"), field(f, "nanosecond"),
                    field(f, "offset_minutes") * 60, (Boolean) f.get("unknown_offset"));
            case "duration" -> {
                Duration d = duration(f);
                SPANS.write(sink, d.getSeconds(), d.getNano());
            }
            case "period" -> PERIODS.write(sink, field(f, "months"));
            default -> throw new IllegalStateException(format);
        }
        return sink.toString();
    }

    private static final DurationFormat SPANS = DurationFormat.builder().maxLength(512).build();
    private static final PeriodFormat PERIODS = PeriodFormat.builder().maxLength(512).build();

    /**
     * Every write of each parser a case is asked of, given {@code fields} and {@code value}, its host value, which is
     * null where it is not asked. The parsers are the one made with {@code options}, through the library's refusal,
     * which must be handed the text the write would have appended, and through a caller's, which answers what it is
     * handed; and, where {@code plain} and no option is set, {@code STANDARD}. A time's and a date-time's parser is
     * given the value's {@code unknown_offset} as its {@code zeroOffset}, the caller's word for a zero offset.
     */
    private static void asks(String format, Map<String, Object> options, boolean plain, Judged j,
            Map<String, Object> f, Object value) {
        boolean standard = plain && options == null;
        asking(format, standard, j, options, f, value);
        j.require(required(format, standard, f, value));
    }

    /**
     * The entry points {@link #asks} must ask of a value, named apart from the asking, so that a runner which leaves one
     * out fails: of each parser, each write of the host value where one is given, of the parts, into a {@code byte[]},
     * and the check of each.
     */
    private static List<String> required(String format, boolean standard, Map<String, Object> f, Object value) {
        List<String> parsers = new ArrayList<>(List.of("format", "format of a caller's refusal"));
        if (standard) {
            parsers.add(standardName(format));
        }
        List<String> entries = switch (format) {
            case "date" -> value != null ? List.of(".write(sink, LocalDate)", ".isWritable(LocalDate)",
                    ".write(sink, year, month, day)", ".write(byte[], offset, year, month, day)",
                    ".isWritable(year, month, day)") : List.of(".write(sink, year, month, day)",
                    ".write(byte[], offset, year, month, day)", ".isWritable(year, month, day)");
            case "time" -> value != null ? List.of(".write(sink, OffsetTime, ZeroOffset)", ".isWritable(OffsetTime)",
                    ".write(sink, parts)", ".write(byte[], offset, parts)", ".isWritable(parts)")
                    : List.of(".write(sink, parts)", ".write(byte[], offset, parts)", ".isWritable(parts)");
            case "date-time" -> value != null ? List.of(".write(sink, OffsetDateTime, ZeroOffset)",
                    ".isWritable(OffsetDateTime)", ".write(sink, parts)", ".write(byte[], offset, parts)",
                    ".isWritable(parts)") : List.of(".write(sink, parts)", ".write(byte[], offset, parts)",
                    ".isWritable(parts)");
            case "duration" -> value != null ? List.of(".write(sink, Duration)", ".isWritable(Duration)",
                    ".write(sink, seconds, nano)", ".write(byte[], offset, seconds, nano)",
                    ".isWritable(seconds, nano)") : List.of(".write(sink, seconds, nano)",
                    ".write(byte[], offset, seconds, nano)", ".isWritable(seconds, nano)");
            case "period" -> {
                long months = HubSuite.longValue(f.get("months"));
                List<String> each = new ArrayList<>();
                if (value != null) {
                    each.addAll(List.of(".write(sink, Period)", ".isWritable(Period)"));
                }
                if (months == (int) months) {
                    each.addAll(List.of(".write(sink, int)", ".write(byte[], offset, int)", ".isWritable(int)"));
                }
                yield each;
            }
            default -> throw new IllegalStateException(format);
        };
        List<String> names = new ArrayList<>();
        for (String parser : parsers) {
            for (String entry : entries) {
                names.add(parser + entry);
            }
        }
        return names;
    }

    private static void asking(String format, boolean standard, Judged j, Map<String, Object> options,
            Map<String, Object> f, Object value) {
        switch (format) {
            case "date" -> {
                int year = field(f, "year");
                int month = field(f, "month");
                int day = field(f, "day");
                for (Object[] p : parsers(standard, dateFormat(options).writeRefusal(HandedWrites.DATE).build(),
                        dateFormat(options).writeRefusal(HubWrites.Answering.DATE).build(), DateFormat.STANDARD)) {
                    DateFormat d = (DateFormat) p[1];
                    Spelt spelt = spelt(p, s -> DateFormat.STANDARD.write(s, year, month, day));
                    String n = (String) p[0];
                    if (value != null) {
                        j.write(n + ".write(sink, LocalDate)", s -> spelt.run(() -> d.write(s, (LocalDate) value)));
                        j.check(n + ".isWritable(LocalDate)", d.isWritable((LocalDate) value));
                    }
                    j.write(n + ".write(sink, year, month, day)", s -> spelt.run(() -> d.write(s, year, month, day)));
                    j.octets(n + ".write(byte[], offset, year, month, day)",
                            o -> spelt.answer(() -> d.write(o, HubWrites.AT, year, month, day)));
                    j.check(n + ".isWritable(year, month, day)", d.isWritable(year, month, day));
                }
            }
            case "time" -> {
                int hour = field(f, "hour");
                int minute = field(f, "minute");
                int second = field(f, "second");
                int nano = field(f, "nanosecond");
                int offset = field(f, "offset_minutes") * 60;
                boolean unknown = (Boolean) f.get("unknown_offset");
                ZeroOffset zero = zeroOffset(f);
                for (Object[] p : parsers(standard,
                        timeFormat(options).zeroOffset(zero).writeRefusal(HandedWrites.TIME).build(),
                        timeFormat(options).zeroOffset(zero).writeRefusal(HubWrites.Answering.TIME).build(),
                        TimeFormat.STANDARD)) {
                    TimeFormat t = (TimeFormat) p[1];
                    TimeFormat spelling = TimeFormat.builder().zReading(t.zReading()).zeroOffset(zero).build();
                    Spelt spelt = spelt(p, s -> spelling.write(s, hour, minute, second, nano, offset, unknown));
                    String n = (String) p[0];
                    // The format's own zero offset is the caller's word only where it is the value's, or not asked.
                    boolean own = t.zeroOffset() == zero || offset != 0;
                    if (value != null) {
                        OffsetTime time = (OffsetTime) value;
                        j.write(n + ".write(sink, OffsetTime, ZeroOffset)",
                                s -> spelt.run(() -> t.write(s, time, zero)));
                        if (own) {
                            j.write(n + ".write(sink, OffsetTime)", s -> spelt.run(() -> t.write(s, time)));
                        }
                        j.check(n + ".isWritable(OffsetTime)", t.isWritable(time));
                        if (offset == 0 && own) {
                            j.write(n + ".write(sink, LocalTime)",
                                    s -> spelt.run(() -> t.write(s, time.toLocalTime())));
                            j.check(n + ".isWritable(LocalTime)", t.isWritable(time.toLocalTime()));
                        }
                    }
                    j.write(n + ".write(sink, parts)",
                            s -> spelt.run(() -> t.write(s, hour, minute, second, nano, offset, unknown)));
                    j.octets(n + ".write(byte[], offset, parts)", o -> spelt.answer(
                            () -> t.write(o, HubWrites.AT, hour, minute, second, nano, offset, unknown)));
                    j.check(n + ".isWritable(parts)", t.isWritable(hour, minute, second, nano, offset, unknown));
                }
            }
            case "date-time" -> {
                int year = field(f, "year");
                int month = field(f, "month");
                int day = field(f, "day");
                int hour = field(f, "hour");
                int minute = field(f, "minute");
                int second = field(f, "second");
                int nano = field(f, "nanosecond");
                int offset = field(f, "offset_minutes") * 60;
                boolean unknown = (Boolean) f.get("unknown_offset");
                ZeroOffset zero = zeroOffset(f);
                for (Object[] p : parsers(standard,
                        dateTimeFormat(options).zeroOffset(zero).writeRefusal(HandedWrites.DATE_TIME).build(),
                        dateTimeFormat(options).zeroOffset(zero).writeRefusal(HubWrites.Answering.DATE_TIME).build(),
                        DateTimeFormat.STANDARD)) {
                    DateTimeFormat t = (DateTimeFormat) p[1];
                    DateTimeFormat spelling = DateTimeFormat.builder().zReading(t.zReading()).zeroOffset(zero).build();
                    Spelt spelt = spelt(p, s -> spelling.write(s, year, month, day, hour, minute, second, nano, offset,
                            unknown));
                    String n = (String) p[0];
                    boolean own = t.zeroOffset() == zero || offset != 0;
                    if (value != null) {
                        OffsetDateTime dateTime = (OffsetDateTime) value;
                        j.write(n + ".write(sink, OffsetDateTime, ZeroOffset)",
                                s -> spelt.run(() -> t.write(s, dateTime, zero)));
                        if (own) {
                            j.write(n + ".write(sink, OffsetDateTime)", s -> spelt.run(() -> t.write(s, dateTime)));
                        }
                        j.check(n + ".isWritable(OffsetDateTime)", t.isWritable(dateTime));
                        if (offset == 0 && own) {
                            j.write(n + ".write(sink, Instant)", s -> spelt.run(() -> t.write(s, dateTime.toInstant())));
                            j.check(n + ".isWritable(Instant)", t.isWritable(dateTime.toInstant()));
                        }
                    }
                    j.write(n + ".write(sink, parts)", s -> spelt.run(
                            () -> t.write(s, year, month, day, hour, minute, second, nano, offset, unknown)));
                    j.octets(n + ".write(byte[], offset, parts)", o -> spelt.answer(() -> t.write(o, HubWrites.AT,
                            year, month, day, hour, minute, second, nano, offset, unknown)));
                    j.check(n + ".isWritable(parts)",
                            t.isWritable(year, month, day, hour, minute, second, nano, offset, unknown));
                }
            }
            case "duration" -> {
                Duration d = duration(f);
                BigInteger nanoseconds = new BigInteger((String) f.get("nanoseconds"));
                boolean fits = nanoseconds.bitLength() < 64;
                for (Object[] p : parsers(standard, durationFormat(options).writeRefusal(HandedWrites.DURATION).build(),
                        durationFormat(options).writeRefusal(HubWrites.Answering.DURATION).build(),
                        DurationFormat.STANDARD)) {
                    DurationFormat t = (DurationFormat) p[1];
                    Spelt spelt = spelt(p, s -> DurationFormat.STANDARD.write(s, d));
                    String n = (String) p[0];
                    if (value != null) {
                        j.write(n + ".write(sink, Duration)", s -> spelt.run(() -> t.write(s, (Duration) value)));
                        j.check(n + ".isWritable(Duration)", t.isWritable((Duration) value));
                    }
                    if (fits) {
                        long nanos = nanoseconds.longValueExact();
                        j.write(n + ".write(sink, long)", s -> spelt.run(() -> t.write(s, nanos)));
                        j.check(n + ".isWritable(long)", t.isWritable(nanos));
                    }
                    j.write(n + ".write(sink, seconds, nano)",
                            s -> spelt.run(() -> t.write(s, d.getSeconds(), d.getNano())));
                    j.octets(n + ".write(byte[], offset, seconds, nano)",
                            o -> spelt.answer(() -> t.write(o, HubWrites.AT, d.getSeconds(), d.getNano())));
                    j.check(n + ".isWritable(seconds, nano)", t.isWritable(d.getSeconds(), d.getNano()));
                }
            }
            case "period" -> {
                long months = HubSuite.longValue(f.get("months"));
                boolean fits = months == (int) months;
                Period period = Period.of(Math.toIntExact(months / 12), (int) (months % 12), 0);
                for (Object[] p : parsers(standard, periodFormat(options).writeRefusal(HandedWrites.PERIOD).build(),
                        periodFormat(options).writeRefusal(HubWrites.Answering.PERIOD).build(),
                        PeriodFormat.STANDARD)) {
                    PeriodFormat t = (PeriodFormat) p[1];
                    Spelt spelt = spelt(p, s -> PeriodFormat.STANDARD.write(s, period));
                    String n = (String) p[0];
                    if (value != null) {
                        j.write(n + ".write(sink, Period)", s -> spelt.run(() -> t.write(s, (Period) value)));
                        j.check(n + ".isWritable(Period)", t.isWritable((Period) value));
                    }
                    if (fits) {
                        int m = (int) months;
                        j.write(n + ".write(sink, int)", s -> spelt.run(() -> t.write(s, m)));
                        j.octets(n + ".write(byte[], offset, int)", o -> spelt.answer(() -> t.write(o, HubWrites.AT, m)));
                        j.check(n + ".isWritable(int)", t.isWritable(m));
                    }
                }
            }
            default -> throw new IllegalStateException(format);
        }
    }

    /**
     * The parsers a case is asked of, each its name, the format, and whether its refusal is {@link HandedWrites}': the
     * format made with the library's refusal and with a caller's, and {@code STANDARD} where {@code standard}.
     */
    private static List<Object[]> parsers(boolean standard, Object handed, Object answering, Object plain) {
        List<Object[]> parsers = new ArrayList<>();
        parsers.add(new Object[] {"format", handed, true});
        parsers.add(new Object[] {"format of a caller's refusal", answering, false});
        if (standard) {
            parsers.add(new Object[] {plain.getClass().getSimpleName() + ".STANDARD", plain, false});
        }
        return parsers;
    }

    /**
     * A write run under {@link HandedWrites#writingValue} where the parser's refusal is {@link HandedWrites}', so that
     * its refusal is seen to be handed the text the write would have appended, and as itself where it is not.
     */
    private record Spelt(Consumer<StringBuilder> spelling, boolean handed) {
        void run(Runnable write) {
            if (handed) {
                HandedWrites.writingValue(spelling, write);
            } else {
                write.run();
            }
        }

        int answer(IntSupplier write) {
            int[] end = new int[1];
            run(() -> end[0] = write.getAsInt());
            return end[0];
        }
    }

    private static Spelt spelt(Object[] parser, Consumer<StringBuilder> spelling) {
        return new Spelt(spelling, (Boolean) parser[2]);
    }

    private static AnsweredRefusal answered(Refusal refusal) {
        return new AnsweredRefusal(refusal);
    }

    private static final DateFormat.ReadRefusal DATE_ANSWER = new DateFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DateFormat format,
                DateConstraintException.Constraint constraint, LocalDate bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }
    };
    private static final TimeFormat.ReadRefusal TIME_ANSWER = new TimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, TimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, TimeFormat format,
                TimeConstraintException.Constraint constraint, OffsetTime bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, TimeFormat format, long bound) {
            return answered(HubVectorsTest.figure(TimeConstraintException.Constraint.FRACTION_DIGITS, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, TimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final DateTimeFormat.ReadRefusal DATE_TIME_ANSWER = new DateTimeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DateTimeFormat format,
                long bound) {
            return answered(HubVectorsTest.figure(DateTimeConstraintException.Constraint.FRACTION_DIGITS, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DateTimeFormat format,
                DateTimeLimitException.Limit limit, long bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final DurationFormat.ReadRefusal DURATION_ANSWER = new DurationFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DurationFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, long count, long bound) {
            return answered(HubVectorsTest.length(constraint, count, bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DurationFormat format,
                DurationConstraintException.Constraint constraint, Duration bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException fractionDigits(CharSequence text, int from, int to, DurationFormat format,
                long bound) {
            return answered(HubVectorsTest.figure(DurationConstraintException.Constraint.FRACTION_DIGITS, bound));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DurationFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };
    private static final PeriodFormat.ReadRefusal PERIOD_ANSWER = new PeriodFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, PeriodFormat format,
                SpanSyntaxException.Reason reason, int index) {
            return answered(HubVectorsTest.syntax(reason, index));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, long count, long bound) {
            return answered(HubVectorsTest.length(constraint, count, bound));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, PeriodFormat format,
                PeriodConstraintException.Constraint constraint, Period bound) {
            return answered(HubVectorsTest.constraint(constraint));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, PeriodFormat format,
                SpanLimitException.Limit limit, long bound, int index) {
            return answered(HubVectorsTest.limit(limit, bound, index));
        }
    };

    /** The reads of a format's {@code STANDARD}, the format of no option, which takes no caller's function. */
    private static Reads standard(String format) {
        return switch (format) {
            case "date" -> new Reads("DateFormat.STANDARD", null, null, null,
                    new Both(t -> raising(() -> DateFormat.STANDARD.readLocalDate(t)),
                            (t, f, e) -> raising(() -> DateFormat.STANDARD.readLocalDate(t, f, e))),
                    (t, f, e) -> raising(() -> DateFormat.STANDARD.readLocalDate(t, f, e)),
                    new Both(DateFormat.STANDARD::tryReadLocalDate, DateFormat.STANDARD::tryReadLocalDate),
                    new BothTest(DateFormat.STANDARD::isValid, DateFormat.STANDARD::isValid),
                    DateFormat.STANDARD::isValid, v -> DateFormat.STANDARD.isWritable((LocalDate) v));
            case "time" -> new Reads("TimeFormat.STANDARD", null, null, null,
                    new Both(t -> raising(() -> TimeFormat.STANDARD.readOffsetTime(t)),
                            (t, f, e) -> raising(() -> TimeFormat.STANDARD.readOffsetTime(t, f, e))),
                    (t, f, e) -> raising(() -> TimeFormat.STANDARD.readOffsetTime(t, f, e)),
                    new Both(TimeFormat.STANDARD::tryReadOffsetTime, TimeFormat.STANDARD::tryReadOffsetTime),
                    new BothTest(TimeFormat.STANDARD::isValid, TimeFormat.STANDARD::isValid),
                    TimeFormat.STANDARD::isValid, v -> TimeFormat.STANDARD.isWritable((OffsetTime) v));
            case "date-time" -> new Reads("DateTimeFormat.STANDARD", null, null, null,
                    new Both(t -> raising(() -> DateTimeFormat.STANDARD.readOffsetDateTime(t)),
                            (t, f, e) -> raising(() -> DateTimeFormat.STANDARD.readOffsetDateTime(t, f, e))),
                    (t, f, e) -> raising(() -> DateTimeFormat.STANDARD.readOffsetDateTime(t, f, e)),
                    new Both(DateTimeFormat.STANDARD::tryReadOffsetDateTime,
                            DateTimeFormat.STANDARD::tryReadOffsetDateTime),
                    new BothTest(DateTimeFormat.STANDARD::isValid, DateTimeFormat.STANDARD::isValid),
                    DateTimeFormat.STANDARD::isValid, v -> DateTimeFormat.STANDARD.isWritable((OffsetDateTime) v));
            case "duration" -> new Reads("DurationFormat.STANDARD", null, null, null,
                    new Both(t -> raising(() -> DurationFormat.STANDARD.readDuration(t)),
                            (t, f, e) -> raising(() -> DurationFormat.STANDARD.readDuration(t, f, e))),
                    (t, f, e) -> raising(() -> DurationFormat.STANDARD.readDuration(t, f, e)),
                    new Both(DurationFormat.STANDARD::tryReadDuration, DurationFormat.STANDARD::tryReadDuration),
                    new BothTest(DurationFormat.STANDARD::isValid, DurationFormat.STANDARD::isValid),
                    DurationFormat.STANDARD::isValid, v -> DurationFormat.STANDARD.isWritable((Duration) v));
            case "period" -> new Reads("PeriodFormat.STANDARD", null, null, null,
                    new Both(t -> raising(() -> PeriodFormat.STANDARD.readPeriod(t)),
                            (t, f, e) -> raising(() -> PeriodFormat.STANDARD.readPeriod(t, f, e))),
                    (t, f, e) -> raising(() -> PeriodFormat.STANDARD.readPeriod(t, f, e)),
                    new Both(PeriodFormat.STANDARD::tryReadPeriod, PeriodFormat.STANDARD::tryReadPeriod),
                    new BothTest(PeriodFormat.STANDARD::isValid, PeriodFormat.STANDARD::isValid),
                    PeriodFormat.STANDARD::isValid, v -> PeriodFormat.STANDARD.isWritable((Period) v));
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

    /** Whether the fields read hold an offset past ±18:00, which the JDK's offsets do not reach. */
    private static boolean pastEighteen(Map<String, Object> fields) {
        Object minutes = fields.get("offset_minutes");
        return minutes != null && Math.abs(HubSuite.integer(minutes)) > 18 * 60;
    }

    /**
     * What a write answers of a value: empty where it is written, the constraint it breaks, or
     * the reason of the library's refusal of a value the form cannot spell.
     */
    private static String verdict(Supplier<String> answer) {
        try {
            return answer.get();
        } catch (DateTimeTextException e) {
            return "unwritable " + e.reason();
        } catch (SpanTextException e) {
            return "unwritable " + e.reason();
        } catch (DateConstraintException e) {
            return e.constraint().name();
        } catch (TimeConstraintException e) {
            return e.constraint().name();
        } catch (DateTimeConstraintException e) {
            return e.constraint().name();
        } catch (DurationConstraintException e) {
            return e.constraint().name();
        } catch (PeriodConstraintException e) {
            return e.constraint().name();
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
            return e.bound() < 0 ? constraint(e.constraint()) : figure(e.constraint(), e.bound());
        } catch (DateTimeConstraintException e) {
            return e.bound() < 0 ? constraint(e.constraint()) : figure(e.constraint(), e.bound());
        } catch (DurationConstraintException e) {
            return e.count() >= 0 ? length(e.constraint(), e.count(), e.bound())
                    : e.bound() < 0 ? constraint(e.constraint()) : figure(e.constraint(), e.bound());
        } catch (PeriodConstraintException e) {
            return e.count() < 0 ? constraint(e.constraint()) : length(e.constraint(), e.count(), e.bound());
        }
    }

    private static Refusal constraint(Enum<?> constraint) {
        return new Refusal(null, null, name(constraint), false);
    }

    /** A refusal for a constraint whose option is a whole number but no length, {@code fractionDigits}, and its figure. */
    private static Refusal figure(Enum<?> constraint, long bound) {
        return new Refusal(null, null, name(constraint), false, null, bound);
    }

    /** A refusal for a length, with the count of the text it was held to and the figure it was held to. */
    private static Refusal length(Enum<?> constraint, long count, long bound) {
        return new Refusal(null, null, name(constraint), false, count, bound);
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
}
