package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Equity Bank alerts (senders "Equity Bank", "EQUITY BANK", "EQUITYBANK"). Card authorisations and
 * reversals, Equity to M-PESA and Airtel transfers, money paid into Equity from M-PESA or Airtel,
 * loan repayments, and the receipts Equity sends when the owner pays a till or bill banked with
 * Equity. Every pattern is anchored at the start of the message and uses bounded name fields, so
 * a long body costs linear time.
 */
final class EquityParser implements SmsParser {
    private static final String SOURCE = "Equity";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    /** "1,150.00", "3 141.64" (a space as the thousands separator), "800.0", "300". */
    private static final String AMOUNT = "(\\d{1,3}(?:[, ]\\d{3})+(?:\\.\\d{1,2})?(?!\\d)|\\d+(?:\\.\\d{1,2})?)";
    private static final String CURRENCY = "([A-Z]{3})";
    /** 2026-08-25 12:57:33 */
    private static final String ISO_TIME = "(\\d{4})-(\\d{1,2})-(\\d{1,2}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))?";
    /** 02-08-2026 at 11:48, 25/11/2026 at 7:29:15, 05/12/25 at 12:36:55 */
    private static final String DMY_TIME = "(\\d{1,2})[-/](\\d{1,2})[-/](\\d{2,4}) at (\\d{1,2}):(\\d{2})(?::(\\d{2}))?";
    private static final String NAME = "([^,]{1,80}?)";

    private static final Pattern CARD_AUTH = insensitive(
            "CONFIRMED\\. ?" + CURRENCY + " ?" + AMOUNT + ", ?Auth for card \\d{2,6}\\.{2,}(\\d{4}) at ([^\\n]{1,80}?) on "
                    + ISO_TIME + " Ref: ?(\\d{6,20})");
    private static final Pattern CARD_REVERSAL = insensitive(
            "CONFIRMED\\. ?Successful REVERSAL of " + CURRENCY + " ?" + AMOUNT + ", ?for card \\d{2,6}\\.{2,}(\\d{4}) on "
                    + ISO_TIME + " at ([^\\n]{1,80}?) Ref: ?(\\d{6,20})");
    private static final Pattern TO_MPESA = insensitive(
            "Your transaction of Kshs?\\.? ?" + AMOUNT + " has been credited to (?:\\+?\\d{9,13} )?" + NAME
                    + "\\. Ref\\. ?\\S{1,30}? MPESA Ref\\. ?([A-Z0-9]{8,12}) on " + DMY_TIME);
    private static final Pattern SENT_TO_YOUR_MPESA = insensitive(
            NAME + " has sent KShs?\\.? ?" + AMOUNT + " to your MPESA\\. The MPESA receipt number is ([A-Z0-9]{8,12})\\b");
    private static final Pattern DEPOSITED = insensitive(
            "Dear ([^,]{1,80}), Your transaction of KES\\.? ?" + AMOUNT + " has successfully been deposited to Equity Account"
                    + " in favou?r of ([^\\n]{1,80}?) Ref\\. Number ([A-Z0-9]{6,20}) on " + DMY_TIME);
    private static final Pattern TILL = insensitive(
            "Confirmed\\. Payment of KES\\.? ?" + AMOUNT + " to ([^\\n]{1,80}?) Till No\\. ?\\d{1,15} has been received\\."
                    + " Ref\\. ?([A-Z0-9]{6,20}) on " + DMY_TIME);
    private static final Pattern BILL = insensitive(
            "Confirmed, Bill payment to ([^\\n]{1,80}?) of KES\\.? ?" + AMOUNT + " for account \\S{1,30} and Ref\\. ?([A-Z0-9]{6,20})"
                    + " on " + DMY_TIME);
    private static final Pattern RECEIVED_VIA = insensitive(
            "Confirmed\\. KES\\.? ?" + AMOUNT + " from ([^\\n]{1,80}?) Phone No\\. ?\\+?\\d{6,15} received via (M-?Pesa|Airtel)"
                    + " Ref\\. ?([A-Z0-9]{6,20}) on " + DMY_TIME);
    private static final Pattern ACCOUNT_TO_ACCOUNT = insensitive(
            AMOUNT + " KES has been successfully sent from [0-9*]{0,20}?(\\d{4}) to [0-9*]{4,20}\\. Ref\\. ?([A-Z0-9]{6,20}) on "
                    + "(\\d{1,2}) ([A-Za-z]{3}) (\\d{4}) at (\\d{1,2}):(\\d{2})(?::(\\d{2}))?");
    private static final Pattern TO_AIRTEL = insensitive(
            "CONFIRMED ?\\|? ?KSh\\.? ?" + AMOUNT + " sent to AirtelMoney account (\\+?\\d{9,13})\\. Transaction charge Kshs?\\.? ?"
                    + AMOUNT + "\\. Sms charge Kshs?\\.? ?" + AMOUNT + "\\. Ref\\. ?([A-Z0-9]{6,20}) on " + DMY_TIME);
    private static final Pattern LOAN_REPAID = insensitive(
            "Confirmed\\. KES\\.? ?" + AMOUNT + " has been successfully paid to clear your loan account \\S{1,30} from account"
                    + " \\S{1,30} on (\\d{1,2})-([A-Za-z]{3})-(\\d{2,4})\\. Reference ([A-Z0-9]{6,20})");

    /** Messages recognised as carrying no money movement. */
    private static final Pattern[] INFO = {
            // Card payment failed (insufficient funds): no money moved.
            insensitive("Your card (?:no\\. )?\\d{2,6}\\.{2,}\\d{4} payment (?:to .{1,120}? )?has failed"),
            // Loan approved: the amount borrowed isn't stated, only the repayment due.
            insensitive("Confirmed\\. Your application is approved and credited to your account"),
            // Loan due reminders.
            insensitive("Dear [^,]{1,80}, your loan of Ksh"),
            // OTPs and verification codes, including "Use code N to send 10.00 KES to ...".
            insensitive("Never share this code with anyone"),
            insensitive("Dear Customer, your One-Time-Pin is"),
            insensitive("\\d{4,8}\\.?$"),
            // Welcome, feedback, limit amendments, notices and promotions.
            insensitive("Dear [^,]{1,80}, welcome to Equity Bank"),
            insensitive("Dear [^,]{1,80}, Thank you for choosing Equity Bank"),
            insensitive("Hi [^,]{1,80}, your (?:Permanent |Temporary )?Limit Amendment request"),
            insensitive("Entered Biller is not available"),
            insensitive("service_center_template_for_kenya"),
    };
    /** Any currency amount; a message without one carries no money (a notice or promotion). */
    private static final Pattern MONEY = insensitive(
            "\\b(?:KES|KSHS?|USD|EUR|GBP)\\.? ?\\d|\\d(?:\\.\\d{1,2})? ?(?:KES|KSHS?|USD|EUR|GBP)\\b");

    private static final List<String> MONTHS = Arrays.asList(
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    @Override public Reading read(String text, long received) {
        try {
            if (text == null) return Reading.UNKNOWN;
            String body = text.replaceAll("\\p{Cf}", "").replaceAll("[\\s\\p{Z}]+", " ").trim();
            if (body.isEmpty()) return Reading.UNKNOWN;
            Reading reading = money(body, received);
            if (reading != null) {
                for (Fact fact : reading.facts()) {
                    if (fact.cents() <= 0 || fact.feeCents() < 0) return Reading.UNKNOWN;
                }
                return reading;
            }
            for (Pattern info : INFO) {
                if (info.matcher(body).lookingAt()) return Reading.info();
            }
            return MONEY.matcher(body).find() ? Reading.UNKNOWN : Reading.info();
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }

    private static Reading money(String body, long received) {
        Matcher m = CARD_AUTH.matcher(body);
        if (m.lookingAt()) {
            long time = iso(m, 5);
            Fact fact = card("expense", m.group(1), m.group(2), m.group(3), m.group(4), time, m.group(11), false);
            return fact == null ? Reading.UNKNOWN : Reading.of(fact);
        }
        m = CARD_REVERSAL.matcher(body);
        if (m.lookingAt()) {
            long time = iso(m, 4);
            Fact fact = card("reversal", m.group(1), m.group(2), m.group(3), m.group(10), time, m.group(11), true);
            return fact == null ? Reading.UNKNOWN : Reading.of(fact);
        }
        m = TO_MPESA.matcher(body);
        if (m.lookingAt()) {
            long cents = cents(m.group(1));
            String name = name(m.group(2));
            return Reading.of(Fact.move(SOURCE, upper(m.group(3)), dmy(m, 4), name, cents, 0, "transfer",
                    Categories.UNCATEGORIZED).withReceipt(name, "M-PESA ref", false));
        }
        m = SENT_TO_YOUR_MPESA.matcher(body);
        if (m.lookingAt()) {
            return Reading.of(Fact.echo(Fact.Echo.FROM, SOURCE, upper(m.group(3)), received, name(m.group(1)),
                    cents(m.group(2))));
        }
        m = DEPOSITED.matcher(body);
        if (m.lookingAt()) {
            String payer = name(m.group(1));
            String payee = name(m.group(3));
            if (payer == null || payee == null) return Reading.UNKNOWN;
            String reference = upper(m.group(4));
            long time = dmy(m, 5);
            long cents = cents(m.group(2));
            if (samePerson(payer, payee)) {
                Fact own = Fact.move(SOURCE, reference, time, reference.length() == 10 ? "M-PESA" : null, cents, 0,
                        "transfer", Categories.OTHER).withHolder(payee);
                return Reading.of(own);
            }
            return Reading.of(Fact.echo(Fact.Echo.PAID, SOURCE, reference, time, payee, cents));
        }
        m = TILL.matcher(body);
        if (m.lookingAt()) {
            return Reading.of(Fact.echo(Fact.Echo.PAID, SOURCE, upper(m.group(3)), dmy(m, 4), name(m.group(2)),
                    cents(m.group(1))));
        }
        m = BILL.matcher(body);
        if (m.lookingAt()) {
            return Reading.of(Fact.echo(Fact.Echo.PAID, SOURCE, upper(m.group(3)), dmy(m, 4), name(m.group(1)),
                    cents(m.group(2))));
        }
        m = RECEIVED_VIA.matcher(body);
        if (m.lookingAt()) {
            String name = name(m.group(2));
            return Reading.of(Fact.move(SOURCE, upper(m.group(4)), dmy(m, 5), name, cents(m.group(1)), 0, "income",
                    Categories.guess(name, "income")));
        }
        m = ACCOUNT_TO_ACCOUNT.matcher(body);
        if (m.lookingAt()) {
            int month = MONTHS.indexOf(m.group(5).toLowerCase(Locale.ROOT)) + 1;
            if (month == 0) return Reading.UNKNOWN;
            long time = time(Integer.parseInt(m.group(6)), month, Integer.parseInt(m.group(4)), m.group(7), m.group(8),
                    m.group(9));
            String from = "Equity ··" + m.group(2);
            return Reading.of(Fact.move(SOURCE, upper(m.group(3)), time, from, cents(m.group(1)), 0, "income",
                    Categories.guess(from, "income")));
        }
        m = TO_AIRTEL.matcher(body);
        if (m.lookingAt()) {
            long fee = cents(m.group(3)) + cents(m.group(4));
            return Reading.of(Fact.move(SOURCE, upper(m.group(5)), dmy(m, 6), "Airtel Money " + m.group(2),
                    cents(m.group(1)), fee, "transfer", Categories.UNCATEGORIZED));
        }
        m = LOAN_REPAID.matcher(body);
        if (m.lookingAt()) {
            int month = MONTHS.indexOf(m.group(3).toLowerCase(Locale.ROOT)) + 1;
            if (month == 0) return Reading.UNKNOWN;
            LocalDate date = LocalDate.of(year(m.group(4)), month, Integer.parseInt(m.group(2)));
            return Reading.of(Fact.move(SOURCE, upper(m.group(5)), onDate(date, received), "Equity loan",
                    cents(m.group(1)), 0, "repayment", "Loans"));
        }
        return null;
    }

    /** A card authorisation or its reversal; null when the currency has no known rate. */
    private static Fact card(String kind, String currency, String amount, String lastFour, String merchant, long time,
                             String reference, boolean reversal) {
        String code = currency.toUpperCase(Locale.ROOT);
        BigDecimal value = decimal(amount);
        long cents = Fx.toKes(code, value);
        if (cents <= 0) return null;
        boolean local = code.equals("KES") || code.equals("KSH");
        Fact fact;
        if (reversal) {
            fact = Fact.move(SOURCE, "R" + reference, time, "Reversal of " + reference, cents, 0, "reversal",
                    Categories.guess("Reversal of " + reference, "reversal"));
        } else {
            String counterparty = Merchants.clean(merchant);
            fact = Fact.move(SOURCE, reference, time, counterparty, cents, 0, kind, Categories.guess(counterparty, kind));
        }
        if (local && !reversal) fact = fact.withReceipt(fact.counterparty(), "Card authorisation", false);
        fact = fact.withAccount("Card ··" + lastFour);
        if (!local) fact = fact.withOriginal(code + " " + value.toPlainString(), true);
        return fact;
    }

    /** True when every word of one name is in the other (the owner paying into their own account). */
    static boolean samePerson(String a, String b) {
        Set<String> first = words(a);
        Set<String> second = words(b);
        if (first.isEmpty() || second.isEmpty()) return false;
        return second.containsAll(first) || first.containsAll(second);
    }

    private static Set<String> words(String name) {
        Set<String> out = new HashSet<>();
        for (String word : name.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!word.isEmpty()) out.add(word);
        }
        return out;
    }

    private static long iso(Matcher m, int first) {
        return time(Integer.parseInt(m.group(first)), Integer.parseInt(m.group(first + 1)),
                Integer.parseInt(m.group(first + 2)), m.group(first + 3), m.group(first + 4), m.group(first + 5));
    }

    /** Day, month, year, hour, minute, optional second groups starting at {@code first}. */
    private static long dmy(Matcher m, int first) {
        return time(year(m.group(first + 2)), Integer.parseInt(m.group(first + 1)), Integer.parseInt(m.group(first)),
                m.group(first + 3), m.group(first + 4), m.group(first + 5));
    }

    private static int year(String value) {
        int year = Integer.parseInt(value);
        return value.length() == 2 ? 2000 + year : year;
    }

    private static long time(int year, int month, int day, String hour, String minute, String second) {
        return LocalDateTime.of(year, month, day, Integer.parseInt(hour), Integer.parseInt(minute),
                second == null ? 0 : Integer.parseInt(second)).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    /** A date with no time: when the phone got it if that was the same day, else the start of that day. */
    private static long onDate(LocalDate date, long received) {
        if (Instant.ofEpochMilli(received).atZone(NAIROBI).toLocalDate().equals(date)) return received;
        return date.atStartOfDay(NAIROBI).toInstant().toEpochMilli();
    }

    private static BigDecimal decimal(String amount) {
        return new BigDecimal(amount.replace(",", "").replace(" ", ""));
    }

    private static long cents(String amount) {
        return decimal(amount).movePointRight(2).longValueExact();
    }

    private static String name(String value) {
        String cleaned = value.replaceAll("\\s+", " ").replaceAll("^[\\s,.:|-]+|[\\s,.:|-]+$", "");
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static String upper(String value) {
        return value.toUpperCase(Locale.ROOT);
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }
}
