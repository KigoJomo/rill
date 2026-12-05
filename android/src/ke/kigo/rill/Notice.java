package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Draws a notice: dark glass that drops in from the top, swipes back up, and is sized by how much
 * it matters (see {@link Notices.Level}). Used inside Rill and over other apps alike.
 */
final class Notice {
    /** Settings switch: show only questions, problems and anything you can undo. */
    static final String IMPORTANT_ONLY = "notices_important_only";
    static final int GLASS = 0xfb161618;
    static final int MUTED = 0xffa1a1a6;
    static final int ACTION = 0xff6ea8ff;
    static final int PROBLEM = 0xffff5a52;
    static final int GOOD = 0xff4fd18b;

    private Notice() {}

    static boolean importantOnly(Context context) {
        return prefs(context).getBoolean(IMPORTANT_ONLY, false);
    }

    static void setImportantOnly(Context context, boolean on) {
        prefs(context).edit().putBoolean(IMPORTANT_ONLY, on).apply();
    }

    static boolean shows(Context context, Notices.Level level, boolean hasAction) {
        return Notices.shows(importantOnly(context), level, hasAction, false);
    }

    static boolean shows(Context context, Notices.Level level, boolean hasAction, boolean asked) {
        return Notices.shows(importantOnly(context), level, hasAction, asked);
    }

    /**
     * Until when (uptime) a notice with an action, such as Undo, holds the top of Rill's screen.
     * Cards over other apps wait for it rather than cover the button.
     */
    static volatile long actionUntil;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE);
    }

    /**
     * The notice itself. A quiet one is a small capsule; a normal one a banner; an important one
     * a larger card. {@code problem} marks something that went wrong. Tapping the action runs
     * {@code onAction} and then {@code close}; tapping elsewhere runs {@code onTap}, if any.
     */
    static LinearLayout card(Context context, Notices.Level level, String title, String detail, boolean problem,
                             String action, Runnable onAction, Runnable onTap, Runnable close) {
        float density = context.getResources().getDisplayMetrics().density;
        boolean quiet = level == Notices.Level.QUIET, big = level == Notices.Level.IMPORTANT;
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(new GlassDrawable(Palette.of(context).overlay(), quiet ? -1 : (big ? 30 : 26) * density, density));
        card.setElevation(px(density, 8));
        if (quiet) {
            card.setPadding(px(density, 8), px(density, 7), px(density, 18), px(density, 7));
            card.addView(badge(context, density, 24, problem), new LinearLayout.LayoutParams(px(density, 24), px(density, 24)));
            TextView text = label(context, title, 14, Palette.of(context).ink(), Fonts.of(context, 600));
            text.setSingleLine();
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setPadding(px(density, 9), 0, 0, 0);
            card.addView(text, new LinearLayout.LayoutParams(-2, -2));
        } else {
            int logo = big ? 40 : 30;
            card.setPadding(px(density, big ? 16 : 12), px(density, big ? 16 : 11), px(density, action == null ? 18 : 6), px(density, big ? 16 : 11));
            card.addView(badge(context, density, logo, problem), new LinearLayout.LayoutParams(px(density, logo), px(density, logo)));
            LinearLayout copy = new LinearLayout(context);
            copy.setOrientation(LinearLayout.VERTICAL);
            copy.setPadding(px(density, 12), 0, px(density, 4), 0);
            TextView head = label(context, title, big ? 16 : 15, Palette.of(context).ink(), Fonts.of(context, 600));
            head.setMaxLines(2);
            head.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(head);
            if (detail != null && !detail.isEmpty()) {
                TextView sub = label(context, detail, big ? 14 : 13, Palette.of(context).muted(), Fonts.of(context, 400));
                sub.setMaxLines(big ? 3 : 2);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                sub.setPadding(0, px(density, 2), 0, 0);
                copy.addView(sub);
            }
            card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            if (action != null) {
                TextView button = label(context, action, 15, Palette.of(context).link(), Fonts.of(context, 600));
                button.setGravity(Gravity.CENTER);
                button.setMinHeight(px(density, 40));
                button.setPadding(px(density, 14), 0, px(density, 14), 0);
                GradientDrawable pill = new GradientDrawable();
                pill.setCornerRadius(px(density, 20));
                pill.setColor(Color.WHITE);
                button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), null, pill));
                button.setOnClickListener(view -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    close.run();
                    if (onAction != null) onAction.run();
                });
                card.addView(button, new LinearLayout.LayoutParams(-2, -2));
            }
        }
        card.setContentDescription(detail == null ? title : title + ". " + detail);
        card.setOnClickListener(view -> {
            close.run();
            if (onTap != null) onTap.run();
        });
        swipeUp(card, density, close);
        return card;
    }

    /**
     * A window just big enough for one notice at the top of the screen, below the status bar. It
     * never takes focus, and touches beside the notice reach whatever is underneath.
     */
    static WindowManager.LayoutParams window(Notices.Level level, int type, boolean secure) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                level == Notices.Level.QUIET ? WindowManager.LayoutParams.WRAP_CONTENT : WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | (secure ? WindowManager.LayoutParams.FLAG_SECURE : 0),
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.setFitInsetsTypes(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
        params.setTitle("Rill notice");
        return params;
    }

    /** A frame for one notice, ready for {@link #window}. */
    static FrameLayout frame(Context context, Notices.Level level, View card) {
        FrameLayout frame = new FrameLayout(context);
        frame.setClipChildren(false);
        frame.setClipToPadding(false);
        frame.addView(card, place(context, level, 0));
        return frame;
    }

    /** Where a notice sits in its top-anchored frame: capsules centred, banners edge to edge. */
    static FrameLayout.LayoutParams place(Context context, Notices.Level level, int top) {
        float density = context.getResources().getDisplayMetrics().density;
        boolean quiet = level == Notices.Level.QUIET;
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(quiet ? -2 : -1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int side = px(density, quiet ? 24 : 10);
        params.setMargins(side, top + px(density, 8), side, px(density, 20));
        return params;
    }

    /** Drops in from above with a little overshoot; an important notice also taps the phone. */
    static void enter(View card, Notices.Level level, boolean problem) {
        float density = card.getResources().getDisplayMetrics().density;
        card.setAlpha(0f);
        card.setTranslationY(-(level == Notices.Level.QUIET ? 40 : 90) * density);
        card.setScaleX(0.86f);
        card.setScaleY(0.86f);
        card.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setDuration(level == Notices.Level.QUIET ? 380 : 520)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
        if (level == Notices.Level.IMPORTANT) {
            card.post(() -> card.performHapticFeedback(problem ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.CONFIRM));
        }
    }

    /** Slides back up and fades, then runs {@code gone}. */
    static void leave(View card, Runnable gone) {
        card.animate().cancel();
        card.animate().alpha(0f).translationY(-Math.max(card.getHeight(), 1) * 0.6f).scaleX(0.92f).scaleY(0.92f)
                .setDuration(240).setInterpolator(new DecelerateInterpolator())
                .withEndAction(gone).start();
    }

    /** The Rill drop on its gradient, or a red mark for a problem. */
    static View badge(Context context, float density, int size, boolean problem) {
        FrameLayout logo = new FrameLayout(context);
        if (problem) {
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(PROBLEM);
            logo.setBackground(circle);
            TextView mark = label(context, "!", Math.max(12, size * 0.5f), Color.WHITE, Fonts.of(context, 800));
            mark.setGravity(Gravity.CENTER);
            logo.addView(mark, new FrameLayout.LayoutParams(-1, -1));
            return logo;
        }
        logo.setBackground(new Grain(new int[]{0xff071a4e, 0xff1a4cb4, 0xff4a8ade, 0xff9c84d8}, size / 2f * density));
        ImageView drop = new ImageView(context);
        drop.setImageResource(R.drawable.ic_stat_rill);
        drop.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        logo.addView(drop, new FrameLayout.LayoutParams(px(density, size / 2), px(density, size / 2), Gravity.CENTER));
        return logo;
    }

    /** Swipe up to put it away; a light touch is a tap. */
    static void swipeUp(View card, float density, Runnable close) {
        float[] start = new float[1];
        card.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> start[0] = event.getRawY();
                case MotionEvent.ACTION_MOVE -> {
                    float moved = event.getRawY() - start[0];
                    // Up follows the finger; down only gives a little, like a rubber band.
                    view.setTranslationY(moved < 0 ? moved : (float) Math.sqrt(moved) * 3);
                }
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    float moved = event.getRawY() - start[0];
                    if (moved < -36 * density) close.run();
                    else view.animate().translationY(0).setDuration(180).start();
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(moved) < 8 * density) view.performClick();
                }
                default -> { }
            }
            return true;
        });
    }

    private static TextView label(Context context, String text, float sp, int color, Typeface face) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(face);
        return view;
    }

    private static int px(float density, int dp) {
        return (int) (dp * density + 0.5f);
    }
}
