package ke.kigo.rill;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decides what an SMS is worth to Rill from its sender and text, the same way for every path a
 * message can arrive by: the live SMS broadcast, the inbox sweep and the manual import. Pure Java,
 * so it's tested without a phone.
 */
final class SmsSource {
    /** Real receipts are a few hundred characters. Anything far longer isn't one, and isn't worth the regex time. */
    static final int MAX_BODY = 4000;

    private SmsSource() {}

    /** M-PESA's own sender ID, however the phone spells it. */
    static boolean isMpesa(CharSequence sender) {
        if (sender == null) return false;
        String name = sender.toString().trim().replace('‐', '-').replace('‑', '-');
        return name.equalsIgnoreCase("MPESA") || name.equalsIgnoreCase("M-PESA");
    }

    /**
     * True for an ordinary phone number. Banks send alerts from a name or a short code, so a "bank
     * alert" from someone's number is a forgery and is ignored.
     */
    static boolean isPersonalNumber(String address) {
        if (address == null) return false;
        String digits = address.replaceAll("[\\s()+.-]", "");
        return digits.length() >= 9 && digits.chars().allMatch(Character::isDigit);
    }

    /**
     * What Rill makes of one message: null when the sender isn't a supported institution (so a
     * "bank alert" from a phone number, or from a bank Rill doesn't support, is never read). Never throws.
     */
    static Reading read(String address, String body, long received) {
        if (body == null || body.isEmpty() || body.length() > MAX_BODY) return null;
        Institutions.Institution institution = Institutions.from(address);
        if (institution == null) return null;
        try {
            Reading reading = institution.parser().read(body, received);
            return reading == null ? Reading.UNKNOWN : reading;
        } catch (RuntimeException | StackOverflowError unreadable) {
            return Reading.UNKNOWN;
        }
    }

    /** Everything one message says about money: movements and echoes. */
    static List<Fact> facts(String address, String body, long received) {
        Reading reading = read(address, body, received);
        return reading == null ? Collections.emptyList() : reading.facts();
    }

    /** The ledger entries for one message's movements. */
    static List<Entry> parse(String address, String body, long received) {
        List<Entry> entries = new ArrayList<>();
        for (Fact fact : facts(address, body, received)) if (fact.role() == Fact.Role.MOVE) entries.add(fact.entry());
        return entries;
    }

    /** One message's sender and text, put back together from the parts it arrived in. */
    record Message(String address, String body) {}

    /**
     * Joins the parts of a long SMS. Android hands them over in order and already reassembled per
     * message, but a broadcast can in principle carry more than one sender, so parts are grouped
     * by sender and kept in arrival order.
     */
    static List<Message> join(List<String> addresses, List<String> bodies) {
        List<Message> messages = new ArrayList<>();
        List<StringBuilder> texts = new ArrayList<>();
        for (int i = 0; i < Math.min(addresses.size(), bodies.size()); i++) {
            String address = addresses.get(i) == null ? "" : addresses.get(i).trim();
            String body = bodies.get(i);
            if (body == null) continue;
            int index = -1;
            for (int j = 0; j < messages.size(); j++) {
                if (messages.get(j).address().equals(address)) { index = j; break; }
            }
            if (index < 0) {
                messages.add(new Message(address, ""));
                texts.add(new StringBuilder(body));
            } else if (texts.get(index).length() <= MAX_BODY) {
                texts.get(index).append(body);
            }
        }
        List<Message> joined = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) joined.add(new Message(messages.get(i).address(), texts.get(i).toString()));
        return joined;
    }
}
