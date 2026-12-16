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
        String id = "0123456789abcdef0123456789abcdef";
        String basic = DailyActiveEvent.basic("2026-12-14", id, "0.14.0");
        equal("{\"day\":\"2026-12-14\",\"visitor\":\"" + id + "\",\"version\":\"0.14.0\"}", basic);
        equal(basic, DailyActiveEvent.pendingBody("2026-12-14", basic));
        equal(DailyActiveEvent.json("2026-12-14", id), DailyActiveEvent.basic("2026-12-14", id, "test"));
        long day = 24L * 60 * 60 * 1000;
        long now = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli();
        equal("day", DailyActiveEvent.installAgeBucket(now, now));
        equal("day", DailyActiveEvent.installAgeBucket(now - day + 1, now));
        equal("week", DailyActiveEvent.installAgeBucket(now - day, now));
        equal("week", DailyActiveEvent.installAgeBucket(now - 7 * day + 1, now));
        equal("month", DailyActiveEvent.installAgeBucket(now - 7 * day, now));
        equal("month", DailyActiveEvent.installAgeBucket(now - 30 * day + 1, now));
        equal("quarter", DailyActiveEvent.installAgeBucket(now - 30 * day, now));
        equal("quarter", DailyActiveEvent.installAgeBucket(now - 90 * day + 1, now));
        equal("older", DailyActiveEvent.installAgeBucket(now - 90 * day, now));
        equal("older", DailyActiveEvent.installAgeBucket(0, now));
        equal("day", DailyActiveEvent.installAgeBucket(now + 5 * day, now));
        equal("day", DailyActiveEvent.installAgeBucket(Long.MAX_VALUE, now));

        equal("0.13.3", DailyActiveEvent.version("0.13.3"));
        equal("10.200.3000", DailyActiveEvent.version("10.200.3000"));
        for (String bad : new String[]{null, "", "0.13", "0.13.3-debug", "v0.13.3", "0.13.3 ", "0.13.x", "1.2.3.4", "0.13.3\n", "١.٢.٣"}) {
            equal(true, DailyActiveEvent.version(bad) == null);
        }

        equal(0, DailyActiveEvent.clampTexts(-5));
        equal(0, DailyActiveEvent.clampTexts(0));
        equal(42, DailyActiveEvent.clampTexts(42));
        equal(10000, DailyActiveEvent.clampTexts(10000));
        equal(10000, DailyActiveEvent.clampTexts(10001));
        equal(10000, DailyActiveEvent.clampTexts(Long.MAX_VALUE));

        String full = "{\"day\":\"2026-12-14\",\"visitor\":\"" + id + "\",\"version\":\"0.13.3\",\"installAge\":\"week\","
                + "\"texts\":{\"read\":12,\"unrecognised\":1}}";
        equal(full, DailyActiveEvent.json("2026-12-14", id, "0.13.3", "week", 12, 1));
        equal("{\"day\":\"2026-12-14\",\"visitor\":\"" + id + "\",\"texts\":{\"read\":10000,\"unrecognised\":0}}",
                DailyActiveEvent.json("2026-12-14", id, "0.13.3-qa", "yesterday", 25000, -3));
        equal("{\"day\":\"2026-12-14\",\"visitor\":\"" + id + "\",\"installAge\":\"older\",\"texts\":{\"read\":0,\"unrecognised\":0}}",
                DailyActiveEvent.json("2026-12-14", id, null, "older", 0, 0));
        fails(() -> DailyActiveEvent.json("2026-12-14", "device-id", "0.13.3", "day", 1, 1));

        // Pending store: old bare IDs still send as bare events; stored payloads resend unchanged.
        equal(DailyActiveEvent.json("2026-12-14", id), DailyActiveEvent.pendingBody("2026-12-14", id));
        equal(full, DailyActiveEvent.pendingBody("2026-12-14", full));
        equal(true, DailyActiveEvent.pendingBody("2026-12-15", full) == null);
        equal(true, DailyActiveEvent.pendingBody("not-a-date", id) == null);
        equal(true, DailyActiveEvent.pendingBody("2026-12-14", "device-id") == null);
        equal(true, DailyActiveEvent.pendingBody("2026-12-14", null) == null);
        equal(true, DailyActiveEvent.pendingBody("2026-12-14", "{\"day\":\"2026-12-14\",\"visitor\":\"" + id + "\"\n}") == null);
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
