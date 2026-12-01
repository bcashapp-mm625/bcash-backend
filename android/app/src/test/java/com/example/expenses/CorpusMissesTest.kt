package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** رسائل مصنوعة طلعت من صيد الـ corpus: عمليات حقيقية كانت بتتفوّت، وحراس إن الإعلانات والملخصات متتسجلش. */
class CorpusMissesTest {
    private fun tx(m: String, type: String, amt: Double) {
        assertEquals("kind: $m", Kind.TRANSACTION, Classifier.classify(m))
        val p = Parser.parse(m); assertNotNull("parse: $m", p)
        assertEquals(type, p!!.type); assertEquals(amt, p.amount, 0.001)
    }
    private fun notTx(m: String) { assertNotEquals("leak: $m", Kind.TRANSACTION, Classifier.classify(m)); assertNull("parse leak: $m", Parser.parse(m)) }

    @Test fun atmWithdrawalEnglish() = tx("Withdrawal of EGP 500 from ATM. Balance 4500", "OUT", 500.0)
    @Test fun spentAtMerchant() = tx("EGP 450.00 spent at AMAZON using card 5678", "OUT", 450.0)
    @Test fun spentAtMerchantOrderB() = tx("Spent EGP 99.50 at UBER on your card", "OUT", 99.5)
    @Test fun serviceFeeDebit() = tx("خصم 12 جنيه رسوم خدمة شهرية", "OUT", 12.0)

    @Test fun limitNoticeIsNotATransaction() = notTx("Your daily ATM withdrawal limit is EGP 5,000")
    @Test fun monthlySummaryIsNotATransaction() = notTx("You have spent EGP 500 this month. Open the app for details")
    @Test fun discountOfferIsNotATransaction() = notTx("خصم 50 جنيه على مشترياتك من اي فرع")
    @Test fun spendAndGetOfferIsNotATransaction() = notTx("Spend EGP 500 and get EGP 50 cashback")
    @Test fun congratsSpentIsNotATransaction() = notTx("Congratulations! You spent EGP 1000 and won a prize")
}
