/**
 * Expense Tracker: receives payments from the Android app and adds them as new rows.
 *
 * Only these three sheets are ever written to: CarTracker, BikeTracker, Expenses.
 * Every other sheet (Income, Money Given, Total Expense, House, ...) is never touched.
 *
 * Setup: paste this into Extensions → Apps Script of your Google Sheet, change SECRET,
 * then Deploy → New deployment → Web app (Execute as: Me, Who has access: Anyone).
 */

// Change this to your own password, and type the same text into the app.
const SECRET = 'CHANGE-ME-to-something-only-you-know';

// Column numbers (A=1, B=2, ...) in each sheet. Day goes in A and Month in B in all three.
const SHEETS = {
  CarTracker:  { amount: 3, category: 5, note: 6 },              // D (Odometer) is left blank
  BikeTracker: { amount: 3, category: 4, note: 5 },
  Expenses:    { amount: 3, category: 4, note: 5, lastRow: 500 }, // the total in C502 sums C2:C500
};

function doPost(e) {
  let result;
  try {
    result = handle_(JSON.parse(e.postData.contents));
  } catch (err) {
    result = { ok: false, error: String(err && err.message || err) };
  }
  return ContentService.createTextOutput(JSON.stringify(result))
    .setMimeType(ContentService.MimeType.JSON);
}

function handle_(d) {
  if (d.secret !== SECRET) return { ok: false, error: 'Wrong secret key. It must match SECRET in the script.' };
  const book = SpreadsheetApp.getActiveSpreadsheet();
  if (d.action === 'ping') return { ok: true, name: book.getName() };
  if (d.action !== 'add') return { ok: false, error: 'Unknown action' };

  const cfg = SHEETS[d.sheet];
  if (!cfg) return { ok: false, error: 'Not allowed to write to sheet: ' + d.sheet };
  const sheet = book.getSheetByName(d.sheet);
  if (!sheet) return { ok: false, error: 'Sheet not found: ' + d.sheet };

  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    // The same payment is never added twice, even if the app retries.
    const props = PropertiesService.getScriptProperties();
    const seen = d.id ? props.getProperty('id_' + d.id) : null;
    if (seen) return { ok: true, duplicate: true, row: Number(seen) };

    const row = nextRow_(sheet, cfg);
    if (cfg.lastRow && row > cfg.lastRow) {
      return { ok: false, error: d.sheet + ' is full up to row ' + cfg.lastRow + ' (above the Total row). Insert more rows first.' };
    }

    sheet.getRange(row, 1).setValue(Number(d.day));
    sheet.getRange(row, 2).setValue(String(d.month));
    sheet.getRange(row, cfg.amount).setValue(Number(d.amount));
    sheet.getRange(row, cfg.category).setValue(String(d.category || ''));
    if (d.note) sheet.getRange(row, cfg.note).setValue(String(d.note));

    if (d.id) props.setProperty('id_' + d.id, String(row));
    return { ok: true, row: row };
  } finally {
    lock.releaseLock();
  }
}

/**
 * The row just below the last filled Amount cell. Rows that only have a Month typed in
 * (like the pre-filled "September" rows in BikeTracker) are written over; earlier rows are
 * never changed, and the Total row in Expenses is never reached.
 */
function nextRow_(sheet, cfg) {
  const limit = cfg.lastRow || Math.max(sheet.getLastRow(), 2);
  const values = sheet.getRange(2, cfg.amount, limit - 1, 1).getValues();
  for (let i = values.length - 1; i >= 0; i--) {
    if (values[i][0] !== '' && values[i][0] !== null) return i + 3;
  }
  return 2;
}

/** Run this once from the editor (select testSetup ▸ Run) to check the sheet names. */
function testSetup() {
  const book = SpreadsheetApp.getActiveSpreadsheet();
  Object.keys(SHEETS).forEach(function (name) {
    const sheet = book.getSheetByName(name);
    Logger.log(name + ': ' + (sheet ? 'found, next row ' + nextRow_(sheet, SHEETS[name]) : 'NOT FOUND'));
  });
}
