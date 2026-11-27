package ke.kigo.rill;

import android.content.Context;

/** Rill's colours: near-black surfaces, white type, and a vivid set for categories. Dark only. */
record Palette(boolean dark, int bg, int surface, int surfaceAlt, int ink, int muted, int border,
               int primary, int onPrimary, int accent, int positive, int warn, int warnBg, int danger, int ripple) {

    static final Palette DARK = new Palette(true,
            0xff000000, 0xff1c1c1e, 0xff2a2a2d, 0xffffffff, 0xff8e8e93, 0xff2c2c2e,
            0xffffffff, 0xff000000, 0xff2f7cf6, 0xff4fd18b, 0xffffa53b, 0xff2b2113, 0xffff6b6b, 0x33ffffff);

    static Palette of(Context context) {
        return DARK;
    }

    /** A stable, vivid colour per category, shared by the donut, legend and avatars. */
    int tint(String category) {
        return switch (category) {
            case "Groceries" -> 0xffe8669c;
            case "Dining" -> 0xfff7a33b;
            case "Transport" -> 0xff36c2e3;
            case "Bills" -> 0xff8c6cf0;
            case "Shopping" -> 0xff5b7bf5;
            case "Health" -> 0xffff6b6b;
            case "Airtime" -> 0xff3fd0b6;
            case "Entertainment" -> 0xffb7a3ff;
            case "Education" -> 0xfff5d04f;
            case "Family" -> 0xffa6e35f;
            case "Uncategorized" -> 0xff6e6e73;
            default -> 0xff9aa5b1;
        };
    }

    /** Colours for series that aren't categories, such as payers on the income chart. */
    static final int[] SERIES = {0xff4fd18b, 0xff36c2e3, 0xff5b7bf5, 0xff8c6cf0, 0xfff7a33b, 0xffe8669c, 0xff9aa5b1};
}
