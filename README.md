# Expense Book

An offline Android app for your expenses, in the same layout as your Excel workbook:
**CarTracker**, **BikeTracker** and **Expenses**.

- **Import a Paytm statement** and payments are sorted automatically by Paytm's tags
  (Food → food, Groceries → Grocery, Shopping → shopping, Medical → Medicine, Travel → travel…)
  and by what you chose before for the same payee.
- **It asks only about unclear payments:** fuel (Car or Bike?), money sent to people, and Miscellaneous.
- **Export to Excel** in your format (the three sheets plus Total Expense) whenever you want.
- **No permissions and no internet.** Everything stays on the phone.

## Install

Open this link on your phone and install the APK:
https://github.com/dipeshsuthar007-cmyk/Sms-Expense-check-/releases/download/latest/ExpenseBook.apk

Android asks to allow installing from your browser the first time. If you installed the older
"Expense Tracker" SMS app, uninstall it; this app replaces it.

## First time

1. **Optional:** ⋮ → **Import my old expense workbook**, and pick your current Excel file.
   This year's CarTracker, BikeTracker and Expenses rows come in. Other tabs aren't read.
2. **Import a Paytm statement:** in Paytm, **Balance & History → Download Statement → Excel**,
   then tap the download notification → **Share → Expense Book**.
   (Or tap **Import Paytm statement** in the app and pick the file.)

## Every few weeks

1. Download a new Paytm statement and share it to Expense Book. Overlapping dates are fine:
   a payment is never imported twice.
2. Open **To sort** and answer the few questions: tick 🚗 Car, 🏍 Bike or 🧾 General, pick what it was for, and tap **Add**,
   or **Skip** it. Your answer is remembered for that payee.
3. Payments already typed into your workbook by hand (same day and amount) are skipped automatically.
   See ⋮ → **Skipped payments** to put one back.

Tap any expense in Car, Bike or General to edit or delete it. **＋ Add expense by hand** covers cash.

## Export and backup

- ⋮ → **Export to Excel** saves `Expenses <year>.xlsx`. Save it to Drive to open in Google Sheets.
- ⋮ → **Back up my data** saves everything to one file. **Before installing an update, back up**,
  then after installing use ⋮ → **Restore from backup**. (Updates may be signed differently, and then
  Android asks you to uninstall the old version first.)

---

Older approaches, kept for reference: [`paytm-import/`](paytm-import/README.md) (a Google Apps Script page)
and the SMS app below (Android blocks its SMS permission when it isn't installed from the Play Store).

## SMS app (old, code removed)

The SMS reading app is in the git history (commit 9a8b7a7). It needed SMS permission, which Android blocks for apps not from the Play Store, and banks are dropping SMS for payments up to ₹500.
