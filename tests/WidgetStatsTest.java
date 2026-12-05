package ke.kigo.rill;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
public final class WidgetStatsTest {
    public static void main(String[] args) {
        ZoneId zone = ZoneId.of("Africa/Nairobi");
        LocalDate today = LocalDate.of(2026, 12, 5);
        long start = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Entry> entries = List.of(
            e("Cash", "old", start-1, 90000, 0, "expense"),
            e("Cash", "first", start, 10000, 500, "expense"),
            e("Cash", "last", end-1, 20000, 0, "expense"),
            e("Cash", "next", end, 80000, 0, "expense"),
            e("M-PESA", "move", start+1, 70000, 1000, "transfer"),
            e("Bank", "move", start+2, 70000, 1000, "transfer"),
            e("Bank", "salary", start+3, 500000, 0, "income"));
        if (WidgetStats.todaySpent(entries, today, zone) != 31500) throw new AssertionError("Day/fees/transfer echo");
        if (!WidgetStats.compact(99999).equals("999")) throw new AssertionError("Small amount");
        if (!WidgetStats.compact(629000).equals("6.3K")) throw new AssertionError("Rounded thousands");
        if (!WidgetStats.compact(100000000).equals("1M")) throw new AssertionError("Millions");
        if (!WidgetStats.compact(99995000).equals("1M")) throw new AssertionError("Rounded unit boundary");
        System.out.println("WidgetStatsTest passed");
    }
    private static Entry e(String source, String ref, long time, long cents, long fee, String kind) {
        return new Entry(source, ref, time, "Demo", cents, fee, kind, "Other");
    }
}
