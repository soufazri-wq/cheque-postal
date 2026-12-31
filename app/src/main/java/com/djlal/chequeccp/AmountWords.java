package com.djlal.chequeccp;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pure amount-to-words conversion (no Android), Arabic and French cheque style. */
public final class AmountWords {
    private AmountWords() {}

    public static final BigDecimal MAX = new BigDecimal("999999999999.99");

    /** Parse user input: accepts '.' or ',' decimal, spaces, Arabic-Indic digits. Null if invalid. */
    public static BigDecimal parse(String s) {
        if (s == null) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '٠' && c <= '٩') c = (char) ('0' + (c - '٠'));
            else if (c >= '۰' && c <= '۹') c = (char) ('0' + (c - '۰'));
            if (c == ' ' || c == ' ' || c == ' ' || c == '\'') continue;
            b.append(c);
        }
        String t = b.toString().trim();
        if (t.isEmpty()) return null;
        // If both separators present, the last one is decimal, the other grouping.
        int dot = t.lastIndexOf('.'), comma = t.lastIndexOf(',');
        if (dot >= 0 && comma >= 0) {
            if (comma > dot) t = t.replace(".", "").replace(',', '.');
            else t = t.replace(",", "");
        } else if (comma >= 0) {
            // single comma with 1-2 digits after = decimal; else grouping
            String after = t.substring(comma + 1);
            if (t.indexOf(',') == comma && after.length() <= 2) t = t.replace(',', '.');
            else t = t.replace(",", "");
        } else if (dot >= 0 && t.indexOf('.') != dot) {
            return null;
        }
        try {
            BigDecimal v = new BigDecimal(t);
            if (v.signum() < 0) return null;
            if (v.scale() > 2) {
                // more than 2 decimals: reject rather than silently round money
                if (v.remainder(new BigDecimal("0.01")).signum() != 0) return null;
                v = v.setScale(2, RoundingMode.UNNECESSARY);
            }
            return v.setScale(2, RoundingMode.UNNECESSARY);
        } catch (Exception e) {
            return null;
        }
    }

    /** Parse an amount written in centimes (integer, thousand separators
     *  space/comma/dot allowed, e.g. 150,000) and return it in dinars. Null if invalid. */
    public static BigDecimal parseCentimes(String s) {
        if (s == null) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') c = (char) ('0' + (c - '\u0660'));
            else if (c >= '\u06F0' && c <= '\u06F9') c = (char) ('0' + (c - '\u06F0'));
            if (c == ' ' || c == '\u00A0' || c == '\u202F' || c == '\'' || c == ',' || c == '.') continue;
            if (c < '0' || c > '9') return null;
            b.append(c);
        }
        if (b.length() == 0) return null;
        try {
            return new BigDecimal(b.toString()).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY);
        } catch (Exception e) { return null; }
    }

    /** Grouped centime count of a dinar amount, e.g. 1500.50 -> "150 050". */
    public static String formatCentimes(BigDecimal dinars) {
        String ip = dinars.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toPlainString();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ip.length(); i++) {
            if (i > 0 && (ip.length() - i) % 3 == 0) out.append(' ');
            out.append(ip.charAt(i));
        }
        return out.toString();
    }

    public static String formatNumber(BigDecimal v) {
        String s = v.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
        int dot = s.indexOf('.');
        String ip = s.substring(0, dot), fp = s.substring(dot + 1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ip.length(); i++) {
            if (i > 0 && (ip.length() - i) % 3 == 0) out.append(' ');
            out.append(ip.charAt(i));
        }
        return out.toString() + "," + fp;
    }

    private static long dinars(BigDecimal v) { return v.longValue(); }
    private static int centimes(BigDecimal v) {
        return v.remainder(BigDecimal.ONE).movePointRight(2).intValue();
    }

    // ---------------- Arabic ----------------
    private static final String[] AR_ONES = {"", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة"};
    private static final String[] AR_TEENS = {"عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر"};
    private static final String[] AR_TENS = {"", "", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون"};
    private static final String[] AR_HUNDREDS = {"", "مائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة", "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة"};

    private static String arBelow100(int n) {
        if (n < 10) return AR_ONES[n];
        if (n < 20) return AR_TEENS[n - 10];
        int t = n / 10, u = n % 10;
        if (u == 0) return AR_TENS[t];
        return AR_ONES[u] + " و" + AR_TENS[t];
    }

    private static String arBelow1000(int n) {
        int h = n / 100, r = n % 100;
        if (h == 0) return arBelow100(r);
        if (r == 0) return AR_HUNDREDS[h];
        return AR_HUNDREDS[h] + " و" + arBelow100(r);
    }

    /** group (1..999) with a scale: forms = singular, dual, plural(3-10), accusative(11-99). */
    private static String arScale(int g, String[] f) {
        if (g == 1) return f[0];
        if (g == 2) return f[1];
        int r = g % 100;
        if (r == 1) { // e.g. 101000 -> مائة وألف
            String w = arBelow1000(g); // ends with "وواحد"
            return w.substring(0, w.length() - "واحد".length()) + f[0];
        }
        if (r == 2) {
            String w = arBelow1000(g); // ends with "واثنان"
            return w.substring(0, w.length() - "اثنان".length()) + f[1];
        }
        if (r >= 3 && r <= 10) return arBelow1000(g) + " " + f[2];
        if (r >= 11 && r <= 99) return arBelow1000(g) + " " + f[3];
        String w = arBelow1000(g);
        if (w.endsWith("ان")) w = w.substring(0, w.length() - 1); // مائتا ألف
        return w + " " + f[0]; // r==0: مائة ألف
    }

    public static String arNumber(long n) {
        if (n == 0) return "صفر";
        String[][] scales = {
            {"مليار", "ملياران", "مليارات", "مليارًا"},
            {"مليون", "مليونان", "ملايين", "مليونًا"},
            {"ألف", "ألفان", "آلاف", "ألفًا"}
        };
        long[] divisors = {1000000000L, 1000000L, 1000L};
        StringBuilder out = new StringBuilder();
        long rest = n;
        for (int i = 0; i < 3; i++) {
            int g = (int) (rest / divisors[i]);
            rest %= divisors[i];
            if (g > 0) {
                if (out.length() > 0) out.append(" و");
                out.append(arScale(g, scales[i]));
            }
        }
        if (rest > 0) {
            if (out.length() > 0) out.append(" و");
            out.append(arBelow1000((int) rest));
        }
        return out.toString();
    }

    private static String arCurrency(long n, String one, String two, String few, String acc) {
        // one=دينار جزائري, two=ديناران جزائريان, few=دنانير جزائرية, acc=دينارًا جزائريًا
        if (n == 0) return "صفر " + one;
        if (n == 1) return one + " واحد";
        if (n == 2) return two;
        long r = n % 100;
        if (r == 1) {
            String w = arNumber(n);
            return w.substring(0, w.length() - "واحد".length()) + one + " واحد";
        }
        if (r == 2) {
            String w = arNumber(n);
            return w.substring(0, w.length() - "اثنان".length()) + two;
        }
        if (r >= 3 && r <= 10) return arNumber(n) + " " + few;
        if (r >= 11 && r <= 99) return arNumber(n) + " " + acc;
        String w = arNumber(n);
        if (w.endsWith("ان")) w = w.substring(0, w.length() - 1); // ألفا دينار، مائتا دينار
        return w + " " + one;
    }

    /** A centime count itself in Arabic words, e.g. 1500000 -> مليون وخمسمائة ألف سنتيم. */
    public static String centimesToArabic(long n) {
        return arCurrency(n, "سنتيم", "سنتيمان", "سنتيمات", "سنتيمًا");
    }

    public static String toArabic(BigDecimal v) {
        long d = dinars(v);
        int c = centimes(v);
        String dinarPart = (d == 0 && c > 0) ? null
            : arCurrency(d, "دينار جزائري", "ديناران جزائريان", "دنانير جزائرية", "دينارًا جزائريًا");
        String centPart = null;
        if (c > 0) {
            if (c == 1) centPart = "سنتيم واحد";
            else if (c == 2) centPart = "سنتيمان";
            else if (c <= 10) centPart = arBelow100(c) + " سنتيمات";
            else centPart = arBelow100(c) + " سنتيمًا";
        }
        if (dinarPart == null) return centPart;
        if (centPart == null) return dinarPart;
        return dinarPart + " و" + centPart;
    }

    // ---------------- French ----------------
    private static final String[] FR_ONES = {"", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
        "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"};
    private static final String[] FR_TENS = {"", "", "vingt", "trente", "quarante", "cinquante", "soixante"};

    /** terminal=true when nothing numeric follows (s on quatre-vingts / cents kept). */
    private static String frBelow100(int n, boolean terminal) {
        if (n < 20) return FR_ONES[n];
        int t = n / 10, u = n % 10;
        if (t <= 6) {
            if (u == 0) return FR_TENS[t];
            if (u == 1) return FR_TENS[t] + " et un";
            return FR_TENS[t] + "-" + FR_ONES[u];
        }
        if (t == 7) { // 70..79 = soixante + 10..19
            if (u == 1) return "soixante et onze";
            return "soixante-" + FR_ONES[10 + u];
        }
        if (t == 8) {
            if (u == 0) return terminal ? "quatre-vingts" : "quatre-vingt";
            return "quatre-vingt-" + FR_ONES[u];
        }
        // 90..99
        return "quatre-vingt-" + FR_ONES[10 + u];
    }

    private static String frBelow1000(int n, boolean terminal) {
        int h = n / 100, r = n % 100;
        StringBuilder out = new StringBuilder();
        if (h > 0) {
            if (h > 1) out.append(FR_ONES[h]).append(' ');
            out.append("cent");
            if (h > 1 && r == 0 && terminal) out.append('s');
        }
        if (r > 0) {
            if (out.length() > 0) out.append(' ');
            out.append(frBelow100(r, terminal));
        }
        return out.toString();
    }

    public static String frNumber(long n) {
        if (n == 0) return "zéro";
        StringBuilder out = new StringBuilder();
        long milliards = n / 1000000000L;
        long millions = (n / 1000000L) % 1000;
        long mille = (n / 1000L) % 1000;
        long rest = n % 1000;
        if (milliards > 0) {
            out.append(frBelow1000((int) milliards, true))
               .append(milliards == 1 ? " milliard" : " milliards");
        }
        if (millions > 0) {
            if (out.length() > 0) out.append(' ');
            out.append(frBelow1000((int) millions, true))
               .append(millions == 1 ? " million" : " millions");
        }
        if (mille > 0) {
            if (out.length() > 0) out.append(' ');
            if (mille > 1) out.append(frBelow1000((int) mille, false)).append(' ');
            out.append("mille");
        }
        if (rest > 0) {
            if (out.length() > 0) out.append(' ');
            out.append(frBelow1000((int) rest, true));
        }
        return out.toString();
    }

    public static String toFrench(BigDecimal v) {
        long d = dinars(v);
        int c = centimes(v);
        String dinarPart = null;
        if (d > 0 || c == 0) {
            String words = frNumber(d);
            String noun = (d <= 1) ? "dinar algérien" : "dinars algériens";
            // un million de dinars / deux milliards de dinars when exact scale
            String de = (d >= 1000000 && d % 1000000 == 0) ? " de " : " ";
            dinarPart = words + de + noun;
        }
        String centPart = null;
        if (c > 0) centPart = frBelow100(c, true) + (c == 1 ? " centime" : " centimes");
        String result;
        if (dinarPart == null) result = centPart;
        else if (centPart == null) result = dinarPart;
        else result = dinarPart + " et " + centPart;
        return Character.toUpperCase(result.charAt(0)) + result.substring(1);
    }
}
