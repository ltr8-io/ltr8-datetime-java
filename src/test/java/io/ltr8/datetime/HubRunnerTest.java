package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.ltr8.datetime.HubWrites.Answer;
import io.ltr8.datetime.HubWrites.Answered;
import io.ltr8.datetime.HubWrites.Judged;
import io.ltr8.datetime.HubWrites.Kind;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * The suite's runner, judged by answers planted in it: each answer a port could give wrongly gives a difference, and
 * the right one none. The suite passing shows a right port agrees with the runner; this shows the runner sees a wrong
 * one, comparison by comparison, which no tally of the runner's own can, since a comparison turned off still counts.
 */
class HubRunnerTest {

    private static final Answer LENGTH = Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", 5L, 3L);

    /** The differences of one write to a sink, judged against {@code expected}. */
    private static List<String> write(Answer expected, Consumer<StringBuilder> write) {
        List<String> differences = new ArrayList<>();
        new Judged(expected, differences).write("w", write);
        return differences;
    }

    private static Consumer<StringBuilder> refusing(Answer answer) {
        return sink -> {
            throw new Answered(answer);
        };
    }

    @Test
    void aWriteJudgedAgainstItsTextSeesEveryWrongAnswer() {
        Answer expected = Answer.written("PT24H");
        assertEquals(List.of(), write(expected, sink -> sink.append("PT24H")));
        assertFalse(write(expected, sink -> sink.append("P1D")).isEmpty(), "another text");
        assertFalse(write(expected, refusing(LENGTH)).isEmpty(), "a refusal for a text written");
        List<String> differences = new ArrayList<>();
        new Judged(expected, differences).check("c", false);
        assertFalse(differences.isEmpty(), "a check that answers false of a text written");
    }

    @Test
    void aRefusedWriteSeesEveryWrongAnswer() {
        assertEquals(List.of(), write(LENGTH, refusing(LENGTH)));
        assertFalse(write(LENGTH, sink -> sink.append("PT24H")).isEmpty(), "a text written for a refusal");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.SYNTAX, "MAX_LENGTH", 5L, 3L))).isEmpty(),
                "another kind");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", 5L, 3L))).isEmpty(),
                "another constraint");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", 6L, 3L))).isEmpty(),
                "another count");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", 5L, 4L))).isEmpty(),
                "another bound");
        assertFalse(write(LENGTH, sink -> {
            sink.append('P');
            throw new Answered(LENGTH);
        }).isEmpty(), "a sink appended to before the refusal");
        Answer year = Answer.refused(Kind.UNWRITABLE, "YEAR", null);
        assertEquals(List.of(), write(year, refusing(year)));
        assertFalse(write(year, refusing(Answer.refused(Kind.UNWRITABLE, "MAGNITUDE", null))).isEmpty(),
                "another reason");
        List<String> differences = new ArrayList<>();
        new Judged(LENGTH, differences).check("c", true);
        assertFalse(differences.isEmpty(), "a check that answers true of a refusal");
    }

    @Test
    void aRefusedWriteIntoOctetsThatWritesIsSeen() {
        List<String> differences = new ArrayList<>();
        new Judged(LENGTH, differences).octets("o", destination -> {
            destination[HubWrites.AT] = 'P';
            throw new Answered(LENGTH);
        });
        assertFalse(differences.isEmpty(), "a destination written to before the refusal");
    }

    /** The differences of a read's refusal, judged against the case's. */
    private static List<String> read(Case c, Refusal refusal) {
        List<String> differences = new ArrayList<>();
        HubVectorsTest.refused("r", refusal, c, 0, i -> i, differences);
        return differences;
    }

    private static Case refusedCase(Map<String, Object> options, Refusal refused) {
        return new Case("t.1", "duration", options, "P1D", null, null, refused, null, null);
    }

    @Test
    void aRefusedReadSeesEveryWrongAnswer() {
        Case length = refusedCase(Map.of("max_length", BigInteger.TWO), new Refusal(null, null, "max_length", false, 3L));
        assertEquals(List.of(), read(length, new Refusal(null, null, "MAX_LENGTH", false, 3L, 2L)));
        assertFalse(read(length, new Refusal(null, null, "MIN_LENGTH", false, 3L, 2L)).isEmpty(), "another constraint");
        assertFalse(read(length, new Refusal(null, null, "MAX_LENGTH", false, 4L, 2L)).isEmpty(), "another count");
        assertFalse(read(length, new Refusal(null, null, "MAX_LENGTH", false, 3L, 3L)).isEmpty(), "another bound");
        assertFalse(read(length, new Refusal(null, null, "MAX_LENGTH", false, 3L, null)).isEmpty(), "no bound");
        assertFalse(read(length, new Refusal("DIGIT", 1, null, false)).isEmpty(), "a reason for a constraint");
        Case byDefault = refusedCase(null, new Refusal(null, null, "max_length", false, 3L));
        assertEquals(List.of(), read(byDefault, new Refusal(null, null, "MAX_LENGTH", false, 3L, 64L)));
        assertFalse(read(byDefault, new Refusal(null, null, "MAX_LENGTH", false, 3L, 65L)).isEmpty(),
                "another bound than the default");
        Case reason = refusedCase(null, new Refusal("DIGIT", 2, null, false));
        assertEquals(List.of(), read(reason, new Refusal("DIGIT", 2, null, false)));
        assertFalse(read(reason, new Refusal("DIGIT", 3, null, false)).isEmpty(), "another index");
        assertFalse(read(reason, new Refusal("DESIGNATOR", 2, null, false)).isEmpty(), "another reason");
        Case accepted = new Case("t.2", "duration", null, "P1D", null, null, null, "P1D", null);
        assertFalse(read(accepted, new Refusal("DIGIT", 2, null, false)).isEmpty(), "a refusal of a text accepted");
    }

    /** The differences of a read's answer, the value read or a refusal, against the case's. */
    private static List<String> answer(Case c, Object answer) {
        List<String> differences = new ArrayList<>();
        HubVectorsTest.same("r", answer, c, 0, i -> i, differences);
        return differences;
    }

    private static List<String> host(Case c, Object host, Object answer) {
        List<String> differences = new ArrayList<>();
        HubVectorsTest.sameHost("r", answer, c, host, 0, i -> i, differences);
        return differences;
    }

    @Test
    void aReadSeesAnotherValueAndAnotherVerdict() {
        Map<String, Object> fields = Map.of("nanoseconds", "86400000000000");
        Case accepted = new Case("t.5", "duration", null, "P1D", null, null, null, fields, null);
        assertEquals(List.of(), answer(accepted, fields));
        assertFalse(answer(accepted, Map.of("nanoseconds", "86400000000001")).isEmpty(), "another value read");
        assertFalse(answer(accepted, new Refusal("DIGIT", 1, null, false)).isEmpty(), "a refusal of a text accepted");
        java.time.Duration day = java.time.Duration.ofDays(1);
        assertEquals(List.of(), host(accepted, day, day));
        assertFalse(host(accepted, day, day.plusNanos(1)).isEmpty(), "another host value read");
        Case refused = refusedCase(null, new Refusal("DIGIT", 1, null, false));
        assertFalse(answer(refused, fields).isEmpty(), "a value read of a text refused");
        assertFalse(host(refused, day, day).isEmpty(), "a host value read of a text refused");
    }

    /** The differences of a count's read refusal, which holds a length's bound where a span's holds its index. */
    private static List<String> readCount(Case c, Refusal refusal) {
        HubEpochSeconds.Questions q = new HubEpochSeconds.Questions();
        HubEpochSeconds.refused(q, "r", refusal, c, 0, i -> i);
        return q.differences;
    }

    @Test
    void aRefusedReadOfACountSeesEveryWrongAnswer() {
        Case length = new Case("t.3", "epoch-seconds", null, "1".repeat(65), null, null,
                new Refusal(null, null, "max_length", false, 65L), null, null);
        assertEquals(List.of(), readCount(length, new Refusal(null, 64, "MAX_LENGTH", false, 65L)));
        assertFalse(readCount(length, new Refusal(null, 64, "MIN_LENGTH", false, 65L)).isEmpty(), "another constraint");
        assertFalse(readCount(length, new Refusal(null, 64, "MAX_LENGTH", false, 66L)).isEmpty(), "another count");
        assertFalse(readCount(length, new Refusal(null, 65, "MAX_LENGTH", false, 65L)).isEmpty(), "another bound");
        Case bound = new Case("t.4", "epoch-seconds", null, "253402300800", null, null,
                new Refusal(null, null, "max", false), null, null);
        assertEquals(List.of(), readCount(bound, new Refusal(null, null, "MAX", false)));
        assertFalse(readCount(bound, new Refusal(null, null, "EXCLUSIVE_MAX", false)).isEmpty(), "another bound's name");
    }
}
