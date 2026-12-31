package ke.kigo.rill;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.function.LongConsumer;

/**
 * What a new user sees before the app: what Rill is, then the access it can't work without, one
 * thing at a time. The step comes from what the phone has actually granted, so it survives being
 * closed halfway, and anything already allowed is never asked about.
 */
final class Onboarding {
    static final int SMS_REQUEST = 96;
    static final int ALERT_REQUEST = 97;

    private static final String DONE = "onboarded", WELCOMED = "onboardingWelcomed";
    /** Android let the user answer and they said no. After a second no it stops showing the question. */
    private static final String DECLINED = "smsDeclined";
    /** Android refused for the user, without asking them. Lifted by them in App info. */
    private static final String BLOCKED = "smsBlocked";
    /** The essentials end at READY. Set once they choose to go on to the features, which can all be skipped. */
    private static final String FEATURES = "onboardingFeatures";
    /** They passed over saving. It stays under the bell on Home until there's a saving rule. */
    static final String SAVING_SKIPPED = "savingSkipped";
    /** The same for the budget, until there is one. */
    static final String BUDGET_SKIPPED = "budgetSkipped";
    /** They set up their batch or skipped it, so the budget is next. */
    private static final String BATCHED = "onboardingBatched";
    /** They chose to go on to the budget from the screen that introduces it. */
    private static final String BUDGETING = "onboardingBudgeting";
    /** Everything is set up or skipped; only the welcome is left. */
    private static final String FINISHED = "onboardingFinished";
    /** How long READY waits for the first inbox read before offering to go on without it. */
    private static final long PATIENCE_MS = 12_000;
    static final int[] OCEAN = {0xff071a4e, 0xff1a4cb4, 0xff4a8ade, 0xff9c84d8};
    static final int[] EMBER = {0xff1a0303, 0xff6e0d0d, 0xffcf4f1a, 0xfff7a71f};
    static final int[] DUSK = {0xff12082e, 0xff43278f, 0xff8a5fd0, 0xffe58fb0};
    static final int[] LAGOON = {0xff03211f, 0xff0c5d5a, 0xff2f9c8c, 0xffb9d58a};

    /** What the amount and the shop are drawn in, from the message to the entry. */
    private static final int AMOUNT = 0xff9fe8ff, SHOP = 0xffffa9cb;

    private enum Step { WELCOME, SMS, RESTRICTED, SMS_SETTINGS, POPUP, ALERTS, READY, SAVING, LIMIT, BUDGET_INTRO, BUDGET, HELLO }

    private final MainActivity host;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** The step the phone's permissions put them on, and the one on screen: earlier, if they went back. */
    private Step live, shown;
    /** Set when a single step is open by itself, outside setup. */
    private Step only;
    private int shownPage = -1;
    /** They picked a percentage and went on to its limit. */
    private boolean limiting;
    /** An earlier step they went back to, or null when they're on the live one. */
    private Step looking;
    /** Which way the next page comes in: 1 from the right, -1 from the left. */
    private int direction = 1;
    /** Asked and turned down on this visit, so the SMS step says why it's needed. */
    private boolean declined;
    /** Android has stopped asking about SMS; only its settings page can turn it on. */
    private boolean silenced;
    /** Sent to App info to lift the block, so ask again as soon as they're back. */
    private boolean unblocking;
    /** Asked again and still refused. Android doesn't always repeat its own message, so say so. */
    private boolean stillBlocked;
    private boolean impatient;
    private AppOpsManager.OnOpChangedListener popupWatch;

    private Onboarding(MainActivity host, SharedPreferences prefs) {
        this.host = host;
        this.prefs = prefs;
    }

    /** The onboarding for a new user, or null for anyone who already uses Rill or has finished it. */
    static Onboarding needed(MainActivity host, SharedPreferences prefs, Ledger ledger, boolean capturing) {
        // Decided once. Later, SMS being on may only mean they're partway through.
        if (!prefs.contains(DONE)) prefs.edit().putBoolean(DONE, capturing || !ledger.entries().isEmpty()).apply();
        return prefs.getBoolean(DONE, false) ? null : new Onboarding(host, prefs);
    }

    // ---------------------------------------------------------------- where they are

    /** Just the saving step, opened again from Notifications. */
    static Onboarding saving(MainActivity host, SharedPreferences prefs) { return only(host, prefs, Step.SAVING); }

    /** The same for the budget step. */
    static Onboarding budget(MainActivity host, SharedPreferences prefs) { return only(host, prefs, Step.BUDGET); }

    private static Onboarding only(MainActivity host, SharedPreferences prefs, Step step) {
        Onboarding again = new Onboarding(host, prefs);
        again.only = step;
        return again;
    }

    /** A savings plan or budget they're partway through survives a turn of the phone. */
    void save(Bundle state) {
        if (shown == Step.SAVING || shown == Step.LIMIT) {
            state.putInt("savingShare", share);
            state.putInt("savingMost", most);
            state.putBoolean("savingLimit", shown == Step.LIMIT);
            state.putBoolean("savingOnly", only == Step.SAVING);
        }
        if (budgeting == null || shown != Step.BUDGET) return;
        state.putBoolean("budgetOnly", only == Step.BUDGET);
        budgeting.save(state);
    }

    static Onboarding restored(MainActivity host, SharedPreferences prefs, Onboarding needed, Bundle state) {
        if (state.containsKey("savingShare")) {
            Onboarding again = state.getBoolean("savingOnly") ? saving(host, prefs) : needed;
            if (again == null) return null;
            again.share = state.getInt("savingShare");
            again.most = state.getInt("savingMost");
            again.limiting = state.getBoolean("savingLimit");
            return again;
        }
        if (!state.containsKey("budgetPage")) return needed;
        Onboarding again = state.getBoolean("budgetOnly") ? budget(host, prefs) : needed;
        if (again == null) return null;
        again.budgeting = new BudgetSetup(host, again);
        again.budgeting.restore(state);
        return again;
    }

    private Step step() {
        if (only != null) return only == Step.BUDGET ? only : saving();
        if (prefs.getBoolean(FINISHED, false)) return Step.HELLO;
        if (!prefs.getBoolean(WELCOMED, false)) return Step.WELCOME;
        if (!Capture.liveOn(host)) {
            if (prefs.getBoolean(BLOCKED, false)) return Step.RESTRICTED;
            return silenced ? Step.SMS_SETTINGS : Step.SMS;
        }
        if (popupsPossible() && !Settings.canDrawOverlays(host)) return Step.POPUP;
        if (host.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("askedAlerts", false)) return Step.ALERTS;
        if (!prefs.getBoolean(FEATURES, false)) return Step.READY;
        if (!prefs.getBoolean(BATCHED, false)) return saving();
        return prefs.getBoolean(BUDGETING, false) ? Step.BUDGET : Step.BUDGET_INTRO;
    }

    private Step saving() { return limiting ? Step.LIMIT : Step.SAVING; }

    /** Android Go phones never let an app draw over others, so asking would trap them here. */
    private boolean popupsPossible() {
        return !host.getSystemService(ActivityManager.class).isLowRamDevice();
    }

    /** Back in front of the user, perhaps from a settings page. */
    void resumed() {
        stopWatching();
        // Android doesn't say whether its block is lifted, so ask: they either get the question or
        // the refusal again, and stay on this step.
        boolean ask = unblocking && !Capture.liveOn(host);
        unblocking = false;
        refresh();
        if (ask) askSms();
    }

    /** Moves on if something was granted; otherwise leaves the screen alone. */
    void refresh() {
        if (step() != live || (shown == Step.READY && Capture.caughtUp(host))) show();
    }

    /** The steps so far, ending with the live one. */
    private List<Step> path() {
        if (live == Step.HELLO) return List.of(live);
        if (only == Step.BUDGET) return List.of(only);
        if (only != null) return limiting ? List.of(Step.SAVING, Step.LIMIT) : List.of(Step.SAVING);
        List<Step> path = new ArrayList<>(List.of(Step.WELCOME, Step.SMS, Step.POPUP, Step.ALERTS,
                Step.READY, Step.SAVING, Step.LIMIT, Step.BUDGET_INTRO, Step.BUDGET));
        if (!limiting) path.remove(Step.LIMIT);
        if (!popupsPossible()) path.remove(Step.POPUP);
        if (live == Step.RESTRICTED || live == Step.SMS_SETTINGS) path.set(1, live);
        return path.subList(0, path.indexOf(live) + 1);
    }

    private boolean canGo(int by) {
        if (shown == Step.BUDGET && budgeting != null && by < 0 && budgeting.canGoBack()) return true;
        List<Step> path = path();
        int to = path.indexOf(shown) + by;
        return to >= 0 && to < path.size();
    }

    private void go(int by) {
        if (!canGo(by)) return;
        if (shown == Step.BUDGET && budgeting != null && by < 0 && budgeting.canGoBack()) {
            budgeting.back();
            direction = by;
            show();
            return;
        }
        List<Step> path = path();
        int to = path.indexOf(shown) + by;
        looking = to == path.size() - 1 ? null : path.get(to);
        direction = by;
        show();
    }

    /** The back button or gesture: the previous step, or false on the first, to leave the app. */
    boolean back() {
        if (!canGo(-1)) {
            if (only != null) finish();
            return only != null;
        }
        go(-1);
        return true;
    }

    void smsAnswered() {
        if (Capture.liveOn(host)) {
            declined = silenced = false;
            prefs.edit().remove(BLOCKED).remove(DECLINED).apply();
            Capture.catchUp(host);
            Capture.start(host);
        } else if (host.shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
            declined = true;
            prefs.edit().putBoolean(DECLINED, true).remove(BLOCKED).apply();
        } else if (prefs.getBoolean(DECLINED, false)) {
            // No question after an earlier no: Android has stopped asking.
            silenced = true;
            prefs.edit().remove(BLOCKED).apply();
        } else if (blockable()) {
            stillBlocked = prefs.getBoolean(BLOCKED, false);
            prefs.edit().putBoolean(BLOCKED, true).apply();
        } else {
            declined = true;
        }
        show();
    }

    /**
     * From Android 15, an app installed from a file is refused SMS until the user picks "Allow
     * restricted settings" in App info. That menu item only appears once Android has refused.
     */
    private boolean blockable() {
        if (Build.VERSION.SDK_INT < 35) return false;
        try {
            return host.getPackageManager().getInstallSourceInfo(host.getPackageName()).getPackageSource()
                    != PackageInstaller.PACKAGE_SOURCE_STORE;
        } catch (PackageManager.NameNotFoundException impossible) {
            return true;
        }
    }

    private void askSms() {
        prefs.edit().putBoolean("askedCapture", true).apply();
        host.requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS}, SMS_REQUEST);
    }

    private void askAlerts() {
        prefs.edit().putBoolean("askedAlerts", true).apply();
        host.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ALERT_REQUEST);
    }

    /** Opens Android's list, and brings Rill back by itself once its switch is on. */
    private void askPopup() {
        stopWatching();
        AppOpsManager ops = host.getSystemService(AppOpsManager.class);
        popupWatch = (op, name) -> main.post(() -> {
            if (popupWatch == null || !Settings.canDrawOverlays(host)) return;
            stopWatching();
            host.startActivity(new Intent(host, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        });
        ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, host.getPackageName(), popupWatch);
        host.launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", host.getPackageName(), null)));
    }

    private void stopWatching() {
        if (popupWatch != null) host.getSystemService(AppOpsManager.class).stopWatchingMode(popupWatch);
        popupWatch = null;
    }

    void destroyed() {
        stopWatching();
        main.removeCallbacksAndMessages(null);
    }

    // ---------------------------------------------------------------- screens

    void show() {
        Step now = step();
        if (now != live) looking = null;
        live = now;
        Step step = looking != null ? looking : live;
        int question = step == Step.BUDGET && budgeting != null ? budgeting.page() : -1;
        boolean moved = step != shown || question != shownPage, first = shown == null;
        shown = step;
        shownPage = question;
        Palette p = host.p;
        LinearLayout body = host.column(), actions = host.column();
        FrameLayout dock = new FrameLayout(host);
        // The page runs behind the buttons to the foot of the screen, and ends clear of them.
        FrameLayout page = new FrameLayout(host) {
            @Override protected void onMeasure(int width, int height) {
                measureChildWithMargins(dock, width, 0, height, 0);
                int foot = dock.getMeasuredHeight() + ((MarginLayoutParams) dock.getLayoutParams()).bottomMargin + host.dp(12);
                if (body.getPaddingBottom() != foot) body.setPadding(host.dp(24), host.dp(12), host.dp(24), foot);
                super.onMeasure(width, height);
            }
        };
        FrameLayout root = new Pager(page);
        root.setBackgroundColor(p.bg());
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        body.setPadding(host.dp(24), host.dp(12), host.dp(24), 0);
        body.setClipToPadding(false);
        scroll.addView(body);
        page.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        // Glass like the bar on Home, but only on a page long enough to pass under it: with nothing
        // behind it, it would be one more box to look at.
        Glass pane = new Glass(host, new Glass.Backdrop() {
            @Override public View space() { return body; }
            @Override public void draw(Canvas canvas) { body.draw(canvas); }
        }, p.dark() ? 0x10ffffff : 0xe6ffffff, host.dp(40), host.dp(2), host.dp(22), host.dp(20))
                .dim(p.dark() ? 0.5f : 1f).haze(host.dp(14));
        pane.setVisibility(View.INVISIBLE);
        // Takes taps between the buttons, so they don't land on what's behind.
        pane.setClickable(true);
        pane.setFocusable(false);
        pane.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> pane.invalidate());
        body.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) ->
                pane.setVisibility(actions.getChildCount() > 0 && b - t > scroll.getHeight() ? View.VISIBLE : View.INVISIBLE));
        actions.setPadding(host.dp(12), host.dp(12), host.dp(12), host.dp(12));
        dock.addView(pane, new FrameLayout.LayoutParams(-1, -1));
        dock.addView(actions, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        under.setMargins(host.dp(12), 0, host.dp(12), host.dp(4));
        page.addView(dock, under);

        switch (step) {
            case WELCOME -> welcome(body, actions);
            case SMS -> sms(body, actions, moved);
            case RESTRICTED -> restricted(body, actions);
            case SMS_SETTINGS -> smsSettings(body, actions, moved);
            case POPUP -> popup(body, actions, moved);
            case ALERTS -> alerts(body, actions);
            case READY -> ready(body, actions);
            case SAVING -> saving(body, actions);
            case LIMIT -> limit(body, actions);
            case BUDGET_INTRO -> budgetIntro(body, actions);
            case BUDGET -> budget(body, actions);
            case HELLO -> hello(body, actions);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            under.bottomMargin = bars.bottom + host.dp(4);
            dock.setLayoutParams(under);
            return WindowInsets.CONSUMED;
        });
        host.setContentView(root);
        root.requestApplyInsets();
        if (moved) enter(body, actions, first ? 0 : direction);
        direction = 1;
    }

    /** Each part of the page comes in just after the one above it, from the side they're heading to. */
    private void enter(LinearLayout body, View actions, int from) {
        for (int i = 0; i < body.getChildCount(); i++) {
            slide(body.getChildAt(i), from, i * 30L);
        }
        slide(actions, from, body.getChildCount() * 30L);
    }

    private void slide(View view, int from, long delay) {
        view.setAlpha(0f);
        view.setTranslationX(host.dp(56) * from);
        view.setTranslationY(from == 0 ? host.dp(18) : 0);
        view.animate().alpha(1f).translationX(0).translationY(0).setStartDelay(delay).setDuration(420)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
    }

    /** Swipe right for the previous step, left to return. The page follows the finger. */
    private final class Pager extends FrameLayout {
        private final View page;
        private final int slop = ViewConfiguration.get(host).getScaledTouchSlop();
        private float downX, downY;
        private boolean dragging, leaving;
        private VelocityTracker speed;

        Pager(View page) {
            super(host);
            this.page = page;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) { return leaving || track(event); }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (leaving) return true;
            track(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_MOVE -> {
                    if (!dragging) return true;
                    float dx = event.getX() - downX;
                    page.setTranslationX(canGo(dx > 0 ? -1 : 1) ? dx : dx * 0.18f);
                }
                case MotionEvent.ACTION_UP -> release(event.getX() - downX);
                case MotionEvent.ACTION_CANCEL -> release(0);
                default -> { }
            }
            return true;
        }

        private boolean track(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                dragging = false;
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
            }
            if (speed != null) speed.addMovement(event);
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !dragging) {
                float dx = Math.abs(event.getX() - downX), dy = Math.abs(event.getY() - downY);
                dragging = dx > slop && dx > dy * 1.5f;
            }
            return dragging;
        }

        private void release(float dx) {
            if (!dragging) return;
            dragging = false;
            speed.computeCurrentVelocity(1000);
            float flung = speed.getXVelocity();
            int by = dx > 0 ? -1 : 1;
            boolean far = Math.abs(dx) > getWidth() * 0.25f
                    || (Math.abs(flung) > host.dp(500) && Math.signum(flung) == Math.signum(dx));
            if (dx == 0 || !far || !canGo(by)) {
                page.animate().translationX(0).setDuration(260).setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
                return;
            }
            leaving = true;
            page.animate().translationX(-by * getWidth() * 0.6f).alpha(0f).setDuration(130)
                    .withEndAction(() -> { if (isAttachedToWindow()) go(by); }).start();
        }

        @Override protected void onDetachedFromWindow() {
            if (speed != null) speed.recycle();
            speed = null;
            super.onDetachedFromWindow();
        }
    }

    private void welcome(LinearLayout body, LinearLayout actions) {
        LinearLayout art = art(body, OCEAN);
        ImageView mark = new ImageView(host);
        mark.setImageResource(R.drawable.ic_launcher_mono);
        art.addView(mark, new LinearLayout.LayoutParams(host.dp(104), host.dp(104)));
        host.gap(art, 6);
        payment(art, "Groceries", "Naivas", "1,240");
        payment(art, "Transport", "Matatu fare", "100");
        payment(art, "Bills", "KPLC tokens", "500");
        words(body, "Track your spending automatically",
                "Rill records your M-PESA and bank payments.");
        button(actions, "Get started", () -> {
            prefs.edit().putBoolean(WELCOMED, true).apply();
            if (live == Step.WELCOME) show();
            else go(1);
        });
    }

    private void sms(LinearLayout body, LinearLayout actions, boolean animate) {
        progress(body, 1);
        messageToEntry(art(body, LAGOON), animate);
        words(body, "Let Rill read your M-PESA messages", declined
                ? "Without them, Rill can’t record what you spend."
                // Google Play needs this to say what is read, why, and that it happens in the background.
                : "Rill reads M-PESA and bank messages to record what you spend, including when it’s closed.");
        if (looking != null) button(actions, "Continue", () -> go(1));
        else button(actions, declined ? "Try again" : "Allow SMS access", this::askSms);
    }

    private void restricted(LinearLayout body, LinearLayout actions) {
        progress(body, 1);
        LinearLayout art = art(body, EMBER);
        appInfoPicture(art);
        words(body, stillBlocked ? "SMS is still blocked" : "Allow restricted settings", stillBlocked
                ? "In App info, tap ⋮ at the top, then Allow restricted settings."
                : "Android blocked SMS access. To allow it, open App info and tap ⋮ at the top.");
        button(actions, "Open App info", () -> {
            unblocking = true;
            host.appInfo();
        });
    }

    private void smsSettings(LinearLayout body, LinearLayout actions, boolean animate) {
        progress(body, 1);
        messageToEntry(art(body, LAGOON), animate);
        words(body, "Turn on SMS access", "In App info, tap Permissions, then SMS, then Allow.");
        button(actions, "Open App info", host::appInfo);
    }

    private void popup(LinearLayout body, LinearLayout actions, boolean animate) {
        progress(body, 2);
        boolean on = Settings.canDrawOverlays(host);
        switchToPopup(art(body, DUSK), animate && !on);
        words(body, "Pop up after you pay", on ? "When you pay, Rill asks what it was for."
                : "When you pay, Rill asks what it was for. Turn it on in the next list.");
        if (looking != null) button(actions, "Continue", () -> go(1));
        else button(actions, "Turn on popups", this::askPopup);
    }

    private void alerts(LinearLayout body, LinearLayout actions) {
        progress(body, popupsPossible() ? 3 : 2);
        LinearLayout art = art(body, OCEAN);
        notifications(art);
        words(body, "Get reminders and updates",
                "When your batch is ready, how your budget went, and new versions of Rill.");
        // Coming back after a no, they can still change their mind while Android will ask.
        if (looking == null || host.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            button(actions, "Allow notifications", this::askAlerts);
        } else {
            button(actions, "Continue", () -> go(1));
        }
    }

    /** Where the essentials end: what Rill found, then Home, or on to the features. */
    private void ready(LinearLayout body, LinearLayout actions) {
        boolean caughtUp = Capture.caughtUp(host), reading = !caughtUp && !impatient;
        main.removeCallbacksAndMessages(null);
        LinearLayout art = art(body, reading ? LAGOON : OCEAN);
        if (reading) {
            TextView working = host.text(art, "Reading your\npayment messages…", 28, 0xffffffff, false);
            working.setGravity(Gravity.CENTER);
            words(body, "Nearly there", "This can take a few seconds.");
            main.postDelayed(() -> {
                impatient = true;
                if (shown == Step.READY && !Capture.caughtUp(host)) show();
            }, PATIENCE_MS);
            return;
        }
        int count = host.ledger.entries().size();
        if (count == 0) tick(art);
        else {
            figure(art, NumberFormat.getIntegerInstance(Locale.ENGLISH).format(count));
            caption(art, count == 1 ? "transaction found" : "transactions found", 16);
        }
        words(body, "You’re all set", caughtUp ? "Rill now records your payments."
                : "Your past payments will show up shortly.");
        button(actions, "Plan your savings", () -> {
            prefs.edit().putBoolean(FEATURES, true).apply();
            if (looking == null) show();
            else go(1);
        });
        second(actions, "Later", () -> {
            prefs.edit().putBoolean(SAVING_SKIPPED, true).putBoolean(BUDGET_SKIPPED, canBudget()).apply();
            finish();
        });
    }

    private void skipBatch() {
        if (!SavingPlan.load(host).active()) prefs.edit().putBoolean(SAVING_SKIPPED, true).apply();
        afterBatch();
    }

    /** On to the budget, unless this was only about the batch or there's a budget already. */
    private void afterBatch() {
        if (only != null || !canBudget()) {
            finish();
            return;
        }
        prefs.edit().putBoolean(BATCHED, true).apply();
        looking = null;
        show();
    }

    private boolean canBudget() { return !host.ledger.hasBudget(); }

    /** Setup ends by welcoming them in. */
    private void hello(LinearLayout body, LinearLayout actions) {
        body.setGravity(Gravity.CENTER);
        body.addView(host.logo(96), new LinearLayout.LayoutParams(host.dp(96), host.dp(96)));
        host.gap(body, 28);
        heading(body, "Welcome to Rill", null);
        for (int i = 0; i < body.getChildCount(); i++) {
            if (body.getChildAt(i) instanceof TextView line) line.setGravity(Gravity.CENTER);
        }
        button(actions, "Start using Rill", this::finish);
    }

    private void finish() {
        if (only == null && !prefs.getBoolean(FINISHED, false)) {
            prefs.edit().putBoolean(FINISHED, true).apply();
            show();
            return;
        }
        prefs.edit().putBoolean(DONE, true).apply();
        destroyed();
        host.onboarded();
    }

    private static final int UNLIMITED = 100_000;
    /** What they've picked so far: the percentage, and the most in shillings from one payment. */
    private int share = 10, most = 50;

    private static SavingPlan plan(int share, int cap, long start) {
        return new SavingPlan("Percentage", share, cap, SavingPlan.ETICA_MINIMUM, false, start);
    }

    private static Entry payment(long cents) {
        return new Entry("Cash", "sample", 2, "Sample", cents, 0, "expense", "Transport");
    }

    /** Pick the percentage, and see what it comes to on their own last 30 days, or on a sample payment. */
    private void saving(LinearLayout body, LinearLayout actions) {
        skip(body, this::skipBatch);
        heading(body, "Plan your savings",
                "Save or invest part of each payment. Rill counts it in a batch, and you move the money.");
        List<Entry> entries = host.ledger.entries();
        long monthAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30);
        Entry sample = payment(100_000);
        TextView next = next("Next", () -> {
            limiting = true;
            if (looking != null) go(1);
            else show();
        });
        number(body, "Percentage of each payment", "of each payment", share, true, new int[]{5, 10, 20}, next, value -> {
            share = value;
            SavingPlan plan = plan(value, UNLIMITED, monthAgo);
            long month = 0;
            for (Entry entry : entries) month += plan.contribution(entry);
            return month >= 100 ? "That’s " + shillings(month) + " from your last 30 days."
                    : "On a " + shillings(sample.cents()) + " payment, that’s " + shillings(plan(value, UNLIMITED, 1).contribution(sample)) + ".";
        });
        actions.addView(next, new LinearLayout.LayoutParams(-1, host.dp(56)));
    }

    private static String shillings(long cents) { return Money.format(cents - cents % 100); }

    private TextView next(String label, Runnable onClick) { return host.pillButton(label, true, onClick); }

    /**
     * One number to choose, the same way as a budget: − and + beside it, a few quiet suggestions,
     * and a line on what it means if {@code onPick} gives one.
     */
    private void number(LinearLayout body, String label, String per, int start, boolean percent, int[] offers,
                        TextView next, IntFunction<String> onPick) {
        boolean tall = host.getResources().getConfiguration().screenHeightDp >= 720;
        TextView meaning = host.text(null, "", 15, host.p.ink(), true);
        LongConsumer changed = cents -> {
            int value = (int) (cents / 100);
            String means = onPick.apply(value);
            meaning.setText(value > 0 ? means : "");
            if (value > 0) meaning.setVisibility(means == null ? View.GONE : View.VISIBLE);
            next.setEnabled(value > 0);
            next.setAlpha(value > 0 ? 1f : 0.45f);
        };
        MainActivity.AmountEntry entry = host.new AmountEntry(label, per, start * 100L, true, changed);
        if (percent) entry.percent();
        else {
            entry.step = entry.floor = 5_000;
            entry.max = UNLIMITED * 100L;
        }
        host.gap(body, tall ? 64 : 20);
        body.addView(entry.view, new LinearLayout.LayoutParams(-1, -2));
        host.gap(body, tall ? 28 : 12);
        meaning.setGravity(Gravity.CENTER);
        // Two lines either way, so nothing under it jumps.
        meaning.setMinLines(2);
        body.addView(meaning, new LinearLayout.LayoutParams(-1, -2));
        host.gap(body, tall ? 12 : 4);
        TextView[] picks = new TextView[offers.length];
        for (int i = 0; i < offers.length; i++) {
            int offer = offers[i];
            picks[i] = host.suggestion(percent ? offer + "%" : Money.plain(offer * 100L), () -> entry.set(offer * 100L));
        }
        host.suggestions(body, picks);
        changed.accept(start * 100L);
    }

    /** At the top right of every feature step. */
    private void skip(LinearLayout body, Runnable onSkip) {
        TextView skip = host.linkButton("Skip", onSkip);
        LinearLayout.LayoutParams corner = new LinearLayout.LayoutParams(-2, host.dp(48));
        corner.gravity = Gravity.END;
        // Its padding reaches into the margin, so the word lines up with the card's edge.
        corner.setMarginEnd(-host.dp(16));
        body.addView(skip, corner);
        host.gap(body, 4);
    }

    /** The most to batch from one payment. */
    private void limit(LinearLayout body, LinearLayout actions) {
        skip(body, this::skipBatch);
        heading(body, "Set a limit", "The most one payment can add to your batch.");
        TextView next = next("Start batching", this::start);
        number(body, "Most from one payment", "KSh from one payment", most, false, new int[]{50, 100, 500}, next, value -> {
            most = value;
            return null;
        });
        actions.addView(next, new LinearLayout.LayoutParams(-1, host.dp(56)));
    }

    private void start() {
        ZoneId zone = ZoneId.of("Africa/Nairobi");
        SavingPlan plan = plan(share, most, LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli());
        prefs.edit().putString("mode", plan.mode()).putInt("value", plan.value()).putInt("cap", plan.cap())
                .putInt("batch", plan.batch()).putLong("start", plan.start())
                .remove(SAVING_SKIPPED).apply();
        afterBatch();
    }

    /** Between the two features, so the budget isn't taken for more of the savings plan. */
    private void budgetIntro(LinearLayout body, LinearLayout actions) {
        // Only words, in the middle: a pause, not another thing to fill in.
        body.setGravity(Gravity.CENTER_VERTICAL);
        heading(body, "Now, let’s set your budget", "The most you want to spend in a month.");
        for (int i = 0; i < body.getChildCount(); i++) {
            if (body.getChildAt(i) instanceof TextView line) line.setGravity(Gravity.CENTER);
        }
        button(actions, "Set a budget", () -> {
            prefs.edit().putBoolean(BUDGETING, true).apply();
            if (looking == null) show();
            else go(1);
        });
        second(actions, "Later", this::skipBudget);
    }

    private void skipBudget() {
        prefs.edit().putBoolean(BUDGET_SKIPPED, true).apply();
        finish();
    }

    private BudgetSetup budgeting;

    private void budget(LinearLayout body, LinearLayout actions) {
        skip(body, this::skipBudget);
        if (budgeting == null) budgeting = new BudgetSetup(host, this);
        budgeting.build(body, actions);
    }

    /** They've set one. */
    void budgeted() {
        prefs.edit().remove(BUDGET_SKIPPED).apply();
        finish();
    }

    LinearLayout shortCard(LinearLayout body) {
        LinearLayout art = art(body, DUSK);
        art.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        art.setMinimumHeight(host.dp(188));
        art.setPadding(host.dp(12), host.dp(16), host.dp(12), host.dp(16));
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        return art;
    }

    // ---------------------------------------------------------------- pieces

    /** The other choice under the main button. */
    void second(LinearLayout actions, String label, Runnable onClick) {
        host.gap(actions, MainActivity.BETWEEN);
        actions.addView(host.linkButton(label, onClick), new LinearLayout.LayoutParams(-1, host.dp(56)));
    }

    TextView figure(LinearLayout art, String value) {
        TextView figure = host.text(art, value, 60, 0xffffffff, false);
        figure.setGravity(Gravity.CENTER);
        figure.setSingleLine();
        figure.setAutoSizeTextTypeUniformWithConfiguration(28, 60, 2, TypedValue.COMPLEX_UNIT_SP);
        figure.getLayoutParams().height = (int) (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 60,
                host.getResources().getDisplayMetrics()) * 1.35f);
        return figure;
    }

    TextView caption(LinearLayout art, String value, int sp) {
        TextView caption = host.text(art, value, sp, 0xd9ffffff, false);
        caption.setGravity(Gravity.CENTER_HORIZONTAL);
        return caption;
    }

    private void tick(LinearLayout art) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(host.dp(72), host.dp(72));
        at.gravity = Gravity.CENTER_HORIZONTAL;
        art.addView(icon(R.drawable.ic_check, 0xffffffff), at);
    }

    private void words(LinearLayout body, String title, String detail) {
        host.gap(body, 26);
        heading(body, title, detail);
    }

    TextView heading(LinearLayout body, String title, String detail) {
        TextView heading = host.text(body, title, 32, host.p.ink(), false);
        heading.setAccessibilityHeading(true);
        if (detail == null) return heading;
        host.gap(body, 10);
        host.text(body, detail, 16, host.p.muted(), false);
        host.gap(body, 12);
        return heading;
    }

    void button(LinearLayout actions, String label, Runnable onClick) {
        actions.addView(host.pillButton(label, true, onClick), new LinearLayout.LayoutParams(-1, host.dp(56)));
    }

    private void progress(LinearLayout body, int current) {
        int steps = popupsPossible() ? 3 : 2;
        LinearLayout row = new LinearLayout(host);
        row.setContentDescription("Step " + current + " of " + steps);
        for (int i = 1; i <= steps; i++) {
            View part = new View(host);
            part.setBackground(host.rounded(i <= current ? host.p.ink() : host.p.track(), 0, 2));
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, host.dp(4), 1);
            if (i > 1) at.setMarginStart(host.dp(6));
            row.addView(part, at);
        }
        LinearLayout.LayoutParams rowAt = new LinearLayout.LayoutParams(-1, -2);
        rowAt.bottomMargin = host.dp(18);
        body.addView(row, rowAt);
    }

    /** The picture that explains a step, filling whatever the words leave. Decoration to a screen reader. */
    private LinearLayout art(LinearLayout body, int[] colors) {
        LinearLayout art = host.column();
        art.setGravity(Gravity.CENTER);
        art.setBackground(new Grain(colors, host.dp(32)));
        art.setPadding(host.dp(20), host.dp(24), host.dp(20), host.dp(24));
        art.setMinimumHeight(host.dp(236));
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        body.addView(art, new LinearLayout.LayoutParams(-1, -2, 1));
        return art;
    }

    private ImageView icon(int drawable, int tint) {
        ImageView icon = new ImageView(host);
        icon.setImageResource(drawable);
        icon.setImageTintList(ColorStateList.valueOf(tint));
        return icon;
    }

    // ---------------------------------------------------------------- pictures

    /** A dark tile on the gradient, the same in light and dark mode. */
    private LinearLayout tile(LinearLayout art, int bottomGap) {
        LinearLayout tile = host.column();
        tile.setBackground(host.rounded(0xe6141416, 0, 20));
        tile.setPadding(host.dp(14), host.dp(12), host.dp(14), host.dp(12));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
        at.bottomMargin = host.dp(bottomGap);
        art.addView(tile, at);
        return tile;
    }

    /** An entry as the app lists it. Returns the tile, the name and the amount. */
    private View[] payment(LinearLayout art, String category, String name, String amount) {
        LinearLayout tile = tile(art, 8);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        int tint = Palette.DARK.tint(category);
        ImageView badge = icon(Icons.category(category), tint);
        badge.setPadding(host.dp(8), host.dp(8), host.dp(8), host.dp(8));
        badge.setBackground(host.rounded(tint & 0xffffff | 0x33000000, 0, 18));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(host.dp(36), host.dp(36));
        at.setMarginEnd(host.dp(12));
        tile.addView(badge, at);
        LinearLayout copy = host.column();
        TextView title = host.text(copy, name, 15, 0xffffffff, true);
        host.text(copy, category, 12, 0xffa1a1a6, false);
        tile.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cost = host.text(null, "KSh " + amount, 15, 0xffffffff, false);
        tile.addView(cost);
        return new View[]{tile, title, cost};
    }

    /** The amount and the shop run out of an M-PESA message and settle into an entry. */
    private void messageToEntry(LinearLayout art, boolean animate) {
        FrameLayout scene = new FrameLayout(host);
        art.addView(scene, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout stack = host.column();
        scene.addView(stack, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout message = tile(stack, 0);
        host.text(message, "MPESA", 13, 0xffffffff, true);
        host.gap(message, 4);
        host.text(message, "ULR4QX7Z2K Confirmed.", 14, 0xffa1a1a6, false).setSingleLine();
        host.gap(message, 4);
        LinearLayout line = new LinearLayout(host);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView amount = word(line, "Ksh1,240", AMOUNT);
        TextView joining = host.text(null, " paid to ", 14, 0xffa1a1a6, false);
        joining.setSingleLine();
        line.addView(joining);
        TextView shop = word(line, "NAIVAS", SHOP);
        message.addView(line);
        host.gap(stack, 84);
        View[] entry = payment(stack, "Groceries", "Naivas", "1,240");

        Streams streams = new Streams(host);
        streams.add(amount, (TextView) entry[2], AMOUNT);
        streams.add(shop, (TextView) entry[1], SHOP);
        scene.addView(streams, new FrameLayout.LayoutParams(-1, -1));
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) return;
        entry[0].setAlpha(0f);
        entry[0].setTranslationY(host.dp(10));
        streams.run(500, () -> entry[0].animate().alpha(1f).translationY(0).setDuration(380)
                .setInterpolator(new OvershootInterpolator(1.4f)).start());
    }

    private TextView word(LinearLayout line, String value, int color) {
        TextView word = host.text(null, value, 14, color, true);
        word.setSingleLine();
        word.setPadding(host.dp(6), host.dp(2), host.dp(6), host.dp(2));
        word.setBackground(host.rounded(color & 0xffffff | 0x2e000000, 0, 7));
        line.addView(word);
        return word;
    }

    /** Rill's switch in Android's list, and what turning it on gets them. */
    private void switchToPopup(LinearLayout art, boolean animate) {
        LinearLayout row = tile(art, 28);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(host);
        mark.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams markAt = new LinearLayout.LayoutParams(host.dp(36), host.dp(36));
        markAt.setMarginEnd(host.dp(12));
        row.addView(mark, markAt);
        row.addView(host.text(null, "Rill", 16, 0xffffffff, false), new LinearLayout.LayoutParams(0, -2, 1));
        boolean still = !animate || !ValueAnimator.areAnimatorsEnabled();
        Toggle toggle = new Toggle(host, still, 0xff2f7cf6, 0xff48484a);
        row.addView(toggle);
        View popup = checkIn(art);
        if (still) return;
        popup.setAlpha(0f);
        popup.setTranslationY(host.dp(70));
        popup.setScaleX(0.9f);
        popup.setScaleY(0.9f);
        toggle.postDelayed(() -> toggle.setChecked(true), 900);
        popup.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f).setStartDelay(1200).setDuration(520)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
    }

    /** What App info looks like, with the menu they need already open. */
    private void appInfoPicture(LinearLayout art) {
        LinearLayout tile = tile(art, 0);
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(host.text(null, "App info", 18, 0xffffffff, false), new LinearLayout.LayoutParams(0, -2, 1));
        ImageView dots = icon(R.drawable.ic_more, 0xff000000);
        dots.setRotation(90);
        dots.setPadding(host.dp(7), host.dp(7), host.dp(7), host.dp(7));
        dots.setBackground(host.rounded(0xffffffff, 0, 18));
        bar.addView(dots, new LinearLayout.LayoutParams(host.dp(36), host.dp(36)));
        tile.addView(bar);
        host.gap(tile, 8);
        TextView choice = host.text(null, "Allow restricted settings", 15, 0xff000000, true);
        choice.setBackground(host.rounded(0xffffffff, 0, 12));
        choice.setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(12));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, -2);
        at.gravity = Gravity.END;
        tile.addView(choice, at);
        host.gap(tile, 12);
        LinearLayout app = new LinearLayout(host);
        app.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(host);
        mark.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams markAt = new LinearLayout.LayoutParams(host.dp(36), host.dp(36));
        markAt.setMarginEnd(host.dp(12));
        app.addView(mark, markAt);
        app.addView(host.text(null, "Rill", 16, 0xffffffff, false));
        tile.addView(app);
    }

    private View checkIn(LinearLayout art) {
        LinearLayout tile = tile(art, 0);
        host.text(tile, "Paid · M-PESA", 12, 0xffa1a1a6, true);
        host.text(tile, "KSh 650", 22, 0xffffffff, true);
        host.text(tile, "Grace Wambui", 14, 0xffd1d1d6, false);
        host.gap(tile, 12);
        host.text(tile, "What was it for?", 13, 0xffa1a1a6, true);
        host.gap(tile, 8);
        LinearLayout chips = new LinearLayout(host);
        for (String category : new String[]{"Dining", "Transport", "Family"}) {
            TextView chip = host.text(null, category, 13, Palette.DARK.tint(category), true);
            chip.setSingleLine();
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(new GlassDrawable(0x1affffff, -1, host.dp(1)));
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, host.dp(38), 1);
            if (chips.getChildCount() > 0) at.setMarginStart(host.dp(6));
            chips.addView(chip, at);
        }
        tile.addView(chips);
        return tile;
    }

    /** The kinds of notification Rill sends, as they'd stack up on the phone. */
    private void notifications(LinearLayout art) {
        reminder(art, "Your KSh 500 batch is ready", "Move it to savings or investments.");
        reminder(art, "December: within your plan", "Kept to 6 of 7 categories.");
        reminder(art, "A new version of Rill is ready", "Tap to install.");
    }

    private void reminder(LinearLayout art, String title, String detail) {
        LinearLayout tile = tile(art, 8);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(host);
        mark.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(host.dp(32), host.dp(32));
        at.setMarginEnd(host.dp(12));
        tile.addView(mark, at);
        LinearLayout copy = host.column();
        host.text(copy, title, 15, 0xffffffff, true);
        host.text(copy, detail, 13, 0xffa1a1a6, false);
        tile.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    }
}
