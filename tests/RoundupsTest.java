package ke.kigo.rill;

import java.util.List;

public final class RoundupsTest {
    public static void main(String[] args) {
        Entry purchase = entry("Equity", 10L, 34750L, 1_000L, "expense");
        expect(250L, Roundups.contribution(purchase, 10, 5, false), "round fractional shillings");
        expect(200L, Roundups.contribution(purchase, 10, 2, false), "cap the contribution");
        expect(0L, Roundups.contribution(purchase, 0, 5, false), "disabled step");
        expect(0L, Roundups.contribution(purchase, 10, 0, false), "disabled cap");

        Entry exact = entry("KCB", 11L, 25000L, 125L, "expense");
        expect(0L, Roundups.contribution(exact, 10, 10, false), "fees do not create a contribution");
        Entry wallet = entry("M-PESA", 12L, 31900L, 0L, "expense");
        expect(100L, Roundups.contribution(wallet, 10, 10, false), "uncapped wallet contribution");
        expect(0L, Roundups.contribution(wallet, 10, 10, true), "exclude wallet covered by Ziidi");

        for (String kind : List.of("income", "transfer", "investment", "reversal")) {
            Entry other = entry("SBM", 13L, 31900L, 0L, kind);
            expect(0L, Roundups.contribution(other, 10, 10, false), "exclude " + kind);
        }
        expect(0L, Roundups.contribution(entry("SBM", 13L, 0L, 0L, "expense"),
                10, 10, false), "zero purchase");
        expect(193L, Roundups.contribution(entry("SBM", 13L, Long.MAX_VALUE, 0L, "expense"),
                10, 10, false), "no overflow when rounding a large amount");

        Entry earlier = entry("I&M", 9L, 32100L, 0L, "expense");
        List<Entry> entries = List.of(wallet, earlier, purchase, exact);
        List<Entry> reordered = List.of(purchase, exact, wallet, earlier);
        expect(200L, Roundups.pending(entries, 10, 10, false, 150L, 10L),
                "start inclusive and deduct recorded funding");
        expect(200L, Roundups.pending(reordered, 10, 10, false, 150L, 10L),
                "order independence");
        expect(100L, Roundups.pending(entries, 10, 10, true, 150L, 10L),
                "apply Ziidi exclusion before deducting funding");
        expect(0L, Roundups.pending(entries, 10, 10, false, 999L, 10L),
                "excess funding cannot make pending negative");
        expect(350L, Roundups.pending(entries, 10, 10, false, -1L, 10L),
                "negative funding cannot increase pending");
        expect(0L, Roundups.pending(List.of(), 10, 10, false, 150L, 0L), "empty ledger");
        System.out.println("Round-up tests passed.");
    }

    private static Entry entry(String source, long time, long cents, long feeCents, String kind) {
        return new Entry(source, "REF" + time, time, "Merchant", cents, feeCents, kind, "Other");
    }

    private static void expect(long expected, long actual, String description) {
        if (actual != expected) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
