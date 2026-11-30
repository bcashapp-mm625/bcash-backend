package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch4Test {
    @Test fun fv() { assertEquals(1200.0, B4.futureValue(0.0, 100.0, 0.0, 1.0), 0.001) }
    @Test fun rate() { assertEquals(20.0, B4.savingsRate(1000.0, 800.0), 0.001) }
    @Test fun aff() { assertEquals(1200.0, B4.affordableLoan(100.0, 0.0, 12), 0.001) }
    @Test fun margin() { assertEquals(50.0, B4.margin(50.0, 100.0), 0.001); assertEquals(100.0, B4.markup(50.0, 100.0), 0.001) }
    @Test fun gold() { assertEquals(500.0, B4.goldValue(1.0, 12, 1000.0), 0.001) }
    @Test fun minOnly() { val (m, p) = B4.minOnlyPayoff(1000.0, 0.0, 10.0, 100.0); assertTrue(m in 1..30); assertEquals(1000.0, p, 0.5) }
    @Test fun inst() { val (m, t) = B4.installmentTotal(1000.0, 0.0, 10, 1.0); assertEquals(110.0, m, 0.001); assertEquals(1100.0, t, 0.001) }
    @Test fun retire() { assertEquals(3000000.0, B4.retireTarget(10000.0, 4.0), 0.001) }
}
