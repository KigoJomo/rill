package ke.kigo.rill;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class HighlightsTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 30); // a Wednesday
    private static int next;

    public static void main(String[] args) {
        Highlights none = look(List.of());
        expect(false, none.enough(), "nothing yet");
        expect(null, none.favourite(), "no favourite without payments");
        expect(0, none.quiet(), "a new user has no quiet days");
        expect("One of a kind", none.title(), "title without a category");

        List<Entry> some = new ArrayList<>();
        some.add(pay("Naivas", 0, "expense", "Groceries"));
        some.add(pay("Naivas", 7, "expense", "Groceries"));
        some.add(pay("Naivas", 7, "expense", "Groceries"));
        some.add(pay("Java House", 3, "expense", "Dining"));
        some.add(pay("Uber", 10, "expense", "Transport"));
        some.add(pay("Jane", 11, "income", "Income"));
        some.add(pay("Naivas", 30, "expense", "Groceries"));
        Highlights look = look(some);
        expect(true, look.enough(), "five is enough");
        expect(5, look.payments(), "only spending, only the last 30 days");
        expect("Naivas", look.favourite(), "paid most often");
        expect(3, look.visits(), "times paid");
        expect(2, look.busiest(), "Wednesday");
        expect(29 - 3, look.quiet(), "days without spending, today left out");
        expect("Chef of the house", look.title(), "title");

        List<Entry> fresh = List.of(pay("A", 2, "expense", "Dining"), pay("B", 0, "expense", "Dining"));
        expect(1, look(fresh).quiet(), "days before the first entry aren't quiet");
        expect(-1, look(fresh).busiest(), "no busiest day on a tie");
        expect(null, look(fresh).favourite(), "once isn't a favourite");

        List<Entry> bets = new ArrayList<>();
        for (int i = 0; i < 9; i++) bets.add(pay("Betika", i, "expense", "Betting"));
        bets.add(pay("Kiosk", 1, "expense", "Uncategorized"));
        bets.add(pay("Kiosk", 2, "expense", "Uncategorized"));
        expect("Kiosk", look(bets).favourite(), "betting is never the favourite");
        expect("One of a kind", look(bets).title(), "or the title");
        System.out.println("HighlightsTest passed");
    }

    private static Highlights look(List<Entry> entries) {
        return Highlights.of(entries, TODAY.atTime(12, 0).atZone(NAIROBI).toInstant().toEpochMilli(), NAIROBI);
    }

    private static Entry pay(String who, int daysAgo, String kind, String category) {
        return new Entry("M-PESA", "R" + next++, TODAY.minusDays(daysAgo).atTime(9, 0).atZone(NAIROBI).toInstant().toEpochMilli(),
                who, 10_000, 0, kind, category);
    }

    private static void expect(Object wanted, Object got, String what) {
        if (!java.util.Objects.equals(wanted, got)) throw new AssertionError(what + ": expected " + wanted + ", got " + got);
    }
}
