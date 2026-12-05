package ke.kigo.rill;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * A rounded gauge: how much is left, filled from the bottom (or the left) in a category's colour.
 * It glides to a new level when the level changes, and can be drawn as an empty dashed outline for
 * something still to add.
 */
final class Fill extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final float density;
    private final float radius;
    private final boolean across;
    private int color;
    private float level, shown;
    private boolean dashed;
    private ValueAnimator glide;

    /** {@code across} fills from the left, like a bar; otherwise it fills from the bottom. */
    Fill(Context context, float radiusDp, boolean across) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        radius = radiusDp * density;
        this.across = across;
        track.setColor(across ? Palette.of(context).surfaceAlt() : 0xff1f1f22);
        grain.setShader(new BitmapShader(Grain.noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(1.5f * density);
        outline.setColor(Palette.of(context).dark() ? 0x66ffffff : 0x66717c91);
        outline.setPathEffect(new DashPathEffect(new float[]{6 * density, 5 * density}, 0));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** An empty outline drawn in dashes: something still to add. */
    Fill dashed() {
        dashed = true;
        return this;
    }

    void setTrack(int value) {
        track.setColor(value);
        invalidate();
    }

    void setColor(int value) {
        color = value;
        paint.setShader(null);
        invalidate();
    }

    /** 0 is empty, 1 is full. */
    void setLevel(float value, boolean animate) {
        float target = Math.max(0f, Math.min(1f, value));
        level = target;
        if (glide != null) glide.cancel();
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            shown = target;
            invalidate();
            return;
        }
        glide = ValueAnimator.ofFloat(shown, target).setDuration(700);
        glide.setInterpolator(new DecelerateInterpolator(1.6f));
        glide.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        glide.start();
    }

    float level() {
        return level;
    }

    @Override protected void onDetachedFromWindow() {
        if (glide != null) glide.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        paint.setShader(null);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (dashed) {
            float inset = outline.getStrokeWidth() / 2;
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, outline);
            return;
        }
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRect(box, track);
        if (shown > 0.001f) {
            if (paint.getShader() == null) {
                paint.setShader(across
                        ? new LinearGradient(0, 0, w, 0, color, lighten(color), Shader.TileMode.CLAMP)
                        : new LinearGradient(0, 0, 0, h, lighten(color), color, Shader.TileMode.CLAMP));
            }
            if (across) {
                canvas.drawRect(0, 0, w * shown, h, paint);
                canvas.drawRect(0, 0, w * shown, h, grain);
            } else {
                canvas.drawRect(0, h * (1f - shown), w, h, paint);
                canvas.drawRect(0, h * (1f - shown), w, h, grain);
            }
        }
        canvas.restore();
    }

    private static int lighten(int color) {
        int r = (color >> 16) & 0xff, g = (color >> 8) & 0xff, b = color & 0xff;
        r += (255 - r) / 5; g += (255 - g) / 5; b += (255 - b) / 5;
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }
}
