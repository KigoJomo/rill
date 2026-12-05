package ke.kigo.rill;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.List;
import java.util.function.IntConsumer;

/** A thick ring chart with grainy segments. Tapping a segment reports its index. */
final class Donut extends View {
    record Slice(String name, long value, int color) {}

    private final List<Slice> slices;
    private final int selected;
    private final float thickness;
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    private final long total;
    private float progress = 1f;
    private IntConsumer onTap;

    Donut(Context context, List<Slice> slices, int selected, float thickness, boolean animate) {
        super(context);
        this.slices = slices;
        this.selected = selected;
        this.thickness = thickness;
        long sum = 0;
        for (Slice slice : slices) sum += slice.value();
        total = sum;
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(thickness);
        grain.setStyle(Paint.Style.STROKE);
        grain.setStrokeWidth(thickness);
        grain.setShader(new BitmapShader(Grain.noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        if (animate) {
            progress = 0f;
            ValueAnimator grow = ValueAnimator.ofFloat(0f, 1f).setDuration(750);
            grow.setInterpolator(new DecelerateInterpolator(1.6f));
            grow.addUpdateListener(a -> { progress = (float) a.getAnimatedValue(); invalidate(); });
            post(grow::start);
        }
    }

    void setOnSliceTap(IntConsumer listener) { onTap = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float size = Math.min(w, h);
        float inset = thickness / 2f + 1;
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        ring.set(left + inset, top + inset, left + size - inset, top + size - inset);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (total <= 0) {
            arc.setColor(Palette.of(getContext()).surfaceAlt());
            canvas.drawArc(ring, 0, 360, false, arc);
            return;
        }
        float start = -90f;
        float available = 360f * progress;
        for (int i = 0; i < slices.size(); i++) {
            Slice slice = slices.get(i);
            float sweep = 360f * slice.value() / total;
            float drawn = Math.min(sweep, available - (start + 90f));
            if (drawn <= 0) break;
            int color = slice.color();
            if (selected >= 0 && selected != i) color = (color & 0x00ffffff) | 0x4d000000;
            arc.setColor(color);
            // A hair of overlap hides anti-aliasing seams between neighbours.
            canvas.drawArc(ring, start, Math.min(drawn + 0.6f, 360f), false, arc);
            canvas.drawArc(ring, start, drawn, false, grain);
            start += sweep;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (onTap == null || total <= 0) return false;
        float dx = event.getX() - ring.centerX();
        float dy = event.getY() - ring.centerY();
        double distance = Math.hypot(dx, dy);
        double outer = ring.width() / 2f + thickness / 2f;
        double inner = ring.width() / 2f - thickness / 2f;
        if (distance < inner - thickness * 0.3 || distance > outer + thickness * 0.3) return false;
        if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (event.getAction() != MotionEvent.ACTION_UP) return true;
        double angle = (Math.toDegrees(Math.atan2(dy, dx)) + 90 + 360) % 360;
        double at = 0;
        for (int i = 0; i < slices.size(); i++) {
            at += 360.0 * slices.get(i).value() / total;
            if (angle <= at) {
                performClick();
                onTap.accept(i);
                return true;
            }
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
