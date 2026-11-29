package ke.kigo.rill;

public final class BatchProgressTest {
    public static void main(String[] args) {
        Entry fare = entry("expense");
        BatchProgress partway = BatchProgress.of(fare, 1_000L, 34_000L, 50_000L);
        expect("KSh 10 set aside for Etica", partway.title("Etica"), "title names the amount and platform");
        expect("KSh 340 of 500", partway.detail(), "batch so far against the target");
        expect(false, partway.ready(), "not ready below the target");
        expect(0.68f, partway.fraction(), "bar fraction");

        BatchProgress full = BatchProgress.of(fare, 1_050L, 52_050L, 50_000L);
        expect(true, full.ready(), "ready at or past the target");
        expect("KSh 520.50 batch ready · Tap to invest", full.detail(), "ready wording");
        expect(1f, full.fraction(), "bar never overflows");
        expect(true, BatchProgress.of(fare, 500L, 50_000L, 50_000L).ready(), "exactly the target is ready");

        expect(null, BatchProgress.of(fare, 0L, 34_000L, 50_000L), "nothing set aside, no card");
        expect(null, BatchProgress.of(entry("transfer"), 1_000L, 34_000L, 50_000L), "no card for a transfer");
        expect(null, BatchProgress.of(null, 1_000L, 34_000L, 50_000L), "no payment, no card");
        expect(1_000L, BatchProgress.of(fare, 1_000L, 0L, 50_000L).pending(), "batch includes this payment's share");
        expect(1f, BatchProgress.of(fare, 1_000L, 1_000L, 0L).fraction(), "no target fills the bar");
        System.out.println("Batch progress tests passed.");
    }

    private static Entry entry(String kind) {
        return new Entry("M-PESA", "TK1", 1L, "Matatu", 10_000L, 0L, kind, "Transport");
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
