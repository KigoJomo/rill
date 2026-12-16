package ke.kigo.rill;

import java.util.Locale;

/**
 * One thing a message says about money. A {@code MOVE} is money moving in an account the message
 * speaks for, and becomes a ledger entry. An {@code ECHO} retells money another message already
 * covers (a bank telling the receiver, a merchant's bank telling the payer), and only links to that
 * movement by {@link #reference} to confirm or improve it.
 */
record Fact(Role role, String source, String reference, long time, String counterparty, long cents,
            long feeCents, String kind, String category, String account, String original, boolean estimated,
            long balance, String holder, Echo echo, PaymentReceipt receipt) {

    enum Role { MOVE, ECHO }

    /** What an echo adds to the movement it retells. */
    enum Echo {
        /** The money landed in the owner's own account: the movement is a transfer between their accounts. */
        OWN,
        /** A payment to a third party, and {@code counterparty} is who was really paid. */
        PAID,
        /** Money from a third party, and {@code counterparty} is who really sent it. */
        FROM,
        /** The same movement told by another channel; nothing new. */
        SAME
    }

    static Fact move(String source, String reference, long time, String counterparty, long cents, long feeCents,
                     String kind, String category) {
        return new Fact(Role.MOVE, source, reference, time, counterparty, cents, feeCents, kind, category,
                null, null, false, -1, null, null, null);
    }

    static Fact echo(Echo echo, String source, String reference, long time, String counterparty, long cents) {
        return new Fact(Role.ECHO, source, reference, time, counterparty, cents, 0, null, null,
                null, null, false, -1, null, echo, null);
    }

    Fact withAccount(String value) { return new Fact(role, source, reference, time, counterparty, cents, feeCents, kind, category, value, original, estimated, balance, holder, echo, receipt); }

    Fact withOriginal(String value, boolean isEstimate) { return new Fact(role, source, reference, time, counterparty, cents, feeCents, kind, category, account, value, isEstimate, balance, holder, echo, receipt); }

    Fact withBalance(long value) { return new Fact(role, source, reference, time, counterparty, cents, feeCents, kind, category, account, original, estimated, value, holder, echo, receipt); }

    Fact withHolder(String value) { return new Fact(role, source, reference, time, counterparty, cents, feeCents, kind, category, account, original, estimated, balance, value, echo, receipt); }

    Fact withReceipt(String name, String channel, boolean receivedTime) {
        return new Fact(role, source, reference, time, counterparty, cents, feeCents, kind, category,
                account, original, estimated, balance, holder, echo, PaymentReceipt.from(this, name, channel, receivedTime));
    }

    /** The ledger entry for a movement. */
    Entry entry() {
        String merchant = counterparty == null || counterparty.isBlank() ? source + " " + kind : counterparty;
        return new Entry(source, reference, time, merchant, cents, feeCents, kind, category == null ? Categories.UNCATEGORIZED : category);
    }

    /**
     * A stable reference for a message that has none of its own (card purchases, loan notices), so the
     * same message read twice (live and again from the inbox) is still saved once.
     */
    static String synthetic(String source, long time, long cents, String counterparty) {
        String seed = source + "|" + (time / 60_000) + "|" + cents + "|" + (counterparty == null ? "" : counterparty.toLowerCase(Locale.ROOT));
        long hash = 1125899906842597L;
        for (int i = 0; i < seed.length(); i++) hash = 31 * hash + seed.charAt(i);
        return "X" + Long.toString(hash & Long.MAX_VALUE, 36).toUpperCase(Locale.ROOT);
    }
}
