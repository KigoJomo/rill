package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/** I&M Bank and PesaLink alerts. Every message here is synthetic: same wording, invented people and numbers. */
public final class ImParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final ImParser IM = new ImParser();
    private static final PesalinkParser PESALINK = new PesalinkParser();
    private static final long RECEIVED = at(2026, 11, 26, 9, 0, 0);

    public static void main(String[] args) {
        // The original case: bank to M-PESA, keyed by the M-PESA reference.
        Fact f = one("Bank to M-PESA transfer of KES 300.00 to 0712000111 - JANE WANJIRU DOE successfully processed. "
                + "Transaction Ref ID: 5971ABCD1234. M-PESA Ref ID: UKNAB1CDEF.");
        move(f, "UKNAB1CDEF", "transfer", Categories.UNCATEGORIZED, 30_000, 0, "JANE WANJIRU DOE", RECEIVED);
        noExtras(f);

        // Mixed-case name, 2547 number, no trailing full stop.
        f = one("Bank to M-PESA transfer of KES 1,140.00 to 254711000222 - Peter Otieno Ouma successfully processed. "
                + "Transaction Ref ID: 5527WXYZ4721. M-PESA Ref ID: UJ2AB3CD45");
        move(f, "UJ2AB3CD45", "transfer", Categories.UNCATEGORIZED, 114_000, 0, "Peter Otieno Ouma", RECEIVED);

        // A placeholder M-PESA reference gets a stable synthetic one.
        f = one("Bank to M-PESA transfer of KES 50.00 to 0712000111 - JANE WANJIRU DOE successfully processed. "
                + "Transaction Ref ID: 5000AAAA0000. M-PESA Ref ID: UEJ0000000.");
        expect("placeholder ref", Fact.synthetic("I&M", RECEIVED, 5_000, "JANE WANJIRU DOE"), f.reference());

        // I&M telling the receiving phone: echo of the same money, landed in the owner's own M-PESA.
        f = one("You have received KES 300.00 from JANE WANJIRU DOE. Transaction Ref ID: 5971ABCD1234. "
                + "Mpesa Ref ID: UKNAB1CDEF. Bank to Mpesa Ni Sare Kabisa with I&M Bank. Visit https://example.com/x?a=b&c=d for more info.");
        echo(f, Fact.Echo.OWN, "UKNAB1CDEF", 30_000, "JANE WANJIRU DOE", RECEIVED);

        f = one("You have received KES 2,500.00 from JOHN DOE/ MARY DOE SMITH. Transaction Ref ID: 4590QWER7444. "
                + "Mpesa Ref ID: UFGAB12CD3. Bank to Mpesa Ni Sare Kabisa with I&M Bank.");
        echo(f, Fact.Echo.OWN, "UFGAB12CD3", 250_000, "JOHN DOE/ MARY DOE SMITH", RECEIVED);

        // M-PESA PayBill, till and blank-target payments from the account.
        f = one("M-PESA transfer of KES 7,000.00 to A/C 123456 via Paybill 880100 on 05/11/2026 20:04 successfully processed. "
                + "Transaction Ref ID: 695900012715. M-PESA Ref ID: UK5AB8C6D8.");
        move(f, "UK5AB8C6D8", "expense", Categories.UNCATEGORIZED, 700_000, 0, "Paybill 880100 · 123456", at(2026, 11, 5, 20, 4, 0));

        f = one("M-PESA transfer of KES 15,000.00 to A/C 987654 via Paybill 880100  on 30/09/2026 19:29 successfully processed. "
                + "Transaction Ref ID: 058200073816. M-PESA Ref ID: UIUAB6CDFP");
        move(f, "UIUAB6CDFP", "expense", Categories.UNCATEGORIZED, 1_500_000, 0, "Paybill 880100 · 987654", at(2026, 9, 30, 19, 29, 0));

        f = one("M-PESA transfer of KES 100.00 to 1234567 on 05/11/2026 08:18 successfully processed. "
                + "Transaction Ref ID: 228900006338. M-PESA Ref ID: UK5AB8T1L0.");
        move(f, "UK5AB8T1L0", "expense", Categories.UNCATEGORIZED, 10_000, 0, "Till 1234567", at(2026, 11, 5, 8, 18, 0));

        f = one("M-PESA transfer of KES 2,000.00 to  successfully processed. Transaction Ref ID: 353700073539. M-PESA Ref ID: UJ7AB79TNH");
        move(f, "UJ7AB79TNH", "transfer", Categories.UNCATEGORIZED, 200_000, 0, null, RECEIVED);

        // Account to the owner's own prepaid card, then the card's side of the same load.
        f = one("Prepaid Card payment of KES 10,000.00 to A/c 12345678 on 01/12/2026 10:00 processed successfully. "
                + "Transaction Ref ID: 650400019207.");
        move(f, "650400019207", "transfer", Categories.OTHER, 1_000_000, 0, "Prepaid card", at(2026, 12, 1, 10, 0, 0));
        noExtras(f);

        long loaded = at(2026, 12, 1, 10, 0, 42);
        f = one("Dear JANE, an amount of KES 10,000.00 has been credited to your prepaid card number 4111********1234 on "
                + "2026-12-01 10:00:42. Your available balance is KES 10,061.65. Thank you for choosing I&M Bank.");
        echo(f, Fact.Echo.OWN, Fact.synthetic("I&M", loaded, 1_000_000, null), 1_000_000, null, loaded);
        expect("load account", "Prepaid card ··1234", f.account());
        expect("load balance", 1_006_165L, f.balance());
        expect("load holder (first name only)", null, f.holder());

        // Prepaid card purchases: foreign (estimated) and KES.
        long bought = at(2026, 12, 1, 10, 8, 54);
        f = one("Dear JANE, you have made a purchase of USD 23.20 on your prepaid card number 4111********1234 at "
                + "OPENAI *CHATGPT SUBSCR on 2026-12-01 10:08:54. Your available balance is KES 3,715.87. "
                + "If you did not effect the transaction, urgently contact us on 0700000000 or Toll Free 0800000000.");
        long usd = Fx.toKes("USD", new BigDecimal("23.20"));
        move(f, Fact.synthetic("I&M", bought, 2_320, "OpenAI ChatGPT"), "expense", "Subscriptions", usd, 0, "OpenAI ChatGPT", bought);
        expect("prepaid account", "Prepaid card ··1234", f.account());
        expect("prepaid original", "USD 23.20", f.original());
        expect("prepaid estimated", true, f.estimated());
        expect("prepaid balance", 371_587L, f.balance());

        f = one("Dear JANE, you have made a purchase of USD 23.20 on your prepaid card number 4111********1234 at "
                + "ANTHROPIC* CLAUDE SUB on 2026-11-01 00:32:16. Your available balance is KES 533.65. If you did not effect the transaction, urgently contact us.");
        expect("claude merchant", "Anthropic Claude", f.counterparty());
        expect("claude time", at(2026, 11, 1, 0, 32, 16), f.time());

        long glovo = at(2026, 10, 18, 22, 43, 6);
        f = one("Dear JANE WANJIRU DOE, you have made a purchase of KES 384.75 on your prepaid card number 4111********1234 at "
                + "KFC GARDEN CITY on 2026-10-18 22:43:06. Your available balance is KES 115.25. If you did not effect the transaction, urgently contact us.");
        move(f, Fact.synthetic("I&M", glovo, 38_475, "KFC Garden City"), "expense", "Dining", 38_475, 0, "KFC Garden City", glovo);
        expect("kes original", null, f.original());
        expect("kes estimated", false, f.estimated());
        expect("kes balance", 11_525L, f.balance());
        expect("full-name holder", "JANE WANJIRU DOE", f.holder());

        // Debit card purchases: "ofUSD" with no space, no balance.
        long vercel = at(2026, 12, 1, 10, 7, 26);
        f = one("Dear JANE, You made a purchase ofUSD 20.00 on 2026-12-01 10:07:26 at VERCEL INC. using I&M 5222********9876. "
                + "If you did not effect the transaction, urgently contact us on 0700000000 or Toll Free 0800000000.");
        move(f, Fact.synthetic("I&M", vercel, 2_000, "Vercel"), "expense", "Subscriptions",
                Fx.toKes("USD", new BigDecimal("20.00")), 0, "Vercel", vercel);
        expect("debit account", "Debit card ··9876", f.account());
        expect("debit original", "USD 20.00", f.original());
        expect("debit estimated", true, f.estimated());
        expect("debit balance", -1L, f.balance());

        f = one("Dear JANE, You made a purchase ofKES 1,155.00 on 2026-11-04 21:53:24 at CLEANSHELF SUPERMARKET using I&M 5222********9876. "
                + "If you did not effect the transaction, urgently contact us.");
        move(f, Fact.synthetic("I&M", at(2026, 11, 4, 21, 53, 24), 115_500, "Cleanshelf Supermarket"), "expense", "Groceries",
                115_500, 0, "Cleanshelf Supermarket", at(2026, 11, 4, 21, 53, 24));
        expect("debit kes account", "Debit card ··9876", f.account());
        expect("debit kes original", null, f.original());
        expect("debit kes estimated", false, f.estimated());

        // A card reversal: money back on the card.
        long reversed = at(2026, 10, 18, 22, 42, 28);
        f = one("Dear Customer,your transaction of KES 1.00 on your card number 4111********1234 on 2026-10-18 22:42:28 has been reversed. "
                + "For enquiry, contact us on 0700000000 or Toll Free 0800000000.");
        move(f, Fact.synthetic("I&M", reversed, 100, "reversal"), "reversal", Categories.UNCATEGORIZED, 100, 0, null, reversed);
        expect("reversal account", "Prepaid card ··1234", f.account());

        // PesaLink into the account, and out of it to another bank.
        f = one("Dear Customer,You have received KES 30000 via PesaLink into Acc 00399999999999 Tran Ref 006000000000000000000000000001. "
                + "For enquiry,call 020 0000000. IM Bank.");
        move(f, "006000000000000000000000000001", "income", Categories.UNCATEGORIZED, 3_000_000, 0, "PesaLink", RECEIVED);
        noExtras(f);

        f = one("Pesalink transfer of KES 900.00 to JANE WANJIRU DOE at EQUITY BANK A/c 0110000004321 on 04/11/2026 19:23 "
                + "processed successfully. Transaction Ref ID: 743100054291.");
        move(f, "743100054291", "transfer", Categories.UNCATEGORIZED, 90_000, 0, "JANE WANJIRU DOE (Equity ··4321)", at(2026, 11, 4, 19, 23, 0));

        // Airtel Money: keyed by Airtel's own reference.
        f = one("Bank to Airtel Money Transfer of KES 300.00 to 254733000444 successfully processed. "
                + "Transaction Ref ID: 906700034281. Airtel Money Ref ID: V3RABCD3W16.");
        move(f, "V3RABCD3W16", "transfer", Categories.UNCATEGORIZED, 30_000, 0, "Airtel Money 254733000444", RECEIVED);

        // Cash deposit at a machine, naming the holder.
        f = one("Dear Customer, your cash deposit transaction of KES 25,000.00 by 003*******9999 to AC/NO JANE WANJIRU DOE "
                + "(06-10-2026 at 18:00:25) on SRT100000038 was successful. CDM Ref . Thank you. For Enquiry, contact us. I&amp;M Bank Ltd.On Your Side.");
        move(f, "SRT100000038", "cash", Categories.UNCATEGORIZED, 2_500_000, 0, "Cash deposit", at(2026, 10, 6, 18, 0, 25));
        expect("deposit holder", "JANE WANJIRU DOE", f.holder());

        // A loan: the fee is fee + credit life + excise duty.
        f = one("Your loan of KES 5,000.00 is successfully processed. Fee KES 625.00. Credit life KES 10.00. Excise duty KES 125.00. Due date 2026-12-08.");
        move(f, Fact.synthetic("I&M", RECEIVED, 500_000, "I&M loan"), "loan", "Loans", 500_000, 76_000, "I&M loan", RECEIVED);

        // A merchant banked with I&M, paid from M-PESA: echo naming the real payee.
        f = one("KES 80.00 paid to JOHN KAMAU DOE (Acc 123456) on 22/08/25 at 02:51 PM Ref: THM1AB2CD5. Enquiries, call 0700000000.");
        echo(f, Fact.Echo.PAID, "THM1AB2CD5", 8_000, "JOHN KAMAU DOE", at(2025, 8, 22, 14, 51, 0));
        f = one("KES 10.00 paid to JOHN KAMAU DOE, ACME ELECTRONICS (Acc 77777) on 25/04/25 at 09:13 AM Ref: TDP1234AB9. Enquiries, call 0700000000.");
        echo(f, Fact.Echo.PAID, "TDP1234AB9", 1_000, "JOHN KAMAU DOE, ACME ELECTRONICS", at(2025, 4, 25, 9, 13, 0));

        // Understood, no money: declines, OTPs, registration and card notices, loan reminders, notices, promotions.
        info(IM, "Dear Customer, your transaction of KES 538.00 on your prepaid card number 4111********1234 on 2026-11-27 19:45:10 was declined.  "
                + "with the reason Not sufficient funds. Kindly contact us on 0700000000 for assistance.");
        info(IM, "Dear Customer, your transaction of USD 23.20 on your prepaid card number 4111********1234 on 2026-12-01 01:34:51 was declined.  "
                + "with the reason Not sufficient funds.");
        info(IM, "123456 is your secure OTP for I&M Bank. Valid for the next 3 mins only. Please do not share this OTP with anyone. ");
        info(IM, "654321 is your secure OTP valid for 3 mins only. DON'T share OTP with anyone. ");
        info(IM, "I&M Bank never asks for OTP. Your OTP: 111222 is valid for 3 minutes to log in at imbank.com.");
        info(IM, "Dear Customer, your Verification code is 12345678. Valid for the next 3 minutes only. Please do not share this Verification code with anyone.");
        info(IM, "User Created Successfully.Your signon pin is 123456.");
        info(IM, "USSD Services are activated, Please change your pin and login");
        info(IM, "Dear JANE, You have successfully registered for the I&M loan service. To Apply, please log into OTG.");
        info(IM, "Dear JANE,\nYour PayGo Account is now active! Account Name: JANE WANJIRU DOE\nAccount No.: 00399999999999\n"
                + "To fund your account, use M-PESA Paybill 542542.\nNeed help? Call 0700000000.");
        info(IM, "Dear Jane Wanjiru Doe. Your PAYGO-LCY account 00399999999999 is now open. Please fund the account via M-PESA Paybill 542542 "
                + "or dial *334# on Airtel & stand a chance to win upto Kes 1Million.");
        info(IM, "Dear JANE,\nYour I&M OTG mobile banking registration is complete. Need help? Call 0700000000");
        info(IM, "Dear customer, a new device has been registered on your OTG Retail Profile.");
        info(IM, "You've  successfully set up PIN Verification for login & transaction authorization on I&M Bank OTG Mobile Banking. STOP12345");
        info(IM, "Dear Customer, your debit card will be ready within 3 days. Enquiries, call 0700 000 000.");
        info(IM, "Dear JANE, Visa Classic prepaid card number 4111********1234 has been issued. Please use the generated One Time Password to set your PIN.");
        info(IM, "Dear Customer, Activate your card 4111********1234 easily using EPIN 1234 at the ATM.");
        info(IM, "Dear Customer, your Debit Card number 5222********9876 has been activated. For enquiry, contact us.");
        info(IM, "Dear JANE, your prepaid card number. 4111********1234 has been activated. Your current balance is KES 0.00. Thank you for choosing I&M Bank.");
        info(IM, "Dear JANE, your complaint/query has been registered as SR100000. Expected resolution date is 28-OCT-26.");
        info(IM, "Dear JANE, your complaint/query SR100000 has been resolved. For any clarification, call us.");
        info(IM, "Dear Customer, to improve your banking experience, we will undertake system maintenance on Sunday, 18 October 2026, from 1:00 AM to 5:00 AM.");
        info(IM, "Dear Customer, Happy Mazingira Day. Please note that all our branches will be closed tomorrow 10 October 2026.");
        info(IM, "Dear Customer, BE ALERT! Fraudsters may impersonate bank staff. #KaaChonjo");
        info(IM, "Dear Customer, as previously communicated, effective 27th Nov 2026, transaction charges for KPLC Prepaid & Postpaid, eCitizen "
                + "and Nairobi Water payments will be revised to KES 30 plus excise duty across all I&M Bank payment channels.");
        info(IM, "Dear Jane, Please pay your outstanding loan balance of KES 5,000.00 on or before 19-Nov-2026 and receive a 10% refund on your facility fee.");
        info(IM, "Dear customer, incoming SWIFT payments have now resumed fully. We apologize for the inconvenience caused.");
        // IMBANK-News promotions.
        info(IM, "Black Friday is here! Shop Carrefour online with your I&M Bank Mastercard and save up to KES 3,750. T&Cs apply. STOP30706");
        info(IM, "Month-end feeling tight? Your I&M Bank Short Term Loan limit of KES 5000 is ready. Apply on the I&M Bank OTG App today. STOP30706");
        info(IM, "Dear Customer, thank you for calling I&M Call Centre. How was your experience? Click https://example.com STOP*456*9*5# STOP30706");

        // Not I&M's, or not recognised: surfaced rather than guessed.
        unknown(IM, "Dear Customer, your account has been debited KES 1,000.00 for something new.");
        unknown(IM, "ABC1DEF234 Confirmed. Ksh100.00 paid to Naivas. on 27/11/26 at 1:02 PM.");
        unknown(IM, null);
        // Long hostile input stays fast.
        String hostile = "Bank to M-PESA transfer of KES 1 to " + "a ".repeat(2000) + "KES 5";
        long started = System.nanoTime();
        unknown(IM, hostile);
        unknown(IM, "Dear Customer, your transaction of KES 1.00 on your card number " + "1".repeat(4000));
        if ((System.nanoTime() - started) / 1_000_000 > 50) throw new AssertionError("slow on long input");

        // PesaLink's own notices: info in v1.
        info(PESALINK, "KES 30,000 sent to JANE WANJIRU DOE A/C ****9999. TUMA DIRECT na Pesalink. Ambia HR atume salo Direct from bank, 24/7, "
                + "NO CUT-OFF. Download receipt here: https://example.com/r1=abc");
        info(PESALINK, "KES 30,000 received from JANE WANJIRU DOE into A/C ****9999. TUMA DIRECT na Pesalink. Download receipt here: https://example.com/r1=abc");
        unknown(PESALINK, "KES 30,000 reversed to your account.");

        System.out.println("ImParserTest passed");
    }

    private static Fact one(String body) {
        Reading reading = IM.read(body, RECEIVED);
        if (!reading.understood()) throw new AssertionError("not understood: " + body);
        if (reading.facts().size() != 1) throw new AssertionError("facts " + reading.facts().size() + ": " + body);
        Fact fact = reading.facts().get(0);
        expect("source", "I&M", fact.source());
        return fact;
    }

    private static void move(Fact f, String reference, String kind, String category, long cents, long fee, String counterparty, long time) {
        expect("role", Fact.Role.MOVE, f.role());
        expect("reference", reference, f.reference());
        expect("kind", kind, f.kind());
        expect("category", category, f.category());
        expect("cents", cents, f.cents());
        expect("fee", fee, f.feeCents());
        expect("counterparty", counterparty, f.counterparty());
        expect("time", time, f.time());
        expect("echo", null, f.echo());
    }

    private static void echo(Fact f, Fact.Echo echo, String reference, long cents, String counterparty, long time) {
        expect("role", Fact.Role.ECHO, f.role());
        expect("echo", echo, f.echo());
        expect("reference", reference, f.reference());
        expect("cents", cents, f.cents());
        expect("counterparty", counterparty, f.counterparty());
        expect("time", time, f.time());
    }

    private static void noExtras(Fact f) {
        expect("account", null, f.account());
        expect("original", null, f.original());
        expect("estimated", false, f.estimated());
        expect("balance", -1L, f.balance());
        expect("holder", null, f.holder());
    }

    private static void info(SmsParser parser, String body) {
        Reading reading = parser.read(body, RECEIVED);
        if (!reading.understood() || !reading.facts().isEmpty()) throw new AssertionError("expected info: " + body);
    }

    private static void unknown(SmsParser parser, String body) {
        Reading reading = parser.read(body, RECEIVED);
        if (reading.understood()) throw new AssertionError("expected unknown: " + body);
    }

    private static void expect(String what, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(what + ": expected " + expected + " but was " + actual);
    }

    private static long at(int y, int mo, int d, int h, int mi, int s) {
        return LocalDateTime.of(y, mo, d, h, mi, s).atZone(NAIROBI).toInstant().toEpochMilli();
    }
}
