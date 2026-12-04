package in.bhairavi.app.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Money helpers. Amounts are {@code long} paise everywhere (₹1 = 100 paise); rates are basis points (2% = 200).
 * {@link BigDecimal} is used only inside a calculation and the result is rounded HALF_UP to paise once.
 * Never use double or float for money.
 */
public final class Money {

    public static final long PAISE_PER_RUPEE = 100L;
    public static final int BASIS_POINTS_PER_UNIT = 10_000;

    private Money() {
    }

    /** Converts a rupee amount (e.g. user input "1250.50") to paise. Rejects more than 2 decimal places. */
    public static long rupeesToPaise(BigDecimal rupees) {
        if (rupees.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Rupee amount has more than 2 decimal places: " + rupees);
        }
        return rupees.movePointRight(2).longValueExact();
    }

    /** Exact rupee value of a paise amount, scale 2. */
    public static BigDecimal paiseToRupees(long paise) {
        return BigDecimal.valueOf(paise, 2);
    }

    /** Rounds an intermediate paise value to whole paise, HALF_UP. The single rounding step of every calculation. */
    public static long roundToPaise(BigDecimal paise) {
        return paise.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** {@code paise × rateBp / 10 000}, rounded once to paise. */
    public static long applyRate(long paise, long rateBp) {
        return roundToPaise(BigDecimal.valueOf(paise)
                .multiply(BigDecimal.valueOf(rateBp))
                .divide(BigDecimal.valueOf(BASIS_POINTS_PER_UNIT)));
    }

    /**
     * Formats paise in the Indian grouping system with the rupee sign, e.g. 100000000 → "₹10,00,000.00".
     */
    public static String formatIndian(long paise) {
        boolean negative = paise < 0;
        long abs = Math.abs(paise);
        long rupees = abs / PAISE_PER_RUPEE;
        long fraction = abs % PAISE_PER_RUPEE;
        String digits = Long.toString(rupees);
        StringBuilder grouped = new StringBuilder();
        if (digits.length() <= 3) {
            grouped.append(digits);
        } else {
            String head = digits.substring(0, digits.length() - 3);
            String tail = digits.substring(digits.length() - 3);
            int firstGroup = head.length() % 2 == 0 ? 2 : 1;
            grouped.append(head, 0, firstGroup);
            for (int i = firstGroup; i < head.length(); i += 2) {
                grouped.append(',').append(head, i, i + 2);
            }
            grouped.append(',').append(tail);
        }
        return (negative ? "-" : "") + "₹" + grouped + "." + (fraction < 10 ? "0" : "") + fraction;
    }
}
