package com.novabank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Unit tests for rupee/paise conversion and amount validation. No database needed. */
class MoneyTest {

    @Test
    void convertsRupeesToPaise() {
        assertEquals(100000, Money.toPaise(new BigDecimal("1000")));
        assertEquals(150050, Money.toPaise(new BigDecimal("1500.50")));
        assertEquals(1, Money.toPaise(new BigDecimal("0.01")));
    }

    @Test
    void convertsPaiseToRupees() {
        assertEquals(new BigDecimal("1500.50"), Money.toRupees(150050));
        assertEquals(new BigDecimal("0.30"), Money.toRupees(10 + 20));
    }

    @Test
    void rejectsMissingZeroAndNegativeAmounts() {
        assertThrows(ApiException.class, () -> Money.toPaise(null));
        assertThrows(ApiException.class, () -> Money.toPaise(BigDecimal.ZERO));
        assertThrows(ApiException.class, () -> Money.toPaise(new BigDecimal("-5")));
    }

    @Test
    void rejectsMoreThanTwoDecimals() {
        assertThrows(ApiException.class, () -> Money.toPaise(new BigDecimal("1.234")));
        // trailing zeros are fine
        assertEquals(123, Money.toPaise(new BigDecimal("1.2300")));
    }

    @Test
    void rejectsAmountsOverTheLimit() {
        assertEquals(1_000_000_000L, Money.toPaise(new BigDecimal("10000000")));
        assertThrows(ApiException.class, () -> Money.toPaise(new BigDecimal("10000000.01")));
    }
}
