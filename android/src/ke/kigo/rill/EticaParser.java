package ke.kigo.rill;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Etica Capital alerts (sender ETICALTD). In v1 Etica only echoes: a withdrawal from a fund to M-PESA
 * is told by M-PESA's own receipt, and Etica's "Your payment of ..." message links to it by the
 * M-PESA reference to say the money came from the owner's own fund. The earlier "processed a
 * withdrawal" note has no reference, and tokens and account notices carry no money.
 */
final class EticaParser implements SmsParser {
    private static final String SOURCE = "Etica";
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final Pattern FORMAT_CHARS = Pattern.compile("\\p{Cf}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");

    /** "Your payment of KES 1,400.00 to 07... - NAME from account 1234MA (EMMF - KES) has been processed successfully. Transaction ref: R" */
    private static final Pattern PAYMENT = insensitive(
            "^(?:Dear esteemed client, ?)?Your payment of KES ?" + AMOUNT + " to (\\S{1,20}) - (.{1,80}?) from account (\\S{1,30}) "
                    + "\\(([^)]{1,30})\\) has been processed successfully\\.? Transaction ref:? ?([A-Z0-9]{8,12})\\b");
    /** The note sent before the payment message, without a reference. */
    private static final Pattern WITHDRAWAL_NOTE = insensitive(
            "^(?:Dear esteemed client, ?)?Kindly note that we have processed a withdrawal of KES ?" + AMOUNT + " to M-?PESA\\b");
    private static final Pattern MONEY = insensitive("\\b(?:KES|KSH|USD)\\.? ?\\d");
    private static final Pattern NOTICE = insensitive(
            "\\bas your [a-z ]{1,40} code \\(token\\)|to verify your phone number in Etica|new device has logged into your Etica account"
                    + "|Etica password has been changed|incorrect PIN|you can invest to your .{1,40} account by making a bank deposit");

    static {
        // Pay the one-off regex and number class costs when the parser is created, not on the first message.
        new EticaParser().read("Your payment of KES 1.00 to 07 - A B from account 1 (A - KES) has been processed successfully. Transaction ref: A000000001", 0);
    }

    @Override public Reading read(String text, long received) {
        if (text == null) return Reading.UNKNOWN;
        try {
            String body = SPACES.matcher(FORMAT_CHARS.matcher(text).replaceAll("")).replaceAll(" ").trim();
            if (body.isEmpty() || body.length() > 4000) return Reading.UNKNOWN;
            Matcher m = PAYMENT.matcher(body);
            if (m.find()) {
                long cents = new BigDecimal(m.group(1).replace(",", "")).movePointRight(2).longValueExact();
                if (cents <= 0) return Reading.UNKNOWN;
                return Reading.of(Fact.echo(Fact.Echo.OWN, SOURCE, m.group(6).toUpperCase(Locale.ROOT), received, null, cents)
                        .withHolder(m.group(3).trim()));
            }
            if (WITHDRAWAL_NOTE.matcher(body).find()) return Reading.info();
            if (MONEY.matcher(body).find()) return Reading.UNKNOWN;
            return NOTICE.matcher(body).find() ? Reading.info() : Reading.UNKNOWN;
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }
}
