package ke.kigo.rill;

import java.util.ArrayList;
import java.util.List;

/** The sender and message rules every capture path shares, including the hostile cases. */
public final class SmsSourceTest {
    private static final String RECEIPT = "UKQHB3P0AB Confirmed. Ksh518.00 paid to GLOVO KENYA. on 28/11/26 at 1:02 PM."
            + "New M-PESA balance is Ksh1,240.00. Transaction cost, Ksh0.00. Amount you can transact within the day is 499,482.00.";
    private static final String BANK = "Bank to M-PESA transfer of KES 300.00 to ********0123 - JANE WANJIRU DOE successfully processed. "
            + "Transaction Ref ID: 1234ABCD5678. M-PESA Ref ID: UKZAB1CDEF.";

    public static void main(String[] args) {
        long now = 1_764_324_000_000L;

        // M-PESA's sender ID, however it's written.
        for (String sender : new String[]{"MPESA", "M-PESA", " mpesa ", "M‑PESA"}) {
            List<Entry> parsed = SmsSource.parse(sender, RECEIPT, now);
            check(parsed.size() == 1 && parsed.get(0).reference().equals("UKQHB3P0AB") && parsed.get(0).cents() == 51_800, "sender " + sender);
        }
        // A receipt-shaped text from anyone else isn't an M-PESA receipt.
        check(SmsSource.parse("+254712345678", RECEIPT, now).isEmpty(), "forged receipt from a number");
        check(SmsSource.parse("MPESA-PROMO", RECEIPT, now).isEmpty(), "lookalike sender");

        // Bank alerts are read only from each supported bank's own sender ID, never from a phone
        // number or a look-alike name.
        check(SmsSource.parse("IANDMBANK", BANK, now).size() == 1, "bank by its sender ID");
        check(SmsSource.parse(" iandmbank ", BANK, now).size() == 1, "sender ID in any case");
        check(SmsSource.parse("I&M BANK", BANK, now).isEmpty(), "look-alike bank name");
        check(SmsSource.parse("22966", BANK, now).isEmpty(), "unknown short code");
        check(SmsSource.read("SOMEBANK", BANK, now) == null, "unsupported sender is not read at all");
        check(!SmsSource.read("IANDMBANK", "Dear Customer, our branches are closed tomorrow for the holiday.", now).facts().isEmpty() == false,
                "a bank notice has no money in it");
        check(SmsSource.parse("+254 712 345 678", BANK, now).isEmpty(), "forged bank alert");
        check(SmsSource.parse("0712345678", BANK, now).isEmpty(), "forged bank alert, local format");
        check(SmsSource.isPersonalNumber("(071) 234-5678"), "number with punctuation");
        check(!SmsSource.isPersonalNumber("Equity Bank") && !SmsSource.isPersonalNumber("") && !SmsSource.isPersonalNumber(null), "not numbers");

        // Junk never throws.
        check(SmsSource.parse("MPESA", null, now).isEmpty(), "null body");
        check(SmsSource.parse(null, "", now).isEmpty(), "empty body");
        check(SmsSource.parse("MPESA", "x".repeat(SmsSource.MAX_BODY + 1), now).isEmpty(), "oversized body");
        check(SmsSource.parse("MPESA", "Confirmed. ".repeat(350), now).isEmpty(), "repeated keywords");
        check(SmsSource.parse("MPESA", "​‎" + RECEIPT.replace(" ", "  "), now).size() == 1, "invisible characters");
        StringBuilder noise = new StringBuilder();
        for (int i = 0; i < 3900; i++) noise.append((char) (32 + (i * 7919) % 95));
        check(SmsSource.parse("MPESA", noise.toString(), now).isEmpty(), "random noise");

        // Long SMS arrive in parts; they're joined per sender, in order.
        int cut = 153;
        List<String> addresses = List.of("MPESA", "MPESA", "Equity Bank");
        List<String> bodies = List.of(RECEIPT.substring(0, cut), RECEIPT.substring(cut), "hello");
        List<SmsSource.Message> messages = SmsSource.join(addresses, bodies);
        check(messages.size() == 2 && messages.get(0).body().equals(RECEIPT) && messages.get(1).body().equals("hello"), "multipart join");
        check(SmsSource.parse(messages.get(0).address(), messages.get(0).body(), now).size() == 1, "joined receipt parses");
        List<String> nulls = new ArrayList<>();
        nulls.add(null);
        nulls.add("MPESA");
        List<String> bodiesWithNull = new ArrayList<>();
        bodiesWithNull.add("part");
        bodiesWithNull.add(null);
        check(SmsSource.join(nulls, bodiesWithNull).size() == 1, "null parts skipped");

        // A burst: many receipts back to back each parse, and fast.
        long start = System.nanoTime();
        int total = 0;
        for (int i = 0; i < 2000; i++) {
            String reference = String.format("UK%08dX", i);
            total += SmsSource.parse("MPESA", RECEIPT.replace("UKQHB3P0AB", reference), now).size();
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        check(total == 2000, "burst parsed " + total);
        check(ms < 5000, "burst too slow: " + ms + " ms");
        System.out.println("SmsSourceTest passed (2000 receipts in " + ms + " ms)");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
