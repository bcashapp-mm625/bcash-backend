package com.example.expenses

import org.junit.Assert.*
import org.junit.Test
import java.util.*

class ReportsTest {
    private fun tx(a: Double, t: String, p: String, d: Long) = Tx(amount = a, type = t, party = p, sender = "S", body = "b$d$a", date = d)
    @Test fun topAndMerchants() {
        val l = listOf(tx(50.0, "OUT", "A", 1), tx(200.0, "OUT", "B", 2), tx(30.0, "OUT", "A", 3), tx(900.0, "IN", "C", 4))
        assertEquals(200.0, Reports.top(l, 1)[0].amount, 0.0)
        val m = Reports.merchants(l, 5)
        assertEquals("B", m[0].first); assertEquals(2, m[1].second); assertEquals(80.0, m[1].third, 0.0)
    }
    @Test fun monthCompare() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 15, 12, 0, 0) }.timeInMillis
        val cur = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 5, 10, 0, 0) }.timeInMillis
        val prev = Calendar.getInstance().apply { set(2026, Calendar.FEBRUARY, 5, 10, 0, 0) }.timeInMillis
        val late = Calendar.getInstance().apply { set(2026, Calendar.FEBRUARY, 25, 10, 0, 0) }.timeInMillis
        val c = Reports.monthCompare(listOf(tx(100.0, "OUT", "A", cur), tx(40.0, "OUT", "A", prev), tx(999.0, "OUT", "A", late)), now)
        assertEquals(100.0, c.curOut, 0.0); assertEquals(40.0, c.prevOut, 0.0)
        assertEquals("+150%", Reports.pct(100.0, 40.0)); assertEquals("جديد", Reports.pct(5.0, 0.0))
    }
}

class ExportTest {
    @Test fun csvEscapes() {
        val t = Tx(amount = 12.5, type = "OUT", party = "A, \"B\"", sender = "S", body = "x", date = 0L)
        val out = Export.csv(listOf(t), { "n1" }, { listOf("شغل") })
        val row = out.lines()[1]
        assertTrue(row.contains("12.50")); assertTrue(row.contains("\"A, \"\"B\"\"\"")); assertTrue(row.endsWith("شغل,n1"))
        assertEquals(2, out.trim().lines().size)
    }
}

class DigitsTest {
    @Test fun arabicDigits() {
        Th.arabicDigits.value = true
        assertEquals("١٬٢٣٤٫٥٠", Th.digits("1,234.50"))
        Th.arabicDigits.value = false
        assertEquals("1,234.50", Th.digits("1,234.50"))
    }
}

class DebtsTest {
    @Test fun totals() {
        val now = 1_000_000L
        val l = listOf(Debt(1, "a", 100.0, true, 0, false, ""), Debt(2, "b", 50.0, false, 500, false, ""), Debt(3, "c", 70.0, true, 900, true, ""), Debt(4, "d", 20.0, true, 2_000_000, false, ""))
        val t = Debts.totals(l, now)
        assertEquals(120.0, t.first, 0.0); assertEquals(50.0, t.second, 0.0); assertEquals(1, t.third)
    }
}

class UnusualTest {
    private fun o(i: Long, a: Double, d: Long) = Tx(id = i, amount = a, type = "OUT", party = "p", sender = "S", body = "b$i", date = d)
    @Test fun flagsBigOnly() {
        val day = 86_400_000L
        val l = (1..10).map { o(it.toLong(), 50.0, it * day) } + o(11, 600.0, 11 * day) + o(12, 300.0, 12 * day)
        assertEquals(setOf(11L), Unusual.ids(l))
        assertTrue(Unusual.ids(l.take(5)).isEmpty())
        assertTrue(Unusual.ids(l, setOf(11L)).isEmpty())
    }
}

class RuleTest {
    @Test fun rule502030() { val r = Reports.rule(10000.0); assertEquals(5000.0, r.first, 0.001); assertEquals(3000.0, r.second, 0.001); assertEquals(2000.0, r.third, 0.001) }
}

class BillsTest {
    @Test fun daysUntil() {
        val c = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 29) }
        assertEquals(0, Bills.daysUntil(28, Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28) }))
        assertEquals(3, Bills.daysUntil(2, c))
        assertEquals(6, Bills.daysUntil(4, Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28) }))
    }
}

class WrappedTest {
    @Test fun wrapped() {
        val d = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 3, 10, 0, 0) }.timeInMillis
        val e = Calendar.getInstance().apply { set(2026, Calendar.APRIL, 3, 10, 0, 0) }.timeInMillis
        val old = Calendar.getInstance().apply { set(2025, Calendar.APRIL, 3, 10, 0, 0) }.timeInMillis
        fun t(a: Double, ty: String, p: String, dt: Long) = Tx(amount = a, type = ty, party = p, sender = "S", body = "b$a$dt", date = dt)
        val w = Reports.wrapped(listOf(t(100.0, "OUT", "X", d), t(300.0, "OUT", "Y", e), t(50.0, "IN", "Z", e), t(999.0, "OUT", "Q", old)), 2026)
        assertEquals(3, w.count); assertEquals(400.0, w.out, 0.0); assertEquals(50.0, w.inc, 0.0)
        assertEquals("Y", w.topMerchant!!.first); assertEquals(Calendar.APRIL, w.busyMonth); assertEquals(200.0, w.avgMonthOut, 0.0)
    }
}

class ToolsTest {
    @Test fun jam() {
        val j = Jam3eya(1, "x", 1000.0, 10, 2026 * 12 + 0, 4)
        val s = Tools.status(j, 2026 * 12 + 1)
        assertEquals(2, s.month); assertEquals(2000.0, s.paid, 0.0); assertEquals(10000.0, s.payout, 0.0); assertEquals(2, s.monthsToTurn); assertEquals(8000.0, s.remainingToPay, 0.0)
        assertTrue(Tools.status(j, 2026 * 12 + 10).finished)
    }
    @Test fun split() { val r = Tools.split(300.0, 3, 10.0); assertEquals(110.0, r.first, 0.001); assertEquals(30.0, r.second, 0.001); assertEquals(100.0, Tools.split(100.0, 0, 0.0).first, 0.001) }
}

class NetWorthTest { @Test fun nw() { assertEquals(850.0, Reports.netWorth(1000.0, 100.0, 250.0), 0.0) } }

class Budget2Test {
    @Test fun carry() { assertEquals(300.0, Budget2.carry(1000.0, 700.0), 0.0); assertEquals(0.0, Budget2.carry(1000.0, 1200.0), 0.0); assertEquals(0.0, Budget2.carry(0.0, 0.0), 0.0) }
    @Test fun weekStartIsSaturday() {
        val wed = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 25, 15, 0, 0) }.timeInMillis
        val c = Calendar.getInstance().apply { timeInMillis = Budget2.weekStart(wed) }
        assertEquals(Calendar.SATURDAY, c.get(Calendar.DAY_OF_WEEK)); assertEquals(21, c.get(Calendar.DAY_OF_MONTH))
        val sat = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28, 9, 0, 0) }.timeInMillis
        assertEquals(28, Calendar.getInstance().apply { timeInMillis = Budget2.weekStart(sat) }.get(Calendar.DAY_OF_MONTH))
    }
}

class BillAlertTest { @Test fun due() { assertTrue(BillAlert.due(0, 9)); assertTrue(BillAlert.due(1, 14)); assertFalse(BillAlert.due(2, 14)); assertFalse(BillAlert.due(0, 7)) } }

class PlanTest {
    @Test fun plan() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 15) }.timeInMillis
        fun t(a: Double, m: Int, p: String) = Tx(amount = a, type = "OUT", party = p, sender = "S", body = "b$a$m$p", date = Calendar.getInstance().apply { set(2026, m, 10) }.timeInMillis)
        val r = Reports.planNext(listOf(t(300.0, Calendar.AUGUST, "x"), t(300.0, Calendar.SEPTEMBER, "x"), t(300.0, Calendar.OCTOBER, "x"), t(5000.0, Calendar.NOVEMBER, "x"), t(1000.0, Calendar.JULY, "x")), now)
        assertEquals(1, r.size); assertEquals(300.0, r[0].second, 0.0)
    }
}

class WidgetTest { @Test fun text() { assertEquals("--", BalanceWidget.text(null, false)); assertEquals("••••", BalanceWidget.text(5.0, true)); assertEquals("1,234.50 ج.م", BalanceWidget.text(1234.5, false)) } }

class CrashTest {
    @Test fun sanitizeStripsMessage() {
        val e = IllegalStateException("phone 01012345678 balance 500")
        val s = CrashLog.sanitize(e, "1.0")
        assertTrue(s.contains("IllegalStateException")); assertFalse(s.contains("0101")); assertFalse(s.contains("balance"))
        assertTrue(s.contains("CrashTest"))
    }
}

class SubsTest {
    private fun tx(party: String, amt: Double, daysAgo: Int) = Tx(amount = amt, type = "OUT", party = party, sender = "s", body = "b", date = System.currentTimeMillis() - daysAgo * 86_400_000L)
    @Test fun detectsMonthly() {
        val l = listOf(tx("Netflix", 200.0, 5), tx("Netflix", 200.0, 35), tx("Netflix", 205.0, 65), tx("Cafe", 50.0, 3), tx("Cafe", 90.0, 33))
        val r = Subs.detect(l)
        assertEquals(1, r.size); assertEquals("Netflix", r[0].party)
    }
    @Test fun ignoresVaryingAmounts() {
        val l = listOf(tx("Shop", 100.0, 5), tx("Shop", 300.0, 35), tx("Shop", 50.0, 65))
        assertTrue(Subs.detect(l).isEmpty())
    }
}

class CardsTest {
    @Test fun parses() {
        assertEquals("1234", Cards.last4("تم الخصم من كارت ****1234 بمبلغ 50"))
        assertEquals("5678", Cards.last4("بطاقة تنتهي ب ٥٦٧٨"))
        assertNull(Cards.last4("رصيدك 12345 جنيه"))
        assertNull(Cards.last4("محفظتك 01012345678"))
    }
}

class PdfLinesTest {
    @Test fun capsRows() {
        val l = (1..500).map { Tx(amount = it.toDouble(), type = "OUT", party = "p$it", sender = "s", body = "b", date = it * 1000L) }
        val r = PdfExport.lines(l)
        assertEquals(PdfExport.MAX_ROWS, r.size)
        assertTrue(r[0].contains("p500"))
    }
}

class ContactNamesTest {
    @Test fun phoneDetect() {
        assertTrue(ContactNames.isPhone("01012345678"))
        assertTrue(ContactNames.isPhone("+20 101 234 5678"))
        assertTrue(ContactNames.isPhone("٠١٠١٢٣٤٥٦٧٨"))
        assertFalse(ContactNames.isPhone("Ahmed 01012345678"))
        assertFalse(ContactNames.isPhone("12345"))
    }
}

class DemoTest {
    @Test fun sampleIsMarkedAndNegativeIds() {
        val s = Demo.sample(1_000_000_000_000L)
        assertEquals(10, s.size)
        assertTrue(s.all { it.id < 0 && it.sender == "DEMO" })
        assertTrue(s.any { it.type == "IN" } && s.any { it.type == "OUT" })
    }
}

class ShareTxTest {
    @Test fun noBodyNoPhone() {
        val t = Tx(1, 250.0, "OUT", "أحمد", "VF", "secret body 0101", 1_700_000_000_000L, "01012345678")
        val s = ShareTx.text(t, "أحمد")
        assertTrue(s.contains("صرفت 250 ج.م إلى أحمد"))
        assertFalse(s.contains("secret")); assertFalse(s.contains("0101"))
    }
}

class DayStatsTest {
    private fun o(a: Double, t: Long) = Tx(1, a, "OUT", "x", "s", "b", t, "")
    @Test fun counts() {
        val d = 86_400_000L; val base = 1_700_000_000_000L
        val out = listOf(o(100.0, base), o(50.0, base + 1000), o(70.0, base + 2 * d))
        assertEquals(2, DayStats.spendDays(out))
        assertEquals(3, DayStats.noSpendDays(5, out))
        assertEquals(0, DayStats.noSpendDays(1, out))
        assertEquals(150.0, DayStats.topDayTotal(out), 0.001)
        assertEquals(0.0, DayStats.topDayTotal(emptyList()), 0.001)
    }
}

class WeekdayTest {
    @Test fun top() {
        val c = java.util.Calendar.getInstance(); c.set(2026, 10, 1, 12, 0, 0) // الأحد
        val sun = c.timeInMillis; val mon = sun + 86_400_000L
        val out = listOf(Tx(1, 10.0, "OUT", "x", "s", "b", sun, ""), Tx(2, 90.0, "OUT", "x", "s", "b", mon, ""))
        val t = DayStats.topWeekday(out)!!
        assertEquals(java.util.Calendar.MONDAY, t.first); assertEquals(90.0, t.second, 0.001)
        assertNull(DayStats.topWeekday(emptyList()))
        assertEquals("الاتنين", DayStats.weekdayName(t.first))
    }
}

class SavingsRateTest {
    @Test fun rate() {
        assertEquals(60, DayStats.savingsRate(1000.0, 400.0))
        assertEquals(-50, DayStats.savingsRate(1000.0, 1500.0))
        assertNull(DayStats.savingsRate(0.0, 100.0))
    }
}

class LongestGapTest {
    private fun o(t: Long) = Tx(1, 5.0, "OUT", "x", "s", "b", t, "")
    @Test fun gap() {
        val d = 86_400_000L; val b = 1_700_000_000_000L
        assertEquals(3, DayStats.longestGap(listOf(o(b), o(b + d), o(b + 5 * d))))
        assertEquals(0, DayStats.longestGap(listOf(o(b), o(b + 1000))))
        assertEquals(0, DayStats.longestGap(emptyList()))
    }
}

class PartOfDayTest {
    private fun at(h: Int, a: Double): Tx { val c = java.util.Calendar.getInstance(); c.set(2026, 10, 3, h, 30, 0); return Tx(1, a, "OUT", "x", "s", "b", c.timeInMillis, "") }
    @Test fun parts() {
        assertEquals("الصبح", DayStats.partOf(at(8, 1.0).date))
        assertEquals("بالليل", DayStats.partOf(at(23, 1.0).date))
        assertEquals("بالليل", DayStats.partOf(at(2, 1.0).date))
        assertEquals("المسا", DayStats.topPartOfDay(listOf(at(8, 10.0), at(19, 50.0), at(20, 5.0))))
        assertNull(DayStats.topPartOfDay(emptyList()))
    }
}

class AvgSpendDayTest {
    private fun o(a: Double, t: Long) = Tx(1, a, "OUT", "x", "s", "b", t, "")
    @Test fun avg() {
        val d = 86_400_000L; val b = 1_700_000_000_000L
        assertEquals(150.0, DayStats.avgPerSpendDay(listOf(o(100.0, b), o(50.0, b + 1000), o(150.0, b + 3 * d))), 0.001)
        assertEquals(0.0, DayStats.avgPerSpendDay(emptyList()), 0.001)
    }
}
