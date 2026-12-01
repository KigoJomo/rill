package ke.kigo.rill;

import java.util.ArrayList;
import java.util.List;

/** Ledger entries from M-PESA receipts, for pasted text and live messages. {@link MpesaParser} does the reading. */
final class ReceiptParser {
    private ReceiptParser() {}

    static boolean isAmbiguousTransfer(Entry entry) {
        return entry.source().equals("M-PESA") && entry.kind().equals("transfer")
                && entry.category().equals("Uncategorized");
    }

    /** One entry per money movement in {@code text}, which may hold several pasted receipts. */
    static List<Entry> parse(String text) {
        List<Entry> entries = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return entries;
        }
        for (Fact fact : MpesaParser.parse(text, System.currentTimeMillis()).facts()) {
            if (fact.role() == Fact.Role.MOVE) entries.add(fact.entry());
        }
        return entries;
    }

    /** The account reference of a PayBill payment, or null if there isn't one. */
    static String account(String payee) {
        return MpesaParser.account(payee);
    }
}
