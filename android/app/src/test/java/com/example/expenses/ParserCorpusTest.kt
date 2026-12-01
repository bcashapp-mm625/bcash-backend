package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/**
 * Synthetic corpus of wallet/bank message shapes. All text here is written for the test;
 * no real message, sender or phone number is used. Phone numbers are 01xxxxxxxxx placeholders.
 */
class ParserCorpusTest {
    private fun out(raw: String): Parsed? = Parser.parse(raw)

    private fun expectOut(raw: String, amount: Double, type: String) {
        val p = out(raw)
        assertNotNull("should parse: " + raw, p)
        val q = p!!
        assertEquals("amount for: " + raw, amount, q.amount, 0.001)
        assertEquals("type for: " + raw, type, q.type)
    }

    @Test fun debitWithBalanceAfterwardsUsesTheTransactionAmount() =
        expectOut("تم خصم 150.00 جنيه من محفظتك. رصيدك الحالي 1,250.00 جنيه", 150.0, "OUT")

    @Test fun balanceBeforeTheAmountIsIgnored() =
        expectOut("رصيدك الحالي 1,250.00 جنيه. تم خصم 150.00 جنيه", 150.0, "OUT")

    @Test fun depositIsIncome() = expectOut("تم إيداع 500 جنيه في حسابك", 500.0, "IN")

    @Test fun transferToANumberIsSpending() = expectOut("تم تحويل 250 جنيه إلى 01012345678 بنجاح", 250.0, "OUT")

    @Test fun receivingFromANumberIsIncome() = expectOut("استلمت 75.5 جنيه من 01198765432", 75.5, "IN")

    @Test fun refundIntoTheWalletIsIncome() = expectOut("تم رد مبلغ 45 جنيه إلى محفظتك", 45.0, "IN")

    @Test fun englishDebitLineIsSpending() = expectOut("EGP 1,234.50 debited from your account", 1234.5, "OUT")

    @Test fun englishCreditLineIsIncome() = expectOut("Credit of EGP 300.00 received", 300.0, "IN")

    @Test fun arabicIndicDigitsAndDecimalSeparator() = expectOut("تم خصم ١٢٣٫٤٥ جنيه", 123.45, "OUT")

    @Test fun thousandsSeparatorIsNotADecimalPoint() = expectOut("تم خصم 1,234.56 جنيه", 1234.56, "OUT")

    @Test fun atmWithdrawalIsSpendingTaggedAtm() {
        val p = out("سحب نقدي 300 جنيه من ماكينة ATM")
        assertNotNull(p)
        val q = p!!
        assertEquals(300.0, q.amount, 0.001)
        assertEquals("OUT", q.type)
        assertTrue("atm tag: " + q.party, q.party.contains("ATM"))
    }

    @Test fun atmDepositIsIncomeTaggedAtm() {
        val p = out("تم إيداع نقدي 1000 جنيه في ماكينة الصراف")
        assertNotNull(p)
        val q = p!!
        assertEquals(1000.0, q.amount, 0.001)
        assertEquals("IN", q.type)
        assertTrue("atm tag: " + q.party, q.party.contains("ATM"))
    }

    @Test fun verificationCodeIsNeverATransaction() =
        assertNull(out("رمز التحقق 123456 صالح لمدة 5 دقائق. مبلغ 500 جنيه"))

    @Test fun promotionIsNeverATransaction() =
        assertNull(out("عرض خاص: اشحن 100 جنيه واحصل على 20 جنيه"))

    @Test fun declinedOperationIsNeverATransaction() =
        assertNull(out("تم رفض عملية خصم 200 جنيه"))

    @Test fun messageWithoutAnAmountIsNotATransaction() =
        assertNull(out("تم خصم العملية"))
}
