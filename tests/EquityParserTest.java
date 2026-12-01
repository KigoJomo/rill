package ke.kigo.rill;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Equity Bank alerts. Every message here is synthetic: same wording and layout, invented details. */
public final class EquityParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final EquityParser PARSER = new EquityParser();
    private static final long RECEIVED = at(2026, 11, 26, 9, 0, 0);

    public static void main(String[] args) {
        cards();
        toMpesa();
        intoEquity();
        merchantReceipts();
        airtelAndLoans();
        info();
        unknown();
        System.out.println("EquityParserTest passed");
    }

    private static void cards() {
        Fact usd = one("CONFIRMED. USD 12.40, Auth for card 5123..4421 at ANTHROPIC* CLAUDE SUB on 2026-08-14 10:21:07 "
                + "Ref:604812345678.For any queries, contact 0700000000. #KulipaNiEquityCard");
        check(usd, Fact.Role.MOVE, "604812345678", "expense", "Subscriptions", 167_400, 0, "Anthropic Claude",
                at(2026, 8, 14, 10, 21, 7), "Card ··4421", "USD 12.40", true, null);

        Fact kes = one("CONFIRMED. KES 4 205.50, Auth for card 5123..4421 at PAYPAL *SPOTIFY SUB on 2026-09-03 08:02:44 "
                + "Ref:605512340001.For any queries, contact 0700000000. #KulipaNiEquityCard");
        check(kes, Fact.Role.MOVE, "605512340001", "expense", "Subscriptions", 420_550, 0, "Spotify",
                at(2026, 9, 3, 8, 2, 44), "Card ··4421", null, false, null);

        Fact eur = one("CONFIRMED. EUR 1.10, Auth for card 5123..4421 at ORACLE IRELAND on 2026-04-02 21:15:30 "
                + "Ref:609900112233.For any queries, contact 0700000000. #KulipaNiEquityCard");
        check(eur, Fact.Role.MOVE, "609900112233", "expense", "Subscriptions", 16_280, 0, "Oracle",
                at(2026, 4, 2, 21, 15, 30), "Card ··4421", "EUR 1.10", true, null);

        Fact reversal = one("CONFIRMED. Successful REVERSAL of EUR 1.10,for card 5123..4421 on 2026-04-02 21:15:30 "
                + "at ORACLE IRELAND Ref:609900112233.#KulipaNiEquityCard");
        check(reversal, Fact.Role.MOVE, "R609900112233", "reversal", "Uncategorized", 16_280, 0,
                "Reversal of 609900112233", at(2026, 4, 2, 21, 15, 30), "Card ··4421", "EUR 1.10", true, null);

        Fact usdReversal = one("CONFIRMED. Successful REVERSAL of USD 0.75,for card 5123..4421 on 2026-03-11 07:40:02 "
                + "at POSTHOG PREAUTH Ref:603300998877.#KulipaNiEquityCard");
        check(usdReversal, Fact.Role.MOVE, "R603300998877", "reversal", "Uncategorized", 10_125, 0,
                "Reversal of 603300998877", at(2026, 3, 11, 7, 40, 2), "Card ··4421", "USD 0.75", true, null);
    }

    private static void toMpesa() {
        // The original Equity transfer case.
        Fact own = one("Your transaction of Kshs. 800.0  has been credited to  0712000111  AMINA WANJIRU OTIENO. "
                + "Ref.  EQA11B222C33DD4. MPESA Ref.  UKPAB1CD23 on  25/11/2026 at 7:29:15.");
        check(own, Fact.Role.MOVE, "UKPAB1CD23", "transfer", "Uncategorized", 80_000, 0, "AMINA WANJIRU OTIENO",
                at(2026, 11, 25, 7, 29, 15), null, null, false, null);

        Fact other = one("Your transaction of Kshs. 1250.0  has been credited to  254722333444  Peter Kamau Njoroge. "
                + "Ref.  EQA99F00E11AB22. MPESA Ref.  TL5XY0ZZ9Q on  05/12/2025 at 16:48:14.");
        check(other, Fact.Role.MOVE, "TL5XY0ZZ9Q", "transfer", "Uncategorized", 125_000, 0, "Peter Kamau Njoroge",
                at(2025, 12, 5, 16, 48, 14), null, null, false, null);

        Fact from = one(" BRIAN OCHIENG MAINA has sent KShs. 2000.0 to your MPESA. The MPESA receipt number is  "
                + "UKUAB4CD5E and transaction reference is  123456789012.");
        check(from, Fact.Role.ECHO, "UKUAB4CD5E", null, null, 200_000, 0, "BRIAN OCHIENG MAINA", RECEIVED,
                null, null, false, Fact.Echo.FROM);

        Fact fromEqa = one("GRACE MUTHONI WEKESA has sent KShs. 667.0 to your MPESA. The MPESA receipt number is  "
                + "TK8AB9CD8S and transaction reference is  EQA97A1B3CDE5F6.");
        check(fromEqa, Fact.Role.ECHO, "TK8AB9CD8S", null, null, 66_700, 0, "GRACE MUTHONI WEKESA", RECEIVED,
                null, null, false, Fact.Echo.FROM);
    }

    private static void intoEquity() {
        Fact own = one("Dear AMINA WANJIRU OTIENO, Your transaction of KES. 1,650.00 has successfully been deposited to "
                + "Equity Account in favor of AMINA WANJIRU OTIENO Ref. Number UF1AB6CD7E on 01-06-2026 at 12:14. Thank you.");
        check(own, Fact.Role.MOVE, "UF1AB6CD7E", "transfer", "Other", 165_000, 0, "M-PESA",
                at(2026, 6, 1, 12, 14, 0), null, null, false, null);
        expect("AMINA WANJIRU OTIENO", own.holder(), "own deposit holder");

        // A shorter greeting still names the same person; this reference isn't M-PESA's.
        Fact shortGreeting = one("Dear Amina Otieno, Your transaction of KES. 8.00 has successfully been deposited to "
                + "Equity Account in favor of AMINA WANJIRU OTIENO Ref. Number K7Q2AB12345 on 04-12-2025 at 20:48. Thank you.");
        check(shortGreeting, Fact.Role.MOVE, "K7Q2AB12345", "transfer", "Other", 800, 0, null,
                at(2025, 12, 4, 20, 48, 0), null, null, false, null);

        Fact paid = one("Dear AMINA WANJIRU OTIENO, Your transaction of KES. 13,000.00 has successfully been deposited to "
                + "Equity Account in favor of DAVID KIPRONO AND SONS Ref. Number UG5AB1CD2F on 05-07-2026 at 13:56. Thank you.");
        check(paid, Fact.Role.ECHO, "UG5AB1CD2F", null, null, 1_300_000, 0, "DAVID KIPRONO AND SONS",
                at(2026, 7, 5, 13, 56, 0), null, null, false, Fact.Echo.PAID);

        Fact airtelPayer = one("Dear Airtel Mobile -Lipa Na M-PESA..., Your transaction of KES. 9,000.00 has successfully been "
                + "deposited to Equity Account in favor of DAVID KIPRONO AND SONS Ref. Number UI7AB12CDE on 07-09-2026 at 07:32. Thank you.");
        check(airtelPayer, Fact.Role.ECHO, "UI7AB12CDE", null, null, 900_000, 0, "DAVID KIPRONO AND SONS",
                at(2026, 9, 7, 7, 32, 0), null, null, false, Fact.Echo.PAID);

        Fact viaMpesa = one("Confirmed. KES. 3,000.00 from SAMUEL KIPLAGAT RONO Phone No. 254700111222 received via M-Pesa "
                + "Ref. UHPAB3CD2G on 25-08-2026 at 12:41. Thank you.");
        check(viaMpesa, Fact.Role.MOVE, "UHPAB3CD2G", "income", "Uncategorized", 300_000, 0, "SAMUEL KIPLAGAT RONO",
                at(2026, 8, 25, 12, 41, 0), null, null, false, null);

        Fact viaAirtel = one("Confirmed. KES. 8.00 from Amina Otieno Phone No. 0733444555 received via Airtel "
                + "Ref. K7Q2AB12345 on 04-12-2025 at 20:48. Thank you.");
        check(viaAirtel, Fact.Role.MOVE, "K7Q2AB12345", "income", "Uncategorized", 800, 0, "Amina Otieno",
                at(2025, 12, 4, 20, 48, 0), null, null, false, null);

        Fact between = one("300.00 KES has been successfully sent from 0********7712 to 0********4455. "
                + "Ref. A025B1234C56D on 20 Jun 2026 at 15:23 EAT. Charges 0.00 KES");
        check(between, Fact.Role.MOVE, "A025B1234C56D", "income", "Uncategorized", 30_000, 0, "Equity ··7712",
                at(2026, 6, 20, 15, 23, 0), null, null, false, null);
    }

    private static void merchantReceipts() {
        Fact till = one("Confirmed. Payment of KES. 40.00 to MWANGI  CHEPKOECH Till No. 0700123456 has been received. "
                + "Ref. TFN5AB634D on 23-06-2025 at 18:18. Thank you.");
        check(till, Fact.Role.ECHO, "TFN5AB634D", null, null, 4_000, 0, "MWANGI CHEPKOECH",
                at(2025, 6, 23, 18, 18, 0), null, null, false, Fact.Echo.PAID);

        Fact tillLarge = one("Confirmed. Payment of KES. 2,500.00 to ROSE'S FASHIONS Till No. 0700654321 has been received. "
                + "Ref. UI2AB56CDM on 02-09-2026 at 19:38. Thank you.");
        check(tillLarge, Fact.Role.ECHO, "UI2AB56CDM", null, null, 250_000, 0, "ROSE'S FASHIONS",
                at(2026, 9, 2, 19, 38, 0), null, null, false, Fact.Echo.PAID);

        Fact bill = one("Confirmed, Bill payment to PAULOTIENOMWAURA of KES. 1,150.00 for account 012345  and Ref. "
                + "THF8AB7CDQ on 15-08-2025 at 16:44.Thank you.");
        check(bill, Fact.Role.ECHO, "THF8AB7CDQ", null, null, 115_000, 0, "PAULOTIENOMWAURA",
                at(2025, 8, 15, 16, 44, 0), null, null, false, Fact.Echo.PAID);

        Fact billNoStop = one("Confirmed, Bill payment to CITY SIM CARD SERVICES of KES. 100.00 for account 0111222333444  "
                + "and Ref. TJTAB8CDSF on 29-10-2025 at 08:47.Thank you");
        check(billNoStop, Fact.Role.ECHO, "TJTAB8CDSF", null, null, 10_000, 0, "CITY SIM CARD SERVICES",
                at(2025, 10, 29, 8, 47, 0), null, null, false, Fact.Echo.PAID);
    }

    private static void airtelAndLoans() {
        Fact airtel = one("CONFIRMED\nKSh 90.00 sent to AirtelMoney account 254733000111. Transaction charge Kshs 0.00. "
                + "Sms charge Kshs 2.26. Ref. 101100200300 on 05/12/25 at 12:36:55. Send money to Equity via Lipa na Mpesa Paybill 247247");
        check(airtel, Fact.Role.MOVE, "101100200300", "transfer", "Uncategorized", 9_000, 226,
                "Airtel Money 254733000111", at(2025, 12, 5, 12, 36, 55), null, null, false, null);

        Fact airtelPipe = one("CONFIRMED | KSh 1,200.00 sent to AirtelMoney account 254733000111. Transaction charge Kshs 15.00. "
                + "Sms charge Kshs 2.26. Ref. 101100200301 on 06/12/25 at 08:05:01. Send money to Equity via Lipa na Mpesa Paybill 247247");
        check(airtelPipe, Fact.Role.MOVE, "101100200301", "transfer", "Uncategorized", 120_000, 1_726,
                "Airtel Money 254733000111", at(2025, 12, 6, 8, 5, 1), null, null, false, null);

        // Only a date: the start of that day, unless the phone got it the same day.
        Fact repaid = one("Confirmed. KES 860.78 has been successfully paid to clear your loan account 011OD00099999 from "
                + "account 0110***4455 on 04-Nov-2026. Reference N8D1AB2CDE7F4");
        check(repaid, Fact.Role.MOVE, "N8D1AB2CDE7F4", "repayment", "Loans", 86_078, 0, "Equity loan",
                at(2026, 11, 4, 0, 0, 0), null, null, false, null);
        long sameDay = at(2026, 11, 26, 14, 3, 9);
        Reading today = PARSER.read("Confirmed. KES 1619.13 has been successfully paid to clear your loan account "
                + "011OD00099999 from account 0110***4455 on 26-Nov-2026. Reference G6BBAB9C2978", sameDay);
        expect(sameDay, today.facts().get(0).time(), "same-day repayment time");
        expect(161_913L, today.facts().get(0).cents(), "same-day repayment cents");

        expect(true, EquityParser.samePerson("Amina Otieno", "AMINA WANJIRU OTIENO"), "subset name");
        expect(true, EquityParser.samePerson("AMINA WANJIRU OTIENO", "Amina Otieno"), "superset name");
        expect(false, EquityParser.samePerson("AMINA WANJIRU OTIENO", "DAVID KIPRONO AND SONS"), "other person");
    }

    private static void info() {
        String[] messages = {
            "Your card no. 5123..4421 payment to PAYPAL *SPOTIFY SUB of KES 1 141.64 has failed due to insufficient funds. "
                + "Dial *247*6#, use Equitel or Equity Mobile App to get an instant loan in your account and proceed to pay",
            "Your card no. 5123..4421 payment to CLOUDFLARE of USD 5.00 has failed due to insufficient funds. Dial *247*6#, "
                + "use Equitel or Equity Mobile App to get an instant loan in your account and proceed to pay",
            "Your card 5123..4421 payment has failed due to insufficient funds. Dial *247*6# or use Equitel/Equity Mobile App "
                + "to get a loan and proceed to pay. TCs apply",
            "Confirmed. Your application is approved and credited to your account 0110***4455. Repayment amount of KES 66.40 "
                + "will be due on 09-Dec-2026. Reference NGY7AB10C3CE1",
            "Dear AMINA, your loan of Ksh  866 is due in 7 days 11-NOV-26. Use your Equity Mobile App, Equitel Line, or dial *247# to repay.",
            "Dear AMINA, your loan of Ksh  1620 is due on  02-AUG-26. Use your Equity Mobile App, Equitel Line, or dial *247# to repay.  "
                + "Timely repayment grows your limit!",
            "Dear AMINA, your loan of Ksh  866 is due tomorrow . Use your Equity Mobile App, Equitel Line, ordial *247# to repay.",
            "Never share this code with anyone, including us. Use code 123456 to verify.",
            "Never share this code with anyone, including us. Use code 654321 to send 10.00 KES to  254700000000 via MPesa.",
            "Never share this code with anyone, including us. Your code to register to Equity Mobile is 111222. "
                + "Remember we will never ask you for this code.",
            "Dear Customer, your One-Time-Pin is: 333444. Please do not share with anyone including your bank.",
            "482913",
            "Dear AMINA, welcome to Equity Bank. Access the T and C by clicking on the link: https://example.com/t",
            "Dear AMINA, Thank you for choosing Equity Bank. Your A/c No is 0110000004455, Currency: KES. "
                + "Please give us feedback on your experience https://example.com/f",
            "Hi AMINA!, your Permanent Limit Amendment request for Swift was successful. New Daily Limit Amount is 1,000,000 KES , "
                + "New Max Amount Per Transaction is 1,000,000 KES",
            "Entered Biller is not available.",
            "service_center_template_for_kenya",
            "Dear Customer, we value your feedback! Please share your experience with us in this brief survey & help us improve "
                + "our services: https://example.com/s",
            "Dear Member, never share your account or card details (PIN, OTP, CVV) with anyone or give your phone to strangers. "
                + "Report suspicious activity to 0700 000 000.",
            "Deposit money into your account via M-Pesa Paybill 247247 & Enter Account No., use Equitel, Mobile App, *247#, "
                + "Equity Agent, Cash Deposit ATM or Branch - Dial *247*11*5# to opt out.",
            "It's been about a week since you opened your account. We would love to hear from you. Click https://example.com/w "
                + "to share your experience. Dial *247*11*5# to opt out.",
            "Saving for school fees, your dream house, or car is easy! Dial *247*8# or use the Equity Mobile App to open your "
                + "preferred saving plan, with no monthly charges - Dial *247*11*5# to opt out",
        };
        for (String message : messages) {
            Reading reading = PARSER.read(message, RECEIVED);
            expect(true, reading.understood(), "info understood: " + message);
            expect(0, reading.facts().size(), "info has no facts: " + message);
        }
    }

    private static void unknown() {
        expect(false, PARSER.read("Hi, are we still meeting at 5? KES 300 is fine.", RECEIVED).understood(), "chat");
        expect(false, PARSER.read("ABC1DEF234 Confirmed. Ksh100.00 paid to Naivas. on 27/11/26 at 1:02 PM.", RECEIVED).understood(),
                "M-PESA receipt");
        expect(false, PARSER.read("CONFIRMED. JPY 500.00, Auth for card 5123..4421 at SHOP on 2026-08-14 10:21:07 "
                + "Ref:604812345679.", RECEIVED).understood(), "currency without a rate");
        expect(false, PARSER.read(null, RECEIVED).understood(), "null");
        expect(false, PARSER.read("", RECEIVED).understood(), "empty");

        String longBody = "Confirmed. Payment of KES. 40.00 to " + "A ".repeat(2000) + "x";
        long started = System.nanoTime();
        PARSER.read(longBody, RECEIVED);
        PARSER.read("Dear " + "B".repeat(4000), RECEIVED);
        PARSER.read("CONFIRMED. USD 1" + " 000".repeat(1000), RECEIVED);
        long millis = (System.nanoTime() - started) / 1_000_000;
        if (millis > 200) throw new AssertionError("long bodies took " + millis + "ms");
    }

    private static Fact one(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(1, reading.facts().size(), "one fact: " + body);
        Fact fact = reading.facts().get(0);
        expect("Equity", fact.source(), "source");
        return fact;
    }

    private static void check(Fact fact, Fact.Role role, String reference, String kind, String category, long cents,
                              long fee, String counterparty, long time, String account, String original, boolean estimated,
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
        expect(estimated, fact.estimated(), "estimated" + where);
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
