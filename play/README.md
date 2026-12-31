# Rill on Google Play

Everything to paste or upload in [Play Console](https://play.google.com/console), in order.
Checked against Google's help pages on 30 December 2026.

## 1. Create the app

- Name: `Rill: M-PESA spending tracker`
- Language: English (United Kingdom)
- App, Free
- Package name: `ke.kigo.rill`

## 2. Use Rill's own signing key (before any open test or production release)

Google makes a new key for a new app by default. With a different key, nobody who already has Rill could update to the Play version. They would have to uninstall it and lose their records.

1. Open **Play app signing** for the app, then **Change key** > **Provide a copy of your app signing key**.
2. Download the PEPK tool and follow the command shown on that page, with:
   - keystore: `~/.local/share/rill-signing/credentials/release.p12`
   - alias: `rill`
   - password: in the `pass` file beside it
3. Check that the app signing certificate's SHA-256 is exactly:

   `08:47:15:15:3B:9F:5A:7D:87:37:2E:4C:5B:65:F8:85:20:C3:62:59:A5:60:EC:3D:CF:35:5C:BB:52:07:35:1B`

If it differs, stop and don't release.

## 3. Bundle to upload

`rill-play-<version>.aab`, from the release workflow's artifacts on GitHub, or built locally:

```bash
RILL_RELEASE=1 ./build-play
```

A build without `RILL_RELEASE=1` has the daily activity count switched off. Every upload needs a higher version code, so raise `versionCode` in the manifest each time.

## 4. Store listing

**App name** (30 max): `Rill: M-PESA spending tracker`

**Short description** (80 max): `Track M-PESA and bank spending from your payment messages, and set a budget.`

**Full description**:

> Rill records what you spend from your M-PESA and bank messages.
>
> When you pay, Rill reads the payment message and adds the amount, payee and fee to your records. Tap a category to tag it.
>
> • See what you spent this month, and on what
> • Set a monthly budget and see what's left
> • Build a savings batch: add a percentage or a fixed amount from each payment, then move it to your savings or investments yourself
> • Add cash spending by hand
> • Search your payments and export them as a CSV file
>
> Works with messages from M-PESA, Fuliza, M-Shwari, Ziidi, I&M, SBM, Equity, KCB and Etica.
>
> SMS PERMISSION
> Rill needs SMS access to track your spending. It reads messages from M-PESA and the banks above, including when the app is closed. Your payment records are kept on your phone.
>
> Rill is free and has no ads. It isn't affiliated with Safaricom, M-PESA or any bank.
>
> Privacy policy: https://rill.kigo.ke/privacy

- Category: Finance
- Website: `https://rill.kigo.ke`
- Privacy policy: `https://rill.kigo.ke/privacy`
- Contact email: yours to choose. It is shown publicly.
- Icon: [`graphics/icon-512.png`](graphics/icon-512.png)
- Feature graphic: [`graphics/feature-graphic.png`](graphics/feature-graphic.png)
- Phone screenshots, in order: `graphics/phone-1-home.png` to `phone-5-savings.png`. The names and amounts in them are made up.

## 5. SMS permissions declaration

Rill uses `READ_SMS` and `RECEIVE_SMS`. Google allows them for "SMS-based money management", subject to review.

- **Core functionality**: SMS-based money management
- **Description**:

  > Rill is a spending tracker and budget app for people in Kenya who pay with M-PESA and their banks. These services confirm every payment by SMS, and Rill's main feature is turning those messages into a record of spending.
  >
  > RECEIVE_SMS: records a payment when its message arrives, so the user can tag it and see what is left in their budget.
  > READ_SMS: checks the last few days of the inbox for payment messages that were missed, for example while the phone was restarting.
  >
  > Rill only processes messages from a fixed list of official sender names (M-PESA, banks and one investment fund). Message text, amounts, names and balances are never sent off the device. Before the permission request, the app says what it reads, why, and that this also happens when it is closed.

- **Video**: upload [`graphics/sms-demo.mp4`](graphics/sms-demo.mp4) to YouTube as unlisted and paste the link.

## 6. App content forms

**Sign-in details**: no sign-in is needed.

**Notes for the reviewer**:

> Rill records payments from SMS sent by Kenyan payment services, so a test phone without them shows an empty Home screen. The video shows it working. To try the app without messages, tap + on Home to add a cash payment.

**Ads**: no.

**Data safety**:

| Question | Answer |
|---|---|
| Collects or shares user data? | Collects: yes. Shares: no. |
| Encrypted in transit? | Yes |
| Can users ask for deletion? | No. The counts can't be linked to a person, and they expire within 400 days. |
| App activity > App interactions | Collected, optional, for analytics. A once-a-day "Rill was opened" count with the app version. |
| Device or other IDs | Collected, optional, for analytics. A random ID that changes every day. |
| App info and performance > Diagnostics | Collected, optional, for analytics. Only if the user turns on Share diagnostics. |
| Financial info, Messages | Not collected. They are read and kept on the phone. |

**Financial features**: Rill has no loans, payments, transfers, trading or accounts. Choose **Other** and write `Personal spending tracker and budget`. If the form refuses that, use "My app doesn't provide any financial features".

**Target audience**: 18 and over. **News app**: no. **Government app**: no. **Health**: none.

**Content rating**: Utility. Answer no to every question about violence, sex, gambling, drugs and user-to-user contact.

**Countries**: Kenya.

## 7. Release order

1. **Internal testing** with your own phone, with the website version of Rill installed. Open the test link, tap Update and check that your transactions are still there. This is the test that matters most.
2. **Closed testing**. Personal accounts created after 13 November 2023 need at least 12 testers opted in for 14 days in a row before they can ask for production.
3. **Production**, Kenya.
4. Check that https://play.google.com/store/apps/details?id=ke.kigo.rill opens for someone who isn't a tester.
5. Set `site/play.json` to `{ "live": true }` and merge. The website switches to Google Play, and people on 0.15.0 or newer are offered the move.

Keep publishing the website APK after that: people on older versions reach 0.15.0 through it, and phones without the Play Store depend on it.

## Sources

- [SMS and Call Log permissions](https://support.google.com/googleplay/android-developer/answer/10208820)
- [Play app signing](https://support.google.com/googleplay/android-developer/answer/9842756)
- [Testing rules for new personal accounts](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Personal or organisation account](https://support.google.com/googleplay/android-developer/answer/13634885)
- [Prominent disclosure](https://support.google.com/googleplay/android-developer/answer/10144311)
- [Financial features declaration](https://support.google.com/googleplay/android-developer/answer/13849271)
- [Target API level](https://support.google.com/googleplay/android-developer/answer/11926878)
