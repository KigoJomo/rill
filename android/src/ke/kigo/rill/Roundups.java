package ke.kigo.rill;

import java.util.List;

final class Roundups {
    private static final long CENTS_PER_SHILLING = 100L;

    private Roundups() {
    }

    static long contribution(Entry entry, int stepShillings, int maxPerPaymentShillings,
                             boolean ziidiCoversMpesa) {
        if (stepShillings <= 0 || maxPerPaymentShillings <= 0 || entry.cents() <= 0
                || !"expense".equalsIgnoreCase(entry.kind())
                || (ziidiCoversMpesa && "M-PESA".equalsIgnoreCase(entry.source()))) {
            return 0L;
        }

        // Use the purchase amount alone. Provider fees do not change the round-up.
        long stepCents = stepShillings * CENTS_PER_SHILLING;
        long capCents = maxPerPaymentShillings * CENTS_PER_SHILLING;
        long remainder = entry.cents() % stepCents;
        return remainder == 0L ? 0L : Math.min(stepCents - remainder, capCents);
    }

    static long pending(List<Entry> entries, int stepShillings, int maxPerPaymentShillings,
                        boolean ziidiCoversMpesa, long fundingRecordedCents, long trackingStartMillis) {
        long pendingCents = 0L;
        // Offset contributions with recorded funding before summing the remaining cents.
        long fundingRemaining = Math.max(0L, fundingRecordedCents);
        for (Entry entry : entries) {
            if (entry.time() >= trackingStartMillis) {
                long contributionCents = contribution(entry, stepShillings, maxPerPaymentShillings,
                        ziidiCoversMpesa);
                long fundedCents = Math.min(contributionCents, fundingRemaining);
                fundingRemaining -= fundedCents;
                pendingCents = Math.addExact(pendingCents, contributionCents - fundedCents);
            }
        }
        return pendingCents;
    }
}
