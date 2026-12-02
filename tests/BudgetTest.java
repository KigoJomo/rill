package ke.kigo.rill;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BudgetTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    public static void main(String[] args) {
        periods();
        plans();
        items();
        actuals();
        tracking();
        overview();
        looking();
        suggestions();
        System.out.println("Budget tests passed.");
    }

    private static void periods() {
        Budget.Cycle calendar = Budget.Cycle.month(1);
        Budget.Period nov = calendar.at(LocalDate.of(2026, 11, 30));
        expect(LocalDate.of(2026, 11, 1), nov.start(), "calendar month starts on the 1st");
        expect(LocalDate.of(2026, 11, 30), nov.end(), "and ends on the last day");
        expect("November 2026", nov.label(), "calendar month label");
        expect("Nov", nov.shortLabel(), "short label");
        expect(30, nov.days(), "days in November");
        expect(LocalDate.of(2026, 12, 1), calendar.next(nov).start(), "next month");
        expect(LocalDate.of(2026, 10, 1), calendar.previous(nov).start(), "previous month");
        expect(LocalDate.of(2027, 2, 28), calendar.at(LocalDate.of(2027, 2, 3)).end(), "February ends on the 28th");

        Budget.Cycle payday = Budget.Cycle.month(25);
        Budget.Period cycle = payday.at(LocalDate.of(2026, 11, 30));
        expect(LocalDate.of(2026, 11, 25), cycle.start(), "payday cycle after payday");
        expect(LocalDate.of(2026, 12, 24), cycle.end(), "runs to the day before the next payday");
        expect("25 Nov – 24 Dec", cycle.label(), "cross-month label");
        expect(LocalDate.of(2026, 10, 25), payday.at(LocalDate.of(2026, 11, 3)).start(), "before payday is last cycle");
        expect(LocalDate.of(2026, 1, 25), payday.at(LocalDate.of(2026, 2, 10)).start(), "across a year boundary");
        expect(LocalDate.of(2025, 12, 25), payday.at(LocalDate.of(2026, 1, 10)).start(), "January before payday");
        expect("Monthly from the 25th", payday.describe(), "payday description");
        expect(28, Budget.Cycle.month(31).startDay(), "start day capped at 28");

        Budget.Cycle weekly = Budget.Cycle.days(LocalDate.of(2026, 11, 30), 7);
        Budget.Period week = weekly.at(LocalDate.of(2026, 12, 3));
        expect(LocalDate.of(2026, 11, 30), week.start(), "week from its anchor");
        expect("30 Nov – 6 Dec", week.label(), "week label");
        expect(LocalDate.of(2026, 11, 23), weekly.at(LocalDate.of(2026, 11, 29)).start(), "before the anchor");
        expect(LocalDate.of(2026, 12, 7), weekly.shift(LocalDate.of(2026, 12, 3), 1).start(), "shift forward");
        expect(LocalDate.of(2026, 11, 16), weekly.shift(LocalDate.of(2026, 12, 3), -2).start(), "shift back");
        expect("1–7 Dec", Budget.Cycle.days(LocalDate.of(2026, 12, 1), 7).at(LocalDate.of(2026, 12, 2)).label(), "same-month label");
        expect("Every 2 weeks", Budget.Cycle.days(LocalDate.of(2026, 12, 1), 14).describe(), "fortnight description");

        expect(30, nov.elapsed(LocalDate.of(2026, 11, 30)), "last day: all elapsed");
        expect(1, nov.left(LocalDate.of(2026, 11, 30)), "last day: today is left");
        expect(30, nov.left(LocalDate.of(2026, 10, 30)), "before it starts: all left");
        expect(0, nov.left(LocalDate.of(2026, 12, 2)), "after it ends: none left");
        expect(10, nov.elapsed(LocalDate.of(2026, 11, 10)), "elapsed counts today");
        expect("22nd", Budget.ordinal(22), "ordinal");
        expect("11th", Budget.ordinal(11), "teen ordinal");
    }

    private static void plans() {
        Map<String, Long> rows = new LinkedHashMap<>();
        rows.put(Budget.MARKER, 0L);
        rows.put(Budget.INCOME, 8_000_000L);
        rows.put(Budget.SAVE, 1_600_000L);
        rows.put("Rent", 2_500_000L);
        rows.put("Dining", 500_000L);
        rows.put(Budget.FEES, 100_000L);
        Budget.Plan plan = Budget.Plan.of(rows);
        expect(3_100_000L, plan.spending(), "spending is the lines");
        expect(3_300_000L, plan.unassigned(), "income less savings less spending");
        expect(rows, plan.rows(), "rows round-trip");
        Budget.Plan more = plan.with("Dining", 900_000L);
        expect(900_000L, more.lines().get("Dining"), "with changes a line");
        expect(500_000L, plan.lines().get("Dining"), "plans don't change in place");
        expect(false, plan.with("Dining", 0).lines().containsKey("Dining"), "zero removes a line");
        expect(5_000_000L, plan.with(Budget.INCOME, 5_000_000L).income(), "with sets income");
        expect(-1_100_000L, plan.with(Budget.INCOME, 3_600_000L).unassigned(), "over-assigned is negative");
        expect(true, Budget.Plan.of(Map.of(Budget.MARKER, 0L)).empty(), "a marker alone is an empty plan");
        expect("Fees", Budget.name(Budget.FEES), "fees by name");
    }

    private static void items() {
        Budget.Plan plan = new Budget.Plan(8_000_000, 1_000_000, Map.of("Bills", 500_000L, "Fuel", 400_000L, "Transport", 300_000L));
        Budget.Plan bills = plan.withItem("Bills", "Internet", 300_000).withItem("Bills", "Electricity", 250_000);
        expect(1_050_000L, bills.lines().get("Bills"), "items add to what the line already had");
        expect(550_000L, bills.itemized("Bills"), "the items' sum");
        expect(500_000L, bills.loose("Bills"), "what's beyond them");
        Budget.Plan exact = new Budget.Plan(0, 0, Map.of()).withItem("Bills", "Internet", 300_000).withItem("Bills", "Water", 100_000);
        expect(400_000L, exact.lines().get("Bills"), "a line made of items is their sum");
        expect(List.of("Internet", "Water"), new ArrayList<>(exact.items("Bills").keySet()), "in the order added");
        expect(300_000L, exact.withItem("Bills", "Internet", 0).lines().get("Bills") + 200_000L, "removing an item takes its amount off");
        expect(false, exact.withItem("Bills", "Internet", 0).withItem("Bills", "Water", 0).lines().containsKey("Bills"), "no items and nothing else: no line");
        expect(400_000L, exact.with("Bills", 100_000).lines().get("Bills"), "a line never drops below its items");
        expect(true, exact.with("Bills", 0).items("Bills").isEmpty(), "removing a line removes its items");

        Budget.Plan rows = Budget.Plan.of(bills.rows());
        expect(bills.lines(), rows.lines(), "lines round-trip with items");
        expect(bills.items("Bills"), rows.items("Bills"), "items round-trip");

        // Fuel goes into Transport: no longer a line of its own, and its spending counts there.
        Budget.Plan transport = plan.withItem("Transport", "Fuel", 400_000);
        expect(false, transport.lines().containsKey("Fuel"), "a category taken in stops being a line");
        expect(700_000L, transport.lines().get("Transport"), "Transport now covers fuel");
        expect("Transport", transport.parentOf("Fuel"), "Fuel's line");
        expect(true, transport.counts("Transport", "Fuel"), "a fuel payment counts in Transport");
        Budget.Period nov = Budget.Cycle.month(1).at(LocalDate.of(2026, 11, 15));
        List<Entry> entries = List.of(
                entry("M-PESA", "F1", 2026, 11, 3, "Shell Kilimani", 350_000, 0, "expense", "Fuel"),
                entry("M-PESA", "T1", 2026, 11, 4, "Uber", 50_000, 0, "expense", "Transport"),
                entry("M-PESA", "I1", 2026, 11, 5, "Safaricom Home", 300_000, 0, "expense", "Bills"),
                entry("M-PESA", "K1", 2026, 11, 6, "KPLC PREPAID", 120_000, 0, "expense", "Bills"));
        Budget.Actuals actual = Budget.actuals(entries, List.of(), nov, NAIROBI);
        Budget.Track track = Budget.tracks(transport, actual, nov, LocalDate.of(2026, 11, 15)).stream()
                .filter(t -> t.line().equals("Transport")).findFirst().orElseThrow();
        expect(400_000L, track.spent(), "Transport's spending includes fuel");
        expect(true, Budget.unplanned(transport, actual).stream().noneMatch(e -> e.getKey().equals("Fuel")), "fuel isn't unplanned");
        expect("KSh 3,000 left in Transport", Budget.afterPayment("Fuel", transport, actual, nov, LocalDate.of(2026, 11, 15)),
                "the note after a fuel payment speaks of Transport");

        // Expected expenses tick off: by payee name, by a near amount, or a category's own spending.
        Map<String, Long> expected = new LinkedHashMap<>();
        expected.put("Internet", 300_000L);
        expected.put("KPLC", 150_000L);
        expected.put("Water", 80_000L);
        List<Entry> billPayments = entries.stream().filter(e -> e.category().equals("Bills")).toList();
        expect(java.util.Set.of("Internet", "KPLC"), Budget.paid(expected, billPayments, actual.spent()), "internet by amount, KPLC by name");
        expect(java.util.Set.of("Fuel"), Budget.paid(Map.of("Fuel", 380_000L), List.of(), actual.spent()), "fuel by its category's spending");

        Budget.Plan weekly = Budget.scale(exact, 28, 7);
        expect(weekly.itemized("Bills"), weekly.lines().get("Bills"), "scaling keeps a line equal to its items");
    }

    private static void actuals() {
        Budget.Period nov = Budget.Cycle.month(1).at(LocalDate.of(2026, 11, 15));
        List<Entry> entries = new ArrayList<>();
        entries.add(entry("M-PESA", "A1", 2026, 11, 2, "Naivas", 120_000, 0, "expense", "Groceries"));
        entries.add(entry("M-PESA", "A2", 2026, 11, 3, "Java", 80_000, 2_300, "expense", "Dining"));
        entries.add(entry("M-PESA", "A3", 2026, 11, 4, "Employer", 5_000_000, 0, "income", "Uncategorized"));
        entries.add(entry("M-PESA", "A4", 2026, 11, 5, "Etica · 123", 300_000, 0, "investment", "Other"));
        entries.add(entry("Equity", "A5", 2026, 11, 6, "To M-PESA", 1_000_000, 0, "transfer", "Other"));
        entries.add(entry("M-PESA", "A5", 2026, 11, 6, "From Equity", 1_000_000, 0, "transfer", "Other"));
        entries.add(entry("M-PESA", "A6", 2026, 10, 31, "Naivas", 99_900, 0, "expense", "Groceries"));
        entries.add(entry("M-PESA", "A7", 2026, 11, 7, "Reversal of X", 50_000, 0, "reversal", "Other"));
        List<Budget.Deposit> deposits = List.of(
                new Budget.Deposit(time(2026, 11, 5), 300_000, "a4"),
                new Budget.Deposit(time(2026, 11, 20), 200_000, "BANK-1"),
                new Budget.Deposit(time(2026, 12, 1), 900_000, "BANK-2"));
        Budget.Actuals actual = Budget.actuals(entries, deposits, nov, NAIROBI);
        expect(120_000L, actual.spent("Groceries"), "October's payment stays in October");
        expect(80_000L, actual.spent("Dining"), "dining");
        expect(2_300L, actual.spent(Budget.FEES), "fees are their own line");
        expect(202_300L, actual.totalSpent(), "total spending includes fees, not transfers or reversals");
        expect(5_000_000L, actual.income(), "income");
        expect(500_000L, actual.invested(), "investment receipt plus the bank deposit, once each");
        expect(1, actual.payments("Dining"), "payments counted");
        List<Entry> withTakeout = new ArrayList<>(entries);
        withTakeout.add(entry("M-PESA", "A8", 2026, 11, 9, "ETICA CAPITAL", 100_000, 0, "withdrawal", "Other"));
        withTakeout.add(entry("Fuliza", "A9", 2026, 11, 9, "Fuliza", 50_000, 500, "loan", "Loans"));
        Budget.Actuals net = Budget.actuals(withTakeout, deposits, nov, NAIROBI);
        expect(400_000L, net.invested(), "money taken out of an investment comes off what's invested");
        expect(202_800L, net.totalSpent(), "a loan isn't spending, but its fee is");
    }

    private static void tracking() {
        Budget.Period nov = Budget.Cycle.month(1).at(LocalDate.of(2026, 11, 1));
        LocalDate day10 = LocalDate.of(2026, 11, 10);
        Budget.Track calm = Budget.track("Dining", 600_000, 150_000, nov, day10);
        expect(Budget.State.ON_TRACK, calm.state(), "under pace is on track");
        expect(450_000L, calm.left(), "left");
        expect(450_000L / 21, calm.perDay(), "per day over the days left, today included");
        expect(Budget.State.AHEAD, Budget.track("Dining", 600_000, 400_000, nov, day10).state(), "two-thirds gone in a third of the month");
        expect(Budget.State.ON_TRACK, Budget.track("Dining", 600_000, 30_000, nov, LocalDate.of(2026, 11, 1)).state(),
                "one coffee on day one isn't ahead of pace");
        expect(Budget.State.OVER, Budget.track("Dining", 600_000, 600_100, nov, day10).state(), "over");
        expect(Budget.State.AHEAD, Budget.track("Dining", 600_000, 600_000, nov, day10).state(), "all of it by day 10 is ahead, not over");
        expect(Budget.State.ON_TRACK, Budget.track("Dining", 600_000, 600_000, nov, LocalDate.of(2026, 11, 30)).state(), "exactly used by the end is not over");
        expect(Budget.State.PAID, Budget.track("Rent", 2_500_000, 2_500_000, nov, LocalDate.of(2026, 11, 2)).state(), "rent paid early is paid");
        expect(Budget.State.DUE, Budget.track("Rent", 2_500_000, 0, nov, day10).state(), "rent not yet paid");
        expect(Budget.State.ON_TRACK, Budget.track("Rent", 2_500_000, 1_000_000, nov, day10).state(), "part of rent paid");
        expect(Budget.State.OVER, Budget.track("Rent", 2_500_000, 2_600_000, nov, day10).state(), "fixed lines can go over");
        expect(Budget.State.ON_TRACK, Budget.track("Dining", 600_000, 590_000, nov, LocalDate.of(2026, 12, 3)).state(),
                "a finished period can't be ahead of pace");

        Budget.Plan plan = new Budget.Plan(0, 0, Map.of("Dining", 600_000L));
        Budget.Actuals some = new Budget.Actuals(Map.of("Dining", 200_000L), Map.of(), 0, 0);
        expect("KSh 4,000 left in Dining", Budget.afterPayment("Dining", plan, some, nov, day10), "note after a payment");
        Budget.Actuals over = new Budget.Actuals(Map.of("Dining", 650_000L), Map.of(), 0, 0);
        expect("Dining is KSh 500 over plan", Budget.afterPayment("Dining", plan, over, nov, day10), "over note");
        expect(null, Budget.afterPayment("Transport", plan, some, nov, day10), "no note for unplanned lines");
        Budget.Actuals cents = new Budget.Actuals(Map.of("Dining", 653_350L), Map.of(), 0, 0);
        expect("Dining is KSh 534 over plan", Budget.afterPayment("Dining", plan, cents, nov, day10), "whole shillings in the note");
    }

    private static void overview() {
        Budget.Period nov = Budget.Cycle.month(1).at(LocalDate.of(2026, 11, 1));
        LocalDate day10 = LocalDate.of(2026, 11, 10);
        Map<String, Long> lines = new LinkedHashMap<>();
        lines.put("Rent", 3_000_000L);
        lines.put("Dining", 600_000L);
        lines.put("Transport", 900_000L);
        Budget.Plan plan = new Budget.Plan(8_000_000, 1_600_000, lines);
        // Rent paid on the 1st, everyday spending at pace.
        Budget.Actuals actual = new Budget.Actuals(Map.of("Rent", 3_000_000L, "Dining", 200_000L, "Transport", 300_000L, "Betting", 50_000L),
                Map.of(), 4_000_000, 0);
        Budget.Overview look = Budget.overview(plan, actual, nov, day10);
        expect(Budget.State.ON_TRACK, look.state(), "rent paid early doesn't make the month ahead of pace");
        expect(4_500_000L, look.planned(), "planned spending");
        expect(4_500_000L - 3_550_000L, look.left(), "unplanned spending comes out of what's left");
        expect((4_500_000L - 3_550_000L) / 21, look.safePerDay(), "safe a day");
        expect(21, look.daysLeft(), "days left");
        // Rent not paid yet: what's free a day keeps rent aside.
        Budget.Actuals early = new Budget.Actuals(Map.of("Dining", 100_000L), Map.of(), 0, 0);
        Budget.Overview before = Budget.overview(plan, early, nov, day10);
        expect((4_500_000L - 100_000L - 3_000_000L) / 21, before.safePerDay(), "rent still due is kept aside");
        Budget.Actuals hot = new Budget.Actuals(Map.of("Dining", 600_000L, "Transport", 800_000L), Map.of(), 0, 0);
        expect(Budget.State.AHEAD, Budget.overview(plan, hot, nov, day10).state(), "spending fast");
        Budget.Actuals blown = new Budget.Actuals(Map.of("Rent", 3_000_000L, "Dining", 2_000_000L), Map.of(), 0, 0);
        Budget.Overview overLook = Budget.overview(plan, blown, nov, day10);
        expect(Budget.State.OVER, overLook.state(), "over the whole plan");
        expect(0L, overLook.safePerDay(), "nothing safe to spend once over");

        List<Budget.Track> order = Budget.tracks(plan, blown, nov, day10);
        expect("Dining", order.get(0).line(), "over comes first");
        expect("Transport", order.get(order.size() - 1).line(), "nothing spent yet comes after paid lines by size");
        List<Map.Entry<String, Long>> extra = Budget.unplanned(plan,
                new Budget.Actuals(Map.of("Betting", 50_000L, "Uncategorized", 10_000L, "Dining", 1L), Map.of(), 0, 0));
        expect(1, extra.size(), "unplanned leaves out planned and untagged");
        expect("Betting", extra.get(0).getKey(), "unplanned category");
    }

    private static void looking() {
        Budget.Cycle calendar = Budget.Cycle.month(1);
        LocalDate today = LocalDate.of(2026, 11, 30);
        Budget.Plan plan = new Budget.Plan(8_000_000, 1_000_000, Map.of("Dining", 600_000L, "Transport", 900_000L));
        Budget.Actuals good = new Budget.Actuals(Map.of("Dining", 500_000L, "Transport", 950_000L), Map.of(), 0, 1_200_000);
        Budget.Review review = Budget.review(plan, good, calendar.at(today));
        expect(true, review.within(), "within plan overall");
        expect(1, review.kept(), "one line kept");
        expect("Transport", review.worst(), "worst line");
        expect(50_000L, review.worstOver(), "by how much");
        expect(true, review.saved(), "savings goal met");

        // October and September went well, August went over, July had no plan.
        Map<LocalDate, Budget.Actuals> history = Map.of(
                LocalDate.of(2026, 10, 1), good,
                LocalDate.of(2026, 9, 1), good,
                LocalDate.of(2026, 8, 1), new Budget.Actuals(Map.of("Dining", 9_000_000L), Map.of(), 0, 2_000_000));
        int streak = Budget.streak(calendar, today, period -> period.start().isAfter(LocalDate.of(2026, 7, 31)) ? plan : null,
                period -> history.getOrDefault(period.start(), new Budget.Actuals(Map.of(), Map.of(), 0, 0)));
        expect(2, streak, "two good months in a row");
        Budget.Actuals unsaved = new Budget.Actuals(Map.of("Dining", 100L), Map.of(), 0, 0);
        expect(0, Budget.streak(calendar, today, period -> plan, period -> unsaved), "missing the savings goal breaks a streak");
    }

    private static void suggestions() {
        LocalDate today = LocalDate.of(2026, 11, 30);
        Budget.Cycle calendar = Budget.Cycle.month(1);
        List<Entry> entries = new ArrayList<>();
        for (int month = 8; month <= 11; month++) {
            entries.add(entry("M-PESA", "R" + month, 2026, month, 2, "Landlord", 2_500_000, 0, "expense", "Rent"));
            entries.add(entry("M-PESA", "D" + month, 2026, month, 9, "Java", month * 10_000L, 0, "expense", "Dining"));
            entries.add(entry("M-PESA", "S" + month, 2026, month, 25, "Employer", 6_234_500, 0, "income", "Uncategorized"));
            entries.add(entry("M-PESA", "U" + month, 2026, month, 12, "Someone", 300_000, 0, "expense", "Uncategorized"));
            entries.add(entry("M-PESA", "T" + month, 2026, month, 12, "Kiosk", 5_000, 0, "expense", "Household"));
        }
        Budget.Plan suggested = Budget.suggest(entries, List.of(), calendar, today, NAIROBI, 0);
        expect(6_200_000L, suggested.income(), "income averaged and rounded down");
        expect(2_500_000L, suggested.lines().get("Rent"), "rent");
        expect(150_000L, suggested.lines().get("Dining"), "never less than already spent this period: 1,100 against a usual 900, rounded up");
        expect(90_000L, Budget.averages(entries, List.of(), calendar, today, NAIROBI).get("Dining"), "usual is Aug–Oct (800, 900, 1,000)");
        expect(false, suggested.lines().containsKey("Uncategorized"), "untagged spending isn't a line");
        expect(false, suggested.lines().containsKey("Household"), "tiny averages are left out");
        expect(1_300_000L, suggested.save(), "a fifth of income, rounded up");
        expect(1_500_000L, Budget.suggest(entries, List.of(), calendar, today, NAIROBI, 1_450_000).save(), "or the saving rule if more");
        expect(true, Budget.suggest(List.of(), List.of(), calendar, today, NAIROBI, 0).empty(), "no history, no plan");
        // Just installed: only this month's payments so far.
        List<Entry> fresh = List.of(
                entry("M-PESA", "N1", 2026, 11, 3, "Naivas", 432_100, 0, "expense", "Groceries"),
                entry("M-PESA", "N2", 2026, 11, 4, "Employer", 4_567_800, 0, "income", "Uncategorized"));
        Budget.Plan start = Budget.suggest(fresh, List.of(), calendar, today, NAIROBI, 0);
        expect(450_000L, start.lines().get("Groceries"), "with no history, at least this period's spending");
        expect(4_500_000L, start.income(), "and this period's income");
        expect(true, Budget.averages(fresh, List.of(), calendar, today, NAIROBI).isEmpty(), "no usual amounts without history");

        Budget.Plan monthly = new Budget.Plan(6_000_000, 1_200_000, Map.of("Dining", 600_000L, "Rent", 2_000_000L));
        Budget.Plan weekly = Budget.scale(monthly, 30, 7);
        expect(1_400_000L, weekly.income(), "a month's income to a week, rounded down");
        expect(150_000L, weekly.lines().get("Dining"), "a month's dining to a week (1,400), rounded up");
        expect(300_000L, weekly.save(), "savings scale too (2,800), rounded up");
        expect(monthly, Budget.scale(monthly, 30, 30), "same length, same plan");

        expect(0L, Budget.roundUp(0), "round zero");
        expect(10_000L, Budget.roundUp(1), "round up to 100");
        expect(150_000L, Budget.roundUp(120_000), "round up to 500");
        expect(1_300_000L, Budget.roundUp(1_200_001), "round up to 1,000");
        expect(1_200_000L, Budget.roundDown(1_299_999), "round down to 1,000");
    }

    private static long time(int year, int month, int day) {
        return LocalDate.of(year, month, day).atTime(12, 0).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static Entry entry(String source, String reference, int year, int month, int day, String merchant,
                               long cents, long fee, String kind, String category) {
        return new Entry(source, reference, time(year, month, day), merchant, cents, fee, kind, category);
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
