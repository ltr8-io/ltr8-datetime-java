# ltr8-datetime

ltr8-datetime is a Java library for the dates and times of [RFC 3339](https://www.rfc-editor.org/rfc/rfc3339), and
for the durations and periods cut from its Appendix A as
[XML Schema 1.1 Part 2](https://www.w3.org/TR/xmlschema11-2/) cuts ISO 8601's duration.

What it reads is short text: a date, `2026-01-31`; a time of day with its offset, `10:15:30Z`; the two joined as a
date-time, `2026-01-31T10:15:30+05:30`; and a span, `PT1H30M` or `P1Y6M`. A duration is a number of seconds and a
period a number of months, because a month has no fixed number of seconds.

It is the Java port of the ltr8-datetime project, one library in several languages, whose hub is
[ltr8-io/ltr8-datetime](https://github.com/ltr8-io/ltr8-datetime). The documentation of the ltr8 libraries is
published at https://ltr8.io.

The library is being prepared within the TSON implementations for Java and TypeScript, which write and confirm it
first, and it moves here once they have confirmed it. The repository holds the build and no implementation yet, and
nothing is released.

## Requirements

- Java 21 or later.
- No dependencies.

The coordinates are `io.ltr8:ltr8-datetime`, and the module is `io.ltr8.datetime`.

## Building

```
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-datetime:1.0.0-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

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
