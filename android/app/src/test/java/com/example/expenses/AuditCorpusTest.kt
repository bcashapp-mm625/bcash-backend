package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** مراجعة دقة: رسائل بصيغ مصرية واقعية (مصاغة من صيغ معروفة، مش نسخ حقيقية إلا اللي جت من المستخدم). */
class AuditCorpusTest {
    // kind: IN / OUT / BAL / IGN / REV
    data class C(val id: String, val sms: String, val kind: String, val amt: Double = 0.0, val bal: Double? = null, val party: String? = null)
    private val cases = listOf(
        C("vf-in", "تم استلام مبلغ 150.00 جنيه من رقم 01012345678 المسجل بإسم Mohamed Ali علي محفظة فودافون كاش. رصيدك الحالي 650.00 جنيه.", "IN", 150.0, 650.0, "Mohamed Ali"),
        C("vf-out-fee", "تم تحويل 200.00 جنيه من محفظتك الي رقم 01098765432 المسجل بإسم Sara Hassan. رسوم 1.00 جنيه. رصيدك الحالي 449.00 جنيه", "OUT", 200.0, 449.0, "Sara Hassan"),
        C("vf-pay", "تم دفع 50.00 جنيه لـ Fawry بنجاح. رصيدك الحالي 100.00 جنيه", "OUT", 50.0, 100.0),
        C("vf-topup-out", "تم شحن رصيد 25 جنيه لرقم 01012345678 من محفظتك. رصيدك الحالي 75 جنيه", "OUT", 25.0, 75.0),
        C("vf-atm", "تم سحب 500 جنيه من محفظتك من ماكينة ATM. رصيدك الحالي 1,000 جنيه", "OUT", 500.0, 1000.0, "ATM سحب"),
        C("vf-deposit", "تم إيداع 1000 جنيه في محفظتك. رصيدك الحالي 2,000 جنيه", "IN", 1000.0, 2000.0),
        C("b-vf1", "رصيدك الحالي في محفظة فودافون كاش هو 123.45 جنيه مصري", "BAL", 0.0, 123.45),
        C("b-vf2", "Your Vodafone Cash balance is 123.45 EGP", "BAL", 0.0, 123.45),
        C("b-vf3", "عزيزي العميل رصيد محفظتك الحالي 2,050.75 جنيه", "BAL", 0.0, 2050.75),
        C("b-or1", "رصيدك الحالي فى اورنج كاش 150.00 جنيه", "BAL", 0.0, 150.0),
        C("b-or2", "Orange Cash: your current balance is EGP 99.5", "BAL", 0.0, 99.5),
        C("b-et1", "رصيد محفظتك 80.5 جنيه", "BAL", 0.0, 80.5),
        C("b-et2", "اتصالات كاش: رصيدك الحالي هو 80.50 جنيه", "BAL", 0.0, 80.5),
        C("b-we1", "رصيدك الحالي 45.00 جنيه وصلاحية الخط حتى 12/12/2026", "BAL", 0.0, 45.0),
        C("b-we2", "رصيدك الأساسي 20 جنيه", "BAL", 0.0, 20.0),
        C("b-we3", "WE Pay رصيد المحفظة: 300 EGP", "BAL", 0.0, 300.0),
        C("b-ar-digits", "رصيدك الحالي ٣٥٠٫٧٥ جنيه", "BAL", 0.0, 350.75),
        C("b-avail", "الرصيد المتاح 1,500.00 جنيه", "BAL", 0.0, 1500.0),
        C("b-cur", "Current balance: EGP 777.00", "BAL", 0.0, 777.0),
        C("b-le", "Your balance is 55.25 LE", "BAL", 0.0, 55.25),
        C("vf-bal1", "رصيدك الحالي 1,234.50 جنيه", "BAL", 0.0, 1234.5),
        C("vf-bal2", "رصيد محفظتك فودافون كاش هو 300 جنيه", "BAL", 0.0, 300.0),
        C("vf-to-your-wallet", "تم تحويل 100 جنيه الى محفظتك من Ahmed Samy. رصيدك الحالي 600 جنيه", "IN", 100.0, 600.0),
        C("bank-to-your-acct", "تم تحويل مبلغ 300 جنيه الى حسابك من محمد علي", "IN", 300.0),
        C("or-in", "Orange Cash: تم استلام 100 جنيه من 01212345678. رصيدك 250 جنيه", "IN", 100.0, 250.0),
        C("or-out", "اورنج كاش: تم تحويل 75 جنيه الى 01212345678 بنجاح. رصيدك الحالي 175 جنيه", "OUT", 75.0, 175.0),
        C("et-in", "اتصالات كاش: تم استلام مبلغ 300 ج.م من 01112345678. الرصيد الحالي 800 ج.م", "IN", 300.0, 800.0),
        C("et-out-en", "e& cash: You have paid EGP 120.00 to Merchant XYZ. Balance EGP 380.00", "OUT", 120.0, 380.0),
        C("we-pkg", "WE Pay: تم خصم 30 جنيه ثمن باقة. رصيدك الحالي 70 جنيه", "OUT", 30.0, 70.0),
        C("we-out", "تم تحويل 100 جنيه الى محفظة WE Pay 01512345678", "OUT", 100.0),
        C("ip-out", "InstaPay: تم تحويل مبلغ 1,500.00 جنيه الي Ahmed Mohamed بنجاح من حساب xxxx1234", "OUT", 1500.0, null, "Ahmed Mohamed"),
        C("ip-in", "تم استلام 2,000.00 EGP من Ahmed Mohamed عبر انستاباي علي حسابك xxxx1234", "IN", 2000.0),
        C("ip-in2", "إنستاباي: تم استلام مبلغ 750 جنيه من محمود حسن", "IN", 750.0, null, "محمود حسن"),
        C("bm-instant", "تم تحويل لحظي من حسابكم 1,000.00 EGP الي محمد علي. الرصيد الحالي 5,000.00 EGP", "OUT", 1000.0, 5000.0),
        C("bm-pos", "Banque Misr: Debit EGP 250.00 POS purchase at CARREFOUR on 29/11. Avail bal EGP 4,750.00", "OUT", 250.0, 4750.0),
        C("bm-credit", "Banque Misr: Credit EGP 3,000.00 salary. Avail bal EGP 7,750.00", "IN", 3000.0, 7750.0),
        C("cib-card", "CIB: A purchase transaction of EGP 320.50 was made on your credit card ending 1234 at TALABAT. Available limit EGP 9,000", "OUT", 320.5, null),
        C("cib-credit", "CIB: EGP 5,000.00 has been credited to your account ending 4321.", "IN", 5000.0),
        C("cib-debit-atm", "CIB: Your account ending 4321 was debited with EGP 800.00 for ATM withdrawal", "OUT", 800.0, null, "ATM سحب"),
        C("cib-otp", "CIB: Your OTP is 123456. Do not share it with anyone", "IGN"),
        C("nbe-pos", "NBE: تم خصم 300.00 جنيه من حسابك ****1234 عملية شراء. الرصيد 12,000.00", "OUT", 300.0, 12000.0),
        C("nbe-in", "NBE: تم اضافة مبلغ 8,500.00 جنيه الي حسابك ****1234 الرصيد 20,500.00", "IN", 8500.0, 20500.0),
        C("nbe-atm", "NBE ATM: سحب نقدي 2000.00 جنيه من ماكينة", "OUT", 2000.0, null, "ATM سحب"),
        C("bill-elec", "تم سداد فاتورة الكهرباء بقيمة 215.75 جنيه بنجاح. رقم العملية 4455", "OUT", 215.75),
        C("fawry-topup", "فوري: تم شحن رصيد 50 جنيه للرقم 01012345678", "OUT", 50.0),
        C("bill-mobile", "تم سداد فاتورة المحمول 120 جنيه من محفظتك", "OUT", 120.0),
        C("fail-reject", "تم رفض العملية بمبلغ 200 جنيه", "IGN"),
        C("fail-1", "فشلت عملية التحويل بمبلغ 100 جنيه", "IGN"),
        C("fail-2", "لم تتم العملية. رصيدك غير كاف لإتمام عملية بمبلغ 300 جنيه", "IGN"),
        C("refund-1", "تم رد مبلغ 50 جنيه إلى محفظتك", "IN", 50.0),
        C("refund-2", "تم استرداد 100 جنيه الي محفظتك. رصيدك الحالي 400 جنيه", "IN", 100.0, 400.0),
        C("reversal-amb", "العملية رقم 123 تم الغاؤها وإعادة 100 جنيه الى رصيدك", "REV"),
        C("renew-amb", "تم تجديد باقة فليكس 100 بقيمة 100 جنيه", "REV"),
        C("promo-1", "بمناسبة العيد اشحن 100 جنيه واحصل على 500 ميجا", "IGN"),
        C("promo-2", "احصل على 1000 ميجا بـ 20 جنيه فقط. اطلب الان *550#", "IGN"),
        C("promo-3", "تهانينا! ربحت 500 جنيه، سجل بياناتك", "IGN"),
        C("promo-4", "عميلنا العزيز، استمتع بخصم 30% على فاتورتك. للمزيد زور www.example.com", "IGN"),
        C("otp-vf", "كود التحقق الخاص بك هو 123456 لا تشاركه مع احد", "IGN"),
        C("footer", "تم تحويل 100 جنيه الى 01012345678. حمل تطبيق انا فودافون", "OUT", 100.0),
        C("ar-digits", "تم استلام مبلغ ١٥٠٫٥٠ جنيه من رقم ٠١٠١٢٣٤٥٦٧٨. رصيدك الحالي ٦٥٠٫٠٠ جنيه", "IN", 150.5, 650.0),
        C("eg-no-space", "You received EGP1000 from Ahmed. Balance EGP2500", "IN", 1000.0, 2500.0),
        C("usd-card", "Your card ending 1234 was charged USD 10.00 at AMAZON", "IGN"),
        C("card-reminder", "تذكير بسداد مستحقات بطاقتك الائتمانية 1,200 جنيه قبل 5 ديسمبر", "IGN"),
        C("stmt", "كشف حساب بطاقتك جاهز. الحد الادنى للسداد 300 جنيه", "IGN"),
        C("req-money", "طلب 100 جنيه من محمد بانتظار موافقتك", "IGN"),
        C("loan-reminder", "تذكير: موعد سداد القسط 500 جنيه يوم 5 ديسمبر", "IGN"),
        C("thousands", "تم استلام مبلغ 1,250.75 جنيه من رقم 01012345678. رصيدك الحالي 3,000.00 جنيه", "IN", 1250.75, 3000.0),
        C("bank-fee-deduct", "عزيزي العميل تم خصم 5 جنيه رسوم خدمة شهرية من رصيدك", "OUT", 5.0),
        C("bank-out-acct", "تم تحويل 5000 جنيه من حسابك الى حساب رقم xxxx5678 بنجاح", "OUT", 5000.0),
        C("cash-deposit", "إيداع نقدي بمبلغ 500 جنيه في حسابك", "IN", 500.0),
        C("vf-fee-sep", "تم تحويل 100 جنيه الى 01012345678 بنجاح. تم خصم 1 جنيه رسوم.", "OUT", 100.0),
        C("eng-balance", "Your balance is EGP 1,000.00", "BAL", 0.0, 1000.0),
        C("salary", "تم إيداع مرتبك 8000 جنيه في حسابك", "IN", 8000.0),
        C("netflix", "Purchase of EGP 99.00 at NETFLIX approved", "OUT", 99.0),
        C("refund-en", "Refund of EGP 99.00 from NETFLIX has been credited to your account", "IN", 99.0),
        C("req-en", "You have received a payment request of EGP 100 from Ahmed", "REV"),
        C("deducted-en", "Dear customer, 50 EGP has been deducted for monthly fees", "OUT", 50.0),
        C("zero-balance", "رصيدك الحالي 0 جنيه", "BAL", 0.0, 0.0),
        C("fee-after", "تم تحويل 100 جنيه ورسوم 2 جنيه الى 01012345678 بنجاح", "OUT", 100.0),
        C("coupon", "كود الخصم SAVE20 خصم 20 جنيه على طلبك القادم", "IGN"),
        C("otp-amount", "رمز OTP 123456 لتأكيد تحويل 500 جنيه. لا تشاركه", "IGN"),
        C("confirm-pay", "لتأكيد عملية دفع 200 جنيه ادخل الرمز 5566", "IGN"),
        C("nbe-xfer", "NBE: تم تحويل مبلغ 2,000 جنيه من حسابك ****1234 الى حساب ****5678", "OUT", 2000.0),
        C("loan-debit", "تم خصم قسط القرض 1,500 جنيه من حسابك", "OUT", 1500.0),
        C("or-topup-self", "تم شحن رصيدك ب 10 جنيه", "REV"),
        C("we-nocp", "تم تحويل 50 جنيه من محفظتك", "OUT", 50.0),
        C("ip-in3", "تم استقبال مبلغ 200 جنيه عبر انستاباي من محمد علي", "IN", 200.0),
        C("atm-dep", "تم ايداع 1000 جنيه عبر ماكينة ATM في حسابك", "IN", 1000.0, null, "ATM إيداع"),
        C("atm-fee", "تم خصم مبلغ 20.00 جنيه رسوم ماكينة ATM", "OUT", 20.0),
        C("eng-credited", "Your account has been credited with EGP 500.00", "IN", 500.0),
        C("eng-debited", "Your account has been debited with EGP 200.00", "OUT", 200.0),
        C("payment-of", "Payment of EGP 1,200.00 to ETISALAT processed successfully", "REV"),
        C("cashback-in", "تم إضافة 100 جنيه كاش باك لمحفظتك", "IGN"),
        C("big-balance", "تم استلام مبلغ 100.00 جنيه من رقم 01012345678. رصيدك الحالي 5,000.00 جنيه", "IN", 100.0, 5000.0)
    )
    private fun eval(m: String): String {
        val k = Classifier.classify(m)
        return when {
            k == Kind.TRANSACTION -> Parser.parse(m)?.let { it.type } ?: "REV"
            k == Kind.BALANCE -> "BAL"
            Classifier.needsReview(m) -> "REV"
            else -> "IGN"
        }
    }
    @Test fun audit() {
        val bad = mutableListOf<String>(); var ok = 0
        for (c in cases) {
            val got = eval(c.sms); val p = Parser.parse(c.sms)
            val problems = mutableListOf<String>()
            if (got != c.kind) problems += "kind exp=${c.kind} got=$got"
            else if (c.kind == "IN" || c.kind == "OUT") {
                if (p == null || Math.abs(p.amount - c.amt) > 0.001) problems += "amount exp=${c.amt} got=${p?.amount}"
                if (c.party != null && p?.party != c.party) problems += "party exp=${c.party} got=${p?.party}"
            }
            if (c.kind in listOf("IN", "OUT", "BAL") && got == c.kind) { val b = Parser.rawBalance(c.sms); if (b != c.bal) problems += "bal exp=${c.bal} got=$b" }
            if (problems.isEmpty()) ok++ else bad += "[${c.id}] " + problems.joinToString("; ")
        }
        File("/tmp/audit-report.txt").writeText("cases=${cases.size} ok=$ok bad=${bad.size}\n" + bad.joinToString("\n"))
        assertTrue("audit mismatches ${bad.size}/${cases.size}:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
