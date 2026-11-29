package ke.kigo.rill;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Display;
import android.view.Gravity;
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

import java.util.List;

/**
 * The after-payment check-in as a floating card over whatever app is open, with one-tap
 * categories. Swipe it up or tap × to leave the payment for later in Rill.
 */
final class CheckInPopup {
    private static final long STAY_MS = 45_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static View showing;
    private static WindowManager showingManager;
    /** The payment the showing card asks about, or null when it isn't asking (a confirmation, or already tagged). */
    private static Entry asking;
    /** +1 when the showing card sits at the bottom and leaves downwards, -1 at the top. */
    private static int edge = -1;
    private static Runnable timeout;

    private CheckInPopup() {}

    /** True when Rill may draw over other apps and the phone is unlocked to see it. */
    static boolean available(Context context) {
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        return Settings.canDrawOverlays(context) && (keyguard == null || !keyguard.isKeyguardLocked());
    }

    static void show(Context base, Entry entry) {
        MAIN.post(() -> {
            try {
                build(base, entry);
            } catch (RuntimeException failed) {
                // An overlay refused by the system falls back to the notification.
                ReviewAlerts.notify(base, entry);
            }
        });
    }

    /** A short "saved to" card. It never pushes aside a card that's still asking about a payment. */
    static void saved(Context base, Entry entry, String message, String detail) {
        MAIN.post(() -> {
            if (showing != null && asking != null) {
                ReviewAlerts.notifySaved(base, entry, message, detail);
                return;
            }
            try {
                buildSaved(base, entry, message, detail);
            } catch (RuntimeException failed) {
                ReviewAlerts.notifySaved(base, entry, message, detail);
            }
        });
    }

    /** A new card replaces the old one; a payment still waiting for an answer moves to a notification. */
    private static void displace(Context base, Entry next) {
        Entry waiting = asking;
        dismissNow();
        if (waiting == null || waiting.reference().equals(next.reference())) return;
        Entry fresh = Ledger.open(base).find(waiting.source(), waiting.reference());
        if (fresh != null && !Ledger.open(base).reviewed().contains(fresh.source() + ":" + fresh.reference())) {
            ReviewAlerts.notify(base, fresh);
        }
    }

    private static void buildSaved(Context base, Entry entry, String message, String detail) {
        Display display = base.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        Context context = base.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        WindowManager windows = context.getSystemService(WindowManager.class);
        dismissNow();
        float density = context.getResources().getDisplayMetrics().density;
        FrameLayout frame = new FrameLayout(context);
        frame.setClipToPadding(false);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(new GlassDrawable(0xfb161618, 30 * density, density));
        card.setPadding(px(density, 14), px(density, 12), px(density, 16), px(density, 12));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2);
        cardParams.setMargins(px(density, 10), px(density, 8), px(density, 10), px(density, 20));
        frame.addView(card, cardParams);
        card.addView(logo(context, density, 34), new LinearLayout.LayoutParams(px(density, 34), px(density, 34)));
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(px(density, 12), 0, 0, 0);
        TextView title = label(context, "✓  " + message, 15, Color.WHITE, Fonts.of(context, 600));
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(title);
        copy.addView(label(context, detail, 13, 0xffa1a1a6, Fonts.of(context, 400)));
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        card.setOnClickListener(view -> {
            dismiss();
            context.startActivity(new Intent(context, MainActivity.class).setAction(ReviewAlerts.ACTION_REVIEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(ReviewAlerts.EXTRA_REFERENCE, entry.reference()));
        });
        swipeAway(card, density, 1);
        // At the bottom: the SMS app's own banner covers the top of the screen for a few seconds.
        attach(windows, frame, card, density, 5000, 1);
        asking = null;
    }

    private static FrameLayout logo(Context context, float density, int size) {
        FrameLayout logo = new FrameLayout(context);
        logo.setBackground(new Grain(new int[]{0xff071a4e, 0xff1a4cb4, 0xff4a8ade, 0xff9c84d8}, size / 2f * density));
        ImageView drop = new ImageView(context);
        drop.setImageResource(R.drawable.ic_stat_rill);
        drop.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        logo.addView(drop, new FrameLayout.LayoutParams(px(density, size / 2), px(density, size / 2), Gravity.CENTER));
        return logo;
    }

    private static void build(Context base, Entry entry) {
        Display display = base.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        Context context = base.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        WindowManager windows = context.getSystemService(WindowManager.class);
        displace(base, entry);
        float density = context.getResources().getDisplayMetrics().density;
        Typeface regular = Fonts.of(context, 400);
        Typeface strong = Fonts.of(context, 600);

        FrameLayout frame = new FrameLayout(context);
        frame.setClipToPadding(false);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(new GlassDrawable(0xfb161618, 30 * density, density));
        card.setPadding(px(density, 18), px(density, 16), px(density, 12), px(density, 16));
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(-1, -2);
        cardParams.setMargins(px(density, 10), px(density, 8), px(density, 10), px(density, 20));
        frame.addView(card, cardParams);

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(logo(context, density, 40), new LinearLayout.LayoutParams(px(density, 40), px(density, 40)));
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(px(density, 12), 0, px(density, 4), 0);
        boolean transfer = ReceiptParser.isAmbiguousTransfer(entry);
        TextView title = label(context, Money.format(entry.cents()) + (transfer ? " to " : " at ") + Names.pretty(entry.merchant()), 16, Color.WHITE, strong);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(title);
        Entry asExpense = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), "expense", entry.category());
        long saving = SavingPlan.load(context).contribution(asExpense);
        TextView question = label(context, saving > 0 ? "What was it for? Tag it to put " + Money.format(saving) + " toward " + Accounts.current(context).name() + "."
                : "What was it for?", 13, 0xffa1a1a6, regular);
        copy.addView(question);
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView close = new ImageView(context);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(ColorStateList.valueOf(0xffa1a1a6));
        close.setPadding(px(density, 10), px(density, 10), px(density, 10), px(density, 10));
        close.setContentDescription("Later");
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), null, oval()));
        top.addView(close, new LinearLayout.LayoutParams(px(density, 40), px(density, 40)));
        card.addView(top);

        FlowLayout chips = new FlowLayout(context, px(density, 8));
        chips.setPadding(0, px(density, 14), px(density, 6), 0);
        Palette palette = Palette.DARK;
        CustomCategories.custom(context);
        List<String> quick = Ledger.open(context).topCategories(transfer ? 4 : 5);
        for (String category : quick) {
            chips.addView(chip(context, density, category, palette.tint(category), strong, () -> choose(context, entry, category, card, title, question, chips)));
        }
        if (transfer) {
            chips.addView(chip(context, density, "Transfer", 0, strong, () -> choose(context, entry, ReviewActions.TRANSFER, card, title, question, chips)));
        }
        chips.addView(chip(context, density, "More…", 0, strong, () -> {
            dismiss();
            context.startActivity(new Intent(context, MainActivity.class).setAction(ReviewAlerts.ACTION_REVIEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(ReviewAlerts.EXTRA_REFERENCE, entry.reference()));
        }));
        card.addView(chips);
        close.setOnClickListener(view -> dismiss());
        swipeAway(card, density, -1);

        attach(windows, frame, card, density, STAY_MS, -1);
        asking = entry;
    }

    private static void attach(WindowManager windows, FrameLayout frame, View card, float density, long stayMs, int side) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = side > 0 ? Gravity.BOTTOM : Gravity.TOP;
        params.setFitInsetsTypes((side > 0 ? WindowInsets.Type.navigationBars() : WindowInsets.Type.statusBars())
                | WindowInsets.Type.displayCutout());
        params.setTitle("Rill check-in");
        windows.addView(frame, params);
        showing = frame;
        edge = side;
        showingManager = windows;

        card.setAlpha(0f);
        card.setTranslationY(side * 90 * density);
        card.setScaleX(0.86f);
        card.setScaleY(0.86f);
        card.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f).setDuration(520)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
        timeout = CheckInPopup::dismiss;
        MAIN.postDelayed(timeout, stayMs);
    }

    private static void choose(Context context, Entry entry, String choice, LinearLayout card, TextView title, TextView question, FlowLayout chips) {
        Entry saved = ReviewActions.apply(context, entry.reference(), choice);
        asking = null;
        if (saved == null) { dismiss(); return; }
        ReviewAlerts.dismiss(context, entry.reference());
        chips.animate().alpha(0f).setDuration(150).withEndAction(() -> chips.setVisibility(View.GONE)).start();
        title.setSingleLine(false);
        title.setMaxLines(2);
        title.setText("✓  " + ReviewActions.message(context, saved));
        question.setText(Money.format(saved.cents()) + " · " + Names.pretty(saved.merchant()));
        card.animate().scaleX(1.03f).scaleY(1.03f).setDuration(140).withEndAction(() ->
                card.animate().scaleX(1f).scaleY(1f).setDuration(220).start()).start();
        if (timeout != null) MAIN.removeCallbacks(timeout);
        timeout = CheckInPopup::dismiss;
        MAIN.postDelayed(timeout, 1800);
    }

    private static TextView chip(Context context, float density, String label, int dot, Typeface face, Runnable onClick) {
        TextView chip = label(context, label, 14, Color.WHITE, face);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(px(density, 40));
        chip.setPadding(px(density, 14), 0, px(density, 14), 0);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                new GlassDrawable(0x1fffffff, -1, density), null));
        if (dot != 0) {
            GradientDrawable circle = oval();
            circle.setColor(dot);
            circle.setSize(px(density, 9), px(density, 9));
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(circle, null, null, null);
            chip.setCompoundDrawablePadding(px(density, 8));
        }
        chip.setOnClickListener(view -> onClick.run());
        return chip;
    }

    /** Swipe towards the card's own edge ({@code side}: -1 up, +1 down) to put it away. */
    private static void swipeAway(View card, float density, int side) {
        float[] start = new float[1];
        card.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> start[0] = event.getRawY();
                case MotionEvent.ACTION_MOVE -> view.setTranslationY(side * Math.max(0, side * (event.getRawY() - start[0])));
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    float moved = event.getRawY() - start[0];
                    if (side * moved > 48 * density) dismiss();
                    else view.animate().translationY(0).setDuration(180).start();
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(moved) < 8 * density) view.performClick();
                }
                default -> { }
            }
            return true;
        });
    }

    static void dismiss() {
        View view = showing;
        if (view == null) return;
        View card = ((FrameLayout) view).getChildAt(0);
        card.animate().alpha(0f).translationY(edge * card.getHeight() * 0.6f).scaleX(0.92f).scaleY(0.92f).setDuration(260)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) { remove(view); }
                }).start();
    }

    private static void dismissNow() {
        if (showing != null) remove(showing);
    }

    private static void remove(View view) {
        if (timeout != null) MAIN.removeCallbacks(timeout);
        try {
            if (view.isAttachedToWindow() && showingManager != null) showingManager.removeView(view);
        } catch (IllegalArgumentException gone) {
            // Already removed.
        }
        if (showing == view) { showing = null; asking = null; }
    }

    private static TextView label(Context context, String text, int sp, int color, Typeface face) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(face);
        return view;
    }

    private static GradientDrawable oval() {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(Color.WHITE);
        return shape;
    }

    private static int px(float density, int dp) {
        return (int) (dp * density + 0.5f);
    }
}
