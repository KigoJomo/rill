package ke.kigo.rill;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads M-PESA's messages (receipts, Fuliza, KCB M-PESA, M-Shwari, Ziidi) into facts. A receipt
 * ("UGFHBBFWXP Confirmed. ...") is money moving in the owner's M-PESA, or in Fuliza for an overdraft
 * draw; Ziidi's own confirmations retell a receipt; failures, balances, notices and promotions carry
 * no money. A pasted run of several receipts gives one fact per receipt.
 */
final class MpesaParser implements SmsParser {
    static final String SOURCE = "M-PESA";
    static final String FULIZA = "Fuliza";
    private static final String LOANS = "Loans";

    /** Africa/Nairobi: +03:00 all year (a fixed offset, so reading the time zone database isn't needed). */
    private static final ZoneOffset NAIROBI = ZoneOffset.ofHours(3);
    /** An M-PESA reference: letters and digits, and it may be all letters (UGFHBBFWXP). */
    private static final String CODE = "[A-Z0-9]{8,12}";
    private static final String CURRENCY = "(?:KShs?\\.?|KES)\\s*";
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String MONEY = CURRENCY + AMOUNT;

    /** A receipt header. The reference is matched case-sensitively so ordinary words aren't taken for one. */
    private static final Pattern RECEIPT = insensitive("(?<![A-Z0-9])((?-i:[A-Z0-9]{8,12}))\\s+confirmed\\b[.,\\s]*");
    private static final Pattern DATE = insensitive(
            "\\bon\\s+(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4}|\\d{2})"
                    + "(?:\\s+at)?\\s+(\\d{1,2}):(\\d{2})(?!\\d)(?:\\s*([AP]M))?");
    private static final Pattern METADATA = insensitive(
            "\\b(?:(?:new\\s+)?(?:M[- ]?PESA|account|merchant account)\\s+balance|"
                    + "balance\\s+is\\b|transaction\\s+(?:cost|fee)|amount you can transact|"
                    + "Safaricom only calls|PIN yako|please contact|learn more)\\b");
    private static final Pattern FEE_LABEL = insensitive("\\btransaction\\s+(?:cost|fee)\\s*[,.:]?\\s*");
    private static final Pattern FEE_AMOUNT = insensitive("(?:" + CURRENCY + ")?" + AMOUNT + "(?![\\w,]|\\.\\d)");
    private static final Pattern BALANCE = insensitive(
            "(?:(?<!KCB\\s)(?<!Shwari\\s)\\bM[- ]?PESA\\s+(?:account\\s+)?|\\bNew\\s+)balance\\s+is\\s*:?\\s*(?:" + CURRENCY + ")?"
                    + AMOUNT + "(?![,.]?\\d)");
    /** The owner's KCB M-PESA or M-Shwari account as a transfer names it ("your KCB M-PESA account"). */
    private static final Pattern WALLET = insensitive(
            "^(?:(?:your|my)\\s+)?(?:(KCB M[- ]?PESA)|M[- ]?Shwari)(?:\\s+(?:saving|savings|deposit))?\\s+account$");
    private static final Pattern ACCOUNT = insensitive(
            "\\s+(?:for\\s+(?:the\\s+)?(?:account|a/c)|(?:account|a/c)\\s+(?:number|no\\.?|reference))\\b.*$");
    private static final Pattern ACCOUNT_VALUE = insensitive(
            "\\s+(?:for\\s+(?:the\\s+)?(?:account|a/c)|(?:account|a/c)\\s+(?:number|no\\.?|reference))\\s*(?:no\\.?|number)?\\s*[:#]?\\s*(.+)$");
    private static final Pattern INVESTMENT = insensitive("\\b(?:ziidi|etica|money market fund)\\b");
    private static final Pattern ETICA_PAYBILL = insensitive("(?:pay\\s?bill(?:\\s+(?:no\\.?|number))?\\s+)?4096483[.\\s]*");
    private static final Pattern HUSTLER = insensitive("^hustler fund\\b");
    private static final Pattern CARD = insensitive("^M[- ]?PESA CARD$");
    private static final Pattern AIRTEL = insensitive("^AIRTEL MONEY$");
    private static final Pattern PAYPAL = insensitive("^PAYPAL TOP[- ]?UP$");
    private static final Pattern OWN_ACCOUNT = insensitive(
            "\\b(?:M[- ]?Shwari|KCB M[- ]?PESA|(?:your|my) (?:M[- ]?PESA|bank) account|"
                    + "(?:Equity|I\\s*&\\s*M|SBM|KCB)\\s+(?:Paybill(?:\\s+(?:Account|AC))?|"
                    + "Money Transfer(?: Services)?|Bank\\s+Account))\\b");

    private static final Pattern PAID = insensitive(MONEY + "\\s+paid to\\s+(.+)");
    private static final Pattern SENT = insensitive(
            MONEY + "\\s+sent to\\s+(.+)|you have sent\\s+" + MONEY + "\\s+to\\s+(.+)");
    private static final Pattern RECEIVED = insensitive(
            "(?:you have\\s+)?received\\s+" + MONEY + "\\s+from\\s+(.+)|"
                    + MONEY + "\\s+received from\\s+(.+)");
    private static final Pattern TRANSFERRED = insensitive(
            MONEY + "\\s+transferr?ed (?:from|to)\\s+(.+)|"
                    + "(?:you have\\s+)?transferr?ed\\s+" + MONEY + "\\s+(?:from|to)\\s+(.+)");
    private static final Pattern TRANSFERRED_FROM = insensitive("\\btransferr?ed\\s+(?:" + MONEY + "\\s+)?from\\b");
    private static final Pattern WITHDRAWN = insensitive(
            "(?:withdraw|you have withdrawn)\\s+" + MONEY + "\\s+(?:cash\\s+)?from\\s+(.+)");
    private static final Pattern DEPOSIT = insensitive(
            "(?:give|deposit)\\s+" + MONEY + "\\s+cash\\s+(?:to|at)\\s+(.+)");
    private static final Pattern AIRTIME = insensitive(
            "(?:you (?:have )?bought\\s+)?" + MONEY + "\\s+(?:of|(?:used\\s+)?to buy)\\s+airtime\\b.*");
    private static final Pattern INVESTED = insensitive(
            "(?:you (?:have )?invested\\s+" + MONEY + "|"
                    + MONEY + "\\s+(?:auto[- ]?)?invested)\\s+(?:in|into|to)\\s+(.+)");
    private static final Pattern REFUND = insensitive(
            "(?:your (?:pay shop )?)?transaction\\s+(" + CODE + ")\\s+of\\s+(?:"
                    + MONEY + "|" + AMOUNT + "\\s*" + CURRENCY + ")\\s+has been (?:refunded|reversed)\\b.*");
    private static final Pattern REVERSAL = insensitive(
            "transaction\\s+(" + CODE + ")\\s+has been reversed[.\\s]+"
                    + MONEY + "\\s+(?:was\\s+)?(?:refunded|credited)\\b.*");
    /** "Reversal of transaction X has been successfully reversed|completed successfully on D at T and Ksh50.00 is debited|has been credited ...". */
    private static final Pattern REVERSAL_OF = insensitive(
            "^Reversal of transaction\\s+(" + CODE + ")\\s+has been\\s+(?:successfully reversed|completed successfully)\\b");
    private static final Pattern REVERSAL_AMOUNT = insensitive(
            "\\band\\s+" + MONEY + "\\s+(?:is|has been|was)\\s+(?:credited|debited)\\b");

    private static final Pattern FULIZA_DRAW = insensitive("^Fuliza M[- ]?PESA amount is\\s*" + MONEY);
    private static final Pattern FULIZA_FEE = insensitive("\\b(?:Access Fee|Interest)\\s+charged\\s*" + MONEY);
    private static final Pattern FULIZA_REPAYMENT = insensitive(
            "^" + MONEY + "\\s+from your M[- ]?PESA has been used to (?:fully|partially) pay your outstanding Fuliza\\b");
    /** Receipts that only report balances. */
    private static final Pattern BALANCE_ENQUIRY = insensitive(
            "^Your (?:account|M[- ]?PESA|KCB M[- ]?PESA|M[- ]?Shwari) balance (?:was|is)\\b");

    private static final Pattern ZIIDI_ECHO = insensitive(
            "^You have successfully (?:invested|withdrawn)\\s*" + MONEY + "\\s+of transaction code\\s+(" + CODE + ")\\b");
    /** Messages from M-PESA's senders that carry no money even when they mention an amount. */
    private static final Pattern NOTICE = insensitive(String.join("|",
            "^Failed\\b", "^Transaction failed\\b", "^You have cancelled\\b", "^Invalid input\\b",
            "\\bwrong PIN\\b", "\\bcurrently underway\\b", "cannot receive airtime\\b",
            "^The number you are trying to\\b",
            "^Dear [^,]{1,60}, your (?:outstanding )?Fuliza M[- ]?PESA\\b",
            "^Congratulations!.{0,120}\\bFuliza\\b",
            "^Dear [^,]{1,60}, (?:you have (?:unlocked|successfully opened|insufficient)|your Target Sav)",
            "\\blinked your M[- ]?PESA account\\b", "^Transaction completed\\. You have added [A-Z]{3}\\s*[\\d,.]+ to your PayPal\\b",
            "\\bOTP\\b", "\\bopted out of IAYS\\b", "\\bIAYS auto invest\\b", "\\bwelcome to M[- ]?PESA ZIIDI\\b"));
    private static final Pattern MENTIONS_MONEY = insensitive("\\b(?:KShs?|KES|USD|EUR|GBP)\\.?\\s*\\d");

    private static final Pattern FORMAT = Pattern.compile("\\p{Cf}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern LEADING_DOTS = Pattern.compile("^[.\\s]+");
    private static final Pattern EDGE_PUNCTUATION = Pattern.compile("^[\\s,.:|/-]+|[\\s,.:|/-]+$");

    private record Movement(String kind, String amount, String merchant, boolean incoming) {}

    @Override public Reading read(String body, long received) {
        try {
            return parse(body, received);
        } catch (RuntimeException | StackOverflowError unexpected) {
            return Reading.UNKNOWN;
        }
    }

    /** Every fact in {@code text}, which may hold several pasted receipts. */
    static Reading parse(String text, long received) {
        if (text == null) return Reading.UNKNOWN;
        String contents = collapseWhitespace(FORMAT.matcher(text).replaceAll(""));
        if (contents.isEmpty()) return Reading.UNKNOWN;
        Matcher headers = RECEIPT.matcher(contents);
        if (!headers.find()) return notice(contents, received);

        List<Fact> facts = new ArrayList<>();
        boolean understood = true;
        String reference = headers.group(1);
        int bodyStart = headers.end();
        while (true) {
            boolean more = headers.find();
            String body = contents.substring(bodyStart, more ? headers.start() : contents.length()).trim();
            List<Fact> found = receipt(reference.toUpperCase(Locale.ROOT), body, received);
            if (found == null) understood = false;
            else facts.addAll(found);
            if (!more) break;
            reference = headers.group(1);
            bodyStart = headers.end();
        }
        return understood ? Reading.of(facts) : new Reading(List.copyOf(facts), false);
    }

    /** A message without a receipt header: a Ziidi confirmation, a notice, or something new. */
    private static Reading notice(String text, long received) {
        Matcher ziidi = ZIIDI_ECHO.matcher(text);
        if (ziidi.find()) {
            long cents = cents(ziidi.group(1));
            if (cents <= 0) return Reading.info();
            return Reading.of(Fact.echo(Fact.Echo.SAME, "Ziidi", ziidi.group(2).toUpperCase(Locale.ROOT),
                    received, "Ziidi", cents));
        }
        if (NOTICE.matcher(text).find() || !MENTIONS_MONEY.matcher(text).find()) return Reading.info();
        return Reading.UNKNOWN;
    }

    /** The facts in one receipt: empty when it moves no money, null when it isn't understood. */
    private static List<Fact> receipt(String reference, String body, long received) {
        try {
            Matcher draw = FULIZA_DRAW.matcher(body);
            if (draw.find()) {
                Matcher charge = FULIZA_FEE.matcher(body);
                long fee = charge.find() ? cents(charge.group(1)) : 0;
                return one(Fact.move(FULIZA, reference, received, FULIZA, cents(draw.group(1)), fee, "loan", LOANS));
            }
            Matcher repayment = FULIZA_REPAYMENT.matcher(body);
            if (repayment.find()) {
                return one(withBalance(Fact.move(SOURCE, reference, received, FULIZA, cents(repayment.group(1)), 0,
                        "repayment", LOANS), body));
            }
            if (BALANCE_ENQUIRY.matcher(body).find()) return List.of();
            Matcher date = DATE.matcher(body);
            boolean dated = date.find();
            Matcher reversal = REVERSAL_OF.matcher(body);
            if (reversal.find()) {
                Matcher amount = REVERSAL_AMOUNT.matcher(body);
                if (!amount.find()) return null;
                long time = dated ? timestamp(date) : received;
                return one(withBalance(Fact.move(SOURCE, reference, time,
                        "Reversal of " + reversal.group(1).toUpperCase(Locale.ROOT), cents(amount.group(1)), 0,
                        "reversal", Categories.UNCATEGORIZED), body));
            }
            if (!dated) return null;
            return dated(reference, body, date);
        } catch (ArithmeticException | DateTimeException | NumberFormatException malformedReceipt) {
            return null;
        }
    }

    /** A receipt stating its own date: payments, transfers, cash, airtime and reversals. */
    private static List<Fact> dated(String reference, String body, Matcher date) {
        String beforeDate = body.substring(0, date.start()).trim();
        String afterDate = LEADING_DOTS.matcher(body.substring(date.end())).replaceFirst("");
        String details = beforeDate.isEmpty() ? afterDate : beforeDate;
        Matcher metadata = METADATA.matcher(details);
        if (metadata.find()) details = details.substring(0, metadata.start()).trim();
        Movement movement = movement(details);
        if (movement == null) return null;

        long cents = cents(movement.amount());
        long fee = fee(afterDate);
        long time = timestamp(date);
        if (fee < 0) return null;
        if (cents == 0) return List.of();

        String raw = movement.merchant();
        String kind = movement.kind();
        String payee = collapseWhitespace(ACCOUNT.matcher(raw).replaceFirst(""));
        String account = account(raw);
        String merchant = cleanMerchant(raw, kind);
        String category = null;

        if (kind.equals("reversal")) {
            category = Categories.UNCATEGORIZED;
        } else if (HUSTLER.matcher(payee).find()) {
            merchant = "Hustler Fund";
            kind = movement.incoming() ? "loan" : "repayment";
            category = LOANS;
        } else if (!movement.incoming() && ETICA_PAYBILL.matcher(payee).matches()) {
            merchant = "Etica Capital";
            kind = "investment";
        } else if (INVESTMENT.matcher(payee).find()) {
            kind = movement.incoming() ? "withdrawal" : "investment";
        } else if (!movement.incoming() && account != null && CARD.matcher(payee).matches()) {
            // M-PESA's virtual card: the merchant is in the account field ("CLOUDFLARE +1888... US").
            merchant = Merchants.clean(account);
            kind = "expense";
            category = Categories.guess(merchant, kind);
        } else if (!movement.incoming() && account != null && AIRTEL.matcher(payee).matches()) {
            // The owner's own Airtel line or someone else's: Rill asks.
            merchant = "Airtel Money " + account;
            kind = "transfer";
            category = Categories.UNCATEGORIZED;
        } else if (!movement.incoming() && PAYPAL.matcher(payee).matches()) {
            merchant = "PayPal";
            kind = "transfer";
            category = Categories.OTHER;
        } else if ((kind.equals("expense") || kind.equals("income")) && has(OWN_ACCOUNT, merchant)) {
            kind = "transfer";
        }

        if (category == null) {
            boolean ambiguous = kind.equals("transfer") && SENT.matcher(details).matches()
                    && !has(OWN_ACCOUNT, merchant);
            // A PayBill payment is identified by its account: one PayBill serves many accounts
            // (meters, tenants, loans), and a bare PayBill number says nothing about who was paid.
            if (!kind.equals("investment") && !kind.equals("withdrawal") && account != null) {
                merchant = merchant == null ? "Account " + account : merchant + " · " + account;
            }
            category = kind.equals("transfer") && !ambiguous ? Categories.OTHER
                    : Categories.guess(merchant == null ? "" : merchant, kind);
        }
        Matcher wallet = WALLET.matcher(merchant == null ? "" : merchant);
        if (kind.equals("transfer") && wallet.matches()) merchant = wallet.group(1) != null ? "KCB M-PESA" : "M-Shwari";
        Fact movementFact = Fact.move(SOURCE, reference, time, merchant, cents, fee, kind, category);
        return one(withBalance(movementFact.withReceipt(merchant, "", false), body));
    }

    private static Movement movement(String details) {
        Matcher reversal = REVERSAL.matcher(details);
        if (reversal.matches()) {
            return reversed(reversal.group(2), reversal.group(1));
        }
        Matcher refund = REFUND.matcher(details);
        if (refund.matches()) {
            String amount = refund.group(2) != null ? refund.group(2) : refund.group(3);
            return reversed(amount, refund.group(1));
        }
        Matcher airtime = AIRTIME.matcher(details);
        if (airtime.matches()) {
            return new Movement("expense", airtime.group(1), "Safaricom Airtime", false);
        }
        Matcher invested = INVESTED.matcher(details);
        if (invested.matches()) {
            String amount = invested.group(1) != null ? invested.group(1) : invested.group(2);
            return new Movement("investment", amount, invested.group(3), false);
        }
        Movement paid = match(PAID, "expense", details, false);
        if (paid != null) {
            return paid;
        }
        Movement sent = match(SENT, "transfer", details, false);
        if (sent != null) {
            boolean hasAccountReference = ACCOUNT.matcher(sent.merchant()).find();
            String kind = hasAccountReference && !OWN_ACCOUNT.matcher(sent.merchant()).find()
                    ? "expense" : "transfer";
            return new Movement(kind, sent.amount(), sent.merchant(), false);
        }
        Movement received = match(RECEIVED, "income", details, true);
        if (received != null) {
            return received;
        }
        Movement transferred = match(TRANSFERRED, "transfer", details,
                TRANSFERRED_FROM.matcher(details).find());
        if (transferred != null) {
            return transferred;
        }
        Movement withdrawn = match(WITHDRAWN, "cash", details, false);
        return withdrawn != null ? withdrawn : match(DEPOSIT, "cash", details, false);
    }

    private static Movement reversed(String amount, String originalReference) {
        return new Movement("reversal", amount, "Reversal of " + originalReference.toUpperCase(Locale.ROOT), true);
    }

    private static Movement match(Pattern pattern, String kind, String details, boolean incoming) {
        Matcher matcher = pattern.matcher(details);
        if (!matcher.matches()) {
            return null;
        }
        if (matcher.group(1) != null) {
            return new Movement(kind, matcher.group(1), matcher.group(2), incoming);
        }
        return new Movement(kind, matcher.group(3), matcher.group(4), incoming);
    }

    /** The account reference of a PayBill payment, or null if there isn't one. */
    static String account(String payee) {
        if (payee == null) return null;
        Matcher matcher = ACCOUNT_VALUE.matcher(payee);
        if (!matcher.find()) return null;
        String value = trimPunctuation(collapseWhitespace(matcher.group(1)));
        if (value.isEmpty()) return null;
        return value.length() <= 40 ? value : value.substring(0, 40).trim();
    }

    /** The payee or payer without account numbers or phone numbers, or null when nothing is left. */
    private static String cleanMerchant(String merchant, String kind) {
        if (kind.equals("reversal")) {
            return merchant;
        }
        String withoutAccount = ACCOUNT.matcher(merchant).replaceFirst("");
        String withoutIdentifiers = withoutIdentifiers(withoutAccount);
        String cleaned = trimPunctuation(collapseWhitespace(withoutIdentifiers));
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() <= 100 ? cleaned : cleaned.substring(0, 100).trim();
    }

    /**
     * {@code text} without phone and account numbers: runs of six or more digits (or masking stars),
     * optionally starting with + and separated by spaces, dots, dashes or brackets, that stand apart
     * from words. A plain scan rather than a regex, so a long run can't recurse deeply.
     */
    static String withoutIdentifiers(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int n = text.length();
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            boolean starts = (c == '+' && i + 1 < n && isDigitOrStar(text.charAt(i + 1))) || isDigitOrStar(c);
            if (!starts || (i > 0 && Character.isLetterOrDigit(text.charAt(i - 1)))) {
                out.append(c);
                i++;
                continue;
            }
            int j = c == '+' ? i + 1 : i;
            int digits = 0;
            int end = -1;
            int count = 0;
            while (j < n) {
                char d = text.charAt(j);
                if (isDigitOrStar(d)) {
                    count++;
                    // The run may end here if no digit, star or word continues straight after it.
                    if (j + 1 >= n || (!Character.isLetterOrDigit(text.charAt(j + 1)) && text.charAt(j + 1) != '*')) {
                        end = j + 1;
                        digits = count;
                    }
                } else if (!isSeparator(d)) {
                    break;
                }
                j++;
            }
            if (end > 0 && digits >= 6) {
                i = end;
            } else {
                int stop = Math.max(j, i + 1);
                out.append(text, i, stop);
                i = stop;
            }
        }
        return out.toString();
    }

    private static boolean isDigitOrStar(char c) {
        return (c >= '0' && c <= '9') || c == '*';
    }

    private static boolean isSeparator(char c) {
        return Character.isWhitespace(c) || c == '(' || c == ')' || c == '.' || c == '-';
    }

    private static boolean has(Pattern pattern, String text) {
        return text != null && pattern.matcher(text).find();
    }

    private static Fact withBalance(Fact fact, String body) {
        Matcher balance = BALANCE.matcher(body);
        return balance.find() ? fact.withBalance(cents(balance.group(1))) : fact;
    }

    private static List<Fact> one(Fact fact) {
        return fact.cents() > 0 ? List.of(fact) : List.of();
    }

    private static long fee(String text) {
        Matcher label = FEE_LABEL.matcher(text);
        if (!label.find()) {
            return 0;
        }
        Matcher amount = FEE_AMOUNT.matcher(text);
        amount.region(label.end(), text.length());
        return amount.lookingAt() ? cents(amount.group(1)) : -1;
    }

    /** "1,205.5" as 120550. The amount is already known to be digits, commas and at most two decimals. */
    private static long cents(String amount) {
        String plain = amount.replace(",", "");
        int point = plain.indexOf('.');
        String whole = point < 0 ? plain : plain.substring(0, point);
        String fraction = point < 0 ? "" : plain.substring(point + 1);
        if (whole.isEmpty() || whole.length() > 15 || fraction.length() > 2) throw new NumberFormatException(amount);
        long cents = Long.parseLong(whole) * 100;
        if (!fraction.isEmpty()) cents += Integer.parseInt(fraction) * (fraction.length() == 1 ? 10 : 1);
        return cents;
    }

    private static long timestamp(Matcher date) {
        String yearText = date.group(3);
        int year = Integer.parseInt(yearText) + (yearText.length() == 2 ? 2000 : 0);
        int hour = Integer.parseInt(date.group(4));
        String period = date.group(6);
        if (period != null) {
            if (hour < 1 || hour > 12) {
                throw new DateTimeException("Invalid clock hour");
            }
            hour = hour % 12 + (period.equalsIgnoreCase("PM") ? 12 : 0);
        }
        return LocalDateTime.of(year, Integer.parseInt(date.group(2)), Integer.parseInt(date.group(1)),
                hour, Integer.parseInt(date.group(5))).toEpochSecond(NAIROBI) * 1000;
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }

    private static String collapseWhitespace(String text) {
        return SPACES.matcher(text).replaceAll(" ").trim();
    }

    private static String trimPunctuation(String text) {
        return EDGE_PUNCTUATION.matcher(text).replaceAll("");
    }
}
