package ke.kigo.rill;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;
import java.util.function.IntConsumer;

/** Money in and out side by side for recent months. Tapping a month picks it. */
final class TrendChart extends View {
    record Point(String label, long in, long out) {}

    private final List<Point> points;
    private final int selected;
    private final int inColor;
    private final int outColor;
    private final int muted;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private IntConsumer onPick;

    TrendChart(Context context, List<Point> points, int selected, int inColor, int outColor, int muted) {
        super(context);
        this.points = points;
        this.selected = selected;
        this.inColor = inColor;
        this.outColor = outColor;
        this.muted = muted;
        density = context.getResources().getDisplayMetrics().density;
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(12 * density);
        label.setTypeface(Fonts.of(context, 500));
    }

    void setOnPick(IntConsumer listener) { onPick = listener; }

    @Override protected void onDraw(Canvas canvas) {
        int n = points.size();
        if (n == 0) return;
        float w = getWidth(), h = getHeight();
        float labelSpace = 24 * density;
        float chart = h - labelSpace;
        float group = w / n;
        float barWidth = Math.min(group * 0.24f, 13 * density);
        float gap = 3 * density;
        long max = 1;
        for (Point point : points) max = Math.max(max, Math.max(point.in(), point.out()));
        for (int i = 0; i < n; i++) {
            Point point = points.get(i);
            float centre = group * (i + 0.5f);
            int alpha = i == selected ? 255 : 80;
            drawBar(canvas, centre - gap / 2 - barWidth, barWidth, chart, point.in(), max, inColor, alpha);
            drawBar(canvas, centre + gap / 2, barWidth, chart, point.out(), max, outColor, alpha);
            label.setColor(i == selected ? Palette.of(getContext()).ink() : muted);
            canvas.drawText(point.label(), centre, h - 6 * density, label);
        }
    }

    private void drawBar(Canvas canvas, float left, float width, float chart, long value, long max, int color, int alpha) {
        float height = value <= 0 ? 0 : Math.max(3 * density, chart * value / (float) max);
        if (height == 0) {
            bar.setColor((color & 0x00ffffff) | 0x26000000);
            rect.set(left, chart - 2 * density, left + width, chart);
        } else {
            bar.setColor((color & 0x00ffffff) | (alpha << 24));
            rect.set(left, chart - height, left + width, chart);
        }
        canvas.drawRoundRect(rect, width / 2, width / 2, bar);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (onPick == null || points.isEmpty()) return false;
        if (event.getAction() == MotionEvent.ACTION_UP) {
            int index = (int) (event.getX() / (getWidth() / (float) points.size()));
            performClick();
            onPick.accept(Math.max(0, Math.min(points.size() - 1, index)));
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
