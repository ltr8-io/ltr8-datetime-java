package io.ltr8.datetime;

import io.ltr8.vectors.HubSuite.Refusal;

/**
 * What a caller's refusal of a format answers in the suite's runners: the exception the read throws, holding the
 * refusal as the case states one, so that a caller's refusal is seen to be handed the reason, the index and the
 * constraint the library's own is.
 */
final class AnsweredRefusal extends RuntimeException {

    private final Refusal refusal;

    AnsweredRefusal(Refusal refusal) {
        super(null, null, false, false);
        this.refusal = refusal;
    }

    Refusal refusal() {
        return refusal;
    }
}
