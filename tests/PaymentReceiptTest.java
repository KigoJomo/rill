package ke.kigo.rill;

public final class PaymentReceiptTest {
    private static final long NOW = 1_797_400_000_000L;
    public static void main(String[] args) {
        PaymentReceipt fare = read(new MpesaParser(), "QAB1CD2EF4 Confirmed. Ksh100.00 sent to METRO SHUTTLE 0712000111 on 30/11/26 at 1:42 PM. "
                + "New M-PESA balance is Ksh4,317.00. Transaction cost, Ksh7.00.");
        check(fare.cents() == 10_000 && fare.recipient().equals("Metro Shuttle"));
        check(fare.date().equals("30 Nov 2026 · 1:42 PM") && fare.issuer().equals("M-PESA"));
        PaymentReceipt bill = read(new MpesaParser(), "QAB1CD2EF5 Confirmed. Ksh2,000.00 sent to KPLC PREPAID for account 37100000001 on 30/11/26 at 8:08 PM "
                + "New M-PESA balance is Ksh0.00. Transaction cost, Ksh20.00.");
        check(bill.recipient().equals("KPLC Prepaid"));
        check(read(new MpesaParser(), "QAE1CD2EF3 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Access Fee charged Ksh 1.00.") == null);
        check(read(new MpesaParser(), "QAE1CD2EF5 Confirmed. Ksh 96.96 from your M-PESA has been used to fully pay your outstanding Fuliza M-PESA. "
                + "Available Fuliza M-PESA limit is Ksh 100.00. M-PESA balance is Ksh3,403.04.") == null);
        String bank = "Bank to M-PESA transfer of KES 300.00 to 0712000111 - JANE WANJIRU DOE successfully processed. "
                + "Transaction Ref ID: 5971ABCD1234. M-PESA Ref ID: UKNAB1CDEF.";
        PaymentReceipt im = read(new ImParser(), bank);
        check(im.reference().equals("UKNAB1CDEF") && im.recipient().equals("Jane Wanjiru Doe"));
        check(im.issuer().equals("I&M · M-PESA ref") && im.date().startsWith("SMS received "));
        check(read(new ImParser(), bank.replace("UKNAB1CDEF", "UEJ0000000")) == null);
        check(read(new ImParser(), bank.replace(" - JANE WANJIRU DOE", "")) == null);
        PaymentReceipt till = read(new ImParser(), "M-PESA transfer of KES 7,000.00 to A/C 123456 via Paybill 880100 on 05/11/2026 20:04 successfully processed. "
                + "Transaction Ref ID: 5971ABCD1234. M-PESA Ref ID: UKNAB1CDEF.");
        check(till.recipient().equals("Paybill 880100") && !till.receivedTime());
        PaymentReceipt sbm = read(new SbmParser(), "Pesalink Send To Account of KES 30000 has been processed to JANE WANJIRU DOE Acc.***4321 I M Bank. "
                + "Ref ID 042PEST900000017. Queries 0700000000.");
        check(sbm.recipient().equals("Jane Wanjiru Doe") && sbm.issuer().equals("SBM · PesaLink"));
        check(sbm.receivedTime() && sbm.time() == NOW);
        PaymentReceipt pesalink = read(new ImParser(), "Pesalink transfer of KES 900.00 to JANE WANJIRU DOE at EQUITY BANK A/c 0110000004321 on 04/11/2026 19:23 "
                + "processed successfully. Transaction Ref ID: 743100054291.");
        check(pesalink.recipient().equals("Jane Wanjiru Doe") && !pesalink.receivedTime());
        check(read(new MpesaParser(), "QAG1CD2EF3 confirmed. Reversal of transaction QAG1CD2XXX has been successfully reversed on 7/12/24 at 1:21 PM "
                + "and Ksh1.00 is credited to your M-PESA account. New M-PESA account balance is Ksh565.04.") == null);
        System.out.println("Payment receipt tests passed.");
    }

    private static PaymentReceipt read(SmsParser parser, String body) {
        Reading reading = parser.read(body, NOW);
        check(reading.facts().size() == 1);
        return reading.facts().get(0).receipt();
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError();
    }
}
