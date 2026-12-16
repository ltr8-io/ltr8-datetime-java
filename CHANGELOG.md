# Changelog

What each version of `ltr8-datetime` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

### What breaks

A trailing `Z` is read as RFC 9557 section 2.2 reads it, by default, and RFC 3339's first reading
is an option (ltr8-io/ltr8-datetime#24). Under `ZReading.RFC_9557`, the default, `Z`, `z` and
`-00:00` are the unknown offset, a time known in UTC whose local offset is not, and `+00:00` is a
known 0; under `ZReading.RFC_3339`, `Z`, `z` and `+00:00` are a known 0 and `-00:00` alone the
unknown offset. The instant, every bound and every refusal are the same under both. `OffsetTime`
and `OffsetDateTime` hold no mark of the unknown offset: a value function is told it as
`unknownOffset`, the writers from fields write it under the reading they are given, and the
writers of a value take the caller's word for an offset of zero. A bare `Instant` is the unknown
offset, written `DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN)`.

```java
String t = Times.text(time, ZeroOffset.KNOWN);          // "10:15:30+00:00" at offset 0; UNKNOWN, "10:15:30Z"
int end = DateTimes.writeText(/* fields */, unknownOffset, ZReading.RFC_9557, destination, at);
```

Added:

- `ZReading { RFC_9557, RFC_3339 }`, and `zReading(ZReading)` on `TimeParser.Builder` and
  `DateTimeParser.Builder`, `RFC_9557` until given and kept by `reading`.
- `ZeroOffset { KNOWN, UNKNOWN }`.

Changed:

- `Times.text(OffsetTime, ZeroOffset)` and `DateTimes.text(OffsetDateTime, ZeroOffset)`, in place of
  the writers of one argument: they write under `RFC_9557`, an offset of zero `+00:00` where it is
  `KNOWN` and `Z` where it is `UNKNOWN`, and any other offset as it is.
- `Times.writeText` and `DateTimes.writeText` take a `ZReading` after `unknownOffset`: the unknown
  offset is written `Z` under `RFC_9557` and `-00:00` under `RFC_3339`, and a known 0 `+00:00`
  under the first and `Z` under the second.
- `unknownOffset`, given to a `TimeValue`, a `DateTimeValue` and a constraint refusal, is true for
  the unknown offset under the parser's reading.

A limit is its own kind of refusal, and each family of refusals has a sealed base
(ltr8-io/ltr8-datetime#43, after ltr8-io/ltr8-io-standards `docs/limits.md`). A refusal's kind says
what its receiver must do: syntax, change the text; a constraint, move an option; a limit, store the
value another way or read it with another reader. `FRACTION_LENGTH`, `MAGNITUDE` and `MONTHS_RANGE`
are limits, which no option moves, and are no longer syntax reasons: a caller that caught
`DateTimeSyntaxException` or `SpanSyntaxException` for them catches `DateTimeLimitException` or
`SpanLimitException`, or the family's base. A refusal written as a lambda per kind gains the `limit`
function; one that leaves it to the library passes `TimeRefusal.<T>throwing()::limit` and its like.

```java
} catch (SpanParserException refused) {
    switch (refused) {                                  // no default: the compiler checks every kind
        case SpanSyntaxException e -> ...;
        case DurationConstraintException e -> ...;
        case PeriodConstraintException e -> ...;
        case SpanLimitException e -> ...;               // e.limit(), e.bound(), e.index()
    }
}
```

Added:

- `DateTimeParserException`, sealed, over `DateTimeSyntaxException`, `DateConstraintException`,
  `TimeConstraintException`, `DateTimeConstraintException` and `DateTimeLimitException`; and
  `SpanParserException`, sealed, over `SpanSyntaxException`, `DurationConstraintException`,
  `PeriodConstraintException` and `SpanLimitException`. Each extends `IllegalArgumentException`,
  and each kind extends its base in place of it.
- `DateTimeLimitException`, with `Limit { FRACTION_LENGTH }`, `limit()`, `bound()` (an `int`, 9)
  and `index()`; and `SpanLimitException`, with `Limit { FRACTION_LENGTH, MAGNITUDE, MONTHS_RANGE }`,
  `limit()`, `bound()` (a `long`: 9, 2^63 - 1, or the end of a signed 32-bit count the months are
  past) and `index()`.
- `limit(text, from, to, limit, bound, index)` on `TimeRefusal`, `DateTimeRefusal`,
  `DurationRefusal` and `PeriodRefusal`, with no default, and its `LimitFunction`, the last
  argument to each one's `of`: the third of `TimeRefusal.of` and `DateTimeRefusal.of`, the fourth
  of `DurationRefusal.of` and `PeriodRefusal.of`. A date meets no limit, and `DateRefusal` is unchanged.
- `bound()`, an `int`, on each constraint exception: of a duration or a period, the `minLength` or
  `maxLength` a text was held to; and -1 for every other constraint, a `min`, a `max`, a
  `fractionDigits` or a `multipleOf` among them, and for every constraint of a date, a time or a
  date-time, none of which judges a text's length.

Removed: `FRACTION_LENGTH` from `DateTimeSyntaxException.Reason`, and `FRACTION_LENGTH`, `MAGNITUDE`
and `MONTHS_RANGE` from `SpanSyntaxException.Reason`; each refusal's `serialVersionUID`, since no
refusal keeps a serialized form.

Changed:

- A limit's message states its figure and the index, as `the component at index 1 takes the number
  of months past 2147483647, the end of a signed 32-bit count`.
- The refusal functions' `length` parameter, and every statement of a `maxLength` and its figure,
  is a bound: "limit" names the kind of refusal alone.


A parser's builder binds the value function and the refusal, and a read takes them nowhere else
(ltr8-io/ltr8-datetime#39, after ltr8-io/ltr8-http#38). Each parser is generic in what it returns:
`Dates.parser()` is a `DateParser.Builder<LocalDate>`, and `reading(value, refusal)` makes it a
`DateParser.Builder<T>`; the same of `Times`, `DateTimes`, `Durations` and `Periods`. A caller that
passed the two functions to a parse, or bound them in a reader, builds a parser with them once and
parses with it:

```java
T t = DateParser.ANY.parse(text, value, refusal);       // or: DateParser.ANY.reader(value, refusal).read(text)
T t = Dates.parser()/* options */.reading(value, refusal).build().parse(text);
```

Removed:

- `DateReader`, `TimeReader`, `DateTimeReader`, `DurationReader` and `PeriodReader`, and each
  parser's `reader(value, refusal)`.
- Each parser's and each facade's `parse(CharSequence, value, refusal)`,
  `parse(CharSequence, int, int, value, refusal)` and `parse(byte[], int, int, value, refusal)`.

Added: `DateParser.Builder.reading(DateValue, DateRefusal)` and the same on each builder, which
returns a new builder of the options given so far and leaves the one it is called on as it was.

Changed:

- `DateParser<T>` and each parser: `parse`, whole, ranged and of a `byte[]`, returns `T` through the
  bound pair; `tryParse` returns an `Optional<T>`, made with the bound value function, and answers a
  refusal empty without calling the bound refusal; a value function's null is `parse`'s null and
  `tryParse`'s empty. `isValid` and `violation` call neither function. `DateParser.ANY` is a
  `DateParser<LocalDate>`, and the facades' `parse`, `tryParse` and `isValid` are unchanged.
- A refusal's `constraint` is handed the parser as `DateParser<?>` and its like.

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
  min 2026-01-01`, and a length refusal's the bound alone, as `the text is longer than maxLength,
  64 code points`.
- A writer's refusal names what the form cannot spell, not the value: `the value has no RFC 3339
  text: its year is outside 0000 to 9999`.

Added: `DateRefusal.of(SyntaxFunction, ConstraintFunction)`, the same on `TimeRefusal` and
`DateTimeRefusal`, and `DurationRefusal.of(SyntaxFunction, LengthFunction, ConstraintFunction)` and
the same on `PeriodRefusal`, each with its nested functional interfaces.

### The first release

It reads and writes the dates and times of RFC 3339, and the durations and periods cut from its
Appendix A. It depends on ltr8-unicode-units 1.0.0, by which it counts a span's code points against
its bounds.
