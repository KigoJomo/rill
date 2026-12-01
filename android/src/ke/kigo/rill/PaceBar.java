package ke.kigo.rill;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * How much of a budget line is used, with a small tick where spending "should" be by today.
 * Past the plan, the bar fills and the overspend shows as a brighter end.
 */
final class PaceBar extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint over = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float used;
    private final float pace;
    private final float density;
    private float shown = 1f;

    /**
     * @param used  spent over planned; above 1 when over
     * @param pace  0 to 1, where today sits in the period; below 0 for no tick
     */
    PaceBar(Context context, float used, float pace, int color, int overColor, int trackColor, int tickColor, boolean animate) {
        super(context);
        this.used = Math.max(0f, used);
        this.pace = pace;
        density = context.getResources().getDisplayMetrics().density;
        track.setColor(trackColor);
        fill.setColor(color);
        over.setColor(overColor);
        tick.setColor(tickColor);
        tick.setStrokeWidth(2 * density);
        tick.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (animate && used > 0) {
            shown = 0f;
            ValueAnimator grow = ValueAnimator.ofFloat(0f, 1f).setDuration(650);
            grow.setInterpolator(new DecelerateInterpolator(1.6f));
            grow.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            post(grow::start);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float barTop = (h - barHeight()) / 2f, barBottom = barTop + barHeight();
        float r = barHeight() / 2f;
        canvas.drawRoundRect(0, barTop, w, barBottom, r, r, track);
        float value = used * shown;
        if (value > 0) {
            if (used <= 1f) {
                canvas.drawRoundRect(0, barTop, Math.max(barHeight(), w * value), barBottom, r, r, fill);
            } else {
                // Over plan: the planned part, then what went past it.
                float planned = w / used;
                canvas.drawRoundRect(0, barTop, w * Math.min(1f, shown), barBottom, r, r, over);
                if (shown >= 1f) canvas.drawRoundRect(0, barTop, Math.max(barHeight(), planned - density), barBottom, r, r, fill);
            }
        }
        if (pace > 0f && pace < 1f) {
            float x = w * pace;
            canvas.drawLine(x, 0 + density, x, h - density, tick);
        }
    }

    private float barHeight() {
        return Math.min(getHeight(), 6 * density);
    }
}
