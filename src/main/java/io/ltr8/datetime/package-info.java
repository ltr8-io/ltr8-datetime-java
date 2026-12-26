/**
 * The dates and times of RFC 3339 §5.6 -- {@code full-date}, {@code full-time} and {@code date-time} -- and the two
 * spans cut from its Appendix A {@code duration}, read to the host's values: {@link java.time.LocalDate},
 * {@link java.time.OffsetTime}, {@link java.time.OffsetDateTime}, {@link java.time.Duration} and
 * {@link java.time.Period}. {@link io.ltr8.datetime.Dates}, {@link io.ltr8.datetime.Times},
 * {@link io.ltr8.datetime.DateTimes}, {@link io.ltr8.datetime.Durations} and {@link io.ltr8.datetime.Periods} read
 * the text and write it; {@link io.ltr8.datetime.DateParser}, {@link io.ltr8.datetime.TimeParser},
 * {@link io.ltr8.datetime.DateTimeParser}, {@link io.ltr8.datetime.DurationParser} and
 * {@link io.ltr8.datetime.PeriodParser} also judge the value against bounds, a grid of fractional seconds and a step,
 * and are built with the caller's functions for what a parse makes and how it answers a refusal.
 * {@link io.ltr8.datetime.EpochSeconds} and {@link io.ltr8.datetime.EpochSecondsParser} read a count of seconds from
 * the epoch to an {@link java.time.Instant}, a {@code long} or the count's text, and write it.
 * {@link io.ltr8.datetime.DateFormat}, {@link io.ltr8.datetime.TimeFormat}, {@link io.ltr8.datetime.DateTimeFormat},
 * {@link io.ltr8.datetime.DurationFormat}, {@link io.ltr8.datetime.PeriodFormat} and
 * {@link io.ltr8.datetime.EpochSecondsFormat} each read a type and write it under one set of options: a write appends
 * to a {@link java.lang.StringBuilder} what the same format's read gives back as the same value.
 *
 * <h2>Conformance to RFC 3339</h2>
 *
 * <p><b>The text is the RFC's form and nothing else</b>, read by this package's own scanner rather than by
 * {@code java.time}'s parsers, which take ISO 8601's wider forms, a signed or five-digit year among them, and refuse
 * with words no other implementation can give. A field out of its range, month 13 or the 30th of February, is
 * refused by the scanner, with a reason code and an index ({@link io.ltr8.datetime.DateTimeSyntaxException}).
 *
 * <p><b>What lies outside this library's range is refused, never approximated</b>: a leap second, with a reason of its
 * own, and a fraction finer than a nanosecond, a limit ({@link io.ltr8.datetime.DateTimeLimitException});
 * {@link io.ltr8.datetime.Times} says why. An offset beyond
 * {@code -18:00} to {@code +18:00}, which RFC 3339 admits and {@link java.time.ZoneOffset} does not hold, loses
 * only its spelling: the value is returned at UTC, the same instant. A space in place of {@code T} is refused.
 *
 * <p><b>A trailing {@code Z} is read as RFC 9557 §2.2 reads it, by default</b>: the time is known in UTC and the local
 * offset is not, as {@code -00:00} says, where {@code +00:00} says that UTC is the preferred reference. RFC 3339's
 * reading as first written, {@code Z} the same as {@code +00:00}, is an option ({@link io.ltr8.datetime.ZReading}).
 * {@link java.time.OffsetTime} and {@link java.time.OffsetDateTime} hold no mark of the unknown offset: a caller's
 * {@link io.ltr8.datetime.TimeValue} and {@link io.ltr8.datetime.DateTimeValue} are told it, and the writers from
 * fields write it, and the writers of a value take the caller's word for a zero offset
 * ({@link io.ltr8.datetime.ZeroOffset}).
 *
 * <p><b>The two spans are the two cuts XML Schema 1.1 makes of ISO 8601's duration</b>: a duration is a number of
 * seconds, {@code dayTimeDuration}'s cut, and a period a number of months, {@code yearMonthDuration}'s, because a
 * month has no fixed number of seconds. {@link io.ltr8.datetime.Durations} and {@link io.ltr8.datetime.Periods}
 * state each form against RFC 3339 and XML Schema, and refuse with {@link io.ltr8.datetime.SpanSyntaxException}.
 *
 * <h2>Refusals</h2>
 *
 * <p>Each family of reads has a sealed base its caller catches and switches over:
 * {@link io.ltr8.datetime.DateTimeParserException} over a date's, a time's, a date-time's and a count of seconds'
 * refusals, and
 * {@link io.ltr8.datetime.SpanParserException} over a duration's and a period's. Each permits three kinds: syntax,
 * where the text must change; a constraint, an option the caller can move; and a limit, which no option moves.
 */
package io.ltr8.datetime;
