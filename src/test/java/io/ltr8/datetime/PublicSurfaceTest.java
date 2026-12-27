package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PublicSurfaceTest {

    private static final String TIME_FIELDS = "int,int,int,int,int,boolean";
    private static final String DATE_TIME_FIELDS = "int,int,int," + TIME_FIELDS;
    private static final List<Class<?>> FORMATTED = List.of(DateFormat.class, TimeFormat.class, DateTimeFormat.class,
            DurationFormat.class, PeriodFormat.class);
    private static final String PACKAGE = DateFormat.class.getPackageName();

    /** The name each format's types share: {@code Date} of {@code DateValue}, {@code DateFormat} and the rest. */
    private static String format(Class<?> type) {
        return type.getSimpleName().substring(0, type.getSimpleName().length() - "Format".length());
    }

    /** The fields its value function receives, as {@link #publicMembers} names their types. */
    private static String fields(Class<?> type) {
        return type == DateFormat.class ? "int,int,int" : type == TimeFormat.class ? TIME_FIELDS
                : type == DateTimeFormat.class ? DATE_TIME_FIELDS : type == DurationFormat.class ? "long,int" : "int";
    }

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Path dir = root().resolve(PACKAGE.replace('.', '/'));
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String simple = name.substring(0, name.length() - ".class".length());
                if (accessible(Class.forName(PACKAGE + "." + simple))) {
                    exported.add(simple);
                }
            }
        }
        assertEquals(new TreeSet<>(Set.of("Times", "DateTimes", "DateTimeSyntaxException",
                "DateTimeSyntaxException$Reason", "DateConstraintException", "DateConstraintException$Constraint",
                "TimeConstraintException", "TimeConstraintException$Constraint", "DateTimeConstraintException",
                "DateTimeConstraintException$Constraint", "DateTimeTextException", "DateTimeTextException$Reason",
                "Periods", "SpanSyntaxException", "SpanSyntaxException$Reason",
                "DurationConstraintException", "DurationConstraintException$Constraint", "PeriodConstraintException",
                "PeriodConstraintException$Constraint", "SpanTextException", "SpanTextException$Reason", "DateValue",
                "TimeValue", "DateTimeValue", "DurationValue", "PeriodValue", "DateTimeParserException",
                "DateTimeLimitException", "DateTimeLimitException$Limit", "SpanParserException", "SpanLimitException",
                "SpanLimitException$Limit", "ZReading", "ZeroOffset", "EpochSeconds", "EpochSecondsConstraintException",
                "EpochSecondsConstraintException$Constraint", "EpochSecondsTextException",
                "EpochSecondsTextException$Reason", "EpochSecondsValue", "DateFormat", "DateFormat$Builder",
                "DateFormat$ReadRefusal", "DateFormat$WriteRefusal", "TimeFormat", "TimeFormat$Builder",
                "TimeFormat$ReadRefusal", "TimeFormat$WriteRefusal", "DateTimeFormat", "DateTimeFormat$Builder",
                "DateTimeFormat$ReadRefusal", "DateTimeFormat$WriteRefusal", "DurationFormat", "DurationFormat$Builder",
                "DurationFormat$ReadRefusal", "DurationFormat$WriteRefusal", "PeriodFormat", "PeriodFormat$Builder",
                "PeriodFormat$ReadRefusal", "PeriodFormat$WriteRefusal", "EpochSecondsFormat",
                "EpochSecondsFormat$Builder", "EpochSecondsFormat$ReadRefusal", "EpochSecondsFormat$WriteRefusal")),
                exported);
    }

    /**
     * What is left of the static helpers is what no format does: the value functions of the formats' own reads, and
     * the text of a count past every format's bounds. {@code Dates} and {@code Durations}, left with nothing, are
     * gone, and no read is static.
     */
    @Test
    void theStaticHelpersHoldOnlyWhatNoFormatDoes() {
        assertEquals(Set.of("of(" + TIME_FIELDS + ")"), publicMembers(Times.class));
        assertEquals(Set.of("of(" + DATE_TIME_FIELDS + ")"), publicMembers(DateTimes.class));
        assertEquals(Set.of("of(int)"), publicMembers(Periods.class));
        assertEquals(Set.of("dateTime(long)", "text(long)", "text(Instant)", "writeText(long,byte[],int)"),
                publicMembers(EpochSeconds.class));
        for (Class<?> type : List.of(Times.class, DateTimes.class, Periods.class, EpochSeconds.class)) {
            for (Method method : type.getDeclaredMethods()) {
                assertTrue(Modifier.isStatic(method.getModifiers()), method::toString);
            }
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
            }
        }
        for (String gone : List.of("Dates", "Durations")) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName(PACKAGE + "." + gone), gone);
        }
        assertEquals(Set.of("of(long)"), publicMembers(EpochSecondsValue.class));
        assertTrue(EpochSecondsValue.class.isInterface()
                && EpochSecondsValue.class.isAnnotationPresent(FunctionalInterface.class));
    }

    /**
     * A caller's value function is a functional interface of one method, given to a format's {@code readValue}, and
     * there is no parser, refusal interface of the old kind or reader.
     */
    @Test
    void theValueFunctionsHaveExactlyTheSettledMembersAndNoParserIsLeft() throws Exception {
        for (Class<?> type : FORMATTED) {
            String format = format(type);
            Class<?> value = Class.forName(PACKAGE + "." + format + "Value");
            assertEquals(Set.of("of(" + fields(type) + ")"), publicMembers(value), format);
            assertTrue(value.isInterface() && value.isAnnotationPresent(FunctionalInterface.class), format);
        }
        for (String format : List.of("Date", "Time", "DateTime", "Duration", "Period", "EpochSeconds")) {
            for (String gone : List.of("Parser", "Refusal", "Reader")) {
                assertThrows(ClassNotFoundException.class,
                        () -> Class.forName(PACKAGE + "." + format + gone), format + gone);
            }
        }
    }

    @Test
    void nothingButTheStaticEntriesMakesAFormatOrAnException() {
        for (Class<?> type : List.of(DateFormat.class, DateFormat.Builder.class, TimeFormat.class,
                TimeFormat.Builder.class, DateTimeFormat.class, DateTimeFormat.Builder.class,
                DateTimeSyntaxException.class, DateConstraintException.class, TimeConstraintException.class,
                DateTimeConstraintException.class, DateTimeTextException.class, DurationFormat.class,
                DurationFormat.Builder.class, PeriodFormat.class, PeriodFormat.Builder.class, SpanSyntaxException.class,
                DurationConstraintException.class, PeriodConstraintException.class, SpanTextException.class,
                DateTimeParserException.class, DateTimeLimitException.class, SpanParserException.class,
                SpanLimitException.class, EpochSeconds.class, EpochSecondsFormat.class, EpochSecondsFormat.Builder.class,
                EpochSecondsConstraintException.class, EpochSecondsTextException.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers())
                        || Modifier.isProtected(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    @Test
    void theExceptionsHaveExactlyTheSettledMembers() {
        assertEquals(Set.of("reason()", "index()", "detail()"), publicMembers(DateTimeSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(DateConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(TimeConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(DateTimeConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(EpochSecondsConstraintException.class));
        assertEquals(Set.of("reason()"), publicMembers(DateTimeTextException.class));
        assertEquals(Set.of("reason()", "index()", "detail()"), publicMembers(SpanSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(DurationConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()"), publicMembers(PeriodConstraintException.class));
        assertEquals(Set.of("reason()"), publicMembers(SpanTextException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMembers(DateTimeLimitException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMembers(SpanLimitException.class));
        assertEquals(long.class, accessor(DateTimeLimitException.class, "bound").getReturnType());
        assertEquals(long.class, accessor(SpanLimitException.class, "bound").getReturnType());
        for (Class<?> type : List.of(DateConstraintException.class, TimeConstraintException.class,
                DateTimeConstraintException.class, DurationConstraintException.class, PeriodConstraintException.class,
                EpochSecondsConstraintException.class)) {
            assertEquals(long.class, accessor(type, "bound").getReturnType(), type.getSimpleName());
        }
        assertEquals(Set.of(), publicMembers(DateTimeParserException.class));
        assertEquals(Set.of(), publicMembers(SpanParserException.class));
        assertEquals(Set.of("reason()"), publicMembers(EpochSecondsTextException.class));
        for (Class<?> type : List.of(DateTimeTextException.class, SpanTextException.class,
                EpochSecondsTextException.class, DateTimeParserException.class, SpanParserException.class)) {
            assertEquals(IllegalArgumentException.class, type.getSuperclass(), type::getSimpleName);
        }
    }

    /** Each family's base is sealed and abstract, and permits exactly the kinds its reads throw. */
    @Test
    void eachBasePermitsExactlyItsFamilysKinds() {
        assertBase(DateTimeParserException.class, DateTimeSyntaxException.class, DateConstraintException.class,
                TimeConstraintException.class, DateTimeConstraintException.class, EpochSecondsConstraintException.class,
                DateTimeLimitException.class);
        assertBase(SpanParserException.class, SpanSyntaxException.class, DurationConstraintException.class,
                PeriodConstraintException.class, SpanLimitException.class);
    }

    private static void assertBase(Class<?> base, Class<?>... kinds) {
        assertTrue(base.isSealed() && Modifier.isAbstract(base.getModifiers()), base::getSimpleName);
        assertEquals(Set.of(kinds), Set.of(base.getPermittedSubclasses()), base::getSimpleName);
        for (Class<?> kind : kinds) {
            assertEquals(base, kind.getSuperclass(), kind::getSimpleName);
        }
        for (Constructor<?> constructor : base.getDeclaredConstructors()) {
            assertEquals(0, constructor.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED | Modifier.PRIVATE),
                    constructor::toString);
        }
    }

    private static Method accessor(Class<?> type, String name, Class<?>... parameters) {
        try {
            return type.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            throw new AssertionError(name, e);
        }
    }

    @Test
    void theReasonsAndLimitsAreTheCodesInJudgingOrder() {
        assertEquals(List.of("DIGIT", "SEPARATOR", "OFFSET", "END", "TRAILING", "MONTH", "DAY",
                "HOUR", "MINUTE", "SECOND", "LEAP_SECOND", "OFFSET_HOUR", "OFFSET_MINUTE"),
                Arrays.stream(DateTimeSyntaxException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of("YEAR", "OFFSET_SECONDS"),
                Arrays.stream(DateTimeTextException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of("FRACTION"),
                Arrays.stream(EpochSecondsTextException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of("DIGIT", "DESIGNATOR", "COMPONENT", "ORDER", "END", "TRAILING", "EMPTY"),
                Arrays.stream(SpanSyntaxException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of("FRACTION_LENGTH"),
                Arrays.stream(DateTimeLimitException.Limit.values()).map(Enum::name).toList());
        assertEquals(List.of("FRACTION_LENGTH", "MAGNITUDE", "MONTHS_RANGE"),
                Arrays.stream(SpanLimitException.Limit.values()).map(Enum::name).toList());
        assertEquals(List.of("MAGNITUDE", "DAYS", "MONTHS_RANGE"),
                Arrays.stream(SpanTextException.Reason.values()).map(Enum::name).toList());
    }

    @Test
    void theConstraintsAreTheCodesInJudgingOrder() {
        assertEquals(List.of("MIN", "EXCLUSIVE_MIN", "MAX", "EXCLUSIVE_MAX"),
                Arrays.stream(DateConstraintException.Constraint.values()).map(Enum::name).toList());
        List<String> fractioned = List.of("FRACTION_DIGITS", "MIN", "EXCLUSIVE_MIN", "MAX", "EXCLUSIVE_MAX");
        assertEquals(fractioned, Arrays.stream(TimeConstraintException.Constraint.values()).map(Enum::name).toList());
        assertEquals(fractioned,
                Arrays.stream(DateTimeConstraintException.Constraint.values()).map(Enum::name).toList());
        assertEquals(List.of("MIN_LENGTH", "MAX_LENGTH", "FRACTION_DIGITS", "MIN", "EXCLUSIVE_MIN", "MAX", "EXCLUSIVE_MAX",
                "MULTIPLE_OF"),
                Arrays.stream(DurationConstraintException.Constraint.values()).map(Enum::name).toList());
        assertEquals(List.of("MIN_LENGTH", "MAX_LENGTH", "MIN", "EXCLUSIVE_MIN", "MAX", "EXCLUSIVE_MAX", "MULTIPLE_OF"),
                Arrays.stream(PeriodConstraintException.Constraint.values()).map(Enum::name).toList());
        assertEquals(List.of("MIN_LENGTH", "MAX_LENGTH", "MIN", "EXCLUSIVE_MIN", "MAX", "EXCLUSIVE_MAX"),
                Arrays.stream(EpochSecondsConstraintException.Constraint.values()).map(Enum::name).toList());
    }

    @Test
    void theReadingsOfZAndTheMeaningsOfAZeroOffsetAreTheSettled() {
        assertEquals(List.of("RFC_9557", "RFC_3339"), Arrays.stream(ZReading.values()).map(Enum::name).toList());
        assertEquals(List.of("KNOWN", "UNKNOWN"), Arrays.stream(ZeroOffset.values()).map(Enum::name).toList());
    }

    @Test
    void thePublicClassesAreFinal() {
        for (Class<?> type : List.of(Times.class, DateTimes.class, DateFormat.class,
                DateFormat.Builder.class, TimeFormat.class, TimeFormat.Builder.class, DateTimeFormat.class,
                DateTimeFormat.Builder.class, DateTimeSyntaxException.class, DateConstraintException.class,
                TimeConstraintException.class, DateTimeConstraintException.class, DateTimeTextException.class,
                Periods.class, DurationFormat.class, DurationFormat.Builder.class, PeriodFormat.class,
                PeriodFormat.Builder.class, SpanSyntaxException.class, DurationConstraintException.class,
                PeriodConstraintException.class, SpanTextException.class, DateTimeLimitException.class,
                SpanLimitException.class, EpochSeconds.class, EpochSecondsFormat.class, EpochSecondsFormat.Builder.class,
                EpochSecondsConstraintException.class, EpochSecondsTextException.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone() throws Exception {
        ModuleDescriptor module;
        try (InputStream in = Files.newInputStream(root().resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.datetime", module.name());
        assertEquals(Set.of("io.ltr8.datetime"),
                module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        assertEquals(Set.of("java.base", "io.ltr8.unicode.units"),
                module.requires().stream().map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of ltr8-unicode-units is in this surface, so a caller is not handed the module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }

    private static Path root() throws Exception {
        return Path.of(DateFormat.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static Set<String> union(Set<String> members, String... more) {
        Set<String> all = new TreeSet<>(members);
        all.addAll(List.of(more));
        return all;
    }

    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /** An override, as a constraint exception's {@code getMessage}, is a member of the superclass and adds none. */
    private static boolean overrides(Class<?> type, Method method) {
        try {
            return type.getSuperclass() != null
                    && type.getSuperclass().getMethod(method.getName(), method.getParameterTypes()) != null;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()
                    && !overrides(type, method)) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                members.add("new " + constructor);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                members.add("field " + field.getName());
            }
        }
        return members;
    }
}
