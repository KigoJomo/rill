package ke.kigo.rill;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class BankParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    public static void main(String[] args) {
        long received = at(2026, 11, 26, 9, 0);
        Entry im = BankParser.parse("Bank to M-PESA transfer of KES 300.00 to ********0087 - FRANCIS JOMO KIGO successfully processed. "
                + "Transaction Ref ID: 5971EZXZ8754. M-PESA Ref ID: UKNHB3AFRS.", received);
        check(im, "I&M", "UKNHB3AFRS", 30_000, 0, received);

        Entry sbm = BankParser.parse("Dear Customer, Your MPESA withdrawal of KES  70 to ********0087-FRANCIS JOMO KIGO was successful "
                + "at 27.11.2026 07:32:47. MPESA ref UKRHB3T21X. For queries contact us on 0709800000", received);
        check(sbm, "SBM", "UKRHB3T21X", 7_000, 0, at(2026, 11, 27, 7, 32));

        Entry equity = BankParser.parse("Your transaction of Kshs. 800.0  has been credited to  ********0087  FRANCIS JOMO KIGO. "
                + "Ref.  EQA45B375A42BD9. MPESA Ref.  UKPHB3JN43 on  25/11/2026 at 7:29:15.", received);
        check(equity, "Equity", "UKPHB3JN43", 80_000, 0, at(2026, 11, 25, 7, 29));

        Entry kcb = BankParser.parse("MBNHE3S2AWQDDROF  KES 80.00 sent from 135****630 to 254****087 - FRANCIS JOMO KIGO on "
                + "2026-11-24 05:54:40 PM. Cost KES 0.00 Incl. Tax. M-PESA REF: UKOHB3HOYW", received);
        check(kcb, "KCB", "UKOHB3HOYW", 8_000, 0, at(2026, 11, 24, 17, 54));

        if (BankParser.parse("Hi, are we still meeting at 5? KES 300 is fine.", received) != null) throw new AssertionError("chat");
        if (BankParser.parse("ABC1DEF234 Confirmed. Ksh100.00 paid to Naivas. on 27/11/26 at 1:02 PM.", received) != null) {
            throw new AssertionError("M-PESA receipts belong to ReceiptParser");
        }
        System.out.println("BankParserTest passed");
    }

    private static void check(Entry entry, String bank, String reference, long cents, long fee, long time) {
        if (entry == null) throw new AssertionError(bank + " not parsed");
        if (!entry.source().equals(bank)) throw new AssertionError(bank + " source " + entry.source());
        if (!entry.reference().equals(reference)) throw new AssertionError(bank + " ref " + entry.reference());
        if (entry.cents() != cents) throw new AssertionError(bank + " cents " + entry.cents());
        if (entry.feeCents() != fee) throw new AssertionError(bank + " fee " + entry.feeCents());
        if (entry.time() != time) throw new AssertionError(bank + " time " + entry.time() + " != " + time);
        if (!entry.kind().equals("transfer")) throw new AssertionError(bank + " kind " + entry.kind());
    }

    private static long at(int y, int mo, int d, int h, int mi) {
        return LocalDateTime.of(y, mo, d, h, mi).atZone(NAIROBI).toInstant().toEpochMilli();
    }
}
