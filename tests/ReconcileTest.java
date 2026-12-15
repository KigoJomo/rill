package ke.kigo.rill;

import java.util.List;
import java.util.Set;

public final class ReconcileTest {
    private static final Set<String> NOBODY = Set.of();

    public static void main(String[] args) {
        ownTransfers();
        bankPayments();
        echoes();
        owners();
        pesalink();
        System.out.println("Reconcile tests passed.");
    }

    private static void ownTransfers() {
        // I&M's alert and M-PESA's receipt for the same money: both sides become a transfer.
        Reconcile.Outcome both = Reconcile.group(List.of(
                move("I&M", "transfer", "Uncategorized", "JANE WANJIRU DOE", 30_000),
                move("M-PESA", "income", "Uncategorized", "I&M BANK LTD", 30_000)), List.of(), x -> "Other", NOBODY);
        expect(2, both.changes().size(), "both sides change");
        for (Reconcile.Change change : both.changes()) {
            expect("transfer", change.kind(), "own move is a transfer: " + change.source());
            expect("Other", change.category(), "and not something to tag");
        }
        expect(List.of("JANE WANJIRU DOE"), both.owners(), "the M-PESA account holder named by the bank is the owner");

        // Money from M-PESA into your own SBM account: M-PESA called it a PayBill payment.
        Reconcile.Outcome deposit = Reconcile.group(List.of(
                move("SBM", "transfer", "Other", "M-PESA", 5_000),
                move("M-PESA", "expense", "Bills", "SBM BANK · 0650000000001", 5_000)), List.of(), x -> "Other", NOBODY);
        expect(1, deposit.changes().size(), "only the M-PESA side needs changing");
        expect("M-PESA", deposit.changes().get(0).source(), "M-PESA side");
        expect("transfer", deposit.changes().get(0).kind(), "a deposit to your bank isn't spending");

        // The bank only told the receiver: still your own move.
        Reconcile.Outcome told = Reconcile.group(List.of(move("I&M", "transfer", "Uncategorized", "JANE DOE", 30_000)),
                List.of(echo(Fact.Echo.OWN, "JANE DOE")), x -> "Other", NOBODY);
        expect("transfer", told.changes().get(0).kind(), "an own echo settles it");
        expect("Other", told.changes().get(0).category(), "own echo: Other");

        // "You have received KES X from NAME" with none of your banks showing it leave: someone else sent it.
        Reconcile.Outcome stranger = Reconcile.group(List.of(move("M-PESA", "income", "Uncategorized", "I&M BANK LTD", 250_000)),
                List.of(echo(Fact.Echo.OWN, "PETER OMONDI OTIENO")), x -> "Other", Set.of("JANE WANJIRU DOE"));
        expect(null, stranger.changes().get(0).kind(), "still income");
        expect("PETER OMONDI OTIENO", stranger.changes().get(0).merchant(), "named as the sender");

        // A payment you tagged yourself is left alone.
        Reconcile.Outcome reviewed = Reconcile.group(List.of(
                new Reconcile.Move("M-PESA", "R1", "income", "Family", "I&M BANK", 30_000, 0, true, false),
                move("I&M", "transfer", "Uncategorized", "JANE DOE", 30_000)), List.of(), x -> "Other", NOBODY);
        expect(1, reviewed.changes().size(), "only the untouched side changes");
        expect("I&M", reviewed.changes().get(0).source(), "reviewed M-PESA side kept");

        // Different amounts aren't the same money.
        expect(0, Reconcile.group(List.of(move("I&M", "transfer", "Uncategorized", "JANE DOE", 30_000),
                move("M-PESA", "income", "Uncategorized", "I&M BANK", 90_000)), List.of(), x -> "Other", NOBODY).changes().size(),
                "amounts must agree");

        // A deposit to your own bank partly paid by Fuliza is still your own money moving.
        Reconcile.Outcome topped = Reconcile.group(List.of(
                move("Fuliza", "loan", "Loans", "Fuliza", 30_000),
                move("SBM", "transfer", "Other", "M-PESA", 100_000),
                move("M-PESA", "expense", "Bills", "SBM BANK · 0650000000001", 100_000)), List.of(), x -> "Other", NOBODY);
        expect(1, topped.changes().size(), "the M-PESA side becomes a transfer despite the Fuliza draw");
        expect("transfer", topped.changes().get(0).kind(), "not spending");

        // Investments and loans are never turned into transfers.
        Reconcile.Outcome etica = Reconcile.group(List.of(move("M-PESA", "withdrawal", "Other", "ETICA CAPITAL", 140_000)),
                List.of(echo(Fact.Echo.OWN, "JANE DOE")), x -> "Other", NOBODY);
        expect(0, etica.changes().size(), "a withdrawal stays a withdrawal");
        Reconcile.Outcome fuliza = Reconcile.group(List.of(move("M-PESA", "expense", "Groceries", "NAIVAS", 10_000),
                move("Fuliza", "loan", "Loans", "Fuliza", 10_000)), List.of(), x -> "Other", NOBODY);
        expect(0, fuliza.changes().size(), "a Fuliza draw beside its payment changes nothing");
    }

    private static void bankPayments() {
        Reconcile.Move sent = new Reconcile.Move("I&M", "R1", "transfer", "Uncategorized", "Peter Otieno", 30000, 0, false, true);
        Reconcile.Outcome payment = Reconcile.group(List.of(sent), List.of(), x -> "Family", NOBODY);
        expect("expense", payment.changes().get(0).kind(), "named bank send counts before owner is known");
        expect("Family", payment.changes().get(0).category(), "payee rule");
        Reconcile.Move shop = new Reconcile.Move("Equity", "R1", "transfer", "Uncategorized", "Naivas Supermarket", 30000, 0, false, true);
        expect("Groceries", Reconcile.group(List.of(shop), List.of(), x -> Categories.guess(x, "expense"), NOBODY)
                .changes().get(0).category(), "business category");
        for (String label : List.of("I&M transfer", "M-PESA", "To M-PESA", "Airtel Money 0712000111", "254712000111")) {
            Reconcile.Move unknown = new Reconcile.Move("I&M", "R1", "transfer", "Uncategorized", label, 30000, 0, false, true);
            expect(0, Reconcile.group(List.of(unknown), List.of(), x -> "Other", NOBODY).changes().size(), "ask for " + label);
        }
        Reconcile.Move provisional = new Reconcile.Move("I&M", "R1", "expense", "Family", "Peter Otieno", 30000, 0, false, true);
        Reconcile.Move receipt = move("M-PESA", "income", "Uncategorized", "I&M BANK", 30000);
        Reconcile.Outcome late = Reconcile.group(List.of(provisional, receipt), List.of(), x -> "Other", NOBODY);
        expect(2, late.changes().size(), "late receipt settles both sides");
        expect(List.of("PETER OTIENO"), late.owners(), "late receipt teaches owner");
        expect("transfer", Reconcile.group(List.of(provisional), List.of(), x -> "Other", Set.of("PETER OTIENO"))
                .changes().get(0).kind(), "late owner match");
        Reconcile.Move reviewed = new Reconcile.Move("I&M", "R1", "expense", "Family", "Peter Otieno", 30000, 0, true, true);
        expect(0, Reconcile.group(List.of(reviewed), List.of(), x -> "Other", Set.of("PETER OTIENO")).changes().size(), "manual choice wins");
        Reconcile.Move out = new Reconcile.Move("SBM", "R2", "expense", "Family", "Peter Otieno (I&M ··4321)", 30000, 0, false, true);
        Reconcile.Move in = move("I&M", "income", "Uncategorized", "PesaLink", 30000);
        expect(out, Reconcile.pair(in, List.of(out))[0], "late PesaLink deposit");
    }

    private static void echoes() {
        // M-PESA saw "Equity Paybill Account"; Equity says it was a shop's till.
        Reconcile.Outcome till = Reconcile.group(List.of(move("M-PESA", "transfer", "Other", "Equity Paybill Account · 0700000001", 3_000)),
                List.of(echo(Fact.Echo.PAID, "BENKA GENERAL SHOP")), x -> x.contains("SHOP") ? "Shopping" : "Uncategorized", NOBODY);
        expect("expense", till.changes().get(0).kind(), "a till payment is spending");
        expect("BENKA GENERAL SHOP", till.changes().get(0).merchant(), "named by the bank");
        expect("Shopping", till.changes().get(0).category(), "categorised by the real payee");

        // A payee rule already gave the payment a category: the bank's name for the payee doesn't undo it.
        Reconcile.Outcome kept = Reconcile.group(List.of(move("M-PESA", "transfer", "Groceries", "Equity Paybill Account · 0700000001", 3_000)),
                List.of(echo(Fact.Echo.PAID, "BENKA GENERAL SHOP")), x -> "Uncategorized", NOBODY);
        expect("Groceries", kept.changes().get(0).category(), "your rule's category stays");
        expect("BENKA GENERAL SHOP", kept.changes().get(0).merchant(), "with the real payee's name");

        // M-PESA saw "Equity Bulk Account"; Equity says who sent it.
        Reconcile.Outcome from = Reconcile.group(List.of(move("M-PESA", "income", "Uncategorized", "Equity Bulk Account 300600", 200_000)),
                List.of(echo(Fact.Echo.FROM, "JOHN KAMAU MWANGI")), x -> "Uncategorized", NOBODY);
        expect("JOHN KAMAU MWANGI", from.changes().get(0).merchant(), "the payer by name");
        expect(null, from.changes().get(0).kind(), "still income");

        // Ziidi saying the same thing again changes nothing.
        expect(0, Reconcile.group(List.of(move("M-PESA", "investment", "Other", "ZIIDI", 1_000)),
                List.of(echo(Fact.Echo.SAME, null)), x -> "Other", NOBODY).changes().size(), "same echo is a no-op");
    }

    private static void owners() {
        Set<String> owner = Set.of("JANE WANJIRU DOE");
        Reconcile.Outcome self = Reconcile.group(List.of(move("I&M", "transfer", "Uncategorized", "JANE WANJIRU DOE (Equity ··7302)", 90_000)),
                List.of(), x -> "Other", owner);
        expect("Other", self.changes().get(0).category(), "a PesaLink to your own name is your own money");
        expect(0, Reconcile.group(List.of(move("I&M", "transfer", "Uncategorized", "JOHN DOE (Equity ··1234)", 90_000)),
                List.of(), x -> "Other", owner).changes().size(), "someone else's name still asks");
        expect(true, Reconcile.sameName("JANE DOE", "Jane Wanjiru Doe"), "short form of the owner's name");
        expect(false, Reconcile.sameName("JOHN DOE", "JANE WANJIRU DOE"), "a relative isn't you");
        expect(false, Reconcile.sameName("JANE", "JANE WANJIRU DOE"), "one word isn't enough");
        expect(false, Reconcile.personName("To M-PESA"), "an old bank alert's label isn't a name");
        expect(false, Reconcile.personName("Equity Bulk Account"), "nor an account");
        expect(false, Reconcile.personName("Airtel Money 254700000000"), "nor a number");
        expect(true, Reconcile.personName("Jane Wanjiru Doe"), "a person is");
        expect("JANE DOE", Reconcile.bareName("Jane Doe (I&M ··4410)"), "bare name");
    }

    private static void pesalink() {
        Reconcile.Move out = new Reconcile.Move("SBM", "065PEST000", "transfer", "Uncategorized", "JANE DOE (I&M ··4410)", 3_000_000, 1_000_000, false, false);
        Reconcile.Move in = new Reconcile.Move("I&M", "0060000000001", "income", "Uncategorized", "PesaLink", 3_000_000, 1_000_000 - 900_000, false, false);
        Reconcile.Move other = new Reconcile.Move("Equity", "A1", "income", "Uncategorized", "PesaLink", 3_000_000, 1_000_000, false, false);
        Reconcile.Move[] pair = Reconcile.pair(out, List.of(other, in));
        expect(in, pair[1], "pairs with the bank it names, not any bank");
        expect(out, Reconcile.pair(in, List.of(out))[0], "found from either side");
        Reconcile.Move late = new Reconcile.Move("I&M", "X", "income", "Uncategorized", "PesaLink", 3_000_000, 1_000_000 + 2 * 86_400_000L, false, false);
        expect(null, Reconcile.pair(out, List.of(late)), "not days apart");
        Reconcile.Move different = new Reconcile.Move("I&M", "Y", "income", "Uncategorized", "PesaLink", 2_900_000, 1_000_000, false, false);
        expect(null, Reconcile.pair(out, List.of(different)), "not a different amount");
    }

    private static Reconcile.Move move(String source, String kind, String category, String merchant, long cents) {
        return new Reconcile.Move(source, "R1", kind, category, merchant, cents, 0, false, false);
    }

    private static Reconcile.Echo echo(Fact.Echo echo, String counterparty) {
        return new Reconcile.Echo("Equity", "R1", echo, counterparty, 0);
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
