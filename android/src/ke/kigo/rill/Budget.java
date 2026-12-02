package ke.kigo.rill;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The budget: a plan for a period (what comes in, what you put away first, and what each kind of
 * spending may take) and how the period's real money compares with it, day by day. No Android
 * here, so it's tested off-device.
 */
final class Budget {
    private Budget() {}

    /** Plan rows that aren't categories. Category names never start with "@". */
    static final String INCOME = "@income";
    static final String SAVE = "@save";
    static final String FEES = "@fees";
    /** Marks a saved plan, so a plan with nothing in it still counts as one. */
    static final String MARKER = "@plan";

    /** Paid once a period, so being "ahead of pace" early on is normal for these. */
    private static final Set<String> FIXED = Set.of("Rent", "Bills", "Education", "Subscriptions", "Loans");

    static boolean fixed(String line) {
        return FIXED.contains(line);
    }

    static String name(String line) {
        return FEES.equals(line) ? "Fees" : line;
    }

    // ------------------------------------------------------------------ periods

    private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_SHORT = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);

    /** One budget period, both ends included. */
    record Period(LocalDate start, LocalDate end) {
        int days() { return (int) (end.toEpochDay() - start.toEpochDay() + 1); }

        boolean contains(LocalDate day) { return !day.isBefore(start) && !day.isAfter(end); }

        /** Days gone, today included: 0 before it starts, all of them once it's over. */
        int elapsed(LocalDate today) {
            if (today.isBefore(start)) return 0;
            if (today.isAfter(end)) return days();
            return (int) (today.toEpochDay() - start.toEpochDay() + 1);
        }

        /** Days still to come, today included. */
        int left(LocalDate today) { return days() - elapsed(today) + (contains(today) ? 1 : 0); }

        boolean calendarMonth() {
            return start.getDayOfMonth() == 1 && end.equals(start.withDayOfMonth(start.lengthOfMonth()));
        }

        /** "November 2026", "1–7 Dec" or "25 Nov – 24 Dec". */
        String label() {
            if (calendarMonth()) return start.format(MONTH_YEAR);
            if (start.getMonth() == end.getMonth() && start.getYear() == end.getYear()) {
                return start.getDayOfMonth() + "–" + end.format(DAY_MONTH);
            }
            return start.format(DAY_MONTH) + " – " + end.format(DAY_MONTH);
        }

        /** For a chart's axis: "Nov", or "25 Nov" when periods don't follow the calendar. */
        String shortLabel() {
            return calendarMonth() ? start.format(MONTH_SHORT) : start.format(DAY_MONTH);
        }
    }

    /**
     * How periods repeat: monthly from a day of the month (1 is the calendar month, 25 a payday
     * cycle), or every {@code length} days counted from {@code anchor}.
     */
    record Cycle(boolean monthly, int startDay, long anchor, int length) {
        static Cycle month(int startDay) {
            return new Cycle(true, Math.max(1, Math.min(28, startDay)), 0, 0);
        }

        static Cycle days(LocalDate anchor, int length) {
            return new Cycle(false, 1, anchor.toEpochDay(), Math.max(1, Math.min(366, length)));
        }

        Period at(LocalDate day) {
            if (monthly) {
                LocalDate start = day.getDayOfMonth() >= startDay ? day.withDayOfMonth(startDay)
                        : day.minusMonths(1).withDayOfMonth(startDay);
                return new Period(start, start.plusMonths(1).minusDays(1));
            }
            long index = Math.floorDiv(day.toEpochDay() - anchor, length);
            LocalDate start = LocalDate.ofEpochDay(anchor + index * length);
            return new Period(start, start.plusDays(length - 1));
        }

        Period next(Period period) { return at(period.end().plusDays(1)); }

        Period previous(Period period) { return at(period.start().minusDays(1)); }

        /** The period {@code offset} steps from the one holding {@code day}: -1 is the one before. */
        Period shift(LocalDate day, int offset) {
            Period period = at(day);
            for (int i = 0; i < offset; i++) period = next(period);
            for (int i = 0; i > offset; i--) period = previous(period);
            return period;
        }

        String describe() {
            if (monthly) return startDay == 1 ? "Calendar month" : "Monthly from the " + ordinal(startDay);
            if (length == 7) return "Every week";
            if (length == 14) return "Every 2 weeks";
            return "Every " + length + " days";
        }
    }

    static String ordinal(int day) {
        int tens = day % 100;
        String suffix = tens >= 11 && tens <= 13 ? "th" : switch (day % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return day + suffix;
    }

    // ------------------------------------------------------------------ plan

    /** Separates a line from one of its expected expenses in a stored row: "Bills" + ITEM + "Internet". */
    static final String ITEM = "\u001f";

    /**
     * A period's plan. {@code lines} maps a category (or {@link #FEES}) to what it may take.
     * {@code items} breaks a line down into the expenses you expect in it ("Internet", "Electricity"
     * in Bills); a line with items is their sum plus anything you've given it beyond them. An item
     * named after another category (Fuel in Transport) brings that category's spending into the line.
     */
    record Plan(long income, long save, Map<String, Long> lines, Map<String, Map<String, Long>> items) {
        static final Plan EMPTY = new Plan(0, 0, Map.of(), Map.of());

        Plan(long income, long save, Map<String, Long> lines) {
            this(income, save, lines, Map.of());
        }

        long spending() {
            long total = 0;
            for (long cents : lines.values()) total += cents;
            return total;
        }

        /** Income not yet given a job. Negative when more is planned than comes in. */
        long unassigned() { return income - save - spending(); }

        boolean empty() { return income == 0 && save == 0 && lines.isEmpty(); }

        /** The expected expenses in a line, in the order you added them. Empty when it isn't broken down. */
        Map<String, Long> items(String line) {
            Map<String, Long> found = items.get(line);
            return found == null ? Map.of() : found;
        }

        /** What a line's items add up to. */
        long itemized(String line) {
            long total = 0;
            for (long cents : items(line).values()) total += cents;
            return total;
        }

        /** What a line has beyond its items: the part that can be moved elsewhere. All of it when it has no items. */
        long loose(String line) {
            return Math.max(0, lines.getOrDefault(line, 0L) - itemized(line));
        }

        /** The line whose items include {@code category}, or null when no line takes it in. */
        String parentOf(String category) {
            for (Map.Entry<String, Map<String, Long>> line : items.entrySet()) {
                if (!line.getKey().equals(category) && line.getValue().containsKey(category)) return line.getKey();
            }
            return null;
        }

        /** The categories a line takes in through its items, as well as its own. */
        Set<String> takesIn(String line) {
            Set<String> result = new HashSet<>();
            for (String item : items(line).keySet()) if (!item.equals(line)) result.add(item);
            return result;
        }

        static Plan of(Map<String, Long> rows) {
            Map<String, Long> lines = new LinkedHashMap<>();
            Map<String, Map<String, Long>> items = new LinkedHashMap<>();
            long income = 0, save = 0;
            for (Map.Entry<String, Long> row : rows.entrySet()) {
                String key = row.getKey();
                int split = key.indexOf(ITEM);
                if (split > 0) {
                    if (row.getValue() > 0) items.computeIfAbsent(key.substring(0, split), k -> new LinkedHashMap<>())
                            .put(key.substring(split + ITEM.length()), row.getValue());
                    continue;
                }
                switch (key) {
                    case INCOME -> income = row.getValue();
                    case SAVE -> save = row.getValue();
                    case MARKER -> { }
                    default -> { if (row.getValue() > 0) lines.put(key, row.getValue()); }
                }
            }
            items.keySet().retainAll(lines.keySet());
            // A line is never less than its items, whatever was stored.
            for (Map.Entry<String, Map<String, Long>> line : items.entrySet()) {
                long sum = 0;
                for (long cents : line.getValue().values()) sum += cents;
                lines.merge(line.getKey(), sum, Math::max);
            }
            return new Plan(income, save, lines, items);
        }

        Map<String, Long> rows() {
            Map<String, Long> rows = new LinkedHashMap<>();
            rows.put(MARKER, 0L);
            if (income > 0) rows.put(INCOME, income);
            if (save > 0) rows.put(SAVE, save);
            for (Map.Entry<String, Long> line : lines.entrySet()) {
                if (line.getValue() <= 0) continue;
                rows.put(line.getKey(), line.getValue());
                for (Map.Entry<String, Long> item : items(line.getKey()).entrySet()) {
                    if (item.getValue() > 0) rows.put(line.getKey() + ITEM + item.getKey(), item.getValue());
                }
            }
            return rows;
        }

        /**
         * Sets what a line may take. A line with items never goes below them; setting it to 0
         * removes it, items and all.
         */
        Plan with(String line, long cents) {
            Map<String, Long> changed = new LinkedHashMap<>(lines);
            Map<String, Map<String, Long>> breakdown = copy(items);
            long income = this.income, save = this.save;
            if (INCOME.equals(line)) income = Math.max(0, cents);
            else if (SAVE.equals(line)) save = Math.max(0, cents);
            else if (cents > 0) changed.put(line, Math.max(cents, itemized(line)));
            else { changed.remove(line); breakdown.remove(line); }
            return new Plan(income, save, changed, breakdown);
        }

        /**
         * Sets one expected expense in a line, keeping whatever the line had beyond its items; 0
         * removes it. An item that is a category planned on its own line moves in and stops being
         * a line of its own.
         */
        Plan withItem(String line, String item, long cents) {
            Map<String, Long> changed = new LinkedHashMap<>(lines);
            Map<String, Map<String, Long>> breakdown = copy(items);
            long extra = loose(line);
            if (!item.equals(line) && changed.containsKey(item) && cents > 0) {
                // Fuel moving into Transport: it stops being a line of its own.
                changed.remove(item);
                breakdown.remove(item);
            }
            Map<String, Long> list = breakdown.computeIfAbsent(line, k -> new LinkedHashMap<>());
            if (cents > 0) list.put(item, cents); else list.remove(item);
            if (list.isEmpty()) breakdown.remove(line);
            long sum = 0;
            for (long value : list.values()) sum += value;
            long total = sum + extra;
            if (total > 0) changed.put(line, total); else changed.remove(line);
            return new Plan(income, save, changed, breakdown);
        }

        private static Map<String, Map<String, Long>> copy(Map<String, Map<String, Long>> items) {
            Map<String, Map<String, Long>> result = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Long>> line : items.entrySet()) result.put(line.getKey(), new LinkedHashMap<>(line.getValue()));
            return result;
        }

        /** The money with a category that a line takes in counted in that line instead. */
        Actuals fold(Actuals actuals) {
            if (items.isEmpty()) return actuals;
            Map<String, Long> spent = new HashMap<>(actuals.spent());
            Map<String, Integer> payments = new HashMap<>(actuals.payments());
            for (String category : new ArrayList<>(spent.keySet())) {
                String parent = lines.containsKey(category) ? null : parentOf(category);
                if (parent == null) continue;
                spent.merge(parent, spent.remove(category), Long::sum);
                Integer count = payments.remove(category);
                if (count != null) payments.merge(parent, count, Integer::sum);
            }
            return new Actuals(spent, payments, actuals.income(), actuals.invested());
        }

        /** True when a payment tagged {@code category} counts in {@code line}. */
        boolean counts(String line, String category) {
            return line.equals(category) || (!lines.containsKey(category) && line.equals(parentOf(category)));
        }
    }

    /**
     * Which of a line's expected expenses look paid: an item named after a category is paid once
     * that category's spending reaches it; any other is paid by a payment whose payee contains its
     * name, or failing that by one within a tenth of its amount. Each payment pays one item at most.
     */
    static Set<String> paid(Map<String, Long> items, List<Entry> payments, Map<String, Long> spentByCategory) {
        Set<String> result = new HashSet<>();
        List<Entry> left = new ArrayList<>(payments);
        for (Map.Entry<String, Long> item : items.entrySet()) {
            Long spent = spentByCategory.get(item.getKey());
            if (spent != null && spent * 10 >= item.getValue() * 9) {
                result.add(item.getKey());
                left.removeIf(entry -> entry.category().equals(item.getKey()));
            }
        }
        for (Map.Entry<String, Long> item : items.entrySet()) {
            if (result.contains(item.getKey()) || spentByCategory.containsKey(item.getKey())) continue;
            String name = item.getKey().toLowerCase(Locale.ROOT);
            Entry match = null;
            for (Entry entry : left) {
                if (name.length() >= 3 && entry.merchant().toLowerCase(Locale.ROOT).contains(name)) { match = entry; break; }
            }
            if (match == null) {
                for (Entry entry : left) {
                    if (Math.abs(entry.cents() - item.getValue()) * 10 <= item.getValue()) { match = entry; break; }
                }
            }
            if (match != null) {
                result.add(item.getKey());
                left.remove(match);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ actual money

    /** A deposit recorded in Savings, which may or may not have its own M-PESA receipt. */
    record Deposit(long time, long cents, String reference) {}

    /** What really happened in a period. {@code spent} is by category, with fees under {@link #FEES}. */
    record Actuals(Map<String, Long> spent, Map<String, Integer> payments, long income, long invested) {
        long spent(String line) { return spent.getOrDefault(line, 0L); }

        int payments(String line) { return payments.getOrDefault(line, 0); }

        long totalSpent() {
            long total = 0;
            for (long cents : spent.values()) total += cents;
            return total;
        }
    }

    static LocalDate day(long time, ZoneId zone) {
        return Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
    }

    static Actuals actuals(List<Entry> entries, List<Deposit> deposits, Period period, ZoneId zone) {
        Map<String, Long> spent = new HashMap<>();
        Map<String, Integer> payments = new HashMap<>();
        long income = 0, invested = 0;
        Set<String> mpesa = new HashSet<>();
        Set<String> investments = new HashSet<>();
        for (Entry entry : entries) {
            if (entry.source().equals("M-PESA")) mpesa.add(entry.reference());
            if (entry.kind().equals("investment")) investments.add(entry.reference().toUpperCase(Locale.ROOT));
        }
        for (Entry entry : entries) {
            if (!period.contains(day(entry.time(), zone))) continue;
            // A bank-to-M-PESA move shows up twice (bank alert and M-PESA receipt); count it once.
            if (!entry.source().equals("M-PESA") && entry.kind().equals("transfer") && mpesa.contains(entry.reference())) continue;
            if (entry.feeCents() > 0) spent.merge(FEES, entry.feeCents(), Long::sum);
            switch (entry.kind()) {
                case "expense" -> {
                    spent.merge(entry.category(), entry.cents(), Long::sum);
                    payments.merge(entry.category(), 1, Integer::sum);
                }
                case "income" -> income += entry.cents();
                case "investment" -> invested += entry.cents();
                // Taking money out of an investment undoes saving it.
                case "withdrawal" -> invested -= entry.cents();
                default -> { }
            }
        }
        // A deposit counted from its M-PESA receipt is already an investment above.
        for (Deposit deposit : deposits) {
            if (!period.contains(day(deposit.time(), zone))) continue;
            if (deposit.reference() != null && investments.contains(deposit.reference().toUpperCase(Locale.ROOT))) continue;
            invested += deposit.cents();
        }
        return new Actuals(spent, payments, income, invested);
    }

    // ------------------------------------------------------------------ tracking

    enum State {
        /** Spending at or under the pace the plan allows. */
        ON_TRACK,
        /** Spending faster than the days gone allow: fine if it slows down. */
        AHEAD,
        /** More than planned. */
        OVER,
        /** A once-a-period payment that's been made. */
        PAID,
        /** A once-a-period payment not made yet. */
        DUE
    }

    /** One line of the plan against the money. */
    record Track(String line, long planned, long spent, State state, long left, long perDay, float pace) {
        float used() { return planned <= 0 ? (spent > 0 ? 1f : 0f) : spent / (float) planned; }
    }

    /** Slack before a line counts as ahead of pace, so a single coffee early on doesn't. */
    private static final long SLACK = 20_000;

    static Track track(String line, long planned, long spent, Period period, LocalDate today) {
        int total = period.days();
        int elapsed = period.elapsed(today);
        int daysLeft = period.left(today);
        float pace = total == 0 ? 1f : elapsed / (float) total;
        long left = planned - spent;
        long perDay = daysLeft > 0 && left > 0 ? left / daysLeft : 0;
        State state;
        if (spent > planned) state = State.OVER;
        else if (fixed(line)) state = spent == 0 ? State.DUE : spent * 10 >= planned * 9 ? State.PAID : State.ON_TRACK;
        else if (elapsed < total && spent > planned * pace * 1.15 + SLACK) state = State.AHEAD;
        else state = State.ON_TRACK;
        return new Track(line, planned, spent, state, left, perDay, pace);
    }

    /** The whole period at a glance: everything planned for spending against everything spent. */
    record Overview(long planned, long spent, long left, long safePerDay, float pace, State state, int daysLeft) {}

    static Overview overview(Plan plan, Actuals actuals, Period period, LocalDate today) {
        actuals = plan.fold(actuals);
        long planned = plan.spending();
        long spent = actuals.totalSpent();
        int total = period.days();
        int elapsed = period.elapsed(today);
        int daysLeft = period.left(today);
        // Rent paid on the 1st isn't overspending: once-a-period lines count as they're paid.
        long expected = 0, stillDue = 0;
        for (Map.Entry<String, Long> line : plan.lines().entrySet()) {
            long lineSpent = actuals.spent(line.getKey());
            if (fixed(line.getKey())) {
                expected += Math.min(lineSpent, line.getValue());
                stillDue += Math.max(0, line.getValue() - lineSpent);
            } else {
                expected += Math.round(line.getValue() * (double) elapsed / Math.max(1, total));
            }
        }
        long left = planned - spent;
        long free = left - stillDue;
        long safe = daysLeft > 0 && free > 0 ? free / daysLeft : 0;
        State state = spent > planned ? State.OVER
                : elapsed < total && spent > expected * 1.1 + SLACK ? State.AHEAD : State.ON_TRACK;
        float pace = planned <= 0 ? 0f : Math.min(1f, expected / (float) planned);
        return new Overview(planned, spent, left, safe, pace, state, daysLeft);
    }

    /** Lines in the order that needs attention: over first, then ahead of pace, then the biggest. */
    static List<Track> tracks(Plan plan, Actuals actuals, Period period, LocalDate today) {
        actuals = plan.fold(actuals);
        List<Track> result = new ArrayList<>();
        for (Map.Entry<String, Long> line : plan.lines().entrySet()) {
            result.add(track(line.getKey(), line.getValue(), actuals.spent(line.getKey()), period, today));
        }
        result.sort((a, b) -> {
            int rank = Integer.compare(urgency(a.state()), urgency(b.state()));
            return rank != 0 ? rank : Long.compare(b.planned(), a.planned());
        });
        return result;
    }

    private static int urgency(State state) {
        return switch (state) {
            case OVER -> 0;
            case AHEAD -> 1;
            case DUE -> 3;
            default -> 2;
        };
    }

    /** Spending with no line in the plan, biggest first. Untagged spending is listed apart. */
    static List<Map.Entry<String, Long>> unplanned(Plan plan, Actuals actuals) {
        actuals = plan.fold(actuals);
        List<Map.Entry<String, Long>> result = new ArrayList<>();
        for (Map.Entry<String, Long> item : actuals.spent().entrySet()) {
            if (item.getValue() <= 0 || plan.lines().containsKey(item.getKey())) continue;
            if (item.getKey().equals(Categories.UNCATEGORIZED)) continue;
            result.add(Map.entry(item.getKey(), item.getValue()));
        }
        result.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return result;
    }

    // ------------------------------------------------------------------ looking back

    /** How a finished period went. */
    record Review(Period period, long planned, long spent, int lines, int kept, String worst, long worstOver,
                  long save, long invested) {
        boolean within() { return spent <= planned; }

        boolean saved() { return save <= 0 || invested >= save; }
    }

    static Review review(Plan plan, Actuals actuals, Period period) {
        actuals = plan.fold(actuals);
        int kept = 0;
        String worst = null;
        long worstOver = 0;
        for (Map.Entry<String, Long> line : plan.lines().entrySet()) {
            long over = actuals.spent(line.getKey()) - line.getValue();
            if (over <= 0) kept++;
            else if (over > worstOver) { worstOver = over; worst = line.getKey(); }
        }
        return new Review(period, plan.spending(), actuals.totalSpent(), plan.lines().size(), kept, worst, worstOver,
                plan.save(), actuals.invested());
    }

    /**
     * Finished periods in a row, going back from the last one, that stayed within the plan and met
     * the savings goal. Stops at the first period with no plan.
     */
    static int streak(Cycle cycle, LocalDate today, Function<Period, Plan> plans, Function<Period, Actuals> actuals) {
        int count = 0;
        Period period = cycle.previous(cycle.at(today));
        for (int i = 0; i < 36; i++) {
            Plan plan = plans.apply(period);
            if (plan == null || plan.spending() <= 0) break;
            Review review = review(plan, actuals.apply(period), period);
            if (!review.within() || !review.saved()) break;
            count++;
            period = cycle.previous(period);
        }
        return count;
    }

    // ------------------------------------------------------------------ a starting plan

    /**
     * A first plan from what you usually do: each category at its average over up to three
     * finished periods, and never less than it has already taken this period (rounded up, so
     * it's a plan you can keep); income at its average, or what's come in so far with no history
     * (rounded down, so you don't plan money that might not come); and a fifth of income put away
     * first, or what the saving rule sets aside if that's more.
     */
    static Plan suggest(List<Entry> entries, List<Deposit> deposits, Cycle cycle, LocalDate today, ZoneId zone, long ruleAverage) {
        if (entries.isEmpty()) return new Plan(0, roundUp(ruleAverage), Map.of());
        long[] income = new long[1];
        Map<String, Long> usual = history(entries, deposits, cycle, today, zone, income);
        Actuals now = actuals(entries, deposits, cycle.at(today), zone);
        Map<String, Long> wanted = new HashMap<>(usual);
        for (Map.Entry<String, Long> item : now.spent().entrySet()) wanted.merge(item.getKey(), item.getValue(), Math::max);
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(wanted.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        Map<String, Long> lines = new LinkedHashMap<>();
        for (Map.Entry<String, Long> item : sorted) {
            if (item.getKey().equals(Categories.UNCATEGORIZED) || item.getValue() < 10_000) continue;
            lines.put(item.getKey(), roundUp(item.getValue()));
        }
        long expected = roundDown(income[0] > 0 ? income[0] : now.income());
        long save = Math.max(roundUp(expected / 5), roundUp(ruleAverage));
        return new Plan(expected, save, lines);
    }

    /** What each line usually takes, averaged over up to three finished periods. Empty with no history. */
    static Map<String, Long> averages(List<Entry> entries, List<Deposit> deposits, Cycle cycle, LocalDate today, ZoneId zone) {
        Map<String, Long> usual = history(entries, deposits, cycle, today, zone, new long[1]);
        usual.replaceAll((line, cents) -> roundUp(cents));
        usual.values().removeIf(cents -> cents < 10_000);
        usual.remove(Categories.UNCATEGORIZED);
        return usual;
    }

    /** Average spending per line over up to three finished periods since the first entry; average income in {@code income[0]}. */
    private static Map<String, Long> history(List<Entry> entries, List<Deposit> deposits, Cycle cycle, LocalDate today,
                                             ZoneId zone, long[] income) {
        LocalDate first = null;
        for (Entry entry : entries) {
            LocalDate day = day(entry.time(), zone);
            if (first == null || day.isBefore(first)) first = day;
        }
        Map<String, Long> totals = new HashMap<>();
        long in = 0;
        int periods = 0;
        if (first != null) {
            Period period = cycle.previous(cycle.at(today));
            for (int i = 0; i < 3 && !period.end().isBefore(first); i++) {
                Actuals actual = actuals(entries, deposits, period, zone);
                for (Map.Entry<String, Long> item : actual.spent().entrySet()) totals.merge(item.getKey(), item.getValue(), Long::sum);
                in += actual.income();
                periods++;
                period = cycle.previous(period);
            }
        }
        if (periods == 0) return new HashMap<>();
        int count = periods;
        totals.replaceAll((line, cents) -> cents / count);
        income[0] = in / periods;
        return totals;
    }

    /** A plan made for {@code from} days, resized for {@code to}: spending and savings rounded up, income down. */
    static Plan scale(Plan plan, int from, int to) {
        Map<String, Long> lines = new LinkedHashMap<>();
        Map<String, Map<String, Long>> items = new LinkedHashMap<>();
        for (Map.Entry<String, Long> line : plan.lines().entrySet()) {
            Map<String, Long> scaled = new LinkedHashMap<>();
            long sum = 0;
            for (Map.Entry<String, Long> item : plan.items(line.getKey()).entrySet()) {
                long cents = roundUp(item.getValue() * to / Math.max(1, from));
                scaled.put(item.getKey(), cents);
                sum += cents;
            }
            if (!scaled.isEmpty()) items.put(line.getKey(), scaled);
            long loose = plan.loose(line.getKey());
            lines.put(line.getKey(), sum + (loose > 0 ? roundUp(loose * to / Math.max(1, from)) : 0));
        }
        return new Plan(roundDown(plan.income() * to / Math.max(1, from)), roundUp(plan.save() * to / Math.max(1, from)), lines, items);
    }

    /** Up to a tidy amount: the next KSh 100 below 1,000, 500 below 10,000, then 1,000. */
    static long roundUp(long cents) {
        if (cents <= 0) return 0;
        long step = step(cents);
        return (cents + step - 1) / step * step;
    }

    static long roundDown(long cents) {
        if (cents <= 0) return 0;
        long step = step(cents);
        return cents / step * step;
    }

    private static long step(long cents) {
        return cents < 100_000 ? 10_000 : cents < 1_000_000 ? 50_000 : 100_000;
    }

    /** "KSh 1,200 left in Dining", for the note after a payment. Null when the line isn't planned. */
    static String afterPayment(String category, Plan plan, Actuals actuals, Period period, LocalDate today) {
        actuals = plan.fold(actuals);
        if (!plan.lines().containsKey(category) && plan.parentOf(category) != null) category = plan.parentOf(category);
        Long planned = plan.lines().get(category);
        if (planned == null || planned <= 0) return null;
        Track track = track(category, planned, actuals.spent(category), period, today);
        String name = name(category);
        if (track.state() == State.OVER) return name + " is " + Money.format(Math.max(100, Math.round(-track.left() / 100.0) * 100)) + " over plan";
        long left = Math.round(track.left() / 100.0) * 100;
        if (left == 0) return name + " budget used up";
        return Money.format(left) + " left in " + name;
    }
}
