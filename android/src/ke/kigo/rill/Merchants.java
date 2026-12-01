package ke.kigo.rill;

import java.util.Locale;
import java.util.Map;

/** Card statement descriptors made readable: "OPENAI *CHATGPT SUBSCR" becomes "OpenAI ChatGPT". */
final class Merchants {
    private static final Map<String, String> BRANDS = Map.ofEntries(
            Map.entry("openai", "OpenAI"), Map.entry("chatgpt", "ChatGPT"), Map.entry("anthropic", "Anthropic"),
            Map.entry("claude", "Claude"), Map.entry("vercel", "Vercel"), Map.entry("paypal", "PayPal"),
            Map.entry("posthog", "PostHog"), Map.entry("cloudflare", "Cloudflare"), Map.entry("google", "Google"),
            Map.entry("youtube", "YouTube"), Map.entry("netflix", "Netflix"), Map.entry("spotify", "Spotify"),
            Map.entry("apple", "Apple"), Map.entry("icloud", "iCloud"), Map.entry("microsoft", "Microsoft"),
            Map.entry("github", "GitHub"), Map.entry("aws", "AWS"), Map.entry("amazon", "Amazon"),
            Map.entry("oracle", "Oracle"), Map.entry("uber", "Uber"), Map.entry("bolt", "Bolt"), Map.entry("glovo", "Glovo"),
            Map.entry("jumia", "Jumia"), Map.entry("kfc", "KFC"));
    /** Words that only describe the charge, not who was paid. */
    private static final java.util.Set<String> NOISE = java.util.Set.of("inc", "inc.", "ltd", "ltd.", "llc", "subscr", "sub",
            "subscription", "preauth", "s", "com", "www", "ireland", "us", "usa", "gb", "nl", "ie", "kenya-ltd");

    private Merchants() {}

    static String clean(String descriptor) {
        if (descriptor == null) return null;
        String text = descriptor.replace('*', ' ').replaceAll("\\+?\\d[\\d\\s-]{6,}", " ")
                .replaceAll("(?i)^paypal\\s+", "").replaceAll("[\\s\\p{Z}]+", " ").trim();
        StringBuilder out = new StringBuilder();
        String[] words = text.split(" ");
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String lower = word.toLowerCase(Locale.ROOT).replaceAll("[.,]+$", "");
            if (lower.contains(".")) {
                // A web address: keep the brand in it, if any ("pending.uber.com" is Uber).
                String brand = null;
                for (Map.Entry<String, String> known : BRANDS.entrySet()) if (lower.contains(known.getKey())) brand = known.getValue();
                if (brand != null && out.indexOf(brand) < 0) { if (out.length() > 0) out.append(' '); out.append(brand); }
                continue;
            }
            // A processor's short code in front of a brand ("PWL GLOVO", "UBR ..."): drop it.
            if (out.length() == 0 && lower.length() <= 3 && i + 1 < words.length && word.equals(word.toUpperCase(Locale.ROOT))
                    && (BRANDS.containsKey(words[i + 1].toLowerCase(Locale.ROOT)) || words[i + 1].contains("."))) continue;
            if (lower.isEmpty() || NOISE.contains(lower)) continue;
            String shown = BRANDS.get(lower);
            // Processors run brand names into suffixes: "OPENAIOPCOL" is OpenAI.
            if (shown == null && lower.length() > 5) {
                for (Map.Entry<String, String> brand : BRANDS.entrySet()) {
                    if (brand.getKey().length() >= 5 && lower.startsWith(brand.getKey())) { shown = brand.getValue(); break; }
                }
            }
            if (shown == null && lower.length() <= 5 && out.length() > 0 && BRANDS.containsValue(out.toString())
                    && out.toString().toLowerCase(Locale.ROOT).startsWith(lower)) {
                continue; // "OPENAIOPCOL OPENA": the cut-off repeat of the brand.
            }
            if (shown == null) {
                shown = lower.length() <= 3 && word.equals(word.toUpperCase(Locale.ROOT)) && word.chars().anyMatch(Character::isLetter)
                        ? word.replaceAll("[.,]+$", "") : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
            }
            if (out.indexOf(shown) >= 0 && BRANDS.containsValue(shown)) continue;
            if (out.length() > 0) out.append(' ');
            out.append(shown);
        }
        String result = out.toString().trim();
        if (result.isEmpty()) result = descriptor.trim();
        return result.length() <= 60 ? result : result.substring(0, 60).trim();
    }
}
