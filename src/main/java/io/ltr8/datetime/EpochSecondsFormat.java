package io.ltr8.datetime;

import io.ltr8.datetime.DateTimeSyntaxException.Reason;
import io.ltr8.datetime.EpochSecondsConstraintException.Constraint;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a count of seconds from the epoch, 1970-01-01T00:00:00Z, and writes it, under one set of options: from
 * {@link #builder()}. The form is an optional {@code -} and one or more ASCII digits, with no leading zero but
 * {@code 0} itself, unless {@code allowLeadingZeros} is set. Immutable, and as safe to share between threads as the
 * refusals it is built with; safe where it is given none.
 *
 * <p>Leap seconds are not counted, as POSIX counts them. RFC 9651's Date after its {@code @}, and RFC 7519's
 * NumericDate without a fraction, are of this form. A format of {@code allowLeadingZeros(true)},
 * {@code maxDigits(15)} and the widest bounds reads RFC 9651's Date after its {@code @}, its fifteen digits counted by
 * {@link EpochSecondsFormat.Builder#maxDigits}.
 *
 * <p><b>The form is {@code ["-"] 1*DIGIT}</b>: an optional {@code -}, then one or more of {@code 0} to {@code 9}, and
 * nothing else: no {@code +}, no fraction, no exponent, no space, and no leading {@code 0} unless a format allows
 * them ({@link EpochSecondsFormat.Builder#allowLeadingZeros}). {@code -0} is 0. The one reason a text is refused for
 * is {@link DateTimeSyntaxException.Reason#DIGIT}, at the first character where a digit belongs and is not, or, where
 * leading zeros are not allowed, at the character after a {@code 0} that leads more: {@code 007} is refused at index
 * 1. The digits are read by this library, as it reads every other digit.
 *
 * <p><b>The count is held to the years 0000 to 9999 of the other formats</b>, {@code -62167219200} to
 * {@code 253402300799}, and a text naming one outside is refused by an {@link EpochSecondsConstraintException},
 * {@code MIN} or {@code MAX}: {@link EpochSecondsFormat#builder()} makes a format of other bounds, to
 * {@code -999999999999999} and {@code 999999999999999} seconds, the fifteen digits of RFC 9651's {@code sf-integer},
 * some 31.7 million years either side. A count of more digits than a bound reaches is refused for that bound,
 * whatever its digits are, and never wraps; but where {@code maxDigits} is set, a digit past it is refused first, for
 * {@link DateTimeSyntaxException.Reason#DIGIT} at its place, before the bounds are judged.
 *
 * <p><b>A text has at most 64 code points</b>, and a longer one is refused whatever it spells, by an
 * {@link EpochSecondsConstraintException}: leading zeros, where a format allows them, leave a count's text of any
 * length. A format may set another bound, 512 at most, and a write refuses a count whose text is outside the lengths.
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}, as
 * ASCII or UTF-8. It judges the text's length first, against {@code minLength} and {@code maxLength}, in code points,
 * then reads the form, at most {@code maxDigits} digits of it, then judges the count against its lower bound,
 * {@code min} or {@code exclusiveMin}, and its upper, {@code max} or {@code exclusiveMax}: the years 0000 to 9999, a
 * side at a time, unless a bound of that side is given. Each read is named for what it answers: {@link #readLong},
 * the count, which allocates nothing; {@link #readInstant}; {@link #readString}, the text as given; and
 * {@link #readValue(CharSequence, EpochSecondsValue)}, what the caller's value function makes of the count, given at the
 * read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer
 * empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither makes an
 * exception.
 *
 * <p><b>The write rule: a value a read of this format answers, its write writes</b>, on its host type and of the parts
 * its value function is handed, and the text reads back to an equal value; and {@link #readString}, given to
 * {@code write(String)}, is written as read. The one exception is a bound on the text's length: {@code 007} reads under
 * {@code allowLeadingZeros} and {@code minLength(3)}, and its write, {@code 7}, is refused for {@code MIN_LENGTH}.
 *
 * <p>A write appends to a {@link StringBuilder} the count's text, {@code -} before a negative count and its digits with
 * no leading zero, which a read of this format gives back as the same count. It refuses an instant with a fraction of
 * a second first, which the form has no text for, whatever its count; then where that read would refuse the text, its
 * length and its digits among it, through the format's {@link WriteRefusal}, and the sink is then as it was. A write
 * of a {@code String} appends it as given, where a read of it would succeed. A write of the parts also writes into a
 * {@code byte[]}, from an offset, and answers the index after the text, under the same refusals.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class EpochSecondsFormat {

    /**
     * The standard's reading under the library's default bounds, the format of every count of the years 0000 to 9999,
     * of up to 64 code points, with no leading zero: no option set, and the library's refusals.
     */
    public static final EpochSecondsFormat STANDARD = builder().build();

    private static final long NONE = Long.MIN_VALUE;

    private static final EpochSecondsValue<Instant> INSTANT = Instant::ofEpochSecond;
    private static final EpochSecondsValue<Boolean> ADMITTED = seconds -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    private final boolean allowLeadingZeros;
    private final int minLength;
    private final int maxLength;
    /** {@link Integer#MAX_VALUE} where unset, which is no bound but the length's. */
    private final int maxDigits;
    /** Each {@link #NONE} where unset. */
    private final long exclusiveMin;
    private final long exclusiveMax;
    /** The least and the greatest count admitted, the defaults among them, and the constraint that holds each. */
    private final long least;
    private final long greatest;
    private final Constraint lower;
    private final Constraint upper;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private EpochSecondsFormat(Builder builder) {
        this.allowLeadingZeros = builder.allowLeadingZeros;
        this.minLength = Options.minLength(builder.minLength);
        this.maxLength = Options.maxLength(builder.maxLength);
        this.maxDigits = builder.maxDigits == null ? Integer.MAX_VALUE : (int) (long) builder.maxDigits;

        this.exclusiveMin = builder.exclusiveMin == null ? NONE : builder.exclusiveMin;
        this.exclusiveMax = builder.exclusiveMax == null ? NONE : builder.exclusiveMax;
        this.least = builder.least();
        this.greatest = builder.greatest();
        this.lower = builder.exclusiveMin != null ? Constraint.EXCLUSIVE_MIN : Constraint.MIN;
        this.upper = builder.exclusiveMax != null ? Constraint.EXCLUSIVE_MAX : Constraint.MAX;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /**
     * A builder of a count of the years 0000 to 9999, of up to 64 code points, with no leading zero, no other option
     * set, and the library's refusals.
     */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long readLong(CharSequence text) {
        return readLong(text, 0, Formats.length(text));
    }

    /**
     * The count of seconds from the epoch {@code [from, to)} of {@code text} is, if the options admit it. It allocates
     * nothing where the count is admitted.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link DateTimeSyntaxException} or an {@link EpochSecondsConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public long readLong(CharSequence text, int from, int to) {
        long seconds = admitted(Formats.checked(text, from, to), from, to);
        return seconds != NONE ? seconds : refuse(text, from, to);
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public long readLong(byte[] text, int from, int to) {
        long seconds = admitted(Formats.checked(text, from, to), from, to);
        return seconds != NONE ? seconds : refuse(text, from, to);
    }

    /** As {@link #readInstant(CharSequence, int, int)}, of the whole of {@code text}. */
    public Instant readInstant(CharSequence text) {
        return readInstant(text, 0, Formats.length(text));
    }

    /**
     * The instant the count {@code [from, to)} of {@code text} is, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Instant readInstant(CharSequence text, int from, int to) {
        return (Instant) judged(Formats.checked(text, from, to), from, to, INSTANT, READ);
    }

    /** As {@link #readInstant(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Instant readInstant(byte[] text, int from, int to) {
        return (Instant) judged(Formats.checked(text, from, to), from, to, INSTANT, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, EpochSecondsValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, EpochSecondsValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the count {@code [from, to)} of {@code text} is, if the options admit it. The options
     * are judged before {@code value} is called, so a refused count is never made; what it returns or throws is the
     * read's. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, EpochSecondsValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /**
     * As {@link #readValue(CharSequence, int, int, EpochSecondsValue)}, of the octets {@code [from, to)} of
     * {@code text}.
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(byte[] text, int from, int to, EpochSecondsValue<T> value) {
        return (T) judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readLong(CharSequence, int, int)} would read
     * it: judged by every option, and refused as that read refuses it. Under {@code allowLeadingZeros} it keeps its
     * zeros; the count's own text, with none, is what {@link #write(StringBuilder, long)} writes of
     * {@link #readLong}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        readLong(text, from, to);
        return Formats.string(text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public String readString(byte[] text, int from, int to) {
        readLong(text, from, to);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalLong tryReadLong(CharSequence text) {
        return tryReadLong(text, 0, Formats.length(text));
    }

    /**
     * The count {@link #readLong(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public OptionalLong tryReadLong(CharSequence text, int from, int to) {
        long seconds = admitted(Formats.checked(text, from, to), from, to);
        return seconds != NONE ? OptionalLong.of(seconds) : OptionalLong.empty();
    }

    /** As {@link #tryReadLong(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public OptionalLong tryReadLong(byte[] text, int from, int to) {
        long seconds = admitted(Formats.checked(text, from, to), from, to);
        return seconds != NONE ? OptionalLong.of(seconds) : OptionalLong.empty();
    }

    /** As {@link #tryReadInstant(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Instant> tryReadInstant(CharSequence text) {
        return tryReadInstant(text, 0, Formats.length(text));
    }

    /** The instant {@link #readInstant(CharSequence, int, int)} would answer, or empty where it would refuse the text. */
    public Optional<Instant> tryReadInstant(CharSequence text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, INSTANT, QUIET), REFUSED);
    }

    /** As {@link #tryReadInstant(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<Instant> tryReadInstant(byte[] text, int from, int to) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, INSTANT, QUIET), REFUSED);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, EpochSecondsValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, EpochSecondsValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, EpochSecondsValue)} would answer, or empty where it would refuse
     * the text. The refusal is not called. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function answers null
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, EpochSecondsValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /**
     * As {@link #tryReadValue(CharSequence, int, int, EpochSecondsValue)}, of the octets {@code [from, to)} of {@code text}.
     */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, EpochSecondsValue<T> value) {
        return Formats.optional(judged(Formats.checked(text, from, to), from, to, Objects.requireNonNull(value,
                "value"), QUIET), REFUSED);
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return admitted(Formats.checked(text, from, to), from, to) == NONE ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return admitted(Formats.checked(text, from, to), from, to) == NONE ? Optional.empty()
                : Optional.of(Formats.string(text, from, to));
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would answer a count: no refusal is called, and no
     * exception made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return admitted(Formats.checked(text, from, to), from, to) != NONE;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return admitted(Formats.checked(text, from, to), from, to) != NONE;
    }

    /**
     * Whether a write of {@code text} as a {@code String} would succeed: the same answer as {@link #isValid}, since a
     * write of a text writes it as given where the read reads it. It calls neither refusal and makes no exception.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(text);
    }

    /**
     * Whether a write of the count {@code seconds} would succeed: true exactly when the same format's write of it
     * would write it, and false where it would refuse it, for the length of the text it would make, its digits past
     * {@code maxDigits}, or a bound. It calls neither refusal, makes no text, and allocates nothing. Every count a
     * read of this format answers is writable, but where only {@code minLength} refuses its one spelling, which has
     * no leading zero: {@code 007}, read under {@code allowLeadingZeros}, is written {@code 7}.
     */
    public boolean isWritable(long seconds) {
        int length = EpochSecondsGrammar.length(seconds);
        return length >= minLength && length <= maxLength && length - (seconds < 0 ? 1 : 0) <= maxDigits
                && judge(seconds) == null;
    }

    /**
     * Whether a write of {@code instant}'s count would succeed, as {@link #isWritable(long)} answers it: false too for
     * an instant with a fraction of a second, which a count cannot spell.
     *
     * @throws NullPointerException if {@code instant} is null
     */
    public boolean isWritable(Instant instant) {
        Objects.requireNonNull(instant, "instant");
        return instant.getNano() == 0 && isWritable(instant.getEpochSecond());
    }

    /** Whether a count's text may be led by zeros; false unless it is set. */
    public boolean allowLeadingZeros() {
        return allowLeadingZeros;
    }

    /** The least length of a text, in code points, in force: the one given, or 0 unless it is set. */
    public long minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, in force: the one given, or 64 unless it is set. */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The largest {@code maxLength} the builder takes, in code points: 512, eight times the default. A
     * {@link EpochSecondsConstraintException.Constraint#MAX_LENGTH} refusal whose {@code bound()} is the format's
     * {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long maxLengthCeiling() {
        return Options.GREATEST_MAX_LENGTH;
    }

    /** The most digits a count's text may have, or empty where it is unset. */
    public OptionalLong maxDigits() {
        return maxDigits == Integer.MAX_VALUE ? OptionalLong.empty() : OptionalLong.of(maxDigits);
    }

    /**
     * The least count admitted, in force: the one given, or the year 0000's, -62,167,219,200, where no lower bound is
     * set; empty where {@code exclusiveMin} is, which then holds.
     */
    public OptionalLong min() {
        return lower == Constraint.MIN ? OptionalLong.of(least) : OptionalLong.empty();
    }

    /** The count every count admitted is more than, as given, or empty where it is unset. */
    public OptionalLong exclusiveMin() {
        return exclusiveMin == NONE ? OptionalLong.empty() : OptionalLong.of(exclusiveMin);
    }

    /**
     * The greatest count admitted, in force: the one given, or the year 9999's last second, 253,402,300,799, where no
     * upper bound is set; empty where {@code exclusiveMax} is, which then holds.
     */
    public OptionalLong max() {
        return upper == Constraint.MAX ? OptionalLong.of(greatest) : OptionalLong.empty();
    }

    /** The count every count admitted is less than, as given, or empty where it is unset. */
    public OptionalLong exclusiveMax() {
        return exclusiveMax == NONE ? OptionalLong.empty() : OptionalLong.of(exclusiveMax);
    }

    /**
     * Appends the text of {@code seconds}, which {@link #readLong} reads back to the same count.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default an
     *         {@link EpochSecondsConstraintException} for a text whose length, or a count, the options refuse, or a
     *         {@link DateTimeSyntaxException} for a text of more digits than {@code maxDigits}, each handed the text the
     *         write would have appended
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long seconds) {
        Objects.requireNonNull(sink, "sink");
        check(seconds);
        EpochSecondsGrammar.append(sink, seconds);
    }

    /**
     * Writes the count {@code seconds} into {@code destination} from {@code offset}: ASCII octets, as
     * {@link #write(StringBuilder, long)} appends them, under the same refusals.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as the write to a {@code StringBuilder}
     *         refuses
     * @throws IndexOutOfBoundsException if {@code destination} holds too few octets from {@code offset}, before
     *         anything is written
     * @throws NullPointerException if {@code destination} is null
     */
    public int write(byte[] destination, int offset, long seconds) {
        Objects.requireNonNull(destination, "destination");
        check(seconds);
        return EpochSecondsGrammar.write(seconds, destination, offset);
    }

    /**
     * Refuses a count the options refuse: its length, handed the count of its text and no text; then its digits or its
     * bounds, handing the refusal the text the write would have appended, which is spelt only here, where it is
     * refused. {@link EpochSeconds}' writes are {@link #STANDARD}'s through it.
     */
    void check(long seconds) {
        int length = EpochSecondsGrammar.length(seconds);
        int sign = seconds < 0 ? 1 : 0;
        Constraint broken = length < minLength ? Constraint.MIN_LENGTH
                : length > maxLength ? Constraint.MAX_LENGTH : null;
        if (broken == null && length - sign > maxDigits) {
            throw writeRefusal.maxDigits(EpochSecondsGrammar.text(seconds), this, maxDigits, sign + maxDigits);
        }
        if (broken == null) {
            broken = judge(seconds);
        }
        if (broken == Constraint.MIN_LENGTH || broken == Constraint.MAX_LENGTH) {
            throw writeRefusal.length(this, broken, length, bound(broken));
        }
        if (broken != null) {
            throw writeRefusal.bound(EpochSecondsGrammar.text(seconds), this, broken, bound(broken));
        }
    }

    /**
     * Appends the count of {@code instant}'s seconds, which {@link #readInstant} reads back to an equal instant.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link EpochSecondsTextException} for an instant with a fraction of a second, which the form cannot
     *         spell, or what {@link #write(StringBuilder, long)} refuses
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Instant instant) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(instant, "instant");
        if (instant.getNano() != 0) {
            throw writeRefusal.unwritable(this, EpochSecondsTextException.Reason.FRACTION);
        }
        check(instant.getEpochSecond());
        EpochSecondsGrammar.append(sink, instant.getEpochSecond());
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it: under
     * {@code allowLeadingZeros}, with its zeros.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text,
     *         with the reason and the index, or the constraint, the read gives
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        judged(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, WRITE);
        sink.append(text);
    }

    /** The count admitted, or {@link #NONE} where it is refused: no refusal is called, and nothing allocated. */
    private long admitted(Object text, int from, int to) {
        if (Formats.length(text, from, to, minLength, maxLength) != 0) {
            return NONE;
        }
        long scanned = EpochSecondsGrammar.scan(text, from, to, allowLeadingZeros, maxDigits);
        return EpochSecondsGrammar.isRefusal(scanned) || judge(scanned) != null ? NONE : scanned;
    }

    /** The refusal of a text {@link #admitted} refused, which the read refusal answers. */
    private long refuse(Object text, int from, int to) {
        judged(text, from, to, ADMITTED, READ);
        throw new IllegalStateException("a refused count was admitted");
    }

    /**
     * The length, the one scan and the one judgement behind every read and the write of a text: a read throws what
     * the read refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so
     * that it makes no exception.
     */
    private Object judged(Object text, int from, int to, EpochSecondsValue<?> value, int mode) {
        int length = Formats.length(text, from, to, minLength, maxLength);
        if (length != 0) {
            if (mode == QUIET) {
                return REFUSED;
            }
            Constraint broken = length < 0 ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
            long count = Formats.count(text, from, to);
            throw mode == READ ? readRefusal.length(Input.sequence(text), from, to, this, broken, count,
                    bound(broken)) : writeRefusal.length(this, broken, count, bound(broken));
        }
        long scanned = EpochSecondsGrammar.scan(text, from, to, allowLeadingZeros, maxDigits);
        if (EpochSecondsGrammar.isRefusal(scanned)) {
            if (mode == QUIET) {
                return REFUSED;
            }
            int index = EpochSecondsGrammar.index(scanned);
            if (EpochSecondsGrammar.isPastMaxDigits(text, from, to, allowLeadingZeros, maxDigits, index)) {
                throw mode == READ ? readRefusal.maxDigits(Input.sequence(text), from, to, this, maxDigits, index)
                        : writeRefusal.maxDigits((CharSequence) text, this, maxDigits, index);
            }
            throw mode == READ ? readRefusal.syntax(Input.sequence(text), from, to, this, Reason.DIGIT, index)
                    : writeRefusal.syntax((CharSequence) text, this, Reason.DIGIT, index);
        }
        Constraint broken = judge(scanned);
        if (broken == null) {
            return Objects.requireNonNull(value.of(scanned), "the value function answered null");
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        throw mode == READ ? readRefusal.bound(Input.sequence(text), from, to, this, broken, bound(broken))
                : writeRefusal.bound((CharSequence) text, this, broken, bound(broken));
    }

    private Constraint judge(long seconds) {
        if (seconds < least) {
            return lower;
        }
        return seconds > greatest ? upper : null;
    }

    long bound(Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> minLength;
            case MAX_LENGTH -> maxLength;
            case MIN -> least;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> greatest;
            case EXCLUSIVE_MAX -> exclusiveMax;
        };
    }

    /**
     * What a read of a {@link EpochSecondsFormat} throws in place of a count it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. Each method is handed the very
     * sequence the read was given, the same reference, and the range, then the format that refused, then why it
     * refused, and answers the exception to throw, which must not be null; a read of octets hands a view of the same
     * array, made only for the refusal, whose every character is the octet of its value. It is called only where a read
     * refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence must not be retained past the call. No
     * method has a default, so that a refusal answers each kind itself.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a count. {@link #detail} words it. A
         * digit past {@code maxDigits} never arrives here, but at {@link #maxDigits}.
         *
         * @param reason what was wrong, as {@link DateTimeSyntaxException#reason()} says it: {@link Reason#DIGIT}, the
         *         one reason a count is refused for
         * @param index where, as {@link DateTimeSyntaxException#index()} says it: into {@code text}, not the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, EpochSecondsFormat format, Reason reason,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, a run of digits longer than {@code bound}, the
         * format's {@code maxDigits}: the syntax refusal {@link Reason#DIGIT} at {@code index}, the first digit past
         * the bound, which is how the library's refusal states it.
         */
        RuntimeException maxDigits(CharSequence text, int from, int to, EpochSecondsFormat format, long bound,
                int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length in code points, {@code count}, a range of
         * octets counted as UTF-8, is outside the format's lengths: {@code constraint} is {@code MIN_LENGTH} or
         * {@code MAX_LENGTH}, and {@code bound} the length it was held to. The length is judged before the form, so the
         * text may be of any form. The count is counted only here, where the text is refused.
         */
        RuntimeException length(CharSequence text, int from, int to, EpochSecondsFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a count that breaks {@code constraint} of
         * {@code format}, a bound, the first option in judging order it breaks, whose value is {@code bound}: where
         * no bound of that side is set, the one in force, of the year 0000 or 9999. {@code MIN_LENGTH} and
         * {@code MAX_LENGTH} never arrive here, but at {@link #length}.
         */
        RuntimeException bound(CharSequence text, int from, int to, EpochSecondsFormat format,
                Constraint constraint, long bound);

        /**
         * The refusal a format reads with where it is given none: a {@link DateTimeSyntaxException} or an
         * {@link EpochSecondsConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.EPOCH_SECONDS_READ;
        }

        /**
         * What is wrong with {@code [from, to)} of {@code text}, refused for {@code reason} at {@code index}, as
         * {@link DateTimeSyntaxException#detail()} words it.
         */
        static String detail(CharSequence text, int from, int to, Reason reason, int index) {
            Objects.requireNonNull(reason, "reason");
            return EpochSecondsGrammar.detail(text, from, to, index);
        }
    }

    /**
     * What a write of a {@link EpochSecondsFormat} throws in place of a value it refuses: the format is built with one,
     * and throws what it answers. A write refuses where the format's read would refuse the text it would write, and a
     * value the form has no text for. Each method answers the exception to throw, which must not be null; it is called
     * only where a write refuses, and the sink is then as it was. A method is handed text alone, never the value: a
     * write of a {@code String} hands the caller's own text, and a write of a value or of parts hands the text the
     * write would have made, spelt only when the refusal is called. {@link #length} is handed no text, but the count
     * and the bound. A value the form has no text for is handed nothing of the value, only the format and the reason.
     * The library's refusal, {@link #throwing()}, holds nothing of what it is handed. No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}. No write of a value reaches it.
         */
        RuntimeException syntax(CharSequence text, EpochSecondsFormat format, Reason reason, int index);

        /**
         * The exception for {@code text}, a {@code String} written or the text of a count or an instant written, of
         * more digits than {@code bound}, the format's {@code maxDigits}, at {@code index}, the first digit past them.
         */
        RuntimeException maxDigits(CharSequence text, EpochSecondsFormat format, long bound, int index);

        /**
         * The exception for a {@code String} written, or a count or an instant written, whose text's length in code points,
         * {@code count}, is outside the format's lengths: {@code constraint} is {@code MIN_LENGTH} or
         * {@code MAX_LENGTH}, and {@code bound} the length it was held to. It is handed no text, of a {@code String} or
         * of a value: the count and the bound say what a caller needs, and a value's text is not spelt for it.
         */
        RuntimeException length(EpochSecondsFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, written, that breaks {@code constraint} of {@code format}, a bound, whose
         * value is {@code bound}. {@code MIN_LENGTH} and {@code MAX_LENGTH} never arrive here, but at {@link #length}.
         */
        RuntimeException bound(CharSequence text, EpochSecondsFormat format, Constraint constraint, long bound);

        /**
         * The exception for an {@link Instant} that the form has no text for: {@code reason} is {@code FRACTION}, an
         * instant with a fraction of a second. It is handed nothing of the instant. Every count has a text.
         */
        RuntimeException unwritable(EpochSecondsFormat format, EpochSecondsTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link DateTimeSyntaxException}, an
         * {@link EpochSecondsConstraintException} or a {@link EpochSecondsTextException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.EPOCH_SECONDS_WRITE;
        }
    }

    /**
     * The options of an {@link EpochSecondsFormat} and its refusals, each unset or the library's until given but for
     * {@code maxLength}, 64, and the bounds of a side, which are the years 0000 to 9999 until a bound of that side is
     * given; an option given twice is the second.
     */
    public static final class Builder {

        private boolean allowLeadingZeros;
        private Long minLength;
        private Long maxLength;
        private Long maxDigits;
        private Long min;
        private Long exclusiveMin;
        private Long max;
        private Long exclusiveMax;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /**
         * Whether a count's text may be led by zeros: {@code 007} is 7 and {@code -00} is 0 where it is true. False
         * unless it is given, the form's reading, under which a text led by {@code 0} and more is refused for
         * {@link DateTimeSyntaxException.Reason#DIGIT} at the character after that {@code 0}. A write writes no
         * leading zero either way.
         */
        public Builder allowLeadingZeros(boolean allow) {
            this.allowLeadingZeros = allow;
            return this;
        }

        /** The greatest length of a text, in code points: 64 unless it is given, and 1 to 512. */
        public Builder maxLength(long maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /**
         * The most digits a count's text may have: every digit written, leading zeros among them, and the sign not, so
         * that {@code 0000000000000001} has sixteen and {@code -000000000000001} fifteen. Unset unless it is given,
         * which is no bound but the length's, and 1 to 512. A digit past it is refused for
         * {@link DateTimeSyntaxException.Reason#DIGIT} at its place, as the form is read and before the count is
         * judged: under 15, {@code 1000000000000000} is refused at index 15 and {@code -1000000000000000} at 16. A
         * figure above {@code maxLength} is one no text reaches.
         */
        public Builder maxDigits(long maxDigits) {
            this.maxDigits = maxDigits;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(long minLength) {
            this.minLength = minLength;
            return this;
        }

        /** The least count admitted, from {@code -999999999999999} to {@code 999999999999999}. */
        public Builder min(long min) {
            this.min = min;
            return this;
        }

        /** The count every count admitted is more than, within the same. */
        public Builder exclusiveMin(long exclusiveMin) {
            this.exclusiveMin = exclusiveMin;
            return this;
        }

        /** The greatest count admitted, within the same. */
        public Builder max(long max) {
            this.max = max;
            return this;
        }

        /** The count every count admitted is less than, within the same. */
        public Builder exclusiveMax(long exclusiveMax) {
            this.exclusiveMax = exclusiveMax;
            return this;
        }

        /** What a read throws in place of a count it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength}
         *         is less than 1 or greater than 512, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; naming the option, where {@code maxDigits} is given and is less than 1 or greater than
         *         512, or a bound is past {@code -999999999999999} or {@code 999999999999999}; naming the options,
         *         where {@code min} and {@code exclusiveMin} are both set, or {@code max} and {@code exclusiveMax}, or
         *         the bounds, given or by default, admit no count: the lower more than the upper, or the two one count
         *         and either exclusive
         */
        public EpochSecondsFormat build() {
            Options.checkLengths(minLength == null ? 0 : minLength,
                    maxLength == null ? Options.DEFAULT_MAX_LENGTH : maxLength);
            if (maxDigits != null && (maxDigits < 1 || maxDigits > Options.GREATEST_MAX_LENGTH)) {
                throw new IllegalArgumentException("maxDigits " + maxDigits + " is not 1 to "
                        + Options.GREATEST_MAX_LENGTH);
            }
            checkWidest("min", min);
            checkWidest("exclusiveMin", exclusiveMin);
            checkWidest("max", max);
            checkWidest("exclusiveMax", exclusiveMax);
            // A side left unset is the years 0000 to 9999, and is held to the other side as a bound set is.
            Long lowest = min == null && exclusiveMin == null ? Long.valueOf(EpochSecondsGrammar.LEAST_DEFAULT) : min;
            Long highest = max == null && exclusiveMax == null ? Long.valueOf(EpochSecondsGrammar.GREATEST_DEFAULT)
                    : max;
            Options.checkBounds(lowest, exclusiveMin, highest, exclusiveMax, Comparator.<Long>naturalOrder());
            return new EpochSecondsFormat(this);
        }

        private static void checkWidest(String name, Long bound) {
            if (bound != null && (bound < -EpochSecondsGrammar.WIDEST || bound > EpochSecondsGrammar.WIDEST)) {
                throw new IllegalArgumentException(name + " " + bound + " is past " + EpochSecondsGrammar.WIDEST
                        + " seconds from the epoch, either side, the widest a bound may be");
            }
        }

        private long least() {
            return min != null ? min : exclusiveMin != null ? exclusiveMin + 1 : EpochSecondsGrammar.LEAST_DEFAULT;
        }

        private long greatest() {
            return max != null ? max : exclusiveMax != null ? exclusiveMax - 1 : EpochSecondsGrammar.GREATEST_DEFAULT;
        }
    }
}
