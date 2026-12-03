# Quick entry checks

![Illustrative quick-entry previews; not Android device screenshots](quick-entry-preview.png)

The system panel and launcher are illustrative; their appearance varies by phone.


Use a test install with synthetic entries, not a real ledger. The new widget and tile only
open the existing entry form; they do not capture, transfer or send money.

## Automated checks

Run `./test-core` and `./build-apk`. The latter compiles the app against API 35 and, when
installed, API 33. The API 34 tile launch overload is looked up on the public TileService
API only on Android 14+, so the minimum remains Android 13.

## Device checks

Run on Android 13 and Android 14 or later. These checks require a launcher and Quick Settings;
a successful build does not establish that the device checks passed.

1. Add **Rill quick entry** from the launcher widget picker. Check its default 1 by 1 size,
   resizing, legible label, and TalkBack description. The summary widget must still work.
2. With Rill stopped, tap the widget. Expect the manual entry form, not the Add menu or splash.
   Cash and Expense should be selected. Repeat with Rill open on Analytics or Settings.
3. Enter a synthetic cash expense, save it, and check that exactly one row appears with the
   amount, description, date and category chosen. Check the existing Undo action. Repeat for
   Income and for another account offered by the form.
4. Leave amount or description invalid. The existing validation must keep the form open and
   save nothing. Dismiss a valid but unsaved form and verify the ledger did not change.
5. While a partly filled entry form is open, tap the widget or tile again. Expect the same
   form with its typed values, not a second sheet. After dismissing it, a fresh tap must work.
6. Add **Log transaction** through the Quick Settings edit control. Tap it with Rill cold
   and warm: the panel should collapse and open the same Cash-first form. Android 13 uses
   the Intent launch API; Android 14+ must use the PendingIntent overload without crashing.
7. Lock the phone and tap the tile. Cancel unlock: no form or entry should appear. Unlock
   successfully: expect the form. The tile must show no balance or recent transactions.
8. Remove and re-add each shortcut, restart the phone, and repeat a launch. Background SMS
   capture and the original summary widget's Tag/Invest actions should remain unchanged.

Platform references:

- [Quick Settings tiles](https://developer.android.com/develop/ui/views/quicksettings-tiles)
- [TileService launch and unlock APIs](https://developer.android.com/reference/android/service/quicksettings/TileService)
