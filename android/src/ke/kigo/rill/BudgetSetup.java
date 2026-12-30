package ke.kigo.rill;

import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * A first budget, one thing at a time: choose something you spend on, say how much, then choose
 * another or finish and see it add up. Past payments, when there are any, suggest the amounts.
 */
final class BudgetSetup {
    private enum Page { PICK, ASK, TOTAL }

    /** What most people spend on, for the first tiles when there are no past payments to go by. */
    private static final List<String> EVERYDAY = List.of("Groceries", "Rent", "Transport", "Airtime", "Bills", "Dining", "Family", "Shopping");

    private final MainActivity host;
    private final Onboarding steps;
    private final Budget.Cycle cycle;
    private final Budget.Period period;
    private final Map<String, Long> suggested, averages, soFar;
    /** What's in the budget so far, in the order it was added. */
    private final Map<String, Long> added = new LinkedHashMap<>();
    private Page page = Page.PICK, askedFrom = Page.PICK;
    private String asking;
    /** The amount on screen before it's added, or -1 when they haven't been asked yet. */
    private long draft = -1;
    /** Goes up with every move, so each page slides in even when it's the same kind as the last. */
    private int moves;
    private String justAdded;
    /** Whether they've opened the full list, and how far down it they were. */
    private boolean everything;
    private int scrolled;

    BudgetSetup(MainActivity host, Onboarding steps) {
        this.host = host;
        this.steps = steps;
        cycle = Budgets.cycle(host);
        period = cycle.at(Budgets.today());
        List<Entry> entries = host.ledger.entries();
        List<Budget.Deposit> deposits = Budgets.deposits(host.ledger);
        suggested = host.suggestedPlan(entries, SavingPlan.load(host), cycle, Budgets.today()).lines();
        averages = Budget.averages(entries, deposits, cycle, Budgets.today(), Budgets.NAIROBI);
        soFar = Budget.actuals(entries, deposits, period, Budgets.NAIROBI).spent();
    }

    /** Keeps their answers through a turn of the phone. */
    void save(Bundle state) {
        state.putString("budgetPage", page.name());
        state.putString("budgetAskedFrom", askedFrom.name());
        state.putString("budgetAsking", asking);
        state.putLong("budgetDraft", draft);
        state.putBoolean("budgetEverything", everything);
        state.putStringArrayList("budgetNames", new ArrayList<>(added.keySet()));
        state.putLongArray("budgetAmounts", added.values().stream().mapToLong(Long::longValue).toArray());
    }

    void restore(Bundle state) {
        page = Page.valueOf(state.getString("budgetPage"));
        askedFrom = Page.valueOf(state.getString("budgetAskedFrom"));
        asking = state.getString("budgetAsking");
        draft = state.getLong("budgetDraft");
        everything = state.getBoolean("budgetEverything");
        List<String> names = state.getStringArrayList("budgetNames");
        long[] amounts = state.getLongArray("budgetAmounts");
        for (int i = 0; i < names.size(); i++) added.put(names.get(i), amounts[i]);
    }

    int page() { return moves; }

    boolean canGoBack() { return page != Page.PICK; }

    void back() {
        page = page == Page.ASK ? askedFrom : Page.PICK;
        moves++;
    }

    private void go(Page to) {
        page = to;
        moves++;
        steps.show();
    }

    private void ask(String name) {
        askedFrom = page;
        asking = name;
        draft = -1;
        go(Page.ASK);
    }

    void build(LinearLayout body, LinearLayout actions) {
        switch (page) {
            case PICK -> pick(body, actions);
            case ASK -> ask(body, actions, asking);
            case TOTAL -> total(body, actions);
        }
        justAdded = null;
    }

    private boolean tall() { return host.getResources().getConfiguration().screenHeightDp >= 760; }

    private String every() { return cycle.monthly() ? "a month" : "every " + cycle.length() + " days"; }

    /** Every category in an order that never changes as they go: what they spend most on, then everyday ones. */
    private List<String> choices() {
        List<String> all = CustomCategories.all(host);
        LinkedHashSet<String> names = new LinkedHashSet<>(suggested.keySet());
        names.addAll(EVERYDAY);
        names.retainAll(all);
        names.addAll(all);
        return new ArrayList<>(names);
    }

    // ---- Choose one

    private void pick(LinearLayout body, LinearLayout actions) {
        boolean first = added.isEmpty();
        steps.heading(body, first ? "What do you spend on?" : "Add another?", first ? "Choose one to start." : null);
        host.gap(body, 20);
        List<String> names = choices();
        int few = EVERYDAY.size();
        tiles(body, everything ? names : names.subList(0, few));
        if (!everything) {
            TextView all = host.text(null, "See all categories", 16, host.p.muted(), true);
            all.setGravity(Gravity.CENTER);
            Drawable down = host.getDrawable(R.drawable.ic_chevron_down).mutate();
            down.setTint(host.p.muted());
            down.setBounds(0, 0, host.dp(20), host.dp(20));
            all.setCompoundDrawablesRelative(null, null, down, null);
            all.setCompoundDrawablePadding(host.dp(6));
            all.setPadding(host.dp(20), 0, host.dp(16), 0);
            host.clickable(all, () -> {
                everything = true;
                body.removeView(all);
                int from = body.getChildCount();
                tiles(body, names.subList(few, names.size()));
                for (int i = from; i < body.getChildCount(); i++) {
                    View row = body.getChildAt(i);
                    row.setAlpha(0f);
                    row.setTranslationY(host.dp(14));
                    row.animate().alpha(1f).translationY(0).setStartDelay(40L * (i - from)).setDuration(280).start();
                }
            }, 26);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, host.dp(52));
            at.gravity = Gravity.CENTER_HORIZONTAL;
            body.addView(all, at);
        }
        if (!first) {
            running(actions, sum());
            steps.button(actions, "Finish", () -> {
                scrolled = 0;
                go(Page.TOTAL);
            });
        }
        // Back where they were in the full list, not at its top.
        int back = scrolled;
        if (back > 0) body.post(() -> ((ScrollView) body.getParent()).scrollTo(0, back));
    }

    private void tiles(LinearLayout body, List<String> names) {
        for (int i = 0; i < names.size(); i += 2) {
            LinearLayout row = new LinearLayout(host);
            row.setClipChildren(false);
            row.addView(tile(body, names.get(i)), new LinearLayout.LayoutParams(0, -1, 1));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -1, 1);
            right.setMarginStart(host.dp(12));
            row.addView(i + 1 < names.size() ? tile(body, names.get(i + 1)) : new View(host), right);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, host.dp(tall() ? 92 : 76));
            at.bottomMargin = host.dp(12);
            body.addView(row, at);
        }
    }

    /** One category. Once it's in the budget it takes its colour and shows its amount; tapping changes it. */
    private View tile(LinearLayout body, String name) {
        Long cents = added.get(name);
        int tint = host.p.tint(name);
        LinearLayout tile = new LinearLayout(host);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(host.dp(16), 0, host.dp(10), 0);
        tile.setBackground(host.rounded(cents != null ? (tint & 0x00ffffff) | 0x40000000 : host.p.surface(), cents != null ? tint : 0, 24));
        ImageView icon = new ImageView(host);
        icon.setImageResource(Icons.category(name));
        icon.setColorFilter(tint);
        LinearLayout.LayoutParams iconAt = new LinearLayout.LayoutParams(host.dp(26), host.dp(26));
        iconAt.setMarginEnd(host.dp(12));
        tile.addView(icon, iconAt);
        LinearLayout words = host.column();
        words.addView(line(name, 16, true), new LinearLayout.LayoutParams(-1, host.dp(26)));
        if (cents != null) words.addView(line(Money.format(cents), 14, false), new LinearLayout.LayoutParams(-1, host.dp(22)));
        tile.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        tile.setContentDescription(cents != null ? name + ", " + Money.format(cents) + ". Change" : name);
        host.clickable(tile, () -> {
            // One choice a visit, however many fingers.
            if (page != Page.PICK) return;
            tile.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            scrolled = ((ScrollView) body.getParent()).getScrollY();
            ask(name);
        }, 24);
        if (name.equals(justAdded)) {
            tile.setScaleX(0.86f);
            tile.setScaleY(0.86f);
            tile.animate().scaleX(1f).scaleY(1f).setStartDelay(180).setDuration(420).setInterpolator(new OvershootInterpolator(2.4f)).start();
        }
        return tile;
    }

    /** One line that shrinks to fit its tile, for long names and large text. */
    private TextView line(String words, int size, boolean bold) {
        TextView line = host.text(null, words, size, host.p.ink(), bold);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setIncludeFontPadding(false);
        line.setMaxLines(1);
        line.setAutoSizeTextTypeUniformWithConfiguration(7, size, 1, TypedValue.COMPLEX_UNIT_SP);
        return line;
    }

    private TextView running(LinearLayout actions, long cents) {
        TextView total = host.text(null, "Total so far " + Money.format(cents), 15, host.p.muted(), false);
        total.setGravity(Gravity.CENTER);
        total.setPadding(0, 0, 0, host.dp(12));
        actions.addView(total, new LinearLayout.LayoutParams(-1, -2));
        return total;
    }

    // ---- How much for it

    private void ask(LinearLayout body, LinearLayout actions, String name) {
        FrameLayout disc = new FrameLayout(host);
        disc.setBackground(host.rounded(host.p.tint(name), 0, 28));
        ImageView icon = new ImageView(host);
        icon.setImageResource(Icons.category(name));
        icon.setColorFilter(0xffffffff);
        disc.addView(icon, new FrameLayout.LayoutParams(host.dp(26), host.dp(26), Gravity.CENTER));
        disc.setScaleX(0.4f);
        disc.setScaleY(0.4f);
        disc.animate().scaleX(1f).scaleY(1f).setStartDelay(80).setDuration(460).setInterpolator(new OvershootInterpolator(2.4f)).start();
        body.addView(disc, new LinearLayout.LayoutParams(host.dp(56), host.dp(56)));
        host.gap(body, 14);
        long average = averages.getOrDefault(name, 0L), spent = soFar.getOrDefault(name, 0L);
        TextView title = steps.heading(body, name, average > 0 && average >= spent ? "You usually spend about " + Money.format(average / 100 * 100) + " " + every() + "."
                : spent > 0 ? "You’ve spent " + Money.format(spent / 100 * 100) + (cycle.monthly() ? " this month." : " so far.") : "How much " + every() + "?");
        title.setSingleLine();
        host.gap(body, 8);

        boolean isNew = !added.containsKey(name);
        long others = sum() - (isNew ? 0 : added.get(name));
        long start = draft >= 0 ? draft : isNew ? suggested.getOrDefault(name, 0L) : added.get(name);
        long[] cents = {start}, shownTotal = {others + start};
        TextView total = running(actions, shownTotal[0]);
        TextView done = host.pillButton("", true, () -> {
            if (cents[0] > 0) added.put(name, cents[0]);
            else added.remove(name);
            justAdded = isNew ? name : null;
            go(askedFrom == Page.TOTAL && !added.isEmpty() ? Page.TOTAL : Page.PICK);
        });
        LongConsumer changed = value -> {
            cents[0] = draft = value;
            count(total, shownTotal[0], others + value, 260, sum -> "Total so far " + Money.format(sum));
            shownTotal[0] = others + value;
            boolean ready = value > 0 || !isNew;
            done.setText(!ready ? "Set an amount" : value <= 0 ? "Remove" : isNew ? "Add to budget" : "Save");
            done.setEnabled(ready);
            done.setAlpha(ready ? 1f : 0.45f);
        };
        MainActivity.AmountEntry entry = host.new AmountEntry(name + " amount", "KSh " + every(), start, true, changed);
        host.gap(body, tall() ? 56 : 16);
        body.addView(entry.view, new LinearLayout.LayoutParams(-1, -2));
        host.gap(body, tall() ? 28 : 8);
        LinearLayout picks = new LinearLayout(host);
        picks.setGravity(Gravity.CENTER);
        int[] offers = name.equals("Rent") ? new int[]{5_000, 10_000, 20_000} : new int[]{500, 1_000, 3_000};
        for (int offer : offers) {
            picks.addView(host.suggestion(Money.plain(offer * 100L), () -> entry.set(offer * 100L)), new LinearLayout.LayoutParams(-2, -2));
        }
        body.addView(picks, new LinearLayout.LayoutParams(-1, -2));
        actions.addView(done, new LinearLayout.LayoutParams(-1, host.dp(56)));
        changed.accept(start);
    }

    // ---- What it comes to

    private void total(LinearLayout body, LinearLayout actions) {
        steps.heading(body, cycle.monthly() ? "Your monthly budget" : "Your budget", null);
        host.gap(body, 12);
        LinearLayout card = steps.shortCard(body);
        steps.caption(card, "Spend up to", 15);
        host.gap(card, 4);
        TextView figure = steps.figure(card, "");
        count(figure, 0, sum(), 900, Money::format);
        host.gap(body, 14);

        LinearLayout bar = new LinearLayout(host);
        LinearLayout list = host.column();
        list.setBackground(host.rounded(host.p.surface(), 0, 24));
        list.setPadding(host.dp(18), host.dp(8), host.dp(18), host.dp(8));
        for (Map.Entry<String, Long> line : added.entrySet()) {
            String name = line.getKey();
            long cents = line.getValue();
            View part = new View(host);
            part.setBackground(host.rounded(host.p.tint(name), 0, 5));
            LinearLayout.LayoutParams share = new LinearLayout.LayoutParams(0, host.dp(10), cents);
            if (bar.getChildCount() > 0) share.setMarginStart(host.dp(3));
            bar.addView(part, share);
            part.setPivotX(0);
            part.setScaleX(0f);
            part.animate().scaleX(1f).setStartDelay(200 + 110L * bar.getChildCount()).setDuration(420).setInterpolator(new DecelerateInterpolator(2f)).start();

            LinearLayout row = new LinearLayout(host);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(host.dp(52));
            ImageView icon = new ImageView(host);
            icon.setImageResource(Icons.category(name));
            icon.setColorFilter(host.p.tint(name));
            LinearLayout.LayoutParams iconAt = new LinearLayout.LayoutParams(host.dp(22), host.dp(22));
            iconAt.setMarginEnd(host.dp(14));
            row.addView(icon, iconAt);
            TextView label = host.text(null, name, 16, host.p.ink(), false);
            label.setSingleLine();
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(host.text(null, Money.format(cents), 16, host.p.ink(), true));
            host.clickable(row, () -> ask(name), 12);
            row.setAlpha(0f);
            row.setTranslationY(host.dp(14));
            row.animate().alpha(1f).translationY(0).setStartDelay(260 + 90L * list.getChildCount()).setDuration(320).start();
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        body.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        host.gap(body, 14);
        body.addView(list, new LinearLayout.LayoutParams(-1, -2));
        steps.button(actions, "Set budget", () -> {
            // Only what they were asked: income and a savings goal are theirs to add in Budget.
            Budgets.save(host, period, new Budget.Plan(0, 0, new LinkedHashMap<>(added)));
            Budgets.setOff(host, false);
            steps.budgeted();
        });
        if (added.size() < choices().size()) steps.second(actions, "Add another category", () -> go(Page.PICK));
    }

    private long sum() {
        long total = 0;
        for (long cents : added.values()) total += cents;
        return total;
    }

    private interface Words { String of(long cents); }

    private static void count(TextView view, long from, long to, int ms, Words words) {
        if (view.getTag() instanceof ValueAnimator running) running.cancel();
        if (from == to || !ValueAnimator.areAnimatorsEnabled()) { view.setText(words.of(to)); return; }
        ValueAnimator counting = ValueAnimator.ofFloat(0f, 1f).setDuration(ms);
        counting.setInterpolator(new DecelerateInterpolator(2f));
        counting.addUpdateListener(a -> {
            float done = (float) a.getAnimatedValue();
            view.setText(words.of(done >= 1f ? to : (from + (long) ((to - from) * (double) done)) / 100 * 100));
        });
        view.setTag(counting);
        counting.start();
    }
}
