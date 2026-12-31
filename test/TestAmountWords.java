import com.djlal.chequeccp.AmountWords;
import java.math.BigDecimal;

public class TestAmountWords {
    static int failures = 0;
    static void check(String input, String expectedAr, String expectedFr) {
        BigDecimal v = AmountWords.parse(input);
        String ar = v == null ? "null" : AmountWords.toArabic(v);
        String fr = v == null ? "null" : AmountWords.toFrench(v);
        boolean ok = ar.equals(expectedAr) && fr.equals(expectedFr);
        if (!ok) failures++;
        System.out.println((ok ? "OK  " : "FAIL") + " " + input);
        System.out.println("     AR: " + ar + (ar.equals(expectedAr) ? "" : "   EXPECTED: " + expectedAr));
        System.out.println("     FR: " + fr + (fr.equals(expectedFr) ? "" : "   EXPECTED: " + expectedFr));
    }
    public static void main(String[] args) {
        check("0", "صفر دينار جزائري", "Zéro dinar algérien");
        check("0.50", "خمسون سنتيمًا", "Cinquante centimes");
        check("0,01", "سنتيم واحد", "Un centime");
        check("0.02", "سنتيمان", "Deux centimes");
        check("1", "دينار جزائري واحد", "Un dinar algérien");
        check("2", "ديناران جزائريان", "Deux dinars algériens");
        check("3", "ثلاثة دنانير جزائرية", "Trois dinars algériens");
        check("10", "عشرة دنانير جزائرية", "Dix dinars algériens");
        check("11", "أحد عشر دينارًا جزائريًا", "Onze dinars algériens");
        check("21", "واحد وعشرون دينارًا جزائريًا", "Vingt et un dinars algériens");
        check("70", "سبعون دينارًا جزائريًا", "Soixante-dix dinars algériens");
        check("71", "واحد وسبعون دينارًا جزائريًا", "Soixante et onze dinars algériens");
        check("77", "سبعة وسبعون دينارًا جزائريًا", "Soixante-dix-sept dinars algériens");
        check("80", "ثمانون دينارًا جزائريًا", "Quatre-vingts dinars algériens");
        check("81", "واحد وثمانون دينارًا جزائريًا", "Quatre-vingt-un dinars algériens");
        check("90", "تسعون دينارًا جزائريًا", "Quatre-vingt-dix dinars algériens");
        check("97", "سبعة وتسعون دينارًا جزائريًا", "Quatre-vingt-dix-sept dinars algériens");
        check("100", "مائة دينار جزائري", "Cent dinars algériens");
        check("101", "مائة ودينار جزائري واحد", "Cent un dinars algériens");
        check("102", "مائة وديناران جزائريان", "Cent deux dinars algériens");
        check("103", "مائة وثلاثة دنانير جزائرية", "Cent trois dinars algériens");
        check("200", "مائتا دينار جزائري", "Deux cents dinars algériens");
        check("1000", "ألف دينار جزائري", "Mille dinars algériens");
        check("1500.50", "ألف وخمسمائة دينار جزائري وخمسون سنتيمًا", "Mille cinq cents dinars algériens et cinquante centimes");
        check("2000", "ألفا دينار جزائري", "Deux mille dinars algériens");
        check("3000", "ثلاثة آلاف دينار جزائري", "Trois mille dinars algériens");
        check("11000", "أحد عشر ألفًا دينار جزائري", "Onze mille dinars algériens");
        check("80000", "ثمانون ألفًا دينار جزائري", "Quatre-vingt mille dinars algériens");
        check("100000", "مائة ألف دينار جزائري", "Cent mille dinars algériens");
        check("101000", "مائة وألف دينار جزائري", "Cent un mille dinars algériens");
        check("200000", "مائتا ألف دينار جزائري", "Deux cent mille dinars algériens");
        check("1000000", "مليون دينار جزائري", "Un million de dinars algériens");
        check("2000000", "مليونا دينار جزائري", "Deux millions de dinars algériens");
        check("3000000", "ثلاثة ملايين دينار جزائري", "Trois millions de dinars algériens");
        check("1234567.89", "مليون ومائتان وأربعة وثلاثون ألفًا وخمسمائة وسبعة وستون دينارًا جزائريًا وتسعة وثمانون سنتيمًا",
            "Un million deux cent trente-quatre mille cinq cent soixante-sept dinars algériens et quatre-vingt-neuf centimes");
        check("1000000000", "مليار دينار جزائري", "Un milliard de dinars algériens");
        check("999999999.99", "تسعمائة وتسعة وتسعون مليونًا وتسعمائة وتسعة وتسعون ألفًا وتسعمائة وتسعة وتسعون دينارًا جزائريًا وتسعة وتسعون سنتيمًا",
            "Neuf cent quatre-vingt-dix-neuf millions neuf cent quatre-vingt-dix-neuf mille neuf cent quatre-vingt-dix-neuf dinars algériens et quatre-vingt-dix-neuf centimes");
        // parsing variants
        System.out.println("parse '1 500,50' = " + AmountWords.parse("1 500,50"));
        System.out.println("parse '١٥٠٠٫٥' arabic digits = " + AmountWords.parse("١٥٠٠.٥"));
        System.out.println("parse 'abc' = " + AmountWords.parse("abc"));
        System.out.println("parse '1.234' (3 decimals) = " + AmountWords.parse("1.234"));
        System.out.println("parse '-5' = " + AmountWords.parse("-5"));
        System.out.println("format 1234567.89 = " + AmountWords.formatNumber(new BigDecimal("1234567.89")));
        // centime mode: typed in centimes, converted to dinars
        checkCentimes("150000", "1500.00");
        checkCentimes("150,000", "1500.00");
        checkCentimes("150 000", "1500.00");
        checkCentimes("4520000", "45200.00");
        checkCentimes("150050", "1500.50");
        checkCentimes("50", "0.50");
        checkCentimes("١٥٠٠٠٠", "1500.00");
        if (AmountWords.parseCentimes("abc") != null) { failures++; System.out.println("FAIL centimes abc"); }
        if (AmountWords.parseCentimes("-50") != null) { failures++; System.out.println("FAIL centimes -50"); }
        checkCentimeWords(1, "سنتيم واحد");
        checkCentimeWords(2, "سنتيمان");
        checkCentimeWords(3, "ثلاثة سنتيمات");
        checkCentimeWords(10, "عشرة سنتيمات");
        checkCentimeWords(50, "خمسون سنتيمًا");
        checkCentimeWords(100, "مائة سنتيم");
        checkCentimeWords(101, "مائة وسنتيم واحد");
        checkCentimeWords(150000, "مائة وخمسون ألفًا سنتيم");
        checkCentimeWords(1500000, "مليون وخمسمائة ألف سنتيم");
        System.out.println("formatCentimes 1500.50 = " + AmountWords.formatCentimes(new BigDecimal("1500.50")));
        System.out.println(failures == 0 ? "ALL TESTS PASSED" : failures + " FAILURES");
        if (failures > 0) System.exit(1);
    }

    static void checkCentimeWords(long n, String expected) {
        String ar = AmountWords.centimesToArabic(n);
        boolean ok = ar.equals(expected);
        if (!ok) failures++;
        System.out.println((ok ? "OK  " : "FAIL") + " centime words " + n + " = " + ar
            + (ok ? "" : "   EXPECTED: " + expected));
    }

    static void checkCentimes(String input, String expectedDinars) {
        BigDecimal v = AmountWords.parseCentimes(input);
        boolean ok = v != null && v.compareTo(new BigDecimal(expectedDinars)) == 0;
        System.out.println("centimes '" + input + "' = " + v + " DA"
            + (v == null ? "" : " | " + AmountWords.formatNumber(v) + " | " + AmountWords.toArabic(v)));
        if (!ok) { failures++; System.out.println("  FAIL expected " + expectedDinars); }
    }
}
