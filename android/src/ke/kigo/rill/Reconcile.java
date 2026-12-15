package ke.kigo.rill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Turns several messages about the same money into one true story. Banks and M-PESA often tell the
 * same movement two or three times (the bank's alert, the bank's note to the receiver, M-PESA's own
 * receipt), linked by the M-PESA reference. These rules decide what it really was: money between
 * your own accounts, a payment to the merchant a bank names, or money from the person it names.
 * Pure Java, so it's tested off-device; the ledger loads the rows and applies the changes.
 */
final class Reconcile {
    private Reconcile() {}

    /** A saved movement as the rules see it. */
    record Move(String source, String reference, String kind, String category, String merchant, long cents,
                long time, boolean reviewed, boolean bankSend) {}

    /** An echo saved for a reference, whether or not its movement has arrived yet. */
    record Echo(String source, String reference, Fact.Echo echo, String counterparty, long cents) {}

    /** What a movement should become. Null fields stay as they are. */
    record Change(String source, String reference, String kind, String category, String merchant) {}

    /** Changes for the group, and names learned to be the owner's (from transfers proven to be their own). */
    record Outcome(List<Change> changes, List<String> owners) {}

    /** Kinds whose meaning a bank's or M-PESA's other message can settle. */
    private static final Set<String> SETTLEABLE = Set.of("income", "transfer", "expense");

    /**
     * Every movement and echo that share one reference.
     *
     * @param categoryFor the category a payee gets (a remembered rule, else a guess), for payees an echo reveals
     * @param owners      names known to be the owner's own
     */
    static Outcome group(List<Move> moves, List<Echo> echoes, UnaryOperator<String> categoryFor, Set<String> owners) {
        List<Change> changes = new ArrayList<>();
        List<String> learned = new ArrayList<>();
        boolean mpesa = false, bank = false, own = false;
        String paidTo = null, from = null;
        for (Move move : moves) {
            if (isMpesaSide(move.source())) mpesa = true; else bank = true;
        }
        for (Echo echo : echoes) {
            switch (echo.echo()) {
                // "You have received KES X from NAME": your own money only when one of your banks shows
                // it leaving, or NAME is you. Otherwise someone else sent it from their account.
                case OWN -> {
                    if (bank || !personName(echo.counterparty()) || ownedBy(echo.counterparty(), owners)) own = true;
                    else from = echo.counterparty();
                }
                case PAID -> { if (usable(echo.counterparty())) paidTo = echo.counterparty(); }
                case FROM -> { if (usable(echo.counterparty())) from = echo.counterparty(); }
                default -> { }
            }
        }
        // The same money seen leaving one of your accounts and arriving in another (or a bank telling
        // you, the receiver, that it arrived): a move between your own accounts, on every side.
        if ((mpesa && bank && sameMoney(moves)) || own) {
            for (Move move : moves) {
                if (move.reviewed() || !SETTLEABLE.contains(move.kind())) continue;
                if (move.kind().equals("expense") && !isMpesaSide(move.source()) && !move.bankSend() && !own) continue;
                if (!move.kind().equals("transfer") || !move.category().equals(Categories.OTHER)) {
                    changes.add(new Change(move.source(), move.reference(), "transfer", Categories.OTHER, null));
                }
                // A bank's transfer to M-PESA names the M-PESA account holder: that's the owner.
                if (!isMpesaSide(move.source()) && (move.bankSend() || move.kind().equals("transfer")) && personName(move.merchant())) {
                    learned.add(bareName(move.merchant()));
                }
            }
            return new Outcome(changes, learned);
        }
        for (Move move : moves) {
            if (move.reviewed()) continue;
            if (paidTo != null && isMpesaSide(move.source()) && SETTLEABLE.contains(move.kind()) && !move.kind().equals("income")) {
                // M-PESA only saw "Equity Paybill Account": the bank says which merchant it was.
                boolean categorised = !move.category().equals(Categories.UNCATEGORIZED) && !move.category().equals(Categories.OTHER);
                String category = categorised ? move.category() : categoryFor.apply(paidTo);
                changes.add(new Change(move.source(), move.reference(), "expense", category, paidTo));
            } else if (from != null && move.kind().equals("income")) {
                // M-PESA only saw "Equity Bulk Account": the bank says who sent it.
                changes.add(new Change(move.source(), move.reference(), null, null, from));
            } else if (canBeOwn(move) && ownedBy(move.merchant(), owners)) {
                changes.add(new Change(move.source(), move.reference(), "transfer", Categories.OTHER, null));
            } else if (move.bankSend() && isAmbiguous(move) && namedRecipient(move)) {
                changes.add(new Change(move.source(), move.reference(), "expense", categoryFor.apply(move.merchant()), null));
            }
        }
        return new Outcome(changes, learned);
    }

    // A phone number or a generic destination alone doesn't identify the recipient.
    private static boolean namedRecipient(Move move) {
        if (move.merchant() == null) return false;
        String name = bareName(move.merchant());
        return !name.equals("M-PESA") && !name.equals("TO M-PESA") && !name.startsWith("AIRTEL MONEY ")
                && !name.equals(move.source().toUpperCase(Locale.ROOT) + " TRANSFER")
                && name.codePoints().anyMatch(Character::isLetter);
    }

    static boolean canBeOwn(Move move) {
        return isAmbiguous(move) || (move.bankSend() && move.kind().equals("expense"));
    }

    /**
     * Money between your own banks by PesaLink carries a different reference on each side. They pair
     * when one bank sent exactly what another received within a day, and the sender's message names
     * the receiving bank. Returns the two movements, or null.
     */
    static Move[] pair(Move anchor, List<Move> nearby) {
        boolean anchorOut = isOutgoingTransfer(anchor);
        boolean anchorIn = isIncomingPesaLink(anchor);
        if (!anchorOut && !anchorIn) return null;
        for (Move other : nearby) {
            if (other.source().equals(anchor.source()) || other.cents() != anchor.cents()) continue;
            if (Math.abs(other.time() - anchor.time()) > 86_400_000L) continue;
            Move out = anchorOut ? anchor : other, in = anchorOut ? other : anchor;
            if (!isOutgoingTransfer(out) || !isIncomingPesaLink(in)) continue;
            if (!names(out.merchant(), in.source())) continue;
            return new Move[]{out, in};
        }
        return null;
    }

    private static boolean isOutgoingTransfer(Move move) {
        return !move.reviewed() && !isMpesaSide(move.source()) && (move.kind().equals("transfer")
                || (move.bankSend() && move.kind().equals("expense"))) && move.merchant() != null && move.merchant().contains("··");
    }

    private static boolean isIncomingPesaLink(Move move) {
        return !move.reviewed() && !isMpesaSide(move.source()) && move.kind().equals("income") && move.merchant() != null
                && move.merchant().toLowerCase(Locale.ROOT).contains("pesalink");
    }

    /** "JANE DOE (I&M ··4410)" names I&M. */
    private static boolean names(String merchant, String bank) {
        String lower = merchant.toLowerCase(Locale.ROOT);
        String name = bank.toLowerCase(Locale.ROOT);
        return lower.contains("(" + name + " ") || lower.contains("(" + name + "·");
    }

    static boolean isMpesaSide(String source) {
        return source.equals("M-PESA") || source.equals("Fuliza");
    }

    /** Money sent to someone that Rill can't yet tell apart from a payment: it asks. */
    static boolean isAmbiguous(Move move) {
        return move.kind().equals("transfer") && move.category().equals(Categories.UNCATEGORIZED);
    }

    /** The two sides agree on the amount (the bank may add its own fee on top, never less). */
    private static boolean sameMoney(List<Move> moves) {
        long mpesa = -1, bank = -1;
        for (Move move : moves) {
            if (move.source().equals("M-PESA")) mpesa = move.cents();
            else if (!isMpesaSide(move.source())) bank = move.cents();
        }
        return mpesa > 0 && bank > 0 && Math.abs(mpesa - bank) <= Math.max(100, bank / 100);
    }

    private static boolean usable(String name) {
        return name != null && !name.isBlank();
    }

    /** True when a payee reads like a person's name rather than an account or a number. */
    static boolean personName(String merchant) {
        if (merchant == null || merchant.matches(".*\\d.*")) return false;
        List<String> words = tokens(merchant);
        if (words.size() < 2) return false;
        for (String word : words) if (NOT_NAMES.contains(word)) return false;
        return true;
    }

    /** Words in account labels and businesses, never in a person's name ("To M-PESA", "Equity Bulk Account"). */
    private static final Set<String> NOT_NAMES = Set.of("TO", "FROM", "PESA", "MPESA", "BANK", "ACCOUNT", "PAYBILL", "TILL", "LTD", "LIMITED",
            "BULK", "AIRTEL", "MONEY", "FULIZA", "ZIIDI", "ETICA", "CAPITAL", "SACCO", "KENYA", "PESALINK", "LOAN", "CASH", "CARD",
            "DEPOSIT", "TRANSFER", "SHWARI", "EQUITY", "KCB", "SBM", "OTHER", "SERVICES", "COMPANY", "PLC");

    /** "JANE WANJIRU DOE (Equity ··7302)" → "JANE WANJIRU DOE". */
    static String bareName(String merchant) {
        return merchant.replaceAll("\\s*\\(.*$", "").replaceAll("[\\s\\p{Z}]+", " ").trim().toUpperCase(Locale.ROOT);
    }

    /** True when {@code merchant} is one of the owner's names. */
    static boolean ownedBy(String merchant, Set<String> owners) {
        if (merchant == null) return false;
        for (String owner : owners) if (sameName(merchant, owner)) return true;
        return false;
    }

    /**
     * The same person, allowing for how banks shorten names: "JANE DOE" and "Jane Wanjiru Doe" match,
     * "JOHN DOE" and "JANE DOE" don't. The shorter must have at least two words, all in the longer.
     */
    static boolean sameName(String a, String b) {
        List<String> x = tokens(a), y = tokens(b);
        List<String> shorter = x.size() <= y.size() ? x : y, longer = x.size() <= y.size() ? y : x;
        if (shorter.size() < 2) return false;
        return new HashSet<>(longer).containsAll(shorter);
    }

    private static List<String> tokens(String name) {
        String letters = bareName(name).replaceAll("[^A-Z\\s]", " ").trim();
        if (letters.isEmpty()) return List.of();
        List<String> words = new ArrayList<>(Arrays.asList(letters.split("\\s+")));
        words.removeIf(word -> word.length() < 2);
        return words;
    }
}
