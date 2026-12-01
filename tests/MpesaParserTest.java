package ke.kigo.rill;

import java.time.Instant;
import java.util.List;

/** Synthetic messages in the wording and layout of every M-PESA family template (names, numbers and references invented). */
public final class MpesaParserTest {
    private static final MpesaParser PARSER = new MpesaParser();
    private static final long RECEIVED = Instant.parse("2026-11-30T09:00:00Z").toEpochMilli();

    public static void main(String[] args) {
        receipts();
        ownAccounts();
        investments();
        fuliza();
        loans();
        reversals();
        cash();
        notices();
        ziidi();
        unknown();
        robustness();
        System.out.println("MpesaParserTest passed");
    }

    private static void receipts() {
        Fact paid = move("QAB1CD2EF3 Confirmed. Ksh1,205.50 paid to NAIVAS SUPERMARKET KAREN. on 27/11/26 at 1:02 PM.New M-PESA balance "
                + "is Ksh9,820.00. Transaction cost, Ksh7.00. Amount you can transact within the day is 498,794.50. "
                + "See all your balances now https://example.com/x");
        expect(Fact.Role.MOVE, paid.role());
        expect("M-PESA", paid.source());
        expect("QAB1CD2EF3", paid.reference());
        expect("expense", paid.kind());
        expect("Groceries", paid.category());
        expect("NAIVAS SUPERMARKET KAREN", paid.counterparty());
        expect(120_550L, paid.cents());
        expect(700L, paid.feeCents());
        expect(982_000L, paid.balance());
        expect(at("2026-11-27T13:02"), paid.time());

        Fact person = move("QAB1CD2EF4 Confirmed. Ksh170.00 sent to JANE  WANJIRU DOE 0712000111 on 30/11/26 at 1:42 PM. "
                + "New M-PESA balance is Ksh0.00. Transaction cost, Ksh7.00.  Amount you can transact within the day is 499,710.00.");
        expect("transfer", person.kind());
        expect("Uncategorized", person.category());
        expect("JANE WANJIRU DOE", person.counterparty());
        expect(17_000L, person.cents());
        expect(700L, person.feeCents());
        expect(true, ReceiptParser.isAmbiguousTransfer(person.entry()));

        Fact bill = move("QAB1CD2EF5 Confirmed. Ksh2,000.00 sent to KPLC PREPAID for account 37100000001 on 30/11/26 at 8:08 PM "
                + "New M-PESA balance is Ksh0.00. Transaction cost, Ksh20.00.Amount you can transact within the day is 497,110.00.");
        expect("expense", bill.kind());
        expect("KPLC PREPAID · 37100000001", bill.counterparty());
        expect("Bills", bill.category());
        expect(2_000L, bill.feeCents());

        Fact bundles = move("QAB1CD2EF6 Confirmed. Ksh20.00 sent to SAFARICOM DATA BUNDLES for account SAFARICOM DATA BUNDLES "
                + "on 1/12/26 at 7:00 AM. New M-PESA balance is Ksh80.00. Transaction cost, Ksh0.00.");
        expect("expense", bundles.kind());
        expect("Airtime", bundles.category());

        Fact received = move("QAB1CD2EF7 Confirmed.You have received Ksh2,000.00 from Equity Bulk Account 300600 on 30/11/26 at 4:27 PM "
                + "New M-PESA balance is Ksh2,428.83.  See all your balances now https://example.com/x.");
        expect("income", received.kind());
        expect("Equity Bulk Account", received.counterparty());
        expect(242_883L, received.balance());

        // An all-letter reference is still a reference.
        Fact letters = move("QWERTYUIOP Confirmed. Ksh30.00 sent to JOHN  KAMAU DOE 0700111222 on 18/11/25 at 2:35 PM. "
                + "New M-PESA balance is Ksh18.04. Transaction cost, Ksh0.00.");
        expect("QWERTYUIOP", letters.reference());
        expect(3_000L, letters.cents());

        Fact airtime = move("QAB1CD2EF8 confirmed.You bought Ksh50.00 of airtime on 15/11/25 at 8:18 PM.New M-PESA balance is "
                + "Ksh251.04. Transaction cost, Ksh0.00. Amount you can transact within the day is 499,800.00.");
        expect("expense", airtime.kind());
        expect("Airtime", airtime.category());
        expect("Safaricom Airtime", airtime.counterparty());
        Fact airtimeFor = move("QAB1CD2EF9 confirmed.You bought Ksh20.00 of airtime for 0712000111 on 7/6/25 at 12:31 AM.New  balance "
                + "is Ksh1,354.18. Transaction cost, Ksh0.00.");
        expect(2_000L, airtimeFor.cents());
        expect(135_418L, airtimeFor.balance());
        expect(at("2025-06-07T00:31"), airtimeFor.time());

        Fact bank = move("QAB1CD2EG0 Confirmed. Ksh35.00 paid to JOHN KAMAU DOE 2 via NBK. on 22/11/24 at 4:02 PM.New M-PESA "
                + "balance is Ksh471.00. Transaction cost, Ksh0.00.");
        expect("expense", bank.kind());
        expect("JOHN KAMAU DOE 2 via NBK", bank.counterparty());

        Fact card = move("QAB1CD2EG1 Confirmed. Ksh774.99 sent to M-PESA CARD for account CLOUDFLARE               +18880000000 US "
                + "on 30/1/26 at 3:54 PM New M-PESA balance is Ksh1,801.35. Transaction cost, Ksh0.00.");
        expect("expense", card.kind());
        expect("Cloudflare", card.counterparty());
        expect(Categories.guess("Cloudflare", "expense"), card.category());

        Fact airtel = move("QAB1CD2EG2 confirmed. Ksh50.00 sent to AIRTEL MONEY  for account 254733000111 on 6/11/24 at 4:27 PM "
                + "New M-PESA balance is Ksh1,706.00. Transaction cost, Ksh0.00.");
        expect("transfer", airtel.kind());
        expect("Uncategorized", airtel.category());
        expect("Airtel Money 254733000111", airtel.counterparty());
        expect(true, ReceiptParser.isAmbiguousTransfer(airtel.entry()));

        Fact paypal = move("QAB1CD2EG3 Confirmed. Ksh10.00 sent to PAYPAL TOPUP for account jane.doe@example.com on 28/10/25 at 6:48 PM "
                + "New M-PESA balance is Ksh2,670.04. Transaction cost, Ksh0.00.");
        expect("transfer", paypal.kind());
        expect("Other", paypal.category());
        expect("PayPal", paypal.counterparty());

        Reading pasted = PARSER.read("MPESA\nQAB1CD2EG4 Confirmed. Ksh100.00 paid to SAMPLE SHOP. on 1/12/26 at 8:20 AM.New M-PESA "
                + "balance is Ksh0.00. Transaction cost, Ksh0.00.\nQAB1CD2EG5 Confirmed. Ksh200 sent to JANE DOE +254 712 000 111 "
                + "on 1/12/26 at 20:45. New M-PESA balance is Ksh1,106.00.", RECEIVED);
        expect(true, pasted.understood());
        expect(2, pasted.facts().size());
        expect("QAB1CD2EG5", pasted.facts().get(1).reference());
        expect("JANE DOE", pasted.facts().get(1).counterparty());
        expect(at("2026-12-01T20:45"), pasted.facts().get(1).time());
    }

    private static void ownAccounts() {
        Fact equity = move("QAC1CD2EF3 Confirmed. Ksh500.00 sent to Equity Paybill Account for account 0110000000001 on 1/12/26 at 9:00 AM "
                + "New M-PESA balance is Ksh100.00. Transaction cost, Ksh0.00.");
        expect("transfer", equity.kind());
        expect("Other", equity.category());

        Fact fromKcb = move("QAC1CD2EF4 Confirmed. You have transfered Ksh100.00 from your KCB M-PESA account on 9/9/25 at 12:14 PM. "
                + "KCB M-PESA Account balance is Ksh0.38. New M-PESA balance is Ksh100.00.");
        expect("transfer", fromKcb.kind());
        expect("Other", fromKcb.category());
        expect("KCB M-PESA", fromKcb.counterparty());
        expect(10_000L, fromKcb.balance());

        Fact toKcb = move("QAC1CD2EF5 Confirmed. Ksh100.00 transfered to KCB M-PESA account on 28/9/25 at 7:49 PM. New M-PESA balance "
                + "is Ksh4,053.24, new KCB M-PESA Saving account balance is Ksh100.38.");
        expect("transfer", toKcb.kind());
        expect("Other", toKcb.category());
        expect(405_324L, toKcb.balance());

        info("QAC1CD2EF6 Confirmed. Ksh0.00 transfered from your KCB M-PESA Deposit to KCB M-PESA Target Saving account on 28/9/25 "
                + "at 7:51 PM. New KCB M-PESA Saving account balance is Ksh0.38. New KCB M-PESA Target Saving account balance is Ksh0.38.");

        Fact toShwari = move("QAC1CD2EF7 Confirmed.Ksh10.00 transferred to M-Shwari account on 23/10/25 at 5:29 PM. M-PESA balance is "
                + "Ksh112.46 .New M-Shwari saving account balance is Ksh10.00. Transaction cost Ksh.0.00");
        expect("transfer", toShwari.kind());
        expect("Other", toShwari.category());
        expect("M-Shwari", toShwari.counterparty());
        Fact fromShwari = move("QAC1CD2EF8 Confirmed.Ksh10.00 transferred from M-Shwari account on 24/10/25 at 3:15 PM. M-Shwari balance "
                + "is Ksh0.00 .M-PESA balance is Ksh27.46 .Transaction cost Ksh.0.00");
        expect("transfer", fromShwari.kind());
        expect(2_746L, fromShwari.balance());

        info("QAC1CD2EF9 Confirmed. Your account balance was: M-PESA Account : Ksh17.99 on 25/12/24 at 10:07 PM. Transaction cost, Ksh0.00. "
                + "Buy airtime from 1 bob via M-PESA today!");
        info("QAC1CD2EG0 confirmed. Your KCB M-PESA balance is: 1. KCB M-PESA Savings Account; 0.00 2. TARGET SAVINGS 3 MTH; 100.00   at 12:11 PM.");
    }

    private static void investments() {
        Fact toZiidi = move("QAD1CD2EF3 Confirmed. Ksh40.00 sent to ZIIDI on 23/10/25 at 4:55 PM New M-PESA balance is Ksh122.46. "
                + "Transaction cost, Ksh0.00.Amount you can transact within the day is 499,950.00.");
        expect("investment", toZiidi.kind());
        expect("ZIIDI", toZiidi.counterparty());

        // Money back from Ziidi; the date has no "at".
        Fact fromZiidi = move("QAD1CD2EF4 Confirmed.You have received Ksh40.00 from ZIIDI on 26/10/25 8:16 PM. New M-PESA balance is "
                + "Ksh40.00.  Separate personal and business funds through Pochi la Biashara on *334#.");
        expect("withdrawal", fromZiidi.kind());
        expect(4_000L, fromZiidi.cents());
        expect(at("2025-10-26T20:16"), fromZiidi.time());

        Fact toEtica = move("QAD1CD2EF5 Confirmed. Ksh100.00 sent to ETICA CAPITAL LTD for account 100000M on 28/10/25 at 11:17 PM "
                + "New M-PESA balance is Ksh2,570.04. Transaction cost, Ksh5.00.");
        expect("investment", toEtica.kind());
        expect("ETICA CAPITAL LTD", toEtica.counterparty());
        expect(500L, toEtica.feeCents());
        Fact fromEtica = move("QAD1CD2EF6 Confirmed.You have received Ksh1,400.00 from ETICA CAPITAL LTD 4096483 on 2/11/25 at 10:05 AM "
                + "New M-PESA balance is Ksh1,500.00.");
        expect("withdrawal", fromEtica.kind());
        expect(140_000L, fromEtica.cents());
    }

    private static void fuliza() {
        Fact draw = move("QAE1CD2EF3 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Access Fee charged Ksh 1.00. Total Fuliza M-PESA "
                + "outstanding amount is Ksh327.42 due on 30/12/26. To check daily charges, Dial *334#OK Select Query Charges");
        expect("Fuliza", draw.source());
        expect("QAE1CD2EF3", draw.reference());
        expect("loan", draw.kind());
        expect("Fuliza", draw.counterparty());
        expect(10_000L, draw.cents());
        expect(100L, draw.feeCents());
        expect(RECEIVED, draw.time());

        Fact interest = move("QAE1CD2EF4 Confirmed. Fuliza M-Pesa amount is Ksh 4.00. Interest charged Ksh 0.04. Total Fuliza M-PESA "
                + "outstanding amount is Ksh 4.04 due on 28/12/24. To check daily charges, Dial *234*0#OK Select Query Charges");
        expect("loan", interest.kind());
        expect(400L, interest.cents());
        expect(4L, interest.feeCents());

        Fact repaid = move("QAE1CD2EF5\n Confirmed. Ksh 96.96 from your M-PESA has been used to fully pay your outstanding Fuliza M-PESA. "
                + "Available Fuliza M-PESA limit is Ksh 100.00. M-PESA balance is Ksh3,403.04.");
        expect("M-PESA", repaid.source());
        expect("repayment", repaid.kind());
        expect("Loans", repaid.category());
        expect("Fuliza", repaid.counterparty());
        expect(9_696L, repaid.cents());
        expect(340_304L, repaid.balance());
        expect(RECEIVED, repaid.time());
        Fact partly = move("QAE1CD2EF6\n Confirmed. Ksh 25.00 from your M-PESA has been used to partially pay your outstanding Fuliza "
                + "M-PESA. Your available Fuliza M-PESA limit is Ksh 63.87. Your M-PESA balance is 188.09.");
        expect("repayment", partly.kind());
        expect(18_809L, partly.balance());
    }

    private static void loans() {
        Fact repay = move("QAF1CD2EF3 Confirmed. You have sent Ksh100.00 to Hustler Fund on 23/12/2025  at 02:30 PM. New MPESA balance is Ksh1,320.00.");
        expect("repayment", repay.kind());
        expect("Hustler Fund", repay.counterparty());
        expect("Loans", repay.category());
        expect(at("2025-12-23T14:30"), repay.time());
        Fact borrowed = move("QAF1CD2EF4 Confirmed. You have received Ksh100.00 from Hustler Fund on 23/12/2025 at 09:05 AM. New MPESA balance is Ksh95.00.");
        expect("loan", borrowed.kind());
        expect("Hustler Fund", borrowed.counterparty());
    }

    private static void reversals() {
        Fact credited = move("QAG1CD2EF3 confirmed. Reversal of transaction QAG1CD2XXX has been successfully reversed  on 7/12/24  at 1:21 PM "
                + "and Ksh1.00 is credited to your M-PESA account. New M-PESA account balance is Ksh565.04.");
        expect("reversal", credited.kind());
        expect("Reversal of QAG1CD2XXX", credited.counterparty());
        expect("QAG1CD2EF3", credited.reference());
        expect(100L, credited.cents());
        expect(56_504L, credited.balance());
        expect(at("2024-12-07T13:21"), credited.time());
        Fact debited = move("QAG1CD2EF4 confirmed. Reversal of transaction QAG1CD2YYY has been successfully reversed on 2/3/26 at 9:15 AM "
                + "and Ksh50.00 is debited from your M-PESA account. New M-PESA account balance is Ksh10.00.");
        expect("reversal", debited.kind());
        expect(5_000L, debited.cents());
        Fact completed = move("QAG1CD2EF5 confirmed. Reversal of transaction QAG1CD2ZZZ has been completed successfully on 29/4/26 at 4:40 AM "
                + "and Ksh20.00 has been credited to your M-Pesa Account.");
        expect("Reversal of QAG1CD2ZZZ", completed.counterparty());
        expect(2_000L, completed.cents());
        expect(-1L, completed.balance());
    }

    private static void cash() {
        Fact withdraw = move("QAH1CD2EF3 Confirmed.on 9/7/26 at 1:42 PMWithdraw Ksh300.00 from 497000 - Sample Agency Shop Nyeri agg "
                + "New M-PESA balance is Ksh1,923.04. Transaction cost, Ksh29.00. Amount you can transact within the day is 498,549.00.");
        expect("cash", withdraw.kind());
        expect(30_000L, withdraw.cents());
        expect(2_900L, withdraw.feeCents());
        expect("Sample Agency Shop Nyeri agg", withdraw.counterparty());
        expect(at("2026-07-09T13:42"), withdraw.time());

        Fact give = move("QAH1CD2EF4 Confirmed. On 28/11/26 at 5:07 PM Give Ksh950.00 cash to Sample Comms Market Stage Meru "
                + "New M-PESA balance is Ksh4,002.99. You can now access M-PESA via *334#");
        expect("cash", give.kind());
        expect(95_000L, give.cents());
        expect("Sample Comms Market Stage Meru", give.counterparty());
        expect(at("2026-11-28T17:07"), give.time());
    }

    private static void notices() {
        info("Failed. Insufficient funds in your M-PESA account as well as Fuliza M-PESA to send KSH100.00. Your M-PESA balance KSH0.00.");
        info("Failed. Insufficient funds in your M-PESA account to pay Ksh20.00 to AIRTEL MONEY.Your M-PESA balance is Ksh0.00.");
        info("Failed. You do not have enough money in your M-PESA account to pay KSH120.00 to SAMPLE LIMITED. Your M-PESA balance is KSH12.00.");
        info("Failed. Your transaction to purchase data bundle was unsuccessful. Please try again later.");
        info("Failed. The withdrawal from your KCB M-PESA Account cannot be completed at this time. Please contact M-PESA Customer Care.");
        info("Failed. The till number entered is incorrect. Kindly enter the correct Till Number and try again.");
        info("Failed, you have entered the wrong PIN. If forgotten please dial *334#, select My Account.");
        info("You have entered the wrong PIN. Please try again.");
        info("You have cancelled the transaction of KSH40.00. Kindly note that if you cancel 5 times, you will be barred from using "
                + "M-PESA HAKIKISHA. Your M-PESA balance is KSH300.18.");
        info("Invalid input. To complete the transaction of KSH80.00 please select 1 to SEND. Your M-PESA balance is KSH492.43");
        info("An MPESA transaction is currently underway. Please wait for this transaction to complete.");
        info("Transaction failed, M-PESA cannot complete payment of Ksh400.00 to KPLC PREPAID. Please try again shortly.");
        info("Transaction failed. The format of your account number is incorrect. Please check and try again.");
        info("Phone number +0733000111 cannot receive AirTime credit either because it is too new, it is not a Safaricom PrePay line or has expired.");
        info("The number you are trying to pay has not joined the service. Kindly ask the recipient to dial *334#.");
        info("Dear JANE, your Fuliza M-PESA limit is KSH 400.00 .Transact normally on M-PESA even with insufficient funds.");
        info("Dear JANE, your Fuliza M-PESA mini statement is as follows:\n2025-10-15: Send Money with Fuliza M-PESA amount Kshs 30.00, "
                + "Access Fee Kshs 0.30\n2025-10-16: Fuliza M-PESA repayment Kshs 30.30");
        info("Dear JANE, your outstanding Fuliza M-PESA amount is Ksh 147.43 due on 21/01/26. Your available limit is Ksh 4.03. Transaction Cost Ksh 0.");
        info("Congratulations! Due to your good repayment performance on Fuliza, your limit has grown to KES 300. Keep borrowing and repaying.");
        info("Dear Customer, grow your savings with the M-Shwari Lock Savings Account and stay on track towards your goals.");
        info("Dear JANE WANJIRU DOE, you have successfully opened a Target Savings Account with a Target of KES 50.00 for 3 month(s).");
        info("Dear JANE WANJIRU DOE, you have unlocked your Target Savings Account of KES 200.00 due to mature 27/12/2025. The funds "
                + "have been transferred to your KCB M-PESA account. Your new balance is KES 200.82.");
        info("Dear JANE WANJIRU DOE, your Target Saving top up of KES 50.00 has been received. Your new KCB Target Saving balance is KES 200.00.");
        info("Dear JANE WANJIRU DOE, you have insufficient funds to transfer KES 100.00 from your KCB M-PESA Account to M-PESA.");
        info("Dear customer you have successfully linked your M-PESA account 254712000111 to your PayPal account jane.doe@example.com.");
        info("Transaction completed. You have added USD 0.08 to your PayPal account jane.doe@example.com on 2025-10-28 at 18:48 from your M-PESA.");
        info("123456 is your OTP Code. DO NOT share it to anyone, in order to prevent fraud.  Abc+Def123");
    }

    private static void ziidi() {
        Reading invested = PARSER.read("You have successfully invested Ksh 10.00 of transaction code QAJ1CD2EF3.", RECEIVED);
        expect(true, invested.understood());
        expect(1, invested.facts().size());
        Fact echo = invested.facts().get(0);
        expect(Fact.Role.ECHO, echo.role());
        expect(Fact.Echo.SAME, echo.echo());
        expect("QAJ1CD2EF3", echo.reference());
        expect(1_000L, echo.cents());

        Fact withdrawn = PARSER.read("You have successfully withdrawn Ksh. 299.97 of transaction code QAJABCDEFG. Your ZIIDI balance is Ksh. 0.00.",
                RECEIVED).facts().get(0);
        expect(Fact.Role.ECHO, withdrawn.role());
        expect(Fact.Echo.SAME, withdrawn.echo());
        expect("QAJABCDEFG", withdrawn.reference());
        expect(29_997L, withdrawn.cents());

        info("You have opted out of IAYS. We will be here whenever you are ready to grow your funds again.");
        info("You are in! Your IAYS auto invest plan is active. Sit back and watch your money grow effortlessly.");
        info("Dear JANE DOE, welcome to M-PESA ZIIDI. Click https://example.com or dial *334# to learn more about ZIIDI.");
        info("Failed. You have insufficient balance in your M-PESA Business account.");
    }

    private static void unknown() {
        expect(false, PARSER.read("Something new happened to your Ksh 50.00 today.", RECEIVED).understood());
        expect(false, PARSER.read("QAK1CD2EF3 Confirmed. Ksh50.00 teleported to JANE DOE on 1/12/26 at 9:00 AM.", RECEIVED).understood());
        expect(false, PARSER.read("QAK1CD2EF4 Confirmed. Ksh250 paid to SAMPLE SHOP on 31/2/26 at 2:10 PM", RECEIVED).understood());
        expect(false, PARSER.read("", RECEIVED).understood());
        expect(false, PARSER.read(null, RECEIVED).understood());
    }

    private static void robustness() {
        String[] hostile = {
            "A".repeat(4000) + " confirmed", "1 ".repeat(2000) + "x", "Ksh".repeat(1300),
            "QAL1CD2EF3 Confirmed. Ksh5.00 sent to " + "1 ".repeat(1900) + "on 1/12/26 at 9:00 AM",
            "QAL1CD2EF4 Confirmed. Ksh5.00 paid to " + "-.".repeat(1900) + "a on 1/12/26 at 9:00 AM",
            "QAL1CD2EF5 confirmed ".repeat(180), "on 1/1/26 at 1:00 ".repeat(220),
            "QAL1CD2EF6 Confirmed. Ksh1" + ",000".repeat(990) + " paid to SHOP on 1/12/26 at 9:00 AM. New M-PESA balance is Ksh1"
                    + ",000".repeat(990), "You have successfully invested Ksh 1" + ",000".repeat(990) + " of transaction code QAL1CD2EF7.",
        };
        for (int round = 0; round < 2; round++) {
            for (String body : hostile) {
                long started = System.nanoTime();
                PARSER.read(body, RECEIVED);
                long millis = (System.nanoTime() - started) / 1_000_000;
                if (round == 1 && millis > 200) throw new AssertionError("Slow (" + millis + " ms) on " + body.substring(0, 40));
            }
        }
    }

    private static Fact move(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        expect(true, reading.understood());
        List<Fact> facts = reading.facts();
        if (facts.size() != 1) throw new AssertionError("Expected one fact but got " + facts + " for " + body);
        expect(Fact.Role.MOVE, facts.get(0).role());
        return facts.get(0);
    }

    private static void info(String body) {
        Reading reading = PARSER.read(body, RECEIVED);
        if (!reading.understood() || !reading.facts().isEmpty()) {
            throw new AssertionError("Expected info but got " + reading + " for " + body);
        }
    }

    /** Nairobi local time as epoch ms. */
    private static long at(String local) {
        return Instant.parse(local + ":00+03:00").toEpochMilli();
    }

    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }
}
