package ke.kigo.rill;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/** Pure helpers for the privacy-limited daily activity event. */
final class DailyActiveEvent {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    /** Text counts are coarse on purpose and capped, so one huge inbox import can't stand out. */
    static final int MAX_TEXTS = 10000;

    private DailyActiveEvent() {}

    static String dayNow() { return dayAt(Instant.now()); }

    static String dayAt(Instant instant) { return instant.atZone(NAIROBI).toLocalDate().toString(); }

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

    static String basic(String day, String visitor, String versionName) {
        String bare = json(day, visitor);
        String checked = version(versionName);
        return checked == null ? bare : bare.substring(0, bare.length() - 1) + ",\"version\":\"" + checked + "\"}";
    }

    /** The app version, or null when it isn't a plain MAJOR.MINOR.PATCH (it's then left out). */
    static String version(String versionName) {
        return versionName != null && versionName.matches("\\d+\\.\\d+\\.\\d+") ? versionName : null;
    }

    /** How long ago Rill was first installed, coarsely. Never the timestamp itself. A future install time reads as "day". */
    static String installAgeBucket(long firstInstallMillis, long nowMillis) {
        long age = nowMillis - firstInstallMillis;
        if (age < DAY_MS) return "day";
        if (age < 7 * DAY_MS) return "week";
        if (age < 30 * DAY_MS) return "month";
        if (age < 90 * DAY_MS) return "quarter";
        return "older";
    }

    static int clampTexts(long count) {
        return (int) Math.max(0, Math.min(MAX_TEXTS, count));
    }

    /**
     * The event with the optional fields: the app version (omitted unless MAJOR.MINOR.PATCH), the
     * install-age bucket (omitted unless one of the known buckets) and how many payment texts were
     * read and left unrecognised since the last event, each clamped to 0..10000. Never message content.
     */
    static String json(String day, String visitor, String version, String installAge, long read, long unrecognised) {
        String bare = json(day, visitor);
        StringBuilder out = new StringBuilder(bare.substring(0, bare.length() - 1));
        String checkedVersion = version(version);
        if (checkedVersion != null) out.append(",\"version\":\"").append(checkedVersion).append('"');
        if (installAge != null && installAge.matches("day|week|month|quarter|older")) {
            out.append(",\"installAge\":\"").append(installAge).append('"');
        }
        out.append(",\"texts\":{\"read\":").append(clampTexts(read))
                .append(",\"unrecognised\":").append(clampTexts(unrecognised)).append("}}");
        return out.toString();
    }

    /**
     * What to send for a stored pending event: a bare 32-hex ID saved by an older version still sends
     * as the bare event; a payload saved by this one is resent exactly as built. Anything else is
     * unusable (null) and is dropped.
     */
    static String pendingBody(String day, String stored) {
        if (stored == null) return null;
        try {
            if (stored.matches("[0-9a-f]{32}")) return json(day, stored);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        String visitorPrefix = "{\"day\":\"" + day + "\",\"visitor\":\"";
        if (!stored.startsWith(visitorPrefix) || !stored.endsWith("}") || stored.length() > 512) return null;
        if (!stored.matches("\\{\"day\":\"\\d{4}-\\d{2}-\\d{2}\",\"visitor\":\"[0-9a-f]{32}\"[ -~]*\\}")) return null;
        return stored;
    }
}
