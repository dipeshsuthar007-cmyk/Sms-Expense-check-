package com.smsexpense.tracker;

/** The three target sheets and the choices offered for each, taken from the user's workbook. */
public final class Sheets {
    private Sheets() {}

    public static final String CAR = "CarTracker";
    public static final String BIKE = "BikeTracker";
    public static final String GENERAL = "Expenses";

    public static final String[] IDS = {CAR, BIKE, GENERAL};
    public static final String[] LABELS = {"🚗 Car", "🏍 Bike", "🧾 General"};

    /** Same list as the dropdown in CarTracker column E / BikeTracker column D. */
    private static final String[] VEHICLE = {
            "Petrol", "CNG", "Service", "Washing", "Puncture", "Insurance", "Accessories", "Toll", "Other"};

    /** The most used tags in the Expenses sheet. */
    private static final String[] GENERAL_TAGS = {
            "food", "shopping", "Grocery", "restaurant", "taxi", "train", "travel", "Medicine",
            "recharge", "wifi", "Rent", "light bill", "gas bill", "haircut", "cloths", "Gold EMI", "other"};

    public static final String TYPE_OWN = "✏️ Type my own…";

    public static String[] categories(String sheet) {
        return GENERAL.equals(sheet) ? GENERAL_TAGS : VEHICLE;
    }

    public static String label(String sheet) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(sheet)) return LABELS[i];
        return sheet;
    }

    /** Short label without emoji, for notifications. */
    public static String shortLabel(String sheet) {
        if (CAR.equals(sheet)) return "Car";
        if (BIKE.equals(sheet)) return "Bike";
        if (GENERAL.equals(sheet)) return "General";
        return sheet;
    }
}
