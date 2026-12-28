# Expense Book

An offline Android app for your expenses, in the same layout as your Excel workbook:
**CarTracker**, **BikeTracker** and **Expenses**.

- **Import a Paytm statement** and payments are sorted automatically: by your earlier answers,
  by about 280 known shops and apps (Swiggy, Zepto, DMart, Uber, IRCTC, Airtel, Torrent Power, FASTag…),
  (Food → food, Groceries → Grocery, Shopping → shopping, Medical → Medicine, Travel → travel…)
  and by Paytm's tags.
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
   a payment is never imported twice (it's recognised by its UPI reference).
2. Open **To sort**. It asks one question at a time, e.g. *"Fuel at Kripa Petroleum. Car or bike?"*,
   with one-tap answers (🚗 Car · CNG, 🏍 Bike · Petrol…), **Skip**, or **Something else** for every category.
   One answer can cover all payments to the same payee. **↶ Undo** fixes a wrong tap, **Later** comes back to it.
   Your answer is remembered for that payee, and your most used categories show first (⭐ Your usual).
3. Payments already typed into your workbook by hand (same day and amount) are skipped automatically.
   See ⋮ → **Skipped payments** to put one back.

Tap any expense in Car, Bike or General to edit or delete it, or search them. **＋ Add expense by hand** covers cash;
these are counted in every total and export. **Summary** shows this month against last month, each month of the year,
and where the money went. ⋮ → **Help & tips** explains everything in the app.

## Importing Excel again

⋮ → **Import Excel** takes your workbook or a file exported from this app. Rows already in the app
(same sheet, date and amount) are skipped and only new rows are added; nothing is removed. So importing
the same or an overlapping file again is safe. The year is read from the file name when it has one.

## 📝 Notes

Blank sheets for personal notes, in a grid like Excel (A, B, C… and row numbers), kept apart from your
expenses and never added to any total. Start blank or from a template (to-do list, shopping list,
vehicle service log, money lent & borrowed, contacts, documents & renewals). Tap a cell to type,
**＋ Add row** / **＋ Column**, long-press a row number or column letter to insert or delete.
⋮ on a sheet saves it as its own Excel file, and **Open an Excel file** turns any Excel file into notes.
Notes are included in the backup.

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
