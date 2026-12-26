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
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * The hub's cases of {@code epoch-seconds}, as its README, A count of seconds, states the reader. Each read is asked
 * for each of its three answers, the {@code Instant}, the {@code long} and the text, through the parser the case's
 * options build, a parser built {@code reading} a caller's value function and refusal, and, where the case sets no
 * option, the facade; whole and over a range of a {@code String}, a {@code StringBuilder}, a {@code CharBuffer} and a
 * {@code byte[]}. A refused case is refused alike by each. Each kind of question a case's answer calls for is counted,
 * and a case that leaves one unasked fails, so that a reader which asks nothing never passes.
 */
final class HubEpochSeconds {

    /** Before a range, a digit and a character beyond U+FFFF; after it, digits. */
    private static final String BEFORE = "5\uD83D\uDE00";
    private static final String AFTER = "00";
    private static final long WIDEST = 999_999_999_999_999L;
    private static final int MAX_LENGTH = 64;
    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max");
    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");

    private HubEpochSeconds() {
    }

    /** The format as the suite's README lists it: its options, its two reasons, and the constraints held by default. */
    static Format format() {
        Set<String> constraints = new HashSet<>(BOUNDS);
        constraints.addAll(LENGTHS);
        Set<String> options = new HashSet<>(constraints);
        options.add("allow_leading_zeros");
        options.add("max_digits");
        return new Format(options, Map.of("DIGIT", true, "FRACTION", false), constraints,
                Set.of("min", "max", "max_length"));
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
    private static final class Questions {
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
            return q.end(whole && c.written() != null ? Set.of("written", "written of the count") : Set.of("written"));
        }
        EpochSecondsParser<Instant> p;
        EpochSecondsParser<Object> r;
        try {
            EpochSecondsParser.Builder<Instant> b = builder(c, true);
            p = b.build();
            r = b.reading(seconds -> seconds, CALLER).build();
        } catch (IllegalArgumentException e) {
            q.ask("options");
            if (c.refused() == null || !c.refused().options()) {
                q.differences.add("building the parser was refused: " + e.getMessage());
            }
            try {
                formatBuilder(c, true).build();
                q.differences.add("the parser was refused its options, and the format was built");
            } catch (IllegalArgumentException expected) {
                // Both refuse the options alike.
            }
            return q.end(Set.of("options"));
        }
        EpochSecondsFormat f = formatBuilder(c, true).build();
        EpochSecondsFormat fr = formatBuilder(c, true).readRefusal(CALLER_READ).build();
        q.ask("options");
        if (c.refused() != null && c.refused().options()) {
            q.differences.add("the parser was built, and the case refuses its options");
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
        reads(c, q, e, "parser", new Parser(p), new Caller() {
            public Object read(CharSequence t, int from, int to, boolean whole) {
                return whole ? r.parse(t) : r.parse(t, from, to);
            }

            public Object read(byte[] t, int from, int to) {
                return r.parse(t, from, to);
            }

            public Optional<?> tryRead(CharSequence t, int from, int to, boolean whole) {
                return whole ? r.tryParse(t) : r.tryParse(t, from, to);
            }
        });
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
            reads(c, q, e, "EpochSeconds", FACADE, null);
        }
        strings(c, q, f);
        if (c.accepted() != null) {
            accepted(c, q, p, seconds);
            formatWrites(c, q, f, seconds);
        } else if (c.refused().constraint() != null && BOUNDS.contains(c.refused().constraint())) {
            judged(c, q, p);
        }
        Set<String> required = new HashSet<>(Set.of("options", "instant", "long", "text", "valid", "caller",
                "string"));
        if (c.accepted() != null) {
            required.addAll(Set.of("violation", "written", "written of the instant"));
            if (fields(c.accepted()).containsKey("date_time")) {
                required.add("date_time");
            }
        }
        return q.end(required);
    }

    /** The builder of the case's options; {@code bounds} false leaves its bounds out, for the widest in their place. */
    private static EpochSecondsParser.Builder<Instant> builder(Case c, boolean bounds) {
        EpochSecondsParser.Builder<Instant> b = EpochSeconds.parser();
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

    /** The format of the case's options, as {@link #builder} builds the parser's. */
    private static EpochSecondsFormat.Builder formatBuilder(Case c, boolean bounds) {
        EpochSecondsFormat.Builder b = EpochSecondsFormat.builder();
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

    /** The reads of a parser or of the facade, each answering its value or, by {@link #raising}, a refusal. */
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

    private record Parser(EpochSecondsParser<Instant> p) implements Reads {
        public Object instant(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? p.parse(t) : p.parse(t, f, e));
        }

        public Object seconds(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? p.parseLong(t) : p.parseLong(t, f, e));
        }

        public Object text(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? p.parseText(t) : p.parseText(t, f, e));
        }

        public Object instant(byte[] t, int f, int e) {
            return raising(() -> p.parse(t, f, e));
        }

        public Object seconds(byte[] t, int f, int e) {
            return raising(() -> p.parseLong(t, f, e));
        }

        public Object text(byte[] t, int f, int e) {
            return raising(() -> p.parseText(t, f, e));
        }

        public Optional<Instant> tryInstant(CharSequence t, int f, int e, boolean w) {
            return w ? p.tryParse(t) : p.tryParse(t, f, e);
        }

        public OptionalLong trySeconds(CharSequence t, int f, int e, boolean w) {
            return w ? p.tryParseLong(t) : p.tryParseLong(t, f, e);
        }

        public Optional<String> tryText(CharSequence t, int f, int e, boolean w) {
            return w ? p.tryParseText(t) : p.tryParseText(t, f, e);
        }

        public boolean isValid(CharSequence t, int f, int e, boolean w) {
            return w ? p.isValid(t) : p.isValid(t, f, e);
        }

        public boolean isValid(byte[] t, int f, int e) {
            return p.isValid(t, f, e);
        }
    }

    /**
     * The format that writes every count a bound may be, of any length a count's text has: the count's text, which
     * the suite's {@code text} states, is what it writes. A format writes only what its own read would read, so that
     * one of the case's lengths may refuse that text; {@link #formatWrites} judges that.
     */
    private static final EpochSecondsFormat WRITER = EpochSecondsFormat.builder().min(-WIDEST).max(WIDEST).build();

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
        f.write(sink, seconds);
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
        public RuntimeException syntax(CharSequence text, int from, int to, DateTimeSyntaxException.Reason reason,
                int index) {
            return new AnsweredRefusal(new Refusal(reason.name(), index, null, false));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                EpochSecondsConstraintException.Constraint constraint, int bound) {
            return new AnsweredRefusal(new Refusal(null, bound, constraint.name(), false));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, EpochSecondsFormat format,
                EpochSecondsConstraintException.Constraint constraint, long seconds) {
            return new AnsweredRefusal(new Refusal(null, null, constraint.name(), false));
        }
    };

    private static final Reads FACADE = new Reads() {
        public Object instant(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSeconds.parse(t) : EpochSeconds.parse(t, f, e));
        }

        public Object seconds(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSeconds.parseLong(t) : EpochSeconds.parseLong(t, f, e));
        }

        public Object text(CharSequence t, int f, int e, boolean w) {
            return raising(() -> w ? EpochSeconds.parseText(t) : EpochSeconds.parseText(t, f, e));
        }

        public Object instant(byte[] t, int f, int e) {
            return raising(() -> EpochSeconds.parse(t, f, e));
        }

        public Object seconds(byte[] t, int f, int e) {
            return raising(() -> EpochSeconds.parseLong(t, f, e));
        }

        public Object text(byte[] t, int f, int e) {
            return raising(() -> EpochSeconds.parseText(t, f, e));
        }

        public Optional<Instant> tryInstant(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSeconds.tryParse(t) : EpochSeconds.tryParse(t, f, e);
        }

        public OptionalLong trySeconds(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSeconds.tryParseLong(t) : EpochSeconds.tryParseLong(t, f, e);
        }

        public Optional<String> tryText(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSeconds.tryParseText(t) : EpochSeconds.tryParseText(t, f, e);
        }

        public boolean isValid(CharSequence t, int f, int e, boolean w) {
            return w ? EpochSeconds.isValid(t) : EpochSeconds.isValid(t, f, e);
        }

        public boolean isValid(byte[] t, int f, int e) {
            return EpochSeconds.isValid(t, f, e);
        }
    };

    /** A caller's refusal, which answers what it is handed: the reason and index, or the constraint and its figure. */
    private static final EpochSecondsRefusal<Object> CALLER = EpochSecondsRefusal.of(
            (text, from, to, reason, index) -> new Refusal(reason.name(), index, null, false),
            (text, from, to, constraint, bound) -> new Refusal(null, bound, constraint.name(), false),
            (text, from, to, parser, constraint, seconds) -> new Refusal(null, null, constraint.name(), false));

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

    private static void refused(Questions q, String name, Refusal refusal, Case c, int offset, IntUnaryOperator units) {
        Refusal expected = c.refused();
        String answered = refusal.reason() != null ? refusal.reason() + " at " + (refusal.index() - offset)
                : "the constraint " + refusal.constraint();
        if (expected == null) {
            q.differences.add(name + " refused " + answered + ", expected " + c.accepted());
        } else if (expected.reason() != null ? !expected.reason().equals(refusal.reason())
                || units.applyAsInt(expected.index()) != refusal.index() - offset
                : !expected.constraint().toUpperCase(Locale.ROOT).equals(refusal.constraint())) {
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
            q.differences.add(name + " held the bound " + refusal.index() + ", expected none");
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
     * does, whole and over a range, of text and of octets; and a write of the text appends it as given, or refuses as
     * the read does and appends nothing.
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
            StringBuilder sink = new StringBuilder(BEFORE);
            Object wrote = raising(() -> {
                f.write(sink, text);
                return sink.substring(BEFORE.length());
            });
            answer(q, given, "string", "format.write(sink, text)", wrote, text, 0, utf16);
            if (wrote instanceof Refusal && !sink.toString().equals(BEFORE)) {
                q.differences.add("format.write(sink, text) refused and appended " + HubSuite.show(sink.toString()));
            }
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
     * An accepted count written by the case's format, as a count and as an instant: the case's {@code written}, or,
     * where that text is outside the case's lengths, as a text led by zeros may be, refused for the length it breaks,
     * since a format writes only what its read reads.
     */
    private static void formatWrites(Case c, Questions q, EpochSecondsFormat f, long seconds) {
        int length = c.written().length();
        Object min = c.option("min_length");
        Object max = c.option("max_length");
        String broken = min != null && length < HubSuite.integer(min) ? "MIN_LENGTH"
                : length > (max != null ? HubSuite.integer(max) : MAX_LENGTH) ? "MAX_LENGTH" : null;
        Object expected = broken == null ? c.written() : new Refusal(null, broken.equals("MIN_LENGTH")
                ? HubSuite.integer(min) : max != null ? HubSuite.integer(max) : MAX_LENGTH, broken, false);
        q.ask("written");
        Object count = raising(() -> written(f, seconds));
        if (!expected.equals(count)) {
            q.differences.add(HubSuite.differs("format.write(sink, long)", expected, count));
        }
        q.ask("written of the instant");
        Object instant = raising(() -> {
            StringBuilder sink = new StringBuilder();
            f.write(sink, Instant.ofEpochSecond(seconds));
            return sink.toString();
        });
        if (!expected.equals(instant)) {
            q.differences.add(HubSuite.differs("format.write(sink, Instant)", expected, instant));
        }
    }

    /** An accepted count: no constraint broken, its date-time where the case states one, and its text written. */
    private static void accepted(Case c, Questions q, EpochSecondsParser<Instant> p, long seconds) {
        Map<String, Object> accepted = fields(c.accepted());
        q.ask("violation");
        p.violation(seconds).ifPresent(broken -> q.differences.add("parser.violation answered " + broken));
        if (accepted.get("date_time") instanceof String dateTime) {
            q.ask("date_time");
            String converted = DateTimes.text(EpochSeconds.dateTime(seconds), ZeroOffset.UNKNOWN);
            if (!converted.equals(dateTime)) {
                q.differences.add(HubSuite.differs("dateTime, as DateTimes.text writes it", dateTime, converted));
            }
        }
        q.ask("written");
        String text = EpochSeconds.text(seconds);
        if (!text.equals(c.written())) {
            q.differences.add(HubSuite.differs("text(long)", c.written(), text));
        }
        String writes = writeText(seconds);
        if (!writes.equals(c.written())) {
            q.differences.add(HubSuite.differs("writeText", c.written(), writes));
        }
        q.ask("written of the instant");
        String ofInstant = EpochSeconds.text(Instant.ofEpochSecond(seconds));
        if (!ofInstant.equals(c.written())) {
            q.differences.add(HubSuite.differs("text(Instant)", c.written(), ofInstant));
        }
    }

    /**
     * The value of a case refused for a bound, read again with the widest bounds in place of the case's, which the
     * case's parser answers is outside it for the same constraint. A count past the widest bounds has no value read.
     */
    private static void judged(Case c, Questions q, EpochSecondsParser<Instant> p) {
        EpochSecondsParser<Instant> widest = builder(c, false).build();
        OptionalLong read = c.octets() != null
                ? (widest.isValid(c.octets(), 0, c.octets().length)
                        ? OptionalLong.of(widest.parseLong(c.octets(), 0, c.octets().length)) : OptionalLong.empty())
                : widest.tryParseLong(c.input());
        if (read.isEmpty()) {
            return;
        }
        q.ask("violation");
        Optional<String> broken = p.violation(read.getAsLong()).map(Enum::name);
        if (!broken.equals(Optional.of(c.refused().constraint().toUpperCase(Locale.ROOT)))) {
            q.differences.add(HubSuite.differs("parser.violation(" + read.getAsLong() + ")", c.refused().constraint(),
                    broken));
        }
    }

    /** A case of a {@code value}: the instant it states written, and where it holds no fraction, the count written. */
    private static void written(Case c, Questions q) {
        Map<String, Object> value = fields(c.value());
        long seconds = HubSuite.longValue(value.get("seconds"));
        int nanosecond = HubSuite.integer(value.get("nanosecond"));
        q.ask("written");
        String text;
        try {
            text = EpochSeconds.text(Instant.ofEpochSecond(seconds, nanosecond));
        } catch (DateTimeTextException e) {
            if (c.refused() == null || !e.reason().name().equals(c.refused().reason())) {
                q.differences.add("text(Instant) refused " + e.reason() + ", expected "
                        + (c.written() != null ? HubSuite.show(c.written()) : HubSuite.expected(c.refused())));
            }
            StringBuilder sink = new StringBuilder("ab");
            try {
                WRITER.write(sink, Instant.ofEpochSecond(seconds, nanosecond));
                q.differences.add("format.write(sink, Instant) wrote " + HubSuite.show(sink.toString()));
            } catch (DateTimeTextException refused) {
                if (refused.reason() != e.reason() || !sink.toString().equals("ab")) {
                    q.differences.add("format.write(sink, Instant) refused " + refused.reason() + " and left "
                            + HubSuite.show(sink.toString()));
                }
            }
            return;
        }
        if (c.written() == null) {
            q.differences.add("text(Instant) wrote " + HubSuite.show(text) + ", expected "
                    + HubSuite.expected(c.refused()));
            return;
        }
        if (!text.equals(c.written())) {
            q.differences.add(HubSuite.differs("text(Instant)", c.written(), text));
        }
        // A format writes only what a bound may be, so that a count past the widest bound is refused for it.
        Object expected = seconds < -WIDEST ? new Refusal(null, null, "MIN", false)
                : seconds > WIDEST ? new Refusal(null, null, "MAX", false) : c.written();
        Object ofInstant = raising(() -> {
            StringBuilder sink = new StringBuilder();
            WRITER.write(sink, Instant.ofEpochSecond(seconds, nanosecond));
            return sink.toString();
        });
        if (!expected.equals(ofInstant)) {
            q.differences.add(HubSuite.differs("format.write(sink, Instant)", expected, ofInstant));
        }
        if (nanosecond == 0) {
            q.ask("written of the count");
            Object written = raising(() -> written(WRITER, seconds));
            if (!expected.equals(written)) {
                q.differences.add(HubSuite.differs("format.write(sink, long)", expected, written));
            }
            String count = EpochSeconds.text(seconds);
            if (!count.equals(c.written())) {
                q.differences.add(HubSuite.differs("text(long)", c.written(), count));
            }
            String writes = writeText(seconds);
            if (!writes.equals(c.written())) {
                q.differences.add(HubSuite.differs("writeText", c.written(), writes));
            }
        }
    }

    private static String writeText(long seconds) {
        byte[] destination = new byte[32];
        int at = 3;
        int end = EpochSeconds.writeText(seconds, destination, at);
        return new String(destination, at, end - at, StandardCharsets.US_ASCII);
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
            return new Refusal(null, length || e.bound() != -1 ? e.bound() : null, e.constraint().name(), false);
        }
    }
}
