package ke.kigo.rill;

import java.security.SecureRandom;
import java.time.Instant;

public final class DailyActiveEventTest {
    public static void main(String[] args) {
        equal("2026-12-14", DailyActiveEvent.dayAt(Instant.parse("2026-12-14T20:59:59Z")));
        equal("2026-12-15", DailyActiveEvent.dayAt(Instant.parse("2026-12-14T21:00:00Z")));
        String visitor = DailyActiveEvent.randomVisitor(new SecureRandom());
        if (!visitor.matches("[0-9a-f]{32}")) throw new AssertionError("Not a random 128-bit hex ID");
        equal("{\"day\":\"2026-12-14\",\"visitor\":\"0123456789abcdef0123456789abcdef\"}",
                DailyActiveEvent.json("2026-12-14", "0123456789abcdef0123456789abcdef"));
        fails(() -> DailyActiveEvent.json("2026-12-14", "device-id"));
        fails(() -> DailyActiveEvent.json("not-a-date", "0123456789abcdef0123456789abcdef"));
        System.out.println("DailyActiveEventTest passed");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("expected " + expected + " but was " + actual);
    }

    private static void fails(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("expected invalid daily event to be rejected");
    }
}
