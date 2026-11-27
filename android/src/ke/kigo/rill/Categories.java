package ke.kigo.rill;

import java.util.Locale;
import java.util.regex.Pattern;

final class Categories {
    static final String[] NAMES = {"Uncategorized", "Groceries", "Dining", "Transport", "Bills",
        "Shopping", "Health", "Airtime", "Entertainment", "Education", "Family", "Other"};
    static final String[] KINDS = {"expense", "income", "transfer", "cash", "reversal", "investment"};
    private static final Pattern[] RULES = {
        rule("naivas|carrefour|quickmart|chandarana|cleanshelf|supermarket|grocer(?:y|ies)"),
        rule("java house|artcaffe|kfc|pizza|restaurant|cafe|coffee|dining|burger"),
        rule("uber|bolt|little cab|matatu|parking|fuel|petrol|shell|rubis|totalenergies"),
        rule("kplc|kenya power|nahco|water bill|rent|safaricom home|zuku|faiba|internet"),
        rule("jumia|kilimall|shopping"),
        rule("pharmacy|hospital|clinic|chemist|sha|nhif"),
        rule("airtime|data bundle"),
        rule("spotify|netflix|cinema|showmax|dstv"),
        rule("school|university|college|helb|tuition")
    };

    static String guess(String merchant, String kind) {
        if (!"expense".equals(kind)) return NAMES[0];
        for (int index = 0; index < RULES.length; index++) {
            if (RULES[index].matcher(merchant).find()) return NAMES[index + 1];
        }
        return NAMES[0];
    }

    static String key(String merchant) {
        return merchant.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static Pattern rule(String expression) {
        return Pattern.compile("\\b(?:" + expression + ")\\b", Pattern.CASE_INSENSITIVE);
    }
}
