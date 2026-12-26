# Changelog

What each version of `ltr8-datetime` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

- **Formats, which read and write** (an experiment for ltr8-io/ltr8-io-standards#99). `DateFormat`, `TimeFormat`,
  `DateTimeFormat`, `DurationFormat`, `PeriodFormat` and `EpochSecondsFormat` each read a type's text and write it under
  one set of options. Each is made by a builder of 1.0.0's parser's options, of the same names, and two refusals,
  `readRefusal` and `writeRefusal`, each answering the exception to throw. Each reads by `read` and the type's name
  (`readLocalDate`, `readLong`), `readString`, the text as given, and `readValue`, through a value function given at the
  read; each read has its `tryRead…` and `isValid` beside it. Each writes to a `StringBuilder` the value, its parts and
  a `String`, appending what the same format reads back and refusing where it would refuse, and writes the parts into
  a `byte[]`, `write(destination, offset, parts…)`, answering the index after the text. A time's and a date-time's
  builder takes `zeroOffset(ZeroOffset)`, `UNKNOWN` until given, which a write given no `ZeroOffset` spells an offset
  of zero by. `STANDARD` of each is the format of no option.
- **A write refusal is handed what the write was asked to write** (the same experiment). Each method of each
  `XFormat.WriteRefusal` takes it first: the text of a write of a `String`, the value of a write of a value, and the
  parts of a write of parts, into a `StringBuilder` or a `byte[]`. `constraint` has a form of each, and `unwritable`
  one of the value and, where some parts have no text, one of the parts; `syntax` and `limit` are of the text, and a
  count's `syntax` has a form of the `long` and of the `Instant` for a digit past `maxDigits`. A count is handed as a
  `long`, and nothing is boxed or allocated to hand anything over. The library's own refusal ignores what it is handed,
  and its exceptions hold nothing of it.
- **A value function's null is a `NullPointerException`** (the same experiment). `readValue` and `tryReadValue`
  throw it, "the value function returned null", where 1.0.0's parser answered the null and its try parse answered
  empty, so that no read answers null and a try read's empty is a refusal alone.
- **A figure is a `long`** (the same experiment). The builders' `minLength`, `maxLength`, `fractionDigits` and
  `maxDigits` take a `long`, and `build` refuses one out of range without narrowing it. `minLength()` and
  `maxLength()` answer a `long`, the length in force, where 1.0.0's parser answered an `int`; `fractionDigits()` and
  `maxDigits()` answer an `OptionalLong`, where it answered an `OptionalInt`. Every exception's `bound()` is a `long`:
  `DateTimeLimitException`'s and each constraint exception's was an `int`. A time's, a date-time's, a duration's and
  a period's constraint refusal, and a time's and a date-time's limit refusal, allocate 8 bytes more for it.
- **Every refusal method is handed its format, and a length has a method of its own** (the same experiment). Each
  method of each `XFormat.ReadRefusal` and `XFormat.WriteRefusal` takes the format that refused, after what was read
  or written and before the reason, constraint or limit: `syntax(text, from, to, format, reason, index)`,
  `limit(text, from, to, format, limit, bound, index)`, `unwritable(value, format, reason)`. A duration's, a period's
  and a count's `length(…, format, constraint, long bound)` is on the write refusal too, of the text, the value and
  the parts, where a write's length was a `constraint`; the read's was handed an `int` bound. A time's and a
  date-time's `limit` is handed its bound as a `long`.
- **A count's unwritable instant is an `EpochSecondsTextException`** (the same experiment). Its `Reason` is
  `FRACTION`, which `DateTimeTextException.Reason` held, and no longer holds: a date's, a time's and a date-time's
  writes never give it. `EpochSecondsFormat.WriteRefusal.unwritable` is handed an `EpochSecondsTextException.Reason`,
  and `EpochSeconds.text(Instant)` throws the new exception.
- **`isWritable` replaces `violation`** (the same experiment). Each format's `isWritable`, of a value and of the
  parts, answers whether its write would succeed: true exactly where it writes. It never throws but for a null, calls
  neither refusal, and allocates nothing. 1.0.0's parser's `violation` answered the constraint a value broke, and threw
  what was no constraint; it is removed. A caller who needs the constraint writes, and the write refusal is handed it.
- **The write rule, stated** (the same experiment). A value a format's read answers is a value its write writes, and
  the text reads back equal, but where a bound on the text's length refuses the one spelling a write makes, and where
  a date-time read at an offset past ±18:00 is held at UTC in a year outside 0000 to 9999, which a write refuses.
- **A date-time format reads and writes an `Instant`** (the same experiment). `DateTimeFormat` gains `readInstant`,
  whole, over a range and over a range of a `byte[]`, `tryReadInstant`, whole and over a range, `write(sink, Instant)`
  and `isWritable(Instant)`. A read answers the instant the text names at every offset it spells, past ±18:00 and in
  the years at UTC before 0000 and after 9999 that such offsets reach. A write writes the instant at UTC as the
  unknown offset, a bare instant's, whatever the format's `zeroOffset`, and refuses one whose year at UTC is outside
  0000 to 9999 for `YEAR`. `DateTimeFormat.WriteRefusal` gains `constraint(Instant, format, constraint)` and
  `unwritable(Instant, format, reason)`, so a caller's refusal stops compiling until it has them.
- **The parsers are removed, a change no caller compiled against 1.0.0 survives** (the same experiment).
  `DateParser`, `TimeParser`, `DateTimeParser`, `DurationParser` and `PeriodParser`, their builders' `reading(value,
  refusal)`, the refusal interfaces `DateRefusal` to `PeriodRefusal`, and each facade's `parser()` are gone: a caller
  builds a format, gives its value function to `readValue`, and its refusal to the builder's `readRefusal`, as
  `XFormat.ReadRefusal`, whose methods answer the exception to throw and no value. A refusal that answered a value in
  place of the exception has no replacement but a try read. The sealed bases keep their names,
  `DateTimeParserException` and `SpanParserException`.
- **The static helpers' reads and writes are removed, a change no caller compiled against 1.0.0 survives** (the same
  experiment). Each was a call on a format's `STANDARD`, which a caller makes instead: `Dates.parse(text)` is
  `DateFormat.STANDARD.readLocalDate(text)`, `tryParse` `tryReadLocalDate` and `isValid` `isValid`, and the same of
  `Times`, `DateTimes`, `Durations` and `Periods`. `text(value)` is `write(sink, value)` into the caller's
  `StringBuilder`, and `text(value, zeroOffset)` `write(sink, value, zeroOffset)`. `writeText(parts…, destination,
  offset)` is `write(destination, offset, parts…)`, the destination first, and a time's and a date-time's
  `writeText(…, zReading, destination, offset)` the same write of a format built with that `zReading`. `Dates` and
  `Durations`, left with nothing, are removed. `Times.of`, `DateTimes.of` and `Periods.of`, the value functions of the
  formats' own reads, stay. A write of parts given a year outside 0000 to 9999 or an offset not of whole minutes is
  refused by the write refusal's `unwritable`, a `DateTimeTextException`, and of a duration's parts past
  2<sup>63</sup> - 1 nanoseconds a `SpanTextException`, where `writeText` threw an `IllegalArgumentException`. The
  README's From 1.0.0's helpers lists each call and its replacement.
- **A bound on a count's digits** (ltr8-io/ltr8-datetime#58). `EpochSecondsFormat.Builder.maxDigits(long)`, unset
  unless given and 1 to 512, holds a count's text to that many digits as written, leading zeros among them and the
  sign not, as RFC 9651 counts an Integer's. A digit past it is refused for `DateTimeSyntaxException.Reason.DIGIT` at
  its place, after the lengths and before the bounds on the count. `EpochSecondsFormat.maxDigits()` answers it, an
  `OptionalInt`. A format of `allowLeadingZeros(true)`, `maxDigits(15)` and the widest bounds reads RFC 9651's Date
  after its `@`. With it unset every read answers as before.
- **A count of seconds from the epoch** (ltr8-io/ltr8-datetime#58). `EpochSecondsFormat` reads `["-"] 1*DIGIT`, the
  seconds from 1970-01-01T00:00:00Z, leap seconds not counted, by `readInstant`; `readLong`, which allocates nothing;
  `readString`; and `readValue`, through an `EpochSecondsValue`, each with its `tryRead…` and range forms, and `isValid`
  beside them. A format's options are `allowLeadingZeros`, off unless set; `minLength` and `maxLength`, 64 unless set
  and 512 at most; and `min`, `exclusiveMin`, `max` and `exclusiveMax`, which are the years 0000 to 9999 where no bound
  of a side is set, and may be set to ±999,999,999,999,999 and no further. A text not of the form is refused for
  `DateTimeSyntaxException.Reason.DIGIT`; a length or a count the options refuse by the new
  `EpochSecondsConstraintException`. The format writes a count within its bounds, and `EpochSeconds.text` and
  `writeText` write any count; each refuses an `Instant` with a fraction for the new
  `DateTimeTextException.Reason.FRACTION`. `EpochSeconds.dateTime` makes the `OffsetDateTime` of a count at the unknown
  offset.
- **Two `switch`es with no `default` stop compiling.** `DateTimeParserException` permits a new
  kind, `EpochSecondsConstraintException`, and `DateTimeTextException.Reason` has a new constant,
  `FRACTION`. A caller's `switch` expression over either with no `default` fails to compile
  against this version, for "does not cover all possible input values". A caller adds an arm for
  `EpochSecondsConstraintException` and one for `FRACTION`, or a `default` arm. A caller compiled
  against 1.0.0 runs against this version with the same answers, and meets a `MatchException` only
  when it calls the new reads and writers.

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
