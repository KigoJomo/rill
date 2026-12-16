package ke.kigo.rill;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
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
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
        visible--;
        super.onStop();
    }

    private void refresh() {
        // Pin the original even if a later payment arrives, but withdraw it immediately on reversal.
        PaymentReceipt receipt = reference == null || source == null ? null : Ledger.open(this).receipt(source, reference);
        if (loaded && java.util.Objects.equals(shown, receipt)) return;
        shown = receipt;
        loaded = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.bg());
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(safe.left + dp(24), safe.top + dp(20), safe.right + dp(24), safe.bottom + dp(18));
            return insets;
        });
        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(Notice.badge(this, getResources().getDisplayMetrics().density, 34, false), dp(34), dp(34));
        TextView name = label("  Rill", 20, 750, palette.ink());
        brand.addView(name);
        TextView summary = label("Payment summary", 13, 500, palette.muted());
        summary.setGravity(Gravity.END);
        brand.addView(summary, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(brand, -1, -2);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, dp(22), 0, dp(22));
        scroll.addView(body, -1, -2);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (receipt == null) {
            body.addView(label(reference == null ? "No receipt yet" : "Receipt unavailable", 24, 700, palette.ink()));
            body.addView(label(reference == null ? "Eligible payments from your messages will appear here."
                    : "This payment may have been reversed or removed.", 15, 500, palette.muted()));
        } else {
            body.addView(label(receipt.issuer(), 17, 650, palette.link()));
            TextView code = label(receipt.reference(), 22, 600, palette.ink());
            code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            code.setLetterSpacing(.06f);
            code.setTextIsSelectable(false);
            code.setPadding(0, dp(5), 0, dp(28));
            body.addView(code, -1, -2);
            String amount = Money.format(receipt.cents());
            android.text.SpannableString money = new android.text.SpannableString(amount);
            money.setSpan(new android.text.style.RelativeSizeSpan(.48f), 0, 3, 0);
            TextView value = label(money, 64, 800, palette.ink());
            value.setMaxLines(1);
            value.setAutoSizeTextTypeUniformWithConfiguration(12, 68, 1, TypedValue.COMPLEX_UNIT_DIP);
            body.addView(value, -1, dp(92));
            body.addView(label(receipt.recipient(), 26, 700, palette.ink()), -1, -2);
            View divider = new View(this);
            divider.setBackgroundColor(palette.border());
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, dp(1));
            line.setMargins(dp(22), dp(28), dp(22), dp(22));
            body.addView(divider, line);
            body.addView(label(receipt.date(), 17, 550, palette.ink()));
        }
        TextView done = label("Done", 16, 650, palette.onPrimary());
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(palette.primary());
        pill.setCornerRadius(dp(28));
        done.setBackground(pill);
        done.setMinHeight(dp(54));
        done.setOnClickListener(v -> finish());
        root.addView(done, -1, -2);
        setContentView(root);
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
