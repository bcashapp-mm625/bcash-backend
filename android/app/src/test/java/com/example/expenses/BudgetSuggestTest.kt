package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
import java.util.*
class BudgetSuggestTest {
    private fun t(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private fun tx(amount: Double, ms: Long) = Tx(amount = amount, type = "OUT", party = "x", sender = "s", body = "b", date = ms)
    @Test fun forecast() { assertEquals(3000.0, Insights.forecast(1000.0, t(2026, 10, 10)), 0.01) }
    @Test fun allowance() { assertEquals(100.0, Insights.dailyAllowance(2000.0, 1000.0, t(2026, 10, 21)), 0.01) }
    @Test fun allowanceNeverNegative() { assertEquals(0.0, Insights.dailyAllowance(100.0, 500.0, t(2026, 10, 21)), 0.0) }
    @Test fun suggest() {
        val l = listOf(tx(1000.0, t(2026, 7, 5)), tx(2000.0, t(2026, 8, 5)), tx(3000.0, t(2026, 9, 5)), tx(9999.0, t(2026, 10, 3)))
        assertEquals(1800.0, Insights.suggestBudget(l, t(2026, 10, 10)), 0.0)
    }
    @Test fun suggestNone() { assertEquals(0.0, Insights.suggestBudget(emptyList(), t(2026, 10, 10)), 0.0) }
}
class CatBudgetTest {
    @Test fun status() {
        assertEquals(0, CatBudget.status(100.0, 0.0)); assertEquals(0, CatBudget.status(50.0, 100.0))
        assertEquals(1, CatBudget.status(80.0, 100.0)); assertEquals(2, CatBudget.status(100.0, 100.0))
    }
}
class RecurringDueTest {
    private fun t(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    @Test fun nextIsOneMonthLater() { assertEquals(t(2026, 11, 5), Insights.nextDue(t(2026, 10, 5))) }
    @Test fun daysUntil() { assertEquals(3, Insights.daysUntil(t(2026, 10, 13), t(2026, 10, 10)) ); assertTrue(Insights.daysUntil(t(2026, 10, 1), t(2026, 10, 10)) < 0) }
}

class WalletDetectTest {
    @org.junit.Test fun senders() {
        val b = "رصيدك الحالي 50 جنيه"
        org.junit.Assert.assertEquals("فودافون كاش", Wallets.detect("Vodafone", b))
        org.junit.Assert.assertEquals("فودافون كاش", Wallets.detect("VF-Cash", b))
        org.junit.Assert.assertEquals("فودافون كاش", Wallets.detect("VodafoneCash", b))
        org.junit.Assert.assertEquals("أورنج كاش", Wallets.detect("Orange", b))
        org.junit.Assert.assertEquals("أورنج كاش", Wallets.detect("OrangeCash", b))
        org.junit.Assert.assertEquals("اتصالات كاش (e&)", Wallets.detect("Etisalat", b))
        org.junit.Assert.assertEquals("اتصالات كاش (e&)", Wallets.detect("e&", b))
        org.junit.Assert.assertEquals("اتصالات كاش (e&)", Wallets.detect("Etisalat Cash", b))
        org.junit.Assert.assertEquals("WE Pay", Wallets.detect("WE", b))
        org.junit.Assert.assertEquals("WE Pay", Wallets.detect("TE Data", b))
        org.junit.Assert.assertEquals("فودافون كاش", Wallets.detect("700", "Your Vodafone Cash balance is 5 EGP"))
        org.junit.Assert.assertEquals("فودافون كاش", Wallets.detect("9013", "رصيد محفظة فودافون كاش 5 جنيه"))
    }
}

class LearnTest {
    @org.junit.Test fun templateIgnoresNumbers() {
        org.junit.Assert.assertEquals(Learn.template("BankX", "Payment of 100.5 EGP made, ref 123"), Learn.template("BankX", "Payment of 2,000 EGP made, ref 99"))
        org.junit.Assert.assertNotEquals(Learn.template("BankX", "Payment of 100 EGP"), Learn.template("BankY", "Payment of 100 EGP"))
    }
    @org.junit.Test fun roundTrip() {
        val m = mapOf("a|b c" to "IN", "x|y" to "IGN")
        org.junit.Assert.assertEquals(m, Learn.decode(Learn.encode(m)))
    }
}

class BanksTest {
    @org.junit.Test fun detect() {
        org.junit.Assert.assertEquals("البنك التجاري الدولي CIB", Banks.detect("CIB"))
        org.junit.Assert.assertEquals("بنك مصر", Banks.detect("BANQUE MISR"))
        org.junit.Assert.assertEquals("البنك الأهلي المصري", Banks.detect("NBE"))
        org.junit.Assert.assertNull(Banks.detect("01012345678"))
        org.junit.Assert.assertNull(Banks.detect("Bmw"))
        org.junit.Assert.assertEquals("QNB مصر", Wallets.detect("QNB", "تم خصم 50 جنيه"))
    }
    @org.junit.Test fun senders() {
        val r = Banks.senders(listOf("CIB", "CIB", "0100", "NBE"))
        org.junit.Assert.assertEquals(listOf("CIB" to 2, "NBE" to 1), r)
    }
}

class CryptoTest {
    @org.junit.Test fun roundTrip() {
        val d = "BCASHBK1{\"x\":\"تجربة\"}".toByteArray()
        val e = Crypto.encrypt(d, "pass123")
        org.junit.Assert.assertArrayEquals(d, Crypto.decrypt(e, "pass123"))
        org.junit.Assert.assertNull(Crypto.decrypt(e, "wrong1"))
        val t = e.copyOf(); t[t.size - 1] = (t[t.size - 1] + 1).toByte()
        org.junit.Assert.assertNull(Crypto.decrypt(t, "pass123"))
        org.junit.Assert.assertNull(Crypto.decrypt(ByteArray(10), "x"))
    }
    @org.junit.Test fun pinHash() {
        val s = ByteArray(16) { it.toByte() }
        org.junit.Assert.assertEquals(Crypto.hashPin("1234", s), Crypto.hashPin("1234", s))
        org.junit.Assert.assertNotEquals(Crypto.hashPin("1234", s), Crypto.hashPin("1235", s))
        org.junit.Assert.assertArrayEquals(s, Crypto.unhex(Crypto.hex(s)))
    }
}

class ReconcileTest {
    private fun tx(type: String, a: Double, body: String, d: Long) = Tx(amount = a, type = type, party = "", sender = "Vodafone", body = body, date = d)
    @org.junit.Test fun noGapWhenConsistent() {
        val l = listOf(tx("IN", 100.0, "تم استلام 100 جنيه رصيدك الحالي 600 جنيه", 1), tx("OUT", 50.0, "تم تحويل 50 جنيه رسوم 1 جنيه رصيدك الحالي 549 جنيه", 2))
        org.junit.Assert.assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @org.junit.Test fun gapWhenMissing() {
        val l = listOf(tx("IN", 100.0, "تم استلام 100 جنيه رصيدك الحالي 600 جنيه", 1), tx("OUT", 50.0, "تم تحويل 50 جنيه رصيدك الحالي 400 جنيه", 2))
        val g = Reconcile.gaps(l); org.junit.Assert.assertEquals(1, g.size); org.junit.Assert.assertEquals(-150.0, g[0].diff, 0.01)
    }
    @org.junit.Test fun fee() { org.junit.Assert.assertEquals(2.5, Reconcile.fee("رسوم ٢٫٥ جنيه"), 0.001) }
}

class GuideTest {
    @org.junit.Test fun brands() {
        org.junit.Assert.assertEquals("xiaomi", PhoneGuide.brand("Xiaomi")); org.junit.Assert.assertEquals("oppo", PhoneGuide.brand("OPPO"))
        org.junit.Assert.assertEquals("samsung", PhoneGuide.brand("samsung")); org.junit.Assert.assertEquals("other", PhoneGuide.brand("Google"))
        org.junit.Assert.assertEquals("فوري", Banks.detect("Fawry"))
    }
}

class TransfersTest {
    private fun tx(id: Long, type: String, a: Double, s: String, d: Long) = Tx(id = id, amount = a, type = type, party = "", sender = s, body = "x", date = d)
    @org.junit.Test fun pairs() {
        val l = listOf(tx(1, "OUT", 500.0, "Vodafone", 1000), tx(2, "IN", 500.0, "Orange", 60_000), tx(3, "IN", 500.0, "Vodafone", 70_000), tx(4, "OUT", 20.0, "Vodafone", 5), tx(5, "IN", 500.0, "Orange", 99_999_999))
        org.junit.Assert.assertEquals(setOf(1L, 2L), Transfers.internalIds(l))
    }
}

class CatRulesTest {
    @org.junit.Test fun custom() {
        val t = Tx(amount = 50.0, type = "OUT", party = "Ahmed Tutor", sender = "Vodafone", body = "x", date = 1)
        org.junit.Assert.assertEquals("🔁 تحويلات ومدفوعات أخرى", Category.of(t))
        Category.custom = listOf("tutor" to "🎓 تعليم")
        org.junit.Assert.assertEquals("🎓 تعليم", Category.of(t)); Category.custom = emptyList()
        val l = listOf("a b" to "🎓 تعليم", "x" to "🏠 سكن وإيجار")
        org.junit.Assert.assertEquals(l, CatRules.decode(CatRules.encode(l)))
    }
}

class ReversalTest {
    private fun tx(id: Long, type: String, a: Double, body: String, d: Long) = Tx(id = id, amount = a, type = type, party = "", sender = "Vodafone", body = body, date = d)
    @org.junit.Test fun pair() {
        val day = 86_400_000L
        val l = listOf(tx(1, "OUT", 100.0, "تم دفع 100", 0), tx(2, "IN", 100.0, "تم استرداد مبلغ 100 جنيه", day), tx(3, "IN", 100.0, "تم استلام 100", day), tx(4, "OUT", 100.0, "تم دفع 100", 2 * day))
        org.junit.Assert.assertEquals(setOf(1L, 2L), Transfers.reversalIds(l))
    }
}
