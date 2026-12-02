package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The categories you add yourself, kept with their colours, alongside the built-ins. */
final class CustomCategories {
    private static final String PREFS = "categories";
    private static Map<String, Integer> custom;
    private static final Map<String, String> icons = new java.util.HashMap<>();

    private CustomCategories() {}

    /** Every category you can tag with: built-ins, then your own, then Other. */
    static List<String> all(Context context) {
        List<String> result = new ArrayList<>();
        for (String name : Categories.NAMES) if (!name.equals(Categories.UNCATEGORIZED) && !name.equals(Categories.OTHER)) result.add(name);
        result.addAll(custom(context).keySet());
        result.add(Categories.OTHER);
        return result;
    }

    static boolean exists(Context context, String name) {
        return (Categories.builtIn(name) && !name.equals(Categories.UNCATEGORIZED)) || custom(context).containsKey(name);
    }

    /** Your own categories with their colours, in the order you made them. */
    static synchronized Map<String, Integer> custom(Context context) {
        if (custom == null) {
            custom = new LinkedHashMap<>();
            String saved = prefs(context).getString("custom", "[]");
            try {
                JSONArray list = new JSONArray(saved);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject item = list.getJSONObject(i);
                    custom.put(item.getString("name"), item.getInt("color"));
                    String icon = item.optString("icon", "");
                    if (!icon.isEmpty()) icons.put(item.getString("name"), icon);
                }
            } catch (JSONException broken) {
                // A damaged list leaves only the built-ins.
            }
        }
        return custom;
    }

    /** The colour for a custom category, or null if it isn't one. */
    static Integer customColor(String name) {
        Map<String, Integer> loaded = custom;
        return loaded == null ? null : loaded.get(name);
    }

    /** The icon you picked for one of your categories, or null. */
    static String customIcon(String name) {
        return icons.get(name);
    }

    /** Checks a proposed name; returns why it can't be used, or null if it's fine. */
    static String problem(Context context, String name, String renaming) {
        String clean = name.strip();
        if (clean.isEmpty()) return "Give it a name";
        if (clean.length() > 24) return "Keep it to 24 characters";
        if (clean.startsWith("@")) return "Start with a letter or number";
        for (String existing : all(context)) {
            if (existing.equalsIgnoreCase(clean) && !existing.equals(renaming)) return "You already have " + existing;
        }
        if (clean.equalsIgnoreCase(Categories.UNCATEGORIZED)) return "That name is reserved";
        return null;
    }

    static synchronized void put(Context context, String name, int color, String icon) {
        custom(context).put(name.strip(), color);
        icons.put(name.strip(), icon);
        save(context);
    }

    static synchronized void rename(Context context, String from, String to, int color, String icon) {
        icons.remove(from);
        icons.put(to.strip(), icon);
        Map<String, Integer> renamed = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> item : custom(context).entrySet()) {
            if (item.getKey().equals(from)) renamed.put(to.strip(), color);
            else renamed.put(item.getKey(), item.getValue());
        }
        custom = renamed;
        save(context);
    }

    static synchronized void remove(Context context, String name) {
        custom(context).remove(name);
        icons.remove(name);
        save(context);
    }

    private static void save(Context context) {
        JSONArray list = new JSONArray();
        try {
            for (Map.Entry<String, Integer> item : custom.entrySet()) {
                JSONObject saved = new JSONObject().put("name", item.getKey()).put("color", item.getValue());
                String icon = icons.get(item.getKey());
                if (icon != null) saved.put("icon", icon);
                list.put(saved);
            }
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        prefs(context).edit().putString("custom", list.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
