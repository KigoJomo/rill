package ke.kigo.rill;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/** Only fields safe to hand to the public view. Never derive this from editable ledger labels. */
record PaymentReceipt(String source, String reference, long time, long cents, String recipient,
                      String channel, boolean receivedTime) {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Africa/Nairobi"));
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9-]{4,48}");
    private static final Pattern BUSINESS = Pattern.compile("(?i)(Till|Paybill) [0-9]{4,8}");
    private static final Pattern PRIVATE = Pattern.compile(
            "(?i)\\b(?:fuliza|balance|fees?|charged?|cost|limit|pin|otp|available|a/c|account|acc|kes|ksh)\\b|[*·]|\\d{5}");

    /** Called only by successful outgoing message templates that contain an actual reference. */
    static PaymentReceipt from(Fact fact, String name, String channel, boolean receivedTime) {
        if (fact.role() != Fact.Role.MOVE || fact.cents() <= 0 || fact.time() <= 0 || name == null
                || !CODE.matcher(fact.reference()).matches() || fact.reference().matches("(?i)[A-Z]{0,3}0{6,}")
                || !(fact.kind().equals("expense") || (fact.kind().equals("transfer")
                && Categories.UNCATEGORIZED.equals(fact.category())))) return null;
        String payee = name.split(" · ", 2)[0].replaceAll("[\\p{Cf}\\p{Cc}]", " ").strip();
        if (!BUSINESS.matcher(payee).matches()) {
            payee = MpesaParser.withoutIdentifiers(payee).strip();
            if (PRIVATE.matcher(payee).find() || !payee.codePoints().anyMatch(Character::isLetter)
                    || payee.equalsIgnoreCase("M-PESA") || payee.equalsIgnoreCase("MPESA")
                    || payee.equalsIgnoreCase("Airtel Money") || payee.length() > 100) return null;
        }
        return new PaymentReceipt(fact.source(), fact.reference(), fact.time(), fact.cents(),
                Names.pretty(payee), channel, receivedTime);
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneId.of("Africa/Nairobi"));
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Africa/Nairobi"));

    String date() { return (receivedTime ? "SMS received " : "") + DATE.format(Instant.ofEpochMilli(time)); }
    String day() { return DAY.format(Instant.ofEpochMilli(time)); }
    String clock() { return CLOCK.format(Instant.ofEpochMilli(time)); }
    String issuer() { return channel.isEmpty() ? source : source + " · " + channel; }
}
