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

    private static String length(String format) {
        return "length(CharSequence,int,int," + format + ",Constraint,long)";
    }

    private static String limit(String format) {
        return "limit(CharSequence,int,int," + format + ",Limit,long,int)";
    }

    /**
     * A write refusal's methods: each is handed what the write was asked to write, a text, a value or the parts, then
     * the format, then the reason, the constraint or the limit; {@code limit} is of a text alone, {@code length} of
     * each input where the format has a length, and {@code unwritable} of the parts where some parts have no text.
     */
    private static Set<String> writes(String format, String host, String parts, boolean unwritableParts,
            boolean lengths, boolean limit) {
        Set<String> all = new TreeSet<>(List.of("syntax(CharSequence," + format + ",Reason,int)",
                "constraint(CharSequence," + format + ",Constraint)", "constraint(" + host + "," + format
                + ",Constraint)", "constraint(" + parts + "," + format + ",Constraint)",
                "unwritable(" + host + "," + format + ",Reason)"));
        if (unwritableParts) {
            all.add("unwritable(" + parts + "," + format + ",Reason)");
        }
        if (lengths) {
            for (String input : List.of("CharSequence", host, parts)) {
                all.add("length(" + input + "," + format + ",Constraint,long)");
            }
        }
        if (limit) {
            all.add("limit(CharSequence," + format + ",Limit,long,int)");
        }
        return all;
    }

    private static final List<Shape> SHAPES = List.of(
            new Shape(DateFormat.class, "LocalDate", "DateValue", "int,int,int", "LocalDate", BOUNDS,
                    bounds("LocalDate"),
                    Set.of(syntax("DateFormat"), "constraint(CharSequence,int,int,DateFormat,Constraint,int,int,int)"),
                    writes("DateFormat", "LocalDate", "int,int,int", true, false, false)),
            new Shape(TimeFormat.class, "OffsetTime", "TimeValue", TIME_PARTS, "OffsetTime,ZeroOffset",
                    union(BOUNDS, "fractionDigits()", "zReading()", "zeroOffset()", "write(StringBuilder,OffsetTime)"),
                    bounds("OffsetTime", "fractionDigits(long)", "zReading(ZReading)", "zeroOffset(ZeroOffset)"),
                    Set.of(syntax("TimeFormat"), "constraint(CharSequence,int,int,TimeFormat,Constraint," + TIME_PARTS
                            + ")", limit("TimeFormat")),
                    writes("TimeFormat", "OffsetTime", TIME_PARTS, true, false, true)),
            new Shape(DateTimeFormat.class, "OffsetDateTime", "DateTimeValue", DATE_TIME_PARTS,
                    "OffsetDateTime,ZeroOffset", union(union(BOUNDS, "fractionDigits()", "zReading()", "zeroOffset()",
                    "write(StringBuilder,OffsetDateTime)"), host("Instant"), Set.of("isWritable(Instant)",
                    "write(StringBuilder,Instant)")),
                    bounds("OffsetDateTime", "fractionDigits(long)", "zReading(ZReading)", "zeroOffset(ZeroOffset)"),
                    Set.of(syntax("DateTimeFormat"), "constraint(CharSequence,int,int,DateTimeFormat,Constraint,"
                            + DATE_TIME_PARTS + ")", limit("DateTimeFormat")),
                    union(writes("DateTimeFormat", "OffsetDateTime", DATE_TIME_PARTS, true, false, true),
                            Set.of("constraint(Instant,DateTimeFormat,Constraint)",
                                    "unwritable(Instant,DateTimeFormat,Reason)"))),
            new Shape(DurationFormat.class, "Duration", "DurationValue", "long,int", "Duration",
                    union(BOUNDS, "fractionDigits()", "multipleOf()", "minLength()", "maxLength()"),
                    bounds("Duration", "fractionDigits(long)", "multipleOf(Duration)", "minLength(long)",
                            "maxLength(long)"),
                    Set.of(syntax("DurationFormat"), length("DurationFormat"),
                            "constraint(CharSequence,int,int,DurationFormat,Constraint,long,int)",
                            limit("DurationFormat")),
                    writes("DurationFormat", "Duration", "long,int", true, true, true)),
            new Shape(PeriodFormat.class, "Period", "PeriodValue", "int", "Period",
                    union(BOUNDS, "multipleOf()", "minLength()", "maxLength()"),
                    bounds("Period", "multipleOf(Period)", "minLength(long)", "maxLength(long)"),
                    Set.of(syntax("PeriodFormat"), length("PeriodFormat"),
                            "constraint(CharSequence,int,int,PeriodFormat,Constraint,int)", limit("PeriodFormat")),
                    writes("PeriodFormat", "Period", "int", false, true, true)));

    /** The reads of a value function, of the text as given, and the check, as every format has them. */
    private static Set<String> reads(String value) {
        return Set.of("field STANDARD", "builder()", "readValue(CharSequence," + value + ")",
                "readValue(CharSequence,int,int," + value + ")", "readValue(byte[],int,int," + value + ")",
                "readString(CharSequence)", "readString(CharSequence,int,int)", "readString(byte[],int,int)",
                "tryReadValue(CharSequence," + value + ")", "tryReadValue(CharSequence,int,int," + value + ")",
                "tryReadString(CharSequence)", "tryReadString(CharSequence,int,int)", "isValid(CharSequence)",
                "isValid(CharSequence,int,int)", "isValid(byte[],int,int)", "write(StringBuilder,String)");
    }

    /** The reads of a type the library answers: whole, over a range, and of octets, and the try read of each. */
    private static Set<String> host(String host) {
        return Set.of("read" + host + "(CharSequence)", "read" + host + "(CharSequence,int,int)",
                "read" + host + "(byte[],int,int)", "tryRead" + host + "(CharSequence)",
                "tryRead" + host + "(CharSequence,int,int)");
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
                new Host(DateTimeFormat.class, "OffsetDateTime", OffsetDateTime.class),
                new Host(DateTimeFormat.class, "Instant", Instant.class),
                new Host(DurationFormat.class, "Duration", Duration.class),
                new Host(PeriodFormat.class, "Period", Period.class),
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
                "allowLeadingZeros()", "minLength()", "maxLength()", "maxDigits()", "min()", "exclusiveMin()", "max()",
                "exclusiveMax()"));
        assertEquals(expected, PublicSurfaceTest.publicMembers(EpochSecondsFormat.class));
        assertEquals(Set.of("allowLeadingZeros(boolean)", "minLength(long)", "maxLength(long)", "maxDigits(long)",
                "min(long)", "exclusiveMin(long)", "max(long)", "exclusiveMax(long)", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"),
                PublicSurfaceTest.publicMembers(EpochSecondsFormat.Builder.class));
        assertEquals(Set.of(syntax("EpochSecondsFormat"), length("EpochSecondsFormat"),
                "constraint(CharSequence,int,int,EpochSecondsFormat,Constraint,long)", "throwing()", DETAIL),
                PublicSurfaceTest.publicMembers(EpochSecondsFormat.ReadRefusal.class));
        Set<String> writes = new TreeSet<>(Set.of("throwing()", "unwritable(Instant,EpochSecondsFormat,Reason)"));
        for (String input : List.of("CharSequence", "long", "Instant")) {
            writes.add("syntax(" + input + ",EpochSecondsFormat,Reason,int)");
            writes.add("constraint(" + input + ",EpochSecondsFormat,Constraint)");
            writes.add("length(" + input + ",EpochSecondsFormat,Constraint,long)");
        }
        assertEquals(writes, PublicSurfaceTest.publicMembers(EpochSecondsFormat.WriteRefusal.class));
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
     * The method is handed the format that refused, once, as its own type and never {@code Object}: after what was
     * read or written, and just before the reason, the constraint or the limit, an enum nested in an exception;
     * what follows it is a figure, an index or a read constraint's fields.
     */
    private static void handsItsFormat(Class<?> format, Method method) {
        Class<?>[] types = method.getParameterTypes();
        int at = List.of(types).indexOf(format);
        assertTrue(at > 0, method::toString);
        assertEquals(at, List.of(types).lastIndexOf(format), method::toString);
        assertFalse(List.of(types).contains(Object.class), method::toString);
        Class<?> next = types[at + 1];
        assertTrue(next.isEnum() && Throwable.class.isAssignableFrom(next.getEnclosingClass()), method::toString);
        for (int i = at + 2; i < types.length; i++) {
            assertTrue(types[i].isPrimitive(), method::toString);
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
