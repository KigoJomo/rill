package ke.kigo.rill;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What stands out in someone's last 30 days: how often they paid, who they paid most often, their
 * busiest day, the days they paid nobody, and what that says about them. No Android here, so it's
 * tested off-device.
 *
 * @param favourite the payee paid most often, or null when none was paid twice
 * @param days      payments on each day of the week, Monday first
 * @param quiet     whole days with no spending, today left out
 * @param category  what they paid for most often, or null when nothing is tagged
 */
record Highlights(int payments, String favourite, int visits, int[] days, int quiet, String category, int times) {
    /** Fewer than this and there's no pattern to show. */
    private static final int ENOUGH = 5;
    /** True, but no fun to be told. */
    private static final Set<String> SENSITIVE = Set.of("Betting", "Loans", "Uncategorized", "Other");

    static Highlights of(List<Entry> entries, long now, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        LocalDate from = today.minusDays(29);
        int payments = 0;
        int[] days = new int[7];
        Set<LocalDate> spent = new HashSet<>();
        Map<String, Integer> payees = new HashMap<>(), categories = new HashMap<>();
        LocalDate first = today;
        for (Entry entry : entries) {
            LocalDate day = Instant.ofEpochMilli(entry.time()).atZone(zone).toLocalDate();
            if (day.isAfter(today)) continue;
            // Days before Rill knew them aren't quiet, only unknown.
            if (day.isBefore(first)) first = day;
            if (day.isBefore(from) || !entry.kind().equals("expense")) continue;
            payments++;
            days[day.getDayOfWeek().getValue() - 1]++;
            spent.add(day);
            if (SENSITIVE.contains(entry.category()) && !entry.category().equals("Uncategorized")) continue;
            payees.merge(entry.merchant(), 1, Integer::sum);
            if (!SENSITIVE.contains(entry.category())) categories.merge(entry.category(), 1, Integer::sum);
        }
        LocalDate start = first.isBefore(from) ? from : first;
        int quiet = (int) ChronoUnit.DAYS.between(start, today);
        for (LocalDate day : spent) if (!day.equals(today)) quiet--;
        String favourite = most(payees), category = most(categories);
        int visits = favourite == null ? 0 : payees.get(favourite);
        return new Highlights(payments, visits < 2 ? null : favourite, visits < 2 ? 0 : visits, days, Math.max(0, quiet),
                category, category == null ? 0 : categories.get(category));
    }

    boolean enough() { return payments >= ENOUGH; }

    /** The busiest day of the week, Monday being 0, or -1 when two are level. */
    int busiest() {
        int best = 0;
        for (int i = 1; i < 7; i++) if (days[i] > days[best]) best = i;
        for (int i = 0; i < 7; i++) if (i != best && days[i] == days[best]) return -1;
        return best;
    }

    /** Who they are, going by what they pay for most often. */
    String title() {
        return switch (category == null ? "" : category) {
            case "Groceries" -> "Chef of the house";
            case "Dining" -> "Certified foodie";
            case "Transport" -> "Always on the move";
            case "Fuel" -> "Born to drive";
            case "Rent", "Household" -> "Homebody";
            case "Bills" -> "Keeper of the lights";
            case "Airtime" -> "Never offline";
            case "Shopping" -> "Treasure hunter";
            case "Clothing", "Personal care" -> "Always looking sharp";
            case "Health" -> "Health first";
            case "Education" -> "Forever a student";
            case "Family" -> "Family first";
            case "Giving" -> "Big heart";
            case "Entertainment" -> "Life of the party";
            case "Subscriptions" -> "Member of everything";
            case "Travel" -> "Born explorer";
            case "Business" -> "The boss";
            default -> "One of a kind";
        };
    }

    private static String most(Map<String, Integer> counts) {
        String best = null;
        for (Map.Entry<String, Integer> one : counts.entrySet()) {
            // Alphabetical on a tie, so the answer doesn't change between looks.
            if (best == null || one.getValue() > counts.get(best)
                    || (one.getValue().equals(counts.get(best)) && one.getKey().compareTo(best) < 0)) best = one.getKey();
        }
        return best;
    }
}
