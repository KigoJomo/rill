package ke.kigo.rill;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/** Pure helpers for the privacy-limited daily activity event. */
final class DailyActiveEvent {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    private DailyActiveEvent() {}

    static String dayNow() { return dayAt(Instant.now()); }

    static String dayAt(Instant instant) { return LocalDate.ofInstant(instant, NAIROBI).toString(); }

    static String randomVisitor(SecureRandom random) {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        StringBuilder id = new StringBuilder(32);
        for (byte value : bytes) id.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return id.toString();
    }

    static String json(String day, String visitor) {
        try { LocalDate.parse(day); }
        catch (RuntimeException invalidDate) { throw new IllegalArgumentException("Invalid event day", invalidDate); }
        if (visitor == null || !visitor.matches("[0-9a-f]{32}")) throw new IllegalArgumentException("Invalid daily ID");
        return "{\"day\":\"" + day + "\",\"visitor\":\"" + visitor + "\"}";
    }
}
