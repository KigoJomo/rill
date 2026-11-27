package ke.kigo.rill;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

import android.view.View;

/** A pill switch with a white knob, drawn to match the rest of Rill rather than the platform switch. */
final class Toggle extends View {
    private static final ArgbEvaluator BLEND = new ArgbEvaluator();
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int on;
    private final int off;
    private boolean checked;
    private float position;

    Toggle(Context context, boolean checked, int on, int off) {
        super(context);
        this.on = on;
        this.off = off;
        this.checked = checked;
        position = checked ? 1f : 0f;
        knob.setColor(0xffffffff);
        knob.setShadowLayer(3f, 0f, 1f, 0x55000000);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    boolean isChecked() { return checked; }

    void setChecked(boolean value) {
        if (value == checked) return;
        checked = value;
        ValueAnimator slide = ValueAnimator.ofFloat(position, value ? 1f : 0f).setDuration(180);
        slide.addUpdateListener(a -> { position = (float) a.getAnimatedValue(); invalidate(); });
        slide.start();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension((int) (52 * density), (int) (32 * density));
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), r = h / 2f;
        track.setColor((int) BLEND.evaluate(position, off, on));
        canvas.drawRoundRect(0, 0, w, h, r, r, track);
        float inset = 2.5f * getResources().getDisplayMetrics().density;
        canvas.drawCircle(r + position * (w - 2 * r), r, r - inset, knob);
    }
}
