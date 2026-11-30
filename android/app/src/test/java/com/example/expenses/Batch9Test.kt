package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch9Test {
    @Test fun cert() { assertEquals(150.0, B9.certMonthly(12000.0, 15.0), 0.001); assertTrue(B9.certCompound(1000.0, 12.0, 1.0) > 1120.0) }
    @Test fun flat() { val r = B9.flatToReducing(10.0, 12); assertTrue(r > 10.0 && r < 25.0) }
    @Test fun card() { assertEquals(100.0, B9.cardInterest(1000.0, 36.5, 100), 0.001) }
    @Test fun cb() { assertEquals(50.0, B9.cashbackValue(5000.0, 5.0, 50.0), 0.001); assertEquals(250.0, B9.cashbackValue(5000.0, 5.0, 0.0), 0.001) }
    @Test fun spread() { assertEquals(2.0, B9.spread(50.0, 51.0), 0.001) }
    @Test fun split() { assertEquals(30.0, B9.splitTwo(100.0, 30.0).first, 0.001) }
    @Test fun target() { assertEquals(100.0, B9.targetMonthly(1200.0, 12, 0.0), 0.001); assertTrue(B9.targetMonthly(1200.0, 12, 12.0) < 100.0) }
    @Test fun hold() { assertTrue(B9.breakEvenHold(100.0, 1.0) > 102.0) }
}
