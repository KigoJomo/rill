package ke.kigo.rill;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Lays children out left to right and wraps them onto new rows, for chip groups. */
final class FlowLayout extends ViewGroup {
    private final int gap;

    FlowLayout(Context context, int gapPx) {
        super(context);
        gap = gapPx;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0;
        int y = 0;
        int rowHeight = 0;
        int widest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int w = child.getMeasuredWidth();
            if (x > 0 && x + w > available) {
                x = 0;
                y += rowHeight + gap;
                rowHeight = 0;
            }
            x += w + gap;
            widest = Math.max(widest, x - gap);
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
        }
        int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                ? widest + getPaddingLeft() + getPaddingRight() : MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, y + rowHeight + getPaddingTop() + getPaddingBottom());
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int available = right - left - getPaddingLeft() - getPaddingRight();
        int x = 0;
        int y = 0;
        int rowHeight = 0;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int w = child.getMeasuredWidth();
            int h = child.getMeasuredHeight();
            if (x > 0 && x + w > available) {
                x = 0;
                y += rowHeight + gap;
                rowHeight = 0;
            }
            int l = rtl ? right - left - getPaddingRight() - x - w : getPaddingLeft() + x;
            child.layout(l, getPaddingTop() + y, l + w, getPaddingTop() + y + h);
            x += w + gap;
            rowHeight = Math.max(rowHeight, h);
        }
    }
}
