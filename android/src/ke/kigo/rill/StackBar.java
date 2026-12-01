package ke.kigo.rill;

import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.List;

/** One rounded bar split into parts, such as income split into savings, spending and the rest. */
final class StackBar extends View {
    record Part(long value, int color) {}

    private final List<Part> parts;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final float gap;

    StackBar(Context context, List<Part> parts) {
        super(context);
        this.parts = parts;
        gap = 2 * context.getResources().getDisplayMetrics().density;
        grain.setShader(new BitmapShader(Grain.noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), r = h / 2f;
        long total = 0;
        int visible = 0;
        for (Part part : parts) if (part.value() > 0) { total += part.value(); visible++; }
        clip.reset();
        clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        if (total <= 0) {
            paint.setColor(0x1fffffff);
            canvas.drawRect(0, 0, w, h, paint);
            canvas.restore();
            return;
        }
        float available = w - gap * Math.max(0, visible - 1);
        float x = 0;
        for (Part part : parts) {
            if (part.value() <= 0) continue;
            float width = Math.max(gap, available * part.value() / total);
            rect.set(x, 0, Math.min(w, x + width), h);
            paint.setColor(part.color());
            canvas.drawRect(rect, paint);
            canvas.drawRect(rect, grain);
            x += width + gap;
        }
        canvas.restore();
    }
}
