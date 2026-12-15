import com.smsexpense.tracker.*;

public class ParserTest {
    static int fail = 0;
    static void check(String sender, String body, Double amt, String payee) {
        Txn t = SmsParser.parse(sender, body, 1765700000000L);
        String got = t == null ? "IGNORED" : (t.amount + " | " + t.payee + " | " + t.account + " | " + t.bank);
        boolean ok = amt == null ? t == null : (t != null && Math.abs(t.amount - amt) < 0.001 && (payee == null || t.payee.equals(payee)));
        if (!ok) fail++;
        System.out.println((ok ? "PASS " : "FAIL ") + got + "\n     <- " + body.substring(0, Math.min(90, body.length())));
    }
    public static void main(String[] a) {
        // The user's own samples
        check("VM-SBIUPI-S", "Dear UPI user A/C X8616 debited by 60.00 on date 14Dec26 trf to SHRI MURLIDHAR D Refno 634869489930 If not u? call-1800111109 for other services-18001234-SBI", 60.0, "SHRI MURLIDHAR D");
        check("JD-ICICIT-S", "Dear Customer, your account has been blocked by an amount of INR 14770.00, against the UPI one-time mandate-ICICI Bank.", null, null);
        check("VM-CREDIN", "Your credit card bill for ICICI Bank XXXX-8015 has been generated.\n\nTotal amount: INR 4,990.09\nDue date: December 29, 2026\n\nTap on the link to pay: https://link.cred.club/CREDIN/link/G8My__30 and avoid late payment fees. - CRED", null, null);
        // Common formats
        check("AD-HDFCBK", "Sent Rs.250.00 From HDFC Bank A/C *1234 To RAMESH KUMAR On 14/12/26 Ref 634812345678 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808", 250.0, "RAMESH KUMAR");
        check("VK-ICICIT", "INR 1,499.00 spent using ICICI Bank Card XX8015 on 14-Dec-26 on AMAZON PAY. Avl Limit: INR 1,20,000.00. If not you, call 1800 2662/SMS BLOCK 8015 to 9215676766.", 1499.0, null);
        check("AX-ICICIT", "ICICI Bank Acct XX616 debited for Rs 450.00 on 14-Dec-26; HP PETROL PUMP credited. UPI:634811112222. Call 18002662 for dispute. SMS BLOCK 616 to 9215676766", 450.0, "HP PETROL PUMP");
        check("BZ-SBIINB", "Your a/c no. XXXXXXXX8616 is debited for Rs.2000.00 on 14-12-26 and a/c XXXXXXX1234 credited (IMPS Ref no 634899998888)", 2000.0, null);
        check("VM-AXISBK", "INR 600.00 debited A/c no. XX4321 14-12-26 10:15:22 UPI/P2M/634877776666/IndianOil CNG Not you? SMS BLOCKUPI Cust ID to 919951860002 Axis Bank", 600.0, null);
        check("VM-SBIUPI", "Dear SBI User, your A/c X8616-credited by Rs.5000 on 14Dec26 transfer from YASH Ref No 634811110000 -SBI", null, null);
        check("JM-KOTAKB", "Rs.120.00 sent from Kotak Bank AC X9876 to swiggy@icici on 14-12-26.UPI Ref 634855554444. Not you, https://kotak.com/KBANKT/Fraud", 120.0, "swiggy@icici");
        check("VM-HDFCBK", "OTP for transaction of Rs 500 at AMAZON is 123456. Do not share.", null, null);
        check("VM-ICICIT", "Payment of INR 4,990.09 has been received on your ICICI Bank Credit Card XX8015.", null, null);
        check("VM-SBIUPI", "Dear UPI user A/C X8616 debited by 4990.09 on date 14Dec26 trf to CRED Refno 634869489931 If not u? call-1800111109 -SBI", null, null);
        check("+919876543210", "I paid Rs 500 to the plumber", null, null);
        check("VM-HDFCBK", "Rs 2000 withdrawn at ATM S1AN0001 from A/c XX1234 on 14Dec. Avl Bal Rs 15,000", 2000.0, null);
        System.out.println(fail == 0 ? "\nALL PASS" : "\nFAILURES: " + fail);
        System.exit(fail);
    }
}
