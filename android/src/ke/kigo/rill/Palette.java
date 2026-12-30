package ke.kigo.rill;

import android.content.Context;

/** Rill's semantic colours, shared by screens and payment overlays. */
record Palette(boolean dark, int bg, int surface, int surfaceAlt, int ink, int muted, int border,
               int primary, int onPrimary, int accent, int positive, int warn, int warnBg, int danger, int ripple) {

    static final Palette DARK = new Palette(true,
            0xff000000, 0xff1c1c1e, 0xff2a2a2d, 0xffffffff, 0xff8e8e93, 0xff2c2c2e,
            0xffffffff, 0xff000000, 0xff2f7cf6, 0xff4fd18b, 0xffffa53b, 0xff2b2113, 0xffff6b6b, 0x33ffffff);

    static final Palette LIGHT = new Palette(false,
            0xfff4f5f8, 0xffffffff, 0xffe9ecf2, 0xff182033, 0xff626b7b, 0xffdce1e9,
            0xff182033, 0xffffffff, 0xff205ecf, 0xff08774e, 0xff916000, 0xfffff3d8, 0xffbc3040, 0x18182033);

    /** Dark is the only look for now. Turn this on to bring back light mode and its setting. */
    static final boolean CHOICE = false;

    static String mode(Context context) {
        if (!CHOICE) return "dark";
        return context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).getString("appearance", "dark");
    }

    static Palette of(Context context) {
        String mode = mode(context);
        boolean dark = mode.equals("dark") || (!mode.equals("light") &&
                (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        return dark ? DARK : LIGHT;
    }

    int glass() { return dark ? 0x1affffff : 0xd9ffffff; }
    int overlay() { return dark ? 0xfb161618 : 0xfcffffff; }
    int track() { return dark ? 0xff2c2c2e : 0xffdce1e9; }
    int faint() { return dark ? 0x1fffffff : 0x10182033; }
    int link() { return dark ? 0xff6ea8ff : accent; }

    /** Category labels keep their hue but need darker ink on pale surfaces. */
    int readable(int color) {
        if (dark) return color;
        int r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
        while (luminance(r, g, b) > 0.14) { r = (int)(r * .9); g = (int)(g * .9); b = (int)(b * .9); }
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    private static double luminance(int r, int g, int b) {
        return .2126 * channel(r) + .7152 * channel(g) + .0722 * channel(b);
    }

    private static double channel(int value) {
        double s = value / 255.0;
        return s <= .04045 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4);
    }

    /** Behind positive words: a confirmed deposit, a payment just saved. */
    int positiveBg() { return dark ? 0xff16301f : 0xffe3f3e9; }

    /** A stable, vivid colour per category, shared by the donut, lists and avatars. */
    int tint(String category) {
        int color = switch (category) {
            case "Groceries" -> 0xffe8669c;
            case "Dining" -> 0xfff7a33b;
            case "Transport" -> 0xff36c2e3;
            case "Fuel" -> 0xff2fa7c9;
            case "Rent" -> 0xffc79bff;
            case "Bills" -> 0xff8c6cf0;
            case "Airtime" -> 0xff3fd0b6;
            case "Shopping" -> 0xff5b7bf5;
            case "Household" -> 0xffd6a46b;
            case "Clothing" -> 0xffff8fb8;
            case "Health" -> 0xffff6b6b;
            case "Personal care" -> 0xfff0a8d8;
            case "Education" -> 0xfff5d04f;
            case "Family" -> 0xffa6e35f;
            case "Giving" -> 0xffffc46b;
            case "Entertainment" -> 0xffb7a3ff;
            case "Subscriptions" -> 0xff7fd6ff;
            case "Travel" -> 0xff4fd18b;
            case "Loans" -> 0xffff9d6e;
            case "Betting" -> 0xffe05a5a;
            case "Business" -> 0xff9fb8d8;
            case "Uncategorized" -> 0xff6e6e73;
            case "Other" -> 0xff9aa5b1;
            default -> {
                Integer chosen = CustomCategories.customColor(category);
                yield chosen != null ? chosen : Categories.SWATCHES[Math.floorMod(category.hashCode(), Categories.SWATCHES.length)];
            }
        };
        return readable(color);
    }

    /** Colours for series that aren't categories, such as payers on the income chart. */
    static final int[] SERIES = {0xff4fd18b, 0xff36c2e3, 0xff5b7bf5, 0xff8c6cf0, 0xfff7a33b, 0xffe8669c, 0xff9aa5b1};
}
