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
 * categories. Swipe it down or tap × to leave the payment for later in Rill. Left alone until it
 * goes by itself, it becomes a notification, so a payment nobody noticed is still there to tag.
 */
final class CheckInPopup {
    private static final long STAY_MS = 16_000;
    /** Long enough to look through every category. */
    private static final long BROWSE_MS = 45_000;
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
                android.util.Log.w("CheckInPopup", "Card refused", refused);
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
        // The next payment takes the place of one still waiting for an answer.
        Entry waiting = asking;
        dismissNow();
        if (waiting != null && !waiting.reference().equals(entry.reference())) ReviewAlerts.missed(base, waiting);
        PaymentReceipt receipt = ledger.receipt(entry.source(), entry.reference());
        float density = context.getResources().getDisplayMetrics().density;
        Palette p = Palette.of(context);
        Typeface strong = Fonts.of(context, 650);
        FrameLayout frame = new FrameLayout(context);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(new GlassDrawable(p.overlay(), 28 * density, density));
        card.setElevation(px(density, 10));
        card.setPadding(px(density, 16), px(density, 14), px(density, 10), px(density, 14));
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(-1, -2);
        layout.setMargins(px(density, 10), px(density, 6), px(density, 10), px(density, 12));
        frame.addView(card, layout);

        // Who and how much, then the receipt for whoever's checking it.
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (context.getResources().getConfiguration().screenWidthDp >= 360) {
            top.addView(Notice.badge(context, density, 40, false), px(density, 40), px(density, 40));
        }
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(px(density, 12), 0, px(density, 8), 0);
        String via = receipt != null ? receipt.issuer() : entry.source();
        TextView eyebrow = label(context, "Paid · " + via, 12, p.muted(), Fonts.of(context, 600));
        eyebrow.setSingleLine();
        eyebrow.setEllipsize(TextUtils.TruncateAt.END);
        eyebrow.setLetterSpacing(.02f);
        copy.addView(eyebrow);
        TextView amount = label(context, Money.format(entry.cents()), 22, p.ink(), Fonts.of(context, 750));
        amount.setLetterSpacing(-0.02f);
        amount.setFontFeatureSettings("lnum");
        amount.setSingleLine();
        copy.addView(amount);
        String payee = receipt != null ? receipt.recipient() : Names.pretty(entry.merchant());
        TextView name = label(context, payee, 14, p.ink(), Fonts.of(context, 500));
        name.setAlpha(.86f);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(name);
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        Runnable edit = () -> {
            dismissNow();
            context.startActivity(new Intent(context, MainActivity.class).setAction(ReviewAlerts.ACTION_REVIEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(ReviewAlerts.EXTRA_REFERENCE, entry.reference()).putExtra(ReviewActions.EXTRA_SOURCE, entry.source()));
        };
        if (receipt != null) {
            TextView show = chip(context, density, "Receipt", 0, strong, () -> {
                dismissNow();
                context.startActivity(ReceiptActivity.intent(context, entry));
            });
            android.graphics.drawable.Drawable icon = context.getDrawable(R.drawable.ic_receipt).mutate();
            icon.setTint(p.ink());
            icon.setBounds(0, 0, px(density, 18), px(density, 18));
            show.setCompoundDrawablesRelative(icon, null, null, null);
            show.setCompoundDrawablePadding(px(density, 6));
            show.setPadding(px(density, 12), 0, px(density, 14), 0);
            show.setMinHeight(px(density, 40));
            show.setContentDescription("Show receipt");
            top.addView(show, new LinearLayout.LayoutParams(-2, px(density, 40)));
        }
        ImageView close = new ImageView(context);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(ColorStateList.valueOf(p.muted()));
        close.setPadding(px(density, 9), px(density, 9), px(density, 9), px(density, 9));
        close.setContentDescription("Dismiss");
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, oval()));
        LinearLayout.LayoutParams closeAt = new LinearLayout.LayoutParams(px(density, 38), px(density, 38));
        closeAt.setMarginStart(px(density, 4));
        closeAt.gravity = Gravity.TOP;
        top.addView(close, closeAt);
        card.addView(top);

        // The question, or what it was filed under when Rill already knows.
        TextView status = label(context, prompt ? "What was it for?" : entry.category(), 13,
                prompt ? p.muted() : p.positive(), strong);
        status.setPadding(px(density, 2), px(density, 14), 0, px(density, 8));
        if (!prompt) confirmed(context, status, density);
        card.addView(status);
        LinearLayout chips = new LinearLayout(context);
        if (prompt) {
            chips.setPadding(0, 0, px(density, 6), 0);
            boolean transfer = ReceiptParser.isAmbiguousTransfer(entry) || ledger.isPendingBankSend(entry);
            CustomCategories.custom(context);
            List<String> quick = ledger.topCategories(transfer ? 2 : 3);
            for (String category : quick) {
                segment(chips, chip(context, density, category, p.tint(category), strong,
                        () -> choose(context, entry, category, card, status, chips)), density, true);
            }
            if (transfer) segment(chips, chip(context, density, ledger.isPendingBankSend(entry) ? "My account" : "Transfer", 0, strong,
                    () -> choose(context, entry, ReviewActions.TRANSFER, card, status, chips)), density, true);
            TextView more = chip(context, density, "", 0, strong, () -> showAll(base, context, entry, card, status, chips));
            android.graphics.drawable.Drawable dots = context.getDrawable(R.drawable.ic_more).mutate();
            dots.setTint(p.ink());
            dots.setBounds(0, 0, px(density, 20), px(density, 20));
            more.setCompoundDrawablesRelative(dots, null, null, null);
            more.setPadding(px(density, 12), 0, px(density, 12), 0);
            more.setContentDescription("More categories");
            segment(chips, more, density, false);
            card.addView(chips);
        }

        long stay = prompt ? STAY_MS : 7500;
        // While it's asking, a tap opens the rest of the categories here. Nothing leaves the app underneath.
        card.setOnClickListener(v -> {
            if (asking == entry) showAll(base, context, entry, card, status, chips);
            else edit.run();
        });
        close.setOnClickListener(view -> dismiss());
        swipeAway(card, density, 1);
        attach(context.getSystemService(WindowManager.class), frame, card, density, stay, 1);
        displayed = entry;
        asking = prompt ? entry : null;
        if (prompt) {
            waitFor(base, entry, stay);
        }
    }

    /** Gives the card this long to be answered before it becomes a notification. */
    private static void waitFor(Context base, Entry entry, long stay) {
        if (timeout != null) MAIN.removeCallbacks(timeout);
        timeout = () -> {
            boolean unanswered = asking == entry;
            dismiss();
            if (unanswered) ReviewAlerts.missed(base, entry);
        };
        MAIN.postDelayed(timeout, stay);
    }

    /** Swaps the row of quick categories for every category, in the same card. */
    private static void showAll(Context base, Context context, Entry entry, LinearLayout card, TextView status, LinearLayout chips) {
        if (asking != entry || chips.getTag() != null) return;
        chips.setTag("all");
        waitFor(base, entry, BROWSE_MS);
        float density = context.getResources().getDisplayMetrics().density;
        Palette p = Palette.of(context);
        Typeface strong = Fonts.of(context, 650);
        Ledger ledger = Ledger.open(base);
        List<String> names = new java.util.ArrayList<>(CustomCategories.all(context));
        java.util.Map<String, Integer> usage = ledger.categoryUsage();
        names.remove(Categories.OTHER);
        names.sort((a, b) -> Integer.compare(usage.getOrDefault(b, 0), usage.getOrDefault(a, 0)));
        names.add(Categories.OTHER);
        FlowLayout flow = new FlowLayout(context, px(density, 6));
        boolean bankSend = ledger.isPendingBankSend(entry);
        if (bankSend || ReceiptParser.isAmbiguousTransfer(entry)) {
            flow.addView(chip(context, density, bankSend ? "My account" : "Transfer", 0, strong,
                    () -> choose(context, entry, ReviewActions.TRANSFER, card, status, chips)));
        }
        for (String category : names) {
            TextView chip = chip(context, density, category, p.tint(category), strong,
                    () -> choose(context, entry, category, card, status, chips));
            chip.setPadding(px(density, 13), 0, px(density, 13), 0);
            flow.addView(chip);
        }
        android.widget.ScrollView list = new android.widget.ScrollView(context);
        list.setVerticalScrollBarEnabled(false);
        list.addView(flow);
        list.setOnScrollChangeListener((view, x, y, oldX, oldY) -> { if (asking == entry) waitFor(base, entry, BROWSE_MS); });
        // Never more than about half the screen, so the app underneath stays in view.
        int width = chips.getWidth() - chips.getPaddingLeft() - chips.getPaddingRight();
        flow.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int most = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.4f);
        chips.removeAllViews();
        chips.addView(list, new LinearLayout.LayoutParams(-1, Math.min(most, flow.getMeasuredHeight())));
        list.setAlpha(0f);
        list.animate().alpha(1f).setDuration(220).start();
        card.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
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

    /** Category chips share the row evenly; the ⋯ chip keeps its own width. */
    private static void segment(LinearLayout row, TextView chip, float density, boolean stretch) {
        chip.setSingleLine();
        chip.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(stretch ? 0 : -2, px(density, 42), stretch ? 1 : 0);
        if (row.getChildCount() > 0) at.setMarginStart(px(density, 6));
        row.addView(chip, at);
    }

    /** A green tick in front of what the payment was filed under. */
    private static void confirmed(Context context, TextView status, float density) {
        android.graphics.drawable.Drawable tick = context.getDrawable(R.drawable.ic_check).mutate();
        tick.setTint(Palette.of(context).positive());
        tick.setBounds(0, 0, px(density, 16), px(density, 16));
        status.setCompoundDrawablesRelative(tick, null, null, null);
        status.setCompoundDrawablePadding(px(density, 6));
        status.setTextColor(Palette.of(context).positive());
    }

    private static void choose(Context context, Entry entry, String choice, LinearLayout card, TextView status, View chips) {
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
        status.setText(ReviewActions.message(saved));
        confirmed(context, status, context.getResources().getDisplayMetrics().density);
        card.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        if (timeout != null) MAIN.removeCallbacks(timeout);
        timeout = CheckInPopup::dismiss;
        MAIN.postDelayed(timeout, 5000);
    }

    private static TextView chip(Context context, float density, String label, int dot, Typeface face, Runnable onClick) {
        TextView chip = label(context, label, 14, Palette.of(context).ink(), face);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(px(density, 42));
        chip.setPadding(px(density, 10), 0, px(density, 10), 0);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                new GlassDrawable(Palette.of(context).glass(), -1, density), null));
        if (dot != 0) {
            // Inline, so the dot stays beside its word when the chip is wider than the text.
            GradientDrawable circle = oval();
            circle.setColor(dot);
            circle.setBounds(0, 0, px(density, 8), px(density, 8));
            android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder("\u00a0 " + label);
            text.setSpan(new android.text.style.ImageSpan(circle, android.text.style.ImageSpan.ALIGN_CENTER), 0, 1, 0);
            chip.setText(text);
            chip.setContentDescription(label);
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
