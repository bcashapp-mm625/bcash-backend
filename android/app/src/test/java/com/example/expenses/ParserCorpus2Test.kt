package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** More synthetic message shapes (written for the test; no real sender, text or number). */
class ParserCorpus2Test {
    private fun expect(raw: String, amount: Double, type: String) {
        val p = Parser.parse(raw)
        assertNotNull("should parse: $raw", p)
        assertEquals("amount for: $raw", amount, p!!.amount, 0.001)
        assertEquals("type for: $raw", type, p.type)
    }
    private fun none(raw: String) = assertNull("should not parse: $raw", Parser.parse(raw))

    @Test fun friendSentYouMoney() = expect("سارة بعتلك 200 جنيه", 200.0, "IN")
    @Test fun youSentMoneyToANumber() = expect("انت بعت 120 جنيه الى 01011111111", 120.0, "OUT")
    @Test fun billPaymentIsSpending() = expect("تم سداد فاتورة 340 جنيه بنجاح", 340.0, "OUT")
    @Test fun topUpOfYourOwnWalletIsIncome() = expect("تم شحن محفظتك بمبلغ 100 جنيه", 100.0, "IN")
    @Test fun airtimeTopUpIsSpending() = expect("تم شحن رصيد 50 جنيه لرقم 01022222222", 50.0, "OUT")
    @Test fun englishPurchaseIsSpending() = expect("Purchase of EGP 99.00 at SYNTHETIC STORE", 99.0, "OUT")
    @Test fun feeIsNotTheAmount() = expect("تم تحويل 100 جنيه رسوم 1 جنيه", 100.0, "OUT")
    @Test fun amountWithMablaghWordAndNoCurrencySuffix() = expect("تم إيداع مبلغ 700 في حسابك", 700.0, "IN")
    @Test fun arabicIndicDigitsDeposit() = expect("تم إيداع ٢٥٠٠ جنيه", 2500.0, "IN")
    @Test fun atmCashDepositIsIncome() = expect("ايداع نقدي 1000 جنيه", 1000.0, "IN")
    @Test fun withdrawalIsSpending() = expect("تم سحب 500 جنيه", 500.0, "OUT")

    @Test fun failedTransferIsNotATransaction() = none("فشلت عملية التحويل. المبلغ 100 جنيه")
    @Test fun otpIsNotATransaction() = none("كود التحقق 123456 لا تشاركه مع أحد")
    @Test fun balanceOnlyIsNotATransaction() = none("رصيدك الحالي 500 جنيه")
    @Test fun promoIsNotATransaction() = none("عرض خاص! اشحن 100 جنيه واحصل على 10 جيجا هدية")
    @Test fun emptyAndBlankAreSafe() { none(""); none("   ") }
}
