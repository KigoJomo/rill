package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;
import java.util.Set;

/**
 * The saving rule. {@code recovered} are payments found in old messages after an update taught Rill
 * to read them ("source:reference"): the rule applies from the update on, so they set nothing aside.
 */
record SavingPlan(String mode, int value, int cap, int batch, boolean ziidi, long start, Set<String> recovered) {
    SavingPlan(String mode, int value, int cap, int batch, boolean ziidi, long start) {
        this(mode, value, cap, batch, ziidi, start, Set.of());
    }

    static final int ETICA_MINIMUM = 100;
    static final String PREFS = "plan";

    static SavingPlan load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new SavingPlan(prefs.getString("mode", "Percentage"), prefs.getInt("value", 10), prefs.getInt("cap", 50),
            prefs.getInt("batch", 100), prefs.getBoolean("ziidi", false), prefs.getLong("start", 0),
            Ledger.open(context).recovered());
    }

    boolean active() { return start > 0; }

    long contribution(Entry entry) {
        if (!active() || entry.time() < start || !entry.kind().equals("expense")
                || recovered.contains(entry.source() + ":" + entry.reference())
                || (ziidi && entry.source().equals("M-PESA"))) {
            return 0;
        }
        long limit = cap * 100L;
        return switch (mode) {
            case "Fixed amount" -> Math.min(value * 100L, limit);
            case "Round-up" -> Roundups.contribution(entry, value, cap, ziidi);
            default -> Math.min(limit, (entry.cents() / 100) * value + (entry.cents() % 100) * value / 100);
        };
    }

    long pending(List<Entry> entries, List<Ledger.Funding> funding) {
        if (!active()) return 0;
        long funded = 0;
        for (Ledger.Funding deposit : funding) funded += deposit.cents();
        if (mode.equals("Round-up")) {
            List<Entry> counted = recovered.isEmpty() ? entries
                    : entries.stream().filter(entry -> !recovered.contains(entry.source() + ":" + entry.reference())).toList();
            return Roundups.pending(counted, value, cap, ziidi, funded, start);
        }
        long total = -funded;
        for (Entry entry : entries) total += contribution(entry);
        return Math.max(0L, total);
    }
}
