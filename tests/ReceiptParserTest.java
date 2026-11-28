package ke.kigo.rill;

import java.time.Instant;
import java.util.List;

public final class ReceiptParserTest {
    public static void main(String[] args) {
        List<Entry> entries = ReceiptParser.parse(
                "MPESA\n" +
                "ABC1DEF234 Confirmed. Ksh1,205.50 paid to Naivas Supermarket. " +
                "on 27/11/26 at 1:02 PM. New M-PESA balance is Ksh9,820. " +
                "Transaction cost, Ksh7.00.Safaricom only calls you from 0722000000. " +
                "ABC2DEF234 Confirmed. Ksh750.00 sent to KPLC Prepaid for account 1122-ABC-838. " +
                "on 27/11/2026 at 1:05PM. New M-PESA balance is Ksh9,060. " +
                "Transaction cost, Ksh0.00.\n" +
                "ABC3DEF234 Confirmed. You have received Ksh3,500 from " +
                "501901 - KCB Money Transfer Services on 27/11/26 at 6:43 AM. " +
                "New M-PESA balance is Ksh11,312.00.\n" +
                "ABC4DEF234 Confirmed. Ksh200 sent to JANE DOE +254 712 123 456 " +
                "on 27/11/26 at 20:45. New M-PESA balance is Ksh1,106.00.");
        equal(4, entries.size());
        Entry grocery = entries.get(0);
        equal("M-PESA", grocery.source());
        equal("ABC1DEF234", grocery.reference());
        equal("Naivas Supermarket", grocery.merchant());
        equal("expense", grocery.kind());
        equal("Groceries", grocery.category());
        equal(120_550L, grocery.cents());
        equal(700L, grocery.feeCents());
        equal(Instant.parse("2026-11-27T10:02:00Z").toEpochMilli(), grocery.time());
        equal("KPLC Prepaid · 1122-ABC-838", entries.get(1).merchant());
        equal("Bills", entries.get(1).category());
        Entry bare = one("ABC9DEF239 Confirmed. Ksh2,000.00 sent to 247247 for account 0712345678 on 27/11/26 at 9:15 AM. " +
                "New M-PESA balance is Ksh500.00. Transaction cost, Ksh0.00.");
        equal("Account 0712345678", bare.merchant());
        equal("expense", bare.kind());
        equal("expense", entries.get(1).kind());
        equal("KCB Money Transfer Services", entries.get(2).merchant());
        equal("transfer", entries.get(2).kind());
        equal(false, ReceiptParser.isAmbiguousTransfer(entries.get(2)));
        equal("JANE DOE", entries.get(3).merchant());
        equal("transfer", entries.get(3).kind());
        equal(true, ReceiptParser.isAmbiguousTransfer(entries.get(3)));

        equal("cash", one("ABC5DEF234 Confirmed.on 20/2/26 at 2:44PM " +
                "Withdraw Ksh16,000.00 from 190056 - Sample Agency New M-PESA balance is Ksh570.00.")
                .kind());
        Entry received = one("ABC6DEF234 Confirmed. Ksh350 received from JANE MUTUA 0712123456 " +
                "on 15/10/26 at 11:52 AM. New M-PESA balance is Ksh400.");
        equal("income", received.kind());
        equal(false, ReceiptParser.isAmbiguousTransfer(received));
        equal("investment", one("ABC7DEF234 Confirmed. Ksh100 transferred to Ziidi MMF " +
                "on 15/10/26 at 12:00 AM. M-PESA balance is Ksh4,265.00.").kind());
        equal("Safaricom Airtime", one("ABC8DEF234 Confirmed. You bought Ksh100 of airtime " +
                "on 15/10/26 at 12:00 PM. M-PESA balance is Ksh4,265.00.").merchant());
        equal("investment", one("ABC7DEF235 Confirmed. Ksh150 sent to Etica Capital for account 2000X " +
                "on 15/10/26 at 12:00 PM. New M-PESA balance is Ksh4,265.00.").kind());
        Entry etica = one("ABC7DEF236 Confirmed. Ksh150 sent to 4096483 for account 2000X " +
                "on 15/10/26 at 12:00 PM. New M-PESA balance is Ksh4,265.00.");
        equal("investment", etica.kind());
        equal("Etica Capital", etica.merchant());
        equal("expense", one("ABC7DEF237 Confirmed. Ksh150 sent to KPLC for account 4096483 " +
                "on 15/10/26 at 12:00 PM. New M-PESA balance is Ksh4,265.00.").kind());
        equal("Reversal of ABC1DEF234", one("ABC9DEF234 Confirmed. Transaction abc1def234 " +
                "has been reversed. Ksh100 credited on 15/10/26 at 12:00 PM. " +
                "M-PESA balance is Ksh4,265.00.").merchant());
        equal(1_000L, one("ABC9DEF235 Confirmed. Your Pay Shop transaction ABC1DEF234 of 10Ksh " +
                "has been refunded on 15/10/26 at 12:00 PM. M-PESA balance is Ksh4,265.00.").cents());

        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Ksh250 paid to Naivas on 31/2/26 at 2:10 PM").size());
        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Ksh25,00 paid to Naivas on 15/10/26 at 2:10 PM").size());
        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Ksh250 paid to Naivas on 15/10/26 at 20:10 PM").size());
        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Ksh250 paid to Naivas on 15/10/26 at 20:10. " +
                "Transaction cost, Ksh2.988.").size());
        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Your M-PESA balance was Ksh339 " +
                "on 15/10/26 at 2:10 PM.").size());
        equal(0, ReceiptParser.parse("ABC0DEF234 Confirmed. Transaction ABC1DEF234 has been reversed. " +
                "Your account balance is now Ksh5,987.00.").size());
        equal(0, ReceiptParser.parse("").size());
        equal(0, ReceiptParser.parse(null).size());
    }

    private static Entry one(String text) {
        List<Entry> entries = ReceiptParser.parse(text);
        equal(1, entries.size());
        return entries.get(0);
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }
}
