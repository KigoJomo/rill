package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * KCB alerts (sender KCB). v1 reads transfers from KCB to M-PESA (keyed by the M-PESA reference, with
 * KCB's charge), card transactions, and KCB's notes about M-PESA payments to KCB accounts and tills,
 * which name who was really paid. Codes, PINs, sign-up and account notices, declines, failed and
 * reversed M-PESA payments (M-PESA's own receipts carry those) are understood but carry no money.
 * Fuller KCB support (Vooma, loans, deposits to the owner's own account) comes later.
 */
final class KcbParser implements SmsParser {
    private static final String SOURCE = "KCB";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String MPESA_REF = "([A-Z0-9]{8,12})";
    /** yyyy-MM-dd hh:mm[:ss] [AM|PM] */
    private static final String ISO_TIME = "(\\d{4})-(\\d{1,2})-(\\d{1,2}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))? ?([AP]M)?";
    /** dd/MM/yyyy[ at] hh:mm[ ]AM|PM */
    private static final String SLASH_TIME = "(\\d{1,2})/(\\d{1,2})/(\\d{2,4}) (?:at )?(\\d{1,2}):(\\d{2}) ?([AP]M)";
    private static final Pattern FORMAT_CHARS = Pattern.compile("\\p{Cf}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");

    /** The original KCB pattern: "REF KES 80.00 sent from 1234****567 to 2547****890 - NAME on 2026-11-24 05:54:40 PM. Cost KES 0.00 Incl. Tax. M-PESA REF: R" */
    private static final Pattern SENT_TO_MPESA = insensitive(
            "\\b[A-Z0-9]{10,20} KES ?" + AMOUNT + " sent from \\S{1,30} to (\\S{1,30}?)(?: - (.{1,80}?))? on " + ISO_TIME
                    + "\\.? Cost KES ?" + AMOUNT + ".{0,40}?M-?PESA REF:? ?" + MPESA_REF + "\\b");
    /** "REF Completed. Your SEND TO M-PESA request of KES 1,000.00 from ... to ... - NAME at 2026-...". */
    private static final Pattern SEND_TO_MPESA = insensitive(
            "^[A-Z0-9]{10,20} Completed\\.? Your SEND TO M-?PESA request of KES ?" + AMOUNT + " from \\S{1,30} to (\\S{1,30}?)"
                    + "(?: - (.{1,80}?))? at " + ISO_TIME + " has been processed successfully\\.? Transaction cost KES ?" + AMOUNT
                    + ".{0,60}?M-?PESA REF:? ?" + MPESA_REF + "\\b");
    /** KCB's note to the M-PESA receiver of the transfers above, with only KCB's reference: those carry the money. */
    private static final Pattern TRANSFER_RECEIVED = insensitive(
            "^[A-Z0-9]{10,20} Confirmed[.!] ?(?:You have received KES ?" + AMOUNT + " from|KES ?" + AMOUNT + " received from) "
                    + ".{1,80}? (?:at|on) \\d{4}-\\d{1,2}-\\d{1,2} .{0,20}?via KCB\\b");
    /** Money from someone's KCB account to the owner's M-PESA: names the sender M-PESA calls "KCB". */
    private static final Pattern FROM = insensitive(
            "^You have received KES ?" + AMOUNT + " from (.{1,80}?)\\.? M-?PESA Ref:? ?" + MPESA_REF + "\\b");
    /** The owner's M-PESA payment to a KCB account or till, naming who was paid. */
    private static final Pattern PAID_ACCOUNT = insensitive(
            "^Ksh ?" + AMOUNT + " sent to KCB account (.{1,80}?) (\\d{3,12}) has been received on " + SLASH_TIME
                    + "\\.? M-?PESA Ref:? ?" + MPESA_REF + "\\b");
    private static final Pattern PAID_TILL = insensitive(
            "^Confirmed Ksh ?" + AMOUNT + " received in A/C (.{1,80}?) (\\d{3,12}) on " + SLASH_TIME
                    + "\\.? M-?PESA Ref:? ?" + MPESA_REF + "\\b");
    /** "KES 2,000.00 transaction made on KCB card 1234***5678 at ATM ... on 05/06/2026 10:21pm, Avail balance KES 3,000.00" */
    private static final Pattern CARD = insensitive(
            "^([A-Z]{3}) ?" + AMOUNT + " transaction made on KCB card ([\\d*xX]{4,24}) at (.{1,80}?) on " + SLASH_TIME
                    + ", ?Avail(?:able)? balance KES ?" + AMOUNT);

    /** Money mentioned in a message that moved none. */
    private static final Pattern NO_MONEY = insensitive(
            "\\bhas been declined\\b|\\binitiated an online transaction\\b.{0,120}\\bOTP\\b|^FAILED\\b|\\bhas been reversed successfully\\b"
                    + "|^[A-Z0-9]{8,20} Completed\\.? Your VOOMA balance is KES ?[\\d,.]+ .{0,40}?Transaction cost KES ?0(?:\\.0{1,2})?\\b");
    /** KCB's loan promotion tacked onto many messages. */
    private static final Pattern PROMO = insensitive("Pata extra cash with a flexible Mobile Loan(?: of up to KES ?\\d+K)?");
    private static final Pattern MONEY = insensitive("\\b(?:KES|KSH|USD|EUR|GBP)\\.? ?\\d");
    private static final Pattern NOTICE = insensitive(
            "\\b(?:activation|authori[sz]ation|verification) code\\b|\\bSTART PIN\\b|\\bsecret PIN\\b|Mobile Banking PIN"
                    + "|signing up for KCB Mobile Banking|Mobile Banking Profile has been closed|your profile has been activated"
                    + "|successfully linked Account|Send Money to family|Bankika Personal Account|Mobile Loan registration"
                    + "|mobile loan has been successfully assigned|terms (?:&|&amp;|and) conditions|thank you for visiting"
                    + "|To complete your registration|^the KCB App to check limit\\.?$");

    static {
        // Pay the one-off costs (time zone rules, regex and number classes) when the parser is created,
        // not on the first message, where they take tens of milliseconds on a cold start.
        new KcbParser().read("A000000001 Completed. Your SEND TO M-PESA request of KES 1.00 from 1 to 2 - A B at 2026-01-01 "
                + "01:00:00 AM has been processed successfully. Transaction cost KES 0.00 Incl. Tax Amount KES 0.00. M-PESA REF: A000000001", 0);
    }

    @Override public Reading read(String text, long received) {
        if (text == null) return Reading.UNKNOWN;
        try {
            String body = SPACES.matcher(FORMAT_CHARS.matcher(text).replaceAll("")).replaceAll(" ").trim();
            if (body.isEmpty() || body.length() > 4000) return Reading.UNKNOWN;
            Reading reading = money(body, received);
            if (reading != null) return reading;
            if (TRANSFER_RECEIVED.matcher(body).find() || NO_MONEY.matcher(body).find()) return Reading.info();
            if (MONEY.matcher(PROMO.matcher(body).replaceAll("")).find()) return Reading.UNKNOWN;
            return NOTICE.matcher(body).find() ? Reading.info() : Reading.UNKNOWN;
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }

    private static Reading money(String body, long received) {
        Matcher m = SENT_TO_MPESA.matcher(body);
        if (!m.find()) {
            m = SEND_TO_MPESA.matcher(body);
            if (!m.find()) m = null;
        }
        if (m != null) {
            // Groups line up in both patterns: amount, phone, name, time (7), fee, M-PESA reference.
            long time = time(m.group(4), m.group(5), m.group(6), m.group(7), m.group(8), m.group(9), m.group(10));
            String name = m.group(3) == null ? "M-PESA" : Names.pretty(m.group(3).trim());
            return move(Fact.move(SOURCE, m.group(12).toUpperCase(Locale.ROOT), time, name, cents(m.group(1)),
                    cents(m.group(11)), "transfer", Categories.UNCATEGORIZED).withReceipt(name, "M-PESA ref", false));
        }
        m = FROM.matcher(body);
        if (m.find()) {
            return echo(Fact.Echo.FROM, m.group(3), received, Names.pretty(m.group(2).trim()), cents(m.group(1)));
        }
        m = PAID_ACCOUNT.matcher(body);
        if (!m.find()) {
            m = PAID_TILL.matcher(body);
            if (!m.find()) m = null;
        }
        if (m != null) {
            long time = time(m.group(6), m.group(5), m.group(4), m.group(7), m.group(8), null, m.group(9));
            String payee = m.group(2).trim();
            // An account number tells nothing M-PESA's receipt doesn't.
            boolean named = payee.chars().anyMatch(Character::isLetter);
            return echo(named ? Fact.Echo.PAID : Fact.Echo.SAME, m.group(10), time, named ? Names.pretty(payee) : null,
                    cents(m.group(1)));
        }
        m = CARD.matcher(body);
        if (m.find()) {
            String currency = m.group(1).toUpperCase(Locale.ROOT);
            long cents = Fx.toKes(currency, new BigDecimal(m.group(2).replace(",", "")));
            if (cents <= 0) return null;
            String card = m.group(3).replaceAll("^.*?(\\d{1,4})$", "$1");
            if (!card.matches("\\d{1,4}")) return null;
            long time = time(m.group(7), m.group(6), m.group(5), m.group(8), m.group(9), null, m.group(10));
            String place = Merchants.clean(m.group(4));
            boolean atm = m.group(4).trim().toUpperCase(Locale.ROOT).startsWith("ATM");
            String kind = atm ? "cash" : "expense";
            Fact fact = Fact.move(SOURCE, Fact.synthetic(SOURCE, time, cents, place), time, place, cents, 0, kind,
                    atm ? Categories.UNCATEGORIZED : Categories.guess(place, kind))
                    .withAccount("Card ··" + card).withBalance(cents(m.group(11)));
            if (!currency.equals("KES") && !currency.equals("KSH")) fact = fact.withOriginal(currency + " " + m.group(2), true);
            return move(fact);
        }
        return null;
    }

    private static Reading move(Fact fact) {
        return fact.cents() > 0 && fact.time() > 0 ? Reading.of(fact) : null;
    }

    private static Reading echo(Fact.Echo kind, String reference, long time, String counterparty, long cents) {
        if (cents <= 0) return null;
        return Reading.of(Fact.echo(kind, SOURCE, reference.toUpperCase(Locale.ROOT), time, counterparty, cents));
    }

    private static long time(String year, String month, String day, String hour, String minute, String second,
                             String period) {
        int y = Integer.parseInt(year);
        if (y < 100) y += 2000;
        int h = Integer.parseInt(hour);
        if (period != null) {
            boolean pm = period.equalsIgnoreCase("PM");
            // Card alerts sometimes write a 24-hour time with the suffix anyway: "14:05pm".
            if (h > 12 && h < 24 && pm) period = null;
            else if (h < 1 || h > 12) throw new DateTimeException("Invalid clock hour");
            else h = h % 12 + (pm ? 12 : 0);
        }
        return LocalDateTime.of(y, Integer.parseInt(month), Integer.parseInt(day), h, Integer.parseInt(minute),
                second == null ? 0 : Integer.parseInt(second)).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static long cents(String amount) {
        return new BigDecimal(amount.replace(",", "")).movePointRight(2).longValueExact();
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }
}
