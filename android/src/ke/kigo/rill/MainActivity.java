package ke.kigo.rill;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.NotificationManager;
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
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public final class MainActivity extends Activity {
    private static final String ALL = "All";
    private static final String[] ACCOUNTS = {"M-PESA", "Equity", "I&M", "SBM", "KCB", "Cash"};
    private static final String[] BANKS = {"Equity", "I&M", "SBM", "KCB"};
    private static final String[] MANUAL_ACCOUNTS = {"Cash", "Equity", "I&M", "SBM", "KCB"};
    private static final String[] MODES = {"Percentage", "Fixed amount", "Round-up"};
    private static final String[] TYPES = {"Expense", "Income", "Transfer", "Cash", "Reversal", "Investment"};
    private static final int IMPORT_REQUEST = 91;
    private static final int ALERT_REQUEST = 92;
    private static final int EXPORT_REQUEST = 93;
    private static final long MAX_INPUT_BYTES = 2_000_000;
    private static final String PAYBILL = "4096483";
    private static final long PAYBILL_MAX_CENTS = 25_000_000;
    private static final String RELEASES = "https://github.com/KigoJomo/rill/releases/latest";
    private static final String SOURCE = "https://github.com/KigoJomo/rill";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_YEAR = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(NAIROBI);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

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
    private boolean onlyReview;
    private boolean allCategories;
    private String query = "";
    private int limit = 60;
    private String bankImport;

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { render(true); }
    };

    // ---------------------------------------------------------------- lifecycle

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ledger = Ledger.open(this);
        prefs = getSharedPreferences(SavingPlan.PREFS, MODE_PRIVATE);
        p = Palette.of(this);
        if (state != null) {
            tab = state.getInt("tab");
            monthOffset = state.getInt("monthOffset");
            source = state.getString("source", ALL);
            category = state.getString("category");
            onlyReview = state.getBoolean("onlyReview");
            query = state.getString("query", "");
            bankImport = state.getString("bankImport");
        }
        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setNavigationBarContrastEnforced(false);
        applySecure(window);
        render(false);
        handleIntent(getIntent());
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", tab);
        state.putInt("monthOffset", monthOffset);
        state.putString("source", source);
        state.putString("category", category);
        state.putBoolean("onlyReview", onlyReview);
        state.putString("query", query);
        state.putString("bankImport", bankImport);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(changes, new IntentFilter(ReceiptNotifications.ACTION_CHANGED), Context.RECEIVER_NOT_EXPORTED);
    }

    @Override protected void onStop() {
        unregisterReceiver(changes);
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        PlanAlerts.refresh(this);
        render(true);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (onlyReview || category != null || !query.isEmpty() || !ALL.equals(source) || monthOffset != 0) {
            onlyReview = false; category = null; query = ""; source = ALL; monthOffset = 0;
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
        if (Intent.ACTION_SEND.equals(action)) {
            CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            intent.setAction(null);
            if (shared != null && shared.length() <= MAX_INPUT_BYTES) paste(shared.toString());
        } else if (ReviewAlerts.ACTION_REVIEW.equals(action)) {
            String reference = intent.getStringExtra(ReviewAlerts.EXTRA_REFERENCE);
            intent.setAction(null);
            Entry entry = reference == null ? null : ledger.find("M-PESA", reference);
            if (entry != null) { tab = 0; render(false); edit(entry); }
        } else if (PlanAlerts.ACTION_PLAN.equals(action)) {
            intent.setAction(null);
            tab = 1;
            render(false);
        }
    }

    private void applySecure(Window window) {
        if (prefs.getBoolean("secure", true)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    // ---------------------------------------------------------------- frame

    private void render(boolean preserveScroll) {
        int position = preserveScroll && scroll != null ? scroll.getScrollY() : 0;
        LinearLayout root = column();
        root.setBackgroundColor(p.bg());
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            var ime = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(8), dp(8), dp(4));
        TextView title = new TextView(this);
        title.setText(tab == 0 ? "Rill" : tab == 1 ? "Savings" : "Settings");
        title.setTextSize(30);
        title.setTextColor(p.ink());
        title.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (tab == 0) header.addView(iconButton(R.drawable.ic_add, "Add transactions", this::addMenu));
        root.addView(header);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        content = column();
        content.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        View divider = new View(this);
        divider.setBackgroundColor(p.border());
        root.addView(divider, new LinearLayout.LayoutParams(-1, 1));
        root.addView(bottomNav());
        setContentView(root);
        root.requestApplyInsets();

        List<Entry> entries = ledger.entries();
        SavingPlan plan = SavingPlan.load(this);
        switch (tab) {
            case 1 -> savingsView(entries, plan);
            case 2 -> settingsView();
            default -> activityView(entries, plan);
        }
        if (position > 0) scroll.post(() -> scroll.scrollTo(0, position));
    }

    private View bottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(p.surface());
        nav.setPadding(0, dp(6), 0, dp(6));
        nav.setElevation(dp(3));
        String[] labels = {"Activity", "Savings", "Settings"};
        int[] icons = {R.drawable.ic_list, R.drawable.ic_stat_rill, R.drawable.ic_settings};
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean selected = tab == i;
            LinearLayout item = column();
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, dp(4), 0, dp(4));
            item.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, new ColorDrawable(Color.WHITE)));
            FrameLayout pill = new FrameLayout(this);
            pill.setBackground(selected ? rounded(p.dark() ? 0xff2c4a3b : 0xffdcefc0, 0, 16) : null);
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setImageTintList(ColorStateList.valueOf(selected ? (p.dark() ? p.primary() : p.hero()) : p.muted()));
            FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
            pill.addView(icon, iconParams);
            item.addView(pill, new LinearLayout.LayoutParams(dp(60), dp(30)));
            TextView label = new TextView(this);
            label.setText(labels[i]);
            label.setTextSize(12);
            label.setTextColor(selected ? p.ink() : p.muted());
            if (selected) label.setTypeface(medium());
            label.setPadding(0, dp(3), 0, 0);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));
            item.setContentDescription(labels[i]);
            item.setOnClickListener(view -> {
                if (tab == index) { scroll.smoothScrollTo(0, 0); return; }
                tab = index;
                render(false);
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return nav;
    }

    // ---------------------------------------------------------------- activity tab

    private void activityView(List<Entry> entries, SavingPlan plan) {
        setupCard(plan);
        Set<String> reviewed = ledger.reviewed();
        List<Entry> review = entries.stream().filter(entry -> needsReview(entry, reviewed)).collect(Collectors.toList());
        if (onlyReview && review.isEmpty()) onlyReview = false;
        if (onlyReview) {
            reviewView(review, plan);
            return;
        }
        if (!review.isEmpty()) {
            LinearLayout banner = card(content, p.warnBg(), 0);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            TextView message = text(null, review.size() == 1 ? "1 payment needs a category"
                    : review.size() + " payments need a category", 15, p.warn(), true);
            banner.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = text(null, "Review", 15, p.warn(), true);
            banner.addView(go);
            clickable(banner, () -> { onlyReview = true; render(false); });
        }

        YearMonth month = YearMonth.now(NAIROBI).minusMonths(monthOffset);
        long from = month.atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long to = month.plusMonths(1).atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        List<Entry> inMonth = entries.stream()
                .filter(entry -> entry.time() >= from && entry.time() < to)
                .filter(entry -> ALL.equals(source) || entry.source().equals(source))
                .collect(Collectors.toList());

        long spent = 0, income = 0, fees = 0, saved = 0;
        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (Entry entry : inMonth) {
            fees += entry.feeCents();
            saved += plan.contribution(entry);
            if (entry.kind().equals("expense")) {
                spent += entry.cents();
                byCategory.merge(entry.category(), entry.cents(), Long::sum);
            } else if (entry.kind().equals("income")) {
                income += entry.cents();
            }
        }

        LinearLayout hero = card(content, p.hero(), 0);
        LinearLayout monthRow = new LinearLayout(this);
        monthRow.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(monthRow);
        monthRow.addView(iconButton(R.drawable.ic_chevron_left, "Previous month", p.heroMuted(), () -> {
            monthOffset++; category = null; limit = 60; render(false);
        }));
        TextView monthLabel = text(null, month.format(MONTH) + (ALL.equals(source) ? "" : " · " + source), 15, p.heroMuted(), true);
        monthLabel.setGravity(Gravity.CENTER);
        monthRow.addView(monthLabel, new LinearLayout.LayoutParams(0, -2, 1));
        View next = iconButton(R.drawable.ic_chevron_right, "Next month", p.heroMuted(), () -> {
            monthOffset--; category = null; limit = 60; render(false);
        });
        next.setEnabled(monthOffset > 0);
        next.setAlpha(monthOffset > 0 ? 1f : 0.3f);
        monthRow.addView(next);
        TextView spentLabel = text(hero, "Spent", 14, p.heroMuted(), false);
        spentLabel.setGravity(Gravity.CENTER);
        TextView spentValue = text(hero, Money.format(spent), 36, p.onHero(), true);
        spentValue.setGravity(Gravity.CENTER);
        gap(hero, 12);
        LinearLayout stats = new LinearLayout(this);
        hero.addView(stats);
        heroStat(stats, "In", Money.format(income));
        heroStat(stats, "Fees", Money.format(fees));
        heroStat(stats, "To Etica", Money.format(saved));

        if (spent > 0) categoryBreakdown(byCategory, spent);

        Set<String> sources = entries.stream().map(Entry::source).collect(Collectors.toCollection(LinkedHashSet::new));
        if (sources.size() > 1 || !ALL.equals(source)) {
            HorizontalScrollView strip = new HorizontalScrollView(this);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            strip.addView(chips);
            List<String> options = new ArrayList<>();
            options.add(ALL);
            for (String account : ACCOUNTS) if (sources.contains(account)) options.add(account);
            for (String option : options) {
                TextView chip = chip(option, option.equals(source));
                chip.setOnClickListener(view -> { source = option; category = null; limit = 60; render(true); });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
                params.setMarginEnd(dp(8));
                chips.addView(chip, params);
            }
            LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, -2);
            stripParams.topMargin = dp(4);
            stripParams.bottomMargin = dp(8);
            content.addView(strip, stripParams);
        }

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(4), dp(10), 0, dp(6));
        TextView headingText = text(null, category == null ? "Transactions" : category, 20, p.ink(), true);
        heading.addView(headingText, new LinearLayout.LayoutParams(0, -2, 1));
        if (category != null) {
            TextView clear = chip("Clear filter", false);
            clear.setOnClickListener(view -> { category = null; render(true); });
            heading.addView(clear);
        }
        content.addView(heading);

        if (inMonth.size() > 6 || !query.isEmpty()) content.addView(searchField(), new LinearLayout.LayoutParams(-1, -2));

        listHost = column();
        content.addView(listHost);
        renderList(inMonth, plan, reviewed, month);
    }

    private void heroStat(LinearLayout parent, String label, String value) {
        LinearLayout column = column();
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        text(column, label, 12, p.heroMuted(), false).setGravity(Gravity.CENTER);
        TextView amount = text(column, value, 15, p.onHero(), true);
        amount.setGravity(Gravity.CENTER);
        amount.setMaxLines(1);
        parent.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void categoryBreakdown(Map<String, Long> byCategory, long spent) {
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(byCategory.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        LinearLayout card = card(content, p.surface(), p.border());
        text(card, "Where it went", 17, p.ink(), true);
        gap(card, 6);
        int shown = allCategories ? sorted.size() : Math.min(4, sorted.size());
        for (Map.Entry<String, Long> item : sorted.subList(0, shown)) {
            String name = item.getKey();
            boolean selected = name.equals(category);
            LinearLayout row = column();
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            if (selected) row.setBackground(rounded(p.surfaceAlt(), 0, 10));
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(oval(p.tint(name)));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotParams.setMarginEnd(dp(10));
            line.addView(dot, dotParams);
            line.addView(text(null, name, 15, p.ink(), selected), new LinearLayout.LayoutParams(0, -2, 1));
            int percent = (int) Math.round(item.getValue() * 100.0 / spent);
            line.addView(text(null, percent + "%  ", 13, p.muted(), false));
            line.addView(text(null, Money.format(item.getValue()), 15, p.ink(), true));
            row.addView(line);
            gap(row, 6);
            row.addView(bar(item.getValue() / (float) spent, p.tint(name)), new LinearLayout.LayoutParams(-1, dp(6)));
            clickable(row, () -> { category = selected ? null : name; render(true); });
            row.setContentDescription(name + ", " + Money.format(item.getValue()) + ", " + percent + " percent. Tap to filter.");
            card.addView(row);
        }
        if (sorted.size() > 4) {
            TextView more = text(card, allCategories ? "Show less" : "Show all " + sorted.size() + " categories", 14, p.dark() ? p.primary() : p.hero(), true);
            more.setPadding(dp(8), dp(10), dp(8), dp(4));
            clickable(more, () -> { allCategories = !allCategories; render(true); });
        }
    }

    private View searchField() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(rounded(p.surface(), p.border(), 24));
        box.setPadding(dp(14), 0, dp(4), 0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_search);
        icon.setImageTintList(ColorStateList.valueOf(p.muted()));
        box.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        EditText input = new EditText(this);
        input.setHint("Search payees");
        input.setHintTextColor(p.muted());
        input.setTextColor(p.ink());
        input.setTextSize(15);
        input.setBackground(null);
        input.setSingleLine();
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setText(query);
        input.setPadding(dp(10), dp(12), dp(10), dp(12));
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
        params.bottomMargin = dp(10);
        box.setLayoutParams(params);
        return box;
    }

    private void refreshList() {
        if (listHost == null) return;
        YearMonth month = YearMonth.now(NAIROBI).minusMonths(monthOffset);
        long from = month.atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long to = month.plusMonths(1).atDay(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        List<Entry> inMonth = ledger.entries().stream()
                .filter(entry -> entry.time() >= from && entry.time() < to)
                .filter(entry -> ALL.equals(source) || entry.source().equals(source))
                .collect(Collectors.toList());
        renderList(inMonth, SavingPlan.load(this), ledger.reviewed(), month);
    }

    private void renderList(List<Entry> inMonth, SavingPlan plan, Set<String> reviewed, YearMonth month) {
        listHost.removeAllViews();
        String needle = query.toLowerCase(Locale.ROOT);
        List<Entry> visible = inMonth.stream()
                .filter(entry -> category == null || (entry.kind().equals("expense") && entry.category().equals(category)))
                .filter(entry -> needle.isEmpty() || entry.merchant().toLowerCase(Locale.ROOT).contains(needle)
                        || entry.category().toLowerCase(Locale.ROOT).contains(needle)
                        || entry.reference().toLowerCase(Locale.ROOT).contains(needle))
                .collect(Collectors.toList());
        if (visible.isEmpty()) {
            LinearLayout empty = card(listHost, p.surface(), p.border());
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(20), dp(28), dp(20), dp(28));
            boolean anything = !ledger.entries().isEmpty();
            text(empty, !needle.isEmpty() ? "No matches for “" + query + "”"
                    : anything ? "Nothing in " + month.format(MONTH) : "No transactions yet", 17, p.ink(), true).setGravity(Gravity.CENTER);
            gap(empty, 6);
            text(empty, anything ? "Try another month or account."
                    : "Pay with M-PESA as usual and Rill picks up the receipt. You can also tap + to add one.", 14, p.muted(), false)
                    .setGravity(Gravity.CENTER);
            return;
        }
        LocalDate today = LocalDate.now(NAIROBI);
        LocalDate currentDay = null;
        LinearLayout group = null;
        for (Entry entry : visible.subList(0, Math.min(visible.size(), limit))) {
            LocalDate day = Instant.ofEpochMilli(entry.time()).atZone(NAIROBI).toLocalDate();
            if (!day.equals(currentDay)) {
                currentDay = day;
                String label = day.equals(today) ? "Today" : day.equals(today.minusDays(1)) ? "Yesterday"
                        : day.getYear() == today.getYear() ? day.format(DAY) : day.format(DAY_YEAR);
                TextView dayLabel = text(listHost, label, 13, p.muted(), true);
                dayLabel.setPadding(dp(6), dp(10), 0, dp(6));
                group = card(listHost, p.surface(), p.border());
                group.setPadding(0, dp(4), 0, dp(4));
            } else {
                View divider = new View(this);
                divider.setBackgroundColor(p.border());
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 1);
                params.setMarginStart(dp(68));
                group.addView(divider, params);
            }
            group.addView(row(entry, plan, needsReview(entry, reviewed)));
        }
        if (visible.size() > limit) {
            TextView more = chip("Show " + Math.min(60, visible.size() - limit) + " more", false);
            more.setGravity(Gravity.CENTER);
            more.setOnClickListener(view -> { limit += 60; refreshList(); });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(6);
            listHost.addView(more, params);
        }
    }

    private void reviewView(List<Entry> review, SavingPlan plan) {
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(4), 0, 0, dp(8));
        heading.addView(text(null, "Needs a category", 20, p.ink(), true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView done = chip("Done", true);
        done.setOnClickListener(view -> { onlyReview = false; render(false); });
        heading.addView(done);
        content.addView(heading);
        if (review.isEmpty()) {
            LinearLayout empty = card(content, p.surface(), p.border());
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(20), dp(28), dp(20), dp(28));
            text(empty, "You’re all caught up", 17, p.ink(), true);
            return;
        }
        text(content, "Tap a payment and pick what it was for.", 14, p.muted(), false).setPadding(dp(4), 0, 0, dp(8));
        LinearLayout group = card(content, p.surface(), p.border());
        group.setPadding(0, dp(4), 0, dp(4));
        for (int i = 0; i < review.size(); i++) {
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(p.border());
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 1);
                params.setMarginStart(dp(68));
                group.addView(divider, params);
            }
            group.addView(row(review.get(i), plan, true));
        }
    }

    private View row(Entry entry, SavingPlan plan, boolean review) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView avatar = new TextView(this);
        String kind = entry.kind();
        int tint = kind.equals("expense") ? p.tint(entry.category()) : kind.equals("income") || kind.equals("reversal") ? p.positive() : p.muted();
        avatar.setText(glyph(entry));
        avatar.setTextColor(tint);
        avatar.setTextSize(16);
        avatar.setTypeface(medium());
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(oval((tint & 0x00ffffff) | (p.dark() ? 0x33000000 : 0x1f000000)));
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(40), dp(40));
        avatarParams.setMarginEnd(dp(14));
        row.addView(avatar, avatarParams);

        LinearLayout middle = column();
        TextView merchant = text(middle, entry.merchant(), 16, p.ink(), true);
        merchant.setSingleLine();
        merchant.setEllipsize(TextUtils.TruncateAt.END);
        String label = kind.equals("expense") ? entry.category() : typeName(kind);
        TextView sub = text(middle, label + " · " + entry.source() + " · " + TIME.format(Instant.ofEpochMilli(entry.time())), 13, p.muted(), false);
        sub.setSingleLine();
        sub.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout right = column();
        right.setGravity(Gravity.END);
        boolean inflow = kind.equals("income") || kind.equals("reversal");
        TextView amount = text(right, (inflow ? "+" : "") + Money.format(entry.cents()), 15,
                inflow ? p.positive() : kind.equals("transfer") ? p.muted() : p.ink(), true);
        amount.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        amount.setMaxLines(1);
        long contribution = plan.contribution(entry);
        if (review) {
            TextView badge = text(right, "Review", 12, p.warn(), true);
            badge.setBackground(rounded(p.warnBg(), 0, 8));
            badge.setPadding(dp(7), dp(1), dp(7), dp(1));
            LinearLayout.LayoutParams badgeParams = (LinearLayout.LayoutParams) badge.getLayoutParams();
            badgeParams.width = -2;
            badgeParams.topMargin = dp(3);
        } else if (contribution > 0) {
            text(right, "+" + Money.plain(contribution) + " saved", 12, p.positive(), false)
                    .setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        }
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(-2, -2);
        rightParams.setMarginStart(dp(8));
        row.addView(right, rightParams);
        row.setContentDescription(entry.merchant() + ", " + Money.format(entry.cents()) + ", " + label
                + (review ? ", needs review" : ""));
        clickable(row, () -> edit(entry));
        return row;
    }

    private static String glyph(Entry entry) {
        return switch (entry.kind()) {
            case "income" -> "↓";
            case "transfer" -> "⇄";
            case "cash" -> "¤";
            case "reversal" -> "↺";
            case "investment" -> "↗";
            default -> entry.category().equals("Uncategorized") ? "?" : entry.category().substring(0, 1);
        };
    }

    private static String typeName(String kind) {
        int index = Arrays.asList(Categories.KINDS).indexOf(kind);
        return index < 0 ? kind : TYPES[index];
    }

    private static boolean needsReview(Entry entry, Set<String> reviewed) {
        return !reviewed.contains(entry.source() + ":" + entry.reference()) && ReviewAlerts.needsPrompt(entry);
    }

    private boolean captureOn() {
        return getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(this, ReceiptNotifications.class));
    }

    private boolean alertsOn() {
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                && getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private void setupCard(SavingPlan plan) {
        boolean capture = captureOn();
        boolean alerts = alertsOn();
        if (capture && alerts && (plan.active() || prefs.getBoolean("skipPlanSetup", false))) return;
        LinearLayout card = card(content, p.surface(), p.border());
        text(card, "Set up Rill", 18, p.ink(), true);
        text(card, "Three steps and your M-PESA payments log themselves.", 14, p.muted(), false);
        gap(card, 8);
        step(card, 1, capture, "Read M-PESA receipts",
                "Rill reads M-PESA SMS notifications. Nothing leaves your phone.", "Allow", this::captureSettings);
        step(card, 2, alerts, "Ask me after each payment",
                "A quick prompt lets you tag a payment in one tap.", "Allow", this::askAlerts);
        step(card, 3, plan.active(), "Choose a saving rule",
                "For example, put 10% of each payment toward Etica.", "Set up", () -> editPlan(plan));
        if (capture && alerts && !plan.active()) {
            TextView skip = text(card, "Not now", 14, p.muted(), true);
            skip.setPadding(dp(8), dp(10), dp(8), dp(2));
            clickable(skip, () -> { prefs.edit().putBoolean("skipPlanSetup", true).apply(); render(true); });
        }
    }

    private void step(LinearLayout parent, int number, boolean done, String title, String detail, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        TextView badge = new TextView(this);
        badge.setText(done ? "✓" : Integer.toString(number));
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(14);
        badge.setTypeface(medium());
        badge.setTextColor(done ? p.onPrimary() : p.ink());
        badge.setBackground(done ? oval(p.primary()) : rounded(p.surface(), p.border(), 14));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(28), dp(28));
        badgeParams.setMarginEnd(dp(12));
        row.addView(badge, badgeParams);
        LinearLayout copy = column();
        text(copy, title, 15, done ? p.muted() : p.ink(), true);
        if (!done) text(copy, detail, 13, p.muted(), false);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (!done) {
            TextView button = pillButton(action, true, onClick);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(40));
            params.setMarginStart(dp(8));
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

        LinearLayout hero = card(content, p.hero(), 0);
        text(hero, "Etica KES Money Market Fund", 14, p.heroMuted(), true);
        if (!plan.active()) {
            gap(hero, 6);
            text(hero, "Save a little every time you pay", 24, p.onHero(), true);
            gap(hero, 6);
            text(hero, "Pick a rule, such as 10% of each payment or rounding up to the next KSh 50. Rill adds it up and tells you when it’s time to invest.", 15, p.onHero(), false);
            gap(hero, 14);
            hero.addView(pillButton("Choose a saving rule", false, () -> editPlan(plan)), new LinearLayout.LayoutParams(-1, dp(48)));
        } else {
            gap(hero, 4);
            text(hero, Money.format(pending), 36, p.onHero(), true);
            text(hero, "ready to invest", 14, p.heroMuted(), false);
            gap(hero, 14);
            hero.addView(bar(Math.min(1f, pending / (float) target), p.heroMuted(), 0x33ffffff), new LinearLayout.LayoutParams(-1, dp(8)));
            gap(hero, 8);
            text(hero, pending >= target ? "Batch target of " + Money.format(target) + " reached"
                    : Money.format(target - pending) + " to go until your " + Money.format(target) + " batch", 14, p.onHero(), false);
            if (pending >= minimum) {
                long amount = Math.min(PAYBILL_MAX_CENTS, pending - pending % 100L);
                gap(hero, 14);
                hero.addView(pillButton((pending >= target ? "Invest " : "Invest early · ") + Money.format(amount), false,
                        () -> invest(amount)), new LinearLayout.LayoutParams(-1, dp(48)));
            }
        }

        if (plan.active()) {
            Set<String> applied = funding.stream().map(Ledger.Funding::reference).collect(Collectors.toSet());
            for (Entry receipt : entries) {
                if (receipt.time() < plan.start() || !isEticaReceipt(receipt) || applied.contains(receipt.reference())) continue;
                LinearLayout card = card(content, p.warnBg(), 0);
                text(card, "Etica payment found", 16, p.warn(), true);
                text(card, Money.format(receipt.cents()) + " on " + SHORT.format(Instant.ofEpochMilli(receipt.time()))
                        + " · " + receipt.reference(), 14, p.warn(), false);
                gap(card, 8);
                card.addView(pillButton("Count it toward my plan", true, () -> applyCapturedPayment(receipt)), new LinearLayout.LayoutParams(-1, dp(44)));
            }
        }

        long confirmed = 0, settling = 0;
        for (Ledger.Funding deposit : funding) {
            if (deposit.confirmed()) confirmed += deposit.cents(); else settling += deposit.cents();
        }
        if (!funding.isEmpty()) {
            LinearLayout stats = card(content, p.surface(), p.border());
            stats.setOrientation(LinearLayout.HORIZONTAL);
            stat(stats, "Invested", Money.format(confirmed));
            stat(stats, "Settling", Money.format(settling));
            stat(stats, "Deposits", Integer.toString(funding.size()));
        }

        if (plan.active()) {
            LinearLayout rule = card(content, p.surface(), p.border());
            sectionHeader(rule, "Saving rule", "Edit", () -> editPlan(plan));
            text(rule, describe(plan), 15, p.ink(), false);
            text(rule, "Cap " + Money.format(plan.cap() * 100L) + " per payment · batch " + Money.format(target), 14, p.muted(), false);
            text(rule, (plan.ziidi() ? "M-PESA payments skipped (covered by Ziidi or JiPay) · " : "")
                    + "Counting since " + SHORT.format(Instant.ofEpochMilli(plan.start())), 14, p.muted(), false);
        }

        LinearLayout account = card(content, p.surface(), p.border());
        String member = prefs.getString("member", "");
        sectionHeader(account, "Your Etica account", member.isEmpty() ? "Add" : "Edit", this::editMember);
        keyValue(account, "PayBill", PAYBILL);
        keyValue(account, "Account number", member.isEmpty() ? "Add your member number" : member);
        text(account, "Your member number is on your Etica statement or app, including its suffix.", 13, p.muted(), false);

        LinearLayout deposits = card(content, p.surface(), p.border());
        sectionHeader(deposits, "Deposits", "Record", () -> recordFunding(pending));
        if (funding.isEmpty()) {
            text(deposits, "Deposits you make appear here. If M-PESA’s receipt is captured, Rill finds it for you.", 14, p.muted(), false);
        }
        for (Ledger.Funding deposit : funding) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout left = column();
            text(left, Money.format(deposit.cents()), 15, p.ink(), true);
            text(left, SHORT.format(Instant.ofEpochMilli(deposit.time())) + (deposit.reference() == null ? "" : " · " + deposit.reference()), 13, p.muted(), false);
            row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            TextView status = text(null, deposit.confirmed() ? "Confirmed" : "Settling", 12,
                    deposit.confirmed() ? p.positive() : p.warn(), true);
            status.setBackground(rounded(deposit.confirmed() ? (p.positive() & 0x00ffffff) | 0x22000000 : p.warnBg(), 0, 8));
            status.setPadding(dp(8), dp(2), dp(8), dp(2));
            row.addView(status);
            clickable(row, () -> showDeposit(deposit));
            deposits.addView(row);
        }
    }

    private void stat(LinearLayout parent, String label, String value) {
        LinearLayout column = column();
        text(column, label, 13, p.muted(), false);
        TextView amount = text(column, value, 16, p.ink(), true);
        amount.setMaxLines(1);
        parent.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private static String describe(SavingPlan plan) {
        return switch (plan.mode()) {
            case "Fixed amount" -> Money.format(plan.value() * 100L) + " from every payment";
            case "Round-up" -> "Round each payment up to the next " + Money.format(plan.value() * 100L);
            default -> plan.value() + "% of every payment";
        };
    }

    // ---------------------------------------------------------------- settings tab

    private void settingsView() {
        boolean capture = captureOn();
        boolean alerts = alertsOn();

        LinearLayout permissions = card(content, p.surface(), p.border());
        text(permissions, "Permissions", 17, p.ink(), true);
        settingRow(permissions, "M-PESA receipt capture", capture ? "On" : "Off · Rill can’t see new payments",
                capture, capture ? "Manage" : "Allow", this::captureSettings);
        settingRow(permissions, "Payment check-ins", alerts ? "On" : "Off · You won’t be asked to tag payments",
                alerts, alerts ? "Manage" : "Allow", this::askAlerts);
        if (!capture) {
            gap(permissions, 4);
            text(permissions, "Seeing “Restricted setting”? Android blocks this for apps installed from a file. Open App info, tap ⋮ › Allow restricted settings, then try again.", 13, p.muted(), false);
            TextView info = text(permissions, "Open App info", 14, p.dark() ? p.primary() : p.hero(), true);
            info.setPadding(0, dp(10), 0, dp(4));
            clickable(info, this::appInfo);
        }

        LinearLayout privacy = card(content, p.surface(), p.border());
        text(privacy, "Privacy", 17, p.ink(), true);
        Switch secure = new Switch(this);
        secure.setText("Hide Rill in recent apps and block screenshots");
        secure.setTextColor(p.ink());
        secure.setTextSize(15);
        secure.setChecked(prefs.getBoolean("secure", true));
        secure.setMinHeight(dp(48));
        secure.setOnCheckedChangeListener((view, checked) -> {
            prefs.edit().putBoolean("secure", checked).apply();
            applySecure(getWindow());
        });
        privacy.addView(secure);
        text(privacy, "Rill has no internet access. Your ledger stays on this phone, and uninstalling Rill deletes it. Export a copy below before you switch phones.", 13, p.muted(), false);

        LinearLayout data = card(content, p.surface(), p.border());
        text(data, "Your data", 17, p.ink(), true);
        linkRow(data, "Add a transaction", "Cash or anything Rill didn’t catch", () -> addManual(null));
        linkRow(data, "Paste M-PESA messages", "Import older receipts from your SMS inbox", () -> paste(""));
        linkRow(data, "Import a bank statement", "Equity, I&M, SBM or KCB, as CSV", this::chooseBank);
        linkRow(data, "Export transactions", "Save everything as a CSV file", this::exportCsv);
        int rules = ledger.rules().size();
        linkRow(data, "Remembered categories", rules == 0 ? "None yet" : rules + (rules == 1 ? " payee" : " payees"), this::manageRules);

        LinearLayout about = card(content, p.surface(), p.border());
        text(about, "About", 17, p.ink(), true);
        linkRow(about, "Rill " + version(), "Check GitHub for a newer version", () -> openUrl(RELEASES));
        linkRow(about, "Source code", "github.com/KigoJomo/rill", () -> openUrl(SOURCE));
    }

    private void settingRow(LinearLayout parent, String title, String detail, boolean on, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        View dot = new View(this);
        dot.setBackground(oval(on ? p.positive() : p.warn()));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotParams.setMarginEnd(dp(12));
        row.addView(dot, dotParams);
        LinearLayout copy = column();
        text(copy, title, 15, p.ink(), true);
        text(copy, detail, 13, p.muted(), false);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(40));
        params.setMarginStart(dp(8));
        row.addView(pillButton(action, !on, onClick), params);
        parent.addView(row);
    }

    private void linkRow(LinearLayout parent, String title, String detail, Runnable onClick) {
        LinearLayout row = column();
        row.setPadding(dp(4), dp(12), dp(4), dp(12));
        text(row, title, 15, p.ink(), true);
        text(row, detail, 13, p.muted(), false);
        clickable(row, onClick);
        parent.addView(row);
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
        if (rules.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Remembered categories")
                    .setMessage("When you tag a payment, tick “Always use this category” and Rill will categorize that payee automatically next time.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        String[] items = rules.stream().map(rule -> rule.merchantKey() + " → " + rule.category()).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Tap a payee to forget it")
                .setItems(items, (dialog, index) -> new AlertDialog.Builder(this)
                        .setTitle("Forget " + rules.get(index).merchantKey() + "?")
                        .setMessage("Existing transactions keep their category. New ones from this payee will be categorized automatically again, or asked about.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Forget", (confirm, which) -> { ledger.removeRule(rules.get(index).merchantKey()); render(true); })
                        .show())
                .setNegativeButton("Close", null).show();
    }

    // ---------------------------------------------------------------- transaction sheet

    private void edit(Entry entry) {
        boolean ambiguous = ReceiptParser.isAmbiguousTransfer(entry);
        Sheet sheet = new Sheet(entry.merchant());
        boolean inflow = entry.kind().equals("income") || entry.kind().equals("reversal");
        text(sheet.body, (inflow ? "+" : "") + Money.format(entry.cents()), 30, p.ink(), true);
        text(sheet.body, FULL.format(Instant.ofEpochMilli(entry.time())), 14, p.muted(), false);
        text(sheet.body, entry.source() + " · " + entry.reference()
                + (entry.feeCents() > 0 ? " · fee " + Money.format(entry.feeCents()) : ""), 14, p.muted(), false);
        gap(sheet.body, 14);

        String[] kind = {ambiguous ? "expense" : entry.kind()};
        String[] picked = {entry.category().equals("Uncategorized") ? null : entry.category()};
        SavingPlan plan = SavingPlan.load(this);
        TextView preview = new TextView(this);
        LinearLayout categorySection = column();
        CheckBox remember = new CheckBox(this);

        Runnable update = () -> {
            boolean expense = kind[0].equals("expense");
            categorySection.setVisibility(expense ? View.VISIBLE : View.GONE);
            remember.setVisibility(expense && picked[0] != null ? View.VISIBLE : View.GONE);
            remember.setText("Always use " + (picked[0] == null ? "this category" : picked[0]) + " for " + entry.merchant());
            long saving = expense && picked[0] != null ? plan.contribution(new Entry(entry.source(), entry.reference(), entry.time(),
                    entry.merchant(), entry.cents(), entry.feeCents(), "expense", picked[0])) : 0;
            preview.setText(saving > 0 ? "+" + Money.format(saving) + " toward Etica" : "");
            preview.setVisibility(saving > 0 ? View.VISIBLE : View.GONE);
        };

        if (ambiguous) {
            text(sheet.body, "You sent money to a person or till. What was it for?", 16, p.ink(), true);
            gap(sheet.body, 10);
        } else {
            label(sheet.body, "Type");
            String current = typeName(entry.kind());
            sheet.body.addView(chips(TYPES, current, choice -> {
                kind[0] = Categories.KINDS[Arrays.asList(TYPES).indexOf(choice)];
                update.run();
            }));
            gap(sheet.body, 14);
        }
        label(categorySection, "Category");
        String[] choices = Arrays.stream(Categories.NAMES).filter(name -> !name.equals("Uncategorized")).toArray(String[]::new);
        categorySection.addView(chips(choices, picked[0], choice -> { picked[0] = choice; update.run(); }));
        sheet.body.addView(categorySection);
        remember.setTextColor(p.ink());
        remember.setTextSize(14);
        remember.setPadding(dp(4), dp(8), 0, dp(8));
        sheet.body.addView(remember);
        preview.setTextColor(p.positive());
        preview.setTextSize(15);
        preview.setTypeface(medium());
        preview.setPadding(0, dp(6), 0, 0);
        sheet.body.addView(preview);
        update.run();

        gap(sheet.body, 16);
        TextView save = pillButton("Save", true, () -> {
            if (kind[0].equals("expense") && picked[0] == null) {
                toast("Pick a category first.");
                return;
            }
            String chosen = kind[0].equals("expense") ? picked[0] : kind[0].equals("transfer") ? "Other" : entry.category();
            sheet.dialog.dismiss();
            saveEntry(entry, kind[0], chosen, remember.isChecked());
        });
        sheet.body.addView(save, new LinearLayout.LayoutParams(-1, dp(50)));
        gap(sheet.body, 8);
        if (ambiguous) {
            TextView keep = pillButton("Just a transfer", false, () -> {
                sheet.dialog.dismiss();
                saveEntry(entry, "transfer", "Other", false);
            });
            sheet.body.addView(keep, new LinearLayout.LayoutParams(-1, dp(50)));
        } else {
            TextView delete = text(sheet.body, "Delete transaction", 15, p.danger(), true);
            delete.setGravity(Gravity.CENTER);
            delete.setPadding(0, dp(12), 0, dp(8));
            clickable(delete, () -> new AlertDialog.Builder(this)
                    .setTitle("Delete this transaction?")
                    .setMessage(entry.source().equals("M-PESA") ? "Pasting the receipt again brings it back." : "This can’t be undone.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, button) -> {
                        sheet.dialog.dismiss();
                        ledger.remove(entry);
                        if (entry.source().equals("M-PESA")) ReviewAlerts.dismiss(this, entry.reference());
                        refreshAfterChange();
                    }).show());
        }
        sheet.show();
    }

    private void saveEntry(Entry entry, String kind, String category, boolean remember) {
        if (!ledger.edit(entry, kind, category, remember)) toast("This transaction changed. Open it again.");
        if (entry.source().equals("M-PESA")) ReviewAlerts.dismiss(this, entry.reference());
        refreshAfterChange();
    }

    private void addMenu() {
        String[] items = {"Add a transaction", "Paste M-PESA messages", "Import a bank statement (CSV)"};
        new AlertDialog.Builder(this).setTitle("Add to Rill").setItems(items, (dialog, index) -> {
            switch (index) {
                case 0 -> addManual(null);
                case 1 -> paste("");
                default -> chooseBank();
            }
        }).show();
    }

    private void addManual(LocalDate initialDate) {
        Sheet sheet = new Sheet("Add a transaction");
        String[] kind = {"expense"};
        String[] account = {"Cash"};
        String[] picked = {null};
        LocalDate[] date = {initialDate == null ? LocalDate.now(NAIROBI) : initialDate};

        sheet.body.addView(chips(new String[]{"Expense", "Income"}, "Expense", choice -> kind[0] = choice.toLowerCase(Locale.ROOT)));
        gap(sheet.body, 12);
        EditText amount = field(sheet.body, "Amount (KSh)", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText description = field(sheet.body, "Description", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        description.setHint("e.g. Mama mboga");
        label(sheet.body, "Paid from");
        sheet.body.addView(chips(MANUAL_ACCOUNTS, "Cash", choice -> account[0] = choice));
        gap(sheet.body, 12);
        label(sheet.body, "Date");
        TextView dateChip = chip(date[0].format(DAY_YEAR), false);
        dateChip.setOnClickListener(view -> new DatePickerDialog(this, (picker, y, m, d) -> {
            date[0] = LocalDate.of(y, m + 1, d);
            dateChip.setText(date[0].format(DAY_YEAR));
        }, date[0].getYear(), date[0].getMonthValue() - 1, date[0].getDayOfMonth()).show());
        sheet.body.addView(dateChip, new LinearLayout.LayoutParams(-2, -2));
        gap(sheet.body, 12);
        label(sheet.body, "Category");
        String[] choices = Arrays.stream(Categories.NAMES).filter(name -> !name.equals("Uncategorized")).toArray(String[]::new);
        sheet.body.addView(chips(choices, null, choice -> picked[0] = choice));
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
            LocalDate today = LocalDate.now(NAIROBI);
            LocalTime time = date[0].equals(today) ? LocalTime.now(NAIROBI) : LocalTime.NOON;
            long when = date[0].atTime(time).atZone(NAIROBI).toInstant().toEpochMilli();
            String reference = "MAN-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT);
            ledger.addManual(new Entry(account[0], reference, when, name, cents, 0, kind[0], cat));
            sheet.dialog.dismiss();
            YearMonth chosenMonth = YearMonth.from(date[0]);
            monthOffset = (int) Math.max(0, java.time.temporal.ChronoUnit.MONTHS.between(chosenMonth, YearMonth.now(NAIROBI)));
            tab = 0; category = null; source = ALL; onlyReview = false; query = "";
            refreshAfterChange();
        }), new LinearLayout.LayoutParams(-1, dp(50)));
        sheet.show();
        amount.requestFocus();
    }

    // ---------------------------------------------------------------- plan and funding

    private void editPlan(SavingPlan current) {
        Sheet sheet = new Sheet("Saving rule");
        text(sheet.body, "Every time you pay, Rill sets aside an amount for your Etica fund. You invest it in batches with M-PESA.", 14, p.muted(), false);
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
            text(sheet.body, "Changing the rule recalculates everything since " + SHORT.format(Instant.ofEpochMilli(current.start())) + ". Recorded deposits are kept.", 13, p.muted(), false);
        }
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Save rule", true, () -> {
            Integer v = whole(value, 1, mode[0].equals("Percentage") ? 100 : 100_000,
                    mode[0].equals("Percentage") ? "Enter 1 to 100" : "Enter 1 to 100,000");
            Integer c = whole(cap, 1, 100_000, "Enter 1 to 100,000");
            Integer b = whole(batch, SavingPlan.ETICA_MINIMUM, 1_000_000, "Etica needs at least KSh 100");
            if (v == null || c == null || b == null) return;
            long start = current.active() ? current.start() : month.isChecked()
                    ? LocalDate.now(NAIROBI).withDayOfMonth(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli()
                    : LocalDate.now(NAIROBI).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
            prefs.edit().putString("mode", mode[0]).putInt("value", v).putInt("cap", c)
                    .putInt("batch", b).putBoolean("ziidi", ziidi.isChecked()).putLong("start", start).apply();
            sheet.dialog.dismiss();
            refreshAfterChange();
        }), new LinearLayout.LayoutParams(-1, dp(50)));
        if (current.active()) {
            TextView stop = text(sheet.body, "Turn off saving rule", 15, p.danger(), true);
            stop.setGravity(Gravity.CENTER);
            stop.setPadding(0, dp(14), 0, dp(6));
            clickable(stop, () -> new AlertDialog.Builder(this).setTitle("Turn off the saving rule?")
                    .setMessage("Rill stops setting money aside. Your transactions and deposit records stay.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Turn off", (d, w) -> {
                        prefs.edit().remove("start").apply();
                        sheet.dialog.dismiss();
                        refreshAfterChange();
                    }).show());
        }
        sheet.show();
    }

    private void editMember() {
        Sheet sheet = new Sheet("Etica member number");
        text(sheet.body, "M-PESA asks for this as the account number when you pay Etica’s PayBill " + PAYBILL + ". Include the suffix exactly as Etica shows it.", 14, p.muted(), false);
        gap(sheet.body, 10);
        EditText member = field(sheet.body, null, prefs.getString("member", ""), InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        member.setHint("Member number");
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Save", true, () -> {
            String typed = member.getText().toString().trim();
            if (!typed.isEmpty() && !typed.matches("[A-Za-z0-9][A-Za-z0-9/._-]{1,31}")) {
                member.setError("Use letters, numbers and - / . _ only");
                return;
            }
            prefs.edit().putString("member", typed.toUpperCase(Locale.ROOT)).apply();
            sheet.dialog.dismiss();
            render(true);
        }), new LinearLayout.LayoutParams(-1, dp(50)));
        sheet.show();
        member.requestFocus();
    }

    private void invest(long cents) {
        String member = prefs.getString("member", "");
        Sheet sheet = new Sheet("Invest " + Money.format(cents));
        text(sheet.body, "In M-PESA, choose Lipa na M-PESA › Pay Bill and enter these details. Check them on the confirmation screen before you enter your PIN.", 14, p.muted(), false);
        gap(sheet.body, 12);
        copyRow(sheet.body, "Business number", PAYBILL, PAYBILL);
        if (member.isEmpty()) {
            LinearLayout missing = card(sheet.body, p.warnBg(), 0);
            text(missing, "Add your Etica member number", 15, p.warn(), true);
            text(missing, "It’s the account number for this payment.", 13, p.warn(), false);
            clickable(missing, () -> { sheet.dialog.dismiss(); editMember(); });
        } else {
            copyRow(sheet.body, "Account number", member, member);
        }
        copyRow(sheet.body, "Amount", Money.format(cents), BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString());
        gap(sheet.body, 16);
        sheet.body.addView(pillButton("Open M-PESA", true, this::openMpesa), new LinearLayout.LayoutParams(-1, dp(50)));
        gap(sheet.body, 8);
        sheet.body.addView(pillButton("Open Etica", false, () -> openApp("com.eticacap.clients", "https://clients.eticacap.com/")),
                new LinearLayout.LayoutParams(-1, dp(50)));
        gap(sheet.body, 10);
        text(sheet.body, "When M-PESA’s receipt arrives, Rill offers to count it toward your plan. If it doesn’t, use Record under Deposits.", 13, p.muted(), false);
        sheet.show();
    }

    private void copyRow(LinearLayout parent, String label, String shown, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(p.surfaceAlt(), 0, 12));
        row.setPadding(dp(14), dp(10), dp(8), dp(10));
        LinearLayout copy = column();
        text(copy, label, 13, p.muted(), false);
        TextView number = text(copy, shown, 18, p.ink(), true);
        number.setTextIsSelectable(true);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView button = pillButton("Copy", false, null);
        button.setOnClickListener(view -> {
            copy(label, value);
            button.setText("Copied");
            button.postDelayed(() -> button.setText("Copy"), 1800);
        });
        row.addView(button, new LinearLayout.LayoutParams(-2, dp(40)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        parent.addView(row, params);
    }

    private void recordFunding(long pending) {
        Sheet sheet = new Sheet("Record a deposit");
        text(sheet.body, "For a payment to Etica you’ve already made. It comes off what’s ready to invest.", 14, p.muted(), false);
        gap(sheet.body, 10);
        EditText amount = field(sheet.body, "Amount paid (KSh)",
                pending >= 10_000 ? Long.toString(Math.min(pending, PAYBILL_MAX_CENTS) / 100) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText reference = field(sheet.body, "M-PESA code or bank reference", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        CheckBox confirmed = new CheckBox(this);
        confirmed.setText("It already shows in my Etica account");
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
        }), new LinearLayout.LayoutParams(-1, dp(50)));
        sheet.show();
    }

    private void showDeposit(Ledger.Funding deposit) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(Money.format(deposit.cents()))
                .setMessage((deposit.confirmed() ? "Confirmed in your Etica account." : "Waiting to show in your Etica account. Etica invests deposits on the next business day.")
                        + (deposit.reference() == null ? "" : "\n\nReference " + deposit.reference())
                        + "\n" + FULL.format(Instant.ofEpochMilli(deposit.time())))
                .setNegativeButton("Close", null)
                .setNeutralButton("Delete record", (main, which) -> new AlertDialog.Builder(this)
                        .setTitle("Delete this deposit record?").setMessage("This only changes Rill, not your Etica account.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, button) -> {
                            ledger.removeFunding(deposit.id()); refreshAfterChange();
                        }).show());
        if (!deposit.confirmed()) dialog.setPositiveButton("It’s confirmed", (main, which) -> {
            ledger.confirmFunding(deposit.id()); refreshAfterChange();
        });
        dialog.show();
    }

    private static boolean isEticaReceipt(Entry entry) {
        String merchant = Categories.key(entry.merchant());
        return entry.source().equals("M-PESA") && entry.kind().equals("investment")
                && entry.cents() >= SavingPlan.ETICA_MINIMUM * 100L
                && (merchant.equals("etica") || merchant.startsWith("etica "));
    }

    private void applyCapturedPayment(Entry receipt) {
        new AlertDialog.Builder(this).setTitle("Count " + Money.format(receipt.cents()) + " toward your plan?")
                .setMessage("Do this if the payment went to your own Etica member account. It comes off what’s ready to invest while Etica settles it.")
                .setNegativeButton("Cancel", null).setPositiveButton("Count it", (dialog, which) -> {
                    Entry current = ledger.find(receipt.source(), receipt.reference());
                    if (current != null && isEticaReceipt(current)) {
                        ledger.fund(current.cents(), current.time(), current.reference(), false);
                    } else {
                        toast("That payment changed. Check the receipt first.");
                    }
                    refreshAfterChange();
                }).show();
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

    private void captureSettings() {
        new AlertDialog.Builder(this).setTitle("Read M-PESA receipts")
                .setMessage("Android calls this notification access. Rill only looks at M-PESA messages in your default SMS app. It keeps the amount, payee, date and fee, and throws the message text away.\n\nFind Rill in the list and turn it on. If Android says “Restricted setting”, open App info, tap ⋮ › Allow restricted settings, then try again.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("App info", (dialog, which) -> appInfo())
                .setPositiveButton("Open settings", (dialog, which) -> launch(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                .show();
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
        refreshAfterChange();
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
            if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).coerceToText(this) != null) {
                input.setText(clip.getItemAt(0).coerceToText(this));
            }
        });
        buttons.addView(pasteButton, new LinearLayout.LayoutParams(0, dp(50), 1));
        View spacer = new View(this);
        buttons.addView(spacer, new LinearLayout.LayoutParams(dp(8), 1));
        buttons.addView(pillButton("Import", true, () -> {
            String text = input.getText().toString();
            if (text.length() > MAX_INPUT_BYTES) { input.setError("Paste fewer messages at once"); return; }
            List<Entry> entries = ReceiptParser.parse(text);
            if (entries.isEmpty()) { input.setError("No M-PESA confirmation with an amount and date found"); return; }
            sheet.dialog.dismiss();
            importEntries(entries);
        }), new LinearLayout.LayoutParams(0, dp(50), 1));
        sheet.body.addView(buttons);
        sheet.show();
    }

    private void chooseBank() {
        new AlertDialog.Builder(this).setTitle("Which bank is this statement from?")
                .setItems(BANKS, (dialog, index) -> {
                    bankImport = BANKS[index];
                    new AlertDialog.Builder(this).setTitle(BANKS[index] + " statement")
                            .setMessage("Choose a CSV with these columns:\n\ndate, reference, description, amount, kind, fee\n\nDates as 2026-11-27. Money out is negative. kind and fee are optional. The README on GitHub has an example.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Choose file", (d, w) -> {
                                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                        .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel"});
                                try { startActivityForResult(intent, IMPORT_REQUEST); }
                                catch (ActivityNotFoundException e) { toast("No file picker is available."); }
                            }).show();
                }).setNegativeButton("Cancel", null).show();
    }

    private void exportCsv() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "rill-" + LocalDate.now(NAIROBI) + ".csv");
        try { startActivityForResult(intent, EXPORT_REQUEST); }
        catch (ActivityNotFoundException e) { toast("No file picker is available."); }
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
                        boolean inflow = entry.kind().equals("income") || entry.kind().equals("reversal");
                        Instant at = Instant.ofEpochMilli(entry.time());
                        csv.append(date.format(at)).append(',').append(time.format(at)).append(',')
                                .append(cell(entry.source())).append(',').append(cell(entry.reference())).append(',')
                                .append(cell(entry.merchant())).append(',')
                                .append(BigDecimal.valueOf(inflow ? entry.cents() : -entry.cents(), 2).toPlainString()).append(',')
                                .append(BigDecimal.valueOf(entry.feeCents(), 2).toPlainString()).append(',')
                                .append(entry.kind()).append(',').append(cell(entry.category())).append('\n');
                    }
                    out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                    runOnUiThread(() -> toast("Exported " + entries.size() + " transactions"));
                } catch (IOException | SecurityException failure) {
                    runOnUiThread(() -> toast("Couldn’t save the file."));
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
                    if (!isDestroyed()) new AlertDialog.Builder(this).setTitle("Couldn’t import this statement")
                            .setMessage(message).setPositiveButton("OK", null).show();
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
        int skipped = entries.size() - added;
        toast(added == 0 ? "Already in Rill" : "Added " + added + (skipped > 0 ? " · " + skipped + " already in Rill" : ""));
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
        catch (ActivityNotFoundException failure) { toast("No app on this phone can open that."); }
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
            dialog = new Dialog(MainActivity.this, p.dark() ? android.R.style.Theme_Material_Dialog_NoActionBar
                    : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
            LinearLayout frame = column();
            GradientDrawable background = new GradientDrawable();
            background.setColor(p.surface());
            float r = dp(24);
            background.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            frame.setBackground(background);
            View handle = new View(MainActivity.this);
            handle.setBackground(rounded(p.border(), 0, 2));
            LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(36), dp(4));
            handleParams.gravity = Gravity.CENTER_HORIZONTAL;
            handleParams.topMargin = dp(10);
            frame.addView(handle, handleParams);
            ScrollView holder = new ScrollView(MainActivity.this);
            body = column();
            body.setPadding(dp(22), dp(14), dp(22), dp(20));
            TextView heading = text(body, title, 22, p.ink(), true);
            heading.setMaxLines(3);
            gap(body, 6);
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
            applySecure(window);
        }

        void show() { dialog.show(); }
    }

    private FlowLayout chips(String[] labels, String selected, Consumer<String> onPick) {
        FlowLayout flow = new FlowLayout(this, dp(8));
        List<TextView> views = new ArrayList<>();
        for (String label : labels) {
            TextView chip = chip(label, label.equals(selected));
            views.add(chip);
            chip.setOnClickListener(view -> {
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
        chip.setTextSize(14);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(40));
        chip.setPadding(dp(14), dp(8), dp(14), dp(8));
        styleChip(chip, selected);
        return chip;
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setSelected(selected);
        chip.setTextColor(selected ? p.onPrimary() : p.ink());
        chip.setTypeface(selected ? medium() : Typeface.DEFAULT);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                rounded(selected ? p.primary() : p.surface(), selected ? p.primary() : p.border(), 20), null));
    }

    private TextView pillButton(String label, boolean primary, Runnable onClick) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTypeface(medium());
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setMinHeight(dp(40));
        int fill = primary ? p.primary() : p.dark() ? p.surfaceAlt() : p.surface();
        int textColor = primary ? p.onPrimary() : (p.dark() ? p.ink() : p.hero());
        button.setTextColor(textColor);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(p.ripple()),
                rounded(fill, primary ? fill : p.border(), 24), null));
        if (onClick != null) button.setOnClickListener(view -> onClick.run());
        return button;
    }

    private View iconButton(int icon, String description, Runnable onClick) {
        return iconButton(icon, description, p.ink(), onClick);
    }

    private View iconButton(int icon, String description, int tint, Runnable onClick) {
        ImageView button = new ImageView(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(tint));
        button.setScaleType(ImageView.ScaleType.CENTER);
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
        input.setTextSize(16);
        input.setBackground(rounded(p.surfaceAlt(), 0, 12));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        input.setLayoutParams(params);
        if (parent != null) parent.addView(input);
        return input;
    }

    private TextView label(LinearLayout parent, String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(13);
        label.setTextColor(p.muted());
        label.setTypeface(medium());
        label.setPadding(dp(2), 0, 0, dp(6));
        if (parent != null) parent.addView(label);
        return label;
    }

    private void sectionHeader(LinearLayout parent, String title, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(null, title, 17, p.ink(), true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView link = text(null, action, 15, p.dark() ? p.primary() : p.hero(), true);
        link.setPadding(dp(12), dp(10), dp(4), dp(10));
        clickable(link, onClick);
        row.addView(link);
        parent.addView(row);
    }

    private void keyValue(LinearLayout parent, String key, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(4), 0, dp(4));
        row.addView(text(null, key, 14, p.muted(), false), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(null, value, 15, p.ink(), true));
        parent.addView(row);
    }

    private View bar(float fraction, int color) {
        return bar(fraction, color, p.surfaceAlt());
    }

    private View bar(float fraction, int color, int track) {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(rounded(track, 0, 4));
        View fill = new View(this);
        fill.setBackground(rounded(color, 0, 4));
        float f = Math.max(0.02f, Math.min(1f, fraction));
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, f));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - f + 0.0001f));
        return bar;
    }

    private void clickable(View view, Runnable onClick) {
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(p.ripple()), null, rounded(Color.WHITE, 0, 12)));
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
        card.setBackground(rounded(color, stroke, 20));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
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
        if (bold) label.setTypeface(medium());
        label.setLineSpacing(dp(2), 1);
        if (parent != null) parent.addView(label, new LinearLayout.LayoutParams(-1, -2));
        return label;
    }

    private static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    private void gap(LinearLayout parent, int size) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(size)));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
