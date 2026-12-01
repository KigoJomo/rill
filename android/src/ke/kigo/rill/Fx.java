package ke.kigo.rill;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/**
 * Rough shillings for a card purchase in another currency, when the alert doesn't say what it cost
 * in KES. Card rates include the bank's margin, so these sit a little above the market rate. Entries
 * using them are marked as estimates, and an exact figure (from a balance) replaces them.
 */
final class Fx {
    private static final Map<String, BigDecimal> KES_PER_UNIT = Map.of(
            "USD", new BigDecimal("135.00"), "EUR", new BigDecimal("148.00"), "GBP", new BigDecimal("172.00"));

    private Fx() {}

    /** Cents of KES, or -1 for a currency Rill has no rate for. */
    static long toKes(String currency, BigDecimal amount) {
        String code = currency.toUpperCase(Locale.ROOT);
        if (code.equals("KES") || code.equals("KSH")) return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        BigDecimal rate = KES_PER_UNIT.get(code);
        if (rate == null) return -1;
        return amount.multiply(rate).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    static boolean known(String currency) {
        String code = currency.toUpperCase(Locale.ROOT);
        return code.equals("KES") || code.equals("KSH") || KES_PER_UNIT.containsKey(code);
    }
}
