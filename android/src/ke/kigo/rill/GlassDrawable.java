package ke.kigo.rill;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The surface of a piece of glass: a faint tint, a sheen across the top, and a rim that catches
 * light on the top-left and bottom-right edges. A radius below zero makes a pill.
 */
final class GlassDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final RectF edge = new RectF();
    private final float radius;
    private final float stroke;
    private final float light;
    /** On a pale surface the rim is drawn in ink, since white on white leaves no edge. */
    private boolean onLight;
    private int ink;

    GlassDrawable(int tint, float radius, float stroke) {
        this(tint, radius, stroke, 1f);
    }

    GlassDrawable(int tint, float radius, float stroke, float light) {
        this.radius = radius;
        this.stroke = stroke;
        this.light = light;
        fill.setColor(tint);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(stroke);
    }

    /**
     * For a pale surface: the rim becomes a soft ink line, darker where white glass would catch
     * the light, and the sheen goes, so chips and buttons keep their edge on white sheets.
     */
    GlassDrawable onLight(int inkColor) {
        onLight = true;
        ink = inkColor & 0xffffff;
        return this;
    }

    private int white(float alpha) {
        return ((int) (Math.min(1f, alpha * light) * 255) << 24) | 0xffffff;
    }

    private int edge(float alpha) {
        if (!onLight) return white(alpha);
        return ((int) ((0.12f + alpha * 0.16f) * 255) << 24) | ink;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        box.set(bounds);
        edge.set(bounds);
        edge.inset(stroke / 2f, stroke / 2f);
        float w = bounds.width(), h = bounds.height();
        float reach = Math.min(w, h * 2.2f);
        rim.setShader(new LinearGradient(bounds.left, bounds.top, bounds.left + reach, bounds.top + reach * h / Math.max(w, 1) + h,
                new int[]{edge(0.62f), edge(0.10f), edge(0.04f), edge(0.10f), edge(0.38f)},
                new float[]{0f, 0.22f, 0.5f, 0.78f, 1f}, Shader.TileMode.MIRROR));
        sheen.setShader(new LinearGradient(0, bounds.top, 0, bounds.top + h * 0.55f,
                onLight ? 0 : white(0.13f), white(0f), Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        float r = radius < 0 ? box.height() / 2f : radius;
        canvas.drawRoundRect(box, r, r, fill);
        canvas.drawRoundRect(box, r, r, sheen);
        canvas.drawRoundRect(edge, Math.max(0, r - stroke / 2f), Math.max(0, r - stroke / 2f), rim);
    }

    /** The rounded shape, so anything clipped or outlined by this drawable follows its corners. */
    @Override public void getOutline(android.graphics.Outline outline) {
        float r = radius < 0 ? box.height() / 2f : radius;
        outline.setRoundRect(getBounds(), r);
        outline.setAlpha(0f);
    }

    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { fill.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
