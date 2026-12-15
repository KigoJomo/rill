package ke.kigo.rill;

import android.Manifest;
import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.NotificationManager;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.animation.OvershootInterpolator;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;
import java.util.function.LongConsumer;
import java.util.stream.Collectors;

public final class MainActivity extends Activity {
    private static final String ALL = "All";
    private static final int TAB_HOME = 0, TAB_BUDGET = 1, TAB_ANALYTICS = 2, TAB_SAVINGS = 3, TAB_SETTINGS = 4;
    private static final String[] MODES = {"Percentage", "Fixed amount", "Round-up"};
    private static final String[] TYPES = {"Expense", "Income", "Transfer", "Cash", "Reversal", "Investment", "Withdrawal", "Loan", "Repayment"};
    private static final int IMPORT_REQUEST = 91;
    private static final int ALERT_REQUEST = 92;
    private static final int EXPORT_REQUEST = 93;
    private static final int SMS_REQUEST = 94;
    private static final int CAPTURE_REQUEST = 95;
    private static final long MAX_INPUT_BYTES = 2_000_000;
    static final long PAYBILL_MAX_CENTS = 25_000_000;
    /** Height of a full-width button, in dp. Pairs of buttons side by side use it too. */
    private static final int BUTTON = 52;
    /** Corner radius of a full-width card or group, in dp. Tiles inside or beside one go smaller. */
    private static final int CARD = 26;
    private static final String SOURCE = "https://github.com/KigoJomo/rill";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_YEAR = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter SHORT_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_NAME = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH);
    private static final String OTHERS = "Others";
    /** Card gradients, from the bottom-left corner to the top-right. */
    private static final int[] OCEAN = {0xff071a4e, 0xff1a4cb4, 0xff4a8ade, 0xff9c84d8};
    private static final int[] EMBER = {0xff1a0303, 0xff6e0d0d, 0xffcf4f1a, 0xfff7a71f};

    private static Typeface REGULAR = Typeface.DEFAULT;
    private static Typeface MEDIUM = Typeface.DEFAULT_BOLD;
    private static Typeface LIGHT = Typeface.DEFAULT;
    private static int lastNavTab;

    private Ledger ledger;
    private SharedPreferences prefs;
    private Palette p;
    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout listHost;

    private int tab;
    private int monthOffset;
    private String source = ALL;
    private String category;
    /** A payee filter on Analytics, by exact merchant name. */
    private String payee;
    /** Raise the keyboard once, right after the user asks to search. */
    private boolean focusSearch;
    private boolean onlyReview;
    private boolean incomeMode;
    private boolean searchOpen;
    private String animatedKey;
    private boolean updateOffered;
    private boolean installAfterPermission;
    private boolean resumed;
    /** The first resume after onCreate needs no rebuild; the splash defers the very first one. */
    private boolean freshlyBuilt, splashing;
    private String query = "";
    private int limit = 60;
    private String bankImport;

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { render(true); }
    };

    // ---------------------------------------------------------------- lifecycle

    @Override public void onCreate(Bundle state) {
        setTheme(Palette.of(this).dark() ? R.style.AppTheme : R.style.AppThemeLight);
        super.onCreate(state);
        ledger = Ledger.open(this);
        prefs = getSharedPreferences(SavingPlan.PREFS, MODE_PRIVATE);
        p = Palette.of(this);
        REGULAR = Fonts.of(this, 400);
        MEDIUM = Fonts.of(this, 600);
        LIGHT = Fonts.of(this, 300);
        if (state != null) {
            tab = state.getInt("tab");
            monthOffset = state.getInt("monthOffset");
            source = state.getString("source", ALL);
            category = state.getString("category");
            payee = state.getString("payee");
            onlyReview = state.getBoolean("onlyReview");
            query = state.getString("query", "");
            incomeMode = state.getBoolean("incomeMode");
            searchOpen = state.getBoolean("searchOpen");
            bankImport = state.getString("bankImport");
            budgetOffset = state.getInt("budgetOffset");
        }
        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(p.bg());
        applyBarAppearance(window);
        window.setNavigationBarContrastEnforced(false);
        applySecure(window);
        if (state == null && Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            splash();
        } else {
            render(false);
            freshlyBuilt = true;
        }
        handleIntent(getIntent());
    }

    /**
     * A short opening on cold start: the icon, the name, and the version at the bottom. It takes
     * over from the system's icon splash in place, so the icon never jumps; the app is built
     * behind it, and it lifts away once that's done.
     */
    private void splash() {
        splashing = true;
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(p.bg());
        overlay.setClickable(true);
        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        LinearLayout middle = column();
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView mark = new ImageView(this);
        mark.setImageDrawable(getDrawable(R.mipmap.ic_launcher));
        middle.addView(mark, new LinearLayout.LayoutParams(dp(92), dp(92)));
        TextView name = text(middle, "Rill", 34, p.ink(), false);
        name.setLetterSpacing(0.02f);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setPadding(0, dp(20), 0, 0);
        overlay.addView(middle, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        TextView version = text(null, "Version " + version(), 13, p.muted(), false);
        version.setLetterSpacing(0.06f);
        FrameLayout.LayoutParams versionParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        overlay.addView(version, versionParams);
        overlay.setOnApplyWindowInsetsListener((view, insets) -> {
            versionParams.bottomMargin = insets.getInsets(WindowInsets.Type.navigationBars()).bottom + dp(28);
            version.setLayoutParams(versionParams);
            return insets;
        });
        ((ViewGroup) getWindow().getDecorView()).addView(overlay, new ViewGroup.LayoutParams(-1, -1));
        // A plain first frame; the app replaces it once built.
        FrameLayout placeholder = new FrameLayout(this);
        placeholder.setBackgroundColor(p.bg());
        setContentView(placeholder);

        name.setAlpha(0f);
        version.setAlpha(0f);
        overlay.setClipChildren(false);
        middle.setClipChildren(false);
        // The system's icon splash goes as soon as it hands over; ours already shows the icon.
        getSplashScreen().setOnExitAnimationListener(system -> system.remove());
        overlay.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                overlay.getViewTreeObserver().removeOnPreDrawListener(this);
                // Start where the system splash draws its icon (centred, about 160dp) and settle above the name.
                float scale = dp(160) / (float) mark.getWidth();
                mark.setScaleX(scale);
                mark.setScaleY(scale);
                mark.setTranslationY(overlay.getHeight() / 2f - (middle.getTop() + mark.getTop() + mark.getHeight() / 2f));
                mark.animate().scaleX(1f).scaleY(1f).translationY(0).setStartDelay(60).setDuration(620)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start();
                words(name, version);
                // Build once the icon has settled, so the work doesn't stutter its move.
                overlay.postDelayed(() -> {
                    render(false);
                    splashing = false;
                    overlay.postDelayed(leave(overlay, middle), 420);
                }, 700);
                return true;
            }
        });
        overlay.setOnClickListener(view -> { if (!splashing) leave(overlay, middle).run(); });
    }

    private void words(View name, View version) {
        name.setTranslationY(dp(10));
        name.animate().alpha(1f).translationY(0).setStartDelay(240).setDuration(420).start();
        version.animate().alpha(1f).setStartDelay(380).setDuration(420).start();
    }

    private Runnable leave(View overlay, View middle) {
        return () -> {
            if (overlay.getParent() == null || overlay.getTag() != null) return;
            overlay.setTag("leaving");
            middle.animate().scaleX(1.06f).scaleY(1.06f).translationY(-dp(12)).setDuration(320).start();
            overlay.animate().alpha(0f).setDuration(320).withEndAction(() -> {
                ViewGroup parent = (ViewGroup) overlay.getParent();
                if (parent != null) parent.removeView(overlay);
            }).start();
        };
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", tab);
        state.putInt("monthOffset", monthOffset);
        state.putString("source", source);
        state.putString("category", category);
        state.putString("payee", payee);
        state.putBoolean("onlyReview", onlyReview);
        state.putString("query", query);
        state.putBoolean("incomeMode", incomeMode);
        state.putBoolean("searchOpen", searchOpen);
        state.putString("bankImport", bankImport);
        state.putInt("budgetOffset", budgetOffset);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(changes, new IntentFilter(ReceiptNotifications.ACTION_CHANGED), Context.RECEIVER_NOT_EXPORTED);
    }

    @Override protected void onStop() {
        AppAnalytics.onBackground();
        unregisterReceiver(changes);
        // A notice belongs to the screen it was about; it doesn't wait for the next visit.
        if (noticeNext != null) noticeTimer.removeCallbacks(noticeNext);
        noticeNext = null;
        noticeNextActs = false;
        removeNoticeNow();
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        AppAnalytics.onForeground(this);
        RillWidget.refresh(this);
        QuickEntryWidget.refresh(this);
        PlanAlerts.refresh(this);
        PlanAlerts.schedule(this);
        // Once after this update: read the whole inbox again with the supported-institution parsers.
        // First, so everything it recovers is marked as recovered before the regular sweep runs.
        Capture.catchUp(this);
        // Catch up on anything that arrived while no capture path was listening.
        Capture.start(this);
        CustomCategories.custom(this);
        if (!version().equals(prefs.getString("categorizedFor", ""))) {
            prefs.edit().putString("categorizedFor", version()).apply();
            Context app = getApplicationContext();
            new Thread(() -> {
                Ledger books = Ledger.open(app);
                int changed = books.markInvestments(Accounts.members(app)) + books.autoCategorize();
                if (changed > 0) runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    render(true);
                    toast(changed == 1 ? "Sorted 1 payment with what Rill now knows" : "Sorted " + changed + " payments with what Rill now knows");
                });
            }, "categorize").start();
        }
        Updater.tidy(this);
        Updater.schedule(this);
        // onCreate just built the page (or the splash is about to), so only later resumes refresh it.
        if (freshlyBuilt || splashing) freshlyBuilt = false;
        else render(true);
        if (installAfterPermission && getPackageManager().canRequestPackageInstalls()) {
            installAfterPermission = false;
            Updater.Ready ready = Updater.ready(this);
            if (ready != null) startInstall(ready);
        } else {
            offerUpdate(false);
        }
        if (Updater.due(this)) checkForUpdate(false);
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    // ---------------------------------------------------------------- updates

    /** Checks GitHub off the main thread; a manual check reports the result either way. */
    private void checkForUpdate(boolean manual) {
        if (manual) answer("Checking for updates…", true);
        Context app = getApplicationContext();
        new Thread(() -> {
            Updater.Outcome outcome = Updater.check(app);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (outcome == Updater.Outcome.READY) {
                    render(true);
                    if (resumed) offerUpdate(manual);
                } else if (manual) {
                    switch (outcome) {
                        case UP_TO_DATE -> answer("Rill " + version() + " is the latest version", false);
                        case OFFLINE -> problem("Couldn’t reach GitHub", "Try again when you’re online.");
                        case BUSY -> problem("GitHub is busy", "Rill will try again later.");
                        default -> problem("Couldn’t check for updates", "Try again in a little while.");
                    }
                    render(true);
                }
            });
        }, "update-check").start();
    }

    private void offerUpdate(boolean force) {
        Updater.Ready ready = Updater.ready(this);
        if (ready == null || (updateOffered && !force)) return;
        updateOffered = true;
        Sheet sheet = new Sheet("What’s new in " + ready.version());
        ReleaseNotes.Notes notes = ReleaseNotes.parse(ready.notes());
        if (notes.summary() != null) text(sheet.body, notes.summary(), 17, p.ink(), false);
        if (!notes.points().isEmpty()) {
            gap(sheet.body, 6);
            for (String point : notes.points()) {
                LinearLayout row = new LinearLayout(this);
                row.setPadding(dp(2), dp(9), 0, dp(9));
                View dot = new View(this);
                dot.setBackground(oval(p.link()));
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(7), dp(7));
                dotParams.topMargin = dp(8);
                dotParams.setMarginEnd(dp(14));
                row.addView(dot, dotParams);
                TextView line = text(null, point, 15, p.ink(), false);
                line.setMaxLines(3);
                line.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(line, new LinearLayout.LayoutParams(0, -2, 1));
                sheet.body.addView(row);
            }
        }
        if (notes.more()) {
            LinearLayout link = new LinearLayout(this);
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setPadding(dp(2), dp(8), dp(8), dp(8));
            link.addView(text(null, "See everything that changed", 14, p.link(), false));
            ImageView arrow = new ImageView(this);
            arrow.setImageResource(R.drawable.ic_chevron_right);
            arrow.setImageTintList(ColorStateList.valueOf(p.link()));
            link.addView(arrow, new LinearLayout.LayoutParams(dp(16), dp(16)));
            clickable(link, () -> openUrl(SOURCE + "/releases/tag/v" + ready.version()), 12);
            sheet.body.addView(link, new LinearLayout.LayoutParams(-2, -2));
        }
        gap(sheet.body, 14);
        sheet.body.addView(pillButton("Install update", true, () -> { sheet.dialog.dismiss(); startInstall(ready); }),
                new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        gap(sheet.body, 8);
        sheet.body.addView(pillButton("Later", false, sheet.dialog::dismiss), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        TextView safe = text(sheet.body, "✓  Checked: it’s really Rill. Your data stays.", 13, p.muted(), false);
        safe.setGravity(Gravity.CENTER);
        safe.setPadding(0, dp(14), 0, 0);
        sheet.show();
    }

    private void startInstall(Updater.Ready ready) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            confirmSheet("Allow Rill to install its updates",
                    "On the next screen, turn on “Allow from this source”, then come back.",
                    "Continue", false, () -> {
                        installAfterPermission = true;
                        launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", getPackageName(), null)));
                    }, "Not now", null);
            return;
        }
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                Updater.install(app, ready);
            } catch (IOException | RuntimeException failed) {
                runOnUiThread(() -> problem("Couldn’t start the update", "Try again from Settings."));
            }
        }, "update-install").start();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (onlyReview) {
            onlyReview = false;
            render(false);
        } else if (tab == TAB_BUDGET && budgetOffset != 0) {
            budgetOffset = 0;
            render(false);
        } else if (tab == TAB_ANALYTICS && (category != null || payee != null || !query.isEmpty() || searchOpen || !ALL.equals(source) || monthOffset != 0)) {
            category = null; payee = null; query = ""; searchOpen = false; source = ALL; monthOffset = 0;
            render(false);
        } else if (tab != 0) {
            tab = 0;
            render(false);
        } else {
            super.onBackPressed();
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (QuickEntry.ACTION_ADD.equals(action)) {
            // Consume the launch action so rotation/resume doesn't open a second form.
            intent.setAction(null);
            if (manualEntryDialog == null || !manualEntryDialog.isShowing()) {
                tab = 0;
                render(false);
                addManual(null);
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            intent.setAction(null);
            if (shared != null && shared.length() > MAX_INPUT_BYTES) {
                onceShown(() -> problem("That’s too much text at once", "Share fewer messages, or use Add › Import past messages."));
            }
            else if (shared != null) paste(shared.toString());
        } else if (ReviewAlerts.ACTION_REVIEW.equals(action)) {
            String reference = intent.getStringExtra(ReviewAlerts.EXTRA_REFERENCE);
            intent.setAction(null);
            String source = intent.getStringExtra(ReviewActions.EXTRA_SOURCE);
            Entry entry = reference == null ? null : ledger.find(source == null ? "M-PESA" : source, reference);
            if (entry != null) { tab = 0; render(false); edit(entry); }
            else onceShown(() -> answer("That payment isn’t in Rill any more", false));
        } else if (RillWidget.ACTION_TAG.equals(action)) {
            intent.setAction(null);
            tab = 0; render(false);
            Set<String> reviewed = ledger.reviewed();
            startTagging(ledger.entries().stream().filter(entry -> needsReview(entry, reviewed)).collect(Collectors.toList()));
        } else if (RillWidget.ACTION_INVEST.equals(action)) {
            intent.setAction(null);
            tab = TAB_SAVINGS; render(false);
            SavingPlan plan = SavingPlan.load(this);
            long pending = plan.pending(ledger.entries(), ledger.funding());
            if (pending >= SavingPlan.ETICA_MINIMUM * 100L) invest(Math.min(PAYBILL_MAX_CENTS, pending - pending % 100L));
            else onceShown(() -> answer("Nothing to invest yet: under " + Money.format(SavingPlan.ETICA_MINIMUM * 100L) + " is set aside", false));
        } else if (Updater.ACTION_UPDATE.equals(action)) {
            intent.setAction(null);
            offerUpdate(true);
        } else if (BudgetAlerts.ACTION_BUDGET.equals(action)) {
            intent.setAction(null);
            tab = TAB_BUDGET;
            budgetOffset = 0;
            render(false);
        } else if (PlanAlerts.ACTION_PLAN.equals(action)) {
            intent.setAction(null);
            tab = TAB_SAVINGS;
            render(false);
        }
    }

    /**
     * Runs once the window is on screen. Opened from a notification or the widget, Rill handles
     * the intent in onCreate, before a notice has a window to show in.
     */
    private void onceShown(Runnable action) {
        getWindow().getDecorView().post(action);
    }

    private void applySecure(Window window) {
        if (prefs.getBoolean("secure", true)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    // ---------------------------------------------------------------- frame

    private void applyBarAppearance(Window window) {
        window.setNavigationBarColor(p.bg());
        // Material windows create their decor lazily; getInsetsController needs it on cold start.
        window.getDecorView();
        window.getInsetsController().setSystemBarsAppearance(p.dark() ? 0 :
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
    }

    private void render(boolean preserveScroll) {
        Palette current = Palette.of(this);
        if (current != p) { p = current; preserveScroll = false; }
        applyBarAppearance(getWindow());
        // Same tab, new data: rebuild only the page's contents. Swapping the whole window
        // (scroll view, nav, glass) for a fresh one flashes the top of the page for a frame.
        if (preserveScroll && scroll != null && content != null && scroll.isAttachedToWindow()) {
            content.removeAllViews();
            buildTab();
            return;
        }
        int position = preserveScroll && scroll != null ? scroll.getScrollY() : 0;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(p.bg());
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content = column();
        content.setClipToPadding(false);
        content.setClipChildren(false);
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        View nav = bottomNav();
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> nav.invalidate());
        FrameLayout.LayoutParams navParams = new FrameLayout.LayoutParams(-2, dp(62), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(nav, navParams);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            view.setPadding(bars.left, bars.top, bars.right, 0);
            content.setPadding(dp(20), dp(6), dp(20), ime > 0 ? ime + dp(16) : bars.bottom + dp(100));
            navParams.bottomMargin = bars.bottom + dp(12);
            nav.setLayoutParams(navParams);
            nav.setVisibility(ime > 0 ? View.GONE : View.VISIBLE);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        root.requestApplyInsets();
        buildTab();
        if (position > 0) scroll.post(() -> scroll.scrollTo(0, position));
    }

    /** Cards, foreign amounts and estimates, by "source:reference", reloaded with every page. */
    private Map<String, Ledger.Extra> extras = Map.of();

    private void buildTab() {
        List<Entry> entries = ledger.entries();
        extras = ledger.extras();
        SavingPlan plan = SavingPlan.load(this);
        switch (tab) {
            case TAB_BUDGET -> budgetView(entries, plan);
            case TAB_ANALYTICS -> analyticsView(entries, plan);
            case TAB_SAVINGS -> savingsView(entries, plan);
            case TAB_SETTINGS -> settingsView();
            default -> homeView(entries, plan);
        }
    }

    private View bottomNav() {
        Glass nav = new Glass(this, new Glass.Backdrop() {
            @Override public View space() { return content; }
            @Override public void draw(Canvas canvas) { content.draw(canvas); }
        }, p.dark() ? 0x10ffffff : 0xe6ffffff, -1, dp(2), dp(22), dp(20)).dim(p.dark() ? 0.38f : 1f);
        LinearLayout icons = new LinearLayout(this);
        icons.setGravity(Gravity.CENTER_VERTICAL);
        icons.setPadding(dp(8), 0, dp(8), 0);
        // The droplet behind the active tab slides over from the last tab and stretches as it goes.
        int slot = dp(58);
        View drop = new View(this);
        drop.setBackground(new GlassDrawable(p.dark() ? 0x2effffff : 0x16182033, -1, dp(1), 1.3f));
        FrameLayout.LayoutParams dropParams = new FrameLayout.LayoutParams(slot - dp(4), dp(48), Gravity.CENTER_VERTICAL | Gravity.START);
        dropParams.leftMargin = dp(8) + tab * slot + dp(2);
        nav.addView(drop, dropParams);
        nav.addView(icons, new FrameLayout.LayoutParams(-2, -1));
        String[] labels = {"Home", "Budget", "Analytics", "Savings", "Settings"};
        int[] idle = {R.drawable.nav_home, R.drawable.nav_budget, R.drawable.nav_chart, R.drawable.nav_save, R.drawable.nav_gear};
        int[] active = {R.drawable.nav_home_on, R.drawable.nav_budget_on, R.drawable.nav_chart_on, R.drawable.nav_save_on, R.drawable.nav_gear_on};
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean selected = tab == i;
            ImageView icon = new ImageView(this);
            icon.setImageResource(selected ? active[i] : idle[i]);
            icon.setImageTintList(ColorStateList.valueOf(selected ? p.ink() : p.muted()));
            icon.setAlpha(selected ? 1f : 0.62f);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(17), dp(19), dp(17), dp(19));
            icon.setContentDescription(labels[i]);
            icon.setSelected(selected);
            icon.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                if (tab == index && !onlyReview) { scroll.smoothScrollTo(0, 0); return; }
                if (index != TAB_ANALYTICS) { searchOpen = false; query = ""; focusSearch = false; }
                if (index != TAB_BUDGET) budgetOffset = 0;
                tab = index;
                onlyReview = false;
                render(false);
            });
            pressable(icon);
            icons.addView(icon, new LinearLayout.LayoutParams(slot, dp(64)));
        }
        int from = lastNavTab;
        lastNavTab = tab;
        if (from != tab) {
            float distance = (from - tab) * slot;
            drop.setTranslationX(distance);
            ValueAnimator slide = ValueAnimator.ofFloat(0f, 1f).setDuration(460);
            slide.setInterpolator(new OvershootInterpolator(1.4f));
            slide.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                drop.setTranslationX(distance * (1f - t));
                float stretch = (float) Math.sin(Math.PI * Math.min(1f, Math.max(0f, t)));
                drop.setScaleX(1f + 0.32f * stretch);
                drop.setScaleY(1f - 0.12f * stretch);
            });
            slide.start();
        }
        return nav;
    }

    /** Glass controls swell slightly under the finger, like a drop of liquid being pressed. */
    private void pressable(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(120).start();
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(260)
                        .setInterpolator(new OvershootInterpolator(2.4f)).start();
                default -> { }
            }
            return false;
        });
    }

    // ---------------------------------------------------------------- home tab

    private void homeView(List<Entry> entries, SavingPlan plan) {
        Set<String> reviewed = ledger.reviewed();
        List<Entry> review = entries.stream().filter(entry -> needsReview(entry, reviewed)).collect(Collectors.toList());
        if (onlyReview && review.isEmpty()) onlyReview = false;
        if (onlyReview) {
            reviewView(review, plan);
            return;
        }

        YearMonth now = YearMonth.now(NAIROBI);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(10), 0, dp(22));
        header.addView(logo(52), new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout hello = column();
        hello.setPadding(dp(14), 0, dp(4), 0);
        text(hello, greeting() + ",", 17, p.ink(), false);
        text(hello, LocalDate.now(NAIROBI).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), 15, p.muted(), false);
        header.addView(hello, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(glassButton(R.drawable.ic_search, "Search transactions", () -> {
            tab = TAB_ANALYTICS; searchOpen = true; focusSearch = true; render(false);
        }));
        FrameLayout bell = new FrameLayout(this);
        bell.addView(glassButton(R.drawable.ic_bell, review.isEmpty() ? "Nothing to review"
                : review.size() + " payments to review", () -> {
            if (review.isEmpty()) quiet("You’re all caught up. Nothing to tag.");
            else { onlyReview = true; render(false); }
        }));
        if (!review.isEmpty()) {
            View dot = new View(this);
            dot.setBackground(oval(p.warn()));
            FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(dp(9), dp(9), Gravity.TOP | Gravity.END);
            dotParams.setMargins(0, dp(11), dp(12), 0);
            bell.addView(dot, dotParams);
        }
        LinearLayout.LayoutParams bellParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        bellParams.setMarginStart(dp(6));
        header.addView(bell, bellParams);
        content.addView(header);

        long spent = 0, income = 0, fees = 0;
        for (Entry entry : inMonth(entries, now, ALL)) {
            fees += entry.feeCents();
            if (entry.kind().equals("expense")) spent += entry.cents();
            else if (entry.kind().equals("income")) income += entry.cents();
        }
        LinearLayout hero = card(content, p.surface(), 0);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(22), dp(22), dp(16), dp(22));
        LinearLayout left = column();
        text(left, "Spent this month", 16, p.ink(), false);
        TextView big = text(left, "", 42, p.ink(), false);
        big.setText(amount(spent - spent % 100, ""));
        fit(big, 42);
        TextView sub = text(left, (income > 0 ? Money.format(income) + " in" : "Nothing in yet")
                + (fees > 0 ? " · " + Money.format(fees) + " fees" : ""), 14, p.muted(), false);
        sub.setSingleLine();
        sub.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout add = column();
        add.setGravity(Gravity.CENTER_HORIZONTAL);
        add.setPadding(dp(8), dp(4), dp(8), dp(4));
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_add);
        plus.setImageTintList(ColorStateList.valueOf(p.onPrimary()));
        plus.setScaleType(ImageView.ScaleType.CENTER);
        plus.setBackground(oval(p.primary()));
        add.addView(plus, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView addLabel = text(add, "Add", 15, p.ink(), false);
        addLabel.setGravity(Gravity.CENTER);
        addLabel.setPadding(0, dp(6), 0, 0);
        add.setContentDescription("Add transactions");
        clickable(add, this::addMenu, 20);
        hero.addView(add, new LinearLayout.LayoutParams(-2, -2));

        budgetHomeCard(entries);

        Updater.Ready update = Updater.ready(this);
        if (update != null) {
            LinearLayout banner = card(content, p.surface(), 0);
            banner.setBackground(new GlassDrawable(0x1f2f7cf6, dp(CARD), dp(1), 1.2f));
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout copy = column();
            text(copy, "Rill " + update.version() + " is ready", 16, p.ink(), true);
            text(copy, "Downloaded and checked", 14, p.muted(), false);
            banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = smallPill("Install", true);
            go.setOnClickListener(view -> offerUpdate(true));
            banner.addView(go);
            clickable(banner, () -> offerUpdate(true), CARD);
        }

        setupCard(plan);

        if (!review.isEmpty()) {
            LinearLayout banner = card(content, p.surface(), 0);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(oval(p.warn()));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotParams.setMarginEnd(dp(14));
            banner.addView(dot, dotParams);
            LinearLayout copy = column();
            text(copy, review.size() == 1 ? "1 payment to tag" : review.size() + " payments to tag", 16, p.ink(), true);
            text(copy, "A tap each, one after another", 14, p.muted(), false);
            banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = smallPill("Tag now", true);
            banner.addView(go);
            go.setOnClickListener(view -> startTagging(review));
            clickable(banner, () -> startTagging(review), CARD);
        }

        sectionTitle(fund() + " savings", plan.active() ? "Details" : null, () -> { tab = TAB_SAVINGS; render(false); });
        eticaStrip(entries, plan);

        sectionTitle("Recent transactions", entries.isEmpty() ? null : "See all", () -> { tab = TAB_ANALYTICS; render(false); });
        if (entries.isEmpty()) {
            emptyCard(content, "No transactions yet",
                    "Pay with M-PESA as usual and Rill picks up the receipt. You can also bring in your past messages from M-PESA and your banks.");
            content.addView(pillButton("Import past messages", true, this::importSms), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        LinearLayout recent = entries.isEmpty() ? null : txGroup(content);
        for (Entry entry : entries.subList(0, Math.min(5, entries.size()))) {
            addTx(recent, txRow(entry, plan, needsReview(entry, reviewed), true));
        }
    }

    /** The two cards under "Etica savings": what's ready to invest and what's invested so far. */
    private void eticaStrip(List<Entry> entries, SavingPlan plan) {
        List<Ledger.Funding> funding = ledger.funding();
        long pending = plan.pending(entries, funding);
        long target = plan.batch() * 100L;
        if (!plan.active()) {
            View intro = introCard();
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(184));
            params.bottomMargin = dp(14);
            content.addView(intro, params);
            centeredPill("Choose a saving rule", () -> editPlan(plan));
            return;
        }
        long confirmed = 0, settling = 0;
        for (Ledger.Funding deposit : funding) {
            if (deposit.confirmed()) confirmed += deposit.cents(); else settling += deposit.cents();
        }
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(20), 0, dp(20), 0);
        strip.addView(row);
        int width = getResources().getDisplayMetrics().widthPixels - dp(40) - dp(36);
        float progress = target > 0 ? Math.min(1f, pending / (float) target) : 0f;
        View ready = moneyCard(OCEAN, pending, "ready to invest", memberLabel(),
                Math.round(progress * 100) + "%", progress);
        ready.setContentDescription(Money.format(pending) + " ready to invest");
        clickable(ready, () -> { tab = TAB_SAVINGS; render(false); }, 26);
        row.addView(ready, new LinearLayout.LayoutParams(width, dp(184)));
        View invested = moneyCard(EMBER, confirmed, "invested in " + fund(),
                funding.size() == 1 ? "1 deposit" : funding.size() + " deposits",
                settling > 0 ? Money.format(settling) + " settling" : "", -1);
        clickable(invested, () -> { tab = TAB_SAVINGS; render(false); }, 26);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(width, dp(184));
        second.setMarginStart(dp(10));
        row.addView(invested, second);
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, -2);
        stripParams.setMargins(-dp(20), 0, -dp(20), dp(14));
        content.addView(strip, stripParams);

        long minimum = SavingPlan.ETICA_MINIMUM * 100L;
        if (pending >= minimum) {
            long amount = Math.min(PAYBILL_MAX_CENTS, pending - pending % 100L);
            TextView invest = pillButton("Invest " + Money.format(amount), true, () -> invest(amount));
            invest.setPadding(dp(28), 0, dp(28), 0);
            LinearLayout.LayoutParams investParams = new LinearLayout.LayoutParams(-2, dp(BUTTON));
            investParams.gravity = Gravity.CENTER_HORIZONTAL;
            content.addView(invest, investParams);
        } else {
            TextView togo = text(content, Money.format(Math.max(0, target - pending)) + " more and your next batch is ready", 14, p.muted(), false);
            togo.setGravity(Gravity.CENTER);
        }
    }

    private View introCard() {
        LinearLayout card = column();
        card.setBackground(new Grain(OCEAN, dp(26)));
        card.setPadding(dp(22), dp(20), dp(22), dp(20));
        LinearLayout top = new LinearLayout(this);
        top.addView(text(null, "Save as you spend", 26, Color.WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(waves(0xe6ffffff), new LinearLayout.LayoutParams(dp(28), dp(28)));
        card.addView(top);
        gap(card, 8);
        text(card, "Put a little toward " + fund() + " every time you pay, like 10% of a matatu fare. Rill adds it up and tells you when to invest.", 15, 0xddffffff, false);
        return card;
    }

    private View moneyCard(int[] colors, long cents, String label, String footLeft, String footRight, float progress) {
        return moneyCard(colors, cents, label, footLeft, footRight, progress >= 0 ? bar(progress, Color.WHITE, 0x40ffffff) : null);
    }

    private View moneyCard(int[] colors, long cents, String label, String footLeft, String footRight, View progressBar) {
        LinearLayout card = column();
        card.setBackground(new Grain(colors, dp(26)));
        card.setPadding(dp(22), dp(20), dp(16), dp(16));
        // What the glass chips see: the card, with its colours carried past its edges so the lens
        // never reaches into empty space, even if a phone's GPU shifts the image by a few pixels.
        Grain bleed = new Grain(colors, dp(26));
        Glass.Backdrop behind = new Glass.Backdrop() {
            @Override public View space() { return card; }
            @Override public void draw(Canvas canvas) {
                int pad = dp(28);
                bleed.setBounds(-pad, -pad, card.getWidth() + pad, card.getHeight() + pad);
                bleed.draw(canvas);
                card.getBackground().draw(canvas);
            }
        };
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView value = text(null, "", 32, Color.WHITE, false);
        value.setText(amount(cents, ""));
        value.setMaxLines(1);
        top.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        Glass mark = new Glass(this, behind, 0x14ffffff, -1, dp(1), dp(12), dp(9));
        mark.addView(waves(0xf2ffffff), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        top.addView(mark, new LinearLayout.LayoutParams(dp(44), dp(44)));
        card.addView(top);
        text(card, label, 15, 0xd9ffffff, false);
        card.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        if (progressBar != null) {
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(5));
            barParams.bottomMargin = dp(12);
            barParams.setMarginEnd(dp(6));
            card.addView(progressBar, barParams);
        }
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView leftText = text(null, footLeft, 15, Color.WHITE, false);
        leftText.setLetterSpacing(0.06f);
        leftText.setSingleLine();
        leftText.setEllipsize(TextUtils.TruncateAt.END);
        foot.addView(leftText, new LinearLayout.LayoutParams(0, -2, 1));
        if (!footRight.isEmpty()) {
            Glass chip = new Glass(this, behind, 0x14ffffff, -1, dp(1), dp(12), dp(9));
            TextView chipText = text(null, footRight, 14, Color.WHITE, true);
            chipText.setPadding(dp(14), dp(7), dp(14), dp(8));
            chipText.setSingleLine();
            chip.addView(chipText, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            foot.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        }
        card.addView(foot);
        return card;
    }

    private String memberLabel() {
        Accounts.Platform platform = Accounts.current(this);
        return platform.member().isEmpty() ? platform.name() : platform.member();
    }

    /** The investment platform the saving rule pays into, by name. */
    private String fund() {
        return Accounts.current(this).name();
    }

    private void reviewView(List<Entry> review, SavingPlan plan) {
        titleBar("Tag payments", review.size() == 1 ? "1 payment" : review.size() + " payments",
                glassButton(R.drawable.ic_arrow_left, "Back", () -> { onlyReview = false; render(false); }), null);
        content.addView(pillButton("Tag them one by one", true, () -> startTagging(review)), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        gap(content, 14);
        LinearLayout list = txGroup(content);
        for (int i = 0; i < review.size(); i++) {
            Entry entry = review.get(i);
            View row = txRow(entry, plan, true, true);
            List<Entry> after = new ArrayList<>(review.subList(i + 1, review.size()));
            clickable(row, () -> edit(entry, after, null, null), 0);
            addTx(list, row);
        }
    }

    private static String greeting() {
        int hour = LocalTime.now(NAIROBI).getHour();
        return hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";
    }

    // ---------------------------------------------------------------- budget tab

    /** Which budget period the Budget tab shows: 0 is the current one, -1 the one before, 1 the next. */
    private int budgetOffset;
    /** The gauges fill once per period shown, not on every refresh. */
    private String budgetAnimated;
    private static final int FEES_COLOR = 0xff9aa5b1;
    private static final int CALM = 0xff2f7cf6, FAST = 0xfff0a030;

    private void budgetView(List<Entry> entries, SavingPlan rule) {
        Budget.Cycle cycle = Budgets.cycle(this);
        LocalDate today = Budgets.today();
        budgetOffset = Math.max(-36, Math.min(1, budgetOffset));
        Budget.Period period = cycle.shift(today, budgetOffset);
        boolean past = budgetOffset < 0, future = budgetOffset > 0;
        boolean any = ledger.hasBudget();
        titleBar("Budget", period.label(), this::budgetPeriodSheet,
                any && budgetOffset > -36 ? glassButton(R.drawable.ic_chevron_left, "Previous period", () -> { budgetOffset--; render(true); }) : null,
                any && budgetOffset < 1 ? glassButton(R.drawable.ic_chevron_right, "Next period", () -> { budgetOffset++; render(true); }) : null);
        if (!any) {
            budgetWelcome(entries, rule, cycle, today);
            return;
        }
        if (budgetOffset != 0) {
            TextView back = smallPill("Back to now", false);
            back.setOnClickListener(view -> { budgetOffset = 0; render(true); });
            LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(-2, -2);
            backParams.gravity = Gravity.CENTER_HORIZONTAL;
            backParams.bottomMargin = dp(14);
            content.addView(back, backParams);
        }
        if (Budgets.off(this)) {
            LinearLayout paused = card(content, p.warnBg(), 0);
            paused.setOrientation(LinearLayout.HORIZONTAL);
            paused.setGravity(Gravity.CENTER_VERTICAL);
            paused.addView(text(null, "Budget paused", 16, p.warn(), true), new LinearLayout.LayoutParams(0, -2, 1));
            TextView resume = smallPill("Turn on", true);
            resume.setOnClickListener(view -> { Budgets.setOff(this, false); refreshAfterChange(); });
            paused.addView(resume);
        }
        if (!Budgets.planned(this, period)) {
            emptyCard(content, "No budget for " + period.label(), past ? "Nothing was planned then." : "Plan one to start.");
            if (!past) content.addView(pillButton("Plan it", true, () -> budgetSetup(period, suggestedPlan(entries, rule, cycle, today), true)),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            return;
        }
        Budget.Actuals actual = Budget.actuals(entries, Budgets.deposits(ledger), period, NAIROBI);
        Budget.Plan plan = Budgets.plan(this, period);
        String key = period.start() + "|" + period.end();
        boolean animate = !key.equals(budgetAnimated);
        budgetAnimated = key;
        budgetHero(period, plan, actual, today, past, future, animate);
        gap(content, 12);
        budgetGrid(period, plan, actual, entries, today, past, future, animate);
        TextView history = smallPill("Past months", false);
        history.setOnClickListener(view -> historySheet(cycle, today, entries));
        LinearLayout.LayoutParams historyParams = new LinearLayout.LayoutParams(-2, -2);
        historyParams.gravity = Gravity.CENTER_HORIZONTAL;
        historyParams.topMargin = dp(18);
        content.addView(history, historyParams);
    }

    /** Everything left to spend this period, as one wide gauge, and how many days it has to last. */
    private void budgetHero(Budget.Period period, Budget.Plan plan, Budget.Actuals actual, LocalDate today,
                            boolean past, boolean future, boolean animate) {
        Budget.Overview look = Budget.overview(plan, actual, period, today);
        long planned = look.planned(), left = look.left();
        int color;
        String label, chip;
        if (future) {
            color = CALM;
            label = "to spend";
            long days = period.start().toEpochDay() - today.toEpochDay();
            chip = days == 1 ? "Starts tomorrow" : "Starts in " + days + " days";
        } else if (past) {
            color = left >= 0 ? p.positive() : p.danger();
            label = left >= 0 ? "under budget" : "over budget";
            chip = left >= 0 ? "✓ Done" : "Done";
        } else {
            color = switch (look.state()) {
                case OVER -> p.danger();
                case AHEAD -> FAST;
                default -> CALM;
            };
            label = left >= 0 ? "left to spend" : "over budget";
            chip = look.daysLeft() == 1 ? "Last day" : look.daysLeft() + " days left";
        }
        FrameLayout hero = new FrameLayout(this);
        Fill fill = new Fill(this, CARD, true);
        fill.setTrack(p.dark() ? p.surfaceAlt() : 0xff53627b);
        fill.setColor(color);
        float level = future ? 1f : planned <= 0 ? 0f : left < 0 ? 1f : left / (float) planned;
        fill.setLevel(animate ? 0f : level, false);
        if (animate) hero.post(() -> fill.setLevel(level, true));
        hero.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout copy = column();
        copy.setPadding(dp(22), dp(20), dp(22), dp(18));
        TextView big = text(copy, "", 42, Color.WHITE, false);
        big.setText(amount(whole(future ? planned : Math.abs(left)), ""));
        big.setShadowLayer(dp(6), 0, dp(1), 0x40000000);
        TextView sub = text(copy, label + (future || past ? "" : " of " + Money.plain(whole(planned))), 16, 0xf0ffffff, false);
        sub.setShadowLayer(dp(4), 0, 0, 0x40000000);
        hero.addView(copy, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(22), 0, dp(16), dp(16));
        long safe = shillings(look.safePerDay());
        TextView perDay = text(null, !past && !future && safe > 0 ? "≈ " + Money.format(safe) + " a day" : "", 14, 0xf0ffffff, true);
        perDay.setShadowLayer(dp(4), 0, 0, 0x40000000);
        foot.addView(perDay, new LinearLayout.LayoutParams(0, -2, 1));
        TextView pill = text(null, chip, 14, Color.WHITE, true);
        pill.setPadding(dp(14), dp(6), dp(14), dp(7));
        pill.setBackground(rounded(0x40000000, 0, 16));
        foot.addView(pill);
        hero.addView(foot, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        hero.setContentDescription(Money.format(Math.abs(left)) + " " + label + ". " + chip);
        content.addView(hero, new LinearLayout.LayoutParams(-1, dp(180)));
    }

    /** The plan's tiles, two to a row: savings first, then spending (what needs attention first), then the extras. */
    private void budgetGrid(Budget.Period period, Budget.Plan plan, Budget.Actuals actual, List<Entry> entries,
                            LocalDate today, boolean past, boolean future, boolean animate) {
        List<View> tiles = new ArrayList<>();
        Runnable savings = () -> savingsSheet(period, plan, actual, past);
        if (plan.save() > 0) {
            long saved = Math.max(0, actual.invested());
            boolean met = saved >= plan.save();
            tiles.add(budgetTile(R.drawable.cat_savings, "Savings", p.positive(), Math.min(1f, saved / (float) plan.save()), false,
                    Money.plain(whole(saved)), met ? "✓ Goal met" : "of " + Money.plain(plan.save()),
                    met ? p.positive() : p.muted(), animate, savings));
        } else if (!past) {
            tiles.add(budgetTile(R.drawable.cat_savings, "Savings", p.positive(), 0, true, "+", "Set a goal", p.muted(), false, savings));
        }
        for (Budget.Track t : Budget.tracks(plan, actual, period, today)) {
            String paid = null;
            Map<String, Long> items = plan.items(t.line());
            if (!items.isEmpty() && !future) {
                int done = Budget.paid(items, linePayments(plan, t.line(), period, entries), actual.spent()).size();
                if (done > 0) paid = done == items.size() ? "✓ All paid" : done + " of " + items.size() + " paid";
            }
            tiles.add(lineTile(t, paid, past, future, animate, () -> lineSheet(period, Budgets.plan(this, period), t.line(), actual, past)));
        }
        long outside = actual.spent(Categories.UNCATEGORIZED);
        for (Map.Entry<String, Long> item : Budget.unplanned(plan, actual)) outside += item.getValue();
        if (outside > 0) {
            tiles.add(budgetTile(R.drawable.cat_unknown, "Not planned", FEES_COLOR, 1f, false, Money.plain(whole(outside)), "spent", p.muted(), animate,
                    () -> outsideSheet(period, plan, actual, entries, past)));
        }
        if (!past && plan.income() > 0 && plan.unassigned() != 0) {
            long free = plan.unassigned();
            tiles.add(free > 0
                    ? budgetTile(R.drawable.cat_coins, "No job yet", p.link(), 0, true, Money.plain(whole(free)), "Share it out", p.link(), false,
                        () -> shareSheet(period))
                    : budgetTile(R.drawable.cat_percent, "Planned too much", p.danger(), 1f, false, Money.plain(whole(-free)), "over income", p.danger(), animate,
                        () -> budgetSetup(period, Budgets.plan(this, period), false)));
        }
        if (!past) {
            tiles.add(budgetTile(R.drawable.ic_add, "", p.muted(), 0, true, "+", "Add a category", p.muted(), false,
                    () -> pickBudgetLine(Budgets.plan(this, period), line -> lineSheet(period, Budgets.plan(this, period), line, actual, false))));
        }
        for (int i = 0; i < tiles.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, dp(148), 1);
            first.setMarginEnd(dp(6));
            row.addView(tiles.get(i), first);
            LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(148), 1);
            second.setMarginStart(dp(6));
            row.addView(i + 1 < tiles.size() ? tiles.get(i + 1) : new View(this), second);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(12);
            content.addView(row, rowParams);
        }
    }

    /** The payments in a period that count in a line: its own category's, and those of categories it takes in. */
    private List<Entry> linePayments(Budget.Plan plan, String line, Budget.Period period, List<Entry> entries) {
        List<Entry> payments = new ArrayList<>();
        for (Entry entry : entries) {
            if (!period.contains(Budget.day(entry.time(), NAIROBI))) continue;
            boolean matches = Budget.FEES.equals(line) ? entry.feeCents() > 0
                    : entry.kind().equals("expense") && plan.counts(line, entry.category());
            if (matches) payments.add(entry);
        }
        return payments;
    }

    private View lineTile(Budget.Track t, String paid, boolean past, boolean future, boolean animate, Runnable onClick) {
        String name = Budget.name(t.line());
        int color = lineColor(t.line());
        int icon = Icons.category(t.line());
        if (future) return budgetTile(icon, name, color, 1f, false, Money.plain(whole(t.planned())), "planned", p.muted(), animate, onClick);
        long left = t.left();
        float level = t.planned() <= 0 ? 0f : Math.max(0, left) / (float) t.planned();
        return switch (t.state()) {
            case OVER -> budgetTile(icon, name, p.danger(), 1f, false, Money.plain(whole(-left)), "over", p.danger(), animate, onClick);
            case PAID -> budgetTile(icon, name, color, 0f, false, Money.plain(whole(t.spent())), paid != null ? paid : "✓ Paid", p.positive(), animate, onClick);
            case DUE -> budgetTile(icon, name, color, 1f, false, Money.plain(whole(t.planned())),
                    paid != null ? paid : past ? "Not paid" : "To pay", p.muted(), animate, onClick);
            case AHEAD -> budgetTile(icon, name, color, level, false, Money.plain(whole(left)), "Going fast", FAST, animate, onClick);
            default -> budgetTile(icon, name, color, level, false, Money.plain(whole(left)),
                    paid != null ? paid : "left of " + Money.plain(whole(t.planned())), level < 0.15f && !past ? FAST : p.muted(), animate, onClick);
        };
    }

    /** A tile: an icon, a name, a big number, a few words, and a bar of what's left. */
    private View budgetTile(int icon, String name, int color, float level, boolean dashed, String figure, String note, int noteColor,
                            boolean animate, Runnable onClick) {
        FrameLayout tile = new FrameLayout(this);
        if (dashed) tile.addView(new Fill(this, 24, false).dashed(), new FrameLayout.LayoutParams(-1, -1));
        else tile.setBackground(rounded(p.surface(), 0, 24));
        LinearLayout copy = column();
        copy.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(iconBadge(icon, dashed ? p.faint() : color, dashed ? p.ink() : Color.WHITE, 32));
        if (!name.isEmpty()) {
            TextView title = text(null, name, 14, p.ink(), false);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setPadding(dp(10), 0, 0, 0);
            top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        }
        copy.addView(top);
        View spacer = new View(this);
        copy.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));
        TextView big = text(copy, figure, figure.equals("+") ? 26 : 22, p.ink(), figure.equals("+"));
        big.setSingleLine();
        TextView small = text(copy, note, 13, noteColor, noteColor != p.muted());
        small.setSingleLine();
        small.setEllipsize(TextUtils.TruncateAt.END);
        if (!dashed) {
            Fill bar = new Fill(this, 3, true);
            bar.setTrack(p.track());
            bar.setColor(color);
            bar.setLevel(animate ? 0f : level, false);
            if (animate) tile.post(() -> bar.setLevel(level, true));
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
            barParams.topMargin = dp(10);
            copy.addView(bar, barParams);
        }
        tile.addView(copy, new FrameLayout.LayoutParams(-1, -1));
        tile.setContentDescription((name.isEmpty() ? "" : name + ", ") + figure + " " + note);
        clickable(tile, () -> { buzz(tile, HapticFeedbackConstants.CLOCK_TICK); onClick.run(); }, 24);
        pressable(tile);
        return tile;
    }

    /** A category's icon, white on its colour, in a circle. */
    private ImageView iconBadge(int icon, int color, int tint, int sizeDp) {
        ImageView badge = new ImageView(this);
        badge.setImageResource(icon);
        badge.setImageTintList(ColorStateList.valueOf(tint));
        int pad = Math.round(sizeDp * 0.22f);
        badge.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        badge.setBackground(oval(color));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return badge;
    }

    /** First visit: three categories filling up, and one button. */
    private void budgetWelcome(List<Entry> entries, SavingPlan rule, Budget.Cycle cycle, LocalDate today) {
        LinearLayout demo = column();
        int[] colors = {p.positive(), p.tint("Groceries"), p.tint("Transport")};
        int[] icons = {R.drawable.cat_savings, R.drawable.cat_basket, R.drawable.cat_bus};
        float[] levels = {0.45f, 0.8f, 0.6f};
        String[] names = {"Savings", "Food", "Transport"};
        for (int i = 0; i < 3; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(16), dp(12));
            row.setBackground(rounded(p.surface(), 0, 20));
            row.addView(iconBadge(icons[i], colors[i], Color.WHITE, 36));
            LinearLayout middle = column();
            middle.setPadding(dp(12), 0, 0, 0);
            text(middle, names[i], 15, p.ink(), false);
            Fill bar = new Fill(this, 3, true);
            bar.setTrack(p.track());
            bar.setColor(colors[i]);
            bar.setLevel(0f, false);
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
            barParams.topMargin = dp(8);
            middle.addView(bar, barParams);
            row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(10);
            demo.addView(row, params);
            float level = levels[i];
            row.postDelayed(() -> bar.setLevel(level, true), 150L + i * 180L);
        }
        LinearLayout.LayoutParams demoParams = new LinearLayout.LayoutParams(-1, -2);
        demoParams.topMargin = dp(12);
        demoParams.bottomMargin = dp(22);
        content.addView(demo, demoParams);
        TextView title = text(content, "Give every shilling a job", 26, p.ink(), false);
        title.setGravity(Gravity.CENTER);
        TextView sub = text(content, "Save first. Spend from the rest.", 16, p.muted(), false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(24));
        content.addView(pillButton("Start", true, () -> budgetSetup(cycle.at(today), suggestedPlan(entries, rule, cycle, today), true)),
                new LinearLayout.LayoutParams(-1, dp(56)));
        Budget.Period now = cycle.at(today);
        if (entries.stream().noneMatch(entry -> Budget.day(entry.time(), NAIROBI).isBefore(now.start()))) {
            TextView tip = text(content, "Import past messages first for better amounts", 14, p.link(), false);
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(dp(12), dp(16), dp(12), 0);
            clickable(tip, this::importSms, 14);
        }
    }

    /** A first plan from the last few periods, with the saving rule's usual set-aside as a floor for savings. */
    private Budget.Plan suggestedPlan(List<Entry> entries, SavingPlan rule, Budget.Cycle cycle, LocalDate today) {
        long setAside = 0;
        int counted = 0;
        Budget.Period step = cycle.previous(cycle.at(today));
        for (int i = 0; i < 3 && rule.active() && step.end().toEpochDay() * 86_400_000L >= rule.start() - 86_400_000L; i++) {
            setAside += Budgets.ruleSetAside(rule, entries, step);
            counted++;
            step = cycle.previous(step);
        }
        return Budget.suggest(entries, Budgets.deposits(ledger), cycle, today, NAIROBI, counted == 0 ? 0 : setAside / counted);
    }

    private int lineColor(String line) {
        return Budget.FEES.equals(line) ? FEES_COLOR : p.tint(line);
    }

    private static long shillings(long cents) {
        return cents - cents % 100;
    }

    /** How much one nudge moves an amount: finer for small amounts. */
    private static long step(long cents) {
        return cents < 200_000 ? 10_000 : cents < 2_000_000 ? 50_000 : 100_000;
    }

    /** Whole shillings typed in a box, as cents: 0 when empty, null when it isn't a number. */
    private static Long typedShillings(EditText input) {
        String typed = input.getText().toString().trim().replace(",", "").replace(" ", "");
        if (typed.isEmpty()) return 0L;
        if (!typed.matches("\\d{1,9}")) return null;
        return Long.parseLong(typed) * 100;
    }

    private TextWatcher onType(Runnable action) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { action.run(); }
        };
    }

    /** A tall gauge in a sheet that you drag up and down to set an amount, with − and + either side. */
    private final class Dial {
        final FrameLayout view;
        final Fill fill;
        final TextView figure, note;
        final long[] amount;
        /** The least it can be set to. */
        long floor;

        Dial(int color, long start, LongConsumer onChange) {
            amount = new long[]{start};
            view = new FrameLayout(MainActivity.this);
            fill = new Fill(MainActivity.this, 30, false);
            fill.setColor(color);
            view.addView(fill, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout copy = column();
            copy.setGravity(Gravity.CENTER_HORIZONTAL);
            copy.setPadding(dp(8), dp(22), dp(8), 0);
            figure = text(copy, "", 34, Color.WHITE, false);
            figure.setGravity(Gravity.CENTER);
            figure.setShadowLayer(dp(5), 0, dp(1), 0x40000000);
            note = text(copy, "", 14, 0xf0ffffff, false);
            note.setGravity(Gravity.CENTER);
            note.setShadowLayer(dp(3), 0, 0, 0x40000000);
            view.addView(copy, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
            float[] last = new float[1];
            float notch = dp(14);
            view.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> { last[0] = event.getY(); v.getParent().requestDisallowInterceptTouchEvent(true); }
                    case MotionEvent.ACTION_MOVE -> {
                        // Up adds, down takes away, a notch at a time, with a tick you can feel.
                        while (last[0] - event.getY() >= notch) { last[0] -= notch; nudge(+1, onChange); }
                        while (event.getY() - last[0] >= notch) { last[0] += notch; nudge(-1, onChange); }
                    }
                    default -> { }
                }
                return true;
            });
        }

        void nudge(int direction, LongConsumer onChange) {
            long size = step(amount[0] + (direction < 0 ? -1 : 0));
            long next = Math.max(0, amount[0] + direction * size);
            next = next - next % size;
            if (direction < 0 && next < floor) next = floor;
            if (next == amount[0]) return;
            amount[0] = next;
            buzz(view, HapticFeedbackConstants.CLOCK_TICK);
            onChange.accept(next);
        }

        /** − and + buttons that do what dragging does. */
        LinearLayout steppers(LongConsumer onChange, String label) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER);
            View minus = glassButton(R.drawable.ic_close, "Less", () -> nudge(-1, onChange));
            ((ImageView) minus).setImageResource(R.drawable.ic_chevron_down);
            row.addView(minus, new LinearLayout.LayoutParams(dp(52), dp(52)));
            TextView middle = text(null, label, 15, p.muted(), false);
            middle.setGravity(Gravity.CENTER);
            row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
            View plus = glassButton(R.drawable.ic_add, "More", () -> nudge(+1, onChange));
            row.addView(plus, new LinearLayout.LayoutParams(dp(52), dp(52)));
            return row;
        }
    }

    /**
     * One category up close: drag to change what it may take, list the expenses you expect in it,
     * cover it if it's over, and see what went out of it.
     */
    private void lineSheet(Budget.Period period, Budget.Plan start, String line, Budget.Actuals actual, boolean past) {
        LocalDate today = Budgets.today();
        List<Entry> entries = ledger.entries();
        Map<String, Long> averages = Budget.averages(entries, Budgets.deposits(ledger), Budgets.cycle(this), today, NAIROBI);
        long usual = averages.getOrDefault(line, 0L);
        Budget.Plan[] plan = {start};
        long spent = start.fold(actual).spent(line);
        boolean fresh = !start.lines().containsKey(line);
        long[] budget = {fresh ? Math.max(10_000, Budget.roundUp(Math.max(spent, usual))) : start.lines().get(line)};
        boolean[] saved = {!fresh};
        Sheet sheet = new Sheet(Budget.name(line));
        TextView heading = (TextView) sheet.body.getChildAt(0);
        Drawable headIcon = getDrawable(Icons.category(line)).mutate();
        headIcon.setTint(lineColor(line));
        headIcon.setBounds(0, 0, dp(26), dp(26));
        heading.setCompoundDrawablesRelative(headIcon, null, null, null);
        heading.setCompoundDrawablePadding(dp(12));
        int color = lineColor(line);
        TextView[] status = new TextView[1];
        Dial[] dial = new Dial[1];
        Runnable draw = () -> {
            long left = budget[0] - spent;
            dial[0].fill.setColor(left < 0 ? p.danger() : color);
            dial[0].fill.setLevel(budget[0] <= 0 ? 0f : Math.max(0, left) / (float) budget[0], true);
            dial[0].figure.setText(amount(whole(Math.abs(left)), ""));
            dial[0].note.setText(left >= 0 ? "left of " + Money.plain(whole(budget[0])) : "over " + Money.plain(whole(budget[0])));
            dial[0].floor = plan[0].itemized(line);
            Budget.Track t = Budget.track(line, budget[0], spent, period, today);
            long perDay = shillings(t.perDay());
            status[0].setText(switch (t.state()) {
                case OVER -> "Over by " + Money.format(whole(-t.left()));
                case PAID -> "✓ Paid";
                case DUE -> past ? "Not paid" : "Not paid yet";
                case AHEAD -> "Going fast · " + (perDay >= 5_000 ? "≈ " + Money.format(perDay) + " a day" : "nearly used up");
                default -> past || Budget.fixed(line) || perDay < 5_000 ? Money.format(whole(spent)) + " spent" : "≈ " + Money.format(perDay) + " a day";
            });
            status[0].setTextColor(t.state() == Budget.State.OVER ? p.danger() : t.state() == Budget.State.AHEAD ? FAST : p.muted());
        };
        LongConsumer changed = next -> { budget[0] = next; draw.run(); };
        dial[0] = new Dial(color, budget[0], changed);
        if (past) dial[0].view.setOnTouchListener(null);
        LinearLayout.LayoutParams dialParams = new LinearLayout.LayoutParams(dp(190), dp(232));
        dialParams.gravity = Gravity.CENTER_HORIZONTAL;
        dialParams.topMargin = dp(6);
        sheet.body.addView(dial[0].view, dialParams);
        status[0] = text(sheet.body, "", 15, p.muted(), true);
        status[0].setGravity(Gravity.CENTER);
        status[0].setPadding(0, dp(12), 0, dp(6));
        draw.run();
        if (!past) {
            sheet.body.addView(dial[0].steppers(changed, "Drag to change"));
            if (usual > 0 && usual != budget[0] && plan[0].items(line).isEmpty()) {
                TextView usualPick = smallPill("Usually " + Money.plain(usual), false);
                usualPick.setOnClickListener(view -> { dial[0].amount[0] = usual; changed.accept(usual); });
                LinearLayout.LayoutParams usualParams = new LinearLayout.LayoutParams(-2, -2);
                usualParams.gravity = Gravity.CENTER_HORIZONTAL;
                usualParams.topMargin = dp(8);
                sheet.body.addView(usualPick, usualParams);
            }
            if (spent > budget[0]) {
                gap(sheet.body, 12);
                sheet.body.addView(pillButton("Cover it from another category", true, () -> {
                    plan[0] = plan[0].with(line, budget[0]);
                    Budgets.save(this, period, plan[0]);
                    saved[0] = true;
                    sheet.dialog.dismiss();
                    coverSheet(period, line, spent - budget[0], actual);
                }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            }
        }

        // What you expect to pay in it: internet and electricity in Bills, fuel in Transport.
        if (!Budget.FEES.equals(line)) {
            List<Entry> payments = linePayments(plan[0], line, period, entries);
            LinearLayout itemsHost = column();
            Runnable[] showItems = new Runnable[1];
            showItems[0] = () -> {
                itemsHost.removeAllViews();
                Map<String, Long> items = plan[0].items(line);
                if (items.isEmpty() && past) return;
                gap(itemsHost, 20);
                label(itemsHost, items.isEmpty() ? "Break it down" : "Expected");
                LinearLayout group = group(itemsHost, p.surfaceAlt());
                Set<String> paid = Budget.paid(items, payments, actual.spent());
                for (Map.Entry<String, Long> item : items.entrySet()) {
                    boolean done = paid.contains(item.getKey());
                    TextView trailing = text(null, done ? "✓ " + Money.plain(whole(item.getValue())) : Money.plain(whole(item.getValue())),
                            15, done ? p.positive() : p.ink(), done);
                    LinearLayout row = settingsRow(group, 0, 0, item.getKey(), null, trailing, past ? null : () -> itemSheet(line, item.getKey(),
                            item.getValue(), averages.getOrDefault(item.getKey(), 0L), plan[0], (name, cents) -> {
                                if (!saved[0] || budget[0] != plan[0].lines().getOrDefault(line, 0L)) plan[0] = plan[0].with(line, budget[0]);
                                plan[0] = plan[0].withItem(line, name, cents);
                                Budgets.save(this, period, plan[0]);
                                saved[0] = true;
                                budget[0] = plan[0].lines().getOrDefault(line, 0L);
                                dial[0].amount[0] = budget[0];
                                draw.run();
                                showItems[0].run();
                            }));
                    row.addView(iconBadge(Icons.item(item.getKey()), p.faint(), color, 34), 0);
                    ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
                }
                long loose = plan[0].loose(line);
                if (!items.isEmpty() && saved[0] && loose > 0) {
                    LinearLayout row = settingsRow(group, 0, 0, "Anything else", null, text(null, Money.plain(whole(loose)), 15, p.muted(), false), null);
                    row.addView(iconBadge(R.drawable.cat_more, p.faint(), p.muted(), 34), 0);
                    ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
                }
                if (!past) {
                    LinearLayout add = settingsRow(group, 0, 0, items.isEmpty() ? "Add an expected expense" : "Add another", null, null,
                            () -> itemSheet(line, null, 0, 0, plan[0], (name, cents) -> {
                                boolean first = plan[0].items(line).isEmpty();
                                // The first expense replaces a guess; after that, what's beyond the expenses stays.
                                if (!first) plan[0] = plan[0].with(line, budget[0]);
                                else plan[0] = plan[0].with(line, 0);
                                plan[0] = plan[0].withItem(line, name, cents);
                                Budgets.save(this, period, plan[0]);
                                saved[0] = true;
                                budget[0] = plan[0].lines().getOrDefault(line, 0L);
                                dial[0].amount[0] = budget[0];
                                buzz(itemsHost, HapticFeedbackConstants.CONFIRM);
                                draw.run();
                                showItems[0].run();
                            }));
                    ((TextView) ((LinearLayout) add.getChildAt(0)).getChildAt(0)).setTextColor(p.link());
                    add.addView(iconBadge(R.drawable.ic_add, p.faint(), p.link(), 34), 0);
                    ((LinearLayout.LayoutParams) add.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
                }
            };
            showItems[0].run();
            sheet.body.addView(itemsHost);
        }

        List<Entry> payments = linePayments(plan[0], line, period, entries);
        if (!payments.isEmpty()) {
            gap(sheet.body, 18);
            label(sheet.body, "Paid");
            SavingPlan rule = SavingPlan.load(this);
            LinearLayout list = txGroup(sheet.body);
            list.setBackground(rounded(p.surfaceAlt(), 0, CARD));
            int shown = Math.min(4, payments.size());
            for (Entry entry : payments.subList(0, shown)) addTx(list, txRow(entry, rule, false, true));
            if (payments.size() > shown) {
                TextView more = text(sheet.body, "All " + payments.size(), 15, p.link(), true);
                more.setGravity(Gravity.CENTER);
                more.setPadding(0, dp(10), 0, dp(4));
                clickable(more, () -> {
                    more.setVisibility(View.GONE);
                    for (Entry entry : payments.subList(shown, payments.size())) addTx(list, txRow(entry, rule, false, true));
                }, 14);
            }
        }
        if (!past && !fresh) {
            TextView remove = text(sheet.body, "Remove from budget", 15, p.danger(), false);
            remove.setGravity(Gravity.CENTER);
            remove.setPadding(0, dp(18), 0, dp(4));
            clickable(remove, () -> {
                budget[0] = -1;
                Budgets.save(this, period, plan[0].with(line, 0));
                sheet.dialog.dismiss();
                snack(Budget.name(line) + " removed", "Undo", () -> { Budgets.save(this, period, start); refreshAfterChange(); });
            }, 14);
        }
        sheet.dialog.setOnDismissListener(d -> {
            if (!past && budget[0] > 0 && (!saved[0] || budget[0] != plan[0].lines().getOrDefault(line, 0L))) {
                Budgets.save(this, period, Budgets.plan(this, period).with(line, budget[0]));
                quiet(Budget.name(line) + ": " + Money.format(whole(Math.max(budget[0], plan[0].itemized(line)))));
            }
            refreshAfterChange();
        });
        sheet.show();
    }

    /** Ideas for what a line holds, by its name. */
    private static final Map<String, String[]> ITEM_IDEAS = Map.ofEntries(
            Map.entry("Bills", new String[]{"Internet", "Electricity", "Water", "Gas", "TV", "Garbage"}),
            Map.entry("Rent", new String[]{"Rent", "Service charge"}),
            Map.entry("Transport", new String[]{"Matatu", "Parking", "Uber", "Boda"}),
            Map.entry("Groceries", new String[]{"Supermarket", "Market", "Butchery"}),
            Map.entry("Health", new String[]{"Insurance", "Gym", "Pharmacy"}),
            Map.entry("Education", new String[]{"School fees", "Books", "Courses"}),
            Map.entry("Family", new String[]{"Parents", "Kids", "Siblings"}),
            Map.entry("Subscriptions", new String[]{"Netflix", "Spotify", "YouTube", "iCloud"}),
            Map.entry("Household", new String[]{"Cleaning", "Repairs", "House help"}),
            Map.entry("Giving", new String[]{"Tithe", "Offering", "Harambee"}),
            Map.entry("Personal care", new String[]{"Salon", "Barber"}),
            Map.entry("Loans", new String[]{"Loan repayment"}));

    /**
     * One expected expense: a name (or a category to bring in, like Fuel into Transport) and an
     * amount. Saving with no amount removes it.
     */
    private void itemSheet(String line, String editing, long cents, long usual, Budget.Plan plan, java.util.function.BiConsumer<String, Long> onSave) {
        Sheet sheet = new Sheet(editing == null ? "Expected in " + Budget.name(line) : editing);
        Map<String, Long> averages = editing == null
                ? Budget.averages(ledger.entries(), Budgets.deposits(ledger), Budgets.cycle(this), Budgets.today(), NAIROBI) : Map.of();
        Map<String, Integer> usage = ledger.categoryUsage();
        EditText name = null;
        String[] chosen = {editing};
        long[] value = {cents};
        if (editing == null) {
            name = field(sheet.body, null, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            name.setHint("e.g. Internet, Electricity");
            EditText typed = name;
            List<String> ideas = new ArrayList<>();
            for (String idea : ITEM_IDEAS.getOrDefault(line, new String[0])) if (!plan.items(line).containsKey(idea)) ideas.add(idea);
            // Other categories can come in too: their spending then counts here.
            for (String category : CustomCategories.all(this)) {
                if (category.equals(line) || category.equals(Categories.OTHER) || plan.items(line).containsKey(category)) continue;
                if (plan.parentOf(category) != null || !plan.items(category).isEmpty()) continue;
                if (usage.getOrDefault(category, 0) == 0 && !plan.lines().containsKey(category)) continue;
                ideas.add(category);
            }
            if (!ideas.isEmpty()) {
                gap(sheet.body, 4);
                HorizontalScrollView strip = new HorizontalScrollView(this);
                strip.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(this);
                strip.addView(row);
                List<TextView> views = new ArrayList<>();
                for (String idea : ideas) {
                    TextView chip = chip(idea, false);
                    Drawable icon = getDrawable(Icons.item(idea)).mutate();
                    icon.setTint(CustomCategories.exists(this, idea) ? p.tint(idea) : p.muted());
                    icon.setBounds(0, 0, dp(18), dp(18));
                    chip.setCompoundDrawablesRelative(icon, null, null, null);
                    chip.setCompoundDrawablePadding(dp(8));
                    chip.setOnClickListener(view -> {
                        buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                        for (TextView other : views) styleChip(other, other == chip);
                        typed.setText(idea);
                        typed.setSelection(idea.length());
                    });
                    views.add(chip);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
                    params.setMarginEnd(dp(8));
                    row.addView(chip, params);
                }
                sheet.body.addView(strip);
            }
        }
        EditText field = bigAmount(sheet.body, cents, next -> value[0] = next);
        if (editing != null) field.post(field::requestFocus);
        TextView hint = hint(sheet.body, "");
        Runnable explain = () -> {
            String current = chosen[0];
            boolean category = current != null && !current.equals(line) && CustomCategories.exists(this, current);
            hint.setText(category ? current + " payments will count in " + Budget.name(line)
                    : usual > 0 ? "Usually " + Money.plain(usual) : "");
        };
        if (name != null) {
            EditText typed = name;
            name.addTextChangedListener(onType(() -> {
                String text = typed.getText().toString().strip();
                // Match a category's name whatever the case, so its spending is brought in.
                String match = text;
                for (String category : CustomCategories.all(this)) if (category.equalsIgnoreCase(text)) match = category;
                chosen[0] = match;
                Long average = averages.get(match);
                if (average != null && value[0] == 0) field.setText(Long.toString(average / 100));
                explain.run();
            }));
        }
        explain.run();
        gap(sheet.body, 18);
        EditText nameField = name;
        sheet.body.addView(pillButton(editing == null ? "Add" : "Save", true, () -> {
            String picked = chosen[0] == null ? "" : chosen[0].strip();
            if (picked.isEmpty() || picked.length() > 32) {
                if (nameField != null) nameField.setError(picked.isEmpty() ? "Give it a name" : "Keep it to 32 characters");
                return;
            }
            if (picked.startsWith("@") || picked.contains(Budget.ITEM)) { if (nameField != null) nameField.setError("Start with a letter or number"); return; }
            if (editing == null && value[0] <= 0) { field.setError("How much?"); return; }
            sheet.dialog.dismiss();
            onSave.accept(picked, value[0]);
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (editing != null) {
            TextView remove = text(sheet.body, "Remove", 15, p.danger(), false);
            remove.setGravity(Gravity.CENTER);
            remove.setPadding(0, dp(16), 0, dp(4));
            clickable(remove, () -> { sheet.dialog.dismiss(); onSave.accept(editing, 0L); }, 14);
        }
        sheet.show();
        if (nameField != null) nameField.post(() -> {
            nameField.requestFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(nameField, 0);
        });
    }

    /** An overspent category: pick one with room (or the money with no job) to cover it in one tap. */
    private void coverSheet(Budget.Period period, String line, long need, Budget.Actuals actual) {
        Budget.Plan plan = Budgets.plan(this, period);
        Budget.Actuals folded = plan.fold(actual);
        Sheet sheet = new Sheet("Cover " + Money.format(whole(need)));
        FlowLayout options = new FlowLayout(this, dp(8));
        long free = plan.income() > 0 ? plan.unassigned() : 0;
        if (free > 0) {
            TextView chip = chip("No job yet · " + Money.plain(whole(free)), false);
            chip.setOnClickListener(view -> {
                long move = Math.min(need, free);
                Budgets.save(this, period, plan.with(line, plan.lines().getOrDefault(line, 0L) + move));
                sheet.dialog.dismiss();
                refreshAfterChange();
                toast("Covered " + Money.format(whole(move)));
            });
            options.addView(chip);
        }
        for (Map.Entry<String, Long> other : plan.lines().entrySet()) {
            if (other.getKey().equals(line)) continue;
            // Only what isn't spent, and isn't set aside for an expected expense, can move.
            long spare = Math.min(other.getValue() - folded.spent(other.getKey()), plan.loose(other.getKey()));
            if (spare <= 0) continue;
            TextView chip = chip(Budget.name(other.getKey()) + " · " + Money.plain(whole(spare)), false);
            Drawable icon = getDrawable(Icons.category(other.getKey())).mutate();
            icon.setTint(lineColor(other.getKey()));
            icon.setBounds(0, 0, dp(18), dp(18));
            chip.setCompoundDrawablesRelative(icon, null, null, null);
            chip.setCompoundDrawablePadding(dp(8));
            chip.setOnClickListener(view -> {
                long move = Math.min(need, spare);
                Budgets.save(this, period, plan.with(line, plan.lines().getOrDefault(line, 0L) + move)
                        .with(other.getKey(), other.getValue() - move));
                buzz(view, HapticFeedbackConstants.CONFIRM);
                sheet.dialog.dismiss();
                refreshAfterChange();
                snack("Moved " + Money.format(whole(move)) + " from " + Budget.name(other.getKey()), "Undo", () -> {
                    Budgets.save(this, period, plan);
                    refreshAfterChange();
                });
            });
            options.addView(chip);
        }
        if (options.getChildCount() == 0) text(sheet.body, "Nothing has money to spare.", 15, p.muted(), false);
        else sheet.body.addView(options);
        sheet.show();
    }

    /** Savings: it fills up as you invest. Drag to change the goal. */
    private void savingsSheet(Budget.Period period, Budget.Plan start, Budget.Actuals actual, boolean past) {
        long saved = Math.max(0, actual.invested());
        long[] goal = {start.save() > 0 ? start.save() : Math.max(100_000, Budget.roundUp(start.income() / 10))};
        Sheet sheet = new Sheet("Savings");
        Dial[] dial = new Dial[1];
        Runnable draw = () -> {
            dial[0].fill.setLevel(goal[0] <= 0 ? 0f : Math.min(1f, saved / (float) goal[0]), true);
            dial[0].figure.setText(amount(whole(saved), ""));
            dial[0].note.setText(saved >= goal[0] ? "✓ of " + Money.plain(whole(goal[0])) : "of " + Money.plain(whole(goal[0])));
        };
        LongConsumer changed = next -> { goal[0] = next; draw.run(); };
        dial[0] = new Dial(p.positive(), goal[0], changed);
        if (past) dial[0].view.setOnTouchListener(null);
        LinearLayout.LayoutParams dialParams = new LinearLayout.LayoutParams(dp(190), dp(232));
        dialParams.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.body.addView(dial[0].view, dialParams);
        draw.run();
        gap(sheet.body, 12);
        if (!past) {
            sheet.body.addView(dial[0].steppers(changed, "Drag to set your goal"));
            if (start.income() > 0) {
                FlowLayout picks = new FlowLayout(this, dp(8));
                for (int percent : new int[]{10, 20, 30}) {
                    long value = Budget.roundUp(start.income() * percent / 100);
                    TextView pick = smallPill(percent + "%", false);
                    pick.setOnClickListener(view -> { dial[0].amount[0] = value; changed.accept(value); });
                    picks.addView(pick);
                }
                gap(sheet.body, 8);
                sheet.body.addView(picks);
            }
        }
        long ready = SavingPlan.load(this).active() ? SavingPlan.load(this).pending(ledger.entries(), ledger.funding()) : 0;
        if (!past && ready >= SavingPlan.ETICA_MINIMUM * 100L) {
            gap(sheet.body, 14);
            sheet.body.addView(pillButton("Invest " + Money.format(whole(ready)), true, () -> {
                sheet.dialog.dismiss();
                tab = TAB_SAVINGS;
                render(false);
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        sheet.dialog.setOnDismissListener(d -> {
            if (!past && goal[0] != start.save()) {
                Budgets.save(this, period, Budgets.plan(this, period).with(Budget.SAVE, goal[0]));
                quiet("Saving goal: " + Money.format(whole(goal[0])));
            }
            refreshAfterChange();
        });
        sheet.show();
    }

    /** A row in a list of plan lines: its icon, its name and its amount. */
    private LinearLayout planRow(LinearLayout group, String line, String name, long cents, Runnable onClick) {
        LinearLayout row = settingsRow(group, 0, 0, name, null, text(null, Money.plain(whole(cents)), 16, p.ink(), false), onClick);
        int color = Budget.SAVE.equals(line) ? p.positive() : lineColor(line);
        row.addView(iconBadge(Icons.category(line), color, Color.WHITE, 34), 0);
        ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
        row.setMinimumHeight(dp(58));
        return row;
    }

    /** Money with no job: pick an amount, tap where it goes. */
    private void shareSheet(Budget.Period period) {
        Budget.Plan[] plan = {Budgets.plan(this, period)};
        Sheet sheet = new Sheet("Share it out");
        TextView free = text(sheet.body, "", 38, p.ink(), false);
        free.setGravity(Gravity.CENTER);
        TextView freeNote = text(sheet.body, "no job yet", 15, p.muted(), false);
        freeNote.setGravity(Gravity.CENTER);
        long[] chunk = {50_000};
        String[] sizes = {"500", "1,000", "5,000", "All"};
        long[] values = {50_000, 100_000, 500_000, -1};
        FlowLayout chunks = chips(sizes, "500", choice -> chunk[0] = values[Arrays.asList(sizes).indexOf(choice)]);
        LinearLayout.LayoutParams chunkParams = new LinearLayout.LayoutParams(-2, -2);
        chunkParams.gravity = Gravity.CENTER_HORIZONTAL;
        chunkParams.topMargin = dp(14);
        chunkParams.bottomMargin = dp(14);
        sheet.body.addView(chunks, chunkParams);
        LinearLayout list = column();
        sheet.body.addView(list);
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            long left = plan[0].unassigned();
            free.setText(amount(whole(Math.max(0, left)), ""));
            freeNote.setText(left > 0 ? "no job yet" : "✓ All shared");
            freeNote.setTextColor(left > 0 ? p.muted() : p.positive());
            list.removeAllViews();
            LinearLayout group = group(list, p.surfaceAlt());
            List<String> lines = new ArrayList<>();
            lines.add(Budget.SAVE);
            lines.addAll(plan[0].lines().keySet());
            for (String line : lines) {
                boolean save = line.equals(Budget.SAVE);
                long has = save ? plan[0].save() : plan[0].lines().get(line);
                LinearLayout row = planRow(group, line, save ? "Savings" : Budget.name(line), has, () -> {
                    long room = plan[0].unassigned();
                    if (room <= 0) return;
                    long add = chunk[0] < 0 ? room : Math.min(chunk[0], room);
                    plan[0] = plan[0].with(line, has + add);
                    Budgets.save(this, period, plan[0]);
                    buzz(list, HapticFeedbackConstants.CLOCK_TICK);
                    draw[0].run();
                    if (plan[0].unassigned() <= 0) free.postDelayed(sheet.dialog::dismiss, 700);
                });
                row.setContentDescription("Add to " + (save ? "Savings" : Budget.name(line)));
            }
        };
        draw[0].run();
        sheet.dialog.setOnDismissListener(d -> refreshAfterChange());
        sheet.show();
    }

    /** Spending that isn't in the plan: plan for it, or tag it. */
    private void outsideSheet(Budget.Period period, Budget.Plan plan, Budget.Actuals actual, List<Entry> entries, boolean past) {
        Sheet sheet = new Sheet("Not planned");
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        for (Map.Entry<String, Long> item : Budget.unplanned(plan, actual)) {
            String line = item.getKey();
            TextView make = smallPill("Plan it", true);
            make.setClickable(false);
            LinearLayout row = settingsRow(group, 0, 0, Budget.name(line), Money.format(whole(item.getValue())), past ? null : make,
                    past ? null : () -> { sheet.dialog.dismiss(); lineSheet(period, Budgets.plan(this, period), line, actual, false); });
            row.addView(iconBadge(Icons.category(line), lineColor(line), Color.WHITE, 34), 0);
            ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
        }
        long untagged = actual.spent(Categories.UNCATEGORIZED);
        if (untagged > 0) {
            Set<String> reviewed = ledger.reviewed();
            List<Entry> review = entries.stream().filter(entry -> needsReview(entry, reviewed)).collect(Collectors.toList());
            TextView tag = smallPill("Tag", true);
            tag.setClickable(false);
            LinearLayout row = settingsRow(group, 0, 0, "Untagged", Money.format(whole(untagged)), review.isEmpty() ? null : tag,
                    review.isEmpty() ? null : () -> { sheet.dialog.dismiss(); startTagging(review); });
            row.addView(iconBadge(R.drawable.cat_unknown, lineColor(Categories.UNCATEGORIZED), Color.WHITE, 34), 0);
            ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
        }
        sheet.show();
    }

    /** Pick a category (or fees) that isn't in the plan yet. */
    private void pickBudgetLine(Budget.Plan plan, Consumer<String> onPick) {
        Sheet sheet = new Sheet("Add a category");
        List<String> options = new ArrayList<>();
        for (String name : CustomCategories.all(this)) {
            if (!plan.lines().containsKey(name) && plan.parentOf(name) == null) options.add(name);
        }
        if (!plan.lines().containsKey(Budget.FEES)) options.add(Budget.FEES);
        if (options.isEmpty()) {
            text(sheet.body, "Every category is already planned.", 15, p.muted(), false);
        } else {
            LinearLayout group = group(sheet.body, p.surfaceAlt());
            for (String option : options) {
                LinearLayout row = settingsRow(group, 0, 0, Budget.FEES.equals(option) ? "M-PESA & bank fees" : option, null, null, () -> {
                    sheet.dialog.dismiss();
                    onPick.accept(option);
                });
                row.addView(iconBadge(Icons.category(option), lineColor(option), Color.WHITE, 34), 0);
                ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
                row.setMinimumHeight(dp(56));
            }
        }
        sheet.show();
    }

    /**
     * Planning in three short steps, one question each: what comes in, what you save, then what
     * each kind of spending gets. Each step slides in; back goes back.
     */
    private void budgetSetup(Budget.Period period, Budget.Plan start, boolean first) {
        long[] income = {start.income()};
        long[] save = {start.save()};
        Map<String, Long> lines = new LinkedHashMap<>(start.lines());
        Map<String, Long> usual = Budget.averages(ledger.entries(), Budgets.deposits(ledger), Budgets.cycle(this), Budgets.today(), NAIROBI);
        Sheet sheet = new Sheet("");
        TextView heading = (TextView) sheet.body.getChildAt(0);
        LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        sheet.body.addView(dots, 0, new LinearLayout.LayoutParams(-1, dp(14)));
        LinearLayout page = column();
        sheet.body.addView(page);
        int[] at = {first ? 0 : 2};
        Runnable[] show = new Runnable[1];
        Runnable done = () -> {
            // Expected expenses stay with their lines; a line is never set below them.
            Budget.Plan result = start;
            for (String old : start.lines().keySet()) if (!lines.containsKey(old)) result = result.with(old, 0);
            for (Map.Entry<String, Long> line : lines.entrySet()) result = result.with(line.getKey(), line.getValue());
            Budgets.save(this, period, result.with(Budget.INCOME, income[0]).with(Budget.SAVE, save[0]));
            Budgets.setOff(this, false);
            toast("Budget set for " + period.label());
            buzz(sheet.body, HapticFeedbackConstants.CONFIRM);
            sheet.dialog.dismiss();
            tab = TAB_BUDGET;
            budgetAnimated = null;
            refreshAfterChange();
        };
        show[0] = () -> {
            dots.removeAllViews();
            for (int i = 0; i < 3; i++) {
                View dot = new View(this);
                dot.setBackground(rounded(i == at[0] ? p.ink() : p.border(), 0, 3));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(i == at[0] ? 22 : 8), dp(6));
                params.setMarginEnd(dp(6));
                dots.addView(dot, params);
            }
            page.removeAllViews();
            page.setAlpha(0f);
            page.setTranslationX(dp(24));
            page.animate().alpha(1f).translationX(0).setDuration(260).start();
            switch (at[0]) {
                case 0 -> {
                    heading.setText("How much comes in?");
                    bigAmount(page, income[0], value -> income[0] = value);
                    Budget.Actuals last = Budget.actuals(ledger.entries(), Budgets.deposits(ledger),
                            Budgets.cycle(this).previous(period), NAIROBI);
                    stepButtons(page, null, () -> { at[0] = 1; show[0].run(); }, "Next");
                    if (last.income() > 0) hint(page, "Last time " + Money.plain(whole(last.income())));
                }
                case 1 -> {
                    heading.setText("How much will you save?");
                    TextView[] percent = new TextView[1];
                    EditText field = bigAmount(page, save[0], value -> {
                        save[0] = value;
                        if (percent[0] != null) percent[0].setText(income[0] > 0 ? Math.round(value * 100.0 / income[0]) + "% of what comes in" : "");
                    });
                    percent[0] = hint(page, "");
                    if (income[0] > 0) {
                        percent[0].setText(Math.round(save[0] * 100.0 / income[0]) + "% of what comes in");
                        FlowLayout picks = new FlowLayout(this, dp(8));
                        for (int share : new int[]{10, 20, 30}) {
                            TextView pick = smallPill(share + "%", false);
                            pick.setOnClickListener(view -> field.setText(Long.toString(Budget.roundUp(income[0] * share / 100) / 100)));
                            picks.addView(pick);
                        }
                        LinearLayout.LayoutParams pickParams = new LinearLayout.LayoutParams(-2, -2);
                        pickParams.gravity = Gravity.CENTER_HORIZONTAL;
                        pickParams.topMargin = dp(10);
                        page.addView(picks, pickParams);
                    }
                    stepButtons(page, () -> { at[0] = 0; show[0].run(); }, () -> { at[0] = 2; show[0].run(); }, "Next");
                }
                default -> {
                    heading.setText("Plan your spending");
                    TextView left = text(page, "", 30, p.ink(), false);
                    left.setGravity(Gravity.CENTER);
                    TextView leftNote = text(page, "", 14, p.muted(), false);
                    leftNote.setGravity(Gravity.CENTER);
                    leftNote.setPadding(0, 0, 0, dp(14));
                    LinearLayout list = column();
                    page.addView(list);
                    Runnable[] fill = new Runnable[1];
                    fill[0] = () -> {
                        long spend = 0;
                        for (long value : lines.values()) spend += value;
                        long rest = income[0] - save[0] - spend;
                        if (income[0] <= 0) { left.setText(amount(whole(spend), "")); leftNote.setText("planned"); leftNote.setTextColor(p.muted()); }
                        else if (rest > 0) { left.setText(amount(whole(rest), "")); leftNote.setText("left to share"); leftNote.setTextColor(p.muted()); }
                        else if (rest == 0) { left.setText("✓"); leftNote.setText("Every shilling has a job"); leftNote.setTextColor(p.positive()); }
                        else { left.setText(amount(whole(-rest), "")); leftNote.setText("more than comes in"); leftNote.setTextColor(p.danger()); }
                        list.removeAllViews();
                        LinearLayout group = group(list, p.surfaceAlt());
                        for (String line : new ArrayList<>(lines.keySet())) {
                            long floor = start.itemized(line);
                            planRow(group, line, Budget.name(line), lines.get(line),
                                    () -> amountSheet(Budget.name(line), lines.get(line), usual.getOrDefault(line, 0L),
                                            value -> { lines.put(line, Math.max(value, floor)); fill[0].run(); },
                                            () -> { lines.remove(line); fill[0].run(); }));
                        }
                        LinearLayout add = settingsRow(group, 0, 0, "Add a category", null, null,
                                () -> pickBudgetLine(new Budget.Plan(0, 0, lines, start.items()),
                                        picked -> amountSheet(Budget.name(picked), Math.max(10_000, Budget.roundUp(usual.getOrDefault(picked, 0L))),
                                                usual.getOrDefault(picked, 0L), value -> { lines.put(picked, value); fill[0].run(); }, null)));
                        ((TextView) ((LinearLayout) add.getChildAt(0)).getChildAt(0)).setTextColor(p.link());
                        add.addView(iconBadge(R.drawable.ic_add, p.faint(), p.link(), 34), 0);
                        ((LinearLayout.LayoutParams) add.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
                    };
                    fill[0].run();
                    stepButtons(page, () -> { at[0] = 1; show[0].run(); }, done, "Done");
                }
            }
        };
        show[0].run();
        sheet.show();
    }

    /** A huge number you type, centred, for the setup steps. */
    private EditText bigAmount(LinearLayout parent, long cents, LongConsumer onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(18), 0, dp(4));
        row.addView(text(null, "KSh", 20, p.muted(), false));
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(cents > 0 ? Long.toString(cents / 100) : "");
        input.setHint("0");
        input.setHintTextColor(p.muted());
        input.setTextColor(p.ink());
        input.setTextSize(44);
        input.setTypeface(LIGHT);
        input.setBackground(null);
        input.setMinWidth(dp(80));
        input.setPadding(dp(10), 0, 0, 0);
        input.addTextChangedListener(onType(() -> {
            Long value = typedShillings(input);
            if (value != null) onChange.accept(value);
        }));
        row.addView(input, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        input.post(() -> { input.requestFocus(); input.setSelection(input.getText().length()); });
        return input;
    }

    private TextView hint(LinearLayout parent, String value) {
        TextView hint = text(parent, value, 14, p.muted(), false);
        hint.setGravity(Gravity.CENTER);
        return hint;
    }

    /** Back and Next (or Done) at the foot of a setup step. */
    private void stepButtons(LinearLayout parent, Runnable back, Runnable next, String nextLabel) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(22), 0, 0);
        if (back != null) {
            row.addView(pillButton("Back", false, back), new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
            row.addView(new View(this), new LinearLayout.LayoutParams(dp(10), 1));
        }
        row.addView(pillButton(nextLabel, true, next), new LinearLayout.LayoutParams(0, dp(52), back == null ? 1 : 1.4f));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** One amount, set with a big number, − and +, and the usual amount. */
    private void amountSheet(String title, long cents, long usual, LongConsumer onSet, Runnable onRemove) {
        Sheet sheet = new Sheet(title);
        long[] value = {cents};
        EditText field = bigAmount(sheet.body, cents, next -> value[0] = next);
        FlowLayout picks = new FlowLayout(this, dp(8));
        TextView less = smallPill("− 500", false);
        less.setOnClickListener(view -> field.setText(Long.toString(Math.max(0, value[0] / 100 - 500))));
        TextView more = smallPill("+ 500", false);
        more.setOnClickListener(view -> field.setText(Long.toString(value[0] / 100 + 500)));
        picks.addView(less);
        picks.addView(more);
        if (usual > 0) {
            TextView typical = smallPill("Usually " + Money.plain(usual), false);
            typical.setOnClickListener(view -> field.setText(Long.toString(usual / 100)));
            picks.addView(typical);
        }
        LinearLayout.LayoutParams pickParams = new LinearLayout.LayoutParams(-2, -2);
        pickParams.gravity = Gravity.CENTER_HORIZONTAL;
        pickParams.topMargin = dp(10);
        pickParams.bottomMargin = dp(18);
        sheet.body.addView(picks, pickParams);
        sheet.body.addView(pillButton("Save", true, () -> {
            if (value[0] <= 0) { if (onRemove != null) onRemove.run(); }
            else onSet.accept(value[0]);
            sheet.dialog.dismiss();
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (onRemove != null) {
            TextView remove = text(sheet.body, "Remove", 15, p.danger(), false);
            remove.setGravity(Gravity.CENTER);
            remove.setPadding(0, dp(16), 0, dp(4));
            clickable(remove, () -> { onRemove.run(); sheet.dialog.dismiss(); }, 14);
        }
        sheet.show();
    }

    /** Plan against spending for recent periods, and how many in a row went to plan. */
    private void historySheet(Budget.Cycle cycle, LocalDate today, List<Entry> entries) {
        Budget.Period current = cycle.at(today);
        List<Budget.Deposit> deposits = Budgets.deposits(ledger);
        List<Budget.Period> periods = new ArrayList<>();
        Budget.Period step = current;
        for (int i = 0; i < 6 && Budgets.planned(this, step); i++) {
            periods.add(0, step);
            step = cycle.previous(step);
        }
        Sheet sheet = new Sheet("Past months");
        if (periods.size() < 2) {
            text(sheet.body, "Your first months will show here.", 15, p.muted(), false);
            sheet.show();
            return;
        }
        Map<Budget.Period, Budget.Actuals> actuals = new HashMap<>();
        java.util.function.Function<Budget.Period, Budget.Actuals> actualOf =
                period -> actuals.computeIfAbsent(period, key -> Budget.actuals(entries, deposits, key, NAIROBI));
        int streak = Budget.streak(cycle, today, period -> Budgets.planned(this, period) ? Budgets.plan(this, period) : null, actualOf);
        if (streak > 0) {
            TextView badge = text(sheet.body, Integer.toString(streak), 40, p.positive(), false);
            badge.setGravity(Gravity.CENTER);
            TextView note = text(sheet.body, streak == 1 ? "on budget last time" : "on budget in a row", 15, p.positive(), false);
            note.setGravity(Gravity.CENTER);
            gap(sheet.body, 14);
        }
        List<TrendChart.Point> points = new ArrayList<>();
        for (Budget.Period period : periods) {
            points.add(new TrendChart.Point(period.shortLabel(), Budgets.plan(this, period).spending(), actualOf.apply(period).totalSpent()));
        }
        LinearLayout legend = new LinearLayout(this);
        legend.setGravity(Gravity.CENTER);
        legend.addView(legendDot("Plan", p.accent()));
        legend.addView(legendDot("Spent", p.dark() ? 0xffe8e8ed : 0xff535d70));
        sheet.body.addView(legend);
        TrendChart chart = new TrendChart(this, points, periods.size() - 1, p.accent(), p.dark() ? 0xffe8e8ed : 0xff535d70, p.muted());
        chart.setOnPick(index -> {
            buzz(chart, HapticFeedbackConstants.CLOCK_TICK);
            sheet.dialog.dismiss();
            budgetOffset = index - (periods.size() - 1);
            render(true);
        });
        LinearLayout.LayoutParams chartParams = new LinearLayout.LayoutParams(-1, dp(160));
        chartParams.topMargin = dp(10);
        sheet.body.addView(chart, chartParams);
        sheet.show();
    }

    /** How often the budget starts again, and pausing it. */
    private void budgetPeriodSheet() {
        Budget.Cycle now = Budgets.cycle(this);
        LocalDate today = Budgets.today();
        Sheet sheet = new Sheet("Budget period");
        text(sheet.body, "When your budget starts again. Starting on payday means each period begins with money in.", 14, p.muted(), false);
        gap(sheet.body, 14);
        String[] options = {"Calendar month", "Monthly from payday", "Every week", "Every 2 weeks", "Custom"};
        String selected = now.monthly() ? (now.startDay() == 1 ? options[0] : options[1])
                : now.length() == 7 ? options[2] : now.length() == 14 ? options[3] : options[4];
        String[] mode = {selected};
        Budget.Period currentPeriod = now.at(today);
        LocalDate[] from = {now.monthly() ? today : currentPeriod.start()};
        LocalDate[] to = {now.monthly() || now.length() == 7 || now.length() == 14 ? from[0].plusDays(9) : currentPeriod.end()};
        LinearLayout detail = column();
        EditText payday = field(null, null, Integer.toString(now.monthly() && now.startDay() > 1 ? now.startDay() : 25), InputType.TYPE_CLASS_NUMBER);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            detail.removeAllViews();
            gap(detail, 12);
            switch (mode[0]) {
                case "Monthly from payday" -> {
                    label(detail, "Payday: day of the month (1 to 28)");
                    detail.addView(payday);
                    text(detail, "Paid on the 29th or later? Pick 28.", 13, p.muted(), false).setPadding(dp(4), 0, 0, 0);
                }
                case "Every week", "Every 2 weeks" -> {
                    label(detail, "Starts on");
                    detail.addView(dateChip(from, () -> { }), new LinearLayout.LayoutParams(-2, -2));
                }
                case "Custom" -> {
                    label(detail, "From");
                    detail.addView(dateChip(from, () -> { if (to[0].isBefore(from[0])) to[0] = from[0].plusDays(6); fill[0].run(); }),
                            new LinearLayout.LayoutParams(-2, -2));
                    gap(detail, 10);
                    label(detail, "To");
                    detail.addView(dateChip(to, () -> { }), new LinearLayout.LayoutParams(-2, -2));
                    text(detail, "The next period is the same length and starts the day after.", 13, p.muted(), false).setPadding(dp(4), dp(10), 0, 0);
                }
                default -> text(detail, "From the 1st to the last day of each month.", 13, p.muted(), false).setPadding(dp(4), 0, 0, 0);
            }
        };
        sheet.body.addView(chips(options, selected, choice -> { mode[0] = choice; fill[0].run(); }));
        sheet.body.addView(detail);
        fill[0].run();
        gap(sheet.body, 18);
        sheet.body.addView(pillButton("Save", true, () -> {
            Budget.Cycle cycle;
            switch (mode[0]) {
                case "Monthly from payday" -> {
                    Integer day = whole(payday, 1, 28, "Pick a day from 1 to 28");
                    if (day == null) return;
                    cycle = Budget.Cycle.month(day);
                }
                case "Every week" -> cycle = Budget.Cycle.days(from[0], 7);
                case "Every 2 weeks" -> cycle = Budget.Cycle.days(from[0], 14);
                case "Custom" -> {
                    long length = to[0].toEpochDay() - from[0].toEpochDay() + 1;
                    if (length < 3 || length > 92) { problem("That period won’t work", "Pick 3 days to 3 months."); return; }
                    cycle = Budget.Cycle.days(from[0], (int) length);
                }
                default -> cycle = Budget.Cycle.month(1);
            }
            int oldDays = now.at(today).days();
            Budgets.setCycle(this, cycle);
            budgetOffset = 0;
            budgetAnimated = null;
            sheet.dialog.dismiss();
            refreshAfterChange();
            Budget.Period fresh = cycle.at(today);
            int newDays = fresh.days();
            boolean resized = Math.abs(newDays - oldDays) * 5 > oldDays;
            if (resized && Budgets.planned(this, fresh) && !Budgets.plan(this, fresh).empty()) {
                Budget.Plan plan = Budgets.plan(this, fresh);
                Budget.Plan scaled = Budget.scale(plan, oldDays, newDays);
                confirmSheet("Fit your plan to " + newDays + " days?",
                        "Your plan was made for " + oldDays + " days: " + Money.format(plan.spending()) + " of spending. Scaled to the new period that’s "
                                + Money.format(scaled.spending()) + ", and each amount scales the same way. You can fine-tune it after.",
                        "Scale my plan", false, () -> {
                            Budgets.save(this, fresh, scaled);
                            refreshAfterChange();
                            toast("Plan scaled to " + fresh.label());
                        }, "Keep the amounts", () -> toast("This period: " + fresh.label()));
            } else {
                toast("This period: " + fresh.label());
            }
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (ledger.hasBudget()) {
            boolean off = Budgets.off(this);
            gap(sheet.body, 8);
            sheet.body.addView(pillButton(off ? "Turn budget back on" : "Pause budget", false, () -> {
                Budgets.setOff(this, !off);
                sheet.dialog.dismiss();
                refreshAfterChange();
                if (off) quiet("Budget is back on"); else toast("Budget paused. Your plans are kept.");
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            TextView pauseNote = text(sheet.body, "Pausing takes it off Home, the widget and payment notes.", 12, p.muted(), false);
            pauseNote.setGravity(Gravity.CENTER);
            pauseNote.setPadding(0, dp(10), 0, 0);
        }
        sheet.show();
    }

    private TextView dateChip(LocalDate[] date, Runnable onChange) {
        TextView chip = chip(date[0].format(DAY_YEAR), false);
        chip.setOnClickListener(view -> new DatePickerDialog(this, (picker, y, m, d) -> {
            date[0] = LocalDate.of(y, m + 1, d);
            chip.setText(date[0].format(DAY_YEAR));
            onChange.run();
        }, date[0].getYear(), date[0].getMonthValue() - 1, date[0].getDayOfMonth()).show());
        return chip;
    }

    /** On Home: what's left to spend, the pace, and the one thing to watch. Or an invitation to start. */
    private void budgetHomeCard(List<Entry> entries) {
        if (!ledger.hasBudget()) {
            if (prefs.getBoolean("budgetPromptDone", false) || entries.size() < 10) return;
            LinearLayout banner = card(content, p.surface(), 0);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            banner.setPadding(dp(18), dp(16), dp(8), dp(16));
            LinearLayout copy = column();
            text(copy, "Make a budget", 16, p.ink(), true);
            text(copy, "From what you usually spend, savings first", 14, p.muted(), false);
            banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = smallPill("Start", true);
            go.setOnClickListener(view -> { tab = TAB_BUDGET; render(false); });
            banner.addView(go);
            banner.addView(iconButton(R.drawable.ic_close, "Not now", p.muted(), () -> {
                prefs.edit().putBoolean("budgetPromptDone", true).apply();
                render(true);
            }));
            clickable(banner, () -> { tab = TAB_BUDGET; render(false); }, CARD);
            return;
        }
        if (Budgets.off(this)) return;
        Budget.Cycle cycle = Budgets.cycle(this);
        LocalDate today = Budgets.today();
        Budget.Period period = cycle.at(today);
        if (!Budgets.planned(this, period)) return;
        Budget.Plan plan = Budgets.plan(this, period);
        Budget.Actuals actual = Budget.actuals(entries, Budgets.deposits(ledger), period, NAIROBI);
        Budget.Overview look = Budget.overview(plan, actual, period, today);
        if (look.planned() <= 0) return;
        int color = switch (look.state()) {
            case OVER -> p.danger();
            case AHEAD -> FAST;
            default -> CALM;
        };
        FrameLayout card = new FrameLayout(this);
        Fill fill = new Fill(this, CARD, true);
        fill.setTrack(p.dark() ? p.surfaceAlt() : 0xff53627b);
        fill.setColor(color);
        fill.setLevel(look.left() < 0 ? 1f : look.left() / (float) look.planned(), false);
        card.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout copy = new LinearLayout(this);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(20), 0, dp(18), 0);
        LinearLayout words = column();
        TextView big = text(words, "", 30, Color.WHITE, false);
        big.setText(amount(whole(Math.abs(look.left())), ""));
        big.setShadowLayer(dp(5), 0, dp(1), 0x40000000);
        TextView sub = text(words, look.left() >= 0 ? "left to spend" : "over budget", 14, 0xf0ffffff, false);
        sub.setShadowLayer(dp(3), 0, 0, 0x40000000);
        copy.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView pill = text(null, look.daysLeft() == 1 ? "Last day" : look.daysLeft() + " days", 14, Color.WHITE, true);
        pill.setPadding(dp(14), dp(6), dp(14), dp(7));
        pill.setBackground(rounded(0x40000000, 0, 16));
        copy.addView(pill);
        card.addView(copy, new FrameLayout.LayoutParams(-1, -1));
        card.setContentDescription("Budget: " + Money.format(Math.abs(look.left())) + (look.left() >= 0 ? " left to spend" : " over budget"));
        clickable(card, () -> { tab = TAB_BUDGET; budgetOffset = 0; render(false); }, CARD);
        pressable(card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(104));
        params.bottomMargin = dp(10);
        content.addView(card, params);
    }

    // ---------------------------------------------------------------- analytics tab

    private void analyticsView(List<Entry> entries, SavingPlan plan) {
        YearMonth month = YearMonth.now(NAIROBI).minusMonths(monthOffset);
        boolean stepping = !searching();
        int oldest = oldestMonthOffset(entries);
        titleBar("Analytics", (searching() ? "All months" : month.format(MONTH)) + (ALL.equals(source) ? "" : " · " + source), () -> pickMonth(entries),
                stepping && monthOffset < oldest ? () -> showMonth(monthOffset + 1) : null,
                stepping && monthOffset > 0 ? () -> showMonth(monthOffset - 1) : null,
                glassButton(R.drawable.ic_search, searchOpen ? "Close search" : "Search", () -> {
                    searchOpen = !searchOpen;
                    focusSearch = searchOpen;
                    if (!searchOpen) query = "";
                    render(true);
                }),
                glassButton(R.drawable.ic_calendar, "Choose month", () -> pickMonth(entries)));
        if (searchOpen || !query.isEmpty()) content.addView(searchField());

        Set<String> sources = entries.stream().map(Entry::source).collect(Collectors.toCollection(LinkedHashSet::new));
        if (sources.size() > 1 || !ALL.equals(source)) {
            HorizontalScrollView strip = new HorizontalScrollView(this);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            strip.addView(chips);
            List<String> options = new ArrayList<>();
            options.add(ALL);
            List<String> order = new ArrayList<>();
            order.add("M-PESA");
            order.addAll(Accounts.banks(this));
            order.add("Cash");
            for (String account : sources) if (!order.contains(account)) order.add(account);
            for (String account : order) if (sources.contains(account)) options.add(account);
            for (String option : options) {
                TextView chip = chip(option, option.equals(source));
                chip.setOnClickListener(view -> { source = option; category = null; payee = null; limit = 60; render(true); });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
                params.setMarginEnd(dp(8));
                chips.addView(chip, params);
            }
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, -2);
            stripParams.bottomMargin = dp(12);
            content.addView(strip, stripParams);
        }

        if (searching()) {
            // Results go straight under the search box; the charts would push them off screen.
            listHost = column();
            content.addView(listHost);
            renderList(searchPool(entries), plan, ledger.reviewed(), month);
            return;
        }

        List<Entry> inMonth = inMonth(entries, month, source);
        YearMonth previousMonth = month.minusMonths(1);
        List<Entry> lastMonth = inMonth(entries, previousMonth, source);
        Flow now = flow(inMonth, plan);
        cashFlowCard(month, previousMonth, now, lastMonth, plan);
        trendCard(entries, month);

        gap(content, 18);
        content.addView(segmented(new String[]{"Money out", "Money in"}, incomeMode ? 1 : 0, index -> {
            incomeMode = index == 1; category = null; payee = null; limit = 60; render(true);
        }));

        Map<String, Long> groups = new LinkedHashMap<>();
        Map<String, Long> previous = new HashMap<>();
        long total = 0;
        for (Entry entry : inMonth) {
            if (incomeMode ? inflow(entry) : entry.kind().equals("expense")) {
                groups.merge(incomeMode ? entry.merchant() : entry.category(), entry.cents(), Long::sum);
                total += entry.cents();
            }
        }
        for (Entry entry : lastMonth) {
            if (incomeMode ? inflow(entry) : entry.kind().equals("expense")) {
                previous.merge(incomeMode ? entry.merchant() : entry.category(), entry.cents(), Long::sum);
            }
        }
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(groups.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        List<Donut.Slice> slices = new ArrayList<>();
        long others = 0;
        for (int i = 0; i < sorted.size(); i++) {
            Map.Entry<String, Long> item = sorted.get(i);
            if (incomeMode && i >= 5) { others += item.getValue(); continue; }
            slices.add(new Donut.Slice(item.getKey(), item.getValue(), sliceColor(item.getKey(), i)));
        }
        if (others > 0) slices.add(new Donut.Slice(OTHERS, others, 0xff6e6e73));
        String selectedName = incomeMode ? payee : category;
        int selectedSlice = -1;
        for (int i = 0; i < slices.size(); i++) if (slices.get(i).name().equals(selectedName)) selectedSlice = i;

        String key = month + "|" + source + "|" + incomeMode;
        boolean animate = !key.equals(animatedKey);
        animatedKey = key;
        int size = Math.min(dp(248), getResources().getDisplayMetrics().widthPixels - dp(110));
        FrameLayout chart = new FrameLayout(this);
        Donut donut = new Donut(this, slices, selectedSlice, dp(28), animate);
        donut.setContentDescription((incomeMode ? "Money in" : "Spending") + " by "
                + (incomeMode ? "payer" : "category") + ". Tap a segment to filter.");
        donut.setOnSliceTap(index -> {
            String name = slices.get(index).name();
            if (incomeMode) togglePayee(name); else toggleCategory(name);
        });
        chart.addView(donut, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        LinearLayout center = column();
        center.setGravity(Gravity.CENTER);
        TextView totalText = text(center, "", 30, p.ink(), false);
        totalText.setText(amount(whole(selectedSlice >= 0 ? slices.get(selectedSlice).value() : total), ""));
        totalText.setGravity(Gravity.CENTER);
        totalText.setMaxLines(1);
        TextView caption = text(center, selectedSlice >= 0 ? Names.pretty(selectedName)
                : (incomeMode ? "came in during " : "spent in ") + month.format(MONTH_NAME), 14, p.muted(), false);
        caption.setGravity(Gravity.CENTER);
        caption.setMaxLines(1);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        chart.addView(center, new FrameLayout.LayoutParams(size - dp(80), -2, Gravity.CENTER));
        LinearLayout.LayoutParams chartParams = new LinearLayout.LayoutParams(-1, size);
        chartParams.topMargin = dp(24);
        chartParams.bottomMargin = dp(20);
        content.addView(chart, chartParams);

        if (sorted.isEmpty()) {
            TextView none = text(content, incomeMode ? "No money came in this month." : "No spending this month.", 15, p.muted(), false);
            none.setGravity(Gravity.CENTER);
        } else {
            LinearLayout list = card(content, p.surface(), 0);
            list.setPadding(dp(6), dp(6), dp(6), dp(6));
            int limitRows = showAllGroups ? sorted.size() : Math.min(6, sorted.size());
            for (int i = 0; i < limitRows; i++) {
                Map.Entry<String, Long> item = sorted.get(i);
                String name = item.getKey();
                boolean selected = name.equals(selectedName);
                String detail = percent(item.getValue(), total) + (incomeMode ? " of money in" : " of spending");
                String change = previous.isEmpty() ? null : change(item.getValue(), previous.get(name), previousMonth, !incomeMode);
                breakdownRow(list, Names.pretty(name), sliceColor(name, i), item.getValue(), item.getValue() / (float) total,
                        detail, change, !incomeMode, selected, () -> { if (incomeMode) togglePayee(name); else toggleCategory(name); });
            }
            if (sorted.size() > 6) {
                TextView more = text(list, showAllGroups ? "Show fewer" : "Show all " + sorted.size(), 15, p.ink(), false);
                more.setGravity(Gravity.CENTER);
                more.setPadding(0, dp(12), 0, dp(10));
                clickable(more, () -> { showAllGroups = !showAllGroups; render(true); }, 18);
            }
        }

        if (!incomeMode) topPayees(inMonth);
        byAccount(inMonth);

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(0, dp(26), 0, dp(12));
        String filter = category != null ? Names.pretty(category) : payee != null ? Names.pretty(payee) : null;
        TextView headingText = text(null, filter == null ? "Transactions" : filter, 24, p.ink(), false);
        headingText.setSingleLine();
        headingText.setEllipsize(TextUtils.TruncateAt.END);
        heading.addView(headingText, new LinearLayout.LayoutParams(0, -2, 1));
        if (filter != null) {
            TextView clear = smallPill("Show all", false);
            clear.setOnClickListener(view -> { category = null; payee = null; render(true); });
            heading.addView(clear);
        }
        content.addView(heading);
        listHost = column();
        content.addView(listHost);
        renderList(inMonth, plan, ledger.reviewed(), month);
    }

    private boolean showAllGroups;

    /** A month's money, split the way people think about it. */
    private record Flow(long in, long out, long fees, long moved, long saved) {
        long net() { return in - out - fees; }
    }

    private Flow flow(List<Entry> entries, SavingPlan plan) {
        long in = 0, out = 0, fees = 0, moved = 0, saved = 0;
        Set<String> mpesa = new HashSet<>();
        for (Entry entry : entries) if (entry.source().equals("M-PESA")) mpesa.add(entry.reference());
        for (Entry entry : entries) {
            // A bank-to-M-PESA move shows up twice (bank alert and M-PESA receipt); count it once.
            if (!entry.source().equals("M-PESA") && entry.kind().equals("transfer") && mpesa.contains(entry.reference())) continue;
            fees += entry.feeCents();
            saved += plan.contribution(entry);
            switch (entry.kind()) {
                case "income" -> in += entry.cents();
                case "expense" -> out += entry.cents();
                // A reversed payment and its refund cancel out: neither is money in or out.
                case "reversal" -> { }
                default -> moved += entry.cents();
            }
        }
        return new Flow(in, out, fees, moved, saved);
    }

    /**
     * The month in one look: what you kept or overspent, money in against money out, and three
     * plain answers: what a day costs, where the month is heading, and how it compares with the
     * same days last month.
     */
    private void cashFlowCard(YearMonth month, YearMonth previousMonth, Flow now, List<Entry> lastMonth, SavingPlan plan) {
        LinearLayout card = card(content, p.surface(), 0);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        boolean current = month.equals(YearMonth.now(NAIROBI));
        int day = current ? LocalDate.now(NAIROBI).getDayOfMonth() : month.lengthOfMonth();
        long out = now.out() + now.fees();
        long net = now.in() - out;

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(null, "Cash flow", 15, p.muted(), false), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(text(null, current ? month.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)) + " 1–" + day + ", so far"
                : month.format(MONTH), 13, p.muted(), false));
        card.addView(top);
        TextView headline = text(card, "", 34, p.ink(), false);
        headline.setText(amount(whole(Math.abs(net)), ""));
        headline.setPadding(0, dp(4), 0, 0);
        String verdict = now.in() == 0 && out == 0 ? "Nothing in or out yet"
                : net > 0 ? "You kept " + Money.format(whole(net)) + " of what came in"
                : net < 0 ? "You spent " + Money.format(whole(-net)) + " more than came in"
                : "Exactly what came in went out";
        text(card, verdict, 14, net > 0 ? p.positive() : net < 0 ? p.warn() : p.muted(), false);
        gap(card, 16);

        long max = Math.max(1, Math.max(now.in(), out));
        flowRow(card, true, "Money in", now.in(), now.in() / (float) max, p.positive());
        gap(card, 12);
        flowRow(card, false, "Money out", out, out / (float) max, p.dark() ? 0xffe8e8ed : 0xff535d70);
        gap(card, 16);

        // Three short answers, each a fair comparison. Plain columns split by hairlines: boxes
        // inside the card would be a card within a card.
        View rule = new View(this);
        rule.setBackgroundColor(p.faint());
        LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(-1, hair());
        ruleParams.bottomMargin = dp(14);
        card.addView(rule, ruleParams);
        LinearLayout tiles = new LinearLayout(this);
        long daily = day > 0 ? now.out() / day : 0;
        cashTile(tiles, "A day", compact(daily), "average", 0);
        if (current && day < month.lengthOfMonth() && now.out() > 0) {
            cashTile(tiles, "On pace for", compact(daily * month.lengthOfMonth()), "this month", 0);
        } else {
            cashTile(tiles, "Spent", compact(now.out()), "in total", 0);
        }
        long sameDays = 0;
        for (Entry entry : lastMonth) {
            if (!entry.kind().equals("expense")) continue;
            if (Instant.ofEpochMilli(entry.time()).atZone(NAIROBI).getDayOfMonth() <= day) sameDays += entry.cents();
        }
        String vs = "vs " + previousMonth.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH));
        if (sameDays > 0 && now.out() > 0) {
            long pct = Math.round((now.out() - sameDays) * 100.0 / sameDays);
            String shown = pct == 0 ? "Same" : (pct > 0 ? "↑ " : "↓ ") + Math.min(999, Math.abs(pct)) + "%";
            cashTile(tiles, vs, shown, current ? "same days" : "whole month", pct > 0 ? p.warn() : pct < 0 ? p.positive() : p.ink());
        } else if (current) {
            int left = month.lengthOfMonth() - day;
            cashTile(tiles, "Days left", Integer.toString(left), left == 1 ? "day" : "days", 0);
        } else {
            cashTile(tiles, "To " + fund(), compact(now.saved()), "set aside", 0);
        }
        card.addView(tiles);

        // The rest, as one quiet footnote.
        List<String> notes = new ArrayList<>();
        if (now.fees() > 0) notes.add(Money.format(whole(now.fees())) + " in fees");
        if (now.saved() > 0) notes.add(Money.format(whole(now.saved())) + " to " + fund());
        if (now.moved() > 0) notes.add(Money.format(whole(now.moved())) + " moved between accounts");
        if (!notes.isEmpty()) {
            TextView foot = text(card, String.join("  ·  ", notes), 12, p.muted(), false);
            foot.setPadding(0, dp(14), 0, 0);
        }
    }

    /** Short amounts for small tiles: KSh 950, KSh 14.7K, KSh 1.2M. */
    private static String compact(long cents) {
        long shillings = Math.round(cents / 100.0);
        if (shillings < 10_000) return Money.format(shillings * 100);
        if (shillings < 1_000_000) return String.format(Locale.ENGLISH, "KSh %.1fK", shillings / 1000.0).replace(".0K", "K");
        return String.format(Locale.ENGLISH, "KSh %.1fM", shillings / 1_000_000.0).replace(".0M", "M");
    }

    private static long whole(long cents) {
        return Math.round(cents / 100.0) * 100;
    }

    /** Money in or out: an arrow, the amount, and a bar. Tapping shows that side's breakdown below. */
    private void flowRow(LinearLayout parent, boolean in, String label, long cents, float fraction, int color) {
        LinearLayout block = column();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_arrow_up_right);
        arrow.setImageTintList(ColorStateList.valueOf(color));
        if (in) arrow.setRotation(180f);
        arrow.setPadding(dp(4), dp(4), dp(4), dp(4));
        arrow.setBackground(oval((color & 0x00ffffff) | 0x26000000));
        LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(dp(26), dp(26));
        arrowParams.setMarginEnd(dp(10));
        row.addView(arrow, arrowParams);
        row.addView(text(null, label, 15, p.ink(), false), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(null, Money.format(whole(cents)), 16, p.ink(), true));
        block.addView(row);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
        barParams.topMargin = dp(8);
        barParams.setMarginStart(dp(36));
        block.addView(bar(cents == 0 ? 0 : fraction, color, 0x1fffffff), barParams);
        block.setContentDescription(label + ", " + Money.format(cents) + ". Tap to see the breakdown.");
        clickable(block, () -> {
            if (incomeMode == in) return;
            buzz(block, HapticFeedbackConstants.CLOCK_TICK);
            incomeMode = in; category = null; payee = null; limit = 60;
            render(true);
        }, 14);
        parent.addView(block);
    }

    private void cashTile(LinearLayout parent, String label, String value, String note, int valueColor) {
        if (parent.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(0x1fffffff);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(hair(), -1);
            line.topMargin = dp(2);
            line.bottomMargin = dp(2);
            parent.addView(divider, line);
        }
        LinearLayout tile = column();
        tile.setPadding(parent.getChildCount() > 0 ? dp(14) : 0, 0, dp(8), 0);
        TextView top = text(tile, label, 12, p.muted(), false);
        top.setSingleLine();
        TextView amount = text(tile, value, 15, valueColor == 0 ? p.ink() : valueColor, true);
        amount.setSingleLine();
        amount.setEllipsize(TextUtils.TruncateAt.END);
        if (note != null) text(tile, note, 11, p.muted(), false).setSingleLine();
        parent.addView(tile, new LinearLayout.LayoutParams(0, -2, 1));
    }




    private void trendCard(List<Entry> entries, YearMonth selectedMonth) {
        YearMonth current = YearMonth.now(NAIROBI);
        YearMonth last = selectedMonth.isBefore(current.minusMonths(5)) ? selectedMonth.plusMonths(5) : current;
        List<TrendChart.Point> points = new ArrayList<>();
        List<YearMonth> months = new ArrayList<>();
        DateTimeFormatter shortMonth = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);
        for (int i = 5; i >= 0; i--) {
            YearMonth m = last.minusMonths(i);
            long in = 0, out = 0;
            for (Entry entry : inMonth(entries, m, source)) {
                if (inflow(entry)) in += entry.cents();
                else if (entry.kind().equals("expense")) out += entry.cents() + entry.feeCents();
            }
            months.add(m);
            points.add(new TrendChart.Point(m.format(shortMonth), in, out));
        }
        LinearLayout card = card(content, p.surface(), 0);
        card.setPadding(dp(20), dp(16), dp(20), dp(12));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(null, "Last 6 months", 16, p.ink(), true), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(legendDot("In", p.positive()));
        top.addView(legendDot("Out", p.dark() ? 0xffe8e8ed : 0xff535d70));
        card.addView(top);
        TrendChart chart = new TrendChart(this, points, months.indexOf(selectedMonth), p.positive(), p.dark() ? 0xffe8e8ed : 0xff535d70, p.muted());
        chart.setContentDescription("Money in and out for the last six months. Tap a month to see it.");
        chart.setOnPick(index -> {
            buzz(chart, HapticFeedbackConstants.CLOCK_TICK);
            monthOffset = (int) java.time.temporal.ChronoUnit.MONTHS.between(months.get(index), current);
            category = null; payee = null; limit = 60;
            render(true);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(132));
        params.topMargin = dp(10);
        card.addView(chart, params);
    }

    private View legendDot(String label, int color) {
        LinearLayout item = new LinearLayout(this);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), 0, 0, 0);
        View dot = new View(this);
        dot.setBackground(oval(color));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotParams.setMarginEnd(dp(6));
        item.addView(dot, dotParams);
        item.addView(text(null, label, 13, p.muted(), false));
        return item;
    }

    private void topPayees(List<Entry> inMonth) {
        Map<String, long[]> payees = new LinkedHashMap<>();
        Map<String, String> categoryOf = new HashMap<>();
        for (Entry entry : inMonth) {
            if (!entry.kind().equals("expense")) continue;
            long[] totals = payees.computeIfAbsent(entry.merchant(), k -> new long[2]);
            totals[0] += entry.cents();
            totals[1]++;
            categoryOf.putIfAbsent(entry.merchant(), entry.category());
        }
        if (payees.size() < 2) return;
        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(payees.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        long biggest = sorted.get(0).getValue()[0];
        sectionTitle("Top payees", null, null);
        LinearLayout list = card(content, p.surface(), 0);
        list.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (Map.Entry<String, long[]> item : sorted.subList(0, Math.min(5, sorted.size()))) {
            String name = item.getKey();
            long count = item.getValue()[1];
            String cat = categoryOf.get(name);
            breakdownRow(list, Names.pretty(name), p.tint(cat), item.getValue()[0], item.getValue()[0] / (float) biggest,
                    (count == 1 ? "1 payment" : count + " payments") + " · " + cat, null, true,
                    name.equals(payee), false, () -> togglePayee(name));
        }
    }

    private void byAccount(List<Entry> inMonth) {
        if (!ALL.equals(source)) return;
        Map<String, Long> accounts = new LinkedHashMap<>();
        for (Entry entry : inMonth) {
            if (incomeMode ? inflow(entry) : entry.kind().equals("expense")) accounts.merge(entry.source(), entry.cents(), Long::sum);
        }
        if (accounts.size() < 2) return;
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(accounts.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        long total = 0;
        for (Map.Entry<String, Long> item : sorted) total += item.getValue();
        sectionTitle(incomeMode ? "Into which account" : "From which account", null, null);
        LinearLayout list = card(content, p.surface(), 0);
        list.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < sorted.size(); i++) {
            Map.Entry<String, Long> item = sorted.get(i);
            String account = item.getKey();
            breakdownRow(list, account, p.readable(Palette.SERIES[i % Palette.SERIES.length]), item.getValue(), item.getValue() / (float) total,
                    percent(item.getValue(), total), null, true, false, () -> { source = account; category = null; payee = null; render(true); });
        }
    }

    /** One line of a breakdown: name and amount, its share, how it moved since last month, and a bar. */
    private void breakdownRow(LinearLayout parent, String name, int color, long cents, float fraction, String detail,
                              String change, boolean spending, boolean selected, Runnable onClick) {
        breakdownRow(parent, name, color, cents, fraction, detail, change, spending, selected, true, onClick);
    }

    private void breakdownRow(LinearLayout parent, String name, int color, long cents, float fraction, String detail,
                              String change, boolean spending, boolean selected, boolean withBar, Runnable onClick) {
        LinearLayout row = column();
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (selected) row.setBackground(rounded(p.surfaceAlt(), 0, 20));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(mark(name, color, 22), 0);
        ((LinearLayout.LayoutParams) top.getChildAt(0).getLayoutParams()).setMarginEnd(dp(12));
        TextView label = text(null, name, 16, p.ink(), false);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(text(null, Money.format(whole(cents)), 16, p.ink(), true));
        row.addView(top);
        LinearLayout second = new LinearLayout(this);
        second.setPadding(dp(34), dp(3), 0, withBar ? dp(8) : 0);
        TextView detailText = text(null, detail, 13, p.muted(), false);
        detailText.setSingleLine();
        detailText.setEllipsize(TextUtils.TruncateAt.END);
        second.addView(detailText, new LinearLayout.LayoutParams(0, -2, 1));
        if (change != null) {
            boolean up = change.startsWith("↑");
            int tone = change.startsWith("New") ? p.muted() : (up == spending ? p.warn() : p.positive());
            second.addView(text(null, change, 13, tone, false));
        }
        row.addView(second);
        if (withBar) {
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(4));
            barParams.setMarginStart(dp(34));
            row.addView(bar(fraction, color, 0x14ffffff), barParams);
        }
        row.setContentDescription(name + ", " + Money.format(cents) + ", " + detail + (change == null ? "" : ", " + change));
        clickable(row, onClick, 20);
        parent.addView(row);
    }

    /**
     * What stands beside a name in a list: an institution's own logo, a category's icon in its
     * colour, or a plain dot of {@code color}.
     */
    private View mark(String name, int color, int sizeDp) {
        int logo = Icons.logo(name);
        if (logo != 0) {
            ImageView view = new ImageView(this);
            view.setImageDrawable(Icons.round(this, logo));
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
            return view;
        }
        if (CustomCategories.exists(this, name) || Categories.UNCATEGORIZED.equals(name)) {
            ImageView view = new ImageView(this);
            view.setImageResource(Icons.category(name));
            view.setImageTintList(ColorStateList.valueOf(color));
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
            return view;
        }
        View dot = new View(this);
        dot.setBackground(oval(color));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(10), dp(10));
        int margin = (sizeDp - 10) / 2;
        params.setMarginStart(dp(margin));
        params.setMarginEnd(dp(margin));
        dot.setLayoutParams(params);
        return dot;
    }

    /** Puts an institution's logo at the start of a settings row. */
    private void withLogo(LinearLayout row, String name) {
        if (Icons.logo(name) == 0) return;
        View logo = mark(name, 0, 34);
        ((LinearLayout.LayoutParams) logo.getLayoutParams()).setMarginEnd(dp(14));
        row.addView(logo, 0);
    }

    private static String percent(long part, long whole) {
        if (whole <= 0) return "0%";
        long pct = Math.round(part * 100.0 / whole);
        return (pct == 0 && part > 0 ? "<1" : Long.toString(pct)) + "%";
    }

    /** "↑ 24% vs Oct", or "New" when there was none last month. */
    private static String change(long now, Long before, YearMonth previousMonth, boolean spending) {
        String vs = " vs " + previousMonth.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH));
        if (before == null || before == 0) return "New";
        long pct = Math.round((now - before) * 100.0 / before);
        if (pct == 0) return "Same" + vs;
        return (pct > 0 ? "↑ " : "↓ ") + Math.abs(pct) + "%" + vs;
    }

    private int sliceColor(String name, int index) {
        return incomeMode ? p.readable(Palette.SERIES[index % Palette.SERIES.length]) : p.tint(name);
    }

    private void toggleCategory(String name) {
        if (OTHERS.equals(name)) return;
        buzz(content, HapticFeedbackConstants.CLOCK_TICK);
        category = name.equals(category) ? null : name;
        payee = null;
        limit = 60;
        render(true);
    }

    private void togglePayee(String name) {
        if (OTHERS.equals(name)) return;
        buzz(content, HapticFeedbackConstants.CLOCK_TICK);
        payee = name.equals(payee) ? null : name;
        category = null;
        limit = 60;
        render(true);
    }

    /** How many months back the first transaction is, and at least one so last month is there to look at. */
    private static int oldestMonthOffset(List<Entry> entries) {
        YearMonth now = YearMonth.now(NAIROBI);
        if (entries.isEmpty()) return 1;
        YearMonth first = YearMonth.from(Instant.ofEpochMilli(entries.get(entries.size() - 1).time()).atZone(NAIROBI));
        return (int) Math.min(119, Math.max(1, java.time.temporal.ChronoUnit.MONTHS.between(first, now)));
    }

    private void showMonth(int offset) {
        monthOffset = offset; category = null; payee = null; limit = 60;
        render(true);
    }

    private void pickMonth(List<Entry> entries) {
        YearMonth now = YearMonth.now(NAIROBI);
        YearMonth earliest = now;
        for (Entry entry : entries) {
            YearMonth candidate=YearMonth.from(Instant.ofEpochMilli(entry.time()).atZone(NAIROBI));
            if(candidate.isBefore(earliest)) earliest=candidate;
        }
        // Keep the existing ten-year limit and a previous-month choice for a new ledger.
        if(!earliest.isBefore(now)) earliest=now.minusMonths(1);
        if(earliest.isBefore(now.minusMonths(119))) earliest=now.minusMonths(119);
        final YearMonth first=earliest;
        final YearMonth selected=now.minusMonths(Math.min(monthOffset, java.time.temporal.ChronoUnit.MONTHS.between(first,now)));
        Sheet sheet=new Sheet("Choose a month");
        TextView hint=text(sheet.body,"Browse by year, then tap a month.",14,p.muted(),false);
        hint.setPadding(0,0,0,dp(16));
        LinearLayout navigation=new LinearLayout(this);navigation.setGravity(Gravity.CENTER_VERTICAL);
        final int[] year={selected.getYear()};final Runnable[] draw={null};
        View previous=iconButton(R.drawable.ic_chevron_left,"Previous year",()->{year[0]--;draw[0].run();});
        View next=iconButton(R.drawable.ic_chevron_right,"Next year",()->{year[0]++;draw[0].run();});
        TextView yearLabel=text(null,"",24,p.ink(),true);yearLabel.setGravity(Gravity.CENTER);
        yearLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        navigation.addView(previous,new LinearLayout.LayoutParams(dp(48),dp(48)));
        navigation.addView(yearLabel,new LinearLayout.LayoutParams(0,dp(48),1));
        navigation.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));
        sheet.body.addView(navigation);gap(sheet.body,16);
        LinearLayout grid=column();sheet.body.addView(grid);
        draw[0]=()->{
            yearLabel.setText(Integer.toString(year[0]));grid.removeAllViews();
            previous.setEnabled(year[0]>first.getYear());previous.setAlpha(previous.isEnabled()?1f:.25f);
            next.setEnabled(year[0]<now.getYear());next.setAlpha(next.isEnabled()?1f:.25f);
            for(int r=0;r<4;r++) {
                LinearLayout line=new LinearLayout(this);
                for(int col=0;col<3;col++) {
                    YearMonth month=YearMonth.of(year[0],r*3+col+1);
                    boolean available=!month.isBefore(first)&&!month.isAfter(now);
                    boolean chosen=month.equals(selected);
                    TextView cell=text(null,month.format(DateTimeFormatter.ofPattern("MMM",Locale.ENGLISH)),16,chosen?p.onPrimary():available?p.ink():p.muted(),chosen);
                    cell.setGravity(Gravity.CENTER);cell.setMinHeight(dp(52));cell.setPadding(dp(4),dp(12),dp(4),dp(12));
                    cell.setBackground(rounded(chosen?p.primary():Color.TRANSPARENT,0,14));
                    cell.setSelected(chosen);cell.setEnabled(available);cell.setAlpha(available?1f:.35f);
                    cell.setContentDescription(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.ENGLISH))+(chosen?", selected":"")+(available?"":", unavailable"));
                    if(available) {
                        cell.setFocusable(true);
                        cell.setForeground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),null,rounded(Color.WHITE,0,14)));
                        cell.setOnClickListener(v->{sheet.dialog.dismiss();monthOffset=(int)java.time.temporal.ChronoUnit.MONTHS.between(month,now);category=null;payee=null;limit=60;render(false);});
                    }
                    LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);params.setMargins(dp(3),dp(3),dp(3),dp(3));line.addView(cell,params);
                }
                grid.addView(line);
            }
        };
        draw[0].run();sheet.show();
    }

    private List<Entry> inMonth(List<Entry> entries, YearMonth month, String account) {
        long from = month.atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long to = month.plusMonths(1).atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        return entries.stream()
                .filter(entry -> entry.time() >= from && entry.time() < to)
                .filter(entry -> ALL.equals(account) || entry.source().equals(account))
                .collect(Collectors.toList());
    }

    private static boolean inflow(Entry entry) {
        return entry.kind().equals("income");
    }

    private View searchField() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(rounded(p.surface(), 0, 24));
        box.setPadding(dp(16), 0, dp(4), 0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_search);
        icon.setImageTintList(ColorStateList.valueOf(p.muted()));
        box.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        EditText input = new EditText(this);
        input.setHint("Search payees, amounts, codes");
        input.setHintTextColor(p.muted());
        input.setTextColor(p.ink());
        input.setTextSize(16);
        input.setBackground(null);
        input.setSingleLine();
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        // Results update as you type, so the search key just puts the keyboard away to show them.
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(view.getWindowToken(), 0);
            view.clearFocus();
            return true;
        });
        input.setText(query);
        input.setPadding(dp(10), dp(14), dp(10), dp(14));
        box.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        View clear = iconButton(R.drawable.ic_close, "Clear search", p.muted(), () -> input.setText(""));
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        box.addView(clear);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                limit = 60;
                refreshList();
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        box.setLayoutParams(params);
        if (focusSearch) input.post(() -> {
            focusSearch = false;
            input.requestFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(input, 0);
        });
        return box;
    }

    private boolean searching() {
        return searchOpen || !query.isEmpty();
    }

    /** Search looks through every month, in and out, on the chosen account. */
    private List<Entry> searchPool(List<Entry> entries) {
        return entries.stream().filter(entry -> ALL.equals(source) || entry.source().equals(source))
                .collect(Collectors.toList());
    }

    private void refreshList() {
        if (listHost == null) return;
        YearMonth month = YearMonth.now(NAIROBI).minusMonths(monthOffset);
        List<Entry> pool = searching() ? searchPool(ledger.entries()) : inMonth(ledger.entries(), month, source);
        renderList(pool, SavingPlan.load(this), ledger.reviewed(), month);
    }

    /**
     * Whether a search finds a payment: by payee, category, type, account or code, or by amount.
     * "500", "KSh 1,500" or "99.50" find payments of that amount; a part such as "15" finds those
     * starting with it, as you type.
     */
    private static boolean matches(Entry entry, String needle) {
        if (needle.isEmpty()) return true;
        String category = entry.kind().equals("expense") ? entry.category() : typeName(entry.kind());
        for (String text : new String[]{entry.merchant(), Names.pretty(entry.merchant()), category, entry.source(), entry.reference()}) {
            if (text.toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        String typed = needle.replaceFirst("^(?:ksh|kes)\\.?\\s*", "").replace(",", "").trim();
        if (!typed.matches("\\d{1,9}(?:\\.\\d{0,2})?")) return false;
        String shillings = Long.toString(entry.cents() / 100);
        if (!typed.contains(".")) return shillings.startsWith(typed);
        String[] parts = typed.split("\\.", -1);
        if (!parts[0].equals(shillings)) return false;
        String cents = String.format(Locale.ROOT, "%02d", entry.cents() % 100);
        return cents.startsWith(parts[1]);
    }

    private void renderList(List<Entry> inMonth, SavingPlan plan, Set<String> reviewed, YearMonth month) {
        listHost.removeAllViews();
        String needle = query.toLowerCase(Locale.ROOT);
        boolean searching = searching();
        List<Entry> visible = inMonth.stream()
                .filter(entry -> searching || incomeMode == inflow(entry))
                .filter(entry -> searching || category == null || (entry.kind().equals("expense") && entry.category().equals(category)))
                .filter(entry -> searching || payee == null || entry.merchant().equals(payee))
                .filter(entry -> matches(entry, needle))
                .collect(Collectors.toList());
        if (visible.isEmpty()) {
            boolean anything = !ledger.entries().isEmpty();
            emptyCard(listHost, !needle.isEmpty() ? "No matches for “" + query + "”"
                            : anything ? "Nothing here for " + month.format(MONTH) : "No transactions yet",
                    searching ? "Search covers every month. Try another word or account."
                            : anything ? "Try another month, account or search." : "Pay with M-PESA as usual and Rill picks up the receipt.");
            return;
        }
        LocalDate today = LocalDate.now(NAIROBI);
        LocalDate currentDay = null;
        LinearLayout dayGroup = null;
        Map<LocalDate, Long> totals = new LinkedHashMap<>();
        if (!needle.isEmpty()) {
            TextView found = text(listHost, visible.size() == 1 ? "1 result" : visible.size() + " results", 14, p.muted(), false);
            found.setPadding(dp(6), 0, dp(6), dp(4));
        }
        for (Entry entry : visible) {
            if (searching) break;  // in and out are mixed, so a day total means nothing
            boolean counts = incomeMode ? inflow(entry) : entry.kind().equals("expense") || entry.kind().equals("cash");
            if (counts) totals.merge(Instant.ofEpochMilli(entry.time()).atZone(NAIROBI).toLocalDate(), entry.cents(), Long::sum);
        }
        for (Entry entry : visible.subList(0, Math.min(visible.size(), limit))) {
            LocalDate day = Instant.ofEpochMilli(entry.time()).atZone(NAIROBI).toLocalDate();
            if (!day.equals(currentDay)) {
                currentDay = day;
                String label = dayLabel(day, today);
                LinearLayout dayRow = new LinearLayout(this);
                dayRow.setPadding(dp(6), listHost.getChildCount() == 0 ? 0 : dp(14), dp(6), dp(8));
                dayRow.addView(text(null, label, 14, p.muted(), false), new LinearLayout.LayoutParams(0, -2, 1));
                Long total = totals.get(day);
                if (total != null && total > 0) dayRow.addView(text(null, (incomeMode ? "+" : "−") + Money.format(total), 14, p.muted(), false));
                listHost.addView(dayRow);
                dayGroup = txGroup(listHost);
            }
            addTx(dayGroup, txRow(entry, plan, needsReview(entry, reviewed), false));
        }
        if (visible.size() > limit) {
            TextView more = pillButton("Show " + Math.min(60, visible.size() - limit) + " more", false, () -> { limit += 60; refreshList(); });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(BUTTON));
            params.topMargin = dp(6);
            listHost.addView(more, params);
        }
    }

    /** "28 Nov", or "28 Nov 2025" when it isn't this year. */
    private static String shortDate(long time) {
        Instant at = Instant.ofEpochMilli(time);
        return at.atZone(NAIROBI).getYear() == LocalDate.now(NAIROBI).getYear() ? SHORT.format(at) : SHORT_YEAR.format(at);
    }

    private static String dayLabel(LocalDate day, LocalDate today) {
        return day.equals(today) ? "Today" : day.equals(today.minusDays(1)) ? "Yesterday"
                : day.getYear() == today.getYear() ? day.format(DAY) : day.format(DAY_YEAR);
    }

    /**
     * When a row on its own: today and yesterday with the time, older ones by date, since a time
     * alone reads as today. Rows under a day heading show just the time.
     */
    private static String when(long time, boolean withDay) {
        Instant at = Instant.ofEpochMilli(time);
        if (!withDay) return TIME.format(at);
        LocalDate today = LocalDate.now(NAIROBI);
        LocalDate day = at.atZone(NAIROBI).toLocalDate();
        if (day.equals(today)) return TIME.format(at);
        if (day.equals(today.minusDays(1))) return "Yesterday " + TIME.format(at);
        return shortDate(time);
    }

    /** {@code withDay}: the row isn't under a day heading, so it says which day. */
    private View txRow(Entry entry, SavingPlan plan, boolean review, boolean withDay) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(74));
        row.setPadding(dp(16), dp(12), dp(18), dp(12));

        String kind = entry.kind();
        boolean inflow = inflow(entry);
        int tint = kind.equals("expense") ? p.tint(entry.category()) : inflow ? p.positive() : 0xff48484a;
        row.addView(avatar(entry, tint), avatarParams());

        LinearLayout middle = column();
        TextView merchant = text(middle, Names.pretty(entry.merchant()), 16, p.ink(), true);
        merchant.setSingleLine();
        merchant.setEllipsize(TextUtils.TruncateAt.END);
        String label = kind.equals("expense") ? entry.category() : typeName(kind);
        Ledger.Extra about = extras.get(entry.source() + ":" + entry.reference());
        String where = (entry.source().equals("M-PESA") ? "" : " · " + entry.source())
                + (about != null && about.account() != null ? " " + about.account() : "")
                + (about != null && about.original() != null ? " · " + about.original() : "");
        TextView sub = text(middle, label + where + " · " + when(entry.time(), withDay), 14, p.muted(), false);
        sub.setSingleLine();
        sub.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout right = column();
        right.setGravity(Gravity.END);
        String sign = inflow || kind.equals("withdrawal") || kind.equals("loan") ? "+"
                : kind.equals("expense") || kind.equals("cash") || kind.equals("repayment") ? "−" : "";
        Ledger.Extra extra = extras.get(entry.source() + ":" + entry.reference());
        TextView amount = text(right, sign + (extra != null && extra.estimated() ? "≈ " : "") + Money.format(entry.cents()), 16,
                inflow ? p.positive() : kind.equals("expense") || kind.equals("cash") ? p.ink() : p.muted(), true);
        amount.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        amount.setMaxLines(1);
        long contribution = plan.contribution(entry);
        if (review) {
            TextView badge = text(right, "Tag it", 12, p.warn(), true);
            badge.setBackground(rounded(p.warnBg(), 0, 10));
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(-2, -2);
            badgeParams.topMargin = dp(4);
            badge.setLayoutParams(badgeParams);
        } else if (contribution > 0) {
            text(right, "+" + Money.format(contribution) + " saved", 13, p.positive(), false)
                    .setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        }
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(-2, -2);
        rightParams.setMarginStart(dp(10));
        row.addView(right, rightParams);
        row.setContentDescription(entry.merchant() + ", " + Money.format(entry.cents()) + ", " + label
                + (review ? ", needs a category" : ""));
        clickable(row, () -> edit(entry), 0);
        return row;
    }

    /** Transactions share one card, split by inset hairlines, rather than a card each. */
    private LinearLayout txGroup(LinearLayout parent) {
        LinearLayout group = column();
        group.setBackground(rounded(p.surface(), 0, CARD));
        group.setClipToOutline(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        parent.addView(group, params);
        return group;
    }

    private void addTx(LinearLayout group, View row) {
        if (group.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(p.border());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, hair());
            params.setMarginStart(dp(76));
            group.addView(line, params);
        }
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** A hairline: one physical pixel, two on very dense screens. */
    private int hair() {
        return getResources().getDisplayMetrics().density / 2 > 1 ? 2 : 1;
    }

    private LinearLayout.LayoutParams avatarParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(46), dp(46));
        params.setMarginEnd(dp(14));
        return params;
    }

    /**
     * Who or what a payment was: the institution's logo when it's a bank or Etica, the category's
     * icon for tagged spending, or initials. A payment read from a bank wears that bank's mark.
     */
    private View avatar(Entry entry, int tint) {
        FrameLayout holder = new FrameLayout(this);
        holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int logo = Icons.logo(entry.merchant());
        boolean tagged = entry.kind().equals("expense") && !entry.category().equals(Categories.UNCATEGORIZED);
        if (logo != 0 && !tagged) {
            ImageView mark = new ImageView(this);
            mark.setImageDrawable(Icons.round(this, logo));
            holder.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        } else if (tagged) {
            ImageView icon = new ImageView(this);
            icon.setImageResource(Icons.category(entry.category()));
            icon.setImageTintList(ColorStateList.valueOf(luminance(tint) > 0.6 ? 0xff000000 : 0xffffffff));
            icon.setPadding(dp(11), dp(11), dp(11), dp(11));
            icon.setBackground(oval(tint));
            holder.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        } else {
            TextView letters = new TextView(this);
            letters.setText(initials(entry));
            letters.setTextColor(luminance(tint) > 0.34 ? 0xff000000 : 0xffffffff);
            letters.setTextSize(Character.isLetterOrDigit(letters.getText().charAt(0)) ? 15 : 24);
            letters.setTypeface(medium());
            letters.setGravity(Gravity.CENTER);
            letters.setBackground(oval(tint));
            holder.addView(letters, new FrameLayout.LayoutParams(-1, -1));
        }
        int source = Icons.logo(entry.source());
        if (source != 0 && source != logo && source != R.drawable.logo_mpesa) {
            ImageView badge = new ImageView(this);
            badge.setImageDrawable(Icons.round(this, source));
            badge.setBackground(oval(p.bg()));
            badge.setPadding(dp(2), dp(2), dp(2), dp(2));
            holder.addView(badge, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.BOTTOM | Gravity.END));
        }
        return holder;
    }

    private static String initials(Entry entry) {
        switch (entry.kind()) {
            case "income": return "↓";
            case "transfer": return "⇄";
            case "reversal": return "↺";
            case "investment": return "↗";
            case "withdrawal": return "↙";
            case "loan": return "↧";
            case "repayment": return "↥";
            default: break;
        }
        StringBuilder letters = new StringBuilder();
        for (String word : entry.merchant().split("[^\\p{L}\\p{N}]+")) {
            if (word.isEmpty()) continue;
            letters.appendCodePoint(Character.toUpperCase(word.codePointAt(0)));
            if (letters.length() >= 2) break;
        }
        return letters.length() == 0 ? "?" : letters.toString();
    }

    private static double luminance(int color) {
        return (0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color)) / 255.0;
    }

    private static String typeName(String kind) {
        int index = Arrays.asList(Categories.KINDS).indexOf(kind);
        return index < 0 ? kind : TYPES[index];
    }

    private static boolean needsReview(Entry entry, Set<String> reviewed) {
        return !reviewed.contains(entry.source() + ":" + entry.reference()) && ReviewAlerts.needsTag(entry, System.currentTimeMillis());
    }

    /** Rill hears new payments one way or another. */
    private boolean captureOn() {
        return Capture.liveOn(this) || listenerOn();
    }

    private boolean listenerOn() {
        return getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(this, ReceiptNotifications.class));
    }

    private String captureSummary() {
        if (Capture.liveOn(this)) return listenerOn() ? "As each SMS arrives, plus notifications as backup" : "As each SMS arrives, with an inbox re-check";
        return listenerOn() ? "From notifications. Allow SMS for instant capture" : "Off. Rill can’t see new payments.";
    }

    private boolean alertsOn() {
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                && getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private boolean popupOn() {
        return Settings.canDrawOverlays(this);
    }

    private void askPopup() {
        confirmSheet("Pop up after each payment",
                "Tag each payment in one tap, from any app. Find Rill under “Display over other apps” and turn it on.",
                "Open settings", false, () -> launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.fromParts("package", getPackageName(), null))), "Not now", null);
    }

    private void setupCard(SavingPlan plan) {
        // Notification access alone is the slow path: keep asking until SMS capture is on.
        boolean capture = Capture.liveOn(this);
        boolean alerts = popupOn() && alertsOn();
        if (capture && alerts && (plan.active() || prefs.getBoolean("skipPlanSetup", false))) return;
        LinearLayout card = card(content, p.surface(), 0);
        card.setPadding(dp(20), dp(20), dp(18), dp(14));
        text(card, "Get started", 22, p.ink(), false);
        text(card, "Three steps and your M-PESA and bank payments log themselves.", 14, p.muted(), false);
        gap(card, 8);
        step(card, 1, capture, "Read payment messages",
                "Log payments from M-PESA, your banks and Etica as each SMS arrives.", "Allow", this::captureSettings);
        step(card, 2, alerts, "Ask me after each payment",
                popupOn() ? "Allow notifications for when your phone is locked and when it’s time to invest."
                        : "A popup lets you tag a payment in one tap, in any app.", "Allow",
                () -> { if (!popupOn()) askPopup(); else askAlerts(); });
        step(card, 3, plan.active(), "Choose a saving rule",
                "For example, put 10% of each payment toward " + fund() + ".", "Set up", () -> editPlan(plan));
        if (capture && alerts && !plan.active()) {
            TextView skip = text(card, "Not now", 15, p.muted(), false);
            skip.setPadding(dp(4), dp(10), dp(8), dp(4));
            clickable(skip, () -> { prefs.edit().putBoolean("skipPlanSetup", true).apply(); render(true); }, 12);
        }
    }

    private void step(LinearLayout parent, int number, boolean done, String title, String detail, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView badge = new TextView(this);
        badge.setText(done ? "✓" : Integer.toString(number));
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(14);
        badge.setTypeface(medium());
        badge.setTextColor(done ? p.onPrimary() : p.ink());
        badge.setBackground(done ? oval(p.primary()) : rounded(0, 0xff48484a, 15));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(30), dp(30));
        badgeParams.setMarginEnd(dp(14));
        row.addView(badge, badgeParams);
        LinearLayout copy = column();
        text(copy, title, 16, done ? p.muted() : p.ink(), !done);
        if (!done) text(copy, detail, 13, p.muted(), false);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (!done) {
            TextView button = smallPill(action, true);
            button.setOnClickListener(view -> onClick.run());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginStart(dp(10));
            row.addView(button, params);
        }
        parent.addView(row);
    }

    // ---------------------------------------------------------------- savings tab

    private void savingsView(List<Entry> entries, SavingPlan plan) {
        List<Ledger.Funding> funding = ledger.funding();
        long pending = plan.pending(entries, funding);
        long target = plan.batch() * 100L;
        long minimum = SavingPlan.ETICA_MINIMUM * 100L;
        String member = Accounts.current(this).member();
        titleBar("Savings", "Investing with " + fund(), this::choosePlatform, null, null);

        if (!plan.active()) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(200));
            params.bottomMargin = dp(14);
            content.addView(introCard(), params);
            content.addView(pillButton("Choose a saving rule", true, () -> editPlan(plan)), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        } else {
            float progress = target > 0 ? Math.min(1f, pending / (float) target) : 0f;
            View hero = moneyCard(OCEAN, pending, "ready to invest", memberLabel(), Math.round(progress * 100) + "% of " + Money.format(target), progress);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(204));
            content.addView(hero, params);
            TextView status = text(content, pending >= target ? "Your batch is ready to invest"
                    : Money.format(target - pending) + " more and your batch is ready", 14, p.muted(), false);
            status.setGravity(Gravity.CENTER);
            status.setPadding(0, dp(12), 0, dp(12));
            LinearLayout buttons = new LinearLayout(this);
            if (pending >= minimum) {
                long amount = Math.min(PAYBILL_MAX_CENTS, pending - pending % 100L);
                buttons.addView(pillButton((pending >= target ? "Invest " : "Early · ") + Money.format(amount), true,
                        () -> invest(amount)), new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
                View spacer = new View(this);
                buttons.addView(spacer, new LinearLayout.LayoutParams(dp(10), 1));
            }
            buttons.addView(pillButton("Record deposit", false, () -> recordFunding(pending)), new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
            content.addView(buttons);
        }

        if (plan.active()) {
            Set<String> applied = funding.stream().map(Ledger.Funding::reference).collect(Collectors.toSet());
            for (Entry receipt : entries) {
                if (receipt.time() < plan.start() || !isPlatformReceipt(receipt) || applied.contains(receipt.reference())) continue;
                LinearLayout card = card(content, p.warnBg(), 0);
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) card.getLayoutParams();
                params.topMargin = dp(12);
                text(card, fund() + " payment found", 17, p.warn(), true);
                text(card, Money.format(receipt.cents()) + " on " + shortDate(receipt.time())
                        + " · " + receipt.reference(), 14, p.warn(), false);
                gap(card, 12);
                card.addView(pillButton("Count it toward my plan", true, () -> applyCapturedPayment(receipt)), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            }
        }

        long confirmed = 0, settling = 0;
        for (Ledger.Funding deposit : funding) {
            if (deposit.confirmed()) confirmed += deposit.cents(); else settling += deposit.cents();
        }
        if (!funding.isEmpty()) {
            LinearLayout stats = new LinearLayout(this);
            stats.setPadding(dp(8), 0, dp(8), 0);
            LinearLayout.LayoutParams statsParams = new LinearLayout.LayoutParams(-1, -2);
            statsParams.topMargin = dp(22);
            content.addView(stats, statsParams);
            cashTile(stats, "Invested", compact(confirmed), null, 0);
            cashTile(stats, "Settling", compact(settling), null, settling > 0 ? p.warn() : 0);
            cashTile(stats, "Deposits", Integer.toString(funding.size()), null, 0);
        }

        if (plan.active()) {
            groupLabel("Your plan");
            LinearLayout rule = group(content, p.surface());
            settingsRow(rule, 0, 0, describeShort(plan), "Up to " + Money.format(plan.cap() * 100L) + " from one payment",
                    chevron(), () -> editPlan(plan));
            settingsRow(rule, 0, 0, "Invest when it reaches", null, valueChevron(Money.format(target)), () -> editPlan(plan));
            settingsRow(rule, 0, 0, "Reminder", null, valueChevron(reminderLabel(PlanAlerts.remindDays(this))), this::pickReminder);
            TextView since = text(content, "Counting since " + shortDate(plan.start())
                    + (plan.ziidi() ? ". M-PESA payments are skipped, as Ziidi or JiPay saves from them." : "."), 13, p.muted(), false);
            since.setPadding(dp(6), dp(6), dp(6), 0);
        }

        Accounts.Platform platform = Accounts.current(this);
        groupLabel("Your " + platform.name() + " account");
        LinearLayout account = group(content, p.surface());
        if (!platform.id().equals(Accounts.ZIIDI)) {
            settingsRow(account, 0, 0, "Member number", member.isEmpty() ? "On your " + platform.name() + " statement" : null,
                    valueChevron(member.isEmpty() ? "Add" : member), this::editMember);
        }
        List<String> ways = new ArrayList<>();
        if (platform.byPayBill()) ways.add("PayBill " + platform.paybill());
        if (platform.byBank()) ways.add(platform.bank() + " transfer");
        if (platform.id().equals(Accounts.ZIIDI)) {
            settingsRow(account, 0, 0, "How you pay", "From the M-PESA app, or *334#", null, null);
        } else {
            settingsRow(account, 0, 0, "How you pay", ways.isEmpty() ? "Add a PayBill or bank details" : String.join(" · ", ways),
                    chevron(), () -> platformSheet(platform));
        }
        settingsRow(account, 0, 0, "Platform", null, valueChevron(platform.name()), this::choosePlatform);

        groupLabel("Deposits");
        if (funding.isEmpty()) {
            emptyCard(content, "No deposits yet", "When M-PESA’s receipt for a " + fund() + " payment arrives, Rill offers to count it here. Bank transfers: Record deposit.");
            return;
        }
        LinearLayout deposits = group(content, p.surface());
        int shown = showAllDeposits ? funding.size() : Math.min(5, funding.size());
        for (Ledger.Funding deposit : funding.subList(0, shown)) {
            TextView status = smallPill(deposit.confirmed() ? "Confirmed" : "Settling", false);
            status.setTextColor(deposit.confirmed() ? p.positive() : p.warn());
            status.setBackground(rounded(deposit.confirmed() ? p.positiveBg() : p.warnBg(), 0, 16));
            status.setClickable(false);
            settingsRow(deposits, 0, 0, Money.format(deposit.cents()), shortDate(deposit.time())
                    + (deposit.reference() == null ? "" : " · " + deposit.reference()), status, () -> showDeposit(deposit));
        }
        if (funding.size() > 5) {
            settingsRow(deposits, 0, 0, showAllDeposits ? "Show fewer" : "Show all " + funding.size(), null, null,
                    () -> { showAllDeposits = !showAllDeposits; render(true); });
        }
    }

    private boolean showAllDeposits;

    private static String describeShort(SavingPlan plan) {
        return switch (plan.mode()) {
            case "Fixed amount" -> Money.format(plan.value() * 100L) + " a payment";
            case "Round-up" -> "Round up to " + Money.format(plan.value() * 100L);
            default -> plan.value() + "% of each payment";
        };
    }

    // ---------------------------------------------------------------- settings tab

    private void settingsView() {
        boolean capture = captureOn();
        boolean popup = popupOn();
        boolean alerts = alertsOn();
        titleBar("Settings", null, null, null);

        // Who and what: Rill, its version, and whether an update waits.
        Updater.Ready ready = Updater.ready(this);
        LinearLayout about = group(content, p.surface());
        LinearLayout head = settingsRow(about, 0, 0, "Rill", ready != null ? "Version " + version() + " · " + ready.version() + " is ready to install"
                : "Version " + version() + " · up to date", ready != null ? smallPill("Update", true) : null,
                ready != null ? () -> offerUpdate(true) : this::updatesPage);
        View mark = logo(44);
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        markParams.setMarginEnd(dp(14));
        head.addView(mark, 0, markParams);

        // Only what needs doing, with a one-tap fix each. Hidden when everything is on.
        if (!capture || !Capture.liveOn(this) || !popup || !alerts) {
            groupLabel("Needs attention");
            LinearLayout fix = group(content, p.surface());
            if (!capture) settingsRow(fix, R.drawable.ic_bell, p.danger(), "Read payment messages", "Off. Rill can’t see new payments.", smallPill("Turn on", true), this::captureSettings);
            else if (!Capture.liveOn(this)) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Faster payment capture", "Allow SMS to log payments instantly.", smallPill("Allow", true), this::captureSettings);
            if (!popup) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Payment popups", "Off. Check-ins come as notifications instead.", smallPill("Turn on", true), this::askPopup);
            if (!alerts) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Notifications", "Off. You won’t hear when it’s time to invest.", smallPill("Turn on", true), this::askAlerts);
        }

        gap(content, 14);
        LinearLayout money = group(content, p.surface());
        settingsRow(money, R.drawable.ic_bell, 0xff2f7cf6, "Payments & alerts",
                capture && popup && alerts ? "All on" : "Some are off", chevron(), this::paymentsPage);
        int mine = CustomCategories.custom(this).size();
        int rules = ledger.rules().size();
        settingsRow(money, R.drawable.ic_tag, 0xffe8669c, "Categories",
                (Categories.NAMES.length - 1 + mine) + " categories"
                        + (rules > 0 ? " · " + rules + (rules == 1 ? " payee" : " payees") + " remembered" : ""), chevron(), this::categoriesPage);
        boolean budget = ledger.hasBudget();
        settingsRow(money, R.drawable.nav_budget, 0xff3fd0b6, "Budget",
                !budget ? "Not set up yet" : Budgets.off(this) ? "Paused · " + Budgets.cycle(this).describe() : Budgets.cycle(this).describe(),
                chevron(), budget ? this::budgetPeriodSheet : () -> { tab = TAB_BUDGET; render(false); });
        int banks = Accounts.banks(this).size();
        settingsRow(money, R.drawable.ic_bank, 0xff4fd18b, "Banks & investing",
                (banks == 1 ? "1 bank" : banks + " banks") + " · investing with " + fund(), chevron(), this::bankingPage);

        gap(content, 14);
        LinearLayout data = group(content, p.surface());
        settingsRow(data, R.drawable.ic_tray, 0xfff7a33b, "Import & export", "Messages, statements, CSV", chevron(), this::dataPage);
        settingsRow(data, R.drawable.ic_shield, 0xff8c6cf0, "Privacy",
                prefs.getBoolean("secure", true) ? "Screenshots blocked" : "Everything stays on this phone", chevron(), this::privacyPage);

        gap(content, 14);
        LinearLayout app = group(content, p.surface());
        long checked = Updater.lastChecked(this);
        settingsRow(app, R.drawable.nav_gear, p.accent(), "Appearance", appearanceLabel(), chevron(), this::appearancePage);
        settingsRow(app, R.drawable.ic_refresh, 0xff36c2e3, "Updates",
                !Updater.automatic(this) ? "Automatic updates off" : checked == 0 ? "Automatic" : "Automatic · checked " + ago(checked),
                chevron(), this::updatesPage);
        settingsRow(app, R.drawable.ic_info, 0xff8e8e93, "About Rill", "Source code, licences and privacy", chevron(), this::aboutPage);
    }

    private String appearanceLabel() {
        return switch (Palette.mode(this)) { case "light" -> "Light"; case "system" -> "Use device setting"; default -> "Dark"; };
    }

    private void appearancePage() {
        Sheet sheet = new Sheet("Appearance");
        text(sheet.body, "The same Rill, in a different light.", 14, p.muted(), false);
        gap(sheet.body, 12);
        String[] modes = {"system", "light", "dark"};
        String[] labels = {"Use device setting", "Light", "Dark"};
        LinearLayout choices = group(sheet.body, p.surfaceAlt());
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            settingsRow(choices, 0, 0, labels[i], null,
                    value(Palette.mode(this).equals(mode) ? "Selected" : ""), () -> {
                        prefs.edit().putString("appearance", mode).apply();
                        sheet.dialog.dismiss();
                        RillWidget.refresh(this);
                        QuickEntryWidget.refresh(this);
                        recreate();
                    });
        }
        sheet.show();
    }

    // ---------------------------------------------------------------- settings pages

    /** A rounded group of settings rows, separated by hairlines, like iOS. */
    private LinearLayout group(LinearLayout parent, int color) {
        LinearLayout group = column();
        group.setBackground(rounded(color, 0, CARD));
        group.setClipToOutline(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(4);
        parent.addView(group, params);
        return group;
    }

    /** One settings row: a coloured icon tile, title, a short summary, and something on the right. */
    private LinearLayout settingsRow(LinearLayout group, int icon, int tint, String title, String detail, View trailing, Runnable onClick) {
        if (group.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(p.border());
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(-1, 1);
            lineParams.setMarginStart(icon == 0 ? dp(18) : dp(64));
            group.addView(line, lineParams);
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        if (icon != 0) {
            ImageView tile = new ImageView(this);
            tile.setImageResource(icon);
            tile.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            tile.setPadding(dp(7), dp(7), dp(7), dp(7));
            tile.setBackground(rounded(tint, 0, 10));
            LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(dp(34), dp(34));
            tileParams.setMarginEnd(dp(14));
            row.addView(tile, tileParams);
        }
        LinearLayout copy = column();
        text(copy, title, 16, p.ink(), false);
        if (detail != null) {
            TextView sub = text(copy, detail, 13, p.muted(), false);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
        }
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (trailing != null) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginStart(dp(10));
            row.addView(trailing, params);
        }
        if (onClick != null) clickable(row, onClick, 0);
        group.addView(row);
        return row;
    }

    /** A settings page, as a sheet. Leaving the app for a system setting closes it so it's fresh on return. */
    private Sheet page(String title, String intro) {
        Sheet sheet = new Sheet(title);
        if (intro != null) {
            text(sheet.body, intro, 14, p.muted(), false);
            gap(sheet.body, 14);
        }
        return sheet;
    }

    private Runnable leaving(Sheet sheet, Runnable action) {
        return () -> { sheet.dialog.dismiss(); action.run(); };
    }

    private void paymentsPage() {
        boolean capture = captureOn(), popup = popupOn(), alerts = alertsOn();
        Sheet sheet = page("Payments & alerts", "How Rill hears about payments and checks in with you.");
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        settingsRow(group, 0, 0, "Read payment messages", captureSummary(),
                new Toggle(this, capture, p.accent(), p.track()), leaving(sheet, this::captureSettings));
        settingsRow(group, 0, 0, "Payment popups", popup ? "A card over any app after you pay" : "Off. Check-ins come as notifications.",
                new Toggle(this, popup, p.accent(), p.track()), leaving(sheet, this::askPopup));
        settingsRow(group, 0, 0, "Notifications", alerts ? "When the phone is locked, and invest reminders" : "Off. No invest reminders.",
                new Toggle(this, alerts, p.accent(), p.track()), leaving(sheet, this::askAlerts));
        gap(sheet.body, 12);
        LinearLayout notices = group(sheet.body, p.surfaceAlt());
        boolean onlyImportant = Notice.importantOnly(this);
        Toggle important = new Toggle(this, onlyImportant, p.accent(), p.track());
        LinearLayout importantRow = settingsRow(notices, 0, 0, "Important notices only", noticesSummary(onlyImportant), important, null);
        clickable(importantRow, () -> {
            boolean next = !important.isChecked();
            buzz(important, HapticFeedbackConstants.CLOCK_TICK);
            important.setChecked(next);
            // Said before the switch takes effect, so turning it on is still confirmed.
            if (next) quiet("Only important notices from now on");
            Notice.setImportantOnly(this, next);
            if (!next) quiet("Showing every notice");
            TextView summary = (TextView) ((LinearLayout) importantRow.getChildAt(0)).getChildAt(1);
            summary.setText(noticesSummary(next));
        }, 0);
        SavingPlan plan = SavingPlan.load(this);
        if (plan.active()) {
            gap(sheet.body, 12);
            LinearLayout remind = group(sheet.body, p.surfaceAlt());
            Toggle batchCard = new Toggle(this, CheckInPopup.batchCardOn(this), p.accent(), p.track());
            LinearLayout batchRow = settingsRow(remind, 0, 0, "Show what’s set aside", "A card after each payment with your batch so far", batchCard, null);
            clickable(batchRow, () -> {
                boolean next = !batchCard.isChecked();
                buzz(batchCard, HapticFeedbackConstants.CLOCK_TICK);
                batchCard.setChecked(next);
                prefs.edit().putBoolean(CheckInPopup.BATCH_CARD, next).apply();
                quiet(next ? "Set-aside card on" : "Set-aside card off");
            }, 0);
            settingsRow(remind, 0, 0, "Remind me to invest", "While a ready batch waits", valueChevron(reminderLabel(PlanAlerts.remindDays(this))),
                    leaving(sheet, this::pickReminder));
        }
        if (!capture) {
            gap(sheet.body, 12);
            text(sheet.body, "Seeing “Restricted setting” when you turn on receipts? Open App info, tap ⋮ › Allow restricted settings, then try again.", 13, p.muted(), false);
            gap(sheet.body, 8);
            sheet.body.addView(pillButton("Open App info", false, leaving(sheet, this::appInfo)), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        sheet.show();
    }

    private void categoriesPage() {
        Sheet sheet = page("Categories", "Built-in categories fill themselves in for well-known payees. Add your own for anything else.");
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        int mine = CustomCategories.custom(this).size();
        int rules = ledger.rules().size();
        settingsRow(group, 0, 0, "Your categories", mine == 0 ? "None yet" : mine + " added", chevron(), leaving(sheet, this::manageCategories));
        settingsRow(group, 0, 0, "Remembered payees", rules == 0 ? "Tag a payment with “Always use” on" : (rules == 1 ? "1 payee fills in by itself" : rules + " payees fill in by themselves"),
                chevron(), leaving(sheet, this::manageRules));
        boolean az = prefs.getBoolean("categoriesAz", false);
        settingsRow(group, 0, 0, "Sort when tagging", null, valueChevron(az ? "A–Z" : "Most used"), () -> {
            prefs.edit().putBoolean("categoriesAz", !prefs.getBoolean("categoriesAz", false)).apply();
            sheet.dialog.dismiss();
            categoriesPage();
        });
        sheet.show();
    }

    private void bankingPage() {
        Sheet sheet = page("Banks & investing", null);
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        int unread = ledger.unread().size();
        settingsRow(group, R.drawable.ic_bank, 0xff4fd18b, "Supported", unread > 0
                ? unread + (unread == 1 ? " message" : " messages") + " Rill couldn’t read" : "M-PESA, I&M, SBM, Equity, KCB, Etica, Ziidi",
                unread > 0 ? smallPill("Look", true) : chevron(), leaving(sheet, this::supportedPage));
        Accounts.Platform platform = Accounts.current(this);
        LinearLayout investing = settingsRow(group, Icons.logo(platform.name()) != 0 ? 0 : R.drawable.nav_save, 0xff2f7cf6, "Investment platform", platform.name()
                + (platform.member().isEmpty() ? " · add your member number" : " · " + platform.member()), chevron(), leaving(sheet, this::choosePlatform));
        if (Icons.logo(platform.name()) != 0) withLogo(investing, platform.name());
        SavingPlan plan = SavingPlan.load(this);
        settingsRow(group, R.drawable.ic_pen, 0xfff7a33b, "Saving rule", plan.active() ? describeShort(plan) : "Not set up",
                chevron(), leaving(sheet, () -> editPlan(plan)));
        sheet.show();
    }

    private void dataPage() {
        Sheet sheet = page("Import & export", null);
        LinearLayout in = group(sheet.body, p.surfaceAlt());
        settingsRow(in, R.drawable.ic_bell, 0xff2f7cf6, "Import past messages", "M-PESA, Fuliza, Ziidi, Etica and your banks", chevron(), leaving(sheet, this::importSms));
        settingsRow(in, R.drawable.ic_paste, 0xff8c6cf0, "Paste messages", "Copied from somewhere else", chevron(), leaving(sheet, () -> paste("")));
        settingsRow(in, R.drawable.ic_bank, 0xff4fd18b, "Import a bank statement", "CSV from your bank", chevron(), leaving(sheet, this::chooseBank));
        gap(sheet.body, 12);
        LinearLayout out = group(sheet.body, p.surfaceAlt());
        settingsRow(out, R.drawable.ic_tray, 0xfff7a33b, "Export transactions", "Save everything as a CSV file", chevron(), leaving(sheet, this::exportCsv));
        gap(sheet.body, 10);
        text(sheet.body, "Uninstalling Rill deletes your ledger, so export a copy before you switch phones.", 13, p.muted(), false);
        sheet.show();
    }

    private void privacyPage() {
        Sheet sheet = page("Privacy", null);
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        Toggle secure = new Toggle(this, prefs.getBoolean("secure", true), p.accent(), p.track());
        LinearLayout row = settingsRow(group, 0, 0, "Block screenshots", "Also hides Rill in recent apps", secure, null);
        clickable(row, () -> {
            boolean next = !secure.isChecked();
            buzz(secure, HapticFeedbackConstants.CLOCK_TICK);
            secure.setChecked(next);
            prefs.edit().putBoolean("secure", next).apply();
            quiet(next ? "Screenshots blocked" : "Screenshots allowed");
            applySecure(getWindow());
            applySecure(sheet.dialog.getWindow());
        }, 0);
        if (AppAnalytics.available(this)) {
            gap(sheet.body, 8);
            Toggle analytics = new Toggle(this, AppAnalytics.enabled(this), p.accent(), p.track());
            LinearLayout analyticsRow = settingsRow(group, 0, 0, "Optional app analytics",
                    AppAnalytics.enabled(this) ? "On · one anonymous daily count" : "Off · share nothing",
                    analytics, null);
            clickable(analyticsRow, () -> {
                boolean next = !AppAnalytics.enabled(this);
                if (next) {
                    confirmSheet("Share anonymous usage?",
                            "If you agree, Rill sends one report when you open the app, at most once per day: the Nairobi date, a random daily code, the app version, "
                                    + "roughly how long ago you installed Rill, and how many payment texts it read and couldn’t understand that day. "
                                    + "It does not include your ledger, message text, amounts, names, account, or a lasting device ID. If offline, the code stays on your phone and retries on a later app open. "
                                    + "You can turn this off here at any time; that clears unsent codes and stops future reporting. Previously received daily counts are retained and cannot be linked back to you.", "Allow", false, () -> {
                                AppAnalytics.setEnabled(this, true);
                                analytics.setChecked(true);
                                render(true);
                            }, "Keep off", null);
                } else {
                    AppAnalytics.setEnabled(this, false);
                    analytics.setChecked(false);
                    render(true);
                }
            }, 0);
        }
        gap(sheet.body, 14);
        text(sheet.body, "Your ledger is stored only on this phone. Rill keeps each message’s amount, payee, date and fee, not its text. "
                + "It checks GitHub for updates. "
                + (AppAnalytics.available(this) ? "Optional app analytics, after you opt in, sends one daily report when you open Rill: the date, a random daily code, the app version, a rough install age and counts of texts read, never their content. "
                    + "Offline codes stay on this phone for retry; turning analytics off clears them. Received daily counts are retained anonymously."
                    : "Optional app analytics is disabled in this build."), 14, p.muted(), false);
        sheet.dialog.setOnDismissListener(d -> render(true));
        sheet.show();
    }

    private static String noticesSummary(boolean importantOnly) {
        return importantOnly ? "Questions, problems, a ready batch, and anything you can undo"
                : "A note at the top for everything Rill does";
    }

    private void updatesPage() {
        Sheet sheet = page("Updates", null);
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        Toggle auto = new Toggle(this, Updater.automatic(this), p.accent(), p.track());
        long checked = Updater.lastChecked(this);
        LinearLayout row = settingsRow(group, 0, 0, "Automatic updates", checked == 0 ? "Checks GitHub twice a day" : "Last checked " + ago(checked), auto, null);
        clickable(row, () -> {
            boolean next = !auto.isChecked();
            buzz(auto, HapticFeedbackConstants.CLOCK_TICK);
            auto.setChecked(next);
            Updater.setAutomatic(this, next);
            quiet(next ? "Automatic updates on" : "Automatic updates off");
            if (next && Updater.due(this)) checkForUpdate(false);
        }, 0);
        Updater.Ready ready = Updater.ready(this);
        settingsRow(group, 0, 0, ready != null ? "Install " + ready.version() : "Check now", "You have " + version(), chevron(),
                leaving(sheet, () -> { if (Updater.ready(this) != null) offerUpdate(true); else checkForUpdate(true); }));
        sheet.dialog.setOnDismissListener(d -> render(true));
        sheet.show();
    }

    private void aboutPage() {
        Sheet sheet = page("About Rill", "Rill logs your M-PESA and bank spending and sets a little aside to invest.");
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        settingsRow(group, 0, 0, "Version", null, value(version()), null);
        settingsRow(group, 0, 0, "Source code", "github.com/KigoJomo/rill", chevron(), () -> openUrl(SOURCE));
        settingsRow(group, 0, 0, "Licence", "MIT", chevron(), () -> openUrl(SOURCE + "/blob/main/LICENSE"));
        settingsRow(group, 0, 0, "Privacy policy", "Your data stays on your phone", chevron(), () -> openUrl("https://rill.kigo.ke/privacy"));
        settingsRow(group, 0, 0, "Terms", null, chevron(), () -> openUrl("https://rill.kigo.ke/terms"));
        settingsRow(group, 0, 0, "Font", "Manrope, SIL Open Font License", chevron(), () -> openUrl(SOURCE + "/blob/main/licenses/Manrope-OFL.txt"));
        settingsRow(group, 0, 0, "Category icons", "Lucide, ISC licence", chevron(), () -> openUrl(SOURCE + "/blob/main/licenses/Lucide-ISC.txt"));
        sheet.show();
    }

    private static String ago(long time) {
        long minutes = Math.max(0, (System.currentTimeMillis() - time) / 60_000);
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + (minutes == 1 ? " minute ago" : " minutes ago");
        long hours = minutes / 60;
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24;
        return days + (days == 1 ? " day ago" : " days ago");
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "";
        }
    }

    private void manageRules() {
        List<Ledger.Rule> rules = ledger.rules();
        Sheet sheet = new Sheet("Remembered categories");
        if (rules.isEmpty()) {
            text(sheet.body, "When you tag a payment, turn on “Always use this for…” and Rill categorizes that payee by itself next time.", 15, p.muted(), false);
            sheet.show();
            return;
        }
        text(sheet.body, "New payments to these payees are categorized for you. Forgetting one keeps past categories.", 14, p.muted(), false);
        gap(sheet.body, 10);
        for (Ledger.Rule rule : rules) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));
            View dot = new View(this);
            dot.setBackground(oval(p.tint(rule.category())));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotParams.setMarginEnd(dp(14));
            row.addView(dot, dotParams);
            LinearLayout copy = column();
            text(copy, Names.pretty(rule.merchantKey().toUpperCase(Locale.ROOT)), 16, p.ink(), false);
            text(copy, rule.category(), 13, p.muted(), false);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView forget = smallPill("Forget", false);
            boolean[] gone = {false};
            forget.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                if (!gone[0]) ledger.removeRule(rule.merchantKey()); else ledger.addRule(rule.merchantKey(), rule.category());
                gone[0] = !gone[0];
                String payee = Names.pretty(rule.merchantKey().toUpperCase(Locale.ROOT));
                quiet(gone[0] ? "Forgot " + payee : payee + " → " + rule.category());
                forget.setText(gone[0] ? "Undo" : "Forget");
                copy.setAlpha(gone[0] ? 0.4f : 1f);
            });
            row.addView(forget);
            sheet.body.addView(row);
        }
        sheet.dialog.setOnDismissListener(d -> render(true));
        sheet.show();
    }

    // ---------------------------------------------------------------- transaction sheet

    private void edit(Entry entry) {
        edit(entry, List.of(), null, null);
    }

    /** Starts tagging every untagged payment, one sheet after another. */
    private void startTagging(List<Entry> review) {
        if (review.isEmpty()) { quiet("You’re all caught up"); return; }
        edit(review.get(0), new ArrayList<>(review.subList(1, review.size())), null, null);
    }

    /**
     * One payment. Tapping a category saves it straight away; in a queue the next payment opens
     * with a note about the last one and an Undo.
     */
    private void edit(Entry entry, List<Entry> queue, String lastSaved, Runnable undoLast) {
        boolean bankSend = ledger.isPendingBankSend(entry);
        boolean ambiguous = ReceiptParser.isAmbiguousTransfer(entry) || (bankSend && entry.kind().equals("transfer"));
        boolean inflow = entry.kind().equals("income") || entry.kind().equals("reversal");
        Sheet sheet = new Sheet(Names.pretty(entry.merchant()));
        int at = 1;
        if (lastSaved != null) {
            LinearLayout done = new LinearLayout(this);
            done.setGravity(Gravity.CENTER_VERTICAL);
            done.setBackground(rounded(p.positiveBg(), 0, 16));
            done.setPadding(dp(14), dp(4), dp(4), dp(4));
            done.addView(text(null, "✓  " + lastSaved, 14, p.positive(), false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView undo = text(null, "Undo", 14, p.ink(), true);
            undo.setPadding(dp(12), dp(8), dp(12), dp(8));
            clickable(undo, () -> { sheet.dialog.dismiss(); undoLast.run(); }, 14);
            done.addView(undo);
            LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, -2);
            doneParams.bottomMargin = dp(10);
            sheet.body.addView(done, 0, doneParams);
            at = 2;
        }
        if (!queue.isEmpty()) {
            TextView left = text(null, queue.size() == 1 ? "1 more after this" : queue.size() + " more after this", 13, p.muted(), false);
            sheet.body.addView(left, at);
        }
        text(sheet.body, "", 36, p.ink(), false).setText(amount(entry.cents(), inflow ? "+" : ""));
        text(sheet.body, FULL.format(Instant.ofEpochMilli(entry.time())), 14, p.muted(), false);
        TextView code = text(sheet.body, entry.source() + " · " + entry.reference()
                + (entry.feeCents() > 0 ? " · fee " + Money.format(entry.feeCents()) : ""), 14, p.muted(), false);
        if (!entry.reference().startsWith("MAN-")) {
            // The code is what M-PESA, a bank or a shop asks for when something went wrong.
            android.graphics.drawable.Drawable copyIcon = getDrawable(R.drawable.ic_copy).mutate();
            copyIcon.setTint(p.muted());
            copyIcon.setBounds(0, 0, dp(15), dp(15));
            code.setCompoundDrawablesRelative(null, null, copyIcon, null);
            code.setCompoundDrawablePadding(dp(6));
            code.setPadding(0, dp(4), dp(8), dp(4));
            code.setContentDescription(entry.source() + " code " + entry.reference() + ". Copy");
            code.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
            clickable(code, () -> {
                copy(entry.source() + " code", entry.reference());
                // Android shows its own "Copied" with the code hidden, so Rill adds nothing.
                buzz(code, HapticFeedbackConstants.CONFIRM);
            }, 10);
        }
        gap(sheet.body, 18);

        SavingPlan plan = SavingPlan.load(this);
        Entry asExpense = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), "expense", entry.category());
        long saving = plan.contribution(asExpense);
        boolean expense = ambiguous || entry.kind().equals("expense");

        LinearLayout categories = column();
        text(categories, ambiguous ? "What was it for?" : "Category", ambiguous ? 18 : 14, ambiguous ? p.ink() : p.muted(), ambiguous)
                .setPadding(dp(2), 0, 0, dp(2));
        if (saving > 0 && (ambiguous || entry.category().equals("Uncategorized"))) {
            text(categories, "Tagging it puts " + Money.format(saving) + " toward " + fund(), 14, p.positive(), false).setPadding(dp(2), 0, 0, 0);
        }
        gap(categories, 10);
        // On when this payee already has a remembered category, so the switch shows what Rill will do.
        String rule = ledger.ruleFor(entry.merchant());
        Toggle remember = new Toggle(this, rule != null, p.accent(), p.track());
        String current = entry.kind().equals("expense") && !entry.category().equals("Uncategorized") ? entry.category() : null;
        categories.addView(categoryPicker(current, choice ->
                saveAndContinue(sheet, entry, "expense", choice, remember.isChecked(), queue)));
        LinearLayout rememberRow = new LinearLayout(this);
        rememberRow.setGravity(Gravity.CENTER_VERTICAL);
        rememberRow.setPadding(dp(2), dp(14), 0, dp(4));
        TextView rememberText = text(null, "Always use the same category for " + Names.pretty(entry.merchant()), 14, p.ink(), false);
        rememberRow.addView(rememberText, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(-2, -2);
        toggleParams.setMarginStart(dp(12));
        rememberRow.addView(remember, toggleParams);
        clickable(rememberRow, () -> {
            boolean on = !remember.isChecked();
            remember.setChecked(on);
            buzz(rememberRow, HapticFeedbackConstants.CLOCK_TICK);
            // With a category already chosen there's nothing left to tap, so the switch saves itself.
            // Without one, it's saved with the category picked next.
            if (current == null) return;
            if (on) ledger.remember(entry.merchant(), current);
            else ledger.removeRule(Categories.key(entry.merchant()));
            quiet(on ? "Always " + current + " for " + Names.pretty(entry.merchant()) : "Won’t remember " + Names.pretty(entry.merchant()));
            refreshAfterChange();
        }, 14);
        categories.addView(rememberRow);
        sheet.body.addView(categories);

        LinearLayout types = column();
        gap(types, 14);
        label(types, "Type");
        types.addView(chips(TYPES, expense ? null : typeName(entry.kind()), choice -> {
            String kind = Categories.KINDS[Arrays.asList(TYPES).indexOf(choice)];
            if (kind.equals("expense")) {
                types.setVisibility(View.GONE);
                categories.setVisibility(View.VISIBLE);
            } else {
                saveAndContinue(sheet, entry, kind, kind.equals("transfer") ? "Other" : entry.category(), false, queue);
            }
        }));
        sheet.body.addView(types);
        categories.setVisibility(expense ? View.VISIBLE : View.GONE);
        types.setVisibility(expense ? View.GONE : View.VISIBLE);

        gap(sheet.body, 14);
        if (ambiguous || bankSend) {
            sheet.body.addView(pillButton(bankSend ? "To my own account" : "It was just a transfer", false,
                    () -> saveAndContinue(sheet, entry, "transfer", "Other", false, queue)), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(sheet.body, 6);
        }
        LinearLayout links = new LinearLayout(this);
        links.setGravity(Gravity.CENTER_VERTICAL);
        if (expense && !ambiguous) {
            TextView change = text(null, "Not an expense?", 15, p.ink(), false);
            change.setPadding(dp(4), dp(12), dp(12), dp(12));
            clickable(change, () -> {
                boolean show = types.getVisibility() != View.VISIBLE;
                types.setVisibility(show ? View.VISIBLE : View.GONE);
                change.setText(show ? "Hide types" : "Not an expense?");
            }, 12);
            links.addView(change);
        }
        if (!queue.isEmpty()) {
            TextView skip = text(null, "Skip", 15, p.ink(), false);
            skip.setPadding(dp(12), dp(12), dp(12), dp(12));
            clickable(skip, () -> {
                sheet.dialog.dismiss();
                List<Entry> rest = pendingQueue(queue);
                if (!rest.isEmpty()) edit(rest.get(0), new ArrayList<>(rest.subList(1, rest.size())), null, null);
            }, 12);
            links.addView(skip);
        }
        links.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView delete = text(null, "Delete", 15, p.danger(), false);
        delete.setPadding(dp(12), dp(12), dp(4), dp(12));
        clickable(delete, () -> { sheet.dialog.dismiss(); deleteWithUndo(entry); }, 12);
        links.addView(delete);
        sheet.body.addView(links);
        sheet.show();
    }

    /**
     * Category chips with the ones you use most first. The rest sit behind "More", and "New" makes
     * your own, which is picked as soon as it's saved.
     */
    private LinearLayout categoryPicker(String current, Consumer<String> onPick) {
        LinearLayout holder = column();
        fillCategoryPicker(holder, current, onPick);
        return holder;
    }

    private void fillCategoryPicker(LinearLayout holder, String current, Consumer<String> onPick) {
        holder.removeAllViews();
        boolean alphabetical = prefs.getBoolean("categoriesAz", false);
        String[] selected = {current};
        Consumer<String> pick = choice -> { selected[0] = choice; onPick.accept(choice); };

        // Most used first for speed, or A to Z for finding one by name. Remembered between payments.
        LinearLayout sort = new LinearLayout(this);
        sort.setGravity(Gravity.CENTER_VERTICAL);
        sort.setPadding(dp(2), 0, 0, dp(10));
        sort.addView(text(null, "Sort", 13, p.muted(), false), new LinearLayout.LayoutParams(0, -2, 1));
        String[] modes = {"Most used", "A–Z"};
        for (int i = 0; i < modes.length; i++) {
            boolean az = i == 1;
            boolean on = az == alphabetical;
            TextView option = text(null, modes[i], 13, on ? p.onPrimary() : p.ink(), on);
            option.setGravity(Gravity.CENTER);
            option.setPadding(dp(12), dp(5), dp(12), dp(5));
            option.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                    on ? rounded(p.primary(), 0, 14) : glass(), null));
            option.setSelected(on);
            option.setContentDescription("Sort categories " + (az ? "alphabetically" : "by most used"));
            option.setOnClickListener(view -> {
                if (on) return;
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                prefs.edit().putBoolean("categoriesAz", az).apply();
                fillCategoryPicker(holder, selected[0], onPick);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginStart(dp(6));
            sort.addView(option, params);
        }
        holder.addView(sort);

        Map<String, Integer> usage = ledger.categoryUsage();
        List<String> ordered = new ArrayList<>(CustomCategories.all(this));
        ordered.remove(Categories.OTHER);
        if (alphabetical) ordered.sort(String.CASE_INSENSITIVE_ORDER);
        else ordered.sort((a, b) -> Integer.compare(usage.getOrDefault(b, 0), usage.getOrDefault(a, 0)));
        ordered.add(Categories.OTHER);
        FlowLayout flow = chips(ordered.toArray(new String[0]), selected[0], pick);
        int shown = alphabetical ? ordered.size() : 10;
        List<View> hidden = new ArrayList<>();
        for (int i = shown; i < ordered.size(); i++) {
            if (ordered.get(i).equals(selected[0])) continue;
            View chip = flow.getChildAt(i);
            chip.setVisibility(View.GONE);
            hidden.add(chip);
        }
        if (!hidden.isEmpty()) {
            TextView more = chip("More…", false);
            more.setContentDescription("Show " + hidden.size() + " more categories");
            more.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                for (View chip : hidden) chip.setVisibility(View.VISIBLE);
                more.setVisibility(View.GONE);
            });
            flow.addView(more);
        }
        TextView add = chip("+  New", false);
        add.setTextColor(p.link());
        add.setContentDescription("New category");
        add.setOnClickListener(view -> categorySheet(null, name -> {
            pick.accept(name);
            if (holder.isAttachedToWindow()) fillCategoryPicker(holder, name, onPick);
        }));
        flow.addView(add);
        holder.addView(flow);
    }

    /** Create a category, or rename, recolour or delete one of yours. */
    private void categorySheet(String editing, Consumer<String> onSaved) {
        Sheet sheet = new Sheet(editing == null ? "New category" : "Edit category");
        EditText name = field(sheet.body, "Name", editing == null ? "" : editing,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setHint("e.g. Chama, Gym, Pets");
        label(sheet.body, "Colour");
        Set<Integer> taken = new HashSet<>(CustomCategories.custom(this).values());
        for (Map.Entry<String, Integer> used : ledger.categoryUsage().entrySet()) taken.add(Palette.DARK.tint(used.getKey()));
        int[] color = {editing != null ? Palette.DARK.tint(editing) : Categories.SWATCHES[0]};
        if (editing == null) {
            for (int swatch : Categories.SWATCHES) if (!taken.contains(swatch)) { color[0] = swatch; break; }
        }
        FlowLayout swatches = new FlowLayout(this, dp(12));
        List<View> circles = new ArrayList<>();
        for (int swatch : Categories.SWATCHES) {
            int size = dp(38);
            View circle = new View(this) {
                @Override protected void onMeasure(int widthSpec, int heightSpec) {
                    setMeasuredDimension(size, size);
                }
            };
            circle.setContentDescription("Colour");
            circles.add(circle);
            Runnable style = () -> {
                GradientDrawable fill = oval(swatch);
                if (swatch == color[0]) fill.setStroke(dp(3), p.ink());
                circle.setBackground(fill);
                circle.setSelected(swatch == color[0]);
            };
            style.run();
            circle.setTag(style);
            circle.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                color[0] = swatch;
                for (View other : circles) ((Runnable) other.getTag()).run();
            });
            swatches.addView(circle, new ViewGroup.LayoutParams(dp(38), dp(38)));
        }
        sheet.body.addView(swatches);
        // An icon to know it by: guessed from the name until you pick one yourself.
        label(sheet.body, "Icon");
        String mine = editing == null ? null : CustomCategories.customIcon(editing);
        String[] icon = {mine != null ? mine : Icons.suggest(editing == null ? "" : editing)};
        boolean[] picked = {mine != null};
        FlowLayout icons = new FlowLayout(this, dp(10));
        List<ImageView> tiles = new ArrayList<>();
        Runnable styleIcons = () -> {
            for (ImageView tile : tiles) {
                boolean on = tile.getTag().equals(icon[0]);
                tile.setBackground(on ? oval(color[0]) : oval(p.faint()));
                tile.setImageTintList(ColorStateList.valueOf(on ? Color.WHITE : p.muted()));
                tile.setSelected(on);
            }
        };
        for (Map.Entry<String, Integer> option : Icons.ALL.entrySet()) {
            ImageView tile = new ImageView(this);
            tile.setImageResource(option.getValue());
            tile.setTag(option.getKey());
            tile.setPadding(dp(9), dp(9), dp(9), dp(9));
            tile.setContentDescription(option.getKey() + " icon");
            tile.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                icon[0] = option.getKey();
                picked[0] = true;
                styleIcons.run();
            });
            tiles.add(tile);
            icons.addView(tile, new ViewGroup.LayoutParams(dp(42), dp(42)));
        }
        styleIcons.run();
        for (View circle : circles) {
            Runnable before = (Runnable) circle.getTag();
            circle.setTag((Runnable) () -> { before.run(); styleIcons.run(); });
        }
        if (editing == null) name.addTextChangedListener(onType(() -> {
            if (picked[0]) return;
            icon[0] = Icons.suggest(name.getText().toString());
            styleIcons.run();
        }));
        sheet.body.addView(icons);
        gap(sheet.body, 20);
        sheet.body.addView(pillButton(editing == null ? "Add category" : "Save", true, () -> {
            String typed = name.getText().toString().strip();
            String problem = CustomCategories.problem(this, typed, editing);
            String same = editing == null ? null : CustomCategories.all(this).stream()
                    .filter(other -> other.equalsIgnoreCase(typed) && !other.equals(editing)).findFirst().orElse(null);
            if (same != null) {
                // Renaming to a name you already have means the two are one category.
                sheet.dialog.dismiss();
                confirmMerge(editing, same);
                return;
            }
            if (problem != null) { name.setError(problem); return; }
            if (editing == null) {
                CustomCategories.put(this, typed, color[0], icon[0]);
                quiet("Added " + typed);
            } else {
                CustomCategories.rename(this, editing, typed, color[0], icon[0]);
                if (!typed.equals(editing)) ledger.moveCategory(editing, typed);
                if (editing.equals(category)) category = typed;
                quiet(typed.equals(editing) ? "Saved " + typed : "Renamed to " + typed);
            }
            buzz(sheet.body, HapticFeedbackConstants.CONFIRM);
            sheet.dialog.dismiss();
            if (onSaved != null) onSaved.accept(typed);
            refreshAfterChange();
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (editing != null && ledger.categoryUsage().getOrDefault(editing, 0) > 0) {
            gap(sheet.body, 8);
            sheet.body.addView(pillButton("Move its payments into another", false, () -> {
                sheet.dialog.dismiss();
                mergeSheet(editing);
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        if (editing != null) {
            gap(sheet.body, 8);
            TextView delete = dangerButton("Delete category");
            delete.setOnClickListener(view -> {
                sheet.dialog.dismiss();
                int uses = ledger.categoryUsage().getOrDefault(editing, 0);
                confirmSheet("Delete " + editing + "?",
                        (uses == 0 ? "Nothing uses it yet." : (uses == 1 ? "Its 1 payment moves" : "Its " + uses + " payments move") + " to Other.")
                                + " Payees you told Rill to remember for it move to Other too.",
                        "Delete", true, () -> {
                            ledger.moveCategory(editing, Categories.OTHER);
                            CustomCategories.remove(this, editing);
                            if (editing.equals(category)) category = null;
                            refreshAfterChange();
                            toast("Deleted " + editing);
                        });
            });
            sheet.body.addView(delete, new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        sheet.show();
        if (editing == null) name.post(() -> {
            name.requestFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(name, 0);
        });
    }

    private void manageCategories() {
        Sheet sheet = new Sheet("Categories");
        text(sheet.body, "Tap one to rename it, or to move its payments into another when two mean the same thing.", 14, p.muted(), false);
        gap(sheet.body, 16);
        Map<String, Integer> usage = ledger.categoryUsage();
        label(sheet.body, "Yours");
        LinearLayout yours = group(sheet.body, p.surfaceAlt());
        for (String name : CustomCategories.custom(this).keySet()) {
            categoryRow(yours, name, usage.getOrDefault(name, 0), () -> { sheet.dialog.dismiss(); categorySheet(name, null); });
        }
        LinearLayout add = settingsRow(yours, 0, 0, "New category", null, null, () -> { sheet.dialog.dismiss(); categorySheet(null, null); });
        ((TextView) ((LinearLayout) add.getChildAt(0)).getChildAt(0)).setTextColor(p.link());

        List<String> used = new ArrayList<>();
        List<String> unused = new ArrayList<>();
        for (String name : Categories.NAMES) {
            if (name.equals(Categories.UNCATEGORIZED)) continue;
            (usage.getOrDefault(name, 0) > 0 ? used : unused).add(name);
        }
        used.sort((a, b) -> Integer.compare(usage.get(b), usage.get(a)));
        gap(sheet.body, 18);
        label(sheet.body, "Built in");
        if (!used.isEmpty()) {
            LinearLayout builtIn = group(sheet.body, p.surfaceAlt());
            for (String name : used) {
                categoryRow(builtIn, name, usage.get(name), () -> { sheet.dialog.dismiss(); mergeSheet(name); });
            }
        }
        if (!unused.isEmpty()) {
            TextView rest = text(sheet.body, (used.isEmpty() ? "" : "Not used yet: ") + String.join(", ", unused), 13, p.muted(), false);
            rest.setPadding(dp(6), dp(10), dp(6), 0);
        }
        sheet.show();
    }

    private void categoryRow(LinearLayout group, String name, int uses, Runnable onClick) {
        LinearLayout row = settingsRow(group, 0, 0, name, null, valueChevron(uses == 1 ? "1 payment" : uses + " payments"), onClick);
        row.addView(iconBadge(Icons.category(name), p.tint(name), Color.WHITE, 34), 0);
        ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).setMarginEnd(dp(14));
        row.setMinimumHeight(dp(56));
    }

    /** Pick where a category's payments go, for two categories that mean the same thing. */
    private void mergeSheet(String from) {
        Sheet sheet = new Sheet("Move " + from + " into…");
        boolean custom = CustomCategories.custom(this).containsKey(from);
        text(sheet.body, "Its payments and remembered payees go to the one you pick. "
                + (custom ? from + " is then deleted." : from + " stays, empty, as it’s built in."), 15, p.muted(), false);
        gap(sheet.body, 16);
        List<String> targets = new ArrayList<>(CustomCategories.all(this));
        targets.remove(from);
        sheet.body.addView(chips(targets.toArray(new String[0]), null, to -> {
            sheet.dialog.dismiss();
            confirmMerge(from, to);
        }));
        sheet.show();
    }

    private void confirmMerge(String from, String to) {
        int uses = ledger.categoryUsage().getOrDefault(from, 0);
        boolean custom = CustomCategories.custom(this).containsKey(from);
        confirmSheet("Move " + from + " into " + to + "?",
                (uses == 0 ? "Nothing is tagged " + from + " yet." : (uses == 1 ? "1 payment" : uses + " payments") + " become " + to + ".")
                        + (custom ? " " + from + " is deleted." : "") + " You can’t undo this in one step.",
                "Move into " + to, false, () -> {
                    ledger.moveCategory(from, to);
                    if (custom) CustomCategories.remove(this, from);
                    if (from.equals(category)) category = to;
                    refreshAfterChange();
                    toast(uses == 1 ? "Moved 1 payment to " + to : "Moved " + uses + " payments to " + to);
                });
    }

    private void pickReminder() {
        String[] labels = {"Off", "Every day", "Every 2 days", "Every 3 days", "Every week", "Every 2 weeks"};
        int[] days = {0, 1, 2, 3, 7, 14};
        int current = PlanAlerts.remindDays(this);
        String selected = labels[3];
        for (int i = 0; i < days.length; i++) if (days[i] == current) selected = labels[i];
        Sheet sheet = new Sheet("Remind me to invest");
        text(sheet.body, "Once your batch is ready, Rill reminds you this often until you invest and record the deposit.", 15, p.muted(), false);
        gap(sheet.body, 16);
        sheet.body.addView(chips(labels, selected, choice -> {
            int index = Arrays.asList(labels).indexOf(choice);
            PlanAlerts.setRemindDays(this, days[index]);
            sheet.dialog.dismiss();
            render(true);
            toast(days[index] == 0 ? "Reminders off. You’ll still hear once when a batch is ready." : "Reminders " + choice.toLowerCase(Locale.ROOT));
        }));
        sheet.show();
    }

    private static String reminderLabel(int days) {
        return switch (days) {
            case 0 -> "Off";
            case 1 -> "Every day";
            case 7 -> "Every week";
            case 14 -> "Every 2 weeks";
            default -> "Every " + days + " days";
        };
    }

    private void saveAndContinue(Sheet sheet, Entry entry, String kind, String category, boolean remember, List<Entry> queue) {
        buzz(sheet.body, HapticFeedbackConstants.CONFIRM);
        boolean wasReviewed = ledger.reviewed().contains(entry.source() + ":" + entry.reference());
        String previousRule = ledger.ruleFor(entry.merchant());
        sheet.dialog.dismiss();
        if (!ledger.edit(entry, kind, category, remember)) {
            problem("This payment changed", "Open it again to see it as it is now.");
            refreshAfterChange();
            return;
        }
        String key = Categories.key(entry.merchant());
        // Switching "Always use" off and picking a category drops the old rule.
        if (!remember && previousRule != null && kind.equals("expense")) ledger.removeRule(key);
        ReviewAlerts.dismiss(this, entry.reference());
        Entry saved = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), kind, category);
        long saving = SavingPlan.load(this).contribution(saved);
        String message = kind.equals("transfer") ? "Kept as a transfer"
                : kind.equals("expense") ? category + (saving > 0 ? " · " + Money.format(saving) + " to " + fund() : "")
                : "Saved as " + typeName(kind);
        Runnable undo = () -> {
            ledger.restoreTag(entry, wasReviewed);
            if (previousRule != null) ledger.addRule(key, previousRule);
            else if (remember) ledger.removeRule(key);
            refreshAfterChange();
        };
        refreshAfterChange();
        List<Entry> rest = pendingQueue(queue);
        if (!rest.isEmpty()) {
            List<Entry> after = new ArrayList<>(rest.subList(1, rest.size()));
            edit(rest.get(0), after, Names.pretty(entry.merchant()) + " → " + message, () -> {
                undo.run();
                edit(entry, rest, null, null);
            });
            return;
        }
        snack((queue.isEmpty() ? "" : "All caught up. ") + (kind.equals("expense") ? "Saved as " + message : message), "Undo", undo);
    }

    /** Drops payments from a queue that no longer need a category, such as ones a remembered rule just covered. */
    private List<Entry> pendingQueue(List<Entry> queue) {
        Set<String> reviewed = ledger.reviewed();
        List<Entry> rest = new ArrayList<>();
        for (Entry queued : queue) {
            Entry fresh = ledger.find(queued.source(), queued.reference());
            if (fresh != null && needsReview(fresh, reviewed)) rest.add(fresh);
        }
        return rest;
    }

    private void deleteWithUndo(Entry entry) {
        boolean wasReviewed = ledger.reviewed().contains(entry.source() + ":" + entry.reference());
        ledger.remove(entry);
        ReviewAlerts.dismiss(this, entry.reference());
        refreshAfterChange();
        snack("Deleted " + Names.pretty(entry.merchant()), "Undo", () -> {
            ledger.restore(entry, wasReviewed);
            refreshAfterChange();
        });
    }



    private void addMenu() {
        menuSheet("Add to Rill",
                new String[]{"Add a transaction", "Import past messages", "Paste M-PESA messages", "Import a bank statement"},
                new String[]{"Cash, or anything Rill didn’t catch", "M-PESA and your banks, from your SMS inbox", "Copied from somewhere else", "Equity, I&M, SBM or KCB, as CSV"},
                new int[]{R.drawable.ic_pen, R.drawable.ic_bell, R.drawable.ic_paste, R.drawable.ic_bank},
                index -> {
                    switch (index) {
                        case 0 -> addManual(null);
                        case 1 -> importSms();
                        case 2 -> paste("");
                        default -> chooseBank();
                    }
                });
    }

    private Dialog manualEntryDialog;

    private void addManual(LocalDate initialDate) {
        if (manualEntryDialog != null && manualEntryDialog.isShowing()) return;
        Sheet sheet = new Sheet("Add a transaction");
        manualEntryDialog = sheet.dialog;
        sheet.dialog.setOnDismissListener(dialog -> manualEntryDialog = null);
        String[] kind = {"expense"};
        String[] account = {"Cash"};
        String[] picked = {null};
        LocalDate[] date = {initialDate == null ? LocalDate.now(NAIROBI) : initialDate};
        TextView[] accountLabel = new TextView[1];
        EditText[] descriptionBox = new EditText[1];
        LinearLayout[] categorySection = new LinearLayout[1];

        sheet.body.addView(chips(new String[]{"Expense", "Income"}, "Expense", choice -> {
            kind[0] = choice.toLowerCase(Locale.ROOT);
            boolean income = kind[0].equals("income");
            // Money in has no category, so the picker goes rather than taking a pick it would drop.
            accountLabel[0].setText(income ? "Received in" : "Paid from");
            descriptionBox[0].setHint(income ? "e.g. Salary, or a chama payout" : "e.g. Mama mboga");
            categorySection[0].setVisibility(income ? View.GONE : View.VISIBLE);
        }));
        gap(sheet.body, 12);
        EditText amount = field(sheet.body, "Amount (KSh)", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText description = field(sheet.body, "Description", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        description.setHint("e.g. Mama mboga");
        descriptionBox[0] = description;
        accountLabel[0] = label(sheet.body, "Paid from");
        List<String> paidFrom = new ArrayList<>();
        paidFrom.add("Cash");
        paidFrom.addAll(Accounts.banks(this));
        sheet.body.addView(chips(paidFrom.toArray(new String[0]), "Cash", choice -> account[0] = choice));
        gap(sheet.body, 12);
        label(sheet.body, "Date");
        // Most things added by hand happened today or yesterday, so those are a tap; anything else opens a calendar.
        LocalDate today = LocalDate.now(NAIROBI);
        LocalDate yesterday = today.minusDays(1);
        String other = "Pick a date";
        String[] dayOptions = {"Today", "Yesterday", date[0].isBefore(yesterday) ? date[0].format(DAY_YEAR) : other};
        String firstDay = date[0].equals(today) ? "Today" : date[0].equals(yesterday) ? "Yesterday" : dayOptions[2];
        TextView[] otherDay = new TextView[1];
        FlowLayout days = chips(dayOptions, firstDay, choice -> {
            date[0] = choice.equals("Today") ? today : yesterday;
            otherDay[0].setText(other);
        });
        TextView pickDay = (TextView) days.getChildAt(2);
        otherDay[0] = pickDay;
        pickDay.setOnClickListener(view -> {
            buzz(view, HapticFeedbackConstants.CLOCK_TICK);
            DatePickerDialog picker = new DatePickerDialog(this, (dialog, y, m, d) -> {
                date[0] = LocalDate.of(y, m + 1, d);
                boolean recent = !date[0].isBefore(yesterday);
                pickDay.setText(recent ? other : date[0].format(DAY_YEAR));
                for (int i = 0; i < 3; i++) {
                    styleChip((TextView) days.getChildAt(i), i == (date[0].equals(today) ? 0 : date[0].equals(yesterday) ? 1 : 2));
                }
            }, date[0].getYear(), date[0].getMonthValue() - 1, date[0].getDayOfMonth());
            picker.getDatePicker().setMaxDate(today.atTime(LocalTime.MAX).atZone(NAIROBI).toInstant().toEpochMilli());
            picker.show();
        });
        sheet.body.addView(days);
        gap(sheet.body, 12);
        LinearLayout categoryHolder = column();
        categorySection[0] = categoryHolder;
        label(categoryHolder, "Category");
        categoryHolder.addView(categoryPicker(null, choice -> picked[0] = choice));
        sheet.body.addView(categoryHolder);
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Add", true, () -> {
            long cents;
            try {
                String typed = amount.getText().toString().trim().replace(",", "");
                if (!typed.matches("\\d{1,9}(?:\\.\\d{1,2})?")) throw new NumberFormatException();
                cents = new BigDecimal(typed).movePointRight(2).longValueExact();
                if (cents <= 0) throw new NumberFormatException();
            } catch (NumberFormatException | ArithmeticException invalid) {
                amount.setError("Enter an amount, like 250 or 99.50");
                return;
            }
            String name = description.getText().toString().trim();
            if (name.isEmpty()) { description.setError("Add a short description"); return; }
            if (name.length() > 100) name = name.substring(0, 100);
            String cat = kind[0].equals("expense") ? (picked[0] == null ? "Uncategorized" : picked[0]) : "Uncategorized";
            LocalTime time = date[0].equals(LocalDate.now(NAIROBI)) ? LocalTime.now(NAIROBI) : LocalTime.NOON;
            long when = date[0].atTime(time).atZone(NAIROBI).toInstant().toEpochMilli();
            String reference = "MAN-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT);
            Entry added = new Entry(account[0], reference, when, name, cents, 0, kind[0], cat);
            ledger.addManual(added);
            sheet.dialog.dismiss();
            snack("Added " + Money.format(cents) + " · " + Names.pretty(name), "Undo", () -> { ledger.remove(added); refreshAfterChange(); });
            YearMonth chosenMonth = YearMonth.from(date[0]);
            monthOffset = (int) Math.max(0, java.time.temporal.ChronoUnit.MONTHS.between(chosenMonth, YearMonth.now(NAIROBI)));
            tab = TAB_ANALYTICS; incomeMode = kind[0].equals("income"); category = null; source = ALL; onlyReview = false; query = "";
            refreshAfterChange();
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        sheet.show();
        amount.requestFocus();
    }

    // ---------------------------------------------------------------- plan and funding

    private void editPlan(SavingPlan current) {
        Sheet sheet = new Sheet("Saving rule");
        text(sheet.body, "Every time you pay, Rill sets aside an amount for " + fund() + ". You invest it in batches, by M-PESA or from your bank.", 14, p.muted(), false);
        gap(sheet.body, 14);
        String[] mode = {current.mode()};
        label(sheet.body, "Rule");
        LinearLayout valueHolder = column();
        TextView valueLabel = label(null, "");
        EditText value = field(null, null, Integer.toString(current.value()), InputType.TYPE_CLASS_NUMBER);
        EditText cap = field(null, null, Integer.toString(current.cap()), InputType.TYPE_CLASS_NUMBER);
        EditText batch = field(null, null, Integer.toString(current.batch()), InputType.TYPE_CLASS_NUMBER);
        TextView example = new TextView(this);
        Runnable update = () -> {
            valueLabel.setText(switch (mode[0]) {
                case "Fixed amount" -> "Amount per payment (KSh)";
                case "Round-up" -> "Round up to the next (KSh)";
                default -> "Percentage of each payment (%)";
            });
            try {
                SavingPlan draft = new SavingPlan(mode[0], Integer.parseInt(value.getText().toString().trim()),
                        Integer.parseInt(cap.getText().toString().trim()), 100, false, 1);
                long fare = draft.contribution(new Entry("Cash", "x", 2, "x", 10_000, 0, "expense", "Transport"));
                long shop = draft.contribution(new Entry("Cash", "x", 2, "x", 124_000, 0, "expense", "Groceries"));
                example.setText("A KSh 100 fare adds " + Money.format(fare) + ". A KSh 1,240 shop adds " + Money.format(shop) + ".");
            } catch (NumberFormatException incomplete) {
                example.setText("");
            }
        };
        sheet.body.addView(chips(new String[]{"Percentage", "Fixed amount", "Round-up"}, current.mode(), choice -> {
            mode[0] = choice;
            value.setText(choice.equals(current.mode()) ? Integer.toString(current.value())
                    : choice.equals("Round-up") ? "50" : "10");
            update.run();
        }));
        gap(sheet.body, 12);
        valueHolder.addView(valueLabel);
        valueHolder.addView(value);
        sheet.body.addView(valueHolder);
        label(sheet.body, "Most to set aside from one payment (KSh)");
        sheet.body.addView(cap);
        label(sheet.body, "Invest when it reaches (KSh, at least 100)");
        sheet.body.addView(batch);
        example.setTextColor(p.positive());
        example.setTextSize(14);
        example.setTypeface(medium());
        example.setPadding(0, dp(10), 0, dp(4));
        sheet.body.addView(example);
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { update.run(); }
        };
        value.addTextChangedListener(watcher);
        cap.addTextChangedListener(watcher);
        update.run();

        CheckBox ziidi = new CheckBox(this);
        ziidi.setText("Skip M-PESA payments. Ziidi or JiPay already saves from them.");
        ziidi.setTextColor(p.ink());
        ziidi.setTextSize(14);
        ziidi.setChecked(current.ziidi());
        ziidi.setPadding(dp(4), dp(8), 0, dp(8));
        sheet.body.addView(ziidi);
        CheckBox month = new CheckBox(this);
        if (!current.active()) {
            month.setText("Also count payments from earlier this month");
            month.setTextColor(p.ink());
            month.setTextSize(14);
            month.setPadding(dp(4), dp(8), 0, dp(8));
            sheet.body.addView(month);
        } else {
            text(sheet.body, "Changing the rule recalculates everything since " + shortDate(current.start()) + ". Recorded deposits are kept.", 13, p.muted(), false);
        }
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Save rule", true, () -> {
            Integer v = whole(value, 1, mode[0].equals("Percentage") ? 100 : 100_000,
                    mode[0].equals("Percentage") ? "Enter 1 to 100" : "Enter 1 to 100,000");
            Integer c = whole(cap, 1, 100_000, "Enter 1 to 100,000");
            Integer b = whole(batch, SavingPlan.ETICA_MINIMUM, 1_000_000, "Invest at least KSh 100");
            if (v == null || c == null || b == null) return;
            long start = current.active() ? current.start() : month.isChecked()
                    ? LocalDate.now(NAIROBI).withDayOfMonth(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli()
                    : LocalDate.now(NAIROBI).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
            prefs.edit().putString("mode", mode[0]).putInt("value", v).putInt("cap", c)
                    .putInt("batch", b).putBoolean("ziidi", ziidi.isChecked()).putLong("start", start).apply();
            sheet.dialog.dismiss();
            refreshAfterChange();
            toast(current.active() ? "Saving rule updated" : "Saving rule on");
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (current.active()) {
            TextView stop = text(sheet.body, "Turn off saving rule", 15, p.danger(), true);
            stop.setGravity(Gravity.CENTER);
            stop.setPadding(0, dp(14), 0, dp(6));
            clickable(stop, () -> {
                sheet.dialog.dismiss();
                confirmSheet("Turn off the saving rule?", "Rill stops setting money aside. Your transactions and deposit records stay.",
                        "Turn off", true, () -> {
                            prefs.edit().remove("start").apply();
                            refreshAfterChange();
                            toast("Saving rule off. Nothing more is set aside.");
                        });
            });
        }
        sheet.show();
    }

    private void editMember() {
        Accounts.Platform platform = Accounts.current(this);
        Sheet sheet = new Sheet(platform.name() + " member number");
        text(sheet.body, (platform.byPayBill() ? "M-PESA asks for this as the account number when you pay PayBill " + platform.paybill() + ". " : "")
                + "It’s also the reference for bank transfers. Include any suffix exactly as " + platform.name() + " shows it.", 14, p.muted(), false);
        gap(sheet.body, 10);
        EditText member = field(sheet.body, null, platform.member(), InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        member.setHint("Member number");
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Save", true, () -> {
            String typed = member.getText().toString().trim();
            if (!typed.isEmpty() && !typed.matches("[A-Za-z0-9][A-Za-z0-9/._-]{1,31}")) {
                member.setError("Use letters, numbers and - / . _ only");
                return;
            }
            Accounts.put(this, platform.withMember(typed.toUpperCase(Locale.ROOT)));
            int marked = ledger.markInvestments(Accounts.members(this));
            sheet.dialog.dismiss();
            refreshAfterChange();
            if (marked > 0) toast("Member number saved · " + marked + (marked == 1 ? " payment" : " payments") + " now count as invested");
            else quiet(typed.isEmpty() ? "Member number removed" : "Member number saved");
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
        member.requestFocus();
    }

    private void invest(long cents) {
        Accounts.Platform platform = Accounts.current(this);
        if (platform.id().equals(Accounts.ZIIDI)) {
            // Ziidi is M-PESA's own fund: no PayBill, you invest from the M-PESA app.
            Sheet sheet = new Sheet("Invest " + Money.format(cents));
            text(sheet.body, "Into Ziidi, M-PESA’s money market fund. In the M-PESA app open Ziidi and choose Invest, or dial *334# and pick Ziidi.",
                    14, p.muted(), false);
            gap(sheet.body, 12);
            copyRow(sheet.body, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
            gap(sheet.body, 14);
            sheet.body.addView(pillButton("Open M-PESA", true, this::openMpesa), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(sheet.body, 10);
            text(sheet.body, "M-PESA’s receipt for it counts toward your plan by itself.", 13, p.muted(), false);
            sheet.show();
            return;
        }
        boolean[] byBank = {!platform.byPayBill() && platform.byBank()};
        Sheet sheet = new Sheet("Invest " + Money.format(cents));
        text(sheet.body, "Into " + platform.name() + ". Choose how you’ll pay.", 14, p.muted(), false);
        gap(sheet.body, 12);
        LinearLayout route = column();
        Runnable[] draw = new Runnable[1];
        sheet.body.addView(segmented(new String[]{"M-PESA PayBill", "Bank transfer"}, byBank[0] ? 1 : 0, index -> {
            byBank[0] = index == 1;
            draw[0].run();
        }));
        gap(sheet.body, 14);
        sheet.body.addView(route);
        draw[0] = () -> {
            route.removeAllViews();
            // Rebuild the segmented control's state by redrawing it alongside the route.
            ViewGroup parent = (ViewGroup) route.getParent();
            int at = parent.indexOfChild(route) - 2;
            parent.removeViewAt(at);
            parent.addView(segmented(new String[]{"M-PESA PayBill", "Bank transfer"}, byBank[0] ? 1 : 0, index -> {
                byBank[0] = index == 1;
                draw[0].run();
            }), at);
            if (!byBank[0]) investByPayBill(route, sheet, platform, cents);
            else investByBank(route, sheet, platform, cents);
        };
        if (!byBank[0]) investByPayBill(route, sheet, platform, cents);
        else investByBank(route, sheet, platform, cents);
        sheet.show();
    }

    private void investByPayBill(LinearLayout route, Sheet sheet, Accounts.Platform platform, long cents) {
        if (!platform.byPayBill()) {
            text(route, platform.name() + " has no PayBill number saved. Add one, or pay by bank transfer.", 15, p.muted(), false);
            gap(route, 12);
            route.addView(pillButton("Add PayBill details", true, () -> { sheet.dialog.dismiss(); platformSheet(platform); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            return;
        }
        text(route, "In M-PESA, choose Lipa na M-PESA › Pay Bill and enter these. Check them on the confirmation screen before your PIN.", 14, p.muted(), false);
        gap(route, 12);
        copyRow(route, "Business number", platform.paybill(), platform.paybill());
        memberRow(route, sheet, platform, "Account number");
        copyRow(route, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
        gap(route, 14);
        route.addView(pillButton("Open M-PESA", true, this::openMpesa), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        platformAppButton(route, platform);
        gap(route, 10);
        text(route, "When M-PESA’s receipt arrives, Rill offers to count it toward your plan.", 13, p.muted(), false);
    }

    private void investByBank(LinearLayout route, Sheet sheet, Accounts.Platform platform, long cents) {
        if (!platform.byBank()) {
            text(route, "To invest from your bank, " + platform.name() + " gives you a collection account: its bank, account name and number. "
                    + "Find them on " + platform.name() + "’s website, app or statement, or ask their support, then save them here once.", 15, p.muted(), false);
            gap(route, 12);
            route.addView(pillButton("Add bank details", true, () -> { sheet.dialog.dismiss(); platformSheet(platform); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            return;
        }
        text(route, "In your bank’s app, send money to this account. PesaLink or a same-bank transfer arrives within minutes; EFT can take a day or two. "
                + "Put your member number as the reference so " + platform.name() + " knows it’s yours.", 14, p.muted(), false);
        gap(route, 12);
        copyRow(route, "Bank", platform.bank(), platform.bank());
        if (!platform.accountName().isEmpty()) copyRow(route, "Account name", platform.accountName(), platform.accountName());
        copyRow(route, "Account number", platform.accountNumber(), platform.accountNumber());
        memberRow(route, sheet, platform, "Reference");
        copyRow(route, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
        gap(route, 14);
        long pending = cents;
        route.addView(pillButton("I’ve sent it · Record deposit", true, () -> { sheet.dialog.dismiss(); recordFunding(pending); }),
                new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        platformAppButton(route, platform);
        gap(route, 10);
        text(route, "Bank transfers don’t send Rill a receipt, so record the deposit once it’s gone. Your bank’s reference is the code to use.", 13, p.muted(), false);
    }

    private void memberRow(LinearLayout route, Sheet sheet, Accounts.Platform platform, String label) {
        if (platform.member().isEmpty()) {
            LinearLayout missing = card(route, p.warnBg(), 0);
            text(missing, "Add your " + platform.name() + " member number", 15, p.warn(), true);
            text(missing, "It’s the " + label.toLowerCase(Locale.ROOT) + " for this payment.", 13, p.warn(), false);
            clickable(missing, () -> { sheet.dialog.dismiss(); editMember(); });
        } else {
            copyRow(route, label, platform.member(), platform.member());
        }
    }

    private void platformAppButton(LinearLayout route, Accounts.Platform platform) {
        if (platform.app().isEmpty() && platform.site().isEmpty()) return;
        gap(route, 8);
        route.addView(pillButton("Open " + platform.name(), false, () -> {
            if (!platform.app().isEmpty()) openApp(platform.app(), platform.site().isEmpty() ? "https://www.google.com/search?q=" + Uri.encode(platform.name()) : platform.site());
            else openUrl(platform.site());
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
    }

    // ---------------------------------------------------------------- banks and platforms

    private void choosePlatform() {
        List<Accounts.Platform> all = Accounts.platforms(this);
        String current = Accounts.current(this).id();
        Sheet sheet = new Sheet("Investment platform");
        text(sheet.body, "Where your saving rule’s money goes. Deposits you’ve recorded stay as they are.", 14, p.muted(), false);
        gap(sheet.body, 10);
        for (Accounts.Platform platform : all) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(12), dp(4), dp(12));
            if (Icons.logo(platform.name()) != 0) {
                View logo = mark(platform.name(), 0, 36);
                ((LinearLayout.LayoutParams) logo.getLayoutParams()).setMarginEnd(dp(14));
                row.addView(logo);
            }
            LinearLayout copy = column();
            text(copy, platform.name(), 16, p.ink(), platform.id().equals(current));
            List<String> ways = new ArrayList<>();
            if (platform.byPayBill()) ways.add("PayBill " + platform.paybill());
            if (platform.byBank()) ways.add(platform.bank() + " transfer");
            text(copy, platform.id().equals(Accounts.ZIIDI) ? "M-PESA’s fund · invest from the M-PESA app"
                    : ways.isEmpty() ? "No payment details yet" : String.join(" · ", ways), 13, p.muted(), false);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            if (platform.id().equals(current)) {
                TextView tick = text(null, "✓", 18, p.positive(), true);
                tick.setPadding(dp(8), 0, dp(10), 0);
                row.addView(tick);
            }
            if (!platform.id().equals(Accounts.ZIIDI)) {
                TextView edit = smallPill("Edit", false);
                edit.setOnClickListener(view -> { sheet.dialog.dismiss(); platformSheet(platform); });
                row.addView(edit);
            }
            clickable(row, () -> {
                buzz(row, HapticFeedbackConstants.CLOCK_TICK);
                Accounts.setCurrent(this, platform.id());
                sheet.dialog.dismiss();
                refreshAfterChange();
                quiet("Investing with " + platform.name());
            }, 16);
            sheet.body.addView(row);
        }
        sheet.show();
    }

    /** Your details with a supported platform: member number, and its bank route if you pay by bank. */
    private void platformSheet(Accounts.Platform editing) {
        Sheet sheet = new Sheet(editing.name());
        text(sheet.body, (editing.byPayBill() ? "M-PESA PayBill " + editing.paybill() + ". " : "")
                + "Copy your member number from " + editing.name() + "’s app or statement. Add its bank account only if you pay by bank.", 14, p.muted(), false);
        gap(sheet.body, 12);
        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        int code = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        EditText member = field(sheet.body, "Your member number", editing.member(), code);
        label(sheet.body, "Bank transfer");
        EditText bank = field(sheet.body, null, editing.bank(), text);
        bank.setHint("Bank, e.g. Stanbic");
        EditText accountName = field(sheet.body, null, editing.accountName(), text);
        accountName.setHint("Account name");
        EditText accountNumber = field(sheet.body, null, editing.accountNumber(), code);
        accountNumber.setHint("Account number");
        gap(sheet.body, 8);
        sheet.body.addView(pillButton("Save", true, () -> {
            String m = member.getText().toString().strip().toUpperCase(Locale.ROOT);
            if (!m.isEmpty() && !m.matches("[A-Z0-9][A-Z0-9/._-]{1,31}")) { member.setError("Use letters, numbers and - / . _ only"); return; }
            String b = bank.getText().toString().strip();
            String number = accountNumber.getText().toString().strip().replace(" ", "");
            if (b.isEmpty() != number.isEmpty()) {
                (b.isEmpty() ? bank : accountNumber).setError("Bank and account number go together");
                return;
            }
            Accounts.put(this, new Accounts.Platform(editing.id(), editing.name(), editing.paybill(), m, b,
                    accountName.getText().toString().strip(), number, editing.app(), editing.site()));
            ledger.markInvestments(Accounts.members(this));
            sheet.dialog.dismiss();
            refreshAfterChange();
            quiet("Saved");
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
    }

    /**
     * The institutions Rill reads, how much it has read from each, and any message from them it
     * couldn't read. Only these are read, so their every alert is accounted for.
     */
    private void supportedPage() {
        Sheet sheet = page("Supported", "Rill reads these by their official sender names, and only these. "
                + "Messages from anyone else, or from a phone number posing as a bank, are ignored.");
        Map<String, Ledger.Activity> activity = ledger.activity();
        LinearLayout group = group(sheet.body, p.surfaceAlt());
        for (Institutions.Institution institution : Institutions.ALL) {
            if (institution.type() == Institutions.Type.TRANSFER_NETWORK) continue;
            Ledger.Activity seen = activity.get(institution.name());
            if (institution == Institutions.MPESA) {
                Ledger.Activity fuliza = activity.get("Fuliza");
                if (seen != null && fuliza != null) {
                    seen = new Ledger.Activity(seen.movements() + fuliza.movements(), seen.echoes(), Math.max(seen.last(), fuliza.last()));
                }
            }
            String kind = switch (institution.type()) {
                case MOBILE_MONEY -> "Payments, Fuliza, M-Shwari";
                case BANK -> institution == Institutions.KCB ? "Transfers to M-PESA" : "Cards, transfers, deposits, loans";
                case INVESTMENT -> "Deposits and withdrawals";
                default -> "";
            };
            String detail = seen == null ? kind + " · nothing yet"
                    : kind + " · " + (seen.movements() > 0 ? seen.movements() + (seen.movements() == 1 ? " transaction" : " transactions")
                    : seen.echoes() + " confirmations") + " · last " + SHORT.format(Instant.ofEpochMilli(seen.last()));
            LinearLayout row = settingsRow(group, 0, 0, institution.name(), detail, null, null);
            withLogo(row, institution.name());
        }
        List<Ledger.Unread> unread = ledger.unread();
        if (!unread.isEmpty()) {
            gap(sheet.body, 18);
            text(sheet.body, unread.size() == 1 ? "1 message Rill couldn’t read" : unread.size() + " messages Rill couldn’t read", 17, p.ink(), true);
            text(sheet.body, "They may be a new kind of alert. Numbers are hidden. Copy them to send to Rill’s developer, so the next update reads them.",
                    13, p.muted(), false);
            gap(sheet.body, 10);
            LinearLayout list = group(sheet.body, p.surfaceAlt());
            StringBuilder all = new StringBuilder();
            for (Ledger.Unread message : unread.subList(0, Math.min(8, unread.size()))) {
                LinearLayout row = settingsRow(list, 0, 0, message.source() + (message.count() > 1 ? " · " + message.count() + " times" : ""),
                        message.template(), null, null);
                ((TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(1)).setMaxLines(4);
            }
            for (Ledger.Unread message : unread) all.append(message.source()).append(": ").append(message.template()).append("\n\n");
            gap(sheet.body, 10);
            sheet.body.addView(pillButton("Copy them", true, () -> copy("Messages Rill couldn’t read", all.toString().trim())),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(sheet.body, 8);
            sheet.body.addView(pillButton("Clear the list", false, () -> { ledger.forgetUnread(); sheet.dialog.dismiss(); render(true); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        sheet.show();
    }

    private void copyRow(LinearLayout parent, String label, String shown, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(p.surfaceAlt(), 0, 20));
        row.setPadding(dp(18), dp(12), dp(10), dp(12));
        LinearLayout copy = column();
        text(copy, label, 13, p.muted(), false);
        TextView number = text(copy, shown, 18, p.ink(), true);
        number.setTextIsSelectable(true);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView button = smallPill("Copy", true);
        button.setOnClickListener(view -> {
            copy(label, value);
            button.setText("Copied");
            button.postDelayed(() -> button.setText("Copy"), 1800);
        });
        row.addView(button, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        parent.addView(row, params);
    }

    private void recordFunding(long pending) {
        Sheet sheet = new Sheet("Record a deposit");
        text(sheet.body, "For a payment to " + fund() + " you’ve already made, by M-PESA or from your bank. It comes off what’s ready to invest.", 14, p.muted(), false);
        gap(sheet.body, 10);
        EditText amount = field(sheet.body, "Amount paid (KSh)",
                pending >= 10_000 ? Long.toString(Math.min(pending, PAYBILL_MAX_CENTS) / 100) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText reference = field(sheet.body, "M-PESA code or bank reference", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        CheckBox confirmed = new CheckBox(this);
        confirmed.setText("It already shows in my " + fund() + " account");
        confirmed.setTextColor(p.ink());
        confirmed.setTextSize(14);
        confirmed.setPadding(dp(4), dp(8), 0, dp(8));
        sheet.body.addView(confirmed);
        gap(sheet.body, 12);
        sheet.body.addView(pillButton("Record", true, () -> {
            String paymentReference = reference.getText().toString().trim();
            String typed = amount.getText().toString().trim().replace(",", "");
            long cents;
            try {
                if (!typed.matches("\\d{1,9}(?:\\.\\d{1,2})?")) throw new NumberFormatException();
                cents = new BigDecimal(typed).movePointRight(2).longValueExact();
                if (cents < SavingPlan.ETICA_MINIMUM * 100L) throw new NumberFormatException();
            } catch (NumberFormatException | ArithmeticException invalid) {
                amount.setError("Enter the amount paid, at least KSh 100");
                return;
            }
            if (!paymentReference.matches("[A-Za-z0-9][A-Za-z0-9/._-]{2,63}")) {
                reference.setError("Enter the code from the payment receipt");
                return;
            }
            if (!ledger.fund(cents, System.currentTimeMillis(), paymentReference, confirmed.isChecked())) {
                reference.setError("This reference is already recorded");
                return;
            }
            sheet.dialog.dismiss();
            refreshAfterChange();
            toast("Recorded " + Money.format(cents) + " to " + fund());
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
    }

    private void showDeposit(Ledger.Funding deposit) {
        Sheet sheet = new Sheet(Money.format(deposit.cents()));
        text(sheet.body, deposit.confirmed() ? "Confirmed in your " + fund() + " account."
                : "Waiting to show in your " + fund() + " account. Funds usually invest deposits on the next business day.", 15, p.muted(), false);
        gap(sheet.body, 12);
        LinearLayout facts = card(sheet.body, p.surfaceAlt(), 0);
        if (deposit.reference() != null) text(facts, "Reference  " + deposit.reference(), 15, p.ink(), false);
        text(facts, FULL.format(Instant.ofEpochMilli(deposit.time())), 15, p.ink(), false);
        gap(sheet.body, 8);
        if (!deposit.confirmed()) {
            sheet.body.addView(pillButton("It shows in " + fund() + " now", true, () -> {
                sheet.dialog.dismiss();
                ledger.confirmFunding(deposit.id());
                refreshAfterChange();
                quiet("Marked as confirmed");
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(sheet.body, 8);
        }
        TextView delete = dangerButton("Delete this record");
        delete.setOnClickListener(view -> {
            sheet.dialog.dismiss();
            ledger.removeFunding(deposit.id());
            refreshAfterChange();
            snack("Deposit record deleted. " + fund() + " isn’t affected.", "Undo", () -> {
                ledger.fund(deposit.cents(), deposit.time(), deposit.reference(), deposit.confirmed());
                refreshAfterChange();
            });
        });
        sheet.body.addView(delete, new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
    }

    /** An M-PESA payment into the investment platform: by its PayBill name or your member number. */
    private boolean isPlatformReceipt(Entry entry) {
        if (!entry.source().equals("M-PESA") || entry.cents() < SavingPlan.ETICA_MINIMUM * 100L) return false;
        if (!entry.kind().equals("investment")) return false;
        String merchant = Categories.key(entry.merchant());
        Accounts.Platform platform = Accounts.current(this);
        String name = Categories.key(platform.name());
        String member = platform.member().toLowerCase(Locale.ROOT);
        return merchant.equals(name) || merchant.startsWith(name + " ")
                || (!member.isEmpty() && merchant.endsWith(member));
    }

    private void applyCapturedPayment(Entry receipt) {
        confirmSheet("Count " + Money.format(receipt.cents()) + " toward your plan?",
                "Do this if the payment went to your own " + fund() + " account. It comes off what’s ready to invest while it settles.",
                "Count it", false, () -> {
                    Entry current = ledger.find(receipt.source(), receipt.reference());
                    if (current != null && isPlatformReceipt(current)) {
                        ledger.fund(current.cents(), current.time(), current.reference(), false);
                        quiet("Counted toward your plan");
                    } else {
                        problem("That payment changed", "Check the receipt first.");
                    }
                    refreshAfterChange();
                });
    }

    // ---------------------------------------------------------------- system handoffs

    private void openMpesa() {
        Intent app = getPackageManager().getLaunchIntentForPackage("com.safaricom.mpesa.lifestyle");
        if (app != null) launch(app);
        else launch(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "*334#", null)));
    }

    private void openApp(String name, String fallback) {
        Intent app = getPackageManager().getLaunchIntentForPackage(name);
        launch(app == null ? new Intent(Intent.ACTION_VIEW, Uri.parse(fallback)) : app);
    }

    private void openUrl(String url) {
        launch(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    private void appInfo() {
        launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    private void copy(String label, String value) {
        ClipData clip = ClipData.newPlainText(label, value);
        PersistableBundle hints = new PersistableBundle();
        hints.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        clip.getDescription().setExtras(hints);
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
    }

    /** Turns on capture: SMS access first, since it's instant and works when Rill is closed. */
    private void captureSettings() {
        if (!Capture.liveOn(this)) {
            askSmsCapture();
            return;
        }
        long swept = Capture.lastSwept(this);
        String checked = swept == 0 ? "" : " Last checked " + DateUtils.getRelativeTimeSpanString(swept, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS).toString().toLowerCase(Locale.ENGLISH) + ".";
        String message = "On. Payments are logged as each SMS arrives." + checked;
        if (listenerOn()) {
            confirmSheet("Read payment messages", message + " Notification access is on as a backup.", "Done", false, null,
                    "Open App info", this::appInfo);
        } else {
            confirmSheet("Read payment messages", message,
                    "Done", false, null, "Add notification access", this::notificationAccess);
        }
    }

    private void askSmsCapture() {
        if (prefs.getBoolean("askedCapture", false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
            captureBlocked();
            return;
        }
        confirmSheet("Read payment messages",
                "Rill logs each M-PESA payment as the SMS arrives, even when it’s closed.",
                "Allow SMS access", false, () -> {
                    prefs.edit().putBoolean("askedCapture", true).apply();
                    requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS}, CAPTURE_REQUEST);
                }, listenerOn() ? "Not now" : "Use notifications instead", listenerOn() ? null : this::notificationAccess);
    }

    private void captureBlocked() {
        confirmSheet("Allow SMS access in App info",
                "Open App info › Permissions › SMS and choose Allow. "
                        + "If it says “Restricted setting”, tap ⋮ › Allow restricted settings first.",
                "Open App info", false, this::appInfo, listenerOn() ? "Not now" : "Use notifications instead",
                listenerOn() ? null : this::notificationAccess);
    }

    /** The slower backup: reading M-PESA receipts from the SMS app's notifications. */
    private void notificationAccess() {
        confirmSheet("Read payment messages",
                "Rill reads M-PESA receipts from your SMS app’s notifications. Find Rill in the list and turn it on. If it says “Restricted setting”, open App info, tap ⋮ › Allow restricted settings, then try again.",
                "Open settings", false, () -> launch(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
                "Open App info", this::appInfo);
    }

    private void askAlerts() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                || (!shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                    && prefs.getBoolean("askedAlerts", false))) {
            launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } else {
            prefs.edit().putBoolean("askedAlerts", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ALERT_REQUEST);
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == CAPTURE_REQUEST) {
            if (Capture.liveOn(this)) {
                Capture.start(this);
                toast("Rill now reads M-PESA messages as they arrive");
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
                captureBlocked();
            }
            refreshAfterChange();
            return;
        }
        if (request == SMS_REQUEST) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) { Capture.start(this); chooseImportRange(); }
            else if (!shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)) smsBlocked();
            return;
        }
        refreshAfterChange();
    }

    // ---------------------------------------------------------------- importing past messages

    private void importSms() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            chooseImportRange();
            return;
        }
        confirmSheet("Import past messages",
                "Rill turns each message from M-PESA and your banks into a transaction. Android will ask for SMS access.",
                "Continue", false, () -> {
                    prefs.edit().putBoolean("askedSms", true).apply();
                    requestPermissions(new String[]{Manifest.permission.READ_SMS}, SMS_REQUEST);
                }, "Not now", null);
    }

    private void smsBlocked() {
        confirmSheet("Allow SMS access in App info",
                "Open App info › Permissions › SMS and choose Allow. "
                        + "If it says “Restricted setting”, tap ⋮ › Allow restricted settings first.",
                "Open App info", false, this::appInfo, "Paste messages instead", () -> paste(""));
    }

    private void chooseImportRange() {
        String[] labels = {"Last month", "Last 3 months", "Last 6 months", "Last year", "Everything"};
        int[] months = {1, 3, 6, 12, 0};
        Sheet sheet = new Sheet("How far back?");
        text(sheet.body, "Payments already in Rill are skipped, so you can run this again any time.", 15, p.muted(), false);
        gap(sheet.body, 16);
        sheet.body.addView(chips(labels, null, choice -> {
            sheet.dialog.dismiss();
            int back = months[Arrays.asList(labels).indexOf(choice)];
            long since = back == 0 ? 0 : LocalDate.now(NAIROBI).minusMonths(back).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
            runSmsImport(since);
        }));
        sheet.show();
    }

    private void runSmsImport(long since) {
        answer("Reading your messages…", true);
        Context app = getApplicationContext();
        new Thread(() -> {
            SmsImport.Result result;
            try {
                result = SmsImport.read(app, since);
            } catch (RuntimeException failed) {
                runOnUiThread(() -> { if (!isDestroyed()) smsBlocked(); });
                return;
            }
            Ledger books = Ledger.open(app);
            int added = books.addRequested(result.facts()).size();
            int unrecognised = 0;
            for (SmsImport.Unread message : result.unread()) {
                if (books.noteUnread(message.source(), message.body(), message.time())) unrecognised++;
            }
            AppAnalytics.countTexts(app, added, unrecognised);
            books.markInvestments(Accounts.members(app));
            int categorized = books.autoCategorize();
            PlanAlerts.refresh(app);
            Set<String> reviewed = books.reviewed();
            List<Entry> review = books.entries().stream().filter(entry -> needsReview(entry, reviewed)).collect(Collectors.toList());
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                tab = 0; onlyReview = false; render(false);
                importResult(result, added, categorized, review);
            });
        }, "sms-import").start();
    }

    private void importResult(SmsImport.Result result, int added, int categorized, List<Entry> review) {
        Sheet sheet = new Sheet(added == 0 ? "Nothing new" : added == 1 ? "1 transaction added" : added + " transactions added");
        int skipped = result.entries().size() - added;
        List<String> lines = new ArrayList<>();
        lines.add(result.read() == 1 ? "Read 1 message from M-PESA and your banks." : "Read " + result.read() + " messages from M-PESA and your banks.");
        if (skipped > 0) lines.add(skipped + " were already in Rill.");
        if (categorized > 0) lines.add(categorized + (categorized == 1 ? " got a category" : " got categories") + " from known payees.");
        lines.add(review.isEmpty() ? "Everything has a category." : review.size() + (review.size() == 1 ? " payment needs a category." : " payments need a category."));
        text(sheet.body, String.join(" ", lines), 15, p.muted(), false);
        gap(sheet.body, 18);
        if (!review.isEmpty()) {
            sheet.body.addView(pillButton("Tag them now", true, () -> { sheet.dialog.dismiss(); startTagging(review); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(sheet.body, 8);
        }
        sheet.body.addView(pillButton(review.isEmpty() ? "Done" : "Later", review.isEmpty(), sheet.dialog::dismiss),
                new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
    }

    private void paste(String initial) {
        Sheet sheet = new Sheet("Paste M-PESA messages");
        text(sheet.body, "Copy one or more M-PESA messages from your SMS app and paste them here. Rill skips any it already has.", 14, p.muted(), false);
        gap(sheet.body, 10);
        EditText input = field(sheet.body, null, initial, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("ABC1DEF234 Confirmed. Ksh100.00 sent to …");
        input.setSingleLine(false);
        input.setMinLines(5);
        input.setMaxLines(8);
        input.setVerticalScrollBarEnabled(true);
        input.setGravity(Gravity.TOP | Gravity.START);
        gap(sheet.body, 12);
        LinearLayout buttons = new LinearLayout(this);
        TextView pasteButton = pillButton("Paste", false, () -> {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence copied = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(this) : null;
            if (copied == null || copied.toString().isBlank()) {
                input.setError("Nothing copied yet. Copy a message in your SMS app first.");
                return;
            }
            // Adds to what's there, so messages can be copied and pasted one at a time.
            String before = input.getText().toString().strip();
            input.setText(before.isEmpty() ? copied.toString().strip() : before + "\n\n" + copied.toString().strip());
            input.setSelection(input.length());
            input.setError(null);
        });
        buttons.addView(pasteButton, new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
        View spacer = new View(this);
        buttons.addView(spacer, new LinearLayout.LayoutParams(dp(8), 1));
        buttons.addView(pillButton("Import", true, () -> {
            String text = input.getText().toString();
            if (text.length() > MAX_INPUT_BYTES) { input.setError("Paste fewer messages at once"); return; }
            List<Entry> entries = ReceiptParser.parse(text);
            // Pasted bank alerts have no sender: each paragraph is offered to every supported bank.
            for (String line : text.split("\\n\\s*\\n|\\r?\\n(?=[A-Z0-9]{8,})")) {
                for (Institutions.Institution bank : Institutions.ALL) {
                    if (bank.type() != Institutions.Type.BANK) continue;
                    Reading reading = SmsSource.read(bank.senders().get(0), line.trim(), System.currentTimeMillis());
                    if (reading == null || reading.facts().isEmpty()) continue;
                    for (Fact fact : reading.facts()) if (fact.role() == Fact.Role.MOVE) entries.add(fact.entry());
                    break;
                }
            }
            if (entries.isEmpty()) { input.setError("No M-PESA confirmation with an amount and date found"); return; }
            sheet.dialog.dismiss();
            importEntries(entries);
        }), new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
        sheet.body.addView(buttons);
        sheet.show();
    }

    private void chooseBank() {
        String[] banks = Accounts.banks(this).toArray(new String[0]);
        if (banks.length == 0) return;
        int[] icons = new int[banks.length];
        Arrays.fill(icons, R.drawable.ic_bank);
        menuSheet("Which bank is the statement from?", banks, null, icons, index -> {
            bankImport = banks[index];
            confirmSheet(banks[index] + " statement",
                    "Choose a CSV with these columns:\n\ndate, reference, description, amount, kind, fee\n\nDates as 2026-11-27. Money out is negative. kind and fee are optional. The README on GitHub has an example.",
                    "Choose file", false, () -> {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel"});
                        try { startActivityForResult(intent, IMPORT_REQUEST); }
                        catch (ActivityNotFoundException e) { problem("No file picker on this phone", null); }
                    });
        });
    }

    private void exportCsv() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "rill-" + LocalDate.now(NAIROBI) + ".csv");
        try { startActivityForResult(intent, EXPORT_REQUEST); }
        catch (ActivityNotFoundException e) { problem("No file picker on this phone", null); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == EXPORT_REQUEST) {
            List<Entry> entries = ledger.entries();
            new Thread(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("No output stream");
                    StringBuilder csv = new StringBuilder("date,time,account,reference,description,amount,fee,kind,category\n");
                    DateTimeFormatter date = DateTimeFormatter.ISO_LOCAL_DATE.withZone(NAIROBI);
                    DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm").withZone(NAIROBI);
                    for (Entry entry : entries) {
                        boolean inflow = entry.kind().equals("income") || entry.kind().equals("reversal")
                                || entry.kind().equals("withdrawal") || entry.kind().equals("loan");
                        Instant at = Instant.ofEpochMilli(entry.time());
                        csv.append(date.format(at)).append(',').append(time.format(at)).append(',')
                                .append(cell(entry.source())).append(',').append(cell(entry.reference())).append(',')
                                .append(cell(entry.merchant())).append(',')
                                .append(BigDecimal.valueOf(inflow ? entry.cents() : -entry.cents(), 2).toPlainString()).append(',')
                                .append(BigDecimal.valueOf(entry.feeCents(), 2).toPlainString()).append(',')
                                .append(entry.kind()).append(',').append(cell(entry.category())).append('\n');
                    }
                    out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                    runOnUiThread(() -> answer("Exported " + entries.size() + " transactions", false));
                } catch (IOException | SecurityException failure) {
                    runOnUiThread(() -> problem("Couldn’t save the file", "Try again, or pick another place for it."));
                }
            }, "export").start();
            return;
        }
        if (request != IMPORT_REQUEST || bankImport == null) return;
        String bank = bankImport;
        new Thread(() -> {
            try {
                List<Entry> entries = StatementCsv.parse(bank, readDocument(uri));
                runOnUiThread(() -> { if (!isDestroyed()) importEntries(entries); });
            } catch (IOException | IllegalArgumentException failure) {
                String message = failure instanceof IllegalArgumentException ? failure.getMessage() : "Choose a UTF-8 CSV under 2 MB.";
                runOnUiThread(() -> {
                    if (!isDestroyed()) confirmSheet("Couldn’t import this statement", message, "OK", false, null, null, null);
                });
            }
        }, "statement-import").start();
    }

    private static String cell(String value) {
        String safe = value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@") ? "'" + value : value;
        return safe.contains(",") || safe.contains("\"") || safe.contains("\n") ? "\"" + safe.replace("\"", "\"\"") + "\"" : safe;
    }

    private String readDocument(Uri uri) throws IOException {
        try (InputStream input = getContentResolver().openInputStream(uri); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("No input stream");
            byte[] buffer = new byte[8192];
            for (int read; (read = input.read(buffer)) != -1; ) {
                if (bytes.size() + read > MAX_INPUT_BYTES) throw new IOException("File too large");
                bytes.write(buffer, 0, read);
            }
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        }
    }

    private void importEntries(List<Entry> entries) {
        int added = ledger.add(entries);
        ledger.markInvestments(Accounts.members(this));
        int skipped = entries.size() - added;
        answer(added == 0 ? "Already in Rill" : "Added " + added + (skipped > 0 ? " · " + skipped + " already in Rill" : ""), false);
        PlanAlerts.refresh(this);
        tab = 0; source = ALL; category = null; onlyReview = false; monthOffset = 0; query = ""; limit = 60;
        render(false);
    }

    private void refreshAfterChange() {
        PlanAlerts.refresh(this);
        render(true);
    }

    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch (ActivityNotFoundException failure) { problem("No app on this phone can open that", null); }
    }

    private static Integer whole(EditText input, int min, int max, String error) {
        try {
            int value = Integer.parseInt(input.getText().toString().trim());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
            // Falls through to the field error.
        }
        input.setError(error);
        return null;
    }

    // ---------------------------------------------------------------- view kit

    /** A bottom sheet: a dialog anchored to the bottom with a scrolling body. */
    private final class Sheet {
        final Dialog dialog;
        final LinearLayout body;

        Sheet(String title) {
            dialog = new Dialog(MainActivity.this, p.dark() ? android.R.style.Theme_Material_Dialog_NoActionBar : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
            LinearLayout frame = column();
            GradientDrawable background = new GradientDrawable();
            background.setColor(p.surface());
            float r = dp(30);
            background.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            frame.setBackground(background);
            View handle = new View(MainActivity.this);
            handle.setBackground(rounded(p.dark() ? 0xff48484a : 0xffc4cbd6, 0, 3));
            FrameLayout grip = new FrameLayout(MainActivity.this);
            grip.addView(handle, new FrameLayout.LayoutParams(dp(40), dp(5), Gravity.CENTER));
            frame.addView(grip, new LinearLayout.LayoutParams(-1, dp(28)));
            float[] start = new float[1];
            grip.setOnTouchListener((view, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> start[0] = event.getRawY();
                    case MotionEvent.ACTION_MOVE -> frame.setTranslationY(Math.max(0, event.getRawY() - start[0]));
                    case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (event.getRawY() - start[0] > dp(100)) dialog.dismiss();
                        else frame.animate().translationY(0).setDuration(200).setInterpolator(new OvershootInterpolator(1.4f)).start();
                    }
                    default -> { }
                }
                return true;
            });
            ScrollView holder = new ScrollView(MainActivity.this);
            holder.setVerticalScrollBarEnabled(false);
            body = column();
            body.setPadding(dp(22), dp(4), dp(22), dp(22));
            TextView heading = text(body, title, 24, p.ink(), false);
            heading.setMaxLines(3);
            gap(body, 8);
            holder.addView(body);
            frame.addView(holder, new LinearLayout.LayoutParams(-1, -2));
            frame.setOnApplyWindowInsetsListener((view, insets) -> {
                var bars = insets.getInsets(WindowInsets.Type.navigationBars());
                view.setPadding(0, 0, 0, bars.bottom);
                return insets;
            });
            dialog.setContentView(frame);
            Window window = dialog.getWindow();
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setWindowAnimations(android.R.style.Animation_InputMethod);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            window.setDimAmount(0.6f);
            applySecure(window);
        }

        void show() { dialog.show(); applyBarAppearance(dialog.getWindow()); }
    }

    /** A question with one main action, as a sheet rather than a system dialog. */
    private void confirmSheet(String title, String message, String primary, boolean danger, Runnable onPrimary) {
        confirmSheet(title, message, primary, danger, onPrimary, "Cancel", null);
    }

    private void confirmSheet(String title, String message, String primary, boolean danger, Runnable onPrimary,
                              String secondary, Runnable onSecondary) {
        Sheet sheet = new Sheet(title);
        if (message != null) text(sheet.body, message, 15, p.muted(), false);
        gap(sheet.body, 20);
        TextView go = danger ? dangerButton(primary) : pillButton(primary, true, null);
        go.setOnClickListener(view -> {
            sheet.dialog.dismiss();
            if (onPrimary != null) onPrimary.run();
        });
        sheet.body.addView(go, new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (secondary != null) {
            gap(sheet.body, 8);
            sheet.body.addView(pillButton(secondary, false, () -> {
                sheet.dialog.dismiss();
                if (onSecondary != null) onSecondary.run();
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        sheet.show();
    }

    private TextView dangerButton(String label) {
        TextView button = pillButton(label, false, null);
        button.setTextColor(p.danger());
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), rounded(p.dark() ? 0xff35191b : 0xfffce6e9, 0, 28), null));
        return button;
    }

    /** A list of choices with icons, as a sheet. */
    private void menuSheet(String title, String[] labels, String[] details, int[] icons, IntConsumer pick) {
        Sheet sheet = new Sheet(title);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(64));
            row.setPadding(dp(4), dp(8), dp(4), dp(8));
            if (icons != null) {
                ImageView icon = new ImageView(this);
                icon.setImageResource(icons[i]);
                icon.setImageTintList(ColorStateList.valueOf(p.ink()));
                icon.setPadding(dp(12), dp(12), dp(12), dp(12));
                icon.setBackground(glass());
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(46), dp(46));
                iconParams.setMarginEnd(dp(14));
                row.addView(icon, iconParams);
            }
            LinearLayout copy = column();
            text(copy, labels[i], 16, p.ink(), false);
            if (details != null && details[i] != null) text(copy, details[i], 13, p.muted(), false);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(chevron());
            clickable(row, () -> { sheet.dialog.dismiss(); pick.accept(index); }, 18);
            sheet.body.addView(row);
        }
        sheet.show();
    }

    /** A centred screen title, an optional subtitle, and icon buttons either side, like a native nav bar. */
    private void titleBar(String title, String subtitle, View left, View right) {
        titleBar(title, subtitle, null, left, right);
    }

    private void titleBar(String title, String subtitle, Runnable onSubtitle, View left, View right) {
        titleBar(title, subtitle, onSubtitle, null, null, left, right);
    }

    /**
     * {@code onEarlier} and {@code onLater} put arrows either side of the subtitle, to step a
     * month at a time without opening the picker. A null one keeps its place but hides, so the
     * month stays centred at either end.
     */
    private void titleBar(String title, String subtitle, Runnable onSubtitle, Runnable onEarlier, Runnable onLater,
                          View left, View right) {
        FrameLayout bar = new FrameLayout(this);
        LinearLayout middle = column();
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        middle.setPadding(dp(52), 0, dp(52), 0);
        TextView heading = text(middle, title, 24, p.ink(), false);
        heading.setGravity(Gravity.CENTER);
        heading.setSingleLine();
        if (subtitle != null) {
            TextView sub = text(null, subtitle, 14, p.muted(), false);
            sub.setGravity(Gravity.CENTER);
            sub.setSingleLine();
            sub.setEllipsize(TextUtils.TruncateAt.END);
            if (onSubtitle != null) {
                android.graphics.drawable.Drawable down = getDrawable(R.drawable.ic_chevron_down).mutate();
                down.setTint(p.muted());
                down.setBounds(0, 0, dp(14), dp(14));
                sub.setCompoundDrawablesRelative(null, null, down, null);
                sub.setCompoundDrawablePadding(dp(4));
                sub.setPadding(dp(10), dp(2), dp(8), dp(4));
                clickable(sub, onSubtitle, 14);
                sub.setContentDescription(subtitle + ". Change month");
            }
            if (onEarlier == null && onLater == null) {
                middle.addView(sub, new LinearLayout.LayoutParams(-2, -2));
            } else {
                LinearLayout stepper = new LinearLayout(this);
                stepper.setGravity(Gravity.CENTER_VERTICAL);
                stepper.addView(monthArrow(R.drawable.ic_chevron_left, "Previous month", onEarlier));
                stepper.addView(sub, new LinearLayout.LayoutParams(-2, -2, 1));
                stepper.addView(monthArrow(R.drawable.ic_chevron_right, "Next month", onLater));
                LinearLayout.LayoutParams stepperParams = new LinearLayout.LayoutParams(-2, dp(34));
                stepperParams.gravity = Gravity.CENTER_HORIZONTAL;
                middle.addView(stepper, stepperParams);
            }
        }
        bar.addView(middle, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        if (left != null) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START | Gravity.CENTER_VERTICAL);
            bar.addView(left, params);
        }
        if (right != null) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL);
            bar.addView(right, params);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(66));
        params.bottomMargin = dp(14);
        content.addView(bar, params);
    }

    private View monthArrow(int icon, String description, Runnable onClick) {
        View arrow = iconButton(icon, description, p.muted(), onClick == null ? () -> { } : () -> {
            buzz(content, HapticFeedbackConstants.CLOCK_TICK);
            onClick.run();
        });
        arrow.setPadding(dp(6), dp(6), dp(6), dp(6));
        arrow.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        arrow.setVisibility(onClick == null ? View.INVISIBLE : View.VISIBLE);
        return arrow;
    }

    private void sectionTitle(String title, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(22), 0, dp(12));
        row.addView(text(null, title, 24, p.ink(), false), new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            LinearLayout link = new LinearLayout(this);
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setPadding(dp(10), dp(8), 0, dp(8));
            link.addView(text(null, action, 16, p.ink(), false));
            ImageView arrow = new ImageView(this);
            arrow.setImageResource(R.drawable.ic_chevron_right);
            arrow.setImageTintList(ColorStateList.valueOf(p.ink()));
            link.addView(arrow, new LinearLayout.LayoutParams(dp(18), dp(18)));
            clickable(link, onClick, 12);
            row.addView(link);
        }
        content.addView(row);
    }

    private void groupLabel(String title) {
        TextView label = text(content, title, 15, p.muted(), false);
        label.setPadding(dp(6), dp(22), 0, dp(10));
    }

    /** A rounded row like an iOS settings cell: title, optional detail, and something on the right. */
    private LinearLayout rowCard(String title, String detail, View trailing, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(62));
        row.setPadding(dp(20), dp(12), dp(16), dp(12));
        row.setBackground(rounded(p.surface(), 0, 24));
        LinearLayout copy = column();
        text(copy, title, 16, p.ink(), false);
        if (detail != null) text(copy, detail, 13, p.muted(), false);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (trailing != null) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginStart(dp(12));
            row.addView(trailing, params);
        }
        if (onClick != null) clickable(row, onClick, 24);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        content.addView(row, params);
        return row;
    }

    private View chevron() {
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setImageTintList(ColorStateList.valueOf(p.muted()));
        arrow.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
        return arrow;
    }

    private View value(String shown) {
        TextView value = text(null, shown, 16, p.muted(), false);
        value.setSingleLine();
        return value;
    }

    private View valueChevron(String shown) {
        return valueIcon(shown, R.drawable.ic_chevron_right);
    }

    private View valueIcon(String shown, int icon) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        TextView value = text(null, shown, 16, p.muted(), false);
        value.setSingleLine();
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setMaxWidth(getResources().getDisplayMetrics().widthPixels / 2);
        box.addView(value);
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(icon);
        arrow.setImageTintList(ColorStateList.valueOf(p.muted()));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(20), dp(20));
        params.setMarginStart(dp(6));
        box.addView(arrow, params);
        return box;
    }

    private void emptyCard(LinearLayout parent, String title, String detail) {
        LinearLayout empty = card(parent, p.surface(), 0);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(dp(22), dp(28), dp(22), dp(28));
        text(empty, title, 17, p.ink(), true).setGravity(Gravity.CENTER);
        gap(empty, 6);
        text(empty, detail, 14, p.muted(), false).setGravity(Gravity.CENTER);
    }

    private LinearLayout segmented(String[] options, int selected, IntConsumer onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        row.setBackground(glass());
        for (int i = 0; i < options.length; i++) {
            int index = i;
            boolean on = i == selected;
            TextView pill = text(null, options[i], 16, on ? p.onPrimary() : p.ink(), on);
            pill.setGravity(Gravity.CENTER);
            pill.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                    on ? rounded(p.primary(), 0, 22) : null, rounded(Color.WHITE, 0, 22)));
            pill.setSelected(on);
            pill.setOnClickListener(view -> { if (!on) { buzz(view, HapticFeedbackConstants.CLOCK_TICK); onPick.accept(index); } });
            row.addView(pill, new LinearLayout.LayoutParams(0, dp(44), 1));
        }
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void centeredPill(String label, Runnable onClick) {
        TextView pill = pillButton(label, false, onClick);
        pill.setPadding(dp(24), 0, dp(24), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(48));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(pill, params);
    }

    private TextView smallPill(String label, boolean primary) {
        TextView pill = new TextView(this);
        pill.setText(label);
        pill.setTextSize(14);
        pill.setTypeface(medium());
        pill.setGravity(Gravity.CENTER);
        pill.setMinHeight(dp(36));
        pill.setPadding(dp(16), 0, dp(16), 0);
        pill.setTextColor(primary ? p.onPrimary() : p.ink());
        pill.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                primary ? rounded(p.primary(), 0, 18) : glass(), null));
        return pill;
    }

    /** Rill's mark: the drop on the card gradient, in a circle. */
    private View logo(int size) {
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(new Grain(OCEAN, dp(size) / 2f));
        ImageView drop = new ImageView(this);
        drop.setImageResource(R.drawable.ic_stat_rill);
        drop.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        circle.addView(drop, new FrameLayout.LayoutParams(dp(size) / 2, dp(size) / 2, Gravity.CENTER));
        circle.setForeground(new GlassDrawable(0, -1, dp(1), 1.2f));
        circle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return circle;
    }

    private View waves(int color) {
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_stat_rill);
        mark.setImageTintList(ColorStateList.valueOf(color));
        return mark;
    }

    /** An amount with a smaller "KSh", so the number carries the weight. */
    private CharSequence amount(long cents, String sign) {
        String formatted = sign + Money.format(cents);
        SpannableString styled = new SpannableString(formatted);
        int at = formatted.indexOf("KSh");
        if (at >= 0) styled.setSpan(new RelativeSizeSpan(0.5f), at, at + 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return styled;
    }

    /** Shrinks a one-line headline number to fit rather than wrapping it. */
    private void fit(TextView view, int maxSp) {
        view.setMaxLines(1);
        view.setAutoSizeTextTypeUniformWithConfiguration(18, maxSp, 1, TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
        params.height = dp(Math.round(maxSp * 1.3f));
        view.setLayoutParams(params);
    }

    private FlowLayout chips(String[] labels, String selected, Consumer<String> onPick) {
        FlowLayout flow = new FlowLayout(this, dp(8));
        List<TextView> views = new ArrayList<>();
        List<String> categories = CustomCategories.all(this);
        for (String label : labels) {
            TextView chip = chip(label, label.equals(selected));
            if (categories.contains(label)) {
                Drawable icon = getDrawable(Icons.category(label)).mutate();
                icon.setTint(p.tint(label));
                icon.setBounds(0, 0, dp(18), dp(18));
                chip.setCompoundDrawablesRelative(icon, null, null, null);
                chip.setCompoundDrawablePadding(dp(8));
            }
            views.add(chip);
            chip.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                for (TextView other : views) styleChip(other, other == chip);
                onPick.accept(label);
            });
            flow.addView(chip);
        }
        return flow;
    }

    private TextView chip(String label, boolean selected) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(15);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(42));
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        styleChip(chip, selected);
        return chip;
    }

    /** A glass pill for chips and secondary buttons, with an edge that shows in light mode too. */
    private GlassDrawable glass() {
        GlassDrawable glass = new GlassDrawable(p.glass(), -1, dp(1));
        return p.dark() ? glass : glass.onLight(p.ink());
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setSelected(selected);
        chip.setTextColor(selected ? p.onPrimary() : p.ink());
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                selected ? rounded(p.primary(), 0, 21) : glass(), null));
    }

    private TextView pillButton(String label, boolean primary, Runnable onClick) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextSize(16);
        button.setTypeface(medium());
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setMinHeight(dp(44));
        button.setSingleLine();
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setTextColor(primary ? p.onPrimary() : p.ink());
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(primary ? 0x33000000 : p.ripple()),
                primary ? rounded(p.primary(), 0, 28) : glass(), null));
        pressable(button);
        if (onClick != null) button.setOnClickListener(view -> onClick.run());
        return button;
    }

    /** A round glass button for toolbars, like the controls floating over iOS content. */
    private View glassButton(int icon, String description, Runnable onClick) {
        ImageView button = new ImageView(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(p.ink()));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setContentDescription(description);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), glass(), null));
        button.setOnClickListener(view -> onClick.run());
        pressable(button);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return button;
    }

    private View iconButton(int icon, String description, Runnable onClick) {
        return iconButton(icon, description, p.ink(), onClick);
    }

    private View iconButton(int icon, String description, int tint, Runnable onClick) {
        ImageView button = new ImageView(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(tint));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(11), dp(11), dp(11), dp(11));
        button.setContentDescription(description);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, oval(Color.WHITE)));
        button.setOnClickListener(view -> onClick.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return button;
    }

    private EditText field(LinearLayout parent, String label, String value, int inputType) {
        if (label != null && parent != null) label(parent, label);
        EditText input = new EditText(this);
        input.setInputType(inputType);
        input.setText(value);
        input.setTextColor(p.ink());
        input.setHintTextColor(p.muted());
        input.setTextSize(17);
        input.setBackground(rounded(p.surfaceAlt(), 0, 18));
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        input.setLayoutParams(params);
        if (parent != null) parent.addView(input);
        return input;
    }

    private TextView label(LinearLayout parent, String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(14);
        label.setTextColor(p.muted());
        label.setPadding(dp(4), 0, 0, dp(8));
        if (parent != null) parent.addView(label);
        return label;
    }

    private View bar(float fraction, int color, int track) {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(rounded(track, 0, 4));
        View fill = new View(this);
        fill.setBackground(rounded(color, 0, 4));
        float f = fraction <= 0 ? 0f : Math.max(0.02f, Math.min(1f, fraction));
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, f));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - f + 0.0001f));
        return bar;
    }

    private void clickable(View view, Runnable onClick) {
        clickable(view, onClick, 16);
    }

    private void clickable(View view, Runnable onClick, int radius) {
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, rounded(Color.WHITE, 0, radius)));
        view.setFocusable(true);
        view.setClickable(true);
        view.setOnClickListener(v -> onClick.run());
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout card(LinearLayout parent, int color, int stroke) {
        LinearLayout card = column();
        card.setBackground(rounded(color, stroke, CARD));
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setClipToOutline(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        parent.addView(card, params);
        return card;
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private static GradientDrawable oval(int fill) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(fill);
        return shape;
    }

    private TextView text(LinearLayout parent, String value, int sp, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(sp);
        label.setTextColor(color);
        // Big type goes lighter and tighter, the way display faces are set; small type stays open.
        label.setTypeface(bold ? MEDIUM : sp >= 28 ? LIGHT : REGULAR);
        if (sp < 20) label.setLineSpacing(dp(2), 1);
        label.setLetterSpacing(sp >= 28 ? -0.03f : sp >= 22 ? -0.015f : sp <= 13 ? 0.01f : 0f);
        if (sp >= 16 && sp < 22 && !bold) label.setLetterSpacing(-0.005f);
        label.setFontFeatureSettings("tnum, lnum");
        if (parent != null) parent.addView(label, new LinearLayout.LayoutParams(-1, -2));
        return label;
    }

    private static Typeface medium() {
        return MEDIUM;
    }

    private void gap(LinearLayout parent, int size) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(size)));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** A small capsule for an acknowledgement: "Saved", "Reminders weekly". */
    private void quiet(String message) {
        notice(Notices.Level.QUIET, message, null, false, null, null, false);
    }

    /** A banner saying what Rill just did. */
    private void toast(String message) {
        notice(Notices.Level.NORMAL, message, null, false, null, null, false);
    }

    /**
     * The result of something you asked for whose outcome nothing else on screen shows, like
     * "Check now" or an export. Shown even with only important notices on. {@code working} is
     * the capsule while it runs.
     */
    private void answer(String message, boolean working) {
        notice(working ? Notices.Level.QUIET : Notices.Level.NORMAL, message, null, false, null, null, true);
    }

    /** A banner with an action such as Undo. */
    private void snack(String message, String action, Runnable onAction) {
        notice(Notices.Level.NORMAL, message, null, false, action, onAction, false);
    }

    /** A large card for something that went wrong, with what to do about it. */
    private void problem(String title, String detail) {
        notice(Notices.Level.IMPORTANT, title, detail, true, null, null, false);
    }

    private View noticeFrame;
    private Notices.Level noticeLevel;
    private long noticeSince;
    private Runnable noticeNext;
    /** Whether the notice waiting in {@link #noticeNext} carries an action such as Undo. */
    private boolean noticeNextActs;
    private View noticeActing;
    private final Handler noticeTimer = new Handler(Looper.getMainLooper());
    private final Runnable hideNotice = () -> hideNotice(noticeFrame);

    /**
     * Shows a notice at the top of the screen, sized by its level, unless Settings limits
     * notices to the important ones. It gets a window of its own so it shows above an open sheet.
     * A new notice replaces the one showing, except that a quieter one waits for a more
     * important one that has only just appeared.
     */
    private void notice(Notices.Level level, String title, String detail, boolean problem, String action, Runnable onAction, boolean asked) {
        if (!Notice.shows(this, level, action != null, asked) || isFinishing() || isDestroyed()) return;
        if (noticeFrame != null && noticeLevel != null && level.compareTo(noticeLevel) < 0) {
            long shown = SystemClock.uptimeMillis() - noticeSince;
            if (shown < 1_500) {
                // One notice waits at a time; one with Undo is never pushed out by one without.
                if (noticeNext != null && noticeNextActs && action == null) return;
                if (noticeNext != null) noticeTimer.removeCallbacks(noticeNext);
                noticeNextActs = action != null;
                noticeNext = () -> { noticeNext = null; notice(level, title, detail, problem, action, onAction, asked); };
                noticeTimer.postDelayed(noticeNext, 1_500 - shown);
                return;
            }
        }
        IBinder token = getWindow().getDecorView().getWindowToken();
        if (token == null) return;
        removeNoticeNow();
        View[] frame = new View[1];
        LinearLayout card = Notice.card(this, level, title, detail, problem, action, onAction, null, () -> hideNotice(frame[0]));
        frame[0] = Notice.frame(this, level, card);
        WindowManager.LayoutParams params = Notice.window(level, WindowManager.LayoutParams.TYPE_APPLICATION, prefs.getBoolean("secure", true));
        params.token = token;
        try {
            getWindowManager().addView(frame[0], params);
        } catch (RuntimeException refused) {
            return;
        }
        noticeFrame = frame[0];
        noticeLevel = level;
        noticeSince = SystemClock.uptimeMillis();
        long stay = Notices.stayMs(level, action != null);
        noticeActing = action != null ? frame[0] : null;
        Notice.actionUntil = action != null ? noticeSince + stay + 300 : 0;
        Notice.enter(card, level, problem);
        noticeTimer.postDelayed(hideNotice, stay);
    }

    private void hideNotice(View frame) {
        if (frame == null) return;
        if (noticeFrame == frame) { noticeTimer.removeCallbacks(hideNotice); noticeFrame = null; noticeLevel = null; }
        Notice.leave(((ViewGroup) frame).getChildAt(0), () -> removeNoticeWindow(frame));
    }

    private void removeNoticeNow() {
        noticeTimer.removeCallbacks(hideNotice);
        if (noticeFrame != null) removeNoticeWindow(noticeFrame);
        noticeFrame = null;
        noticeLevel = null;
    }

    private void removeNoticeWindow(View frame) {
        if (noticeActing == frame) { noticeActing = null; Notice.actionUntil = 0; }
        try {
            if (frame.isAttachedToWindow()) getWindowManager().removeViewImmediate(frame);
        } catch (IllegalArgumentException gone) {
            // Already removed.
        }
    }

    private static void buzz(View view, int kind) {
        if (view != null) view.performHapticFeedback(kind);
    }
}
