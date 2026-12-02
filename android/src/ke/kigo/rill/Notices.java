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

    /**
     * A one-line note for money Rill recorded without needing to ask: "KSh 5,000 received from
     * Jane Wanjiru". Null for spending, which gets its own "saved to" or check-in card.
     */
    static String heard(Entry entry, String fund) {
        String amount = Money.format(entry.cents());
        String name = Names.pretty(entry.merchant());
        return switch (entry.kind()) {
            case "income" -> amount + " received from " + name;
            // Money coming in is income; a transfer is recorded from the side that sent it.
            case "transfer" -> amount + " sent to " + name;
            case "investment" -> amount + " invested in " + fund;
            case "withdrawal" -> amount + " taken out of " + name;
            case "loan" -> amount + " borrowed · " + name;
            case "repayment" -> amount + " repaid · " + name;
            case "reversal" -> amount + " reversed";
            // A withdrawal or a deposit: the entry doesn't say which, so only the agent is named.
            case "cash" -> "Cash: " + amount + " at " + name;
            default -> null;
        };
    }
}
