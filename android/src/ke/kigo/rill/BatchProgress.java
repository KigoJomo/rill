package ke.kigo.rill;

/**
 * What one payment just added to the investment batch, and where the batch stands: the words
 * and the bar on the "set aside" card. No Android here, so it's tested off-device.
 */
record BatchProgress(long added, long pending, long target) {
    /** Null when there's nothing to show: the payment set nothing aside. */
    static BatchProgress of(Entry saved, long added, long pending, long target) {
        if (added <= 0 || saved == null || !saved.kind().equals("expense")) return null;
        return new BatchProgress(added, Math.max(added, pending), Math.max(0, target));
    }

    boolean ready() { return pending >= target; }

    /** How full the bar is, 0 to 1. */
    float fraction() {
        if (target <= 0) return 1f;
        return (float) Math.min(1.0, (double) pending / target);
    }

    /** "KSh 10 set aside for Etica" */
    String title(String platform) {
        return Money.format(added) + " set aside for " + platform;
    }

    /** "KSh 340 of 500", or "KSh 520 batch ready · Tap to invest" once the target is reached. */
    String detail() {
        if (ready()) return Money.format(pending) + " batch ready · Tap to invest";
        return Money.format(pending) + " of " + Money.plain(target);
    }
}
