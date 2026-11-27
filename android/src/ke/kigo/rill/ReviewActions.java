package ke.kigo.rill;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Arrays;

/** Handles the category buttons on a payment check-in notification. */
public final class ReviewActions extends BroadcastReceiver {
    static final String ACTION = "ke.kigo.rill.REVIEW_ACTION";
    static final String EXTRA_REFERENCE = "reference";
    static final String EXTRA_CATEGORY = "category";
    static final String TRANSFER = "transfer";

    @Override public void onReceive(Context context, Intent intent) {
        String reference = intent.getStringExtra(EXTRA_REFERENCE);
        String choice = intent.getStringExtra(EXTRA_CATEGORY);
        if (reference == null || choice == null) return;
        Ledger ledger = Ledger.open(context);
        Entry entry = ledger.find("M-PESA", reference);
        boolean transfer = TRANSFER.equals(choice);
        if (entry == null || !ReviewAlerts.needsPrompt(entry)
                || (!transfer && !Arrays.asList(Categories.NAMES).contains(choice))) {
            ReviewAlerts.dismiss(context, reference);
            return;
        }
        String kind = transfer ? "transfer" : "expense";
        String category = transfer ? "Other" : choice;
        if (!ledger.edit(entry, kind, category, false)) {
            ReviewAlerts.dismiss(context, reference);
            return;
        }
        Entry saved = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), kind, category);
        long saving = SavingPlan.load(context).contribution(saved);
        String message = transfer ? "Kept as a transfer"
                : "Saved as " + category + (saving > 0 ? " · " + Money.format(saving) + " to Etica" : "");
        ReviewAlerts.confirm(context, saved, message);
        PlanAlerts.refresh(context);
        context.sendBroadcast(new Intent(ReceiptNotifications.ACTION_CHANGED).setPackage(context.getPackageName()));
    }
}
