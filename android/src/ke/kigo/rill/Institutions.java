package ke.kigo.rill;

import java.util.List;
import java.util.Locale;

/**
 * The institutions Rill reads, by the exact sender IDs they use. Only these are read: an alert from
 * anyone else, or from a phone number pretending to be a bank, is ignored. Each has a parser that
 * understands every kind of message it sends.
 */
final class Institutions {
    enum Type { MOBILE_MONEY, BANK, INVESTMENT, TRANSFER_NETWORK }

    record Institution(String id, String name, Type type, List<String> senders, SmsParser parser) {
        boolean sends(String address) {
            String clean = normalise(address);
            for (String sender : senders) if (normalise(sender).equals(clean)) return true;
            return false;
        }
    }

    static final Institution MPESA = new Institution("mpesa", "M-PESA", Type.MOBILE_MONEY,
            List.of("MPESA", "M-PESA", "MPESAGLOBAL", "Fuliza", "MShwari", "M-PESA APP", "KCB M-PESA"), new MpesaParser());
    static final Institution ZIIDI = new Institution("ziidi", "Ziidi", Type.INVESTMENT, List.of("ZIIDI"), new MpesaParser());
    static final Institution IM = new Institution("im", "I&M", Type.BANK, List.of("IANDMBANK", "IMBANK-News"), new ImParser());
    static final Institution SBM = new Institution("sbm", "SBM", Type.BANK, List.of("SBMBANK", "SBM_INFO"), new SbmParser());
    static final Institution EQUITY = new Institution("equity", "Equity", Type.BANK,
            List.of("Equity Bank", "EQUITY BANK", "EQUITYBANK"), new EquityParser());
    static final Institution ETICA = new Institution("etica", "Etica", Type.INVESTMENT, List.of("ETICALTD"), new EticaParser());
    static final Institution KCB = new Institution("kcb", "KCB", Type.BANK, List.of("KCB"), new KcbParser());
    static final Institution PESALINK = new Institution("pesalink", "PesaLink", Type.TRANSFER_NETWORK, List.of("PESALINK"), new PesalinkParser());

    static final List<Institution> ALL = List.of(MPESA, ZIIDI, IM, SBM, EQUITY, ETICA, KCB, PESALINK);

    private Institutions() {}

    /** The institution that sends from {@code address}, or null if Rill doesn't read it. */
    static Institution from(String address) {
        if (address == null) return null;
        for (Institution institution : ALL) if (institution.sends(address)) return institution;
        return null;
    }

    private static String normalise(String address) {
        return address == null ? "" : address.trim().replace('‐', '-').replace('‑', '-').toUpperCase(Locale.ROOT);
    }
}
