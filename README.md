# ltr8-datetime

ltr8-datetime is a Java library for the dates and times of [RFC 3339](https://www.rfc-editor.org/rfc/rfc3339), for
the durations and periods cut from its Appendix A as
[XML Schema 1.1 Part 2](https://www.w3.org/TR/xmlschema11-2/) cuts ISO 8601's duration, and for a count of seconds
from the epoch.

What it reads is short text: a date, `2026-01-31`; a time of day with its offset, `10:15:30Z`; the two joined as a
date-time, `2026-01-31T10:15:30+05:30`; a span, `PT1H30M` or `P1Y6M`; and a count of seconds from
1970-01-01T00:00:00Z, `1659578233`. A duration is a number of seconds and a period a number of months, because a month
has no fixed number of seconds.

It reads and writes RFC 3339's `full-date`, `full-time` and `date-time`, and the two spans cut from its Appendix A
`duration`, to and from `java.time`'s values: `LocalDate`, `OffsetTime`, `OffsetDateTime`, `Duration` and `Period`.
It defines no value type of its own. `Dates`, `Times`, `DateTimes`, `Durations` and `Periods` read the text strictly
and write it; a configured parser also judges the value against bounds, a grid of fractional seconds and, for a span,
a step. `EpochSeconds` reads a count of seconds to an `Instant`, a `long` or the count's text, and writes it
([below](#a-count-of-seconds-from-the-epoch)).

It is the Java port of the ltr8-datetime project, one library in several languages, whose hub is
[ltr8-io/ltr8-datetime](https://github.com/ltr8-io/ltr8-datetime). The documentation of the ltr8 libraries is
published at https://ltr8.io.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One runtime dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units)
  (`io.ltr8:ltr8-unicode-units` 1.0.0, module `io.ltr8.unicode.units`), which counts a span's code points, and none
  outside the ltr8 libraries.

The JPMS module is `io.ltr8.datetime`, exporting `io.ltr8.datetime`.
The coordinates are `io.ltr8:ltr8-datetime:1.0.0`, on Maven Central:

```kotlin
implementation("io.ltr8:ltr8-datetime:1.0.0")
```

```xml
<dependency>
    <groupId>io.ltr8</groupId>
    <artifactId>ltr8-datetime</artifactId>
    <version>1.0.0</version>
</dependency>
```

## What it reads, and what it refuses

**A date, a time and a date-time are RFC 3339's form and nothing else**, read by the library's own scanner rather
than by `java.time`'s parsers, which take ISO 8601's wider forms, a signed or five-digit year among them. A date is
`YYYY-MM-DD`; a time is `HH:MM:SS`, an optional fraction of one to nine digits, and an offset, `Z`, `z` or `±HH:MM`,
which is required; a date-time is the two joined by `T` or `t`, never a space. A field out of its range, month 13 or
the 30th of February, is refused with the rest, by a `DateTimeSyntaxException` that names a reason and the index of
the first character out of place.
A minor version may add a reason; a caller that matches every reason keeps a default arm. A new kind of refusal is a
change a caller sees too ([Refusals](#refusals)).

What lies outside the library's range is refused, never approximated:

- **A leap second**, second `60`, with a reason of its own: a time of day lies on `[00:00:00, 24:00:00)`, which a
  61st second is not on. `LocalTime` holds the same range.
- **A fraction finer than a nanosecond**, more than nine digits, whatever the digits are: refused, not rounded, for a
  [limit](#refusals), `FRACTION_LENGTH`, by a `DateTimeLimitException`.

**An offset is kept as written to `-18:00` and `+18:00`, the range `ZoneOffset` holds.** RFC 3339 admits any offset
to `±23:59`; one beyond eighteen hours is read to the same instant at UTC, losing only its spelling:
`21:30:00+20:00` is `01:30:00Z`.

**A trailing `Z` is read as [RFC 9557](https://www.rfc-editor.org/rfc/rfc9557#section-2.2) reads it, by default**:
the time is known in UTC and the offset to local time is not, which `-00:00` says too, while `+00:00` says that UTC is
the preferred reference. RFC 3339 as first written read `Z` as `+00:00`, and that reading is an option of the parser
of a time and a date-time, `zReading(ZReading.RFC_3339)`; `ZReading.RFC_9557` is the default. The instant is the same
under both, and so is every bound's answer.

| Text | `RFC_9557`, the default | `RFC_3339` |
|---|---|---|
| `Z`, `z` | the unknown offset | a known 0 |
| `+00:00` | a known 0 | a known 0 |
| `-00:00` | the unknown offset | the unknown offset |

**`OffsetTime` and `OffsetDateTime` cannot hold the unknown offset.** Each of `Z`, `z`, `+00:00` and `-00:00` is read
to the one `ZoneOffset.UTC`, so the value read does not say which the text was, and `text` cannot tell them apart. A
caller who needs the mark builds the parser with its own value function, `reading(value, refusal)`, which is told it
as `unknownOffset`, and writes the fields back with `writeText` under the same reading:

```java
record Stamp(OffsetDateTime at, boolean unknownOffset) {}
DateTimeParser<Stamp> stamps = DateTimes.parser().reading(
        (year, month, day, hour, minute, second, nano, offset, unknown) -> new Stamp(
                DateTimes.of(year, month, day, hour, minute, second, nano, offset, unknown), unknown),
        DateTimeRefusal.throwing()).build();
stamps.parse("2026-01-31T10:15:30Z").unknownOffset();                    // true
stamps.parse("2026-01-31T10:15:30+00:00").unknownOffset();               // false
```

**A span is one of the two cuts XML Schema 1.1 Part 2 makes of ISO 8601's duration**, because a month has no fixed
number of seconds:

- **A duration** is `dayTimeDuration`'s cut (§3.4.27), a signed number of seconds: `-`, `P`, then a week `nW`
  standing alone, or a day `nD` and a time part `T` with `nH`, `nM` and `nS` in that order, any of them left out
  but a `T` followed by at least one; only the seconds carry a fraction. `P1M` is refused: a minute is `PT1M`, and a
  month is a period. `P1DT` is refused, as RFC 3339's `dur-time` and XML Schema's production [13] refuse it. Its
  magnitude is at most 2<sup>63</sup> - 1 nanoseconds, about 292 years: the library's limit, whatever the host holds.
- **A period** is `yearMonthDuration`'s cut (§3.4.26), a signed number of months: `-`, `P`, then `nY`, `nM` or both,
  with no fraction. Its months lie within 32 bits, `-2147483648` to `2147483647`, the library's limit. A week, a day
  and a time part are refused.

`Durations` and `Periods` state each form exactly against RFC 3339 and XML Schema. A span's refusal is a
`SpanSyntaxException`, with a reason and an index, or, past the magnitude, the months or a fraction's nine digits, a
`SpanLimitException`.

A duration or a period of more than 64 code points is refused for its length, unless the caller sets another bound:
[below](#the-bound-on-a-spans-length).

**A refusal holds nothing of the text, and is safe to log**: no character of it, and no field or value read from it. A syntax
refusal's message states what was wrong and the index, counted in the caller's own text, as `expected a digit at index 9` or
`the month at index 5 is outside 01 to 12`. A constraint refusal's states the option and its value, the parser's own, as `the
date is before min 2026-01-01`; a limit's states the limit's figure and the index; and a writer's what the form cannot spell,
not the value. A refusal has no cause. A caller that wants to show its text quotes it itself, with ltr8-unicode-units'
`io.ltr8.unicode.units.Quote`.

## A count of seconds from the epoch

`EpochSeconds` reads a count of seconds from 1970-01-01T00:00:00Z, leap seconds not counted, as POSIX counts them,
and a negative count as [RFC 9651](https://www.rfc-editor.org/rfc/rfc9651#section-3.3.7)'s Date does. Its form is
`["-"] 1*DIGIT`: an optional `-` and one or more of `0` to `9`, with no `+`, no fraction, no exponent and no leading
`0`. `-0` is 0. The digits are read by this library, as it reads every other digit. RFC 9651's Date after its `@`,
and [RFC 7519](https://www.rfc-editor.org/rfc/rfc7519#section-2)'s NumericDate without a fraction, are such counts
under their own rules, which a parser's options state ([below](#rfc-9651s-date)).

It answers a count three ways, each with `parse`, `tryParse` and the range forms, and `isValid` beside them:

| Read | Returns | `007` with leading zeros allowed |
|---|---|---|
| `parse` | the `Instant`, the JDK's type for an instant, or what a parser's value function makes | `1970-01-01T00:00:07Z` |
| `parseLong` | the count, a `long`, which allocates nothing | `7` |
| `parseText` | the count's text, as `text` writes it: `-` and digits, no leading zero, `0` for zero | `"7"` |

```java
Instant at = EpochSeconds.parse("1659578233");                          // 2022-08-04T01:57:13Z
long seconds = EpochSeconds.parseLong("-0");                            // 0
OptionalLong none = EpochSeconds.tryParseLong("1.5");                   // empty: DIGIT at index 1
EpochSecondsParser<Instant> wide = EpochSeconds.parser().min(-999_999_999_999_999L)
        .max(999_999_999_999_999L).build();                             // the widest bounds
wide.parseText("999999999999999");                                      // "999999999999999"
```

**The count is held to the years 0000 to 9999** of the other formats unless a bound is set: `min` is
`-62167219200` and `max` `253402300799` where no bound of that side is set, so `253402300800` is refused for `MAX`.
A parser's `min`, `exclusiveMin`, `max` and `exclusiveMax` are counts of seconds, each from `-999999999999999` to
`999999999999999`, the range of an RFC 9651 Integer, some 31.7 million years either side; a bound past them, by its
own figure, makes no parser. A text of more digits than any bound reaches is refused for its bound, whatever its
digits, and never wraps.

**Leading zeros** are refused unless `allowLeadingZeros(true)` is set, which a reader of RFC 9651's Date, whose
grammar admits them, sets. A count's text is held to `minLength` and `maxLength`, 64 code points unless set and
512 at most, since leading zeros leave it of any length ([below](#the-bound-on-a-spans-length)).

**The digits are held to `maxDigits`** where it is set, 1 to 512: every digit written is counted, leading zeros among
them, and the sign is not, so `0000000000000001` has sixteen digits and `-000000000000001` fifteen. A digit past it is
of no count of the form, and is refused for `DIGIT` at its place as the text is read, after the lengths and before the
bounds on the count: under `maxDigits(15)`, `1000000000000000` is refused at 15 and `-1000000000000000` at 16, though
the count is past `max` too. A `maxDigits` above `maxLength` is one no text reaches. Unset, the digits have no bound
but the length's, and `maxDigits()` is empty.

**Its refusals** are of the date-time family. A text not of the form is a `DateTimeSyntaxException` of the one reason
`DIGIT`, at the place a digit is wanted: the empty text at 0, `-` at 1, `+1` at 0, `1.5` at 1; with leading zeros
not allowed, `007` at 1, the character after the leading `0`; and with `maxDigits`, the character after that many
digits. A length or a count the options refuse is an `EpochSecondsConstraintException`, whose `constraint()` is
`MIN_LENGTH`, `MAX_LENGTH`, `MIN`, `EXCLUSIVE_MIN`, `MAX` or `EXCLUSIVE_MAX`. A count meets no limit. The length is
judged first, then the form, then the bounds.

**`parse` answers through a parser's functions**, as every other format's does: a parser built
`reading(value, refusal)` makes its value with an `EpochSecondsValue`, `of(long seconds)`, and answers a refusal with
an `EpochSecondsRefusal`, whose `syntax`, `length` and `constraint` take what the other formats' do. `parseLong` and
`parseText` consult neither: they throw the library's refusals whatever the parser was built with, and their
`tryParse` forms answer a refusal empty.

**A count names no offset.** `EpochSeconds.dateTime(seconds)` is the `OffsetDateTime` at `ZoneOffset.UTC`, which is
the unknown offset, written `Z` by `DateTimes.text(dateTime, ZeroOffset.UNKNOWN)`; it is a value function a parser may
be built reading. A count outside the years 0000 to 9999, which a parser with wider bounds admits, is a date-time all
the same, of a year `DateTimes.text` refuses for `YEAR`.

**The writer** is `EpochSeconds.text(long)`, `EpochSeconds.text(Instant)` and `writeText(long, byte[], int)`. An
`Instant` with a fraction of a second is refused, for `DateTimeTextException.Reason.FRACTION`, and not cut to whole
seconds. Every `long` has a text; a parser reads back the counts within its bounds.

### RFC 9651's Date

[RFC 9651](https://www.rfc-editor.org/rfc/rfc9651#section-4.2.9)'s Date is `@` and an Integer, of at most fifteen
digits, which may be led by zeros (section 4.2.4). A caller takes the `@` and reads the rest with this parser, whose
`maxDigits` counts the fifteen:

```java
EpochSecondsParser<Instant> date = EpochSeconds.parser().allowLeadingZeros(true).maxDigits(15)
        .min(-999_999_999_999_999L).max(999_999_999_999_999L).build();
date.parseLong("000000000000007");                                     // 7
date.parse("1000000000000000");                                        // DIGIT at index 15
```

Its range, ±999,999,999,999,999, is the widest bounds, which fifteen digits never pass. Without `min` and `max` the
years 0000 to 9999 hold instead, the years 1 to 9999 RFC 9651 section 3.3.7 requires a parser to support, and a count
past them is refused for `MIN` or `MAX`.

## Refusals

Each family of reads has one base a caller catches: `DateTimeParserException` over a date's, a time's, a date-time's
and a count of seconds' refusals, and `SpanParserException` over a duration's and a period's. Each is sealed, extends
`IllegalArgumentException`, and permits three kinds, told apart by what the receiver must do:

| Kind | The receiver | Date, time, date-time | Duration, period |
|---|---|---|---|
| syntax | changes the text | `DateTimeSyntaxException` | `SpanSyntaxException` |
| constraint | moves an option of the parser | `DateConstraintException`, `TimeConstraintException`, `DateTimeConstraintException`, `EpochSecondsConstraintException` | `DurationConstraintException`, `PeriodConstraintException` |
| limit | stores the value another way, or reads it with another reader: no option moves a limit | `DateTimeLimitException` | `SpanLimitException` |

A caller catches the base and switches over it with no `default`, which the compiler checks covers every kind:

```java
try {
    return Durations.parse(text);
} catch (SpanParserException refused) {
    throw switch (refused) {
        case SpanSyntaxException e -> new BadInput(e.reason() + " at " + e.index());
        case DurationConstraintException e -> new BadInput(e.constraint() + ", bound " + e.bound());
        case PeriodConstraintException e -> new BadInput(e.constraint() + ", bound " + e.bound());
        case SpanLimitException e -> new TooLarge(e.limit() + " " + e.bound() + " at " + e.index());
    };
}
```

A minor version may add a reason, a constraint or a limit, and a caller that matches every one keeps a default arm. A
new kind, a new permitted subclass of a base, is a change a caller sees: it breaks a switch with no `default`. A
writer's refusal, `DateTimeTextException` or `SpanTextException`, is none of them. Refusals are not meant to be
serialized; no serialized form is kept between versions.

The limits are the library's own, the same in every port. Each is judged after the form and before the fields' ranges
or the options, but a span's length against its `minLength` and `maxLength`, which is judged first of all: a duration
of 80 digits of hours is refused for `MAX_LENGTH`, not `MAGNITUDE`. A limit refusal carries its `limit()`, its figure
as `bound()` and its `index()`:

| Limit | Of | What it counts | `bound()` | `index()` |
|---|---|---|---|---|
| `FRACTION_LENGTH` | a time, a date-time, a duration | the digits of a fraction of a second, a nanosecond's nine | 9 | the tenth digit |
| `MAGNITUDE` | a duration | its magnitude in nanoseconds, a signed 64-bit count | 9223372036854775807, 2<sup>63</sup> - 1 | the first digit of the component that takes it past |
| `MONTHS_RANGE` | a period | its months, a signed 32-bit count | 2147483647, or -2147483648 for a negative period | the first digit of the component that takes it past |

`DateTimeLimitException.bound()` is an `int`, and `SpanLimitException.bound()` a `long`, to hold the magnitude.

## The bound on a span's length

A span may be written with any number of leading zeros, and so may a count of seconds where a parser allows them, so
every read of one holds its text to a maximum length:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a duration, by every read of `Durations` and `DurationParser` | 64 | 512 | code points of the text |
| a period, by every read of `Periods` and `PeriodParser` | 64 | 512 | code points of the text |
| a count of seconds, by every read of `EpochSeconds` and `EpochSecondsParser` | 64 | 512 | code points of the text |

The bound is this library's: RFC 3339 and XML Schema give a span none. It is of the whole text, the sign, the `P` and every
zero included, or of the range where one is read. Every span is ASCII, a character a code point. A character beyond
ASCII, of which no span has any, is one, a surrogate pair one and a lone surrogate one. Octets count one a character of
their UTF-8 and one a maximal subpart of an ill-formed sequence, the U+FFFD a decoder puts in its place: `E2 82`, a
character cut short, is one. A date, a time and a date-time take no such option: their forms end at 10, 24 and 35
characters.

A text past its bound is refused for that, whatever else is wrong with it. A bound of `n` code points admits at most `2n`
UTF-16 units or `4n` octets. A text of more than those is refused with none read, one of at most `n` is not counted, and
one between is read only until what is left can change nothing: at most `2n` units or `4n` octets, so the cost does not
grow with the text. The refusal
is a `DurationConstraintException`, a `PeriodConstraintException` or an `EpochSecondsConstraintException`, and no
syntax refusal. Its `constraint()` is
`MAX_LENGTH`, or `MIN_LENGTH` where a caller has set a `minLength`, its `bound()` is the figure, and its message states
it, as `the text is longer than maxLength, 64 code points`. A text over a `maxLength` of 512, the most it may be set to,
can be moved no further: its receiver tells so by `bound()`. Every other constraint refusal, of a value and not a text's
length, answers `bound()` with -1, a date's, a time's and a date-time's among them.
A minor version may add a constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal
is a change a caller sees too ([Refusals](#refusals)).

**To tell a text too long from one that is no span** where `tryParse` is empty or `isValid` false, `parse` the text and
catch the one exception or the other, or build a parser reading a `DurationRefusal` or a `PeriodRefusal`
([below](#use)): it is called at `length` for the one and at `syntax` for the other, and nothing is thrown.

**To raise it**, a caller makes a parser:

```java
DurationParser<Duration> longer = Durations.parser().maxLength(128).build();
longer.parse("PT" + "0".repeat(80) + "90M");                             // 90 minutes, which Durations.parse refuses
```

The options are `maxLength`, from 1 to the greatest bound of the table, and `minLength`, which is 0 unless it is set. Any
other `maxLength`, a negative `minLength`, or one greater than `maxLength` is refused by `build()` with an
`IllegalArgumentException`. There is no way to say no bound: a text longer than 512 code points takes a parser of the
caller's own. **A value is written whatever its length**, and no value a caller holds is refused by `violation` for one.

## What it writes, and what it refuses

`text` writes what `parse` reads back to an equal value, with each fraction in the fewest digits that state it. A
period is the exception. It is written by its months, and reads back as its `normalized()` value:
`Period.ofMonths(18)` is written `P1Y6M` and reads back as `Period.of(1, 6, 0)`, the same months and not an equal
`Period`.

| Value | Written | Refused with a `…TextException`, the value having no text of the form |
|---|---|---|
| `LocalDate` | `2026-01-31` | a year outside `0000` to `9999` |
| `OffsetTime` | `10:15:30.25+05:30`; an offset of zero as the caller says, below | an offset with a seconds component |
| `OffsetDateTime` | `2026-01-31T10:15:30.25+05:30`; the same | either of the above |
| `Duration` | `PT25H30M0.5S`: hours carry the days, so `P3W` is `PT504H`; zero is `PT0S` | a magnitude past 2<sup>63</sup> - 1 ns |
| `Period` | `P1Y6M`: years carry every twelve months; zero is `P0M` | days, or months outside 32 bits |
| `Instant`, by `EpochSeconds.text` | `1659578233`, its count of seconds; zero is `0` | a fraction of a second |

**A zero offset of an `OffsetTime` or an `OffsetDateTime` is the caller's to say**, since the value cannot: `Times.text`
and `DateTimes.text` take a `ZeroOffset`, with no default, and write under `RFC_9557`. `ZeroOffset.UNKNOWN` is written
`Z` and `ZeroOffset.KNOWN` `+00:00`; a value at any other offset names it, and is written so whichever is given. An
`Instant` names no offset, and is the unknown offset:

```java
DateTimes.text(OffsetDateTime.of(2026, 1, 31, 10, 15, 30, 0, ZoneOffset.UTC), ZeroOffset.KNOWN);   // "…30+00:00"
DateTimes.text(instant.atOffset(ZoneOffset.UTC), ZeroOffset.UNKNOWN);                               // "…30Z"
```

`Times.writeText` and `DateTimes.writeText` write the fields under the reading they are given: the unknown offset
`Z` under `RFC_9557` and `-00:00` under `RFC_3339`, a known 0 `+00:00` under the first and `Z` under the second. A
text read and written under one reading says what it said; written under the other, it says something else.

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
the option:

```java
DurationParser<Duration> slot = Durations.parser().min(Duration.ZERO).max(Duration.ofHours(8))
        .multipleOf(Duration.ofMinutes(15)).build();
slot.parse("PT1H45M");                                                   // a Duration
slot.tryParse("PT1H50M");                                                // Optional.empty(): off the step
TimeParser<OffsetTime> millis = Times.parser().fractionDigits(3).build();
millis.isValid("10:15:30.0001Z");                                        // false: finer than a millisecond
```

`DateParser.ANY` and its siblings are the parsers with no option set. A parser is immutable, and safe to share between
threads where its two functions are, as the library's own are. A builder refuses options that contradict each other or
are out of range: both forms of one side, a lower bound above the upper or equal to it where either is exclusive, a step
not above zero, a `fractionDigits` outside 0 to 9, a duration's bound or step past 2<sup>63</sup> - 1 nanoseconds, a
period's with days, and [lengths](#the-bound-on-a-spans-length) that admit nothing. It does not look for a value the
options admit: a period's `min` of `P1M`, `max` of `P2M` and `multipleOf` of `P3M` build a parser, which refuses every
period.

A caller that builds its own value, or answers a refusal without an exception, builds a parser with two functions:
`reading(value, refusal)` on the builder, after any options. The value function receives the fields as primitives, and
the refusal the reason and index, or the option broken and the fields, or the limit, its bound and the index. A
refusal has a method for each kind, `syntax` and `constraint`; a time's, a date-time's, a duration's and a period's a
`limit`, told the limit, its bound and the index; and a duration's and a period's a `length`, told the option and its
bound. None has a default, since every one may be called, a span's `length` by every parser.
`DateRefusal.of(syntax, constraint)`, `TimeRefusal.of(syntax, constraint, limit)`,
`DurationRefusal.of(syntax, length, constraint, limit)` and their siblings make one of a lambda for each, and a kind the
caller does not answer itself is passed on to `throwing()`'s, as `DateRefusal.<Day>throwing()::constraint`.

`reading` returns a new builder of the options given so far, `DateParser.Builder<Day>` from a
`DateParser.Builder<LocalDate>`, and leaves the one it is called on as it was. Without it, a parser makes the
`java.time` value and refuses with `throwing()`. The parser's `parse` answers through the two functions, whole, over a
range or over a range of a `byte[]`, whose octets the refusal is handed as a `CharSequence`, a character an octet, so
that an index into it is an index into the array. `tryParse` makes its value with the value function and answers a
refusal empty itself, never calling the refusal; `isValid` and `violation` call neither. A value function that returns
null makes `parse` return null and `tryParse` empty. The fields are written back into a `byte[]` by `writeText`:

```java
record Day(int year, int month, int day) {}
DateParser<Day> days = Dates.parser().reading(Day::new, DateRefusal.of((text, from, to, reason, index) -> null,
        DateRefusal.<Day>throwing()::constraint)).build();
Day day = days.parse(octets, from, to);                                  // null where not a date
DurationParser<Long> nanos = Durations.parser().reading((seconds, nano) -> seconds * 1_000_000_000L + nano,
        DurationRefusal.throwing()).build();
long elapsed = nanos.parse("PT1.5S");                                    // the exception parse throws, if not
int end = DateTimes.writeText(2026, 1, 31, 10, 15, 30, 0, 0, false, ZReading.RFC_9557, buffer, at);
```

A validating parser that says why answers `Boolean.TRUE` where `isValid` answers true and `Boolean.FALSE` where it
answers false, its refusal keeping the reason and the index in a holder the caller owns. Neither answer allocates:

```java
final class Why { Enum<?> code; int index = -1; }
Why why = new Why();
DateTimeParser<Boolean> valid = DateTimes.parser().reading(
        (year, month, day, hour, minute, second, nano, offset, unknown) -> Boolean.TRUE,
        DateTimeRefusal.of((text, from, to, reason, index) -> {
            why.code = reason;
            why.index = index;
            return Boolean.FALSE;
        }, (text, from, to, parser, constraint, year, month, day, hour, minute, second, nano, offset, unknown) -> {
            why.code = constraint;
            return Boolean.FALSE;
        }, (text, from, to, limit, bound, index) -> {
            why.code = limit;
            why.index = index;
            return Boolean.FALSE;
        })).build();
valid.parse("2026-01-31T24:15:30Z");                                     // false: HOUR, at index 11
```

| Format | Value function's fields |
|---|---|
| date | `int year, int month, int day` |
| time | `int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset` |
| date-time | the date's, then the time's |
| count of seconds | `long seconds`, within the parser's bounds |
| duration | `long seconds, int nano`, as `Duration` holds them: `-PT1.5S` is `-2` and `500000000` |
| period | `int months` |

`offsetSeconds` is the offset as written, to `±23:59`, and `unknownOffset` is set for the unknown offset, which is
`-00:00`, and `Z` or `z` under the default reading. A leap second is refused whatever the functions, as `parse`
refuses it. `Times.of`, `DateTimes.of` and `Periods.of` are the value functions of a parser built without `reading`;
`LocalDate::of`, `Duration::ofSeconds` and `Instant::ofEpochSecond` are the others. A writer refuses fields no read
gives, and a `byte[]` too short, before it writes anything. A format's `write` appends to a `StringBuilder`
([Formats](#formats-one-class-that-reads-and-writes)).

## Formats: one class that reads and writes

`DateFormat`, `TimeFormat`, `DateTimeFormat`, `DurationFormat`, `PeriodFormat` and `EpochSecondsFormat` each read a
type's text and write it, under one set of options, from a builder. The builder takes the options a parser's does, of
the same names, and two refusals: `readRefusal` and `writeRefusal`, each the library's `throwing()` until given. A
refusal answers the exception to throw, and never a value; a caller wanting a value in place of a refusal uses a try
read. A format is immutable, is not generic, and is safe to share between threads where its refusals are.

Every format has the same reads. `read` and the type's simple name read the type the library answers: `readLocalDate`,
`readOffsetTime`, `readOffsetDateTime`, `readDuration`, `readPeriod`, and of a count both `readLong`, which allocates
nothing, and `readInstant`. `readString` answers the text as given, judged by every option. `readValue` answers what a
caller's value function makes of the fields, the function given at the read and not to the builder. Each has a form of
a range, and each but the try reads a form of a range of a `byte[]`; `tryRead…` of each answers empty in place of a
refusal, and `isValid` a boolean. Neither calls a refusal, and neither makes an exception.

```java
DurationFormat slot = DurationFormat.builder().min(Duration.ZERO).max(Duration.ofHours(8))
        .multipleOf(Duration.ofMinutes(15)).build();
Duration d = slot.readDuration("PT1H45M");
String kept = slot.readString("PT1H45M");                                // as given, judged by every option
Optional<Duration> none = slot.tryReadDuration("PT1H50M");               // empty: off the step
record Day(int year, int month, int day) {}
Day day = DateFormat.ANY.readValue("2026-01-31", Day::new);
StringBuilder sink = new StringBuilder();
slot.write(sink, d);                                                     // "PT1H45M"
DateFormat.ANY.write(sink, day.year(), day.month(), day.day());          // the parts a value function is handed
TimeFormat.ANY.write(sink, OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC), ZeroOffset.KNOWN);   // "10:00:00+00:00"
```

**A write appends what the same format's read gives back as the same value, and refuses where that read would
refuse.** It writes the value's type, the parts its value function is handed, and a `String`, which it appends as
given where `readString` reads it. A refused write appends nothing. The text is what `text` writes, but that a time's
and a date-time's zero offset is spelt under the format's `ZReading`, as `writeText` spells it. Since a write is judged
by the format's options, it refuses a value they refuse, a text outside the lengths, a count of more digits than
`maxDigits`, and a count past the format's bounds, which are the years 0000 to 9999 unless set: a format writes only
what it reads. A value the form has no text for is refused with the `…TextException` `text` refuses it with, and a
part outside what a read hands a value function, a month of 13 or an hour of 24, is the caller's error and an
`IllegalArgumentException`.

| A format's write refuses | For |
|---|---|
| a value an option refuses | the format's constraint, by `writeRefusal.constraint` |
| a text whose length is outside `minLength` and `maxLength`: `PT24H` under `maxLength(3)`, though `P1D` reads | the same |
| a count of more digits than `maxDigits` | `DateTimeSyntaxException.Reason.DIGIT`, by `writeRefusal.syntax` |
| a `String` the read refuses | the read's reason and index, constraint or limit |
| a year outside `0000` to `9999`, an offset with seconds, a fraction of a count, a magnitude past 2<sup>63</sup> - 1 ns, a period's days or months outside 32 bits | `DateTimeTextException` or `SpanTextException`, by `writeRefusal.unwritable` |

## What a parse allocates

Bytes allocated per call, for `2026-01-31`, `10:15:30.25+05:30`, `2026-01-31T10:15:30.25+05:30`, `P1DT1H30M0.5S`,
`P1Y6M` and the count `1659578233`, each refused with one character out of place or one field out of range. **Beyond
the value** is what a successful call allocates and drops: its bytes less those of the value built directly. A
`tryParse`'s `Optional` (16 bytes) is counted beyond the value. For a form that returns a `boolean`, the figure is
everything it allocates. A thrown refusal is the exception, its message and its stack trace, most of it the stack
trace, which grows with the caller's stack: these were measured with the parse called from a frame 104 deep, as the
trace counts frames. A constraint exception's message is made when it is asked for, so its refusal is the exception
and its stack trace, the same 2,800 bytes for every format.

The text is read by index and never copied short of a refusal, so a whole text, a range `[from, to)`, a
`CharSequence` that is not a `String` and a range of a `byte[]` cost the same; each is measured, and each gives the
figure in its row.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `Dates.parse`, `DateParser.ANY.parse` | `LocalDate` (24) | 0 | 2,880 | |
| `Dates.tryParse` and `ANY`'s | `Optional<LocalDate>` | 16: the `Optional` | | 0 |
| `Dates.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `DateParser`, `.parse` | `LocalDate` (24) | 0 | 2,800, outside its bounds | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Times.parse`, `TimeParser.ANY.parse` | `OffsetTime` (48) | 0 | 2,888 | |
| `Times.tryParse` and `ANY`'s | `Optional<OffsetTime>` | 16 | | 0 |
| `Times.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `TimeParser`, `.parse` | `OffsetTime` (48) | 0 | 2,800 | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `DateTimes.parse`, `DateTimeParser.ANY.parse` | `OffsetDateTime` (96) | 0 | 2,872 | |
| `DateTimes.tryParse` and `ANY`'s | `Optional<OffsetDateTime>` | 16 | | 0 |
| `DateTimes.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `DateTimeParser`, `.parse` | `OffsetDateTime` (96) | 0 | 2,800 | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Durations.parse`, `DurationParser.ANY.parse` | `Duration` (24) | 0 | 2,864 | |
| `Durations.tryParse` and `ANY`'s | `Optional<Duration>` | 16 | | 0 |
| `Durations.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a configured `DurationParser`, `.parse` | `Duration` (24) | 0 | 2,800, off its step | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `Periods.parse`, `PeriodParser.ANY.parse` | `Period` (24) | 0 | 2,952 | |
| `Periods.tryParse` and `ANY`'s | `Optional<Period>` | 16 | | 0 |
| `Periods.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a configured `PeriodParser`, `.parse` | `Period` (24) | 0 | 2,800, off its step | |
| the same parser, `.tryParse` / `.isValid` | | 16 / 0 | | 0 |
| `EpochSeconds.parseLong`, `EpochSecondsParser.ANY.parseLong` | `long` | 0 | 2,872 | |
| `EpochSeconds.tryParseLong` and `ANY`'s | `OptionalLong` | 24: the `OptionalLong` | | 0 |
| `EpochSeconds.parse`, `EpochSecondsParser.ANY.parse` | `Instant` (24) | 0 | 2,872 | |
| `EpochSeconds.tryParse` and `ANY`'s | `Optional<Instant>` | 16 | | 0 |
| `EpochSeconds.parseText` / `tryParseText` and `ANY`'s | `String` (56) / its `Optional` | 0 / 16 | 2,872 | 0 |
| `EpochSeconds.isValid` and `ANY`'s | `boolean` | 0 | | 0 |
| a bounded `EpochSecondsParser`, `.parse` / `.parseLong` | | 0 | 2,800, outside its bounds | |
| an `EpochSecondsParser` of `maxDigits`, `.parse` / `.parseLong` | | 0 | 2,872, past its digits | |
| the same parser, `.tryParse` / `.tryParseLong` / `.isValid` | | 16 / 24 / 0 | | 0 |
| any format, a parser built `reading` a caller's functions, `.parse` | what they return | 0 | | 0, and 0 for a bound |
| the same, of a `byte[]` | | 0 | | 16: the view the refusal is handed |
| the same parser, `.tryParse` | `Optional` of what the value function returns | 16: the `Optional` | | 0 |
| a validating parser, `Boolean.TRUE` and a refusal that records why | `Boolean` | 0 | | 0 |
| a duration, a period or a count of seconds past the bound on its length, by any of these | | | 2,800 | 0, and 16 for a caller's refusal of a `byte[]` |
| a time or a date-time past a limit, by `parse`: a fraction of ten digits | | | 2,968 | 0 |
| a duration past its magnitude, `P106752D`, by `parse` | | | 2,944 | 0 |
| a period past its months, `P2147483648M`, by `parse` | | | 2,952 | 0 |
| `writeText` of any format | the index after it | 0 | | |

**A time or a date-time allocates more for some offsets.** An offset of a whole number of quarter hours, as the
table's `+05:30` is, is made once and kept; any other is made on each call. An offset beyond `±18:00`, which
`ZoneOffset` cannot hold, is read to a value at UTC in the time written, which is dropped for the same value moved
back by the offset. Here the value is counted with its offset already made:

| Text | Beyond the value |
|---|---|
| `10:15:30Z`, `10:15:30+05:30` | 0 |
| `10:15:30+05:31` | 128: the `ZoneOffset` and its id, which the value keeps, and what the JDK drops in making them |
| `2026-01-31T10:15:30+05:31` | 128, the same |
| `21:30:00+20:00` | 48: the first `OffsetTime` |
| `2026-01-01T21:30:00+20:00` | 72: the first `OffsetDateTime`, its `LocalDate` shared with the second |
| `2026-01-31T10:15:30+20:00` | 96: the first `OffsetDateTime`, the date at UTC being another |

`isValid` and a parser reading a caller's functions make no offset and no value, and allocate nothing for any of these.

The caller's functions measured capture nothing and build nothing; the validating parser's refusal writes its reason
to a static field. `text` allocates the `String` it returns and,
beyond it, the `byte[]` the text is built in: 32 bytes for the date, 40 for the time, 56 for the date-time, 48 for
the duration and 24 for the period above, and none for a count of seconds, whose `String` is the one it is written in.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2's escape analysis removes an object, such as the
`Optional` a `tryParse` returns, at some call sites and not at others. So each figure is the most that call allocates,
of the text measured. Each is the same on JDK 21 and JDK 27, whose default is compact object headers: the
measurement turns them off, so that one layout is measured.

The two `+05:31` rows are the exception. Their figure is the JDK's own work, the `ZoneOffset` the value keeps, and
it differs by JDK: 128 bytes on JDK 21 to 25, 224 on JDK 26. The test holds each against the `ZoneOffset` the JDK
that runs the test makes.

`DateTimeParseAllocationTest` and `SpanParseAllocationTest` hold every figure as a ceiling, and a figure of zero to
zero: a call that does not throw against the same objects built directly on the JDK that runs the test, and a thrown
refusal against its figure in the table. A call fails them only by allocating more, since a figure guards against a
regression and a JDK that allocates less has made none. `./gradlew parseAllocation` runs them, and `test` runs them.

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
| `Dates.parse` / `isValid` / reading a caller's functions / of a `byte[]` | 15 / 14 / 13 / 14 | `LocalDate.parse`: 73 |
| `Times.parse` / reading a caller's functions | 24 / 20 | `OffsetTime.parse`: 282 |
| `DateTimes.parse` / `isValid` / reading a caller's functions | 71 / 28 / 28 | `OffsetDateTime.parse`: 463 |
| `DateTimes.parse` of a `byte[]`, reading a caller's functions | 23 | |
| `DateTimes.parse` of `Instant.toString()`'s texts | 69 | `Instant.parse`: 306 |
| `Durations.parse` / reading a caller's functions | 28 / 29 | `Duration.parse`: 151 |
| `Periods.parse` / reading a caller's functions | 17 / 17 | `Period.parse`: 99 |
| `Dates.text` / `writeText` | 8.9 / 4.1 | `LocalDate.toString()`: 22 |
| `Times.text` / `writeText` | 19 / 13 | `OffsetTime.toString()`: 28 |
| `DateTimes.text` / `writeText` | 23 / 23 | `OffsetDateTime.toString()`: 45 |
| `Durations.text` / `writeText` | 28 / 15 | `Duration.toString()`: 23 |
| `Periods.text` / `writeText` | 15 / 7.1 | `Period.toString()`: 8.6 |

Most of a date-time's `parse` is making the `OffsetDateTime`: the text is read in 28.

## Building

```
scripts/fetch-suite.sh           # the hub's conformance suite, at the commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-datetime:1.0.1-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it. The tests include the hub's conformance suite, read from `.suite/`,
and fail without it: `scripts/fetch-suite.sh` fetches it.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-datetime/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
project's conformance suite at version `MAJOR.MINOR` is the hub at the tag `vMAJOR.MINOR.0`.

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
