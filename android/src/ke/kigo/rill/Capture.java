package ke.kigo.rill;

import android.Manifest;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.provider.Telephony;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Where every receipt lands, however it arrived. There are several independent ways in, so one
 * failing never loses a payment:
 *
 * <ol>
 *   <li>The SMS broadcast ({@link SmsReceiver}): Android wakes Rill the moment an SMS arrives,
 *       even when Rill isn't running. This is the fast path.</li>
 *   <li>The SMS app's notification ({@link ReceiptNotifications}), for phones where SMS access is
 *       off.</li>
 *   <li>The inbox sweep: re-reads the last few days of M-PESA messages and adds whatever is
 *       missing. It runs when the inbox changes while Rill is alive, when Rill opens, after a
 *       reboot or update, and every 15 minutes regardless.</li>
 * </ol>
 *
 * All writes go through one worker thread, and the ledger ignores a receipt it already has, so the
 * same SMS arriving by every path at once is saved and announced exactly once.
 */
final class Capture {
    private static final String TAG = "RillCapture";
    private static final String PREFS = "capture";
    /** Payments newer than this get a check-in; older ones found later just wait in the app to be tagged. */
    static final long ASK_WINDOW_MS = TimeUnit.MINUTES.toMillis(15);
    /** How far behind the last message seen each sweep re-reads, so a late or reordered SMS is never skipped. */
    private static final long OVERLAP_MS = TimeUnit.DAYS.toMillis(3);
    /** The first sweep after SMS access is turned on looks back this far, and no further. */
    private static final long FIRST_LOOK_BACK_MS = TimeUnit.DAYS.toMillis(1);
    private static final long INBOX_SETTLE_MS = 750;
    private static final int JOB_ID = 43;

    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "rill-capture");
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        return thread;
    });
    private static final AtomicBoolean sweepQueued = new AtomicBoolean();
    private static final AtomicBoolean catchingUp = new AtomicBoolean();
    private static boolean observing;

    private Capture() {}

    /** Rill hears SMS as they arrive. */
    static boolean liveOn(Context context) {
        return context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Rill may read the inbox, so the sweep can catch anything missed. */
    static boolean inboxOn(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Makes sure every safety net is in place and checks the inbox now. Cheap; call it often. */
    static void start(Context context) {
        ensure(context);
        sweep(context, 0);
    }

    /** Puts the periodic sweep and the inbox watcher in place, without sweeping now. */
    static void ensure(Context context) {
        Context app = context.getApplicationContext();
        schedule(app);
        observe(app);
    }

    /**
     * Saves receipts that just arrived. {@code askable} are the ones recent enough to pop up a
     * check-in for. {@code done} runs once they're stored, even if saving failed.
     */
    static void live(Context context, List<Fact> entries, Collection<Fact> askable, Runnable done) {
        Context app = context.getApplicationContext();
        try {
            WORKER.execute(() -> {
                try {
                    save(app, entries, askable);
                } catch (RuntimeException failed) {
                    Log.w(TAG, "Couldn't save a receipt; the next sweep will retry", failed);
                } finally {
                    if (done != null) done.run();
                }
            });
        } catch (RuntimeException rejected) {
            if (done != null) done.run();
        }
    }

    /** Checks the inbox for receipts Rill doesn't have yet. Requests made while one is waiting are merged. */
    static void sweep(Context context, long delayMs) {
        Context app = context.getApplicationContext();
        if (!inboxOn(app) || !sweepQueued.compareAndSet(false, true)) return;
        try {
            WORKER.schedule(() -> runSweep(app), delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            sweepQueued.set(false);
        }
    }

    /** Sweeps and waits for it, for jobs and receivers that must finish before Android moves on. */
    static void sweepAndWait(Context context, long timeoutMs) {
        Context app = context.getApplicationContext();
        if (!inboxOn(app)) return;
        try {
            Future<?> sweep = WORKER.submit(() -> runSweep(app));
            sweep.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception interruptedOrSlow) {
            // A sweep that overruns keeps going on the worker; the next one picks up from here anyway.
        }
    }

    private static void runSweep(Context app) {
        sweepQueued.set(false);
        try {
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long floor = prefs.getLong("floor", 0);
            if (floor == 0) {
                floor = now - FIRST_LOOK_BACK_MS;
                prefs.edit().putLong("floor", floor).apply();
            }
            long seen = prefs.getLong("seen", 0);
            // min(seen, now): a message stamped in the future by a wrong clock can't push the window past today.
            long since = seen == 0 ? floor : Math.max(floor, Math.min(seen, now) - OVERLAP_MS);
            SmsImport.Result found = SmsImport.read(app, since, now - ASK_WINDOW_MS);
            save(app, found.facts(), found.fresh());
            Ledger ledger = Ledger.open(app);
            int unrecognised = 0;
            for (SmsImport.Unread message : found.unread()) {
                if (ledger.noteUnread(message.source(), message.body(), message.time())) unrecognised++;
            }
            AppAnalytics.countTexts(app, 0, unrecognised);
            SharedPreferences.Editor edit = prefs.edit().putLong("swept", now);
            if (found.newest() > seen) edit.putLong("seen", found.newest());
            edit.apply();
        } catch (RuntimeException | StackOverflowError failed) {
            // SMS access withdrawn mid-read, a busy database, a provider that misbehaves: try again next time.
            Log.w(TAG, "Inbox sweep failed", failed);
        }
    }

    /** Bumped whenever the parsers learn enough that the whole inbox is worth reading again. */
    private static final int READERS = 1;

    /**
     * Once per parser upgrade: re-reads the whole SMS history from supported institutions, so bank
     * alerts and receipts older versions skipped are added, and reconciles everything already saved.
     * Payments you deleted stay deleted.
     */
    static void catchUp(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getInt("readers", 0) >= READERS || !inboxOn(app) || !catchingUp.compareAndSet(false, true)) return;
        try {
            WORKER.execute(() -> {
                try {
                    Ledger ledger = Ledger.open(app);
                    ledger.reconcileAll();
                    SmsImport.Result found = SmsImport.read(app, 0);
                    // Nothing this old is asked about as it lands; it waits in the app to be tagged.
                    // And the saving rule doesn't charge for it: it applies from the update on.
                    int recovered = ledger.addRecovered(found.facts()).size();
                    PlanAlerts.refresh(app);
                    int unrecognised = 0;
                    for (SmsImport.Unread message : found.unread()) {
                        if (ledger.noteUnread(message.source(), message.body(), message.time())) unrecognised++;
                    }
                    // Optional analytics: counts only, capped at 10000 each.
                    AppAnalytics.countTexts(app, recovered, unrecognised);
                    ledger.markInvestments(Accounts.members(app));
                    ledger.autoCategorize();
                    prefs.edit().putInt("readers", READERS).apply();
                    app.sendBroadcast(new Intent(ReceiptNotifications.ACTION_CHANGED).setPackage(app.getPackageName()));
                } catch (RuntimeException failed) {
                    Log.w(TAG, "Catch-up read failed; it runs again next time", failed);
                } finally {
                    catchingUp.set(false);
                }
            });
        } catch (RuntimeException rejected) {
            catchingUp.set(false);
        }
    }

    /** When the inbox was last checked, or 0 if never. */
    static long lastSwept(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("swept", 0);
    }

    private static void save(Context app, List<Fact> facts, Collection<Fact> askable) {
        if (facts.isEmpty()) return;
        Ledger ledger = Ledger.open(app);
        List<Entry> added = ledger.addFacts(facts);
        // Only receipts new to the ledger, so the same SMS arriving by several paths counts once.
        AppAnalytics.countTexts(app, added.size(), 0);
        if (added.isEmpty()) {
            // An echo can still change what an earlier movement was; the screen should show it.
            app.sendBroadcast(new Intent(ReceiptNotifications.ACTION_CHANGED).setPackage(app.getPackageName()));
            return;
        }
        // Before any check-in, so a payment to your fund is never asked about as spending.
        ledger.markInvestments(Accounts.members(app));
        Set<String> ask = new HashSet<>();
        for (Fact fact : askable) if (fact.role() == Fact.Role.MOVE) ask.add(fact.source() + ":" + fact.reference());
        boolean told = false;
        List<Entry> quiet = new ArrayList<>();
        for (Entry entry : added) {
            if (!ask.contains(entry.source() + ":" + entry.reference())) continue;
            Entry stored = ledger.find(entry.source(), entry.reference());
            if (stored == null) continue;
            // The receiving SMS may be seconds behind. Keep these in the app for review.
            if (entry.kind().equals("transfer") && !Reconcile.isMpesaSide(entry.source())
                    && stored.kind().equals("expense")) continue;
            try {
                if (ReviewAlerts.needsPrompt(stored)) { ReviewAlerts.show(app, stored); told = true; }
                else if (filedByItself(stored)) { ReviewAlerts.saved(app, stored); told = true; }
                else quiet.add(stored);
            } catch (RuntimeException alertFailed) {
                // The payment is saved; a check-in that can't be shown waits in the app instead.
                Log.w(TAG, "Couldn't show a check-in", alertFailed);
            }
        }
        // Money that needed no question (received, moved, invested) still gets a note, unless a
        // card about this batch of messages is already on screen.
        if (!told && !quiet.isEmpty()) {
            try {
                noteRecorded(app, quiet);
            } catch (RuntimeException noteFailed) {
                Log.w(TAG, "Couldn't show a note", noteFailed);
            }
        }
        PlanAlerts.refresh(app);
        app.sendBroadcast(new Intent(ReceiptNotifications.ACTION_CHANGED).setPackage(app.getPackageName()));
    }

    /** "KSh 5,000 received from Jane Wanjiru", or a count when several arrived together. */
    private static void noteRecorded(Context app, List<Entry> recorded) {
        String fund = Accounts.current(app).name();
        List<String> lines = new ArrayList<>();
        for (Entry entry : recorded) {
            String line = Notices.heard(entry, fund);
            if (line != null) lines.add(line);
        }
        if (lines.isEmpty()) return;
        Intent open = new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (lines.size() == 1) CheckInPopup.note(app, Notices.Level.NORMAL, lines.get(0), "Recorded in Rill · Tap to see it", false, open);
        else CheckInPopup.note(app, Notices.Level.NORMAL, lines.size() + " transactions recorded", lines.get(0) + " and more", false, open);
    }

    /**
     * Spending that got its category without asking, from a payee you tagged before or a known one
     * like Glovo, and so is worth a quick "saved to" note.
     */
    private static boolean filedByItself(Entry stored) {
        return stored.kind().equals("expense")
                && !stored.category().equals(Categories.UNCATEGORIZED);
    }

    /** Re-checks the inbox whenever it changes, for as long as Rill's process is alive. */
    private static synchronized void observe(Context app) {
        if (observing || !inboxOn(app)) return;
        ContentObserver observer = new ContentObserver(null) {
            @Override public void onChange(boolean selfChange) {
                sweep(app, INBOX_SETTLE_MS);
            }
        };
        try {
            app.getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer);
            app.getContentResolver().registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, observer);
            observing = true;
        } catch (RuntimeException refused) {
            // Without it the broadcast, the notification and the regular sweep still apply.
        }
    }

    /** A sweep every 15 minutes, surviving reboots, so even a phone that drops broadcasts catches up. */
    static void schedule(Context app) {
        try {
            JobScheduler jobs = app.getSystemService(JobScheduler.class);
            if (jobs == null) return;
            if (!inboxOn(app)) { jobs.cancel(JOB_ID); return; }
            if (jobs.getPendingJob(JOB_ID) != null) return;
            jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(app, CaptureJob.class))
                    .setPeriodic(TimeUnit.MINUTES.toMillis(15), TimeUnit.MINUTES.toMillis(5))
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException refused) {
            // Opening Rill and new SMS still trigger sweeps.
        }
    }
}
