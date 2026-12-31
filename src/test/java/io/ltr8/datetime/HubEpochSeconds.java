package io.ltr8.datetime;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Format;
import io.ltr8.vectors.HubSuite.Refusal;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * The hub's cases of {@code epoch-seconds}, as its README, A count of seconds, states the reader. Each read is asked
 * for each of its three answers, the {@code Instant}, the {@code long} and the text, through the format the case's
 * options build, its {@code readValue} of a caller's value function under a caller's refusal, and, where the case sets
 * no option, the format's {@code STANDARD}; whole and over a range of a {@code String}, a {@code StringBuilder}, a
 * {@code CharBuffer} and a {@code byte[]}. A refused case is refused alike by each. Each kind of question a case's
 * answer calls for is counted, and a case that leaves one unasked fails, so that a reader which asks nothing never
 * passes.
 */
final class HubEpochSeconds {

    /** Before a range, a digit and a character beyond U+FFFF; after it, digits. */
    private static final String BEFORE = "5\uD83D\uDE00";
    private static final String AFTER = "00";
    private static final long WIDEST = 999_999_999_999_999L;
    private static final int MAX_LENGTH = 64;
    private static final long LEAST = -62_167_219_200L;
    private static final long GREATEST = 253_402_300_799L;
    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max");
    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");

    private HubEpochSeconds() {
    }

    /**
     * The format as the suite's README lists it: its options, its one reason of a read, and the constraints held by
     * default. Its writer's reason, {@code FRACTION}, is given it with every format's.
     */
    static Format format() {
        Set<String> constraints = new HashSet<>(BOUNDS);
        constraints.addAll(LENGTHS);
        Set<String> options = new HashSet<>(constraints);
        options.add("allow_leading_zeros");
        options.add("max_digits");
        return new Format(options, Map.of("DIGIT", true), constraints, Set.of("min", "max", "max_length"));
    }

    /**
     * The hub's own capabilities: {@code epoch_seconds}, which every case of the format marks, and {@code max_digits},
     * which a case of it whose options hold {@code max_digits} marks too. The port lacks neither.
     */
    static List<String> marks(Case c) {
        if (!c.format().equals("epoch-seconds")) {
            return List.of();
        }
        return c.option("max_digits") != null ? List.of("epoch_seconds", "max_digits") : List.of("epoch_seconds");
    }

    /** What one case asked, and what differed. */
    static final class Questions {
        final Set<String> asked = new LinkedHashSet<>();
        final List<String> differences = new ArrayList<>();
        int count;

        void ask(String kind) {
            asked.add(kind);
            count++;
        }

        List<String> end(Set<String> required) {
            Set<String> unasked = new LinkedHashSet<>(required);
            unasked.removeAll(asked);
            if (!unasked.isEmpty()) {
                differences.add("fault of the reader: it asked no question of " + unasked + " (" + count + " asked)");
            }
            return differences;
        }
    }

    static List<String> judge(Case c) {
        Questions q = new Questions();
        if (c.value() != null) {
            written(c, q);
            boolean whole = HubSuite.integer(fields(c.value()).get("nanosecond")) == 0;
            return q.end(whole ? Set.of("writable", "written of the instant", "written of the count")
                    : Set.of("writable", "written of the instant"));
        }
        EpochSecondsFormat f;
        EpochSecondsFormat fr;
        try {
            f = formatBuilder(c, true).build();
            fr = formatBuilder(c, true).readRefusal(CALLER_READ).build();
        } catch (IllegalArgumentException e) {
            q.ask("options");
            if (c.refused() == null || !c.refused().options()) {
                q.differences.add("building the format was refused: " + e.getMessage());
            }
            return q.end(Set.of("options"));
        }
        q.ask("options");
        if (c.refused() != null && c.refused().options()) {
            q.differences.add("the format was built, and the case refuses its options");
            return q.end(Set.of("options"));
        }
        Long seconds = null;
        String text = null;
        Instant instant = null;
        if (c.accepted() != null) {
            Map<String, Object> accepted = fields(c.accepted());
            seconds = HubSuite.longValue(accepted.get("seconds"));
            text = (String) accepted.get("text");
            instant = Instant.ofEpochSecond(seconds);
        }
        Expected e = new Expected(c, instant, seconds, text);
        reads(c, q, e, "format", new Formatted(f), new Caller() {
            public Object read(CharSequence t, int from, int to, boolean whole) {
                return raising(() -> whole ? fr.readValue(t, SECONDS) : fr.readValue(t, from, to, SECONDS));
            }

            public Object read(byte[] t, int from, int to) {
                return raising(() -> fr.readValue(t, from, to, SECONDS));
            }

            public Optional<?> tryRead(CharSequence t, int from, int to, boolean whole) {
                return whole ? fr.tryReadValue(t, SECONDS) : fr.tryReadValue(t, from, to, SECONDS);
            }
        });
        if (c.options() == null) {
            reads(c, q, e, "EpochSecondsFormat.STANDARD", STANDARD, null);
        }
        strings(c, q, f);
        triesOfOctets(c, q, c.options() == null ? List.of(f, EpochSecondsFormat.STANDARD) : List.of(f));
        if (c.accepted() != null) {
            accepted(c, q, seconds);
            formatWrites(c, q, seconds);
        } else if (c.refused().constraint() != null && BOUNDS.contains(c.refused().constraint())) {
            judged(c, q);
        }
        Set<String> required = new HashSet<>(Set.of("options", "instant", "long", "text", "valid", "caller",
                "string"));
        if (c.accepted() != null) {
            required.addAll(Set.of("writable", "written of the count", "written of the instant"));
            if (HubWrites.codePoints(c.written()) <= HubWrites.CEILING) {
                required.add("read back");
            }
            if (fields(c.accepted()).containsKey("date_time")) {
                required.add("date_time");
            }
        }
        return q.end(required);
    }

    /** The format of the case's options; {@code bounds} false leaves its bounds out, for the widest in their place. */
    private static EpochSecondsFormat.Builder formatBuilder(Case c, boolean bounds) {
        return formatBuilder(c.options(), bounds);
    }

    private static EpochSecondsFormat.Builder formatBuilder(Map<String, Object> options, boolean bounds) {
        Case c = new Case("", "", options, null, null, null, null, null, null);
        EpochSecondsFormat.Builder b = EpochSecondsFormat.builder().writeRefusal(HandedWrites.EPOCH_SECONDS);
        if (c.option("allow_leading_zeros") != null) {
            b.allowLeadingZeros((Boolean) c.option("allow_leading_zeros"));
        }
        if (c.option("min_length") != null) {
            b.minLength(HubSuite.integer(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            b.maxLength(HubSuite.integer(c.option("max_length")));
        }
        if (c.option("max_digits") != null) {
            b.maxDigits(HubSuite.integer(c.option("max_digits")));
        }
        if (!bounds) {
            return b.min(-WIDEST).max(WIDEST);
        }
        if (c.option("min") != null) {
            b.min(HubSuite.longValue(c.option("min")));
        }
        if (c.option("exclusive_min") != null) {
            b.exclusiveMin(HubSuite.longValue(c.option("exclusive_min")));
        }
        if (c.option("max") != null) {
            b.max(HubSuite.longValue(c.option("max")));
        }
        if (c.option("exclusive_max") != null) {
            b.exclusiveMax(HubSuite.longValue(c.option("exclusive_max")));
        }
        return b;
    }

    private record Expected(Case c, Instant instant, Long seconds, String text) {
    }

    /**
     * Each {@code tryRead…} of octets of each format against its read of octets and its {@code tryRead…} of the text,
     * over the case's octets, or its text's as UTF-8, in a range of a larger array.
     */
    private static void triesOfOctets(Case c, Questions q, List<EpochSecondsFormat> formats) {
        byte[] octets = c.octets();
        if (octets == null) {
            if (!StandardCharsets.UTF_8.newEncoder().canEncode(c.input())) {
                return;
            }
            octets = c.input().getBytes(StandardCharsets.UTF_8);
        }
        byte[] buffer = new byte[octets.length + 5];
        Arrays.fill(buffer, (byte) '0');
        System.arraycopy(octets, 0, buffer, 3, octets.length);
        buffer[0] = 'x';
        buffer[1] = 'y';
        buffer[2] = 'z';
        for (EpochSecondsFormat format : formats) {
            q.differences.addAll(OctetTries.differences(format, buffer, 3, 3 + octets.length));
        }
    }

    /** The reads of a format or of {@code STANDARD}, each answering its value or, by {@link #raising}, a refusal. */
    private interface Reads {
        Object instant(CharSequence text, int from, int to, boolean whole);

        Object seconds(CharSequence text, int from, int to, boolean whole);

        Object text(CharSequence text, int from, int to, boolean whole);

        Object instant(byte[] text, int from, int to);

        Object seconds(byte[] text, int from, int to);

        Object text(byte[] text, int from, int to);

        Optional<Instant> tryInstant(CharSequence text, int from, int to, boolean whole);

        OptionalLong trySeconds(CharSequence text, int from, int to, boolean whole);

        Optional<String> tryText(CharSequence text, int from, int to, boolean whole);

        boolean isValid(CharSequence text, int from, int to, boolean whole);

        boolean isValid(byte[] text, int from, int to);
    }

    /**
     * The format that writes every count a bound may be, of any length a count's text has: the count's text, which
     * the suite's {@code text} states, is what it writes. A format writes only what its own read would read, so that
     * one of the case's lengths may refuse that text; {@link #formatWrites} judges that.
     */
    private static final EpochSecondsFormat WRITER = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST)
            .writeRefusal(HandedWrites.EPOCH_SECONDS).build();

    /**
     * A format's reads, the text of a count answered as {@link #WRITER} writes the count read: {@code readString}
     * answers the text as given, which {@link #strings} judges.
     */
    private record Formatted(EpochSecondsFormat f) implements Reads {
        public Object instant(CharSequence t, int from, int to, boolean w) {
            return raising(() -> w ? f.readInstant(t) : f.readInstant(t, from, to));
        }

        public Object seconds(CharSequence t, int from, int to, boolean w) {
            return raising(() -> w ? f.readLong(t) : f.readLong(t, from, to));
        }

        public Object text(CharSequence t, int from, int to, boolean w) {
            return raising(() -> written(WRITER, w ? f.readLong(t) : f.readLong(t, from, to)));
        }

        public Object instant(byte[] t, int from, int to) {
            return raising(() -> f.readInstant(t, from, to));
        }

        public Object seconds(byte[] t, int from, int to) {
            return raising(() -> f.readLong(t, from, to));
        }

        public Object text(byte[] t, int from, int to) {
            return raising(() -> written(WRITER, f.readLong(t, from, to)));
        }

        public Optional<Instant> tryInstant(CharSequence t, int from, int to, boolean w) {
            return w ? f.tryReadInstant(t) : f.tryReadInstant(t, from, to);
        }

        public OptionalLong trySeconds(CharSequence t, int from, int to, boolean w) {
            return w ? f.tryReadLong(t) : f.tryReadLong(t, from, to);
        }

        public Optional<String> tryText(CharSequence t, int from, int to, boolean w) {
            OptionalLong read = trySeconds(t, from, to, w);
            return read.isPresent() ? Optional.of(written(WRITER, read.getAsLong())) : Optional.empty();
        }

        public boolean isValid(CharSequence t, int from, int to, boolean w) {
            return w ? f.isValid(t) : f.isValid(t, from, to);
        }

        public boolean isValid(byte[] t, int from, int to) {
            return f.isValid(t, from, to);
        }
    }

    private static String written(EpochSecondsFormat f, long seconds) {
        StringBuilder sink = new StringBuilder();
        HandedWrites.writingValue(s -> s.append(EpochSecondsGrammar.text(seconds)), () -> f.write(sink, seconds));
        return sink.toString();
    }

    /** A read that answers what a caller's value function makes, and a caller's refusal what it is handed. */
    private interface Caller {
        Object read(CharSequence text, int from, int to, boolean whole);

        Object read(byte[] text, int from, int to);

        Optional<?> tryRead(CharSequence text, int from, int to, boolean whole);
    }

    private static final EpochSecondsValue<Object> SECONDS = seconds -> seconds;

    /** {@link #CALLER} as a format's read refusal: it answers the exception that holds what it is handed. */
    private static final EpochSecondsFormat.ReadRefusal CALLER_READ = new EpochSecondsFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, EpochSecondsFormat format,
                DateTimeSyntaxException.Reason reason, int index) {
            return new AnsweredRefusal(new Refusal(reason.name(), index, null, false));
        }

        @Override
        public RuntimeException maxDigits(CharSequence text, int from, int to, EpochSecondsFormat format, long bound,
                int index) {
            return new AnsweredRefusal(new Refusal(DateTimeSyntaxException.Reason.DIGIT.name(), index, null, false));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
            return new AnsweredRefusal(new Refusal(null, Math.toIntExact(bound), constraint.name(), false, count));
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long bound) {
            return new AnsweredRefusal(new Refusal(null, null, constraint.name(), false, null, bound));
        }
    };

    private static final Reads STANDARD = new Reads() {
        public Object instant(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSecondsFormat.STANDARD.readInstant(t)
                    : EpochSecondsFormat.STANDARD.readInstant(t, f, e));
        }

        public Object seconds(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSecondsFormat.STANDARD.readLong(t) : EpochSecondsFormat.STANDARD.readLong(
                    t, f, e));
        }

        public Object text(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSeconds.text(EpochSecondsFormat.STANDARD.readLong(t)) : EpochSeconds.text(
                    EpochSecondsFormat.STANDARD.readLong(t, f, e)));
        }

        public Object instant(byte[] t, int f, int e) {
            return raising(() -> EpochSecondsFormat.STANDARD.readInstant(t, f, e));
        }

        public Object seconds(byte[] t, int f, int e) {
            return raising(() -> EpochSecondsFormat.STANDARD.readLong(t, f, e));
        }

        public Object text(byte[] t, int f, int e) {
            return raising(() -> EpochSeconds.text(EpochSecondsFormat.STANDARD.readLong(t, f, e)));
        }

        public Optional<Instant> tryInstant(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSecondsFormat.STANDARD.tryReadInstant(t) : EpochSecondsFormat.STANDARD.tryReadInstant(
                    t, f, e);
        }

        public OptionalLong trySeconds(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSecondsFormat.STANDARD.tryReadLong(t) : EpochSecondsFormat.STANDARD.tryReadLong(t, f, e);
        }

        public Optional<String> tryText(CharSequence t, int f, int e, boolean w) {
            return w ? Written.text(EpochSecondsFormat.STANDARD.tryReadLong(t)) : Written.text(
                    EpochSecondsFormat.STANDARD.tryReadLong(t, f, e));
        }

        public boolean isValid(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSecondsFormat.STANDARD.isValid(t) : EpochSecondsFormat.STANDARD.isValid(t, f, e);
        }

        public boolean isValid(byte[] t, int f, int e) {
            return EpochSecondsFormat.STANDARD.isValid(t, f, e);
        }
    };

    private static void reads(Case c, Questions q, Expected e, String name, Reads reads, Caller caller) {
        if (c.octets() != null) {
            octets(q, e, name, reads, caller, c.octets(), index -> index);
            return;
        }
        String text = c.input();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        IntUnaryOperator utf16 = index -> Case.utf16(text, index);
        boolean accepts = c.accepted() != null;
        for (CharSequence holder : List.of(buffer, new StringBuilder(buffer), CharBuffer.wrap(buffer))) {
            String in = name + " over a " + holder.getClass().getSimpleName() + "'s range";
            answer(q, e, "instant", in + ", parse", reads.instant(holder, from, to, false), e.instant(), from, utf16);
            answer(q, e, "long", in + ", parseLong", reads.seconds(holder, from, to, false), e.seconds(), from, utf16);
            answer(q, e, "text", in + ", parseText", reads.text(holder, from, to, false), e.text(), from, utf16);
            quiet(q, "instant", in + ", tryParse", reads.tryInstant(holder, from, to, false), e.instant(), accepts);
            quiet(q, "long", in + ", tryParseLong", boxed(reads.trySeconds(holder, from, to, false)), e.seconds(),
                    accepts);
            quiet(q, "text", in + ", tryParseText", reads.tryText(holder, from, to, false), e.text(), accepts);
            valid(q, in + ", isValid", reads.isValid(holder, from, to, false), accepts);
            if (caller != null) {
                answer(q, e, "caller", in + ", reading a caller's functions", caller.read(holder, from, to, false),
                        e.seconds(), from, utf16);
                quiet(q, "caller", in + ", reading a caller's functions, tryParse",
                        caller.tryRead(holder, from, to, false), e.seconds(), accepts);
            }
        }
        String in = name + " over a text";
        answer(q, e, "instant", in + ", parse", reads.instant(text, 0, 0, true), e.instant(), 0, utf16);
        answer(q, e, "long", in + ", parseLong", reads.seconds(text, 0, 0, true), e.seconds(), 0, utf16);
        answer(q, e, "text", in + ", parseText", reads.text(text, 0, 0, true), e.text(), 0, utf16);
        quiet(q, "instant", in + ", tryParse", reads.tryInstant(text, 0, 0, true), e.instant(), accepts);
        quiet(q, "long", in + ", tryParseLong", boxed(reads.trySeconds(text, 0, 0, true)), e.seconds(), accepts);
        quiet(q, "text", in + ", tryParseText", reads.tryText(text, 0, 0, true), e.text(), accepts);
        valid(q, in + ", isValid", reads.isValid(text, 0, 0, true), accepts);
        if (caller != null) {
            answer(q, e, "caller", in + ", reading a caller's functions", caller.read(text, 0, 0, true), e.seconds(),
                    0, utf16);
            quiet(q, "caller", in + ", reading a caller's functions, tryParse", caller.tryRead(text, 0, 0, true),
                    e.seconds(), accepts);
        }
        // A text of a lone surrogate has no octets: getBytes answers those of another text.
        if (StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
            octets(q, e, name, reads, caller, text.getBytes(StandardCharsets.UTF_8), index -> Case.utf8(text, index));
        }
    }

    private static void octets(Questions q, Expected e, String name, Reads reads, Caller caller, byte[] octets,
            IntUnaryOperator unit) {
        byte[] before = BEFORE.getBytes(StandardCharsets.UTF_8);
        byte[] buffer = new byte[before.length + octets.length + AFTER.length()];
        System.arraycopy(before, 0, buffer, 0, before.length);
        System.arraycopy(octets, 0, buffer, before.length, octets.length);
        Arrays.fill(buffer, before.length + octets.length, buffer.length, (byte) '0');
        boolean accepts = e.c().accepted() != null;
        int[][] ranges = {{0, octets.length, 0}, {before.length, before.length + octets.length, 1}};
        for (int[] range : ranges) {
            byte[] holder = range[2] == 0 ? octets : buffer;
            int from = range[0];
            int to = range[1];
            String in = name + " over a byte[]" + (range[2] == 0 ? "" : "'s range");
            answer(q, e, "instant", in + ", parse", reads.instant(holder, from, to), e.instant(), from, unit);
            answer(q, e, "long", in + ", parseLong", reads.seconds(holder, from, to), e.seconds(), from, unit);
            answer(q, e, "text", in + ", parseText", reads.text(holder, from, to), e.text(), from, unit);
            valid(q, in + ", isValid", reads.isValid(holder, from, to), accepts);
            if (caller != null) {
                answer(q, e, "caller", in + ", reading a caller's functions", caller.read(holder, from, to),
                        e.seconds(), from, unit);
            }
        }
    }

    private static Optional<Long> boxed(OptionalLong read) {
        return read.isPresent() ? Optional.of(read.getAsLong()) : Optional.empty();
    }

    /** One read's answer, a value or a refusal, against the case's; {@code units} takes the case's index to its own. */
    private static void answer(Questions q, Expected e, String kind, String name, Object answer, Object expected,
            int offset, IntUnaryOperator units) {
        q.ask(kind);
        Case c = e.c();
        if (answer instanceof Refusal refusal) {
            refused(q, name, refusal, c, offset, units);
        } else if (c.accepted() == null) {
            q.differences.add(name + " accepted " + HubSuite.describe(answer) + ", expected "
                    + HubSuite.expected(c.refused()));
        } else if (!answer.equals(expected)) {
            q.differences.add(HubSuite.differs(name + " read", expected, answer));
        }
    }

    static void refused(Questions q, String name, Refusal refusal, Case c, int offset, IntUnaryOperator units) {
        Refusal expected = c.refused();
        String answered = refusal.reason() != null ? refusal.reason() + " at " + (refusal.index() - offset)
                : "the constraint " + refusal.constraint() + (refusal.count() == null ? ""
                : " of the count " + refusal.count());
        if (expected == null) {
            q.differences.add(name + " refused " + answered + ", expected " + c.accepted());
        } else if (expected.reason() != null ? !expected.reason().equals(refusal.reason())
                || units.applyAsInt(expected.index()) != refusal.index() - offset
                : !expected.constraint().toUpperCase(Locale.ROOT).equals(refusal.constraint())
                || expected.count() != null && HubWrites.differs(expected.count(), refusal.count())) {
            q.differences.add(name + " refused " + answered + ", expected " + HubSuite.expected(expected)
                    + (expected.index() == null ? "" : " (" + units.applyAsInt(expected.index()) + " in its units)"));
        } else if (expected.constraint() != null && LENGTHS.contains(expected.constraint())) {
            // A length refusal, thrown or handed to a caller, holds the figure the length was held to: the option's,
            // or the default. A refusal of a bound holds none.
            Object option = c.option(expected.constraint());
            int figure = option != null ? HubSuite.integer(option) : MAX_LENGTH;
            if (refusal.index() == null || refusal.index() != figure) {
                q.differences.add(name + " held the bound " + refusal.index() + ", expected " + figure);
            }
        } else if (expected.constraint() != null && refusal.index() != null) {
            q.differences.add(name + " held the length " + refusal.index() + ", expected none");
        } else if (expected.constraint() != null && BOUNDS.contains(expected.constraint())) {
            // A bound's refusal holds the count of seconds the bound holds: the option's, or the default of its side.
            Object option = c.option(expected.constraint());
            long figure = option != null ? HubSuite.longValue(option)
                    : expected.constraint().contains("min") ? LEAST : GREATEST;
            if (refusal.bound() == null || refusal.bound() != figure) {
                q.differences.add(name + " held the bound " + refusal.bound() + ", expected " + figure);
            }
        }
    }

    private static void quiet(Questions q, String kind, String name, Optional<?> read, Object expected,
            boolean accepts) {
        q.ask(kind);
        if (read.isPresent() != accepts) {
            q.differences.add(name + (accepts ? " refused" : " accepted " + HubSuite.describe(read.get())));
        } else if (accepts && !read.get().equals(expected)) {
            q.differences.add(HubSuite.differs(name + " read", expected, read.get()));
        }
    }

    private static void valid(Questions q, String name, boolean answered, boolean expected) {
        q.ask("valid");
        if (answered != expected) {
            q.differences.add(name + " answered " + answered);
        }
    }

    /**
     * A format's text as given: {@code readString} and {@code tryReadString} answer the text, or refuse as the read
     * does, whole and over a range, of text and of octets; and a write of the text, by the format and, where the case
     * sets no option, by {@code STANDARD}, appends it as given, or refuses as the read does, with its count, and
     * appends nothing; and the check of that write answers as the read does.
     */
    private static void strings(Case c, Questions q, EpochSecondsFormat f) {
        boolean accepts = c.accepted() != null;
        Expected given = new Expected(c, null, null, c.input());
        if (c.input() != null) {
            String text = c.input();
            String buffer = BEFORE + text + AFTER;
            int from = BEFORE.length();
            int to = from + text.length();
            IntUnaryOperator utf16 = index -> Case.utf16(text, index);
            answer(q, given, "string", "format.readString(text)", raising(() -> f.readString(text)), text, 0, utf16);
            answer(q, given, "string", "format.readString(text, from, to)",
                    raising(() -> f.readString(new StringBuilder(buffer), from, to)), text, from, utf16);
            quiet(q, "string", "format.tryReadString(text)", f.tryReadString(text), text, accepts);
            quiet(q, "string", "format.tryReadString(text, from, to)", f.tryReadString(buffer, from, to), text,
                    accepts);
            for (EpochSecondsFormat writer : c.options() == null ? List.of(f, EpochSecondsFormat.STANDARD) : List.of(f)) {
                String name = (writer == f ? "format" : "EpochSecondsFormat.STANDARD") + ".write(sink, text)";
                StringBuilder sink = new StringBuilder(BEFORE);
                Object wrote = raising(() -> {
                    if (writer == f) {
                        HandedWrites.writingText(text, () -> writer.write(sink, text));
                    } else {
                        writer.write(sink, text);
                    }
                    return sink.substring(BEFORE.length());
                });
                answer(q, given, "string", name, wrote, text, 0, utf16);
                if (wrote instanceof Refusal && !sink.toString().equals(BEFORE)) {
                    q.differences.add(name + " refused and appended " + HubSuite.show(sink.toString()));
                }
            }
            valid(q, "format.isWritable(text)", f.isWritable(text), accepts);
            if (StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                answer(q, given, "string", "format.readString(byte[], from, to)",
                        raising(() -> f.readString(octets, 0, octets.length)),
                        new String(octets, StandardCharsets.ISO_8859_1), 0, index -> Case.utf8(text, index));
            }
        } else {
            byte[] octets = c.octets();
            answer(q, given, "string", "format.readString(byte[], from, to)",
                    raising(() -> f.readString(octets, 0, octets.length)),
                    new String(octets, StandardCharsets.ISO_8859_1), 0, index -> index);
        }
    }

    /**
     * An accepted count written by every parser the case is asked of, as a count, as an instant and into a
     * {@code byte[]}, with the check of each: the case's {@code written}, or, where that text breaks a length of the
     * case, set or by default, a refusal for that length with the code points of {@code written} as its count, and the
     * parser of the case's options with that length lifted ({@link HubWrites#lifted}) writes {@code written}, but where
     * {@code written} is longer than the ceiling, where the refused write alone is asked. Where the case sets no
     * option, the plain writes are asked too. Each parser asked to write {@code written} reads it back as the count.
     */
    private static void formatWrites(Case c, Questions q, long seconds) {
        String broken = lengthBroken(c.options(), c.written(), true);
        HubWrites.Answer expected = broken == null ? HubWrites.Answer.written(c.written())
                : HubWrites.Answer.refused(HubWrites.Kind.CONSTRAINT, broken.toUpperCase(Locale.ROOT),
                        HubWrites.codePoints(c.written()));
        asks(c.options(), true, q, new HubWrites.Judged(expected.bounded(c.options()), q.differences), seconds, 0);
        if (broken == null) {
            readBack(c.options(), true, q, c.written(), seconds);
        } else if (HubWrites.codePoints(c.written()) <= HubWrites.CEILING) {
            Map<String, Object> lifted = HubWrites.lifted(c.options(), broken);
            asks(lifted, false, q, new HubWrites.Judged(HubWrites.Answer.written(c.written()), q.differences),
                    seconds, 0);
            readBack(lifted, false, q, c.written(), seconds);
        }
    }

    /**
     * {@code written} read back by the parsers of {@code options} that wrote it, as the count and as the instant, and
     * through a caller's value function; and by {@code STANDARD} where {@code plain} and no option is set. Each reads
     * the count the case's read gave.
     */
    private static void readBack(Map<String, Object> options, boolean plain, Questions q, String written,
            long seconds) {
        q.ask("read back");
        HubWrites.readBack();
        EpochSecondsFormat f = formatBuilder(options, true).build();
        EpochSecondsFormat fr = formatBuilder(options, true).readRefusal(CALLER_READ).build();
        Long count = seconds;
        Instant instant = Instant.ofEpochSecond(seconds);
        String shown = " reading back " + HubSuite.show(written);
        backAs(q, "format.readLong" + shown, count, raising(() -> f.readLong(written)));
        backAs(q, "format.readInstant" + shown, instant, raising(() -> f.readInstant(written)));
        backAs(q, "format.readValue" + shown, count, raising(() -> fr.readValue(written, SECONDS)));
        if (plain && options == null) {
            backAs(q, "EpochSecondsFormat.STANDARD.readLong" + shown, count,
                    raising(() -> EpochSecondsFormat.STANDARD.readLong(written)));
            backAs(q, "EpochSecondsFormat.STANDARD.readInstant" + shown, instant,
                    raising(() -> EpochSecondsFormat.STANDARD.readInstant(written)));
        }
    }

    private static void backAs(Questions q, String name, Object expected, Object read) {
        if (!expected.equals(read)) {
            q.differences.add(HubSuite.differs(name, expected, read));
        }
    }

    /**
     * The length that {@code text} breaks under {@code options}, set or, where {@code defaults}, by default, as the case
     * names it, or null.
     */
    private static String lengthBroken(Map<String, Object> options, String text, boolean defaults) {
        long length = HubWrites.codePoints(text);
        Object min = options == null ? null : options.get("min_length");
        Object max = options == null ? null : options.get("max_length");
        return min != null && length < HubSuite.integer(min) ? "min_length"
                : max != null ? (length > HubSuite.integer(max) ? "max_length" : null)
                : defaults && length > MAX_LENGTH ? "max_length" : null;
    }

    /** An accepted count's date-time, where the case states one. */
    private static void accepted(Case c, Questions q, long seconds) {
        Map<String, Object> accepted = fields(c.accepted());
        if (accepted.get("date_time") instanceof String dateTime) {
            q.ask("date_time");
            String converted = Written.dateTime(EpochSeconds.dateTime(seconds), ZeroOffset.UNKNOWN);
            if (!converted.equals(dateTime)) {
                q.differences.add(HubSuite.differs("dateTime, as DateTimes.text writes it", dateTime, converted));
            }
        }
    }

    /**
     * The value of a case refused for a bound, read again with the widest bounds in place of the case's, and written
     * through every write of every parser the case is asked of: each is refused for the case's bound, or, where the
     * count's text breaks a length the case sets, for that length, whose count is not compared. A count past the
     * widest bounds has no value read, and is written by nothing.
     */
    private static void judged(Case c, Questions q) {
        EpochSecondsFormat widest = formatBuilder(c, false).build();
        OptionalLong read = c.octets() != null
                ? (widest.isValid(c.octets(), 0, c.octets().length)
                        ? OptionalLong.of(widest.readLong(c.octets(), 0, c.octets().length)) : OptionalLong.empty())
                : widest.tryReadLong(c.input());
        if (read.isEmpty()) {
            HubWrites.unread(c.octets() != null
                    ? (Refusal) raising(() -> widest.readLong(c.octets(), 0, c.octets().length))
                    : (Refusal) raising(() -> widest.readLong(c.input())));
            return;
        }
        String set = lengthBroken(c.options(), EpochSecondsGrammar.text(read.getAsLong()), false);
        HubWrites.Answer expected = set != null
                ? HubWrites.Answer.refused(HubWrites.Kind.CONSTRAINT, set.toUpperCase(Locale.ROOT), null)
                : HubWrites.expected(c.refused(), Set.of("FRACTION"), Set.of());
        asks(c.options(), true, q, HubWrites.Judged.again(expected.bounded(c.options()), q.differences),
                read.getAsLong(), 0);
    }

    /** A case of a {@code value}: the instant it states, and where it holds no fraction the count, written. */
    private static void written(Case c, Questions q) {
        Map<String, Object> value = fields(c.value());
        long seconds = HubSuite.longValue(value.get("seconds"));
        int nanosecond = HubSuite.integer(value.get("nanosecond"));
        HubWrites.Answer expected = HubWrites.expected(c.written(), c.refused(), Set.of("FRACTION"), Set.of());
        asks(c.options(), true, q, new HubWrites.Judged(expected.bounded(c.options()), q.differences), seconds,
                nanosecond);
    }

    /**
     * Every write of each parser a case is asked of, of {@code seconds} and {@code nanosecond}: the format made with
     * {@code options}, through the library's refusal, which must be handed the text the write would have appended, and
     * through a caller's, which answers what it is handed; and, where {@code plain} and no option is set,
     * {@code STANDARD} and the plain writes, {@code EpochSeconds.text} and {@code writeText}. Each writes the instant,
     * and, where it holds no fraction, the count, into a sink and into a {@code byte[]}, and checks each.
     */
    private static void asks(Map<String, Object> options, boolean plain, Questions q, HubWrites.Judged j, long seconds,
            int nanosecond) {
        Instant instant = Instant.ofEpochSecond(seconds, nanosecond);
        boolean whole = nanosecond == 0;
        Consumer<StringBuilder> spelling = s -> {
            if (!whole) {
                throw new EpochSecondsTextException(EpochSecondsTextException.Reason.FRACTION);
            }
            s.append(EpochSecondsGrammar.text(seconds));
        };
        List<Object[]> parsers = new ArrayList<>();
        parsers.add(new Object[] {"format", formatBuilder(options, true).build(), true});
        parsers.add(new Object[] {"format of a caller's refusal",
                formatBuilder(options, true).writeRefusal(HubWrites.Answering.EPOCH_SECONDS).build(), false});
        boolean standard = plain && options == null;
        if (standard) {
            parsers.add(new Object[] {"EpochSecondsFormat.STANDARD", EpochSecondsFormat.STANDARD, false});
        }
        for (Object[] p : parsers) {
            String n = (String) p[0];
            EpochSecondsFormat f = (EpochSecondsFormat) p[1];
            boolean handed = (Boolean) p[2];
            Consumer<Runnable> run = write -> {
                if (handed) {
                    HandedWrites.writingValue(spelling, write);
                } else {
                    write.run();
                }
            };
            if (whole) {
                q.ask("written of the count");
                j.write(n + ".write(sink, long)", s -> run.accept(() -> f.write(s, seconds)));
                j.octets(n + ".write(byte[], offset, long)", o -> {
                    int[] end = new int[1];
                    run.accept(() -> end[0] = f.write(o, HubWrites.AT, seconds));
                    return end[0];
                });
                q.ask("writable");
                j.check(n + ".isWritable(long)", f.isWritable(seconds));
            }
            q.ask("written of the instant");
            j.write(n + ".write(sink, Instant)", s -> run.accept(() -> f.write(s, instant)));
            q.ask("writable");
            j.check(n + ".isWritable(Instant)", f.isWritable(instant));
        }
        if (standard) {
            if (whole) {
                j.write("EpochSeconds.text(long)", s -> s.append(EpochSeconds.text(seconds)));
                j.octets("EpochSeconds.writeText(long, byte[], offset)",
                        o -> EpochSeconds.writeText(seconds, o, HubWrites.AT));
            }
            j.write("EpochSeconds.text(Instant)", s -> s.append(EpochSeconds.text(instant)));
        }
        j.require(required(standard, whole));
    }

    /**
     * The entry points {@link #asks} must ask, named apart from the asking, so that a runner which leaves one out
     * fails: of each parser, the writes of the instant and, where it is whole, of the count, and the check of each;
     * and the plain writes where no option is set.
     */
    private static List<String> required(boolean standard, boolean whole) {
        List<String> names = new ArrayList<>();
        List<String> parsers = new ArrayList<>(List.of("format", "format of a caller's refusal"));
        if (standard) {
            parsers.add("EpochSecondsFormat.STANDARD");
        }
        for (String p : parsers) {
            names.addAll(List.of(p + ".write(sink, Instant)", p + ".isWritable(Instant)"));
            if (whole) {
                names.addAll(List.of(p + ".write(sink, long)", p + ".write(byte[], offset, long)",
                        p + ".isWritable(long)"));
            }
        }
        if (standard) {
            names.add("EpochSeconds.text(Instant)");
            if (whole) {
                names.addAll(List.of("EpochSeconds.text(long)", "EpochSeconds.writeText(long, byte[], offset)"));
            }
        }
        return names;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> fields(Object value) {
        return (Map<String, Object>) value;
    }

    private static Object raising(Supplier<?> read) {
        try {
            return read.get();
        } catch (AnsweredRefusal e) {
            return e.refusal();
        } catch (DateTimeSyntaxException e) {
            return new Refusal(e.reason().name(), e.index(), null, false);
        } catch (EpochSecondsConstraintException e) {
            boolean length = e.constraint() == EpochSecondsConstraintException.Constraint.MIN_LENGTH
                    || e.constraint() == EpochSecondsConstraintException.Constraint.MAX_LENGTH;
            return length ? new Refusal(null, Math.toIntExact(e.bound()), e.constraint().name(), false, e.count())
                    : new Refusal(null, null, e.constraint().name(), false, null, e.bound());
        }
    }
}
