package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** The budget on this phone: its period settings, its plans in the ledger, and the money they track. */
final class Budgets {
    static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final String CYCLE = "budget_cycle";
    private static final String START_DAY = "budget_start_day";
    private static final String ANCHOR = "budget_anchor";
    private static final String LENGTH = "budget_length";
    private static final String OFF = "budget_off";

    private Budgets() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE);
    }

    static LocalDate today() {
        return LocalDate.now(NAIROBI);
    }

    /** True once a budget is planned, unless it's been turned off. */
    static boolean on(Context context) {
        return !prefs(context).getBoolean(OFF, false) && Ledger.open(context).hasBudget();
    }

    static void setOff(Context context, boolean off) {
        prefs(context).edit().putBoolean(OFF, off).apply();
    }

    static boolean off(Context context) {
        return prefs(context).getBoolean(OFF, false);
    }

    static Budget.Cycle cycle(Context context) {
        SharedPreferences prefs = prefs(context);
        if ("days".equals(prefs.getString(CYCLE, "month"))) {
            return Budget.Cycle.days(LocalDate.ofEpochDay(prefs.getLong(ANCHOR, today().toEpochDay())), prefs.getInt(LENGTH, 7));
        }
        return Budget.Cycle.month(prefs.getInt(START_DAY, 1));
    }

    static void setCycle(Context context, Budget.Cycle cycle) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (cycle.monthly()) edit.putString(CYCLE, "month").putInt(START_DAY, cycle.startDay());
        else edit.putString(CYCLE, "days").putLong(ANCHOR, cycle.anchor()).putInt(LENGTH, cycle.length());
        edit.apply();
        BudgetAlerts.restart(context, cycle.at(today()));
    }

    static Budget.Plan plan(Context context, Budget.Period period) {
        return Budget.Plan.of(Ledger.open(context).budget(period.start().toEpochDay()));
    }

    /** True when this period has a plan of its own or one carried forward from an earlier period. */
    static boolean planned(Context context, Budget.Period period) {
        return !Ledger.open(context).budget(period.start().toEpochDay()).isEmpty();
    }

    static void save(Context context, Budget.Period period, Budget.Plan plan) {
        Ledger.open(context).saveBudget(period.start().toEpochDay(), plan.rows());
    }

    static List<Budget.Deposit> deposits(Ledger ledger) {
        List<Budget.Deposit> result = new ArrayList<>();
        for (Ledger.Funding funding : ledger.funding()) result.add(new Budget.Deposit(funding.time(), funding.cents(), funding.reference()));
        return result;
    }

    /** What the saving rule set aside in a period, so the savings goal can start from it. */
    static long ruleSetAside(SavingPlan rule, List<Entry> entries, Budget.Period period) {
        if (!rule.active()) return 0;
        long total = 0;
        for (Entry entry : entries) {
            if (period.contains(Budget.day(entry.time(), NAIROBI))) total += rule.contribution(entry);
        }
        return total;
    }

    /**
     * "KSh 1,200 left in Dining" for the note after a payment is filed, or null when there's no
     * budget or the category isn't in it.
     */
    static String afterPayment(Context context, Entry saved) {
        try {
            if (!saved.kind().equals("expense") || !on(context)) return null;
            Budget.Period period = cycle(context).at(today());
            if (!period.contains(Budget.day(saved.time(), NAIROBI))) return null;
            Budget.Plan plan = plan(context, period);
            if (!plan.lines().containsKey(saved.category()) && plan.parentOf(saved.category()) == null) return null;
            Ledger ledger = Ledger.open(context);
            Budget.Actuals actuals = Budget.actuals(ledger.entries(), deposits(ledger), period, NAIROBI);
            return Budget.afterPayment(saved.category(), plan, actuals, period, today());
        } catch (RuntimeException unavailable) {
            // The payment is filed either way; the note is a nicety.
            return null;
        }
    }
}
