package com.example.expenses
import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    @Test fun balanceArabic() { assertEquals(1250.5, Parser.parseBalance("رصيدك الحالي هو 1,250.50 جنيه")!!, 0.001) }
    @Test fun balanceArabicDigits() { assertEquals(840.0, Parser.parseBalance("رصيد محفظتك ٨٤٠ جنيه")!!, 0.001) }
    @Test fun balanceEnglish() { assertEquals(75.25, Parser.parseBalance("Your balance is EGP 75.25")!!, 0.001) }
    @Test fun txWithBalance() {
        val m = "تم استلام مبلغ 500 جنيه من 01012345678. رصيدك الحالي 2,300 جنيه"
        assertEquals(2300.0, Parser.parseBalance(m)!!, 0.001)
        val p = Parser.parse(m)!!; assertEquals(500.0, p.amount, 0.001); assertEquals("IN", p.type)
    }
    @Test fun noBalance() { assertNull(Parser.parseBalance("تم خصم 50 جنيه")) }
    @Test fun walletDetect() {
        assertEquals("فودافون كاش", Wallets.detect("Vodafone", "x"))
        assertEquals("أورنج كاش", Wallets.detect("Orange", "x"))
        assertEquals("اتصالات كاش (e&)", Wallets.detect("Etisalat", "x"))
        assertEquals("إنستاباي", Wallets.detect("INSTAPAY", "x"))
    }
}

class CategoryTest {
    @Test fun cats() {
        fun t(p: String) = Tx(amount = 1.0, type = "OUT", party = p, sender = "", body = "", date = 0)
        assertEquals("🚗 مواصلات", Category.of(t("Uber")))
        assertEquals("🍔 أكل وشراب", Category.of(t("مطعم الشبراوي")))
        assertEquals("🔁 تحويلات ومدفوعات أخرى", Category.of(t("احمد")))
    }
}

class PartyTest {
    private fun p(s: String) = Parser.parse(s)!!
    @Test fun recvFromName() { val r = p("تم استلام مبلغ 200 جنيه من علي محمد بتاريخ 12/5. رصيدك 500 جنيه"); assertEquals("IN", r.type); assertEquals("علي محمد", r.party) }
    @Test fun recvFromNumber() { val r = p("استلمت 150 جنيه من رقم 01012345678 في 12:30"); assertEquals("IN", r.type); assertEquals("01012345678", r.party) }
    @Test fun sentToName() { val r = p("تم تحويل 100 جنيه الى فيصل احمد بنجاح. رصيدك 400 جنيه"); assertEquals("OUT", r.type); assertEquals("فيصل احمد", r.party) }
    @Test fun sentPhrase() { val r = p("انت بعت 75 جنيه الى 01123456789"); assertEquals("OUT", r.type); assertEquals("01123456789", r.party) }
    @Test fun aliSent() { val r = p("علي بعتلك 300 جنيه"); assertEquals("IN", r.type); assertEquals("علي", r.party) }
}
