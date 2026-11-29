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

## Install

1. On your phone, open the [latest release](https://github.com/KigoJomo/rill/releases/latest) and download `rill-<version>.apk`.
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
- **Reads your past M-PESA messages** when you ask (Add › Import past M-PESA messages), turns them into transactions and categorizes what it can. Only messages from MPESA are read, and their text isn't kept.
- **22 built-in categories** for everyday Kenyan spending (Fuel, Rent, Loans, Betting, Giving, Subscriptions and more), with payee rules that fill them in. Add your own with a colour from the tagging sheet or Settings › Categories.
- **Bank alerts.** Rill reads Equity, I&M, SBM and KCB alerts for money sent to M-PESA, live and in the SMS import, and lines each one up with M-PESA's own receipt so the move counts once and never as income. Manage your banks in Settings › Your banks.
- **Your investment platform.** Etica comes set up; add others (any money market fund or similar) with their PayBill and, optionally, their bank collection account. Invest a batch by **M-PESA PayBill** or **Bank transfer**, with every detail ready to copy, then record the deposit. Payments that carry your member number count as investments, not spending.
- **PayBill payments are named by their account**, so two KPLC meters or two rent accounts are separate payees.
- **Shows where your money went**: cash flow for the month (in, out, net, fees, money moved between accounts), the last six months side by side, and a breakdown by category or payer with each one's change on last month. Top payees and accounts are listed too. Tap anything to filter the list, tap the month to pick another, and search payees. Each day in the list shows its total.
- **Forgiving.** Tagging, deleting and forgetting a payee all have **Undo**.
- **Reminds you to invest.** When a batch is ready and not yet invested, Rill reminds you every 3 days until you invest. Change how often in Savings, or turn it off.
- **A home-screen widget** shows this month's spending, payments to tag and what's ready for Etica, with buttons to tag or invest.
- **Sets money aside for Etica** by percentage, fixed amount or round-up, with a per-payment cap. When the batch is ready it shows the PayBill (4096483), your member number and the amount, each with a copy button, and opens M-PESA.
- **Recognizes your Etica deposit** when M-PESA's receipt arrives and offers to count it toward your plan. You can also record a deposit by hand and mark it confirmed once it shows in Etica.
- **Bank statements and cash.** Import Equity, I&M, SBM or KCB statements as CSV, and add cash spending by hand.
- **Your data stays on your phone.** Rill only goes online to fetch its own releases from GitHub, and that's all its internet permission is used for. SMS access is used only to read messages from MPESA and your banks' M-PESA alerts. It keeps the amount, payee, date and fee from each receipt and discards the message text. Export everything as CSV from Settings. Screenshots and the recent-apps preview are blocked by default, and you can turn that off.

If you already use Ziidi or JiPay to save from M-PESA payments, tick **Skip M-PESA payments** in the saving rule so Rill only counts your bank and cash spending.

## Updates

Rill reads `releases/latest` from the GitHub API. It downloads `rill-<version>.apk` and checks it against the published `.sha256`, then confirms with Android that the APK is Rill, is newer, and is signed with the same key as the installed app. Only then does it offer the update. Android's installer shows its own confirmation before anything is installed. `./release` publishes both files.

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

To publish a release, raise `android:versionCode` and `android:versionName` in `android/AndroidManifest.xml` and put the notes in `release-notes.txt` (a one-line summary and up to four short `- ` points: that's what the in-app update sheet shows). When that merges to `main`, GitHub Actions tests, builds, signs with the release key from the repository secrets `RILL_KEYSTORE_B64` and `RILL_KEYSTORE_PASS`, checks the signature is Rill's, and publishes `v<version>` with the APK. Merges that keep the version only run the tests. `./release` still does the same from your machine.

## License

[MIT](LICENSE). See also the [privacy policy](https://rill.kigo.ke/privacy) and [terms](https://rill.kigo.ke/terms). The bundled [Manrope](https://github.com/googlefonts/manrope) font is under the [SIL Open Font License](licenses/Manrope-OFL.txt).
