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
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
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
import android.widget.TextView;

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
    private static final String[] MODES = {"Percentage", "Fixed amount"};
    private static final String[] TYPES = {"Expense", "Income", "Transfer", "Cash", "Reversal", "Investment", "Withdrawal", "Loan", "Repayment"};
    private static final int IMPORT_REQUEST = 91;
    private static final int ALERT_REQUEST = 92;
    private static final int EXPORT_REQUEST = 93;
    private static final int CAPTURE_REQUEST = 95;
    private static final long MAX_INPUT_BYTES = 2_000_000;
    static final long PAYBILL_MAX_CENTS = 25_000_000;
    /** Height of a full-width button, in dp. Pairs of buttons side by side use it too. */
    private static final int BUTTON = 52;
    /** Between two buttons that belong together, stacked or side by side. */
    static final int BETWEEN = 14;
    /** Corner radius of a full-width card or group, in dp. Tiles inside or beside one go smaller. */
    private static final int CARD = 26;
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

    Ledger ledger;
    private SharedPreferences prefs;
    Palette p;
    /** Set while a new user is still setting Rill up; it takes the place of the tabs. */
    private Onboarding onboarding;
    /** What the logo is hiding, while it's open. */
    Surprise surprise;
    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout listHost;

    private int tab;
    private enum Setting { ROOT, BUDGET, APPEARANCE, PAYMENTS, CATEGORIES, SAVINGS, SUPPORTED, DATA, PRIVACY, UPDATES, ABOUT }
    private Setting setting = Setting.ROOT;
    private int settingsScroll;
    /** Savings settings were opened from Savings, so back returns there. */
    private boolean fromSavings;
    private int monthOffset;
    private String category;
    /** A payee filter on Analytics, by exact merchant name. */
    private String payee;
    /** Raise the keyboard once, right after the user asks to search. */
    private boolean focusSearch;
    /** On Notifications, and on its payments to tag. */
    private boolean inbox, toTag;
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
        onboarding = Onboarding.needed(this, prefs, ledger, captureOn());
        if (state != null) {
            tab = state.getInt("tab");
            String page = state.getString("setting", "ROOT");
            // A page can be gone after an update.
            setting = Arrays.stream(Setting.values()).filter(one -> one.name().equals(page)).findFirst().orElse(Setting.ROOT);
            if (setting == Setting.APPEARANCE && !Palette.CHOICE) setting = Setting.ROOT;
            fromSavings = state.getBoolean("fromSavings");
            settingsScroll = state.getInt("settingsScroll");
            monthOffset = state.getInt("monthOffset");
            category = state.getString("category");
            payee = state.getString("payee");
            inbox = state.getBoolean("inbox");
            toTag = state.getBoolean("toTag");
            query = state.getString("query", "");
            incomeMode = state.getBoolean("incomeMode");
            searchOpen = state.getBoolean("searchOpen");
            bankImport = state.getString("bankImport");
            budgetOffset = state.getInt("budgetOffset");
            onboarding = Onboarding.restored(this, prefs, onboarding, state);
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
        state.putString("setting", setting.name());
        state.putInt("settingsScroll", settingsScroll);
        state.putBoolean("fromSavings", fromSavings);
        state.putInt("monthOffset", monthOffset);
        state.putString("category", category);
        state.putString("payee", payee);
        state.putBoolean("inbox", inbox);
        state.putBoolean("toTag", toTag);
        state.putString("query", query);
        state.putBoolean("incomeMode", incomeMode);
        state.putBoolean("searchOpen", searchOpen);
        state.putString("bankImport", bankImport);
        state.putInt("budgetOffset", budgetOffset);
        if (onboarding != null) onboarding.save(state);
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
                    toast(changed == 1 ? "Sorted 1 payment" : "Sorted " + changed + " payments");
                });
            }, "categorize").start();
        }
        Updater.tidy(this);
        Updater.schedule(this);
        // onCreate just built the page (or the splash is about to), so only later resumes refresh it.
        if (freshlyBuilt || splashing) freshlyBuilt = false;
        else if (onboarding != null) onboarding.resumed();
        else render(true);
        if (installAfterPermission && Updater.allowed(this)) {
            installAfterPermission = false;
            Updater.Ready ready = Updater.ready(this);
            if (ready != null) startInstall(ready);
        } else {
            offerUpdate(false);
        }
        if (Updater.due(this)) checkForUpdate(false);
    }

    @Override protected void onDestroy() {
        if (onboarding != null) onboarding.destroyed();
        super.onDestroy();
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    // ---------------------------------------------------------------- updates

    /** Checks rill.kigo.ke off the main thread; a manual check reports the result either way. */
    private void checkForUpdate(boolean manual) {
        if (manual) answer("Checking for updates…", true);
        Context app = getApplicationContext();
        new Thread(() -> {
            Updater.Outcome outcome = Updater.check(app);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (outcome == Updater.Outcome.READY || outcome == Updater.Outcome.MOVED) {
                    render(true);
                    if (resumed) offerUpdate(manual);
                } else if (manual) {
                    switch (outcome) {
                        case UP_TO_DATE -> answer("Rill " + version() + " is the latest version", false);
                        case OFFLINE -> problem("Couldn’t reach rill.kigo.ke", "Try again when you’re online.");
                        case BUSY -> problem("Update service is busy", "Try again later.");
                        default -> problem("Couldn’t check for updates", "Try again later.");
                    }
                    render(true);
                }
            });
        }, "update-check").start();
    }

    private void offerUpdate(boolean force) {
        if (Updater.moved(this)) {
            offerPlay(force);
            return;
        }
        Updater.Ready ready = Updater.ready(this);
        if (ready == null || onboarding != null || (updateOffered && !force)) return;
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
            link.addView(text(null, "See what changed", 14, p.link(), false));
            ImageView arrow = new ImageView(this);
            arrow.setImageResource(R.drawable.ic_chevron_right);
            arrow.setImageTintList(ColorStateList.valueOf(p.link()));
            link.addView(arrow, new LinearLayout.LayoutParams(dp(16), dp(16)));
            clickable(link, () -> openUrl(Updater.UPDATES + "?version=" + ready.version() + "&file=notes.txt"), 12);
            sheet.body.addView(link, new LinearLayout.LayoutParams(-2, -2));
        }
        gap(sheet.body, 14);
        sheet.body.addView(pillButton("Install update", true, () -> { sheet.dialog.dismiss(); startInstall(ready); }),
                new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        gap(sheet.body, BETWEEN);
        sheet.body.addView(linkButton("Later", sheet.dialog::dismiss), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
    }

    /** Updates come from Google Play now. Offered by itself once; after that it waits on Home and in Settings. */
    private void offerPlay(boolean force) {
        if (onboarding != null || (!force && prefs.getBoolean("playOffered", false))) return;
        prefs.edit().putBoolean("playOffered", true).apply();
        confirmSheet("Rill is now on Google Play", "Tap Update on the next screen. After that, Rill updates automatically.",
                "Open Google Play", false, this::openPlay, "Later", null);
    }

    private void openPlay() {
        Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + getPackageName())).setPackage("com.android.vending");
        try {
            startActivity(store);
        } catch (android.content.ActivityNotFoundException none) {
            openUrl("https://play.google.com/store/apps/details?id=" + getPackageName());
        }
    }

    private void startInstall(Updater.Ready ready) {
        if (!Updater.allowed(this)) {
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
        if (surprise != null) {
            surprise.close();
            return;
        }
        if (onboarding != null) {
            // Back puts the keyboard away first. The step, and what's typed on it, stays.
            WindowInsets now = getWindow().getDecorView().getRootWindowInsets();
            if (now != null && now.isVisible(WindowInsets.Type.ime())) {
                getWindow().getInsetsController().hide(WindowInsets.Type.ime());
                return;
            }
            if (!onboarding.back()) super.onBackPressed();
            return;
        }
        if (tab == TAB_SETTINGS && setting != Setting.ROOT) {
            backToSettings();
            return;
        }
        if (inbox && toTag) {
            toTag = false;
            render(false);
            return;
        }
        if (inbox) {
            inbox = false;
            render(false);
        } else if (tab == TAB_BUDGET && budgetOffset != 0) {
            budgetOffset = 0;
            render(false);
        } else if (tab == TAB_ANALYTICS && (category != null || payee != null || !query.isEmpty() || searchOpen || monthOffset != 0)) {
            category = null; payee = null; query = ""; searchOpen = false; monthOffset = 0;
            render(false);
        } else if (tab != 0) {
            tab = 0;
            render(false);
        } else {
            super.onBackPressed();
        }
    }

    private void handleIntent(Intent intent) {
        // A widget, tile or share can open Rill before it's set up; setting up comes first.
        if (intent == null || onboarding != null) return;
        String action = intent.getAction();
        if (QuickEntry.ACTION_ADD.equals(action)) {
            // Consume the launch action so rotation/resume doesn't open a second form.
            intent.setAction(null);
            if (manualEntryDialog == null || !manualEntryDialog.isShowing()) {
                tab = 0;
                render(false);
                addManual(null);
            }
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
            else onceShown(() -> answer("Your batch isn’t ready: it’s under " + Money.format(SavingPlan.ETICA_MINIMUM * 100L), false));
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

    /** Setup is finished: Home for a new user, or back to where they opened one step from. */
    void onboarded() {
        onboarding = null;
        scroll = null;
        render(false);
    }

    private void render(boolean preserveScroll) {
        if (onboarding != null) {
            Palette now = Palette.of(this);
            boolean recoloured = now != p;
            p = now;
            applyBarAppearance(getWindow());
            if (preserveScroll && !recoloured) onboarding.refresh();
            else onboarding.show();
            return;
        }
        if (tab != TAB_SETTINGS) {
            setting = Setting.ROOT;
            fromSavings = false;
        }
        boolean detail = setting != Setting.ROOT;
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
            content.setPadding(dp(20), dp(6), dp(20), ime > 0 ? ime + dp(16) : bars.bottom + dp(detail ? 24 : 100));
            navParams.bottomMargin = bars.bottom + dp(12);
            nav.setLayoutParams(navParams);
            nav.setVisibility(detail || ime > 0 ? View.GONE : View.VISIBLE);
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
            case TAB_SETTINGS -> settingsScreen();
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
                if (tab == index && !inbox) { scroll.smoothScrollTo(0, 0); return; }
                if (index != TAB_ANALYTICS) { searchOpen = false; query = ""; focusSearch = false; }
                if (index != TAB_BUDGET) budgetOffset = 0;
                tab = index;
                inbox = false;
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
        boolean saveLater = prefs.getBoolean(Onboarding.SAVING_SKIPPED, false) && !plan.active();
        boolean budgetLater = prefs.getBoolean(Onboarding.BUDGET_SKIPPED, false) && !ledger.hasBudget();
        int waiting = review.size() + (saveLater ? 1 : 0) + (budgetLater ? 1 : 0);
        if (inbox && waiting == 0) inbox = false;
        if (!inbox || review.isEmpty()) toTag = false;
        if (inbox) {
            if (toTag) toTagView(review, plan);
            else inboxView(review.size(), saveLater, budgetLater);
            return;
        }

        YearMonth now = YearMonth.now(NAIROBI);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(10), 0, dp(22));
        View mark = logo(52);
        mark.setOnClickListener(view -> tapLogo(mark));
        // Android's own highlight is a square behind the round logo.
        mark.setDefaultFocusHighlightEnabled(false);
        // The logo grows past its own box when it's tapped, into the padding too.
        header.setClipChildren(false);
        header.setClipToPadding(false);
        header.addView(mark, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout hello = column();
        hello.setPadding(dp(14), 0, dp(4), 0);
        text(hello, greeting() + ",", 17, p.ink(), false);
        text(hello, LocalDate.now(NAIROBI).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), 15, p.muted(), false);
        header.addView(hello, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(glassButton(R.drawable.ic_search, "Search transactions", () -> {
            tab = TAB_ANALYTICS; searchOpen = true; focusSearch = true; render(false);
        }));
        FrameLayout bell = new FrameLayout(this);
        bell.addView(glassButton(R.drawable.ic_bell, waiting == 0 ? "Notifications"
                : "Notifications, " + waiting + " waiting", () -> {
            if (waiting == 0) quiet("Nothing new");
            else { inbox = true; render(false); }
        }));
        if (waiting > 0) {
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

        long spent = 0, income = 0;
        for (Entry entry : inMonth(entries, now)) {
            if (entry.kind().equals("expense")) spent += entry.cents();
            else if (entry.kind().equals("income")) income += entry.cents();
        }
        // The one number to see first, and what came in under it.
        LinearLayout hero = card(content, p.surface(), 0);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(22), dp(22), dp(16), dp(22));
        LinearLayout left = column();
        text(left, "This month", 15, p.muted(), false);
        TextView big = flow(left, true, 42, p.ink(), 28);
        big.setText(amount(spent - spent % 100, ""));
        big.setContentDescription("Spent " + Money.format(spent - spent % 100));
        fit(big, 42);
        TextView in = flow(left, false, 17, p.muted(), 18);
        in.setText(Money.format(income - income % 100));
        in.setContentDescription("Received " + Money.format(income - income % 100));
        in.setSingleLine();
        in.setEllipsize(TextUtils.TruncateAt.END);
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
        add.setContentDescription("Add a transaction");
        clickable(add, () -> addManual(null), 20);
        hero.addView(add, new LinearLayout.LayoutParams(-2, -2));

        budgetHomeCard(entries);

        Updater.Ready update = Updater.ready(this);
        boolean moved = Updater.moved(this);
        if (update != null || moved) {
            LinearLayout banner = card(content, p.surface(), 0);
            banner.setBackground(new GlassDrawable(0x1f2f7cf6, dp(CARD), dp(1), 1.2f));
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout copy = column();
            text(copy, moved ? "Rill is on Google Play" : "Rill " + update.version() + " is ready", 16, p.ink(), true);
            text(copy, moved ? "Get updates there" : "Tap to install", 14, p.muted(), false);
            banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = smallPill(moved ? "Switch" : "Install", true);
            go.setOnClickListener(view -> offerUpdate(true));
            banner.addView(go);
            clickable(banner, () -> offerUpdate(true), CARD);
        }

        captureOffCard();

        // Without a saving rule there's nothing to show; the Savings tab is where one is set up.
        if (plan.active()) {
            sectionTitle("Your batch", "Details", () -> { tab = TAB_SAVINGS; render(false); });
            eticaStrip(entries, plan);
        }

        sectionTitle("Recent transactions", entries.isEmpty() ? null : "See all", () -> { tab = TAB_ANALYTICS; render(false); });
        if (entries.isEmpty()) {
            emptyCard(content, "Nothing here yet", null);
        }
        LinearLayout recent = entries.isEmpty() ? null : txGroup(content);
        for (Entry entry : entries.subList(0, Math.min(5, entries.size()))) {
            addTx(recent, txRow(entry, plan, needsReview(entry, reviewed), true));
        }
    }

    private int logoTaps;
    private long logoTapped;

    /** Three quick taps on the logo pour out their last 30 days. Nothing in the app mentions it. */
    private void tapLogo(View mark) {
        long now = android.os.SystemClock.uptimeMillis();
        logoTaps = now - logoTapped < 900 ? logoTaps + 1 : 1;
        logoTapped = now;
        buzz(mark, logoTaps < 3 ? HapticFeedbackConstants.CLOCK_TICK : HapticFeedbackConstants.CONFIRM);
        if (logoTaps == 3) {
            logoTaps = 0;
            mark.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
            surprise = new Surprise(this, mark, Highlights.of(ledger.entries(), System.currentTimeMillis(), NAIROBI));
            return;
        }
        // Each tap squeezes it, and it springs back a little bigger.
        float grown = 1f + 0.09f * logoTaps;
        mark.animate().cancel();
        mark.setScaleX(0.82f);
        mark.setScaleY(0.82f);
        mark.animate().scaleX(grown).scaleY(grown).setDuration(380).setInterpolator(new OvershootInterpolator(3.2f)).withEndAction(() ->
                mark.animate().scaleX(1f).scaleY(1f).setStartDelay(500).setDuration(300).withEndAction(() -> mark.animate().setStartDelay(0)).start()).start();
    }

    /** An amount with an arrow for which way the money went: red and leaving, or green and arriving. */
    private TextView flow(LinearLayout parent, boolean out, int sp, int color, int arrowDp) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_arrow_up_right);
        arrow.setImageTintList(ColorStateList.valueOf(out ? p.danger() : p.positive()));
        if (!out) arrow.setRotation(180);
        // Both arrows share a column, so the two amounts line up.
        FrameLayout slot = new FrameLayout(this);
        slot.addView(arrow, new FrameLayout.LayoutParams(dp(arrowDp), dp(arrowDp), Gravity.CENTER));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(28), dp(28));
        // The drawing has space around it; pull it back in line with the label above.
        at.setMarginStart(-dp(6));
        at.setMarginEnd(dp(6));
        row.addView(slot, at);
        TextView value = text(null, "", sp, color, false);
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return value;
    }

    /** The two cards under "Etica savings": what's ready to invest and what's invested so far. */
    private void eticaStrip(List<Entry> entries, SavingPlan plan) {
        List<Ledger.Funding> funding = ledger.funding();
        long pending = plan.pending(entries, funding);
        long target = plan.batch() * 100L;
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
        View ready = moneyCard(OCEAN, pending, "in your batch", memberLabel(),
                Math.round(progress * 100) + "%", progress);
        ready.setContentDescription(Money.format(pending) + " in your batch");
        clickable(ready, () -> { tab = TAB_SAVINGS; render(false); }, 26);
        row.addView(ready, new LinearLayout.LayoutParams(width, dp(184)));
        View invested = moneyCard(EMBER, confirmed, "moved to " + fund(),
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
            TextView invest = pillButton("Move " + Money.format(amount), true, () -> invest(amount));
            invest.setPadding(dp(28), 0, dp(28), 0);
            LinearLayout.LayoutParams investParams = new LinearLayout.LayoutParams(-2, dp(BUTTON));
            investParams.gravity = Gravity.CENTER_HORIZONTAL;
            content.addView(invest, investParams);
        } else {
            TextView togo = text(content, Money.format(Math.max(0, target - pending)) + " more and your next batch is ready", 14, p.muted(), false);
            togo.setGravity(Gravity.CENTER);
        }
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

    /** Behind the bell: one row for each thing waiting for them, which opens it. */
    private void inboxView(int untagged, boolean saveLater, boolean budgetLater) {
        titleBar("Notifications", null,
                glassButton(R.drawable.ic_arrow_left, "Back", () -> { inbox = false; render(false); }), null);
        LinearLayout list = group(content, p.surface());
        if (saveLater) settingsRow(list, R.drawable.nav_save, 0xff8b5cf6, "Plan your savings",
                "Pick how much to save or invest", chevron(), this::setUpSaving);
        if (budgetLater) settingsRow(list, R.drawable.nav_budget, 0xff2f7cf6, "Set a budget",
                "Pick the most you want to spend", chevron(), () -> {
                    onboarding = Onboarding.budget(this, prefs);
                    render(false);
                });
        if (untagged > 0) settingsRow(list, R.drawable.ic_pen, 0xffd97706, "Tag your payments",
                untagged == 1 ? "1 payment needs a category" : untagged + " payments need a category", chevron(),
                () -> { toTag = true; render(false); });
    }

    private void toTagView(List<Entry> review, SavingPlan plan) {
        titleBar("Payments to tag", review.size() == 1 ? "1 payment" : review.size() + " payments",
                glassButton(R.drawable.ic_arrow_left, "Back", () -> { toTag = false; render(false); }), null);
        LinearLayout list = txGroup(content);
        for (int i = 0; i < review.size(); i++) {
            Entry entry = review.get(i);
            View row = txRow(entry, plan, false, true);
            // Tagging one brings up the next, round to the ones above it, until none are left.
            List<Entry> after = new ArrayList<>(review.subList(i + 1, review.size()));
            after.addAll(review.subList(0, i));
            clickable(row, () -> edit(entry, after, null, null), 0);
            addTx(list, row);
        }
    }

    private void setUpSaving() {
        onboarding = Onboarding.saving(this, prefs);
        render(false);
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
        // Beside the month they change. In the corners, the left one looks like a way back.
        if (any) titleBar("Budget", period.label(), this::budgetPeriodSheet,
                budgetOffset > -36 ? () -> { budgetOffset--; render(true); } : null,
                budgetOffset < 1 ? () -> { budgetOffset++; render(true); } : null, null, null);
        else titleBar("Budget", period.label(), this::budgetPeriodSheet, null, null);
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
            emptyCard(content, "No budget for " + period.label(), null);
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

    /** Everything left to spend this period, as a plain big number, and how many days it has to last. */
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
        LinearLayout hero = column();
        hero.setPadding(0, dp(14), 0, dp(14));
        boolean over = !future && left < 0;
        TextView big = text(hero, "", 60, over ? p.danger() : p.ink(), false);
        big.setGravity(Gravity.CENTER);
        big.setMaxLines(1);
        big.setAutoSizeTextTypeUniformWithConfiguration(28, 60, 1, TypedValue.COMPLEX_UNIT_SP);
        big.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(80)));
        big.setText(amount(whole(future ? planned : Math.abs(left)), ""));
        TextView sub = text(hero, label + (future || past ? "" : " of " + Money.plain(whole(planned))), 16, p.muted(), false);
        sub.setGravity(Gravity.CENTER);
        // The same thin line as the tiles below: what's left of it.
        Fill bar = new Fill(this, 3, true);
        bar.setTrack(p.track());
        bar.setColor(color);
        float level = future ? 1f : planned <= 0 ? 0f : left < 0 ? 1f : left / (float) planned;
        bar.setLevel(animate ? 0f : level, false);
        if (animate) hero.post(() -> bar.setLevel(level, true));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
        barParams.topMargin = dp(20);
        barParams.bottomMargin = dp(12);
        hero.addView(bar, barParams);
        TextView foot = text(hero, chip, 15, p.muted(), false);
        foot.setGravity(Gravity.CENTER);
        hero.setContentDescription(Money.format(Math.abs(left)) + " " + label + ". " + chip);
        content.addView(hero, new LinearLayout.LayoutParams(-1, -2));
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
                    ? budgetTile(R.drawable.cat_coins, "Left to plan", p.link(), 0, true, Money.plain(whole(free)), "Plan it", p.link(), false,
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
        TextView title = text(content, "Set your budget", 26, p.ink(), false);
        title.setGravity(Gravity.CENTER);
        TextView sub = text(content, "The most you want to spend in a month.", 16, p.muted(), false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(24));
        content.addView(pillButton("Start", true, () -> budgetSetup(cycle.at(today), suggestedPlan(entries, rule, cycle, today), true)),
                new LinearLayout.LayoutParams(-1, dp(56)));
    }

    /** A first plan from the last few periods, with the saving rule's usual set-aside as a floor for savings. */
    Budget.Plan suggestedPlan(List<Entry> entries, SavingPlan rule, Budget.Cycle cycle, LocalDate today) {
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

    /**
     * An amount as a plain big number, with − and + either side. Its cursor blinks to show it can be
     * changed, but the keyboard only comes up once the number is tapped.
     */
    final class AmountEntry {
        final LinearLayout view = column();
        final EditText field;
        final TextView note;
        long cents;
        /** The least − can take it to, and the most it can be. */
        long floor, max = 999_999_900L;
        /** What − and + move it by. 0 picks a step to suit the amount. */
        long step;
        /** Drawn small after the number: "%". */
        private String unit = "";
        private final android.text.TextPaint unitPaint = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final LongConsumer onChange;
        private boolean writing;

        AmountEntry(String label, String per, long start, boolean editable, LongConsumer onChange) {
            this.onChange = onChange;
            field = new EditText(MainActivity.this) {
                /** Always at the end: it's one short number, and commas move as it's typed. */
                @Override protected void onSelectionChanged(int from, int to) {
                    super.onSelectionChanged(from, to);
                    int end = length();
                    if (getText() != null && (from != end || to != end)) setSelection(end);
                }

                @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                    super.onSizeChanged(w, h, oldW, oldH);
                    if (w != oldW) post(AmountEntry.this::fit);
                }

                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    if (unit.isEmpty() || getLayout() == null) return;
                    unitPaint.setColor(getCurrentTextColor());
                    canvas.drawText(unit, getTotalPaddingLeft() + getLayout().getLineRight(0) + dp(8),
                            getTotalPaddingTop() + getLayout().getLineBaseline(0), unitPaint);
                }
            };
            field.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,"));
            field.setRawInputType(InputType.TYPE_CLASS_NUMBER);
            field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_FULLSCREEN);
            field.setSingleLine();
            field.setGravity(Gravity.CENTER);
            field.setTypeface(LIGHT);
            field.setBackground(null);
            field.setPadding(0, 0, 0, 0);
            field.setIncludeFontPadding(false);
            field.setLongClickable(false);
            field.setHint(label);
            field.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(64));
            GradientDrawable cursor = new GradientDrawable();
            cursor.setColor(p.accent());
            cursor.setCornerRadius(dp(2));
            cursor.setSize(dp(3), 0);
            // As tall as the figures, not the whole line, and no handle to drag: it's always at the end.
            android.graphics.drawable.LayerDrawable shorter = new android.graphics.drawable.LayerDrawable(new Drawable[]{cursor});
            shorter.setLayerInset(0, 0, dp(13), 0, dp(13));
            field.setTextCursorDrawable(shorter);
            field.setTextSelectHandle(new ColorDrawable(Color.TRANSPARENT));
            field.setShowSoftInputOnFocus(false);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER);
            if (editable) {
                field.setOnClickListener(view -> {
                    field.setShowSoftInputOnFocus(true);
                    getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(field, 0);
                });
                row.addView(glassButton(R.drawable.ic_minus, "Less", () -> nudge(-1)), new LinearLayout.LayoutParams(dp(52), dp(52)));
            } else field.setEnabled(false);
            LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, dp(84), 1);
            middle.setMargins(dp(10), 0, dp(10), 0);
            row.addView(field, middle);
            if (editable) row.addView(glassButton(R.drawable.ic_add, "More", () -> nudge(+1)), new LinearLayout.LayoutParams(dp(52), dp(52)));
            view.addView(row, new LinearLayout.LayoutParams(-1, -2));
            note = text(view, per, 15, p.muted(), false);
            note.setGravity(Gravity.CENTER);
            cents = start;
            write();
            field.addTextChangedListener(onType(() -> {
                if (writing) return;
                String digits = field.getText().toString().replace(",", "");
                if (digits.length() > 7) digits = digits.substring(0, 7);
                long typed = digits.isEmpty() ? 0 : Long.parseLong(digits) * 100;
                // One digit too many is dropped.
                while (typed > max) typed = typed / 1000 * 100;
                cents = typed;
                write();
                this.onChange.accept(cents);
            }));
            if (editable) field.post(field::requestFocus);
        }

        /** Makes it a percentage, 1 to 100, kept as whole numbers times 100 like the amounts. */
        AmountEntry percent() {
            unit = "%";
            max = 10_000;
            step = floor = 100;
            unitPaint.setTypeface(LIGHT);
            unitPaint.setTextSize(dp(38));
            // Room on the right for the sign, so the two sit in the middle together.
            field.setPadding(0, 0, Math.round(unitPaint.measureText(unit)) + dp(8), 0);
            return this;
        }

        void set(long value) {
            cents = value;
            write();
            onChange.accept(value);
        }

        /** Shows an amount that was changed somewhere else, without reporting it back. */
        void show(long value) {
            cents = value;
            write();
        }

        private void nudge(int direction) {
            long size = step > 0 ? step : MainActivity.step(cents + (direction < 0 ? -1 : 0));
            long next = Math.max(0, cents + direction * size);
            next = Math.min(next - next % size, max);
            if (direction < 0 && next < floor) next = Math.min(cents, floor);
            if (next == cents) return;
            buzz(view, HapticFeedbackConstants.CLOCK_TICK);
            set(next);
        }

        private void write() {
            writing = true;
            field.getText().replace(0, field.length(), Money.plain(cents - cents % 100));
            field.setSelection(field.length());
            field.setTextColor(cents > 0 ? p.ink() : p.muted());
            writing = false;
            fit();
        }

        /** Long amounts get smaller instead of running under the buttons. */
        private void fit() {
            int room = field.getWidth() - field.getPaddingRight() - dp(8);
            if (room <= 0) return;
            android.text.TextPaint measure = new android.text.TextPaint(field.getPaint());
            measure.setTextSize(dp(64));
            float wide = measure.measureText(field.getText().toString());
            field.setTextSize(TypedValue.COMPLEX_UNIT_PX, wide <= room ? dp(64) : dp(64) * room / wide);
        }
    }

    /** An amount to pick instead of typing it: quiet, so the number stays the main thing. */
    TextView suggestion(String label, Runnable onClick) {
        TextView pick = text(null, label, 15, p.muted(), false);
        pick.setGravity(Gravity.CENTER);
        pick.setSingleLine();
        pick.setMinHeight(dp(48));
        pick.setPadding(dp(16), 0, dp(16), 0);
        clickable(pick, () -> {
            buzz(pick, HapticFeedbackConstants.CLOCK_TICK);
            onClick.run();
        }, 16);
        return pick;
    }

    void suggestions(LinearLayout parent, TextView... picks) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        for (TextView pick : picks) row.addView(pick, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private String everyPeriod() {
        Budget.Cycle cycle = Budgets.cycle(this);
        return cycle.monthly() ? "a month" : "every " + cycle.length() + " days";
    }

    /**
     * One category up close: change what it may take, list the expenses you expect in it,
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
        AmountEntry[] number = new AmountEntry[1];
        Runnable draw = () -> {
            number[0].floor = plan[0].itemized(line);
            Budget.Track t = Budget.track(line, budget[0], spent, period, today);
            status[0].setText(budget[0] <= 0 ? "" : switch (t.state()) {
                case OVER -> "Over by " + Money.format(whole(-t.left()));
                case PAID -> "✓ Paid";
                case DUE -> past ? "Not paid" : "Not paid yet";
                case AHEAD -> "Going fast · " + Money.format(whole(t.left())) + " left";
                default -> Money.format(whole(t.left())) + " left";
            });
            status[0].setTextColor(t.state() == Budget.State.OVER ? p.danger() : t.state() == Budget.State.AHEAD ? FAST : p.muted());
        };
        LongConsumer changed = next -> { budget[0] = next; draw.run(); };
        number[0] = new AmountEntry(Budget.name(line) + " budget", "KSh " + everyPeriod(), budget[0], !past, changed);
        gap(sheet.body, 8);
        sheet.body.addView(number[0].view);
        sheet.quietKeyboard();
        status[0] = text(sheet.body, "", 15, p.muted(), true);
        status[0].setGravity(Gravity.CENTER);
        status[0].setPadding(0, dp(12), 0, dp(6));
        draw.run();
        if (!past) {
            if (usual > 0 && usual != budget[0] && plan[0].items(line).isEmpty()) {
                suggestions(sheet.body, suggestion("Usually " + Money.plain(whole(usual)), () -> number[0].set(usual)));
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
                                number[0].show(budget[0]);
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
                                number[0].show(budget[0]);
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
            TextView chip = chip("Not planned yet · " + Money.plain(whole(free)), false);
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
        if (options.getChildCount() == 0) text(sheet.body, "No other category has money left.", 15, p.muted(), false);
        else sheet.body.addView(options);
        sheet.show();
    }

    /** Savings: the goal, and how much of it is done. */
    private void savingsSheet(Budget.Period period, Budget.Plan start, Budget.Actuals actual, boolean past) {
        long saved = Math.max(0, actual.invested());
        long[] goal = {start.save() > 0 ? start.save() : Math.max(100_000, Budget.roundUp(start.income() / 10))};
        Sheet sheet = new Sheet("Savings");
        TextView[] status = new TextView[1];
        Runnable draw = () -> {
            boolean met = goal[0] > 0 && saved >= goal[0];
            status[0].setText(met ? "✓ Goal met" : Money.format(whole(saved)) + " saved so far");
            status[0].setTextColor(met ? p.positive() : p.muted());
        };
        AmountEntry entry = new AmountEntry("Savings goal", "KSh " + everyPeriod(), goal[0], !past, next -> { goal[0] = next; draw.run(); });
        sheet.body.addView(entry.view);
        sheet.quietKeyboard();
        status[0] = text(sheet.body, "", 15, p.muted(), true);
        status[0].setGravity(Gravity.CENTER);
        status[0].setPadding(0, dp(12), 0, dp(6));
        draw.run();
        if (!past && start.income() > 0) {
            TextView[] picks = new TextView[3];
            for (int i = 0; i < 3; i++) {
                int percent = 10 * (i + 1);
                picks[i] = suggestion(percent + "%", () -> entry.set(Budget.roundUp(start.income() * percent / 100)));
            }
            suggestions(sheet.body, picks);
        }
        long ready = SavingPlan.load(this).active() ? SavingPlan.load(this).pending(ledger.entries(), ledger.funding()) : 0;
        if (!past && ready >= SavingPlan.ETICA_MINIMUM * 100L) {
            gap(sheet.body, 14);
            sheet.body.addView(pillButton("Move " + Money.format(whole(ready)), true, () -> {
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
        Sheet sheet = new Sheet("Plan the rest");
        TextView free = text(sheet.body, "", 38, p.ink(), false);
        free.setGravity(Gravity.CENTER);
        TextView freeNote = text(sheet.body, "left to plan", 15, p.muted(), false);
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
            freeNote.setText(left > 0 ? "left to plan" : "✓ All planned");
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
            text(sheet.body, "No categories left to add.", 15, p.muted(), false);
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
                        else if (rest > 0) { left.setText(amount(whole(rest), "")); leftNote.setText("left to plan"); leftNote.setTextColor(p.muted()); }
                        else if (rest == 0) { left.setText("✓"); leftNote.setText("All planned"); leftNote.setTextColor(p.positive()); }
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
            row.addView(linkButton("Back", back), new LinearLayout.LayoutParams(0, dp(BUTTON), 1));
            row.addView(new View(this), new LinearLayout.LayoutParams(dp(BETWEEN), 1));
        }
        row.addView(pillButton(nextLabel, true, next), new LinearLayout.LayoutParams(0, dp(52), back == null ? 1 : 1.4f));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** One amount, set with a big number, − and +, and the usual amount. */
    private void amountSheet(String title, long cents, long usual, LongConsumer onSet, Runnable onRemove) {
        Sheet sheet = new Sheet(title);
        long[] value = {cents};
        AmountEntry entry = new AmountEntry(title, "KSh " + everyPeriod(), cents, true, next -> value[0] = next);
        sheet.body.addView(entry.view);
        sheet.quietKeyboard();
        gap(sheet.body, 8);
        if (usual > 0) suggestions(sheet.body, suggestion("Usually " + Money.plain(whole(usual)), () -> entry.set(usual)));
        gap(sheet.body, 12);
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
            text(sheet.body, "Nothing here yet", 15, p.muted(), false);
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
        Sheet sheet = new Sheet("Budget period");
        budgetEditor(sheet.body, sheet.dialog::dismiss);
        sheet.show();
    }

    private void budgetEditor(LinearLayout body, Runnable close) {
        Budget.Cycle now = Budgets.cycle(this);
        LocalDate today = Budgets.today();
        gap(body, 14);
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
        body.addView(chips(options, selected, choice -> { mode[0] = choice; fill[0].run(); }));
        body.addView(detail);
        fill[0].run();
        gap(body, 18);
        body.addView(pillButton("Save", true, () -> {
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
            close.run();
            refreshAfterChange();
            Budget.Period fresh = cycle.at(today);
            int newDays = fresh.days();
            boolean resized = Math.abs(newDays - oldDays) * 5 > oldDays;
            if (resized && Budgets.planned(this, fresh) && !Budgets.plan(this, fresh).empty()) {
                Budget.Plan plan = Budgets.plan(this, fresh);
                Budget.Plan scaled = Budget.scale(plan, oldDays, newDays);
                confirmSheet("Fit your plan to " + newDays + " days?",
                        "Your plan was made for " + oldDays + " days: " + Money.format(plan.spending()) + " of spending. For the new period, that’s "
                                + Money.format(scaled.spending()) + ".",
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
            gap(body, BETWEEN);
            body.addView(linkButton(off ? "Turn budget back on" : "Pause budget", () -> {
                Budgets.setOff(this, !off);
                close.run();
                refreshAfterChange();
                if (off) quiet("Budget is back on"); else toast("Budget paused");
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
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
        if (!ledger.hasBudget()) return;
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
        titleBar("Analytics", searching() ? "All months" : month.format(month.getYear() == YearMonth.now(NAIROBI).getYear() ? MONTH_NAME : MONTH), () -> pickMonth(entries),
                stepping && monthOffset < oldest ? () -> showMonth(monthOffset + 1) : null,
                stepping && monthOffset > 0 ? () -> showMonth(monthOffset - 1) : null,
                null, glassButton(R.drawable.ic_search, searchOpen ? "Close search" : "Search", () -> {
                    searchOpen = !searchOpen;
                    focusSearch = searchOpen;
                    if (!searchOpen) query = "";
                    render(true);
                }));
        if (searchOpen || !query.isEmpty()) content.addView(searchField());

        if (searching()) {
            // Results go straight under the search box; the charts would push them off screen.
            listHost = column();
            content.addView(listHost);
            renderList(entries, plan, ledger.reviewed(), month);
            return;
        }

        List<Entry> inMonth = inMonth(entries, month);
        content.addView(segmented(new String[]{"Money out", "Money in"}, incomeMode ? 1 : 0, index -> {
            incomeMode = index == 1; category = null; payee = null; limit = 60; render(true);
        }));

        Map<String, Long> groups = new LinkedHashMap<>();
        long total = 0;
        for (Entry entry : inMonth) {
            if (incomeMode ? inflow(entry) : entry.kind().equals("expense")) {
                groups.merge(incomeMode ? entry.merchant() : entry.category(), entry.cents(), Long::sum);
                total += entry.cents();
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

        String key = month + "|" + incomeMode;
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

        if (!sorted.isEmpty()) {
            LinearLayout list = card(content, p.surface(), 0);
            list.setPadding(dp(6), dp(6), dp(6), dp(6));
            int limitRows = showAllGroups || sorted.size() <= 6 ? sorted.size() : 5;
            for (int i = 0; i < limitRows; i++) {
                Map.Entry<String, Long> item = sorted.get(i);
                String name = item.getKey();
                breakdownRow(list, Names.pretty(name), sliceColor(name, i), item.getValue(), name.equals(selectedName),
                        () -> { if (incomeMode) togglePayee(name); else toggleCategory(name); });
            }
            if (sorted.size() > 6) {
                TextView more = text(list, showAllGroups ? "Show fewer" : "Show all " + sorted.size(), 15, p.muted(), false);
                more.setGravity(Gravity.CENTER);
                more.setPadding(0, dp(12), 0, dp(10));
                clickable(more, () -> { showAllGroups = !showAllGroups; render(true); }, 18);
            }
        }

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
        if (inMonth.stream().anyMatch(entry -> incomeMode == inflow(entry))) content.addView(heading);
        listHost = column();
        content.addView(listHost);
        renderList(inMonth, plan, ledger.reviewed(), month);
    }

    private boolean showAllGroups;

    private static long whole(long cents) {
        return Math.round(cents / 100.0) * 100;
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

    /** One line of a breakdown: what it was and how much. Tapping it shows only its payments below. */
    private void breakdownRow(LinearLayout parent, String name, int color, long cents, boolean selected, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        if (selected) row.setBackground(rounded(p.surfaceAlt(), 0, 20));
        View mark = mark(name, color, 22);
        row.addView(mark);
        ((LinearLayout.LayoutParams) mark.getLayoutParams()).setMarginEnd(dp(12));
        TextView label = text(null, name, 16, p.ink(), false);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(null, Money.format(whole(cents)), 16, p.ink(), true));
        row.setContentDescription(name + ", " + Money.format(cents));
        row.setSelected(selected);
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
    /** A lettered disc for an institution without a logo, so every row lines up. */
    private View monogram(String name) {
        TextView letter = text(null, name.substring(0, 1), 15, Color.WHITE, true);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(oval(p.tint(name)));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(34), dp(34));
        size.setMarginEnd(dp(14));
        letter.setLayoutParams(size);
        return letter;
    }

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

    private List<Entry> inMonth(List<Entry> entries, YearMonth month) {
        long from = month.atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long to = month.plusMonths(1).atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        return entries.stream()
                .filter(entry -> entry.time() >= from && entry.time() < to)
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

    private void refreshList() {
        if (listHost == null) return;
        YearMonth month = YearMonth.now(NAIROBI).minusMonths(monthOffset);
        List<Entry> pool = searching() ? ledger.entries() : inMonth(ledger.entries(), month);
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
            emptyCard(listHost, !needle.isEmpty() ? "No matches for “" + query + "”"
                    : month.isBefore(YearMonth.now(NAIROBI)) ? "Nothing here" : "Nothing here yet", null);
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
            text(right, "+" + Money.format(contribution) + " batched", 13, p.positive(), false)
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
        if (Capture.liveOn(this)) return listenerOn() ? "Instant" : "Instant";
        return listenerOn() ? "From notifications only" : "Off";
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
                "Find Rill under “Display over other apps” and turn it on.",
                "Open settings", false, () -> launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.fromParts("package", getPackageName(), null))), "Not now", null);
    }

    /** Setup makes sure of this, but it can be taken away later, and then nothing is recorded. */
    private void captureOffCard() {
        if (captureOn()) return;
        LinearLayout banner = card(content, p.surface(), 0);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout copy = column();
        text(copy, "SMS access is off", 16, p.ink(), true);
        text(copy, "New payments aren’t being recorded", 14, p.muted(), false);
        banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView go = smallPill("Turn on", true);
        go.setOnClickListener(view -> captureSettings());
        banner.addView(go);
        clickable(banner, this::captureSettings, CARD);
    }

    // ---------------------------------------------------------------- savings tab

    /**
     * How much is waiting, the one thing to do about it, and what's been moved so far. How it's
     * worked out and where it goes are in Settings, behind the gear.
     */
    private void savingsView(List<Entry> entries, SavingPlan plan) {
        List<Ledger.Funding> funding = ledger.funding();
        titleBar("Savings", null, null, plan.active() ? glassButton(R.drawable.nav_gear, "Savings settings", () -> {
            tab = TAB_SETTINGS;
            setting = Setting.SAVINGS;
            fromSavings = true;
            render(false);
        }) : null);

        if (!plan.active()) {
            gap(content, 72);
            text(content, "Save as you spend", 30, p.ink(), false).setGravity(Gravity.CENTER);
            gap(content, 10);
            text(content, "Put a little aside from each payment.", 16, p.muted(), false).setGravity(Gravity.CENTER);
            gap(content, 32);
            content.addView(pillButton("Plan your savings", true, this::setUpSaving), new LinearLayout.LayoutParams(-1, dp(56)));
            if (!funding.isEmpty()) deposits(funding);
            return;
        }

        long pending = plan.pending(entries, funding);
        long target = plan.batch() * 100L;
        boolean ready = pending >= target;
        float progress = target > 0 ? Math.min(1f, pending / (float) target) : 0f;
        View hero = moneyCard(OCEAN, pending, "in your batch", ready ? "Ready to move" : Money.format(target - pending) + " to go",
                ready ? "" : Math.round(progress * 100) + "%", progress);
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1, dp(204));
        heroParams.bottomMargin = dp(18);
        content.addView(hero, heroParams);
        if (pending >= SavingPlan.ETICA_MINIMUM * 100L) {
            long amount = Math.min(PAYBILL_MAX_CENTS, pending - pending % 100L);
            content.addView(ready ? pillButton("Move " + Money.format(amount), true, () -> invest(amount))
                    : linkButton("Move it early", () -> invest(amount)), new LinearLayout.LayoutParams(-1, dp(56)));
        }

        Set<String> settled = funding.stream().map(Ledger.Funding::reference).collect(Collectors.toSet());
        settled.addAll(prefs.getStringSet(NOT_BATCH, Set.of()));
        List<Entry> found = entries.stream().filter(entry -> entry.time() >= plan.start() && isPlatformReceipt(entry)
                && !settled.contains(entry.reference())).collect(Collectors.toList());
        if (!found.isEmpty()) {
            sectionTitle(found.size() == 1 ? "Was this your batch?" : "Were these your batch?", null, null);
            LinearLayout list = group(content, p.surface());
            for (Entry receipt : found) {
                LinearLayout answers = new LinearLayout(this);
                TextView no = smallPill("No", false), yes = smallPill("Yes", true);
                no.setOnClickListener(view -> {
                    Set<String> others = new HashSet<>(prefs.getStringSet(NOT_BATCH, Set.of()));
                    others.add(receipt.reference());
                    prefs.edit().putStringSet(NOT_BATCH, others).apply();
                    render(true);
                });
                yes.setOnClickListener(view -> applyCapturedPayment(receipt));
                answers.addView(no);
                LinearLayout.LayoutParams apart = new LinearLayout.LayoutParams(-2, -2);
                apart.setMarginStart(dp(BETWEEN));
                answers.addView(yes, apart);
                settingsRow(list, 0, 0, Money.format(receipt.cents()) + " to " + fund(), shortDate(receipt.time()), answers, null);
            }
        }
        deposits(funding);
    }

    /** What they've moved out of their batch. Rill sees M-PESA payments; others are added here. */
    private void deposits(List<Ledger.Funding> funding) {
        SavingPlan plan = SavingPlan.load(this);
        sectionTitle("Moved", plan.active() ? "Add" : null, () -> recordFunding(plan.pending(ledger.entries(), ledger.funding())));
        if (funding.isEmpty()) {
            emptyCard(content, "Nothing here yet", null);
            return;
        }
        LinearLayout list = group(content, p.surface());
        int shown = showAllDeposits ? funding.size() : Math.min(3, funding.size());
        for (Ledger.Funding deposit : funding.subList(0, shown)) {
            View trailing = chevron();
            if (!deposit.confirmed()) {
                TextView status = smallPill("Settling", false);
                status.setTextColor(p.warn());
                status.setBackground(rounded(p.warnBg(), 0, 16));
                status.setClickable(false);
                trailing = status;
            }
            settingsRow(list, 0, 0, Money.format(deposit.cents()), shortDate(deposit.time()), trailing, () -> showDeposit(deposit));
        }
        if (funding.size() > 3) {
            settingsRow(list, 0, 0, showAllDeposits ? "Show fewer" : "Show all " + funding.size(), null, null,
                    () -> { showAllDeposits = !showAllDeposits; render(true); });
        }
    }

    /** Payments to the platform they said didn’t come from their batch, by reference. */
    private static final String NOT_BATCH = "notBatch";
    private boolean showAllDeposits;

    private static String describeShort(SavingPlan plan) {
        return switch (plan.mode()) {
            case "Fixed amount" -> Money.format(plan.value() * 100L) + " a payment";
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
        boolean moved = Updater.moved(this);
        LinearLayout about = group(content, p.surface());
        LinearLayout head = settingsRow(about, 0, 0, "Rill", ready != null ? "Version " + version() + " · " + ready.version() + " is ready to install"
                : "Version " + version() + (moved || Updater.BY_PLAY ? "" : " · up to date"),
                moved ? smallPill("Switch", true) : ready != null ? smallPill("Update", true) : null,
                moved || ready != null ? () -> offerUpdate(true) : () -> openSetting(Updater.BY_PLAY ? Setting.ABOUT : Setting.UPDATES));
        View mark = logo(44);
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        markParams.setMarginEnd(dp(14));
        head.addView(mark, 0, markParams);

        // Only what needs doing, with a one-tap fix each. Hidden when everything is on.
        if (!capture || !Capture.liveOn(this) || !popup || !alerts) {
            groupLabel("Needs attention");
            LinearLayout fix = group(content, p.surface());
            if (!capture) settingsRow(fix, R.drawable.ic_bell, p.danger(), "Read payment messages", "Off", smallPill("Turn on", true), this::captureSettings);
            else if (!Capture.liveOn(this)) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Faster payment capture", "Allow SMS", smallPill("Allow", true), this::captureSettings);
            if (!popup) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Payment popups", "Off", smallPill("Turn on", true), this::askPopup);
            if (!alerts) settingsRow(fix, R.drawable.ic_bell, p.warn(), "Notifications", "Off", smallPill("Turn on", true), this::askAlerts);
        }

        gap(content, 14);
        LinearLayout money = group(content, p.surface());
        settingsRow(money, R.drawable.ic_bell, 0xff2f7cf6, "Payments & alerts",
                capture && popup && alerts ? "All on" : "Some are off", chevron(), () -> openSetting(Setting.PAYMENTS));
        int mine = CustomCategories.custom(this).size();
        int rules = ledger.rules().size();
        settingsRow(money, R.drawable.ic_tag, 0xffe8669c, "Categories",
                (Categories.NAMES.length - 1 + mine) + " categories"
                        + (rules > 0 ? " · " + rules + (rules == 1 ? " payee" : " payees") + " remembered" : ""), chevron(), () -> openSetting(Setting.CATEGORIES));
        boolean budget = ledger.hasBudget();
        settingsRow(money, R.drawable.nav_budget, 0xff3fd0b6, "Budget",
                !budget ? "Not set up yet" : Budgets.off(this) ? "Paused · " + Budgets.cycle(this).describe() : Budgets.cycle(this).describe(),
                chevron(), () -> openSetting(Setting.BUDGET));
        SavingPlan plan = SavingPlan.load(this);
        settingsRow(money, R.drawable.nav_save, 0xff8b5cf6, "Savings", plan.active() ? describeShort(plan) : "Not set up yet",
                chevron(), () -> openSetting(Setting.SAVINGS));
        int unread = ledger.unread().size();
        settingsRow(money, R.drawable.ic_bank, 0xff4fd18b, "Supported banks", unread > 0
                ? unread + (unread == 1 ? " message" : " messages") + " Rill couldn’t read" : "M-PESA, I&M, SBM, Equity, KCB",
                chevron(), () -> openSetting(Setting.SUPPORTED));

        gap(content, 14);
        LinearLayout data = group(content, p.surface());
        settingsRow(data, R.drawable.ic_tray, 0xfff7a33b, "Import & export", "Bank statement, CSV", chevron(), () -> openSetting(Setting.DATA));
        settingsRow(data, R.drawable.ic_shield, 0xff8c6cf0, "Privacy",
                prefs.getBoolean("secure", true) ? "Screenshots blocked" : "Screenshots allowed", chevron(), () -> openSetting(Setting.PRIVACY));

        gap(content, 14);
        LinearLayout app = group(content, p.surface());
        long checked = Updater.lastChecked(this);
        if (Palette.CHOICE) settingsRow(app, R.drawable.nav_gear, p.accent(), "Appearance", appearanceLabel(), chevron(), () -> openSetting(Setting.APPEARANCE));
        if (Updater.BY_PLAY || moved) settingsRow(app, R.drawable.ic_refresh, 0xff36c2e3, "Updates", "Google Play", chevron(),
                Updater.BY_PLAY ? this::openPlay : () -> offerUpdate(true));
        else settingsRow(app, R.drawable.ic_refresh, 0xff36c2e3, "Updates",
                !Updater.automatic(this) ? "Automatic updates off" : checked == 0 ? "Automatic" : "Automatic · checked " + ago(checked),
                chevron(), () -> openSetting(Setting.UPDATES));
        settingsRow(app, R.drawable.ic_info, 0xff8e8e93, "About Rill", null, chevron(), () -> openSetting(Setting.ABOUT));
    }

    private View tick() {
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_check);
        mark.setImageTintList(ColorStateList.valueOf(p.accent()));
        mark.setContentDescription("Selected");
        mark.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        return mark;
    }

    private String appearanceLabel() {
        return switch (Palette.mode(this)) { case "light" -> "Light"; case "system" -> "Use device setting"; default -> "Dark"; };
    }

    private void appearancePage() {
        page("Appearance");
        String[] modes = {"system", "light", "dark"};
        String[] labels = {"Use device setting", "Light", "Dark"};
        section("Theme");
        LinearLayout choices = group(content, p.surface());
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            settingsRow(choices, 0, 0, labels[i], null,
                    Palette.mode(this).equals(mode) ? tick() : null, () -> {
                        prefs.edit().putString("appearance", mode).apply();
                        RillWidget.refresh(this);
                        QuickEntryWidget.refresh(this);
                        recreate();
                    });
        }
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
        text(copy, title, 16, p.ink(), false).setFontFeatureSettings("lnum");
        if (detail != null) {
            TextView sub = text(copy, detail, 13, p.muted(), false);
            // Tabular figures suit columns of money, not prose: "0.14.0" and "10%" read gappy.
            sub.setFontFeatureSettings("lnum");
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

    private void openSetting(Setting destination) {
        if (setting == Setting.ROOT) settingsScroll = scroll.getScrollY();
        setting = destination;
        render(false);
    }

    private void backToSettings() {
        if (fromSavings) {
            tab = TAB_SAVINGS;
            render(false);
            return;
        }
        setting = Setting.ROOT;
        render(false);
        if (setting == Setting.ROOT) {
            ScrollView parent = scroll;
            parent.post(() -> parent.scrollTo(0, settingsScroll));
        }
    }

    private void settingsScreen() {
        switch (setting) {
            case ROOT -> settingsView();
            case BUDGET -> {
                page("Budget period");
                budgetEditor(content, this::backToSettings);
            }
            case APPEARANCE -> appearancePage();
            case PAYMENTS -> paymentsPage();
            case CATEGORIES -> categoriesPage();
            case SAVINGS -> savingsPage();
            case SUPPORTED -> supportedPage();
            case DATA -> dataPage();
            case PRIVACY -> privacyPage();
            case UPDATES -> updatesPage();
            case ABOUT -> aboutPage();
        }
    }

    private void page(String title) {
        titleBar(title, null, glassButton(R.drawable.ic_arrow_left, "Back", this::backToSettings), null);
    }

    private void paymentsPage() {
        boolean capture = captureOn(), popup = popupOn(), alerts = alertsOn();
        page("Payments & alerts");
        section("When you pay");
        LinearLayout group = group(content, p.surface());
        settingsRow(group, 0, 0, "Read payment messages", captureSummary(),
                new Toggle(this, capture, p.accent(), p.track()), this::captureSettings);
        settingsRow(group, 0, 0, "Payment popups", popup ? null : "Notifications instead",
                new Toggle(this, popup, p.accent(), p.track()), this::askPopup);
        settingsRow(group, 0, 0, "Notifications", null,
                new Toggle(this, alerts, p.accent(), p.track()), this::askAlerts);
        section("Notices");
        LinearLayout notices = group(content, p.surface());
        boolean onlyImportant = Notice.importantOnly(this);
        Toggle important = new Toggle(this, onlyImportant, p.accent(), p.track());
        LinearLayout importantRow = settingsRow(notices, 0, 0, "Important notices only", null, important, null);
        clickable(importantRow, () -> {
            boolean next = !important.isChecked();
            buzz(important, HapticFeedbackConstants.CLOCK_TICK);
            important.setChecked(next);
            // Said before the switch takes effect, so turning it on is still confirmed.
            if (next) quiet("Only important notices from now on");
            Notice.setImportantOnly(this, next);
            if (!next) quiet("Showing every notice");
        }, 0);
        if (!capture) {
            gap(content, 12);
            text(content, "Blocked? App info › ⋮ › Allow restricted settings.", 13, p.muted(), false);
            gap(content, 8);
            content.addView(pillButton("Open App info", false, this::appInfo), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
    }

    private void categoriesPage() {
        page("Categories");
        section("Tagging");
        LinearLayout group = group(content, p.surface());
        int mine = CustomCategories.custom(this).size();
        int rules = ledger.rules().size();
        settingsRow(group, 0, 0, "Your categories", mine == 0 ? "None yet" : mine + " added", chevron(), this::manageCategories);
        settingsRow(group, 0, 0, "Remembered payees", rules == 0 ? "None yet" : (rules == 1 ? "1 payee" : rules + " payees"),
                chevron(), this::manageRules);
        boolean az = prefs.getBoolean("categoriesAz", false);
        settingsRow(group, 0, 0, "Sort when tagging", null, valueChevron(az ? "A–Z" : "Most used"), () -> {
            prefs.edit().putBoolean("categoriesAz", !prefs.getBoolean("categoriesAz", false)).apply();
            render(true);
        });
    }

    private void savingsPage() {
        page("Savings");
        SavingPlan plan = SavingPlan.load(this);
        if (!plan.active()) {
            settingsRow(group(content, p.surface()), 0, 0, "Plan your savings", "Not set up yet", chevron(), this::setUpSaving);
        } else {
            section("Your batch");
            LinearLayout rule = group(content, p.surface());
            settingsRow(rule, 0, 0, "From each payment", null, valueChevron(plan.mode().equals("Fixed amount")
                    ? Money.format(plan.value() * 100L) : plan.value() + "%"), () -> editPlan(plan));
            settingsRow(rule, 0, 0, "Most from one payment", null, valueChevron(Money.format(plan.cap() * 100L)), () -> editPlan(plan));
            settingsRow(rule, 0, 0, "Ready when it reaches", null, valueChevron(Money.format(plan.batch() * 100L)), () -> editPlan(plan));
            settingsRow(rule, 0, 0, "Remind me", null, valueChevron(reminderLabel(PlanAlerts.remindDays(this))), this::pickReminder);
            footnote("Counting since " + shortDate(plan.start()) + (plan.ziidi() ? ". M-PESA payments are skipped." : "."));
        }
        Accounts.Platform platform = Accounts.current(this);
        section("Where it goes");
        LinearLayout account = group(content, p.surface());
        settingsRow(account, 0, 0, "Move it to", null, valueChevron(platform.name()), this::choosePlatform);
        if (platform.id().equals(Accounts.ZIIDI)) return;
        settingsRow(account, 0, 0, "Member number", null, valueChevron(platform.member().isEmpty() ? "Add" : platform.member()), this::editMember);
        List<String> ways = new ArrayList<>();
        if (platform.byPayBill()) ways.add("PayBill " + platform.paybill());
        if (platform.byBank()) ways.add(platform.bank() + " transfer");
        settingsRow(account, 0, 0, "How you pay", ways.isEmpty() ? "Add a PayBill or bank details" : String.join(" · ", ways),
                chevron(), () -> platformSheet(platform));
    }

    private void dataPage() {
        page("Import & export");
        LinearLayout group = group(content, p.surface());
        settingsRow(group, R.drawable.ic_tray, 0xfff7a33b, "Export transactions", "CSV", chevron(), this::exportCsv);
        settingsRow(group, R.drawable.ic_bank, 0xff4fd18b, "Import a bank statement", "CSV", chevron(), this::chooseBank);
        footnote("Uninstalling Rill deletes your transactions.");
    }

    private void privacyPage() {
        page("Privacy");
        section("On this phone");
        LinearLayout group = group(content, p.surface());
        Toggle secure = new Toggle(this, prefs.getBoolean("secure", true), p.accent(), p.track());
        LinearLayout row = settingsRow(group, 0, 0, "Block screenshots", null, secure, null);
        clickable(row, () -> {
            boolean next = !secure.isChecked();
            buzz(secure, HapticFeedbackConstants.CLOCK_TICK);
            secure.setChecked(next);
            prefs.edit().putBoolean("secure", next).apply();
            quiet(next ? "Screenshots blocked" : "Screenshots allowed");
            applySecure(getWindow());
        }, 0);
        if (AppAnalytics.available(this)) {
            section("Usage");
            LinearLayout usage = group(content, p.surface());
            boolean active = AppAnalytics.enabled(this);
            Toggle ping = new Toggle(this, active, p.accent(), p.track());
            settingsRow(usage, 0, 0, "Daily activity", null, ping, () -> {
                AppAnalytics.setEnabled(this, !active);
                render(true);
            });
            if (active) {
                boolean details = AppAnalytics.diagnostics(this);
                Toggle diagnostics = new Toggle(this, details, p.accent(), p.track());
                settingsRow(usage, 0, 0, "Share diagnostics", "Install age, message counts", diagnostics, () -> {
                    AppAnalytics.setDiagnostics(this, !details);
                    render(true);
                });
            }
        }
        gap(content, 18);
        settingsRow(group(content, p.surface()), R.drawable.ic_shield, 0xff8c6cf0,
                "Privacy policy", null, chevron(), () -> openUrl("https://rill.kigo.ke/privacy"));
    }

    private void updatesPage() {
        page("Updates");
        section("Rill " + version());
        LinearLayout group = group(content, p.surface());
        Toggle auto = new Toggle(this, Updater.automatic(this), p.accent(), p.track());
        long checked = Updater.lastChecked(this);
        LinearLayout row = settingsRow(group, 0, 0, "Automatic updates", checked == 0 ? null : "Last checked " + ago(checked), auto, null);
        clickable(row, () -> {
            boolean next = !auto.isChecked();
            buzz(auto, HapticFeedbackConstants.CLOCK_TICK);
            auto.setChecked(next);
            Updater.setAutomatic(this, next);
            quiet(next ? "Automatic updates on" : "Automatic updates off");
            if (next && Updater.due(this)) checkForUpdate(false);
        }, 0);
        Updater.Ready ready = Updater.ready(this);
        settingsRow(group, 0, 0, ready != null ? "Install " + ready.version() : "Check now", null, chevron(),
                () -> { if (Updater.ready(this) != null) offerUpdate(true); else checkForUpdate(true); });
    }

    private void aboutPage() {
        page("About Rill");
        LinearLayout brand = column();
        brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setPadding(0, dp(10), 0, dp(18));
        brand.addView(logo(72), new LinearLayout.LayoutParams(dp(72), dp(72)));
        TextView named = text(brand, "Rill", 22, p.ink(), true);
        named.setGravity(Gravity.CENTER);
        named.setPadding(0, dp(12), 0, 0);
        TextView versioned = text(brand, "Version " + version(), 14, p.muted(), false);
        versioned.setGravity(Gravity.CENTER);
        versioned.setFontFeatureSettings("lnum");
        content.addView(brand);
        section("Legal");
        LinearLayout group = group(content, p.surface());
        settingsRow(group, 0, 0, "Privacy policy", null, chevron(), () -> openUrl("https://rill.kigo.ke/privacy"));
        settingsRow(group, 0, 0, "Terms", null, chevron(), () -> openUrl("https://rill.kigo.ke/terms"));
        section("Credits");
        group = group(content, p.surface());
        settingsRow(group, 0, 0, "Font", "Manrope, SIL Open Font License", chevron(), () -> openUrl("https://rill.kigo.ke/fonts/Manrope-OFL.txt"));
        settingsRow(group, 0, 0, "Category icons", "Lucide, ISC licence", chevron(), () -> openUrl("https://rill.kigo.ke/Lucide-ISC.txt"));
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
            text(sheet.body, "When you tag a payment, turn on “Always use this for…” to remember that payee’s category.", 15, p.muted(), false);
            sheet.show();
            return;
        }
        text(sheet.body, "New payments to these payees get the same category.", 14, p.muted(), false);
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
        if (review.isEmpty()) { quiet("Nothing to tag"); return; }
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
        sheet.compact();
        if (lastSaved != null) {
            LinearLayout done = new LinearLayout(this);
            done.setGravity(Gravity.CENTER_VERTICAL);
            done.setBackground(rounded(p.positiveBg(), 0, 16));
            done.setPadding(dp(14), 0, dp(4), 0);
            done.addView(text(null, "✓  " + lastSaved, 14, p.positive(), false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView undo = text(null, "Undo", 14, p.ink(), true);
            undo.setPadding(dp(12), dp(10), dp(12), dp(10));
            clickable(undo, () -> { sheet.dialog.dismiss(); undoLast.run(); }, 14);
            done.addView(undo);
            LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, -2);
            doneParams.bottomMargin = dp(8);
            sheet.body.addView(done, 0, doneParams);
        }
        TextView paid = text(sheet.body, "", 32, p.ink(), false);
        paid.setText(amount(entry.cents(), inflow ? "+" : ""));
        paid.setGravity(Gravity.CENTER);
        text(sheet.body, FULL.format(Instant.ofEpochMilli(entry.time()))
                + (entry.feeCents() > 0 ? " · fee " + Money.format(entry.feeCents()) : ""), 13, p.muted(), false).setGravity(Gravity.CENTER);
        LinearLayout proof = new LinearLayout(this);
        proof.setGravity(Gravity.CENTER);
        sheet.body.addView(proof, new LinearLayout.LayoutParams(-1, -2));
        TextView code = text(null, entry.source() + " · " + entry.reference(), 13, p.muted(), false);
        code.setPadding(dp(8), dp(8), dp(8), dp(8));
        proof.addView(code);
        if (!entry.reference().startsWith("MAN-")) {
            // The code is what M-PESA, a bank or a shop asks for when something went wrong.
            android.graphics.drawable.Drawable copyIcon = getDrawable(R.drawable.ic_copy).mutate();
            copyIcon.setTint(p.muted());
            copyIcon.setBounds(0, 0, dp(14), dp(14));
            code.setCompoundDrawablesRelative(null, null, copyIcon, null);
            code.setCompoundDrawablePadding(dp(6));
            code.setContentDescription(entry.source() + " code " + entry.reference() + ". Copy");
            clickable(code, () -> {
                copy(entry.source() + " code", entry.reference());
                // Android shows its own "Copied" with the code hidden, so Rill adds nothing.
                buzz(code, HapticFeedbackConstants.CONFIRM);
            }, 10);
        }
        if (ledger.receipt(entry.source(), entry.reference()) != null) {
            TextView receipt = text(null, "Receipt", 13, p.ink(), true);
            Drawable paper = getDrawable(R.drawable.ic_receipt).mutate();
            paper.setTint(p.ink());
            paper.setBounds(0, 0, dp(15), dp(15));
            receipt.setCompoundDrawablesRelative(paper, null, null, null);
            receipt.setCompoundDrawablePadding(dp(5));
            receipt.setPadding(dp(8), dp(8), dp(8), dp(8));
            receipt.setContentDescription("Show receipt");
            clickable(receipt, () -> startActivity(ReceiptActivity.intent(this, entry)), 10);
            proof.addView(receipt);
        }
        gap(sheet.body, 10);

        SavingPlan plan = SavingPlan.load(this);
        Entry asExpense = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), "expense", entry.category());
        long saving = plan.contribution(asExpense);
        boolean expense = ambiguous || entry.kind().equals("expense");

        LinearLayout categories = column();
        boolean untagged = ambiguous || entry.category().equals("Uncategorized");
        if (untagged) text(categories, "What was it for?", 14, p.muted(), false).setPadding(dp(2), 0, 0, 0);
        if (saving > 0 && untagged) {
            text(categories, "Tagging it adds " + Money.format(saving) + " to your batch", 13, p.positive(), false).setPadding(dp(2), 0, 0, 0);
        }
        if (untagged) gap(categories, 10);
        // On when this payee already has a remembered category, so the switch shows what Rill will do.
        String rule = ledger.ruleFor(entry.merchant());
        Toggle remember = new Toggle(this, rule != null, p.accent(), p.track());
        String current = entry.kind().equals("expense") && !entry.category().equals("Uncategorized") ? entry.category() : null;
        categories.addView(categoryPicker(current, choice ->
                saveAndContinue(sheet, entry, "expense", choice, remember.isChecked(), queue)));
        LinearLayout rememberRow = new LinearLayout(this);
        rememberRow.setGravity(Gravity.CENTER_VERTICAL);
        rememberRow.setPadding(dp(2), dp(12), 0, dp(4));
        TextView rememberText = text(null, "Always use this for " + Names.pretty(entry.merchant()), 14, p.ink(), false);
        rememberText.setSingleLine();
        rememberText.setEllipsize(TextUtils.TruncateAt.END);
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
        gap(types, 10);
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

        gap(sheet.body, 4);
        LinearLayout links = new LinearLayout(this);
        links.setGravity(Gravity.CENTER_VERTICAL);
        if (ambiguous || bankSend) {
            TextView transfer = text(null, bankSend ? "To my own account" : "It was just a transfer", 15, p.ink(), false);
            transfer.setPadding(dp(4), dp(12), dp(12), dp(12));
            clickable(transfer, () -> saveAndContinue(sheet, entry, "transfer", "Other", false, queue), 12);
            links.addView(transfer);
        }
        if (expense && !ambiguous && !bankSend) {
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
            TextView skip = text(null, "Skip · " + queue.size() + " left", 15, p.ink(), false);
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
     * Two rows of the categories you use most. "…" opens the rest, and "New", which makes your
     * own and picks it as soon as it's saved. Picking one closes the list again.
     */
    private LinearLayout categoryPicker(String current, Consumer<String> onPick) {
        LinearLayout holder = column();
        fillCategoryPicker(holder, current, onPick, false);
        return holder;
    }

    private void fillCategoryPicker(LinearLayout holder, String current, Consumer<String> onPick, boolean all) {
        holder.removeAllViews();
        String[] selected = {current};
        Consumer<String> pick = choice -> {
            selected[0] = choice;
            onPick.accept(choice);
            if (all && holder.isAttachedToWindow()) fillCategoryPicker(holder, choice, onPick, false);
        };
        Map<String, Integer> usage = ledger.categoryUsage();
        List<String> ordered = new ArrayList<>(CustomCategories.all(this));
        ordered.remove(Categories.OTHER);
        // The short list is always the most used; the whole one follows the order set in Settings.
        if (all && prefs.getBoolean("categoriesAz", false)) ordered.sort(String.CASE_INSENSITIVE_ORDER);
        else ordered.sort((a, b) -> Integer.compare(usage.getOrDefault(b, 0), usage.getOrDefault(a, 0)));
        ordered.add(Categories.OTHER);
        if (all) {
            FlowLayout flow = chips(ordered.toArray(new String[0]), current, pick);
            TextView add = chip("+  New", false);
            add.setTextColor(p.link());
            add.setContentDescription("New category");
            add.setOnClickListener(view -> categorySheet(null, name -> {
                onPick.accept(name);
                if (holder.isAttachedToWindow()) fillCategoryPicker(holder, name, onPick, false);
            }));
            flow.addView(add);
            holder.addView(flow);
            return;
        }
        TextView more = chip("", false);
        Drawable dots = getDrawable(R.drawable.ic_more).mutate();
        dots.setTint(p.ink());
        dots.setBounds(0, 0, dp(20), dp(20));
        more.setCompoundDrawablesRelative(dots, null, null, null);
        more.setPadding(dp(14), 0, dp(14), 0);
        more.setContentDescription("More categories");
        more.setOnClickListener(view -> {
            buzz(view, HapticFeedbackConstants.CLOCK_TICK);
            // The list needs the room the keyboard is taking.
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(holder.getWindowToken(), 0);
            fillCategoryPicker(holder, selected[0], onPick, true);
        });
        int width = getResources().getDisplayMetrics().widthPixels - dp(44);
        FlowLayout flow = chips(ordered.toArray(new String[0]), current, pick);
        int shown = fitting(flow, more, width);
        int chosen = ordered.indexOf(current);
        if (chosen >= shown) {
            // What this payment already has stays in sight, in front of the usual ones.
            ordered.remove(chosen);
            ordered.add(0, current);
            flow = chips(ordered.toArray(new String[0]), current, pick);
            shown = fitting(flow, more, width);
        }
        flow.removeViews(shown, flow.getChildCount() - shown);
        flow.addView(more);
        holder.addView(flow);
    }

    /** How many of the chips fit in two rows with {@code more} after them. */
    private int fitting(FlowLayout flow, View more, int width) {
        int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        more.measure(any, any);
        // Icons aren't counted until a chip is on screen, so their room is added here.
        int end = dp(8) + more.getMeasuredWidth() + dp(20);
        int x = 0, row = 1;
        for (int i = 0; i < flow.getChildCount(); i++) {
            View chip = flow.getChildAt(i);
            chip.measure(any, any);
            int w = Math.min(width, chip.getMeasuredWidth() + dp(26));
            if (x > 0 && x + w > width) { row++; x = 0; }
            if (row > 2 || (row == 2 && x + w + end > width)) return Math.max(1, i);
            x += w + dp(8);
        }
        return flow.getChildCount();
    }

    /** Equal tabs in one pill, for a choice between two or three things. */
    private LinearLayout tabs(String[] labels, String selected, Consumer<String> onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setBackground(rounded(p.surfaceAlt(), 0, 21));
        row.setPadding(dp(3), dp(3), dp(3), dp(3));
        List<TextView> views = new ArrayList<>();
        Consumer<String> style = choice -> {
            for (TextView view : views) {
                boolean on = view.getText().toString().equals(choice);
                view.setSelected(on);
                view.setTextColor(on ? p.ink() : p.muted());
                view.setBackground(on ? rounded(p.dark() ? 0xff48484a : 0xffffffff, 0, 18) : null);
            }
        };
        for (String label : labels) {
            TextView tab = text(null, label, 15, p.muted(), true);
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(dp(38));
            tab.setOnClickListener(view -> {
                buzz(view, HapticFeedbackConstants.CLOCK_TICK);
                style.accept(label);
                onPick.accept(label);
            });
            views.add(tab);
            row.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
        style.accept(selected);
        return row;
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
            gap(sheet.body, BETWEEN);
            sheet.body.addView(linkButton("Move its payments into another", () -> {
                sheet.dialog.dismiss();
                mergeSheet(editing);
            }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
        if (editing != null) {
            gap(sheet.body, BETWEEN);
            TextView delete = dangerButton("Delete category");
            delete.setOnClickListener(view -> {
                sheet.dialog.dismiss();
                int uses = ledger.categoryUsage().getOrDefault(editing, 0);
                confirmSheet("Delete " + editing + "?",
                        uses == 0 ? "It has no payments." : (uses == 1 ? "Its 1 payment moves" : "Its " + uses + " payments move") + " to Other.",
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
        text(sheet.body, "Tap one to rename or merge it.", 14, p.muted(), false);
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
        text(sheet.body, custom ? "Pick where its payments go. " + from + " is then deleted." : "Pick where its payments go.", 15, p.muted(), false);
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
                (uses == 0 ? from + " has no payments." : (uses == 1 ? "1 payment" : uses + " payments") + " become " + to + ".")
                        + (custom ? " " + from + " is deleted." : "") + " You can’t undo this.",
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
        Sheet sheet = new Sheet("Remind me when it’s ready");
        sheet.body.addView(chips(labels, selected, choice -> {
            int index = Arrays.asList(labels).indexOf(choice);
            PlanAlerts.setRemindDays(this, days[index]);
            sheet.dialog.dismiss();
            render(true);
            toast(days[index] == 0 ? "You’ll be told once when a batch is ready" : "Reminders " + choice.toLowerCase(Locale.ROOT));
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
            problem("This payment changed", "Open it again.");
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
                : kind.equals("expense") ? category + (saving > 0 ? " · " + Money.format(saving) + " to your batch" : "")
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
        snack(kind.equals("expense") ? "Saved as " + message : message, "Undo", undo);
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

    private Dialog manualEntryDialog;

    /** A line of small text that opens a choice: "Today ⌄". */
    private TextView quietChoice() {
        TextView line = text(null, "", 14, p.ink(), false);
        Drawable down = getDrawable(R.drawable.ic_chevron_down).mutate();
        down.setTint(p.muted());
        down.setBounds(0, 0, dp(16), dp(16));
        line.setCompoundDrawablesRelative(null, null, down, null);
        line.setCompoundDrawablePadding(dp(4));
        line.setPadding(dp(4), dp(10), dp(4), dp(10));
        line.setSingleLine();
        return line;
    }

    private TextView dayChoice(LocalDate[] date) {
        LocalDate today = LocalDate.now(NAIROBI);
        TextView line = quietChoice();
        Runnable show = () -> {
            String day = date[0].equals(today) ? "Today" : date[0].equals(today.minusDays(1)) ? "Yesterday"
                    : date[0].format(date[0].getYear() == today.getYear() ? DAY : DAY_YEAR);
            line.setText(day);
            line.setContentDescription("Date, " + day + ". Change");
        };
        show.run();
        clickable(line, () -> {
            DatePickerDialog picker = new DatePickerDialog(this, (dialog, y, m, d) -> {
                date[0] = LocalDate.of(y, m + 1, d);
                show.run();
            }, date[0].getYear(), date[0].getMonthValue() - 1, date[0].getDayOfMonth());
            picker.getDatePicker().setMaxDate(today.atTime(LocalTime.MAX).atZone(NAIROBI).toInstant().toEpochMilli());
            picker.show();
        }, 12);
        return line;
    }

    private void addManual(LocalDate initialDate) {
        if (manualEntryDialog != null && manualEntryDialog.isShowing()) return;
        Sheet sheet = new Sheet("Add a transaction");
        manualEntryDialog = sheet.dialog;
        sheet.dialog.setOnDismissListener(dialog -> manualEntryDialog = null);
        String[] kind = {"expense"};
        String[] account = {"Cash"};
        String[] picked = {null};
        LocalDate[] date = {initialDate == null ? LocalDate.now(NAIROBI) : initialDate};
        Runnable[] showAccount = {() -> { }};
        EditText[] descriptionBox = new EditText[1];
        LinearLayout[] categorySection = new LinearLayout[1];
        sheet.compact();

        sheet.body.addView(tabs(new String[]{"Expense", "Income"}, "Expense", choice -> {
            kind[0] = choice.toLowerCase(Locale.ROOT);
            boolean income = kind[0].equals("income");
            // Money in has no category, so the picker goes rather than taking a pick it would drop.
            showAccount[0].run();
            descriptionBox[0].setHint(income ? "e.g. Salary, or a chama payout" : "e.g. Mama mboga");
            categorySection[0].setVisibility(income ? View.GONE : View.VISIBLE);
        }), new LinearLayout.LayoutParams(-1, -2));
        gap(sheet.body, 12);
        EditText amount = field(sheet.body, "Amount (KSh)", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText description = field(sheet.body, "Description", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        description.setHint("e.g. Mama mboga");
        descriptionBox[0] = description;
        // Mostly cash and mostly today, so both share one line until they're tapped.
        List<String> paidFrom = new ArrayList<>();
        paidFrom.add("Cash");
        paidFrom.addAll(Accounts.banks(this));
        TextView from = quietChoice();
        showAccount[0] = () -> {
            String lead = kind[0].equals("income") ? "Received in  " : "Paid from  ";
            SpannableString line = new SpannableString(lead + account[0]);
            line.setSpan(new android.text.style.ForegroundColorSpan(p.muted()), 0, lead.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            from.setText(line);
        };
        showAccount[0].run();
        LinearLayout details = new LinearLayout(this);
        details.setGravity(Gravity.CENTER_VERTICAL);
        details.addView(from);
        details.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        details.addView(dayChoice(date));
        sheet.body.addView(details, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout accounts = column();
        accounts.setPadding(0, dp(4), 0, dp(4));
        accounts.setVisibility(View.GONE);
        accounts.addView(chips(paidFrom.toArray(new String[0]), "Cash", choice -> {
            account[0] = choice;
            accounts.setVisibility(View.GONE);
            showAccount[0].run();
        }));
        sheet.body.addView(accounts);
        clickable(from, () -> accounts.setVisibility(accounts.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE), 12);
        gap(sheet.body, 8);
        LinearLayout categoryHolder = column();
        categorySection[0] = categoryHolder;
        label(categoryHolder, "Category");
        categoryHolder.addView(categoryPicker(null, choice -> picked[0] = choice));
        gap(categoryHolder, 14);
        sheet.body.addView(categoryHolder);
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
            if (!ledger.addManual(added)) {
                problem("Couldn’t save the transaction", "Tap Add to try again.");
                return;
            }
            sheet.dialog.dismiss();
            refreshAfterChange();
            notice(Notices.Level.NORMAL, Notices.manualTitle(added), Notices.manualDetail(added), false, "Undo",
                    () -> { ledger.remove(added); refreshAfterChange(); }, true, () -> {
                        Entry saved = ledger.find(added.source(), added.reference());
                        if (saved != null) edit(saved);
                    });
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        sheet.show();
        amount.requestFocus();
    }

    // ---------------------------------------------------------------- plan and funding

    private void editPlan(SavingPlan current) {
        Sheet sheet = new Sheet("Batch rule");
        text(sheet.body, "What each payment adds to your batch.", 14, p.muted(), false);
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
        sheet.body.addView(chips(MODES, current.mode(), choice -> {
            mode[0] = choice;
            value.setText(choice.equals(current.mode()) ? Integer.toString(current.value()) : "10");
            update.run();
        }));
        gap(sheet.body, 12);
        valueHolder.addView(valueLabel);
        valueHolder.addView(value);
        sheet.body.addView(valueHolder);
        label(sheet.body, "Most one payment can add (KSh)");
        sheet.body.addView(cap);
        label(sheet.body, "Ready when it reaches (KSh, at least 100)");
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
            text(sheet.body, "Changes apply to payments since " + shortDate(current.start()) + ".", 13, p.muted(), false);
        }
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Save rule", true, () -> {
            Integer v = whole(value, 1, mode[0].equals("Percentage") ? 100 : 100_000,
                    mode[0].equals("Percentage") ? "Enter 1 to 100" : "Enter 1 to 100,000");
            Integer c = whole(cap, 1, 100_000, "Enter 1 to 100,000");
            Integer b = whole(batch, SavingPlan.ETICA_MINIMUM, 1_000_000, "Enter at least KSh 100");
            if (v == null || c == null || b == null) return;
            long start = current.active() ? current.start() : month.isChecked()
                    ? LocalDate.now(NAIROBI).withDayOfMonth(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli()
                    : LocalDate.now(NAIROBI).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
            prefs.edit().putString("mode", mode[0]).putInt("value", v).putInt("cap", c)
                    .putInt("batch", b).putBoolean("ziidi", ziidi.isChecked()).putLong("start", start)
                    .remove(Onboarding.SAVING_SKIPPED).apply();
            sheet.dialog.dismiss();
            refreshAfterChange();
            toast(current.active() ? "Batch rule updated" : "Batch rule on");
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        if (current.active()) {
            TextView stop = text(sheet.body, "Turn off batch rule", 15, p.danger(), true);
            stop.setGravity(Gravity.CENTER);
            stop.setPadding(0, dp(14), 0, dp(6));
            clickable(stop, () -> {
                sheet.dialog.dismiss();
                confirmSheet("Turn off the batch rule?", "Payments stop adding to your batch.",
                        "Turn off", true, () -> {
                            prefs.edit().remove("start").apply();
                            refreshAfterChange();
                            toast("Batch rule off");
                        });
            });
        }
        sheet.show();
    }

    private void editMember() {
        Accounts.Platform platform = Accounts.current(this);
        Sheet sheet = new Sheet(platform.name() + " member number");
        text(sheet.body, "The account number you use to pay " + platform.name() + ". Include any suffix.", 14, p.muted(), false);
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
            if (marked > 0) toast("Member number saved · " + marked + (marked == 1 ? " payment" : " payments") + " now count as moved");
            else quiet(typed.isEmpty() ? "Member number removed" : "Member number saved");
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        sheet.show();
        member.requestFocus();
    }

    private void invest(long cents) {
        Accounts.Platform platform = Accounts.current(this);
        if (platform.id().equals(Accounts.ZIIDI)) {
            // Ziidi is M-PESA's own fund: no PayBill, you invest from the M-PESA app.
            Sheet sheet = new Sheet("Move " + Money.format(cents));
            text(sheet.body, "Into Ziidi, M-PESA’s money market fund. In the M-PESA app open Ziidi and choose Invest, or dial *334# and pick Ziidi.",
                    14, p.muted(), false);
            gap(sheet.body, 12);
            copyRow(sheet.body, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
            gap(sheet.body, 14);
            sheet.body.addView(pillButton("Open M-PESA", true, this::openMpesa), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            sheet.show();
            return;
        }
        boolean[] byBank = {!platform.byPayBill() && platform.byBank()};
        Sheet sheet = new Sheet("Move " + Money.format(cents));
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
        text(route, "In M-PESA, choose Lipa na M-PESA › Pay Bill and enter these.", 14, p.muted(), false);
        gap(route, 12);
        copyRow(route, "Business number", platform.paybill(), platform.paybill());
        memberRow(route, sheet, platform, "Account number");
        copyRow(route, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
        gap(route, 14);
        route.addView(pillButton("Open M-PESA", true, this::openMpesa), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        platformAppButton(route, platform);
    }

    private void investByBank(LinearLayout route, Sheet sheet, Accounts.Platform platform, long cents) {
        if (!platform.byBank()) {
            text(route, "Add " + platform.name() + "’s bank account. It’s on their website, app or statement.", 15, p.muted(), false);
            gap(route, 12);
            route.addView(pillButton("Add bank details", true, () -> { sheet.dialog.dismiss(); platformSheet(platform); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            return;
        }
        text(route, "In your bank’s app, send money to this account with your member number as the reference.", 14, p.muted(), false);
        gap(route, 12);
        copyRow(route, "Bank", platform.bank(), platform.bank());
        if (!platform.accountName().isEmpty()) copyRow(route, "Account name", platform.accountName(), platform.accountName());
        copyRow(route, "Account number", platform.accountNumber(), platform.accountNumber());
        memberRow(route, sheet, platform, "Reference");
        copyRow(route, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
        gap(route, 14);
        long pending = cents;
        route.addView(pillButton("Record deposit", true, () -> { sheet.dialog.dismiss(); recordFunding(pending); }),
                new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        platformAppButton(route, platform);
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
        gap(route, BETWEEN);
        route.addView(linkButton("Open " + platform.name(), () -> {
            if (!platform.app().isEmpty()) openApp(platform.app(), platform.site().isEmpty() ? "https://www.google.com/search?q=" + Uri.encode(platform.name()) : platform.site());
            else openUrl(platform.site());
        }), new LinearLayout.LayoutParams(-1, dp(BUTTON)));
    }

    // ---------------------------------------------------------------- banks and platforms

    private void choosePlatform() {
        List<Accounts.Platform> all = Accounts.platforms(this);
        String current = Accounts.current(this).id();
        Sheet sheet = new Sheet("Where your batch goes");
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
            text(copy, platform.id().equals(Accounts.ZIIDI) ? "M-PESA’s fund · move it from the M-PESA app"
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
                quiet("Your batch goes to " + platform.name());
            }, 16);
            sheet.body.addView(row);
        }
        sheet.show();
    }

    /** Your details with a supported platform: member number, and its bank route if you pay by bank. */
    private void platformSheet(Accounts.Platform editing) {
        Sheet sheet = new Sheet(editing.name());
        text(sheet.body, (editing.byPayBill() ? "M-PESA PayBill " + editing.paybill() + ". " : "")
                + "Your member number is in " + editing.name() + "’s app or statement. The bank account is for paying by bank.", 14, p.muted(), false);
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
        page("Supported banks");
        Map<String, Ledger.Activity> activity = ledger.activity();
        LinearLayout group = group(content, p.surface());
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
            if (Icons.logo(institution.name()) != 0) withLogo(row, institution.name());
            else row.addView(monogram(institution.name()), 0);
        }
        List<Ledger.Unread> unread = ledger.unread();
        if (!unread.isEmpty()) {
            gap(content, 18);
            text(content, unread.size() == 1 ? "1 message Rill couldn’t read" : unread.size() + " messages Rill couldn’t read", 17, p.ink(), true);
            text(content, "Numbers are hidden.",
                    13, p.muted(), false);
            gap(content, 10);
            LinearLayout list = group(content, p.surface());
            StringBuilder all = new StringBuilder();
            for (Ledger.Unread message : unread.subList(0, Math.min(8, unread.size()))) {
                LinearLayout row = settingsRow(list, 0, 0, message.source() + (message.count() > 1 ? " · " + message.count() + " times" : ""),
                        message.template(), null, null);
                ((TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(1)).setMaxLines(4);
            }
            for (Ledger.Unread message : unread) all.append(message.source()).append(": ").append(message.template()).append("\n\n");
            gap(content, 10);
            content.addView(pillButton("Copy them", true, () -> copy("Messages Rill couldn’t read", all.toString().trim())),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
            gap(content, BETWEEN);
            content.addView(linkButton("Clear the list", () -> { ledger.forgetUnread(); render(true); }),
                    new LinearLayout.LayoutParams(-1, dp(BUTTON)));
        }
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
        text(sheet.body, "For a payment to " + fund() + " you’ve already made.", 14, p.muted(), false);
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
                : "Waiting to show in your " + fund() + " account.", 15, p.muted(), false);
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
            gap(sheet.body, BETWEEN);
        }
        TextView delete = dangerButton("Delete this record");
        delete.setOnClickListener(view -> {
            sheet.dialog.dismiss();
            ledger.removeFunding(deposit.id());
            refreshAfterChange();
            snack("Deposit record deleted", "Undo", () -> {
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
        Entry current = ledger.find(receipt.source(), receipt.reference());
        if (current == null || !isPlatformReceipt(current)) {
            problem("That payment changed", "Check the receipt first.");
            refreshAfterChange();
            return;
        }
        ledger.fund(current.cents(), current.time(), current.reference(), false);
        refreshAfterChange();
        snack("Taken off your batch", "Undo", () -> {
            for (Ledger.Funding deposit : ledger.funding()) {
                if (current.reference().equals(deposit.reference())) ledger.removeFunding(deposit.id());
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

    void appInfo() {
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
        String message = "Payments are logged when the SMS arrives." + checked;
        if (listenerOn()) {
            confirmSheet("Read payment messages", message + " Notification access is on too.", "Done", false, null,
                    "Open App info", this::appInfo);
        } else {
            confirmSheet("Read payment messages", message,
                    "Done", false, null, "Add notification access", this::notificationAccess);
        }
    }

    private void askSmsCapture() {
        // Always ask. If Android is refusing for the user, the answer comes straight back and opens
        // captureBlocked(); once they've lifted that, only asking again shows Android's question.
        confirmSheet("Read payment messages",
                "Rill logs each payment when its SMS arrives.",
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
        if (onboarding != null) {
            if (request == Onboarding.SMS_REQUEST) onboarding.smsAnswered();
            else onboarding.refresh();
            return;
        }
        if (request == CAPTURE_REQUEST) {
            if (Capture.liveOn(this)) {
                Capture.start(this);
                toast("SMS access is on");
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
                captureBlocked();
            }
            refreshAfterChange();
            return;
        }
        refreshAfterChange();
    }

    // ---------------------------------------------------------------- statements and export

    private void chooseBank() {
        String[] banks = Accounts.banks(this).toArray(new String[0]);
        if (banks.length == 0) return;
        int[] icons = new int[banks.length];
        Arrays.fill(icons, R.drawable.ic_bank);
        menuSheet("Which bank is the statement from?", banks, null, icons, index -> {
            bankImport = banks[index];
            confirmSheet(banks[index] + " statement",
                    "Choose a CSV with these columns:\n\ndate, reference, description, amount, kind, fee\n\nDates as 2026-11-27. Money out is negative. kind and fee are optional.\n\nExample:\n2026-11-21,DEMO-1,Groceries,-500.00,,",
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
        tab = 0; category = null; inbox = false; monthOffset = 0; query = ""; limit = 60;
        render(false);
    }

    private void refreshAfterChange() {
        PlanAlerts.refresh(this);
        render(true);
    }

    void launch(Intent intent) {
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

        /** For a sheet with an amount in it: the keyboard waits for a tap. */
        void quietKeyboard() {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }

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

        /** A small centred title instead of the large one. */
        void compact() {
            TextView heading = (TextView) body.getChildAt(0);
            heading.setTextSize(17);
            heading.setTypeface(medium());
            heading.setLetterSpacing(0f);
            heading.setGravity(Gravity.CENTER);
            heading.setMaxLines(2);
            heading.setEllipsize(TextUtils.TruncateAt.END);
            heading.setPadding(0, dp(4), 0, dp(4));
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
            gap(sheet.body, BETWEEN);
            sheet.body.addView(linkButton(secondary, () -> {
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

    /** A settings section heading: small, spaced capitals, sitting just above its group. */
    private void section(String title) {
        TextView label = text(content, title.toUpperCase(Locale.ENGLISH), 12, p.muted(), true);
        label.setLetterSpacing(.08f);
        label.setPadding(dp(18), content.getChildCount() <= 1 ? dp(4) : dp(22), 0, dp(8));
    }

    /** A quiet line under a group that explains it, so rows can stay one line. */
    private void footnote(String note) {
        TextView label = text(content, note, 13, p.muted(), false);
        label.setFontFeatureSettings("lnum");
        label.setPadding(dp(18), dp(8), dp(18), 0);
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
        value.setFontFeatureSettings("lnum");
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
        text(empty, title, 17, detail == null ? p.muted() : p.ink(), detail != null).setGravity(Gravity.CENTER);
        if (detail == null) return;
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
    View logo(int size) {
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

    TextView pillButton(String label, boolean primary, Runnable onClick) {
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

    /** The other choice beside or under a main button: only words, so a screen has one big button. */
    TextView linkButton(String label, Runnable onClick) {
        TextView link = text(null, label, 16, p.muted(), true);
        link.setGravity(Gravity.CENTER);
        link.setPadding(dp(16), 0, dp(16), 0);
        link.setMinHeight(dp(48));
        link.setSingleLine();
        link.setEllipsize(TextUtils.TruncateAt.END);
        clickable(link, onClick, 24);
        return link;
    }

    /** A round glass button for toolbars, like the controls floating over iOS content. */
    View glassButton(int icon, String description, Runnable onClick) {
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

    void clickable(View view, Runnable onClick, int radius) {
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, rounded(Color.WHITE, 0, radius)));
        view.setFocusable(true);
        view.setClickable(true);
        view.setOnClickListener(v -> onClick.run());
    }

    LinearLayout column() {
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

    GradientDrawable rounded(int fill, int stroke, int radius) {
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

    TextView text(LinearLayout parent, String value, int sp, int color, boolean bold) {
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

    void gap(LinearLayout parent, int size) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(size)));
    }

    int dp(int value) {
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
    private final Handler noticeTimer = new Handler(Looper.getMainLooper());
    private final Runnable hideNotice = () -> hideNotice(noticeFrame);

    /**
     * Shows a notice at the top of the screen, sized by its level, unless Settings limits
     * notices to the important ones. It gets a window of its own so it shows above an open sheet.
     * A new notice replaces the one showing, except that a quieter one waits for a more
     * important one that has only just appeared.
     */
    private void notice(Notices.Level level, String title, String detail, boolean problem, String action, Runnable onAction, boolean asked) {
        notice(level, title, detail, problem, action, onAction, asked, null);
    }

    private void notice(Notices.Level level, String title, String detail, boolean problem, String action,
                        Runnable onAction, boolean asked, Runnable onTap) {
        if (!Notice.shows(this, level, action != null, asked) || isFinishing() || isDestroyed()) return;
        if (noticeFrame != null && noticeLevel != null && level.compareTo(noticeLevel) < 0) {
            long shown = SystemClock.uptimeMillis() - noticeSince;
            if (shown < 1_500) {
                // One notice waits at a time; one with Undo is never pushed out by one without.
                if (noticeNext != null && noticeNextActs && action == null) return;
                if (noticeNext != null) noticeTimer.removeCallbacks(noticeNext);
                noticeNextActs = action != null;
                noticeNext = () -> { noticeNext = null; notice(level, title, detail, problem, action, onAction, asked, onTap); };
                noticeTimer.postDelayed(noticeNext, 1_500 - shown);
                return;
            }
        }
        if (!getWindow().getDecorView().isAttachedToWindow()) return;
        removeNoticeNow();
        View[] frame = new View[1];
        LinearLayout card = Notice.card(this, level, title, detail, problem, action, onAction, onTap, () -> hideNotice(frame[0]));
        frame[0] = Notice.frame(this, level, card);
        WindowManager.LayoutParams params = Notice.window(level, WindowManager.LayoutParams.TYPE_APPLICATION, prefs.getBoolean("secure", true));
        // Let the activity supply its application token. The decor view token is for subwindows.
        try {
            getWindowManager().addView(frame[0], params);
        } catch (RuntimeException refused) {
            return;
        }
        noticeFrame = frame[0];
        noticeLevel = level;
        noticeSince = SystemClock.uptimeMillis();
        long stay = Notices.stayMs(level, action != null);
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
