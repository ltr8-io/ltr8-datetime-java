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
It defines no value type of its own. A format, `DateFormat`, `TimeFormat`, `DateTimeFormat`, `DurationFormat` or
`PeriodFormat`, reads the text strictly and writes it, one type under one set of options, and judges the value against
bounds, a grid of fractional seconds and, for a span, a step; `STANDARD` of each is the format of no option
([below](#formats-one-class-that-reads-and-writes)). `EpochSecondsFormat` reads a count of seconds to an `Instant` or
a `long`, and writes it ([below](#a-count-of-seconds-from-the-epoch)).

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
the preferred reference. RFC 3339 as first written read `Z` as `+00:00`, and that reading is an option of the format
of a time and a date-time, `zReading(ZReading.RFC_3339)`; `ZReading.RFC_9557` is the default. The instant is the same
under both, and so is every bound's answer.

| Text | `RFC_9557`, the default | `RFC_3339` |
|---|---|---|
| `Z`, `z` | the unknown offset | a known 0 |
| `+00:00` | a known 0 | a known 0 |
| `-00:00` | the unknown offset | the unknown offset |

**`OffsetTime` and `OffsetDateTime` cannot hold the unknown offset.** Each of `Z`, `z`, `+00:00` and `-00:00` is read
to the one `ZoneOffset.UTC`, so the value read does not say which the text was, and a write of the value cannot tell
them apart. A caller who needs the mark reads with its own value function, `readValue(text, value)`, which is told it
as `unknownOffset`, and writes the fields back with the format's write of parts, under the same reading:

```java
record Stamp(OffsetDateTime at, boolean unknownOffset) {}
DateTimeValue<Stamp> stamp = (year, month, day, hour, minute, second, nano, offset, unknown) -> new Stamp(
        DateTimes.of(year, month, day, hour, minute, second, nano, offset, unknown), unknown);
DateTimeFormat.STANDARD.readValue("2026-01-31T10:15:30Z", stamp).unknownOffset();        // true
DateTimeFormat.STANDARD.readValue("2026-01-31T10:15:30+00:00", stamp).unknownOffset();   // false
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

`DurationFormat` and `PeriodFormat` state each form exactly against RFC 3339 and XML Schema. A span's refusal is a
`SpanSyntaxException`, with a reason and an index, or, past the magnitude, the months or a fraction's nine digits, a
`SpanLimitException`.

A duration or a period of more than 64 code points is refused for its length, unless the caller sets another bound:
[below](#the-bound-on-a-spans-length).

**A refusal holds nothing of the text, and is safe to log**: no character of it, and no field or value read from it. A syntax
refusal's message states what was wrong and the index, counted in the caller's own text, as `expected a digit at index 9` or
`the month at index 5 is outside 01 to 12`. A constraint refusal's states the option and its value, the format's own, as `the
date is before min 2026-01-01`; a limit's states the limit's figure and the index; and a writer's what the form cannot spell,
not the value. A refusal has no cause. A caller that wants to show its text quotes it itself, with ltr8-unicode-units'
`io.ltr8.unicode.units.Quote`.

## A count of seconds from the epoch

`EpochSecondsFormat` reads a count of seconds from 1970-01-01T00:00:00Z, leap seconds not counted, as POSIX counts them,
and a negative count as [RFC 9651](https://www.rfc-editor.org/rfc/rfc9651#section-3.3.7)'s Date does. Its form is
`["-"] 1*DIGIT`: an optional `-` and one or more of `0` to `9`, with no `+`, no fraction, no exponent and no leading
`0`. `-0` is 0. The digits are read by this library, as it reads every other digit. RFC 9651's Date after its `@`,
and [RFC 7519](https://www.rfc-editor.org/rfc/rfc7519#section-2)'s NumericDate without a fraction, are such counts
under their own rules, which a format's options state ([below](#rfc-9651s-date)).

The format answers a count as `readInstant`, `readLong`, `readValue` of a caller's function and `readString`, the text
as given, each with its `tryRead` and the range forms, and `isValid` beside them:

| Read | Returns | `007` with leading zeros allowed |
|---|---|---|
| `readInstant` | the `Instant`, the JDK's type for an instant | `1970-01-01T00:00:07Z` |
| `readLong` | the count, a `long`, which allocates nothing | `7` |
| `readString` | the text as given, judged by every option | `"007"` |

The count's own text, `-` and digits with no leading zero, is `EpochSeconds.text(readLong(text))` of a count in the
years 0000 to 9999, and the format's own `write(sink, readLong(text))` of any count it reads.

```java
Instant at = EpochSecondsFormat.STANDARD.readInstant("1659578233");    // 2022-08-04T01:57:13Z
long seconds = EpochSecondsFormat.STANDARD.readLong("-0");              // 0
OptionalLong none = EpochSecondsFormat.STANDARD.tryReadLong("1.5");     // empty: DIGIT at index 1
EpochSecondsFormat wide = EpochSecondsFormat.builder().min(-999_999_999_999_999L)
        .max(999_999_999_999_999L).build();                             // the widest bounds
wide.readLong("999999999999999");                                       // 999999999999999
```

**The count is held to the years 0000 to 9999** of the other formats unless a bound is set: `min` is
`-62167219200` and `max` `253402300799` where no bound of that side is set, so `253402300800` is refused for `MAX`.
A format's `min`, `exclusiveMin`, `max` and `exclusiveMax` are counts of seconds, each from `-999999999999999` to
`999999999999999`, the range of an RFC 9651 Integer, some 31.7 million years either side; a bound past them, by its
own figure, makes no format. A text of more digits than any bound reaches is refused for its bound, whatever its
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

**A format answers through a caller's functions**, as every other format does: `readValue(text, value)` makes its
value with an `EpochSecondsValue`, `of(long seconds)`, and a format built with `readRefusal` answers a refusal with
the exception its `EpochSecondsFormat.ReadRefusal` returns, whose `syntax`, `length` and `bound` take what the
other formats' do, and whose `maxDigits` is handed a digit past `maxDigits` with the bound and its index, which the
library's own refusal throws as `DIGIT` at that index. Every read of the format refuses through it, and its `tryRead`
forms answer a refusal empty.

**A count names no offset.** `EpochSeconds.dateTime(seconds)` is the `OffsetDateTime` at `ZoneOffset.UTC`, which is
the unknown offset, written `Z` by `DateTimeFormat.STANDARD.write(sink, dateTime)`; it is a value function a format's
`readValue` may be given. A count outside the years 0000 to 9999, which a format with wider bounds admits, is a
date-time all the same, of a year a format's write refuses for `YEAR`.

**The writer** is the format's `write(sink, long)`, `write(sink, Instant)` and `write(destination, offset, long)`,
which write a count within the format's bounds and refuse the rest, as its read would. `EpochSeconds.text(long)`,
`EpochSeconds.text(Instant)` and `EpochSeconds.writeText(long, byte[], int)` write as `EpochSecondsFormat.STANDARD`
does: a count in the years 0000 to 9999, -62,167,219,200 to 253,402,300,799, and an
`EpochSecondsConstraintException` for `MIN` or `MAX` of any other, with nothing written. A count past those years is
written by a format of wider bounds, `-999999999999999` to `999999999999999` at the widest. An `Instant` with a
fraction of a second is refused first, whatever its count, an
`EpochSecondsTextException` for `Reason.FRACTION`, and not cut to whole seconds. It is the count's own exception, so
that a caller of RFC 3339 switches over `DateTimeTextException`'s `YEAR` and `OFFSET_SECONDS` and no reason its writes
cannot give.

### RFC 9651's Date

[RFC 9651](https://www.rfc-editor.org/rfc/rfc9651#section-4.2.9)'s Date is `@` and an Integer, of at most fifteen
digits, which may be led by zeros (section 4.2.4). A caller takes the `@` and reads the rest with this format, whose
`maxDigits` counts the fifteen:

```java
EpochSecondsFormat date = EpochSecondsFormat.builder().allowLeadingZeros(true).maxDigits(15)
        .min(-999_999_999_999_999L).max(999_999_999_999_999L).build();
date.readLong("000000000000007");                                      // 7
date.readInstant("1000000000000000");                                  // DIGIT at index 15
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
| constraint | moves an option of the format | `DateConstraintException`, `TimeConstraintException`, `DateTimeConstraintException`, `EpochSecondsConstraintException` | `DurationConstraintException`, `PeriodConstraintException` |
| limit | stores the value another way, or reads it with another reader: no option moves a limit | `DateTimeLimitException` | `SpanLimitException` |

A caller catches the base and switches over it with no `default`, which the compiler checks covers every kind:

```java
try {
    return DurationFormat.STANDARD.readDuration(text);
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
writer's refusal of a value the form cannot spell, `DateTimeTextException`, `EpochSecondsTextException` or
`SpanTextException`, is none of them; a format's write refuses what its read would refuse with the read's kinds.
Refusals are not meant to be serialized; no serialized form is kept between versions.

The limits are the library's own, the same in every port. Each is judged after the form and before the fields' ranges
or the options, but a span's length against its `minLength` and `maxLength`, which is judged first of all: a duration
of 80 digits of hours is refused for `MAX_LENGTH`, not `MAGNITUDE`. A limit refusal carries its `limit()`, its figure
as `bound()` and its `index()`:

| Limit | Of | What it counts | `bound()` | `index()` |
|---|---|---|---|---|
| `FRACTION_LENGTH` | a time, a date-time, a duration | the digits of a fraction of a second, a nanosecond's nine | 9 | the tenth digit |
| `MAGNITUDE` | a duration | its magnitude in nanoseconds, a signed 64-bit count | 9223372036854775807, 2<sup>63</sup> - 1 | the first digit of the component that takes it past |
| `MONTHS_RANGE` | a period | its months, a signed 32-bit count | 2147483647, or -2147483648 for a negative period | the first digit of the component that takes it past |

Every `bound()` is a `long`, a limit's and a constraint's alike, so a figure is read the same in each.

## The bound on a span's length

A span may be written with any number of leading zeros, and so may a count of seconds where a format allows them, so
every read of one holds its text to a maximum length:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a duration, by every read of `DurationFormat` | 64 | 512 | code points of the text |
| a period, by every read of `PeriodFormat` | 64 | 512 | code points of the text |
| a count of seconds, by every read of `EpochSecondsFormat` | 64 | 512 | code points of the text |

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
it, as `the text is longer than maxLength, 64 code points`. Its `count()` is the text's length in code points, of the
text read or, of a write, of the text the write would have written: `PT24H` under a `maxLength` of 3 is refused with
`bound()` 3 and `count()` 5. A format answers the most its builder takes, 512, by `maxLengthCeiling()`, on
`DurationFormat`, `PeriodFormat` and `EpochSecondsFormat`. A `MAX_LENGTH` refusal whose `bound()` is the format's
`maxLengthCeiling()` cannot be moved by raising the option.

**Every other constraint refusal**, of a value and not a text's length, answers `bound()` with the option's figure
where it is a whole number, and with -1 where the option is a value of the value's own type:

| Constraint | Of | `bound()` | The refusal's hook is handed |
|---|---|---|---|
| `FRACTION_DIGITS` | a time, a date-time, a duration | `fractionDigits` | `fractionDigits(…, long bound)`, the same figure |
| `MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX` | a count of seconds | the bound's count of seconds, the option's or, where neither of its side is set, `-62167219200` or `253402300799` | `bound(…, long bound)`, the same figure |
| `MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX` | a date, a time, a date-time, a duration, a period | -1 | `bound(…, bound)`, the bound in its own type |
| `MULTIPLE_OF` | a duration, a period | -1 | `bound(…, bound)`, the step in its own type |

`count()` is a length's alone: a duration's, a period's and a count's answer it with -1 for every other constraint. A
refusal holds no figure read from the text.
A minor version may add a constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal
is a change a caller sees too ([Refusals](#refusals)).

**To tell a text too long from one that is no span** where a `tryRead` is empty or `isValid` false, read the text and
catch the one exception or the other, or build a format with a `DurationFormat.ReadRefusal` or a
`PeriodFormat.ReadRefusal` ([below](#use)): it is called at `length` for the one and at `syntax` for the other.

**To raise it**, a caller makes a format:

```java
DurationFormat longer = DurationFormat.builder().maxLength(128).build();
longer.readDuration("PT" + "0".repeat(80) + "90M");                      // 90 minutes, which STANDARD refuses
```

The options are `maxLength`, from 1 to the greatest bound of the table, and `minLength`, which is 0 unless it is set. Any
other `maxLength`, a negative `minLength`, or one greater than `maxLength` is refused by `build()` with an
`IllegalArgumentException`. There is no way to say no bound: a text longer than 512 code points takes a reader of the
caller's own. **A format's write refuses a value whose text its own read would refuse for its length**, as it refuses
a `String`: `PT24H` under `maxLength(3)`, though `P1D` reads.

## What it writes, and what it refuses

**The write rule: a value a format's read answers is a value that format's write writes**, on every host type and
of the parts its value function is handed, and the text written reads back to an equal value, with each fraction in
the fewest digits that state it. It holds for every option but a bound on the text's length, since a write spells a
value one way and a read admits others: `P1D` under `maxLength(3)` reads, and its write, `PT24H`, is refused for
`MAX_LENGTH`. That is the one exception of an option. The two others are the JDK's. A date-time read at an offset past
±18:00, which `ZoneOffset` cannot hold, is read as the instant at UTC (below), and where that instant's year at UTC is
outside 0000 to 9999 its write is refused `YEAR`: `0000-01-01T00:00:00+20:00` reads as `-0001-12-31T04:00Z`. Its
fields, from `readValue`, are written as read. And `readInstant`'s is wider, since an `Instant` keeps no offset at all:
every text whose instant's year at UTC is outside 0000 to 9999, at any offset, reads to an instant whose write is
refused `YEAR`: `0000-01-01T00:00:00+00:01` reads as an instant of the year -1. `readString`, given to
`write(String)`, is written as read, always. `WriteRuleTest` holds the three exceptions to exactly these cases.

A period a caller makes may not be one a read answers. It is written by its months, and reads back as its
`normalized()` value: `Period.ofMonths(18)` is written `P1Y6M` and reads back as `Period.of(1, 6, 0)`, the same months
and not an equal `Period`. A read answers the `normalized()` value, which reads back equal, and never a `Period` with
days.

| Value | Written | Refused with a `…TextException`, the value having no text of the form |
|---|---|---|
| `LocalDate` | `2026-01-31` | a year outside `0000` to `9999` |
| `OffsetTime` | `10:15:30.25+05:30`; an offset of zero as the caller says, below | an offset with a seconds component |
| `OffsetDateTime` | `2026-01-31T10:15:30.25+05:30`; the same | either of the above |
| `Duration` | `PT25H30M0.5S`: hours carry the days, so `P3W` is `PT504H`; zero is `PT0S` | a magnitude past 2<sup>63</sup> - 1 ns |
| `Period` | `P1Y6M`: years carry every twelve months; zero is `P0M` | days, or months outside 32 bits |
| `Instant`, by `DateTimeFormat` | `2026-01-31T04:45:30.25Z`, at UTC at the format's zero offset, below | a year at UTC outside `0000` to `9999` |
| `LocalTime`, by `TimeFormat` | `04:45:30.25Z`, the time of day at UTC, at the format's zero offset | none: every time of day has a text |
| `Instant`, by `EpochSecondsFormat` | `1659578233`, its count of seconds; zero is `0` | a fraction of a second |

**A zero offset of an `OffsetTime` or an `OffsetDateTime` is the format's or the caller's to say**, since the value
cannot: a write given a `ZeroOffset` takes it, and one given none takes the format's, `zeroOffset`, which is
`ZeroOffset.UNKNOWN` unless set. Under the default `ZReading`, `RFC_9557`, `ZeroOffset.UNKNOWN` is written `Z` and
`ZeroOffset.KNOWN` `+00:00`; a value at any other offset names it, and is written so whichever is given. **An `Instant`
names no offset, and is written at UTC at the format's `zeroOffset`**: by default `ZeroOffset.UNKNOWN`, as the hub's
rule has a bare instant, `Z` under `RFC_9557` and `-00:00` under `RFC_3339`; a format of `ZeroOffset.KNOWN` writes
`+00:00` under the first and `Z` under the second, so a format of RFC 3339 that writes an instant ending `Z` sets
`zeroOffset(ZeroOffset.KNOWN)`. A time's `LocalTime`, the time of day at UTC, is written the same way. Each reads back
to the same instant or time:

```java
StringBuilder sink = new StringBuilder();
DateTimeFormat.STANDARD.write(sink, instant);                                // "…30Z"
DateTimeFormat rfc3339 = DateTimeFormat.builder().zReading(ZReading.RFC_3339).build();
rfc3339.write(sink, instant);                                                // "…30-00:00"
DateTimeFormat.builder().zReading(ZReading.RFC_3339).zeroOffset(ZeroOffset.KNOWN).build()
        .write(sink, instant);                                               // "…30Z"
```

A format's write spells a zero offset under its `ZReading`, and so does its write of the fields: the unknown offset
`Z` under `RFC_9557` and `-00:00` under `RFC_3339`, a known 0 `+00:00` under the first and `Z` under the second. A
text read and written under one reading says what it said; written under the other, it says something else.

## Use

```java
LocalDate day = DateFormat.STANDARD.readLocalDate("2026-01-31");          // DateTimeSyntaxException if not
Optional<OffsetDateTime> at = DateTimeFormat.STANDARD.tryReadOffsetDateTime(text);
boolean isOne = TimeFormat.STANDARD.isValid(buffer, from, to);            // a range of a larger CharSequence
Duration elapsed = DurationFormat.STANDARD.readDuration("PT1H30M");       // SpanSyntaxException if not
StringBuilder sink = new StringBuilder();
PeriodFormat.STANDARD.write(sink, Period.ofMonths(18));                   // "P1Y6M"
```

A format admits only the values within its bounds, on its grid or step, and refuses the rest with the type's
constraint exception, `DateConstraintException` to `PeriodConstraintException`, whose `constraint()` names the
option ([Formats](#formats-one-class-that-reads-and-writes)):

```java
DurationFormat slot = DurationFormat.builder().min(Duration.ZERO).max(Duration.ofHours(8))
        .multipleOf(Duration.ofMinutes(15)).build();
slot.readDuration("PT1H45M");                                            // a Duration
slot.tryReadDuration("PT1H50M");                                         // Optional.empty(): off the step
TimeFormat millis = TimeFormat.builder().fractionDigits(3).build();
millis.isValid("10:15:30.0001Z");                                        // false: finer than a millisecond
```

`DateFormat.STANDARD` and its siblings are the formats with no option set. A format is immutable, and safe to share between
threads where its refusals are, as the library's own are. A builder refuses options that contradict each other or
are out of range: both forms of one side, a lower bound above the upper or equal to it where either is exclusive, a step
not above zero, a `fractionDigits` outside 0 to 9, a duration's bound or step past 2<sup>63</sup> - 1 nanoseconds, a
period's with days, and [lengths](#the-bound-on-a-spans-length) that admit nothing. It does not look for a value the
options admit: a period's `min` of `P1M`, `max` of `P2M` and `multipleOf` of `P3M` build a format, which refuses every
period.

A caller that builds its own value gives a value function at the read, `readValue(text, value)`, and one that answers a
refusal with its own exception gives the builder a refusal, `readRefusal(refusal)`, and for writes
`writeRefusal(refusal)`. The value function receives the fields as primitives. A read refusal has a method for each
kind, told what the text was refused for: `syntax`, the reason and index; `bound`, the option broken and its
value, the bound; a time's, a date-time's and a duration's `fractionDigits`, the digits it was held to; a time's, a
date-time's, a duration's and a period's `limit`, the limit, its bound and the index; a duration's, a period's and a
count's `length`, the option, the text's length and the bound; and a count's `maxDigits`, the bound and the index. Each
answers the exception the read throws, and none a value. None has a default, since every one may be called.
`throwing()` of each refusal interface is the library's, and a kind a caller does not answer itself is passed on to
it.

A read answers through the two, whole, over a range or over a range of a `byte[]`. **A read's refusal is handed the
very sequence the read was given, the same reference, with the range**, and a read of a `byte[]` hands a view of the
same array as a `CharSequence`, a character an octet, made only where it is refused, so that an index into it is an
index into the array (`SecondPassTest` holds both). `tryReadValue` makes
its value with the value function and answers a refusal empty itself, never calling the refusal; `isValid` and
`isWritable` call neither. A value function may not answer null: a read through it, `readValue` and `tryReadValue`
alike, throws a `NullPointerException`, "the value function answered null", so that no read answers null and an empty
`tryReadValue` is a refusal.
The fields are written back by the format's write of parts, into a `StringBuilder` or from an offset of a `byte[]`:

```java
record Day(int year, int month, int day) {}
Day day = DateFormat.STANDARD.tryReadValue("2026-01-31", Day::new).orElse(null);          // null where not a date
long elapsed = DurationFormat.STANDARD.readValue("PT1.5S", (seconds, nano) -> seconds * 1_000_000_000L + nano);
StringBuilder sink = new StringBuilder();
DateFormat.STANDARD.write(sink, day.year(), day.month(), day.day());
int end = DateTimeFormat.STANDARD.write(buffer, at, 2026, 1, 31, 10, 15, 30, 0, 0, false);  // the index after
```

A refusal answers an exception and never a value, so a validating read that says why, answering a value in place of a
refusal, is no longer made of the refusal: a caller asks `isValid` or a `tryRead`, and reads again with the throwing
refusal where it wants the reason and the index.

**A write refusal is handed text, and never the value.** A write of a `String` hands the caller's own text, the same
reference. A write of a value or of parts hands the text the write would have appended had it not been refused: the
format's spelling applied, its zero offset as `Z` or `-00:00` among it, and its bounds ignored, since the value broke
one. That text is spelt only when the refusal is called, never by a write that succeeds and never by `isWritable`, so a
refused write of a value allocates its text and nothing else (below). A value the form has no text for, a year of 10000,
an offset with seconds, a period with days, is handed nothing of the value: `unwritable` is handed the format and the
reason alone. A write's `length` is handed no text, of a `String` or of a value, but the format, the constraint, the
count and the bound, so a write refused for its length spells nothing. The library's own refusal holds nothing of what
it is handed; a caller whose data may be logged words its own message from the text.

**Every refusal method is handed the format that refused**, after the text, and the range of a read, and before the
reason, the constraint or the limit, so that a caller's refusal reads the options back from it. Each format nests its
own pair, so the argument is typed: a `DurationFormat` to a duration's refusal, never `Object`. **The bound broken is
handed in its own type**: a `LocalDate`, an `OffsetTime`, an `OffsetDateTime`, a `Duration` or a `Period`, a count's
`long`, and a figure, a length or the digits, as a `long`. A value's bound or step goes to `bound`. A length has its own
method, `length`, on both refusals of a duration, a period and a count, handed the constraint, `MIN_LENGTH` or
`MAX_LENGTH`, the text's length in code points, counted only then, a range of octets as UTF-8, and the bound in force.
`fractionDigits` has its own, since its bound is a count of digits and not a value; so `bound` never receives
`MIN_LENGTH`, `MAX_LENGTH` or `FRACTION_DIGITS`, and no method is left for a constraint with no figure. The read
refusal's methods:

| Method | Reached by | A caller does with it |
|---|---|---|
| `syntax(text, from, to, format, reason, index)` | every read of a text not of the form | says what was wrong and where |
| `bound(text, from, to, format, constraint, bound)` | a value outside a bound or off a step | names the bound and its value |
| `fractionDigits(text, from, to, format, bound)` | a time's, a date-time's or a duration's fraction past `fractionDigits` | names the digits allowed |
| `length(text, from, to, format, constraint, count, bound)` | a duration's, a period's or a count's text outside its lengths | states the length found and the one allowed |
| `limit(text, from, to, format, limit, bound, index)` | a time, a date-time, a duration or a period past a limit | tells the caller to read with another type |
| `maxDigits(text, from, to, format, bound, index)` | a count of more digits than `maxDigits` | names the digits allowed, as RFC 9651's fifteen |

The write refusal's, each but `length` and `unwritable` handed the text described above:

| Method | Reached by | A caller does with it |
|---|---|---|
| `syntax(text, format, reason, index)` | a `String` written, which the read refuses; no write of a value | says what was wrong and where |
| `bound(text, format, constraint, bound)` | a `String`, a value or parts outside a bound or off a step | names the field's facet and its value |
| `fractionDigits(text, format, bound)` | the same, past `fractionDigits`: a time's, a date-time's and a duration's | names the digits allowed |
| `length(format, constraint, count, bound)` | a duration's, a period's or a count's `String`, value or parts whose text is outside its lengths; it is handed no text | states the length and the bound |
| `limit(text, format, limit, bound, index)` | a `String` written past a limit; no write of a value | as the read's |
| `maxDigits(text, format, bound, index)` | a count, an `Instant` or a `String` of more digits than `maxDigits` | as the read's |
| `unwritable(format, reason)` | a value, or parts, the form has no text for | says which part has no text; the caller holds the value |

**Every index is into the text as it was given**, counted from its start and not from `from`: a ranged read of a text
at 3 of a buffer is refused at the whole read's index and 3, over a `CharSequence` and a `byte[]` alike, and a write of
a `String` at the whole read's index. A count's write of a `long` or an `Instant` past `maxDigits` is refused at the
index of the first digit past them in the text it hands its refusal, the text the write would make: `-123` under
`maxDigits(2)` at 3. No other write of a value has an index (`IndexFromTheStartTest`; the suite's runners hold it of
every case's ranged read).

```java
DateFormat.WriteRefusal named = new DateFormat.WriteRefusal() {
    public RuntimeException bound(CharSequence text, DateFormat format, DateConstraintException.Constraint c,
            LocalDate bound) {
        return new IllegalStateException("the field's date " + text + " breaks " + c + " " + bound);   // its own
    }
    // …each other method, as its own or by DateFormat.WriteRefusal.throwing()
};
```

| Format | Value function's fields |
|---|---|
| date | `int year, int month, int day` |
| time | `int hour, int minute, int second, int nano, int offsetSeconds, boolean unknownOffset` |
| date-time | the date's, then the time's |
| count of seconds | `long seconds`, within the format's bounds |
| duration | `long seconds, int nano`, as `Duration` holds them: `-PT1.5S` is `-2` and `500000000` |
| period | `int months` |

`offsetSeconds` is the offset as written, to `±23:59`, and `unknownOffset` is set for the unknown offset, which is
`-00:00`, and `Z` or `z` under the default reading. A leap second is refused whatever the functions, as every read
refuses it. `Times.of`, `DateTimes.of` and `Periods.of` are the value functions of a format's own reads;
`LocalDate::of`, `Duration::ofSeconds` and `Instant::ofEpochSecond` are the others. A writer refuses fields no read
gives, and a `byte[]` too short, before it writes anything. A format's `write` appends to a `StringBuilder`, or writes
the parts into a `byte[]` from an offset and answers the index after the text
([Formats](#formats-one-class-that-reads-and-writes)).

## Formats: one class that reads and writes

`DateFormat`, `TimeFormat`, `DateTimeFormat`, `DurationFormat`, `PeriodFormat` and `EpochSecondsFormat` each read a
type's text and write it, under one set of options, from a builder. Each host type has one read and one write in the
plain shapes, `readX(CharSequence)`, `readX(CharSequence, int, int)` and `write(StringBuilder, X)`, a `String` among
them, so a caller binds every format alike (`FormatSurfaceTest`). The builder takes the options, of the names
1.0.0's parsers gave them, and two refusals: `readRefusal` and `writeRefusal`, each the library's `throwing()` until
given. A refusal answers the exception to throw, and never a value; a caller wanting a value in place of a refusal uses a try
read. A format is immutable, is not generic, and is safe to share between threads where its refusals are.

Every format has the same reads. `read` and the type's simple name read the type the library answers: `readLocalDate`,
`readOffsetTime`, `readOffsetDateTime`, `readDuration`, `readPeriod`, and of a count both `readLong`, which allocates
nothing, and `readInstant`. A date-time format reads an `Instant` too, `readInstant`, the instant the text names at
every offset it spells, past ±18:00 and outside the years at UTC as well, and writes it. A time format reads a
`LocalTime`, `readLocalTime`, the time of day at UTC the text names, so that `10:15:30+05:30` and `04:45:30Z` read
equal, and writes it at an offset of zero. **A value that one primitive holds exactly is read as that primitive**, so
that nothing is boxed: a count's `readLong`, a duration's `readLong`, its nanoseconds, which hold every duration a read
answers, since its magnitude is at most 2<sup>63</sup> - 1 ns, and a period's `readInt`, its months. Each is written
back by `write(sink, long)` or `write(sink, int)`, and each allocates nothing. `readString` answers the text as given,
judged by every option. `readValue` answers what a caller's value function makes of the fields, the function given at
the read and not to the builder. Each has a form of a range and a form of a range of a `byte[]`, and `tryRead…` of each,
in the same three forms, answers empty in place of a refusal, and `isValid` a boolean. Neither calls a refusal, and
neither makes an exception.

```java
DurationFormat slot = DurationFormat.builder().min(Duration.ZERO).max(Duration.ofHours(8))
        .multipleOf(Duration.ofMinutes(15)).build();
Duration d = slot.readDuration("PT1H45M");
String kept = slot.readString("PT1H45M");                                // as given, judged by every option
Optional<Duration> none = slot.tryReadDuration("PT1H50M");               // empty: off the step
record Day(int year, int month, int day) {}
Day day = DateFormat.STANDARD.readValue("2026-01-31", Day::new);
StringBuilder sink = new StringBuilder();
slot.write(sink, d);                                                     // "PT1H45M"
DateFormat.STANDARD.write(sink, day.year(), day.month(), day.day());          // the parts a value function is handed
TimeFormat.STANDARD.write(sink, OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC));                     // "10:00:00Z"
TimeFormat.STANDARD.write(sink, OffsetTime.of(10, 0, 0, 0, ZoneOffset.UTC), ZeroOffset.KNOWN);   // "10:00:00+00:00"
```

**A time's and a date-time's zero offset is the format's**, where a write is given none: `zeroOffset(ZeroOffset)` on
the builder, `ZeroOffset.UNKNOWN` until given. The JDK's value holds no mark of it, and the unknown offset claims
nothing of the local offset that the value does not hold, so it is the default: under the default `ZReading` it is
written `Z`, as `Instant.toString()` writes it. Under `RFC_3339` the unknown offset is `-00:00`, so a format that
reads `Z` as a known 0 and writes it back as `Z` sets `zeroOffset(ZeroOffset.KNOWN)`. A write given a `ZeroOffset`
uses that one. The option is no constraint and changes no read.

**An accessor answers what holds in the format.** An option with a default answers the value in force, the default
included: `minLength()` and `maxLength()` answer a `long`, 0 and 64 unless set; `zReading()` and `zeroOffset()` the
named value, `RFC_9557` and `UNKNOWN` unless set; `allowLeadingZeros()` a `boolean`, `false` unless set. A count's
`min()` and `max()` answer the year 0000's and the year 9999's counts where no bound of that side is set, and are empty
where `exclusiveMin` or `exclusiveMax` holds. An option whose absence is no restriction answers an `OptionalLong` or an
`Optional`, empty where unset: `fractionDigits()`, `maxDigits()`, a date's, a time's, a date-time's and a span's
bounds, and `multipleOf()`. A builder's figure, `minLength`, `maxLength`, `fractionDigits` and `maxDigits`, takes a
`long`, and `build` refuses one out of range, `maxLength(1L << 32)` among them, without narrowing it to an `int`.

**A write appends what the same format's read gives back as the same value, and refuses where that read would refuse.**
It writes the value's type, the parts its value function is handed, and a `String`, which it appends as given where
`readString` reads it. The parts are also written into a `byte[]`, the destination and the offset first,
`write(destination, offset, parts…)`, which answers the index after the text and refuses as the write into a
`StringBuilder` does. A refused write appends nothing and writes nothing, and a `byte[]` too short is refused before
anything is written. A time's and a date-time's zero offset is the format's or the one given, spelt under the format's
`ZReading`. Since a write is judged by the format's options, it refuses a value they refuse, a text outside the lengths,
a count of more digits than `maxDigits`, and a count past the format's bounds, which are the years 0000 to 9999 unless
set: a format writes only what it reads. A value the form has no text for is refused with a `…TextException`, a year
outside 0000 to 9999 given as a part among them, and a part outside what a read hands a value function, a month of 13 or
an hour of 24, is the caller's error and an `IllegalArgumentException`. **A write by parts checks in one order**: first
each part is one some value has, or the write is the caller's `IllegalArgumentException`; then the form can spell the
value, or the write is refused through `unwritable`; then the options, in judging order. So
`DateFormat.STANDARD.write(sink, 10000, 13, 40)` is an `IllegalArgumentException` for the month, and
`write(sink, 10000, 1, 1)` a `DateTimeTextException` for the year.

| A format's write refuses | For |
|---|---|
| a value an option refuses | the format's constraint, by `writeRefusal.bound` or `fractionDigits`, handed the text it would write |
| a text whose length is outside `minLength` and `maxLength`: `PT24H` under `maxLength(3)`, though `P1D` reads | the same, by `writeRefusal.length` |
| a count of more digits than `maxDigits` | `DateTimeSyntaxException.Reason.DIGIT`, by `writeRefusal.maxDigits`, handed the text it would write |
| a `String` the read refuses | the read's reason and index, constraint or limit, each handed the caller's text |
| a year outside `0000` to `9999`, an offset with seconds, a fraction of a count, a magnitude past 2<sup>63</sup> - 1 ns, a period's days or months outside 32 bits | `DateTimeTextException`, `EpochSecondsTextException` for a count, or `SpanTextException`, by `writeRefusal.unwritable`, handed nothing of the value |

**`isWritable` answers whether a write would succeed**, of a value or of the parts: true exactly where the write
writes, and false where it would refuse, for an option, a length of the text it would make, a value the form has no
text for, or a part no read gives. It never throws but for a null, calls neither refusal, makes no text and allocates
nothing. `isWritable(text)` of a `String` answers as `isValid(text)` does, since a write of a text writes it as given
where the read reads it. A value read is judged as the write of it: `PT05S` reads
under `minLength(5)`, and `isWritable` of the value read is false, since a write makes `PT5S`. It replaces 1.0.0's
`violation`, which answered the constraint broken: a caller who needs it writes, and the write refusal is handed it.

### From 1.0.0's helpers

The static helpers' reads and writes are gone, since each was a call on a format's `STANDARD`. `Dates` and
`Durations`, left with nothing, are gone; `Times.of`, `DateTimes.of` and `Periods.of`, the value functions of the
formats' own reads, stay, and so do `EpochSeconds.dateTime` and the count's text, which no format writes past its
bounds. `X` is `Date`, `Time`, `DateTime`, `Duration` or `Period`, and `Host` its value's type: `LocalDate`,
`OffsetTime`, `OffsetDateTime`, `Duration` or `Period`.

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

The writes into a `byte[]` take the destination first, as the writes into a `StringBuilder` take the sink, and answer
the index after the text. A format's write is judged by its options, so `STANDARD`'s refuses a value it would refuse to
read; 1.0.0's helpers refused the same. A year outside 0000 to 9999, and an offset not of whole minutes, given as
parts, are refused through the write refusal's `unwritable`, a `DateTimeTextException`, where `writeText` threw an
`IllegalArgumentException`; a duration's parts past 2<sup>63</sup> - 1 nanoseconds are a `SpanTextException` of
`MAGNITUDE` the same way.

`EpochSeconds`' reads were added after 1.0.0 and are gone before a release:

| Unreleased | Now |
|---|---|
| `EpochSeconds.parse(text)` / `tryParse` | `EpochSecondsFormat.STANDARD.readInstant(text)` / `tryReadInstant` |
| `EpochSeconds.parseLong(text)` / `tryParseLong` | `EpochSecondsFormat.STANDARD.readLong(text)` / `tryReadLong` |
| `EpochSeconds.parseText(text)` / `tryParseText` | `EpochSeconds.text(EpochSecondsFormat.STANDARD.readLong(text))`, or of `tryReadLong` |
| `EpochSeconds.isValid(text)` | `EpochSecondsFormat.STANDARD.isValid(text)` |
| `EpochSeconds.text(long)`, `text(Instant)`, `writeText(long, byte[], int)` | the same, which now refuse a count outside the years 0000 to 9999 for `MIN` or `MAX`, as `EpochSecondsFormat.STANDARD.write` does; a format of wider bounds writes the rest |
| `EpochSeconds.dateTime(long)` | the same |

## What a parse allocates

Bytes allocated per call, for `2026-01-31`, `10:15:30.25+05:30`, `2026-01-31T10:15:30.25+05:30`, `P1DT1H30M0.5S`,
`P1Y6M` and the count `1659578233`, each refused with one character out of place or one field out of range. **Beyond
the value** is what a successful call allocates and drops: its bytes less those of the value built directly. A
`tryRead`'s `Optional` (16 bytes) is counted beyond the value. For a form that returns a `boolean`, the figure is
everything it allocates. A thrown refusal is the exception, its message and its stack trace, most of it the stack
trace, which grows with the caller's stack: these were measured with the parse called from a frame 104 deep, as the
trace counts frames. A constraint exception's message is made when it is asked for, so its refusal is the exception
and its stack trace: 2,800 bytes for a date, 2,808 for a time and a date-time, whose exception holds its figure as a
`long`, and for a count, whose exception holds the count of a length's text as a `long`, and 2,816 for a duration and
a period, whose exception holds both.

The text is read by index and never copied short of a refusal, so a whole text, a range `[from, to)`, a
`CharSequence` that is not a `String` and a range of a `byte[]` cost the same; each is measured, and each gives the
figure in its row.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `DateFormat.STANDARD.readLocalDate` | `LocalDate` (24) | 0 | 2,880 | |
| `DateFormat.STANDARD.tryReadLocalDate` | `Optional<LocalDate>` | 16: the `Optional` | | 0 |
| `DateFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| a bounded `DateFormat`, `.readLocalDate` | `LocalDate` (24) | 0 | 2,800, outside its bounds | |
| the same format, `.tryRead…` / `.isValid` | | 16 / 0 | | 0 |
| `TimeFormat.STANDARD.readOffsetTime` | `OffsetTime` (48) | 0 | 2,888 | |
| `TimeFormat.STANDARD.tryReadOffsetTime` | `Optional<OffsetTime>` | 16 | | 0 |
| `TimeFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| a bounded `TimeFormat`, `.readOffsetTime` | `OffsetTime` (48) | 0 | 2,808 | |
| the same format, `.tryRead…` / `.isValid` | | 16 / 0 | | 0 |
| `DateTimeFormat.STANDARD.readOffsetDateTime` | `OffsetDateTime` (96) | 0 | 2,872 | |
| `DateTimeFormat.STANDARD.tryReadOffsetDateTime` | `Optional<OffsetDateTime>` | 16 | | 0 |
| `DateTimeFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| `DateTimeFormat.STANDARD.readInstant` | `Instant` (24) | 0 | its refusal is `readOffsetDateTime`'s, unmeasured here | |
| a bounded `DateTimeFormat`, `.readOffsetDateTime` | `OffsetDateTime` (96) | 0 | 2,808 | |
| the same format, `.tryRead…` / `.isValid` | | 16 / 0 | | 0 |
| `DurationFormat.STANDARD.readDuration` | `Duration` (24) | 0 | 2,864 | |
| `DurationFormat.STANDARD.tryReadDuration` | `Optional<Duration>` | 16 | | 0 |
| `DurationFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| a configured `DurationFormat`, `.readDuration` | `Duration` (24) | 0 | 2,816, off its step | |
| the same format, `.tryRead…` / `.isValid` | | 16 / 0 | | 0 |
| `PeriodFormat.STANDARD.readPeriod` | `Period` (24) | 0 | 2,952 | |
| `PeriodFormat.STANDARD.tryReadPeriod` | `Optional<Period>` | 16 | | 0 |
| `PeriodFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| a configured `PeriodFormat`, `.readPeriod` | `Period` (24) | 0 | 2,816, off its step | |
| the same format, `.tryRead…` / `.isValid` | | 16 / 0 | | 0 |
| `EpochSecondsFormat.STANDARD.readLong` | `long` | 0 | 2,872 | |
| `EpochSecondsFormat.STANDARD.tryReadLong` | `OptionalLong` | 24: the `OptionalLong` | | 0 |
| `EpochSecondsFormat.STANDARD.readInstant` | `Instant` (24) | 0 | 2,872 | |
| `EpochSecondsFormat.STANDARD.tryReadInstant` | `Optional<Instant>` | 16 | | 0 |
| a format's `readString` of a whole `String` | the same `String` | 0 | | 0 |
| `EpochSecondsFormat.STANDARD.isValid` | `boolean` | 0 | | 0 |
| a bounded `EpochSecondsFormat`, `.readInstant` / `.readLong` | | 0 | 2,808, outside its bounds | |
| an `EpochSecondsFormat` of `maxDigits`, `.readInstant` / `.readLong` | | 0 | 2,872, past its digits | |
| the same format, `.tryReadInstant` / `.tryReadLong` / `.isValid` | | 16 / 24 / 0 | | 0 |
| any format, `.readValue` of a caller's function, built with a caller's refusal answering an exception made once | what the function returns | 0 | | 0, and 0 for a bound |
| the same, of a `byte[]` | | 0 | | 16: the view the refusal is handed |
| the same format, `.tryReadValue` | `Optional` of what the value function returns | 16: the `Optional` | | 0 |
| a duration, a period or a count of seconds past the bound on its length, by any of these | | | 2,816, and 2,808 for a count | 0, and 16 for a caller's refusal of a `byte[]` |
| a time or a date-time past a limit, by a read: a fraction of ten digits | | | 2,976 | 0 |
| a duration past its magnitude, `P106752D`, by a read | | | 2,944 | 0 |
| a period past its months, `P2147483648M`, by a read | | | 2,952 | 0 |
| a format's `write` of the parts into a `byte[]`, and `EpochSeconds.writeText` | the index after it | 0 | | |
| a format's `write` of a value, its parts or a `String`, into a `StringBuilder` with room | | 0 | | |
| a duration's `readLong`, a period's `readInt` | `long`, `int` | 0 | | |
| a format's refused `write` of a `String`, of a value past a length, or of a value with no text, through a caller's refusal answering an exception made once | | | | 0 |
| a format's refused `write` of a value or its parts, the same | | | | the text it hands: 112 for a date, 136 for a time, 152 for a date-time, 144 for an instant, 128 for a duration, 104 for a period, 48 to 56 for a count |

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

`isValid` and a format's `readValue` of a caller's function make no offset and no value, and allocate nothing for any of
these. `isWritable` allocates nothing, true or false, of a value and of the parts.

The caller's functions measured capture nothing and build nothing; a caller's refusal answers one exception, made once
without a stack trace. `EpochSeconds.text` of a count it writes allocates the `String` it returns and nothing beyond
it, the `String` being the one the count is written in.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2's escape analysis removes an object, such as the
`Optional` a `tryRead` returns, at some call sites and not at others. So each figure is the most that call allocates,
of the text measured. Each is the same on JDK 21 and JDK 27, whose default is compact object headers: the
measurement turns them off, so that one layout is measured.

The two `+05:31` rows are the exception. Their figure is the JDK's own work, the `ZoneOffset` the value keeps, and
it differs by JDK: 128 bytes on JDK 21 to 25, 224 on JDK 26. The test holds each against the `ZoneOffset` the JDK
that runs the test makes.

`DateTimeParseAllocationTest`, `SpanParseAllocationTest`, `EpochSecondsParseAllocationTest` and
`FormatParseAllocationTest` hold every figure as a ceiling, and a figure of zero to
zero: a call that does not throw against the same objects built directly on the JDK that runs the test, and a thrown
refusal against its figure in the table. A call fails them only by allocating more, since a figure guards against a
regression and a JDK that allocates less has made none. `./gradlew parseAllocation` runs them, and `test` runs them.

## Speed

A date, a time and a date-time are read first in their exact form, every field in range: the digits judged without a
branch on each, the separators, then the fraction and the offset. Anything else, a leap second among it, falls back
to the scan of one character at a time, which alone names a refusal's reason and index; `ExactFormOracleTest` holds
the two to one answer. A span is read by the scan alone. `java.time`'s parsers are not used: they read ISO 8601's
wider forms, so their answer is not this grammar's.

Nanoseconds a call, measured of 1.0.0's facades and parsers, which the formats' reads and writes replace with the same
scanner and writer, and have not been measured again. The table names the calls measured: `Dates.parse` is now
`DateFormat.STANDARD.readLocalDate`, `text` a format's write into a `StringBuilder`, `writeText` its write into a
`byte[]`, and "reading a caller's functions" the parser's of then, a format's `readValue` now. Median of 14
timed runs over two JVMs, cycling through 1,024 distinct texts or values with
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
