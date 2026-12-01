package com.example.expenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** الشرح من الصف نفسه. بيانات مصنوعة، مفيش رسائل حقيقية. */
class ExplainTest {
    private val t = Tx(amount = 250.0, type = "OUT", party = "", sender = "VodafoneCash", body = "تم خصم 250 جنيه لصالح كارفور", date = 1_700_000_000_000L)

    @Test fun explainsAStoredTransactionFromItsOwnBody() {
        val l = Explain.why(t, walletAdded = true)
        assertTrue("بيقول المحفظة مضافة", l.any { it == Explain.ADDED })
        assertTrue("بيقول التصنيف", l.any { it.contains("عملية مالية") })
        assertTrue("بيقول إن الشرح بالقواعد الحالية", l.any { it == Explain.TODAY_RULES })
    }

    @Test fun saysSoWhenTheWalletIsNotAdded() {
        val l = Explain.why(t, walletAdded = false)
        assertTrue(l.any { it == Explain.NOT_ADDED })
        assertTrue(l.none { it == Explain.ADDED })
    }

    @Test fun honestWhenTheOriginalTextIsGone() {
        val noBody = t.copy(body = "")
        val l = Explain.why(noBody, walletAdded = true)
        assertEquals(2, l.size)
        assertEquals(Explain.NO_BODY, l[0])
        assertEquals(Explain.TODAY_RULES, l[1])
    }

    @Test fun flagsARowThatNoLongerMatchesTheMessage() {
        val edited = t.copy(amount = 300.0)
        assertTrue(Explain.why(edited, walletAdded = true).any { it == Explain.EDITED })
        assertTrue("اللي مطابق مش بيتقال عليه حاجة", Explain.why(t, walletAdded = true).none { it == Explain.EDITED })
    }
}
