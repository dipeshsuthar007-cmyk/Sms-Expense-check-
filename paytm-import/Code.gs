/**
 * Paytm → Expenses: import a Paytm UPI statement and sort each payment into
 * CarTracker, BikeTracker or Expenses.
 *
 * Only these three sheets are ever written to. Every other sheet is never touched.
 *
 * Setup (once): in your Google Sheet open Extensions → Apps Script.
 *   1. Replace everything in Code.gs with this file.
 *   2. Click + next to Files → HTML, name it  Index  and paste Index.html into it.
 *   3. Deploy → New deployment → Web app. Execute as: Me. Who has access: Only myself.
 *   4. Open the Web app link on your phone and add it to your home screen.
 */

// Column numbers (A=1, B=2, ...). Day goes in A and Month in B in all three sheets.
const SHEETS = {
  CarTracker:  { amount: 3, category: 5, note: 6 },              // D (Odometer) is left blank
  BikeTracker: { amount: 3, category: 4, note: 5 },
  Expenses:    { amount: 3, category: 4, note: 5, lastRow: 500 }, // the total in C502 sums C2:C500
};

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July',
  'August', 'September', 'October', 'November', 'December'];

/** How many rows at the bottom of each sheet are checked for "already added?" matches. */
const RECENT_ROWS = 200;

function doGet() {
  return HtmlService.createHtmlOutputFromFile('Index')
    .setTitle('Paytm → Expenses')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1');
}

/**
 * What the page needs after reading a statement: which payments were already handled,
 * the sheet and category used last time for each payee, and recent rows for the duplicate check.
 */
function getState() {
  const all = PropertiesService.getScriptProperties().getProperties();
  const done = {};
  const payees = {};
  Object.keys(all).forEach(function (k) {
    if (k.indexOf('ref_') === 0) done[k.slice(4)] = all[k];
    else if (k.indexOf('payee_') === 0) {
      try { payees[k.slice(6)] = JSON.parse(all[k]); } catch (e) { /* ignore bad entry */ }
    }
  });
  return {
    done: done,
    payees: payees,
    existing: recentRows_(),
    book: SpreadsheetApp.getActiveSpreadsheet().getName(),
  };
}

/** Recent rows of the three sheets as {sheet, row, day, month, amount}. */
function recentRows_() {
  const book = SpreadsheetApp.getActiveSpreadsheet();
  const out = [];
  Object.keys(SHEETS).forEach(function (name) {
    const sheet = book.getSheetByName(name);
    if (!sheet) return;
    const cfg = SHEETS[name];
    const last = nextRow_(sheet, cfg) - 1;   // last row with an amount (Expenses has empty rows above its Total)
    if (last < 2) return;
    const first = Math.max(2, last - RECENT_ROWS + 1);
    const values = sheet.getRange(first, 1, last - first + 1, cfg.amount).getValues();
    values.forEach(function (v, i) {
      const amount = Number(v[cfg.amount - 1]);
      if (!amount) return;
      out.push({ sheet: name, row: first + i, day: dayOf_(v[0]), month: String(v[1]).trim(), amount: amount });
    });
  });
  return out;
}

/** The day number from a cell that may hold 12, a date, or text like "22/01/2026". */
function dayOf_(v) {
  if (v instanceof Date) return v.getDate();
  if (typeof v === 'number') return Math.round(v);
  const m = String(v).match(/^\s*(\d{1,2})/);
  return m ? Number(m[1]) : 0;
}

/**
 * Adds the chosen payments and remembers every handled one.
 * items: [{ref, sheet, day, month, amount, category, note, payee}], oldest first.
 * skips: [ref, ...]
 */
function addPayments(items, skips) {
  const book = SpreadsheetApp.getActiveSpreadsheet();
  const props = PropertiesService.getScriptProperties();
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const added = {};
    const errors = [];
    const next = {};   // sheet name -> next free row
    const newProps = {};

    items.forEach(function (it) {
      const cfg = SHEETS[it.sheet];
      if (!cfg) { errors.push('Not allowed to write to ' + it.sheet); return; }
      if (it.ref && props.getProperty('ref_' + it.ref)) return;   // already handled earlier
      const sheet = book.getSheetByName(it.sheet);
      if (!sheet) { errors.push('Sheet not found: ' + it.sheet); return; }
      if (MONTHS.indexOf(it.month) < 0) { errors.push('Bad month for ' + it.payee); return; }

      if (!next[it.sheet]) next[it.sheet] = nextRow_(sheet, cfg);
      const row = next[it.sheet];
      if (cfg.lastRow && row > cfg.lastRow) {
        errors.push(it.sheet + ' is full up to row ' + cfg.lastRow + ' (above the Total row). Insert more rows first.');
        return;
      }

      const values = [];
      for (let c = 1; c <= cfg.note; c++) values.push('');
      values[0] = Number(it.day);
      values[1] = it.month;
      values[cfg.amount - 1] = Number(it.amount);
      values[cfg.category - 1] = String(it.category || '');
      values[cfg.note - 1] = String(it.note || '');
      sheet.getRange(row, 1, 1, cfg.note).setValues([values]);
      next[it.sheet] = row + 1;

      added[it.sheet] = (added[it.sheet] || 0) + 1;
      if (it.ref) newProps['ref_' + it.ref] = it.sheet + ':' + row;
      if (it.payee) {
        newProps['payee_' + payeeKey_(it.payee)] = JSON.stringify({ sheet: it.sheet, category: it.category });
      }
    });

    (skips || []).forEach(function (ref) { if (ref) newProps['ref_' + ref] = 'skip'; });
    props.setProperties(newProps);
    return { added: added, skipped: (skips || []).length, errors: errors };
  } finally {
    lock.releaseLock();
  }
}

/** Puts a handled payment back on the list (for a mistake). Does not delete the sheet row. */
function forgetPayment(ref) {
  PropertiesService.getScriptProperties().deleteProperty('ref_' + ref);
  return true;
}

function payeeKey_(name) {
  return String(name).trim().toLowerCase().replace(/\s+/g, ' ').slice(0, 80);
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
