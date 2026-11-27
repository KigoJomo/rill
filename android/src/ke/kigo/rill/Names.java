package ke.kigo.rill;

import java.util.Locale;
import java.util.Set;

/** Display names: M-PESA shouts payees in capitals, so "PETER KAMAU" reads as "Peter Kamau". */
final class Names {
    private static final Set<String> KEEP = Set.of("KCB", "SBM", "NCBA", "DTB", "ABSA", "I&M", "KPLC", "KRA", "NHIF",
            "NSSF", "SHA", "SHIF", "ATM", "MMF", "M-PESA", "MPESA", "KFC", "CBD", "DSTV", "GOTV", "TV", "LTD", "PLC", "UK", "USA");

    private Names() {}

    static String pretty(String name) {
        if (name == null || name.isEmpty()) return "";
        name = name.strip();
        if (name.endsWith(".") && !name.endsWith("..")) name = name.substring(0, name.length() - 1);
        for (int i = 0; i < name.length(); i++) if (Character.isLowerCase(name.charAt(i))) return name;
        StringBuilder out = new StringBuilder(name.length());
        for (String word : name.split(" ", -1)) {
            if (out.length() > 0) out.append(' ');
            String bare = word.replaceAll("[.,]", "");
            if (KEEP.contains(bare) && !bare.equals("LTD") && !bare.equals("PLC")) { out.append(word); continue; }
            StringBuilder titled = new StringBuilder(word.length());
            boolean start = true;
            for (int i = 0; i < word.length(); i++) {
                char c = word.charAt(i);
                titled.append(start ? Character.toUpperCase(c) : Character.toLowerCase(c));
                start = !Character.isLetterOrDigit(c);
            }
            out.append(titled);
        }
        return out.toString().toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT)) ? out.toString() : name;
    }
}
