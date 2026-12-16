package ke.kigo.rill;

import android.content.Intent;

public final class QuickEntryTile extends ActionTile {
    @Override int label() { return R.string.quick_entry_label; }
    @Override Intent destination() { return QuickEntry.intent(this); }
}
