package ke.kigo.rill;

import java.util.Arrays;
import java.util.List;

/**
 * What Rill made of one message from a supported sender. {@code understood} is false only for a
 * message Rill doesn't recognise, which is how a new kind of bank alert shows up instead of being
 * silently missed. A recognised message with no money in it (an OTP, a notice, a decline) is
 * understood with no facts.
 */
record Reading(List<Fact> facts, boolean understood) {
    static final Reading UNKNOWN = new Reading(List.of(), false);
    private static final Reading INFO = new Reading(List.of(), true);

    static Reading info() { return INFO; }

    static Reading of(Fact... facts) { return new Reading(Arrays.asList(facts), true); }

    static Reading of(List<Fact> facts) { return new Reading(List.copyOf(facts), true); }
}
