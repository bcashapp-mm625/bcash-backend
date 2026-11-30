package com.example.expenses
import org.junit.Assert.*
import org.junit.Test

class ClassifierTest {
    private fun k(s: String) = Classifier.classify(s)
    private val tx = listOf(
        "تم استلام مبلغ 200 جنيه من علي محمد. رصيدك الحالي 500 جنيه",
        "استلمت 150 جنيه من رقم 01012345678",
        "تم تحويل 100 جنيه الى فيصل احمد بنجاح. رصيدك 400 جنيه",
        "انت بعت 75 جنيه الى 01123456789",
        "علي بعتلك 300 جنيه",
        "تم خصم 50.00 جنيه من محفظتك مقابل شراء من Talabat. رصيدك 120 جنيه",
        "تم ايداع 1,000 جنيه في حسابك. رصيدك الحالي 3,500 جنيه",
        "تم سحب 500 جنيه من ماكينة ATM. الرصيد المتاح 2000 جنيه",
        "You have received EGP 250.00 from Ahmed. Balance: EGP 900.00",
        "Your account was debited EGP 120 at Carrefour. Ref 123456",
        "Purchase of EGP 85.5 successful. Balance EGP 400",
        "تم دفع فاتورة الكهرباء 230 جنيه بنجاح. رقم المرجع 889900",
        "قمت بتحويل 60 جنيه الى 01234567890. رصيدك 340 جنيه",
        "تم اضافة مبلغ 90 جنيه الى محفظتك",
        "وصلك 120 جنيه من محمد",
        "Credited EGP 5,000 to your account. Available balance 12,000",
        "تمت عملية سحب 300 جنيه بنجاح. رصيدك المتبقي 150 جنيه",
        "تم تحويل ١٠٠ جنيه إلى أحمد. رصيدك ٣٠٠ جنيه"
    )
    private val promo = listOf(
        "اربح 100 جنيه الآن! حمّل التطبيق وسجل",
        "مبروك! فزت بجائزة 500 جنيه، اضغط على الرابط http://win.example",
        "عرض خاص: خصم حتى 50% على باقات الانترنت لفترة محدودة",
        "حول 100 جنيه واكسب 10 جنيه كاش باك",
        "Win 100 EGP now! Click the link",
        "Congratulations you have won 1000 EGP, claim now www.prize.example",
        "عزيزي العميل احصل على 5 جنيه هدية عند شحن 50 جنيه",
        "بمناسبة العيد وفر 20% على كل التحويلات",
        "جدد باقتك بـ 50 جنيه واستمتع بانترنت مفتوح",
        "Get up to 200 EGP cashback when you transfer",
        "فرصتك تكسب 1000 جنيه في سحب اسبوعي، للاشتراك ارسل 1",
        "هتحصل على 100 جنيه لو حولت لمحفظة جديدة",
        "للاستفسار اتصل بنا على 19777 وتمتع بعروض حصرية"
    )
    private val vfPromo = "خصم 1000 جنيه علي الE-shop لو طلبت بـ 7000 جنيه أو أكتر ! استخدم كود CVE4XGN6B ساري خلال يومين والحق عرض البلاك فرايداي. اطلب اول اوردر ليك و ابدأ ابعت لأصحابك و ليك فرصة تكسب خصومات لحد 100%! تطبق الشروط والأحكام: https://VF.eg/BF26VoucherDiscount"
    @Test fun vodafoneVoucherPromo() { assertEquals(Kind.PROMO, k(vfPromo)); assertNull(Parser.parse(vfPromo)); assertNull(Parser.parseBalance(vfPromo)) }
    private val thndr = "تم استلام مبلغ 7.50 جنيه من \nالمسجل بإسم THNDR SECURITIES BROKERAGE على رقم محفظتك 01098615461 بتاريخ 00:08 26-11-26.\nرصيدك الحالي: 16.64 جنيه\nرقم العملية: 026183335168\n تقدر تتابع كل مصروفاتك من تاريخ المعاملات على أبلكيشن أنا فودافون http://vf.eg/vfcash"
    @Test fun thndrVodafone() {
        val p = Parser.parse(thndr)!!
        assertEquals(7.5, p.amount, 0.001); assertEquals("IN", p.type); assertEquals("THNDR SECURITIES BROKERAGE", p.party)
        assertEquals(16.64, Parser.parseBalance(thndr)!!, 0.001)
    }
    private val vfRecv = "تم استلام مبلغ 3000 جنيه من رقم 01036672303 المسجل بإسم Mohamed R Abdo Ali على رقم محفظتك 01098615461. رصيدك الحالي: 3005.14 جنيه\nتاريخ العملية: 03:03 08-11-26\nرقم العملية: 025556319630\nتابع كل مصروفاتك من تاريخ المعاملات على أبلكيشن أنا فودافون\nhttp://vf.eg/vfcash"
    @Test fun vodafoneRegisteredName() {
        val p = Parser.parse(vfRecv)!!
        assertEquals(3000.0, p.amount, 0.001); assertEquals("IN", p.type); assertEquals("Mohamed R Abdo Ali", p.party)
        assertEquals(3005.14, Parser.parseBalance(vfRecv)!!, 0.001)
    }
    @Test fun topUpWithPromoFooter() {
        val m = "تم شحن رصيد موبايلك ب 5 بنجاح وخصم 5 من محفظتك شاملة الضريبة; رصيد حسابك في فودافون كاش الحالي 6.64. حول فلوس لأي محفظة وزود فرصك تكسب جنيه دهب! وكمان هيجيلك لحد 100ج كاش باك. http://vf.eg/vfcash?id=money_transfer"
        val p = Parser.parse(m)!!; assertEquals(5.0, p.amount, 0.001); assertEquals("OUT", p.type); assertEquals(6.64, Parser.parseBalance(m)!!, 0.001)
    }
    @Test fun vodafoneArabicWrappedName() {
        val m = "تم استلام مبلغ 1.00 جنيه من 01098615461؛\nالمسجل بإسم بشار بهاء الدين حنفى عبدالعال\nعلى رقم محفظتك 01098615461 بتاريخ 11:14 29-11-26.\nرصيدك الحالي: 7.64 جنيه\nرقم العملية: 026299135100\n تقدر تتابع كل مصروفاتك من تاريخ المعاملات على أبلكيشن أنا فودافون\nhttp://vf.eg/vfcash"
        val p = Parser.parse(m)!!; assertEquals(1.0, p.amount, 0.001); assertEquals("IN", p.type); assertEquals("بشار بهاء الدين حنفى عبدالعال", p.party); assertEquals(7.64, Parser.parseBalance(m)!!, 0.001)
    }
    @Test fun bankMisrTransfers() {
        val a = "تم تنفيذ تحويل لحظي من حسابكم رقم xxx0790 بمبلغ 70000 جم إلى وجيه رقم مرجعي 535208863949 يوم 28-11-2026 الساعه 12:52 للمزيد اتصل ب 19888"
        val pa = Parser.parse(a)!!; assertEquals(70000.0, pa.amount, 0.001); assertEquals("OUT", pa.type); assertEquals("وجيه", pa.party); assertNull(Parser.parseBalance(a))
        val b = "تم تنفيذ تحويل لحظي من حسابكم رقم xxx0790 بمبلغ 1 جم إلى Bashar A ***B*** رقم مرجعي 426413755205 يوم 29-11-2026 الساعه 11:14 للمزيد اتصل ب 19888"
        val pb = Parser.parse(b)!!; assertEquals(1.0, pb.amount, 0.001); assertEquals("OUT", pb.type); assertTrue(pb.party.startsWith("Bashar")); assertNull(Parser.parseBalance(b))
    }
    private val otp = listOf(
        "كود التحقق الخاص بك هو 482913. لا تشاركه مع أحد",
        "Your OTP is 556677. Do not share it with anyone",
        "رمز التحقق 1234 لتأكيد عملية تحويل 500 جنيه",
        "Verification code: 998877 for transfer of EGP 300"
    )
    private val failed = listOf(
        "فشلت عملية تحويل 100 جنيه بسبب رصيد غير كافي",
        "Transaction of EGP 200 failed. Insufficient balance",
        "تم رفض عملية الدفع بمبلغ 150 جنيه",
        "لم تتم عملية سحب 500 جنيه"
    )
    @Test fun transactions() { tx.forEach { assertEquals("should be TRANSACTION: $it", Kind.TRANSACTION, k(it)) } }
    @Test fun promos() { promo.forEach { assertNotEquals("promo leaked: $it", Kind.TRANSACTION, k(it)); assertNull("parse should be null: $it", Parser.parse(it)); assertNull(Parser.parseBalance(it)) } }
    @Test fun otps() { otp.forEach { assertEquals("otp: $it", Kind.OTP, k(it)); assertNull(Parser.parse(it)) } }
    @Test fun failedOnes() { failed.forEach { assertNotEquals("failed leaked: $it", Kind.TRANSACTION, k(it)); assertNull(Parser.parse(it)) } }
    @Test fun balance() {
        assertEquals(Kind.BALANCE, k("رصيدك الحالي هو 1,250.50 جنيه"))
        assertEquals(1250.5, Parser.parseBalance("رصيدك الحالي هو 1,250.50 جنيه")!!, 0.001)
        assertEquals(Kind.BALANCE, k("Your balance is EGP 75.25"))
    }
    @Test fun amountsParsed() {
        assertEquals(200.0, Parser.parse(tx[0])!!.amount, 0.001); assertEquals("IN", Parser.parse(tx[0])!!.type)
        assertEquals("OUT", Parser.parse(tx[2])!!.type); assertEquals("OUT", Parser.parse(tx[5])!!.type)
    }
}

class InsightsTest {
    @Test fun recurringAndTotals() {
        val c = java.util.Calendar.getInstance()
        fun at(m: Int) = (c.clone() as java.util.Calendar).apply { add(java.util.Calendar.MONTH, -m) }.timeInMillis
        val l = (0..2).map { Tx(amount = 100.0, type = "OUT", party = "Netflix", sender = "x", body = "b", date = at(it)) } + Tx(amount = 40.0, type = "OUT", party = "X", sender = "x", body = "b", date = at(1))
        val d = Insights.compute(l)
        assertEquals(100.0, d.thisMonth, 0.01); assertEquals(140.0, d.lastMonth, 0.01)
        assertEquals(1, d.recurring.size); assertEquals("Netflix", d.recurring[0].party)
        assertTrue(Insights.csv(l).startsWith("date,type"))
    }
}

class AtmTest {
    @Test fun atm() {
        val w = Parser.parse("تم سحب 500 جنيه من ماكينة ATM. الرصيد المتاح 2000 جنيه")!!
        assertEquals("OUT", w.type); assertEquals(500.0, w.amount, 0.001)
        val d = Parser.parse("تم ايداع نقدي 1,000 جنيه في حسابك عبر ماكينة ATM. رصيدك الحالي 3,500 جنيه")!!
        assertEquals("IN", d.type)
        val w2 = Parser.parse("Cash withdrawal EGP 300 at ATM successful. Balance EGP 900")
        assertEquals("OUT", w2!!.type)
    }
}
