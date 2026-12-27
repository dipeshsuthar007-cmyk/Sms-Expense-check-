# Paytm → Expenses

A page inside your own Google Sheet. You pick a Paytm statement, tick where each payment goes,
and it adds the rows to **CarTracker**, **BikeTracker** or **Expenses**.
No app to install and no SMS permission. Other sheets are never touched.

## One-time setup (about 10 minutes)

The Apps Script editor needs a computer, or Chrome on your phone with **⋮ → Desktop site** turned on.

1. Open your Google Sheet and click **Extensions → Apps Script**.
2. **Code.gs**: delete everything in it and paste in all of [`Code.gs`](Code.gs).
   (If you pasted the older script for the Android app, replace it; that one isn't needed any more.)
3. Click **+** next to *Files* → **HTML**, and name it exactly `Index`.
   Delete what's in it and paste in all of [`Index.html`](Index.html).
4. Click 💾 **Save**.
5. Optional check: pick `testSetup` in the function list at the top and click **Run**. Allow access when asked.
   The log should say all three sheets were found, with the next row for each.
6. Click **Deploy → New deployment** → ⚙ **Web app**:
   - Execute as: **Me**
   - Who has access: **Only myself**
   - Click **Deploy** → **Authorize access**. Google warns "Google hasn't verified this app" because
     you wrote it yourself: tap **Advanced → Go to … (unsafe)** → **Allow**.
7. Copy the **Web app** link (ends in `/exec`). Open it in Chrome on your phone, signed in to the same
   Google account, then **⋮ → Add to Home screen**.

"Only myself" means nobody else can open the page, even with the link.

## Every few weeks

1. In Paytm: **Balance & History → Download Statement → Excel**.
   The file lands in Paytm's own folder, so tap the download notification → **Share → Drive** to save a copy.
2. Open **Paytm → Expenses** from your home screen and tap **Choose Paytm statement**.
   In the file picker, open **Drive** (☰ menu) and pick the statement.
3. For each payment:
   - **1. Which sheet?** 🚗 Car, 🏍 Bike, 🧾 General, or Skip.
   - **2. What for?** pick from the list, or **✏️ Type my own…**. Fuel picks CNG for Car and Petrol for Bike.
   - Change the note if you like. It starts as the name you paid.
4. Tap **Add**. Payments you didn't sort stay for next time.

Many payments come pre-filled from Paytm's own tags (Food → food, Groceries → Grocery, Medical → Medicine…)
or from what you chose last time for the same payee. Check them before you tap Add.
Money transfers to people aren't pre-filled. You decide those.

### Good to know
- **Overlapping statements are fine.** Every payment is remembered by its UPI reference number,
  so one you added or skipped never shows again.
- **⚠ Maybe already added** means a row in the sheet has the same day, month and amount, for example one you
  typed by hand. Tap **Skip** if it's the same payment. Those are never pre-ticked.
- Money received is ignored, and so are self transfers.
- Paytm's statement doesn't include Paytm Wallet payments or payments you hid in Paytm.
- Expenses fills up to row 500 (the Total is in row 502). When it's full, the page tells you to insert rows.
