package ke.kigo.rill;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Synthetic inputs only. Installed by tools/test-receipts on a disposable emulator. */
public final class ReceiptChecks extends Instrumentation {
    private Context app;
    private Ledger ledger;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            app = getTargetContext();
            ledger = Ledger.open(app);
            check(ledger.entries().isEmpty(), "requires a fresh emulator fixture");
            Updater.setAutomatic(app, false);
            var prefs = app.getSharedPreferences(SavingPlan.PREFS, 0);
            prefs.edit().putLong("start", 1L).putInt("batch", 1).putInt("value", 10).commit();
            check(ledger.lastReceipt() == null, "empty shortcut");
            String body = "QAB1CD2EF4 Confirmed. Ksh100.00 sent to METRO SHUTTLE 0712000111 on 30/11/26 at 1:42 PM. "
                    + "New M-PESA balance is Ksh4,317.00. Transaction cost, Ksh7.00.";
            Fact fare = sms(body);
            Entry entry = fare.entry();
            ledger.add(ReceiptParser.parse(body.replace("QAB1CD2EF4", "QAB1CD2FXX")));
            check(ledger.lastReceipt() == null, "pasted text cannot make a receipt");
            capture(fare);
            capture(fare);
            capture(sms("QAE1CD2EF3 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Access Fee charged Ksh 1.00."));
            check(ledger.entries().size() == 3, "duplicate or missing capture");
            check(fare.receipt().equals(ledger.lastReceipt()), "Fuliza replaced the payment");
            View card = overlay();
            snapshot(card, "payment");
            check(find(card, "Receipt") != null, "missing receipt button");
            runOnMainSync(() -> find(card, "Transport").performClick());
            SystemClock.sleep(400);
            check(overlay() == card && find(card, "Receipt") != null, "tagging replaced the card");
            snapshot(card, "tagged");
            check(ledger.find(entry.source(), entry.reference()).category().equals("Transport"), "tag failed");
            check(app.getSystemService(NotificationManager.class).getActiveNotifications().length == 0, "immediate savings alert");
            ActivityMonitor monitor = addMonitor(ReceiptActivity.class.getName(), null, false);
            runOnMainSync(() -> find(card, "Receipt").performClick());
            Activity screen = monitor.waitForActivityWithTimeout(8000);
            removeMonitor(monitor);
            check(screen != null, "receipt action did not launch");
            awaitReceipt(screen);
            check((screen.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0, "screen capture allowed");
            View content = screen.getWindow().getDecorView();
            check(find(content, "Metro Shuttle") != null && find(content, entry.reference()) != null, "missing details");
            SystemClock.sleep(600);
            snapshot(content, "receipt");
            Fact bank = new ImParser().read("Bank to M-PESA transfer of KES 300.00 to 0712000111 - JANE WANJIRU DOE successfully processed. "
                    + "Transaction Ref ID: 5971ABCD1234. M-PESA Ref ID: UKNAB1CDEF.", System.currentTimeMillis()).facts().get(0);
            capture(bank);
            check(ledger.lastReceipt().equals(bank.receipt()), "missing bank receipt");
            check(find(content, "Metro Shuttle") != null, "new transaction replaced open receipt");
            capture(sms("QAG1CD2EF3 confirmed. Reversal of transaction QAB1CD2EF4 has been successfully reversed on 1/12/26 at 1:21 PM "
                    + "and Ksh100.00 is credited to your M-PESA account. New M-PESA account balance is Ksh565.04."));
            check(ledger.receipt(entry.source(), entry.reference()) == null, "reversal still accessible");
            check(find(content, "Receipt unavailable") != null, "stale receipt on screen");
            runOnMainSync(screen::finish);
            SystemClock.sleep(550);
            prefs.edit().putString("appearance", "light").commit();
            Activity shortcut = startActivitySync(ReceiptActivity.intent(app, null));
            awaitReceipt(shortcut);
            check(find(shortcut.getWindow().getDecorView(), bank.reference()) != null, "wrong last receipt");
            SystemClock.sleep(600);
            snapshot(shortcut.getWindow().getDecorView(), "bank");
            capture(Fact.move("M-PESA", bank.reference(), bank.time(), "I&M", bank.cents(), 0, "income", Categories.UNCATEGORIZED));
            check(ledger.lastReceipt() == null, "matched own transfer still eligible");
            runOnMainSync(shortcut::finish);
            Fact bill = sms("QAB1CD2EF5 Confirmed. Ksh2,000.00 sent to KPLC PREPAID for account 37100000001 on 30/11/26 at 8:08 PM "
                    + "New M-PESA balance is Ksh0.00. Transaction cost, Ksh20.00.");
            ledger.addRecovered(List.of(bill));
            ledger.remove(bill.entry());
            check(ledger.lastReceipt() == null, "deleted receipt still available");
            ledger.restore(bill.entry(), false);
            check(bill.receipt().equals(ledger.lastReceipt()), "undo lost receipt");
            result.putString("stream", "Receipt checks passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void awaitReceipt(Activity screen) {
        long end = SystemClock.elapsedRealtime() + 12000;
        boolean[] ready = {false};
        while (SystemClock.elapsedRealtime() < end) {
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                ready[0] = root.isLaidOut() && find(root, "Done") != null;
            });
            if (ready[0]) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Receipt layout timed out");
    }

    private Fact sms(String body) {
        return SmsSource.facts("MPESA", body, System.currentTimeMillis()).get(0);
    }

    private void capture(Fact fact) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Capture.live(app, List.of(fact), List.of(fact), done::countDown);
        check(done.await(15, TimeUnit.SECONDS), "capture timed out");
        waitForIdleSync();
        SystemClock.sleep(350);
    }

    private View overlay() throws Exception {
        var field = CheckInPopup.class.getDeclaredField("showing");
        field.setAccessible(true);
        View frame = (View) field.get(null);
        check(frame != null, "missing card");
        return frame;
    }

    private static View find(View view, String text) {
        if (view instanceof TextView label && (text.contentEquals(label.getText())
                || (label.getContentDescription() != null && text.contentEquals(label.getContentDescription())))) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = find(group.getChildAt(i), text);
                if (child != null) return child;
            }
        }
        return null;
    }

    private void snapshot(View view, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        runOnMainSync(() -> view.draw(new Canvas(bitmap)));
        try (FileOutputStream out = app.openFileOutput(name + ".png", 0)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        bitmap.recycle();
    }

    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }
}
