package com.smsexpense.tracker;

import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a bank SMS into a debit {@link Txn}, or returns null when the message is not a
 * completed payment (credits, OTPs, bills, blocked amounts, mandates, card bill payments...).
 * Uses only java.* so it can be unit-tested on a plain JVM.
 */
public final class SmsParser {
    private SmsParser() {}

    /** Messages that mention money but are not a payment you made. */
    private static final Pattern IGNORE = Pattern.compile(
            "(?i)(\\bblocked\\b|one[- ]?time mandate|mandate (?:is )?(?:created|registered|set ?up)"
                    + "|\\botp\\b|one time password|verification code"
                    + "|bill\\b.{0,60}\\bgenerated|statement\\b.{0,40}\\bgenerated"
                    + "|minimum (?:amount )?due|total (?:amount )?due|\\bdue (?:date|on|by)\\b|\\bis due\\b"
                    + "|will be debited|to be debited|scheduled|reminder"
                    + "|payment\\b.{0,40}\\breceived|received (?:a )?payment"
                    + "|has requested|requested money|collect request|request(?:ed)? (?:of|for) (?:rs|inr|₹)"
                    + "|\\brefund|\\breversed|\\breversal|cashback|\\bdeclined|\\bfailed)");

    /** Paying the credit card bill itself; the card spends were already counted. */
    private static final Pattern CARD_BILL = Pattern.compile(
            "(?i)(\\bCRED\\b|credit ?card (?:bill|payment|dues)|card bill|towards (?:your )?(?:credit )?card)");

    private static final Pattern DEBIT = Pattern.compile(
            "(?i)\\b(debited|debit of|debit for|spent|paid|sent|withdrawn|withdrawal|purchase|transferred|used for|txn of)\\b");

    private static final String NUM = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";

    /** Amount right after the debit word: "debited by 60.00", "spent Rs. 500", "debited with INR 1,200". */
    private static final Pattern AMOUNT_AFTER_KEYWORD = Pattern.compile(
            "(?i)\\b(?:debited|debit of|debit for|spent|paid|sent|withdrawn|transferred|purchase of|txn of)"
                    + "\\s*(?:by|for|of|with|:)?\\s*(?:(?<![a-z])rs\\.?|inr|₹)?\\s*" + NUM);

    /** Any "Rs 500" / "INR 500" / "₹500". */
    private static final Pattern AMOUNT_CURRENCY = Pattern.compile(
            "(?i)(?:(?<![a-z])rs\\.?|\\binr|₹)\\s*" + NUM);

    private static final Pattern[] PAYEE = {
            Pattern.compile("(?i)\\btrf to\\s+(.+?)(?=\\s+ref|\\s+on\\b|\\s+upi|[.;(]|$)"),
            Pattern.compile("(?i);\\s*(.+?)\\s+credited\\b"),
            Pattern.compile("(?i)\\bto vpa\\s+(\\S+?)(?=\\s|[;(]|$|\\.(?:\\s|$))"),
            Pattern.compile("(?i)\\bupi/p2[am]/[0-9]+/([^/]+?)(?=\\s+not\\b|\\s+ref|/|[.;]|$)"),
            Pattern.compile("(?i)\\b(?:spent|purchase|txn|used|withdrawn)\\b.{0,80}?\\bat\\s+(.+?)(?=\\s+on\\b|\\s+avl|\\s+ref|\\s+via|\\s+from\\b|[.;(]|$)"),
            Pattern.compile("(?i)\\b(?:spent|purchase|txn)\\b.{0,80}?\\bon\\s+(?![0-9])(?!your\\b)(.+?)(?=\\s+avl|\\s+ref|[.;(]|$)"),
            Pattern.compile("(?i)\\b(?:paid|sent|transferred|debited)\\b.{0,80}?\\bto\\s+(?:vpa\\s+)?(.+?)(?=\\s+on\\b|\\s+ref|\\s+upi|\\s+via|\\s+from\\b|[.;(]|$)"),
            Pattern.compile("(?i)\\binfo:?\\s*(?:upi/(?:p2[am]/)?(?:[0-9]+/)?)?(.+?)(?=[.;]|$)"),
    };

    private static final Pattern ACCOUNT = Pattern.compile(
            "(?i)\\b(?:a/?c|acct|account|card|ac)\\b(?:\\s*(?:no\\.?|number|ending(?: with)?))?[\\s:.-]*((?:[x*]+\\s?-?)?[0-9]{3,6})\\b");

    private static final String[][] BANKS = {
            {"SBI", "SBI"}, {"HDFC", "HDFC"}, {"ICICI", "ICICI"}, {"AXIS", "Axis"}, {"KOTAK", "Kotak"},
            {"KMBL", "Kotak"}, {"PNB", "PNB"}, {"BOB", "Bank of Baroda"}, {"BARODA", "Bank of Baroda"},
            {"IDFC", "IDFC"}, {"YESB", "Yes Bank"}, {"INDUS", "IndusInd"}, {"CANARA", "Canara"},
            {"CANBNK", "Canara"}, {"UNION", "Union Bank"}, {"UBOI", "Union Bank"}, {"BOI", "Bank of India"},
            {"CENTRAL", "Central Bank"}, {"FEDERAL", "Federal"}, {"FEDBNK", "Federal"}, {"RBL", "RBL"},
            {"AUBANK", "AU Bank"}, {"PAYTM", "Paytm"}, {"AMEX", "Amex"}, {"SCB", "Standard Chartered"},
            {"KVB", "KVB"}, {"IOB", "IOB"}, {"INDIAN", "Indian Bank"}, {"JUPITER", "Jupiter"},
            {"FI", "Fi"}, {"AIRTEL", "Airtel Payments"},
    };

    public static Txn parse(String sender, String body, long time) {
        if (body == null || sender == null) return null;
        String text = body.replaceAll("\\s+", " ").trim();

        // Bank alerts come from short codes like "VM-SBIUPI"; personal numbers are skipped.
        if (!sender.matches(".*[A-Za-z].*")) return null;
        if (IGNORE.matcher(text).find()) return null;
        if (CARD_BILL.matcher(text).find()) return null;
        if (!DEBIT.matcher(text).find()) return null;   // credits and everything else

        double amount = findAmount(text);
        if (amount <= 0) return null;

        Txn t = new Txn();
        t.sender = sender;
        t.body = body.trim();
        t.time = time;
        t.amount = amount;
        t.payee = findPayee(text);
        t.account = findAccount(text);
        t.bank = findBank(sender, text);
        t.id = makeId(text, time);
        return t;
    }

    static double findAmount(String text) {
        Matcher m = AMOUNT_AFTER_KEYWORD.matcher(text);
        if (m.find()) {
            double v = toNumber(m.group(1));
            if (v > 0) return v;
        }
        m = AMOUNT_CURRENCY.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 20), m.start()).toLowerCase(Locale.ROOT);
            if (before.contains("bal") || before.contains("limit")) continue;  // skip "Avl Bal Rs 1,234"
            double v = toNumber(m.group(1));
            if (v > 0) return v;
        }
        return 0;
    }

    static String findPayee(String text) {
        for (Pattern p : PAYEE) {
            Matcher m = p.matcher(text);
            if (m.find()) {
                String s = clean(m.group(1));
                if (!s.isEmpty() && !s.matches("(?i)(your )?(a/?c|account|card).*") && !s.matches("[0-9 ]+")) {
                    return s;
                }
            }
        }
        return "";
    }

    static String findAccount(String text) {
        Matcher m = ACCOUNT.matcher(text);
        return m.find() ? m.group(1).replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT) : "";
    }

    static String findBank(String sender, String text) {
        String s = sender.toUpperCase(Locale.ROOT);
        // "VM-SBIUPI-S" -> "SBIUPI"
        String[] parts = s.split("-");
        String code = parts.length >= 2 ? parts[1] : s;
        for (String[] b : BANKS) if (code.contains(b[0])) return b[1];
        Matcher tail = Pattern.compile("-\\s*([A-Za-z ]{2,20})\\s*$").matcher(text);
        if (tail.find()) {
            String t = tail.group(1).toUpperCase(Locale.ROOT).replace(" ", "");
            for (String[] b : BANKS) if (t.contains(b[0])) return b[1];
        }
        return code;
    }

    private static String clean(String s) {
        s = s.replaceAll("(?i)\\s*(ref\\.?|refno|ref no).*$", "");
        s = s.replaceAll("[\\s,.:;\\-]+$", "").replaceAll("^[\\s,.:;\\-]+", "");
        if (s.length() > 40) s = s.substring(0, 40).trim();
        return s;
    }

    private static double toNumber(String s) {
        try {
            return Double.parseDouble(s.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Same message seen twice (live + inbox scan) must give the same id. The receive time differs
     * slightly between the two, so the id uses the body plus the day only.
     */
    static String makeId(String text, long time) {
        String day = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(time));
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] h = md.digest((day + "|" + text).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", h[i]));
            return sb.toString();
        } catch (Exception e) {
            return day + Integer.toHexString(text.hashCode());
        }
    }
}
