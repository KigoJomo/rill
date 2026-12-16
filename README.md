# Rill

Rill is an Android app that logs your M-PESA spending by itself and sets a little aside for your Etica money market fund every time you pay.

Pay for a KSh 100 matatu ride as usual. A moment later a small card pops up over whatever app you’re in and asks what it was for. Tap **Transport** and it's logged, and KSh 10 goes toward your next Etica deposit. When the amount set aside reaches your batch target, Rill gives you the PayBill details to invest it.

<p>
<img src="docs/home.png" width="240" alt="Home screen: money spent this month, Etica savings cards and recent transactions">
<img src="docs/analytics.png" width="240" alt="Analytics screen with a donut chart of spending by category">
<img src="docs/savings.png" width="240" alt="Savings screen with the amount ready to invest and the saving rule">
<img src="docs/tag.png" width="240" alt="Tagging a payment to John Otieno: category chips save in one tap">
<img src="docs/settings.png" width="240" alt="Settings: seven sections in three groups, each with a short summary">
<img src="docs/widget.png" width="186" alt="Home-screen widget: spent this month, payments to tag and money ready for Etica">
</p>
<p>
<img src="docs/check-in.png" width="540" alt="A popup over the home screen asking what a KSh 650 payment to Grace Wambui was for, with category chips">
</p>

## Appearance

Settings > Appearance offers Light, Dark and Use device setting. Existing installs stay dark until you choose. Light mode keeps Rill's grainy blue and orange cards, with pale surfaces, dark text and matching sheets, charts, payment notices and widgets.

## Install

1. On your phone, [download Rill](https://rill.kigo.ke/download).
2. Open the file and allow your browser or file manager to install apps when Android asks.
3. Open Rill and follow the three setup steps:
   - **Read M-PESA receipts.** Allow SMS access. Android may block this for apps installed from a file with a **Restricted setting** message. If it does, open **App info** (Rill links to it), tap **⋮ › Allow restricted settings**, then allow SMS again. Notification access works too, as a slower backup.
   - **Ask me after each payment.** Allow **Display over other apps** so Rill can pop up after a payment, then allow notifications. Notifications are used when your phone is locked and when it’s time to invest.
   - **Choose a saving rule.** For example 10% of each payment capped at KSh 50, a fixed amount, or round-up to the next KSh 50.
4. In **Savings**, add your Etica member number, including its suffix.

Requires Android 13 or newer. From 0.4.0 Rill updates itself. It checks GitHub twice a day, downloads a new version in the background, and asks you to install it. Android asks once for permission to let Rill install its own updates. You can turn automatic updates off in Settings. Your data stays when you update.

## What it does

- **Captures M-PESA receipts the moment they arrive**, even when Rill is closed. Rill also re-checks the last few days of your inbox when it changes, when you open Rill, after a reboot and every 15 minutes, and falls back to your SMS app's notifications. Each payment is saved once. Paybill, Buy Goods, Send Money, airtime, withdrawals, deposits, reversals and M-Shwari/bank transfers are recognized. Known merchants are categorized on their own.
- **Asks only when it has to.** Payments to a person or an unknown till get a popup over the app you’re in, with your most-used categories as one-tap chips. Mark one as **Transfer** when it was just money to someone, or swipe it away to tag it later. In the app, **Tag now** walks through untagged payments one by one: tap a category and the next one opens, with **Undo** for the last. If popups are off or the phone is locked, it comes as a notification instead. A payment Rill can file by itself gets a short note instead, like “KSh 518 for Glovo saved to Dining”, which you can tap to change. A second or so after a payment is filed, a card shows what it added to your batch, like “KSh 10 set aside for Etica · KSh 340 of 500” with a progress bar. Once the batch reaches its target it says so, and tapping it opens the invest step. Transfers and payments that set nothing aside get no card, and it never covers a card that’s still asking. Turn it off in Settings › Payments & alerts › Show what’s set aside.
- **Tells you what it did.** Everything Rill does shows a note at the top of the screen, sized by how much it matters: a small capsule for “Saved”, a banner for what it did (with **Undo** when it can be taken back), and a larger card for a question, a problem or a batch ready to invest. Money Rill records on its own, like a payment received, gets a note too. Swipe a note up to put it away. For fewer, turn on Settings › Payments & alerts › Important notices only: questions, problems, a ready batch and anything you can undo.
- **Reads your past M-PESA messages** when you ask (Add › Import past M-PESA messages), turns them into transactions and categorizes what it can. Only messages from MPESA are read, and their text isn't kept.
- **22 built-in categories** for everyday Kenyan spending (Fuel, Rent, Loans, Betting, Giving, Subscriptions and more), with payee rules that fill them in. Add your own with a colour from the tagging sheet or Settings › Categories.
- **Supported institutions, read completely.** Rill reads M-PESA (with Fuliza, M-Shwari and Ziidi), I&M, SBM, Equity and Etica by their official sender names, and only those, so a "bank alert" from a phone number or a look-alike name is ignored. Every kind of message each one sends is recognised: card purchases (in KES, dollars or euros, with the exact shillings worked out from the card balance where the bank gives it), declines and reversals, transfers to and from M-PESA, PesaLink, Airtel Money, PayBill and till payments from the bank, cash deposits, loans and repayments, and Etica and Ziidi deposits and withdrawals. KCB transfers to M-PESA are read too; full KCB support is coming. Settings › Banks & investing › Supported shows what Rill has read from each, and lists any message from them it couldn't read (numbers hidden) so it can be copied to the developer.
- **Bank payments.** A bank SMS naming a recipient counts as spending unless the name matches yours or a matching receipt shows the money arrived in your account. A late match updates unreviewed payments automatically. For a missed match, open the payment and tap **To my own account**. A number alone stays pending for review.
- **Each shilling counted once.** The same money often arrives as two or three messages: a bank's alert, the bank's note to the receiver, and M-PESA's receipt. Rill links them by reference, so a move between your own accounts counts once and never as income or spending. When M-PESA only says "Equity Paybill Account" or "Equity Bulk Account", the bank's own message names the real shop or sender. PesaLink between your own banks is paired by amount and time. Rill learns your name from your banks' messages, so a transfer to yourself at another bank is recognised as yours.
- **Loans and investments kept apart from spending.** Fuliza, Hustler Fund and bank loans count as money borrowed and their repayments as debt paid back, so only their fees count as spending. Money taken out of Etica or Ziidi counts as a withdrawal, not income, and comes off what you've invested.
- **Your investment platform.** Etica (PayBill 4096483, or its bank account) or Ziidi (from the M-PESA app). Invest a batch with every detail ready to copy, then record the deposit. Payments that carry your member number count as investments, not spending.
- **PayBill payments are named by their account**, so two KPLC meters or two rent accounts are separate payees.
- **Budget.** Plan each month (or a payday cycle, a week, two weeks or any length you choose) the way that makes saving happen: what's coming in, what goes to savings and investing first, then a job for the rest by category. Rill fills in a first plan from what you usually spend and keeps a running count of what still needs a job. A category can be broken down into the expenses you expect in it, like Internet and Electricity in Bills, and then it's their total; each one ticks off when a matching payment comes in. A category can also take in another, like Fuel in Transport, so that spending counts there. As the period goes on, the Budget tab shows what's left to spend, how much a day keeps you on plan, and each category against the days gone. Rent and other once-a-period bills count as paid, not overspent. Spending with no budget shows under **Not planned**, and the savings goal fills from your actual deposits. The note after each payment says how that category stands, like “KSh 1,200 left in Dining” or “Dining is KSh 534 over plan”. When a period ends, a notification sums up how it went, and the tab keeps a period-by-period chart and your streak of periods within plan. Changing the plan applies from that period on, so earlier periods keep the plan they were judged by.
- **Shows where your money went**: cash flow for the month (in, out, net, fees, money moved between accounts), the last six months side by side, and a breakdown by category or payer with each one's change on last month. Top payees and accounts are listed too. Tap anything to filter the list, tap the month to pick another, and search payees. Each day in the list shows its total.
- **Forgiving.** Tagging, deleting and forgetting a payee all have **Undo**.
- **Reminds you to invest.** When a batch is ready and not yet invested, Rill reminds you every 3 days until you invest. Change how often in Savings, or turn it off.
- **A home-screen widget** shows this month's spending, payments to tag and what's ready for Etica, with buttons to tag or invest.
- **Sets money aside for Etica** by percentage, fixed amount or round-up, with a per-payment cap. When the batch is ready it shows the PayBill (4096483), your member number and the amount, each with a copy button, and opens M-PESA.
- **Recognizes your Etica deposit** when M-PESA's receipt arrives and offers to count it toward your plan. You can also record a deposit by hand and mark it confirmed once it shows in Etica.
- **Bank statements and cash.** Import Equity, I&M, SBM or KCB statements as CSV, and add cash spending by hand.
- **Your financial data stays on your phone.** Rill goes online to fetch its own releases from GitHub. Optional app analytics is off by default and can be enabled or disabled in Settings → Privacy. If enabled, Rill sends one report per day when you open the app: the Nairobi date, a random daily code, the app version, a rough install age, and how many payment texts it read or couldn't understand. It sends no account or lasting device ID, transaction, message text, or personal data. If offline, it keeps that day's code locally and retries on a later app open; disabling analytics clears pending codes and stops future reports. Received anonymous daily counts are retained and cannot be linked back to a device. Website visits and download-button clicks are counted separately; clicks do not prove an install. See the [privacy policy](https://rill.kigo.ke/privacy). SMS access is used only to read messages from MPESA and your banks' M-PESA alerts. It keeps the amount, payee, date and fee from each receipt and discards the message text. Export everything as CSV from Settings. Screenshots and the recent-apps preview are blocked by default, and you can turn that off.

If you already use Ziidi or JiPay to save from M-PESA payments, tick **Skip M-PESA payments** in the saving rule so Rill only counts your bank and cash spending.

## Updates

From 0.13.6, Rill reads the latest version from `https://rill.kigo.ke/api/update` and requests each file with `?version=<version>&file=<apk|apk.sha256|notes.txt>`. Version 0.13.5 checks `KigoJomo/rill-releases` directly. Earlier versions check the original repo, where 0.13.6 remains available. It downloads `rill-<version>.apk` and checks it against the published `.sha256`, then confirms with Android that the APK is Rill, is newer, and is signed with the same key as the installed app. Only then does it offer the update. Android's installer shows its own confirmation before anything is installed. `./release` publishes both files.

## Log cash without finding the app

Long-press an empty space on your home screen, open **Widgets**, and add **Rill quick entry**.
Its **Log cash** card goes straight to the entry form, with **Cash** selected. You can
change the account, choose Expense or Income, set the amount, description, date and category,
then tap **Add**. Back or dismissing the form saves nothing. The existing summary widget stays
available separately.

You can also put **Log transaction** beside Wi-Fi and Bluetooth: pull down Quick Settings,
tap its edit/pencil control, and drag Rill's tile into the panel. The tile opens the same form
and asks you to unlock first when the phone is locked. It is an action, not an on/off switch.
The exact widget picker and panel-edit controls depend on your launcher and phone.

## Bank statement CSV

Choose the bank in **Settings › Import a bank statement**. The file needs these columns, in this order. [`samples/bank-statement.csv`](samples/bank-statement.csv) is a synthetic example.

```csv
date,reference,description,amount,kind,fee
2026-11-27,EQ-001,Naivas,-1240.50,expense,0
2026-11-27,EQ-002,Own wallet top-up,-500,transfer,0
```

Use `YYYY-MM-DD` dates and a reference that's unique at that bank. Amounts are KES, with money out negative and money in positive. `kind` and `fee` are optional. Valid kinds are `expense`, `income`, `transfer`, `cash`, `reversal` and `investment`. Tag moves between your own accounts as `transfer` and fund contributions as `investment` so they stay out of spending and the saving rule. Importing the same reference again keeps the existing entry and your edits.

Statements are available from [Equity Online](https://equitygroupholdings.com/ke/pay-send-money/personal/payment-services/online-banking/), [I&M e-statements](https://www.imbankgroup.com/ke/tariff/), [SBM Mfukoni](https://www.sbmbank.co.ke/faqs/category/online-banking?start=0) and [KCB Mobile](https://ke.kcbgroup.com/blog/how-to-use-the-kcb-mobile-banking-app-a-full-guide-for-new-users). Convert them to the format above first.

## How the Etica plan works

The amount in **Savings** is a calculation. Rill doesn't move money. You pay Etica's PayBill 4096483 from M-PESA with your member number as the account number, and approve it with your PIN as usual. A recorded deposit reduces what's ready to invest while Etica settles it. Etica invests deposits on the next business day. Changing the rule recalculates everything since the rule started. [Etica fund factsheet](https://eticacap.com/wp-content/uploads/2026/11/Etica-Unit-Trust-Funds-Fact-Sheet-October-31-2026.pdf) · [Etica MMF key information](https://eticacap.com/wp-content/uploads/2026/05/KIID-Etica-MMF-KES_V2.pdf) · [Etica FAQ](https://eticacap.com/frequently-asked-questionsfaq/)

### Why it doesn't invest automatically

- **Ziidi and JiPay.** Ziidi offers fixed or percentage investing on qualifying M-PESA payments. JiPay advertises percentage auto-saving with Etica as fund manager, but through its own product. Neither is documented to fund an existing direct Etica membership or cover bank accounts. [JiPay](https://jipay.io/privacy-policy) · [CMA licence register](https://licensees.cma.or.ke/licenses/19/)
- **M-PESA APIs.** Safaricom's Daraja M-PESA Express is a merchant collection the customer approves. There's no public personal-wallet event API and no public Etica deposit API. Fully automatic funding would need a licensed partner who can debit with your consent and confirm settlement with Etica. [Safaricom integration guide](https://www.safaricom.co.ke/images/Downloads/Tender_Documents/EOI_Safaricom_M-PESA_Integration_V1_002.pdf) · [KCB Buni](https://buni.kcbgroup.com/faqs/) · [IntaSend payouts](https://developers.intasend.com/guides/send-money/overview/)
- **Bank feeds.** Jenga and I&M publish business integrations, and Mono lists M-PESA, Equity and KCB. No usable personal feed for I&M or SBM was found. [Jenga](https://developer.jengahq.io/guides/go-live/go-live-docs) · [I&M API gateway](https://www.imbankgroup.com/ke/business-solutions/paymentapigateway/) · [Mono coverage](https://docs.mono.co/docs/coverage)

## Build

Needs Java 17 or newer and an Android SDK with platform 35 and build-tools 35.0.0. There's no Gradle. The scripts call the SDK tools directly.

```sh
./test-core
ANDROID_SDK_ROOT=/path/to/android-sdk ./build-apk
```

The APK lands in `dist/rill-<version>.apk`. The first build creates a signing key in `~/.local/share/rill-signing` (override with `RILL_SIGNING_DIR`). Back it up. Android only installs an update over an existing install when it's signed with the same key.

To publish a release, raise `android:versionCode` and `android:versionName` in `android/AndroidManifest.xml` and put the notes in `release-notes.txt` (a one-line summary and up to four short `- ` points: that's what the in-app update sheet shows). When that merges to `main`, GitHub Actions tests, builds, signs with the release key from the repository secrets `RILL_KEYSTORE_B64` and `RILL_KEYSTORE_PASS`, checks the signature is Rill's, and publishes `v<version>` to `KigoJomo/rill-releases` using `RILL_RELEASES_TOKEN` (contents write for that repository only). Without it the workflow leaves a signed artifact for manual publication and flags the missing token. Merges that keep the version only run the tests. `./release` still does the same from your machine.

## Website analytics

The Vercel site counts page visits and download button clicks (and which button), with a separate count for button-triggered browser requests to `/download` carrying the button's one-use ID and a plain count of other `/download` opens such as the QR code. Each visitor's first visit of the day also records the referring site's name, phone type, and the country from Vercel's `x-vercel-ip-country` header. Android auto-updates use the update endpoint; a nightly cron snapshots GitHub's APK download totals so the dashboard can show daily APK downloads. Its daily random ID is stored in browser local storage and rotates each Nairobi day. Preview domains and requests with `?rill_analytics=off` are excluded for QA. Clicks and redirects are not confirmed downloads or installs; Android auto-updates bypass the browser counter. The private dashboard is at `/dashboard` and can be added to a phone's home screen.

The serverless analytics APIs require Upstash Redis REST credentials in `KV_REST_API_URL` and `KV_REST_API_TOKEN` (or `UPSTASH_REDIS_REST_URL` and `UPSTASH_REDIS_REST_TOKEN`). The private dashboard at `/dashboard` signs in through kigo.ke's Clerk instance; only accounts whose Clerk public metadata has `role: "dis_guy"` (the kigo.ke admin) can read it. `RILL_DIGEST_KEY` (24+ random characters) enables `/api/analytics-digest`, a short daily summary for an assistant to fetch with `Authorization: Bearer <key>`. Optional: `CRON_SECRET` protects the nightly snapshot cron, and `GITHUB_TOKEN` raises GitHub's rate limit. Without these settings the APIs fail closed and no counts are recorded or shown. Keys contain daily random visitor/event IDs for deduplication and expire 400 days after the event's Nairobi date. Requests do not persist IP addresses or user agents.

## License

[MIT](LICENSE). See also the [privacy policy](https://rill.kigo.ke/privacy) and [terms](https://rill.kigo.ke/terms). The bundled [Manrope](https://github.com/googlefonts/manrope) font is under the [SIL Open Font License](licenses/Manrope-OFL.txt). Category icons are from [Lucide](https://lucide.dev) under the [ISC licence](licenses/Lucide-ISC.txt). The M-PESA, I&M, SBM, Equity, KCB and Etica logos belong to their owners and are shown only to label their messages.

### Home-screen widgets

Log cash fits one cell and grows to a wider action card. The overview shrinks to a two-column strip, or expands to show the budget/spending amount, money set aside, and one 48dp next-action button: review untagged payments first, otherwise invest when the saving batch is ready, otherwise log cash. A tap on its information opens Budget when planned, or Rill Home otherwise. Early investment remains available in the app.

Three focused widgets resize between one-cell, wider strips and taller detail cards:
- **Today**: spending plus fees since Nairobi midnight; tap to log cash. Internal transfers are excluded and matching transfer echoes do not double-count fees.
- **Budget pace**: the existing safe-per-day calculation, with an over-budget state; tap to open Budget. No budget shows a setup prompt.
- **Set aside**: money waiting for the next investment batch, not a fund balance; tap to open Savings. No rule shows a setup prompt.

The cards reuse Rill's native Grain artwork: blue for budget, blue/lilac for savings, orange for cash entry and a neutral surface for today's spending. Compact cards show a short label and an abbreviated amount; currency and the full amount remain in accessibility descriptions. Wider cards put currency in the header so the number stays dominant. Exact cell sizes depend on the launcher. All follow Settings > Appearance. Existing receipt/plan refreshes update them, and metric widgets request a periodic refresh every 30 minutes (subject to Android scheduling).

Long-press an individual widget and choose the launcher's Reconfigure/Edit option for quiet neutral colours or full amounts on small cards. Each instance keeps its own choices; changing one does not change the others or the app theme. Over-budget warnings remain red. Setup is optional when adding a widget. Medium/tall cards add identifying icons and supporting context; one-cell cards keep only the essentials.
