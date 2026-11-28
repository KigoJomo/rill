package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ReceiptParser {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String CODE = "(?=[A-Z0-9]{0,11}\\d)[A-Z][A-Z0-9]{7,11}";
    private static final String CURRENCY = "(?:KShs?\\.?|KES)\\s*";
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String MONEY = CURRENCY + AMOUNT;

    private static final Pattern RECEIPT = insensitive("(?<![A-Z0-9])(" + CODE + ")\\s+confirmed\\b[.\\s]*");
    private static final Pattern DATE = insensitive(
            "\\bon\\s+(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4}|\\d{2})"
                    + "\\s+at\\s+(\\d{1,2}):(\\d{2})(?:\\s*([AP]M))?\\b");
    private static final Pattern METADATA = insensitive(
            "\\b(?:(?:new\\s+)?(?:M[- ]?PESA|account|merchant account)\\s+balance|"
                    + "balance\\s+is\\b|transaction\\s+(?:cost|fee)|amount you can transact|"
                    + "Safaricom only calls|PIN yako|please contact|learn more)\\b");
    private static final Pattern FEE_LABEL = insensitive("\\btransaction\\s+(?:cost|fee)\\s*[,.:]?\\s*");
    private static final Pattern FEE_AMOUNT = insensitive("(?:" + CURRENCY + ")?" + AMOUNT + "(?![\\w,]|\\.\\d)");
    private static final Pattern ACCOUNT = insensitive(
            "\\s+(?:for\\s+(?:the\\s+)?(?:account|a/c)|(?:account|a/c)\\s+(?:number|no\\.?|reference))\\b.*$");
    private static final Pattern ACCOUNT_VALUE = insensitive(
            "\\s+(?:for\\s+(?:the\\s+)?(?:account|a/c)|(?:account|a/c)\\s+(?:number|no\\.?|reference))\\s*(?:no\\.?|number)?\\s*[:#]?\\s*(.+)$");
    private static final Pattern IDENTIFIER = Pattern.compile(
            "(?<![\\p{L}\\p{N}])\\+?[\\d*](?:[\\s().-]*[\\d*]){5,}(?![\\p{L}\\p{N}])");
    private static final Pattern INVESTMENT = insensitive("\\b(?:ziidi|etica|money market fund)\\b");
    private static final Pattern ETICA_PAYBILL = insensitive("(?:pay\\s?bill(?:\\s+(?:no\\.?|number))?\\s+)?4096483[.\\s]*");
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
            MONEY + "\\s+transferred (?:from|to)\\s+(.+)|"
                    + "(?:you have\\s+)?transferred\\s+" + MONEY + "\\s+(?:from|to)\\s+(.+)");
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

    private record Movement(String kind, String amount, String merchant) {}

    private ReceiptParser() {}

    static boolean isAmbiguousTransfer(Entry entry) {
        return entry.source().equals("M-PESA") && entry.kind().equals("transfer")
                && entry.category().equals("Uncategorized");
    }

    static List<Entry> parse(String text) {
        List<Entry> entries = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return entries;
        }
        String contents = collapseWhitespace(text.replaceAll("\\p{Cf}", ""));
        Matcher headers = RECEIPT.matcher(contents);
        if (!headers.find()) {
            return entries;
        }

        String reference = headers.group(1);
        int bodyStart = headers.end();
        while (headers.find()) {
            addReceipt(entries, reference, contents.substring(bodyStart, headers.start()));
            reference = headers.group(1);
            bodyStart = headers.end();
        }
        addReceipt(entries, reference, contents.substring(bodyStart));
        return entries;
    }

    private static void addReceipt(List<Entry> entries, String reference, String body) {
        Matcher date = DATE.matcher(body);
        if (!date.find()) {
            return;
        }

        String beforeDate = body.substring(0, date.start()).trim();
        String afterDate = body.substring(date.end()).replaceFirst("^[.\\s]+", "");
        String details = beforeDate.isEmpty() ? afterDate : beforeDate;
        Matcher metadata = METADATA.matcher(details);
        if (metadata.find()) {
            details = details.substring(0, metadata.start()).trim();
        }
        Movement movement = movement(details);
        if (movement == null) {
            return;
        }

        try {
            long cents = cents(movement.amount());
            long fee = fee(afterDate);
            long time = timestamp(date);
            if (cents > 0 && fee >= 0) {
                String merchant = cleanMerchant(movement.merchant(), movement.kind());
                String kind = movement.kind();
                String payee = ACCOUNT.matcher(movement.merchant()).replaceFirst("").trim();
                if (ETICA_PAYBILL.matcher(payee).matches()) {
                    merchant = "Etica Capital";
                    kind = "investment";
                } else if (INVESTMENT.matcher(payee).find()) {
                    kind = "investment";
                } else if ((kind.equals("expense") || kind.equals("income"))
                        && OWN_ACCOUNT.matcher(merchant).find()) {
                    kind = "transfer";
                }
                boolean ambiguous = kind.equals("transfer") && SENT.matcher(details).matches()
                        && !OWN_ACCOUNT.matcher(merchant).find();
                // A PayBill payment is identified by its account: one PayBill serves many accounts
                // (meters, tenants, loans), and a bare PayBill number says nothing about who was paid.
                String account = kind.equals("investment") ? null : account(movement.merchant());
                if (account != null) {
                    boolean nameless = merchant.startsWith("M-PESA ");
                    merchant = nameless ? "Account " + account : merchant + " · " + account;
                }
                String category = kind.equals("transfer") && !ambiguous
                        ? "Other" : Categories.guess(merchant, kind);
                entries.add(new Entry("M-PESA", reference.toUpperCase(Locale.ROOT), time,
                        merchant, cents, fee, kind, category));
            }
        } catch (ArithmeticException | DateTimeException | NumberFormatException malformedReceipt) {
            // Incomplete or invalid receipt values do not create a ledger entry.
        }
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
            return new Movement("expense", airtime.group(1), "Safaricom Airtime");
        }
        Matcher invested = INVESTED.matcher(details);
        if (invested.matches()) {
            String amount = invested.group(1) != null ? invested.group(1) : invested.group(2);
            return new Movement("investment", amount, invested.group(3));
        }
        Movement paid = match(PAID, "expense", details);
        if (paid != null) {
            return paid;
        }
        Movement sent = match(SENT, "transfer", details);
        if (sent != null) {
            boolean hasAccountReference = ACCOUNT.matcher(sent.merchant()).find();
            String kind = hasAccountReference && !OWN_ACCOUNT.matcher(sent.merchant()).find()
                    ? "expense" : "transfer";
            return new Movement(kind, sent.amount(), sent.merchant());
        }
        Movement received = match(RECEIVED, "income", details);
        if (received != null) {
            return received;
        }
        Movement transferred = match(TRANSFERRED, "transfer", details);
        if (transferred != null) {
            return transferred;
        }
        Movement withdrawn = match(WITHDRAWN, "cash", details);
        return withdrawn != null ? withdrawn : match(DEPOSIT, "cash", details);
    }

    private static Movement reversed(String amount, String originalReference) {
        return new Movement("reversal", amount, "Reversal of " + originalReference.toUpperCase(Locale.ROOT));
    }

    private static Movement match(Pattern pattern, String kind, String details) {
        Matcher matcher = pattern.matcher(details);
        if (!matcher.matches()) {
            return null;
        }
        if (matcher.group(1) != null) {
            return new Movement(kind, matcher.group(1), matcher.group(2));
        }
        return new Movement(kind, matcher.group(3), matcher.group(4));
    }

    /** The account reference of a PayBill payment, or null if there isn't one. */
    static String account(String payee) {
        Matcher matcher = ACCOUNT_VALUE.matcher(payee);
        if (!matcher.find()) return null;
        String value = collapseWhitespace(matcher.group(1)).replaceAll("^[\\s,.:|/-]+|[\\s,.:|/-]+$", "");
        if (value.isEmpty()) return null;
        return value.length() <= 40 ? value : value.substring(0, 40).trim();
    }

    private static String cleanMerchant(String merchant, String kind) {
        if (kind.equals("reversal")) {
            return merchant;
        }
        String withoutAccount = ACCOUNT.matcher(merchant).replaceFirst("");
        String withoutIdentifiers = IDENTIFIER.matcher(withoutAccount).replaceAll("");
        String cleaned = collapseWhitespace(withoutIdentifiers)
                .replaceAll("^[\\s,.:|/-]+|[\\s,.:|/-]+$", "");
        if (cleaned.isEmpty()) {
            return "M-PESA " + (kind.equals("cash") ? "agent" : "counterparty");
        }
        return cleaned.length() <= 100 ? cleaned : cleaned.substring(0, 100).trim();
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

    private static long cents(String amount) {
        return new BigDecimal(amount.replace(",", "")).movePointRight(2).longValueExact();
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
                hour, Integer.parseInt(date.group(5))).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }

    private static String collapseWhitespace(String text) {
        return text.replaceAll("[\\s\\p{Z}]+", " ").trim();
    }
}
