package com.expensebook.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Categories in groups. The user's own names from the workbook are kept exactly
 * (food, Grocery, Medicine, light bill, Gold EMI, CNG, Toll...) and common ones are added.
 */
public final class Categories {
    private Categories() {}

    public static final class Group {
        public final String name;
        public final String[] items;
        Group(String name, String... items) { this.name = name; this.items = items; }
    }

    public static final Group[] GENERAL = {
            new Group("🍲 Food", "food", "Grocery", "restaurant", "snacks & tea", "milk & dairy",
                    "fruits & vegetables", "online order"),
            new Group("🏠 Home", "Rent", "maintenance", "light bill", "gas bill", "water bill", "wifi",
                    "household items", "home repair", "house help"),
            new Group("🚕 Getting around", "taxi", "auto", "bus", "train", "metro", "flight", "travel"),
            new Group("💊 Health", "Medicine", "doctor", "hospital", "lab test", "gym"),
            new Group("🛍 Shopping", "shopping", "cloths", "electronics", "stationery", "gifts"),
            new Group("💇 Personal", "haircut", "personal care", "laundry"),
            new Group("📱 Bills & apps", "recharge", "DTH", "subscription", "software"),
            new Group("💰 Money & EMI", "Gold EMI", "loan EMI", "insurance", "investment", "bank charges", "tax"),
            new Group("👪 Family & social", "family", "donation & pooja", "functions", "Matrimony", "education", "kids"),
            new Group("🎉 Fun", "movie", "outing", "holiday"),
            new Group("📦 Other", "other"),
    };

    public static final Group[] VEHICLE = {
            new Group("⛽ Fuel", "Petrol", "CNG", "Diesel", "EV charging"),
            new Group("🔧 Upkeep", "Service", "Repair", "Washing", "Puncture", "Tyres", "Battery", "Accessories"),
            new Group("📄 Papers & fees", "Insurance", "PUC", "Toll", "Parking", "Fine", "Loan EMI"),
            new Group("📦 Other", "Other"),
    };

    public static Group[] groups(String sheet) {
        return Sheets.GENERAL.equals(sheet) ? GENERAL : VEHICLE;
    }

    /** The standard groups, after a "Your usual" group of the categories this person uses most. */
    public static Group[] groups(String sheet, List<String> usual) {
        Group[] base = groups(sheet);
        if (usual.isEmpty()) return base;
        Group[] out = new Group[base.length + 1];
        out[0] = new Group("⭐ Your usual", usual.toArray(new String[0]));
        System.arraycopy(base, 0, out, 1, base.length);
        return out;
    }

    /** All items of a sheet in group order, for dropdowns. */
    public static List<String> flat(String sheet) {
        List<String> out = new ArrayList<>();
        for (Group g : groups(sheet)) for (String i : g.items) out.add(i);
        return out;
    }

    /** The item as stored, if the name matches one (any letter case); otherwise the text as typed. */
    public static String canonical(String sheet, String name) {
        String n = name.trim();
        for (String i : flat(sheet)) if (i.equalsIgnoreCase(n)) return i;
        return n;
    }

    // ================================================================ hints from the payee's name

    /** Keyword in the payee name -> general category. Checked in this order. */
    private static final String[][] PAYEE_HINTS = {
            {"pan parlour|paan|pan shop|pan center|tea|chai|cafe|coffee", "snacks & tea"},
            {"medical|medicos|pharma|chemist|drug", "Medicine"},
            {"clinic|hospital|eye care|dental|doctor", "doctor"},
            {"lab|diagnostic|pathology", "lab test"},
            {"dairy|milk", "milk & dairy"},
            {"vegetable|fruit|sabji|sabzi", "fruits & vegetables"},
            {"restaurant|hotel|dhaba|food|farsan|namkeen|namkin|sweet|samosa|pakwan|pizza|bakery|kitchen|thali", "food"},
            {"supermart|supermarket|mart|provision|kirana|general store|grocery|grocer", "Grocery"},
            {"stationery|stationary|book", "stationery"},
            {"hardware|electrical|plumb|paint|sanitary", "home repair"},
            {"travels|tours|bus", "travel"},
            {"recharge|airtel|jio|vodafone|bsnl", "recharge"},
            {"salon|hair|beauty", "haircut"},
            {"garment|cloth|fashion|textile|tailor", "cloths"},
            {"temple|mandir|trust|donation", "donation & pooja"},
            {"school|college|tuition|classes", "education"},
            {"cinema|movie|pvr|inox", "movie"},
    };

    private static final String FUEL = "petrol|petroleum|petrolium|fuel|filling|pump|cng|indianoil|indian oil|hpcl|bpcl|bharat pet|shell";

    public static boolean looksLikeFuel(String payee) {
        return matches(payee, FUEL);
    }

    /** A general category guessed from the payee's name, or null. */
    public static String hintFor(String payee) {
        String[] known = Merchants.lookup(payee);
        if (known != null && Sheets.GENERAL.equals(known[0])) return known[1];
        for (String[] h : PAYEE_HINTS) if (matches(payee, h[0])) return h[1];
        return null;
    }

    private static boolean matches(String payee, String alternatives) {
        String p = " " + payee.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim() + " ";
        for (String k : alternatives.split("\\|")) {
            String key = k.trim();
            if (key.isEmpty()) continue;
            // Short words must match a whole word ("bus" not "business"); longer ones may be part of a word.
            if (key.length() < 5 ? p.contains(" " + key + " ") : p.contains(key)) return true;
        }
        return false;
    }
}
