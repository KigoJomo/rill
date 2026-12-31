package ke.kigo.rill;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * What three taps on the logo pour out: their last 30 days, one thing at a time. The logo's drop
 * floods the screen, every tap ripples and pours in the next colour from under the finger, and the
 * last one drains back into the logo.
 */
final class Surprise {
    private static final int[] BERRY = {0xff21051f, 0xff7a1b5c, 0xffd8558c, 0xffffb08a};
    private static final int[][] COLOURS = {Onboarding.OCEAN, Onboarding.LAGOON, Onboarding.DUSK, BERRY, Onboarding.EMBER};
    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final int WHITE = 0xffffffff, SOFT = 0xd9ffffff;

    private final MainActivity host;
    private final View logo;
    private final FrameLayout stage;
    private final FrameLayout pages;
    private final Ripples ripples;
    private final LinearLayout marks;
    private final List<Consumer<LinearLayout>> story = new ArrayList<>();
    private int at = -1;
    private boolean pouring, closing;
    private float touchX, touchY;

    Surprise(MainActivity host, View logo, Highlights look) {
        this.host = host;
        this.logo = logo;
        tell(look);
        pages = new FrameLayout(host);
        ripples = new Ripples(host);
        marks = new LinearLayout(host);
        stage = new FrameLayout(host) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                touchX = event.getX();
                touchY = event.getY();
                return super.dispatchTouchEvent(event);
            }
        };
        stage.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        stage.addView(ripples, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-1, host.dp(3), Gravity.TOP);
        top.setMargins(host.dp(24), host.dp(14), host.dp(24), 0);
        stage.addView(marks, top);
        for (int i = 0; story.size() > 1 && i < story.size(); i++) {
            LinearLayout.LayoutParams part = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0) part.setMarginStart(host.dp(6));
            marks.addView(new View(host), part);
        }
        stage.setOnApplyWindowInsetsListener((view, insets) -> {
            top.topMargin = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top + host.dp(14);
            marks.setLayoutParams(top);
            return insets;
        });
        stage.setOnClickListener(view -> {
            if (pouring || closing) return;
            stage.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            ripples.drop(touchX, touchY);
            if (at + 1 < story.size()) pour(touchX, touchY);
            else close();
        });
        ((ViewGroup) host.getWindow().getDecorView()).addView(stage, new ViewGroup.LayoutParams(-1, -1));
        stage.requestApplyInsets();
        stage.post(() -> {
            float[] from = middle();
            ripples.drop(from[0], from[1]);
            pour(from[0], from[1]);
        });
    }

    private void tell(Highlights look) {
        if (!look.enough()) {
            story.add(page -> {
                big(page, "You found me");
                small(page, "Come back after a few payments.");
            });
            return;
        }
        story.add(page -> {
            small(page, "Your last 30 days");
            count(big(page, ""), look.payments());
            small(page, "payments");
        });
        if (look.favourite() != null) story.add(page -> {
            small(page, "Your favourite");
            big(page, Names.pretty(look.favourite()));
            small(page, look.visits() + " payments");
        });
        if (look.busiest() >= 0) story.add(page -> {
            small(page, "Your busiest day");
            big(page, DAYS[look.busiest()]);
            week(page, look.days(), look.busiest());
        });
        if (look.quiet() > 0) story.add(page -> {
            small(page, "You spent nothing on");
            count(big(page, ""), look.quiet());
            small(page, look.quiet() == 1 ? "day" : "days");
        });
        story.add(page -> {
            if (look.category() != null) badge(page, look.category());
            small(page, "You are");
            big(page, look.title());
            if (look.category() != null) small(page, look.times() + " " + look.category().toLowerCase(java.util.Locale.ENGLISH) + (look.times() == 1 ? " payment" : " payments"));
        });
    }

    /** The next page comes in as a drop spreading from a point. */
    private void pour(float x, float y) {
        if (closing || !stage.isAttachedToWindow()) return;
        pouring = true;
        at++;
        View before = pages.getChildCount() > 0 ? pages.getChildAt(pages.getChildCount() - 1) : null;
        LinearLayout page = host.column();
        page.setGravity(Gravity.CENTER);
        page.setPadding(host.dp(28), host.dp(60), host.dp(28), host.dp(60));
        page.setBackground(new Grain(COLOURS[at % COLOURS.length], 0));
        story.get(at).accept(page);
        page.setVisibility(View.INVISIBLE);
        pages.addView(page, new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < marks.getChildCount(); i++) {
            marks.getChildAt(i).setBackground(host.rounded(i <= at ? WHITE : 0x40ffffff, 0, 2));
        }
        page.post(() -> {
            if (closing || !page.isAttachedToWindow()) return;
            page.setVisibility(View.VISIBLE);
            Animator flood = ViewAnimationUtils.createCircularReveal(page, (int) x, (int) y, 0, reach(x, y));
            flood.setDuration(before == null ? 900 : 700);
            flood.setInterpolator(new PathInterpolator(0.3f, 0f, 0.1f, 1f));
            flood.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator done) {
                    if (before != null) pages.removeView(before);
                    pouring = false;
                }
            });
            flood.start();
            StringBuilder said = new StringBuilder();
            for (int i = 0; i < page.getChildCount(); i++) {
                View part = page.getChildAt(i);
                if (part instanceof TextView line) said.append(line.getText()).append(' ');
                part.setAlpha(0f);
                part.setTranslationY(host.dp(28));
                part.animate().alpha(1f).translationY(0).setStartDelay(260 + i * 110L).setDuration(560)
                        .setInterpolator(new OvershootInterpolator(1.1f)).start();
            }
            stage.setContentDescription(said.toString().trim());
        });
    }

    /** Everything drains back into the logo. */
    void close() {
        if (closing) return;
        closing = true;
        if (!pages.isAttachedToWindow()) {
            gone();
            return;
        }
        marks.setVisibility(View.GONE);
        float[] to = middle();
        Animator drain = ViewAnimationUtils.createCircularReveal(pages, (int) to[0], (int) to[1], reach(to[0], to[1]), 0);
        drain.setDuration(560);
        drain.setInterpolator(new PathInterpolator(0.5f, 0f, 0.2f, 1f));
        drain.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator done) {
                gone();
                logo.setScaleX(1.3f);
                logo.setScaleY(1.3f);
                logo.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(420).setInterpolator(new OvershootInterpolator(3f)).start();
            }
        });
        drain.start();
    }

    private void gone() {
        pages.setVisibility(View.INVISIBLE);
        if (host.surprise == this) host.surprise = null;
        stage.post(() -> {
            if (stage.getParent() instanceof ViewGroup parent) parent.removeView(stage);
        });
    }

    /** The logo's centre on screen, or the top left if Home was rebuilt behind this. */
    private float[] middle() {
        if (!logo.isAttachedToWindow()) return new float[]{host.dp(46), host.dp(90)};
        int[] there = new int[2], here = new int[2];
        logo.getLocationInWindow(there);
        stage.getLocationInWindow(here);
        return new float[]{there[0] - here[0] + logo.getWidth() / 2f, there[1] - here[1] + logo.getHeight() / 2f};
    }

    private float reach(float x, float y) {
        return (float) Math.hypot(Math.max(x, stage.getWidth() - x), Math.max(y, stage.getHeight() - y));
    }

    // ---------------------------------------------------------------- what's on a page

    private TextView big(LinearLayout page, String value) {
        TextView line = host.text(page, value, 56, WHITE, false);
        line.setGravity(Gravity.CENTER);
        line.setMaxLines(3);
        line.setEllipsize(TextUtils.TruncateAt.END);
        line.setPadding(0, host.dp(8), 0, host.dp(8));
        // Whole words only: a long one gets smaller, never broken in two.
        float room = host.getResources().getDisplayMetrics().widthPixels - host.dp(56);
        float widest = 1;
        for (String word : value.split("\\s+")) widest = Math.max(widest, line.getPaint().measureText(word));
        if (widest > room) line.setTextSize(TypedValue.COMPLEX_UNIT_PX, line.getTextSize() * room / widest * 0.98f);
        return line;
    }

    private void small(LinearLayout page, String value) {
        host.text(page, value, 20, SOFT, false).setGravity(Gravity.CENTER);
    }

    private void count(TextView figure, int value) {
        figure.setTextSize(96);
        figure.setText("0");
        ValueAnimator up = ValueAnimator.ofInt(0, value).setDuration(1100);
        up.setStartDelay(420);
        up.setInterpolator(new PathInterpolator(0.1f, 0.6f, 0.1f, 1f));
        up.addUpdateListener(step -> figure.setText(String.valueOf(step.getAnimatedValue())));
        up.start();
    }

    private void badge(LinearLayout page, String category) {
        ImageView icon = new ImageView(host);
        icon.setImageResource(Icons.category(category));
        icon.setColorFilter(WHITE);
        icon.setPadding(host.dp(24), host.dp(24), host.dp(24), host.dp(24));
        icon.setBackground(host.rounded(0x2effffff, 0, 48));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(host.dp(96), host.dp(96));
        size.bottomMargin = host.dp(28);
        size.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(icon, size);
    }

    /** Seven bars, one a day, growing up from the line. */
    private void week(LinearLayout page, int[] days, int busiest) {
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.BOTTOM);
        for (int i = 0; i < 7; i++) {
            LinearLayout day = host.column();
            day.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            View bar = new View(host);
            bar.setBackground(host.rounded(i == busiest ? WHITE : 0x59ffffff, 0, 9));
            int height = host.dp(10 + Math.round(110f * days[i] / Math.max(1, days[busiest])));
            day.addView(bar, new LinearLayout.LayoutParams(host.dp(18), height));
            bar.setPivotY(height);
            bar.setScaleY(0f);
            bar.animate().scaleY(1f).setStartDelay(520 + i * 60L).setDuration(620).setInterpolator(new OvershootInterpolator(1.6f)).start();
            TextView name = host.text(day, DAYS[i].substring(0, 1), 14, i == busiest ? WHITE : SOFT, i == busiest);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, host.dp(8), 0, 0);
            row.addView(day, new LinearLayout.LayoutParams(0, -1, 1));
        }
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, host.dp(170));
        size.topMargin = host.dp(28);
        page.addView(row, size);
    }

    /** Rings spreading from where a drop landed. */
    private static final class Ripples extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;
        private float x, y, time = 1f;
        private ValueAnimator spread;

        Ripples(Context context) {
            super(context);
            dp = getResources().getDisplayMetrics().density;
            ring.setStyle(Paint.Style.STROKE);
            ring.setColor(WHITE);
        }

        void drop(float atX, float atY) {
            x = atX;
            y = atY;
            if (spread != null) spread.cancel();
            spread = ValueAnimator.ofFloat(0f, 1f).setDuration(1300);
            spread.setInterpolator(new PathInterpolator(0.1f, 0.5f, 0.3f, 1f));
            spread.addUpdateListener(step -> {
                time = (float) step.getAnimatedValue();
                invalidate();
            });
            spread.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (spread != null) spread.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (time >= 1f) return;
            for (int i = 0; i < 3; i++) {
                float own = Math.min(1f, Math.max(0f, time * 1.3f - i * 0.15f));
                if (own <= 0f || own >= 1f) continue;
                ring.setAlpha(Math.round(150 * (1f - own)));
                ring.setStrokeWidth(dp * (1f + 5f * (1f - own)));
                canvas.drawCircle(x, y, dp * 260 * own, ring);
            }
        }
    }
}
