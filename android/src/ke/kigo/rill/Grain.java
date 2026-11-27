package ke.kigo.rill;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.Random;

/** A rounded gradient card with a soft highlight and film grain, like a printed bank card. */
final class Grain extends Drawable {
    private static Bitmap noise;

    private final int[] colors;
    private final float radius;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    Grain(int[] colors, float radius) {
        this.colors = colors;
        this.radius = radius;
        grain.setShader(new BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    /** Grain for any painted area: a tiling bitmap of faint light and dark specks. */
    static Bitmap noise() {
        if (noise == null) {
            int size = 160;
            int[] pixels = new int[size * size];
            Random random = new Random(7);
            for (int i = 0; i < pixels.length; i++) {
                int alpha = random.nextInt(34);
                pixels[i] = random.nextBoolean() ? (alpha << 24) | 0xffffff : (alpha << 24);
            }
            noise = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
        }
        return noise;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        box.set(bounds);
        fill.setShader(new LinearGradient(bounds.left, bounds.bottom, bounds.right, bounds.top,
                colors, null, Shader.TileMode.CLAMP));
        float r = Math.max(1, bounds.width() * 0.7f);
        glow.setShader(new RadialGradient(bounds.left + bounds.width() * 0.45f, bounds.top, r,
                0x40ffffff, 0x00ffffff, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        canvas.drawRoundRect(box, radius, radius, fill);
        canvas.drawRoundRect(box, radius, radius, glow);
        canvas.drawRoundRect(box, radius, radius, grain);
    }

    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { fill.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
