package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Your banks and investment platforms. Stored on the phone, like everything else. */
final class Accounts {
    static final String ETICA = "etica";
    static final String ZIIDI = "ziidi";

    /**
     * Where saved money goes. The PayBill route needs a PayBill number and your member number; the
     * bank route needs the platform's collection account. Either can be left empty.
     */
    record Platform(String id, String name, String paybill, String member, String bank,
                    String accountName, String accountNumber, String app, String site) {
        boolean byPayBill() { return !paybill.isEmpty(); }
        boolean byBank() { return !bank.isEmpty() && !accountNumber.isEmpty(); }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("paybill", paybill).put("member", member)
                    .put("bank", bank).put("accountName", accountName).put("accountNumber", accountNumber)
                    .put("app", app).put("site", site);
        }

        static Platform of(JSONObject json) {
            return new Platform(json.optString("id"), json.optString("name"), json.optString("paybill"),
                    json.optString("member"), json.optString("bank"), json.optString("accountName"),
                    json.optString("accountNumber"), json.optString("app"), json.optString("site"));
        }

        Platform withMember(String value) {
            return new Platform(id, name, paybill, value, bank, accountName, accountNumber, app, site);
        }
    }

    private Accounts() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("accounts", Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- banks

    /**
     * The banks Rill supports, in the order they're offered. Only these are read, so every alert
     * from them is caught; they're also the choices for a cash entry or a statement import.
     */
    static List<String> banks(Context context) {
        List<String> result = new ArrayList<>();
        for (Institutions.Institution institution : Institutions.ALL) {
            if (institution.type() == Institutions.Type.BANK) result.add(institution.name());
        }
        // Banks you added yourself before Rill read only supported ones: still there for typing in a
        // payment or importing a statement, though their SMS aren't read.
        String saved = prefs(context).getString("banks", null);
        if (saved != null) {
            try {
                JSONArray list = new JSONArray(saved);
                for (int i = 0; i < list.length(); i++) {
                    String bank = list.getString(i);
                    boolean known = false;
                    for (String name : result) known |= name.equalsIgnoreCase(bank);
                    if (!known) result.add(bank);
                }
            } catch (JSONException broken) {
                // Only the supported banks, then.
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- investment platforms

    /**
     * The supported investment platforms: Etica, paid by PayBill (or bank), and Ziidi, M-PESA's own
     * fund, invested from the M-PESA app. Your member number and bank route for each are kept.
     */
    static List<Platform> platforms(Context context) {
        List<Platform> saved = new ArrayList<>();
        String stored = prefs(context).getString("platforms", null);
        if (stored != null) {
            try {
                JSONArray list = new JSONArray(stored);
                for (int i = 0; i < list.length(); i++) saved.add(Platform.of(list.getJSONObject(i)));
            } catch (JSONException broken) {
                saved.clear();
            }
        }
        // Etica carries over the member number saved before platforms existed.
        String member = context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).getString("member", "");
        Platform etica = new Platform(ETICA, "Etica", "4096483", member, "", "", "", "com.eticacap.clients", "https://clients.eticacap.com/");
        Platform ziidi = new Platform(ZIIDI, "Ziidi", "", "", "", "", "", "com.safaricom.mpesa.lifestyle", "");
        for (Platform platform : saved) {
            if (platform.id().equals(ETICA)) {
                etica = new Platform(ETICA, "Etica", "4096483", platform.member(), platform.bank(), platform.accountName(),
                        platform.accountNumber(), etica.app(), etica.site());
            } else if (platform.id().equals(ZIIDI)) {
                ziidi = new Platform(ZIIDI, "Ziidi", "", platform.member(), "", "", "", ziidi.app(), "");
            }
        }
        List<Platform> result = new ArrayList<>();
        result.add(etica);
        result.add(ziidi);
        return result;
    }

    static void savePlatforms(Context context, List<Platform> platforms) {
        JSONArray list = new JSONArray();
        try {
            for (Platform platform : platforms) list.put(platform.json());
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        prefs(context).edit().putString("platforms", list.toString()).apply();
    }

    /** The platform the saving rule invests into. */
    static Platform current(Context context) {
        List<Platform> all = platforms(context);
        String id = prefs(context).getString("current", ETICA);
        for (Platform platform : all) if (platform.id().equals(id)) return platform;
        return all.get(0);
    }

    static void setCurrent(Context context, String id) {
        prefs(context).edit().putString("current", id).apply();
    }

    static void put(Context context, Platform platform) {
        List<Platform> all = platforms(context);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().equals(platform.id())) { all.set(i, platform); replaced = true; }
        }
        if (!replaced) all.add(platform);
        savePlatforms(context, all);
    }

    /** Member numbers of all platforms, used to spot payments into them among M-PESA receipts. */
    static List<String> members(Context context) {
        List<String> result = new ArrayList<>();
        for (Platform platform : platforms(context)) {
            if (platform.member().length() >= 3) result.add(platform.member().toUpperCase(Locale.ROOT));
        }
        return result;
    }
}
