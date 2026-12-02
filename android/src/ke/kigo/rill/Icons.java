package ke.kigo.rill;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pictures for things: an icon for each category (built-ins have their own, yours are picked
 * when you make them), a guess for an expected expense from its name, and the official marks of
 * the institutions Rill reads. Category icons are from Lucide (ISC licence).
 */
final class Icons {
    private Icons() {}

    /** Every icon you can give a category, by the name it's saved under, in the order they're offered. */
    static final Map<String, Integer> ALL = new LinkedHashMap<>();
    static {
        Object[] pairs = {
            "basket", R.drawable.cat_basket, "dining", R.drawable.cat_dining, "coffee", R.drawable.cat_coffee,
            "drink", R.drawable.cat_drink, "bus", R.drawable.cat_bus, "car", R.drawable.cat_car,
            "fuel", R.drawable.cat_fuel, "bike", R.drawable.cat_bike, "plane", R.drawable.cat_plane,
            "house", R.drawable.cat_house, "receipt", R.drawable.cat_receipt, "power", R.drawable.cat_power,
            "water", R.drawable.cat_water, "flame", R.drawable.cat_flame, "wifi", R.drawable.cat_wifi,
            "phone", R.drawable.cat_phone, "tv", R.drawable.cat_tv, "repeat", R.drawable.cat_repeat,
            "bag", R.drawable.cat_bag, "shirt", R.drawable.cat_shirt, "sofa", R.drawable.cat_sofa,
            "wrench", R.drawable.cat_wrench, "hammer", R.drawable.cat_hammer, "trash", R.drawable.cat_trash,
            "health", R.drawable.cat_health, "pill", R.drawable.cat_pill, "insurance", R.drawable.cat_insurance,
            "gym", R.drawable.cat_gym, "scissors", R.drawable.cat_scissors, "sparkles", R.drawable.cat_sparkles,
            "school", R.drawable.cat_school, "book", R.drawable.cat_book, "laptop", R.drawable.cat_laptop,
            "family", R.drawable.cat_family, "baby", R.drawable.cat_baby, "heart", R.drawable.cat_heart,
            "dog", R.drawable.cat_dog, "cat", R.drawable.cat_cat, "paw", R.drawable.cat_paw,
            "giving", R.drawable.cat_giving, "church", R.drawable.cat_church, "gift", R.drawable.cat_gift,
            "film", R.drawable.cat_film, "music", R.drawable.cat_music, "game", R.drawable.cat_game,
            "camera", R.drawable.cat_camera, "sun", R.drawable.cat_sun, "umbrella", R.drawable.cat_umbrella,
            "plant", R.drawable.cat_plant, "flower", R.drawable.cat_flower, "star", R.drawable.cat_star,
            "bank", R.drawable.cat_bank, "coins", R.drawable.cat_coins, "wallet", R.drawable.cat_wallet,
            "savings", R.drawable.cat_savings, "percent", R.drawable.cat_percent, "dice", R.drawable.cat_dice,
            "briefcase", R.drawable.cat_briefcase, "tag", R.drawable.cat_tag, "shapes", R.drawable.cat_shapes,
        };
        for (int i = 0; i < pairs.length; i += 2) ALL.put((String) pairs[i], (Integer) pairs[i + 1]);
    }

    private static final Map<String, String> BUILT_IN = new HashMap<>();
    static {
        String[] pairs = {
            "Groceries", "basket", "Dining", "dining", "Transport", "bus", "Fuel", "fuel", "Rent", "house",
            "Bills", "receipt", "Airtime", "phone", "Shopping", "bag", "Household", "sofa", "Clothing", "shirt",
            "Health", "health", "Personal care", "scissors", "Education", "school", "Family", "family",
            "Giving", "giving", "Entertainment", "film", "Subscriptions", "repeat", "Travel", "plane",
            "Loans", "bank", "Betting", "dice", "Business", "briefcase", "Other", "shapes",
        };
        for (int i = 0; i < pairs.length; i += 2) BUILT_IN.put(pairs[i], pairs[i + 1]);
    }

    /** The icon for a category: its own for built-ins, the one you picked for yours. */
    static int category(String name) {
        if (Budget.FEES.equals(name)) return R.drawable.cat_percent;
        if (Budget.SAVE.equals(name)) return R.drawable.cat_savings;
        if (Categories.UNCATEGORIZED.equals(name)) return R.drawable.cat_unknown;
        String key = BUILT_IN.get(name);
        if (key == null) key = CustomCategories.customIcon(name);
        if (key == null) key = guessKey(name);
        Integer icon = key == null ? null : ALL.get(key);
        return icon != null ? icon : R.drawable.cat_tag;
    }

    /** A first icon for a category being made, from its name. */
    static String suggest(String name) {
        String key = guessKey(name);
        return key != null ? key : "tag";
    }

    /** The icon for an expected expense: its category's when it is one, else a guess from its name. */
    static int item(String name) {
        if (BUILT_IN.containsKey(name) || CustomCategories.customIcon(name) != null) return category(name);
        String key = guessKey(name);
        Integer icon = key == null ? null : ALL.get(key);
        return icon != null ? icon : R.drawable.cat_more;
    }

    private static final String[][] GUESSES = {
        {"wifi", "internet|wifi|wi-fi|fibre|fiber|zuku|faiba|safaricom home|starlink|data"},
        {"power", "electric|kplc|kenya power|power|token"},
        {"water", "water"},
        {"flame", "gas|cooking"},
        {"tv", "dstv|gotv|showmax|netflix|tv|youtube"},
        {"music", "spotify|music|apple music"},
        {"phone", "airtime|phone|bundle"},
        {"house", "rent|house|landlord|mortgage"},
        {"school", "school|fees|tuition|college|university"},
        {"book", "book|course|class"},
        {"health", "hospital|clinic|doctor|medical"},
        {"insurance", "insurance|nhif|sha|cover|jubilee|britam|madison"},
        {"pill", "pharmacy|medicine|chemist"},
        {"gym", "gym|fitness|yoga"},
        {"fuel", "fuel|petrol|diesel"},
        {"car", "car|parking|car service"},
        {"bus", "matatu|bus|fare|commute"},
        {"bike", "boda|bike"},
        {"basket", "grocer|food|market|mboga|supermarket"},
        {"coffee", "coffee|cafe"},
        {"dining", "lunch|dinner|eat|restaurant"},
        {"drink", "drinks|beer|bar"},
        {"baby", "baby|nanny|diaper|nappies|daycare"},
        {"family", "mum|mom|dad|parents|family|sister|brother|kids"},
        {"heart", "date|partner|wife|husband"},
        {"paw", "pet|vet"},
        {"dog", "dog"},
        {"cat", "cat"},
        {"giving", "tithe|offering|charity|donation|harambee"},
        {"church", "church|mosque"},
        {"gift", "gift|birthday|wedding"},
        {"scissors", "salon|barber|kinyozi|hair"},
        {"sparkles", "cleaning|beauty|spa"},
        {"trash", "garbage|trash|waste"},
        {"wrench", "repair|plumber|fix"},
        {"laptop", "laptop|software|cloud|hosting"},
        {"repeat", "subscription"},
        {"bank", "loan|bank|sacco"},
        {"coins", "chama|savings|invest"},
        {"briefcase", "work|office|business"},
        {"shirt", "clothes|clothing|shoes"},
        {"plane", "travel|flight|holiday|trip"},
        {"film", "movie|cinema|netflix"},
        {"game", "game|playstation|xbox"},
        {"plant", "garden|farm|shamba"},
    };

    private static final java.util.regex.Pattern[] COMPILED = new java.util.regex.Pattern[GUESSES.length];
    static {
        for (int i = 0; i < GUESSES.length; i++) {
            StringBuilder words = new StringBuilder();
            for (String word : GUESSES[i][1].split("\\|")) {
                if (words.length() > 0) words.append('|');
                // Short words must stand alone: "cat" isn't "catering", but "grocer" is in "groceries".
                words.append(java.util.regex.Pattern.quote(word)).append(word.length() <= 3 ? "(?![a-z])" : "");
            }
            COMPILED[i] = java.util.regex.Pattern.compile("(?<![a-z])(?:" + words + ")");
        }
    }

    private static String guessKey(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < GUESSES.length; i++) if (COMPILED[i].matcher(lower).find()) return GUESSES[i][0];
        return null;
    }

    // ---------------------------------------------------------------- institutions

    /** The official mark of an institution Rill reads, by its name as entries carry it, or 0. */
    static int logo(String name) {
        if (name == null) return 0;
        String lower = name.toLowerCase(Locale.ROOT).strip();
        // "I&M ··4410", "Equity Bank", "KCB M-PESA": the first word names the institution.
        String first = lower.split("[\\s·(]+", 2)[0];
        return switch (first) {
            case "m-pesa", "mpesa", "fuliza" -> R.drawable.logo_mpesa;
            case "i&m" -> R.drawable.logo_im;
            case "sbm" -> R.drawable.logo_sbm;
            case "equity" -> R.drawable.logo_equity;
            case "kcb" -> R.drawable.logo_kcb;
            case "etica" -> R.drawable.logo_etica;
            default -> lower.startsWith("i & m") ? R.drawable.logo_im : 0;
        };
    }

    /** A logo cut into a circle. */
    static Drawable round(Context context, int logo) {
        Bitmap bitmap;
        synchronized (LOGOS) {
            bitmap = LOGOS.computeIfAbsent(logo, id -> BitmapFactory.decodeResource(context.getResources(), id));
        }
        return new Round(bitmap);
    }

    /** Decoded once: transaction lists show the same few marks over and over. */
    private static final Map<Integer, Bitmap> LOGOS = new HashMap<>();

    private static final class Round extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Bitmap bitmap;
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();

        Round(Bitmap bitmap) {
            this.bitmap = bitmap;
            paint.setShader(new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float size = Math.min(bounds.width(), bounds.height());
            matrix.setScale(size / bitmap.getWidth(), size / bitmap.getHeight());
            matrix.postTranslate(bounds.left, bounds.top);
            paint.getShader().setLocalMatrix(matrix);
            canvas.drawCircle(bounds.left + size / 2, bounds.top + size / 2, size / 2, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
