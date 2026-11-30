package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class ShareTest {
    @Test fun otpDropped() { assertNull(SmsShare.redact("رمز التحقق الخاص بك 123456")); assertNull(SmsShare.redact("Your OTP is 4821")) }
    @Test fun cardRedacted() {
        val r = SmsShare.redact("تم خصم 200 جنيه من كارت 4111 1111 1111 1234 رصيدك 500")!!
        assertFalse(r.contains("4111")); assertTrue(r.contains("200")); assertTrue(r.contains("[CARD]"))
    }
    @Test fun maskedCard() { assertFalse(SmsShare.redact("بطاقة ****1234 خصم 50")!!.contains("1234")) }
    @Test fun nationalId() { assertFalse(SmsShare.redact("الرقم 29001011234567 تم")!!.contains("29001011234567")) }
    @Test fun arabicDigitsNormalized() { assertTrue(SmsShare.redact("استلمت ١٠٠ جنيه")!!.contains("100")) }
}
