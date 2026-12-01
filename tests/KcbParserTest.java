package ke.kigo.rill;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** KCB alerts. Every message here is synthetic: same wording and layout, invented details. */
public final class KcbParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final KcbParser PARSER = new KcbParser();
    private static final long RECEIVED = at(2026, 11, 26, 9, 0, 0);

    public static void main(String[] args) {
        toMpesa();
        echoes();
        cards();
        info();
        unknown();
        System.out.println("KcbParserTest passed");
    }

    private static void toMpesa() {
        // The original case: today's KCB pattern, keyed by the M-PESA reference, with KCB's charge.
        Fact legacy = one("MBNQPWOEIRUTYAZX  KES 80.00 sent from 111****222 to 254****123 - JANE WANJIRU DOE on "
                + "2026-11-24 05:54:40 PM. Cost KES 0.00 Incl. Tax. M-PESA REF: UMNB7V6C5X");
        check(legacy, Fact.Role.MOVE, "UMNB7V6C5X", "transfer", "Uncategorized", 8_000, 0, "Jane Wanjiru Doe",
                at(2026, 11, 24, 17, 54, 40), null, null, -1, null);
        Fact charged = one("MBNQPWOEIRUTYAZX  KES 1,500.00 sent from 111****222 to 254****123 - JANE DOE on "
                + "2026-11-24 09:05:01 AM. Cost KES 23.00 Incl. Tax. M-PESA REF: UMNB7V6C5Z");
        expect(2_300L, charged.feeCents(), "legacy fee");
        expect(at(2026, 11, 24, 9, 5, 1), charged.time(), "legacy morning time");

        Fact send = one("MBNZXCVBNMLKJHGF Completed. Your SEND TO M-PESA request of KES 1,000.00 from 111****222 to 254****123 - "
                + "JANE WANJIRU DOE at 2026-06-13 08:12:09 AM has been processed successfully. Transaction cost KES 13.00 Incl. Tax "
                + "Amount KES 1.20. M-PESA REF: UFDAB1XY2Z. Pata extra cash with a flexible Mobile Loan. Dial *522# or use the KCB "
                + "App to check limit.");
        check(send, Fact.Role.MOVE, "UFDAB1XY2Z", "transfer", "Uncategorized", 100_000, 1_300, "Jane Wanjiru Doe",
                at(2026, 6, 13, 8, 12, 9), null, null, -1, null);

        Fact third = one("MBNZXCVBNMLKJHGD Completed. Your SEND TO M-PESA request of KES 2,000.00 from 111****222 to 254****999 - "
                + "OGWENO at 2026-06-14 09:00:00 PM has been processed successfully. Transaction cost KES 24.00 Incl. Tax "
                + "Amount KES 2.25. M-PESA REF: UFDAB1XY3Z. Pata extra cash with a flexible Mobile Loan. Dial *522# or use the KCB "
                + "App to check limit.");
        expect("Ogweno", third.counterparty(), "third-party payee");
        expect(at(2026, 6, 14, 21, 0, 0), third.time(), "evening time");

        // KCB's note to the M-PESA receiver of those transfers names only KCB's reference: the transfer carries the money.
        info("MBNZXCVBNMLKJHGF Confirmed! You have received KES 1,000.00 from JANE WANJIRU DOE - 254****123 at 2026-06-13 08:12:09 AM "
                + "via KCB. Pata extra cash with a flexible Mobile Loan of up to KES 500K. Dial *522# or use the KCB App.");
        info("MBNQPWOEIRUTYAZX Confirmed.  KES 80.00 received from JANE WANJIRU DOE - 254****123 on 2026-11-24 05:54:40 PM via KCB.");
    }

    private static void echoes() {
        Fact till = one("Ksh 250.00 sent to KCB account MAMA ROSE KITCHEN 1234567 has been received on 09/05/2026 at 01:15 PM. "
                + "M-PESA Ref UEAB12CD34. Dial *844# to join Vooma.");
        check(till, Fact.Role.ECHO, "UEAB12CD34", null, null, 25_000, 0, "Mama Rose Kitchen", at(2026, 5, 9, 13, 15, 0),
                null, null, -1, Fact.Echo.PAID);

        Fact person = one("Ksh 1500.00 sent to KCB account PETER OTIENO ACHIENG 7654321 has been received on 24/05/2026 at 09:41 AM. "
                + "M-PESA Ref UEAB12CD35. To reverse this transaction, SMS this message to 12345.");
        expect("Peter Otieno Achieng", person.counterparty(), "person payee");
        expect(Fact.Echo.PAID, person.echo(), "person echo");

        Fact camel = one("Ksh 600.00 sent to KCB account SunriseBarandGrill 7654321 has been received on 24/05/2026 at 09:41 PM. "
                + "M-PESA Ref UEAB12CD36. Dial *844# to join Vooma.");
        expect("SunriseBarandGrill", camel.counterparty(), "joined-up payee kept as written");

        Fact number = one("Ksh 600.00 sent to KCB account 1234567890 7654321 has been received on 24/05/2026 at 09:41 PM. "
                + "M-PESA Ref UEAB12CD37. Dial *844# to join Vooma.");
        check(number, Fact.Role.ECHO, "UEAB12CD37", null, null, 60_000, 0, null, at(2026, 5, 24, 21, 41, 0), null, null, -1,
                Fact.Echo.SAME);

        Fact ac = one("Confirmed Ksh 350.00 received in A/C CHEF AMINA 1234567 on 11/06/2026 07:30 PM. M-PESA Ref UFAB12CD38. "
                + "To reverse, forward this SMS to 12345");
        check(ac, Fact.Role.ECHO, "UFAB12CD38", null, null, 35_000, 0, "Chef Amina", at(2026, 6, 11, 19, 30, 0), null, null, -1,
                Fact.Echo.PAID);

        Fact from = one("You have received KES 2500.0 from PETER OTIENO. M-PESA Ref UHGF2D3S4A. Transaction Ref No QWE45TY6U7");
        check(from, Fact.Role.ECHO, "UHGF2D3S4A", null, null, 250_000, 0, "Peter Otieno", RECEIVED, null, null, -1,
                Fact.Echo.FROM);
    }

    private static void cards() {
        String body = "KES 2,000.00 transaction made on KCB card 4123***5678 at ATM WESTGATE II on 02/04/2026 02:15pm, Avail balance "
                + "KES 12,345.67 Enquiries call +254700000000. Pata extra cash with a flexible Mobile Loan. Dial *522# or use";
        Fact atm = one(body);
        long time = at(2026, 4, 2, 14, 15, 0);
        check(atm, Fact.Role.MOVE, Fact.synthetic("KCB", time, 200_000, "ATM Westgate II"), "cash", "Uncategorized", 200_000, 0,
                "ATM Westgate II", time, "Card ··5678", null, 1_234_567, null);
        // Seen in the wild: a 24-hour time with the suffix anyway.
        expect(time, one(body.replace("02:15pm", "14:15pm")).time(), "24-hour time with pm");

        Fact shop = one("KES 860.00 transaction made on KCB card 4123***5678 at NAIVAS WESTGATE on 02/04/2026 06:01pm, Avail balance "
                + "KES 11,485.67 Enquiries call +254700000000.");
        expect("expense", shop.kind(), "card purchase kind");
        expect("Groceries", shop.category(), "card purchase category");

        Fact usd = one("USD 10.00 transaction made on KCB card 4123***5678 at OPENAI *CHATGPT SUBSCR on 03/04/2026 08:00am, "
                + "Avail balance KES 9,000.00 Enquiries call +254700000000.");
        expect("USD 10.00", usd.original(), "foreign original");
        expect(true, usd.estimated(), "foreign estimated");
        expect(Fx.toKes("USD", new java.math.BigDecimal("10.00")), usd.cents(), "foreign cents");
    }

    private static void info() {
        String[] notices = {
            "USD 20.00 transaction made on KCB card 4123***5678 at +18005550100 on 05/06/2026 11:20am has been declined. Reason - "
                    + "Insufficient funds.Balance KESKES 12.00. Queries call +254700000000. Pata extra cash with a flexible Mobile Loan. "
                    + "Dial *522# or use",
            "the KCB App to check limit.",
            "Your card ending with 5678 has initiated an online transaction of USD 20.00 at OPENAI. Your OTP is 123456. DO NOT SHARE "
                    + "WITH ANYONE. Contact  0700000000 if you did not initiate the transaction. \n\nPata extra cash with a flexible "
                    + "Mobile Loan of up to KES 500K. Dial *522# or use the KCB App.",
            "FAILED.We are unable to process your M-PESA transaction UJKL3M4N5P of Ksh 50.00 via KCB Pay Bill 500000.The account "
                    + "123456 is Invalid.Queries, call 0700000000 KCB.",
            "Dear Customer, your MPESA Transfer to 500000 of KES 50.0, Reference UJKL3M4N5P has been reversed successfully.",
            "QAZ1WSX2ED Completed. Your VOOMA balance is  KES 0.00  on 27/3/26 at 8:15 PM. Transaction cost KES 0.00.",
            "<#> KCB App activation code: 123456. DO NOT SHARE WITH ANYONE. If you didn't initiate this, kindly ignore. For queries, "
                    + "contact us at 0700000000.\nAbCdEfGh1",
            "Welcome! Sign up for KCB Mobile Banking today. Please use Authorization code: 1234. This code is valid for only 300s. "
                    + "KCB WILL NOT CALL TO ASK FOR THIS CODE. #Kaa Chonjo \nAbCdEfGh1",
            "Welcome! Sign up for KCB Mobile Banking today. Please use Activation code: 1234. This code is valid for only 300s.",
            "You are trying to log in to your KCB Mobile Banking profile. Please use verification code: 1234. This code is valid "
                    + "for only 300s.",
            "You are trying to add a new device to your KCB Mobile Banking profile. Please use Activation code: 1234.",
            "You have initiated a transaction from your account. Please use Activation code: 1234. This code is valid for only 300s.",
            "Please use the START PIN 1234 to create a new KCB Mobile Banking log in pin. This START PIN is valid for only 24 hours.",
            "Your KCB card secret PIN is 1234. Activate it at any KCB ATM in 48hrs & change to a PIN of choice.",
            "We have successfully updated your KCB Mobile Banking PIN on 01-02-2026 10:11:12. If you did not request for this "
                    + "change, please contact us.",
            "Thank you for signing up for KCB Mobile Banking. Your profile registration is currently being processed.",
            "Thank you for signing up for KCB Mobile Banking. You have successfully registered, please log in.",
            "Thank you for signing up for KCB Mobile Banking. Unfortunately, your registration was not successful.",
            "Your KCB Mobile Banking Profile has been closed.",
            "Welcome, your profile has been activated. Make payments, transfers, borrow and save on your mobile today.",
            "You have successfully linked Account no: 123****890 to your KCB Mobile Banking.",
            "You can now Send Money to family & friends for FREE, Pay Bills & Buy Airtime. Deposit/Withdraw Cash at any Vooma agent.",
            "Hi JANE DOE, your KES Bankika Personal Account A/C No. is 1234567890. Transact via i-bank,KCB App or *522#. "
                    + "\n\nPata extra cash with a flexible Mobile Loan of up to KES 500K. Dial *522# or use the KCB App.",
            "Dear JANE DOE, your KCB Mobile Loan registration is confirmed. To qualify for a credit limit and borrow, continue "
                    + "depositing into your account.",
            "Dear JANE DOE, the KCB mobile loan has been successfully assigned to your account.",
            "Dear JANE DOE, Thank you for choosing KCB Bank. We are pleased to share our account opening Terms &amp; Conditions "
                    + "and Data protection provisions for your review and acceptance. \n\nPata extra cash with a flexible Mobile "
                    + "Loan of up to KE",
            "Dear Customer, To complete your registration set PIN by dialling *522# for mobile banking within 24 hours.",
            "Dear customer, thank you for visiting Westlands branch for Personal Acc Enquiry service.",
            "Dear Customer, thank you for accepting the terms and conditions for Mobile Banking.",
        };
        for (String body : notices) info(body);
    }

    private static void unknown() {
        // Into an account that may be the owner's own: left for full KCB support.
        unknownMessage("Ksh 5000.00 sent to KCB Pay Bill 522522 for account 123***4567 JANE WANJIRU DOE has been received on "
                + "10/05/2026 at 07:41 PM. M-PESA ref UYTR6E5W4Q. To reverse this transaction, SMS this message to 12345.");
        unknownMessage("QAZ1WSX2ED Completed. Your VOOMA balance is  KES 10.00  on 27/3/26 at 8:15 PM. Transaction cost KES 5.00.");
        unknownMessage("Hi, are we still meeting at 5? KES 300 is fine.");
        unknownMessage("ABC1DEF234 Confirmed. Ksh100.00 paid to Example Shop. on 27/11/26 at 1:02 PM.");
        expect(false, PARSER.read(null, RECEIVED).understood(), "null body");
        String huge = "MBNQPWOEIRUTYAZX  KES 80.00 sent from 1 to 2 - ".repeat(80);
        long started = System.nanoTime();
        PARSER.read(huge, RECEIVED);
        expect(true, System.nanoTime() - started < 50_000_000L, "linear on a long body");
    }

    private static Fact one(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(1, reading.facts().size(), "one fact: " + body);
        Fact fact = reading.facts().get(0);
        expect("KCB", fact.source(), "source");
        return fact;
    }

    private static void info(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(0, reading.facts().size(), "no facts: " + body);
    }

    private static void unknownMessage(String body) {
        expect(false, PARSER.read(body, RECEIVED).understood(), "not understood: " + body);
    }

    private static void check(Fact fact, Fact.Role role, String reference, String kind, String category, long cents,
                              long fee, String counterparty, long time, String account, String original, long balance,
                              Fact.Echo echo) {
        String where = " (" + reference + ")";
        expect(role, fact.role(), "role" + where);
        expect(reference, fact.reference(), "reference" + where);
        expect(kind, fact.kind(), "kind" + where);
        expect(category, fact.category(), "category" + where);
        expect(cents, fact.cents(), "cents" + where);
        expect(fee, fact.feeCents(), "fee" + where);
        expect(counterparty, fact.counterparty(), "counterparty" + where);
        expect(time, fact.time(), "time" + where);
        expect(account, fact.account(), "account" + where);
        expect(original, fact.original(), "original" + where);
        expect(original != null, fact.estimated(), "estimated" + where);
        expect(balance, fact.balance(), "balance" + where);
        expect(echo, fact.echo(), "echo" + where);
    }

    private static long at(int y, int mo, int d, int h, int mi, int s) {
        return LocalDateTime.of(y, mo, d, h, mi, s).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
