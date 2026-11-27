package ke.kigo.rill;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

final class Money {
    private Money() {}

    /** "KSh 1,205.50", or "KSh 1,200" for whole shillings. */
    static String format(long cents) {
        return "KSh " + plain(cents);
    }

    static String plain(long cents) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.ENGLISH);
        boolean whole = cents % 100 == 0;
        format.setMinimumFractionDigits(whole ? 0 : 2);
        format.setMaximumFractionDigits(whole ? 0 : 2);
        return format.format(BigDecimal.valueOf(cents, 2));
    }
}
