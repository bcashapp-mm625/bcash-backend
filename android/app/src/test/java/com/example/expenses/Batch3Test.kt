package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch3Test {
    @Test fun payoff() { assertEquals(10, B3.payoffMonths(1000.0, 0.0, 100.0)); assertNull(B3.payoffMonths(10000.0, 24.0, 100.0)) }
    @Test fun week() { assertEquals(1378.0, B3.weekChallenge(1.0, 1.0, 52), 0.001) }
    @Test fun vat() { val (n, t) = B3.vat(114.0, 14.0, true); assertEquals(100.0, n, 0.001); assertEquals(14.0, t, 0.001) }
    @Test fun split() { assertEquals(listOf(50.0, 50.0), B3.splitUneven(100.0, listOf(1.0, 1.0))) }
    @Test fun be() { assertEquals(10.0, B3.breakEven(100.0, 20.0, 10.0)!!, 0.001); assertNull(B3.breakEven(1.0, 5.0, 5.0)) }
    @Test fun pct() { assertEquals(50.0, B3.percentChange(100.0, 150.0)!!, 0.001) }
    @Test fun goal() { assertEquals(10, B3.yearsToGoal(1000.0, 0.0, 100.0, 0.0)) }
}
