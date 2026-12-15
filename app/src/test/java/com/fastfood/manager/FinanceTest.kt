package com.fastfood.manager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceTest {
    @Test fun lineTotalMultipliesPriceByQuantity() = assertEquals(4500L, Finance.lineTotal(1500, 3))
    @Test(expected = IllegalArgumentException::class) fun zeroQuantityIsRejected() { Finance.lineTotal(1500, 0) }
    @Test(expected = IllegalArgumentException::class) fun negativePriceIsRejected() { Finance.lineTotal(-1, 1) }
    @Test fun grossProfitIsRevenueMinusCogs() = assertEquals(1950L, Finance.grossProfit(1500L * 3, 850L * 3))
    @Test fun cannotSellMoreThanStock() { assertFalse(Finance.canSell(2, 3)); assertTrue(Finance.canSell(3, 3)) }
    @Test fun cannotSellZeroOrNegative() { assertFalse(Finance.canSell(10, 0)); assertFalse(Finance.canSell(10, -1)) }
    @Test fun stockNeverGoesBelowZero() { assertEquals(-2, Finance.appliedStockDelta(2, -5)); assertEquals(0, Finance.appliedStockDelta(0, -1)) }
    @Test fun positiveDeltaIsAppliedFully() = assertEquals(7, Finance.appliedStockDelta(2, 7))
    @Test fun moneyUsesSpaceSeparators() = assertEquals("1 234 567 FCFA", Finance.formatMoney(1234567))
    @Test fun marginPercentHandlesZeroPrice() { assertNull(Finance.marginPercent(0, 10)); assertEquals(50.0, Finance.marginPercent(2000, 1000)!!, 0.001) }
}
