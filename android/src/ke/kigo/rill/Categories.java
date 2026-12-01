package ke.kigo.rill;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Spending categories: a built-in set that covers everyday Kenyan spending, with payee rules that
 * fill them in automatically, plus any the user adds themselves.
 */
final class Categories {
    static final String UNCATEGORIZED = "Uncategorized";
    static final String OTHER = "Other";

    /** Built-ins in the order they're offered. Existing names never change, as entries store them. */
    static final String[] NAMES = {UNCATEGORIZED, "Groceries", "Dining", "Transport", "Fuel", "Rent", "Bills",
        "Airtime", "Shopping", "Household", "Clothing", "Health", "Personal care", "Education", "Family",
        "Giving", "Entertainment", "Subscriptions", "Travel", "Loans", "Betting", "Business", OTHER};

    static final String[] KINDS = {"expense", "income", "transfer", "cash", "reversal", "investment", "withdrawal", "loan", "repayment"};

    /** Colours offered for a new category. */
    static final int[] SWATCHES = {0xffe8669c, 0xfff7a33b, 0xff36c2e3, 0xff8c6cf0, 0xff5b7bf5, 0xffff6b6b,
        0xff3fd0b6, 0xfff5d04f, 0xffa6e35f, 0xffd28cff, 0xffff9d6e, 0xff7fd6ff};

    /** Checked in order, so specific payees (Fuel) win over broad words (Transport). */
    private static final String[][] RULES = {
        {"Loans", "fuliza|m-shwari|mshwari|kcb m-pesa|tala|branch international|zenka|okash|hustler fund|timiza|loan repayment"},
        {"Betting", "sportpesa|betika|odibets|mozzart|betway|1xbet|shabiki|betpawa|betlion"},
        {"Subscriptions", "spotify|netflix|showmax|dstv|gotv|youtube|icloud|apple\\.com|google play|chatgpt|openai|anthropic|claude|microsoft|adobe|amazon prime|vercel|github|cloudflare|posthog|oracle|cursor|subscription"},
        {"Fuel", "fuel|petrol|diesel|shell|rubis|totalenergies|total energies|ola energy|vivo energy|astrol|gulf energy|hass petroleum"},
        {"Groceries", "naivas|carrefour|quick ?mart|chandarana|cleanshelf|magunas|eastmatt|supermarket|grocer(?:y|ies)|greengrocer|mama mboga|butchery"},
        {"Dining", "java house|artcaffe|kfc|pizza|chicken inn|galitos|restaurant|cafe|coffee|burger|glovo|uber eats|bolt food|dining|eatery|hotel and restaurant"},
        {"Transport", "uber|bolt|little cab|faras|matatu|parking|sgr|madaraka express|expressway|easy coach|modern coast|boda"},
        {"Rent", "rent|landlord|apartments|lettings|property management"},
        {"Bills", "kplc|kenya power|nahco|nairobi water|water bill|safaricom home|zuku|faiba|internet|wifi|ewaka|gas refill|k-gas|pro gas"},
        {"Airtime", "airtime|data bundle|bundles|tunukiwa"},
        {"Clothing", "clothing|fashion|bata|lc waikiki|mr price|boutique|tailor|shoes"},
        {"Personal care", "salon|barber|kinyozi|spa|beauty|cosmetics|nails"},
        {"Health", "pharmacy|hospital|clinic|chemist|\\bsha\\b|shif|nhif|medical|dental|goodlife|aga khan|laboratory|lab services|optic"},
        {"Household", "hardware|furniture|cleaning|laundry|household|appliances"},
        {"Shopping", "jumia|kilimall|shopping|mall|electronics|hotpoint|game stores"},
        {"Education", "school|university|college|helb|tuition|academy|kuccps"},
        {"Giving", "church|tithe|harambee|offering|mosque|charity|m-changa|mchanga|donation|foundation"},
        {"Travel", "kenya airways|jambojet|skyward|safarilink|airline|airbnb|booking\\.com|lodge|resort|safari"},
        {"Entertainment", "cinema|imax|century cinemax|gaming|concert|ticket|ticketsasa|mookh|club|lounge"},
    };
    private static final Pattern[] COMPILED = new Pattern[RULES.length];
    static {
        for (int i = 0; i < RULES.length; i++) {
            COMPILED[i] = Pattern.compile("\\b(?:" + RULES[i][1] + ")\\b", Pattern.CASE_INSENSITIVE);
        }
    }

    static String guess(String merchant, String kind) {
        if (!"expense".equals(kind)) return UNCATEGORIZED;
        for (int i = 0; i < RULES.length; i++) {
            if (COMPILED[i].matcher(merchant).find()) return RULES[i][0];
        }
        return UNCATEGORIZED;
    }

    static String key(String merchant) {
        return merchant.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    static boolean builtIn(String name) {
        return Arrays.asList(NAMES).contains(name);
    }

}
