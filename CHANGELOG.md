# Changelog

What each version of `ltr8-datetime` changed. The versions are the project's, the same in every
port.

## Unreleased

### What breaks

A refusal holds nothing of the input, and every refusal method is required
(ltr8-io/ltr8-datetime#33, after ltr8-io/ltr8-io-standards#64). Compile again; where a refusal was
written as a lambda or an anonymous class that left a method to its default, use
`DateRefusal.of(...)` and its siblings, passing `DateRefusal.<T>throwing()::constraint` (or
`::length`) for a kind the caller does not answer itself. A caller that shows the refused text
quotes it itself, with ltr8-unicode-units' `Quote`.

Removed:

- `DateConstraintException.date()`, `TimeConstraintException.time()`,
  `DateTimeConstraintException.dateTime()`, `DurationConstraintException.duration()` and
  `PeriodConstraintException.period()`: the value refused, made from the text.
- `DateTimeTextException.value()` and `SpanTextException.value()`: the value a writer refused.
- The default bodies of `DateRefusal.constraint`, `TimeRefusal.constraint`,
  `DateTimeRefusal.constraint`, `DurationRefusal.length`, `DurationRefusal.constraint`,
  `PeriodRefusal.length` and `PeriodRefusal.constraint`, each now abstract, and
  `@FunctionalInterface` on the five refusal interfaces.

Changed:

- A syntax refusal's message, and `DateTimeSyntaxException.detail()`, `SpanSyntaxException.detail()`
  and each refusal's static `detail(...)`, no longer quote the text, show a character of it or name
  a field it holds: they state what was wrong and the index, as `expected a digit at index 9` or
  `the month at index 5 is outside 01 to 12`. The message is `detail()`.
- A constraint refusal's message states the option and its value alone, as `the date is before
  min 2026-01-01`, and a length refusal's the limit alone, as `the text is longer than maxLength,
  64 code points`.
- A writer's refusal names what the form cannot spell, not the value: `the value has no RFC 3339
  text: its year is outside 0000 to 9999`.

Added: `DateRefusal.of(SyntaxFunction, ConstraintFunction)`, the same on `TimeRefusal` and
`DateTimeRefusal`, and `DurationRefusal.of(SyntaxFunction, LengthFunction, ConstraintFunction)` and
the same on `PeriodRefusal`, each with its nested functional interfaces.

### The first release

It reads and writes the dates and times of RFC 3339, and the durations and periods cut from its
Appendix A. It depends on ltr8-unicode-units 1.0.0, by which it counts a span's code points against
its limits.
