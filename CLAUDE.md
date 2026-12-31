# ltr8-datetime — RFC 3339 dates, times and durations

A Java library, `io.ltr8.datetime`, for the dates and times of RFC 3339, and for the durations and periods cut from its
Appendix A as XML Schema 1.1 Part 2 cuts ISO 8601's duration. Its runtime dependencies are of the ltr8 family alone: it
may depend on another ltr8 library, and on nothing outside the family. It has one, ltr8-unicode-units
(`io.ltr8:ltr8-unicode-units` 1.0.0, module `io.ltr8.unicode.units`): a span's length in code points is that
library's, and this one holds no copy of it. Where the JDK answers one of those
questions alike and faster, ltr8-unicode-units takes the JDK's answer itself; this library does not go round it.

It reads and writes RFC 3339's `full-date`, `full-time` and `date-time` and the two spans, to and from `java.time`'s
`LocalDate`, `OffsetTime`, `OffsetDateTime`, `Duration` and `Period`, through a format of each, `DateFormat` to
`PeriodFormat`, that reads and writes the type under one set of options and judges bounds, a grid of fractional
seconds and a span's step; `STANDARD` of each is the format of no option. `EpochSecondsFormat` reads a count of seconds
from the epoch, `["-"] 1*DIGIT`, to an `Instant` or a `long`, and writes it; `EpochSeconds.text` and `writeText` write
as its `STANDARD` does, a count in the years 0000 to 9999. `Times`, `DateTimes` and `Periods` hold the value
functions of the formats' own reads, and no read or write. A format's builder takes the options and the caller's
refusals, `readRefusal` and `writeRefusal`, each answering the exception to throw; a read takes the caller's value
function (`readValue`), and the format is not generic. What the library answers is settled at the hub.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-datetime project, one library in several languages, managed from its hub,
`../ltr8-datetime` (`ltr8-io/ltr8-datetime`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by RFC 3339, or XML Schema 1.1 Part 2 for the
  durations and periods, and never by what another port answers.
- **The value's type is the host's, where it has one.** A date, a time, a date-time, a duration and a period are each
  answered with the JDK's own type for it, preferably an immutable one, and no new type is defined beside it: the
  library parses strictly itself, answers with the JDK's type, and adds what the type lacks as functions over it.
  Where the JDK has no such type, or its type cannot hold the standard's value exactly, the library defines its own.
  The ports agree in their answers, not in their types.
- **A read refuses with a typed exception of its kind**, syntax, constraint or limit, under its family's sealed base, that
  carries a stable reason, constraint or limit code and an index or figure, and nothing returns null. The reason and the
  index are the contract between ports; the message is this port's own. A check that answers a boolean, with no exception,
  stands beside it, `isValid`.
- **A change starts from an issue at the hub**, which commits and pull requests reference as `Refs ltr8-io/ltr8-datetime#N`
  and never close: an issue that names ports is closed at the hub, when its fix is released in every port it names. No issue
  is opened in this repository, and no pull request is taken from outside the project: a change is made across every port at
  once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own**. Every port at `X.Y` gives the answers of the
  conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the differences `docs/differences.md`
  lists. A minor or major version changes what a caller sees, and is released in every port together. A patch fixes
  this port alone: a defect against the suite, the cost, the build, or packaging that Java alone needs and that breaks
  no dependent. It changes no answer the suite asks for, and moves no other port's number. A prerelease, `-SNAPSHOT`,
  is this port's own and claims no alignment.

The library is written for TSON, and is brought here from its Java implementation (`litterat/ltr8-io-tson-java`), from
its module `ltr8-datetime`. A commit imported from there carries an `Imported-from:` trailer naming the original, and
an issue or pull request such a message names is that repository's (`litterat/ltr8-io-tson-java#N`).

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew test --tests "io.ltr8.datetime.<a test class>"   # but for the three ParseAllocationTest classes
./gradlew parseAllocation        # those three, what each parse allocates, in the interpreter; `test` runs it
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

The tests include the project's conformance suite, which `HubVectorsTest` reads from `.suite/cases/` through
`HubSuite`: the hub's `conformance/cases/` at the commit `SUITE_PIN` names, whose `README.md` is the contract the
reader is written to. `scripts/fetch-suite.sh` fetches it, from the sibling `../ltr8-datetime` when that holds the
commit and otherwise from GitHub, replaces a `.suite/` at another commit and leaves one at the pin alone. CI runs it
before the build. Without `.suite/`, or with `.suite/PIN` other than `SUITE_PIN`, the reader fails and says to run the
script; it never skips. `.suite/` is ignored by git and is in no jar. The reader parses the suite with `Json`, a
strict JSON reader in the test sources, since the JDK has none and JUnit stays the tests' one dependency.

`DateTimeParseAllocationTest`, `SpanParseAllocationTest` and `EpochSecondsParseAllocationTest` run on their own task,
`parseAllocation`, in the interpreter (`-Xint`), which allocates exactly what the bytecode does; the rest of the tests
keep the JIT. The README's allocation figures are measured there, each held as a ceiling and zero held to zero: a
figure guards against a regression, and a JDK that allocates less has made none. A call that does not throw is
compared with the same objects built directly; a thrown refusal with its figure, from a stack made up to a fixed
depth, since the runner's is not. The figures are of one object layout, which `parseAllocation` sets, since JDK 27's
default differs. A refusal builds no message by `String.format`, and a constraint exception's message, which writes a
bound by the JDK's `toString`, is made when it is asked for: each allocates differently on each JDK.

The module is `io.ltr8.datetime`, exports the one package of that name and requires `io.ltr8.unicode.units`, not
transitively (`PublicSurfaceTest`).

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-datetime`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each
   one that it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-datetime`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-datetime#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at
   the merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request sets `version` in `build.gradle.kts` to the release, gives `CHANGELOG.md`'s `## Unreleased` section
   its version and day, and gives the README its coordinates with the version in place of "Nothing is released yet".
   It is merged, CI is green for its merge commit on `main`, matched by SHA (`gh run list --commit <sha>`), and on the
   owner's word that commit is tagged `v<version>`.
2. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-datetime-<version>-central-bundle.zip`: the jars,
   the POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the
   `gpg` on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`. A
   machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its passphrase
   in `ORG_GRADLE_PROJECT_signingPassword`.
3. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
4. The owner publishes the held deployment in the Central Portal. Nothing else publishes it.
5. A pull request sets `version` to the next snapshot.

## Conventions

- Java 21, and a runtime dependency only of the ltr8 family, ltr8-unicode-units alone; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe the standards in words that read without them.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named.

- The port passes the project's conformance suite at the hub commit `SUITE_PIN` names, every case, skipping none: the
  port declares no capability it lacks (`HubVectorsTest`). Each case is asked of every entry point that answers it: the
  format and, with no option, the format's `STANDARD`; the value function, given to `readValue` and `tryReadValue`, the
  `java.time` value and the text as given, `readString`; whole and over a range; as text and as UTF-8 octets; and the
  write of what was read, which must give the read back. A count of seconds is asked for each of its three answers, the
  `Instant`, the `long` and the text, and a case that leaves a kind of question unasked fails (`HubEpochSeconds`). The
  suite is at version 3 of the case format: a `value` case is written by the format its options build, through every
  write of the value, its parts and a `byte[]`, the check of each, and the library's and a caller's write refusal, and
  with no option by `STANDARD` and the plain writes too; a text refused for a constraint on the value is read again
  without it and written; and a refusal's reason or constraint, its kind, and the `count` and the bound of a length
  are compared, of a read and of a write (`HubWrites`). Where a case's `written` breaks a length the text read keeps,
  the write is refused for it, and the format with that length lifted, a `max_length` set or by default to its ceiling
  of 512 and a `min_length` left out, writes `written`, but where `written` is past the ceiling. Each format that
  writes `written` reads it back as the value read, and the count of the texts read back is held to the suite's at the
  pin (`HubVectorsTest`, `HubEpochSeconds`). A case left unasked an entry point it names, a count left
  uncompared, or a text left unwritten again, is a fault of the reader, an index past the end of its text a fault of
  the case, and the capabilities the README counts are held to what the reader marks (`HubSuite`). A tally cannot see
  a comparison turned off, so `HubRunnerTest`, `HubSuiteCapabilitiesTest` and `HubSuiteCaseFaultsTest` plant a wrong
  answer of each kind the runner compares and hold that each is seen, and `HubSuiteEntryTest` holds that the suite's
  entry point calls each check of the whole suite. A failing case is a defect of the port or of the case, and either
  is a hub issue; neither `HubVectorsTest` nor the case is bent to pass. Moving the pin is a change like any other,
  from a hub issue, and moves the count of cases, of texts read again and refused, and of texts written read back, that
  `HubVectorsTest` asserts.
- A date, a time and a date-time are RFC 3339's form and nothing else, read by the library's own scanner and never by
  `java.time`'s parsers, which take ISO 8601's wider forms (`EquivalenceTest`, `ReasonTest`).
- The fast read of the exact form and the scan of one character at a time give one answer, the same verdict, reason,
  index and message, and octets agree with the characters they hold (`ExactFormOracleTest`). Only the scan names a
  refusal.
- A refusal names the first fault in judging order, and its index counts from the start of the caller's buffer, not
  of the range read (`ReasonTest`, `SpanReasonTest`). A span past its range is refused at the component that takes it
  past, whatever follows (`SpanReasonTest`). The reasons, the limits and the constraints are declared in judging order
  (`PublicSurfaceTest`). A switch over each family's base needs no `default` (`LimitTest`).
- What `java.time` cannot hold is refused, never approximated: a leap second under a reason of its own
  (`LEAP_SECOND`, `ReasonTest`), and a fraction finer than a nanosecond, whatever its digits, a duration past
  2^63 - 1 nanoseconds and a period's months past 32 bits, each a limit, refused as its family's limit kind with its
  bound and index by every entry point (`LimitTest`). The hub's cases README lists the limits, and the port's limit
  kinds are that list (`HubVectorsTest.theReadmesLimitsAreThisPortsLimitKinds`).
- An offset beyond `ZoneOffset`'s `±18:00`, which RFC 3339 admits to `±23:59`, is read as the same instant at UTC; a
  caller's value function is given the offset as written, and whether it is the unknown offset under the format's
  reading of `Z` (`CallerFunctionsTest`, `ReasonTest`, `ZReadingTest`). It is the one difference of
  `docs/differences.md` that changes an answer, and the suite's rule allows it and nothing wider.
- The JDK's values hold no mark of the unknown offset, and the library decides no zero offset of one: a format's
  write takes the caller's `ZeroOffset`, or given none the format's, `UNKNOWN` until given
  (`FormatTest.aZeroOffsetIsTheFormatsWhereAWriteIsGivenNone`), and spells it under the format's `ZReading`, as its
  write of the fields does (`ZReadingTest`).
- A span's text has its length judged before anything else of it, and the length is its code points, a pair one and
  a lone surrogate one; of octets, one a character of their UTF-8 and one a maximal subpart of an ill-formed sequence.
  The bounds are the library's own, so they count code points, as the hub rules. ltr8-unicode-units'
  `CodePoints.isShorterThan` and `CodePoints.isLongerThan` answer it as two questions, neither made from the other,
  and each reads no more of the text than tells: none of one of up to its bound in units, none of one of more than
  twice its bound in UTF-16 units or four times it in octets, and between, only until what is left can change nothing
  (`LengthBoundTest.everyTextIsHeldToItsCodePoints`, `octetsCountOneACharacterAndOneAMaximalSubpart`,
  `aTextOfUpToItsBoundInUnitsIsNotCounted`, `noCharacterIsReadOfATextOfMoreThanTwiceTheBoundInUnits`,
  `aTextIsCountedNoFurtherThanTells`). The README's table states the default and the greatest bound
  (`LengthBoundTest.theReadmeStatesTheBounds`), which `maxLengthCeiling()` answers and the builder refuses past, from
  one constant (`RefusalFiguresTest`). A date, a time and a date-time have no such option.
- A constraint refusal's `bound()` is the broken option's figure where it is a whole number, a length,
  `fractionDigits` or a count of seconds, and the figure its hook is handed; and -1 where the option is a value of the
  value's own type. No refusal holds a figure read from the text
  (`RefusalFiguresTest.everyConstantsBoundIsTheOptionsWholeNumberAndItsHookIsHandedTheSame`,
  `RefusalHoldsNothingOfTheTextTest.noConstraintRefusalHoldsTheValue`).
- A duration is `dayTimeDuration`'s cut and a period `yearMonthDuration`'s: `P1M` and `P1DT` are no duration, a
  duration's magnitude is at most 2^63 - 1 nanoseconds, and a period's months lie within 32 bits (`SpanReasonTest`,
  `SpanEquivalenceTest`).
- The write rule: a value a format's read answers, its write writes, on every host type and of the parts, and the text
  reads back equal, with three exceptions: where a bound on the text's length refuses the one spelling a write makes
  (`P1D` is written `PT24H`); where a date-time read past ±18:00 is held at UTC in a year outside 0000 to 9999, which is
  refused `YEAR` as the hub's `choice-writing.date-time.6` asks; and where `readInstant`, at any offset, answers an
  instant whose year at UTC is outside 0000 to 9999, as `0000-01-01T00:00:00+00:01`'s is, whose write is refused `YEAR`
  (`WriteRuleTest`, held to exactly those cases; the suite's runners hold it of every value read). A period a caller
  makes is written by its months and reads back as its `normalized()` value; each fraction is in the fewest digits, and
  a value the form has no text for is refused (`TextTest`, `SpanTextTest`). A write of parts refuses fields no read
  gives, and a `byte[]` too short, before it writes anything, and writes into a `byte[]` what it appends to a
  `StringBuilder` (`CallerFunctionsTest`, `FormatTest.aWriteIntoOctetsIsTheWriteOfTheSamePartsUnderTheSameRefusals`).
- A format's write appends what the same format's read gives back as the same value, and refuses where that read would
  refuse, a text outside its lengths and a count past its bounds among it; a refused write appends nothing, a `String`
  written is appended as given, and a part no read hands a value function is an `IllegalArgumentException`
  (`FormatTest`, and every case of the suite in `HubVectorsTest` and `HubEpochSeconds`). A format's refusal answers the
  exception to throw and is handed what the library's own is; `isValid` and a try read call neither refusal
  (`FormatTest.isValidAndATryReadCallNeitherRefusal`). A format's members follow one rule, `read` and the type's simple
  name, `readString`, `readValue`, their `tryRead…`, `isValid` and `write` (`FormatSurfaceTest`), and a field's type is
  tied to its read and its write by their shape alone, `(CharSequence)T` and `(StringBuilder,T)void`, one of each a host
  type (`tie.TsonTieTest`). Beside each read of a range of a `byte[]` is a `tryRead…` of the same range, empty exactly
  where the read refuses and its answer elsewhere, on every case of the suite and on generated texts
  (`OctetTryReadTest`, `HubVectorsTest`, `HubEpochSeconds`), and allocating no more than the `tryRead…` of the text, and
  nothing where it refuses (`OctetTryReadParseAllocationTest`). A format's write into a sink with room allocates nothing
  (`FormatParseAllocationTest`).
- A time's bounds judge its time of day in UTC, which wraps at midnight; a date-time's the instant; a period's the
  months (`ConfigurableParserTest`, `SpanConfigurableParserTest`). The fraction is judged before the bounds. A parse
  counts a date-time's seconds itself, as `java.time` counts them for every day of the years 0000 to 9999
  (`ConstraintEquivalenceTest`).
- A builder refuses exactly the incoherent options: both forms of one side, a lower bound above the upper or equal to
  it where either is exclusive, a step not above zero, a `fractionDigits` outside 0 to 9, a duration's bound or step
  past 2^63 - 1 nanoseconds, a period's bound or step with days (`ConstraintEquivalenceTest`,
  `SpanConstraintEquivalenceTest`), and lengths that admit nothing or are past the greatest (`LengthBoundTest`).
- A character of a text is read by `Input.charAt`, never by the sequence's own method, which is an interface call in a
  program that passes sequences of several types, and several times as slow for a `String` (`CharacterReadTest`, over the
  sources).
- A refusal holds nothing of what it refused, and is safe to log: no message, accessor or cause holds a character of
  the text, a field read from it, the value it is or a writer's value, and there is no cause and no suppressed
  exception. A message states the reason and the index, or the option and its value, the caller's own
  (`RefusalHoldsNothingOfTheTextTest`).
- No method of a refusal interface has a default, so that a refusal written as lambdas throws only where they do, and
  every method answers an exception, never a value (`FormatSurfaceTest.aFormatIsFinalAndItsRefusalsAnswerAnException`).
- A write refusal is handed text and never the value: a write of a `String` the caller's own text, the same reference,
  and a write of a value or of parts the text it would have appended, under the format's spelling and its zero offset,
  its bounds ignored, spelt only when the refusal is called; a write's `length` is handed no text but the format, the
  constraint, the count and the bound; `unwritable` is handed nothing of the value (`SecondPassTest`, `FormatTest`; the
  suite's runners hold it of every refused write, through `HandedWrites`). One method is left of each kind. A refused
  write of a text, of a value past a length, or of a value with no text, through a refusal answering an exception made
  once allocates nothing, and one of a value or of parts allocates the text it hands and nothing else
  (`FormatParseAllocationTest.aRefusedWriteOfATextOrOfNoTextAllocatesNothing`,
  `aRefusedWriteOfAValueAllocatesOnlyTheTextItHands`); the library's own refusal holds nothing of what it is handed
  (`RefusalHoldsNothingOfTheTextTest.noWriteRefusalHoldsWhatItIsHanded`).
- A read's refusal is handed the very sequence the read was given, the same reference, with the range, and a read of
  a `byte[]` a view of the same array made only then (`SecondPassTest`).
- Every refusal method, read and write, is handed the format that refused, typed as that format, after the text and
  the range and before the reason, constraint or limit; figures are `long` and indexes `int`; the bound broken is
  handed in its own type, a step as the bound; a length is `length`, on both refusals of a duration, a period and a
  count, handed the constraint, the text's length in code points, counted only then and a range of octets as UTF-8,
  and the bound in force; `FRACTION_DIGITS` is `fractionDigits` and a count's digit past `maxDigits` is `maxDigits`,
  and a value's bound or step is `bound`, so no method is left for a constraint with no figure
  (`RefusalHandedTheFormatTest`, `SecondPassTest`, `FormatSurfaceTest.aFormatIsFinalAndItsRefusalsAnswerAnException`).
- A write by parts checks in one order: a part no value has is an `IllegalArgumentException`, then a value the form
  cannot spell is `unwritable`, then the options in judging order; `isWritable` judges in the same order
  (`SecondPassTest.aWriteByPartsChecksInOneOrder`).
- The caller's value function is given at the read, `readValue` and `tryReadValue`, and its refusals to the builder;
  there is no parser and no reader (`PublicSurfaceTest.theValueFunctionsHaveExactlyTheSettledMembersAndNoParserIsLeft`).
  Every input hands a refusal one type, a `CharSequence`, octets as a view whose every character is an octet, so that
  a range and an index stay in the caller's own units
  (`CallerFunctionsTest.theFunctionsReceiveWhatEachInputHandsThem`).
- Nothing is built for a refused value: the text and the options are judged before the value function is called.
  A try read calls the value function and never the refusal; `isValid` and `isWritable` call neither. A value function
  may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws a `NullPointerException`
  whose message is `the value function answered null`. So no read answers null, and an empty `tryReadValue` is a
  refusal (`CallerFunctionsTest.tryReadValueMakesItsValueWithTheFunctionAndNeverCallsTheRefusal`,
  `isValidAndIsWritableCallNeitherRefusal`, `aValueFunctionsNullIsANullPointerExceptionToReadValueAndTryReadValue`).
- A date-time format reads an `Instant`, the instant the text names at every offset, and writes one at UTC at its
  `zeroOffset`, the unknown offset by default, refusing a year at UTC outside 0000 to 9999; the date a write counts
  from the seconds is the JDK's on every day of those years (`DateTimeInstantTest`, `WriteRuleTest`). A time format
  reads a `LocalTime`, the time of day at UTC, and writes it at an offset of zero at its `zeroOffset`
  (`SecondPassTest.aLocalTimeIsTheTimeOfDayAtUtc`). A duration is read as a `long` of nanoseconds and a period as an
  `int` of months, and neither allocates (`SecondPassTest`,
  `FormatParseAllocationTest.aReadOfAPrimitiveAllocatesNothing`).
- Every index a refusal is handed is into the text from its start, not from `from`; a count's value write past
  `maxDigits` is refused at the first digit past them in the text it would make (`IndexFromTheStartTest`). Each host
  type has a read and a write in the plain shapes `(CharSequence)T`, `(CharSequence, int, int)T` and
  `(StringBuilder, T)void` (`FormatSurfaceTest.eachHostTypeHasAReadAndAWriteInThePlainShapes`).
- A format's `isWritable`, of a value and of the parts, is true exactly where its write succeeds, and of a text
  answers as `isValid` does, never throws but
  for a null, calls neither refusal and allocates nothing (`FormatTest.isWritableIsTrueExactlyWhereAWriteSucceeds`,
  `FormatParseAllocationTest.isWritableAllocatesNothing`; the suite's runners hold it of every value read).
- A builder changed after it builds leaves the format as it was, and every field of a format is final
  (`CallerFunctionsTest.aBuilderChangedAfterItBuildsLeavesTheFormatAsItWas`, `aFormatIsImmutableByConstruction`).
  `STANDARD` is each format's first static, built while the class initialises. The static helpers keep only what no
  format does, and `Dates` and `Durations` are gone
  (`PublicSurfaceTest.theStaticHelpersHoldOnlyWhatNoFormatDoes`).
- The public types and members are exactly the settled ones, and a change to them is a change to the hub's
  `docs/surface.md` (`PublicSurfaceTest`).
- A count of seconds is `["-"] 1*DIGIT` read by the library's own scanner, with no leading `0` unless
  `allowLeadingZeros` is set and no more digits than `maxDigits` where it is set, the sign not counted, refused for
  `DIGIT` alone, after its length and before its bounds; its answers, the `Instant`, the `long` and the count's text,
  agree for every text, and the text is the writer's, `0` for `-0` and no leading zero; a side of the bounds left unset
  is the years 0000 to 9999, and no bound passes ±999,999,999,999,999; a text of any number of digits is refused for its
  bound and never wraps (`EpochSecondsTest`, held to an oracle of its own from the grammar). A format's `readLong`
  allocates nothing (`EpochSecondsParseAllocationTest`).
- A read allocates nothing beyond its value, but the `Optional` a try read returns, save two costs, both an
  offset's: what the JDK allocates to make the value's `ZoneOffset`, which an offset of whole quarter hours costs
  once, and, for an offset beyond `±18:00`, one value more, at UTC, which is dropped. A refusal that does not throw
  allocates nothing, but for the view a refusal of octets is handed; and a `readValue` of a function that captures
  nothing allocates nothing, whatever the offset, and so does a caller's refusal answering an exception made once
  (`DateTimeParseAllocationTest`, `SpanParseAllocationTest`).
