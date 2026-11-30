package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
class WalletStatsTest {
    private fun tx(a: Double, ty: String, party: String, body: String, d: Long) = Tx(amount = a, type = ty, party = party, sender = "VF-Cash", body = body, date = d)
    @Test fun serviceKinds() {
        assertEquals("📶 باقات", Services.kind(tx(50.0, "OUT", "", "تم خصم 50 جنيه ثمن باقة فليكس", 1)))
        assertEquals("📱 شحن رصيد وكروت", Services.kind(tx(20.0, "OUT", "", "تم شحن كارت 20 جنيه", 1)))
        assertEquals("🧾 فواتير", Services.kind(tx(300.0, "OUT", "", "تم سداد فاتورة الكهرباء 300 جنيه", 1)))
        assertEquals("🔁 اشتراكات", Services.kind(tx(100.0, "OUT", "Netflix", "تم خصم اشتراك", 1)))
        assertNull(Services.kind(tx(100.0, "OUT", "أحمد علي", "تم تحويل 100 جنيه الى أحمد علي", 1)))
        assertNull(Services.kind(tx(20.0, "IN", "", "تم شحن محفظتك 20 جنيه", 1)))
    }
    @Test fun summaryPerWallet() {
        val l = listOf(
            tx(500.0, "IN", "محمد", "استلمت 500", 10), tx(200.0, "IN", "محمد", "استلمت 200", 11), tx(100.0, "OUT", "أحمد علي", "تحويل", 12),
            tx(50.0, "OUT", "", "خصم ثمن باقة", 13), tx(30.0, "OUT", "ATM سحب", "سحب atm", 14))
        val s = WalletStats.summarize(l, 0)
        assertEquals(700.0, s.income, 0.0); assertEquals(180.0, s.expense, 0.0)
        assertEquals("محمد" to 700.0, s.received[0]); assertEquals("أحمد علي" to 100.0, s.sent[0])
        assertEquals(1, s.sent.size); assertEquals(50.0, s.serviceTotal, 0.0); assertEquals(180.0, s.monthSpent, 0.0)
    }
    @Test fun estimateAddsOnlyLaterTxWithoutBalance() {
        val l = listOf(tx(100.0, "OUT", "x", "تحويل", 5000), tx(40.0, "OUT", "x", "تحويل رصيدك 900", 6000), tx(10.0, "IN", "y", "استلمت", 7000), tx(500.0, "OUT", "z", "تحويل", 100))
        assertEquals(1000.0 - 100.0 + 10.0, WalletStats.estimate(1000.0, 2000, l), 0.001)
    }
}
