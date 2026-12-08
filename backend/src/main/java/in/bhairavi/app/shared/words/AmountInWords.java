package in.bhairavi.app.shared.words;

import java.util.ArrayList;
import java.util.List;

/**
 * Rupee amounts in words in the Indian system (thousand, lakh, crore), in English and Marathi, for the investment
 * note and the calculation preview (INVT-06). Input is paise. Marathi spellings of 1–99 follow common usage and are
 * to be signed off by the client with the sample note (TRD risks: Marathi rendering, week 3).
 */
public final class AmountInWords {

    private static final String[] EN_ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] EN_TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty",
        "Ninety"};

    /** Marathi words for 0–99 (index = number); 1–99 are irregular and must be listed. */
    private static final String[] MR = {"",
        "एक", "दोन", "तीन", "चार", "पाच", "सहा", "सात", "आठ", "नऊ", "दहा",
        "अकरा", "बारा", "तेरा", "चौदा", "पंधरा", "सोळा", "सतरा", "अठरा", "एकोणीस", "वीस",
        "एकवीस", "बावीस", "तेवीस", "चोवीस", "पंचवीस", "सव्वीस", "सत्तावीस", "अठ्ठावीस", "एकोणतीस", "तीस",
        "एकतीस", "बत्तीस", "तेहेतीस", "चौतीस", "पस्तीस", "छत्तीस", "सदतीस", "अडतीस", "एकोणचाळीस", "चाळीस",
        "एक्केचाळीस", "बेचाळीस", "त्रेचाळीस", "चव्वेचाळीस", "पंचेचाळीस", "सेहेचाळीस", "सत्तेचाळीस", "अठ्ठेचाळीस", "एकोणपन्नास", "पन्नास",
        "एक्कावन्न", "बावन्न", "त्रेपन्न", "चोपन्न", "पंचावन्न", "छप्पन्न", "सत्तावन्न", "अठ्ठावन्न", "एकोणसाठ", "साठ",
        "एकसष्ठ", "बासष्ठ", "त्रेसष्ठ", "चौसष्ठ", "पासष्ठ", "सहासष्ठ", "सदुसष्ठ", "अडुसष्ठ", "एकोणसत्तर", "सत्तर",
        "एक्काहत्तर", "बाहत्तर", "त्र्याहत्तर", "चौऱ्याहत्तर", "पंच्याहत्तर", "शहात्तर", "सत्याहत्तर", "अठ्ठ्याहत्तर", "एकोणऐंशी", "ऐंशी",
        "एक्याऐंशी", "ब्याऐंशी", "त्र्याऐंशी", "चौऱ्याऐंशी", "पंच्याऐंशी", "शहाऐंशी", "सत्त्याऐंशी", "अठ्ठ्याऐंशी", "एकोणनव्वद", "नव्वद",
        "एक्क्याण्णव", "ब्याण्णव", "त्र्याण्णव", "चौऱ्याण्णव", "पंच्याण्णव", "शहाण्णव", "सत्त्याण्णव", "अठ्ठ्याण्णव", "नव्व्याण्णव"};

    private AmountInWords() {
    }

    /** e.g. 100000000 → "Ten Lakh Rupees Only"; 125050 → "One Thousand Two Hundred Fifty Rupees and Fifty Paise Only". */
    public static String english(long paise) {
        requireNonNegative(paise);
        long rupees = paise / 100;
        int p = (int) (paise % 100);
        String r = rupees == 0 ? "Zero" : indian(rupees, AmountInWords::englishBelowThousand, "Thousand", "Lakh", "Crore");
        String text = r + (rupees == 1 ? " Rupee" : " Rupees");
        if (p > 0) {
            text += " and " + englishBelowHundred(p) + " Paise";
        }
        return text + " Only";
    }

    /** e.g. 100000000 → "दहा लाख रुपये मात्र"; 2000000 → "वीस हजार रुपये मात्र". */
    public static String marathi(long paise) {
        requireNonNegative(paise);
        long rupees = paise / 100;
        int p = (int) (paise % 100);
        String r = rupees == 0 ? "शून्य" : indian(rupees, AmountInWords::marathiBelowThousand, "हजार", "लाख", "कोटी");
        String text = r + (rupees == 1 ? " रुपया" : " रुपये");
        if (p > 0) {
            text += " आणि " + marathiBelowHundred(p) + " पैसे";
        }
        return text + " मात्र";
    }

    /** Marathi word for 1–99. */
    public static String marathiBelowHundred(int n) {
        if (n < 1 || n > 99) {
            throw new IllegalArgumentException("Expected 1–99: " + n);
        }
        return MR[n];
    }

    /** Splits into crore / lakh / thousand / rest; crores above 99 are themselves written in the Indian system. */
    private static String indian(long n, java.util.function.IntFunction<String> belowThousand, String thousand,
            String lakh, String crore) {
        List<String> parts = new ArrayList<>();
        long crores = n / 10_000_000;
        int lakhs = (int) (n / 100_000 % 100);
        int thousands = (int) (n / 1_000 % 100);
        int rest = (int) (n % 1_000);
        if (crores > 0) {
            parts.add(indian(crores, belowThousand, thousand, lakh, crore) + " " + crore);
        }
        if (lakhs > 0) {
            parts.add(belowThousand.apply(lakhs) + " " + lakh);
        }
        if (thousands > 0) {
            parts.add(belowThousand.apply(thousands) + " " + thousand);
        }
        if (rest > 0) {
            parts.add(belowThousand.apply(rest));
        }
        return String.join(" ", parts);
    }

    private static String englishBelowThousand(int n) {
        String hundreds = n >= 100 ? EN_ONES[n / 100] + " Hundred" : "";
        String rest = n % 100 == 0 ? "" : englishBelowHundred(n % 100);
        return (hundreds + " " + rest).trim();
    }

    private static String englishBelowHundred(int n) {
        return n < 20 ? EN_ONES[n] : (EN_TENS[n / 10] + " " + EN_ONES[n % 10]).trim();
    }

    /** 100 is "शंभर", 1xx is "एकशे …", 200–900 are "दोनशे" … "नऊशे". */
    private static String marathiBelowThousand(int n) {
        int h = n / 100;
        int rest = n % 100;
        String hundreds = h == 0 ? "" : h == 1 ? (rest == 0 ? "शंभर" : "एकशे") : MR[h] + "शे";
        return (hundreds + " " + (rest == 0 ? "" : MR[rest])).trim();
    }

    private static void requireNonNegative(long paise) {
        if (paise < 0) {
            throw new IllegalArgumentException("Amount must not be negative");
        }
    }
}
