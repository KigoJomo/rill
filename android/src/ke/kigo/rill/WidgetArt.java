package ke.kigo.rill;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.RemoteViews;
import java.util.EnumMap;

/** Rill's own Grain artwork, rendered once per surface and shared by RemoteViews variants. */
final class WidgetArt {
    enum Surface { NEUTRAL, BUDGET, SAVINGS, CASH, OVER }
    private static final EnumMap<Surface, Bitmap> images = new EnumMap<>(Surface.class);

    static void apply(Context context, RemoteViews views, int root, int image, Surface surface, boolean mini) {
        surface = WidgetOptions.surface(context, surface);
        boolean dark = Palette.of(context).dark();
        views.setInt(root, "setBackgroundResource", mini
                ? (dark ? R.drawable.widget_surface_mini_dark : R.drawable.widget_surface_mini_light)
                : (dark ? R.drawable.widget_surface_dark : R.drawable.widget_surface_light));
        views.setViewVisibility(image, surface == Surface.NEUTRAL ? View.GONE : View.VISIBLE);
        if (surface != Surface.NEUTRAL) views.setImageViewBitmap(image, image(surface));
    }

    static int ink(Context context, Surface surface) {
        surface = WidgetOptions.surface(context, surface);
        return surface == Surface.NEUTRAL ? (Palette.of(context).dark() ? 0xfff8f9fc : 0xff182033)
                : surface == Surface.CASH ? 0xff281a08 : 0xffffffff;
    }

    static int label(Context context, Surface surface) {
        surface = WidgetOptions.surface(context, surface);
        return surface == Surface.NEUTRAL ? (Palette.of(context).dark() ? 0xffbdc3ce : 0xff5c6472)
                : surface == Surface.CASH ? 0xff51330d : 0xe8ffffff;
    }

    private static synchronized Bitmap image(Surface surface) {
        Bitmap existing = images.get(surface);
        if (existing != null) return existing;
        int[] colors = switch (surface) {
            case BUDGET -> new int[]{0xff123d91, 0xff2259c4, 0xff447bd4};
            case SAVINGS -> new int[]{0xff071a4e, 0xff1a4cb4, 0xff4a8ade, 0xff9c84d8};
            case CASH -> new int[]{0xffee9630, 0xfff8ae47};
            case OVER -> new int[]{0xff84243b, 0xffb83a4e, 0xffcd5965};
            default -> throw new IllegalArgumentException("No neutral artwork");
        };
        Bitmap bitmap = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888);
        Grain grain = new Grain(colors, 0);
        grain.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        grain.draw(new Canvas(bitmap));
        images.put(surface, bitmap);
        return bitmap;
    }
}
