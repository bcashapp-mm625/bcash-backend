package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** Synthetic classifier and wallet-detection edge cases. All text is written for the test. */
class ClassifierWalletEdgeTest {
    private fun k(s: String) = Classifier.classify(s)

    @Test fun completedTransferWithBalanceIsTransaction() =
        assertEquals(Kind.TRANSACTION, k("تم تحويل 100 جنيه إلى 01011111111. رصيدك 400 جنيه. رقم المرجع 12345"))
    @Test fun otpWithAnAmountIsStillOtp() =
        assertEquals(Kind.OTP, k("كود التحقق 4821 لتأكيد دفع 200 جنيه. لا تشارك الكود"))
    @Test fun arabicIndicOtpIsOtp() = assertEquals(Kind.OTP, k("رمز التحقق ١٢٣٤ صالح لمدة دقيقتين"))
    @Test fun declinedPaymentIsFailed() = assertEquals(Kind.FAILED, k("تم رفض عملية دفع 300 جنيه لعدم كفاية الرصيد"))
    @Test fun englishFailedIsFailed() = assertEquals(Kind.FAILED, k("Transaction of EGP 50 failed. Insufficient funds"))
    @Test fun moneyRequestIsNotATransaction() = assertNotEquals(Kind.TRANSACTION, k("فلان طلب منك تحويل 100 جنيه"))
    @Test fun conditionalOfferIsNotATransaction() =
        assertNotEquals(Kind.TRANSACTION, k("لو حولت 500 جنيه هتحصل على 20 جنيه هدية"))
    @Test fun prizeMessageIsPromo() = assertEquals(Kind.PROMO, k("مبروك فزت بجايزة 1000 جنيه! اضغط على الرابط"))
    @Test fun balanceInquiryReplyIsBalance() = assertEquals(Kind.BALANCE, k("رصيدك الحالي 1,250.00 جنيه"))
    @Test fun plainChatIsOther() = assertEquals(Kind.OTHER, k("ازيك عامل ايه"))
    @Test fun emptyIsOther() = assertEquals(Kind.OTHER, k(""))
    @Test fun failedIsNeverSentToReview() = assertFalse(Classifier.needsReview("فشلت عملية تحويل 100 جنيه"))
    @Test fun promoIsNeverSentToReview() = assertFalse(Classifier.needsReview("عرض خاص خصم 100 جنيه http://x.example"))

    @Test fun walletFromVodafoneName() = assertEquals(Wallets.all[0].name, Wallets.detect("VF-Cash", "synthetic"))
    @Test fun walletFromOrangeInBody() = assertEquals(Wallets.all[2].name, Wallets.detect("SYNTH", "orange cash synthetic"))
    @Test fun walletFromInstapayArabic() = assertEquals(Wallets.all[4].name, Wallets.detect("SYNTH", "عملية انستا باي synthetic"))
    @Test fun unknownSenderKeepsItsOwnName() = assertEquals("SYNTH", Wallets.detect("SYNTH", "synthetic"))
    @Test fun blankSenderFallsToOther() = assertEquals(Wallets.all[5].name, Wallets.detect("", "synthetic"))
    @Test fun phoneNumberSenderIsNotABank() = assertNull(Banks.detect("01012345678"))
    @Test fun emptySenderIsNotABank() = assertNull(Banks.detect(""))
}
