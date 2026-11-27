package ke.kigo.rill;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Typeface;

/** Manrope, bundled as a variable font, at the weights Rill uses. */
final class Fonts {
    private static Typeface family;

    private Fonts() {}

    static Typeface of(Context context, int weight) {
        if (family == null) {
            try {
                family = context.getResources().getFont(R.font.rill);
            } catch (Resources.NotFoundException missing) {
                family = Typeface.DEFAULT;
            }
        }
        return Typeface.create(family, weight, false);
    }
}
