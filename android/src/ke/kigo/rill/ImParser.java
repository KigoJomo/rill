package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * I&M Bank alerts (senders IANDMBANK and IMBANK-News): bank transfers to M-PESA, Airtel Money and
 * PesaLink, M-PESA PayBill/till payments, debit and prepaid card purchases, prepaid card loads,
 * loans and cash deposits. Declines, OTPs, notices and promotions are understood but carry no money.
 */
final class ImParser implements SmsParser {
    private static final String SOURCE = "I&M";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String MPESA_REF = "([A-Z0-9]{8,12})";
    /** yyyy-MM-dd HH:mm[:ss], as card alerts write it. */
    private static final String ISO_TIME = "(\\d{4})-(\\d{1,2})-(\\d{1,2}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))?";
    /** dd/MM/yyyy HH:mm, as transfer alerts write it. */
    private static final String SLASH_TIME = "(\\d{1,2})/(\\d{1,2})/(\\d{4}) (\\d{1,2}):(\\d{2})";
    private static final String MASKED_CARD = "(\\d[\\d*]{6,22}\\d)";

    private static final Pattern BANK_TO_MPESA = insensitive(
            "^Bank to M-?PESA transfer of KES ?" + AMOUNT + " to (\\S+)(?: - (.+?))? successfully processed\\.? ?"
                    + "Transaction Ref ID: ?\\S+? M-?PESA Ref ID: ?" + MPESA_REF + "\\b");
    private static final Pattern RECEIVED_FROM_BANK = insensitive(
            "^You have received KES ?" + AMOUNT + " from (.+?)\\. ?Transaction Ref ID: ?\\S+? M-?PESA Ref ID: ?"
                    + MPESA_REF + "\\b");
    private static final Pattern MPESA_TRANSFER = insensitive(
            "^M-?PESA transfer of KES ?" + AMOUNT + " to ?(.*?) ?(?:on " + SLASH_TIME + " )?successfully processed\\.? ?"
                    + "Transaction Ref ID: ?\\S+? M-?PESA Ref ID: ?" + MPESA_REF + "\\b");
    private static final Pattern PAYBILL_TARGET = insensitive("^A/C ?(.*?) ?via Paybill (\\d+)$");
    private static final Pattern TILL_TARGET = Pattern.compile("^\\d{4,8}$");
    private static final Pattern PREPAID_LOAD = insensitive(
            "^Prepaid Card payment of KES ?" + AMOUNT + " to A/c (\\S+) on " + SLASH_TIME
                    + " processed successfully\\.? ?Transaction Ref ID: ?([A-Z0-9]+)");
    private static final Pattern PREPAID_CREDITED = insensitive(
            "^Dear ([^,]{1,60}), ?an amount of KES ?" + AMOUNT + " has been credited to your prepaid card number "
                    + MASKED_CARD + " on " + ISO_TIME + "\\.? ?Your available balance is KES ?" + AMOUNT);
    private static final Pattern PREPAID_PURCHASE = insensitive(
            "^Dear ([^,]{1,60}), ?you have made a purchase of ?([A-Z]{3}) ?" + AMOUNT + " on your prepaid card number "
                    + MASKED_CARD + " at (.{1,80}?) on " + ISO_TIME + "\\.? ?Your available balance is KES ?" + AMOUNT);
    private static final Pattern DEBIT_PURCHASE = insensitive(
            "^Dear ([^,]{1,60}), ?You made a purchase of ?([A-Z]{3}) ?" + AMOUNT + " on " + ISO_TIME
                    + " at (.{1,80}?) using I&M " + MASKED_CARD);
    private static final Pattern CARD_REVERSAL = insensitive(
            "^Dear Customer, ?your transaction of ([A-Z]{3}) ?" + AMOUNT + " on your (?:(prepaid|debit|credit) )?card number "
                    + MASKED_CARD + " on " + ISO_TIME + " has been reversed");
    private static final Pattern PESALINK_IN = insensitive(
            "^Dear Customer, ?You have received KES ?" + AMOUNT + " via PesaLink into Acc (\\S+) Tran Ref ([A-Z0-9]+)");
    private static final Pattern PESALINK_OUT = insensitive(
            "^Pesalink transfer of KES ?" + AMOUNT + " to (.{1,80}?) at (.{1,60}?) A/c (\\S+) on " + SLASH_TIME
                    + " processed successfully\\.? ?Transaction Ref ID: ?([A-Z0-9]+)");
    private static final Pattern AIRTEL = insensitive(
            "^Bank to Airtel Money Transfer of KES ?" + AMOUNT + " to (\\S+) successfully processed\\.? ?"
                    + "Transaction Ref ID: ?\\S+? Airtel Money Ref ID: ?([A-Z0-9]+)");
    private static final Pattern CASH_DEPOSIT = insensitive(
            "^Dear Customer, ?your cash deposit transaction of KES ?" + AMOUNT + " by \\S+ to AC/NO (.{1,80}?) \\("
                    + "(\\d{1,2})-(\\d{1,2})-(\\d{4}) at (\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\) on ([A-Z0-9]+) was successful");
    private static final Pattern LOAN = insensitive("^Your loan of KES ?" + AMOUNT + " is successfully processed\\b");
    private static final Pattern LOAN_FEE = insensitive("\\bFee KES ?" + AMOUNT);
    private static final Pattern LOAN_CREDIT_LIFE = insensitive("\\bCredit life KES ?" + AMOUNT);
    private static final Pattern LOAN_EXCISE = insensitive("\\bExcise duty KES ?" + AMOUNT);
    private static final Pattern PAID_TO_MERCHANT = insensitive(
            "^KES ?" + AMOUNT + " paid to (.{1,100}?) \\(Acc [^)]{0,30}\\) on (\\d{1,2})/(\\d{1,2})/(\\d{2,4}) at "
                    + "(\\d{1,2}):(\\d{2}) ?([AP]M)\\.? Ref: ?" + MPESA_REF + "\\b");

    /** A promotion from IMBANK-News: they all close with an opt-out code. */
    private static final Pattern OPT_OUT = Pattern.compile("\\bSTOP\\*?\\d");
    /** Notices that carry no money even when they mention an amount. */
    private static final Pattern NOTICE = insensitive(
            "was declined|\\bOTP\\b|verification code|signon pin|successfully registered|registration is complete"
                    + "|account is now active|is now open|has been issued|activate your card|has been activated"
                    + "|will be ready within|services are activated|set up PIN verification|new device has been registered"
                    + "|complaint/query|maintenance|outstanding loan balance|transaction charges for|kindly rate"
                    + "|branches will be closed|fraud|security is our priority|SWIFT payments|Customer Service Week"
                    + "|services are temporarily unavailable|email services|Contact Centre phone lines");
    private static final Pattern ANY_AMOUNT = insensitive("\\b(?:KES|KSH|USD|EUR|GBP)\\.? ?\\d");
    private static final Pattern PLACEHOLDER_REF = Pattern.compile("^[A-Z]{1,4}0+$");

    @Override public Reading read(String text, long received) {
        if (text == null || text.length() > SmsSource.MAX_BODY) return Reading.UNKNOWN;
        try {
            String body = normalize(text);
            Reading reading = transaction(body, received);
            if (reading != null) return reading;
            if (OPT_OUT.matcher(body).find() || NOTICE.matcher(body).find()) return Reading.info();
            // A message with no amount in it can't move money: an unrecognised notice is still a notice.
            if (!ANY_AMOUNT.matcher(body).find()) return Reading.info();
            return Reading.UNKNOWN;
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }

    private static Reading transaction(String body, long received) {
        Matcher m = BANK_TO_MPESA.matcher(body);
        if (m.find()) {
            String name = m.group(3) != null ? m.group(3).trim() : m.group(2);
            return mpesaPayment(m.group(4), received, name, cents(m.group(1)), "transfer", Categories.UNCATEGORIZED, true);
        }
        m = RECEIVED_FROM_BANK.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(1));
            String name = m.group(2).trim();
            return Reading.of(Fact.echo(Fact.Echo.OWN, SOURCE, ref(m.group(3), received, cents, name), received, name, cents));
        }
        m = MPESA_TRANSFER.matcher(body);
        if (m.find()) return mpesaTransfer(m, received);
        m = PREPAID_LOAD.matcher(body);
        if (m.find()) {
            long time = slashTime(m, 3);
            return move(m.group(8).toUpperCase(Locale.ROOT), time, "Prepaid card", cents(m.group(1)), 0,
                    "transfer", Categories.OTHER);
        }
        m = PREPAID_CREDITED.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(2));
            long time = isoTime(m, 4);
            Fact fact = Fact.echo(Fact.Echo.OWN, SOURCE, Fact.synthetic(SOURCE, time, cents, null), time, null, cents)
                    .withAccount("Prepaid card ··" + last4(m.group(3))).withBalance(cents(m.group(10)));
            return Reading.of(withHolder(fact, m.group(1)));
        }
        m = PREPAID_PURCHASE.matcher(body);
        if (m.find()) {
            return card(m.group(2), m.group(3), m.group(5), isoTime(m, 6), "Prepaid card ··" + last4(m.group(4)),
                    cents(m.group(12)), m.group(1));
        }
        m = DEBIT_PURCHASE.matcher(body);
        if (m.find()) {
            return card(m.group(2), m.group(3), m.group(10), isoTime(m, 4), "Debit card ··" + last4(m.group(11)), -1,
                    m.group(1));
        }
        m = CARD_REVERSAL.matcher(body);
        if (m.find()) {
            // The reversal alert comes from the same card platform as the prepaid card's other alerts, and
            // names the card type only sometimes; a debit card says so.
            String type = m.group(3) == null ? "prepaid" : m.group(3).toLowerCase(Locale.ROOT);
            String account = Character.toUpperCase(type.charAt(0)) + type.substring(1) + " card ··" + last4(m.group(4));
            String currency = m.group(1).toUpperCase(Locale.ROOT);
            BigDecimal amount = decimal(m.group(2));
            long cents = Fx.toKes(currency, amount);
            if (cents <= 0) return null;
            long time = isoTime(m, 5);
            boolean foreign = !isKes(currency);
            Fact fact = Fact.move(SOURCE, Fact.synthetic(SOURCE, time, foreign ? minor(amount) : cents, "reversal"), time,
                    null, cents, 0, "reversal", Categories.UNCATEGORIZED).withAccount(account);
            if (foreign) fact = fact.withOriginal(currency + " " + m.group(2), true);
            return Reading.of(fact);
        }
        m = PESALINK_IN.matcher(body);
        if (m.find()) {
            return move(m.group(3).toUpperCase(Locale.ROOT), received, "PesaLink", cents(m.group(1)), 0,
                    "income", Categories.UNCATEGORIZED);
        }
        m = PESALINK_OUT.matcher(body);
        if (m.find()) {
            String payee = m.group(2).trim() + " (" + bank(m.group(3)) + " ··" + last4(m.group(4)) + ")";
            long cents = cents(m.group(1));
            if (cents <= 0) return null;
            return Reading.of(Fact.move(SOURCE, m.group(10).toUpperCase(Locale.ROOT), slashTime(m, 5), payee, cents, 0,
                    "transfer", Categories.UNCATEGORIZED).withReceipt(m.group(2), "PesaLink", false));
        }
        m = AIRTEL.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(1));
            String payee = "Airtel Money " + m.group(2);
            return move(ref(m.group(3), received, cents, payee), received, payee, cents, 0, "transfer",
                    Categories.UNCATEGORIZED);
        }
        m = CASH_DEPOSIT.matcher(body);
        if (m.find()) {
            long time = time(m.group(5), m.group(4), m.group(3), m.group(6), m.group(7), m.group(8), null);
            Fact fact = Fact.move(SOURCE, m.group(9).toUpperCase(Locale.ROOT), time, "Cash deposit", cents(m.group(1)), 0,
                    "cash", Categories.UNCATEGORIZED).withHolder(m.group(2).trim());
            return Reading.of(fact);
        }
        m = LOAN.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(1));
            String rest = body.substring(m.end());
            long fee = optional(LOAN_FEE, rest) + optional(LOAN_CREDIT_LIFE, rest) + optional(LOAN_EXCISE, rest);
            return move(Fact.synthetic(SOURCE, received, cents, "I&M loan"), received, "I&M loan", cents, fee, "loan", "Loans");
        }
        m = PAID_TO_MERCHANT.matcher(body);
        if (m.find()) {
            long time = time(m.group(5), m.group(4), m.group(3), m.group(6), m.group(7), null, m.group(8));
            return Reading.of(Fact.echo(Fact.Echo.PAID, SOURCE, m.group(9).toUpperCase(Locale.ROOT), time,
                    m.group(2).trim(), cents(m.group(1))));
        }
        return null;
    }

    private static Reading mpesaTransfer(Matcher m, long received) {
        long cents = cents(m.group(1));
        String target = m.group(2).trim();
        long time = m.group(3) != null ? slashTime(m, 3) : received;
        Matcher paybill = PAYBILL_TARGET.matcher(target);
        String payee;
        String kind = "expense";
        if (paybill.find()) {
            String account = paybill.group(1).trim();
            payee = "Paybill " + paybill.group(2) + (account.isEmpty() ? "" : " · " + account);
        } else if (TILL_TARGET.matcher(target).matches()) {
            payee = "Till " + target;
        } else {
            // No target, or a phone number: money to someone (or to the owner), so Rill asks.
            payee = target.isEmpty() ? null : target;
            kind = "transfer";
        }
        String category = kind.equals("expense") ? Categories.guess(payee, kind) : Categories.UNCATEGORIZED;
        return mpesaPayment(m.group(8), time, payee, cents, kind, category, m.group(3) == null);
    }

    private static Reading mpesaPayment(String raw, long time, String payee, long cents, String kind,
                                        String category, boolean receivedTime) {
        if (cents <= 0) return null;
        String reference = ref(raw, time, cents, payee);
        Fact fact = Fact.move(SOURCE, reference, time, payee, cents, 0, kind, category);
        return Reading.of(reference.equalsIgnoreCase(raw)
                ? fact.withReceipt(payee, "M-PESA ref", receivedTime) : fact);
    }

    private static Reading card(String currencyText, String amountText, String descriptor, long time, String account,
                                long balance, String greeting) {
        String currency = currencyText.toUpperCase(Locale.ROOT);
        BigDecimal amount = decimal(amountText);
        long cents = Fx.toKes(currency, amount);
        if (cents <= 0) return null;
        boolean foreign = !isKes(currency);
        String merchant = Merchants.clean(descriptor.trim());
        // The synthetic reference uses the amount as written, so a later change of estimate rate can't
        // make the same purchase look new.
        String reference = Fact.synthetic(SOURCE, time, foreign ? minor(amount) : cents, merchant);
        Fact fact = Fact.move(SOURCE, reference, time, merchant, cents, 0, "expense", Categories.guess(merchant, "expense"))
                .withAccount(account);
        if (foreign) fact = fact.withOriginal(currency + " " + amountText, true);
        if (balance >= 0) fact = fact.withBalance(balance);
        return Reading.of(withHolder(fact, greeting));
    }

    private static Reading move(String reference, long time, String counterparty, long cents, long fee, String kind,
                                String category) {
        if (cents <= 0) return null;
        return Reading.of(Fact.move(SOURCE, reference, time, counterparty, cents, fee, kind, category));
    }

    /** "Dear JANE," is only a first name; a full name in the greeting names the holder. */
    private static Fact withHolder(Fact fact, String greeting) {
        String name = greeting == null ? "" : greeting.trim();
        if (name.indexOf(' ') < 0 || name.equalsIgnoreCase("customer") || name.toLowerCase(Locale.ROOT).startsWith("valued")) {
            return fact;
        }
        return fact.withHolder(name);
    }

    /** The M-PESA reference, or a stable synthetic one when the message carries only a placeholder. */
    private static String ref(String reference, long time, long cents, String counterparty) {
        String upper = reference.toUpperCase(Locale.ROOT);
        if (PLACEHOLDER_REF.matcher(upper).matches()) return Fact.synthetic(SOURCE, time, cents, counterparty);
        return upper;
    }

    /** "EQUITY BANK" reads as "Equity", "KCB BANK KENYA LIMITED" as "KCB". */
    private static String bank(String name) {
        StringBuilder out = new StringBuilder();
        for (String word : name.trim().split(" ")) {
            String bare = word.replaceAll("[.,()]", "");
            String lower = bare.toLowerCase(Locale.ROOT);
            if (bare.isEmpty() || lower.equals("bank") || lower.equals("limited") || lower.equals("ltd")
                    || lower.equals("plc") || lower.equals("kenya") || lower.equals("k")) continue;
            if (out.length() > 0) out.append(' ');
            boolean acronym = bare.length() <= 4 && bare.equals(bare.toUpperCase(Locale.ROOT));
            out.append(acronym ? bare : Character.toUpperCase(lower.charAt(0)) + lower.substring(1));
        }
        return out.length() == 0 ? name.trim() : out.toString();
    }

    private static String last4(String masked) {
        String digits = masked.replaceAll("\\D", "");
        return digits.length() <= 4 ? digits : digits.substring(digits.length() - 4);
    }

    private static boolean isKes(String currency) {
        return currency.equals("KES") || currency.equals("KSH");
    }

    private static long optional(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? cents(m.group(1)) : 0;
    }

    private static long slashTime(Matcher m, int first) {
        return time(m.group(first + 2), m.group(first + 1), m.group(first), m.group(first + 3), m.group(first + 4), null, null);
    }

    private static long isoTime(Matcher m, int first) {
        return time(m.group(first), m.group(first + 1), m.group(first + 2), m.group(first + 3), m.group(first + 4),
                m.group(first + 5), null);
    }

    private static long time(String year, String month, String day, String hour, String minute, String second,
                             String period) {
        int y = Integer.parseInt(year);
        if (y < 100) y += 2000;
        int h = Integer.parseInt(hour);
        if (period != null) {
            if (h < 1 || h > 12) throw new IllegalArgumentException("clock hour");
            h = h % 12 + (period.equalsIgnoreCase("PM") ? 12 : 0);
        }
        return LocalDateTime.of(y, Integer.parseInt(month), Integer.parseInt(day), h, Integer.parseInt(minute),
                second == null ? 0 : Integer.parseInt(second)).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static BigDecimal decimal(String amount) {
        return new BigDecimal(amount.replace(",", ""));
    }

    private static long cents(String amount) {
        return decimal(amount).movePointRight(2).longValueExact();
    }

    private static long minor(BigDecimal amount) {
        return amount.movePointRight(2).longValueExact();
    }

    private static String normalize(String text) {
        return text.replace("&amp;", "&").replaceAll("\\p{Cf}", "").replaceAll("[\\s\\p{Z}]+", " ").trim();
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }
}
