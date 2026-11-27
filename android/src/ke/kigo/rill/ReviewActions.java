package ke.kigo.rill;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Arrays;

/** Tags a payment from a check-in, whether the tap came from the popup or the notification. */
public final class ReviewActions extends BroadcastReceiver {
    static final String ACTION = "ke.kigo.rill.REVIEW_ACTION";
    static final String EXTRA_REFERENCE = "reference";
    static final String EXTRA_CATEGORY = "category";
    static final String TRANSFER = "transfer";

    @Override public void onReceive(Context context, Intent intent) {
        String reference = intent.getStringExtra(EXTRA_REFERENCE);
        String choice = intent.getStringExtra(EXTRA_CATEGORY);
        if (reference == null || choice == null) return;
        Entry saved = apply(context, reference, choice);
        if (saved == null) {
            ReviewAlerts.dismiss(context, reference);
            return;
        }
        ReviewAlerts.confirm(context, saved, message(context, saved));
    }

    /** Saves the choice. Returns the updated entry, or null if the payment no longer needs it. */
    static Entry apply(Context context, String reference, String choice) {
        Ledger ledger = Ledger.open(context);
        Entry entry = ledger.find("M-PESA", reference);
        boolean transfer = TRANSFER.equals(choice);
        if (entry == null || !ReviewAlerts.needsPrompt(entry)
                || (!transfer && !Arrays.asList(Categories.NAMES).contains(choice))) {
            return null;
        }
        String kind = transfer ? "transfer" : "expense";
        String category = transfer ? "Other" : choice;
        if (!ledger.edit(entry, kind, category, false)) return null;
        PlanAlerts.refresh(context);
        context.sendBroadcast(new Intent(ReceiptNotifications.ACTION_CHANGED).setPackage(context.getPackageName()));
        return new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), kind, category);
    }

    static String message(Context context, Entry saved) {
        if (saved.kind().equals("transfer")) return "Kept as a transfer";
        long saving = SavingPlan.load(context).contribution(saved);
        return "Saved as " + saved.category() + (saving > 0 ? " · " + Money.format(saving) + " to Etica" : "");
    }
}
