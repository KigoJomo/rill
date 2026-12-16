package ke.kigo.rill;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** An opaque, read-only screen. Only a ledger key crosses the activity boundary. */
public final class ReceiptActivity extends Activity {
    private static final String LATEST = "ke.kigo.rill.LAST_RECEIPT";
    private static volatile int visible;
    private String source, reference;
    private Palette palette;
    private PaymentReceipt shown;
    private boolean loaded;
    private TextView clock;
    private ObjectAnimator pulse;
    private final Runnable ticker = this::tick;
    private static final java.time.format.DateTimeFormatter LIVE =
            java.time.format.DateTimeFormatter.ofPattern("h:mm:ss a", java.util.Locale.ENGLISH);
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refresh(); }
    };

    static boolean presenting() { return visible > 0; }

    static Intent intent(Context context, Entry entry) {
        Intent show = new Intent(context, ReceiptActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (entry == null) return show.setAction(LATEST);
        return show.setData(new Uri.Builder().scheme("rill").authority("receipt")
                .appendPath(entry.source()).appendPath(entry.reference()).build())
                .putExtra("source", entry.source()).putExtra("reference", entry.reference());
    }

    static PendingIntent pending(Context context, Entry entry) {
        return PendingIntent.getActivity(context, 4, intent(context, entry), PendingIntent.FLAG_IMMUTABLE);
    }

    @Override protected void onCreate(Bundle state) {
        palette = Palette.of(this);
        if (!palette.dark()) setTheme(R.style.AppThemeLight);
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // Like a boarding pass: bright enough to read in the sun while it's held out.
        WindowManager.LayoutParams bright = getWindow().getAttributes();
        bright.screenBrightness = .9f;
        getWindow().setAttributes(bright);
        getWindow().setHideOverlayWindows(true);
        getWindow().setDecorFitsSystemWindows(false);
        source = getIntent().getStringExtra("source");
        reference = getIntent().getStringExtra("reference");
        if (state != null) {
            source = state.getString("source");
            reference = state.getString("reference");
        } else if (LATEST.equals(getIntent().getAction())) {
            PaymentReceipt latest = Ledger.open(this).lastReceipt();
            if (latest != null) {
                source = latest.source();
                reference = latest.reference();
            }
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("source", source);
        out.putString("reference", reference);
    }

    @Override protected void onStart() {
        super.onStart();
        visible++;
        CheckInPopup.hideForReceipt();
        registerReceiver(changes, new IntentFilter(ReceiptNotifications.ACTION_CHANGED), RECEIVER_NOT_EXPORTED);
        refresh();
    }

    @Override protected void onStop() {
        unregisterReceiver(changes);
        if (clock != null) clock.removeCallbacks(ticker);
        if (pulse != null) pulse.cancel();
        visible--;
        super.onStop();
    }

    private void refresh() {
        // Pin the original even if a later payment arrives, but withdraw it immediately on reversal.
        PaymentReceipt receipt = reference == null || source == null ? null : Ledger.open(this).receipt(source, reference);
        if (loaded && java.util.Objects.equals(shown, receipt)) return;
        boolean first = !loaded;
        shown = receipt;
        loaded = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.bg());
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(safe.left + dp(20), safe.top + dp(12), safe.right + dp(20), safe.bottom + dp(16));
            return insets;
        });

        // Top: close on the left, and a ticking clock that tells a conductor this isn't a screenshot.
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(ColorStateList.valueOf(palette.ink()));
        close.setPadding(dp(11), dp(11), dp(11), dp(11));
        close.setContentDescription("Close");
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple()), pill(palette.surface(), 22), null));
        close.setOnClickListener(v -> finish());
        bar.addView(close, dp(44), dp(44));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (receipt != null) {
            LinearLayout live = new LinearLayout(this);
            live.setGravity(Gravity.CENTER_VERTICAL);
            live.setPadding(dp(12), 0, dp(14), 0);
            live.setBackground(pill(palette.surface(), 18));
            View dot = new View(this);
            GradientDrawable green = new GradientDrawable();
            green.setShape(GradientDrawable.OVAL);
            green.setColor(palette.positive());
            dot.setBackground(green);
            LinearLayout.LayoutParams dotSize = new LinearLayout.LayoutParams(dp(8), dp(8));
            dotSize.setMarginEnd(dp(8));
            live.addView(dot, dotSize);
            pulse = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, .25f);
            pulse.setDuration(900);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.start();
            clock = label("", 13, 600, palette.ink());
            clock.setFontFeatureSettings("tnum, lnum");
            live.addView(clock);
            live.setContentDescription("Live time");
            bar.addView(live, new LinearLayout.LayoutParams(-2, dp(36)));
            tick();
        }
        root.addView(bar, -1, -2);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, dp(16), 0, dp(16));
        scroll.addView(body, -1, -2);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (receipt == null) {
            body.addView(mark(R.drawable.ic_receipt, palette.surface(), palette.muted()), dp(64), dp(64));
            TextView head = label(reference == null ? "No receipt yet" : "Receipt unavailable", 22, 700, palette.ink());
            head.setPadding(0, dp(18), 0, dp(6));
            body.addView(head, -1, -2);
            if (reference != null) body.addView(label("Reversed or removed", 15, 500, palette.muted()), -1, -2);
        } else {
            View ticket = ticket(receipt);
            body.addView(ticket, -1, -2);
            if (first) {
                ticket.setAlpha(0f);
                ticket.setTranslationY(dp(28));
                ticket.animate().alpha(1f).translationY(0).setDuration(420).setStartDelay(60)
                        .setInterpolator(new DecelerateInterpolator(2f)).start();
            }
        }
        TextView done = label("Done", 16, 650, palette.onPrimary());
        done.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple()), pill(palette.primary(), 28), null));
        done.setMinHeight(dp(56));
        done.setOnClickListener(v -> finish());
        root.addView(done, -1, -2);
        setContentView(root);
    }

    /** The receipt itself: a ticket with the amount up top, a torn perforation, then the details. */
    private View ticket(PaymentReceipt receipt) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pill(palette.surface(), 30));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(dp(22), dp(28), dp(22), dp(24));
        top.addView(mark(R.drawable.ic_check, palette.positiveBg(), palette.positive()), dp(52), dp(52));
        TextView sent = label("Payment sent", 14, 600, palette.muted());
        sent.setPadding(0, dp(14), 0, dp(2));
        top.addView(sent, -1, -2);
        String amount = Money.format(receipt.cents());
        android.text.SpannableString money = new android.text.SpannableString(amount);
        money.setSpan(new android.text.style.RelativeSizeSpan(.42f), 0, Math.min(3, amount.length()), 0);
        money.setSpan(new android.text.style.ForegroundColorSpan(palette.muted()), 0, Math.min(3, amount.length()), 0);
        TextView value = label(money, 58, 750, palette.ink());
        value.setLetterSpacing(-0.03f);
        value.setFontFeatureSettings("lnum");
        value.setMaxLines(1);
        value.setAutoSizeTextTypeUniformWithConfiguration(20, 58, 1, TypedValue.COMPLEX_UNIT_DIP);
        top.addView(value, -1, dp(76));
        TextView to = label("to", 14, 500, palette.muted());
        to.setPadding(0, dp(2), 0, 0);
        top.addView(to, -1, -2);
        TextView name = label(receipt.recipient(), 22, 700, palette.ink());
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, dp(2), 0, 0);
        top.addView(name, -1, -2);
        card.addView(top, -1, -2);

        card.addView(new Perforation(this, palette.bg(), palette.border(), dp(1), dp(11)), -1, dp(24));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(22), dp(10), dp(22), dp(18));
        // A bank's send to M-PESA carries M-PESA's code, which is the one the other side can check.
        boolean mpesaRef = receipt.channel().startsWith("M-PESA");
        TextView code = detail(details, mpesaRef ? "M-PESA reference" : "Reference", receipt.reference());
        code.setLetterSpacing(.08f);
        code.setTypeface(Fonts.of(this, 750));
        detail(details, "Paid with", mpesaRef ? receipt.source() : receipt.issuer());
        detail(details, "Date", receipt.day());
        detail(details, receipt.receivedTime() ? "SMS received" : "Time", receipt.clock());
        card.addView(details, -1, -2);
        return card;
    }

    private TextView detail(LinearLayout parent, String name, String shown) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(40));
        TextView key = label(name, 14, 500, palette.muted());
        key.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.addView(key, new LinearLayout.LayoutParams(-2, -2));
        TextView value = label(shown, 15, 650, palette.ink());
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        value.setFontFeatureSettings("lnum");
        value.setSingleLine();
        value.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        right.setMarginStart(dp(16));
        row.addView(value, right);
        parent.addView(row, -1, -2);
        return value;
    }

    private View mark(int icon, int background, int tint) {
        ImageView view = new ImageView(this);
        view.setImageResource(icon);
        view.setImageTintList(ColorStateList.valueOf(tint));
        view.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(background);
        view.setBackground(circle);
        return view;
    }

    private GradientDrawable pill(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private void tick() {
        if (clock == null) return;
        clock.setText("Live · " + LIVE.format(java.time.LocalTime.now(java.time.ZoneId.of("Africa/Nairobi"))));
        clock.removeCallbacks(ticker);
        clock.postDelayed(ticker, 1000 - System.currentTimeMillis() % 1000);
    }

    /** A dashed tear line with a half-circle bite out of each edge, cut in the page colour. */
    private static final class Perforation extends View {
        private final android.graphics.Paint dash = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint bite = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float notch;

        Perforation(Context context, int page, int line, float stroke, float notch) {
            super(context);
            this.notch = notch;
            dash.setColor(line);
            dash.setStrokeWidth(stroke * 1.5f);
            dash.setStyle(android.graphics.Paint.Style.STROKE);
            dash.setPathEffect(new android.graphics.DashPathEffect(new float[]{stroke * 7, stroke * 6}, 0));
            bite.setColor(page);
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float y = getHeight() / 2f;
            canvas.drawLine(notch * 1.8f, y, getWidth() - notch * 1.8f, y, dash);
            canvas.drawCircle(0, y, notch, bite);
            canvas.drawCircle(getWidth(), y, notch, bite);
        }
    }

    private TextView label(CharSequence text, int sp, int weight, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTypeface(Fonts.of(this, weight));
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
