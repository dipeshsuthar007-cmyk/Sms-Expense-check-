package com.expensebook.app;

/** The three sheets and their choices, taken from the user's workbook. */
public final class Sheets {
    private Sheets() {}

    public static final String CAR = "CarTracker";
    public static final String BIKE = "BikeTracker";
    public static final String GENERAL = "Expenses";
    public static final String[] IDS = {CAR, BIKE, GENERAL};

    /** Same list as the dropdown in CarTracker column E / BikeTracker column D. */
    public static final String[] VEHICLE = {
            "Petrol", "CNG", "Service", "Washing", "Puncture", "Insurance", "Accessories", "Toll", "Other"};

    /** The most used tags in the Expenses sheet. */
    public static final String[] GENERAL_TAGS = {
            "food", "shopping", "Grocery", "restaurant", "taxi", "train", "travel", "Medicine",
            "recharge", "wifi", "Rent", "light bill", "gas bill", "haircut", "cloths", "Gold EMI", "other"};

    public static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};

    public static boolean isSheet(String s) {
        return CAR.equals(s) || BIKE.equals(s) || GENERAL.equals(s);
    }

    public static String[] categories(String sheet) {
        return GENERAL.equals(sheet) ? GENERAL_TAGS : VEHICLE;
    }

    public static String label(String sheet) {
        if (CAR.equals(sheet)) return "🚗 Car";
        if (BIKE.equals(sheet)) return "🏍 Bike";
        if (GENERAL.equals(sheet)) return "🧾 General";
        return sheet;
    }

    public static int monthIndex(String name) {
        String n = name == null ? "" : name.trim().toLowerCase();
        if (n.length() < 3) return 0;
        for (int i = 0; i < 12; i++) if (MONTHS[i].toLowerCase().startsWith(n.substring(0, 3))) return i + 1;
        return 0;
    }
}
