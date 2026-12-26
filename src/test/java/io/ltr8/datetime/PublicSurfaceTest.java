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
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PublicSurfaceTest {

    private static final Set<String> STATIC_ENTRY = Set.of("parse(CharSequence)", "parse(CharSequence,int,int)",
            "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "isValid(CharSequence)",
            "isValid(CharSequence,int,int)", "parse(byte[],int,int)", "isValid(byte[],int,int)", "parser()");
    private static final String TIME_FIELDS = "int,int,int,int,int,boolean";
    private static final String DATE_TIME_FIELDS = "int,int,int," + TIME_FIELDS;
    private static final List<Class<?>> FORMATTED = List.of(Dates.class, Times.class, DateTimes.class,
            Durations.class, Periods.class);

    /** The name each format's types share: {@code Date} of {@code DateValue}, {@code DateRefusal} and the rest. */
    private static String format(Class<?> type) {
        return type.getSimpleName().substring(0, type.getSimpleName().length() - 1);
    }

    /** The fields its value function receives, as {@link #publicMembers} names their types. */
    private static String fields(Class<?> type) {
        return type == Dates.class ? "int,int,int" : type == Times.class ? TIME_FIELDS
                : type == DateTimes.class ? DATE_TIME_FIELDS : type == Durations.class ? "long,int" : "int";
    }

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Path dir = root().resolve(Dates.class.getPackageName().replace('.', '/'));
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String simple = name.substring(0, name.length() - ".class".length());
                if (accessible(Class.forName(Dates.class.getPackageName() + "." + simple))) {
                    exported.add(simple);
                }
            }
        }
        assertEquals(new TreeSet<>(Set.of("Dates", "Times", "DateTimes", "DateParser", "DateParser$Builder",
                "TimeParser", "TimeParser$Builder", "DateTimeParser", "DateTimeParser$Builder",
                "DateTimeSyntaxException", "DateTimeSyntaxException$Reason", "DateConstraintException",
                "DateConstraintException$Constraint", "TimeConstraintException", "TimeConstraintException$Constraint",
                "DateTimeConstraintException", "DateTimeConstraintException$Constraint", "DateTimeTextException",
                "DateTimeTextException$Reason", "Durations", "Periods", "DurationParser", "DurationParser$Builder",
                "PeriodParser", "PeriodParser$Builder", "SpanSyntaxException", "SpanSyntaxException$Reason",
                "DurationConstraintException", "DurationConstraintException$Constraint", "PeriodConstraintException",
                "PeriodConstraintException$Constraint", "SpanTextException", "SpanTextException$Reason", "DateValue",
                "DateRefusal", "TimeValue", "TimeRefusal", "DateTimeValue", "DateTimeRefusal", "DurationValue",
                "DurationRefusal", "PeriodValue", "PeriodRefusal", "DateRefusal$SyntaxFunction",
                "DateRefusal$ConstraintFunction", "TimeRefusal$SyntaxFunction", "TimeRefusal$ConstraintFunction",
                "DateTimeRefusal$SyntaxFunction", "DateTimeRefusal$ConstraintFunction", "DurationRefusal$SyntaxFunction",
                "DurationRefusal$LengthFunction", "DurationRefusal$ConstraintFunction", "PeriodRefusal$SyntaxFunction",
                "PeriodRefusal$LengthFunction", "PeriodRefusal$ConstraintFunction", "DateTimeParserException",
                "DateTimeLimitException", "DateTimeLimitException$Limit", "SpanParserException", "SpanLimitException",
                "SpanLimitException$Limit", "TimeRefusal$LimitFunction", "DateTimeRefusal$LimitFunction",
                "DurationRefusal$LimitFunction", "PeriodRefusal$LimitFunction", "ZReading", "ZeroOffset", "EpochSeconds",
                "EpochSecondsParser", "EpochSecondsParser$Builder", "EpochSecondsConstraintException",
                "EpochSecondsConstraintException$Constraint", "EpochSecondsValue", "EpochSecondsRefusal",
                "EpochSecondsRefusal$SyntaxFunction", "EpochSecondsRefusal$LengthFunction",
                "EpochSecondsRefusal$ConstraintFunction", "DateFormat", "DateFormat$Builder", "DateFormat$ReadRefusal",
                "DateFormat$WriteRefusal", "TimeFormat", "TimeFormat$Builder", "TimeFormat$ReadRefusal",
                "TimeFormat$WriteRefusal", "DateTimeFormat", "DateTimeFormat$Builder", "DateTimeFormat$ReadRefusal",
                "DateTimeFormat$WriteRefusal", "DurationFormat", "DurationFormat$Builder", "DurationFormat$ReadRefusal",
                "DurationFormat$WriteRefusal", "PeriodFormat", "PeriodFormat$Builder", "PeriodFormat$ReadRefusal",
                "PeriodFormat$WriteRefusal", "EpochSecondsFormat", "EpochSecondsFormat$Builder",
                "EpochSecondsFormat$ReadRefusal", "EpochSecondsFormat$WriteRefusal")), exported);
    }

    @Test
    void theStaticEntriesHaveExactlyTheSettledMembers() {
        for (Class<?> type : FORMATTED) {
            String value = type == Dates.class ? "LocalDate" : type == Times.class ? "OffsetTime"
                    : type == DateTimes.class ? "OffsetDateTime" : type == Durations.class ? "Duration" : "Period";
            boolean offset = type == Times.class || type == DateTimes.class;
            Set<String> expected = union(STATIC_ENTRY, "text(" + value + (offset ? ",ZeroOffset)" : ")"),
                    "writeText(" + fields(type) + (offset ? ",ZReading" : "") + ",byte[],int)");
            if (type == Times.class || type == DateTimes.class || type == Periods.class) {
                expected.add("of(" + fields(type) + ")");
            }
            assertEquals(expected, publicMembers(type), type::getSimpleName);
            for (Method method : type.getDeclaredMethods()) {
                assertTrue(Modifier.isStatic(method.getModifiers()), method::toString);
            }
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    /** A count of seconds is read three ways, each in every form a read of the other formats has. */
    @Test
    void theCountOfSecondsHasExactlyTheSettledMembers() {
        Set<String> reads = new TreeSet<>();
        for (String answer : List.of("", "Long", "Text")) {
            reads.addAll(Set.of("parse" + answer + "(CharSequence)", "parse" + answer + "(CharSequence,int,int)",
                    "parse" + answer + "(byte[],int,int)", "tryParse" + answer + "(CharSequence)",
                    "tryParse" + answer + "(CharSequence,int,int)"));
        }
        reads.addAll(Set.of("isValid(CharSequence)", "isValid(CharSequence,int,int)", "isValid(byte[],int,int)"));
        assertEquals(union(reads, "parser()", "text(long)", "text(Instant)", "writeText(long,byte[],int)",
                "dateTime(long)"), publicMembers(EpochSeconds.class));
        for (Method method : EpochSeconds.class.getDeclaredMethods()) {
            assertTrue(Modifier.isStatic(method.getModifiers()), method::toString);
        }
        for (Constructor<?> constructor : EpochSeconds.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
        }
        assertEquals(union(reads, "field ANY", "violation(long)", "allowLeadingZeros()", "minLength()", "maxLength()",
                "maxDigits()", "min()", "exclusiveMin()", "max()", "exclusiveMax()"),
                publicMembers(EpochSecondsParser.class));
        assertEquals(Set.of("allowLeadingZeros(boolean)", "minLength(int)", "maxLength(int)", "maxDigits(int)", "min(long)",
                "exclusiveMin(long)", "max(long)", "exclusiveMax(long)",
                "reading(EpochSecondsValue,EpochSecondsRefusal)", "build()"),
                publicMembers(EpochSecondsParser.Builder.class));
        assertEquals(long.class, accessor(EpochSeconds.class, "parseLong", CharSequence.class).getReturnType());
        assertEquals(OptionalLong.class, accessor(EpochSeconds.class, "tryParseLong", CharSequence.class)
                .getReturnType());
        assertEquals(String.class, accessor(EpochSeconds.class, "parseText", CharSequence.class).getReturnType());
        assertEquals(Instant.class, accessor(EpochSeconds.class, "parse", CharSequence.class).getReturnType());
        for (String bound : List.of("min", "exclusiveMin", "max", "exclusiveMax")) {
            assertEquals(OptionalLong.class, accessor(EpochSecondsParser.class, bound).getReturnType(), bound);
        }
        assertEquals(OptionalInt.class, accessor(EpochSecondsParser.class, "maxDigits").getReturnType());

        assertEquals(Set.of("of(long)"), publicMembers(EpochSecondsValue.class));
        String syntax = "syntax(CharSequence,int,int,Reason,int)";
        String length = "length(CharSequence,int,int,Constraint,int)";
        String constraint = "constraint(CharSequence,int,int,EpochSecondsParser,Constraint,long)";
        assertEquals(Set.of(syntax, length, constraint, "throwing()", "detail(CharSequence,int,int,Reason,int)",
                "of(SyntaxFunction,LengthFunction,ConstraintFunction)"), publicMembers(EpochSecondsRefusal.class));
        for (Class<?> function : EpochSecondsRefusal.class.getDeclaredClasses()) {
            assertTrue(function.isInterface() && function.isAnnotationPresent(FunctionalInterface.class));
            assertEquals(Set.of(switch (function.getSimpleName()) {
                case "SyntaxFunction" -> syntax;
                case "LengthFunction" -> length;
                default -> constraint;
            }), publicMembers(function), function::getName);
        }
        assertEquals(3, EpochSecondsRefusal.class.getDeclaredClasses().length);
        assertTrue(EpochSecondsValue.class.isInterface()
                && EpochSecondsValue.class.isAnnotationPresent(FunctionalInterface.class));
        assertTrue(EpochSecondsRefusal.class.isInterface()
                && !EpochSecondsRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : EpochSecondsRefusal.class.getDeclaredMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
        // The syntax refusal is the date-time family's, so the reason's type is that of every other.
        assertEquals(DateTimeSyntaxException.Reason.class, EpochSecondsRefusal.SyntaxFunction.class
                .getMethods()[0].getParameterTypes()[3]);
        for (Method method : EpochSeconds.class.getDeclaredMethods()) {
            assertTrue(Arrays.stream(method.getParameterTypes()).noneMatch(type -> type == EpochSecondsValue.class
                    || type == EpochSecondsRefusal.class), method::toString);
        }
        for (Method method : EpochSecondsParser.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers())) {
                assertTrue(Arrays.stream(method.getParameterTypes()).noneMatch(type -> type == EpochSecondsValue.class
                        || type == EpochSecondsRefusal.class), method::toString);
            }
        }
    }

    @Test
    void theParsersHaveExactlyTheSettledMembers() {
        Set<String> common = Set.of("field ANY", "parse(CharSequence)", "parse(CharSequence,int,int)",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "isValid(CharSequence)",
                "isValid(CharSequence,int,int)", "parse(byte[],int,int)", "isValid(byte[],int,int)", "min()",
                "exclusiveMin()", "max()", "exclusiveMax()");
        assertEquals(union(common, "violation(LocalDate)"), publicMembers(DateParser.class));
        assertEquals(union(common, "violation(OffsetTime)", "fractionDigits()", "zReading()"),
                publicMembers(TimeParser.class));
        assertEquals(union(common, "violation(OffsetDateTime)", "fractionDigits()", "zReading()"),
                publicMembers(DateTimeParser.class));
        assertEquals(union(common, "violation(Duration)", "fractionDigits()", "multipleOf()",
                "minLength()", "maxLength()"),
                publicMembers(DurationParser.class));
        assertEquals(union(common, "violation(Period)", "multipleOf()", "minLength()",
                "maxLength()"),
                publicMembers(PeriodParser.class));
        assertEquals(Set.of("min(LocalDate)", "exclusiveMin(LocalDate)", "max(LocalDate)", "exclusiveMax(LocalDate)",
                "reading(DateValue,DateRefusal)", "build()"), publicMembers(DateParser.Builder.class));
        assertEquals(Set.of("min(OffsetTime)", "exclusiveMin(OffsetTime)", "max(OffsetTime)",
                "exclusiveMax(OffsetTime)", "fractionDigits(int)", "zReading(ZReading)", "reading(TimeValue,TimeRefusal)",
                "build()"),
                publicMembers(TimeParser.Builder.class));
        assertEquals(Set.of("min(OffsetDateTime)", "exclusiveMin(OffsetDateTime)", "max(OffsetDateTime)",
                "exclusiveMax(OffsetDateTime)", "fractionDigits(int)", "zReading(ZReading)",
                "reading(DateTimeValue,DateTimeRefusal)",
                "build()"), publicMembers(DateTimeParser.Builder.class));
        assertEquals(Set.of("min(Duration)", "exclusiveMin(Duration)", "max(Duration)", "exclusiveMax(Duration)",
                "fractionDigits(int)", "multipleOf(Duration)", "minLength(int)", "maxLength(int)",
                "reading(DurationValue,DurationRefusal)", "build()"), publicMembers(DurationParser.Builder.class));
        assertEquals(Set.of("min(Period)", "exclusiveMin(Period)", "max(Period)", "exclusiveMax(Period)",
                "multipleOf(Period)", "minLength(int)", "maxLength(int)", "reading(PeriodValue,PeriodRefusal)",
                "build()"), publicMembers(PeriodParser.Builder.class));
    }

    @Test
    void theCallersFunctionsHaveExactlyTheSettledMembers() throws Exception {
        for (Class<?> type : FORMATTED) {
            String format = format(type);
            String parser = format + "Parser";
            Class<?> value = Class.forName(Dates.class.getPackageName() + "." + format + "Value");
            Class<?> refusal = Class.forName(Dates.class.getPackageName() + "." + format + "Refusal");
            assertEquals(Set.of("of(" + fields(type) + ")"), publicMembers(value), format);
            String syntax = "syntax(CharSequence,int,int,Reason,int)";
            String constraint = "constraint(CharSequence,int,int," + parser + ",Constraint," + fields(type) + ")";
            String length = "length(CharSequence,int,int,Constraint,int)";
            boolean span = type == Durations.class || type == Periods.class;
            // A date meets no limit; a time's and a date-time's figure is an int, a span's a long.
            boolean limited = type != Dates.class;
            String limit = "limit(CharSequence,int,int,Limit," + (span ? "long" : "int") + ",int)";
            Set<String> answers = union(Set.of(syntax, constraint, "throwing()",
                    "detail(CharSequence,int,int,Reason,int)", span
                            ? "of(SyntaxFunction,LengthFunction,ConstraintFunction,LimitFunction)"
                            : limited ? "of(SyntaxFunction,ConstraintFunction,LimitFunction)"
                            : "of(SyntaxFunction,ConstraintFunction)"));
            if (span) {
                answers.add(length);
            }
            if (limited) {
                answers.add(limit);
            }
            assertEquals(answers, publicMembers(refusal), format);
            for (Class<?> function : refusal.getDeclaredClasses()) {
                assertTrue(function.isInterface() && function.isAnnotationPresent(FunctionalInterface.class), format);
                assertEquals(Set.of(switch (function.getSimpleName()) {
                    case "SyntaxFunction" -> syntax;
                    case "LengthFunction" -> length;
                    case "LimitFunction" -> limit;
                    default -> constraint;
                }), publicMembers(function), function::getName);
            }
            assertEquals(2 + (span ? 1 : 0) + (limited ? 1 : 0), refusal.getDeclaredClasses().length, format);
            assertTrue(value.isInterface() && value.isAnnotationPresent(FunctionalInterface.class), format);
            assertTrue(refusal.isInterface() && !refusal.isAnnotationPresent(FunctionalInterface.class), format);
            for (Method method : refusal.getDeclaredMethods()) {
                assertFalse(method.isDefault(), method::toString);
            }
        }
    }

    /**
     * A caller's two functions are bound by a builder's {@code reading} alone: no read takes them, and no reader binds
     * them.
     */
    @Test
    void noReadTakesAFunctionAndNoReaderBindsThem() throws Exception {
        for (Class<?> type : FORMATTED) {
            String format = format(type);
            Class<?> parser = Class.forName(Dates.class.getPackageName() + "." + format + "Parser");
            Set<Class<?>> functions = Set.of(
                    Class.forName(Dates.class.getPackageName() + "." + format + "Value"),
                    Class.forName(Dates.class.getPackageName() + "." + format + "Refusal"));
            for (Class<?> reads : List.of(type, parser)) {
                for (Method method : reads.getDeclaredMethods()) {
                    if (Modifier.isPublic(method.getModifiers())) {
                        assertTrue(Arrays.stream(method.getParameterTypes()).noneMatch(functions::contains),
                                method::toString);
                    }
                }
            }
            assertThrows(ClassNotFoundException.class,
                    () -> Class.forName(Dates.class.getPackageName() + "." + format + "Reader"));
        }
    }

    @Test
    void nothingButTheStaticEntriesMakesAParserOrAnException() {
        for (Class<?> type : List.of(DateParser.class, DateParser.Builder.class, TimeParser.class,
                TimeParser.Builder.class, DateTimeParser.class, DateTimeParser.Builder.class,
                DateTimeSyntaxException.class, DateConstraintException.class, TimeConstraintException.class,
                DateTimeConstraintException.class, DateTimeTextException.class, DurationParser.class,
                DurationParser.Builder.class, PeriodParser.class, PeriodParser.Builder.class, SpanSyntaxException.class,
                DurationConstraintException.class, PeriodConstraintException.class, SpanTextException.class,
                DateTimeParserException.class, DateTimeLimitException.class, SpanParserException.class,
                SpanLimitException.class, EpochSeconds.class, EpochSecondsParser.class, EpochSecondsParser.Builder.class,
                EpochSecondsConstraintException.class)) {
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
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(EpochSecondsConstraintException.class));
        assertEquals(Set.of("reason()"), publicMembers(DateTimeTextException.class));
        assertEquals(Set.of("reason()", "index()", "detail()"), publicMembers(SpanSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(DurationConstraintException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(PeriodConstraintException.class));
        assertEquals(Set.of("reason()"), publicMembers(SpanTextException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMembers(DateTimeLimitException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMembers(SpanLimitException.class));
        assertEquals(int.class, accessor(DateTimeLimitException.class, "bound").getReturnType());
        assertEquals(long.class, accessor(SpanLimitException.class, "bound").getReturnType());
        for (Class<?> type : List.of(DateConstraintException.class, TimeConstraintException.class,
                DateTimeConstraintException.class, DurationConstraintException.class, PeriodConstraintException.class,
                EpochSecondsConstraintException.class)) {
            assertEquals(int.class, accessor(type, "bound").getReturnType(), type.getSimpleName());
        }
        assertEquals(Set.of(), publicMembers(DateTimeParserException.class));
        assertEquals(Set.of(), publicMembers(SpanParserException.class));
        for (Class<?> type : List.of(DateTimeTextException.class, SpanTextException.class,
                DateTimeParserException.class, SpanParserException.class)) {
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
        assertEquals(List.of("YEAR", "OFFSET_SECONDS", "FRACTION"),
                Arrays.stream(DateTimeTextException.Reason.values()).map(Enum::name).toList());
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
        for (Class<?> type : List.of(Dates.class, Times.class, DateTimes.class, DateParser.class,
                DateParser.Builder.class, TimeParser.class, TimeParser.Builder.class, DateTimeParser.class,
                DateTimeParser.Builder.class, DateTimeSyntaxException.class, DateConstraintException.class,
                TimeConstraintException.class, DateTimeConstraintException.class, DateTimeTextException.class,
                Durations.class, Periods.class, DurationParser.class, DurationParser.Builder.class, PeriodParser.class,
                PeriodParser.Builder.class, SpanSyntaxException.class, DurationConstraintException.class,
                PeriodConstraintException.class, SpanTextException.class, DateTimeLimitException.class,
                SpanLimitException.class, EpochSeconds.class, EpochSecondsParser.class, EpochSecondsParser.Builder.class,
                EpochSecondsConstraintException.class)) {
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
        return Path.of(Dates.class.getProtectionDomain().getCodeSource().getLocation().toURI());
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
