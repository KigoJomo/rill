package ke.kigo.rill;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** SBM Bank alerts. Every message here is synthetic: same wording and layout, invented details. */
public final class SbmParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final SbmParser PARSER = new SbmParser();
    private static final long RECEIVED = at(2026, 11, 26, 9, 0, 0);

    public static void main(String[] args) {
        withdrawals();
        receiverNote();
        cardPurchases();
        pesalinkAndDeposits();
        info();
        unknown();
        System.out.println("SbmParserTest passed");
    }

    private static void withdrawals() {
        // The original case: a withdrawal to M-PESA, keyed by the M-PESA reference.
        Fact own = one("Dear Customer, Your MPESA withdrawal of KES  70 to ********0123-JANE WANJIRU DOE was successful "
                + "at 27.11.2026 07:32:47. MPESA ref UQWER5T6YU. For queries contact us on 0700000000");
        check(own, Fact.Role.MOVE, "UQWER5T6YU", "transfer", "Uncategorized", 7_000, 0, "Jane Wanjiru Doe",
                at(2026, 11, 27, 7, 32, 47), null, null, null, null);

        Fact other = one("Dear Customer, Your MPESA withdrawal of KES  2500 to ********0456-Peter  Otieno  Achieng was successful "
                + "at 03.05.2026 19:51:49. MPESA ref UZXC4V5B6N. For queries contact us on 0700000000");
        check(other, Fact.Role.MOVE, "UZXC4V5B6N", "transfer", "Uncategorized", 250_000, 0, "Peter Otieno Achieng",
                at(2026, 5, 3, 19, 51, 49), null, null, null, null);

        // A broken template: no time and a placeholder reference. Received time, and a reference of its own.
        String broken = "Dear Customer, Your MPESA withdrawal of KES  1500 to ********0123-JANE DOE was successful at {TransTime}. "
                + "MPESA ref UEJ0000000. For queries contact us on 0700000000";
        // A broken template arrives with an "is failed" message and no M-PESA receipt: a failed attempt.
        info(broken);
        info(broken.replace("UEJ0000000", "UE40000000"));

        info("Dear Customer, Your MPESA withdrawal of KES  1500 to ********0123-JANE DOE is failed. MPESA ref UEJ0000000. "
                + "For queries contact us on 0700000000");
    }

    private static void receiverNote() {
        Fact note = one("Dear JANE WANJIRU DOE, JANE DOE has sent you KES. 70 to your MPESA. Ref number UQWER5T6YU. Queries 0700000000.");
        check(note, Fact.Role.ECHO, "UQWER5T6YU", null, null, 7_000, 0, "Jane Doe", RECEIVED, null, null,
                "JANE WANJIRU DOE", Fact.Echo.OWN);
    }

    private static void cardPurchases() {
        String body = "Dear JANE, POS purchase of KES 5,334.00 has been made on your card 512345******9876 at MINISO LIFESTYLE KENYA "
                + "on 2026-09-03 14:41:30.  For queries, call 0700000000.";
        Fact miniso = one(body);
        long time = at(2026, 9, 3, 14, 41, 30);
        check(miniso, Fact.Role.MOVE, Fact.synthetic("SBM", time, 533_400, "Miniso Lifestyle Kenya"), "expense", "Uncategorized",
                533_400, 0, "Miniso Lifestyle Kenya", time, "Card ··9876", null, "JANE", null);
        expect(miniso.reference(), PARSER.read(body, RECEIVED + 86_400_000).facts().get(0).reference(), "stable reference");

        Fact grocer = one("Dear JANE, POS purchase of KES 812.50 has been made on your card 512345******9876 at CLEANSHELF SUPERMARKET "
                + "on 2026-10-11 18:05:02.  For queries, call 0700000000.");
        expect("Groceries", grocer.category(), "grocer category");
        expect("Cleanshelf Supermarket", grocer.counterparty(), "grocer name");
    }

    private static void pesalinkAndDeposits() {
        Fact pesalink = one("Pesalink Send To Account of KES 30000 has been processed to JANE WANJIRU DOE Acc.***4321 I M Bank. "
                + "Ref ID 042PEST900000017. Queries 0700000000.");
        check(pesalink, Fact.Role.MOVE, "042PEST900000017", "transfer", "Uncategorized", 3_000_000, 0,
                "Jane Wanjiru Doe (I&M ··4321)", RECEIVED, null, null, null, null);

        Fact deposit = one("Your M-Pesa payment of KES 50.00 to 0612345678001 was successful on 29/06/26 01:43 PM. "
                + "M-Pesa Ref: UPLM8K7J6H. SBM Bank. For queries contact us on 0700000000");
        check(deposit, Fact.Role.MOVE, "UPLM8K7J6H", "transfer", "Other", 5_000, 0, "M-PESA", at(2026, 6, 29, 13, 43, 0),
                null, null, null, null);
    }

    private static void info() {
        String[] notices = {
            "Your Transaction OTP is 123456. Valid for 3 mins.09:25:33.12abcde3/kb",
            "Dear Customer, your internet Banking OTP is 654321. Valid for 3 mins. Please DO NOT share your Mfukoni OTP or PIN. "
                    + "For queries contact us 0700000000",
            "Dear Customer, OTP is 111222 to activate your Mfukoni App. OTP expires in 3 minutes from 2026-04-24 13:59:19. "
                    + "Please DO NOT share your Mfukoni OTP or PIN. For queries contact us 0700000000",
            "Dear JANE DOE, Your Mfukoni mobile username 254700000000 and pin is 1234. Download app https://example.com/x. "
                    + "PIN expires in 48hrs. 0700000000",
            "Dear JANE DOE,Online Banking access successfully enabled. Username janedoe and  password 12345678 expires in 48hrs. "
                    + "https://example.com/ib/",
            "Password changed successfully at 01-05-2026 03:02:36",
            "Beneficiary JANE WANJIRU DOE has been added successfully. Queries 0700000000",
            "Dear JANE, your New Gold Debit Card has been processed successfully. Contact 0700000000 for any inquiry.",
            "Dear JANE, your PIN change on Card 512345******9876 was successful. If you did not initiate the PIN change, please "
                    + "initiate a card block on Mfukoni or contact us on 0700000000.",
            "Dear JANE, your Gold Debit Card was successfully activated and your PIN set on 2026-06-29. Always keep your PIN secure. "
                    + "Contact 0700000000 for any inquiry.",
            "Dear JANE DOE, Your new card activation is successful. The pin you submitted while activating is your card pin. "
                    + "Please keep it safe and ensure to remember it.",
            "Dear Customer, the transaction ABCD was declined 2026-09-03 20:13:34 for the card 9876 due to Network error.",
            "Welcome to SBM Family! Enjoy convenient banking by depositing via Mpesa Paybill #123456 to your new account number "
                    + "0612345678001.For queries contact us on 0700000000. Thank you for choosing to bank with SBM",
            "Dear Customer, we will be conducting a scheduled system maintenance tonight, Saturday 10-OCT-26 from 12:00 AM to 6:00 AM. "
                    + "During this period, you may experience intermittent service disruptions on our digital channels. "
                    + "We regret the inconvenience caused. Queries, Call or WhatsApp 0700000000",
            "Dear Customer, our scheduled system maintenance has been successfully completed and all services have been restored. "
                    + "Thank you for your patience. Queries, call/WhatsApp 0700000000.",
            "Dear Customer, we are currently experiencing a system downtime affecting Mfukoni, Internet Banking and Debit Cards "
                    + "services. Kindly bear with us as we work on restoration. Queries, Call/WhatsApp 0700000000",
            "Dear Customer, Mfukoni, Internet Banking and Debit Card services have been restored. Thank you for your patience.",
            "Dear Customer, reaching us is now easier than ever. Contact SBM Bank via Call or WhatsApp on 0700000000.",
            "Dear Customer, your security matters. SBM Bank does NOT make unsolicited calls from unknown numbers or send suspicious "
                    + "links. Always verify with us via our official contacts: 0700000000 #KaaChonjo",
            "Happy Customer Service Week! Thank you for being at the heart of everything we do. 0700000000",
            "Happy Mazingira Day! SBM Bank branches will be closed on 10-Oct-2026. Alternate channels and Contact Centre will be "
                    + "available. 0700000000",
            "Dear Customer, our branches will be closed tomorrow 20th Oct 2026 in observance of Mashujaa Day. Alternate channels "
                    + "remain available. For queries, call or WhatsApp 0700000000",
            "This Mashujaa Day, we honour Kenya's heroes. Happy Mashujaa Day from SBM Bank. Queries, 0700000000",
            "Dear Customer, our WhatsApp line 0700000000 is temporarily unavailable. Kindly reach us on the alternative WhatsApp "
                    + "line 0711111111 as we work on restoration.",
            "SBM cares about your security. This Fraud Awareness Week, beware of fraudsters impersonating bank staff. Never share "
                    + "your PIN or OTP. Verify requests on 0700000000. Stay vigilant.",
            // SBM_INFO promotions.
            "Enjoy 20% EXTRA airtime when you buy via Mfukoni App or Internet Banking. T&Cs apply. 0700000000 STOP*456*9*5#",
            "Get up to USD 150 off flights when you pay with your eligible SBM Mastercard. Use CODE26. T&Cs apply. STOP*456*9*5#",
            "Pay school fees with Pesalink and save on transaction costs. Tuma for free today! 0700000000 STOP*456*9*5#",
        };
        for (String body : notices) info(body);
    }

    private static void unknown() {
        unknownMessage("Dear Customer, KES 1,000.00 has been credited to your account 0612345678001. Queries 0700000000");
        unknownMessage("Hi, are we still meeting at 5? KES 300 is fine.");
        unknownMessage("");
        expect(false, PARSER.read(null, RECEIVED).understood(), "null body");
        expect(false, PARSER.read("Your MPESA withdrawal of KES 1 to 07-A was successful at 31.02.2026 10:00:00. MPESA ref UAB1CD2EF3",
                RECEIVED).understood(), "impossible date");
        String huge = "Dear Customer, Your MPESA withdrawal of KES ".repeat(90);
        long started = System.nanoTime();
        PARSER.read(huge, RECEIVED);
        expect(true, System.nanoTime() - started < 50_000_000L, "linear on a long body");
    }

    private static Fact one(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(1, reading.facts().size(), "one fact: " + body);
        Fact fact = reading.facts().get(0);
        expect("SBM", fact.source(), "source");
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
                              long fee, String counterparty, long time, String account, String original, String holder,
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
        expect(holder, fact.holder(), "holder" + where);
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
