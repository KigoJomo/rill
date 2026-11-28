package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bank SMS alerts. Each bank words its alerts differently, so each has its own strict pattern;
 * anything that doesn't match is ignored rather than guessed at. Every alert here is money moved
 * from a bank account to M-PESA, so it's recorded as a transfer under the bank, keyed by the M-PESA
 * reference so it lines up with M-PESA's own receipt for the same money.
 */
final class BankParser {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String AMOUNT = "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)";
    private static final String REF = "([A-Z0-9]{8,12})";

    private static final Pattern IM = insensitive(
            "Bank to M-?PESA transfer of KES\\s*" + AMOUNT + "\\s+to\\s+.*?successfully processed\\.?\\s*"
                    + "Transaction Ref ID:\\s*\\S+?\\.?\\s+M-?PESA Ref ID:\\s*" + REF);
    private static final Pattern SBM = insensitive(
            "Your M-?PESA withdrawal of KES\\s*" + AMOUNT + "\\s+to\\s+.*?was successful at\\s+"
                    + "(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})\\s+(\\d{1,2}):(\\d{2})(?::\\d{2})?\\.?\\s+M-?PESA ref\\s+" + REF);
    private static final Pattern EQUITY = insensitive(
            "Your transaction of Kshs?\\.?\\s*" + AMOUNT + "\\s+has been credited to\\s+.*?Ref\\.\\s+\\S+?\\.?\\s+"
                    + "M-?PESA Ref\\.?\\s+" + REF + "\\s+on\\s+(\\d{1,2})/(\\d{1,2})/(\\d{4})\\s+at\\s+(\\d{1,2}):(\\d{2})");
    private static final Pattern KCB = insensitive(
            "\\b[A-Z0-9]{10,20}\\s+KES\\s*" + AMOUNT + "\\s+sent from\\s+\\S+\\s+to\\s+.*?\\s+on\\s+"
                    + "(\\d{4})-(\\d{1,2})-(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([AP]M)?\\.?\\s+"
                    + "Cost KES\\s*" + AMOUNT + ".*?M-?PESA REF:\\s*" + REF);

    private BankParser() {}

    /** The entry for a bank alert, or null if it isn't one Rill knows. {@code received} dates undated alerts. */
    static Entry parse(String text, long received) {
        if (text == null || text.length() > 2000) return null;
        String body = text.replaceAll("\\p{Cf}", "").replaceAll("[\\s\\p{Z}]+", " ").trim();
        try {
            Matcher m = IM.matcher(body);
            if (m.find()) return entry("I&M", m.group(2), received, m.group(1), 0);
            m = SBM.matcher(body);
            if (m.find()) {
                return entry("SBM", m.group(7), time(m.group(4), m.group(3), m.group(2), m.group(5), m.group(6), null),
                        m.group(1), 0);
            }
            m = EQUITY.matcher(body);
            if (m.find()) {
                return entry("Equity", m.group(2), time(m.group(5), m.group(4), m.group(3), m.group(6), m.group(7), null),
                        m.group(1), 0);
            }
            m = KCB.matcher(body);
            if (m.find()) {
                return entry("KCB", m.group(9), time(m.group(2), m.group(3), m.group(4), m.group(5), m.group(6), m.group(7)),
                        m.group(1), cents(m.group(8)));
            }
        } catch (ArithmeticException | DateTimeException | NumberFormatException malformed) {
            return null;
        }
        return null;
    }

    private static Entry entry(String bank, String mpesaReference, long time, String amount, long fee) {
        long cents = cents(amount);
        if (cents <= 0 || time <= 0) return null;
        return new Entry(bank, mpesaReference.toUpperCase(Locale.ROOT), time, "To M-PESA", cents, fee, "transfer", "Other");
    }

    private static long time(String year, String month, String day, String hour, String minute, String period) {
        int h = Integer.parseInt(hour);
        if (period != null) {
            if (h < 1 || h > 12) throw new DateTimeException("Invalid clock hour");
            h = h % 12 + (period.equalsIgnoreCase("PM") ? 12 : 0);
        }
        return LocalDateTime.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day), h,
                Integer.parseInt(minute)).atZone(NAIROBI).toInstant().toEpochMilli();
    }

    private static long cents(String amount) {
        return new BigDecimal(amount.replace(",", "")).movePointRight(2).longValueExact();
    }

    private static Pattern insensitive(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }
}
