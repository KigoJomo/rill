package ke.kigo.rill;

public final class NoticesTest {
    public static void main(String[] args) {
        // Show everything: every level shows.
        for (Notices.Level level : Notices.Level.values()) {
            expect(true, Notices.shows(false, level, false, false), level + " shows when everything is on");
        }
        // Important only: questions and problems, plus anything you can undo.
        expect(false, Notices.shows(true, Notices.Level.QUIET, false, false), "a quiet notice is hidden");
        expect(false, Notices.shows(true, Notices.Level.NORMAL, false, false), "a normal notice is hidden");
        expect(true, Notices.shows(true, Notices.Level.NORMAL, true, false), "an Undo still shows");
        expect(true, Notices.shows(true, Notices.Level.IMPORTANT, false, false), "an important notice shows");
        expect(true, Notices.shows(true, Notices.Level.NORMAL, false, true), "the answer to what you asked shows");
        expect(true, Notices.shows(true, Notices.Level.QUIET, false, true), "so does its \"working on it\"");

        expect(true, Notices.stayMs(Notices.Level.QUIET, false) < Notices.stayMs(Notices.Level.NORMAL, false), "quiet leaves first");
        expect(true, Notices.stayMs(Notices.Level.NORMAL, false) < Notices.stayMs(Notices.Level.IMPORTANT, false), "important stays longest");
        expect(true, Notices.stayMs(Notices.Level.NORMAL, true) > Notices.stayMs(Notices.Level.NORMAL, false), "an action buys time");

        for (String quiet : new String[]{"income", "loan", "repayment", "investment", "withdrawal", "transfer", "cash"}) {
            expect(false, Notices.payment(entry(quiet, "Quiet", 5000)), "silent " + quiet);
        }
        expect(true, Notices.payment(entry("expense", "GLOVO", 51_800)), "auto-categorised card");
        expect(true, Notices.payment(new Entry("M-PESA", "TK1", 1L, "Jane", 5000, 0, "transfer",
                Categories.UNCATEGORIZED)), "send to a person");
        expect(false, Notices.payment(entry("reversal", "Reversal of TK1", 25_050)), "separate reversal alert");
        Entry cash = new Entry("Cash", "MAN-1", 1L, "BUS FARE", 12550, 0, "expense", "Transport");
        expect("✓  KSh 125.50 expense saved", Notices.manualTitle(cash), "manual expense amount");
        expect("Bus Fare · Transport · Cash", Notices.manualDetail(cash), "expense category and source");
        Entry income = new Entry("I&M", "MAN-2", 1L, "Salary", 100000, 0, "income", Categories.UNCATEGORIZED);
        expect("✓  KSh 1,000 income saved", Notices.manualTitle(income), "manual income amount");
        expect("Salary · I&M", Notices.manualDetail(income), "income has no category");
        Entry plain = new Entry("Cash", "MAN-3", 1L, "Lunch", 15000, 0, "expense", Categories.UNCATEGORIZED);
        expect("Lunch · Cash", Notices.manualDetail(plain), "no placeholder category");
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
