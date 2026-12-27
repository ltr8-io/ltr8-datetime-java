package io.ltr8.datetime;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * What a write of a value is refused for by the library's own refusal, as a test asks it: empty where the write
 * succeeds, the constraint where an option refuses the value, and what else the write throws, thrown. A format's
 * {@code isWritable} answers whether, and not why.
 */
final class Broken {

    private Broken() {
    }

    static Optional<Enum<?>> of(Consumer<StringBuilder> write) {
        try {
            write.accept(new StringBuilder());
            return Optional.empty();
        } catch (DateConstraintException e) {
            return Optional.of(e.constraint());
        } catch (TimeConstraintException e) {
            return Optional.of(e.constraint());
        } catch (DateTimeConstraintException e) {
            return Optional.of(e.constraint());
        } catch (DurationConstraintException e) {
            return Optional.of(e.constraint());
        } catch (PeriodConstraintException e) {
            return Optional.of(e.constraint());
        } catch (EpochSecondsConstraintException e) {
            return Optional.of(e.constraint());
        }
    }
}
