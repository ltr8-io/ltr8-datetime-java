# Changelog

What each version of `ltr8-datetime` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## 1.1.0 - YYYY-MM-DD

What changed since 1.0.0, for ltr8-io/ltr8-io-standards#99. No caller that compiled against 1.0.0's parsers or the
static helpers' reads and writes compiles against it.

- **Formats replace the parsers.** `DateFormat`, `TimeFormat`, `DateTimeFormat`, `DurationFormat` and `PeriodFormat`
  each read a type's text and write it under one set of options, from `builder()`, a builder of 1.0.0's parser's
  options, of the same names, and answer each option by an accessor of its name, as a parser did; a time's and a
  date-time's `zeroOffset()` answers the one option a parser had not. `STANDARD` of each is the format of no option,
  where 1.0.0 had a parser's `ANY`. A format reads by `read` and the type's name (`readLocalDate`, `readOffsetTime`,
  `readOffsetDateTime`, `readDuration`, `readPeriod`), `readString`, the text as given, and `readValue`, through a value
  function given at the read; each has a `tryRead…` beside it, and `isValid` answers a boolean. Each read, its
  `tryRead…` and `isValid` take a whole text, a range of one and a range of a `byte[]`, where 1.0.0's parsers had no try
  parse of a `byte[]`. A format writes to a `StringBuilder` the value, its parts and a `String`, appending what the same
  format reads back and refusing where it would refuse, and writes the parts into a `byte[]`, `write(destination,
  offset, parts…)`, answering the index after the text. `isWritable`, of a value, of the parts and of a text, answers
  whether a write would succeed; it replaces a parser's `violation`. A time's and a date-time's builder takes
  `zeroOffset(ZeroOffset)`, `UNKNOWN` until given, for a write given no `ZeroOffset`. A value function may not answer
  null: every read through it, `readValue` and `tryReadValue` alike, throws a `NullPointerException` whose message is
  `the value function answered null`, where 1.0.0's parser answered the null and its try parse answered empty
  (ltr8-io/ltr8-io-standards#118).
- **The parsers are removed.** `DateParser`, `TimeParser`, `DateTimeParser`, `DurationParser` and `PeriodParser`,
  their builders and `reading(value, refusal)`, the refusal interfaces `DateRefusal` to `PeriodRefusal` and their
  `of(...)`, and the facades' `parser()` are gone. A caller builds a format, gives its value function to
  `readValue`, and its refusals to the builder's `readRefusal` and `writeRefusal`. A refusal that answered a value in
  place of the exception has no replacement but a try read. The sealed bases keep their names,
  `DateTimeParserException` and `SpanParserException`.
- **A format's refusals answer the exception to throw.** Each format nests a `ReadRefusal` and a `WriteRefusal`, of no
  default method, each handed the format that refused, typed. A read's refusal is handed the very sequence the read was
  given, the same reference, with the range, and a read of a `byte[]` a view of the same array, made only then:
  `syntax(…, reason, index)`, `bound(…, constraint, bound)`, the bound or the step in its own type, `fractionDigits(…,
  long bound)` of a time, a date-time and a duration, `limit(…, limit, long bound, int index)` of a time, a date-time, a
  duration and a period, `length(…, constraint, long count, long bound)` of a duration, a period and a count, the text's
  length in code points counted only then, and a count's `maxDigits(…, long bound, int index)`. A write's refusal is
  handed text and never the value: a write of a `String` the caller's own text, and a write of a value or of parts the
  text it would have appended, spelt only when the refusal is called, so such a refused write allocates its text, 48 to
  152 bytes in the interpreter. A write's `length(format, constraint, long count, long bound)` is handed no text, and
  `unwritable(format, reason)` nothing of a value the form cannot spell. `throwing()` of each is the library's refusal,
  which throws the library's exceptions and holds nothing of the text.
- **The static helpers' reads and writes are removed.** Each was a call on a format's `STANDARD`, which a caller
  makes instead: `Dates.parse(text)` is `DateFormat.STANDARD.readLocalDate(text)`, `tryParse` `tryReadLocalDate` and
  `isValid` `isValid`, and the same of `Times`, `DateTimes`, `Durations` and `Periods`. `text(value)` is
  `write(sink, value)` into the caller's `StringBuilder`, and `text(value, zeroOffset)` `write(sink, value,
  zeroOffset)`. `writeText(parts…, destination, offset)` is `write(destination, offset, parts…)`, the destination
  first, and a time's and a date-time's `writeText(…, zReading, destination, offset)` the same write of a format built
  with that `zReading`. `Dates` and `Durations`, left with nothing, are removed. `Times.of`, `DateTimes.of` and
  `Periods.of`, the value functions of the formats' own reads, stay. From 1.0.0's helpers, below, lists each call and
  its replacement.
- **A write of parts checks in one order.** A part no value has, a month of 13 or an hour of 24, is an
  `IllegalArgumentException`; then a value the form cannot spell, a year outside 0000 to 9999, an offset not of whole
  minutes or a duration past 2<sup>63</sup> - 1 nanoseconds, goes to the write refusal's `unwritable`, a
  `DateTimeTextException` or a `SpanTextException`, where 1.0.0's `writeText` threw an `IllegalArgumentException`;
  then the options, in judging order.
- **A figure is a `long`.** `bound()` of `DateConstraintException`, `TimeConstraintException`,
  `DateTimeConstraintException`, `DurationConstraintException`, `PeriodConstraintException` and
  `DateTimeLimitException` answers a `long`, where it answered an `int`. A builder's `minLength`, `maxLength` and
  `fractionDigits` take a `long`, where 1.0.0's took an `int`, and `build` refuses one out of range without narrowing
  it; a format's `minLength()` and `maxLength()` answer the `long` in force, and `fractionDigits()` an `OptionalLong`,
  where a parser answered an `int` and an `OptionalInt`. A time's, a date-time's, a duration's and a period's
  constraint refusal, and a time's and a date-time's limit refusal, allocate 8 bytes more for it.
- **More hosts are read and written.** `DateTimeFormat` reads an `Instant`, `readInstant` and `tryReadInstant`, the
  instant the text names at every offset, and writes one, `write(sink, Instant)` and `isWritable(Instant)`, at UTC at
  the format's `zeroOffset`: `Z` under `RFC_9557` and `-00:00` under `RFC_3339` by default, and `+00:00` and `Z` under
  `ZeroOffset.KNOWN`. `TimeFormat` reads the time of day at UTC, `readLocalTime` and `tryReadLocalTime`, and writes it,
  `write(sink, LocalTime)` and `isWritable(LocalTime)`, at an offset of zero. `DurationFormat` reads a duration's
  nanoseconds, `readLong` and `tryReadLong`, and writes them, `write(sink, long)` and `isWritable(long)`; `PeriodFormat`
  reads a period's months, `readInt` and `tryReadInt`, and writes them, `write(sink, int)` and `isWritable(int)`, its
  write and its check of the parts. A duration's `readLong` and a period's `readInt` allocate nothing.
- **A count of seconds from the epoch** (ltr8-io/ltr8-datetime#58). `EpochSecondsFormat` reads `["-"] 1*DIGIT`, the
  seconds from 1970-01-01T00:00:00Z, leap seconds not counted, by `readInstant`, `readLong`, which allocates nothing,
  `readString` and `readValue`, through an `EpochSecondsValue`, each with its `tryRead…` and range forms, and `isValid`
  beside them, and writes a count within its bounds, `write(sink, long)`, `write(sink, Instant)`, `write(sink, String)`
  and `write(destination, offset, long)`, with `isWritable` of each but the last. Its options, each answered by an
  accessor of its name, are `allowLeadingZeros`, off unless set; `minLength` and `maxLength`, 0 and 64 unless set and
  512 at most; `maxDigits`, unset unless given and 1 to 512, which holds a count's text to that many digits as written,
  leading zeros among them and the sign not, as RFC 9651 counts an Integer's, and which `maxDigits()` answers as an
  `OptionalLong`; and `min`, `exclusiveMin`, `max` and `exclusiveMax`, which are the years 0000 to 9999 where no bound
  of a side is set, and may be set to ±999,999,999,999,999 and no further. A text not of the form, and a digit past
  `maxDigits`, are refused for `DateTimeSyntaxException.Reason.DIGIT`; a length or a count the options refuse by the new
  `EpochSecondsConstraintException`, whose `constraint()` is of its own `Constraint`, `MIN_LENGTH`, `MAX_LENGTH`, `MIN`,
  `EXCLUSIVE_MIN`, `MAX` and `EXCLUSIVE_MAX`, and whose `bound()` is a `long`. A format of `allowLeadingZeros(true)`,
  `maxDigits(15)` and the widest bounds reads RFC 9651's Date after its `@`. `EpochSeconds.text(long)`,
  `EpochSeconds.text(Instant)` and `writeText(long, destination, offset)` write as `EpochSecondsFormat.STANDARD.write`
  does, a count in the years 0000 to 9999, and refuse any other for `MIN` or `MAX` with nothing written, as the hub's
  `epoch-seconds-writing.written.9` to `.14`, `.17` and `.18` state; a format of wider bounds writes the rest. Before
  the hub's suite at version 3 these three wrote any count. `EpochSeconds.dateTime` makes the `OffsetDateTime` of a count
  at UTC, and a write of an `Instant` with a fraction of a second is refused by the new `EpochSecondsTextException`, of
  `Reason.FRACTION`, through the write refusal's `unwritable`, and by `EpochSeconds.text(Instant)`.
- **The write rule, stated.** A value a format's read answers is a value its write writes, and the text reads back
  equal, with three exceptions: where a bound on the text's length refuses the one spelling a write makes (`P1D`
  under `maxLength(3)` is written `PT24H`); where a date-time read at an offset past ±18:00 is held at UTC in a year
  outside 0000 to 9999, which a write refuses `YEAR`; and where `readInstant`, at any offset, answers an instant
  whose year at UTC is outside 0000 to 9999, as `0000-01-01T00:00:00+00:01`'s is, which a write refuses `YEAR`.
- **One `switch` with no `default` stops compiling.** `DateTimeParserException` permits a new kind,
  `EpochSecondsConstraintException`. A caller's `switch` expression over it with no `default` fails to compile, for
  "does not cover all possible input values", and adds an arm for `EpochSecondsConstraintException` or a `default`
  arm. Every other enum and sealed base is as 1.0.0 had it.
- **A refusal for a length carries its text's count.** `DurationConstraintException`, `PeriodConstraintException` and
  `EpochSecondsConstraintException` have `count()`, the code points of the text a `MIN_LENGTH` or `MAX_LENGTH` was
  held to: of the text read, or of the text a write would have written; and -1 for every other constraint. It is the
  `count` the write refusal's `length(format, constraint, count, bound)` is handed, and the hub's suite at version 3
  states it beside each refusal for a length. Each of the three exceptions allocates 8 bytes more for it: 2,816 bytes
  for a duration's and a period's, and 2,808 for a count's, in the interpreter.
- **A constraint refusal's `bound()` answers the option's whole number** (ltr8-io/ltr8-io-standards#118), where it
  answered -1. `TimeConstraintException`, `DateTimeConstraintException` and `DurationConstraintException` answer
  `fractionDigits` for `FRACTION_DIGITS`, the figure their refusal's `fractionDigits` hook is handed.
  `EpochSecondsConstraintException` answers for `MIN`, `EXCLUSIVE_MIN`, `MAX` and `EXCLUSIVE_MAX` the bound's count of
  seconds, the option's or the default's, `-62167219200` or `253402300799`, the figure its `bound` hook is handed; its
  length's bound is no longer narrowed through an `int`. A bound held in the value's own type, of a date, a time, a
  date-time, a duration or a period, and a step, answer -1 as before. A caller that told a length from another
  constraint by `bound() == -1` tells it by `constraint()`. No message changes: each states the option's figure, and
  none a figure read from the text.
- **A format answers its ceiling** (ltr8-io/ltr8-io-standards#118). `DurationFormat`, `PeriodFormat` and
  `EpochSecondsFormat` have `maxLengthCeiling()`, a `long`, 512, the largest `maxLength` the builder takes. A
  `MAX_LENGTH` refusal whose `bound()` is the format's `maxLengthCeiling()` cannot be moved by raising the option.
- **The conformance suite is at version 3 of the case format.** The tests read the hub at
  `0f21483cdab1b4b8ec4ce4b2259fd11254526e36`, 6,932 cases in 34 files, and pass every one, skipping none: a value is
  written under the options the case sets, through every write and check of each format, and a refusal's reason or
  constraint and the count and the bound of a length are compared, of a read and of a write, and the bound of
  `fraction_digits` and of a count of seconds' `min`, `exclusive_min`, `max` and `exclusive_max`, of a read.
- **The suite's reader reads back each `written`**, by every format that wrote it, as the value read, and writes a
  spelling out of bounds of `max_length` at the ceiling of 512.

### From 1.0.0's helpers

`X` is `Date`, `Time`, `DateTime`, `Duration` or `Period`, and `Host` its value's type: `LocalDate`, `OffsetTime`,
`OffsetDateTime`, `Duration` or `Period`.

| 1.0.0 | Now |
|---|---|
| `Xs.parse(text)`, and of a range or a `byte[]` | `XFormat.STANDARD.readHost(text)`, the same arguments: `DateFormat.STANDARD.readLocalDate(text)` |
| `Xs.tryParse(text)`, and of a range | `XFormat.STANDARD.tryReadHost(text)`, the same arguments |
| `Xs.isValid(text)`, and of a range or a `byte[]` | `XFormat.STANDARD.isValid(text)`, the same arguments |
| `Dates.text(date)`, `Durations.text(duration)`, `Periods.text(period)` | `XFormat.STANDARD.write(sink, value)`, into the caller's `StringBuilder` |
| `Times.text(time, zeroOffset)`, `DateTimes.text(dateTime, zeroOffset)` | `XFormat.STANDARD.write(sink, value, zeroOffset)`, or `write(sink, value)` at the format's `zeroOffset`, `UNKNOWN` unless set |
| `Dates.writeText(year, month, day, destination, offset)` | `DateFormat.STANDARD.write(destination, offset, year, month, day)` |
| `Times.writeText(…fields, zReading, destination, offset)`, and `DateTimes.writeText` | `write(destination, offset, …fields)` of a format built with that `zReading`: `TimeFormat.STANDARD` for `RFC_9557` |
| `Durations.writeText(seconds, nano, destination, offset)` | `DurationFormat.STANDARD.write(destination, offset, seconds, nano)` |
| `Periods.writeText(months, destination, offset)` | `PeriodFormat.STANDARD.write(destination, offset, months)` |
| `Times.of`, `DateTimes.of`, `Periods.of` | the same |

A format's write is judged by its options, so `STANDARD`'s refuses a value it would refuse to read; 1.0.0's helpers
refused the same.

## 1.0.0 - 2026-12-17

The first release. It reads and writes the dates and times of RFC 3339, and the durations and
periods cut from its Appendix A, to and from `java.time`'s values, and defines no value type of its
own. It passes the project's conformance suite of 5,364 cases in 26 files, with no capability
declared lacking. It depends on ltr8-unicode-units 1.0.0, by which it counts a span's code points.

- **Reads and writes.** `Dates`, `Times`, `DateTimes`, `Durations` and `Periods` read a
  `CharSequence` or a range of one, strictly, with `parse`, `tryParse` and `isValid`, and a range
  of a `byte[]` with `parse` and `isValid`, to a `LocalDate`, an `OffsetTime`, an `OffsetDateTime`,
  a `Duration` and a `Period`, and write them with `text`. `writeText` writes the fields into a
  caller's `byte[]`. An offset past `±18:00`, which `ZoneOffset` cannot hold, is read to the same
  instant at UTC.
- **The reading of `Z`** (ltr8-io/ltr8-datetime#24). `ZReading.RFC_9557`, the default, reads `Z`,
  `z` and `-00:00` as the unknown offset, a time known in UTC whose local offset is not, and
  `+00:00` as a known 0, as RFC 9557 section 2.2 does. `ZReading.RFC_3339` reads `Z`, `z` and
  `+00:00` as a known 0 and `-00:00` alone as the unknown offset, as RFC 3339 first had it. It is
  set by `zReading(ZReading)` on `TimeParser.Builder` and `DateTimeParser.Builder`. The instant,
  every bound and every refusal are the same under both. `OffsetTime` and `OffsetDateTime` hold no
  mark of the unknown offset: a value function is told it as `unknownOffset`, `Times.writeText`
  and `DateTimes.writeText` write it under the `ZReading` they are given, and `Times.text` and
  `DateTimes.text` take a `ZeroOffset`, `KNOWN` or `UNKNOWN`, with no default, for an offset of
  zero. A bare `Instant` is the unknown offset, written
  `DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN)`.
- **Parsers.** `Dates.parser()` and its siblings are builders of a `DateParser` and its like, with
  the options `min`, `exclusiveMin`, `max` and `exclusiveMax`; `fractionDigits` of a time, a
  date-time and a duration; `multipleOf` of a duration and a period; and a duration's and a
  period's `minLength` and `maxLength`, in code points, 64 by default and 512 at most. `build()`
  refuses options that make no parser with an `IllegalArgumentException`. `DateParser.ANY` and its
  siblings are the parsers of no option, and `violation` names the option a value breaks.
  `reading(value, refusal)` binds a value function and a refusal, and makes a parser generic in
  what it returns (ltr8-io/ltr8-datetime#39). The refusals `DateRefusal` to `PeriodRefusal` have no
  default method, and `of(...)` makes one of a function for each kind
  (ltr8-io/ltr8-datetime#33).
- **Refusals** (ltr8-io/ltr8-datetime#43). `DateTimeParserException`, over a date's, a time's and a
  date-time's refusals, and `SpanParserException`, over a duration's and a period's, are sealed and
  extend `IllegalArgumentException`, so a `switch` over one needs no `default`. Each permits three
  kinds: a syntax exception, `DateTimeSyntaxException` or `SpanSyntaxException`, with `reason()`
  and `index()`; a constraint exception of each format, with `constraint()` and `bound()`, the
  `minLength` or `maxLength` a span's text was held to and -1 for every other constraint; and a
  limit exception, `DateTimeLimitException` or `SpanLimitException`, with `limit()`
  (`FRACTION_LENGTH`, `MAGNITUDE` or `MONTHS_RANGE`), `bound()` and `index()`. A writer refuses
  what the form cannot write with `DateTimeTextException` or `SpanTextException`, outside both
  bases. A refusal holds nothing of the text, in its message, an accessor or a cause, so it is safe
  to log; a caller that shows its text quotes it itself, with ltr8-unicode-units' `Quote`.
  Refusals are not meant to be serialized, and no serialized form is kept between versions.

A minor version may add a reason, a constraint or a limit, so a caller that matches every one keeps
a default arm. A new kind of refusal is a change a caller sees: it breaks a `switch` with no
`default`.
