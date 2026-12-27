package io.ltr8.datetime;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Each {@code tryRead…} of octets of a format against the read of octets beside it and against the {@code tryRead…}
 * of the text the octets spell: found by their shape, each pair is called on the same range, and the try read is
 * empty exactly where the read refuses, and answers what it answers elsewhere. A value function is a proxy that
 * answers the parts it is handed, so that every read of a value answers what it was handed.
 */
final class OctetTries {

    private OctetTries() {
    }

    /** The {@code tryRead…(byte[], int, int…)} of {@code of}, each a public instance method. */
    static List<Method> of(Class<?> of) {
        List<Method> found = new ArrayList<>();
        for (Method method : of.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (!Modifier.isStatic(method.getModifiers()) && method.getName().startsWith("tryRead")
                    && parameters.length >= 3 && parameters[0] == byte[].class) {
                found.add(method);
            }
        }
        return found;
    }

    /**
     * Where each {@code tryRead…} of octets of {@code format} parts from its read of octets, or from its
     * {@code tryRead…} of the text the octets spell as UTF-8, over {@code [from, to)} of {@code octets}; empty where
     * every one agrees.
     */
    static List<String> differences(Object format, byte[] octets, int from, int to) {
        List<String> differences = new ArrayList<>();
        String text = utf8(octets, from, to);
        for (Method tryRead : of(format.getClass())) {
            Class<?>[] parameters = tryRead.getParameterTypes();
            Object[] arguments = arguments(parameters, octets, from, to);
            String name = format.getClass().getSimpleName() + "." + tryRead.getName() + "(byte[], " + from + ", " + to
                    + ")";
            Object tried = present(invoke(tryRead, format, arguments));
            Object read;
            try {
                read = invoke(format.getClass().getMethod("read" + tryRead.getName().substring("tryRead".length()),
                        parameters), format, arguments);
            } catch (NoSuchMethodException e) {
                differences.add(name + " has no read beside it");
                continue;
            } catch (DateTimeParserException | SpanParserException refused) {
                read = null;
            }
            if (!java.util.Objects.equals(tried, read)) {
                differences.add(name + " answered " + tried + " where the read answered "
                        + (read == null ? "a refusal" : read));
            }
            if (text != null) {
                Class<?>[] ofText = parameters.clone();
                ofText[0] = CharSequence.class;
                Object[] textArguments = arguments.clone();
                textArguments[0] = text;
                textArguments[1] = 0;
                textArguments[2] = text.length();
                Object ofTheText;
                try {
                    ofTheText = present(invoke(format.getClass().getMethod(tryRead.getName(), ofText), format,
                            textArguments));
                } catch (NoSuchMethodException e) {
                    differences.add(name + " has no try read of a CharSequence beside it");
                    continue;
                }
                if (!java.util.Objects.equals(tried, ofTheText)) {
                    differences.add(name + " answered " + tried + " where the try read of the text answered "
                            + ofTheText);
                }
            }
        }
        return differences;
    }

    /** The text {@code [from, to)} of {@code octets} spells as UTF-8, or null where they are not well formed. */
    private static String utf8(byte[] octets, int from, int to) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(octets, from, to - from))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static Object[] arguments(Class<?>[] parameters, byte[] octets, int from, int to) {
        Object[] arguments = new Object[parameters.length];
        arguments[0] = octets;
        arguments[1] = from;
        arguments[2] = to;
        for (int i = 3; i < parameters.length; i++) {
            arguments[i] = handing(parameters[i]);
        }
        return arguments;
    }

    /** A value function of {@code type} that answers the parts it is handed. */
    private static Object handing(Class<?> type) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, parts) -> {
            if (method.getDeclaringClass() == Object.class) {
                return method.getName().equals("equals") ? proxy == parts[0]
                        : method.getName().equals("hashCode") ? System.identityHashCode(proxy) : type.getName();
            }
            return Arrays.asList(parts);
        });
    }

    private static Object present(Object answer) {
        if (answer instanceof Optional<?> optional) {
            return optional.orElse(null);
        }
        if (answer instanceof OptionalLong optional) {
            return optional.isPresent() ? optional.getAsLong() : null;
        }
        if (answer instanceof OptionalInt optional) {
            return optional.isPresent() ? optional.getAsInt() : null;
        }
        throw new AssertionError("a try read answered " + answer);
    }

    private static Object invoke(Method method, Object format, Object[] arguments) {
        try {
            return method.invoke(format, arguments);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException thrown) {
                throw thrown;
            }
            throw new AssertionError(e.getCause());
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }
}
