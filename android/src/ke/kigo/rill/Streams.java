package ke.kigo.rill;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Water running from words in a message down to where they land in an entry. Laid over both, it
 * finds the words itself, so it follows any text size.
 */
final class Streams extends View {
    private record Stream(TextView from, TextView to, int color) {}

    private final List<Stream> streams = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path part = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final Rect box = new Rect();
    private final float[] point = new float[2];
    private final float density;
    private float reach = 1f;
    /** Where the drop is along its stream; past 1 it has landed and is waiting to go again. */
    private float drop = 2f;
    private ValueAnimator running, dripping;

    Streams(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void add(TextView from, TextView to, int color) { streams.add(new Stream(from, to, color)); }

    /** Runs the water down once, then lets a drop follow it now and then. {@code landed} runs as it arrives. */
    void run(long delay, Runnable landed) {
        reach = 0f;
        boolean[] told = new boolean[1];
        running = ValueAnimator.ofFloat(0f, 1f).setDuration(900);
        running.setStartDelay(delay);
        running.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
        running.addUpdateListener(a -> {
            reach = (float) a.getAnimatedValue();
            if (reach > 0.8f && !told[0]) { told[0] = true; landed.run(); }
            invalidate();
        });
        running.start();
        dripping = ValueAnimator.ofFloat(0f, 2f).setDuration(3200);
        dripping.setStartDelay(delay + 1300);
        dripping.setInterpolator(new LinearInterpolator());
        dripping.setRepeatCount(ValueAnimator.INFINITE);
        dripping.addUpdateListener(a -> { drop = (float) a.getAnimatedValue(); if (drop < 1.1f) invalidate(); });
        dripping.start();
    }

    /** Takes the size of what it's laid over, never adding to it. */
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightSpec) : 0);
    }

    @Override protected void onDetachedFromWindow() {
        if (running != null) running.cancel();
        if (dripping != null) dripping.cancel();
        super.onDetachedFromWindow();
    }

    /** The middle of a word, and its top or bottom edge, in this view's coordinates. */
    private void locate(TextView word, boolean bottom) {
        box.set(0, 0, word.getWidth(), word.getHeight());
        ((ViewGroup) getParent()).offsetDescendantRectToMyCoords(word, box);
        float text = Math.min(word.getPaint().measureText(word.getText().toString()),
                word.getWidth() - word.getPaddingLeft() - word.getPaddingRight());
        point[0] = box.left + word.getPaddingLeft() + text / 2f - getLeft();
        point[1] = (bottom ? box.bottom : box.top) - getTop();
    }

    @Override protected void onDraw(Canvas canvas) {
        for (Stream stream : streams) {
            locate(stream.from(), true);
            float x0 = point[0], y0 = point[1] + 2 * density;
            locate(stream.to(), false);
            float x1 = point[0], y1 = point[1] - 5 * density;
            float bend = (y1 - y0) * 0.55f;
            path.reset();
            path.moveTo(x0, y0);
            path.cubicTo(x0, y0 + bend, x1, y1 - bend, x1, y1);
            measure.setPath(path, false);
            float length = measure.getLength();
            part.reset();
            measure.getSegment(0, length * reach, part, true);
            if (reach > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(stream.color() & 0xffffff | 0x38000000);
                paint.setStrokeWidth(9 * density);
                canvas.drawPath(part, paint);
                paint.setColor(stream.color());
                paint.setStrokeWidth(2.5f * density);
                canvas.drawPath(part, paint);
            }
            float head = reach < 1f ? reach : drop;
            if (head > 0f && head <= 1f && measure.getPosTan(length * head, point, null)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xffffffff);
                canvas.drawCircle(point[0], point[1], 4.5f * density, paint);
            }
        }
    }
}
