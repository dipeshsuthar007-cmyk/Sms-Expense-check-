package com.expensebook.app;

import java.util.Locale;

/** Indian-style money: ₹1,20,000 and ₹1,726.74. */
public final class Fmt {
    private Fmt() {}

    public static String money(double v) {
        boolean whole = Math.abs(v - Math.rint(v)) < 0.005;
        long rupees = (long) Math.floor(Math.abs(v) + (whole ? 0.5 : 0));
        String s = group(rupees);
        if (!whole) s += String.format(Locale.ROOT, ".%02d", Math.round((Math.abs(v) - rupees) * 100) % 100);
        return (v < 0 ? "-₹" : "₹") + s;
    }

    /** Whole rupees for the summary table; "–" for zero. */
    public static String short_(double v) {
        if (Math.abs(v) < 0.5) return "–";
        return group(Math.round(v));
    }

    /** For an amount input box: 655 or 1726.74. */
    public static String plain(double v) {
        return XlsxReader.cleanNumber(String.valueOf(v));
    }

    static String group(long n) {
        String s = Long.toString(n);
        if (s.length() <= 3) return s;
        String last3 = s.substring(s.length() - 3);
        String rest = s.substring(0, s.length() - 3);
        StringBuilder b = new StringBuilder();
        while (rest.length() > 2) {
            b.insert(0, "," + rest.substring(rest.length() - 2));
            rest = rest.substring(0, rest.length() - 2);
        }
        b.insert(0, rest);
        return b + "," + last3;
    }
}
