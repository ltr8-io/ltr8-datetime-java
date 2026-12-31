package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Each format's members, by the one rule: {@code read} and the host type's simple name for each type the library
 * answers, {@code readString} for the text as given, {@code readValue} for a caller's value function, given at the
 * read; {@code tryRead} of each, {@code isValid}, and {@code write} of each type, of the parts a value function is
 * handed, and of a {@code String}. A builder states the options and the two refusals, and nothing else; a refusal
 * answers the exception to throw, and has no default and no factory of functions.
 */
class FormatSurfaceTest {

    /** A format of the date-time family or of a span: its name, its host type, its value function and its parts. */
    private record Shape(Class<?> format, String host, String value, String parts, String writeHost,
            Set<String> options, Set<String> builder, Set<String> read, Set<String> write) {
    }

    private static final String TIME_PARTS = "int,int,int,int,int,boolean";
    private static final String DATE_TIME_PARTS = "int,int,int," + TIME_PARTS;
    private static final Set<String> BOUNDS = Set.of("min()", "exclusiveMin()", "max()", "exclusiveMax()");

    private static Set<String> bounds(String type, String... more) {
        Set<String> builder = new TreeSet<>(Set.of("min(" + type + ")", "exclusiveMin(" + type + ")",
                "max(" + type + ")", "exclusiveMax(" + type + ")", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"));
        builder.addAll(List.of(more));
        return builder;
    }

    private static Set<String> union(Set<String> members, String... more) {
        Set<String> all = new TreeSet<>(members);
        all.addAll(List.of(more));
        return all;
    }

    @SafeVarargs
    private static Set<String> union(Set<String> members, Set<String>... more) {
        Set<String> all = new TreeSet<>(members);
        for (Set<String> each : more) {
            all.addAll(each);
        }
        return all;
    }

    private static final String DETAIL = "detail(CharSequence,int,int,Reason,int)";

    /** A read refusal's methods of a text, each handed the text and its range, then the format. */
    private static String syntax(String format) {
        return "syntax(CharSequence,int,int," + format + ",Reason,int)";
    }

    private static String bound(String format, String bound) {
        return "bound(CharSequence,int,int," + format + ",Constraint," + bound + ")";
    }

    private static String fractionDigits(String format) {
        return "fractionDigits(CharSequence,int,int," + format + ",long)";
    }

    private static String length(String format) {
        return "length(CharSequence,int,int," + format + ",Constraint,long,long)";
    }

    private static String limit(String format) {
        return "limit(CharSequence,int,int," + format + ",Limit,long,int)";
    }

    /**
     * A write refusal's methods: each is handed text and never the value, then the format, then the reason, the
     * constraint or the limit and the bound broken; {@code length} is handed the format, the constraint, the count
     * and the bound, and {@code unwritable} the format and the reason alone.
     * {@code limit} is of a format with a limit, {@code length} of one with a length, and {@code fractionDigits} of one
     * with that option.
     */
    private static Set<String> writes(String format, String bound, boolean fraction, boolean lengths,
            boolean limit) {
        Set<String> all = new TreeSet<>(List.of("syntax(CharSequence," + format + ",Reason,int)",
                "bound(CharSequence," + format + ",Constraint," + bound + ")",
                "unwritable(" + format + ",Reason)"));
        if (fraction) {
            all.add("fractionDigits(CharSequence," + format + ",long)");
        }
        if (lengths) {
            all.add("length(" + format + ",Constraint,long,long)");
        }
        if (limit) {
            all.add("limit(CharSequence," + format + ",Limit,long,int)");
        }
        return all;
    }

    private static final List<Shape> SHAPES = List.of(
            new Shape(DateFormat.class, "LocalDate", "DateValue", "int,int,int", "LocalDate", BOUNDS,
                    bounds("LocalDate"),
                    Set.of(syntax("DateFormat"), bound("DateFormat", "LocalDate")),
                    writes("DateFormat", "LocalDate", false, false, false)),
            new Shape(TimeFormat.class, "OffsetTime", "TimeValue", TIME_PARTS, "OffsetTime,ZeroOffset",
                    union(union(BOUNDS, "fractionDigits()", "zReading()", "zeroOffset()",
                            "write(StringBuilder,OffsetTime)", "isWritable(LocalTime)",
                            "write(StringBuilder,LocalTime)"), host("LocalTime")),
                    bounds("OffsetTime", "fractionDigits(long)", "zReading(ZReading)", "zeroOffset(ZeroOffset)"),
                    Set.of(syntax("TimeFormat"), bound("TimeFormat", "OffsetTime"), fractionDigits("TimeFormat"),
                            limit("TimeFormat")),
                    writes("TimeFormat", "OffsetTime", true, false, true)),
            new Shape(DateTimeFormat.class, "OffsetDateTime", "DateTimeValue", DATE_TIME_PARTS,
                    "OffsetDateTime,ZeroOffset", union(union(BOUNDS, "fractionDigits()", "zReading()", "zeroOffset()",
                    "write(StringBuilder,OffsetDateTime)"), host("Instant"), Set.of("isWritable(Instant)",
                    "write(StringBuilder,Instant)")),
                    bounds("OffsetDateTime", "fractionDigits(long)", "zReading(ZReading)", "zeroOffset(ZeroOffset)"),
                    Set.of(syntax("DateTimeFormat"), bound("DateTimeFormat", "OffsetDateTime"),
                            fractionDigits("DateTimeFormat"), limit("DateTimeFormat")),
                    writes("DateTimeFormat", "OffsetDateTime", true, false, true)),
            new Shape(DurationFormat.class, "Duration", "DurationValue", "long,int", "Duration",
                    union(union(BOUNDS, "fractionDigits()", "multipleOf()", "minLength()", "maxLength()",
                            "maxLengthCeiling()", "isWritable(long)", "write(StringBuilder,long)"), host("Long")),
                    bounds("Duration", "fractionDigits(long)", "multipleOf(Duration)", "minLength(long)",
                            "maxLength(long)"),
                    Set.of(syntax("DurationFormat"), length("DurationFormat"), bound("DurationFormat", "Duration"),
                            fractionDigits("DurationFormat"), limit("DurationFormat")),
                    writes("DurationFormat", "Duration", true, true, true)),
            new Shape(PeriodFormat.class, "Period", "PeriodValue", "int", "Period",
                    union(union(BOUNDS, "multipleOf()", "minLength()", "maxLength()", "maxLengthCeiling()"), host("Int")),
                    bounds("Period", "multipleOf(Period)", "minLength(long)", "maxLength(long)"),
                    Set.of(syntax("PeriodFormat"), length("PeriodFormat"), bound("PeriodFormat", "Period"),
                            limit("PeriodFormat")),
                    writes("PeriodFormat", "Period", false, true, true)));

    /** The reads of a value function, of the text as given, and the check, as every format has them. */
    private static Set<String> reads(String value) {
        return Set.of("field STANDARD", "builder()", "readValue(CharSequence," + value + ")",
                "readValue(CharSequence,int,int," + value + ")", "readValue(byte[],int,int," + value + ")",
                "readString(CharSequence)", "readString(CharSequence,int,int)", "readString(byte[],int,int)",
                "tryReadValue(CharSequence," + value + ")", "tryReadValue(CharSequence,int,int," + value + ")",
                "tryReadValue(byte[],int,int," + value + ")", "tryReadString(CharSequence)",
                "tryReadString(CharSequence,int,int)", "tryReadString(byte[],int,int)", "isValid(CharSequence)",
                "isValid(CharSequence,int,int)", "isValid(byte[],int,int)", "isWritable(CharSequence)",
                "write(StringBuilder,String)");
    }

    /** The reads of a type the library answers: whole, over a range and of octets, and the try read of each. */
    private static Set<String> host(String host) {
        return Set.of("read" + host + "(CharSequence)", "read" + host + "(CharSequence,int,int)",
                "read" + host + "(byte[],int,int)", "tryRead" + host + "(CharSequence)",
                "tryRead" + host + "(CharSequence,int,int)", "tryRead" + host + "(byte[],int,int)");
    }

    @Test
    void eachFormatHasExactlyTheMembersTheRuleNames() {
        for (Shape shape : SHAPES) {
            Set<String> expected = new TreeSet<>(reads(shape.value()));
            expected.addAll(host(shape.host()));
            expected.addAll(shape.options());
            expected.addAll(Set.of("isWritable(" + shape.host() + ")", "isWritable(" + shape.parts() + ")",
                    "write(StringBuilder," + shape.writeHost() + ")", "write(StringBuilder," + shape.parts() + ")",
                    "write(byte[],int," + shape.parts() + ")"));
            String name = shape.format().getSimpleName();
            assertEquals(expected, PublicSurfaceTest.publicMembers(shape.format()), name);
            assertEquals(shape.builder(), PublicSurfaceTest.publicMembers(nested(shape.format(), "Builder")), name);
            assertEquals(union(shape.read(), "throwing()", DETAIL),
                    PublicSurfaceTest.publicMembers(nested(shape.format(), "ReadRefusal")), name);
            assertEquals(union(shape.write(), "throwing()"),
                    PublicSurfaceTest.publicMembers(nested(shape.format(), "WriteRefusal")), name);
        }
    }

    /**
     * Each host type a format answers has one read and one write in the plain shapes, {@code (CharSequence)T},
     * {@code (CharSequence,int,int)T} and {@code (StringBuilder,T)void}, so that a caller binds every format alike; and
     * every format reads and writes a {@code String} in the same shapes.
     */
    @Test
    void eachHostTypeHasAReadAndAWriteInThePlainShapes() throws Exception {
        record Host(Class<?> format, String name, Class<?> type) {
        }
        List<Host> hosts = List.of(new Host(DateFormat.class, "LocalDate", LocalDate.class),
                new Host(TimeFormat.class, "OffsetTime", OffsetTime.class),
                new Host(TimeFormat.class, "LocalTime", LocalTime.class),
                new Host(DateTimeFormat.class, "OffsetDateTime", OffsetDateTime.class),
                new Host(DateTimeFormat.class, "Instant", Instant.class),
                new Host(DurationFormat.class, "Duration", Duration.class),
                new Host(DurationFormat.class, "Long", long.class),
                new Host(PeriodFormat.class, "Period", Period.class),
                new Host(PeriodFormat.class, "Int", int.class),
                new Host(EpochSecondsFormat.class, "Instant", Instant.class),
                new Host(EpochSecondsFormat.class, "Long", long.class));
        List<Host> all = new java.util.ArrayList<>(hosts);
        for (Class<?> format : List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class, DurationFormat.class,
                PeriodFormat.class, EpochSecondsFormat.class)) {
            all.add(new Host(format, "String", String.class));
        }
        for (Host host : all) {
            String name = host.format().getSimpleName() + " " + host.name();
            assertEquals(host.type(), host.format().getMethod("read" + host.name(), CharSequence.class)
                    .getReturnType(), name);
            assertEquals(host.type(), host.format().getMethod("read" + host.name(), CharSequence.class, int.class,
                    int.class).getReturnType(), name);
            assertEquals(void.class, host.format().getMethod("write", StringBuilder.class, host.type())
                    .getReturnType(), name);
        }
    }

    @Test
    void theCountOfSecondsIsReadAsALongAnInstantAndItsText() throws Exception {
        Set<String> expected = new TreeSet<>(reads("EpochSecondsValue"));
        expected.addAll(host("Long"));
        expected.addAll(host("Instant"));
        expected.addAll(Set.of(
                "isWritable(long)", "isWritable(Instant)", "write(StringBuilder,long)", "write(StringBuilder,Instant)",
                "write(byte[],int,long)",
                "allowLeadingZeros()", "minLength()", "maxLength()", "maxLengthCeiling()", "maxDigits()", "min()",
                "exclusiveMin()", "max()", "exclusiveMax()"));
        assertEquals(expected, PublicSurfaceTest.publicMembers(EpochSecondsFormat.class));
        assertEquals(Set.of("allowLeadingZeros(boolean)", "minLength(long)", "maxLength(long)", "maxDigits(long)",
                "min(long)", "exclusiveMin(long)", "max(long)", "exclusiveMax(long)", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"),
                PublicSurfaceTest.publicMembers(EpochSecondsFormat.Builder.class));
        assertEquals(Set.of(syntax("EpochSecondsFormat"), length("EpochSecondsFormat"),
                bound("EpochSecondsFormat", "long"), "maxDigits(CharSequence,int,int,EpochSecondsFormat,long,int)",
                "throwing()", DETAIL), PublicSurfaceTest.publicMembers(EpochSecondsFormat.ReadRefusal.class));
        assertEquals(Set.of("throwing()", "syntax(CharSequence,EpochSecondsFormat,Reason,int)",
                "maxDigits(CharSequence,EpochSecondsFormat,long,int)",
                "length(EpochSecondsFormat,Constraint,long,long)",
                "bound(CharSequence,EpochSecondsFormat,Constraint,long)", "unwritable(EpochSecondsFormat,Reason)"),
                PublicSurfaceTest.publicMembers(EpochSecondsFormat.WriteRefusal.class));
        assertEquals(long.class, EpochSecondsFormat.class.getMethod("readLong", CharSequence.class).getReturnType());
        assertEquals(OptionalLong.class, EpochSecondsFormat.class.getMethod("tryReadLong", CharSequence.class)
                .getReturnType());
    }

    /**
     * A format is final, made by its builder alone, and holds no host type in its own; each refusal answers an
     * exception, has no default method, and is no functional interface, so that a caller answers each kind itself.
     */
    @Test
    void aFormatIsFinalAndItsRefusalsAnswerAnException() {
        List<Class<?>> formats = List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class, DurationFormat.class,
                PeriodFormat.class, EpochSecondsFormat.class);
        for (Class<?> format : formats) {
            assertTrue(Modifier.isFinal(format.getModifiers()), format::getSimpleName);
            assertEquals(0, format.getTypeParameters().length, format::getSimpleName);
            Class<?> builder = nested(format, "Builder");
            assertTrue(Modifier.isFinal(builder.getModifiers()) && Modifier.isStatic(builder.getModifiers()));
            for (Class<?> type : List.of(format, builder)) {
                for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                    assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
                }
            }
            for (String name : List.of("ReadRefusal", "WriteRefusal")) {
                Class<?> refusal = nested(format, name);
                assertTrue(refusal.isInterface() && !refusal.isAnnotationPresent(FunctionalInterface.class));
                assertEquals(0, refusal.getDeclaredClasses().length, refusal::getName);
                for (Method method : refusal.getDeclaredMethods()) {
                    assertFalse(method.isDefault(), method::toString);
                    if (!Modifier.isStatic(method.getModifiers())) {
                        assertEquals(RuntimeException.class, method.getReturnType(), method::toString);
                        handsItsFormat(format, method);
                    }
                }
            }
        }
    }

    /**
     * The method is handed the format that refused, once, as its own type and never {@code Object}: first, or after
     * the text, and the range of a read; what follows it is the reason, the constraint or the limit, an enum nested in
     * an exception, where the method is of more than one, and then figures, an index and the bound broken, in its own
     * type. No method is handed the value refused.
     */
    private static void handsItsFormat(Class<?> format, Method method) {
        List<Class<?>> types = List.of(method.getParameterTypes());
        int at = types.indexOf(format);
        assertTrue(at == 0 || types.get(0) == CharSequence.class, method::toString);
        assertTrue(at == 0 || at == 1 || at == 3 && types.subList(1, 3).equals(List.of(int.class, int.class)),
                method::toString);
        assertEquals(at, types.lastIndexOf(format), method::toString);
        assertFalse(types.contains(Object.class), method::toString);
        int next = at + 1;
        if (next < types.size() && types.get(next).isEnum()) {
            assertTrue(Throwable.class.isAssignableFrom(types.get(next).getEnclosingClass()), method::toString);
            next++;
        }
        for (Class<?> type : types.subList(next, types.size())) {
            assertTrue(type.isPrimitive() || type.getPackageName().equals("java.time"), method::toString);
        }
    }

    private static Class<?> nested(Class<?> type, String name) {
        for (Class<?> nested : type.getDeclaredClasses()) {
            if (nested.getSimpleName().equals(name)) {
                return nested;
            }
        }
        throw new AssertionError(type.getSimpleName() + " has no " + name);
    }
}
