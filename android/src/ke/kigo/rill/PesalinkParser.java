package ke.kigo.rill;

import java.util.regex.Pattern;

/**
 * PesaLink's own notices ("KES 30,000 sent to ... A/C ****4410", "... received from ... into A/C ...").
 * The banks at either end send their own alerts for the same money, and those carry the movement, so
 * in v1 these are understood but add nothing.
 */
final class PesalinkParser implements SmsParser {
    private static final String AMOUNT = "(?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?";
    private static final Pattern SENT = Pattern.compile(
            "^KES ?" + AMOUNT + " sent to .{1,100}? A/C [\\d*]{2,30}\\.", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECEIVED = Pattern.compile(
            "^KES ?" + AMOUNT + " received from .{1,100}? into A/C [\\d*]{2,30}\\.", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANY_AMOUNT = Pattern.compile("\\b(?:KES|KSH)\\.? ?\\d", Pattern.CASE_INSENSITIVE);

    @Override public Reading read(String text, long received) {
        if (text == null) return Reading.UNKNOWN;
        try {
            String body = text.replaceAll("\\p{Cf}", "").replaceAll("[\\s\\p{Z}]+", " ").trim();
            if (SENT.matcher(body).find() || RECEIVED.matcher(body).find()) return Reading.info();
            // Anything else with no amount is a notice; with an amount it's something Rill should learn.
            return ANY_AMOUNT.matcher(body).find() ? Reading.UNKNOWN : Reading.info();
        } catch (RuntimeException malformed) {
            return Reading.UNKNOWN;
        }
    }
}
