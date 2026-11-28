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
    static final String[] DEFAULT_BANKS = {"Equity", "I&M", "SBM", "KCB"};
    static final String ETICA = "etica";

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

    static List<String> banks(Context context) {
        String saved = prefs(context).getString("banks", null);
        List<String> result = new ArrayList<>();
        if (saved == null) {
            for (String bank : DEFAULT_BANKS) result.add(bank);
            return result;
        }
        try {
            JSONArray list = new JSONArray(saved);
            for (int i = 0; i < list.length(); i++) result.add(list.getString(i));
        } catch (JSONException broken) {
            for (String bank : DEFAULT_BANKS) result.add(bank);
        }
        return result;
    }

    static void setBanks(Context context, List<String> banks) {
        prefs(context).edit().putString("banks", new JSONArray(banks).toString()).apply();
    }

    /** Why a bank name can't be used, or null. */
    static String bankProblem(Context context, String name) {
        String clean = name.strip();
        if (clean.isEmpty()) return "Type the bank’s name";
        if (clean.length() > 24) return "Keep it to 24 characters";
        if (clean.equalsIgnoreCase("M-PESA") || clean.equalsIgnoreCase("Cash")) return "That one’s already there";
        for (String bank : banks(context)) if (bank.equalsIgnoreCase(clean)) return "You already have " + bank;
        return null;
    }

    // ---------------------------------------------------------------- investment platforms

    static List<Platform> platforms(Context context) {
        SharedPreferences prefs = prefs(context);
        String saved = prefs.getString("platforms", null);
        List<Platform> result = new ArrayList<>();
        if (saved != null) {
            try {
                JSONArray list = new JSONArray(saved);
                for (int i = 0; i < list.length(); i++) result.add(Platform.of(list.getJSONObject(i)));
            } catch (JSONException broken) {
                result.clear();
            }
        }
        if (result.isEmpty()) {
            // Etica comes set up, carrying over the member number saved before platforms existed.
            String member = context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).getString("member", "");
            result.add(new Platform(ETICA, "Etica", "4096483", member, "", "", "", "com.eticacap.clients",
                    "https://clients.eticacap.com/"));
        }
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

    static void remove(Context context, String id) {
        List<Platform> all = platforms(context);
        all.removeIf(platform -> platform.id().equals(id));
        if (all.isEmpty()) return;
        savePlatforms(context, all);
        if (current(context).id().equals(id)) setCurrent(context, all.get(0).id());
    }

    static String newId(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-") + "-" + Long.toString(System.currentTimeMillis(), 36);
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
