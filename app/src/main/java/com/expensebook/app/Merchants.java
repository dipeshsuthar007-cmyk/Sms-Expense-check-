package com.expensebook.app;

import java.util.Locale;

/**
 * Built-in knowledge of common Indian shops and services, so their payments are sorted without asking.
 * Categories use the same names as the workbook (food, Grocery, taxi, recharge, light bill...).
 * Fuel stations are not here on purpose: the app asks whether it was the car or the bike.
 */
public final class Merchants {
    private Merchants() {}

    /** {keywords separated by |, sheet, category}. First match wins, so specific names come first. */
    private static final String[][] KNOWN = {
            // Toll is only charged to the car (bikes don't need FASTag)
            {"fastag|netc|toll plaza|nhai", Sheets.CAR, "Toll"},

            // Food delivery and restaurants
            {"swiggy instamart|instamart", Sheets.GENERAL, "Grocery"},
            {"swiggy|zomato|eatsure|box8|faasos|dominos|domino s|pizza hut|mcdonald|kfc|burger king|subway|haldiram|barbeque nation|starbucks|chaayos|theobroma|wow momo",
                    Sheets.GENERAL, "food"},

            // Groceries
            {"blinkit|zepto|bigbasket|big basket|dmart|d mart|avenue supermarts|reliance fresh|reliance smart|jiomart|more retail|more supermarket|spencer|star bazaar|nature s basket|bb daily|milkbasket|country delight|amul",
                    Sheets.GENERAL, "Grocery"},

            // Shopping
            {"amazon|flipkart|myntra|ajio|meesho|nykaa|tata cliq|tatacliq|snapdeal|lenskart|decathlon|croma|reliance digital|vijay sales|ikea|pepperfry|firstcry|westside|zudio|pantaloons|max fashion|trends",
                    Sheets.GENERAL, "shopping"},

            // Getting around
            {"uber|ola cabs|olacabs|ani technologies|rapido|roppen|blu smart|blusmart|namma yatri|indrive", Sheets.GENERAL, "taxi"},
            {"irctc|indian railway|railway", Sheets.GENERAL, "train"},
            {"metro rail|metro railway|dmrc|mmrda|bmrcl|ahmedabad metro|gmrc", Sheets.GENERAL, "metro"},
            {"redbus|abhibus|gsrtc|msrtc|ksrtc|tsrtc|apsrtc|zingbus|intrcity", Sheets.GENERAL, "bus"},
            {"indigo|interglobe|air india|akasa|spicejet|vistara|makemytrip|goibibo|cleartrip|ixigo|easemytrip|yatra",
                    Sheets.GENERAL, "travel"},
            {"porter|smartshift|dunzo|borzo|shadowfax", Sheets.GENERAL, "other"},

            // Phone, internet, TV
            {"airtel xstream|jio fiber|jiofiber|act fibernet|hathway|excitel|tata play fiber", Sheets.GENERAL, "wifi"},
            {"tata play|tatasky|tata sky|dish tv|dishtv|d2h|sun direct|airtel digital", Sheets.GENERAL, "DTH"},
            {"airtel|jio|reliance jio|vodafone|vi prepaid|vodafone idea|bsnl|mtnl", Sheets.GENERAL, "recharge"},

            // Bills
            {"torrent power|mgvcl|dgvcl|ugvcl|pgvcl|tata power|adani electricity|bses|msedcl|mahavitaran|bescom|tneb|tangedco|cesc|electricity",
                    Sheets.GENERAL, "light bill"},
            {"gujarat gas|adani total gas|adani gas|mahanagar gas|indraprastha gas|igl|hp gas|indane|bharatgas|bharat gas|sabarmati gas",
                    Sheets.GENERAL, "gas bill"},
            {"municipal|water supply|jal board", Sheets.GENERAL, "water bill"},
            {"nobroker|mygate|society maintenance", Sheets.GENERAL, "maintenance"},

            // Apps and subscriptions
            {"netflix|hotstar|jiohotstar|disney|prime video|amazon prime|sonyliv|zee5|spotify|youtube|gaana|wynk|apple services|apple com|google play|openai|chatgpt|anthropic|claude ai|linkedin|canva|microsoft|adobe|autodesk|upwork",
                    Sheets.GENERAL, "subscription"},
            {"bookmyshow|pvr|inox|cinepolis|district by zomato|paytm insider", Sheets.GENERAL, "movie"},

            // Health
            {"apollo pharmacy|pharmeasy|tata 1mg|1mg|netmeds|medplus|wellness forever|truemeds|davaindia|jan aushadhi",
                    Sheets.GENERAL, "Medicine"},
            {"practo|apollo hospital|fortis|max healthcare|manipal hospital|narayana|aiims|apollo 24", Sheets.GENERAL, "doctor"},
            {"thyrocare|dr lal|lal pathlabs|metropolis|redcliffe|healthians|srl diagnostics", Sheets.GENERAL, "lab test"},
            {"cult fit|cultfit|curefit|gold s gym|anytime fitness", Sheets.GENERAL, "gym"},

            // Personal
            {"urban company|urbanclap", Sheets.GENERAL, "house help"},
            {"naturals salon|lakme salon|jawed habib|green trends|toni guy", Sheets.GENERAL, "haircut"},

            // Money
            {"lic of india|life insurance corporation|lic premium|policybazaar|acko|hdfc ergo|icici lombard|star health|bajaj allianz|tata aig|digit insurance|niva bupa|care health",
                    Sheets.GENERAL, "insurance"},
            {"zerodha|groww|upstox|angel one|kuvera|coin by zerodha|paytm money|mutual fund|sip ", Sheets.GENERAL, "investment"},
            {"income tax|gst payment|tin nsdl|protean|cbdt", Sheets.GENERAL, "tax"},
            {"bajaj finance|bajaj finserv|home credit|tata capital|hdb financial|muthoot|manappuram|emi", Sheets.GENERAL, "loan EMI"},

            // Social
            {"jeevansathi|shaadi|bharat matrimony|bharatmatrimony", Sheets.GENERAL, "Matrimony"},
            {"tirupati|ttd|shirdi|siddhivinayak|iskcon|somnath|ambaji|dakor|temple trust|devasthan", Sheets.GENERAL, "donation & pooja"},
    };

    /** {sheet, category, matched name} for a known merchant, or null. */
    public static String[] lookup(String payee) {
        if (payee == null || payee.trim().isEmpty()) return null;
        String p = " " + payee.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim() + " ";
        for (String[] k : KNOWN) {
            for (String word : k[0].split("\\|")) {
                String w = word.trim();
                if (w.isEmpty()) continue;
                // Short names must be whole words ("ola" not "motorola", "vi" not "vivek")
                boolean hit = w.length() < 6 ? p.contains(" " + w + " ") : p.contains(w);
                if (hit) return new String[]{k[1], k[2], word.trim()};
            }
        }
        return null;
    }

    /** How many merchants the app knows, for the Help page. */
    public static int count() {
        int n = 0;
        for (String[] k : KNOWN) n += k[0].split("\\|").length;
        return n;
    }
}
