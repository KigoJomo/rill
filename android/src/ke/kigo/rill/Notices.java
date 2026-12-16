package ke.kigo.rill;

/**
 * What Rill tells you, and how loudly. Every notice drops in from the top of the screen at a size
 * that matches its weight. No Android here, so the rules are tested off-device; {@link Notice}
 * draws them.
 */
final class Notices {
    private Notices() {}

    enum Level {
        /** A small capsule that confirms what you just tapped: "Saved", "Reminders weekly". */
        QUIET,
        /** A banner with something worth reading: what Rill did, a count, an Undo. */
        NORMAL,
        /** A large card: a question, a problem, a batch ready to invest. */
        IMPORTANT
    }

    /**
     * Whether a notice is shown. With "Important only" on, quiet and normal notices stay hidden,
     * except one carrying an action such as Undo, since that's the only way to take it back, and
     * the answer to something you just asked for, like "Check now".
     */
    static boolean shows(boolean importantOnly, Level level, boolean hasAction, boolean asked) {
        return !importantOnly || level == Level.IMPORTANT || hasAction || asked;
    }

    /** How long a notice stays before it slides away. An action gives you longer to reach it. */
    static long stayMs(Level level, boolean hasAction) {
        return switch (level) {
            case QUIET -> 1_800;
            case NORMAL -> hasAction ? 5_500 : 3_400;
            case IMPORTANT -> hasAction ? 8_000 : 6_000;
        };
    }

    static String manualTitle(Entry entry) {
        return "✓  " + Money.format(entry.cents()) + (entry.kind().equals("income") ? " income saved" : " expense saved");
    }

    static String manualDetail(Entry entry) {
        String category = entry.kind().equals("expense") && !Categories.UNCATEGORIZED.equals(entry.category())
                ? " · " + entry.category() : "";
        return Names.pretty(entry.merchant()) + category + " · " + entry.source();
    }

    /** Only outgoing spending and unresolved M-PESA sends get a payment card. */
    static boolean payment(Entry entry) {
        return entry.kind().equals("expense") || ReceiptParser.isAmbiguousTransfer(entry);
    }
}
