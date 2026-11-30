package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch10Test {
    @Test fun basics() {
        assertEquals(30000.0, B10.emergencyFund(5000.0, 6), 0.001)
        assertEquals(20.0, B10.savingsRate(10000.0, 2000.0), 0.001)
        assertEquals(12.0, B10.yearsToDouble(6.0), 0.001)
        assertEquals(80.0, B10.discountPrice(100.0, 20.0), 0.001)
        assertEquals(20.0, B10.discountPct(100.0, 80.0), 0.001)
        assertEquals(14.0, B10.vatInclusive(114.0, 14.0), 0.001)
        assertEquals(10.0, B10.fuelCost(100.0, 10.0, 1.0), 0.001)
    }
    @Test fun rule() { assertEquals(2000.0, B10.rule503020(10000.0).third, 0.001) }
    @Test fun real() { assertEquals(0.0, B10.realReturn(10.0, 10.0), 0.001) }
    @Test fun fv() { assertEquals(1200.0, B10.futureValueMonthly(100.0, 0.0, 1.0), 0.001); assertTrue(B10.futureValueMonthly(100.0, 12.0, 1.0) > 1200.0) }
    @Test fun payoff() { assertEquals(10, B10.monthsToPayOff(1000.0, 100.0, 0.0)); assertEquals(-1, B10.monthsToPayOff(1000.0, 5.0, 24.0)) }
}
