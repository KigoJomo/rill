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
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * A jar of water: the level is how much is left. It sways gently, rises and falls smoothly when the
 * level changes, and can be drawn as an empty dashed outline for money that has no jar yet.
 */
final class Jar extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Path wave = new Path();
    private final RectF box = new RectF();
    private final float density;
    private final float radius;
    private int color;
    private float level, shown;
    private float phase;
    private boolean dashed;
    private ValueAnimator sway, rise;

    Jar(Context context, float radiusDp) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        radius = radiusDp * density;
        track.setColor(0xff1f1f22);
        grain.setShader(new BitmapShader(Grain.noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(1.5f * density);
        outline.setColor(0x66ffffff);
        outline.setPathEffect(new DashPathEffect(new float[]{6 * density, 5 * density}, 0));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** An empty jar drawn in dashes: money waiting for a job, or a jar still to add. */
    Jar dashed() {
        dashed = true;
        return this;
    }

    void setColor(int value) {
        color = value;
        water.setShader(null);
        invalidate();
    }

    /** 0 is empty, 1 is full. The water rises or falls to it. */
    void setLevel(float value, boolean animate) {
        float target = Math.max(0f, Math.min(1f, value));
        level = target;
        if (rise != null) rise.cancel();
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            shown = target;
            invalidate();
            return;
        }
        rise = ValueAnimator.ofFloat(shown, target).setDuration(900);
        rise.setInterpolator(new OvershootInterpolator(0.8f));
        rise.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        rise.start();
    }

    float level() {
        return level;
    }

    /** The level a touch at {@code y} points to, for dragging the water up and down. */
    float levelAt(float y) {
        float h = getHeight();
        return h <= 0 ? level : Math.max(0f, Math.min(1f, 1f - y / h));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (dashed || !ValueAnimator.areAnimatorsEnabled()) return;
        sway = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI)).setDuration(3600);
        sway.setRepeatCount(ValueAnimator.INFINITE);
        sway.setInterpolator(new LinearInterpolator());
        sway.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        sway.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (sway != null) sway.cancel();
        if (rise != null) rise.cancel();
        sway = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        water.setShader(null);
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
            if (water.getShader() == null) {
                // Lighter at the surface, deeper below, like water in a glass.
                water.setShader(new LinearGradient(0, 0, 0, h, lighten(color), color, Shader.TileMode.CLAMP));
            }
            back.setColor((color & 0x00ffffff) | 0x55000000);
            float amplitude = Math.min(5 * density, h * 0.04f) * (shown >= 0.999f ? 0.3f : 1f);
            float top = h * (1f - shown);
            drawWave(canvas, w, h, top - amplitude * 0.6f, amplitude * 0.8f, phase + 1.7f, back);
            drawWave(canvas, w, h, top, amplitude, phase, water);
            drawWave(canvas, w, h, top, amplitude, phase, grain);
        }
        canvas.restore();
    }

    private void drawWave(Canvas canvas, float w, float h, float top, float amplitude, float offset, Paint paint) {
        wave.reset();
        wave.moveTo(0, h);
        float step = Math.max(4 * density, w / 40);
        for (float x = 0; x <= w + step; x += step) {
            float y = top + amplitude * (float) Math.sin(offset + x / w * 2 * Math.PI);
            wave.lineTo(x, y);
        }
        wave.lineTo(w, h);
        wave.close();
        canvas.drawPath(wave, paint);
    }

    private static int lighten(int color) {
        int r = (color >> 16) & 0xff, g = (color >> 8) & 0xff, b = color & 0xff;
        r += (255 - r) / 4; g += (255 - g) / 4; b += (255 - b) / 4;
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }
}
