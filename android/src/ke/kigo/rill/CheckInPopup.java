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

import java.util.List;

/**
 * The after-payment check-in as a floating card over whatever app is open, with one-tap
 * categories. Swipe it down or tap × to leave the payment for later in Rill.
 */
final class CheckInPopup {
    private static final long STAY_MS = 16_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static View showing;
    private static WindowManager showingManager;
    /** The payment the showing card asks about, or null when it isn't asking (a confirmation, or already tagged). */
    private static Entry asking;
    /** +1 when the showing card sits at the bottom and leaves downwards, -1 at the top. */
    private static int edge = -1;
    private static Runnable timeout;
    private static Entry displayed;

    private CheckInPopup() {}

    static void hideForReceipt() { dismissNow(); }

    static void recheck(Context base) {
        MAIN.post(() -> {
            if (displayed == null) return;
            Entry current = Ledger.open(base).find(displayed.source(), displayed.reference());
            if (current == null || (!Notices.payment(current) && !current.equals(displayed))) dismissNow();
        });
    }

    /** True when Rill may draw over other apps and the phone is unlocked to see it. */
    static boolean available(Context context) {
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        return Settings.canDrawOverlays(context) && (keyguard == null || !keyguard.isKeyguardLocked());
    }

    static void show(Context base, Entry entry) {
        MAIN.post(() -> {
            if (ReceiptActivity.presenting()) return;
            Entry current = Ledger.open(base).find(entry.source(), entry.reference());
            if (current == null || !current.equals(entry)) return;
            boolean prompt = ReviewAlerts.needsPrompt(entry);
            try {
                if (available(base)) {
                    build(base, entry, prompt);
                    return;
                }
            } catch (RuntimeException refused) {
                // Fall back to one notification if the window was refused.
            }
            if (prompt) ReviewAlerts.notify(base, entry);
            else ReviewAlerts.notifySaved(base, entry);
        });
    }

    // Update errors are independent of the payment flow.
    static void note(Context base, Notices.Level level, String title, String detail, boolean problem, Intent open) {
        if (!Notice.shows(base, level, false)) return;
        MAIN.post(() -> {
            if (showing != null || ReceiptActivity.presenting() || !available(base)) return;
            try {
                Context context = windowContext(base);
                Runnable tap = open == null ? null : () -> context.startActivity(new Intent(open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                LinearLayout card = Notice.card(context, level, title, detail, problem, null, null, tap, CheckInPopup::dismiss);
                attach(context.getSystemService(WindowManager.class), Notice.frame(context, level, card), card,
                        context.getResources().getDisplayMetrics().density, Notices.stayMs(level, false), -1);
            } catch (RuntimeException refused) {
                // Overlay permission can be withdrawn at any time.
            }
        });
    }

    private static Context windowContext(Context base) {
        Display display = base.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        return base.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
    }

    private static void build(Context base, Entry entry, boolean prompt) {
        Context context = windowContext(base);
        Ledger ledger = Ledger.open(base);
        // An earlier unanswered card remains in Tag now, with no second interruption.
        dismissNow();
        PaymentReceipt receipt = ledger.receipt(entry.source(), entry.reference());
        float density = context.getResources().getDisplayMetrics().density;
        Palette p = Palette.of(context);
        Typeface strong = Fonts.of(context, 650);
        FrameLayout frame = new FrameLayout(context);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(new GlassDrawable(p.overlay(), 26 * density, density));
        card.setPadding(px(density, 14), px(density, 12), px(density, 8), px(density, 12));
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(-1, -2);
        layout.setMargins(px(density, 10), px(density, 6), px(density, 10), px(density, 12));
        frame.addView(card, layout);
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (context.getResources().getConfiguration().screenWidthDp >= 360) {
            top.addView(Notice.badge(context, density, 32, false), px(density, 32), px(density, 32));
        }
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(px(density, 8), 0, px(density, 6), 0);
        TextView amount = label(context, Money.format(entry.cents()), 18, p.ink(), Fonts.of(context, 750));
        copy.addView(amount);
        String payee = receipt != null ? receipt.recipient() : Names.pretty(entry.merchant());
        TextView name = label(context, payee, 14, p.ink(), Fonts.of(context, 500));
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(name);
        TextView status = label(context, prompt ? "What was it for?" : "✓  " + entry.category(),
                13, prompt ? p.muted() : p.positive(), strong);
        copy.addView(status);
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        Runnable edit = () -> {
            dismissNow();
            context.startActivity(new Intent(context, MainActivity.class).setAction(ReviewAlerts.ACTION_REVIEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(ReviewAlerts.EXTRA_REFERENCE, entry.reference()).putExtra(ReviewActions.EXTRA_SOURCE, entry.source()));
        };
        if (receipt != null) {
            TextView show = chip(context, density, "Show receipt", 0, strong, () -> {
                dismissNow();
                context.startActivity(ReceiptActivity.intent(context, entry));
            });
            show.setTextColor(Color.WHITE);
            show.setMaxWidth(px(density, 132));
            show.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                    new GlassDrawable(0xff205ecf, 22 * density, density), null));
            top.addView(show);
        }
        ImageView close = new ImageView(context);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(ColorStateList.valueOf(p.muted()));
        close.setPadding(px(density, 11), px(density, 11), px(density, 11), px(density, 11));
        close.setContentDescription("Dismiss");
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, oval()));
        top.addView(close, px(density, 42), px(density, 44));
        card.addView(top);
        if (prompt) {
            FlowLayout chips = new FlowLayout(context, px(density, 6));
            chips.setPadding(0, px(density, 10), px(density, 4), 0);
            boolean transfer = ReceiptParser.isAmbiguousTransfer(entry) || ledger.isPendingBankSend(entry);
            CustomCategories.custom(context);
            List<String> quick = ledger.topCategories(transfer ? 2 : 3);
            for (String category : quick) {
                chips.addView(chip(context, density, category, p.tint(category), strong,
                        () -> choose(context, entry, category, card, status, chips)));
            }
            if (transfer) chips.addView(chip(context, density, ledger.isPendingBankSend(entry) ? "My account" : "Transfer", 0, strong,
                    () -> choose(context, entry, ReviewActions.TRANSFER, card, status, chips)));
            TextView more = chip(context, density, "…", 0, strong, edit);
            more.setContentDescription("More categories");
            more.setMinWidth(px(density, 44));
            chips.addView(more);
            card.addView(chips);
        }
        card.setOnClickListener(v -> edit.run());
        close.setOnClickListener(view -> dismiss());
        swipeAway(card, density, 1);
        attach(context.getSystemService(WindowManager.class), frame, card, density, prompt ? STAY_MS : 7500, 1);
        displayed = entry;
        asking = prompt ? entry : null;
    }

    private static void attach(WindowManager windows, FrameLayout frame, View card, float density, long stayMs, int side) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_SECURE | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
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

    private static void choose(Context context, Entry entry, String choice, LinearLayout card, TextView status, FlowLayout chips) {
        if (asking == null) return;
        Entry saved = ReviewActions.apply(context, entry.source(), entry.reference(), choice);
        asking = null;
        if (saved == null) { dismiss(); return; }
        displayed = saved;
        ReviewAlerts.dismiss(context, entry.reference());
        if (saved.kind().equals("transfer") && !Reconcile.isMpesaSide(saved.source())) {
            dismiss();
            return;
        }
        chips.setVisibility(View.GONE);
        status.setText("✓  " + ReviewActions.message(saved));
        status.setTextColor(Palette.of(context).positive());
        card.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        if (timeout != null) MAIN.removeCallbacks(timeout);
        timeout = CheckInPopup::dismiss;
        MAIN.postDelayed(timeout, 5000);
    }

    private static TextView chip(Context context, float density, String label, int dot, Typeface face, Runnable onClick) {
        TextView chip = label(context, label, 14, Palette.of(context).ink(), face);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(px(density, 44));
        chip.setPadding(px(density, 8), 0, px(density, 8), 0);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                new GlassDrawable(Palette.of(context).glass(), -1, density), null));
        if (dot != 0) {
            GradientDrawable circle = oval();
            circle.setColor(dot);
            circle.setSize(px(density, 9), px(density, 9));
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(circle, null, null, null);
            chip.setCompoundDrawablePadding(px(density, 5));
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
        // A card that finishes leaving after the next one came in mustn't cancel the next one's timeout.
        if (timeout != null && showing == view) MAIN.removeCallbacks(timeout);
        try {
            if (view.isAttachedToWindow() && showingManager != null) showingManager.removeView(view);
        } catch (IllegalArgumentException gone) {
            // Already removed.
        }
        if (showing == view) { showing = null; asking = null; displayed = null; }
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
