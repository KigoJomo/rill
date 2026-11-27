package ke.kigo.rill;

import android.content.Context;
import android.content.res.Configuration;

/** Colours for the light and dark themes. Views are built in code, so they read from here. */
record Palette(boolean dark, int bg, int surface, int surfaceAlt, int ink, int muted, int border,
               int primary, int onPrimary, int hero, int onHero, int heroMuted, int positive,
               int warn, int warnBg, int danger, int ripple) {

    static final Palette LIGHT = new Palette(false,
            0xfff4f6f1, 0xffffffff, 0xffe9eee6, 0xff17251e, 0xff5b6b62, 0xffdfe6dc,
            0xff163d30, 0xffffffff, 0xff163d30, 0xffffffff, 0xffcdeb8b, 0xff1f7a4d,
            0xff8a5300, 0xffffefd3, 0xffb3261e, 0x22163d30);

    static final Palette DARK = new Palette(true,
            0xff0e1411, 0xff161e1a, 0xff1f2a24, 0xffe4ece6, 0xff9aada2, 0xff27332c,
            0xffbfe38a, 0xff10241a, 0xff1b3a2d, 0xffffffff, 0xffcdeb8b, 0xff7fd3a0,
            0xfff2b866, 0xff3a2c14, 0xfff2b8b5, 0x33bfe38a);

    static Palette of(Context context) {
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES ? DARK : LIGHT;
    }

    /** A stable tint per category, used for avatars and breakdown bars. */
    int tint(String category) {
        return switch (category) {
            case "Groceries" -> dark ? 0xff8fd18a : 0xff2e7d32;
            case "Dining" -> dark ? 0xffffb27a : 0xffc25e10;
            case "Transport" -> dark ? 0xff8ab8ff : 0xff1f5fbf;
            case "Bills" -> dark ? 0xffc7a4ff : 0xff6a3fb5;
            case "Shopping" -> dark ? 0xffff9ec4 : 0xffb0306a;
            case "Health" -> dark ? 0xffff9a9a : 0xffc62828;
            case "Airtime" -> dark ? 0xff7fd8d0 : 0xff00796b;
            case "Entertainment" -> dark ? 0xffa9b4ff : 0xff3949ab;
            case "Education" -> dark ? 0xffd8b98f : 0xff8d6e3f;
            case "Family" -> dark ? 0xfff5a8d8 : 0xff9c3d7a;
            case "Uncategorized" -> warn;
            default -> muted;
        };
    }
}
