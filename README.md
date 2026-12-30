# Rill

Rill is an Android app that records your M-PESA and bank payments, sorts your spending, and adds up a little from each payment for your savings or investments.

Pay for a KSh 100 matatu ride as usual. Tap **Show receipt** on the bottom card to show the conductor your fare, or tag it first. With the 10% rule, tagging it **Transport** adds KSh 10 to your batch. When your batch reaches its target, Rill gives you the PayBill details to move it.

<p>
<img src="docs/home.png" width="240" alt="Home screen: money spent this month, what's left of the budget, the batch and recent transactions">
<img src="docs/analytics.png" width="240" alt="Analytics screen with a donut chart of spending by category">
<img src="docs/savings.png" width="240" alt="Savings screen with the amount in the batch and past moves">
<img src="docs/tag.png" width="240" alt="Tagging a payment to Mary Wanjiku: category chips save in one tap">
<img src="docs/settings.png" width="240" alt="Settings: seven sections in three groups, each with a short summary">
<img src="docs/budget.png" width="240" alt="Budget screen: what's left to spend this month, by category">
</p>
<p>
<img src="docs/check-in.png" width="540" alt="A popup over the home screen asking what a KSh 650 payment to Mama Njeri Kiosk was for, with category chips">
</p>

## Appearance

Rill is dark, with grainy blue and orange cards. Light mode is switched off for now: its colours are still in the code, and `Palette.CHOICE` brings it and its setting back.

## Install

1. On your phone, [download Rill](https://rill.kigo.ke/download).
2. Open the file and allow your browser or file manager to install apps when Android asks.
3. Open Rill and follow the setup:
   - **Let Rill read your M-PESA messages.** Allow SMS access. Android 15 and newer block this for apps installed from a file. If that happens, Rill takes you to **App info**: tap **⋮ › Allow restricted settings**, come back, and it asks again.
   - **Pop up after you pay.** Find Rill in the **Display over other apps** list and turn it on, so it can pop up after a payment. Rill skips this on Android Go phones, which don't allow it.
   - **Get reminders and updates.** Allow notifications to hear when your batch is ready, how your budget went and when a new version is ready. You can say no.

   Rill records payments from then on. Tap **Plan your savings** to choose what each payment adds to your batch: a percentage, and the most from one payment. Rill only keeps count; you save or invest the money yourself. Or tap **Later** to go to Home. Next, you can set a monthly budget one category at a time. Anything you skip waits under the bell on Home. The full saving rule is in **Settings › Savings**.
4. In **Settings › Savings**, add your Etica member number, including its suffix.

Requires Android 13 or newer. See [Updates](#updates) for how new versions arrive.

## What it does

- **Captures M-PESA receipts the moment they arrive**, even when Rill is closed. Rill also re-checks the last few days of your inbox when it changes, when you open Rill, after a reboot and every 15 minutes, and falls back to your SMS app's notifications. Each payment is saved once. Paybill, Buy Goods, Send Money, airtime, withdrawals, deposits, reversals and M-Shwari/bank transfers are recognized. Known merchants are categorized on their own.
- **Show a payment without showing your balance.** Tap **Show receipt** on the payment card, in a payment notification or in transaction details. The full screen shows the provider, reference, amount, recipient and Nairobi date and time. If the bank omitted the time, Rill labels the SMS arrival time. Tap **Done** to leave. The receipt stays on the selected payment even if a new message arrives. Android can still show incoming SMS banners over it. Let those clear before you turn the screen around.
- **Find the last receipt.** Add the **Last receipt** home-screen widget or the Quick Settings tile. Both open the most recent eligible payment. Check the date and payee, especially if the latest payment had no usable reference. A receipt is a summary of a payment message. The recipient should confirm payment on their own account. Manually added transactions, CSV entries, synthetic references and recognised reversals are excluded.
- **One card after a payment.** Tag a payment or show its receipt first. The same bottom card confirms your category. Tap it to change the category, swipe down to dismiss, or tap the bell on Home later. If the card closes before you answer, a silent notification keeps the question. Known merchants get a compact card. If popups are off or the phone is locked, Rill uses a notification instead. **Settings › Payments & alerts › Important notices only** hides routine confirmations.
- **Quiet updates.** Incoming money, matched transfers between your accounts, Fuliza borrowing and repayments, and savings contributions are recorded silently. A reversal gets a notification. Rill waits at least five minutes before the first batch-ready reminder and checks that the money is still waiting.
- **22 built-in categories** for everyday Kenyan spending (Fuel, Rent, Loans, Betting, Giving, Subscriptions and more), with payee rules that fill them in. Add your own with a colour from the tagging sheet or Settings › Categories.
- **Supported institutions, read completely.** Rill reads M-PESA (with Fuliza, M-Shwari and Ziidi), I&M, SBM, Equity and Etica by their official sender names, and only those, so a "bank alert" from a phone number or a look-alike name is ignored. Every kind of message each one sends is recognised: card purchases (in KES, dollars or euros, with the exact shillings worked out from the card balance where the bank gives it), declines and reversals, transfers to and from M-PESA, PesaLink, Airtel Money, PayBill and till payments from the bank, cash deposits, loans and repayments, and Etica and Ziidi deposits and withdrawals. KCB transfers to M-PESA are read too; full KCB support is coming. Settings › Supported banks shows what Rill has read from each, and lists any message from them it couldn't read (numbers hidden) so it can be copied to the developer.
- **Bank payments.** A bank SMS naming a recipient counts as spending unless the name matches yours or a matching receipt shows the money arrived in your account. A late match updates unreviewed payments automatically. For a missed match, open the payment and tap **To my own account**. A number alone stays pending for review.
- **Each shilling counted once.** The same money often arrives as two or three messages: a bank's alert, the bank's note to the receiver, and M-PESA's receipt. Rill links them by reference, so a move between your own accounts counts once and never as income or spending. When M-PESA only says "Equity Paybill Account" or "Equity Bulk Account", the bank's own message names the real shop or sender. PesaLink between your own banks is paired by amount and time. Rill learns your name from your banks' messages, so a transfer to yourself at another bank is recognised as yours.
- **Loans and investments kept apart from spending.** Fuliza, Hustler Fund and bank loans count as money borrowed and their repayments as debt paid back, so only their fees count as spending. Money taken out of Etica or Ziidi counts as a withdrawal, not income, and comes off what you've invested.
- **Your investment platform.** Etica (PayBill 4096483, or its bank account) or Ziidi (from the M-PESA app). Invest a batch with every detail ready to copy, then record the deposit. Payments that carry your member number count as investments, not spending.
- **PayBill payments are named by their account**, so two KPLC meters or two rent accounts are separate payees.
- **Budget.** Plan each month (or a payday cycle, a week, two weeks or any length you choose) the way that makes saving happen: what's coming in, what goes to savings and investing first, then a job for the rest by category. Rill fills in a first plan from what you usually spend and keeps a running count of what still needs a job. A category can be broken down into the expenses you expect in it, like Internet and Electricity in Bills, and then it's their total; each one ticks off when a matching payment comes in. A category can also take in another, like Fuel in Transport, so that spending counts there. As the period goes on, the Budget tab shows what's left to spend, and each category against the days gone. Rent and other once-a-period bills count as paid, not overspent. Spending with no budget shows under **Not planned**, and the savings goal fills from your actual deposits. When a period ends, a notification sums up how it went, and the tab keeps a period-by-period chart and your streak of periods within plan. Changing the plan applies from that period on, so earlier periods keep the plan they were judged by.
- **Shows where your money went**: money out or money in for a month, as a ring and a short list by category or payer. Tap one to see only its payments, tap the month to pick another, and search every payment by name, amount, bank or code.
- **Forgiving.** Tagging, deleting and forgetting a payee all have **Undo**.
- **Reminds you when a batch is ready.** Rill reminds you every 3 days until you move it. Change how often in Settings › Savings, or turn it off.
- **A home-screen widget** shows this month's spending, payments to tag and what's ready for Etica, with buttons to tag or move it.
- **Sets money aside for Etica** by percentage or fixed amount, with a per-payment cap. When the batch is ready it shows the PayBill (4096483), your member number and the amount, each with a copy button, and opens M-PESA.
- **Recognizes your Etica deposit** when M-PESA's receipt arrives and offers to count it toward your plan. You can also record a deposit by hand and mark it confirmed once it shows in Etica.
- **Bank statements and cash.** Import Equity, I&M, SBM or KCB statements as CSV, and add cash spending by hand.
- **Your financial data stays on your phone.** The build from the website goes online to fetch its own releases. Release builds send the Nairobi date, a fresh random daily ID and the app version once per active day by default. Settings → Privacy → Daily activity disables reporting and clears pending retries. Explicit opt-outs are preserved. Share diagnostics adds coarse install age and message counts only with opt-in. Daily IDs and counts expire within 400 days. Website visits and download-button clicks are counted separately; clicks do not prove an install. See the [privacy policy](https://rill.kigo.ke/privacy). SMS access is used only to read messages from MPESA and your banks' M-PESA alerts. It keeps the amount, payee, date and fee from each receipt and discards the message text. Export everything as CSV from Settings. Screenshots and the recent-apps preview are blocked by default, and you can turn that off.

If you already use Ziidi or JiPay to save from M-PESA payments, tick **Skip M-PESA payments** in the batch rule so Rill only counts your bank and cash spending.

## Updates

There are two builds of the same app, with the same package name and signing key:

- **Website** (`./build-apk`): updates itself from `rill.kigo.ke`.
- **Google Play** (`./build-play`): no updater and no install permission; Google Play updates it. Its version code is the manifest's plus 1000, so it always installs over the website build and keeps everything.

`site/play.json` is the switch between them. While it says `{ "live": false }`, website installs keep updating as below and the site offers the APK. Once Rill is public on Google Play, set it to `true`: the site and `/download` point to Google Play, and website installs offer **Switch**, which opens Rill's Play page to tap **Update** once. Phones without the Play Store keep updating from the website. Older versions first update to the latest website build, so keep publishing it. See [`play/`](play/README.md) for the store listing and release steps.

From 0.13.6, the website build reads the latest version from `https://rill.kigo.ke/api/update` and requests each file with `?version=<version>&file=<apk|apk.sha256|notes.txt>`. Version 0.13.5 checks `KigoJomo/rill-releases` directly. Earlier versions check the original repo, where 0.13.6 remains available. It downloads `rill-<version>.apk` and checks it against the published `.sha256`, then confirms with Android that the APK is Rill, is newer, and is signed with the same key as the installed app. Only then does it offer the update. Android's installer shows its own confirmation before anything is installed. `./release` publishes both files.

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

Choose the bank in **Settings › Import & export › Import a bank statement**. The file needs these columns, in this order. [`samples/bank-statement.csv`](samples/bank-statement.csv) is a synthetic example.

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

Needs Java 17 or newer and an Android SDK with platform 36 and build-tools 35.0.0. `./build-play` also needs [bundletool](https://github.com/google/bundletool/releases) (set `BUNDLETOOL` to its jar). There's no Gradle. The scripts call the SDK tools directly.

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

Two focused widgets resize between one-cell, wider strips and taller detail cards:
- **Today**: spending plus fees since Nairobi midnight; tap to log cash. Internal transfers are excluded and matching transfer echoes do not double-count fees.
- **Batch**: what your payments have added to the next batch, not a fund balance; tap to open Savings. No rule shows a setup prompt.

The cards reuse Rill's native Grain artwork: blue for budget, blue/lilac for savings, orange for cash entry and a neutral surface for today's spending. Compact cards show a short label and an abbreviated amount; currency and the full amount remain in accessibility descriptions. Wider cards put currency in the header so the number stays dominant. Exact cell sizes depend on the launcher. Existing receipt/plan refreshes update them, and metric widgets request a periodic refresh every 30 minutes (subject to Android scheduling).

Long-press an individual widget and choose the launcher's Reconfigure/Edit option for quiet neutral colours or full amounts on small cards. Each instance keeps its own choices; changing one does not change the others or the app theme. Over-budget warnings remain red. Setup is optional when adding a widget. Medium/tall cards add identifying icons and supporting context; one-cell cards keep only the essentials.
