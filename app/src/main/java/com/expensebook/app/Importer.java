package com.expensebook.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The sorting rules, the Paytm statement reader, the old-workbook reader and the Excel export.
 * Plain Java (no Android), so it can be tested on a computer.
 */
public final class Importer {
    private Importer() {}

    /** Remembered choice for a payee: "sheet|category". */
    public static String payeeKey(String payee) {
        return payee == null ? "" : payee.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    // ================================================================ rules

    /** What Paytm's tag tells us. Null sheet means: ask the user, with this reason. */
    static String[] ruleForTag(String tag) {
        String t = tag.toLowerCase(Locale.ROOT);
        if (t.contains("fuel") || t.contains("petrol")) return new String[]{null, null, "Fuel: Car or Bike?"};
        if (t.contains("grocer")) return new String[]{Sheets.GENERAL, "Grocery", null};
        if (t.contains("food") || t.contains("dining") || t.contains("restaurant")) return new String[]{Sheets.GENERAL, "food", null};
        if (t.contains("shopping")) return new String[]{Sheets.GENERAL, "shopping", null};
        if (t.contains("medical") || t.contains("health") || t.contains("pharma")) return new String[]{Sheets.GENERAL, "Medicine", null};
        if (t.contains("travel")) return new String[]{Sheets.GENERAL, "travel", null};
        if (t.contains("recharge")) return new String[]{Sheets.GENERAL, "recharge", null};
        if (t.contains("rent")) return new String[]{Sheets.GENERAL, "Rent", null};
        if (t.contains("electric")) return new String[]{Sheets.GENERAL, "light bill", null};
        if (t.contains("entertain") || t.contains("movie")) return new String[]{Sheets.GENERAL, "movie", null};
        if (t.contains("subscription")) return new String[]{Sheets.GENERAL, "subscription", null};
        if (t.contains("education")) return new String[]{Sheets.GENERAL, "education", null};
        if (t.contains("personal care") || t.contains("grooming")) return new String[]{Sheets.GENERAL, "personal care", null};
        if (t.contains("gift")) return new String[]{Sheets.GENERAL, "gifts", null};
        if (t.contains("donation") || t.contains("charity")) return new String[]{Sheets.GENERAL, "donation & pooja", null};
        if (t.contains("insurance")) return new String[]{Sheets.GENERAL, "insurance", null};
        if (t.contains("invest")) return new String[]{Sheets.GENERAL, "investment", null};
        if (t.contains("emi") || t.contains("loan")) return new String[]{null, null, "Loan or EMI: which one?"};
        if (t.contains("money transfer")) return new String[]{null, null, "Money sent to a person: an expense or skip?"};
        if (t.contains("misc")) return new String[]{null, null, "What was this for?"};
        if (t.contains("bill")) return new String[]{null, null, "Which bill?"};
        if (t.isEmpty()) return new String[]{null, null, "What was this for?"};
        return new String[]{null, null, "Paytm calls this " + tag + ". What was it for?"};
    }

    public static boolean isFuel(Entry e) {
        return e.tag.toLowerCase(Locale.ROOT).contains("fuel") || Categories.looksLikeFuel(e.payee);
    }

    public static boolean isTransfer(Entry e) {
        return e.tag.toLowerCase(Locale.ROOT).contains("money transfer");
    }

    /** Category to pre-select when the user ticks a sheet by hand. */
    public static String defaultCategory(String sheet, Entry e) {
        boolean fuel = isFuel(e);
        if (fuel && Sheets.CAR.equals(sheet)) return "CNG";
        if (fuel && Sheets.BIKE.equals(sheet)) return "Petrol";
        if (Sheets.GENERAL.equals(sheet)) {
            String[] r = ruleForTag(e.tag);
            if (r[1] != null) return r[1];
            String hint = Categories.hintFor(e.payee);
            if (hint != null) return hint;
        }
        return "";
    }

    /** The question shown for a payment that needs an answer. */
    public static String question(Entry e) {
        String who = e.payee.isEmpty() ? "this payment" : e.payee;
        if (isFuel(e)) return "Fuel at " + who + ". Car or bike?";
        if (isTransfer(e)) return "Money sent to " + who + ". Was it an expense?";
        String hint = Categories.hintFor(e.payee);
        if (hint != null) return "Paid to " + who + ". Was it " + hint + "?";
        return "Paid to " + who + ". What was it for?";
    }

    public static List<String[]> quickAnswers(Entry e) {
        return quickAnswers(e, new ArrayList<>());
    }

    /** Up to four one-tap answers, best first: {sheet, category}. {@code usual}: the General categories used most. */
    public static List<String[]> quickAnswers(Entry e, List<String> usual) {
        List<String[]> out = new ArrayList<>();
        if (Sheets.isSheet(e.sheet) && !e.category.isEmpty()) add(out, e.sheet, e.category);   // filled in earlier
        if (isFuel(e)) {
            add(out, Sheets.CAR, "CNG");
            add(out, Sheets.CAR, "Petrol");
            add(out, Sheets.BIKE, "Petrol");
            return trim(out);
        }
        String hint = Categories.hintFor(e.payee);
        if (hint != null) add(out, Sheets.GENERAL, hint);
        if (isTransfer(e)) {
            add(out, Sheets.GENERAL, "family");
            add(out, Sheets.GENERAL, "other");
            return trim(out);
        }
        for (String u : usual) {
            if (out.size() >= 4) break;
            if (!u.equalsIgnoreCase("other")) add(out, Sheets.GENERAL, u);
        }
        for (String d : new String[]{"food", "snacks & tea", "Grocery", "shopping"}) add(out, Sheets.GENERAL, d);
        return trim(out);
    }

    private static void add(List<String[]> out, String sheet, String cat) {
        for (String[] a : out) if (a[0].equals(sheet) && a[1].equalsIgnoreCase(cat)) return;
        out.add(new String[]{sheet, cat});
    }

    private static List<String[]> trim(List<String[]> l) {
        return l.size() > 4 ? new ArrayList<>(l.subList(0, 4)) : l;
    }

    // ================================================================ Paytm statement

    public static final class Result {
        public int found, added, asked, alreadyDone, duplicates;
        public boolean recognised;
        public String message() {
            if (!recognised) return "";
            StringBuilder b = new StringBuilder();
            b.append(found).append(" payments in the statement\n");
            b.append("✓ ").append(added).append(" sorted automatically\n");
            if (asked > 0) b.append("❓ ").append(asked).append(" need your answer\n");
            if (duplicates > 0) b.append("⏭ ").append(duplicates).append(" skipped: already in your book\n");
            if (alreadyDone > 0) b.append("• ").append(alreadyDone).append(" already imported before\n");
            return b.toString().trim();
        }
    }

    private static final Pattern DATE = Pattern.compile("^(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{2,4})");

    /** Finds the payments table in any sheet. Returns payments made (newest first), or null. */
    public static List<Entry> parsePaytm(Map<String, List<List<String>>> book) {
        for (List<List<String>> rows : book.values()) {
            List<Entry> r = parsePaytmRows(rows);
            if (r != null) return r;
        }
        return null;
    }

    static List<Entry> parsePaytmRows(List<List<String>> rows) {
        int h = -1;
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < Math.min(rows.size(), 40) && h < 0; i++) {
            List<String> r = rows.get(i);
            boolean date = false, amount = false, details = false;
            for (String c : r) {
                String n = c.trim().toLowerCase(Locale.ROOT);
                if (n.equals("date")) date = true;
                if (n.equals("amount")) amount = true;
                if (n.equals("transaction details")) details = true;
            }
            if (date && amount && details) {
                h = i;
                for (int j = 0; j < r.size(); j++) {
                    String n = r.get(j).trim().toLowerCase(Locale.ROOT);
                    if (n.equals("date")) col.put("date", j);
                    else if (n.equals("time")) col.put("time", j);
                    else if (n.equals("transaction details")) col.put("details", j);
                    else if (n.equals("your account")) col.put("account", j);
                    else if (n.equals("amount")) col.put("amount", j);
                    else if (n.startsWith("upi ref")) col.put("ref", j);
                    else if (n.equals("tags")) col.put("tags", j);
                    else if (n.equals("remarks")) col.put("remarks", j);
                    else if (n.equals("comment")) col.put("comment", j);
                }
            }
        }
        if (h < 0) return null;
        List<Entry> out = new ArrayList<>();
        for (int k = h + 1; k < rows.size(); k++) {
            List<String> row = rows.get(k);
            double amount = number(cell(row, col.get("amount")));
            if (!(amount < 0)) continue;                         // money received or empty rows
            String details = cell(row, col.get("details"));
            if (details.toLowerCase(Locale.ROOT).matches(".*(self transfer|transferred to self|to self).*")) continue;
            Matcher m = DATE.matcher(cell(row, col.get("date")));
            if (!m.find()) continue;
            int day = Integer.parseInt(m.group(1)), month = Integer.parseInt(m.group(2)), year = Integer.parseInt(m.group(3));
            if (year < 100) year += 2000;
            if (month < 1 || month > 12 || day < 1 || day > 31) continue;

            Entry e = new Entry();
            e.source = "paytm";
            e.day = day;
            e.month = month;
            e.year = year;
            e.time = cell(row, col.get("time"));
            e.amount = Math.round(-amount * 100) / 100.0;
            e.payee = details.replaceAll("(?i)^(paid to|money sent to|sent to|paid for|payment to)\\s+", "").trim();
            e.account = cell(row, col.get("account"));
            e.tag = cell(row, col.get("tags")).replaceAll("^#\\s*", "").replaceAll("^[^\\p{L}]+", "").trim();
            String ref = cell(row, col.get("ref"));
            e.id = ref.isEmpty() ? "paytm-" + year + month + day + e.time + e.amount : "upi-" + ref;
            String comment = cell(row, col.get("comment"));
            String remarks = cell(row, col.get("remarks"));
            if (remarks.equalsIgnoreCase("Pay to BharatPe Merchant")) remarks = "";
            String extra = (comment + (comment.isEmpty() || remarks.isEmpty() ? "" : " · ") + remarks).trim();
            e.note = extra.isEmpty() ? e.payee : e.payee + " · " + extra;
            out.add(e);
        }
        return out;
    }

    /** Sorts new Paytm payments into the book. {@code entries} and {@code payees} are updated in place. */
    public static Result addPaytm(List<Entry> payments, List<Entry> entries, Map<String, String> payees) {
        Result res = new Result();
        res.recognised = true;
        res.found = payments.size();
        Set<String> known = new HashSet<>();
        for (Entry e : entries) known.add(e.id);
        Set<Entry> matched = new HashSet<>();

        for (Entry p : payments) {
            if (known.contains(p.id)) { res.alreadyDone++; continue; }
            known.add(p.id);

            // Typed by hand already? Same day, month, year and amount.
            Entry dup = null;
            for (Entry e : entries) {
                if (Entry.SORTED.equals(e.status) && !"paytm".equals(e.source) && !matched.contains(e)
                        && e.year == p.year && e.month == p.month && e.day == p.day && Math.abs(e.amount - p.amount) < 0.01) {
                    dup = e;
                    break;
                }
            }
            if (dup != null) {
                matched.add(dup);
                p.status = Entry.SKIPPED;
                p.sheet = dup.sheet;
                p.category = dup.category;
                p.reason = "Already in " + dup.sheet + " (" + dup.category + ")";
                if (!p.payee.isEmpty()) payees.put(payeeKey(p.payee), dup.sheet + "|" + dup.category);
                entries.add(p);
                res.duplicates++;
                continue;
            }

            String mem = payees.get(payeeKey(p.payee));
            if (mem != null && mem.contains("|")) {
                String[] sc = mem.split("\\|", 2);
                if (Sheets.isSheet(sc[0]) && !sc[1].isEmpty()) {
                    p.sheet = sc[0];
                    p.category = sc[1];
                    p.status = Entry.SORTED;
                    p.reason = "Same as last time for this payee";
                    entries.add(p);
                    res.added++;
                    continue;
                }
            }

            String[] shop = Merchants.lookup(p.payee);
            if (shop != null) {
                p.sheet = shop[0];
                p.category = shop[1];
                p.status = Entry.SORTED;
                p.reason = "Known shop: " + shop[2];
                entries.add(p);
                res.added++;
                continue;
            }

            String[] rule = ruleForTag(p.tag);
            if (rule[0] != null) {
                p.sheet = rule[0];
                p.category = rule[1];
                p.status = Entry.SORTED;
                p.reason = "Paytm tag: " + p.tag;
                res.added++;
            } else {
                p.status = Entry.PENDING;
                p.reason = rule[2];
                res.asked++;
            }
            entries.add(p);
        }
        return res;
    }

    // ================================================================ old workbook

    public static final class MergeResult {
        public int inFile, added, alreadyIn, resolved;
        public String message() {
            StringBuilder b = new StringBuilder();
            b.append(inFile).append(" rows in the file\n");
            b.append("✓ ").append(added).append(added == 1 ? " new row added\n" : " new rows added\n");
            if (alreadyIn > 0) b.append("⏭ ").append(alreadyIn).append(" already in the app, skipped\n");
            if (resolved > 0) b.append("✓ ").append(resolved).append(" waiting Paytm payments were found in the file and set aside\n");
            return b.toString().trim();
        }
    }

    /**
     * Brings in rows from the user's workbook, or an Excel file exported by this app, without doubling up.
     * A row whose sheet, date and amount match an entry already in the app is skipped, one row for one
     * entry, so two real ₹20 payments on the same day are both kept. Entries the app has are kept as they
     * are, with any edits. Nothing is ever removed: importing only adds what is new.
     * A waiting Paytm payment matching a row is set aside as done.
     */
    public static MergeResult mergeWorkbook(List<Entry> rows, List<Entry> entries) {
        MergeResult r = new MergeResult();
        r.inFile = rows.size();
        Set<Entry> used = new HashSet<>();
        List<Entry> toAdd = new ArrayList<>();
        for (Entry row : rows) {
            Entry same = null;
            for (Entry e : entries) {
                if (Entry.SORTED.equals(e.status) && !used.contains(e) && row.sheet.equals(e.sheet) && sameDay(e, row)) { same = e; break; }
            }
            if (same != null) {
                used.add(same);
                r.alreadyIn++;
                continue;
            }
            for (Entry e : entries) {
                if (Entry.PENDING.equals(e.status) && !used.contains(e) && sameDay(e, row)) {
                    used.add(e);
                    e.status = Entry.SKIPPED;
                    e.sheet = row.sheet;
                    e.category = row.category;
                    e.reason = "Already in your workbook: " + row.sheet + " (" + row.category + ")";
                    r.resolved++;
                    break;
                }
            }
            toAdd.add(row);
        }
        // New rows get ids that can't clash with rows kept from an earlier import
        long stamp = System.currentTimeMillis();
        for (Entry e : toAdd) e.id = e.id + "-" + stamp;
        entries.addAll(toAdd);
        r.added = toAdd.size();
        return r;
    }

    private static boolean sameDay(Entry a, Entry b) {
        return a.year == b.year && a.month == b.month && a.day == b.day && Math.abs(a.amount - b.amount) < 0.01;
    }

    /** First sheets of any Excel file as notes sheets (empty sheets are left out). */
    public static List<NoteSheet> asNotes(Map<String, List<List<String>>> book) {
        List<NoteSheet> out = new ArrayList<>();
        for (Map.Entry<String, List<List<String>>> s : book.entrySet()) {
            List<List<String>> rows = s.getValue();
            int cols = 0, used = 0;
            for (int r = 0; r < rows.size(); r++) {
                List<String> row = rows.get(r);
                for (int c = 0; c < row.size(); c++) {
                    if (!row.get(c).trim().isEmpty()) { cols = Math.max(cols, c + 1); used = r + 1; }
                }
            }
            if (used == 0) continue;
            NoteSheet n = NoteSheet.create(s.getKey());
            n.rows.clear();
            n.cols = Math.max(cols, 2);
            for (int r = 0; r < Math.min(used, 2000); r++) {
                List<String> row = new ArrayList<>();
                for (int c = 0; c < n.cols; c++) row.add(XlsxReader.cleanNumber(cell(rows.get(r), c)));
                n.rows.add(row);
            }
            for (int r = used; r < used + 5; r++) n.addRow();
            n.id = "n-" + System.nanoTime();
            out.add(n);
        }
        return out;
    }

    /** One notes sheet as its own Excel file. */
    public static XlsxWriter exportNote(NoteSheet n) {
        XlsxWriter x = new XlsxWriter();
        addNoteSheet(x, n, sheetName(n.name, new HashSet<>()));
        return x;
    }

    private static void addNoteSheet(XlsxWriter x, NoteSheet n, String name) {
        double[] widths = new double[n.cols];
        java.util.Arrays.fill(widths, 18);
        XlsxWriter.Sheet out = x.sheet(name, widths);
        int rows = n.usedRows();
        if (rows == 0) out.row("");
        for (int r = 0; r < rows; r++) {
            Object[] cells = new Object[n.cols];
            for (int c = 0; c < n.cols; c++) {
                String v = n.get(r, c);
                cells[c] = v.isEmpty() ? null : v.matches("-?[0-9]{1,12}(\\.[0-9]+)?") ? (Object) number(v) : v;
            }
            out.row(cells);
        }
    }

    /** True if the file looks like the user's own workbook (has the CarTracker / Expenses sheets). */
    public static boolean isWorkbook(Map<String, List<List<String>>> book) {
        return book.containsKey(Sheets.CAR) || book.containsKey(Sheets.GENERAL) || book.containsKey(Sheets.BIKE);
    }

    /** Rows of CarTracker, BikeTracker and Expenses as entries for {@code year}. */
    public static List<Entry> parseWorkbook(Map<String, List<List<String>>> book, int year) {
        List<Entry> out = new ArrayList<>();
        int n = 0;
        for (String sheet : Sheets.IDS) {
            List<List<String>> rows = book.get(sheet);
            if (rows == null) continue;
            int catCol = Sheets.CAR.equals(sheet) ? 4 : 3;
            int noteCol = catCol + 1;
            for (int r = 1; r < rows.size(); r++) {
                List<String> row = rows.get(r);
                int month = Sheets.monthIndex(cell(row, 1));
                double amount = number(cell(row, 2));
                if (month == 0 || !(amount > 0)) continue;
                Entry e = new Entry();
                e.source = "workbook";
                e.status = Entry.SORTED;
                e.sheet = sheet;
                e.year = year;
                e.month = month;
                e.day = dayOf(cell(row, 0));
                e.amount = amount;
                e.category = cell(row, catCol);
                e.note = cell(row, noteCol);
                e.id = "wb-" + sheet + "-" + (r + 1);
                e.time = String.format(Locale.ROOT, "00:%02d", Math.min(59, n++ % 60));  // keeps sheet order within a day
                out.add(e);
            }
        }
        return out;
    }

    /** Day from 12, a date serial like 46143, or text like "22/01/2026". */
    static int dayOf(String v) {
        v = v.trim();
        if (v.isEmpty()) return 0;
        Matcher m = Pattern.compile("^(\\d{1,2})[/\\-.]").matcher(v);
        if (m.find()) return Integer.parseInt(m.group(1));
        double d = number(v);
        if (d >= 1 && d <= 31) return (int) Math.round(d);
        if (d > 31 && d < 100000) {      // Excel date serial
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(1899, Calendar.DECEMBER, 30);
            c.add(Calendar.DAY_OF_MONTH, (int) d);
            return c.get(Calendar.DAY_OF_MONTH);
        }
        return 0;
    }

    // ================================================================ export

    /** Builds the workbook in the user's format for one year. */
    public static XlsxWriter export(List<Entry> entries, int year) {
        return export(entries, year, new ArrayList<>());
    }

    /** Same, with the user's note sheets added as extra tabs after Total Expense. */
    public static XlsxWriter export(List<Entry> entries, int year, List<NoteSheet> notes) {
        List<Entry> list = new ArrayList<>();
        for (Entry e : entries) if (Entry.SORTED.equals(e.status) && e.year == year && e.complete()) list.add(e);
        list.sort((a, b) -> Long.compare(a.dateKey(), b.dateKey()));

        XlsxWriter x = new XlsxWriter();
        XlsxWriter.Sheet car = x.sheet(Sheets.CAR, 8, 12, 10, 14, 13, 32)
                .row("Date", "Month", "Amount", "Odometer (km)", "Category", "Notes / Description");
        XlsxWriter.Sheet bike = x.sheet(Sheets.BIKE, 8, 12, 10, 13, 32)
                .row("Date", "Month", "Amount", "Category", "Notes / Description");
        XlsxWriter.Sheet gen = x.sheet(Sheets.GENERAL, 8, 12, 10, 16, 36)
                .row("Day", "Month", "Amount", "Tag", "Description");
        for (Entry e : list) {
            Object day = e.day > 0 ? (Object) e.day : null;
            String month = Sheets.MONTHS[e.month - 1];
            String note = e.note.isEmpty() ? null : e.note;
            if (Sheets.CAR.equals(e.sheet)) car.row(day, month, e.amount, null, e.category, note);
            else if (Sheets.BIKE.equals(e.sheet)) bike.row(day, month, e.amount, e.category, note);
            else gen.row(day, month, e.amount, e.category, note);
        }
        XlsxWriter.Sheet total = x.sheet("Total Expense", 14, 14).row("Month", "Amount");
        for (int m = 0; m < 12; m++) {
            int r = m + 2;
            total.row(Sheets.MONTHS[m], new XlsxWriter.Formula(
                    "SUMIF(CarTracker!B:B, A" + r + ", CarTracker!C:C) + SUMIF(BikeTracker!B:B, A" + r
                            + ", BikeTracker!C:C) + SUMIF(Expenses!B:B, A" + r + ", Expenses!C:C)"));
        }
        total.row("Total", new XlsxWriter.Formula("SUM(B2:B13)"));

        Set<String> used = new HashSet<>(java.util.Arrays.asList("cartracker", "biketracker", "expenses", "total expense"));
        for (NoteSheet n : notes) addNoteSheet(x, n, sheetName(n.name, used));
        return x;
    }

    /** Excel tab names: at most 31 characters, none of : \\ / ? * [ ], and no repeats. */
    static String sheetName(String want, Set<String> used) {
        String base = want.replaceAll("[:\\\\/?*\\[\\]]", " ").trim();
        if (base.isEmpty()) base = "Notes";
        if (base.length() > 28) base = base.substring(0, 28).trim();
        String name = base;
        for (int i = 2; used.contains(name.toLowerCase(Locale.ROOT)); i++) name = base + " " + i;
        used.add(name.toLowerCase(Locale.ROOT));
        return name;
    }

    // ================================================================ helpers

    static String cell(List<String> row, Integer col) {
        if (col == null || col < 0 || col >= row.size()) return "";
        String s = row.get(col);
        return s == null ? "" : s.trim();
    }

    static double number(String s) {
        String t = s.replace(",", "").replace("₹", "").replaceAll("(?i)^rs\\.?", "").replaceAll("\\s", "");
        if (t.startsWith("+")) t = t.substring(1);
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
