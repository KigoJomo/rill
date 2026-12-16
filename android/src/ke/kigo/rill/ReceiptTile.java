package ke.kigo.rill;

import android.content.Intent;

/** Last payment from Quick Settings, unlocked just like quick entry. */
public final class ReceiptTile extends ActionTile {
    @Override int label() { return R.string.last_receipt; }
    @Override Intent destination() { return ReceiptActivity.intent(this, null); }
}
