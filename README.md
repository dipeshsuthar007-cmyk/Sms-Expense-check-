# SMS Expense Tracker

**Use [`paytm-import/`](paytm-import/README.md).** It imports your Paytm statement into the Google Sheet:
no app to install, and it includes payments under ₹500 that banks no longer send SMS for.

The Android app below is kept for reference. Android blocks its SMS permission on many phones when it isn't
installed from the Play Store.

---

## Android app (old)

An Android app that reads your bank SMS, lists each payment, and lets you tick where it goes:
**Car → CarTracker**, **Bike → BikeTracker**, **General → Expenses** in your Google Sheet.
No other sheet is ever touched, and old rows are never changed.

### Setup (about 10 minutes, one time)

### Step 1: Connect the Google Sheet

1. Open your Google Sheet on a computer (or "Desktop site" in Chrome on your phone).
2. Click **Extensions → Apps Script**.
3. Delete what is in the editor, then paste all of [`apps-script/Code.gs`](apps-script/Code.gs).
4. On line 12, change `CHANGE-ME-to-something-only-you-know` to your own secret word, e.g. `rupee-tracker-4821`.
5. Click 💾 **Save**.
6. Optional check: pick `testSetup` in the function list at the top, click **Run**, and allow access.
   The log should say all three sheets are found.
7. Click **Deploy → New deployment** → ⚙ **Web app**:
   - Execute as: **Me**
   - Who has access: **Anyone**
   - Click **Deploy**, then **Authorize access** and allow it. Google shows a warning
     ("Google hasn't verified this app") because you wrote the script yourself. Click **Advanced → Go to … (unsafe)**.
8. Copy the **Web app URL** (it ends in `/exec`).

"Anyone" only means the link works without a Google login. Nothing is written without your secret word.

### Step 2: Install the app

1. Download `ExpenseTracker.apk` to your phone and open it.
2. If asked, allow **Install unknown apps** for your browser or Files app.
3. If Play Protect warns about an unknown app, tap **More details → Install anyway**.
4. Open **Expense Tracker** and allow **SMS** and **Notifications**.
   - On Android 13+, if SMS permission is greyed out: Settings → Apps → Expense Tracker →
     ⋮ (top right) → **Allow restricted settings**, then grant SMS.
5. Tap **Set up** (or menu ⋮ → Google Sheet link), paste the Web app URL and your secret word,
   then tap **Test**. You should see "✓ Connected to …". Tap **Save**.

### Using it

- Each bank debit SMS becomes a card under **To sort**, and you get a notification.
- **1. Which sheet?** tick 🚗 Car, 🏍 Bike or 🧾 General.
- **2. What for?** choose from the dropdown (Petrol, CNG, Toll… / food, shopping, taxi…)
  or pick **✏️ Type my own…**.
- Optional **Note**: prefilled with who you paid; change it or clear it.
- Tap **Add to sheet**, or tick several and tap **Add all ticked to sheet**.
- Not an expense? Tap **Skip**. You can move it back from the Skipped tab.
- The app remembers your choice per payee. Next time the same payee shows up already ticked,
  and the notification has an **Add as Car · CNG** button.

What gets written: Day (column A), Month (B), Amount (C), Category, Notes.
Odometer stays empty. A payment is never added twice.

Only messages from the day you install are picked up. For earlier ones: menu ⋮ → **Load older messages**.

#### Messages that are ignored on purpose
Credits, OTPs, "amount blocked / UPI mandate", credit-card bill generated / due, payments to CRED or
credit-card bill payments (the card spends were already counted), refunds, failed or declined payments,
and messages from personal phone numbers.

### Building

`gradle assembleRelease` (needs the Android SDK, platform 34). On GitHub, the
**Build APK** workflow builds it on every push to `main`; download it from the run's Artifacts.
