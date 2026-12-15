# ltr8-datetime

ltr8-datetime is a Java library for the dates and times of [RFC 3339](https://www.rfc-editor.org/rfc/rfc3339), and
for the durations and periods cut from its Appendix A as
[XML Schema 1.1 Part 2](https://www.w3.org/TR/xmlschema11-2/) cuts ISO 8601's duration.

What it reads is short text: a date, `2026-01-31`; a time of day with its offset, `10:15:30Z`; the two joined as a
date-time, `2026-01-31T10:15:30+05:30`; and a span, `PT1H30M` or `P1Y6M`. A duration is a number of seconds and a
period a number of months, because a month has no fixed number of seconds.

It reads and writes RFC 3339's `full-date`, `full-time` and `date-time`, and the two spans cut from its Appendix A
`duration`, to and from `java.time`'s values: `LocalDate`, `OffsetTime`, `OffsetDateTime`, `Duration` and `Period`.
It defines no value type of its own. `Dates`, `Times`, `DateTimes`, `Durations` and `Periods` read the text strictly
and write it; a configured parser also judges the value against bounds, a grid of fractional seconds and, for a span,
a step.

It is the Java port of the ltr8-datetime project, one library in several languages, whose hub is
[ltr8-io/ltr8-datetime](https://github.com/ltr8-io/ltr8-datetime). The documentation of the ltr8 libraries is
published at https://ltr8.io.

Nothing is released yet.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) (`io.ltr8:ltr8-unicode-units`,
  module `io.ltr8.unicode.units`), which counts a span's code points and quotes a refused text, and none outside the ltr8
  libraries. It is not yet released, so neither is this library: until it is, the build compiles it from its source
  (see [Building](#building)).

The coordinates are `io.ltr8:ltr8-datetime`, and the JPMS module is `io.ltr8.datetime`, exporting `io.ltr8.datetime`.

## What it reads, and what it refuses

**A date, a time and a date-time are RFC 3339's form and nothing else**, read by the library's own scanner rather
than by `java.time`'s parsers, which take ISO 8601's wider forms, a signed or five-digit year among them. A date is
`YYYY-MM-DD`; a time is `HH:MM:SS`, an optional fraction of one to nine digits, and an offset, `Z`, `z` or `±HH:MM`,
which is required; a date-time is the two joined by `T` or `t`, never a space. A field out of its range, month 13 or
the 30th of February, is refused with the rest, by a `DateTimeSyntaxException` that names a reason and the index of
the first character out of place.

What lies outside the library's range is refused, never approximated, each with a reason of its own:

- **A leap second**, second `60`: a time of day lies on `[00:00:00, 24:00:00)`, which a 61st second is not on.
  `LocalTime` holds the same range.
- **A fraction finer than a nanosecond**, more than nine digits, whatever the digits are: refused, not rounded.

**An offset is kept as written to `-18:00` and `+18:00`, the range `ZoneOffset` holds.** RFC 3339 admits any offset
to `±23:59`; one beyond eighteen hours is read to the same instant at UTC, losing only its spelling:
`21:30:00+20:00` is `01:30:00Z`. `-00:00`, which RFC 3339 reserves for an unknown local offset, reads as `+00:00`;
a caller's own value function is told the offset as written and whether it was `-00:00`.

**A span is one of the two cuts XML Schema 1.1 Part 2 makes of ISO 8601's duration**, because a month has no fixed
number of seconds:

- **A duration** is `dayTimeDuration`'s cut (§3.4.27), a signed number of seconds: `-`, `P`, then a week `nW`
  standing alone, or a day `nD` and a time part `T` with `nH`, `nM` and `nS` in that order, any of them left out
  but a `T` followed by at least one; only the seconds carry a fraction. `P1M` is refused: a minute is `PT1M`, and a
  month is a period. `P1DT` is refused, as RFC 3339's `dur-time` and XML Schema's production [13] refuse it. Its
  magnitude is at most 2<sup>63</sup> - 1 nanoseconds, about 292 years: the library's range, whatever the host holds.
- **A period** is `yearMonthDuration`'s cut (§3.4.26), a signed number of months: `-`, `P`, then `nY`, `nM` or both,
  with no fraction. Its months lie within 32 bits, `-2147483648` to `2147483647`, the library's range. A week, a day
  and a time part are refused.

`Durations` and `Periods` state each form exactly against RFC 3339 and XML Schema. A span's refusal is a
`SpanSyntaxException`, with a reason and an index.

A duration or a period of more than 64 code points is refused for its length, unless the caller sets another limit:
[below](#the-limit-on-a-spans-length).

A refusal's message quotes the text as every ltr8 library quotes text it refused, by ltr8-unicode-units' quotation:
in double quotes, its first 40 code points, each control, separator and invisible character escaped, and `...` where
more follow. Octets are quoted as the text UTF-8 decodes them to. A syntax refusal's message also shows the
character at its index: in quotes where it is printable ASCII, as `"2026-01-3x" has 'x' at index 9, where a digit
belongs`, and otherwise by its code point, `U+00FF`. Of octets, one past ASCII is no code point, and is named as the
octet it is, as `"2026-01-01�" has the octet FF at index 10, after its form is complete`. The message holds
nothing more of the text.

## The limit on a span's length

A span may be written with any number of leading zeros, so every read of one holds its text to a maximum length:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a duration, by every read of `Durations`, `DurationParser` and `DurationReader` | 64 | 512 | code points of the text |
| a period, by every read of `Periods`, `PeriodParser` and `PeriodReader` | 64 | 512 | code points of the text |

The limit is this library's: RFC 3339 and XML Schema give a span none. It is of the whole text, the sign, the `P` and every
zero included, or of the range where one is read. Every span is ASCII, a character a code point. A character beyond
ASCII, of which no span has any, is one, a surrogate pair one and a lone surrogate one. Octets count one a character of
their UTF-8 and one a maximal subpart of an ill-formed sequence, the U+FFFD a decoder puts in its place: `E2 82`, a
character cut short, is one. A date, a time and a date-time take no such option: their forms end at 10, 24 and 35
characters.

A text past its limit is refused for that, whatever else is wrong with it. A limit of `n` code points admits at most `2n`
UTF-16 units or `4n` octets. A text of more than those is refused with none read, one of at most `n` is not counted, and
one between is read only until what is left can change nothing: at most `2n` units or `4n` octets, so the cost does not
grow with the text. The refusal
is a `DurationConstraintException` or a `PeriodConstraintException`, and no `SpanSyntaxException`. Its `constraint()` is
`MAX_LENGTH`, or `MIN_LENGTH` where a caller has set a `minLength`, and its message states the limit, as `is longer than
maxLength, 64 code points`.

**To tell a text too long from one that is no span** where `tryParse` is empty or `isValid` false, `parse` the text and
catch the one exception or the other, or give a read a `DurationRefusal` or a `PeriodRefusal` ([below](#use)): it is called
at `length` for the one and at `syntax` for the other, and nothing is thrown.

**To raise it**, a caller makes a parser:

```java
DurationParser longer = Durations.parser().maxLength(128).build();
longer.parse("PT" + "0".repeat(80) + "90M");                             // 90 minutes, which Durations.parse refuses
```

The options are `maxLength`, from 1 to the greatest limit of the table, and `minLength`, which is 0 unless it is set. Any
other `maxLength`, a negative `minLength`, or one greater than `maxLength` is refused by `build()` with an
`IllegalArgumentException`. There is no way to say no limit: a text longer than 512 code points takes a parser of the
caller's own. **A value is written whatever its length**, and no value a caller holds is refused by `violation` for one.

## What it writes, and what it refuses

`text` writes what `parse` reads back to an equal value, with each fraction in the fewest digits that state it. A
period is the exception. It is written by its months, and reads back as its `normalized()` value:
`Period.ofMonths(18)` is written `P1Y6M` and reads back as `Period.of(1, 6, 0)`, the same months and not an equal
`Period`.

| Value | Written | Refused with a `…TextException`, the value having no text of the form |
|---|---|---|
| `LocalDate` | `2026-01-31` | a year outside `0000` to `9999` |
| `OffsetTime` | `10:15:30.25+05:30`; an offset of zero as `Z` | an offset with a seconds component |
| `OffsetDateTime` | `2026-01-31T10:15:30.25Z` | either of the above |
| `Duration` | `PT25H30M0.5S`: hours carry the days, so `P3W` is `PT504H`; zero is `PT0S` | a magnitude past 2<sup>63</sup> - 1 ns |
| `Period` | `P1Y6M`: years carry every twelve months; zero is `P0M` | days, or months outside 32 bits |

## Use

```java
LocalDate day = Dates.parse("2026-01-31");                                // DateTimeSyntaxException if not
Optional<OffsetDateTime> at = DateTimes.tryParse(text);
boolean isOne = Times.isValid(buffer, from, to);                          // a range of a larger CharSequence
Duration elapsed = Durations.parse("PT1H30M");                            // SpanSyntaxException if not
String written = Periods.text(Period.ofMonths(18));                       // "P1Y6M"
```

A configured parser admits only the values within its bounds, on its grid or step, and refuses the rest with the
format's constraint exception, `DateConstraintException` to `PeriodConstraintException`, whose `constraint()` names
the option. Its value, `date()` to `period()`, is the one refused: a duration and a period are an `Optional`, empty
where the text was refused for its length and not read:

```java
DurationParser slot = Durations.parser().min(Duration.ZERO).max(Duration.ofHours(8))
        .multipleOf(Duration.ofMinutes(15)).build();
slot.parse("PT1H45M");                                                   // a Duration
slot.tryParse("PT1H50M");                                                // Optional.empty(): off the step
TimeParser millis = Times.parser().fractionDigits(3).build();
millis.isValid("10:15:30.0001Z");                                        // false: finer than a millisecond
```

`DateParser.ANY` and its siblings are the parsers with no option set. A parser is immutable and safe to share between
threads. A builder refuses options that contradict each other or are out of range: both forms of one side, a lower
bound above the upper or equal to it where either is exclusive, a step not above zero, a `fractionDigits` outside 0 to
9, a duration's bound or step past 2<sup>63</sup> - 1 nanoseconds, a period's with days, and
[lengths](#the-limit-on-a-spans-length) that admit nothing. It does not look for a value the options admit: a period's
`min` of `P1M`, `max` of `P2M` and `multipleOf` of `P3M` build a parser, which refuses every period.

A caller that builds its own value, or answers a refusal without an exception, passes two functions: the value
function receives the fields as primitives, and the refusal function the reason and index, or the option broken and
the fields. A duration's and a period's are told of a length at `length`, with the option and its limit, and like
`constraint` it throws what `parse` throws unless it is overridden, so a refusal may be one lambda. Every one of those
parsers has a limit, so a caller that must not be thrown at overrides `length`, whatever its options. A reader binds
the two once. Text held as ASCII or UTF-8 octets is read in place from a `byte[]`, and the fields are written back
into one:

```java
record Day(int year, int month, int day) {}
DateReader<Day> days = DateParser.ANY.reader(Day::new, (text, from, to, reason, index) -> null);
Day day = days.read(octets, from, to);                                   // null where not a date
long nanos = Durations.parse("PT1.5S", (seconds, nano) -> seconds * 1_000_000_000L + nano,
        DurationRefusal.throwing());                                     // the exception parse throws
int end = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 0, 0, false, buffer, at);
```

| Format | Value function's fields |
|---|---|
| date | `int year, int month, int day` |
| time | `int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset` |
| date-time | the date's, then the time's |
| duration | `long seconds, int nano`, as `Duration` holds them: `-PT1.5S` is `-2` and `500000000` |
| period | `int months` |

`offsetSeconds` is the offset as written, to `±23:59`, and `unknownOffset` is set for `-00:00`. A leap second is
refused whatever the functions, as `parse` refuses it. `Times.of`, `DateTimes.of` and `Periods.of` are the value
functions `parse` uses; `LocalDate::of` and `Duration::ofSeconds` are the others. A writer refuses fields no read gives,
and a `byte[]` too short, before it writes anything. There is no `StringBuilder` writer: one writing a character at a
time measured slower than appending the value's `toString()`.

## What a parse allocates

Bytes allocated per call, for `2026-01-31`, `10:15:30.25+05:30`, `2026-01-31T10:15:30.25+05:30`, `P1DT1H30M0.5S`
and `P1Y6M`, each refused with one character out of place or one field out of range. **Beyond the value** is what a
successful call allocates and drops: its bytes less those of the value built directly. A `tryParse`'s `Optional`
(16 bytes) is counted beyond the value. For a form that returns a `boolean`, the figure is everything it allocates.
A thrown refusal is the exception, its message and its stack trace, most of it the stack trace, which grows with the
caller's stack: these were measured with the parse called from a frame 98 deep, as the trace counts frames.

The text is read by index and never copied short of a refusal, so a whole text, a range `[from, to)`, a
`CharSequence` that is not a `String` and a range of a `byte[]` cost the same; each is measured, and each gives the
figure in its row.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `Dates.parse`, `DateParser.ANY.parse` | `LocalDate` (24) | 0 | 3,280 | |
| `Dates.tryParse` and `ANY`'s | `Optional<LocalDate>` | 16: the `Optional` | | 0 |
| `Dates.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `DateParser`, `.parse` | `LocalDate` (24) | 0 | 3,200, outside its bounds | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Times.parse`, `TimeParser.ANY.parse` | `OffsetTime` (48) | 0 | 3,208 | |
| `Times.tryParse` and `ANY`'s | `Optional<OffsetTime>` | 16 | | 0 |
| `Times.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `TimeParser`, `.parse` | `OffsetTime` (48) | 0 | 3,224 | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `DateTimes.parse`, `DateTimeParser.ANY.parse` | `OffsetDateTime` (96) | 0 | 3,224 | |
| `DateTimes.tryParse` and `ANY`'s | `Optional<OffsetDateTime>` | 16 | | 0 |
| `DateTimes.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `DateTimeParser`, `.parse` | `OffsetDateTime` (96) | 0 | 3,360 | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Durations.parse`, `DurationParser.ANY.parse` | `Duration` (24) | 0 | 3,208 | |
| `Durations.tryParse` and `ANY`'s | `Optional<Duration>` | 16 | | 0 |
| `Durations.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a configured `DurationParser`, `.parse` | `Duration` (24) | 0 | 3,232, off its step | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Periods.parse`, `PeriodParser.ANY.parse` | `Period` (24) | 0 | 3,328 | |
| `Periods.tryParse` and `ANY`'s | `Optional<Period>` | 16 | | 0 |
| `Periods.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a configured `PeriodParser`, `.parse` | `Period` (24) | 0 | 3,200, off its step | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| any format, `parse` with a caller's functions, or a reader's `read` | what they return | 0 | | 0, and 0 for a bound |
| the same, of a `byte[]` | | 0 | | 16: the view the refusal is handed |
| a duration or a period past the limit on its length, by any of these | | | 3,104 | 0, and 16 for a caller's refusal of a `byte[]` |
| `writeText` of any format | the index after it | 0 | | |

**A time or a date-time allocates more for some offsets.** The JDK keeps the `ZoneOffset` of a multiple of 15 minutes,
as the table's `+05:30` is, and makes any other on each call. An offset beyond `±18:00`, which `ZoneOffset` cannot hold,
is read to a value at UTC in the time written, which is dropped for the same value moved back by the offset. Here the
value is counted with its offset already made:

| Text | Beyond the value, JDK 25.0.2 | Java 21 (21.0.12) |
|---|---|---|
| `10:15:30Z` | 0 | 0 |
| `10:15:30+05:30` | 0 | 16: the key the offset is looked up by |
| `10:15:30+05:31` | 128: the `ZoneOffset` and its id, which the value keeps, and what the JDK drops in making them | 128 |
| `2026-01-31T10:15:30+05:31` | 128, the same | 128 |
| `21:30:00+20:00` | 48: the first `OffsetTime` | 48 |
| `2026-01-01T21:30:00+20:00` | 72: the first `OffsetDateTime`, its `LocalDate` shared with the second | 72 |
| `2026-01-31T10:15:30+20:00` | 96: the first `OffsetDateTime`, the date at UTC being another | 96 |

`isValid` and a caller's functions make no offset and no value, and allocate nothing for any of these.

The caller's functions measured capture nothing and build nothing. `text` allocates the `String` it returns and,
beyond it, the `byte[]` the text is built in: 32 bytes for the date, 40 for the time, 56 for the date-time, 48 for
the duration and 24 for the period above.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2's escape analysis removes an object, such as the
`Optional` a `tryParse` returns, at some call sites and not at others. So each figure is the most that call allocates,
of the text measured.

Another JDK allocates differently where a figure is the JDK's own objects: the size of each object, an offset it looks
up or makes, the `String` `text` returns, and a refusal's message and stack trace. Java 21 refuses the time outside its
bounds in 3,536 bytes and the date-time outside its bounds in 4,288, where the table has 3,224 and 3,360.

`DateTimeParseAllocationTest` and `SpanParseAllocationTest` hold these claims on Java 21 and on the newest Java. A
call that does not throw is compared exactly with the same objects built directly on the JDK that runs the test. A
thrown refusal is held to a ceiling, a quarter above its figure in the table, which is a bound and not a measurement.
The one exception is the date-time outside its bounds, which is compared exactly with an exception of the same shape.
`./gradlew parseAllocation` runs them, and `test` runs them.

## Speed

A date, a time and a date-time are read first in their exact form, every field in range: the digits judged without a
branch on each, the separators, then the fraction and the offset. Anything else, a leap second among it, falls back
to the scan of one character at a time, which alone names a refusal's reason and index; `ExactFormOracleTest` holds
the two to one answer. A span is read by the scan alone. `java.time`'s parsers are not used: they read ISO 8601's
wider forms, so their answer is not this grammar's.

Nanoseconds a call, median of 14 timed runs over two JVMs, cycling through 1,024 distinct texts or values with
fractions of 0 to 9 digits and offsets of `Z` and whole hours, JDK 25.0.2, Apple M3 Max, JIT warmed, with
`java.time`'s call beside each:

| | ns | `java.time`'s |
|---|---|---|
| `Dates.parse` / `isValid` / with a caller's functions / of a `byte[]` | 15 / 14 / 13 / 14 | `LocalDate.parse`: 73 |
| `Times.parse` / with a caller's functions | 24 / 20 | `OffsetTime.parse`: 282 |
| `DateTimes.parse` / `isValid` / with a caller's functions | 71 / 28 / 28 | `OffsetDateTime.parse`: 463 |
| `DateTimes.parse` of a `byte[]`, with a caller's functions | 23 | |
| `DateTimes.parse` of `Instant.toString()`'s texts | 69 | `Instant.parse`: 306 |
| `Durations.parse` / with a caller's functions | 28 / 29 | `Duration.parse`: 151 |
| `Periods.parse` / with a caller's functions | 17 / 17 | `Period.parse`: 99 |
| `Dates.text` / `writeText` | 8.9 / 4.1 | `LocalDate.toString()`: 22 |
| `Times.text` / `writeText` | 19 / 13 | `OffsetTime.toString()`: 28 |
| `DateTimes.text` / `writeText` | 23 / 23 | `OffsetDateTime.toString()`: 45 |
| `Durations.text` / `writeText` | 28 / 15 | `Duration.toString()`: 23 |
| `Periods.text` / `writeText` | 15 / 7.1 | `Period.toString()`: 8.6 |

Most of a date-time's `parse` is making the `OffsetDateTime`: the text is read in 28.

## Building

```
scripts/fetch-units.sh           # fetches ltr8-unicode-units, which the build compiles from its source
scripts/fetch-suite.sh           # the hub's conformance suite, at the commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-datetime:1.0.0-SNAPSHOT in ~/.m2
```

ltr8-unicode-units is not yet released, so the build takes it from its source: `scripts/fetch-units.sh` copies
[ltr8-unicode-units-java](https://github.com/ltr8-io/ltr8-unicode-units-java) at the commit the file `UNITS_PIN`
names into `.units/`, from a clone beside this repository, `../ltr8-unicode-units-java`, when it holds that commit,
and otherwise from GitHub, and Gradle builds it as part of this build. Without it, or at another commit, the build
stops and says to run the script.

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it. The tests include the hub's conformance suite, read from `.suite/`,
and fail without it: `scripts/fetch-suite.sh` fetches it.

## Issues and contributions

Every port of the project answers the same questions, and the same version number means the same answers in each, but
for the [differences the hub lists](https://github.com/ltr8-io/ltr8-datetime/blob/main/docs/differences.md).

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-datetime/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-datetime/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-datetime is written for [TSON](https://tson.io) (Typed Schema Object Notation), whose values include dates, times
and spans. It knows nothing of TSON and is useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
