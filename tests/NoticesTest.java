package ke.kigo.rill;

public final class NoticesTest {
    public static void main(String[] args) {
        // Show everything: every level shows.
        for (Notices.Level level : Notices.Level.values()) {
            expect(true, Notices.shows(false, level, false), level + " shows when everything is on");
        }
        // Important only: questions and problems, plus anything you can undo.
        expect(false, Notices.shows(true, Notices.Level.QUIET, false), "a quiet notice is hidden");
        expect(false, Notices.shows(true, Notices.Level.NORMAL, false), "a normal notice is hidden");
        expect(true, Notices.shows(true, Notices.Level.NORMAL, true), "an Undo still shows");
        expect(true, Notices.shows(true, Notices.Level.IMPORTANT, false), "an important notice shows");

        expect(true, Notices.stayMs(Notices.Level.QUIET, false) < Notices.stayMs(Notices.Level.NORMAL, false), "quiet leaves first");
        expect(true, Notices.stayMs(Notices.Level.NORMAL, false) < Notices.stayMs(Notices.Level.IMPORTANT, false), "important stays longest");
        expect(true, Notices.stayMs(Notices.Level.NORMAL, true) > Notices.stayMs(Notices.Level.NORMAL, false), "an action buys time");

        expect("KSh 5,000 received from Jane Wanjiru", Notices.heard(entry("income", "JANE WANJIRU", 500_000), "Etica"), "money in");
        expect("KSh 1,000 invested in Etica", Notices.heard(entry("investment", "ETICA MMF", 100_000), "Etica"), "investment names the fund");
        expect("KSh 250.50 reversed", Notices.heard(entry("reversal", "Reversal of TK1", 25_050), "Etica"), "reversal");
        expect(null, Notices.heard(entry("expense", "GLOVO", 51_800), "Etica"), "spending has its own card");
        System.out.println("Notices tests passed.");
    }

    private static Entry entry(String kind, String merchant, long cents) {
        return new Entry("M-PESA", "TK1", 1L, merchant, cents, 0L, kind, "Other");
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
