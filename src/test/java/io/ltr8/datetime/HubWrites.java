package io.ltr8.datetime;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * A write as the suite's runners judge it, by the contract's rule of a write and its kind of a write's refusal: what
 * it appended, or the kind of its refusal, its reason or constraint, and a length's count. A write is asked through
 * the library's own refusal, which throws its exceptions, and through a caller's, {@link Answering}, which answers
 * what it is handed; each gives the case's one answer.
 */
final class HubWrites {

    /** What a sink holds before a write, which a refused write leaves as it was. */
    static final String BEFORE = "ab";
    /** Where a write into a {@code byte[]} begins, after octets it must leave alone. */
    static final int AT = 3;
    /**
     * The ceiling of a {@code max_length}, of each format that holds one, which the suite's README states in its table
     * of ceilings: no format is made with more.
     */
    static final int CEILING = 512;

    /**
     * The kinds of a write's refusal: a writer's reason with the refusal for a value the form cannot write, a reason of
     * a read with the syntax refusal or the limit refusal, and a constraint with the constraint refusal.
     */
    enum Kind { UNWRITABLE, SYNTAX, LIMIT, CONSTRAINT }

    /**
     * What one write answered: the text it appended, or a refusal of a kind, named, with the count of a length and the
     * figure the length was held to, its bound.
     */
    record Answer(String text, Kind kind, String name, Long count, Long bound) {

        static Answer written(String text) {
            return new Answer(text, null, null, null, null);
        }

        static Answer refused(Kind kind, String name, Long count) {
            return new Answer(null, kind, name, count, null);
        }

        static Answer refused(Kind kind, String name, Long count, Long bound) {
            return new Answer(null, kind, name, count, bound);
        }

        boolean isWritten() {
            return text != null;
        }

        /**
         * This answer with the bound a refusal for a length is held to under {@code options}, as the contract's A
         * refusal's figures gives it: the option the constraint names as set, or its default; any other answer as it is.
         */
        Answer bounded(Map<String, Object> options) {
            if (text != null || !(LENGTH_NAMES.contains(name))) {
                return this;
            }
            return refused(kind, name, count, HubVectorsTest.lengthFigure(options, name.toLowerCase(Locale.ROOT)));
        }

        @Override
        public String toString() {
            return text != null ? HubSuite.show(text) : kind.name().toLowerCase(Locale.ROOT) + " " + name
                    + (count == null ? "" : " of the count " + count) + (bound == null ? "" : " and the bound " + bound);
        }
    }

    /** The constraints of a length, as a port names them. */
    private static final Set<String> LENGTH_NAMES = Set.of("MIN_LENGTH", "MAX_LENGTH");

    /** Thrown by a caller's write refusal of the runners, holding what it was handed as an answer. */
    static final class Answered extends RuntimeException {
        final Answer answer;

        Answered(Answer answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    private HubWrites() {
    }

    /**
     * The answer the contract asks of a write refused as {@code refused} states, of a format whose writer's reasons are
     * {@code writers} and whose limits are {@code limits}: a writer's reason is given as a value the form cannot write,
     * whether a read has a reason of its name or not; a limit's reason with the limit refusal; any other reason with
     * the syntax refusal; a constraint, named in upper case as the port names it, with the constraint refusal.
     */
    static Answer expected(Refusal refused, Set<String> writers, Set<String> limits) {
        if (refused.reason() != null) {
            Kind kind = writers.contains(refused.reason()) ? Kind.UNWRITABLE
                    : limits.contains(refused.reason()) ? Kind.LIMIT : Kind.SYNTAX;
            return Answer.refused(kind, refused.reason(), null);
        }
        return Answer.refused(Kind.CONSTRAINT, refused.constraint().toUpperCase(Locale.ROOT), refused.count());
    }

    /** The answer of a case's text or refusal. */
    static Answer expected(String written, Refusal refused, Set<String> writers, Set<String> limits) {
        return written != null ? Answer.written(written) : expected(refused, writers, limits);
    }

    /**
     * The writes asked of one value, each judged as it is asked against {@link #expected}: its text, or its refusal's
     * kind, name and count, where the count is compared only where the expected answer holds one. {@code asked} names
     * each entry point, so that a runner that asked none is seen.
     */
    static final class Judged {
        final Answer expected;
        final List<String> differences;
        final Set<String> asked = new LinkedHashSet<>();
        private final boolean again;

        Judged(Answer expected, List<String> differences) {
            this(expected, differences, false);
        }

        private Judged(Answer expected, List<String> differences, boolean again) {
            this.expected = expected;
            this.differences = differences;
            this.again = again;
            // A refusal for a length is held to a bound, the contract's A refusal's figures: an expected one without
            // it is a runner that forgot to bound it.
            if (!expected.isWritten() && LENGTH_NAMES.contains(expected.name()) && expected.bound() == null) {
                differences.add("fault of the reader: it expects " + expected + " with no bound");
            }
        }

        /**
         * The writes of a value read again from a text refused for a constraint on the value, each told to the case's
         * tally as it is asked, so that a runner which reads the text again and writes nothing is seen.
         */
        static Judged again(Answer expected, List<String> differences) {
            return new Judged(expected, differences, true);
        }

        private void asking(String name) {
            asked.add(name);
            if (again) {
                COUNTED.get()[1]++;
            }
        }

        /** A write to a sink that holds {@link #BEFORE}. */
        void write(String name, Consumer<StringBuilder> write) {
            asking(name);
            StringBuilder sink = new StringBuilder(BEFORE);
            Answer answer = answer(() -> write.accept(sink));
            if (answer == null) {
                answer = sink.toString().startsWith(BEFORE) ? Answer.written(sink.substring(BEFORE.length()))
                        : Answer.written("the sink's own text changed: " + sink);
            } else if (!sink.toString().equals(BEFORE)) {
                differences.add(name + " refused, " + answer + ", and appended " + HubSuite.show(sink.toString()));
            }
            judge(name, answer);
        }

        /** A write into a {@code byte[]} at {@link #AT}, answering the index after it. */
        void octets(String name, ToIntFunction<byte[]> write) {
            asking(name);
            byte[] destination = new byte[1100];
            Arrays.fill(destination, (byte) '#');
            int[] end = {-1};
            Answer answer = answer(() -> end[0] = write.applyAsInt(destination));
            if (answer == null) {
                answer = Answer.written(new String(destination, AT, end[0] - AT, StandardCharsets.US_ASCII));
                for (int i = 0; i < destination.length; i++) {
                    if ((i < AT || i >= end[0]) && destination[i] != '#') {
                        differences.add(name + " wrote outside the text it answered, at " + i);
                        break;
                    }
                }
            } else {
                for (byte b : destination) {
                    if (b != '#') {
                        differences.add(name + " refused, " + answer + ", and wrote into the destination");
                        break;
                    }
                }
            }
            judge(name, answer);
        }

        /** The check of a write, true exactly where the write succeeds. */
        void check(String name, boolean writable) {
            asking(name);
            if (writable != expected.isWritten()) {
                differences.add(HubSuite.differs(name, expected.isWritten(), writable));
            }
        }

        private void judge(String name, Answer answer) {
            if (expected.isWritten()) {
                if (!answer.isWritten()) {
                    differences.add(name + " refused, " + answer + ", expected " + expected);
                } else if (!answer.text().equals(expected.text())) {
                    differences.add(HubSuite.differs(name, expected.text(), answer.text()));
                }
            } else if (answer.isWritten()) {
                differences.add(name + " wrote " + answer + ", expected " + expected);
            } else if (answer.kind() != expected.kind() || !answer.name().equals(expected.name())
                    || expected.count() != null && differs(expected.count(), answer.count())
                    || expected.bound() != null && !expected.bound().equals(answer.bound())) {
                differences.add(name + " refused, " + answer + ", expected " + expected);
            }
        }

        /**
         * A fault of the reader for each of {@code names} that no write of this value asked: the entry points a parser
         * has for the value, so that a runner which leaves one out fails.
         */
        void require(List<String> names) {
            for (String name : names) {
                if (!asked.contains(name)) {
                    differences.add("fault of the reader: it asked no " + name);
                }
            }
        }
    }

    private static final ThreadLocal<int[]> COUNTED = ThreadLocal.withInitial(() -> new int[2]);

    /** Begins a case's tally of the counts compared and of the writes again. */
    static void begin() {
        COUNTED.get()[0] = 0;
        COUNTED.get()[1] = 0;
    }

    private static final java.util.concurrent.atomic.AtomicInteger UNREAD = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Tells that the case's text, refused for a constraint on the value, is refused as {@code refusal} states when
     * read again without it, so that no read gives the value and no write is asked of it. The suite's runner holds
     * the number of such texts over the whole suite to its own figure at the pin ({@link #unreadSince}), so that a
     * runner which tells this of a text it read nothing of, or read under the wrong options, fails.
     */
    static void unread(Refusal refusal) {
        java.util.Objects.requireNonNull(refusal, "refusal");
        if (refusal.reason() == null && refusal.constraint() == null) {
            throw new IllegalArgumentException("a refusal of a read again holds a reason or a constraint");
        }
        COUNTED.get()[1]++;
        UNREAD.incrementAndGet();
    }

    private static final java.util.concurrent.atomic.AtomicInteger JUDGED = new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.concurrent.atomic.AtomicInteger READ_BACK =
            new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Tells that a case's {@code written}, written by the parsers of one set of options, is read back by them. The
     * suite's runner holds the number over the whole suite to its own figure at the pin ({@link #readBackSince}), so
     * that a runner which writes {@code written} and reads nothing back fails.
     */
    static void readBack() {
        READ_BACK.incrementAndGet();
    }

    /** The texts written read back since {@link #beginUnread}. */
    static int readBackSince() {
        return READ_BACK.get();
    }

    /**
     * Begins the suite's tallies of the texts read again and refused, of the texts written read back, and of the cases
     * judged with the reader's own faults ({@link #judged}).
     */
    static void beginUnread() {
        UNREAD.set(0);
        READ_BACK.set(0);
        JUDGED.set(0);
    }

    /** The cases judged through {@link #judged} since {@link #beginUnread}: every case run, or a self-check is lost. */
    static int judgedSince() {
        return JUDGED.get();
    }

    /** The texts read again and refused since {@link #beginUnread}. */
    static int unreadSince() {
        return UNREAD.get();
    }

    /**
     * Whether a refusal's count is other than the case's, counting the comparison, so that a case that states a
     * count is seen to have had it compared ({@link #compared}).
     */
    static boolean differs(Long expected, Long actual) {
        COUNTED.get()[0]++;
        return !expected.equals(actual);
    }

    /** The counts compared since {@link #begin}. */
    static int compared() {
        return COUNTED.get()[0];
    }

    /**
     * A case's judgement with the reader's own faults added: a refusal that states a count whose count no entry point
     * compared.
     */
    static List<String> judged(Case c, java.util.function.Supplier<List<String>> judge) {
        JUDGED.incrementAndGet();
        begin();
        List<String> differences = new ArrayList<>(judge.get());
        Refusal refused = c.refused();
        if (refused != null && refused.count() != null && compared() == 0) {
            differences.add("fault of the reader: it compared no count");
        }
        boolean due = c.value() == null && refused != null && refused.constraint() != null
                && !HubSuite.LENGTHS.contains(refused.constraint());
        if (due && COUNTED.get()[1] == 0) {
            differences.add("fault of the reader: it wrote nothing again of a text refused for "
                    + refused.constraint());
        }
        return differences;
    }

    /**
     * What {@code write} was refused for, by the library's exception or by a caller's refusal of {@link Answering},
     * or null where it wrote. Anything else it throws is the case's failure, and is thrown.
     */
    static Answer answer(Runnable write) {
        try {
            write.run();
            return null;
        } catch (Answered e) {
            return e.answer;
        } catch (DateTimeTextException e) {
            return Answer.refused(Kind.UNWRITABLE, e.reason().name(), null);
        } catch (SpanTextException e) {
            return Answer.refused(Kind.UNWRITABLE, e.reason().name(), null);
        } catch (EpochSecondsTextException e) {
            return Answer.refused(Kind.UNWRITABLE, e.reason().name(), null);
        } catch (DateTimeSyntaxException e) {
            return Answer.refused(Kind.SYNTAX, e.reason().name(), null);
        } catch (SpanSyntaxException e) {
            return Answer.refused(Kind.SYNTAX, e.reason().name(), null);
        } catch (DateTimeLimitException e) {
            return limit(e.limit(), e.bound());
        } catch (SpanLimitException e) {
            return limit(e.limit(), e.bound());
        } catch (DateConstraintException e) {
            return Answer.refused(Kind.CONSTRAINT, e.constraint().name(), null);
        } catch (TimeConstraintException e) {
            return Answer.refused(Kind.CONSTRAINT, e.constraint().name(), null);
        } catch (DateTimeConstraintException e) {
            return Answer.refused(Kind.CONSTRAINT, e.constraint().name(), null);
        } catch (DurationConstraintException e) {
            return constraint(e.constraint(), e.count(), e.bound());
        } catch (PeriodConstraintException e) {
            return constraint(e.constraint(), e.count(), e.bound());
        } catch (EpochSecondsConstraintException e) {
            return constraint(e.constraint(), e.count(), e.bound());
        }
    }

    /** A constraint refusal, and of a length its count and its bound, which the exception answers for a length alone. */
    private static Answer constraint(Enum<?> constraint, long count, long bound) {
        boolean length = LENGTH_NAMES.contains(constraint.name());
        return Answer.refused(Kind.CONSTRAINT, constraint.name(), count < 0 ? null : count, length ? bound : null);
    }

    /** A limit's refusal, named for its limit, and for its figure too where that is not the one the README states. */
    private static Answer limit(Enum<?> limit, long bound) {
        boolean stated = switch (limit.name()) {
            case "MAGNITUDE" -> bound == Long.MAX_VALUE;
            case "MONTHS_RANGE" -> bound == Integer.MAX_VALUE || bound == Integer.MIN_VALUE;
            case "FRACTION_LENGTH" -> bound == 9;
            default -> false;
        };
        return Answer.refused(Kind.LIMIT, stated ? limit.name() : limit.name() + " at the bound " + bound, null);
    }

    private static RuntimeException answered(Kind kind, Enum<?> name, Long count) {
        return new Answered(Answer.refused(kind, name.name(), count));
    }

    /** A caller's refusal for a length, handed its count and its bound. */
    private static RuntimeException length(Enum<?> constraint, long count, long bound) {
        return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), count, bound));
    }

    /** The caller's write refusals: each answers, as an {@link Answered}, the kind it is and what it is handed. */
    static final class Answering {
        private Answering() {
        }

        static final DateFormat.WriteRefusal DATE = new DateFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, DateFormat format, DateTimeSyntaxException.Reason reason,
                    int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, DateFormat format,
                    DateConstraintException.Constraint constraint, LocalDate bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException unwritable(DateFormat format, DateTimeTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };

        static final TimeFormat.WriteRefusal TIME = new TimeFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, TimeFormat format, DateTimeSyntaxException.Reason reason,
                    int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, TimeFormat format,
                    TimeConstraintException.Constraint constraint, OffsetTime bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, TimeFormat format, long bound) {
                return answered(Kind.CONSTRAINT, TimeConstraintException.Constraint.FRACTION_DIGITS, null);
            }

            @Override
            public RuntimeException limit(CharSequence text, TimeFormat format, DateTimeLimitException.Limit limit,
                    long bound, int index) {
                return new Answered(HubWrites.limit(limit, bound));
            }

            @Override
            public RuntimeException unwritable(TimeFormat format, DateTimeTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };

        static final DateTimeFormat.WriteRefusal DATE_TIME = new DateTimeFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, DateTimeFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException bound(CharSequence text, DateTimeFormat format,
                    DateTimeConstraintException.Constraint constraint, OffsetDateTime bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, DateTimeFormat format, long bound) {
                return answered(Kind.CONSTRAINT, DateTimeConstraintException.Constraint.FRACTION_DIGITS, null);
            }

            @Override
            public RuntimeException limit(CharSequence text, DateTimeFormat format, DateTimeLimitException.Limit limit,
                    long bound, int index) {
                return new Answered(HubWrites.limit(limit, bound));
            }

            @Override
            public RuntimeException unwritable(DateTimeFormat format, DateTimeTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };

        static final DurationFormat.WriteRefusal DURATION = new DurationFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, DurationFormat format, SpanSyntaxException.Reason reason,
                    int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException length(DurationFormat format, DurationConstraintException.Constraint constraint,
                    long count, long bound) {
                return HubWrites.length(constraint, count, bound);
            }

            @Override
            public RuntimeException bound(CharSequence text, DurationFormat format,
                    DurationConstraintException.Constraint constraint, Duration bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException fractionDigits(CharSequence text, DurationFormat format, long bound) {
                return answered(Kind.CONSTRAINT, DurationConstraintException.Constraint.FRACTION_DIGITS, null);
            }

            @Override
            public RuntimeException limit(CharSequence text, DurationFormat format, SpanLimitException.Limit limit,
                    long bound, int index) {
                return new Answered(HubWrites.limit(limit, bound));
            }

            @Override
            public RuntimeException unwritable(DurationFormat format, SpanTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };

        static final PeriodFormat.WriteRefusal PERIOD = new PeriodFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, PeriodFormat format, SpanSyntaxException.Reason reason,
                    int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException length(PeriodFormat format, PeriodConstraintException.Constraint constraint,
                    long count, long bound) {
                return HubWrites.length(constraint, count, bound);
            }

            @Override
            public RuntimeException bound(CharSequence text, PeriodFormat format,
                    PeriodConstraintException.Constraint constraint, Period bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException limit(CharSequence text, PeriodFormat format, SpanLimitException.Limit limit,
                    long bound, int index) {
                return new Answered(HubWrites.limit(limit, bound));
            }

            @Override
            public RuntimeException unwritable(PeriodFormat format, SpanTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };

        static final EpochSecondsFormat.WriteRefusal EPOCH_SECONDS = new EpochSecondsFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, EpochSecondsFormat format,
                    DateTimeSyntaxException.Reason reason, int index) {
                return answered(Kind.SYNTAX, reason, null);
            }

            @Override
            public RuntimeException maxDigits(CharSequence text, EpochSecondsFormat format, long bound, int index) {
                return answered(Kind.SYNTAX, DateTimeSyntaxException.Reason.DIGIT, null);
            }

            @Override
            public RuntimeException length(EpochSecondsFormat format,
                    EpochSecondsConstraintException.Constraint constraint, long count, long bound) {
                return HubWrites.length(constraint, count, bound);
            }

            @Override
            public RuntimeException bound(CharSequence text, EpochSecondsFormat format,
                    EpochSecondsConstraintException.Constraint constraint, long bound) {
                return answered(Kind.CONSTRAINT, constraint, null);
            }

            @Override
            public RuntimeException unwritable(EpochSecondsFormat format, EpochSecondsTextException.Reason reason) {
                return answered(Kind.UNWRITABLE, reason, null);
            }
        };
    }

    /** {@code names}, the options of a case, with {@code left} left out; null where none is left. */
    static Map<String, Object> without(Map<String, Object> options, Set<String> left) {
        if (options == null) {
            return null;
        }
        Map<String, Object> kept = new java.util.TreeMap<>(options);
        kept.keySet().removeAll(left);
        return kept.isEmpty() ? null : kept;
    }

    /**
     * The options of the parser that writes a spelling out of bounds of {@code broken}, a length of the text: a
     * {@code max_length}, set or held by its default, lifted to the {@link #CEILING}, and a {@code min_length} the case
     * sets left out. The contract's A spelling out of bounds.
     */
    static Map<String, Object> lifted(Map<String, Object> options, String broken) {
        if (!broken.equals("max_length")) {
            return without(options, Set.of(broken));
        }
        Map<String, Object> lifted = options == null ? new java.util.TreeMap<>() : new java.util.TreeMap<>(options);
        lifted.put("max_length", java.math.BigInteger.valueOf(CEILING));
        return lifted;
    }

    /** The code points of {@code text}. */
    static long codePoints(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Every name asked, for a runner's own count of what it asked. */
    static List<String> names(Judged... judged) {
        List<String> names = new ArrayList<>();
        for (Judged j : judged) {
            names.addAll(j.asked);
        }
        return names;
    }
}
