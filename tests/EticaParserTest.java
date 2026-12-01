package ke.kigo.rill;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Etica alerts. Every message here is synthetic: same wording and layout, invented details. */
public final class EticaParserTest {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final EticaParser PARSER = new EticaParser();
    private static final long RECEIVED = LocalDateTime.of(2026, 11, 26, 9, 0).atZone(NAIROBI).toInstant().toEpochMilli();

    public static void main(String[] args) {
        payments();
        info();
        unknown();
        System.out.println("EticaParserTest passed");
    }

    private static void payments() {
        // The payment message echoes M-PESA's "received from ETICA" receipt: the money came from the owner's own fund.
        Fact mmf = one("Dear esteemed client, \nYour payment of KES 1,400.00 to 0712345678 - JANE WANJIRU DOE  from account 123456MA "
                + "(EMMF - KES) has been processed successfully. Transaction ref: UAB1CD2EF3");
        check(mmf, "UAB1CD2EF3", 140_000, "JANE WANJIRU DOE");

        Fact fixed = one("Dear esteemed client, \nYour payment of KES 250.0 to 0712345678 - JANE DOE  from account 654321F "
                + "(EFIF - KES) has been processed successfully. Transaction ref: UGHIJKLMNO");
        check(fixed, "UGHIJKLMNO", 25_000, "JANE DOE");

        // The note before it carries no reference: the payment message above links the money.
        info("Dear esteemed client, \nKindly note that we have processed a withdrawal of KES 1400.0 to Mpesa - 0712345678. \n"
                + "Please await Mpesa notification.");
    }

    private static void info() {
        String[] notices = {
            "<#> Please use 123456 as your login code (token). Token expires in 5 minutes.\n AbCdEfGh123",
            "<#> Please use 123456 as your two factor setup code (token). Token expires in 5 minutes.",
            "<#> Please use 123456 as your create secret pin code (token). Token expires in 5 minutes.",
            "Please use 123456 to verify your phone number in Etica",
            "A new device has logged into your Etica account from KE. If this was not you, please change your password and reach "
                    + "out to us immediately to secure your account.You can contact us on +254 700 000 000 in case of any queries.",
            "Your Etica password has been changed successfully. If this was not you, please reach out to us on +254 700 000 000 "
                    + "to protect your account.",
            "You entered an incorrect PIN. 2 attempts remaining. If this is not you, contact support to secure your account",
            "Dear esteemed client, \nKindly note that you can invest to your EMMF - KES account by making a bank deposit/transfer to \n"
                    + "Bank: Example Bank (Kenya) Limited \nA/C Name: Example Collection Account \nA/C Number: 0123456789 \n"
                    + "Narration: 123456M \nSwift code: EXAMKENA \nCurrency: KES",
        };
        for (String body : notices) info(body);
    }

    private static void unknown() {
        expect(false, PARSER.read("Dear esteemed client, your investment of KES 5,000.00 has been received.", RECEIVED).understood(),
                "new money message");
        expect(false, PARSER.read("Hello", RECEIVED).understood(), "chat");
        expect(false, PARSER.read(null, RECEIVED).understood(), "null body");
    }

    private static Fact one(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(1, reading.facts().size(), "one fact: " + body);
        return reading.facts().get(0);
    }

    private static void check(Fact fact, String reference, long cents, String holder) {
        expect(Fact.Role.ECHO, fact.role(), "role");
        expect(Fact.Echo.OWN, fact.echo(), "echo");
        expect("Etica", fact.source(), "source");
        expect(reference, fact.reference(), "reference");
        expect(cents, fact.cents(), "cents");
        expect(RECEIVED, fact.time(), "time");
        expect(null, fact.counterparty(), "counterparty");
        expect(holder, fact.holder(), "holder");
    }

    private static void info(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood(), "understood: " + body);
        expect(0, reading.facts().size(), "no facts: " + body);
    }

    private static void expect(Object expected, Object actual, String description) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(description + " expected " + expected + " but got " + actual);
        }
    }
}
