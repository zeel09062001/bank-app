package com.novabank;

import java.math.BigDecimal;

/** Converts between rupees (what the API uses) and paise (what the database stores). */
public final class Money {

    /** Largest amount allowed in one transaction: ₹1 crore. */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("10000000");

    private Money() {
    }

    /** Validates a rupee amount and returns it in paise. */
    public static long toPaise(BigDecimal rupees) {
        if (rupees == null) {
            throw ApiException.badRequest("Amount is required");
        }
        if (rupees.signum() <= 0) {
            throw ApiException.badRequest("Amount must be a positive number");
        }
        if (rupees.stripTrailingZeros().scale() > 2) {
            throw ApiException.badRequest("Amount can have at most 2 decimal places");
        }
        if (rupees.compareTo(MAX_AMOUNT) > 0) {
            throw ApiException.badRequest("Amount exceeds the per-transaction limit of ₹1,00,00,000");
        }
        return rupees.movePointRight(2).longValueExact();
    }

    /** Converts paise to rupees with 2 decimals, e.g. 150050 -> 1500.50 */
    public static BigDecimal toRupees(long paise) {
        return BigDecimal.valueOf(paise, 2);
    }
}
