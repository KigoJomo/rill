package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SBM Bank alerts (senders SBMBANK and SBM_INFO): withdrawals to M-PESA, the note SBM sends the
 * M-PESA receiver, debit card purchases, PesaLink transfers out and M-PESA deposits in. OTPs, PINs,
 * card and service notices, declines and SBM_INFO promotions are understood but carry no money.
 */
final class SbmParser implements SmsParser {
    private static final String SOURCE = "SBM";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String MPESA_REF = "([A-Z0-9]{8,12})";

    /** "to ********0123-NAME was successful at 27.11.2026 07:32:47" or, from a broken template, "at {TransTime}". */
    private static final Pattern WITHDRAWAL = insensitive(
            "^(?:Dear Customer, ?)?Your M-?PESA withdrawal of KES ?" + AMOUNT + " to (\\S{0,30}?\\d)-(.{1,80}?) was successful at "
                    + "(?:(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))?|\\{TransTime\\})\\.? M-?PESA ref:? ?"
                    + MPESA_REF + "\\b");
    private static final Pattern WITHDRAWAL_FAILED = insensitive(
            "^(?:Dear Customer, ?)?Your M-?PESA withdrawal of KES ?" + AMOUNT + " to .{1,120}? is failed\\b");
    private static final Pattern SENT_TO_MPESA = insensitive(
            "^Dear ([^,]{1,60}), ?(.{1,80}?) has sent you KES\\.? ?" + AMOUNT + " to your M-?PESA\\.? Ref number:? ?"
                    + MPESA_REF + "\\b");
    private static final Pattern POS = insensitive(
            "^Dear ([^,]{1,60}), ?POS purchase of ([A-Z]{3})\\.? ?" + AMOUNT + " has been made on your card (\\d[\\d*]{6,22}(\\d{4})) "
                    + "at (.{1,80}?) on (\\d{4})-(\\d{1,2})-(\\d{1,2}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\b");
    private static final Pattern PESALINK_OUT = insensitive(
            "^Pesalink Send To Account of KES ?" + AMOUNT + " has been processed to (.{1,80}?) Acc\\.? ?[*xX]*(\\d{2,20}) "
                    + "(.{1,40}?)\\.? Ref ID:? ?([A-Z0-9]{6,30})\\b");
    private static final Pattern MPESA_DEPOSIT = insensitive(
            "^Your M-?Pesa payment of KES ?" + AMOUNT + " to (\\d{4,20}) was successful on (\\d{1,2})/(\\d{1,2})/(\\d{2,4}) "
                    + "(\\d{1,2}):(\\d{2}) ?([AP]M)\\.? M-?Pesa Ref:? ?" + MPESA_REF + "\\b");

    /** A reference SBM fills in when it has none: "UEJ0000000". */
    private static final Pattern PLACEHOLDER_REF = Pattern.compile("^[A-Z0-9]{0,4}0{6,}$", Pattern.CASE_INSENSITIVE);
    /** SBM_INFO promotions all close with an opt-out code. */
    private static final Pattern OPT_OUT = Pattern.compile("\\bSTOP\\*?\\d");
    private static final Pattern DECLINED = insensitive("\\btransaction\\b.{0,60}\\bwas declined\\b");
    /** An amount: a message with one that isn't recognised above stays unknown rather than being called a notice. */
    private static final Pattern MONEY = insensitive("\\b(?:KES|KSH|USD|EUR|GBP)\\.? ?\\d");
    private static final Pattern NOTICE = insensitive(
            "\\bOTP\\b|Mfukoni|password|\\bPIN\\b|Debit Card|card activation|Beneficiary .{1,80}? has been added"
                    + "|maintenance|branches will be closed|WhatsApp|Welcome to SBM|services have been restored"
                    + "|system downtime|security matters|cares about your security|Customer Service Week|Mazingira Day"
                    + "|Mashujaa Day|Online Banking access");

    private static final Pattern FORMAT_CHARS = Pattern.compile("\\p{Cf}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");

    static {
        // Pay the one-off costs (time zone rules, regex and number classes) when the parser is created,
        // not on the first message, where they take tens of milliseconds on a cold start.
        new SbmParser().read("Your MPESA withdrawal of KES 1 to 07-A B was successful at 01.01.2026 00:00. MPESA ref A000000001", 0);
    }

    @Override public Reading read(String text, long received) {
        if (text == null) return Reading.UNKNOWN;
        try {
            String body = SPACES.matcher(FORMAT_CHARS.matcher(text).replaceAll("")).replaceAll(" ").trim();
            if (body.isEmpty() || body.length() > 4000) return Reading.UNKNOWN;
            Reading reading = money(body, received);
            if (reading != null) return reading;
            if (WITHDRAWAL_FAILED.matcher(body).find() || DECLINED.matcher(body).find() || OPT_OUT.matcher(body).find()) {
                return Reading.info();
            }
            if (MONEY.matcher(body).find()) return Reading.UNKNOWN;
            return NOTICE.matcher(body).find() ? Reading.info() : Reading.UNKNOWN;
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }

    private static Reading money(String body, long received) {
        Matcher m = WITHDRAWAL.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(1));
            String name = Names.pretty(m.group(3).trim());
            String reference = m.group(10).toUpperCase(Locale.ROOT);
            boolean stated = m.group(4) != null;
            long time = stated ? time(m.group(6), m.group(5), m.group(4), m.group(7), m.group(8), m.group(9), null) : received;
            // A broken template (no time, a placeholder reference) comes with an "is failed" message
            // and no M-PESA receipt: a failed attempt, not money that moved.
            if (!stated || PLACEHOLDER_REF.matcher(reference).matches()) return Reading.info();
            return move(Fact.move(SOURCE, reference, time, name, cents, 0, "transfer", Categories.UNCATEGORIZED)
                    .withReceipt(name, "M-PESA ref", false));
        }
        m = SENT_TO_MPESA.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(3));
            if (cents <= 0) return null;
            return Reading.of(Fact.echo(Fact.Echo.OWN, SOURCE, m.group(4).toUpperCase(Locale.ROOT), received,
                    Names.pretty(m.group(2).trim()), cents).withHolder(m.group(1).trim()));
        }
        m = POS.matcher(body);
        if (m.find()) {
            String currency = m.group(2).toUpperCase(Locale.ROOT);
            BigDecimal amount = new BigDecimal(m.group(3).replace(",", ""));
            long cents = Fx.toKes(currency, amount);
            if (cents <= 0) return null;
            long time = time(m.group(7), m.group(8), m.group(9), m.group(10), m.group(11), m.group(12), null);
            String merchant = Merchants.clean(m.group(6));
            Fact fact = Fact.move(SOURCE, Fact.synthetic(SOURCE, time, cents, merchant), time, merchant, cents, 0,
                    "expense", Categories.guess(merchant, "expense"))
                    .withAccount("Card ··" + m.group(5)).withHolder(holder(m.group(1)));
            if (!currency.equals("KES") && !currency.equals("KSH")) fact = fact.withOriginal(currency + " " + m.group(3), true);
            return move(fact);
        }
        m = PESALINK_OUT.matcher(body);
        if (m.find()) {
            long cents = cents(m.group(1));
            String account = m.group(3);
            String payee = Names.pretty(m.group(2).trim()) + " (" + bank(m.group(4)) + " ··"
                    + account.substring(Math.max(0, account.length() - 4)) + ")";
            return move(Fact.move(SOURCE, m.group(5).toUpperCase(Locale.ROOT), received, payee, cents, 0, "transfer",
                    Categories.UNCATEGORIZED).withReceipt(m.group(2), "PesaLink", true));
        }
        m = MPESA_DEPOSIT.matcher(body);
        if (m.find()) {
            long time = time(m.group(5), m.group(4), m.group(3), m.group(6), m.group(7), null, m.group(8));
            return move(Fact.move(SOURCE, m.group(9).toUpperCase(Locale.ROOT), time, "M-PESA", cents(m.group(1)), 0,
                    "transfer", Categories.OTHER));
        }
        return null;
    }

    private static Reading move(Fact fact) {
        return fact.cents() > 0 && fact.time() > 0 ? Reading.of(fact) : null;
    }

    /** "I M Bank" reads as "I&M", "Equity Bank" as "Equity". */
    private static String bank(String name) {
        String bank = name.trim().replaceAll("(?i)\\s*\\b(?:Bank|Ltd|Limited|Kenya|PLC)\\b\\.?", "").trim();
        if (bank.matches("(?i)I ?(?:&|and)? ?M")) return "I&M";
        return bank.isEmpty() ? name.trim() : bank;
    }

    /** The name after "Dear", unless it's the generic "Customer". */
    private static String holder(String name) {
        String trimmed = name.trim();
        return trimmed.equalsIgnoreCase("Customer") ? null : trimmed;
    }

    private static long time(String year, String month, String day, String hour, String minute, String second,
                             String period) {
        int y = Integer.parseInt(year);
        if (y < 100) y += 2000;
        int h = Integer.parseInt(hour);
        if (period != null) {
            if (h < 1 || h > 12) throw new DateTimeException("Invalid clock hour");
            h = h % 12 + (period.equalsIgnoreCase("PM") ? 12 : 0);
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
