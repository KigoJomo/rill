package ke.kigo.rill;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
/** Same cents and Nairobi day boundaries as the app. */
final class WidgetStats {
    static long todaySpent(List<Entry> entries, LocalDate today, ZoneId zone) {
        long from = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long until = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long spent = 0;
        java.util.Set<String> mpesa = new java.util.HashSet<>();
        for (Entry e : entries)
            if (e.time() >= from && e.time() < until && e.source().equals("M-PESA")) mpesa.add(e.reference());
        for (Entry e : entries) {
            if (e.time() < from || e.time() >= until) continue;
            if (!e.source().equals("M-PESA") && e.kind().equals("transfer") && mpesa.contains(e.reference())) continue;
            spent += e.feeCents();
            if (e.kind().equals("expense")) spent += e.cents();
        }
        return spent;
    }
    /** Abbreviated shillings, rounded to one decimal for one-cell widgets; accessibility retains the exact amount. */
    static String compact(long cents) {
        long value = Math.max(0, cents) / 100;
        if (value < 1000) return Long.toString(value);
        long unit = value >= 999_950 ? 1_000_000 : 1000;
        long tenths = (value + unit / 20) / (unit / 10);
        long fraction = tenths % 10;
        return (tenths / 10) + (fraction == 0 ? "" : "." + fraction) + (unit == 1000 ? "K" : "M");
    }
}
