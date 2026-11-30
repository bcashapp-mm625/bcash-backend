package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch8Test {
    private val now = 1_700_000_000_000L
    @Test fun goals() { assertTrue(B8.goals(listOf(listOf("سيارة", "1000", "250"))).contains("25٪")); assertTrue(B8.goals(emptyList()).isNotBlank()) }
    @Test fun due() { assertTrue(B8.daysToDue(1, now) in 0..30); assertEquals(0, B8.daysToDue(java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.DAY_OF_MONTH), now)) }
    @Test fun bills() { val s = B8.bills(listOf(listOf("كهربا", "300", "5"), listOf("نت", "200", "20")), now); assertTrue(s.contains("500")) }
    @Test fun shop() { assertTrue(B8.shopping(listOf(listOf("لبن", "10", "3"))).contains("30")) }
    @Test fun price() { val s = B8.priceLog(listOf(listOf("زيت", "50"), listOf("زيت", "60"))); assertTrue(s.contains("+20")) }
    @Test fun car() { val s = B8.carLog(listOf(listOf("a", "400", "40", "800"))); assertTrue(s.contains("10")) }
    @Test fun inc() { assertTrue(B8.expectedIncome(listOf(listOf("مرتب", "5000")), emptyList(), now).contains("5")) }
    @Test fun merchants() { assertTrue(B8.merchantBudgets(emptyList(), now, listOf(listOf("x", "100"))).contains("0٪")) }
}
