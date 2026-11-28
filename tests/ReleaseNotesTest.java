package ke.kigo.rill;

public final class ReleaseNotesTest {
    public static void main(String[] args) {
        ReleaseNotes.Notes notes = ReleaseNotes.parse("""
                Faster tagging and Undo everywhere.

                - **Tap a category** and it's saved. Tag now walks through the rest.
                - Delete, tag and forget a payee can all be undone.
                - Menus and messages use Rill's own sheets.
                - Payee names read normally.
                - Each day shows its total.

                Download rill-0.5.0.apk on your phone and open it to install.""");
        equal("Faster tagging and Undo everywhere.", notes.summary());
        equal(4, notes.points().size());
        equal("Tap a category and it's saved.", notes.points().get(0));
        equal(true, notes.more());

        ReleaseNotes.Notes tidy = ReleaseNotes.parse("Small fixes.\n\n- The widget shows the right month.\n- Faster start.");
        equal(2, tidy.points().size());
        equal(false, tidy.more());

        String longOne = ReleaseNotes.firstSentence("Investment platforms: Etica comes set up, and you can add others under Savings with their PayBill and bank collection account details");
        if (longOne.length() > 90 || !longOne.endsWith("…")) throw new AssertionError(longOne);
        equal(0, ReleaseNotes.parse(null).points().size());
        System.out.println("ReleaseNotesTest passed");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("expected " + expected + " but was " + actual);
    }
}
